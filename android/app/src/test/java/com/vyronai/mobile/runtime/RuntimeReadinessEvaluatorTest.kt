package com.vyronai.mobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeReadinessEvaluatorTest {
    private val requirements = RuntimeModelRequirements(
        minimumAndroidApi = 26,
        supportedAbis = setOf("arm64-v8a"),
        minimumAvailableRamBytes = 1024L,
        requiredFreeStorageBytes = 2048L
    )

    @Test fun acceptsDeviceMeetingEveryDeclaredRequirement() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(35, "arm64-v8a", 4096L, 8192L),
            requirements
        )
        assertTrue(result.ready)
        assertTrue(result.issues.isEmpty())
    }

    @Test fun reportsEveryUnsupportedOrInsufficientCapability() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(25, "armeabi-v7a", 512L, 1024L),
            requirements
        )
        assertFalse(result.ready)
        assertEquals(
            setOf(
                RuntimeReadinessIssue.UNSUPPORTED_ANDROID_VERSION,
                RuntimeReadinessIssue.UNSUPPORTED_ABI,
                RuntimeReadinessIssue.INSUFFICIENT_AVAILABLE_RAM,
                RuntimeReadinessIssue.INSUFFICIENT_FREE_STORAGE
            ),
            result.issues
        )
    }

    @Test fun acceptsAnyModelAbiSupportedByTheDevice() {
        val device = RuntimeDeviceProfile(
            androidApiLevel = 31,
            abi = "armeabi-v7a",
            availableRamBytes = 4096L,
            availableStorageBytes = 8192L,
            supportedAbis = setOf("armeabi-v7a", "arm64-v8a", "armeabi")
        )
        val arm64Requirements = requirements.copy(supportedAbis = setOf("arm64-v8a"))

        val result = RuntimeReadinessEvaluator.evaluate(device, arm64Requirements)

        assertTrue(result.ready)
        assertTrue(result.issues.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyDeviceAbiList() {
        RuntimeDeviceProfile(
            androidApiLevel = 31,
            abi = "arm64-v8a",
            availableRamBytes = 4096L,
            availableStorageBytes = 8192L,
            supportedAbis = emptySet()
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPrimaryAbiMissingFromSupportedAbiSet() {
        RuntimeDeviceProfile(
            androidApiLevel = 31,
            abi = "arm64-v8a",
            availableRamBytes = 4096L,
            availableStorageBytes = 8192L,
            supportedAbis = setOf("armeabi-v7a")
        )
    }

    @Test fun doesNotRequireAbiWhenModelManifestLeavesItUnrestricted() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(35, "x86_64", 4096L, 8192L),
            requirements.copy(supportedAbis = emptySet())
        )
        assertTrue(result.ready)
    }
}
