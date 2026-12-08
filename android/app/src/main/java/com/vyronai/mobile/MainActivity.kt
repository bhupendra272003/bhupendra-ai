package com.vyronai.mobile

import android.os.Bundle
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyronai.mobile.inference.InferenceProvider
import com.vyronai.mobile.inference.InferenceResult
import com.vyronai.mobile.inference.InferenceTurn
import com.vyronai.mobile.inference.UnavailableInferenceProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import com.vyronai.mobile.chat.AndroidKeystoreConversationKeyProvider
import com.vyronai.mobile.chat.AesGcmConversationCipher
import com.vyronai.mobile.chat.LocalConversationStore
import com.vyronai.mobile.chat.LocalChatMessage
import com.vyronai.mobile.chat.LocalConversation
import com.vyronai.mobile.chat.LocalMessageRole
import com.vyronai.mobile.voice.OfflineVoiceModelStore
import com.vyronai.mobile.voice.BOneWakeService
import com.vyronai.mobile.voice.OfflineVoiceSession
import com.vyronai.mobile.voice.OfflineSpeechOutput
import com.vyronai.mobile.voice.VoiceCommandRouter

private data class ChatMessage(val id: String, val text: String, val fromUser: Boolean, val createdAtEpochMs: Long)

class MainActivity : ComponentActivity() {
    private var activeRuntimeProvider: AutoCloseable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var showModels by remember { mutableStateOf(false) }
                var showDiagnostics by remember { mutableStateOf(false) }
                var showAbout by remember { mutableStateOf(false) }
                var inferenceProvider by remember { mutableStateOf<InferenceProvider>(UnavailableInferenceProvider()) }
                when {
                    showModels -> ModelManagerScreen(
                        context = applicationContext,
                        onBack = { showModels = false },
                        onProviderActivated = { activated ->
                            activeRuntimeProvider?.close()
                            activeRuntimeProvider = activated as? AutoCloseable
                            inferenceProvider = activated
                            showModels = false
                        }
                    )
                    showDiagnostics -> DeviceDiagnosticsScreen(applicationContext) { showDiagnostics = false }
                    showAbout -> AboutScreen { showAbout = false }
                    else -> VyronMobileShell(
                        onOpenModels = { showModels = true },
                        onOpenDiagnostics = { showDiagnostics = true },
                        onOpenAbout = { showAbout = true },
                        provider = inferenceProvider
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        activeRuntimeProvider?.close()
        activeRuntimeProvider = null
        super.onDestroy()
    }
}

@Composable
private fun VyronMobileShell(
    onOpenModels: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAbout: () -> Unit,
    provider: InferenceProvider = UnavailableInferenceProvider()
) {
    val context = LocalContext.current
    val store = remember(context) {
        LocalConversationStore(
            File(context.filesDir, "conversations"),
            AesGcmConversationCipher(AndroidKeystoreConversationKeyProvider())
        )
    }
    val messages = remember { mutableStateListOf<ChatMessage>() }
    var conversationId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var conversationCreatedAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var history by remember { mutableStateOf<List<LocalConversation>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var isHistoryLoading by remember { mutableStateOf(true) }
    var showHistory by remember { mutableStateOf(false) }
    var showDeleteAllConfirmation by remember { mutableStateOf(false) }
    var storageNotice by remember { mutableStateOf("Conversation history is stored only on this device.") }
    val scope = rememberCoroutineScope()
    val voiceModelStore = remember(context) { OfflineVoiceModelStore(context) }
    var voiceModelPath by remember { mutableStateOf(voiceModelStore.installedModelPath()) }
    var voiceStatus by remember { mutableStateOf("Offline voice model not installed. Import a Vosk model ZIP to enable microphone input.") }
    var voiceSession by remember { mutableStateOf<OfflineVoiceSession?>(null) }
    var isWakeWordListening by remember { mutableStateOf(false) }
    var pendingWakeWord by remember { mutableStateOf(false) }
    var pendingBackgroundWake by remember { mutableStateOf(false) }
    var backgroundWakeEnabled by remember {
        mutableStateOf(context.getSharedPreferences("b_one_wake", android.content.Context.MODE_PRIVATE).getBoolean("enabled", false))
    }
    var speakReplies by remember { mutableStateOf(true) }
    val speechOutput = remember(context) { OfflineSpeechOutput(context) { voiceStatus = it } }

    fun startVoiceCapture(wakeWordMode: Boolean = false) {
        val modelPath = voiceModelPath
        if (modelPath == null) {
            voiceStatus = "Import a Vosk offline language-model ZIP before using the microphone."
            return
        }
        voiceSession?.close()
        val session = OfflineVoiceSession(
            modelPath = modelPath,
            onStatus = { voiceStatus = it },
            onPartial = { voiceStatus = "Listening: $it" },
            onFinal = { text ->
                val commandReply = VoiceCommandRouter.execute(context, text)
                if (commandReply != null) {
                    voiceStatus = commandReply
                    if (speakReplies) speechOutput.speak(commandReply)
                } else {
                    draft = listOf(draft.trim(), text.trim()).filter { it.isNotBlank() }.joinToString(" ")
                    voiceStatus = "Voice captured offline. Review the text, then tap Send."
                }
                voiceSession?.close()
                voiceSession = null
                isWakeWordListening = false
            },
            wakeWordMode = wakeWordMode,
            onWakeWord = { commandAfterWake ->
                voiceStatus = "B-One wake phrase detected."
                val previousSession = voiceSession
                voiceSession = null
                isWakeWordListening = false
                val continueAfterWake = {
                    if (commandAfterWake.isNotBlank()) {
                        val reply = VoiceCommandRouter.execute(context, commandAfterWake)
                        if (reply != null) {
                            voiceStatus = reply
                            if (speakReplies) speechOutput.speak(reply)
                        } else {
                            draft = listOf(draft.trim(), commandAfterWake.trim())
                                .filter { it.isNotBlank() }.joinToString(" ")
                            voiceStatus = "Command captured. Review it and tap Send."
                        }
                    } else {
                        voiceStatus = "Hey B-One detected. Say your command now."
                        startVoiceCapture(false)
                    }
                }
                if (previousSession != null) previousSession.closeThen(continueAfterWake)
                else continueAfterWake()
            }
        )
        isWakeWordListening = wakeWordMode
        voiceSession = session
        session.start()
    }

    fun startBackgroundWake() {
        if (voiceModelPath == null) {
            voiceStatus = "Import a Vosk offline voice model before enabling background B-One."
            return
        }
        voiceSession?.close()
        voiceSession = null
        isWakeWordListening = false
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, BOneWakeService::class.java).setAction(BOneWakeService.ACTION_START)
            )
            backgroundWakeEnabled = true
            voiceStatus = "Background B-One started. A persistent microphone notification will remain visible."
        } catch (error: Exception) {
            backgroundWakeEnabled = false
            voiceStatus = "Background B-One could not start: ${error.message ?: "Android restriction"}"
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startBackgroundWake()
        else voiceStatus = "Please allow notifications so the active microphone service stays visible."
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingBackgroundWake) {
                pendingBackgroundWake = false
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else startBackgroundWake()
            } else {
                startVoiceCapture(pendingWakeWord)
            }
        } else {
            pendingBackgroundWake = false
            voiceStatus = "Microphone permission was denied. Voice listening remains off."
        }
    }

    fun requestBackgroundWake() {
        if (voiceModelPath == null) {
            voiceStatus = "Import a Vosk offline voice model before enabling background B-One."
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingBackgroundWake = true
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startBackgroundWake()
    }

    fun requestVoiceCapture(wakeWordMode: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoiceCapture(wakeWordMode)
        } else {
            pendingWakeWord = wakeWordMode
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    val voiceModelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                voiceSession?.close()
                voiceSession = null
                isWakeWordListening = false
                voiceStatus = "Importing offline voice model…"
                try {
                    voiceModelPath = voiceModelStore.importZip(uri)
                    voiceStatus = "Offline voice model installed. Microphone input is ready."
                } catch (error: Exception) {
                    voiceStatus = "Voice model import failed: ${error.message ?: "invalid ZIP"}"
                }
            }
        }
    }
    DisposableEffect(voiceSession) {
        onDispose { voiceSession?.close() }
    }
    DisposableEffect(speechOutput) {
        onDispose { speechOutput.close() }
    }

    // When a model is activated, seed its native conversation from the visible local chat.
    LaunchedEffect(provider) {
        provider.restoreConversation(messages.map { InferenceTurn(it.fromUser, it.text) })
    }

    suspend fun refreshHistory() {
        history = store.readAll()
    }

    suspend fun persistCurrentConversation() {
        if (messages.isEmpty()) return
        val now = System.currentTimeMillis()
        val firstUserText = messages.firstOrNull { it.fromUser }?.text.orEmpty()
        val title = firstUserText.take(48).ifBlank { "New conversation" }
        val localMessages = messages.map {
            LocalChatMessage(
                id = it.id,
                role = if (it.fromUser) LocalMessageRole.USER else LocalMessageRole.ASSISTANT,
                text = it.text,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }
        store.save(
            LocalConversation(
                id = conversationId,
                title = title,
                createdAtEpochMs = conversationCreatedAt,
                updatedAtEpochMs = now,
                messages = localMessages
            )
        )
        refreshHistory()
        storageNotice = "Saved securely on this device."
    }

    LaunchedEffect(store) {
        try {
            val saved = store.readAll()
            history = saved
            val latest = saved.firstOrNull()
            if (latest != null) {
                conversationId = latest.id
                conversationCreatedAt = latest.createdAtEpochMs
                messages.clear()
                messages.addAll(latest.messages.map {
                    ChatMessage(
                        id = it.id,
                        text = it.text,
                        fromUser = it.role == LocalMessageRole.USER,
                        createdAtEpochMs = it.createdAtEpochMs
                    )
                })
                provider.restoreConversation(messages.map { InferenceTurn(it.fromUser, it.text) })
                storageNotice = "Your latest conversation was restored from this device."
            }
        } catch (_: Exception) {
            storageNotice = "Saved history could not be opened. Existing encrypted files were left untouched."
        } finally {
            isHistoryLoading = false
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B1020)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.bcr_group_logo),
                        contentDescription = "BCR Group crowned shield and twin-lion logo",
                        modifier = Modifier.size(width = 112.dp, height = 90.dp),
                        contentScale = ContentScale.Fit
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BHUPENDRA'S AI", color = Color(0xFFF4F7FF), fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                        Text("B-ONE PERSONAL ASSISTANT", color = Color(0xFFD9B875), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text("PRIVATE • OFFLINE-FIRST AI", color = Color(0xFF8EA2C9), fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = onOpenModels, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("Models") }
                    Button(onClick = onOpenDiagnostics, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("Device") }
                    Button(onClick = onOpenAbout, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("About") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        voiceModelPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                    }) { Text("Import voice") }
                    OutlinedButton(onClick = {
                        speakReplies = !speakReplies
                        voiceStatus = if (speakReplies) "Spoken replies enabled when an offline TTS voice is installed." else "Spoken replies disabled."
                    }) { Text(if (speakReplies) "Voice replies ON" else "Voice replies OFF") }
                    OutlinedButton(onClick = {
                        if (voiceSession != null) {
                            voiceSession?.close()
                            voiceSession = null
                            isWakeWordListening = false
                            voiceStatus = "Microphone stopped."
                        } else {
                            requestVoiceCapture(false)
                        }
                    }) { Text(if (voiceSession == null) "🎙 Mic" else "Stop mic") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        if (voiceSession != null) {
                            voiceSession?.close()
                            voiceSession = null
                            isWakeWordListening = false
                            voiceStatus = "Wake listening stopped."
                        } else {
                            requestVoiceCapture(true)
                        }
                    }) { Text(if (isWakeWordListening) "Stop B-One" else "Hey B-One • app open") }
                    OutlinedButton(onClick = {
                        if (backgroundWakeEnabled) {
                            context.startService(
                                Intent(context, BOneWakeService::class.java).setAction(BOneWakeService.ACTION_STOP)
                            )
                            backgroundWakeEnabled = false
                            voiceStatus = "Background B-One stopped."
                        } else {
                            requestBackgroundWake()
                        }
                    }) { Text(if (backgroundWakeEnabled) "Stop background B-One" else "Background B-One") }
                }
                Text(voiceStatus, color = Color(0xFF91A0BA), fontSize = 10.sp)
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://alphacephei.com/vosk/models"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Get offline language model", color = Color(0xFFD9B875), fontSize = 11.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showHistory = !showHistory },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))
                    ) { Text(if (showHistory) "Close history" else "History (${history.size})") }
                    Button(
                        onClick = {
                            conversationId = UUID.randomUUID().toString()
                            conversationCreatedAt = System.currentTimeMillis()
                            messages.clear()
                            scope.launch { provider.restoreConversation(emptyList()) }
                            showHistory = false
                            storageNotice = "New conversation. It will be saved after your first message."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF245C58))
                    ) { Text("New chat") }
                }
            }

            if (showHistory) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("ON-DEVICE HISTORY", color = Color(0xFFD9B875), fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showDeleteAllConfirmation = true }, enabled = history.isNotEmpty()) {
                                Text("Delete all", color = Color(0xFFFFB4A9))
                            }
                        }
                        if (history.isEmpty()) {
                            Text("No saved conversations yet.", color = Color(0xFFD4DDF0), fontSize = 12.sp)
                        } else {
                            LazyColumn(modifier = Modifier.height(130.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(history, key = { it.id }) { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().background(Color(0xFF202F49), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        val selected = store.read(item.id) ?: return@launch
                                                        conversationId = selected.id
                                                        conversationCreatedAt = selected.createdAtEpochMs
                                                        messages.clear()
                                                        messages.addAll(selected.messages.map {
                                                            ChatMessage(it.id, it.text, it.role == LocalMessageRole.USER, it.createdAtEpochMs)
                                                        })
                                                        provider.restoreConversation(messages.map { InferenceTurn(it.fromUser, it.text) })
                                                        showHistory = false
                                                        storageNotice = "Conversation restored from this device."
                                                    } catch (_: Exception) {
                                                        storageNotice = "This conversation could not be decrypted or restored."
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(item.title, color = Color.White, maxLines = 1)
                                        }
                                        TextButton(onClick = {
                                            scope.launch {
                                                try {
                                                    store.delete(item.id)
                                                    refreshHistory()
                                                    if (conversationId == item.id) {
                                                        conversationId = UUID.randomUUID().toString()
                                                        conversationCreatedAt = System.currentTimeMillis()
                                                        messages.clear()
                                                        provider.restoreConversation(emptyList())
                                                    }
                                                    storageNotice = "Conversation deleted from this device."
                                                } catch (_: Exception) {
                                                    storageNotice = "Could not delete this conversation."
                                                }
                                            }
                                        }) { Text("Delete", color = Color(0xFFFFB4A9)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ON-DEVICE AI STATUS", color = Color(0xFF70D6B2), fontWeight = FontWeight.Bold)
                    Text(
                        if (provider is com.vyronai.mobile.inference.LiteRtLmInferenceProvider)
                            "Local LiteRT-LM provider selected. Native model initialization runs on-device; the first message retries if initialization failed. No network fallback."
                        else
                            "No inference model is active. Import a compatible model and manifest in Models. No network fallback.",
                        color = Color(0xFFD4DDF0),
                        fontSize = 12.sp
                    )
                    Text(storageNotice, color = Color(0xFFD9B875), fontSize = 11.sp)
                }
            }

            if (messages.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF18243A))) {
                    Text(
                        "Welcome to Bhupendra's AI. Start a conversation; your messages will be encrypted and saved on this device.",
                        modifier = Modifier.padding(14.dp),
                        color = Color(0xFFD4DDF0),
                        fontSize = 13.sp
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(ChatMessage(message.id, message.text, message.fromUser, message.createdAtEpochMs))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF17233B), RoundedCornerShape(18.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f).padding(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                    decorationBox = { innerTextField ->
                        if (draft.isEmpty()) Text("Write a message…", color = Color(0xFF91A0BA))
                        innerTextField()
                    }
                )
                Button(
                    enabled = draft.isNotBlank() && !isGenerating && !isHistoryLoading,
                    onClick = {
                        val prompt = draft.trim()
                        if (prompt.isNotEmpty()) {
                            val now = System.currentTimeMillis()
                            messages.add(ChatMessage(UUID.randomUUID().toString(), prompt, true, now))
                            draft = ""
                            isGenerating = true
                            scope.launch {
                                try {
                                    persistCurrentConversation()
                                } catch (_: Exception) {
                                    storageNotice = "Could not save this message. Check device storage."
                                }
                                val result = try {
                                    provider.generateReply(prompt)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    InferenceResult.RuntimeFailure
                                }
                                val reply = when (result) {
                                    is InferenceResult.Success -> result.text
                                    InferenceResult.ModelNotReady ->
                                        "The on-device model is not installed yet. Your message stayed on this device."
                                    InferenceResult.InsufficientResources ->
                                        "The on-device assistant could not continue because device resources are insufficient."
                                    InferenceResult.RuntimeFailure ->
                                        "The local model could not start or generate a reply. Check that the model and manifest are compatible, then try again."
                                }
                                messages.add(ChatMessage(UUID.randomUUID().toString(), reply, false, System.currentTimeMillis()))
                                if (speakReplies && result is InferenceResult.Success) {
                                    if (!speechOutput.speak(reply)) {
                                        voiceStatus = "No ready offline TTS voice. Install an offline voice in Android settings."
                                    }
                                }
                                try {
                                    persistCurrentConversation()
                                } catch (_: Exception) {
                                    storageNotice = "Reply is visible, but the conversation could not be saved."
                                }
                                isGenerating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D7D70))
                ) { Text(if (isHistoryLoading) "Loading…" else if (isGenerating) "Working…" else "Send") }
            }
            Text(
                "BHUPENDRA'S AI  •  A BCR GROUP PRODUCT  •  EARLY BUILD",
                modifier = Modifier.align(Alignment.CenterHorizontally),
                color = Color(0xFF657493), fontSize = 10.sp, letterSpacing = 1.sp
            )
        }
    }

    if (showDeleteAllConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirmation = false },
            title = { Text("Delete all local history?") },
            text = { Text("This permanently deletes saved conversations and the encryption key from this app on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAllConfirmation = false
                    scope.launch {
                        try {
                            store.deleteAll()
                            history = emptyList()
                            messages.clear()
                            conversationId = UUID.randomUUID().toString()
                            conversationCreatedAt = System.currentTimeMillis()
                            provider.restoreConversation(emptyList())
                            storageNotice = "All saved history and its encryption key were deleted."
                        } catch (_: Exception) {
                            storageNotice = "Could not fully delete local history."
                        }
                    }
                }) { Text("Delete all", color = Color(0xFFB3261E)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirmation = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.88f),
            colors = CardDefaults.cardColors(
                containerColor = if (message.fromUser) Color(0xFF245C58) else Color(0xFF18243A)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(message.text, modifier = Modifier.padding(14.dp), color = Color(0xFFF1F5FF), fontSize = 14.sp)
        }
    }
}
