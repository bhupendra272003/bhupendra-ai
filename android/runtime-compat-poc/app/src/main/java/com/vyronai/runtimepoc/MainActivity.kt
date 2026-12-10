package com.vyronai.runtimepoc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.google.ai.edge.litertlm.Engine

/**
 * Isolated build-compatibility probe only.
 *
 * This activity deliberately does not initialize an engine or load a model.
 * Device inference, model licensing, memory, thermal, and offline benchmarks
 * remain separate acceptance gates.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Compile-time reference verifies that the pinned LiteRT-LM API is visible.
        val runtimeApi = Engine::class.java.simpleName

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("VYRON AI — Runtime Compatibility POC")
                        Text("LiteRT-LM API linked: $runtimeApi")
                        Text("No model loaded. No network permission.")
                    }
                }
            }
        }
    }
}
