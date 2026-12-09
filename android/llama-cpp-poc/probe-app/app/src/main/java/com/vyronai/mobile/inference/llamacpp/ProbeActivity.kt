package com.vyronai.mobile.inference.llamacpp

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.vyronai.mobile.BuildConfig
import com.vyronai.mobile.R
import java.time.Instant
import java.util.Locale
import java.util.concurrent.Executors

class ProbeActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var initializeButton: Button
    private lateinit var shutdownButton: Button
    private lateinit var copyReportButton: Button

    private var initializationStatus = "NOT RUN"
    private var shutdownStatus = "NOT RUN"
    private var nativeSystemInfo = "Not available"
    private var lastError = "None"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        status = TextView(this).apply {
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(24, 24, 24, 24)
        }
        initializeButton = Button(this).apply {
            text = "Initialize native backend"
            setOnClickListener { initializeBackend() }
        }
        shutdownButton = Button(this).apply {
            text = "Shutdown backend"
            isEnabled = false
            setOnClickListener { shutdownBackend() }
        }
        copyReportButton = Button(this).apply {
            text = "Copy device test report"
            setOnClickListener { copyReport() }
        }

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
            addView(TextView(this@ProbeActivity).apply {
                text = "VYRON AI"
                textSize = 20f
            })
            addView(TextView(this@ProbeActivity).apply {
                text = "Offline native runtime diagnostic"
                textSize = 14f
            })
            addView(initializeButton)
            addView(shutdownButton)
            addView(copyReportButton)
            addView(status)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        refreshReport()
    }

    private fun initializeBackend() {
        initializeButton.isEnabled = false
        shutdownButton.isEnabled = false
        status.text = "Loading native libraries and initializing backend…"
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
                    }
                    is LlamaCppRuntimeProbeResult.Unavailable -> {
                        initializationStatus = "FAIL"
                        shutdownStatus = "NOT RUN"
                        lastError = result.reason
                        shutdownButton.isEnabled = false
                    }
                }
                initializeButton.isEnabled = result is LlamaCppRuntimeProbeResult.Unavailable
                refreshReport()
            }
        }
    }

    private fun shutdownBackend() {
        initializeButton.isEnabled = false
        shutdownButton.isEnabled = false
        status.text = "Shutting down native backend…"
        executor.execute {
            try {
                LlamaCppRuntimeProbe.shutdown()
                runOnUiThread {
                    shutdownStatus = "PASS"
                    initializeButton.isEnabled = true
                    shutdownButton.isEnabled = false
                    refreshReport()
                }
            } catch (error: LinkageError) {
                showShutdownFailure(error)
            } catch (error: RuntimeException) {
                showShutdownFailure(error)
            }
        }
    }

    private fun showShutdownFailure(error: Throwable) {
        runOnUiThread {
            shutdownStatus = "FAIL"
            lastError = error.message ?: error.javaClass.simpleName
            initializeButton.isEnabled = false
            shutdownButton.isEnabled = true
            refreshReport()
        }
    }

    private fun copyReport() {
        val report = buildReport()
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("VYRON native runtime test", report))
        status.text = report + "\n\nReport copied to clipboard."
    }

    private fun refreshReport() {
        status.text = buildReport()
    }

    private fun buildReport(): String {
        val memoryManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(memoryManager::getMemoryInfo)
        val storage = StatFs(filesDir.absolutePath)
        fun gib(bytes: Long): String = String.format(Locale.US, "%.2f GiB", bytes / (1024.0 * 1024.0 * 1024.0))

        return listOf(
            "VYRON AI — Native Runtime Device Test",
            "Captured at (UTC): ${Instant.now()}",
            "App package: ${BuildConfig.APPLICATION_ID}",
            "App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "Build commit: ${BuildConfig.BUILD_COMMIT}",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}",
            "Android: ${Build.VERSION.RELEASE ?: "Unknown"} (API ${Build.VERSION.SDK_INT})",
            "Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString().ifBlank { "Unknown" }}",
            "Available app-data filesystem storage: ${gib(storage.availableBytes)} / ${gib(storage.totalBytes)}",
            "Available system RAM: ${gib(memory.availMem)} / ${gib(memory.totalMem)}",
            "Android low-RAM device: ${if (memoryManager.isLowRamDevice) "Yes" else "No"}",
            "Native libraries + backend initialization: $initializationStatus",
            "Backend shutdown: $shutdownStatus",
            "Model loading: NOT TESTED — no model was opened",
            "Token generation: NOT TESTED",
            "llama.cpp system info: $nativeSystemInfo",
            "Last error: $lastError",
            "Note: A PASS confirms only native library loading and backend init/shutdown on this device. It does not prove model compatibility, model loading, inference, performance, or production readiness."
        ).joinToString("\n")
    }

    override fun onDestroy() {
        executor.execute { LlamaCppRuntimeProbe.shutdown() }
        executor.shutdown()
        super.onDestroy()
    }
}