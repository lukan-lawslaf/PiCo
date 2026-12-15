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
list(REMOVE_ITEM units "${io}" "${CACTUS_DIR}/cactus/telemetry/telemetry.cpp")
set_property(TARGET cactus PROPERTY SOURCES "${units};${mapped};${CMAKE_CURRENT_SOURCE_DIR}/offline.cpp")
target_include_directories(cactus PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
add_library(pico_lfm SHARED lfm_jni.cpp)
target_compile_features(pico_lfm PRIVATE cxx_std_20)
target_link_libraries(pico_lfm PRIVATE cactus android log)
target_link_options(pico_lfm PRIVATE -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,max-page-size=16384 -Wl,-s)
