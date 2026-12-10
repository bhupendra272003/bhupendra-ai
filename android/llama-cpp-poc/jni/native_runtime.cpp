#include <jni.h>
#include <llama.h>

#include <mutex>

namespace {
std::mutex backend_mutex;
bool backend_initialized = false;
llama_model * loaded_model = nullptr;

jstring result_string(JNIEnv *env, const char *value) {
    return env->NewStringUTF(value != nullptr ? value : "Unknown native result");
}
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
    jstring result = result_string(
        env,
        system_info != nullptr ? system_info : "llama.cpp backend initialized"
    );
    if (result == nullptr) {
        if (backend_initialized) {
            llama_backend_free();
            backend_initialized = false;
        }
        return nullptr;
    }
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_vyronai_mobile_inference_llamacpp_LlamaCppNativeBridge_nativeLoadModel(
    JNIEnv *env,
    jobject /* thiz */,
    jstring model_path
) {
    std::lock_guard<std::mutex> lock(backend_mutex);

    if (!backend_initialized) {
        return result_string(env, "FAIL: native backend is not initialized");
    }
    if (loaded_model != nullptr) {
        return result_string(env, "FAIL: a model is already loaded; unload it first");
    }
    if (model_path == nullptr) {
        return result_string(env, "FAIL: model path is empty");
    }

    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (path == nullptr) {
        return result_string(env, "FAIL: could not read model path");
    }

    llama_model_params params = llama_model_default_params();
    params.n_gpu_layers = 0;
    params.load_mode = LLAMA_LOAD_MODE_MMAP;
    loaded_model = llama_model_load_from_file(path, params);
    env->ReleaseStringUTFChars(model_path, path);

    if (loaded_model == nullptr) {
        return result_string(env, "FAIL: llama.cpp could not load this GGUF model");
    }
    return result_string(env, "PASS: GGUF model loaded; token generation is not implemented in this phase");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_vyronai_mobile_inference_llamacpp_LlamaCppNativeBridge_nativeUnloadModel(
    JNIEnv *env,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(backend_mutex);
    if (loaded_model == nullptr) {
        return result_string(env, "PASS: no model was loaded");
    }
    llama_model_free(loaded_model);
    loaded_model = nullptr;
    return result_string(env, "PASS: model resources released");
}

extern "C" JNIEXPORT void JNICALL
Java_com_vyronai_mobile_inference_llamacpp_LlamaCppNativeBridge_nativeShutdown(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(backend_mutex);

    if (loaded_model != nullptr) {
        llama_model_free(loaded_model);
        loaded_model = nullptr;
    }
    if (backend_initialized) {
        llama_backend_free();
        backend_initialized = false;
    }
}
