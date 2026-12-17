cmake_minimum_required(VERSION 3.22)
project(PicoLfm LANGUAGES CXX)
if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
    message(FATAL_ERROR "Pico LFM needs the Android arm64 toolchain")
endif()

# Link Cactus separately from Needle. Its C API uses the same names with different signatures.
set(CMAKE_DISABLE_FIND_PACKAGE_CURL TRUE)
add_subdirectory("${CACTUS_DIR}/cactus" engine EXCLUDE_FROM_ALL)
# The CMF supports dot-product and fp16, but not i8mm. Keep i8mm only in the
# upstream separate object that is guarded by the Cactus CPU feature check.
target_compile_options(cactus PRIVATE -march=armv8.2-a+fp16+dotprod -U__ARM_FEATURE_MATMUL_INT8
    -ffunction-sections -fdata-sections -fvisibility=hidden -Wno-macro-redefined)

# Keep Cactus's tensor parser, cache, and munmap lifecycle. Replace only the
# file descriptor lookup with a page-aligned slice of the installed APK.
set(io "${CACTUS_DIR}/cactus/graph/graph_io.cpp")
file(READ "${io}" source)
string(FIND "${source}" "    fd_ = open(filename.c_str(), O_RDONLY);" start)
string(FIND "${source}" "    if (mapped_data_ == MAP_FAILED)" end)
if(start LESS 0 OR end LESS start)
    message(FATAL_ERROR "Unexpected Cactus tensor mapper")
endif()
string(SUBSTRING "${source}" 0 ${start} before)
string(SUBSTRING "${source}" ${end} -1 after)
set(mapped "${CMAKE_CURRENT_BINARY_DIR}/apk_graph_io.cpp")
file(WRITE "${mapped}" "#include \"apk_weights.h\"\n${before}
    off64_t offset = 0;
    fd_ = pico::open_weight(filename, offset, file_size_);
    mapped_data_ = mmap64(nullptr, file_size_, PROT_READ, MAP_SHARED, fd_, offset);
${after}")
get_target_property(units cactus SOURCES)

# Use the same context size for cache allocation and the completion budget.
set(context_tokens 1024)
set(init "${CACTUS_DIR}/cactus/ffi/cactus_init.cpp")
set(complete "${CACTUS_DIR}/cactus/ffi/cactus_complete.cpp")
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${io}" "${init}" "${complete}")
file(READ "${init}" source)
string(REPLACE "DEFAULT_CONTEXT_SIZE = 512;" "DEFAULT_CONTEXT_SIZE = ${context_tokens};" source "${source}")
if(NOT source MATCHES "DEFAULT_CONTEXT_SIZE = ${context_tokens};")
    message(FATAL_ERROR "Unexpected Cactus context initialization")
endif()
set(lfm_init "${CMAKE_CURRENT_BINARY_DIR}/lfm_cactus_init.cpp")
file(CONFIGURE OUTPUT "${lfm_init}" CONTENT "${source}" @ONLY)

# Count and limit the same formatted tokens used by Cactus for completion.
file(READ "${complete}" source)
set(prepare "auto prompt = prepare_prompt(handle, messages_json, options_json, tools_json, true, true, pcm_buffer, pcm_buffer_size);")
string(FIND "${source}" "${prepare}" start)
if(start LESS 0)
    message(FATAL_ERROR "Unexpected Cactus completion preparation")
endif()
string(REPLACE "${prepare}" "${prepare}
        if (prompt.tokens.size() > ${context_tokens} || prompt.options.max_tokens > ${context_tokens} - prompt.tokens.size()) {
            throw std::runtime_error(\"LFM prompt and output exceed the context budget\");
        }" source "${source}")
string(APPEND source [=[

namespace pico {
void configure_lfm_window(cactus_model_t model, size_t tokens) {
    static_cast<CactusModelHandle*>(model)->model->set_cache_window(tokens);
}

size_t count_lfm_prompt_tokens(cactus_model_t model, const char* messages, const char* options) {
    auto* handle = static_cast<CactusModelHandle*>(model);
    return prepare_prompt(handle, messages, options, nullptr, false, true).tokens.size();
}

// A three-label decoder. The trained labels have distinct first tokens, so
// a single model decision uniquely identifies the entire allowed string.
// Constrain all candidates equally, never inspect the user's words here.
const char* classify(cactus_model_t model, const char* messages, const char* options, size_t budget) {
    auto* handle = static_cast<CactusModelHandle*>(model);
    auto prompt = prepare_prompt(handle, messages, options, nullptr, true, true);
    if (prompt.tokens.empty() || prompt.tokens.size() > budget) return nullptr;
    auto& net = *handle->model;
    std::unordered_map<uint32_t, const char*> labels;
    std::unordered_map<uint32_t, float> allowed;
    for (const char* label : {"CHAT","WORK","ASK"}) {
        auto ids = net.get_tokenizer()->encode(label);
        if (ids.empty() || !labels.emplace(ids.front(),label).second) return nullptr;
        allowed[ids.front()] = 100.0f;
    }
    auto prefill = do_prefill(handle, prompt, prompt.tokens);
    if (prefill.remaining_tokens.empty()) return nullptr;
    net.set_vocab_bias(allowed);
    struct ClearBias {
        Model& net;
        ~ClearBias() { net.clear_vocab_bias(); }
    } clear{net};
    auto token = net.decode(prefill.remaining_tokens, 0.0f, 1.0f, 1, "", nullptr, 0.0f, 1.0f);
    auto it = labels.find(token);
    return it == labels.end() ? nullptr : it->second;
}
}
]=])
set(lfm_complete "${CMAKE_CURRENT_BINARY_DIR}/lfm_cactus_complete.cpp")
file(CONFIGURE OUTPUT "${lfm_complete}" CONTENT "${source}" @ONLY)

list(REMOVE_ITEM units "${io}" "${init}" "${complete}" "${CACTUS_DIR}/cactus/telemetry/telemetry.cpp")
set_property(TARGET cactus PROPERTY SOURCES "${units};${mapped};${lfm_init};${lfm_complete};${CMAKE_CURRENT_SOURCE_DIR}/offline.cpp")
target_include_directories(cactus PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
add_library(pico_lfm SHARED lfm_jni.cpp)
target_compile_features(pico_lfm PRIVATE cxx_std_20)
target_compile_definitions(pico_lfm PRIVATE PICO_LFM_CONTEXT_TOKENS=${context_tokens})
target_link_libraries(pico_lfm PRIVATE cactus android log)
target_link_options(pico_lfm PRIVATE -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,max-page-size=16384 -Wl,-s)
