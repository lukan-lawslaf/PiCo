#include "apk_weights.h"
#include "ffi/cactus_ffi.h"
#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <asm/hwcap.h>
#include <sys/auxv.h>
#include <unistd.h>
#include <cstring>
#include <stdexcept>
#include <vector>

namespace {
// Access serialized by Lfm on the single model worker. Assets are needed only
// during a synchronous Cactus call. The returned mappings have their own lifetime.
AAssetManager* assets = nullptr;
cactus_model_t model = nullptr;
constexpr auto options = R"({"temperature":0.1,"top_k":40,"max_tokens":96,"repetition_penalty":1.08,"auto_handoff":false})";
}

int pico::open_weight(const std::string& filename, off64_t& offset, size_t& length) {
    std::string path = "lfm/" + filename.substr(filename.find_last_of('/') + 1);
    AAsset* asset = AAssetManager_open(assets, path.c_str(), AASSET_MODE_RANDOM);
    if (!asset) throw std::runtime_error("Missing tensor: " + path);
    off64_t size = 0;
    int fd = AAsset_openFileDescriptor64(asset, &offset, &size);
    AAsset_close(asset);
    if (fd < 0 || size <= 0 || offset % sysconf(_SC_PAGESIZE) != 0) {
        if (fd >= 0) close(fd);
        throw std::runtime_error("Invalid APK tensor: " + path);
    }
    length = size;
    return fd;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_pico_assistant_Lfm_complete(JNIEnv* env, jclass, jobject manager, jstring dir, jbyteArray prompt) {
    constexpr auto features = HWCAP_ASIMDHP | HWCAP_ASIMDDP;
    if ((getauxval(AT_HWCAP) & features) != features) return nullptr;
    assets = AAssetManager_fromJava(env, manager);
    if (!assets) return nullptr;
    try {
        if (!model) {
            cactus_log_set_level(4);
            const char* path = env->GetStringUTFChars(dir, nullptr);
            if (!path) return nullptr;
            model = cactus_init(path, nullptr, false);
            env->ReleaseStringUTFChars(dir, path);
            if (!model) {
                __android_log_print(ANDROID_LOG_ERROR, "PicoLfm", "Cactus init failed: %s", cactus_get_last_error());
                return nullptr;
            }
        } else {
            cactus_reset(model);
        }
        jsize n = env->GetArrayLength(prompt);
        std::vector<char> messages(n + 1), response(65536);
        env->GetByteArrayRegion(prompt, 0, n, reinterpret_cast<jbyte*>(messages.data()));
        if (env->ExceptionCheck()) return nullptr;
        int rc = cactus_complete(model, messages.data(), response.data(), response.size(),
                                 options, nullptr, nullptr, nullptr, nullptr, 0);
        if (rc < 0) {
            __android_log_write(ANDROID_LOG_ERROR, "PicoLfm", "Cactus generation failed");
            return nullptr;
        }
        jsize size = strnlen(response.data(), response.size());
        jbyteArray result = env->NewByteArray(size);
        if (result) env->SetByteArrayRegion(result, 0, size, reinterpret_cast<jbyte*>(response.data()));
        return result;
    } catch (...) {
        __android_log_write(ANDROID_LOG_ERROR, "PicoLfm", "Cactus inference failed");
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_pico_assistant_Lfm_unload(JNIEnv*, jclass) {
    if (model) cactus_destroy(model);
    model = nullptr;
    assets = nullptr;
}
