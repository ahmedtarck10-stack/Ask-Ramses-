package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.model.VoiceGender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class TextToSpeechHelper(context: Context) {

    companion object {
        private val FEMALE_VOICE_TOKENS = listOf(
            "female", "#female", "gender=female",
            "arz", "arc", "tpf", "tpc", "iog", "sfg",
            "wavenet-c", "wavenet-e", "wavenet-f", "wavenet-g", "wavenet-h",
            "standard-a", "standard-d", "leda", "aoede", "kore", "zephyr", "hoda", "salma", "laila", "mariam"
        )

        private val MALE_VOICE_TOKENS = listOf(
            "male", "#male", "gender=male",
            "ard", "are", "iom", "iob", "tpd",
            "wavenet-a", "wavenet-b", "wavenet-d", "wavenet-i", "wavenet-j",
            "standard-b", "standard-c", "charon", "puck", "fenrir", "orus", "tarik", "maged", "omar", "naayf"
        )

        internal fun classifyVoiceGenderToken(voiceName: String, features: Set<String>? = null): VoiceGender? {
            val lowerName = voiceName.lowercase(Locale.ROOT)
            val lowerFeatures = features?.map { it.lowercase(Locale.ROOT) }.orEmpty()

            if (lowerFeatures.any { it == "female" || it.contains("gender=female") || it.contains("#female") }) {
                return VoiceGender.FEMALE
            }
            if (lowerFeatures.any { it == "male" || it.contains("gender=male") || it.contains("#male") }) {
                return VoiceGender.MALE
            }

            // Check explicit word boundaries first so "female" isn't matched as "male"
            if (lowerName.contains("female")) return VoiceGender.FEMALE
            if (Regex("(^|[-_#.])male($|[-_#.])").containsMatchIn(lowerName)) return VoiceGender.MALE

            // Google TTS Arabic specific voice codes: ar-xa-x-ard / are (male), ar-xa-x-arz / arc (female)
            if (lowerName.contains("-arz") || lowerName.contains("-arc")) return VoiceGender.FEMALE
            if (lowerName.contains("-ard") || lowerName.contains("-are")) return VoiceGender.MALE

            if (FEMALE_VOICE_TOKENS.any { token -> token != "female" && lowerName.contains(token) }) {
                return VoiceGender.FEMALE
            }
            if (MALE_VOICE_TOKENS.any { token -> token != "male" && lowerName.contains(token) }) {
                return VoiceGender.MALE
            }
            return null
        }

        internal fun selectBestVoice(
            availableVoices: Collection<Voice>,
            isEnglish: Boolean,
            targetGender: VoiceGender
        ): Voice? {
            val langPrefix = if (isEnglish) "en" else "ar"
            val localeMatched = availableVoices.filter { voice ->
                runCatching {
                    voice.locale?.language?.lowercase(Locale.ROOT)?.startsWith(langPrefix) == true
                }.getOrDefault(false)
            }
            if (localeMatched.isEmpty()) return null

            val genderMatched = localeMatched.filter { voice ->
                classifyVoiceGenderToken(voice.name, runCatching { voice.features }.getOrNull()) == targetGender
            }
            if (genderMatched.isEmpty()) return null

            // Prefer local (non-network-required) high-quality voices for instant consistent playback
            return genderMatched.sortedWith(
                compareByDescending<Voice> { !it.isNetworkConnectionRequired }
                    .thenByDescending {
                        if (!isEnglish && it.locale?.country.equals("EG", ignoreCase = true)) 1 else 0
                    }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            ).firstOrNull()
        }
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    @Volatile
    private var preferredGender: VoiceGender = VoiceGender.MALE

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var currentDoneCallback: (() -> Unit)? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val arabicLocale = Locale.forLanguageTag("ar-EG")
                    val result = tts?.setLanguage(arabicLocale)
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.language = Locale.getDefault()
                    }
                    try {
                        tts?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                    } catch (_: Exception) {}

                    applyGenderVoiceAndPitch(isEnglish = false)
                    isInitialized = true

                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.removeCallbacksAndMessages(null)
                            _isSpeaking.value = false
                            mainHandler.post {
                                val cb = currentDoneCallback
                                currentDoneCallback = null
                                cb?.invoke()
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.removeCallbacksAndMessages(null)
                            _isSpeaking.value = false
                            mainHandler.post {
                                val cb = currentDoneCallback
                                currentDoneCallback = null
                                cb?.invoke()
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.removeCallbacksAndMessages(null)
                            _isSpeaking.value = false
                            Log.w("TTS", "TTS error code: $errorCode")
                            mainHandler.post {
                                val cb = currentDoneCallback
                                currentDoneCallback = null
                                cb?.invoke()
                            }
                        }
                    })
                } else {
                    Log.e("TTS", "TextToSpeech init failed with status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e("TTS", "TextToSpeech service unavailable: ${e.message}")
            tts = null
            isInitialized = false
        }
    }

    fun setVoiceGender(gender: VoiceGender) {
        preferredGender = gender
    }

    fun getVoiceGender(): VoiceGender = preferredGender

    private fun applyGenderVoiceAndPitch(isEnglish: Boolean) {
        val engine = tts ?: return
        val targetGender = preferredGender
        var matchedExplicitVoice = false

        try {
            if (isEnglish) {
                engine.language = Locale.US
            } else {
                val arResult = engine.setLanguage(Locale.forLanguageTag("ar-EG"))
                if (arResult == TextToSpeech.LANG_MISSING_DATA || arResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.language = Locale.forLanguageTag("ar")
                }
            }

            val voices = runCatching { engine.voices }.getOrNull()
            if (!voices.isNullOrEmpty()) {
                val chosen = selectBestVoice(voices, isEnglish = isEnglish, targetGender = targetGender)
                if (chosen != null) {
                    val setRes = runCatching { engine.setVoice(chosen) }.getOrDefault(TextToSpeech.ERROR)
                    matchedExplicitVoice = (setRes == TextToSpeech.SUCCESS)
                }
            }

            val pitch = when (targetGender) {
                VoiceGender.MALE -> if (matchedExplicitVoice) 0.93f else 0.80f
                VoiceGender.FEMALE -> if (matchedExplicitVoice) 1.05f else 1.18f
            }
            engine.setPitch(pitch)
            engine.setSpeechRate(1.03f)
        } catch (e: Exception) {
            Log.w("TTS", "Error applying voice gender/language", e)
        }
    }

    fun speak(text: String, languageCode: String? = null, onDoneCallback: (() -> Unit)? = null) {
        if (!isInitialized || tts == null) {
            mainHandler.postDelayed({
                if (isInitialized && tts != null) {
                    speak(text, languageCode, onDoneCallback)
                } else {
                    onDoneCallback?.invoke()
                }
            }, 600)
            return
        }
        stop()

        currentDoneCallback = onDoneCallback

        val maxAllowed = runCatching {
            (TextToSpeech.getMaxSpeechInputLength() - 100).coerceIn(1000, 3800)
        }.getOrDefault(3800)

        // Strip hidden thinking/audio control tokens and markdown symbols for smooth natural speech
        val cleaned = text
            .replace(Regex("(?is)<thought>.*?</thought>"), " ")
            .replace(Regex("(?is)<thinking>.*?</thinking>"), " ")
            .replace(Regex("<\\|[^|>]*\\|>"), " ")
            .replace(Regex("(?i)\\[(audio_token|audio|thought|thinking|hidden_token)\\]"), " ")
            .replace(Regex("[*#_`~>\\[\\]()]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxAllowed)

        if (cleaned.isBlank()) {
            mainHandler.post { onDoneCallback?.invoke() }
            return
        }

        // Detect if text is mostly English or Arabic
        val isEnglish = when {
            languageCode?.startsWith("en", ignoreCase = true) == true -> true
            languageCode?.startsWith("ar", ignoreCase = true) == true -> false
            else -> {
                val arabicChars = cleaned.count { it in '\u0600'..'\u06FF' }
                val latinChars = cleaned.count { it in 'a'..'z' || it in 'A'..'Z' }
                latinChars > arabicChars
            }
        }

        applyGenderVoiceAndPitch(isEnglish = isEnglish)

        val utteranceId = "ramses_speech_${System.currentTimeMillis()}"
        _isSpeaking.value = true
        var retriedDefaultVoice = false

        val speakStatus = runCatching {
            tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (speakStatus == TextToSpeech.ERROR) {
            _isSpeaking.value = false
            val cb = currentDoneCallback
            currentDoneCallback = null
            mainHandler.post { cb?.invoke() }
            return
        }

        // Fast start watchdog: if an OEM voice silently stalls within 1400ms without speaking, retry with OS default language voice
        mainHandler.postDelayed({
            if (!_isSpeaking.value || retriedDefaultVoice) return@postDelayed
            val engine = tts ?: return@postDelayed
            if (runCatching { !engine.isSpeaking }.getOrDefault(false)) {
                retriedDefaultVoice = true
                runCatching {
                    engine.stop()
                    val fallbackLocale = if (isEnglish) Locale.US else Locale.forLanguageTag("ar-EG")
                    engine.language = fallbackLocale
                    engine.setPitch(if (preferredGender == VoiceGender.FEMALE) 1.15f else 0.86f)
                    engine.setSpeechRate(1.03f)
                    engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "${utteranceId}_retry")
                }
            }
        }, 1400L)

        // Smart non-interrupting watchdog: never marks speech done while tts.isSpeaking is still true!
        val initialDelayMs = maxOf(2_800L, minOf(18_000L, cleaned.length * 85L + 1_800L))
        scheduleWatchdogCheck(initialDelayMs)
    }

    private fun scheduleWatchdogCheck(delayMs: Long) {
        mainHandler.postDelayed({
            if (!_isSpeaking.value) return@postDelayed
            if (runCatching { tts?.isSpeaking == true }.getOrDefault(false)) {
                scheduleWatchdogCheck(1500L)
            } else {
                _isSpeaking.value = false
                val cb = currentDoneCallback
                currentDoneCallback = null
                cb?.invoke()
            }
        }, delayMs)
    }

    fun stop() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        currentDoneCallback = null
    }

    fun shutdown() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        _isSpeaking.value = false
        currentDoneCallback = null
    }
}
