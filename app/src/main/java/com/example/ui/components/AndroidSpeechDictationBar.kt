package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.domain.LocalizationManager
import com.example.domain.VoiceWeatherDictationParser
import com.example.model.AppLanguage
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale

/**
 * Pilot Voice Weather Dictation bar using Android Runtime RECORD_AUDIO permission
 * and on-device SpeechRecognizer + live transcript preview for rapid METAR Table entry.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceWeatherDictationBar(
  stationIcao: String,
  baseMetar: String,
  baseTaf: String,
  preferredWindUnit: WindSpeedUnit,
  onApplyUpdatedMetar: (updatedMetar: String, rawTaf: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val context = LocalContext.current

  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  var transcript by remember { mutableStateOf("") }
  var isListening by remember { mutableStateOf(false) }
  var rmsLevel by remember { mutableFloatStateOf(0f) }
  var permissionDenied by remember { mutableStateOf(false) }
  var recognizerStatus by remember { mutableStateOf<String?>(null) }
  var appliedFeedback by remember { mutableStateOf(false) }

  val recognizerHolder = remember { mutableStateOf<SpeechRecognizer?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      runCatching { recognizerHolder.value?.cancel() }
      runCatching { recognizerHolder.value?.destroy() }
      recognizerHolder.value = null
    }
  }

  fun stopListening() {
    runCatching { recognizerHolder.value?.stopListening() }
    isListening = false
    rmsLevel = 0f
  }

  fun startSpeechRecognition() {
    val available = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    if (!available) {
      recognizerStatus = pick(
        "Сервис распознавания речи на этом устройстве недоступен — введите или вставьте продиктованный текст ниже.",
        "On-device speech service unavailable — type or paste spoken phrase below.",
        "Enjamda ses tanamak hyzmaty elýeterli däl — sözlemi aşakda el bilen ýazyp bilersiňiz.",
      )
      return
    }
    runCatching { recognizerHolder.value?.destroy() }
    val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
    if (sr == null) {
      recognizerStatus = pick(
        "Не удалось инициализировать микрофон для распознавания речи.",
        "Unable to initialize SpeechRecognizer.",
        "Ses tanamak moduly işledilip bilinmedi.",
      )
      return
    }
    recognizerHolder.value = sr
    sr.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {
        isListening = true
        appliedFeedback = false
        recognizerStatus = pick("Слушаю сводку…", "Listening for report…", "Diňleýärin…")
      }

      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {
        rmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
      }

      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() {
        isListening = false
        rmsLevel = 0f
      }

      override fun onError(error: Int) {
        isListening = false
        rmsLevel = 0f
        recognizerStatus = when (error) {
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> pick(
            "Требуется доступ к микрофону.",
            "Microphone permission required.",
            "Mikrofon rugsady gerek.",
          )
          SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> pick(
            "Речь не распознана — повторите или уточните текст ниже.",
            "No speech recognized — try again or edit below.",
            "Ses tanalmady — täzeden synanyşyň.",
          )
          else -> pick(
            "Ошибка распознавания (код $error). Используйте быстрый ввод ниже.",
            "Speech recognition error ($error). You can type phrases below.",
            "Ses ýalňyşy ($error). Aşakda el bilen girizip bilersiňiz.",
          )
        }
      }

      override fun onResults(results: Bundle?) {
        isListening = false
        rmsLevel = 0f
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val best = matches?.firstOrNull().orEmpty()
        if (best.isNotBlank()) {
          transcript = best
          recognizerStatus = pick("Распознано. Нажмите «Применить» для обновления таблицы.", "Recognized. Tap Apply to update table.", "Tanaldy. Tablisa geçirmek üçin «Ulan» basyň.")
        }
      }

      override fun onPartialResults(partialResults: Bundle?) {
        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (!partial.isNullOrBlank()) {
          transcript = partial
        }
      }

      override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    val speechLocaleTag = when (lang) {
      AppLanguage.RU -> "ru-RU"
      AppLanguage.EN -> "en-US"
      AppLanguage.TK -> "ru-RU"
    }
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocaleTag)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
    }
    runCatching { sr.startListening(intent) }
      .onFailure {
        isListening = false
        recognizerStatus = pick(
          "Не удалось запустить диктовку: ${it.message ?: "ошибка"}",
          "Could not start speech recognition: ${it.message ?: "error"}",
          "Ses ýazgyny başlap bolmady.",
        )
      }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      permissionDenied = false
      startSpeechRecognition()
    } else {
      permissionDenied = true
      isListening = false
      recognizerStatus = pick(
        "Доступ к микрофону отклонён. Разрешите запись звука или введите фразу вручную.",
        "Microphone access denied. Grant audio permission or type phrase manually.",
        "Mikrofon rugsady berilmedi. El bilen ýazyp bilersiňiz.",
      )
    }
  }

  val parsed = remember(transcript, baseMetar, stationIcao, preferredWindUnit) {
    VoiceWeatherDictationParser.parse(
      transcript = transcript,
      baseMetar = baseMetar,
      stationIcao = stationIcao,
      preferredWindUnit = preferredWindUnit,
    )
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("voice_weather_dictation_bar")
      .clip(RoundedCornerShape(8.dp))
      .background(palette.panelSurface)
      .border(
        width = if (isListening) 1.5.dp else 1.dp,
        color = if (isListening) palette.tailwindNegative else palette.accentCyan.copy(alpha = 0.6f),
        shape = RoundedCornerShape(8.dp),
      )
      .padding(10.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = if (isListening) Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.Mic,
          contentDescription = pick("Голосовой ввод METAR", "Voice METAR Dictation", "Sesli METAR girizmek"),
          tint = if (isListening) palette.tailwindNegative else palette.accentCyan,
          modifier = Modifier.size(18.dp),
        )
        Column {
          Text(
            text = pick(
              "Голосовая диктовка обновления METAR",
              "Voice Weather Dictation (Rapid Table Entry)",
              "Ses bilen METAR täzeleme (Çalt tablo giriş)",
            ),
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = pick(
              "Напр.: «ветер 350 18 порывы 25 видимость 8000 давление 1016»",
              "E.g.: \"wind 350 18 gust 25 visibility 8000 BKN 020 QNH 1016\"",
              "Mysal: \"şemal 350 18 öwüsgin 25 görüş 8000 basyş 1016\"",
            ),
            color = palette.textSecondary,
            fontSize = 10.5.sp,
          )
        }
      }

      Button(
        onClick = {
          if (isListening) {
            stopListening()
          } else {
            val hasPerm = ContextCompat.checkSelfPermission(
              context,
              Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
              permissionDenied = false
              startSpeechRecognition()
            } else {
              permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
          }
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = if (isListening) palette.tailwindNegative else palette.accentCyan,
        ),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("voice_dictation_mic_button"),
      ) {
        Icon(
          imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
          contentDescription = if (isListening) pick("Остановить запись", "Stop dictation", "Duruz") else pick("Начать диктовку", "Start dictation", "Ses ýaz"),
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = if (isListening) {
            " ${pick("Стоп", "Stop", "Duruz")} ${if (rmsLevel > 0.35f) "●" else "○"}"
          } else {
            " ${pick("Диктовать", "Dictate", "Aýt")}"
          },
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = transcript,
        onValueChange = {
          transcript = it
          appliedFeedback = false
        },
        label = {
          Text(
            pick(
              "Продиктованная фраза или быстрые параметры",
              "Dictated phrase or spoken METAR parameters",
              "Aýdylan sözlem ýa-da METAR parametrleri",
            ),
            fontSize = 11.sp,
          )
        },
        singleLine = true,
        modifier = Modifier
          .weight(1f)
          .testTag("voice_dictation_transcript_input"),
      )

      OutlinedButton(
        enabled = parsed.hasAnyUpdate,
        onClick = {
          onApplyUpdatedMetar(parsed.updatedMetar, baseTaf)
          appliedFeedback = true
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("voice_dictation_apply_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = pick("Применить в таблицу", "Apply to table", "Tablisa geçir"),
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = if (appliedFeedback) {
            " ${pick("Применено", "Applied", "Ulandy")}"
          } else {
            " ${pick("В таблицу", "Apply", "Ulan")}"
          },
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    if (permissionDenied || recognizerStatus != null) {
      Text(
        text = recognizerStatus.orEmpty(),
        color = if (permissionDenied) palette.tailwindNegative else palette.metarAmber,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.testTag("voice_dictation_status_text"),
      )
    }

    if (parsed.hasAnyUpdate) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        parsed.changes.forEach { change ->
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(palette.headwindPositive.copy(alpha = 0.14f))
              .border(0.8.dp, palette.headwindPositive, RoundedCornerShape(4.dp))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Text(
              text = change.localizedSummary(lang),
              color = palette.headwindPositive,
              fontSize = 10.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
      Text(
        text = "→ ${parsed.updatedMetar}",
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.testTag("voice_dictation_preview_metar"),
      )
    }
  }
}
