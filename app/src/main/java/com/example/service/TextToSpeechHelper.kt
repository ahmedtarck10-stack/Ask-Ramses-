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

        internal fun isVoiceInstalledAndUsable(voice: Voice): Boolean {
            val features = runCatching { voice.features }.getOrNull() ?: return true
            return features.none {
                it.equals(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED, ignoreCase = true) ||
                    it.contains("notInstalled", ignoreCase = true)
            }
        }

        internal fun detectIsEnglishText(text: String, languageCode: String? = null): Boolean {
            val arabicChars = text.count { it in '\u0600'..'\u06FF' }
            val latinChars = text.count { it in 'a'..'z' || it in 'A'..'Z' }
            if (arabicChars > 0 && latinChars == 0) return false
            if (latinChars > 0 && arabicChars == 0) return true
            if (arabicChars > 0 || latinChars > 0) {
                return latinChars > arabicChars
            }
            return languageCode?.startsWith("en", ignoreCase = true) == true
        }

        internal fun selectBestVoice(
            availableVoices: Collection<Voice>,
            isEnglish: Boolean,
            targetGender: VoiceGender
        ): Voice? {
            val langPrefix = if (isEnglish) "en" else "ar"
            val localeMatched = availableVoices.filter { voice ->
                isVoiceInstalledAndUsable(voice) && runCatching {
                    voice.locale?.language?.lowercase(Locale.ROOT)?.startsWith(langPrefix) == true
                }.getOrDefault(false)
            }
            if (localeMatched.isEmpty()) return null

            val genderMatched = localeMatched.filter { voice ->
                classifyVoiceGenderToken(voice.name, runCatching { voice.features }.getOrNull()) == targetGender
            }
            val pool = if (genderMatched.isNotEmpty()) genderMatched else localeMatched

            // Prefer local (non-network-required), country-matched, high-quality voices for instant consistent playback
            return pool.sortedWith(
                compareByDescending<Voice> { !it.isNetworkConnectionRequired }
                    .thenByDescending {
                        if (!isEnglish && it.locale?.country.equals("EG", ignoreCase = true)) 1
                        else if (isEnglish && it.locale?.country.equals("US", ignoreCase = true)) 1
                        else 0
                    }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            ).firstOrNull()
        }
    }

    private data class PendingSpeakRequest(
        val text: String,
        val languageCode: String?,
        val onDoneCallback: (() -> Unit)?
    )

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var preferredGender: VoiceGender = VoiceGender.MALE

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var currentDoneCallback: (() -> Unit)? = null
    @Volatile
    private var pendingSpeakRequest: PendingSpeakRequest? = null
    private var pendingInitTimeoutRunnable: Runnable? = null
    private var startWatchdogRunnable: Runnable? = null
    private var finishWatchdogRunnable: Runnable? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    cancelPendingInitTimeout()
                    if (status == TextToSpeech.SUCCESS) {
                        configureInitializedEngine()
                        val queued = pendingSpeakRequest
                        pendingSpeakRequest = null
                        if (queued != null) {
                            speak(queued.text, queued.languageCode, queued.onDoneCallback)
                        }
                    } else {
                        Log.e("TTS", "TextToSpeech init failed with status: $status")
                        isInitialized = false
                        val queued = pendingSpeakRequest
                        pendingSpeakRequest = null
                        queued?.onDoneCallback?.invoke()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("TTS", "TextToSpeech service unavailable: ${e.message}")
            tts = null
            isInitialized = false
        }
    }

    private fun configureInitializedEngine() {
        val engine = tts ?: return
        val arabicLocale = Locale.forLanguageTag("ar-EG")
        val result = runCatching { engine.setLanguage(arabicLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val arFallback = runCatching { engine.setLanguage(Locale.forLanguageTag("ar")) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (arFallback == TextToSpeech.LANG_MISSING_DATA || arFallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                runCatching { engine.language = Locale.getDefault() }
            }
        }
        try {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } catch (_: Exception) {}

        applyGenderVoiceAndPitch(isEnglish = false)
        isInitialized = true

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                cancelStartWatchdog()
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                clearWatchdogs()
                _isSpeaking.value = false
                mainHandler.post {
                    val cb = currentDoneCallback
                    currentDoneCallback = null
                    cb?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                clearWatchdogs()
                _isSpeaking.value = false
                mainHandler.post {
                    val cb = currentDoneCallback
                    currentDoneCallback = null
                    cb?.invoke()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                clearWatchdogs()
                _isSpeaking.value = false
                Log.w("TTS", "TTS error code: $errorCode")
                mainHandler.post {
                    val cb = currentDoneCallback
                    currentDoneCallback = null
                    cb?.invoke()
                }
            }
        })
    }

    fun isSpeakingOrPending(): Boolean = _isSpeaking.value || pendingSpeakRequest != null

    fun setVoiceGender(gender: VoiceGender) {
        preferredGender = gender
    }

    fun getVoiceGender(): VoiceGender = preferredGender

    private fun applyLocaleChain(engine: TextToSpeech, isEnglish: Boolean): Boolean {
        if (isEnglish) {
            val usRes = runCatching { engine.setLanguage(Locale.US) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (usRes != TextToSpeech.LANG_MISSING_DATA && usRes != TextToSpeech.LANG_NOT_SUPPORTED) return true
            val enRes = runCatching { engine.setLanguage(Locale.ENGLISH) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            return enRes != TextToSpeech.LANG_MISSING_DATA && enRes != TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            val egRes = runCatching { engine.setLanguage(Locale.forLanguageTag("ar-EG")) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (egRes != TextToSpeech.LANG_MISSING_DATA && egRes != TextToSpeech.LANG_NOT_SUPPORTED) return true
            val arRes = runCatching { engine.setLanguage(Locale.forLanguageTag("ar")) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (arRes != TextToSpeech.LANG_MISSING_DATA && arRes != TextToSpeech.LANG_NOT_SUPPORTED) return true
            runCatching { engine.language = Locale.getDefault() }
            return false
        }
    }

    private fun applyGenderVoiceAndPitch(isEnglish: Boolean) {
        val engine = tts ?: return
        val targetGender = preferredGender
        var matchedExplicitVoice = false

        try {
            applyLocaleChain(engine, isEnglish)

            val voices = runCatching { engine.voices }.getOrNull()
            if (!voices.isNullOrEmpty()) {
                val chosen = selectBestVoice(voices, isEnglish = isEnglish, targetGender = targetGender)
                if (chosen != null) {
                    val setRes = runCatching { engine.setVoice(chosen) }.getOrDefault(TextToSpeech.ERROR)
                    matchedExplicitVoice = (setRes == TextToSpeech.SUCCESS) &&
                        classifyVoiceGenderToken(chosen.name, runCatching { chosen.features }.getOrNull()) == targetGender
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
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { speak(text, languageCode, onDoneCallback) }
            return
        }

        if (!isInitialized || tts == null) {
            pendingSpeakRequest?.onDoneCallback?.invoke()
            pendingSpeakRequest = PendingSpeakRequest(text, languageCode, onDoneCallback)
            cancelPendingInitTimeout()
            if (tts == null) {
                pendingSpeakRequest = null
                onDoneCallback?.invoke()
                return
            }
            val timeoutRunnable = Runnable {
                val queued = pendingSpeakRequest ?: return@Runnable
                pendingSpeakRequest = null
                if (isInitialized && tts != null) {
                    speak(queued.text, queued.languageCode, queued.onDoneCallback)
                } else {
                    Log.w("TTS", "Timed out waiting for TTS engine initialization")
                    queued.onDoneCallback?.invoke()
                }
            }
            pendingInitTimeoutRunnable = timeoutRunnable
            mainHandler.postDelayed(timeoutRunnable, 2400L)
            return
        }

        stopInternal(clearPending = true)

        currentDoneCallback = onDoneCallback

        val maxAllowed = runCatching {
            (TextToSpeech.getMaxSpeechInputLength() - 100).coerceIn(1000, 3800)
        }.getOrDefault(3800)

        // Strip hidden thinking/audio control tokens, URLs, emojis, and markdown symbols for smooth natural speech
        val cleaned = text
            .replace(Regex("(?is)<thought>.*?</thought>"), " ")
            .replace(Regex("(?is)<thinking>.*?</thinking>"), " ")
            .replace(Regex("<\\|[^|>]*\\|>"), " ")
            .replace(Regex("(?i)\\[(audio_token|audio|thought|thinking|hidden_token)\\]"), " ")
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[*#_`~>\\[\\]()•★✨🔊🎙️📞⌨️▶️⏸️]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxAllowed)

        if (cleaned.isBlank()) {
            val cb = currentDoneCallback
            currentDoneCallback = null
            mainHandler.post { cb?.invoke() }
            return
        }

        // Detect actual spoken script (Arabic vs English) so Arabic replies speak cleanly even in EN UI mode
        val isEnglish = detectIsEnglishText(cleaned, languageCode)
        applyGenderVoiceAndPitch(isEnglish = isEnglish)

        val utteranceId = "ramses_speech_${System.currentTimeMillis()}"
        _isSpeaking.value = true
        var retriedDefaultVoice = false

        val speakStatus = runCatching {
            tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (speakStatus == TextToSpeech.ERROR) {
            clearWatchdogs()
            _isSpeaking.value = false
            val cb = currentDoneCallback
            currentDoneCallback = null
            mainHandler.post { cb?.invoke() }
            return
        }

        // Fast start watchdog: if an OEM voice silently stalls within 1100ms without speaking, reset to OS default voice & retry
        val startGuard = Runnable {
            if (!_isSpeaking.value || retriedDefaultVoice) return@Runnable
            val engine = tts ?: return@Runnable
            if (runCatching { !engine.isSpeaking }.getOrDefault(false)) {
                retriedDefaultVoice = true
                runCatching {
                    engine.stop()
                    runCatching {
                        val defaultVoice = engine.defaultVoice
                        if (defaultVoice != null && isVoiceInstalledAndUsable(defaultVoice)) {
                            engine.voice = defaultVoice
                        }
                    }
                    applyLocaleChain(engine, isEnglish)
                    engine.setPitch(if (preferredGender == VoiceGender.FEMALE) 1.15f else 0.86f)
                    engine.setSpeechRate(1.03f)
                    val retryRes = engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "${utteranceId}_retry")
                    if (retryRes == TextToSpeech.ERROR) {
                        clearWatchdogs()
                        _isSpeaking.value = false
                        val cb = currentDoneCallback
                        currentDoneCallback = null
                        cb?.invoke()
                    }
                }
            }
        }
        startWatchdogRunnable = startGuard
        mainHandler.postDelayed(startGuard, 1100L)

        // Smart non-interrupting watchdog: never marks speech done while tts.isSpeaking is still true
        val initialDelayMs = maxOf(2_800L, minOf(18_000L, cleaned.length * 85L + 1_800L))
        scheduleWatchdogCheck(initialDelayMs)
    }

    private fun scheduleWatchdogCheck(delayMs: Long) {
        cancelFinishWatchdog()
        val guard = Runnable {
            if (!_isSpeaking.value) return@Runnable
            if (runCatching { tts?.isSpeaking == true }.getOrDefault(false)) {
                scheduleWatchdogCheck(1500L)
            } else {
                clearWatchdogs()
                _isSpeaking.value = false
                val cb = currentDoneCallback
                currentDoneCallback = null
                cb?.invoke()
            }
        }
        finishWatchdogRunnable = guard
        mainHandler.postDelayed(guard, delayMs)
    }

    private fun cancelPendingInitTimeout() {
        pendingInitTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingInitTimeoutRunnable = null
    }

    private fun cancelStartWatchdog() {
        startWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        startWatchdogRunnable = null
    }

    private fun cancelFinishWatchdog() {
        finishWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        finishWatchdogRunnable = null
    }

    private fun clearWatchdogs() {
        cancelStartWatchdog()
        cancelFinishWatchdog()
    }

    private fun stopInternal(clearPending: Boolean) {
        if (clearPending) {
            pendingSpeakRequest = null
            cancelPendingInitTimeout()
        }
        clearWatchdogs()
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        currentDoneCallback = null
    }

    fun stop() {
        stopInternal(clearPending = true)
    }

    fun shutdown() {
        stopInternal(clearPending = true)
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
    }
}
