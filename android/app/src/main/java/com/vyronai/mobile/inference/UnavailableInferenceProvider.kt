package com.vyronai.mobile.inference

/**
 * Safe default until a real on-device runtime and model pass device validation.
 * This provider never sends prompts to a network service.
 */
class UnavailableInferenceProvider : InferenceProvider {
    override suspend fun generateReply(prompt: String): InferenceResult =
        InferenceResult.ModelNotReady
}
