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

#ifndef LIBRETRODROID_AUDIO_H
#define LIBRETRODROID_AUDIO_H

#include <array>
#include <atomic>
#include <unistd.h>
#include <oboe/Oboe.h>
#include <oboe/FifoBuffer.h>

#include "resamplers/linearresampler.h"
#include "resamplers/streamresampler.h"
#include "resamplers/wsolastretcher.h"

namespace libretrodroid {

class Audio: public oboe::AudioStreamDataCallback, oboe::AudioStreamErrorCallback {
public:
    enum FastForwardAudioMode {
        FF_AUDIO_KEEP_PITCH = 0,
        FF_AUDIO_CLASSIC = 1,
        FF_AUDIO_MUTE = 2,
    };

private:
    struct AudioLatencySettings {
        unsigned bufferSizeInVideoFrames;
        bool useLowLatencyStream;
    };

    // Both use Android's low-latency sound path. The normal path kept about 190 ms of sound inside Android on a
    // Galaxy A50s (13 ms on the low-latency path) and asked for it in uneven chunks of up to 25 ms: SNES games had a
    // quarter of a second of delay, heard by the Reddit tester as late, off-beat sound. The setting only picks how
    // much sound Arcadune keeps in reserve (half of these frames).
    const AudioLatencySettings DEFAULT_LATENCY_SETTINGS { 8, true };
    const AudioLatencySettings LOW_LATENCY_SETTINGS { 4, true };

    // Below this many frames a short buffer is faded out rather than stretched over a whole callback.
    static constexpr int32_t MIN_STRETCH_FRAMES = 8;
    // The buffer may grow to this many times its normal size on a phone where it keeps running dry. Up to 4 times
    // made the delay reach half a second (with the normal sound path) after a few stalls.
    static constexpr int32_t MAX_BUFFER_GROWTH = 2;
    // A game's first seconds (loading, the first frames) often stall once; that is not a reason to grow the buffer,
    // which costs delay and, while it refills, pitch (see maxi).
    static constexpr int32_t UNDERRUN_GRACE_SECONDS = 10;
    static constexpr int32_t STEADY_SECONDS_BEFORE_SHRINK = 60;

public:
    Audio(int32_t sampleRate, double refreshRate, bool preferLowLatencyAudio);
    ~Audio() override = default;

    void start();
    void stop();

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *oboeStream,
        void *audioData,
        int32_t numFrames
    ) override;

    void onErrorAfterClose(oboe::AudioStream *oldStream, oboe::Result result) override;

public:
    void write(const int16_t *data, size_t frames);
    void setPlaybackSpeed(const double newPlaybackSpeed);
    void setFastForwardAudioMode(int mode);
    void setFilter(int mode);

    // Sound filters a game can ask for (see setFilter).
    static constexpr int FILTER_OFF = 0;
    static constexpr int FILTER_SMOOTH = 1;
    static constexpr int FILTER_GAME_BOY = 2;
    static constexpr int FILTER_GAME_BOY_COLOR = 3;

private:
    static int32_t roundToEven(int32_t x);
    void growBufferAfterUnderrun(int32_t streamSampleRate);
    void shrinkBufferWhenSteady(int32_t streamSampleRate);
    double computeDynamicBufferConversionFactor(double dt);
    int32_t computeAudioBufferSize();
    bool initializeStream();
    std::unique_ptr<Audio::AudioLatencySettings> findBestLatencySettings(bool preferLowLatencyAudio);
    double computeMaximumLatency() const;

private:
    const double kp = 0.002;
    const double ki = 0.000005;
    const double maxp = 0.003;
    // The slow correction changes the pitch by as much as it changes the speed. At 2% it was heard: Dragon Warrior played
    // 0.9% flat (a sixth of a semitone) for a minute after the buffer grew. 0.6% still covers the gap between the
    // display's and the console's frame rates (about 0.5%) and stays under 11 cents.
    const double maxi = 0.006;

    LinearResampler resampler;
    StreamResampler streamResampler;
    int16_t lastOutputLeft = 0;
    int16_t lastOutputRight = 0;

