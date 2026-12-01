/*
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

#ifndef LIBRETRODROID_STREAMRESAMPLER_H
#define LIBRETRODROID_STREAMRESAMPLER_H

#include <cstdint>
#include <vector>

#include "resampler.h"

namespace libretrodroid {

/**
 * A windowed-sinc resampler for a continuous stream that is handed over in chunks.
 *
 * The audio is played at the core's own rate, so this only has to apply the small speed correction that keeps the
 * buffer half full (a fraction of a percent). Straight-line interpolation did that by blurring the treble by a
 * different amount on every sample, which swept the sound between clear and dull tens of times a second: on the
 * square waves of the Game Boy and GBA that was heard as a rough, crackly edge. This keeps the treble intact.
 *
 * It keeps the last input frames of each chunk, so the filter runs across chunk boundaries without a seam; the price
 * is a fixed delay of [HALF_TAPS] input frames.
 */
class StreamResampler : public Resampler {
public:
    StreamResampler();
    ~StreamResampler() override = default;

    void resample(const int16_t* source, int32_t inputFrames, int16_t* sink, int32_t sinkFrames) override;
    void reset();

    static constexpr int32_t HALF_TAPS = 16;

private:
    static constexpr int32_t TAPS = HALF_TAPS * 2;
    static constexpr int32_t PHASES = 512;

    // [PHASES + 1][TAPS] filter coefficients for fractional positions 0 .. 1.
    std::vector<float> table;
    // Stereo frames: the history kept from the previous chunk, then the current chunk.
    std::vector<float> buffer;
    int32_t historyFrames = 0;
};

} // namespace libretrodroid

#endif // LIBRETRODROID_STREAMRESAMPLER_H
