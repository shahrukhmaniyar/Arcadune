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

#include "streamresampler.h"

#include <algorithm>
#include <cmath>

namespace libretrodroid {

namespace {
constexpr double PI = 3.14159265358979323846;
// Just under the Nyquist frequency, so the speed correction (well under 1%) never folds treble back down.
constexpr double CUTOFF = 0.94;

double blackmanHarris(double x, double width) {
    // x in [-width / 2, width / 2]
    double n = (x / width) + 0.5;
    if (n < 0.0 || n > 1.0) return 0.0;
    return 0.35875 - 0.48829 * std::cos(2 * PI * n) + 0.14128 * std::cos(4 * PI * n) - 0.01168 * std::cos(6 * PI * n);
}

double sinc(double x) {
    if (std::abs(x) < 1e-9) return 1.0;
    return std::sin(PI * x) / (PI * x);
}
} // namespace

StreamResampler::StreamResampler() : table((PHASES + 1) * TAPS) {
    for (int32_t phase = 0; phase <= PHASES; phase++) {
        double fraction = static_cast<double>(phase) / PHASES;
        double sum = 0.0;
        for (int32_t tap = 0; tap < TAPS; tap++) {
            // Taps sit at input offsets -HALF_TAPS + 1 .. HALF_TAPS around the position's floor.
            double distance = (tap - HALF_TAPS + 1) - fraction;
            double value = CUTOFF * sinc(CUTOFF * distance) * blackmanHarris(distance, TAPS);
            table[phase * TAPS + tap] = static_cast<float>(value);
            sum += value;
        }
        // Unity gain at every position, so the volume never ripples.
        for (int32_t tap = 0; tap < TAPS; tap++) {
            table[phase * TAPS + tap] = static_cast<float>(table[phase * TAPS + tap] / sum);
        }
    }
    // Enough for the largest chunk the audio callback hands over, so the audio thread never allocates.
    buffer.reserve(static_cast<size_t>(TAPS + 32768) * 2);
    reset();
}

void StreamResampler::reset() {
    historyFrames = TAPS;
    buffer.assign(static_cast<size_t>(historyFrames) * 2, 0.0f);
}

void StreamResampler::resample(const int16_t* source, int32_t inputFrames, int16_t* sink, int32_t sinkFrames) {
    if (sinkFrames <= 0) return;
    if (inputFrames <= 0) {
        std::fill_n(sink, sinkFrames * 2, int16_t { 0 });
        return;
    }

    buffer.resize(static_cast<size_t>(historyFrames + inputFrames) * 2);
    for (int32_t i = 0; i < inputFrames * 2; i++) {
        buffer[historyFrames * 2 + i] = static_cast<float>(source[i]);
    }

    // Output k sits at input position k * step of this chunk, read HALF_TAPS frames late so the filter can look
    // ahead into this chunk and back into the history.
    const double step = static_cast<double>(inputFrames) / sinkFrames;
    const double origin = historyFrames - HALF_TAPS;
    const float* frames = buffer.data();

    for (int32_t k = 0; k < sinkFrames; k++) {
        double position = origin + k * step;
        auto base = static_cast<int32_t>(std::floor(position));
        double fraction = position - base;
        auto phase = static_cast<int32_t>(std::lround(fraction * PHASES));
        const float* coefficients = &table[phase * TAPS];
        const float* first = frames + static_cast<size_t>(base - HALF_TAPS + 1) * 2;

        float left = 0.0f;
        float right = 0.0f;
        for (int32_t tap = 0; tap < TAPS; tap++) {
            left += first[tap * 2] * coefficients[tap];
            right += first[tap * 2 + 1] * coefficients[tap];
        }
        sink[k * 2] = static_cast<int16_t>(std::clamp<int32_t>(std::lrintf(left), -32768, 32767));
        sink[k * 2 + 1] = static_cast<int16_t>(std::clamp<int32_t>(std::lrintf(right), -32768, 32767));
    }

    // Keep the last TAPS frames for the next chunk.
    int32_t total = historyFrames + inputFrames;
    std::copy(buffer.begin() + static_cast<size_t>(total - TAPS) * 2, buffer.begin() + static_cast<size_t>(total) * 2,
              buffer.begin());
    historyFrames = TAPS;
    buffer.resize(static_cast<size_t>(historyFrames) * 2);
}

} // namespace libretrodroid
