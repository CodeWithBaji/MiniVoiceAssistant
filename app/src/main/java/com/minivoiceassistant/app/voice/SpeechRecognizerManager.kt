package com.minivoiceassistant.app.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import java.util.Locale
import javax.inject.Inject

sealed interface SpeechResult {
    data object Listening : SpeechResult
    data class Partial(val text: String) : SpeechResult
    data class Final(val text: String) : SpeechResult

    /**
     * @param recoverable If true, the controller restarts listening instead
     * of entering [com.minivoiceassistant.app.assistant.AssistantState.Error].
     */
    data class Error(val message: String, val recoverable: Boolean = false) : SpeechResult
}

/**
 * Wraps Android [SpeechRecognizer].
 *
 * [listen] emits one session then completes. Cancel the collection to
 * stop and [SpeechRecognizer.destroy] the instance (avoids leaks).
 *
 * [SpeechRecognizer] must be created on the main thread. Listener
 * callbacks also run on the main thread.
 */
class SpeechRecognizerManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext

    /**
     * Runs one recognition session. Emits [SpeechResult.Listening], optional
     * [SpeechResult.Partial] updates, then [SpeechResult.Final] or
     * [SpeechResult.Error] and completes.
     *
     * Cancelling the collector destroys the recognizer.
     * Must be collected on (or flowOn) the main thread.
     */
    fun listen(): Flow<SpeechResult> = callbackFlow {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            trySend(SpeechResult.Error("Microphone permission denied"))
            close()
            return@callbackFlow
        }

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            trySend(SpeechResult.Error("Speech recognition is not available on this device"))
            close()
            return@callbackFlow
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(SpeechResult.Listening)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                trySend(
                    SpeechResult.Error(
                        message = messageFor(error),
                        recoverable = isRecoverable(error)
                    )
                )
                close()
            }

            override fun onResults(results: Bundle?) {
                val text = firstResult(results)
                if (text.isNullOrBlank()) {
                    trySend(
                        SpeechResult.Error(
                            message = "No speech was recognized",
                            recoverable = true
                        )
                    )
                } else {
                    trySend(SpeechResult.Final(text))
                }
                close()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = firstResult(partialResults)
                if (!text.isNullOrBlank()) {
                    trySend(SpeechResult.Partial(text))
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        recognizer.startListening(recognitionIntent())

        awaitClose {
            runCatching {
                recognizer.stopListening()
                recognizer.cancel()
                recognizer.destroy()
            }
        }
    }.flowOn(Dispatchers.Main)

    private fun recognitionIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun messageFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone error"
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission denied"
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition"
        SpeechRecognizer.ERROR_NO_MATCH -> "Could not understand that"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Speech recognition failed (code $error)"
    }

    private fun isRecoverable(error: Int): Boolean = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_CLIENT -> true
        else -> false
    }
}
