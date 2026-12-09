package com.vyronai.mobile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BrandMidnight = Color(0xFF121D32)
private val BrandGold = Color(0xFFD9B875)
private val BrandIvory = Color(0xFFF4F2EA)
private val BrandMuted = Color(0xFF9BAAC4)

/** One shared BCR GROUP crest and product lockup for every VYRON AI screen. */
@Composable
fun BrandHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandMidnight, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.bcr_group_logo),
            contentDescription = "Official BCR GROUP company crest",
            modifier = Modifier.size(76.dp),
            contentScale = ContentScale.Fit
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("BCR GROUP", color = BrandGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("VYRON AI", color = BrandIvory, fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("PRIVATE  •  OFFLINE-FIRST ASSISTANT", color = BrandMuted, fontSize = 9.sp, letterSpacing = 0.7.sp)
        }
    }
}

@Composable
fun BrandPageHeader(
    section: String,
    subtitle: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandMidnight, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painter = painterResource(R.drawable.bcr_group_logo),
                contentDescription = "Official BCR GROUP company crest",
                modifier = Modifier.size(54.dp),
                contentScale = ContentScale.Fit
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("BCR GROUP  /  VYRON AI", color = BrandGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(section, color = BrandIvory, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = BrandMuted, fontSize = 11.sp)
            }
        }
        TextButton(onClick = onBack) { Text("← Back to workspace", color = BrandGold) }
    }
}
