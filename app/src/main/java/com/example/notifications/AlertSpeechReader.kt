package com.example.notifications

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.domain.LocalizationManager
import com.example.model.AppLanguage
import com.example.model.WeatherChangeAlert
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AlertSpeechFormatter {
  fun formatAlert(alert: WeatherChangeAlert, language: AppLanguage): String {
    val sev = alert.severity.localizedLabel(language)
    val stationSpoken = alert.icao.toCharArray().joinToString(" ")
    val cleanSummary = alert.summary.replace("→", ", ").replace("·", ", ").trim()
    return when (language) {
      AppLanguage.RU -> "$sev. Аэродром ${alert.airportName}, $stationSpoken. $cleanSummary."
      AppLanguage.EN -> "$sev. Aerodrome ${alert.airportName}, $stationSpoken. $cleanSummary."
      AppLanguage.TK -> "$sev. Aerodrom ${alert.airportName}, $stationSpoken. $cleanSummary."
    }
  }

  fun formatBanner(icao: String, text: String, language: AppLanguage): String {
    val clean = text.replace("→", ", ").replace("·", ", ").trim()
    val stationSpoken = icao.toCharArray().joinToString(" ")
    return when (language) {
      AppLanguage.RU -> "Предупреждение для $stationSpoken. $clean."
      AppLanguage.EN -> "Warning for $stationSpoken. $clean."
      AppLanguage.TK -> "$stationSpoken üçin duýduryş. $clean."
    }
  }

  fun preferredLocaleFor(language: AppLanguage): Locale = when (language) {
    AppLanguage.RU -> Locale.forLanguageTag("ru-RU")
    AppLanguage.EN -> Locale.US
    AppLanguage.TK -> Locale.forLanguageTag("tr-TR")
  }
}

class AlertSpeechReader(
  context: Context,
) {
  private val appContext = context.applicationContext
  private var tts: TextToSpeech? = null
  private var isReady: Boolean = false
  private var pendingText: String? = null
  private var pendingId: String? = null
  private var pendingLanguage: AppLanguage = AppLanguage.RU

  private val _activeUtteranceId = MutableStateFlow<String?>(null)
  val activeUtteranceId: StateFlow<String?> = _activeUtteranceId.asStateFlow()

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  private fun ensureInitialized() {
    if (tts != null) return
    var instance: TextToSpeech? = null
    instance = TextToSpeech(appContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        isReady = true
        instance?.setSpeechRate(0.95f)
        instance?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {
            _isSpeaking.value = true
            _activeUtteranceId.value = utteranceId
          }

          override fun onDone(utteranceId: String?) {
            _isSpeaking.value = false
            if (_activeUtteranceId.value == utteranceId) {
              _activeUtteranceId.value = null
            }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            _isSpeaking.value = false
            if (_activeUtteranceId.value == utteranceId) {
              _activeUtteranceId.value = null
            }
          }
        })
        val text = pendingText
        val id = pendingId
        if (text != null && id != null) {
          pendingText = null
          pendingId = null
          speakInternal(text, id, pendingLanguage)
        }
      } else {
        isReady = false
      }
    }
    tts = instance
  }

  fun toggleSpeak(text: String, utteranceId: String, language: AppLanguage) {
    if (_isSpeaking.value && _activeUtteranceId.value == utteranceId) {
      stop()
      return
    }
    speak(text, utteranceId, language)
  }

  fun speak(text: String, utteranceId: String, language: AppLanguage) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    ensureInitialized()
    if (!isReady) {
      pendingText = clean
      pendingId = utteranceId
      pendingLanguage = language
      return
    }
    speakInternal(clean, utteranceId, language)
  }

  private fun speakInternal(text: String, utteranceId: String, language: AppLanguage) {
    val engine = tts ?: return
    runCatching {
      val preferred = AlertSpeechFormatter.preferredLocaleFor(language)
      val res = engine.setLanguage(preferred)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        val fallbackRes = engine.setLanguage(Locale.US)
        if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
          engine.language = Locale.getDefault()
        }
      }
      _isSpeaking.value = true
      _activeUtteranceId.value = utteranceId
      engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }.onFailure {
      _isSpeaking.value = false
      _activeUtteranceId.value = null
    }
  }

  fun stop() {
    pendingText = null
    pendingId = null
    runCatching { tts?.stop() }
    _isSpeaking.value = false
    _activeUtteranceId.value = null
  }

  fun shutdown() {
    stop()
    runCatching { tts?.shutdown() }
    tts = null
    isReady = false
  }
}

fun formatBackgroundCheckAgo(
  lastCheckMillis: Long,
  nowMillis: Long,
  language: AppLanguage,
): String {
  if (lastCheckMillis <= 0L) {
    return LocalizationManager.pick(
      language,
      "ещё не выполнялась",
      "not run yet",
      "entek geçirilmedi",
    )
  }
  val diffMin = ((nowMillis - lastCheckMillis) / 60_000L).coerceAtLeast(0L)
  return when {
    diffMin < 1L -> LocalizationManager.pick(language, "только что", "just now", "ýaňyja")
    diffMin < 60L -> LocalizationManager.pick(language, "$diffMin мин назад", "${diffMin}m ago", "$diffMin min öň")
    else -> {
      val hours = diffMin / 60L
      val rem = diffMin % 60L
      LocalizationManager.pick(
        language,
        "${hours}ч ${rem}м назад",
        "${hours}h ${rem}m ago",
        "${hours}s ${rem}m öň",
      )
    }
  }
}
