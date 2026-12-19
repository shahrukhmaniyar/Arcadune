/*
 *     Copyright (C) 2019  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include "log.h"

#include "audio.h"
#include <algorithm>
#include <cmath>
#include <memory>

namespace libretrodroid {


Audio::Audio(int32_t sampleRate, double refreshRate, bool preferLowLatencyAudio) {
    LOGI("Audio initialization has been called with input sample rate %d", sampleRate);

    contentRefreshRate = refreshRate;
    inputSampleRate = sampleRate;
    audioLatencySettings = findBestLatencySettings(preferLowLatencyAudio);
    initializeStream();
}

bool Audio::initializeStream() {
    LOGI("Using low latency stream: %d", audioLatencySettings->useLowLatencyStream);

    int32_t audioBufferSize = computeAudioBufferSize();

    oboe::AudioStreamBuilder builder;
    builder.setChannelCount(2);
    builder.setDirection(oboe::Direction::Output);
    builder.setFormat(oboe::AudioFormat::I16);
    builder.setDataCallback(this);
    builder.setErrorCallback(this);

    // The stream runs at the phone's own rate, and the core's sound (GBA 65.8 kHz, Game Boy 32.9 kHz...) is converted
    // here, by the windowed-sinc StreamResampler. Leaving that conversion to Android sounded fine on some phones and
    // buzzed on others: their converter folded the treble of the Game Boy's square waves back down (heard on a
    // Realme 14, next to Pizza Boy). Straight-line interpolation, used before that, crackled everywhere.

    // No fixed callback size: Android then asks for sound in its own natural, even bursts. With a fixed size Oboe
    // puts an adapter in between that pulls unevenly, and the buffer ran short a few seconds into every game.
    if (audioLatencySettings->useLowLatencyStream) {
        builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
    }

    oboe::Result result = builder.openManagedStream(stream);
    if (result == oboe::Result::OK) {
        baseConversionFactor = (double) inputSampleRate / stream->getSampleRate();
        nominalBufferSamples = std::max<int32_t>(audioBufferSize, 256);
        baseBufferSamples = nominalBufferSamples;
        playedFrames = 0;
        lastGrowthFrame = 0;
        lastRaiseFrame = -1;
        smoothedFill = -1.0;
        streamSampleRate = stream->getSampleRate();
        refilling = false;
        trimPending = false;
        maxTempStereoFrames = std::max<int32_t>(nominalBufferSamples * 8, 16384);
        int32_t fifoCapacitySamples = std::max<int32_t>(nominalBufferSamples * 24, 65536);
        fifoBuffer = std::make_unique<oboe::FifoBuffer>(2, fifoCapacitySamples);
        temporaryAudioBuffer = std::make_unique<int16_t[]>(maxTempStereoFrames * 2);
        streamRateScratchBuffer = std::make_unique<int16_t[]>(maxTempStereoFrames * 2);
        wsolaStretcher.configure(stream->getSampleRate());
        streamResampler.configure(baseConversionFactor);
        LOGI("Sound converted from %d Hz to %d Hz by Arcadune", inputSampleRate, stream->getSampleRate());
        smoothingCoefficient = static_cast<float>(std::exp(-2.0 * M_PI * SMOOTHING_CUTOFF_HZ / inputSampleRate));
        configureHighPass(inputSampleRate);
        configureCapacitor(inputSampleRate);
        framesToSubmit = 0.0;
        errorIntegral = 0.0;
        ffResamplerPrimed = false;
        ffPrevL = 0.0f;
        ffPrevR = 0.0f;
        ffCurrL = 0.0f;
        ffCurrR = 0.0f;
        ffResamplePhase = 0.0;
        wasFastForwarding = false;
        latencyTuner = std::make_unique<oboe::LatencyTuner>(*stream);
        return true;
    } else {
        LOGE("Failed to create stream. Error: %s", oboe::convertToText(result));
        stream = nullptr;
        latencyTuner = nullptr;
        return false;
    }
}

std::unique_ptr<Audio::AudioLatencySettings> Audio::findBestLatencySettings(bool preferLowLatencyAudio) {
    if (oboe::AudioStreamBuilder::isAAudioRecommended() && preferLowLatencyAudio) {
        return std::make_unique<AudioLatencySettings>(LOW_LATENCY_SETTINGS);
    } else {
        return std::make_unique<AudioLatencySettings>(DEFAULT_LATENCY_SETTINGS);
    }
}

int32_t Audio::computeAudioBufferSize() {
    double maxLatency = computeMaximumLatency();
    LOGI("Average audio latency set to: %f ms", maxLatency * 0.5);
    double sampleRateDivisor = 500.0 / maxLatency;
    return roundToEven(inputSampleRate / sampleRateDivisor);
}

double Audio::computeMaximumLatency() const {
    double maxLatency = (audioLatencySettings->bufferSizeInVideoFrames / contentRefreshRate) * 1000;
    return std::max(maxLatency, 32.0);
}

void Audio::start() {
    startRequested = true;
    if (stream == nullptr)
        return;

    // Android can cut the stream off while the game is paused (the sound route changed: headphones or Bluetooth
    // connected, or a screen recorder started). Oboe only reports that for a running stream, so a paused one stayed
    // dead and every start after it failed: the game was silent until it was opened again. Open a new one instead.
    // Seen on a Galaxy A50s: start returned ErrorDisconnected once, ErrorIllegalArgument (the service had stopped
    // the stream) another time, so any failed start gets a new stream.
    oboe::Result result = stream->requestStart();
    if (result != oboe::Result::OK || stream->getState() == oboe::StreamState::Disconnected) {
        LOGI("Sound stream could not start (%s), opening a new one", oboe::convertToText(result));
        stream->close();
        if (initializeStream() && stream != nullptr) {
            stream->requestStart();
        }
    }
}

void Audio::stop() {
    startRequested = false;
    if (stream != nullptr)
        stream->requestStop();
}

void Audio::write(const int16_t *data, size_t frames) {
    fifoBuffer->write(data, frames * 2);
}

void Audio::setPlaybackSpeed(const double newPlaybackSpeed) {
    playbackSpeed.store(newPlaybackSpeed, std::memory_order_relaxed);
}

// FILTER_SMOOTH: the same gentle low-pass mGBA applies with its "Smooth sound" filter at its default strength (a
// one-pole filter around 5 kHz) plus a 20 Hz high-pass, for cores that play a stepped sound with no filter of their own.
// FILTER_GAME_BOY / FILTER_GAME_BOY_COLOR: the console's output capacitor (see configureCapacitor).
void Audio::setFilter(int mode) {
    if (mode != filterMode.load(std::memory_order_relaxed)) {
        static const char* names[] = { "off", "smooth", "Game Boy capacitor", "Game Boy Color capacitor" };
        LOGI("Sound filter %s", names[std::clamp(mode, FILTER_OFF, FILTER_GAME_BOY_COLOR)]);
    }
    filterMode.store(mode, std::memory_order_relaxed);
}

void Audio::smooth(int16_t* frames, int32_t count) {
    const float a = smoothingCoefficient;
    for (int32_t i = 0; i < count; i++) {
        float left = highPass(highPassLeft, frames[i * 2]);
        float right = highPass(highPassRight, frames[i * 2 + 1]);
        smoothedLeft = a * smoothedLeft + (1.0f - a) * left;
        smoothedRight = a * smoothedRight + (1.0f - a) * right;
        frames[i * 2] = static_cast<int16_t>(std::clamp(smoothedLeft, -32768.0f, 32767.0f));
        frames[i * 2 + 1] = static_cast<int16_t>(std::clamp(smoothedRight, -32768.0f, 32767.0f));
    }
}

// Part of FILTER_SMOOTH: a 20 Hz high-pass (2nd-order Butterworth) that removes slow level drift and leaves the music.
void Audio::configureHighPass(int32_t sampleRate) {
    const double w = 2.0 * M_PI * HIGH_PASS_CUTOFF_HZ / sampleRate;
    const double cosW = std::cos(w);
    const double alpha = std::sin(w) / (2.0 * M_SQRT1_2);
    const double a0 = 1.0 + alpha;
    highPassB0 = static_cast<float>((1.0 + cosW) / 2.0 / a0);
    highPassB1 = static_cast<float>(-(1.0 + cosW) / a0);
    highPassB2 = highPassB0;
    highPassA1 = static_cast<float>(-2.0 * cosW / a0);
    highPassA2 = static_cast<float>((1.0 - alpha) / a0);
    highPassLeft = {};
    highPassRight = {};
}

// Every Game Boy has a capacitor on its sound output, and Gambatte leaves it out. Without it each new note makes the
// sound jump in level: a thump on every beat, heard on headphones as crackle and off-beats. This is a one-pole
// high-pass at 175 Hz, tuned against a Pizza Boy C recording of Dragon Warrior: Gambatte through it matches that
// recording within 1 dB from 160 Hz to 8 kHz, with the thumps gone (block-level jumps under 2.5% of the sound).
// Pan Docs' own Game Boy Color figure (near 700 Hz) thins out the bass notes, and the original Game Boy's (28 Hz)
// leaves most of the thumps in, so both consoles use this one.
void Audio::configureCapacitor(int32_t sampleRate) {
    constexpr double CUTOFF_HZ = 175.0;
    const float charge = static_cast<float>(std::exp(-2.0 * M_PI * CUTOFF_HZ / sampleRate));
    dmgCharge = charge;
    cgbCharge = charge;
    capacitorLeft = 0.0f;
    capacitorRight = 0.0f;
    configureGameBoyTone(sampleRate);
}

// After the capacitor, the Game Boy sound is shaped to the Pizza Boy C recording of Dragon Warrior the Reddit tester
// shared, which is the sound to match: a 245 Hz high-pass, a 24 dB dip at 185 Hz (Q 2) and 4.25 dB less treble above
// 1 kHz (that recording has very little bass). Fitted on the same notes, sample-aligned: 2.3 dB rms from that recording
// over the bands from 100 Hz to 12.5 kHz (4.9 dB before, 8.3 dB with the capacitor alone). The rest is how loud
// each emulator plays some notes, not something a filter should copy. Standard (RBJ cookbook) biquads.
void Audio::configureGameBoyTone(int32_t sampleRate) {
    auto set = [](ToneStage& stage, double b0, double b1, double b2, double a0, double a1, double a2) {
        stage = ToneStage();
        stage.b0 = b0 / a0;
        stage.b1 = b1 / a0;
        stage.b2 = b2 / a0;
        stage.a1 = a1 / a0;
        stage.a2 = a2 / a0;
    };
    {
        const double w = 2.0 * M_PI * 245.0 / sampleRate, c = std::cos(w), alpha = std::sin(w) / (2.0 * M_SQRT1_2);
        set(gameBoyTone[0], (1.0 + c) / 2.0, -(1.0 + c), (1.0 + c) / 2.0, 1.0 + alpha, -2.0 * c, 1.0 - alpha);
    }
    {
        const double a = std::pow(10.0, -24.0 / 40.0), w = 2.0 * M_PI * 185.0 / sampleRate, c = std::cos(w);
        const double alpha = std::sin(w) / (2.0 * 2.0);
        set(gameBoyTone[1], 1.0 + alpha * a, -2.0 * c, 1.0 - alpha * a, 1.0 + alpha / a, -2.0 * c, 1.0 - alpha / a);
    }
    {
        const double a = std::pow(10.0, -4.25 / 40.0), w = 2.0 * M_PI * 1000.0 / sampleRate, c = std::cos(w);
        const double sq = 2.0 * std::sqrt(a) * (std::sin(w) / 2.0 * M_SQRT2);
        set(gameBoyTone[2],
            a * ((a + 1.0) + (a - 1.0) * c + sq), -2.0 * a * ((a - 1.0) + (a + 1.0) * c), a * ((a + 1.0) + (a - 1.0) * c - sq),
            (a + 1.0) - (a - 1.0) * c + sq, 2.0 * ((a - 1.0) - (a + 1.0) * c), (a + 1.0) - (a - 1.0) * c - sq);
    }
    // Two all-pass stages at 1.9 kHz (Q 1.3) spread the square waves' harmonics in time without changing the tone. The
    // bass cut above leaves a sharp spike on every edge of a square wave, heard as a buzzy, crackly sound, and the Reddit
    // recording is much less spiky: its peaks are 6.1 dB over its average, against 9.4 dB with the stages above on the
    // same notes and 6.6 dB with these. On other Dragon Warrior passages they take 1.6 to 2.4 dB off the peaks.
    for (int i = 3; i < 5; i++) {
        const double w = 2.0 * M_PI * 1900.0 / sampleRate, c = std::cos(w), alpha = std::sin(w) / (2.0 * 1.3);
        set(gameBoyTone[i], 1.0 - alpha, -2.0 * c, 1.0 + alpha, 1.0 + alpha, -2.0 * c, 1.0 - alpha);
    }
    // A 5 kHz low-pass (4th-order Butterworth, two stages). The wave channel builds its sound from 32 flat steps per
    // cycle, and the emulator plays every step as a sharp jump: a bass line on it (Dragon Warrior's overworld theme)
    // carries a gritty, zipper-like buzz, about 40 sharp clicks a second, heard as crackle from the moment that music
    // starts. The console's analogue output rounds those steps off. This takes the clicks to about 9 a second on the
    // densest bars; chosen by ear on headphones over 8 kHz, a gentler 5 kHz slope, 4 kHz, 3 kHz and none.
    const double butterworthQ[2] = { 0.5412, 1.3066 };
    for (int i = 0; i < 2; i++) {
        const double w = 2.0 * M_PI * 5000.0 / sampleRate, c = std::cos(w), alpha = std::sin(w) / (2.0 * butterworthQ[i]);
        set(gameBoyTone[5 + i], (1.0 - c) / 2.0, 1.0 - c, (1.0 - c) / 2.0, 1.0 + alpha, -2.0 * c, 1.0 - alpha);
    }
}

double Audio::ToneStage::run(int channel, double x) {
    const double y = b0 * x + b1 * x1[channel] + b2 * x2[channel] - a1 * y1[channel] - a2 * y2[channel];
    x2[channel] = x1[channel];
    x1[channel] = x;
    y2[channel] = y1[channel];
    y1[channel] = y;
    return y;
}

void Audio::applyCapacitor(int16_t* frames, int32_t count, float charge) {
    for (int32_t i = 0; i < count; i++) {
        const float inLeft = frames[i * 2];
        const float inRight = frames[i * 2 + 1];
        const float outLeft = inLeft - capacitorLeft;
        const float outRight = inRight - capacitorRight;
        capacitorLeft = inLeft - outLeft * charge;
        capacitorRight = inRight - outRight * charge;
        double left = outLeft;
        double right = outRight;
        for (auto& stage : gameBoyTone) {
            left = stage.run(0, left);
            right = stage.run(1, right);
        }
        frames[i * 2] = static_cast<int16_t>(std::clamp(left, -32768.0, 32767.0));
        frames[i * 2 + 1] = static_cast<int16_t>(std::clamp(right, -32768.0, 32767.0));
    }
}

float Audio::highPass(BiquadState& state, float x) const {
    float y = highPassB0 * x + highPassB1 * state.x1 + highPassB2 * state.x2 - highPassA1 * state.y1 - highPassA2 * state.y2;
    state.x2 = state.x1;
    state.x1 = x;
    state.y2 = state.y1;
    state.y1 = y;
    return y;
}

void Audio::setFastForwardAudioMode(int mode) {
    int clamped = std::clamp<int>(mode, FF_AUDIO_KEEP_PITCH, FF_AUDIO_MUTE);
    fastForwardAudioMode.store(clamped, std::memory_order_relaxed);
}

oboe::DataCallbackResult Audio::onAudioReady(oboe::AudioStream *oboeStream, void *audioData, int32_t numFrames) {
    auto outputArray = reinterpret_cast<int16_t *>(audioData);
    if (numFrames <= 0 || fifoBuffer == nullptr) {
        return oboe::DataCallbackResult::Continue;
    }

    const double speed = playbackSpeed.load(std::memory_order_relaxed);
    const int mode = fastForwardAudioMode.load(std::memory_order_relaxed);

    if (speed <= 1.01) {
        if (wasFastForwarding) {
            ffResamplerPrimed = false;
            ffResamplePhase = 0.0;
            framesToSubmit = 0.0;
            errorIntegral = 0.0;
            smoothedFill = -1.0;

            int32_t targetSamples = nominalBufferSamples / 2;
            while (static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) > targetSamples + 2) {
                int32_t excessStereoFrames =
                    (static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) - targetSamples) / 2;
                int32_t chunkFrames = std::min<int32_t>(excessStereoFrames, maxTempStereoFrames);
                if (chunkFrames <= 0) break;
                fifoBuffer->readNow(temporaryAudioBuffer.get(), chunkFrames * 2);
            }

            // If fifoBuffer was just drained by KEEP_PITCH mode, bridge the 1-VSYNC refill gap
            // seamlessly from wsolaStretcher's 1.0x output queue before resetting it.
            int32_t availSamples = static_cast<int32_t>(fifoBuffer->getFullFramesAvailable());
            int32_t neededSamples = std::max<int32_t>(2, static_cast<int32_t>(numFrames * baseConversionFactor * 2));
            if (availSamples < neededSamples && wsolaStretcher.bufferedOutputFrames() > 0) {
                int32_t bridged = wsolaStretcher.drainSmoothToNormal(outputArray, numFrames);
                if (bridged < numFrames) {
                    std::fill_n(outputArray + bridged * 2, (numFrames - bridged) * 2, int16_t{0});
                }
                if (wsolaStretcher.bufferedOutputFrames() == 0) {
                    wsolaStretcher.reset();
                    wasFastForwarding = false;
                }
                latencyTuner->tune();
                return oboe::DataCallbackResult::Continue;
            }

            wsolaStretcher.reset();
            streamResampler.reset();
            wasFastForwarding = false;
        }

        // After running dry the sound stays silent until the buffer is back at its working level, and only then fades
        // back in. Catching up by playing slower instead lowered the pitch for up to a minute (0.5% after one stall).
        if (refilling) {
            if (static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) < nominalBufferSamples / 2) {
                std::fill_n(outputArray, numFrames * 2, int16_t{0});
                lastOutputLeft = 0;
                lastOutputRight = 0;
                playedFrames += numFrames;
                latencyTuner->tune();
                return oboe::DataCallbackResult::Continue;
            }
            refilling = false;
            errorIntegral = 0.0;
            smoothedFill = -1.0;
            framesToSubmit = 0.0;
        }

        double dynamicBufferFactor = computeDynamicBufferConversionFactor(0.001 * numFrames);
        double finalConversionFactor = baseConversionFactor * dynamicBufferFactor * speed;
        // Far more sound than needed (the game catching up after a stall): skip the extra under a short fade, as when
        // the buffer is made smaller, instead of playing fast, and sharp, for half a minute to use it up.
        if (!trimPending && !fadingOut && smoothedFill > nominalBufferSamples * OVERFILL_TRIM_RATIO) {
            trimPending = true;
        }

        // When using low-latency stream, numFrames is very low (~100) and the dynamic buffer scaling doesn't work with rounding.
        // By keeping track of the "fractional" frames we can keep the error smaller.
        framesToSubmit += numFrames * finalConversionFactor;
        // Android now and then asks for just a few samples between its usual bursts. Always take at least one frame,
        // so the sound keeps moving; the fractional count above evens it out over the next callbacks.
        int32_t currentFramesToSubmit = std::clamp<int32_t>(
            static_cast<int32_t>(std::lround(framesToSubmit)),
            1,
            maxTempStereoFrames
        );
        framesToSubmit -= currentFramesToSubmit;

        // When the game is a moment late (a slow frame, the game starting) the buffer can hold less than this
        // callback needs. The missing part used to be filled with silence, a sudden drop that clicks. Instead the
        // sound that is there is played a little slower for this one callback, and the buffer controller catches up
        // over the next ones. With nothing at all to play, the last sample fades out instead of stopping dead.
        int32_t availableFrames = static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) / 2;
        const int32_t wantedFrames = currentFramesToSubmit;
        if (currentFramesToSubmit > availableFrames) {
            currentFramesToSubmit = std::max<int32_t>(availableFrames, 0);
        }
        playedFrames += numFrames;
        shrinkBufferWhenSteady(oboeStream->getSampleRate());

        // Running dry means the buffer could not give this callback what it needed, and what it could give is too
        // little to stretch over the callback. A callback that only asked for a few frames, and got them, has not run
        // dry: treating it so cut the sound for an instant every second or so, a regular click (Android asks for a
        // handful of samples between its 27 ms bursts, about once a second on a Galaxy A50s).
        const bool ranDry = currentFramesToSubmit < wantedFrames && currentFramesToSubmit < MIN_STRETCH_FRAMES;

        if (!ranDry && !fadingOut && !trimPending) {
            fifoBuffer->readNow(temporaryAudioBuffer.get(), currentFramesToSubmit * 2);
            switch (filterMode.load(std::memory_order_relaxed)) {
                case FILTER_SMOOTH:
                    smooth(temporaryAudioBuffer.get(), currentFramesToSubmit);
                    break;
                case FILTER_GAME_BOY:
                    applyCapacitor(temporaryAudioBuffer.get(), currentFramesToSubmit, dmgCharge);
                    break;
                case FILTER_GAME_BOY_COLOR:
                    applyCapacitor(temporaryAudioBuffer.get(), currentFramesToSubmit, cgbCharge);
                    break;
                default:
                    break;
            }
            // The exact rate, so the speed stays the same from one callback to the next; a callback that got less than it
            // asked for is stretched instead (step 0).
            const double resampleStep = currentFramesToSubmit < wantedFrames ? 0.0 : finalConversionFactor;
            streamResampler.resample(temporaryAudioBuffer.get(), currentFramesToSubmit, outputArray, numFrames, resampleStep);
            // Back after running dry: fade the sound in rather than starting it at full level.
            for (int32_t k = 0; k < numFrames && dropoutGain < 1.0f; k++) {
                dropoutGain = std::min(1.0f, dropoutGain + DROPOUT_FADE_STEP);
                outputArray[k * 2] = static_cast<int16_t>(outputArray[k * 2] * dropoutGain);
                outputArray[k * 2 + 1] = static_cast<int16_t>(outputArray[k * 2 + 1] * dropoutGain);
            }
        } else {
            // Nothing to play (the game fell behind for a moment). The last sound is held and faded out over about
            // 5 ms, carried across callbacks, and then faded back in once the buffer has refilled. The old fade lasted
            // one callback, a fraction of a millisecond on a low-latency stream: as sharp as a cut, a click each time.
            // The same short fade also covers trimming a buffer that was made smaller (see shrinkBufferWhenSteady).
            if (!fadingOut && dropoutGain > 0.0f) {
                fadingOut = true;
                heldLeft = lastOutputLeft;
                heldRight = lastOutputRight;
                if (ranDry) {
                    // Only a real dropout grows the buffer: the sound is silent until it has refilled anyway. Growing
                    // it while the sound plays made the buffer controller fill it by playing slower, up to 0.9% flat
                    // for a minute.
                    growBufferAfterUnderrun(oboeStream->getSampleRate());
                    dropoutCount++;
                    LOGI("Sound buffer empty, faded out (%d times this game)", dropoutCount.load());
                }
            }
            for (int32_t k = 0; k < numFrames; k++) {
                dropoutGain = std::max(0.0f, dropoutGain - DROPOUT_FADE_STEP);
                outputArray[k * 2] = static_cast<int16_t>(heldLeft * dropoutGain);
                outputArray[k * 2 + 1] = static_cast<int16_t>(heldRight * dropoutGain);
            }
            if (dropoutGain <= 0.0f) {
                fadingOut = false;
                refilling = true;
                if (trimPending) {
                    trimPending = false;
                    int32_t excessSamples =
                        static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) - nominalBufferSamples / 2;
                    while (excessSamples >= 2) {
                        int32_t chunkFrames = std::min<int32_t>(excessSamples / 2, maxTempStereoFrames);
                        fifoBuffer->readNow(temporaryAudioBuffer.get(), chunkFrames * 2);
                        excessSamples -= chunkFrames * 2;
                    }
                }
            }
            streamResampler.reset();
        }
        lastOutputLeft = outputArray[(numFrames - 1) * 2];
        lastOutputRight = outputArray[(numFrames - 1) * 2 + 1];
    } else {
        wasFastForwarding = true;
        if (mode != lastFastForwardMode) {
            wsolaStretcher.reset();
            ffResamplerPrimed = false;
            ffResamplePhase = 0.0;
            framesToSubmit = 0.0;
            lastFastForwardMode = mode;
        }

        if (mode == FF_AUDIO_MUTE) {
            int32_t availStereoFrames = static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) / 2;
            while (availStereoFrames > 0) {
                int32_t chunkFrames = std::min<int32_t>(availStereoFrames, maxTempStereoFrames);
                fifoBuffer->readNow(temporaryAudioBuffer.get(), chunkFrames * 2);
                availStereoFrames -= chunkFrames;
            }
            std::fill_n(outputArray, numFrames * 2, int16_t{0});
        } else if (mode == FF_AUDIO_CLASSIC) {
            double dynamicBufferFactor = computeDynamicBufferConversionFactor(0.001 * numFrames);
            double finalConversionFactor = baseConversionFactor * dynamicBufferFactor * speed;
            framesToSubmit += numFrames * finalConversionFactor;
            int32_t wantedFrames = static_cast<int32_t>(std::lround(framesToSubmit));
            framesToSubmit -= wantedFrames;

            int32_t availStereoFrames = static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) / 2;
            int32_t boundedFrames = availStereoFrames > 0 ? std::min(wantedFrames, availStereoFrames) : 0;
            int32_t currentFramesToSubmit = std::clamp<int32_t>(boundedFrames, 0, maxTempStereoFrames);

            if (currentFramesToSubmit > 0) {
                fifoBuffer->readNow(temporaryAudioBuffer.get(), currentFramesToSubmit * 2);
                resampler.resample(temporaryAudioBuffer.get(), currentFramesToSubmit, outputArray, numFrames);
            } else {
                std::fill_n(outputArray, numFrames * 2, int16_t{0});
            }
        } else {
            // FF_AUDIO_KEEP_PITCH: continuously resample core audio to stream sample rate at
            // phase-continuous 1.0x pitch across callbacks, then compress time in WSOLA/TDHS.
            const double step = std::max(baseConversionFactor, 0.05);
            int32_t availStereoFrames = static_cast<int32_t>(fifoBuffer->getFullFramesAvailable()) / 2;
            int32_t maxInputForScratch = static_cast<int32_t>(
                std::floor((maxTempStereoFrames - 4) * step)
            );
            int32_t readLimit = std::max<int32_t>(1, std::min(maxTempStereoFrames, maxInputForScratch));
            int32_t readStereoFrames = std::clamp<int32_t>(availStereoFrames, 0, readLimit);
            int32_t streamInFrames = 0;

            if (readStereoFrames > 0) {
                int32_t actualReadSamples = fifoBuffer->read(temporaryAudioBuffer.get(), readStereoFrames * 2);
                int32_t actualFrames = actualReadSamples / 2;
                const int16_t* src = temporaryAudioBuffer.get();
                int16_t* dst = streamRateScratchBuffer.get();

                for (int32_t i = 0; i < actualFrames; ++i) {
                    const float nextL = static_cast<float>(src[i * 2]);
                    const float nextR = static_cast<float>(src[i * 2 + 1]);
                    if (!ffResamplerPrimed) {
                        ffPrevL = nextL;
                        ffPrevR = nextR;
                        ffCurrL = nextL;
                        ffCurrR = nextR;
                        ffResamplePhase = 0.0;
                        ffResamplerPrimed = true;
                    } else {
                        ffPrevL = ffCurrL;
                        ffPrevR = ffCurrR;
                        ffCurrL = nextL;
                        ffCurrR = nextR;
                        ffResamplePhase -= 1.0;
                    }

                    while (ffResamplePhase < 1.0 && streamInFrames < maxTempStereoFrames) {
                        const float t = static_cast<float>(std::clamp(ffResamplePhase, 0.0, 1.0));
                        const float outL = ffPrevL + t * (ffCurrL - ffPrevL);
                        const float outR = ffPrevR + t * (ffCurrR - ffPrevR);
                        dst[streamInFrames * 2] = static_cast<int16_t>(
                            std::clamp<int32_t>(static_cast<int32_t>(std::lrintf(outL)), -32768, 32767)
                        );
                        dst[streamInFrames * 2 + 1] = static_cast<int16_t>(
                            std::clamp<int32_t>(static_cast<int32_t>(std::lrintf(outR)), -32768, 32767)
                        );
                        streamInFrames++;
                        ffResamplePhase += step;
                    }
                }
            }

            wsolaStretcher.process(
                streamRateScratchBuffer.get(),
                streamInFrames,
                outputArray,
                numFrames,
                speed
            );
        }
    }

    latencyTuner->tune();

    return oboe::DataCallbackResult::Continue;
}

// To prevent audio buffer overruns or underruns we set up a PI controller. The idea is to run the
// audio slower when the buffer is empty and faster when it's full.
double Audio::computeDynamicBufferConversionFactor(double dt) {
    double framesCapacityInBuffer = nominalBufferSamples > 0
        ? static_cast<double>(nominalBufferSamples)
        : static_cast<double>(fifoBuffer->getBufferCapacityInFrames());
    // The game hands over its sound in bursts and Android takes it in bursts (up to 27 ms at a time), so the buffer's
    // level swings by some 50 ms all the time. Steering by that swing changed the playback speed, and so the pitch, by
    // up to 0.3% many times a second: a held note wobbled 20 to 50 times more than in Pizza Boy, heard as a rough,
    // crackly sound. Only the level averaged over a couple of seconds is steered by now, which keeps the speed steady.
    const double fill = fifoBuffer->getFullFramesAvailable();
    const double seconds = dt * 1000.0 / streamSampleRate;
    if (smoothedFill < 0.0) {
        smoothedFill = fill;
    } else {
        smoothedFill += (fill - smoothedFill) * std::min(1.0, seconds / FILL_SMOOTHING_SECONDS);
    }
    double framesAvailableInBuffer = smoothedFill;

    // Error is the normalized distance to half buffer utilization, kept to [-1.0, 1.0]. The buffer can hold many times
    // its target after a stall (the game catches up on missed frames), which made the error as large as -47. Summed
    // into the integral, that wound it up so far that the speed stayed 2% fast (a third of a semitone sharp) for
    // minutes after the buffer was back to normal: the buffer ran dry every second or two, a crackle that only
    // restarting the game cured (Golden Sun after a battle or a new area, in 1.1.6). The integral is kept to what it
    // can use, too, so it can never build up more than it can undo.
    double errorMeasure = std::clamp(
        (framesCapacityInBuffer - 2.0 * framesAvailableInBuffer) / framesCapacityInBuffer, -1.0, 1.0);

    errorIntegral = std::clamp(errorIntegral + errorMeasure * dt, -maxi / ki, maxi / ki);

    // Wikipedia states that human ear resolution is around 3.6 Hz within the octave of 1000–2000 Hz.
    // This changes continuously, so we should try to keep it a very low value.
    double proportionalAdjustment = std::clamp(kp * errorMeasure, -maxp, maxp);

    // Ki is a lot lower, so it's safe if it exceeds the ear threshold. Hopefully convergence will
    // be slow enough to be not perceptible. We need to battle test this value.
    double integralAdjustment = std::clamp(ki * errorIntegral, -maxi, maxi);

    double finalAdjustment = proportionalAdjustment + integralAdjustment;

    LOGD("Audio speed adjustments (p: %f) (i: %f)", proportionalAdjustment, integralAdjustment);

    return 1.0 - (finalAdjustment);
}

// Some phones fall behind for a moment now and then (the system moves the game to a slower core, or is busy), and
// the buffer runs dry: a crackle. A bigger buffer rides that out, but costs every other phone extra delay. So the
// buffer starts at its normal size and only grows, by half each time, on a phone where it really runs dry during
// play. The first seconds are ignored, since the buffer is always still filling while the game starts.
void Audio::growBufferAfterUnderrun(int32_t streamSampleRate) {
    if (playedFrames < static_cast<int64_t>(streamSampleRate) * UNDERRUN_GRACE_SECONDS) return;
    int32_t maxSamples = baseBufferSamples * MAX_BUFFER_GROWTH;
    if (nominalBufferSamples >= maxSamples) return;
    // One stall makes several callbacks in a row come up short: that is one reason to grow, not one per callback
    // (a single stall used to raise the buffer to its limit at once).
    if (lastRaiseFrame >= 0 && playedFrames - lastRaiseFrame < static_cast<int64_t>(streamSampleRate)) return;
    lastRaiseFrame = playedFrames;
    nominalBufferSamples = std::min(roundToEven(nominalBufferSamples * 3 / 2), maxSamples);
    lastGrowthFrame = playedFrames;
    LOGI("Sound buffer ran dry, raising it to %d samples", nominalBufferSamples);
}

// A phone can stutter for a while (just after an app update Android is still optimising the app, or the game is
// loading) and be fine afterwards. After a minute without running dry the buffer steps back towards its normal size,
// so the extra delay does not last the whole session.
void Audio::shrinkBufferWhenSteady(int32_t streamSampleRate) {
    if (nominalBufferSamples <= baseBufferSamples) return;
    if (playedFrames - lastGrowthFrame < static_cast<int64_t>(streamSampleRate) * STEADY_SECONDS_BEFORE_SHRINK) return;
    nominalBufferSamples = std::max(roundToEven(nominalBufferSamples * 2 / 3), baseBufferSamples);
    lastGrowthFrame = playedFrames;
    // The sound that is now extra is skipped under a short fade, rather than played faster (and higher) until it is gone.
    trimPending = true;
    LOGI("Sound steady again, lowering the buffer to %d samples", nominalBufferSamples);
}

int32_t Audio::roundToEven(int32_t x) {
    return (x / 2) * 2;
}

void Audio::onErrorAfterClose(oboe::AudioStream* oldStream, oboe::Result result) {
    AudioStreamErrorCallback::onErrorAfterClose(oldStream, result);
    LOGI("Stream error in oboe::onErrorAfterClose %s", oboe::convertToText(result));

    if (result != oboe::Result::ErrorDisconnected)
        return;

    initializeStream();
    if (startRequested) {
        start();
    }
}

} //namespace libretrodroid
