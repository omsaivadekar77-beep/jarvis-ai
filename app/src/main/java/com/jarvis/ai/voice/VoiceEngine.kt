package com.jarvis.ai.voice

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

/** Callbacks from the voice engine. All are delivered on the main thread. */
interface VoiceCallbacks {
    fun onTtsReady()
    fun onTtsFailed(message: String)
    fun onListeningStarted()
    fun onPartialText(text: String)
    fun onFinalText(text: String)
    fun onListenError(message: String, recoverable: Boolean)
    fun onSpeakingStarted()
    fun onSpeakingFinished()
}

/**
 * Wraps Android's SpeechRecognizer (speech to text) and TextToSpeech (text to speech).
 * Both must be used from the main thread, which the ViewModel guarantees.
 */
class VoiceEngine(private val context: Context, private val callbacks: VoiceCallbacks) {

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            main.post { callbacks.onSpeakingStarted() }
        }

        override fun onDone(utteranceId: String?) {
            main.post { callbacks.onSpeakingFinished() }
        }

        override fun onError(utteranceId: String?) {
            main.post { callbacks.onSpeakingFinished() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            main.post { callbacks.onSpeakingFinished() }
        }
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            main.post {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(progressListener)
                    callbacks.onTtsReady()
                } else {
                    callbacks.onTtsFailed(
                        "Text-to-speech could not start. Install a speech engine such as Google Text-to-speech."
                    )
                }
            }
        }
    }

    val isTtsReady: Boolean get() = ttsReady

    /** Names of installed voices whose language is in [languages] (e.g. "en", "hi", "mr"). */
    fun voiceNames(languages: Set<String>): List<String> =
        tts?.voices.orEmpty()
            .filter { it.locale.language in languages }
            .map { it.name }
            .sorted()

    /** Speaks [text]. A null [voiceName] uses the phone's default voice. Returns false if it could not start. */
    fun speak(text: String, voiceName: String?, rate: Float): Boolean {
        val engine = tts
        if (!ttsReady || engine == null) {
            callbacks.onTtsFailed("The voice engine is still starting. Try again in a moment.")
            return false
        }
        if (voiceName != null) {
            engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
        }
        engine.setSpeechRate(rate)
        val result = engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "jarvis-${System.nanoTime()}")
        if (result == TextToSpeech.ERROR) {
            callbacks.onTtsFailed("Could not speak this reply. Try a different voice in Settings.")
            return false
        }
        return true
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startListening(languageTag: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callbacks.onListenError(
                "Speech recognition is not available. Install or enable the Google app.",
                false
            )
            return
        }
        val sr = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            recognizer = it
            it.setRecognitionListener(recognitionListener)
        }
        sr.cancel()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        sr.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            callbacks.onListeningStarted()
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            val (message, recoverable) = errorMessage(error)
            callbacks.onListenError(message, recoverable)
        }

        override fun onResults(results: Bundle?) {
            val text = firstResult(results)
            if (text.isBlank()) callbacks.onListenError("I didn't catch that.", true)
            else callbacks.onFinalText(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = firstResult(partialResults)
            if (text.isNotBlank()) callbacks.onPartialText(text)
        }
    }

    private fun firstResult(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    /** Returns a user-facing message and whether listening can simply be retried. */
    private fun errorMessage(error: Int): Pair<String, Boolean> = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that." to true
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard." to true
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition needs an internet connection." to false
        SpeechRecognizer.ERROR_AUDIO -> "Microphone error. Make sure no other app is recording." to false
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required." to false
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Try again in a moment." to false
        else -> "Speech recognition failed (code $error)." to false
    }
}
