package com.example.service.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.domain.AppLanguage
import com.example.domain.LanguageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

data class AvailableTtsVoice(
    val name: String,
    val localeTag: String,
    val isMaleHint: Boolean,
    val isNetwork: Boolean,
    val quality: Int
)

/**
 * Masculine, calm, professional JARVIS-style bilingual (Persian IR & British English) Text-to-Speech engine.
 * Only lists and uses real voices installed on the device; never fabricates unavailable voices.
 */
class JarvisVoiceEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val scope = CoroutineScope(Dispatchers.Main)
    private var waveJob: Job? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechAmplitude = MutableStateFlow(0f)
    val speechAmplitude: StateFlow<Float> = _speechAmplitude.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<AvailableTtsVoice>>(emptyList())
    val availableVoices: StateFlow<List<AvailableTtsVoice>> = _availableVoices.asStateFlow()

    private val _ttsStatusNote = MutableStateFlow("در حال آماده‌سازی موتور صوتی...")
    val ttsStatusNote: StateFlow<String> = _ttsStatusNote.asStateFlow()

    var speechRate: Float = 0.95f
    var speechPitch: Float = 0.85f // Deep calm masculine register
    var preferredPersianVoice: String = ""
    var preferredEnglishVoice: String = ""

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        startWaveAnimation()
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        stopWaveAnimation()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        stopWaveAnimation()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        stopWaveAnimation()
                    }
                })
                refreshAvailableVoices()
            } else {
                _ttsStatusNote.value = "موتور TTS روی دستگاه آماده نیست (کد $status)."
            }
        }
    }

    fun refreshAvailableVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val mapped = voices.filter {
            val lang = it.locale.language.lowercase()
            lang == "fa" || lang == "en"
        }.map { v ->
            val lower = v.name.lowercase()
            val maleHint = lower.contains("male") ||
                lower.contains("-m-") ||
                lower.contains("gbm") ||
                lower.contains("en-gb-x-gbb") ||
                lower.contains("en-gb-x-gbd") ||
                lower.contains("en-gb-x-rjs") ||
                lower.contains("fa-ir-x-fam")
            AvailableTtsVoice(
                name = v.name,
                localeTag = v.locale.toLanguageTag(),
                isMaleHint = maleHint,
                isNetwork = v.isNetworkConnectionRequired,
                quality = v.quality
            )
        }.sortedWith(compareByDescending<AvailableTtsVoice> { it.isMaleHint }.thenByDescending { it.quality })

        _availableVoices.value = mapped
        val hasPersian = mapped.any { it.localeTag.startsWith("fa", ignoreCase = true) }
        val hasBritish = mapped.any { it.localeTag.equals("en-GB", ignoreCase = true) }
        _ttsStatusNote.value = buildString {
            append(if (hasPersian) "صدای فارسی فعال" else "بسته صوتی فارسی روی موتور دستگاه نصب نیست (از صدای پیش‌فرض/نصب داده TTS استفاده کنید)")
            append(" | ")
            append(if (hasBritish) "انگلیسی بریتانیایی فعال" else "انگلیسی پیش‌فرض")
        }
    }

    fun speak(text: String, forceLang: AppLanguage? = null, flushQueue: Boolean = true) {
        val engine = tts
        if (!isInitialized || engine == null || text.isBlank()) return

        val cleanText = text.replace("**", "").replace("`", "").replace("#", "").trim()
        val lang = forceLang ?: LanguageHelper.detectLanguage(cleanText)

        applyVoiceForLanguage(engine, lang)
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        engine.setPitch(speechPitch.coerceIn(0.65f, 1.25f))

        val queueMode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UUID.randomUUID().toString())
        }
        engine.speak(cleanText, queueMode, params, params.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID))
    }

    suspend fun synthesizeToWavFile(text: String, outFile: File, targetLang: AppLanguage): Boolean =
        suspendCancellableCoroutine { cont ->
            val engine = tts
            if (!isInitialized || engine == null || text.isBlank()) {
                cont.resume(false)
                return@suspendCancellableCoroutine
            }
            val uid = UUID.randomUUID().toString()
            applyVoiceForLanguage(engine, targetLang)
            engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
            engine.setPitch(speechPitch.coerceIn(0.65f, 1.25f))

            val tempListener = object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == uid && cont.isActive) cont.resume(outFile.exists() && outFile.length() > 44)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == uid && cont.isActive) cont.resume(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == uid && cont.isActive) cont.resume(false)
                }
            }
            engine.setOnUtteranceProgressListener(tempListener)
            val res = engine.synthesizeToFile(text, Bundle(), outFile, uid)
            if (res != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(false)
            }
        }

    private fun applyVoiceForLanguage(engine: TextToSpeech, lang: AppLanguage) {
        val targetLocale = if (lang == AppLanguage.EN) Locale.UK else Locale("fa", "IR")
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val customName = if (lang == AppLanguage.EN) preferredEnglishVoice else preferredPersianVoice

        val chosen: Voice? = if (customName.isNotBlank()) {
            voices.firstOrNull { it.name == customName }
        } else {
            val matching = voices.filter { it.locale.language.equals(targetLocale.language, ignoreCase = true) }
            // Prefer UK male voice or deep local high quality voice
            matching.firstOrNull {
                val n = it.name.lowercase()
                (lang != AppLanguage.EN || it.locale.country.equals("GB", ignoreCase = true)) &&
                    (n.contains("male") || n.contains("gbb") || n.contains("gbd") || n.contains("rjs"))
            } ?: matching.firstOrNull { it.locale.country.equals(targetLocale.country, ignoreCase = true) }
                ?: matching.firstOrNull()
        }

        if (chosen != null) {
            engine.voice = chosen
        } else {
            engine.language = targetLocale
        }
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
        stopWaveAnimation()
    }

    fun openInstallTtsDataIntent() {
        runCatching {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun startWaveAnimation() {
        waveJob?.cancel()
        waveJob = scope.launch {
            var phase = 0.0
            while (_isSpeaking.value) {
                phase += 0.45
                _speechAmplitude.value = (0.45f + 0.45f * kotlin.math.abs(kotlin.math.sin(phase)).toFloat())
                delay(70)
            }
        }
    }

    private fun stopWaveAnimation() {
        waveJob?.cancel()
        _speechAmplitude.value = 0f
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
    }
}
