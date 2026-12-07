package com.vyronai.mobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeDeviceProfileCollectorTest {
    @Test
    fun mapsPlatformMetricsIntoRuntimeProfileWithoutChangingValues() {
        val expected = RuntimeDeviceProfile(
            androidApiLevel = 30,
            abi = "armeabi-v7a",
            availableRamBytes = 512L * 1024L * 1024L,
            availableStorageBytes = 2L * 1024L * 1024L * 1024L
        )
        val collector = RuntimeDeviceProfileCollector(
            RuntimeDeviceMetricsSource {
                RuntimeDeviceMetrics(
                    androidApiLevel = expected.androidApiLevel,
                    primaryAbi = expected.abi,
                    availableRamBytes = expected.availableRamBytes,
                    availableStorageBytes = expected.availableStorageBytes
                )
            }
        )

        assertEquals(expected, collector.collect())
    }

    @Test
    fun collectedProfileCanBePassedDirectlyToReadinessEvaluator() {
        val collector = RuntimeDeviceProfileCollector(
            RuntimeDeviceMetricsSource {
                RuntimeDeviceMetrics(
                    androidApiLevel = 30,
                    primaryAbi = "armeabi-v7a",
                    availableRamBytes = 256L,
                    availableStorageBytes = 4096L
                )
            }
        )
        val requirements = RuntimeModelRequirements(
            minimumAndroidApi = 26,
            supportedAbis = setOf("arm64-v8a"),
            minimumAvailableRamBytes = 1024L,
            requiredFreeStorageBytes = 2048L
        )

        val readiness = RuntimeReadinessEvaluator.evaluate(
            collector.collect(),
            requirements
        )

        assertTrue(readiness.issues.contains(RuntimeReadinessIssue.UNSUPPORTED_ABI))
        assertTrue(readiness.issues.contains(RuntimeReadinessIssue.INSUFFICIENT_AVAILABLE_RAM))
        assertTrue(readiness.ready.not())
    }
}
