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
    jstring result = env->NewStringUTF(
        system_info != nullptr ? system_info : "llama.cpp backend initialized"
    );
    if (result == nullptr) {
        // JNI may return null when string allocation fails. Do not leave the
        // backend initialized when Kotlin cannot receive the success result.
        if (backend_initialized) {
            llama_backend_free();
            backend_initialized = false;
        }
        return nullptr;
    }
    return result;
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
