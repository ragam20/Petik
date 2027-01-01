#include <jni.h>
#include <oboe/AudioStream.h>
#include <oboe/AudioStreamBuilder.h>
#include <oboe/FifoBuffer.h>
#include <atomic>
#include <chrono>
#include <memory>
#include <thread>

namespace {
using namespace std::chrono_literals;
constexpr int kMaxBlock = 480; // 10 ms of mono PCM16 at 48 kHz.

struct Capture : oboe::AudioStreamDataCallback, oboe::AudioStreamErrorCallback,
                 oboe::AudioStreamRoutingCallback {
    oboe::FifoBuffer fifo{sizeof(int16_t), 26 * kMaxBlock};
    std::atomic<oboe::Result> error{oboe::Result::OK};

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *, void *data, int32_t frames) override {
        // Never join samples across an overflow. The reader will request a new stream.
        if (fifo.write(data, frames) != frames) error.store(oboe::Result::ErrorOutOfRange);
        return oboe::DataCallbackResult::Continue;
    }

    bool onError(oboe::AudioStream *, oboe::Result result) override {
        error.store(result);
        return true; // The owner closes after the reader has exited.
    }

    void onRoutingChanged(oboe::AudioStream *, const int32_t *, int32_t) override {
        error.store(oboe::Result::ErrorDisconnected);
    }
};

struct Input {
    std::shared_ptr<Capture> capture = std::make_shared<Capture>();
    std::shared_ptr<oboe::AudioStream> stream;

    ~Input() {
        if (stream) {
            stream->stop();
            stream->close();
        }
    }
};
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_ra_petik_core_audio_capture_OboeBridge_open(JNIEnv *env, jobject, jboolean unprocessed,
                                                    jintArray config) {
    auto preset = unprocessed ? oboe::InputPreset::Unprocessed : oboe::InputPreset::VoiceRecognition;
    oboe::Result result = oboe::Result::ErrorUnavailable;
    for (auto mode : {oboe::SharingMode::Exclusive, oboe::SharingMode::Shared}) {
        auto input = std::make_unique<Input>();
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Input)
                ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
                ->setSharingMode(mode)
                ->setInputPreset(preset)
                ->setChannelCount(1)
                ->setFormat(oboe::AudioFormat::I16)
                ->setFormatConversionAllowed(true)
                ->setDataCallback(input->capture)
                ->setErrorCallback(input->capture)
                ->setRoutingCallback(input->capture);
        // Let Android choose the device rate to avoid a resampler on the low-latency path.
        result = builder.openStream(input->stream);
        if (result != oboe::Result::OK) continue;
        auto &stream = *input->stream;
        const auto rate = stream.getSampleRate();
        if (rate != 48000 && rate != 44100) {
            result = oboe::Result::ErrorInvalidRate;
            continue;
        }
        if (stream.getChannelCount() != 1 || stream.getFormat() != oboe::AudioFormat::I16) {
            result = oboe::Result::ErrorInvalidFormat;
            continue;
        }
        result = stream.start();
        if (result != oboe::Result::OK) continue;
        const jint info[] = {rate, stream.getSharingMode() == oboe::SharingMode::Exclusive,
                             stream.getPerformanceMode() == oboe::PerformanceMode::LowLatency};
        env->SetIntArrayRegion(config, 0, 3, info);
        return reinterpret_cast<jlong>(input.release());
    }
    const jint code = static_cast<jint>(result);
    env->SetIntArrayRegion(config, 0, 1, &code);
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_ra_petik_core_audio_capture_OboeBridge_read(JNIEnv *env, jobject, jlong handle,
                                                    jshortArray buffer, jint offset) {
    auto &capture = *reinterpret_cast<Input *>(handle)->capture;
    const int size = env->GetArrayLength(buffer);
    if (offset < 0 || offset >= size || size - offset > kMaxBlock) {
        return static_cast<jint>(oboe::Result::ErrorIllegalArgument);
    }
    const int count = size - offset;
    // Only the IO worker waits. Don't pin the JVM buffer while waiting for a burst.
    const auto deadline = std::chrono::steady_clock::now() + 20ms;
    while (true) {
        const auto result = capture.error.load();
        if (result == oboe::Result::ErrorClosed) return 0; // Normal cancellation.
        if (result != oboe::Result::OK) return static_cast<jint>(result);
        const auto available = static_cast<int>(capture.fifo.getFullFramesAvailable());
        if (available >= count) break;
        if (std::chrono::steady_clock::now() >= deadline) return 0;
        std::this_thread::sleep_for(count - available > kMaxBlock / 2 ? 3ms : 1ms);
    }
    jshort block[kMaxBlock];
    const auto read = capture.fifo.read(block, count);
    if (read > 0) env->SetShortArrayRegion(buffer, offset, read, block);
    return read;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_ra_petik_core_audio_capture_OboeBridge_endNanos(JNIEnv *, jobject, jlong handle) {
    auto &input = *reinterpret_cast<Input *>(handle);
    const auto stamp = input.stream->getTimestamp(CLOCK_MONOTONIC);
    if (!stamp || stamp.value().timestamp <= 0) return 0;
    const auto end = static_cast<int64_t>(input.capture->fifo.getReadCounter());
    return stamp.value().timestamp +
           (end - stamp.value().position) * 1'000'000'000LL / input.stream->getSampleRate();
}

extern "C" JNIEXPORT void JNICALL
Java_com_ra_petik_core_audio_capture_OboeBridge_stop(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<Input *>(handle)->capture->error.store(oboe::Result::ErrorClosed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_ra_petik_core_audio_capture_OboeBridge_close(JNIEnv *, jobject, jlong handle) {
    delete reinterpret_cast<Input *>(handle);
}
