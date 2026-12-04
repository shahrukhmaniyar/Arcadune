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
// Just under the lower of the two Nyquist frequencies, so nothing folds back down as a buzz.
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
    // Enough for the largest chunk the audio callback hands over, so the audio thread never allocates.
    buffer.reserve(static_cast<size_t>(TAPS + 65536) * 2);
    configure(1.0);
}

// [ratio] is input rate / output rate. Going down in rate (GBA 65.8 kHz to a 48 kHz speaker) the filter must cut at
// the output's limit, or the treble above it folds back down as a buzz; going up, it cuts just under the input's.
void StreamResampler::configure(double ratio) {
    const double cutoff = CUTOFF * std::min(1.0, 1.0 / std::max(ratio, 1e-6));
    for (int32_t phase = 0; phase <= PHASES; phase++) {
        double fraction = static_cast<double>(phase) / PHASES;
        double sum = 0.0;
        for (int32_t tap = 0; tap < TAPS; tap++) {
            // Taps sit at input offsets -HALF_TAPS + 1 .. HALF_TAPS around the position's floor.
            double distance = (tap - HALF_TAPS + 1) - fraction;
            double value = cutoff * sinc(cutoff * distance) * blackmanHarris(distance, TAPS);
            table[phase * TAPS + tap] = static_cast<float>(value);
            sum += value;
        }
        // Unity gain at every position, so the volume never ripples.
        for (int32_t tap = 0; tap < TAPS; tap++) {
            table[phase * TAPS + tap] = static_cast<float>(table[phase * TAPS + tap] / sum);
        }
    }
    reset();
}

void StreamResampler::reset() {
    historyFrames = KEEP;
    buffer.assign(static_cast<size_t>(historyFrames) * 2, 0.0f);
    readPosition = KEEP - LAG;
}

void StreamResampler::resample(const int16_t* source, int32_t inputFrames, int16_t* sink, int32_t sinkFrames) {
    resample(source, inputFrames, sink, sinkFrames, -1.0);
}

void StreamResampler::resample(
    const int16_t* source,
    int32_t inputFrames,
    int16_t* sink,
    int32_t sinkFrames,
    double step
) {
    if (sinkFrames <= 0) return;
    if (inputFrames <= 0) {
        std::fill_n(sink, sinkFrames * 2, int16_t { 0 });
        return;
    }

    buffer.resize(static_cast<size_t>(historyFrames + inputFrames) * 2);
    for (int32_t i = 0; i < inputFrames * 2; i++) {
        buffer[historyFrames * 2 + i] = static_cast<float>(source[i]);
    }
    const int32_t total = historyFrames + inputFrames;

    // Reading stays LAG frames behind the newest input, so the filter can look ahead. With the exact step the read
    // position wanders by a fraction of a frame around that (the caller hands over whole frames); if it is not given,
    // or the input no longer matches it, this chunk is stretched to land back on it.
    const double target = static_cast<double>(total - LAG);
    if (step <= 0.0 || std::abs(readPosition + sinkFrames * step - target) > MAX_DRIFT) {
        step = std::max(0.0, (target - readPosition) / sinkFrames);
    }
    const float* frames = buffer.data();

    for (int32_t k = 0; k < sinkFrames; k++) {
        double position = readPosition + k * step;
        auto base = static_cast<int32_t>(std::floor(position));
        double fraction = position - base;
        if (base < HALF_TAPS - 1) {
            base = HALF_TAPS - 1;
            fraction = 0.0;
        } else if (base > total - HALF_TAPS - 1) {
            base = total - HALF_TAPS - 1;
            fraction = 0.0;
        }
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
    readPosition += sinkFrames * step;

    // Keep the last KEEP frames for the next chunk.
    const int32_t dropped = total - KEEP;
    std::copy(buffer.begin() + static_cast<size_t>(dropped) * 2, buffer.begin() + static_cast<size_t>(total) * 2,
              buffer.begin());
    historyFrames = KEEP;
    buffer.resize(static_cast<size_t>(historyFrames) * 2);
    readPosition -= dropped;
}

} // namespace libretrodroid
