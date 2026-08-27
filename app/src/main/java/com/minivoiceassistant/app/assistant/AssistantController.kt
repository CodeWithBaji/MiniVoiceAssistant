package com.minivoiceassistant.app.assistant

import com.minivoiceassistant.app.command.Command
import com.minivoiceassistant.app.command.CommandParser
import com.minivoiceassistant.app.command.CommandProcessor
import com.minivoiceassistant.app.voice.SpeakResult
import com.minivoiceassistant.app.voice.SpeechRecognizerManager
import com.minivoiceassistant.app.voice.SpeechResult
import com.minivoiceassistant.app.voice.TextToSpeechManager
import com.minivoiceassistant.app.voice.TtsInitResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Orchestrates one assistant session: listen → parse → speak → listen.
 *
 * The ViewModel only calls [start] / [stop] and observes [state].
 * This class owns SpeechRecognizer and TTS so rotation cannot leak
 * those Android objects into Compose.
 */
class AssistantController @Inject constructor(
    private val stateMachine: AssistantStateMachine,
    private val speech: SpeechRecognizerManager,
    private val tts: TextToSpeechManager,
    private val parser: CommandParser,
    private val processor: CommandProcessor
) {
    val state: StateFlow<AssistantState> = stateMachine.state

    private var loopJob: Job? = null

    /**
     * Initializes TTS, enters Listening, and runs the listen → speak loop
     * on [scope] until [stop], [release], or a fatal error.
     */
    fun start(scope: CoroutineScope) {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            when (val init = tts.initialize()) {
                is TtsInitResult.Failure -> {
                    stateMachine.onError(init.message)
                    return@launch
                }
                TtsInitResult.Success -> Unit
            }
            stateMachine.start()
            runLoop()
        }
    }

    /** Cancels the loop, stops TTS, and moves to [AssistantState.Stopped]. */
    fun stop() {
        if (stateMachine.state.value !is AssistantState.Stopped) {
            stateMachine.stop()
        }
        tts.stop()
        loopJob?.cancel()
        loopJob = null
    }

    /** Records a microphone-permission failure without starting the loop. */
    fun onPermissionDenied() {
        loopJob?.cancel()
        loopJob = null
        tts.stop()
        stateMachine.onError("Microphone permission denied")
    }

    /** Stops the loop and shuts down the TTS engine. Call from ViewModel.onCleared. */
    fun release() {
        loopJob?.cancel()
        loopJob = null
        tts.shutdown()
    }

    private suspend fun runLoop() {
        while (currentCoroutineContext().isActive) {
            if (stateMachine.state.value !is AssistantState.Listening) return

            var finalText: String? = null
            var fatalError: String? = null

            speech.listen().collect { result ->
                when (result) {
                    is SpeechResult.Listening -> Unit
                    is SpeechResult.Partial -> Unit
                    is SpeechResult.Final -> finalText = result.text
                    is SpeechResult.Error -> {
                        if (!result.recoverable) {
                            fatalError = result.message
                        }
                    }
                }
            }

            if (!currentCoroutineContext().isActive) return

            when {
                fatalError != null -> {
                    stateMachine.onError(checkNotNull(fatalError))
                    return
                }
                finalText != null -> handleUtterance(checkNotNull(finalText))
                else -> delay(RESTART_DELAY_MS)
            }
        }
    }

    private suspend fun handleUtterance(text: String) {
        if (stateMachine.state.value is AssistantState.Stopped) return
        stateMachine.onSpeechDetected(text)

        val command = parser.parse(text)
        if (command is Command.StopAssistant) {
            stop()
            return
        }

        val response = processor.process(command)
        if (stateMachine.state.value is AssistantState.Stopped) return
        stateMachine.onCommandProcessed(response)

        when (val spoken = tts.speak(response)) {
            SpeakResult.Completed -> {
                if (stateMachine.state.value is AssistantState.Speaking) {
                    stateMachine.onSpeechCompleted()
                }
                // Give TTS playback a moment to leave the mic before we listen again.
                delay(RESTART_DELAY_MS)
            }
            SpeakResult.Stopped -> Unit
            is SpeakResult.Failed -> stateMachine.onError(spoken.message)
        }
    }

    companion object {
        private const val RESTART_DELAY_MS = 400L
    }
}
