package com.vyronai.mobile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BrandMidnight = Color(0xFF101A2D)
private val BrandGold = Color(0xFFD9B875)
private val BrandIvory = Color(0xFFF4F2EA)
private val BrandMuted = Color(0xFF9BAAC4)
private val BrandBorder = Color(0xFF35445D)

/** Shared official BCR GROUP crest and VYRON AI lockup for every Android screen. */
@Composable
fun BrandHeader() {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1B2A43), Color(0xFF101827), Color(0xFF17243A))
                ),
                shape
            )
            .border(1.dp, BrandBorder.copy(alpha = 0.8f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .background(Color(0xFF0B1020), CircleShape)
                .border(1.dp, BrandGold.copy(alpha = 0.65f), CircleShape)
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.bcr_group_logo),
                contentDescription = "Official BCR GROUP company crest",
                modifier = Modifier.size(66.dp),
                contentScale = ContentScale.Fit
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "BCR GROUP  /  PRIVATE AI",
                color = BrandGold,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.35.sp
            )
            Text(
                "VYRON AI",
                color = BrandIvory,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
            Text(
                "OFFLINE-FIRST PERSONAL ASSISTANT",
                color = BrandMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.65.sp
            )
        }
    }
}

@Composable
fun BrandPageHeader(
    section: String,
    subtitle: String,
    onBack: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1B2A43), Color(0xFF101827))
                ),
                shape
            )
            .border(1.dp, BrandBorder.copy(alpha = 0.75f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .background(Color(0xFF0B1020), CircleShape)
                    .border(1.dp, BrandGold.copy(alpha = 0.6f), CircleShape)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.bcr_group_logo),
                    contentDescription = "Official BCR GROUP company crest",
                    modifier = Modifier.size(50.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "BCR GROUP  /  VYRON AI",
                    color = BrandGold,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    section,
                    color = BrandIvory,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(subtitle, color = BrandMuted, fontSize = 11.sp)
            }
        }
        TextButton(onClick = onBack) {
            Text("←  Back to workspace", color = BrandGold, fontWeight = FontWeight.SemiBold)
        }
    }
}
