package com.vyronai.mobile.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** Uses only installed TTS voices explicitly marked as not requiring a network. */
class OfflineSpeechOutput(
    context: Context,
    private val onStatus: (String) -> Unit = {}
) : AutoCloseable {
    private val ready = AtomicBoolean(false)
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var offlineVoice: Voice? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                onStatus("Offline speech output is unavailable on this device.")
                return@TextToSpeech
            }
            val tts = engine ?: return@TextToSpeech
            val locale = Locale.getDefault()
            val voice = tts.voices
                ?.filter { !it.isNetworkConnectionRequired }
                ?.sortedBy { if (it.locale.language == locale.language) 0 else 1 }
                ?.firstOrNull()
            if (voice == null) {
                onStatus("No offline text-to-speech voice is installed. Install an offline voice in Android settings.")
                return@TextToSpeech
            }
            offlineVoice = voice
            tts.voice = voice
            ready.set(true)
            onStatus("Offline voice output ready (${voice.locale.displayName}).")
        }
    }

    fun speak(text: String): Boolean {
        val tts = engine ?: return false
        val voice = offlineVoice ?: return false
        if (!ready.get() || text.isBlank() || voice.isNetworkConnectionRequired) return false
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vyron-${System.nanoTime()}") == TextToSpeech.SUCCESS
    }

    override fun close() {
        ready.set(false)
        engine?.stop()
        engine?.shutdown()
        engine = null
        offlineVoice = null
    }
}
