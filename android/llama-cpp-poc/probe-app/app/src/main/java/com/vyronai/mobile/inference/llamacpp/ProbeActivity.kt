package com.vyronai.mobile.inference.llamacpp

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.vyronai.mobile.BuildConfig
import com.vyronai.mobile.R
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import java.util.concurrent.Executors

class ProbeActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var initializeButton: Button
    private lateinit var importButton: Button
    private lateinit var loadButton: Button
    private lateinit var unloadButton: Button
    private lateinit var shutdownButton: Button
    private lateinit var copyReportButton: Button
    private var initializationStatus = "NOT RUN"
    private var shutdownStatus = "NOT RUN"
    private var modelImportStatus = "NOT RUN"
    private var modelLoadStatus = "NOT RUN"
    private var nativeSystemInfo = "Not available"
    private var modelPath: String? = null
    private var modelSha256 = "Not available"
    private var modelSizeBytes = 0L
    private var modelLoaded = false
    private var busy = false
    private var lastError = "None"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply { textSize = 14f; setTextIsSelectable(true); setPadding(24, 24, 24, 24) }
        initializeButton = Button(this).apply { text = "Initialize native backend"; setOnClickListener { initializeBackend() } }
        importButton = Button(this).apply { text = "Choose GGUF model file"; setOnClickListener { chooseModel() } }
        loadButton = Button(this).apply { text = "Load selected model"; isEnabled = false; setOnClickListener { loadModel() } }
        unloadButton = Button(this).apply { text = "Unload model"; isEnabled = false; setOnClickListener { unloadModel() } }
        shutdownButton = Button(this).apply { text = "Shutdown backend"; isEnabled = false; setOnClickListener { shutdownBackend() } }
        copyReportButton = Button(this).apply { text = "Copy device test report"; setOnClickListener { copyReport() } }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 24, 20, 24)
            addView(ImageView(this@ProbeActivity).apply {
                setImageResource(R.drawable.bcr_group_logo)
                contentDescription = "BCR GROUP official company logo"
                adjustViewBounds = true
                maxHeight = 220
                setPadding(8, 8, 8, 16)
            })
            addView(TextView(this@ProbeActivity).apply { text = "VYRON AI"; textSize = 20f })
            addView(TextView(this@ProbeActivity).apply { text = "Offline native runtime diagnostic"; textSize = 14f })
            addView(initializeButton)
            addView(importButton)
            addView(loadButton)
            addView(unloadButton)
            addView(shutdownButton)
            addView(copyReportButton)
            addView(status)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        refreshReport()
    }

    private fun chooseModel() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
        }
        startActivityForResult(intent, REQUEST_MODEL)
    }

    @Deprecated("Used by this isolated diagnostic activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_MODEL && resultCode == RESULT_OK) data?.data?.let(::importModel)
    }

    private fun importModel(uri: Uri) {
        if (busy) return
        setBusy(true, "Importing selected model into private app storage…")
        executor.execute {
            try {
                val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
                val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                require(memory.availMem >= MIN_AVAILABLE_RAM) { "Available RAM is below the 700 MiB diagnostic safety threshold" }
                val temporary = File(filesDir, "diagnostic-model.gguf.tmp")
                val destination = File(filesDir, "diagnostic-model.gguf")
                var total = 0L
                val digest = MessageDigest.getInstance("SHA-256")
                contentResolver.openInputStream(uri)?.buffered()?.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_MODEL_BYTES) { "Model exceeds the 500 MiB diagnostic import limit" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: error("Android could not open the selected document")
                require(total >= 8L) { "File is too small to be a GGUF model" }
                val header = ByteArray(8)
                temporary.inputStream().use { input -> require(input.read(header) == 8) { "GGUF header is truncated" } }
                val version = ByteBuffer.wrap(header, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                require(String(header, 0, 4, Charsets.US_ASCII) == "GGUF" && version in 2..3) {
                    "Only GGUF v2/v3 files are accepted"
                }
                if (destination.exists()) require(destination.delete()) { "Could not replace previous diagnostic model" }
                require(temporary.renameTo(destination)) { "Could not move model into app-private storage" }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                runOnUiThread {
                    modelPath = destination.absolutePath
                    modelSizeBytes = total
                    modelSha256 = sha
                    modelImportStatus = "PASS — GGUF v$version header and SHA-256 recorded"
                    modelLoadStatus = "NOT RUN"
                    modelLoaded = false
                    loadButton.isEnabled = initializationStatus == "PASS"
                    unloadButton.isEnabled = false
                    setBusy(false, "Model imported. Header preflight is not a full GGUF validation.")
                }
            } catch (error: Exception) {
                File(filesDir, "diagnostic-model.gguf.tmp").delete()
                runOnUiThread {
                    modelImportStatus = "FAIL"
                    lastError = error.message ?: error.javaClass.simpleName
                    setBusy(false, "Model import failed: " + lastError)
                }
            }
        }
    }

    private fun loadModel() {
        val path = modelPath ?: return
        if (busy || initializationStatus != "PASS" || modelLoaded) return
        setBusy(true, "Loading model with llama.cpp…")
        executor.execute {
            try {
                val result = LlamaCppRuntimeProbe.loadModel(path)
                runOnUiThread {
                    modelLoadStatus = result
                    modelLoaded = result.startsWith("PASS:")
                    lastError = if (modelLoaded) "None" else result
                    loadButton.isEnabled = !modelLoaded
                    unloadButton.isEnabled = modelLoaded
                    setBusy(false, result)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    modelLoadStatus = "FAIL"
                    lastError = error.message ?: error.javaClass.simpleName
                    setBusy(false, "Model load failed: " + lastError)
                }
            }
        }
    }

    private fun unloadModel() {
        if (busy || !modelLoaded) return
        setBusy(true, "Releasing model resources…")
        executor.execute {
            try {
                val result = LlamaCppRuntimeProbe.unloadModel()
                runOnUiThread {
                    modelLoaded = false
                    modelLoadStatus = result
                    loadButton.isEnabled = modelPath != null
                    unloadButton.isEnabled = false
                    setBusy(false, result)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    lastError = error.message ?: error.javaClass.simpleName
                    setBusy(false, "Model unload failed: " + lastError)
                }
            }
        }
    }

    private fun initializeBackend() {
        if (busy) return
        setBusy(true, "Loading native libraries and initializing backend…")
        executor.execute {
            val result = LlamaCppRuntimeProbe.initialize()
            runOnUiThread {
                when (result) {
                    is LlamaCppRuntimeProbeResult.Available -> {
                        initializationStatus = "PASS"
                        shutdownStatus = "PENDING"
                        nativeSystemInfo = result.systemInfo
                        lastError = "None"
                        shutdownButton.isEnabled = true
                        loadButton.isEnabled = modelPath != null && !modelLoaded
                    }
                    is LlamaCppRuntimeProbeResult.Unavailable -> {
                        initializationStatus = "FAIL"
                        shutdownStatus = "NOT RUN"
                        lastError = result.reason
                        shutdownButton.isEnabled = false
                    }
                }
                initializeButton.isEnabled = result is LlamaCppRuntimeProbeResult.Unavailable
                setBusy(false, "Native backend result: " + initializationStatus)
            }
        }
    }

    private fun shutdownBackend() {
        if (busy) return
        setBusy(true, "Releasing model and shutting down backend…")
        executor.execute {
            try {
                LlamaCppRuntimeProbe.shutdown()
                runOnUiThread {
                    modelLoaded = false
                    shutdownStatus = "PASS"
                    initializeButton.isEnabled = true
                    loadButton.isEnabled = false
                    unloadButton.isEnabled = false
                    shutdownButton.isEnabled = false
                    setBusy(false, "Native backend shut down and model resources released.")
                }
            } catch (error: Throwable) {
                runOnUiThread {
                    shutdownStatus = "FAIL"
                    lastError = error.message ?: error.javaClass.simpleName
                    setBusy(false, "Shutdown failed: " + lastError)
                }
            }
        }
    }

    private fun setBusy(value: Boolean, message: String) {
        busy = value
        initializeButton.isEnabled = !value && initializationStatus != "PASS"
        importButton.isEnabled = !value
        loadButton.isEnabled = !value && initializationStatus == "PASS" && modelPath != null && !modelLoaded
        unloadButton.isEnabled = !value && modelLoaded
        shutdownButton.isEnabled = !value && initializationStatus == "PASS"
        status.text = message + "\n\n" + buildReport()
    }

    private fun copyReport() {
        val report = buildReport()
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("VYRON native runtime test", report))
        status.text = report + "\n\nReport copied to clipboard."
    }

    private fun refreshReport() { status.text = buildReport() }

    private fun buildReport(): String {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        val storage = StatFs(filesDir.absolutePath)
        fun gib(bytes: Long) = String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))
        return listOf(
            "VYRON AI — Native Runtime Device Test",
            "Captured at (UTC): ${Instant.now()}",
            "App package: ${BuildConfig.APPLICATION_ID}",
            "App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "Build commit: ${BuildConfig.BUILD_COMMIT}",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE ?: "Unknown"} (API ${Build.VERSION.SDK_INT})",
            "Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString().ifBlank { "Unknown" }}",
            "Available app-data storage: ${gib(storage.availableBytes)} / ${gib(storage.totalBytes)}",
            "Available system RAM: ${gib(memory.availMem)} / ${gib(memory.totalMem)}",
            "Low-RAM device: ${if (manager.isLowRamDevice) "Yes" else "No"}",
            "Native backend initialization: $initializationStatus",
            "GGUF import: $modelImportStatus",
            "Model size: ${if (modelSizeBytes > 0) "${modelSizeBytes / (1024 * 1024)} MiB" else "Not selected"}",
            "Model SHA-256 (integrity only; not publisher authentication): $modelSha256",
            "Native model load: $modelLoadStatus",
            "Backend shutdown: $shutdownStatus",
            "Prompt/token generation: NOT IMPLEMENTED IN THIS PHASE",
            "llama.cpp system info: $nativeSystemInfo",
            "Last error: $lastError",
            "Note: GGUF header preflight and SHA-256 do not prove publisher provenance or full file validity. Model-load PASS does not prove token generation or production readiness."
        ).joinToString("\n")
    }

    override fun onDestroy() {
        executor.execute { LlamaCppRuntimeProbe.shutdown() }
        executor.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_MODEL = 4102
        const val MAX_MODEL_BYTES = 500L * 1024L * 1024L
        const val MIN_AVAILABLE_RAM = 700L * 1024L * 1024L
    }
}
