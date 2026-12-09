package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class SpeechRecognizerHelper(private val context: Context) {

    companion object {
        internal fun shouldPromotePartialOnError(errorCode: Int): Boolean {
            return errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                errorCode == SpeechRecognizer.ERROR_CLIENT ||
                errorCode == SpeechRecognizer.ERROR_NETWORK ||
                errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                errorCode == SpeechRecognizer.ERROR_SERVER ||
                errorCode == 11 // ERROR_SERVER_DISCONNECTED
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private val turnGeneration = AtomicInteger(0)
    private val turnCompleted = AtomicBoolean(false)
    @Volatile
    private var turnPartialText: String = ""
    private var pendingStartRunnable: Runnable? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _recognizedText = MutableStateFlow("")
    val recognizedText: StateFlow<String> = _recognizedText.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    var onSpeechCompleted: ((String) -> Unit)? = null
    var onPartialSpeech: ((String) -> Unit)? = null
    var onErrorOccurred: ((String, Int) -> Unit)? = null
    var onEndOfSpeechDetected: (() -> Unit)? = null

    fun startListening(languageCode: String = "ar-EG") {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { startListening(languageCode) }
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w("SpeechHelper", "SpeechRecognizer not available on this device")
            onErrorOccurred?.invoke("التعرف على الصوت غير مدعوم على هذا الجهاز / Speech recognition unavailable", -1)
            return
        }

        val hadExistingRecognizer = speechRecognizer != null
        stopListeningInternal()

        val activeGen = turnGeneration.incrementAndGet()
        turnPartialText = ""
        turnCompleted.set(false)

        if (hadExistingRecognizer) {
            // Brief binder settle prevents OEM ERROR_RECOGNIZER_BUSY / ERROR_CLIENT right after destroy()
            val delayed = Runnable {
                if (turnGeneration.get() == activeGen) {
                    beginRecognitionTurn(languageCode, activeGen)
                }
            }
            pendingStartRunnable = delayed
            mainHandler.postDelayed(delayed, 80L)
        } else {
            beginRecognitionTurn(languageCode, activeGen)
        }
    }

    private fun beginRecognitionTurn(languageCode: String, activeGen: Int) {
        if (turnGeneration.get() != activeGen) return
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (turnGeneration.get() != activeGen) return
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        if (turnGeneration.get() != activeGen) return
                        _rmsDb.value = rmsdB
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        if (turnGeneration.get() != activeGen) return
                        _isListening.value = false
                        mainHandler.post {
                            if (turnGeneration.get() == activeGen && !turnCompleted.get()) {
                                onEndOfSpeechDetected?.invoke()
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        if (turnGeneration.get() != activeGen) return
                        _isListening.value = false

                        val capturedPartial = turnPartialText.trim()
                        if (capturedPartial.isNotBlank() && shouldPromotePartialOnError(error)) {
                            if (turnCompleted.compareAndSet(false, true)) {
                                Log.d("SpeechHelper", "Promoted partial transcript on recoverable error $error: $capturedPartial")
                                _recognizedText.value = capturedPartial
                                mainHandler.post {
                                    if (turnGeneration.get() == activeGen) {
                                        onSpeechCompleted?.invoke(capturedPartial)
                                    }
                                }
                                return
                            }
                        }

                        if (!turnCompleted.compareAndSet(false, true)) return
                        val errorMsg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Speech client reset"
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error in speech service"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech input timed out"
                            else -> "Speech recognition error code $error"
                        }
                        Log.d("SpeechHelper", "SpeechRecognizer error: $errorMsg ($error)")
                        mainHandler.post {
                            if (turnGeneration.get() == activeGen) {
                                onErrorOccurred?.invoke(errorMsg, error)
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        if (turnGeneration.get() != activeGen) return
                        _isListening.value = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val finalCandidate = matches?.firstOrNull()?.trim().orEmpty()
                        val resolvedText = finalCandidate.ifBlank { turnPartialText.trim() }
                        if (resolvedText.isNotBlank()) {
                            if (turnCompleted.compareAndSet(false, true)) {
                                _recognizedText.value = resolvedText
                                mainHandler.post {
                                    if (turnGeneration.get() == activeGen) {
                                        onSpeechCompleted?.invoke(resolvedText)
                                    }
                                }
                            }
                        } else if (turnCompleted.compareAndSet(false, true)) {
                            mainHandler.post {
                                if (turnGeneration.get() == activeGen) {
                                    onErrorOccurred?.invoke("No speech recognized", SpeechRecognizer.ERROR_NO_MATCH)
                                }
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (turnGeneration.get() != activeGen) return
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        if (text.isNotBlank()) {
                            turnPartialText = text
                            _recognizedText.value = text
                            mainHandler.post {
                                if (turnGeneration.get() == activeGen && !turnCompleted.get()) {
                                    onPartialSpeech?.invoke(text)
                                }
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val langTag = if (languageCode.startsWith("en", ignoreCase = true)) "en-US" else "ar-EG"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra("android.speech.extra.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MS", 1800L)
                putExtra("android.speech.extra.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MS", 1500L)
                putExtra("android.speech.extra.SPEECH_INPUT_MINIMUM_LENGTH_MS", 1200L)
            }

            _isListening.value = true
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            Log.e("SpeechHelper", "Failed to start speech recognition", e)
            if (turnCompleted.compareAndSet(false, true)) {
                mainHandler.post {
                    onErrorOccurred?.invoke(e.localizedMessage ?: "Failed to start speech recognition", -2)
                }
            }
        }
    }

    private fun stopListeningInternal() {
        pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingStartRunnable = null
        turnGeneration.incrementAndGet()
        turnPartialText = ""
        turnCompleted.set(true)
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            // Ignored safely
        } finally {
            speechRecognizer = null
            _isListening.value = false
        }
    }

    fun stopListening() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { stopListening() }
            return
        }
        stopListeningInternal()
    }
}
