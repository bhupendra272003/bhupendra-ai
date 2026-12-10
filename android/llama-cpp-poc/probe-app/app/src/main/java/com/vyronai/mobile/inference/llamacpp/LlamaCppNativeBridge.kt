package com.vyronai.mobile.inference.llamacpp

internal class LlamaCppNativeBridge {
    external fun nativeInitialize(): String
    external fun nativeLoadModel(modelPath: String): String
    external fun nativeUnloadModel(): String
    external fun nativeShutdown()
}

internal sealed interface LlamaCppRuntimeProbeResult {
    data class Available(val systemInfo: String) : LlamaCppRuntimeProbeResult
    data class Unavailable(val reason: String) : LlamaCppRuntimeProbeResult
}

internal object LlamaCppRuntimeProbe {
    private val bridge = LlamaCppNativeBridge()
    @Volatile private var librariesLoaded = false
    @Volatile private var backendStarted = false
    @Volatile private var modelLoaded = false

    @Synchronized
    fun initialize(): LlamaCppRuntimeProbeResult {
        return try {
            if (!librariesLoaded) {
                System.loadLibrary("ggml-base")
                System.loadLibrary("ggml-cpu")
                System.loadLibrary("ggml")
                System.loadLibrary("llama")
                System.loadLibrary("vyron_llama_jni")
                librariesLoaded = true
            }
            val info = bridge.nativeInitialize()
            backendStarted = true
            LlamaCppRuntimeProbeResult.Available(info)
        } catch (error: LinkageError) {
            LlamaCppRuntimeProbeResult.Unavailable(
                error.message ?: "Native libraries could not be loaded"
            )
        } catch (error: SecurityException) {
            LlamaCppRuntimeProbeResult.Unavailable(
                error.message ?: "Native library loading was blocked"
            )
        } catch (error: RuntimeException) {
            LlamaCppRuntimeProbeResult.Unavailable(
                error.message ?: "Native backend initialization failed"
            )
        }
    }

    @Synchronized
    fun loadModel(modelPath: String): String {
        check(backendStarted) { "Initialize the native backend first" }
        check(!modelLoaded) { "Unload the current model first" }
        val result = bridge.nativeLoadModel(modelPath)
        modelLoaded = result.startsWith("PASS:")
        return result
    }

    @Synchronized
    fun unloadModel(): String {
        if (!librariesLoaded || !backendStarted || !modelLoaded) {
            modelLoaded = false
            return "PASS: no model was loaded"
        }
        val result = bridge.nativeUnloadModel()
        if (result.startsWith("PASS:")) modelLoaded = false
        return result
    }

    @Synchronized
    fun shutdown() {
        if (librariesLoaded && backendStarted) {
            bridge.nativeShutdown()
            modelLoaded = false
            backendStarted = false
        }
    }
}
