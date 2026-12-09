package com.vyronai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

private data class ChatMessage(val id: String, val text: String, val fromUser: Boolean, val createdAtEpochMs: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFD9B875),
                    onPrimary = Color(0xFF0B1020),
                    secondary = Color(0xFF70D6B2),
                    onSecondary = Color(0xFF0B1020),
                    background = Color(0xFF0B1020),
                    onBackground = Color(0xFFF4F2EA),
                    surface = Color(0xFF17233B),
                    onSurface = Color(0xFFF4F2EA),
                    surfaceVariant = Color(0xFF202F49),
                    onSurfaceVariant = Color(0xFFD4DDF0)
                )
            ) {
                var showApps by remember { mutableStateOf(false) }
                var showModels by remember { mutableStateOf(false) }
                var showDiagnostics by remember { mutableStateOf(false) }
                var showAbout by remember { mutableStateOf(false) }
                when {
                    showApps -> InstalledAppsScreen(applicationContext) { showApps = false }
                    showModels -> ModelManagerScreen(applicationContext) { showModels = false }
                    showDiagnostics -> DeviceDiagnosticsScreen(applicationContext) { showDiagnostics = false }
                    showAbout -> AboutScreen { showAbout = false }
                    else -> VyronMobileShell(
                        onOpenApps = { showApps = true },
                        onOpenModels = { showModels = true },
                        onOpenDiagnostics = { showDiagnostics = true },
                        onOpenAbout = { showAbout = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun VyronMobileShell(
    onOpenApps: () -> Unit,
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BrandHeader()
                Button(
                    onClick = onOpenApps,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF245C58))
                ) { Text("Open installed apps  ›") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenModels,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))
                    ) { Text("Models") }
                    Button(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))
                    ) { Text("Device") }
                    Button(
                        onClick = onOpenAbout,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))
                    ) { Text("About") }
                }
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).background(Color(0xFFD9B875), CircleShape))
                        Text("EARLY ACCESS BUILD", color = Color(0xFFD9B875), fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.2.sp)
                        Spacer(Modifier.weight(1f))
                        Text("AI RUNTIME PENDING", color = Color(0xFFFFD18A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("Your private AI workspace", color = Color(0xFFF4F2EA), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Local chat interface and encrypted conversation history are ready. On-device model inference is not enabled yet.", color = Color(0xFFD4DDF0), fontSize = 12.sp)
                    Text(storageNotice, color = Color(0xFF70D6B2), fontSize = 11.sp)
                }
            }

            if (messages.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF18243A)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("WELCOME TO VYRON", color = Color(0xFFD9B875), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Text("A smarter space, built around your privacy.", color = Color(0xFFF4F2EA), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Start a conversation below. Your messages stay on this device and are encrypted in local history.", color = Color(0xFFD4DDF0), fontSize = 12.sp)
                    }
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
                                try {
                                    val result = try {
                                        provider.generateReply(prompt)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        InferenceResult.InsufficientResources
                                    }
                                    val reply = when (result) {
                                        is InferenceResult.Success -> result.text
                                        InferenceResult.ModelNotReady ->
                                            "The on-device model is not installed yet. Your message stayed on this device."
                                        InferenceResult.InsufficientResources ->
                                            "The on-device assistant is currently unavailable because device resources are insufficient."
                                    }
                                    messages.add(ChatMessage(UUID.randomUUID().toString(), reply, false, System.currentTimeMillis()))
                                    try {
                                        persistCurrentConversation()
                                    } catch (_: Exception) {
                                        storageNotice = "Reply is visible, but the conversation could not be saved."
                                    }
                                } finally {
                                    isGenerating = false
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D7D70))
                ) { Text(if (isHistoryLoading) "Loading…" else if (isGenerating) "Working…" else "Send") }
            }
            Text(
                "VYRON AI  •  A BCR GROUP PRODUCT  •  EARLY BUILD",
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
