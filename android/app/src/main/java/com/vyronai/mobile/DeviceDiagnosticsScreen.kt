package com.vyronai.mobile

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import java.util.Locale

private data class DeviceDiagnostics(
    val androidVersion: String,
    val apiLevel: Int,
    val abis: String,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val lowRamDevice: Boolean
)

private fun collectDiagnostics(context: Context): DeviceDiagnostics {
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

private fun formatGiB(bytes: Long): String =
    String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))

private fun DeviceDiagnostics.toReportText(): String = listOf(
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

@Composable
fun DeviceDiagnosticsScreen(context: Context, onBack: () -> Unit) {
    var diagnostics by remember { mutableStateOf<DeviceDiagnostics?>(null) }
    var diagnosticsError by remember { mutableStateOf<String?>(null) }
    fun refreshDiagnostics() {
        try {
            diagnostics = collectDiagnostics(context.applicationContext)
            diagnosticsError = null
        } catch (error: Exception) {
            diagnostics = null
            diagnosticsError = error.message?.takeIf { it.isNotBlank() }
                ?: "Unable to read device diagnostics."
        }
    }
    LaunchedEffect(context) { refreshDiagnostics() }

    Column(
        modifier = Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DEVICE DIAGNOSTICS", color = Color.White, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(
            "Read-only device information. Values are calculated locally and are not sent anywhere.",
            color = Color(0xFFB9C7DE),
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = { refreshDiagnostics() },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Refresh diagnostics") }

        Button(
            onClick = {
                val info = diagnostics ?: return@Button
                try {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("VYRON AI device diagnostics", info.toReportText()))
                    Toast.makeText(context, "Device report copied. Paste it into this chat.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    Toast.makeText(
                        context,
                        error.message?.takeIf { it.isNotBlank() } ?: "Could not copy the device report.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            enabled = diagnostics != null,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Copy device report") }

        val info = diagnostics
        if (info == null) {
            Text(diagnosticsError ?: "Reading device information…", color = if (diagnosticsError == null) Color.White else Color(0xFFFFB4AB))
        } else {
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
                "Important: available RAM changes with running apps and system load. These readings do not guarantee that a model will load or run. Recheck after closing other apps; runtime benchmarking is still required.",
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