    // When the buffer runs dry the sound is faded out and back in over a few milliseconds, never cut: a cut is a click.
    static constexpr float DROPOUT_FADE_STEP = 1.0f / 240.0f;
    float dropoutGain = 1.0f;
    bool fadingOut = false;
    float heldLeft = 0.0f;
    float heldRight = 0.0f;
    // Read by the app to spot a game the phone cannot run at full speed (see getDropoutCount).
    std::atomic<int32_t> dropoutCount { 0 };
    // Silent after a dropout until the buffer is back at half its size (see onAudioReady).
    bool refilling = false;
    // The buffer was made smaller: skip the extra sound at the next fade (see shrinkBufferWhenSteady).
    bool trimPending = false;
    int64_t lastRaiseFrame = -1;
    // The buffer level the speed is steered by, averaged over about this long (see computeDynamicBufferConversionFactor).
    static constexpr double FILL_SMOOTHING_SECONDS = 2.0;
    double smoothedFill = -1.0;
    // Above this share of the buffer (1.6 times its target of half) the extra sound is skipped (see onAudioReady).
    static constexpr double OVERFILL_TRIM_RATIO = 0.8;
    double streamSampleRate = 48000.0;

    // Optional filter for cores that play their system's raw sound (see setFilter).
    std::atomic<int> filterMode { FILTER_OFF };
public:
    /** How many times the sound ran dry since the game started. */
    int32_t getDropoutCount() const { return dropoutCount.load(); }
private:
    float smoothingCoefficient = 0.0f;
    float smoothedLeft = 0.0f;
    float smoothedRight = 0.0f;
    void smooth(int16_t* frames, int32_t count);
    static constexpr double SMOOTHING_CUTOFF_HZ = 5300.0;

    // Part of FILTER_SMOOTH: a 20 Hz high-pass (see configureHighPass).
    struct BiquadState {
        float x1 = 0.0f;
        float x2 = 0.0f;
        float y1 = 0.0f;
        float y2 = 0.0f;
    };
    static constexpr double HIGH_PASS_CUTOFF_HZ = 20.0;
    float highPassB0 = 1.0f;
    float highPassB1 = 0.0f;
    float highPassB2 = 0.0f;
    float highPassA1 = 0.0f;
    float highPassA2 = 0.0f;
    BiquadState highPassLeft;
    BiquadState highPassRight;
    void configureHighPass(int32_t sampleRate);
    float highPass(BiquadState& state, float x) const;

    // The Game Boy's output capacitor, as Pan Docs gives it (see configureCapacitor).
    float dmgCharge = 1.0f;
    float cgbCharge = 1.0f;
    float capacitorLeft = 0.0f;
    float capacitorRight = 0.0f;
    void configureCapacitor(int32_t sampleRate);
    void applyCapacitor(int16_t* frames, int32_t count, float charge);

    // The Game Boy tone that follows the capacitor (see configureGameBoyTone): biquads run in double precision.
    struct ToneStage {
        double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
        double x1[2] = { 0.0, 0.0 }, x2[2] = { 0.0, 0.0 }, y1[2] = { 0.0, 0.0 }, y2[2] = { 0.0, 0.0 };
        double run(int channel, double x);
    };
    static constexpr int GAME_BOY_TONE_STAGES = 7;
    ToneStage gameBoyTone[GAME_BOY_TONE_STAGES];
    void configureGameBoyTone(int32_t sampleRate);
    WsolaStretcher wsolaStretcher;
    std::unique_ptr<oboe::FifoBuffer> fifoBuffer = nullptr;
    std::unique_ptr<int16_t[]> temporaryAudioBuffer = nullptr;
    std::unique_ptr<int16_t[]> streamRateScratchBuffer = nullptr;
    int32_t nominalBufferSamples = 0;
    int32_t baseBufferSamples = 0;
    int64_t playedFrames = 0;
    int64_t lastGrowthFrame = 0;
    int32_t maxTempStereoFrames = 0;

    oboe::ManagedStream stream = nullptr;
    std::unique_ptr<oboe::LatencyTuner> latencyTuner = nullptr;

    bool startRequested = false;
    int32_t inputSampleRate;
    double contentRefreshRate = 60.0;

    double baseConversionFactor = 1.0;

    double framesToSubmit = 0.0;
    double errorIntegral = 0.0;
    bool ffResamplerPrimed = false;
    float ffPrevL = 0.0f;
    float ffPrevR = 0.0f;
    float ffCurrL = 0.0f;
    float ffCurrR = 0.0f;
    double ffResamplePhase = 0.0;
    bool wasFastForwarding = false;
    int lastFastForwardMode = FF_AUDIO_KEEP_PITCH;

    std::atomic<double> playbackSpeed { 1.0 };
    std::atomic<int> fastForwardAudioMode { FF_AUDIO_KEEP_PITCH };

    std::unique_ptr<AudioLatencySettings> audioLatencySettings;
};

} // namespace libretrodroid

#endif //LIBRETRODROID_AUDIO_H
