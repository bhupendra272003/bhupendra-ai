package com.vyronai.mobile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private data class InstalledAppEntry(
    val packageName: String,
    val label: String
)

private fun loadLaunchableApps(context: Context): List<InstalledAppEntry> {
    val packageManager = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = try {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(launcherIntent, 0)
    } catch (_: RuntimeException) {
        emptyList()
    }

    return resolved
        .asSequence()
        .mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            if (packageName == context.packageName) return@mapNotNull null
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
            if (label.isBlank()) return@mapNotNull null
            InstalledAppEntry(packageName, label)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.ROOT) }
        .toList()
}

@Composable
fun InstalledAppsScreen(context: Context, onBack: () -> Unit) {
    val apps = remember(context) { loadLaunchableApps(context.applicationContext) }
    var search by remember { mutableStateOf("") }
    val visibleApps = remember(apps, search) {
        val query = search.trim()
        if (query.isEmpty()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1020))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263B59))
            ) { Text("Back") }
            Column(
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("APP LIBRARY", color = Color(0xFFD9B875), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Open apps on this phone", color = Color(0xFFF4F2EA), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Text(
            "Choose an installed app to launch it. Only apps with a normal launcher icon are listed.",
            color = Color(0xFF9BAAC4),
            fontSize = 12.sp
        )
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search installed apps") }
        )
        Text(
            "${visibleApps.size} apps available",
            color = Color(0xFF70D6B2),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )

        if (visibleApps.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B))
            ) {
                Text(
                    if (apps.isEmpty()) "No launchable apps were found. Check that apps are installed and enabled."
                    else "No app matches your search.",
                    modifier = Modifier.padding(18.dp),
                    color = Color(0xFFD4DDF0),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleApps, key = { it.packageName }) { app ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                if (launchIntent == null) {
                                    Toast.makeText(context, "Android did not provide a launch action for ${app.label}.", Toast.LENGTH_SHORT).show()
                                } else {
                                    try {
                                        context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(context, "Could not open ${app.label}.", Toast.LENGTH_SHORT).show()
                                    } catch (_: SecurityException) {
                                        Toast.makeText(context, "Android blocked opening ${app.label}.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF17233B)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(Color(0xFF263B59), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    app.label.take(1).uppercase(Locale.ROOT),
                                    color = Color(0xFFD9B875),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, color = Color(0xFFF4F2EA), fontWeight = FontWeight.SemiBold)
                                Text(app.packageName, color = Color(0xFF91A0BA), fontSize = 10.sp)
                            }
                            Text("OPEN  ›", color = Color(0xFF70D6B2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
