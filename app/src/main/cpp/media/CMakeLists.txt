cmake_minimum_required(VERSION 3.22.1)
project(cs_media LANGUAGES C CXX)
set(CMAKE_CXX_STANDARD 17)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE ON CACHE BOOL "" FORCE)
set(GGML_CPU_ARM_ARCH "armv8-a" CACHE STRING "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
add_compile_options(-O3 -DNDEBUG -fvisibility=hidden -ffunction-sections -fdata-sections)
if(ANDROID AND NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
    # Keep local checkout paths out of native diagnostics and release build IDs.
    get_filename_component(CS_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../../.." ABSOLUTE)
    add_compile_options("-ffile-prefix-map=${CS_ROOT}=." -fdebug-compilation-dir=.)
    if(NOT EXISTS "${CS_ROOT}/.git")
        # Exported M7 sources carry their revision in the external build record.
        set(CMAKE_DISABLE_FIND_PACKAGE_Git TRUE)
        set(GIT_EXECUTABLE OFF)
        set(GIT_EXE OFF)
    endif()
endif()
add_subdirectory(../whisper-src offline EXCLUDE_FROM_ALL)
# Keep the baseline armv8-a backend on older phones. Only the guarded
# matrix multiply implementation may use half-precision arithmetic.
set_source_files_properties(
    "${CMAKE_CURRENT_SOURCE_DIR}/../whisper-src/ggml/src/ggml-cpu/llamafile/sgemm.cpp"
    TARGET_DIRECTORY ggml-cpu PROPERTIES
    COMPILE_OPTIONS "-march=armv8-a+fp16"
    COMPILE_DEFINITIONS "llamafile_sgemm=cs_fp16_sgemm")
target_sources(ggml-cpu PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/speech_cpu.cpp")
add_library(cs_media SHARED file_reader.cpp word_reader.cpp)
target_link_libraries(cs_media PRIVATE whisper)
if(CS_PILOT_LOG_PRIVACY)
    target_sources(cs_media PRIVATE ../../../pilotDevice/cpp/rtc_log_privacy.cpp)
    target_link_libraries(cs_media PRIVATE log)
endif()
target_link_options(cs_media PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
