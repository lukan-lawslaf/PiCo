namespace {
Asset mirage_weights(nullptr, AAsset_close);

bool load_mirage(JNIEnv* env, jobject assets) {
    if (mirage_weights) {
        return true;
    }
    AAssetManager* manager = AAssetManager_fromJava(env, assets);
    if (!manager) {
        return false;
    }
    Asset weights(AAssetManager_open(manager, "mirage.cact", AASSET_MODE_BUFFER), AAsset_close);
    if (!weights) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoMirage", "Mirage model asset is missing");
        return false;
    }
    const auto* data = static_cast<const unsigned char*>(AAsset_getBuffer(weights.get()));
    auto size = AAsset_getLength64(weights.get());
    if (!data || size <= 0) {
        return false;
    }
    cactus_set_threads(2);
    if (cactus_load(data, static_cast<unsigned long long>(size)) < 0) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoMirage", "Mirage load failed: %s", cactus_last_error());
        return false;
    }
    // Keep Mirage's buffer live alongside the independently loaded Needle weights.
    mirage_weights = std::move(weights);
    return (cactus_models() & CACTUS_VISION) != 0;
}
}  // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_pico_assistant_VisionTools_analyzeRgb(JNIEnv* env, jclass, jobject assets, jbyteArray rgb,
                                             jint width, jint height, jstring options) {
    constexpr int kMaxImageSide = 1920;
    if (!rgb || !options || width < 1 || width > kMaxImageSide || height < 1 || height > kMaxImageSide
            || env->GetArrayLength(rgb) != width * height * 3) {
        return nullptr;
    }

    std::lock_guard<std::mutex> lock(engine_mutex);
    if (!load_mirage(env, assets)) {
        return nullptr;
    }

    const char* settings = env->GetStringUTFChars(options, nullptr);
    if (!settings) {
        return nullptr;
    }
    jbyte* pixels = env->GetByteArrayElements(rgb, nullptr);
    if (!pixels) {
        env->ReleaseStringUTFChars(options, settings);
        return nullptr;
    }
    std::array<char, 65536> output{};
    int status = cactus_describe(reinterpret_cast<const unsigned char*>(pixels), width, height,
                                 settings, nullptr, nullptr, output.data(), output.size());
    env->ReleaseByteArrayElements(rgb, pixels, JNI_ABORT);
    env->ReleaseStringUTFChars(options, settings);
    if (status < 0) {
        __android_log_print(ANDROID_LOG_ERROR, "PicoMirage", "Mirage inference failed: %s", cactus_last_error());
        return nullptr;
    }

    auto length = static_cast<jsize>(strnlen(output.data(), output.size()));
    jbyteArray bytes = env->NewByteArray(length);
    if (bytes) {
        env->SetByteArrayRegion(bytes, 0, length, reinterpret_cast<const jbyte*>(output.data()));
    }
    return bytes;
}
