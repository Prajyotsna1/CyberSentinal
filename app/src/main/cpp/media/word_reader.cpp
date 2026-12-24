// Short-file fallback for unclear Indic speech. See ml/train_speech_words.py
// for the window, filter bank, frame normalization and folded network layout.
#include <jni.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <complex>
#include <vector>

namespace {
constexpr int window = 512, bins = window / 2 + 1, hop = 320;
constexpr int bands = 48, width = 96;
constexpr int dilations[] = {1, 1, 2, 4, 8, 2, 1};
constexpr int verifierDilations[] = {1, 1, 2, 4, 8, 16, 8, 2, 1};
using Complex = std::complex<float>;

template <typename Sample>
void spectrum(const Sample *pcm, const float *hann, float *power) {
    std::array<Complex, window> values;
    for (int i = 0, j = 0; i < window; ++i) {
        values[j] = pcm[i] * (hann[i] / 32768.f);
        int bit = window / 2;
        while (j & bit) { j ^= bit; bit >>= 1; }
        j ^= bit;
    }
    for (int step = 2; step <= window; step *= 2) {
        const Complex rotation = std::polar(1.f, -6.28318530718f / step);
        Complex factor(1.f);
        for (int i = 0; i < step / 2; ++i, factor *= rotation) {
            for (int k = i; k < window; k += step) {
                auto even = values[k], odd = values[k + step / 2] * factor;
                values[k] = even + odd;
                values[k + step / 2] = even - odd;
            }
        }
    }
    for (int j = 0; j < bins; ++j) power[j] = std::norm(values[j]);
}

void normalize(float *x, int frames) {
    for (int b = 0; b < bands; ++b) {
        double mean = 0, variance = 0;
        for (int i = b; i < frames * bands; i += bands) mean += x[i];
        mean /= frames;
        for (int i = b; i < frames * bands; i += bands) variance += (x[i] - mean) * (x[i] - mean);
        double scale = std::sqrt(variance / frames) + .8;
        for (int i = b; i < frames * bands; i += bands) x[i] = (x[i] - mean) / scale;
    }
}

// Bias then [tap, input, output] weights. The last layer has a single tap and no ReLU.
void layer(const float *input, float *output, int frames, int channels, int dilation, int classes, const float *&weights) {
    const int size = dilation ? width : classes;
    const int radius = dilation ? 1 : 0;
    const float *bias = weights;
    weights += size;
    for (int t = 0; t < frames; ++t, output += size) {
        std::copy_n(bias, size, output);
        for (int tap = -radius; tap <= radius; ++tap) {
            const int at = t + tap * dilation;
            if (at < 0 || at >= frames) continue;
            const float *row = weights + (tap + radius) * channels * size;
            for (int i = 0; i < channels; ++i, row += size) {
                float value = input[at * channels + i];
                if (value == 0.f) continue;
                for (int j = 0; j < size; ++j) output[j] += value * row[j];
            }
        }
        if (dilation) for (int j = 0; j < size; ++j) output[j] = std::max(0.f, output[j]);
    }
    weights += (2 * radius + 1) * channels * size;
}
} // namespace

// One [word id, confidence in thousandths] pair per 20 ms frame. No acoustic
// features, transcript or recording are retained between calls.
extern "C" JNIEXPORT jintArray JNICALL
Java_com_example_scamcallmonitor_media_IndicWords_infer(
        JNIEnv *env, jobject, jshortArray samples, jint count, jbyteArray model, jint classes, jobject thread) {
    if (classes != 252 && classes != 305) return nullptr;
    const int *layers = classes == 252 ? dilations : verifierDilations;
    const int depth = classes == 252 ? std::size(dilations) : std::size(verifierDilations);
    const int parameters = window + bands * bins + (1 + 3 * bands) * width +
            (depth - 1) * (1 + 3 * width) * width + (1 + width) * classes;
    if (count < window || count > 30 * 16000 || count > env->GetArrayLength(samples) ||
        env->GetArrayLength(model) != parameters * sizeof(float)) return nullptr;
    auto interrupted = env->GetMethodID(env->GetObjectClass(thread), "isInterrupted", "()Z");
    if (!interrupted) return nullptr;
    std::vector<float> data(parameters);
    env->GetByteArrayRegion(model, 0, parameters * sizeof(float), reinterpret_cast<jbyte *>(data.data()));
    const int frames = 1 + (count - window) / hop;
    std::vector<float> x(frames * width), y(frames * width);
    std::array<jshort, window> pcm;
    std::array<float, bins> power;
    for (int t = 0; t < frames; ++t) {
        if (t % 32 == 0 && env->CallBooleanMethod(thread, interrupted)) return nullptr;
        env->GetShortArrayRegion(samples, t * hop, window, pcm.data());
        spectrum(pcm.data(), data.data(), power.data());
        const float *filter = data.data() + window;
        for (int b = 0; b < bands; ++b) {
            float energy = 0;
            for (float value : power) energy += value * *filter++;
            x[t * bands + b] = std::log(std::max(energy, 1e-7f));
        }
    }
    normalize(x.data(), frames);
    const float *weights = data.data() + window + bands * bins;
    int channels = bands;
    for (int i = 0; i < depth; ++i) {
        if (env->CallBooleanMethod(thread, interrupted)) return nullptr;
        layer(x.data(), y.data(), frames, channels, layers[i], classes, weights);
        channels = width;
        x.swap(y);
    }
    y.resize(frames * classes);
    layer(x.data(), y.data(), frames, width, 0, classes, weights);
    std::vector<jint> pairs(2 * frames);
    for (int t = 0; t < frames; ++t) {
        const float *row = y.data() + t * classes;
        const float *best = std::max_element(row, row + classes);
        float sum = 0;
        for (int j = 0; j < classes; ++j) sum += std::exp(row[j] - *best);
        pairs[2 * t] = best - row;
        pairs[2 * t + 1] = std::lround(1000.f / sum);
    }
    auto result = env->NewIntArray(pairs.size());
    if (result) env->SetIntArrayRegion(result, 0, pairs.size(), pairs.data());
    return result;
}

