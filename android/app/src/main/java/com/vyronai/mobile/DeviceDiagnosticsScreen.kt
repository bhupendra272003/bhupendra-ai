package com.vyronai.mobile

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyronai.mobile.runtime.AndroidRuntimeDeviceMetricsSource
import com.vyronai.mobile.runtime.RuntimeDeviceProfile
import com.vyronai.mobile.runtime.RuntimeDeviceProfileCollector
import java.util.Locale

private data class DeviceDiagnostics(
    val androidVersion: String,
    val apiLevel: Int,
    val abis: String,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val lowRamDevice: Boolean,
    val runtimeProfile: RuntimeDeviceProfile
)

private fun collectDiagnostics(context: Context): DeviceDiagnostics {
    val appContext = context.applicationContext
    val stats = StatFs(appContext.filesDir.absolutePath)
    val memoryManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo().also(memoryManager::getMemoryInfo)
    val profile = RuntimeDeviceProfileCollector(
        AndroidRuntimeDeviceMetricsSource(appContext)
    ).collect()
    return DeviceDiagnostics(
        androidVersion = Build.VERSION.RELEASE ?: "Unknown",
        apiLevel = Build.VERSION.SDK_INT,
        abis = Build.SUPPORTED_ABIS.joinToString().ifBlank { "Unknown" },
        availableStorageBytes = stats.availableBytes,
        totalStorageBytes = stats.totalBytes,
        availableRamBytes = memory.availMem,
        totalRamBytes = memory.totalMem,
        lowRamDevice = memoryManager.isLowRamDevice,
        runtimeProfile = profile
    )
}

private fun formatGiB(bytes: Long): String =
    String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))

@Composable
fun DeviceDiagnosticsScreen(context: Context, onBack: () -> Unit) {
    var diagnostics by remember { mutableStateOf<DeviceDiagnostics?>(null) }
    LaunchedEffect(context) { diagnostics = collectDiagnostics(context.applicationContext) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DEVICE & RUNTIME READINESS", color = Color.White, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(
            "Read-only device information. Values are calculated locally and are not sent anywhere.",
            color = Color(0xFFB9C7DE),
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = { diagnostics = collectDiagnostics(context.applicationContext) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Refresh device profile") }

        val info = diagnostics
        if (info == null) {
            Text("Reading device information…", color = Color.White)
        } else {
            DiagnosticCard("RUNTIME DEVICE PROFILE", listOf(
                "Profile capture: successful",
                "Android API: ${info.runtimeProfile.androidApiLevel}",
                "Primary ABI: ${info.runtimeProfile.abi.ifBlank { "Unknown" }}",
                "Available RAM: ${formatGiB(info.runtimeProfile.availableRamBytes)}",
                "Available app-data storage: ${formatGiB(info.runtimeProfile.availableStorageBytes)}"
            ))
            DiagnosticCard("MODEL COMPATIBILITY GATE", listOf(
                "Status: waiting for a selected model and its verified runtime requirements.",
                "The device profile is available, but no model has supplied minimum API, supported ABI, RAM, and storage requirements.",
                "A compatibility pass/fail result is intentionally not shown until those requirements are defined.",
                "File import and SHA-256 verification alone do not establish model format, authenticity, or runtime compatibility."
            ))
            DiagnosticCard("ANDROID", listOf(
                "Version: ${info.androidVersion}",
                "API level: ${info.apiLevel}"
            ))
            DiagnosticCard("CPU / ABI", listOf("Supported ABIs: ${info.abis}"))
            DiagnosticCard("INTERNAL DATA STORAGE", listOf(
                "Available on app data partition: ${formatGiB(info.availableStorageBytes)}",
                "Partition total: ${formatGiB(info.totalStorageBytes)}",
                "This is the app data filesystem, not a per-app quota."
            ))
            DiagnosticCard("SYSTEM MEMORY (RAM)", listOf(
                "Currently available: ${formatGiB(info.availableRamBytes)}",
                "Reported total: ${formatGiB(info.totalRamBytes)}",
                "Android low-RAM device flag: ${if (info.lowRamDevice) "Yes" else "No"}"
            ))
            Text(
                "Important: available RAM changes with running apps and system load. These readings do not guarantee that a model will load or run. Runtime benchmarking is still required.",
                color = Color(0xFFFFD18A),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun DiagnosticCard(title: String, lines: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Color(0xFF70D6B2), style = MaterialTheme.typography.labelLarge)
            lines.forEach { line ->
                Text(line, color = Color(0xFFD4DDF0), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
