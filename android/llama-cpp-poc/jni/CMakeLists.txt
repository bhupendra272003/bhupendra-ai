cmake_minimum_required(VERSION 3.22.1)
project(vyron_llama_jni LANGUAGES CXX)

if(NOT DEFINED LLAMA_RUNTIME_DIR OR NOT DEFINED LLAMA_INCLUDE_DIR OR NOT DEFINED GGML_INCLUDE_DIR)
    message(FATAL_ERROR "LLAMA_RUNTIME_DIR, LLAMA_INCLUDE_DIR, and GGML_INCLUDE_DIR are required")
endif()

foreach(required_header IN ITEMS
    "${LLAMA_INCLUDE_DIR}/llama.h"
    "${GGML_INCLUDE_DIR}/ggml.h"
)
    if(NOT EXISTS "${required_header}")
        message(FATAL_ERROR "Missing required upstream header: ${required_header}")
    endif()
endforeach()

foreach(required_library IN ITEMS
    libllama.so
    libggml.so
    libggml-cpu.so
    libggml-base.so
)
    if(NOT EXISTS "${LLAMA_RUNTIME_DIR}/${required_library}")
        message(FATAL_ERROR "Missing required runtime library: ${LLAMA_RUNTIME_DIR}/${required_library}")
    endif()
endforeach()

add_library(ggml-base SHARED IMPORTED GLOBAL)
set_target_properties(ggml-base PROPERTIES IMPORTED_LOCATION "${LLAMA_RUNTIME_DIR}/libggml-base.so")

add_library(ggml-cpu SHARED IMPORTED GLOBAL)
set_target_properties(ggml-cpu PROPERTIES IMPORTED_LOCATION "${LLAMA_RUNTIME_DIR}/libggml-cpu.so")

add_library(ggml SHARED IMPORTED GLOBAL)
set_target_properties(ggml PROPERTIES IMPORTED_LOCATION "${LLAMA_RUNTIME_DIR}/libggml.so")

add_library(llama SHARED IMPORTED GLOBAL)
set_target_properties(llama PROPERTIES IMPORTED_LOCATION "${LLAMA_RUNTIME_DIR}/libllama.so")

add_library(vyron_llama_jni SHARED native_runtime.cpp)
target_compile_features(vyron_llama_jni PRIVATE cxx_std_17)
target_include_directories(vyron_llama_jni PRIVATE
    "${LLAMA_INCLUDE_DIR}"
    "${GGML_INCLUDE_DIR}"
)
target_link_libraries(vyron_llama_jni PRIVATE llama ggml ggml-cpu ggml-base)
target_link_options(vyron_llama_jni PRIVATE "-Wl,--no-undefined")

set_target_properties(vyron_llama_jni PROPERTIES
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/lib"
)
