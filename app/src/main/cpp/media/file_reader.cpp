#include "whisper.h"
#include <algorithm>
#include <atomic>
#include <limits>
#include <jni.h>
#include <memory>
#include <sched.h>
#include <string>
#include <vector>
#include <thread>
#include <cstring>

namespace {
struct Worker {
    std::thread::id owner;
    JNIEnv *env;
    jobject thread;
    jmethodID interrupted;
    std::vector<int> excluded;
    std::atomic<bool> looping{false};
};

// runInterruptible sets the owning thread's interrupt flag. Never use its JNI refs on a pool thread.
bool cancelled(void *opaque) {
    const auto &w = *static_cast<Worker *>(opaque);
    return w.looping || (w.owner == std::this_thread::get_id() && w.env->CallBooleanMethod(w.thread, w.interrupted));
}

// Whisper sometimes switches writing systems mid-sentence. Keep Latin, Indic
// and punctuation tokens available without suggesting any particular words.
void indicFilter(whisper_context *, whisper_state *, const whisper_token_data *tokens,
                 int size, float *logits, void *opaque) {
    auto &worker = *static_cast<Worker *>(opaque);
    for (int id : worker.excluded) logits[id] = -std::numeric_limits<float>::infinity();
    // Stop a degenerate decoder before it spends a full window repeating
    // one syllable or phrase. Discard the entire decode, including its prefix.
    for (int period = 1; period <= 12 && period * 6 <= size; ++period) {
        int i = size - period * 6;
        while (i < size - period && tokens[i].id == tokens[i + period].id) ++i;
        if (i == size - period) {
            worker.looping = true;
            return;
        }
    }
}
void quiet(ggml_log_level, const char *, void *) {}

// Whisper workers wait for each other. Oversubscribing the calling thread's CPU set
// can make even a short file stall on two-core devices.
int recognitionThreads() {
    cpu_set_t available{};
    if (sched_getaffinity(0, sizeof(available), &available) != 0) return 1;
    return std::clamp(CPU_COUNT(&available), 1, 3);
}
}

// No handle, microphone, callbacks to UI, transcript log or persistent model context.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_scamcallmonitor_media_FileSpeech_recognize(
        JNIEnv *env, jobject, jstring file, jshortArray samples, jint count,
        jstring language, jint layers, jobject thread) {
    if (count < 1600 || count > 600 * WHISPER_SAMPLE_RATE || count > env->GetArrayLength(samples) ||
        strcmp(whisper_version(), "1.9.5-dev") != 0) return nullptr;
    Worker worker{std::this_thread::get_id(), env, thread,
                  env->GetMethodID(env->GetObjectClass(thread), "isInterrupted", "()Z")};
    const char *tag = env->GetStringUTFChars(language, nullptr);
    if (!tag) return nullptr;
    std::string lang(tag);
    env->ReleaseStringUTFChars(language, tag);
    if (lang != "en" && lang != "hi" && lang != "mr") return nullptr;

    whisper_log_set(quiet, nullptr);
    ggml_log_set(quiet, nullptr);
    auto settings = whisper_context_default_params();
    settings.use_gpu = false;
    const char *path = env->GetStringUTFChars(file, nullptr);
    if (!path) return nullptr;
    std::unique_ptr<whisper_context, decltype(&whisper_free)> ctx(
            whisper_init_from_file_with_params(path, settings), whisper_free);
    env->ReleaseStringUTFChars(file, path);
    if (!ctx || !whisper_is_multilingual(ctx.get()) || whisper_model_n_audio_layer(ctx.get()) != layers ||
        cancelled(&worker)) return nullptr;

    std::vector<float> audio(count);
    jshort buffer[4096];
    for (int offset = 0; offset < count; offset += 4096) {
        int n = std::min(count - offset, 4096);
        env->GetShortArrayRegion(samples, offset, n, buffer);
        for (int j = 0; j < n; ++j) audio[offset + j] = buffer[j] / 32768.0f;
    }
    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = lang.c_str();
    params.print_progress = params.print_realtime = params.print_timestamps = params.print_special = false;
    params.no_context = true;
    params.translate = false;
    // Short English files fit in 12.8 seconds of encoder context, including
    // silence padding. Keep the full window for longer files and Indic speech.
    if (lang == "en" && count <= 6 * WHISPER_SAMPLE_RATE) params.audio_ctx = 640;
    params.n_threads = recognitionThreads();
    params.greedy.best_of = 1;
    params.temperature_inc = 0;
    params.abort_callback = cancelled;
    params.abort_callback_user_data = &worker;
    if (lang != "en") {
        // Tokens can contain fragments of UTF-8. Exclude only leading bytes
        // of unrelated scripts, never the continuation bytes of Devanagari.
        for (int id = 0; id < whisper_token_eot(ctx.get()); ++id) {
            const char *token = whisper_token_to_str(ctx.get(), id);
            for (auto p = reinterpret_cast<const unsigned char *>(token); *p; ++p) {
                if (*p >= 0xc0 && *p != 0xe0 && *p != 0xe2 && *p != 0xc2) {
                    worker.excluded.push_back(id);
                    break;
                }
            }
        }
        params.logits_filter_callback = indicFilter;
        params.logits_filter_callback_user_data = &worker;
    }
    const int status = whisper_full(ctx.get(), params, audio.data(), count);
    if (worker.looping) return env->NewByteArray(0);
    if (status != 0 || cancelled(&worker)) return nullptr;

    // Plain UTF-8, including Devanagari and non-BMP text. Times are centiseconds.
    std::string output;
    for (int i = 0; i < whisper_full_n_segments(ctx.get()); ++i) {
        std::string text(whisper_full_get_segment_text(ctx.get(), i));
        for (char &c : text) if (c == '\n' || c == '\r' || c == '\t') c = ' ';
        output += std::to_string(whisper_full_get_segment_t0(ctx.get(), i)) + "\t" +
                  std::to_string(whisper_full_get_segment_t1(ctx.get(), i)) + "\t" + text + "\n";
        if (output.size() > 100000) return nullptr;
    }
    auto result = env->NewByteArray(output.size());
    if (result) env->SetByteArrayRegion(result, 0, output.size(), reinterpret_cast<const jbyte *>(output.data()));
    return result;
}
