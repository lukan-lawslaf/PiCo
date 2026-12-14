#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <jni.h>

#include <array>
#include <cstdio>
#include <cstring>
#include <memory>
#include <mutex>
#include <utility>

#include "cactus.h"

namespace {
constexpr char kTools[] = R"json([{
    "name":"set_timer",
    "description":"Start a countdown timer for the given number of seconds.",
    "parameters":{
        "type":"object",
        "properties":{"seconds":{"type":"integer","description":"Duration in whole seconds."}},
        "required":["seconds"]
    }
}])json";

std::mutex engine_mutex;
using Asset = std::unique_ptr<AAsset, decltype(&AAsset_close)>;
Asset loaded_weights(nullptr, AAsset_close);
bool initialized = false;

bool load_weights(JNIEnv* env, jobject assets) {
    AAssetManager* manager = AAssetManager_fromJava(env, assets);
    if (!manager) {
        return false;
    }
    Asset weights(AAssetManager_open(manager, "needle3.cact", AASSET_MODE_BUFFER), AAsset_close);
    if (!weights) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoNeedle", "Needle 3 model asset is missing");
        return false;
    }
    const auto* data = static_cast<const unsigned char*>(AAsset_getBuffer(weights.get()));
    auto size = AAsset_getLength64(weights.get());
    if (!data || size <= 0) {
        return false;
    }

    cactus_set_threads(2);
    if (cactus_load(data, static_cast<unsigned long long>(size)) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoNeedle", "Needle 3 load failed: %s", cactus_last_error());
        return false;
    }
    // Keep the asset buffer available for the lifetime of the loaded engine.
    loaded_weights = std::move(weights);
    return true;
}

bool initialize(JNIEnv* env, jobject assets) {
    if (initialized) {
        return true;
    }
    if (!loaded_weights && !load_weights(env, assets)) {
        return false;
    }
    initialized = cactus_init("", kTools, nullptr) >= 0;
    if (!initialized) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoNeedle", "Needle 3 initialization failed: %s", cactus_last_error());
    }
    return initialized;
}
}  // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_pico_assistant_Needle_completeTimer(JNIEnv* env, jclass, jobject assets, jint seconds) {
    std::lock_guard<std::mutex> lock(engine_mutex);
    if (!initialize(env, assets)) {
        return nullptr;
    }

    std::array<char, 80> prompt{};
    std::snprintf(prompt.data(), prompt.size(), "Set a timer for %d %s.", seconds,
                  seconds == 1 ? "second" : "seconds");
    std::array<char, 65536> output{};
    cactus_reset();
    if (cactus_complete(prompt.data(), nullptr, 0, 128, output.data(), output.size()) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoNeedle", "Needle 3 inference failed: %s", cactus_last_error());
        return nullptr;
    }
    auto length = static_cast<jsize>(strnlen(output.data(), output.size()));
    jbyteArray bytes = env->NewByteArray(length);
    if (bytes) {
        env->SetByteArrayRegion(bytes, 0, length, reinterpret_cast<const jbyte*>(output.data()));
    }
    return bytes;
}