namespace {
// IndicConformer expects per-band normalized Slaney log-mel energies. Store
// only the nonzero triangular weights so the front end also fits small devices.
constexpr int melBands = 80, stride = 160;
struct MelBank {
    std::array<float, window> hann{};
    std::array<std::vector<std::pair<int, float>>, melBands> filters;
    MelBank() {
        for (int i = 0; i < 400; ++i) hann[i + 56] = .5 - .5 * std::cos(i * 6.283185307179586 / 399);
        const double logStep = std::log(6.4) / 27;
        double hz[melBands + 2];
        for (int i = 0; i < melBands + 2; ++i) {
            double m = i * (15 + std::log(8.) / logStep) / (melBands + 1);
            hz[i] = m < 15 ? m * (200. / 3) : 1000 * std::exp((m - 15) * logStep);
        }
        for (int b = 0; b < melBands; ++b) {
            for (int j = 0; j < bins; ++j) {
                double f = j * 16000. / window;
                double weight = std::min((f - hz[b]) / (hz[b+1] - hz[b]),
                                         (hz[b+2] - f) / (hz[b+2] - hz[b+1]));
                if (weight > 0) filters[b].emplace_back(j, weight * 2 / (hz[b+2] - hz[b]));
            }
        }
    }
};
} // namespace

// Pad the edges symmetrically. The decoder subtracts this offset
// before displaying times. Work on one bounded chunk, never a whole long file.
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_scamcallmonitor_media_IndicReader_features(
        JNIEnv *env, jobject, jshortArray samples, jint start, jint count, jint margin, jobject thread) {
    if ((margin != 640 && margin != 3200 && margin != 1280 && margin != 4000) ||
        start < 0 || count <= 0 || count > 20 * 16000 ||
        start > env->GetArrayLength(samples) - count) return nullptr;
    static const MelBank bank;
    auto interrupted = env->GetMethodID(env->GetObjectClass(thread), "isInterrupted", "()Z");
    if (!interrupted) return nullptr;
    std::vector<jshort> raw(count);
    env->GetShortArrayRegion(samples, start, count, raw.data());
    const int total = count + 2 * margin;
    std::vector<float> signal(total + window);
    for (int i = 0; i <= count; ++i) {
        float current = i < count ? raw[i] : 0;
        signal[window/2 + margin + i] = current - (i ? .97f * raw[i-1] : 0.f);
    }
    std::fill(raw.begin(), raw.end(), 0);
    const int frames = 1 + total / stride;
    std::vector<float> mel(melBands * frames);
    std::array<float, bins> power;
    for (int t = 0; t < frames; ++t) {
        if (t % 32 == 0 && env->CallBooleanMethod(thread, interrupted)) return nullptr;
        spectrum(signal.data() + t * stride, bank.hann.data(), power.data());
        for (int b = 0; b < melBands; ++b) {
            double energy = 0;
            for (auto [index, weight] : bank.filters[b]) energy += power[index] * weight;
            mel[b * frames + t] = std::log(energy + 0x1p-24);
        }
    }
    for (int b = 0; b < melBands; ++b) {
        auto row = mel.data() + b * frames;
        double mean = 0, variance = 0;
        for (int i = 0; i < frames; ++i) mean += row[i];
        mean /= frames;
        for (int i = 0; i < frames; ++i) variance += (row[i] - mean) * (row[i] - mean);
        double scale = std::sqrt(variance / (frames - 1)) + 1e-5;
        for (int i = 0; i < frames; ++i) row[i] = (row[i] - mean) / scale;
    }
    auto result = env->NewFloatArray(mel.size());
    if (result) env->SetFloatArrayRegion(result, 0, mel.size(), mel.data());
    return result;
}
