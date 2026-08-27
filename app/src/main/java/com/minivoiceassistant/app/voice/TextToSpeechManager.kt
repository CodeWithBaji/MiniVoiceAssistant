package com.minivoiceassistant.app.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume

/** Result of connecting to the device TTS engine. */
sealed interface TtsInitResult {
    data object Success : TtsInitResult
    data class Failure(val message: String) : TtsInitResult
}

/** Outcome of a single [TextToSpeechManager.speak] call. */
sealed interface SpeakResult {
    data object Completed : SpeakResult
    data object Stopped : SpeakResult
    data class Failed(val message: String) : SpeakResult
}

/**
 * Wraps Android [TextToSpeech].
 *
 * Stores [Context.getApplicationContext] only so an Activity rotation
 * cannot leak. Call [shutdown] when the owner is destroyed.
 *
 * Utterance callbacks arrive on a binder thread. This class only resumes
 * coroutines from those callbacks; it never updates Compose there.
 */
class TextToSpeechManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initMutex = Mutex()
    private val lock = Any()

    private var tts: TextToSpeech? = null
    private var ready = false
    private var currentUtteranceId: String? = null
    private var pendingSpeak: CancellableContinuation<SpeakResult>? = null

    /**
     * Utterance callbacks arrive on a binder thread, not the main thread.
     * We only resume coroutines here (thread-safe). We do not touch Compose.
     */
    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            finishIfCurrent(utteranceId, SpeakResult.Completed)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            finishIfCurrent(utteranceId, SpeakResult.Failed("TTS playback failed"))
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            finishIfCurrent(
                utteranceId,
                SpeakResult.Failed("TTS playback failed (code $errorCode)")
            )
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            finishIfCurrent(utteranceId, SpeakResult.Stopped)
        }
    }

    /**
     * Connects to the TTS engine and sets the default locale.
     * Safe to call more than once; returns immediately if already ready.
     */
    suspend fun initialize(): TtsInitResult = initMutex.withLock {
        if (ready) return@withLock TtsInitResult.Success
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<TtsInitResult> { cont ->
                releaseEngine()
                tts = TextToSpeech(appContext) { status ->
                    // onInit can run before the constructor returns on some devices.
                    // Post so [tts] is assigned before we use it.
                    mainHandler.post {
                        completeInit(status, cont)
                    }
                }
                cont.invokeOnCancellation {
                    mainHandler.post { releaseEngine() }
                }
            }
        }
    }

    /**
     * Speaks [text] and suspends until playback completes, is stopped,
     * or fails. Does not block a thread — the coroutine just waits.
     */
    suspend fun speak(text: String): SpeakResult {
        if (text.isBlank()) return SpeakResult.Completed

        when (val init = initialize()) {
            is TtsInitResult.Failure -> return SpeakResult.Failed(init.message)
            TtsInitResult.Success -> Unit
        }

        return suspendCancellableCoroutine { cont ->
            val utteranceId = UUID.randomUUID().toString()
            synchronized(lock) {
                pendingSpeak?.takeIf { it.isActive }?.resume(SpeakResult.Stopped)
                pendingSpeak = cont
                currentUtteranceId = utteranceId
            }

            cont.invokeOnCancellation {
                mainHandler.post { tts?.stop() }
            }

            mainHandler.post {
                val engine = tts
                if (engine == null) {
                    finishIfCurrent(utteranceId, SpeakResult.Failed("TTS engine is not available"))
                    return@post
                }
                val queued = engine.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    utteranceId
                )
                if (queued != TextToSpeech.SUCCESS) {
                    finishIfCurrent(utteranceId, SpeakResult.Failed("TTS rejected the utterance"))
                }
            }
        }
    }

    /** Interrupts current playback. A waiting [speak] call returns [SpeakResult.Stopped]. */
    fun stop() {
        mainHandler.post { tts?.stop() }
    }

    /** Stops playback, clears the listener, and releases the engine. */
    fun shutdown() {
        ready = false
        val utteranceId = synchronized(lock) { currentUtteranceId }
        finishIfCurrent(utteranceId, SpeakResult.Stopped)
        mainHandler.post { releaseEngine() }
    }

    private fun completeInit(
        status: Int,
        cont: CancellableContinuation<TtsInitResult>
    ) {
        if (!cont.isActive) return

        if (status != TextToSpeech.SUCCESS) {
            releaseEngine()
            cont.resume(TtsInitResult.Failure("TTS engine failed to initialize"))
            return
        }

        val engine = tts
        if (engine == null) {
            cont.resume(TtsInitResult.Failure("TTS instance missing after init"))
            return
        }

        when (engine.setLanguage(Locale.getDefault())) {
            TextToSpeech.LANG_MISSING_DATA -> {
                releaseEngine()
                cont.resume(TtsInitResult.Failure("TTS language data is missing"))
            }
            TextToSpeech.LANG_NOT_SUPPORTED -> {
                releaseEngine()
                cont.resume(TtsInitResult.Failure("TTS language is not supported"))
            }
            else -> {
                engine.setOnUtteranceProgressListener(progressListener)
                ready = true
                cont.resume(TtsInitResult.Success)
            }
        }
    }

    private fun finishIfCurrent(utteranceId: String?, result: SpeakResult) {
        val cont = synchronized(lock) {
            if (utteranceId == null || utteranceId != currentUtteranceId) return
            val continuation = pendingSpeak
            pendingSpeak = null
            currentUtteranceId = null
            continuation
        } ?: return

        if (cont.isActive) {
            cont.resume(result)
        }
    }

    private fun releaseEngine() {
        ready = false
        tts?.setOnUtteranceProgressListener(null)
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
