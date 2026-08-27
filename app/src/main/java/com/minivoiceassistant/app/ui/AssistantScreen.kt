package com.minivoiceassistant.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minivoiceassistant.app.assistant.AssistantState
import com.minivoiceassistant.app.ui.theme.MiniVoiceAssistantTheme
import com.minivoiceassistant.app.ui.theme.PurpleGradientBottomDark
import com.minivoiceassistant.app.ui.theme.PurpleGradientBottomLight
import com.minivoiceassistant.app.ui.theme.PurpleGradientMidDark
import com.minivoiceassistant.app.ui.theme.PurpleGradientMidLight
import com.minivoiceassistant.app.ui.theme.PurpleGradientTopDark
import com.minivoiceassistant.app.ui.theme.PurpleGradientTopLight
import com.minivoiceassistant.app.ui.theme.PurplePrimary

/**
 * Observes [AssistantViewModel] and forwards Start/Stop. Requests
 * `RECORD_AUDIO` before starting. Contains no speech or command logic.
 *
 * [collectAsStateWithLifecycle] pauses collection while the Activity is
 * `STOPPED`. The ViewModel keeps running until the Activity is finished.
 */
@Composable
fun AssistantScreen(
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startAssistant()
        } else {
            viewModel.onMicrophonePermissionDenied()
        }
    }

    AssistantScreenContent(
        uiState = uiState,
        onStart = {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startAssistant()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onStop = viewModel::stopAssistant,
        modifier = modifier
    )
}

@Composable
fun AssistantScreenContent(
    uiState: AssistantUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val darkTheme = isSystemInDarkTheme()
    val gradient = Brush.verticalGradient(
        colors = if (darkTheme) {
            listOf(PurpleGradientTopDark, PurpleGradientMidDark, PurpleGradientBottomDark)
        } else {
            listOf(PurpleGradientTopLight, PurpleGradientMidLight, PurpleGradientBottomLight)
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradient)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Auralis Mini 🤖",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            MicBadge(listening = uiState.assistantState is AssistantState.Listening)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = statusLabel(uiState.assistantState),
                style = MaterialTheme.typography.titleLarge,
                color = statusColor(uiState.assistantState),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            TranscriptBlock(
                title = "Last command:",
                body = uiState.lastCommand
            )

            Spacer(modifier = Modifier.height(16.dp))

            TranscriptBlock(
                title = "Response:",
                body = uiState.lastResponse
            )

            Spacer(modifier = Modifier.height(40.dp))

            Button(
                onClick = onStart,
                enabled = uiState.canStart,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start Assistant")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onStop,
                enabled = uiState.canStop,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Stop Assistant")
            }
        }
    }
}

@Composable
private fun MicBadge(listening: Boolean) {
    val glowAlpha by animateFloatAsState(
        targetValue = if (listening) 0.35f else 0.12f,
        animationSpec = tween(durationMillis = 400),
        label = "micGlow"
    )
    Box(
        modifier = Modifier.size(160.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            PurplePrimary.copy(alpha = glowAlpha),
                            Color.Transparent
                        )
                    )
                )
        )
        Text(
            text = "🎤",
            fontSize = 72.sp
        )
    }
}

@Composable
private fun TranscriptBlock(
    title: String,
    body: String?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body?.let { "“$it”" } ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun statusLabel(state: AssistantState): String = when (state) {
    is AssistantState.Idle -> "Idle"
    is AssistantState.Listening -> "Listening..."
    is AssistantState.Processing -> "Processing..."
    is AssistantState.Speaking -> "Speaking..."
    is AssistantState.Error -> state.message
    is AssistantState.Stopped -> "Stopped"
}

@Composable
private fun statusColor(state: AssistantState) = when (state) {
    is AssistantState.Error -> MaterialTheme.colorScheme.error
    is AssistantState.Listening -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurface
}

@Preview(showBackground = true)
@Composable
private fun AssistantScreenPreview() {
    MiniVoiceAssistantTheme {
        AssistantScreenContent(
            uiState = AssistantUiState(
                assistantState = AssistantState.Listening,
                lastCommand = "What time is it?",
                lastResponse = "It is 3:45 PM"
            ),
            onStart = {},
            onStop = {}
        )
    }
}
