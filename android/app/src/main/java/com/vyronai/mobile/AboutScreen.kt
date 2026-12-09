package com.vyronai.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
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
        modifier = Modifier.fillMaxSize().background(Color(0xFF0B1020)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        BrandPageHeader(
            section = "About VYRON AI",
            subtitle = "A BCR GROUP product",
            onBack = onBack
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VYRON AI", color = Color.White)
                Text("A private, offline-first assistant project being built for on-device use.", color = Color(0xFFD4DDF0))
                Text("Current stage: Android interface, local model asset management, integrity checks and device diagnostics.", color = Color(0xFFD4DDF0))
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
                Text("On-device AI inference is not enabled yet. A compatible runtime and device-tested model are still required.", color = Color(0xFFFFD18A))
            }
        }
        Text("© 2026 BCR GROUP • EARLY BUILD", color = Color(0xFF8EA2C9))
    }
}
