package com.vyronai.mobile.inference.llamacpp

/**
 * JNI declarations for the isolated llama.cpp runtime probe.
 *
 * This bridge is not registered as the production InferenceProvider. It is
 * called only by an explicit diagnostic/probe action after native libraries
 * have been packaged and validated on a physical device.
 */
internal class LlamaCppNativeBridge {
    external fun nativeInitialize(): String
    external fun nativeShutdown()
}

/** Result of checking whether the optional native probe can be loaded. */
sealed interface LlamaCppRuntimeProbeResult {
    data class Available(val systemInfo: String) : LlamaCppRuntimeProbeResult
    data class Unavailable(val reason: String) : LlamaCppRuntimeProbeResult
}

/**
 * Loads libraries in dependency order and exposes an explicit backend probe.
 * Merely referencing this object does not load native code or change the
 * production inference provider.
 */
internal object LlamaCppRuntimeProbe {
    private val bridge = LlamaCppNativeBridge()
    @Volatile private var librariesLoaded = false
    @Volatile private var backendStarted = false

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
                error.message ?: "Native llama.cpp libraries could not be loaded"
            )
        } catch (error: SecurityException) {
            LlamaCppRuntimeProbeResult.Unavailable(
                error.message ?: "Native library loading was blocked"
            )
        }
    }

    @Synchronized
    fun shutdown() {
        if (librariesLoaded && backendStarted) {
            bridge.nativeShutdown()
            backendStarted = false
        }
    }
}
