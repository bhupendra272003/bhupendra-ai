package com.vyronai.mobile

import java.util.Locale

internal data class DeviceDiagnostics(
    val androidVersion: String,
    val apiLevel: Int,
    val abis: String,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val lowRamDevice: Boolean
)

internal fun formatGiB(bytes: Long): String =
    String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))

internal fun DeviceDiagnostics.toReportText(): String = listOf(
    "VYRON AI device diagnostics",
    "Android version: $androidVersion",
    "Android API: $apiLevel",
    "Supported ABIs: $abis",
    "Available storage: ${formatGiB(availableStorageBytes)}",
    "Total storage partition: ${formatGiB(totalStorageBytes)}",
    "Available system RAM: ${formatGiB(availableRamBytes)}",
    "Total system RAM: ${formatGiB(totalRamBytes)}",
    "Android low-RAM device: ${if (lowRamDevice) "Yes" else "No"}",
    "Note: values are read-only snapshots; they do not guarantee model compatibility or runtime performance."
).joinToString("\n")
