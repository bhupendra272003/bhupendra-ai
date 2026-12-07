package com.vyronai.mobile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyronai.mobile.inference.ModelRuntimeActivationResult
import com.vyronai.mobile.inference.ModelRuntimeActivationService
import com.vyronai.mobile.inference.InferenceProvider
import com.vyronai.mobile.models.*
import com.vyronai.mobile.runtime.AndroidRuntimeDeviceMetricsSource
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.launch

private const val MAX_MODEL_FILE_BYTES = 512L * 1024L * 1024L
private const val MINIMUM_FREE_SPACE_BYTES = 1024L * 1024L * 1024L
private const val MAX_RUNTIME_MANIFEST_BYTES = 16 * 1024
private const val STARTER_MODEL_SHA256 = "8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e"
private const val STARTER_MODEL_MANIFEST = """schema_version=1
model_format=LITERT_LM
runtime_id=litert-lm
model_sha256=8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e
minimum_android_api=26
supported_abis=arm64-v8a
minimum_available_ram_bytes=0
required_free_storage_bytes=0
"""

@Composable
fun ModelManagerScreen(
    context: Context,
    onBack: () -> Unit,
    onProviderActivated: (InferenceProvider) -> Unit
) {
    val appContext = remember(context) { context.applicationContext }
    val modelsDirectory = remember(appContext) { File(appContext.filesDir, "models") }
    val catalog = remember(modelsDirectory) { ModelAssetCatalog(modelsDirectory) }
    val store = remember(modelsDirectory) { ModelAssetStore(modelsDirectory, MAX_MODEL_FILE_BYTES, MINIMUM_FREE_SPACE_BYTES) }
    val repository = remember(appContext, store) { AndroidModelImportRepository(appContext, store) }
    val activationService = remember(modelsDirectory, appContext) {
        ModelRuntimeActivationService(
            modelsDirectory = modelsDirectory,
            metricsSource = AndroidRuntimeDeviceMetricsSource(appContext),
            cacheDirectory = File(appContext.cacheDir, "litertlm")
        )
    }
    val scope = rememberCoroutineScope()
    var models by remember { mutableStateOf(emptyList<ModelAssetMetadata>()) }
    var busy by remember { mutableStateOf(false) }
    var verifyingModelId by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Model files remain private to this device.") }
    var deleteTarget by remember { mutableStateOf<ModelAssetMetadata?>(null) }
    var selectedModel by remember { mutableStateOf<ModelAssetMetadata?>(null) }
    var manifestText by remember { mutableStateOf<String?>(null) }
    var manifestName by remember { mutableStateOf<String?>(null) }
    fun refresh() { models = catalog.listInstalled() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Importing and verifying selected file…"
            scope.launch {
                val result = repository.importDocument(uri)
                status = when (result) {
                    is ModelImportResult.Imported -> {
                        if (result.metadata.sha256 == STARTER_MODEL_SHA256) {
                            selectedModel = result.metadata
                            manifestText = STARTER_MODEL_MANIFEST
                            manifestName = "SmolLM2 360M starter profile"
                            "Recognized the official SmolLM2 360M text-chat model by SHA-256. Starter profile loaded; publisher RAM minimum is unspecified, so device memory/performance still need real testing."
                        } else {
                            selectedModel = result.metadata
                            manifestText = null
                            manifestName = null
                            "Imported ${result.metadata.displayName}. File integrity recorded; choose a matching runtime manifest to activate."
                        }
                    }
                    is ModelImportResult.Rejected -> when (result.reason) {
                        RejectionReason.EMPTY_FILE -> "Rejected: selected file is empty."
                        RejectionReason.MODEL_TOO_LARGE -> "Rejected: file exceeds the 512 MiB safety limit."
                        RejectionReason.INSUFFICIENT_STORAGE -> "Rejected: insufficient free space while preserving the 1 GiB reserve."
                        RejectionReason.INVALID_EXPECTED_SHA256 -> "Rejected: invalid expected SHA-256."
                        RejectionReason.SHA256_MISMATCH -> "Rejected: SHA-256 verification failed."
                    }
                    is ModelImportResult.Failed -> "Import failed: ${result.message}"
                }
                refresh()
                busy = false
            }
        }
    }

    val manifestPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            scope.launch {
                val loaded = try {
                    appContext.contentResolver.openInputStream(uri)?.use { it.readBoundedUtf8(MAX_RUNTIME_MANIFEST_BYTES) }
                        ?: throw IllegalStateException("Could not open selected manifest.")
                } catch (error: Exception) {
                    null.also { status = "Manifest could not be read: ${error.message ?: "invalid file"}" }
                }
                if (loaded != null) {
                    manifestText = loaded
                    manifestName = uri.lastPathSegment?.substringAfterLast('/') ?: "selected manifest"
                    status = "Manifest loaded. Select an imported model and run activation checks."
                }
                busy = false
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
                        if (selectedModel?.id == selected.id) selectedModel = null
                        status = if (catalog.delete(selected.id)) "Model deleted." else "Could not delete model."
                        refresh()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }

    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MODEL MANAGER", style = MaterialTheme.typography.titleLarge, color = Color.White)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ON-DEVICE MODEL FILES", color = Color(0xFF70D6B2), style = MaterialTheme.typography.labelLarge)
                Text("Imports are copied to app-private storage and SHA-256 is calculated while copying. Runtime activation additionally requires a matching manifest and passing device checks.", color = Color(0xFFD4DDF0), style = MaterialTheme.typography.bodySmall)
                Text("Current safeguards: 512 MiB file limit and 1 GiB free-space reserve. These limits do not guarantee that a model fits available RAM.", color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/main/SmolLM2_360M_instruct.litertlm")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Get official SmolLM2 360M model • 374 MB") }
        Text("Text-chat starter model • Apache-2.0 • download is opened in your browser; Bhupendra's AI never downloads models automatically.", color = Color(0xFF91A0BA), style = MaterialTheme.typography.bodySmall)
        Button(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Choose model file") }
        OutlinedButton(enabled = !busy, onClick = { manifestPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (manifestName == null) "Choose runtime manifest (.properties)" else "Manifest: ${manifestName}")
        }
        if (manifestText != null) {
            Text("Manifest loaded • SHA-256 binding will be checked during activation.", color = Color(0xFF70D6B2), style = MaterialTheme.typography.bodySmall)
        }
        if (busy) CircularProgressIndicator()
        Text(status, color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
        Text("INSTALLED FILES (${models.size})", color = Color(0xFF8EA2C9), style = MaterialTheme.typography.labelLarge)
        if (models.isEmpty()) Text("No model files imported yet.", color = Color(0xFF91A0BA))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(models, key = { it.id }) { model ->
                val selected = selectedModel?.id == model.id
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) Color(0xFF203B50) else Color(0xFF18243A)
                    )
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(model.displayName, color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("${String.format(Locale.US, "%.1f MiB", model.sizeBytes / (1024.0 * 1024.0))} • ${model.status}", color = Color(0xFFB9C7DE), style = MaterialTheme.typography.bodySmall)
                        Text("SHA-256: ${model.sha256.take(16)}…", color = Color(0xFF91A0BA), style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy && verifyingModelId == null,
                                onClick = {
                                    verifyingModelId = model.id
                                    scope.launch {
                                        val verification = catalog.verify(model)
                                        status = when (verification) {
                                            ModelAssetVerification.VERIFIED -> "Integrity check passed for " + model.displayName + ". This confirms file bytes only, not model authenticity or runtime compatibility."
                                            ModelAssetVerification.MISSING -> "Integrity check failed: model file is missing."
                                            ModelAssetVerification.SIZE_MISMATCH -> "Integrity check failed: file size differs from recorded metadata."
                                            ModelAssetVerification.HASH_MISMATCH -> "Integrity check failed: SHA-256 mismatch. Do not use this file."
                                            ModelAssetVerification.INVALID_ASSET -> "Integrity check could not safely validate this asset."
                                        }
                                        verifyingModelId = null
                                    }
                                }
                            ) { Text(if (verifyingModelId == model.id) "Verifying…" else "Verify integrity") }
                            OutlinedButton(
                                enabled = !busy && verifyingModelId == null,
                                onClick = { selectedModel = model; status = "Selected ${model.displayName}. Choose a matching runtime manifest." }
                            ) { Text(if (selected) "Selected" else "Select") }
                            OutlinedButton(enabled = !busy && verifyingModelId == null, onClick = { deleteTarget = model }) { Text("Delete") }
                        }
                        Button(
                            enabled = !busy && verifyingModelId == null && selected && manifestText != null,
                            onClick = {
                                busy = true
                                scope.launch {
                                    val chosenManifest = manifestText.orEmpty()
                                    when (val result = activationService.activate(model, chosenManifest)) {
                                        is ModelRuntimeActivationResult.Rejected -> status = "Activation blocked: ${result.reason}"
                                        is ModelRuntimeActivationResult.Activated -> {
                                            status = "Preflight passed. Provider connected to Bhupendra's AI. Native model initialization runs on-device; the first message retries if initialization failed."
                                            onProviderActivated(result.provider)
                                        }
                                    }
                                    busy = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D7D70))
                        ) { Text("Verify and activate for chat") }
                    }
                }
            }
        }
    }
}

private fun InputStream.readBoundedUtf8(maxBytes: Int): String {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        if (count == 0) continue
        if (output.size() + count > maxBytes) {
            throw IllegalArgumentException("Manifest exceeds the 16 KiB size limit.")
        }
        output.write(buffer, 0, count)
    }
    return output.toString(Charsets.UTF_8.name())
}
