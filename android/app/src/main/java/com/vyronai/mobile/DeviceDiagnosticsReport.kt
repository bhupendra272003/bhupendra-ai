package com.vyronai.mobile

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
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

internal fun collectDiagnostics(context: Context): DeviceDiagnostics {
    val stats = StatFs(context.filesDir.absolutePath)
    val memoryManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo().also(memoryManager::getMemoryInfo)
    return DeviceDiagnostics(
        androidVersion = Build.VERSION.RELEASE ?: "Unknown",
        apiLevel = Build.VERSION.SDK_INT,
        abis = Build.SUPPORTED_ABIS.joinToString().ifBlank { "Unknown" },
        availableStorageBytes = stats.availableBytes,
        totalStorageBytes = stats.totalBytes,
        availableRamBytes = memory.availMem,
        totalRamBytes = memory.totalMem,
        lowRamDevice = memoryManager.isLowRamDevice
    )
}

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
