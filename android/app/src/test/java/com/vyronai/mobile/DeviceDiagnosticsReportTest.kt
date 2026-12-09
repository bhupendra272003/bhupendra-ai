package com.vyronai.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceDiagnosticsReportTest {
    @Test fun formatsReportWithStableUnitsAndAllDeviceFields() {
        val report = DeviceDiagnostics(
            androidVersion = "14",
            apiLevel = 34,
            abis = "arm64-v8a",
            availableStorageBytes = 2L * 1024 * 1024 * 1024,
            totalStorageBytes = 8L * 1024 * 1024 * 1024,
            availableRamBytes = 1024L * 1024 * 1024,
            totalRamBytes = 4L * 1024 * 1024 * 1024,
            lowRamDevice = false
        ).toReportText()

        assertEquals(
            listOf(
                "VYRON AI device diagnostics",
                "Android version: 14",
                "Android API: 34",
                "Supported ABIs: arm64-v8a",
                "Available storage: 2.00 GiB",
                "Total storage partition: 8.00 GiB",
                "Available system RAM: 1.00 GiB",
                "Total system RAM: 4.00 GiB",
                "Android low-RAM device: No",
                "Note: values are read-only snapshots; they do not guarantee model compatibility or runtime performance."
            ).joinToString("\n"),
            report
        )
    }

    @Test fun reportMarksLowRamDevicesExplicitly() {
        val report = DeviceDiagnostics("13", 33, "arm64-v8a", 0, 0, 0, 0, true).toReportText()
        assertEquals(true, report.contains("Android low-RAM device: Yes"))
    }
}
