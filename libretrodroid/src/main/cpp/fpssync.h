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

#ifndef LIBRETRODROID_FPSSYNC_H
#define LIBRETRODROID_FPSSYNC_H

#include <chrono>
#include <thread>

namespace libretrodroid {

typedef std::chrono::steady_clock::time_point TimePoint;
// Nanoseconds: in microseconds a 59.73 fps frame was rounded off, running the game (and its pitch) slightly off.
typedef std::chrono::duration<long long, std::nano> Duration;

class FPSSync {
public:
    FPSSync(double contentRefreshRate, double screenRefreshRate);
    ~FPSSync() { }

    void reset();
    unsigned advanceFrames();
    void wait();
    double getTimeStretchFactor();
    // The real screen rate once vsync was found to run too fast (see advanceVSyncFrames), once; 0 otherwise.
    double consumeMeasuredScreenRate();

    // How many frames one step may run to make up for a stall, in both timing modes.
    static constexpr unsigned MAX_CATCH_UP_FRAMES = 4;
private:
    // Further behind than this is a pause, not a stall: timing starts again instead of catching up.
    const Duration RESYNC_AFTER = std::chrono::milliseconds(250);
    unsigned advanceVSyncFrames();

    double screenRefreshRate;
    double contentRefreshRate;
    bool useVSync;
    const double FPS_TOLERANCE = 5;
    // The frame rate of the Game Boy, Game Boy Color and GBA (4194304 / 70224).
    static constexpr double HANDHELD_REFRESH_RATE = 59.7275;

    const TimePoint MIN_TIME = TimePoint::min();
    void start();

    TimePoint lastFrame = MIN_TIME;
    TimePoint nextVSync = MIN_TIME;

    // The real refresh rate, measured over MEASURE_FRAMES refreshes in vsync mode (see advanceVSyncFrames).
    static constexpr unsigned MEASURE_FRAMES = 120;
    static constexpr double TOO_FAST_RATIO = 1.3;
    TimePoint windowStart = MIN_TIME;
    unsigned windowFrames = 0;
    double measuredScreenRate = 0;
    Duration sampleInterval;
    Duration screenInterval;
};

}


#endif //LIBRETRODROID_FPSSYNC_H
