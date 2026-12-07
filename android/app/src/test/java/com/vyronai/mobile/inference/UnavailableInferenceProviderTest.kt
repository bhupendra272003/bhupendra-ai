package com.vyronai.mobile.inference

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnavailableInferenceProviderTest {
    @Test
    fun reportsModelNotReadyWithoutGeneratingAReply() = runBlocking {
        val result = UnavailableInferenceProvider().generateReply("Keep this local")

        assertEquals(InferenceResult.ModelNotReady, result)
    }
}
