package com.vyronai.mobile.voice

import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Locale

/** Foreground-screen, microphone-permission-gated offline Vosk session. */

/** Extracts an optional command spoken in the same utterance as the wake phrase. */
internal object WakePhraseMatcher {
    private val pattern = Regex(
        """\b(?:hey|hi)\s+(?:b[\s-]*one|bee\s+one|be\s+one|assistant)\b""",
        RegexOption.IGNORE_CASE
    )

    fun matches(text: String): Boolean = pattern.containsMatchIn(text)

    fun commandAfter(text: String): String {
        val match = pattern.find(text) ?: return ""
        return text.substring(match.range.last + 1).trim().trimStart(',', ':', ';', '-', ' ')
    }
}
class OfflineVoiceSession(
    private val modelPath: String,
    private val onStatus: (String) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val wakeWordMode: Boolean = false,
    private val onWakeWord: (String) -> Unit = {}
) : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "vyron-offline-speech").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)
    private val wakeTriggered = AtomicBoolean(false)
    @Volatile private var committedSegmentSeen = false
    @Volatile private var model: Model? = null
    @Volatile private var recognizer: Recognizer? = null
    @Volatile private var speechService: SpeechService? = null

    fun start() {
        executor.execute {
            if (closed.get()) return@execute
            try {
                onStatus("Loading offline speech model…")
                val directory = File(modelPath)
                check(directory.isDirectory &&
                    File(directory, "am/final.mdl").isFile &&
                    File(directory, "conf/model.conf").isFile
                ) { "Offline voice model is missing or incomplete." }

                val loadedModel = Model(directory.absolutePath)
                model = loadedModel
                val loadedRecognizer = Recognizer(loadedModel, 16_000.0f)
                recognizer = loadedRecognizer
                val service = SpeechService(loadedRecognizer, 16_000.0f)
                speechService = service
                if (!service.startListening(object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String) {
                        parsePartialText(hypothesis)?.takeIf { it.isNotBlank() }?.let(onPartial)
                    }

                    override fun onResult(hypothesis: String) {
                        handleFinal(hypothesis, isSegment = true)
                    }

                    override fun onFinalResult(hypothesis: String) {
                        handleFinal(hypothesis, isSegment = false)
                    }

                    override fun onError(exception: Exception) {
                        onStatus("Voice recognition error: ${exception.message ?: "unknown error"}")
                    }

                    override fun onTimeout() {
                        onStatus("Listening paused. Tap the microphone to start again.")
                    }
                })) {
                    error("Offline voice recognizer did not start.")
                }
                onStatus("Listening offline. Speak now.")
            } catch (error: Exception) {
                onStatus("Offline voice could not start: ${error.message ?: "model or microphone error"}")
                releaseNative()
            }
        }
    }

    fun stop() {
        speechService?.let { service ->
            try { service.stop() } catch (_: Exception) { }
            try { service.shutdown() } catch (_: Exception) { }
        }
        speechService = null
        onStatus("Microphone stopped.")
    }

    private fun handleFinal(json: String, isSegment: Boolean) {
        val text = parseText(json)?.takeIf { it.isNotBlank() } ?: return
        if (!wakeWordMode) {
            if (isSegment) {
                committedSegmentSeen = true
                onFinal(text)
            } else if (!committedSegmentSeen) {
                onFinal(text)
            }
            return
        }
        if (WakePhraseMatcher.matches(text) && wakeTriggered.compareAndSet(false, true)) onWakeWord(WakePhraseMatcher.commandAfter(text))
    }

    private fun parseText(json: String): String? = try {
        JSONObject(json).optString("text").takeIf { it.isNotBlank() }
    } catch (_: Exception) { null }

    private fun parsePartialText(json: String): String? = try {
        JSONObject(json).optString("partial").takeIf { it.isNotBlank() }
    } catch (_: Exception) { null }

    private fun releaseNative() {
        try { speechService?.cancel() } catch (_: Exception) { }
        try { speechService?.shutdown() } catch (_: Exception) { }
        speechService = null
        try { recognizer?.close() } catch (_: Exception) { }
        recognizer = null
        try { model?.close() } catch (_: Exception) { }
        model = null
    }

    fun closeThen(onClosed: () -> Unit) {
        if (!closed.compareAndSet(false, true)) {
            Handler(Looper.getMainLooper()).post(onClosed)
            return
        }
        try {
            executor.execute {
                releaseNative()
                Handler(Looper.getMainLooper()).post(onClosed)
            }
        } finally {
            executor.shutdown()
        }
    }

    override fun close() = closeThen { }
}
