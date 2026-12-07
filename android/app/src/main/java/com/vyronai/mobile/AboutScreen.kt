package com.vyronai.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        Text("ABOUT BHUPENDRA'S AI", color = Color(0xFFF1E4C4))
        Text("A BCR GROUP PRODUCT", color = Color(0xFFD9B875))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BHUPENDRA'S AI", color = Color.White)
                Text("B-One supports foreground wake listening and an optional background listening mode. Enable Background B-One from the chat screen to keep listening while you use other apps.", color = Color(0xFFD4DDF0))
                Text("Built as a private, offline-first personal assistant inspired by advanced fictional AI assistants.", color = Color(0xFFD4DDF0))
                Text("Background mode requires a locally imported Vosk model, microphone permission, notification permission on Android 13+, and a persistent microphone notification. Wake accuracy, battery use and app launching still need testing on the target phone.", color = Color(0xFFD4DDF0))
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BCR GROUP", color = Color(0xFFD9B875))
                Text("Since 2026", color = Color.White)
                Text("Founded by Bhupendra Singh Deora.", color = Color(0xFFD4DDF0))
                Text("The BCR name honours Chandan Singh Deora and Rekha Kunwar.", color = Color(0xFFD4DDF0))
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PRIVACY & BUILD STATUS", color = Color(0xFF70D6B2))
                Text("This Android build does not request the INTERNET permission. Model import and integrity checks run locally.", color = Color(0xFFD4DDF0))
                Text("The local runtime is integrated, but successful model inference, voice accuracy and performance still require testing on the target phone.", color = Color(0xFFFFD18A))
            }
        }
        Text("© 2026 BCR GROUP • EARLY BUILD", color = Color(0xFF8EA2C9))
    }
}
