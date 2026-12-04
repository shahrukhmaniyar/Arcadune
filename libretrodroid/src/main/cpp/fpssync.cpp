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

#include <algorithm>
#include <cmath>
#include "fpssync.h"
#include "log.h"

namespace libretrodroid {

unsigned FPSSync::advanceFrames() {
    if (useVSync) return advanceVSyncFrames();

    if (lastFrame == MIN_TIME) {
        start();
    }

    auto now = std::chrono::steady_clock::now();
    if (now - lastFrame > RESYNC_AFTER) {
        // Far behind: a pause or the app in the background, not a stall. Start counting again from now.
        lastFrame = now;
    }
    // Frames that are due but above the catch-up limit stay due (lastFrame only moves by what runs now), so they
    // are made up over the next steps instead of being dropped with their sound.
    long long frames = std::clamp<long long>((now - lastFrame) / sampleInterval, 1, MAX_CATCH_UP_FRAMES);
    lastFrame = lastFrame + sampleInterval * frames;

    return frames;
}

// With vsync the game runs one frame per screen refresh. When the phone misses refreshes (it was busy for a moment),
// those frames used to be lost, and with them their sound: the audio buffer ran dry and the sound crackled. Now the
// missed frames are run on the following refreshes instead, up to MAX_CATCH_UP_FRAMES at a time. A long gap (a
// pause, the app in the background) starts the count again rather than racing to catch up.
unsigned FPSSync::advanceVSyncFrames() {
    auto now = std::chrono::steady_clock::now();

    // Some phones (120 Hz screens that switch rate by themselves) tell the app 60 Hz but then draw at 120 Hz: one
    // frame a refresh ran the game twice as fast, with its sound overflowing. When the refreshes come much faster
    // than the screen rate the game was started with, the game is timed by the clock instead, as on a 90 or 120 Hz
    // screen. Coming slower (a busy phone) is handled by the catch-up below, so only too fast switches.
    if (windowStart == MIN_TIME) {
        windowStart = now;
        windowFrames = 0;
    } else if (++windowFrames >= MEASURE_FRAMES) {
        double seconds = std::chrono::duration<double>(now - windowStart).count();
        double measuredRate = seconds > 0 ? windowFrames / seconds : 0;
        windowStart = now;
        windowFrames = 0;
        if (measuredRate > screenRefreshRate * TOO_FAST_RATIO) {
            LOGI("Screen refreshes at %f Hz, not %f: timing the game by the clock", measuredRate, screenRefreshRate);
            useVSync = false;
            lastFrame = MIN_TIME;
            measuredScreenRate = measuredRate;
            return 1;
        }
    }

    if (nextVSync == MIN_TIME || now - nextVSync > RESYNC_AFTER || nextVSync - now > RESYNC_AFTER) {
        nextVSync = now + screenInterval;
        return 1;
    }

    long long frames = 1;
    if (now > nextVSync) {
        frames = std::min<long long>(1 + (now - nextVSync) / screenInterval, MAX_CATCH_UP_FRAMES);
    }
    nextVSync = nextVSync + screenInterval * frames;
    return static_cast<unsigned>(frames);
}

FPSSync::FPSSync(double contentRefreshRate, double screenRefreshRate) {
    this->contentRefreshRate = contentRefreshRate;
    this->screenRefreshRate = screenRefreshRate;
    // Game Boy, Game Boy Color and GBA games run at their own 59.73 fps, timed by the clock, not at the screen's rate:
    // run at a 60 Hz screen's rate they played everything about 0.5% fast and sharp (more on a screen a little over
    // 60 Hz), a pitch difference heard next to Pizza Boy, which plays them at the console's own pitch. The price is
    // one frame shown twice every few seconds, which these games hide well. Other systems keep vsync.
    const bool handheldTiming = std::abs(contentRefreshRate - HANDHELD_REFRESH_RATE) < 0.01;
    this->useVSync = !handheldTiming && std::abs(contentRefreshRate - screenRefreshRate) < FPS_TOLERANCE;
    this->sampleInterval = Duration(std::llround(1e9 / contentRefreshRate));
    this->screenInterval = Duration(std::llround(1e9 / screenRefreshRate));
    reset();
}

void FPSSync::start() {
    LOGI("Starting game with fps %f on a screen with refresh rate %f. Using vsync: %d", contentRefreshRate, screenRefreshRate, useVSync);
    lastFrame = std::chrono::steady_clock::now();
}

void FPSSync::reset() {
    lastFrame = MIN_TIME;
    nextVSync = MIN_TIME;
    windowStart = MIN_TIME;
    windowFrames = 0;
}

// With vsync the core runs at the screen's rate, not its own: a GBA game (59.73 fps) on a 60 Hz screen makes
// 0.45% more sound per second than its nominal sample rate. The audio has to expect that, or the buffer drifts and
// the speed correction has to work against it all the time (it was the other way round, a 0.9% error).
double FPSSync::getTimeStretchFactor() {
    return useVSync ? screenRefreshRate / contentRefreshRate : 1.0;
}

double FPSSync::consumeMeasuredScreenRate() {
    double rate = measuredScreenRate;
    measuredScreenRate = 0;
    return rate;
}

void FPSSync::wait() {
    if (useVSync) return;
    std::this_thread::sleep_until(lastFrame);
}

} //namespace libretrodroid
