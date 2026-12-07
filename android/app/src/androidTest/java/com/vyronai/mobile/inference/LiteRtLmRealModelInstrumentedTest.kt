package com.vyronai.mobile.inference

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt-in device test for a genuine .litertlm file.
 *
 * CI only compiles this test. Execute it on a physical device with a compatible
 * model supplied through the instrumentation argument documented in
 * docs/ANDROID_M47_REAL_MODEL_VALIDATION.md.
 */
@RunWith(AndroidJUnit4::class)
class LiteRtLmRealModelInstrumentedTest {
    @Test
    fun loadsModelAndGeneratesNonEmptyLocalReply() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val modelPath = arguments.getString("modelPath")
            ?: throw AssertionError("Missing instrumentation argument: modelPath")
        val modelFile = File(modelPath).canonicalFile

        assertTrue("Model file does not exist: $modelPath", modelFile.isFile)
        assertTrue("Model file is empty: $modelPath", modelFile.length() > 0L)
        assertTrue("Expected a .litertlm model file", modelFile.name.endsWith(".litertlm", ignoreCase = true))

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheDirectory = File(context.cacheDir, "litertlm-instrumentation")
        val provider = LiteRtLmInferenceProvider(
            modelFile = modelFile,
            cacheDirectory = cacheDirectory,
            systemInstruction = "You are a local runtime validation assistant. Reply briefly."
        )

        try {
            val result = provider.generateReply("Reply with the single word READY.")
            assertTrue(
                "Expected successful native LiteRT-LM generation; got $result",
                result is InferenceResult.Success &&
                    (result as InferenceResult.Success).text.isNotBlank()
            )
        } finally {
            provider.close()
        }
    }
}
