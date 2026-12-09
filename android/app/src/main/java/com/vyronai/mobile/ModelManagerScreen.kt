package com.vyronai.mobile

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyronai.mobile.models.*
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val MAX_MODEL_FILE_BYTES = 512L * 1024L * 1024L
private const val MINIMUM_FREE_SPACE_BYTES = 1024L * 1024L * 1024L

@Composable
fun ModelManagerScreen(context: Context, onBack: () -> Unit) {
    val appContext = remember(context) { context.applicationContext }
    val modelsDirectory = remember(appContext) { File(appContext.filesDir, "models") }
    val catalog = remember(modelsDirectory) { ModelAssetCatalog(modelsDirectory) }
    val store = remember(modelsDirectory) { ModelAssetStore(modelsDirectory, MAX_MODEL_FILE_BYTES, MINIMUM_FREE_SPACE_BYTES) }
    val repository = remember(appContext, store) { AndroidModelImportRepository(appContext, store) }
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf(emptyList<ModelAssetMetadata>()) }
    var busy by remember { mutableStateOf(false) }
    var verifyingModelId by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Model files remain private to this device.") }
    var expectedSha256 by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ModelAssetMetadata?>(null) }
    fun refresh() { models = catalog.listInstalled() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Importing and verifying selected file…"
            scope.launch {
                try {
                    val result = repository.importDocument(uri, expectedSha256.trim().takeIf { it.isNotEmpty() })
                    status = when (result) {
                        is ModelImportResult.Imported -> if (result.metadata.status == "EXPECTED_SHA256_MATCHED") {
                            "Imported ${result.metadata.displayName}. GGUF v2/v3 header recognized and supplied SHA-256 matched. This is not a full model parse or digital signature; confirm publisher, license, and runtime compatibility."
                        } else {
                            "Imported ${result.metadata.displayName}. GGUF v2/v3 header recognized and a local SHA-256 recorded, but file origin is unverified. Full model parsing, license, and runtime compatibility still need review."
                        }
                        is ModelImportResult.Rejected -> when (result.reason) {
                            RejectionReason.EMPTY_FILE -> "Rejected: selected file is empty."
                            RejectionReason.MODEL_TOO_LARGE -> "Rejected: file exceeds the 512 MiB safety limit."
                            RejectionReason.INSUFFICIENT_STORAGE -> "Rejected: insufficient free space while preserving the 1 GiB reserve."
                            RejectionReason.INVALID_EXPECTED_SHA256 -> "Rejected: invalid expected SHA-256."
                            RejectionReason.SHA256_MISMATCH -> "Rejected: SHA-256 verification failed."
                            RejectionReason.UNSUPPORTED_MODEL_FORMAT -> "Rejected: only GGUF model files are accepted by this importer."
                            RejectionReason.INVALID_GGUF_HEADER -> "Rejected: GGUF header is truncated, unsupported, or structurally implausible."
                        }
                        is ModelImportResult.Failed -> "Import failed: ${result.message}"
                    }
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    status = "Import failed: " + (error.message ?: "Unexpected error")
                    runCatching { refresh() }
                } finally {
                    busy = false
                }
            }
        }
    }
    LaunchedEffect(catalog) { refresh() }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete model?") },
            text = { Text("Permanently delete ${deleteTarget?.displayName} from this device? Conversations are not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    val selected = deleteTarget
                    deleteTarget = null
                    if (selected != null) {
                        status = if (catalog.delete(selected.id)) "Model deleted." else "Could not delete model."
                        refresh()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF0B1020)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BrandPageHeader(
            section = "Model manager",
            subtitle = "Private on-device model files",
            onBack = onBack
        )
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ON-DEVICE MODEL FILES", color = Color(0xFF70D6B2), style = MaterialTheme.typography.labelLarge)
                Text("Choose a file with Android's document picker. Imports are copied to app-private storage and SHA-256 is calculated while copying. Importing does not add an AI runtime or enable chat inference.", color = Color(0xFFD4DDF0), style = MaterialTheme.typography.bodySmall)
                Text("Current safeguards: 512 MiB file limit and 1 GiB free-space reserve. These storage limits do not prove that a model fits available RAM.", color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
                Text("Optional: paste the SHA-256 from the model publisher's official release page. A match confirms the selected bytes match that supplied digest; it is not a digital signature.", color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = expectedSha256,
                    onValueChange = { expectedSha256 = it.trim().take(64) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Expected publisher SHA-256 (optional)") },
                    placeholder = { Text("64 hexadecimal characters") },
                    singleLine = true,
                )
            }
        }
        Button(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Choose model file") }
        if (busy) CircularProgressIndicator()
        Text(status, color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
        Text("INSTALLED FILES (${models.size})", color = Color(0xFF8EA2C9), style = MaterialTheme.typography.labelLarge)
        if (models.isEmpty()) Text("No model files imported yet.", color = Color(0xFF91A0BA))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(models, key = { it.id }) { model ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF18243A))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(model.displayName, color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("${String.format(Locale.US, "%.1f MiB", model.sizeBytes / (1024.0 * 1024.0))} • ${model.status}", color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
                        Text("SHA-256: ${model.sha256}", color = Color(0xFF91A0BA), style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy && verifyingModelId == null,
                                onClick = {
                                    verifyingModelId = model.id
                                    scope.launch {
                                        try {
                                            val verification = catalog.verify(model)
                                            status = when (verification) {
                                                ModelAssetVerification.VERIFIED -> "Integrity check passed for " + model.displayName + ". This confirms file bytes only, not model authenticity or runtime compatibility."
                                                ModelAssetVerification.MISSING -> "Integrity check failed: model file is missing."
                                                ModelAssetVerification.SIZE_MISMATCH -> "Integrity check failed: file size differs from recorded metadata."
                                                ModelAssetVerification.HASH_MISMATCH -> "Integrity check failed: SHA-256 mismatch. Do not use this file."
                                                ModelAssetVerification.INVALID_ASSET -> "Integrity check could not safely validate this asset."
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            status = "Integrity check failed: " + (error.message ?: "Unexpected error")
                                        } finally {
                                            verifyingModelId = null
                                        }
                                    }
                                }
                            ) { Text(if (verifyingModelId == model.id) "Verifying…" else "Verify integrity") }
                            OutlinedButton(enabled = !busy && verifyingModelId == null, onClick = { deleteTarget = model }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}
