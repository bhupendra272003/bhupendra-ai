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

    @Test fun doesNotRequireAbiWhenModelManifestLeavesItUnrestricted() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(35, "x86_64", 4096L, 8192L),
            requirements.copy(supportedAbis = emptySet())
        )
        assertTrue(result.ready)
    }

    @Test fun rejectsInvalidDeviceMeasurementsInsteadOfTreatingThemAsCompatible() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(0, " ", -1L, -1L),
            requirements
        )
        assertFalse(result.ready)
        assertEquals(setOf(RuntimeReadinessIssue.INVALID_DEVICE_PROFILE), result.issues)
    }

    @Test fun rejectsInvalidModelRequirementsBeforeComparingCapabilities() {
        val invalidRequirements = requirements.copy(
            minimumAndroidApi = 0,
            supportedAbis = setOf("arm64-v8a", " "),
            minimumAvailableRamBytes = 0L,
            requiredFreeStorageBytes = -1L
        )
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(35, "arm64-v8a", 4096L, 8192L),
            invalidRequirements
        )
        assertFalse(result.ready)
        assertEquals(setOf(RuntimeReadinessIssue.INVALID_MODEL_REQUIREMENTS), result.issues)
    }

    @Test fun reportsBothInvalidInputsWhenDeviceAndManifestAreMalformed() {
        val result = RuntimeReadinessEvaluator.evaluate(
            RuntimeDeviceProfile(0, "", -1L, -1L),
            requirements.copy(minimumAvailableRamBytes = 0L)
        )
        assertFalse(result.ready)
        assertEquals(
            setOf(
                RuntimeReadinessIssue.INVALID_DEVICE_PROFILE,
                RuntimeReadinessIssue.INVALID_MODEL_REQUIREMENTS
            ),
            result.issues
        )
    }
}
