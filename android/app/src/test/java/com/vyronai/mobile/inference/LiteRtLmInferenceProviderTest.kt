package com.vyronai.mobile.inference

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LiteRtLmInferenceProviderTest {
    @Test
    fun missingModelReturnsModelNotReadyWithoutStartingNativeRuntime() = runBlocking {
        val root = Files.createTempDirectory("vyron-m40-").toFile()
        val provider = LiteRtLmInferenceProvider(
            modelFile = File(root, "missing.litertlm"),
            cacheDirectory = File(root, "cache")
        )
        try {
            assertEquals(InferenceResult.ModelNotReady, provider.generateReply("Hello"))
        } finally {
            provider.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun blankPromptDoesNotInitializeRuntime() = runBlocking {
        val root = Files.createTempDirectory("vyron-m40-").toFile()
        val provider = LiteRtLmInferenceProvider(
            modelFile = File(root, "missing.litertlm"),
            cacheDirectory = File(root, "cache")
        )
        try {
            assertEquals(InferenceResult.Success(""), provider.generateReply("   "))
        } finally {
            provider.close()
            root.deleteRecursively()
        }
    }
}
