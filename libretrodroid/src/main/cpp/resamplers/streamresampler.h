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
 * is a fixed delay of [LAG] input frames.
 *
 * Given the exact rate, it keeps its read position, fractions included, from one chunk to the next. Fitting each
 * chunk onto its callback instead (a whole number of input frames onto the frames Android asked for) changed the
 * speed with every callback, by about 0.1% on a normal one and up to 10% on the tiny ones Android asks for now and
 * then: held notes wobbled ten times more than in Pizza Boy, heard as a rough, crackly sound.
 */
class StreamResampler : public Resampler {
public:
    StreamResampler();
    // Sets up the filter for converting at [ratio] = input rate / output rate. Not for the audio thread.
    void configure(double ratio);
    ~StreamResampler() override = default;

    void resample(const int16_t* source, int32_t inputFrames, int16_t* sink, int32_t sinkFrames) override;
    // [step] is the exact number of input frames per output frame. With a step of 0 or less, or when the input handed
    // over has drifted more than MAX_DRIFT frames from what that step uses, the chunk is fitted onto the output.
    void resample(const int16_t* source, int32_t inputFrames, int16_t* sink, int32_t sinkFrames, double step);
    void reset();

    static constexpr int32_t HALF_TAPS = 32;

private:
    static constexpr int32_t TAPS = HALF_TAPS * 2;
    static constexpr int32_t PHASES = 512;
    // Input frames kept between chunks, how far behind the newest frame reading stays, and how far it may wander.
    static constexpr int32_t KEEP = TAPS + 8;
    static constexpr int32_t LAG = HALF_TAPS + 4;
    static constexpr double MAX_DRIFT = 3.0;

    // [PHASES + 1][TAPS] filter coefficients for fractional positions 0 .. 1.
    std::vector<float> table;
    // Stereo frames: the history kept from the previous chunk, then the current chunk.
    std::vector<float> buffer;
    int32_t historyFrames = 0;
    // Where the next output frame is read, in frames of [buffer].
    double readPosition = 0.0;
};

} // namespace libretrodroid

#endif // LIBRETRODROID_STREAMRESAMPLER_H
