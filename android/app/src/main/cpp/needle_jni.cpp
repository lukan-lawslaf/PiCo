#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <jni.h>

#include <array>
#include <string>
#include <cstring>
#include <memory>
#include <mutex>
#include <utility>

#include "cactus.h"

namespace {
std::mutex engine_mutex;
using Asset = std::unique_ptr<AAsset, decltype(&AAsset_close)>;
Asset loaded_weights(nullptr, AAsset_close);
std::string active_schema;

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

bool initialize(JNIEnv* env, jobject assets, jbyteArray schema) {
    if (!loaded_weights && !load_weights(env, assets)) return false;
    jsize size=env->GetArrayLength(schema);
    if (size<=0 || size>65536) return false;
    std::string next(size, '\0');
    env->GetByteArrayRegion(schema,0,size,reinterpret_cast<jbyte*>(next.data()));
    if (env->ExceptionCheck()) return false;
    if (active_schema==next) return true;
    active_schema=std::move(next);
    if (cactus_init("", active_schema.c_str(), nullptr)<0) {
        active_schema.clear();
        __android_log_print(ANDROID_LOG_ERROR, "PicoNeedle", "Tool binding failed: %s", cactus_last_error());
        return false;
    }
    return true;
}
}  // namespace

// Cactus 4.2.2 stores one prefix per linked runtime. Isolate the reversed
// registry so a normal request does not evict both prefixes on every turn.
#ifdef PICO_REVERSED
#define PICO_INFER Java_dev_pico_assistant_Needle_inferReversed
#else
#define PICO_INFER Java_dev_pico_assistant_Needle_infer
#endif
extern "C" JNIEXPORT jbyteArray JNICALL
PICO_INFER(JNIEnv* env, jclass, jobject assets, jbyteArray query, jbyteArray schema) {
    std::lock_guard<std::mutex> lock(engine_mutex);
    if (!initialize(env, assets, schema)) {
        return nullptr;
    }

    const auto size = env->GetArrayLength(query);
    if (size < 1 || size > 2048) return nullptr;
    std::string prompt(size, '\0');
    env->GetByteArrayRegion(query, 0, size, reinterpret_cast<jbyte*>(prompt.data()));
    if (env->ExceptionCheck() || prompt.find('\0') != std::string::npos) return nullptr;
    std::array<char, 65536> output{};
    cactus_reset();
    if (cactus_complete(prompt.data(), nullptr, 0, 192, output.data(), output.size()) < 0) {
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

#ifndef PICO_REVERSED
#include "vision.inc"
#endif
