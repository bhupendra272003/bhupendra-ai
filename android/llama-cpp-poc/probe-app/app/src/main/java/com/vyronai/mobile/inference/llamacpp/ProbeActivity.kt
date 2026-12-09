package com.vyronai.mobile.inference.llamacpp

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.vyronai.mobile.R
import java.util.concurrent.Executors

class ProbeActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var initializeButton: Button
    private lateinit var shutdownButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        status = TextView(this).apply {
            textSize = 15f
            text = "Not initialized. No model loaded."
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
            addView(status)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun initializeBackend() {
        initializeButton.isEnabled = false
        status.text = "Loading native libraries and initializing backend…"
        executor.execute {
            val result = LlamaCppRuntimeProbe.initialize()
            runOnUiThread {
                when (result) {
                    is LlamaCppRuntimeProbeResult.Available -> {
                        status.text = "SUCCESS — backend initialized.\n\n${result.systemInfo}\n\nNo model was loaded; inference has not been tested."
                        shutdownButton.isEnabled = true
                    }
                    is LlamaCppRuntimeProbeResult.Unavailable -> {
                        status.text = "FAILED — ${result.reason}"
                        shutdownButton.isEnabled = false
                    }
                }
                initializeButton.isEnabled = true
            }
        }
    }

    private fun shutdownBackend() {
        shutdownButton.isEnabled = false
        executor.execute {
            LlamaCppRuntimeProbe.shutdown()
            runOnUiThread { status.text = "Backend shut down. No model was loaded." }
        }
    }

    override fun onDestroy() {
        executor.execute { LlamaCppRuntimeProbe.shutdown() }
        executor.shutdown()
        super.onDestroy()
    }
}
