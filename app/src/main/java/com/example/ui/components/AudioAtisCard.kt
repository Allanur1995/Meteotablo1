package com.example.ui.components

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AtisScriptGenerator
import com.example.domain.BrakingSimulationPreset
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.RunwayCalculation
import com.example.model.WindSpeedUnit
import com.example.notifications.AlertSpeechFormatter
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale

@Composable
fun AudioAtisCard(
  station: AirportStation,
  weather: DecodedWeather,
  activeRunway: RunwayCalculation,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  brakingPreset: BrakingSimulationPreset = BrakingSimulationPreset.LIVE_METAR,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val context = LocalContext.current

  var infoLetter by remember { mutableStateOf('A') }
  var showIcaoScript by remember { mutableStateOf(false) }
  var speechRate by remember { mutableFloatStateOf(1.0f) }
  var isSpeaking by remember { mutableStateOf(false) }
  var ttsReady by remember { mutableStateOf(false) }
  var ttsError by remember { mutableStateOf<String?>(null) }

  val brakingReport = remember(weather, activeRunway.designator, brakingPreset, lang) {
    RunwayBrakingAnalyzer.analyze(
      weather = weather,
      primaryRunwayDesignator = activeRunway.designator,
      preset = brakingPreset,
      language = lang,
    )
  }

  val broadcast = remember(
    station, weather, infoLetter, activeRunway, windUnit, pressureUnit, brakingReport, lang,
  ) {
    AtisScriptGenerator.generate(
      station = station,
      weather = weather,
      infoLetter = infoLetter,
      activeRunway = activeRunway,
      windUnit = windUnit,
      pressureUnit = pressureUnit,
      brakingReport = brakingReport,
      language = lang,
    )
  }

  val ttsEngine = remember {
    var instance: TextToSpeech? = null
    instance = TextToSpeech(context.applicationContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        val res = instance?.setLanguage(Locale.US)
        ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ttsReady) {
          instance?.language = Locale.getDefault()
          ttsReady = true
        }
        instance?.setSpeechRate(0.95f)
        instance?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {
            isSpeaking = true
          }

          override fun onDone(utteranceId: String?) {
            isSpeaking = false
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            isSpeaking = false
          }
        })
      } else {
        ttsReady = false
      }
    }
    instance
  }

  LaunchedEffect(lang, showIcaoScript, ttsReady) {
    if (!ttsReady) return@LaunchedEffect
    runCatching {
      val preferred = if (showIcaoScript) Locale.US else AlertSpeechFormatter.preferredLocaleFor(lang)
      var res = ttsEngine.setLanguage(preferred)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        res = ttsEngine.setLanguage(Locale.US)
      }
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        ttsEngine.language = Locale.getDefault()
      }
    }
  }

  LaunchedEffect(speechRate, ttsReady) {
    if (!ttsReady) return@LaunchedEffect
    runCatching { ttsEngine.setSpeechRate(speechRate) }
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching {
        ttsEngine.stop()
        ttsEngine.shutdown()
      }
    }
  }

  val pulseAlpha by rememberInfiniteTransition(label = "atisPulse").animateFloat(
    initialValue = 0.45f,
    targetValue = 1.0f,
    animationSpec = infiniteRepeatable(animation = tween(650), repeatMode = RepeatMode.Reverse),
    label = "atisPulseAlpha",
  )

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = BorderStroke(
      width = if (isSpeaking) 1.5.dp else 1.dp,
      color = if (isSpeaking) palette.headwindPositive else palette.border,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("audio_atis_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      // Header + Play/Stop button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (isSpeaking) palette.headwindPositive.copy(alpha = 0.18f)
                else palette.metarAmber.copy(alpha = 0.14f),
              ),
          ) {
            Icon(
              imageVector = if (isSpeaking) Icons.Filled.GraphicEq else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = null,
              tint = if (isSpeaking) palette.headwindPositive else palette.metarAmber,
              modifier = Modifier
                .size(19.dp)
                .alpha(if (isSpeaking) pulseAlpha else 1f),
            )
          }
          Column {
            Text(
              text = LocalizationManager.pick(
                lang,
                "Голосовой АТИС (Audio ATIS)",
                "Audio ATIS Broadcast",
                "Sesli ATIS ýaýlymy",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${station.icao} · ${LocalizationManager.pick(lang, "Информация", "Information", "Maglumat")} ${broadcast.infoLetter} (${broadcast.phoneticWord})",
              color = palette.metarAmber,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              fontFamily = FontFamily.Monospace,
            )
          }
        }

        Button(
          onClick = {
            if (isSpeaking) {
              runCatching { ttsEngine.stop() }
              isSpeaking = false
            } else {
              if (ttsReady) {
                ttsError = null
                val preferred = if (showIcaoScript) Locale.US else AlertSpeechFormatter.preferredLocaleFor(lang)
                runCatching {
                  var res = ttsEngine.setLanguage(preferred)
                  if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    res = ttsEngine.setLanguage(Locale.US)
                  }
                  if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsEngine.language = Locale.getDefault()
                  }
                  ttsEngine.setSpeechRate(speechRate)
                }
                val speechText = if (showIcaoScript) broadcast.icaoSpeechText else broadcast.localizedDisplayText
                val rc = ttsEngine.speak(
                  speechText,
                  TextToSpeech.QUEUE_FLUSH,
                  null,
                  "atis_${station.icao}_${broadcast.infoLetter}",
                )
                if (rc == TextToSpeech.ERROR) {
                  ttsError = LocalizationManager.pick(
                    lang,
                    "Синтезатор речи недоступен на устройстве",
                    "Device Text-to-Speech unavailable",
                    "Enjamda sesli okama elýeterli däl",
                  )
                }
              } else {
                ttsError = LocalizationManager.pick(
                  lang,
                  "Инициализация TTS не завершена или голосовой пакет отсутствует",
                  "TTS engine initializing or speech voice pack missing",
                  "Ses paketi tapylmady ýa-da taýýar däl",
                )
              }
            }
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (isSpeaking) palette.tailwindNegative else palette.headwindPositive,
            contentColor = androidx.compose.ui.graphics.Color.White,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("audio_atis_play_button"),
        ) {
          Icon(
            imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isSpeaking) {
              LocalizationManager.pick(lang, "Стоп", "Stop", "Duruz")
            } else {
              LocalizationManager.pick(lang, "Озвучить", "Broadcast", "Oka")
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // NATO Phonetic Info Letter Controls + Language/Script Switch
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
        ) {
          IconButton(
            onClick = {
              infoLetter = if (infoLetter == 'A') 'Z' else (infoLetter.code - 1).toChar()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(48.dp)
              .testTag("atis_prev_letter_button"),
          ) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Prev", tint = palette.textPrimary)
          }

          listOf('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H').forEach { ch ->
            val sel = infoLetter == ch
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(32.dp)
                .clip(CircleShape)
                .background(if (sel) palette.metarAmber else palette.secondaryFieldBackground)
                .border(1.dp, if (sel) palette.metarAmber else palette.border, CircleShape)
                .clickable { infoLetter = ch },
            ) {
              Text(
                text = ch.toString(),
                color = if (sel) androidx.compose.ui.graphics.Color.White else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
              )
            }
          }

          IconButton(
            onClick = {
              infoLetter = if (infoLetter == 'Z') 'A' else (infoLetter.code + 1).toChar()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(48.dp)
              .testTag("atis_next_letter_button"),
          ) {
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next", tint = palette.textPrimary)
          }
        }

        FilterChip(
          selected = showIcaoScript,
          onClick = { showIcaoScript = !showIcaoScript },
          label = {
            Text(
              text = if (showIcaoScript) "ICAO EN" else lang.code.uppercase(),
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("atis_script_toggle"),
        )
      }

      // Speech speed control row (0.75x / 1.0x / 1.25x)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        Text(
          text = LocalizationManager.pick(lang, "Скорость речи:", "Speech speed:", "Ses tizligi:"),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
        )
        listOf(0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x").forEach { (rate, label) ->
          val active = speechRate == rate
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("atis_speed_$rate")
              .clip(RoundedCornerShape(8.dp))
              .background(if (active) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(1.dp, if (active) palette.metarAmber else palette.border, RoundedCornerShape(8.dp))
              .clickable { speechRate = rate }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = label,
              color = if (active) palette.metarAmber else palette.textPrimary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
            )
          }
        }
      }

      // ATIS Transcript Box
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(palette.fieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(10.dp))
          .padding(12.dp),
      ) {
        Text(
          text = if (showIcaoScript) broadcast.icaoSpeechText else broadcast.localizedDisplayText,
          color = palette.textPrimary,
          fontSize = 12.sp,
          fontFamily = FontFamily.Monospace,
          lineHeight = 18.sp,
          modifier = Modifier.testTag("audio_atis_transcript"),
        )
      }

      if (ttsError != null) {
        Text(
          text = ttsError.orEmpty(),
          color = palette.metarAmber,
          fontSize = 11.sp,
        )
      }
    }
  }
}
