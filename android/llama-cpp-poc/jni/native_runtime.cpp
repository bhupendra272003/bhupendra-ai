#include <jni.h>
#include <llama.h>

#include <mutex>

namespace {
std::mutex backend_mutex;
bool backend_initialized = false;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_vyronai_mobile_inference_llamacpp_LlamaCppNativeBridge_nativeInitialize(
    JNIEnv *env,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(backend_mutex);

    if (!backend_initialized) {
        llama_backend_init();
        backend_initialized = true;
    }

    const char *system_info = llama_print_system_info();
    return env->NewStringUTF(system_info != nullptr ? system_info : "llama.cpp backend initialized");
}

extern "C" JNIEXPORT void JNICALL
Java_com_vyronai_mobile_inference_llamacpp_LlamaCppNativeBridge_nativeShutdown(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(backend_mutex);

    if (backend_initialized) {
        llama_backend_free();
        backend_initialized = false;
    }
}
