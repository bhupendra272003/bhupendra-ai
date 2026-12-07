package com.vyronai.mobile.inference

import android.app.ActivityManager
import android.os.Build
import android.os.SystemClock
import android.os.StatFs
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt-in device test for a genuine .litertlm file.
 *
 * CI only compiles this test. Execute it on a physical device with a compatible
 * model and explicit provenance arguments. The expected hash identifies bytes;
 * it does not authenticate the publisher or prove the model license.
 */
@RunWith(AndroidJUnit4::class)
class LiteRtLmRealModelInstrumentedTest {
    @Test
    fun loadsModelAndGeneratesNonEmptyLocalReply() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val modelPath = arguments.getString("modelPath")
            ?: throw AssertionError("Missing instrumentation argument: modelPath")
        val expectedSha256 = arguments.getString("modelSha256")?.lowercase()
            ?: throw AssertionError("Missing instrumentation argument: modelSha256")
        val modelSource = arguments.getString("modelSource")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw AssertionError("Missing instrumentation argument: modelSource")
        val modelRevision = arguments.getString("modelRevision")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw AssertionError("Missing instrumentation argument: modelRevision")

        assertTrue("modelSha256 must be 64 hexadecimal characters", SHA256_PATTERN.matches(expectedSha256))
        val modelFile = File(modelPath).canonicalFile
        assertTrue("Model file does not exist: $modelPath", modelFile.isFile)
        assertTrue("Model file is empty: $modelPath", modelFile.length() > 0L)
        assertTrue("Expected a .litertlm model file", modelFile.name.endsWith(".litertlm", ignoreCase = true))
        assertEquals("Model SHA-256 does not match the supplied expected digest", expectedSha256, sha256(modelFile))

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val memoryInfo = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val storage = StatFs(context.filesDir.absolutePath)
        val deviceEvidence = "device=${Build.MANUFACTURER} ${Build.MODEL}; api=${Build.VERSION.SDK_INT}; " +
            "abis=${Build.SUPPORTED_ABIS.joinToString()}; availableRamBytes=${memoryInfo.availMem}; " +
            "freeAppStorageBytes=${storage.availableBytes}; modelBytes=${modelFile.length()}; " +
            "modelSha256=$expectedSha256; modelSource=$modelSource; modelRevision=$modelRevision"
        Log.i(TAG, "START $deviceEvidence")

        val cacheDirectory = File(context.cacheDir, "litertlm-instrumentation")
        val provider = LiteRtLmInferenceProvider(
            modelFile = modelFile,
            cacheDirectory = cacheDirectory,
            systemInstruction = "You are a local runtime validation assistant. Reply briefly."
        )

        try {
            val startedAt = SystemClock.elapsedRealtime()
            val result = provider.generateReply("Reply with the single word READY.")
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            assertTrue(
                "Expected successful native LiteRT-LM generation; got $result",
                result is InferenceResult.Success &&
                    (result as InferenceResult.Success).text.isNotBlank()
            )
            Log.i(TAG, "PASS elapsedMs=$elapsedMs $deviceEvidence")
        } finally {
            provider.close()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val TAG = "VyronModelValidation"
        val SHA256_PATTERN = Regex("^[a-f0-9]{64}$")
    }
}
