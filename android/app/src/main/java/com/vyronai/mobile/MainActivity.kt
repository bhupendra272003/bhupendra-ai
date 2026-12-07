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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyronai.mobile.inference.InferenceProvider
import com.vyronai.mobile.inference.InferenceResult
import com.vyronai.mobile.inference.UnavailableInferenceProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { var showModels by remember { mutableStateOf(false) }; var showDiagnostics by remember { mutableStateOf(false) }; var showAbout by remember { mutableStateOf(false) }; when { showModels -> ModelManagerScreen(applicationContext) { showModels = false }; showDiagnostics -> DeviceDiagnosticsScreen(applicationContext) { showDiagnostics = false }; showAbout -> AboutScreen { showAbout = false }; else -> VyronMobileShell(onOpenModels = { showModels = true }, onOpenDiagnostics = { showDiagnostics = true }, onOpenAbout = { showAbout = true }) } } }
    }
}

@Composable
private fun VyronMobileShell(onOpenModels: () -> Unit, onOpenDiagnostics: () -> Unit, onOpenAbout: () -> Unit, provider: InferenceProvider = UnavailableInferenceProvider()) {
    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "Welcome. The Android app shell is running locally. The on-device AI model is not integrated yet.",
                fromUser = false
            )
        )
    }
    var draft by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B1020)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        Text("VYRON AI", color = Color(0xFFF4F7FF), fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text("A BCR GROUP PRODUCT", color = Color(0xFFD9B875), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Text("PRIVATE • OFFLINE-FIRST AI ASSISTANT", color = Color(0xFF8EA2C9), fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenModels, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("Manage models") }
                    Button(onClick = onOpenDiagnostics, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("Device info") }; Button(onClick = onOpenAbout, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))) { Text("About") }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("OFFLINE APP SHELL", color = Color(0xFF70D6B2), fontWeight = FontWeight.Bold)
                    Text(
                        "No network permission is declared. AI model: not installed. This build tests the native interface only.",
                        color = Color(0xFFD4DDF0), fontSize = 13.sp
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { message -> MessageBubble(message) }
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
                    enabled = draft.isNotBlank() && !isGenerating,
                    onClick = {
                        val prompt = draft.trim()
                        if (prompt.isNotEmpty()) {
                            messages.add(ChatMessage(prompt, fromUser = true))
                            draft = ""
                            isGenerating = true
                            scope.launch {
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
                                messages.add(ChatMessage(reply, fromUser = false))
                                isGenerating = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D7D70))
                ) { Text(if (isGenerating) "Working…" else "Send") }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "VYRON AI  •  A BCR GROUP PRODUCT  •  EARLY BUILD",
                modifier = Modifier.align(Alignment.CenterHorizontally),
                color = Color(0xFF657493), fontSize = 10.sp, letterSpacing = 1.sp
            )
        }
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
