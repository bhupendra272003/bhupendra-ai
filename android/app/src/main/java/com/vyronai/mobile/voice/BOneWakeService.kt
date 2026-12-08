package com.vyronai.mobile.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.vyronai.mobile.MainActivity
import com.vyronai.mobile.R

/**
 * Explicitly user-started foreground microphone service.
 * It listens only for the local B-One wake phrase and handles supported local phone commands.
 */
class BOneWakeService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var voiceSession: OfflineVoiceSession? = null
    private var speechOutput: OfflineSpeechOutput? = null
    @Volatile private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAssistant()
                return START_NOT_STICKY
            }
            ACTION_START, null -> startAssistant()
        }
        return START_NOT_STICKY
    }

    private fun startAssistant() {
        if (stopping || voiceSession != null) return
        val modelPath = getSharedPreferences("vyron_voice", MODE_PRIVATE)
            .getString("offline_model_path", null)
        if (modelPath.isNullOrBlank()) {
            stopSelf()
            return
        }
        val modelDirectory = java.io.File(modelPath)
        if (!modelDirectory.isDirectory ||
            !java.io.File(modelDirectory, "am/final.mdl").isFile ||
            !java.io.File(modelDirectory, "conf/model.conf").isFile
        ) {
            stopSelf()
            return
        }

        createNotificationChannel()
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return
        }
        getSharedPreferences("b_one_wake", MODE_PRIVATE).edit().putBoolean("enabled", true).apply()
        speechOutput = OfflineSpeechOutput(applicationContext)
        startWakeListening(modelPath)
    }

    private fun startWakeListening(modelPath: String) {
        if (stopping) return
        voiceSession?.close()
        val session = OfflineVoiceSession(
            modelPath = modelPath,
            onStatus = { status ->
                if (status.startsWith("Offline voice could not start") ||
                    status.startsWith("Voice recognition error")
                ) {
                    mainHandler.post { updateNotification("B-One microphone needs attention") }
                }
            },
            onPartial = {},
            onFinal = {},
            wakeWordMode = true,
            onWakeWord = { commandAfterWake ->
                val previous = voiceSession
                voiceSession = null
                previous?.closeThen {
                    if (!stopping) {
                        if (commandAfterWake.isNotBlank()) {
                            updateNotification("B-One heard your command")
                            handleSpokenCommand(commandAfterWake, modelPath)
                        } else {
                            updateNotification("B-One heard you • listening for command")
                            startCommandListening(modelPath)
                        }
                    }
                }
            }
        )
        voiceSession = session
        session.start()
    }

    private fun startCommandListening(modelPath: String) {
        if (stopping) return
        val session = OfflineVoiceSession(
            modelPath = modelPath,
            onStatus = { status ->
                if (status.startsWith("Offline voice could not start") ||
                    status.startsWith("Voice recognition error")
                ) mainHandler.post { updateNotification("B-One microphone needs attention") }
            },
            onPartial = {},
            onFinal = { spokenText -> handleSpokenCommand(spokenText, modelPath) },
            wakeWordMode = false
        )
        voiceSession = session
        session.start()
    }

    private fun handleSpokenCommand(spokenText: String, modelPath: String) {
        val reply = VoiceCommandRouter.execute(applicationContext, spokenText)
            ?: "I heard you, but that action is not supported yet. Please open Bhupendra's AI for chat."
        speechOutput?.speak(reply)
        val current = voiceSession
        voiceSession = null
        if (current != null) {
            current.closeThen {
                if (!stopping) {
                    updateNotification("Listening for Hey B-One")
                    startWakeListening(modelPath)
                }
            }
        } else if (!stopping) {
            updateNotification("Listening for Hey B-One")
            startWakeListening(modelPath)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "B-One background voice",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notification while B-One is listening for its wake phrase."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String = "Listening for Hey B-One"): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopService = PendingIntent.getService(
            this,
            101,
            Intent(this, BOneWakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("BHUPENDRA'S AI • B-ONE")
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop listening", stopService)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun stopAssistant() {
        if (stopping) return
        stopping = true
        getSharedPreferences("b_one_wake", MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
        voiceSession?.close()
        voiceSession = null
        speechOutput?.close()
        speechOutput = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopping = true
        getSharedPreferences("b_one_wake", MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
        voiceSession?.close()
        voiceSession = null
        speechOutput?.close()
        speechOutput = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.vyronai.mobile.action.START_B_ONE_WAKE"
        const val ACTION_STOP = "com.vyronai.mobile.action.STOP_B_ONE_WAKE"
        private const val CHANNEL_ID = "b_one_background_voice"
        private const val NOTIFICATION_ID = 4107
    }
}
