package com.pocketai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Speech-to-text with Android's recognizer. Create and call on the main thread. */
class SpeechInput(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun listen(
        onLevel: (Float) -> Unit = {},
        onPartial: (String) -> Unit = {},
        onResult: (String) -> Unit,
        onFail: (code: Int) -> Unit,
    ) {
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) = onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) = onFail(error)
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partial: Bundle?) {
                partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onResults(results: Bundle?) {
                onResult(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
            }
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        })
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
    }

    companion object {
        /** Silence or nothing understood: in conversation mode we simply listen again. */
        fun isSilence(code: Int) =
            code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    }
}

/** Text-to-speech that can be fed sentence by sentence while the model is still writing. */
class Speaker(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val pending = AtomicInteger(0)
    private var ready = false
    private var onIdle: (() -> Unit)? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = finished()
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished()
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished()
        })
    }

    private fun finished() {
        if (pending.decrementAndGet() <= 0) {
            pending.set(0)
            main.post { onIdle?.invoke() }
        }
    }

    val isSpeaking: Boolean get() = pending.get() > 0

    /** Called once everything queued has been spoken. */
    fun setOnIdle(cb: (() -> Unit)?) {
        onIdle = cb
    }

    fun speak(text: String) {
        val clean = text.replace(Regex("[*#`_>]"), "").trim()
        if (!ready || clean.isEmpty()) return
        pending.incrementAndGet()
        tts.speak(clean, TextToSpeech.QUEUE_ADD, null, "u${System.nanoTime()}")
    }

    fun setRate(rate: Float) {
        tts.setSpeechRate(rate)
    }

    fun stop() {
        pending.set(0)
        tts.stop()
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
