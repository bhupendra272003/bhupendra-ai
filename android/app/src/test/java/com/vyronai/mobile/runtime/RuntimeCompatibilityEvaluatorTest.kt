package com.vyronai.mobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeCompatibilityEvaluatorTest {
    private val requirements = RuntimeModelRequirements(
        minimumAndroidApi = 26,
        supportedAbis = setOf("arm64-v8a"),
        minimumAvailableRamBytes = 512L,
        requiredFreeStorageBytes = 256L,
    )
    private val manifest = ModelRuntimeManifest(
        runtimeId = "vyron-cpu",
        minimumRuntimeVersion = "1.10",
        modelFormat = "gguf",
        deviceRequirements = requirements,
    )
    private val device = RuntimeDeviceProfile(
        androidApiLevel = 32,
        abi = "arm64-v8a",
        availableRamBytes = 1024L,
        availableStorageBytes = 1024L,
    )

    @Test
    fun acceptsMatchingRuntimeFormatVersionAndDevice() {
        val result = RuntimeCompatibilityEvaluator.evaluate(
            manifest,
            RuntimeDescriptor("vyron-cpu", "1.10.1", setOf("gguf")),
            device,
        )

        assertTrue(result.compatible)
        assertTrue(result.issues.isEmpty())
    }

    @Test
    fun rejectsRuntimeIdentityVersionAndFormatMismatches() {
        val result = RuntimeCompatibilityEvaluator.evaluate(
            manifest,
            RuntimeDescriptor("other-runtime", "1.9.99", setOf("safetensors")),
            device,
        )

        assertFalse(result.compatible)
        assertEquals(
            setOf(
                RuntimeCompatibilityIssue.RUNTIME_ID_MISMATCH,
                RuntimeCompatibilityIssue.RUNTIME_VERSION_TOO_OLD,
                RuntimeCompatibilityIssue.UNSUPPORTED_MODEL_FORMAT,
            ),
            result.issues,
        )
    }

    @Test
    fun reportsDeviceReadinessIssuesAlongsideRuntimeIssues() {
        val constrainedDevice = RuntimeDeviceProfile(
            androidApiLevel = 25,
            abi = "armeabi-v7a",
            availableRamBytes = 128L,
            availableStorageBytes = 64L,
        )

        val result = RuntimeCompatibilityEvaluator.evaluate(
            manifest,
            RuntimeDescriptor("vyron-cpu", "1.10", setOf("gguf")),
            constrainedDevice,
        )

        assertEquals(
            setOf(
                RuntimeCompatibilityIssue.UNSUPPORTED_ANDROID_VERSION,
                RuntimeCompatibilityIssue.UNSUPPORTED_ABI,
                RuntimeCompatibilityIssue.INSUFFICIENT_AVAILABLE_RAM,
                RuntimeCompatibilityIssue.INSUFFICIENT_FREE_STORAGE,
            ),
            result.issues,
        )
    }

    @Test
    fun comparesNumericVersionComponentsRatherThanStrings() {
        val result = RuntimeCompatibilityEvaluator.evaluate(
            manifest.copy(minimumRuntimeVersion = "1.9"),
            RuntimeDescriptor("vyron-cpu", "1.10", setOf("gguf")),
            device,
        )

        assertTrue(result.compatible)
    }

    @Test
    fun treatsTrailingZeroVersionComponentsAsEquivalent() {
        val result = RuntimeCompatibilityEvaluator.evaluate(
            manifest.copy(minimumRuntimeVersion = "1.10.0"),
            RuntimeDescriptor("vyron-cpu", "1.10", setOf("gguf")),
            device,
        )

        assertTrue(result.compatible)
        assertTrue(result.issues.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonNumericManifestVersion() {
        manifest.copy(minimumRuntimeVersion = "1.2-beta")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsRuntimeVersionOverflow() {
        RuntimeDescriptor("vyron-cpu", "999999999999999999999999", setOf("gguf"))
    }
}
