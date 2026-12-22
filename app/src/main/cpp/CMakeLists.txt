cmake_minimum_required(VERSION 3.22.1)

project(lumen_llm C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

# ---- llama.cpp (vendored, CPU only, no tools/server/tests) ----
set(LLAMA_BUILD_TESTS        OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES     OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS        OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER       OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP          OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_UI           OFF CACHE BOOL "" FORCE)
set(LLAMA_USE_PREBUILT_UI    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON       OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_MTMD         ON  CACHE BOOL "" FORCE)
set(LLAMA_SUBPROCESS         OFF CACHE BOOL "" FORCE)
set(MTMD_VIDEO               OFF CACHE BOOL "" FORCE)
set(LLAMA_CONNECT            OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL            OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL               OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_IS_DEV       OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP              OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE              OFF CACHE BOOL "" FORCE)
# LTO betik tarafından açılabilir (hızlı/orta varyantta %3-8 kazanç); FORCE yok.
set(GGML_LTO                 OFF CACHE BOOL "")
set(GGML_CCACHE              OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL          OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS         OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES      OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS        OFF CACHE BOOL "" FORCE)

set(LLAMA_DIR "${CMAKE_CURRENT_LIST_DIR}/../../../../vendor/llama.cpp-1.1.0")
if(NOT EXISTS "${LLAMA_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "llama.cpp bulunamadi: ${LLAMA_DIR}")
endif()
add_subdirectory("${LLAMA_DIR}" llama.cpp)

# İki varyant üretilir:
#   lumen_llm      -> ARMv8.2-A + dotprod + fp16 (hızlı, 2018+ cihazlar)
#   lumen_llm_base -> baseline ARMv8-A (eski cihazlar için yedek)
set(LUMEN_LIB_NAME "lumen_llm" CACHE STRING "JNI kutuphanesi adi")

add_library(${LUMEN_LIB_NAME} SHARED llama_jni.cpp)

target_include_directories(${LUMEN_LIB_NAME} PRIVATE
    "${LLAMA_DIR}/include"
    "${LLAMA_DIR}/ggml/include"
    "${LLAMA_DIR}/tools/mtmd"
)

find_library(ANDROID_LOG_LIB log)
target_link_libraries(${LUMEN_LIB_NAME} PRIVATE llama mtmd ${ANDROID_LOG_LIB})

# Android 15+ 16 KB sayfa boyutu uyumu için ELF yükleme segmenti hizalaması.
target_link_options(${LUMEN_LIB_NAME} PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
