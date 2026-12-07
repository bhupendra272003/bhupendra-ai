package com.vyronai.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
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
    val supportedAbis: String,
    val runtimeProfile: RuntimeDeviceProfile
)

private fun collectDiagnostics(context: Context): DeviceDiagnostics {
    val appContext = context.applicationContext
    val profile = RuntimeDeviceProfileCollector(
        AndroidRuntimeDeviceMetricsSource(appContext)
    ).collect()
    return DeviceDiagnostics(
        androidVersion = Build.VERSION.RELEASE ?: "Unknown",
        apiLevel = Build.VERSION.SDK_INT,
        supportedAbis = Build.SUPPORTED_ABIS.joinToString().ifBlank { "Unknown" },
        runtimeProfile = profile
    )
}

private fun formatGiB(bytes: Long): String =
    String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))

/**
 * Copies only the small set of non-identifying values needed for model preflight.
 * Deliberately excludes manufacturer/model, total RAM, total storage, and identifiers.
 */
private fun buildShareableReport(info: DeviceDiagnostics): String = buildString {
    appendLine("BHUPENDRA'S AI — SAFE DEVICE READINESS SUMMARY")
    appendLine("Android version: ${info.androidVersion}")
    appendLine("Android API: ${info.apiLevel}")
    appendLine("Supported ABIs: ${info.supportedAbis}")
    appendLine("Primary ABI: ${info.runtimeProfile.abi.ifBlank { "Unknown" }}")
    appendLine("Available RAM: ${formatGiB(info.runtimeProfile.availableRamBytes)}")
    appendLine("Available app-data storage: ${formatGiB(info.runtimeProfile.availableStorageBytes)}")
    appendLine()
    appendLine("This summary excludes device identifiers, manufacturer/model, total RAM, and total storage.")
    appendLine("It does not prove that a specific AI model is compatible.")
}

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
            "Privacy-first diagnostics. Values are calculated locally and are not sent anywhere. No IMEI, serial number, account, contact, location, or network details are read.",
            color = Color(0xFFB9C7DE),
            style = MaterialTheme.typography.bodySmall
        )

        Button(
            onClick = { diagnostics = collectDiagnostics(context.applicationContext) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Refresh device profile") }

        val info = diagnostics
        if (info == null) {
            Text("Reading the small set of runtime requirements…", color = Color.White)
        } else {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("Bhupendra's AI safe device readiness summary", buildShareableReport(info))
                    )
                    Toast.makeText(context, "Safe technical summary copied.", Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Copy safe technical summary") }

            DiagnosticCard("RUNTIME REQUIREMENTS", listOf(
                "Android API: ${info.runtimeProfile.androidApiLevel}",
                "Primary ABI: ${info.runtimeProfile.abi.ifBlank { "Unknown" }}",
                "Available RAM: ${formatGiB(info.runtimeProfile.availableRamBytes)}",
                "Available app-data storage: ${formatGiB(info.runtimeProfile.availableStorageBytes)}"
            ))
            DiagnosticCard("ANDROID PLATFORM", listOf(
                "Version: ${info.androidVersion}",
                "API level: ${info.apiLevel}",
                "Supported ABIs: ${info.supportedAbis}"
            ))
            DiagnosticCard("MODEL COMPATIBILITY", listOf(
                "Status: waiting for a selected model and its verified runtime requirements.",
                "The device profile alone cannot prove that a model will load or run.",
                "A real-device inference and memory test is still required."
            ))
            Text(
                "Only the six technical fields above are included when you copy the summary. Available RAM and storage can change while apps are running.",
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
