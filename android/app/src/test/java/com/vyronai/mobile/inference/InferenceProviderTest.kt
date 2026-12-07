package com.vyronai.mobile.inference

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceProviderTest {
    @Test
    fun fakeProviderReturnsLocalReply() = runBlocking {
        val provider = FakeInferenceProvider { prompt -> "Local: $prompt" }

        val result = provider.generateReply("Hello")

        assertEquals(InferenceResult.Success("Local: Hello"), result)
    }

    @Test
    fun fakeProviderCanReportModelNotReady() = runBlocking {
        val provider = FakeInferenceProvider { null }

        val result = provider.generateReply("Hello")

        assertTrue(result is InferenceResult.ModelNotReady)
    }

    private class FakeInferenceProvider(
        private val reply: (String) -> String?
    ) : InferenceProvider {
        override suspend fun generateReply(prompt: String): InferenceResult {
            val text = reply(prompt) ?: return InferenceResult.ModelNotReady
            return InferenceResult.Success(text)
        }
    }
}
