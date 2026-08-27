package com.minivoiceassistant.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minivoiceassistant.app.assistant.AssistantController
import com.minivoiceassistant.app.assistant.AssistantState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI adapter. Forwards Start/Stop and maps [AssistantController.state]
 * into immutable [AssistantUiState]. Does not own SpeechRecognizer or TTS.
 */
@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val controller: AssistantController
) : ViewModel() {

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            controller.state.collect { state ->
                _uiState.update { current ->
                    current.copy(
                        assistantState = state,
                        lastCommand = commandFrom(state) ?: current.lastCommand,
                        lastResponse = responseFrom(state) ?: current.lastResponse
                    )
                }
            }
        }
    }

    /** Initializes TTS (if needed) and starts the listen → speak loop. */
    fun startAssistant() {
        controller.start(viewModelScope)
    }

    /** Called when the user denies microphone permission. */
    fun onMicrophonePermissionDenied() {
        controller.onPermissionDenied()
    }

    /** Stops recognition and TTS, then moves to Stopped. */
    fun stopAssistant() {
        controller.stop()
    }

    override fun onCleared() {
        controller.release()
        super.onCleared()
    }

    private fun commandFrom(state: AssistantState): String? =
        (state as? AssistantState.Processing)?.command

    private fun responseFrom(state: AssistantState): String? =
        (state as? AssistantState.Speaking)?.response
}
