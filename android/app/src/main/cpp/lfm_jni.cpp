#include "apk_weights.h"
#include "ffi/cactus_ffi.h"
#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <asm/hwcap.h>
#include <sys/auxv.h>
#include <unistd.h>
#include <cstring>
#include <limits>
#include <stdexcept>
#include <vector>

namespace pico {
const char* classify(cactus_model_t model, const char* messages, const char* options, size_t budget);
void configure_lfm_window(cactus_model_t model, size_t tokens);
size_t count_lfm_prompt_tokens(cactus_model_t model, const char* messages, const char* options);
}

namespace {
// Access serialized by Lfm on the single model worker. Assets are needed only
// during a synchronous Cactus call. The returned mappings have their own lifetime.
AAssetManager* assets = nullptr;
cactus_model_t model = nullptr;
constexpr auto options = R"({"temperature":0.1,"top_k":40,"max_tokens":96,"repetition_penalty":1.08,"auto_handoff":false})";

class AssetScope {
public:
    AssetScope(JNIEnv* env, jobject manager) {
        constexpr auto features = HWCAP_ASIMDHP | HWCAP_ASIMDDP;
        if (manager && (getauxval(AT_HWCAP) & features) == features) {
            assets = AAssetManager_fromJava(env, manager);
        }
    }

    ~AssetScope() { assets = nullptr; }
};

bool initialize(JNIEnv* env, jstring dir) {
    if (!assets) return false;
    if (model) return true;
    if (!dir) return false;

    cactus_log_set_level(4);
    const char* path = env->GetStringUTFChars(dir, nullptr);
    if (!path) return false;
    auto loaded = cactus_init(path, nullptr, false);
    env->ReleaseStringUTFChars(dir, path);
    if (!loaded) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoLfm", "Cactus init failed: %s", cactus_get_last_error());
        return false;
    }
    try {
        pico::configure_lfm_window(loaded, PICO_LFM_CONTEXT_TOKENS);
    } catch (...) {
        cactus_destroy(loaded);
        throw;
    }
    model = loaded;
    return true;
}

std::vector<char> read_messages(JNIEnv* env, jbyteArray prompt) {
    if (!prompt) return {};
    jsize size = env->GetArrayLength(prompt);
    if (size == 0) return {};
    std::vector<char> messages(static_cast<size_t>(size) + 1);
    env->GetByteArrayRegion(prompt, 0, size, reinterpret_cast<jbyte*>(messages.data()));
    if (env->ExceptionCheck() || std::memchr(messages.data(), '\0', size)) return {};
    return messages;
}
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
    AssetScope asset_scope(env, manager);
    try {
        auto messages = read_messages(env, prompt);
        if (messages.empty() || !initialize(env, dir)) return nullptr;
        cactus_reset(model);
        std::vector<char> response(65536);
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

extern "C" JNIEXPORT jint JNICALL
Java_dev_pico_assistant_Lfm_countPromptTokens(JNIEnv* env, jclass, jobject manager, jstring dir, jbyteArray prompt) {
    AssetScope asset_scope(env, manager);
    try {
        auto messages = read_messages(env, prompt);
        if (messages.empty() || !initialize(env, dir)) return -1;
        auto count = pico::count_lfm_prompt_tokens(model, messages.data(), options);
        if (count > std::numeric_limits<jint>::max()) return -1;
        return static_cast<jint>(count);
    } catch (...) {
        __android_log_write(ANDROID_LOG_ERROR, "PicoLfm", "Cactus prompt tokenization failed");
        return -1;
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_dev_pico_assistant_Lfm_classify(JNIEnv* env, jclass, jobject manager, jstring dir, jbyteArray prompt) {
    AssetScope asset_scope(env, manager);
    try {
        auto messages = read_messages(env, prompt);
        if (messages.empty() || !initialize(env, dir)) return nullptr;
        cactus_reset(model);
        const char* label = pico::classify(model, messages.data(), options, PICO_LFM_CONTEXT_TOKENS - 96);
        return label ? env->NewStringUTF(label) : nullptr;
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_pico_assistant_Lfm_unload(JNIEnv*, jclass) {
    if (model) cactus_destroy(model);
    model = nullptr;
    assets = nullptr;
}
