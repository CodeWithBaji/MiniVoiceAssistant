package com.minivoiceassistant.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.minivoiceassistant.app.ui.AssistantScreen
import com.minivoiceassistant.app.ui.theme.MiniVoiceAssistantTheme
import dagger.hilt.android.AndroidEntryPoint

/** Hosts the single Compose screen. Hilt supplies [com.minivoiceassistant.app.ui.AssistantViewModel]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiniVoiceAssistantTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent
                ) { innerPadding ->
                    AssistantScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}
