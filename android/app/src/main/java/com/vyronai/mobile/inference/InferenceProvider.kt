package com.vyronai.mobile.inference

/**
 * Runtime-neutral boundary for local text generation.
 *
 * Implementations must remain on-device and must never silently fall back to a
 * network service. The Android UI should depend on this contract, not on a
 * particular inference runtime.
 */
interface InferenceProvider {
    suspend fun generateReply(prompt: String): InferenceResult

    /** Rebuild the model-side conversation from a saved local transcript. */
    suspend fun restoreConversation(history: List<InferenceTurn>) = Unit
}

/** A single user/model turn used to seed a restored local conversation. */
data class InferenceTurn(val fromUser: Boolean, val text: String)

/** Explicit outcomes keep "model unavailable" distinct from an empty reply. */
sealed interface InferenceResult {
    data class Success(val text: String) : InferenceResult
    data object ModelNotReady : InferenceResult
    data object InsufficientResources : InferenceResult
    /** Native runtime failed; details are intentionally not exposed to chat history. */
    data object RuntimeFailure : InferenceResult
}
