package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.SolarCalculator
import com.example.model.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import kotlinx.coroutines.delay

@Composable
fun DaylightProgressBar(
  latitude: Double,
  longitude: Double,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  LaunchedEffect(Unit) {
    while (true) {
      delay(60_000L)
      nowMillis = System.currentTimeMillis()
    }
  }

  val daylight = remember(latitude, longitude, nowMillis) {
    SolarCalculator.computeDaylightProgress(latitude, longitude, nowMillis)
  }

  val accentColor = if (daylight.isDaytime) palette.metarAmber else palette.accentCyan
  val remainingText = daylight.remainingFormatted()
  val countdownLabel = if (daylight.isDaytime) {
    when (lang) {
      AppLanguage.RU -> "до заката $remainingText"
      AppLanguage.EN -> "$remainingText to sunset"
      AppLanguage.TK -> "gün ýaşyşyna $remainingText"
    }
  } else {
    when (lang) {
      AppLanguage.RU -> "до рассвета $remainingText"
      AppLanguage.EN -> "$remainingText to sunrise"
      AppLanguage.TK -> "gün doguşyna $remainingText"
    }
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (compactMode) 6.dp else 8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("daylight_progress_bar")
      .clip(RoundedCornerShape(4.dp))
      .background(palette.secondaryFieldBackground)
      .border(0.9.dp, palette.border, RoundedCornerShape(4.dp))
      .padding(horizontal = if (compactMode) 7.dp else 9.dp, vertical = if (compactMode) 3.dp else 5.dp),
  ) {
    Icon(
      imageVector = if (daylight.isDaytime) Icons.Filled.WbSunny else Icons.Filled.NightsStay,
      contentDescription = if (daylight.isDaytime) {
        when (lang) {
          AppLanguage.RU -> "Световой день"
          AppLanguage.EN -> "Daylight progress"
          AppLanguage.TK -> "Gündiz ýagtylygy"
        }
      } else {
        when (lang) {
          AppLanguage.RU -> "Ночное время"
          AppLanguage.EN -> "Night progress"
          AppLanguage.TK -> "Gije wagty"
        }
      },
      tint = accentColor,
      modifier = Modifier.size(if (compactMode) 13.dp else 15.dp),
    )

    Text(
      text = if (daylight.isDaytime) daylight.sunriseUtc else daylight.sunsetUtc,
      color = palette.textSecondary,
      fontSize = if (compactMode) 9.5.sp else 10.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )

    Canvas(
      modifier = Modifier
        .weight(1f)
        .height(if (compactMode) 10.dp else 12.dp),
    ) {
      val trackHeight = 4.dp.toPx()
      val centerY = size.height / 2f
      val radius = trackHeight / 2f

      drawRoundRect(
        color = palette.border,
        topLeft = Offset(0f, centerY - radius),
        size = Size(size.width, trackHeight),
        cornerRadius = CornerRadius(radius, radius),
      )

      val fillWidth = (size.width * daylight.progress).coerceIn(0f, size.width)
      if (fillWidth > 0f) {
        val brush = if (daylight.isDaytime) {
          Brush.horizontalGradient(
            listOf(Color(0xFFF59E0B), accentColor),
          )
        } else {
          Brush.horizontalGradient(
            listOf(Color(0xFF1D4ED8), accentColor),
          )
        }
        drawRoundRect(
          brush = brush,
          topLeft = Offset(0f, centerY - radius),
          size = Size(fillWidth, trackHeight),
          cornerRadius = CornerRadius(radius, radius),
        )
      }

      val markerX = fillWidth.coerceIn(5.dp.toPx(), (size.width - 5.dp.toPx()).coerceAtLeast(5.dp.toPx()))
      drawCircle(
        color = accentColor.copy(alpha = 0.28f),
        radius = if (compactMode) 5.5.dp.toPx() else 6.5.dp.toPx(),
        center = Offset(markerX, centerY),
      )
      drawCircle(
        color = accentColor,
        radius = if (compactMode) 3.dp.toPx() else 3.5.dp.toPx(),
        center = Offset(markerX, centerY),
      )
    }

    Text(
      text = if (daylight.isDaytime) daylight.sunsetUtc else daylight.sunriseUtc,
      color = palette.textSecondary,
      fontSize = if (compactMode) 9.5.sp else 10.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )

    Text(
      text = countdownLabel,
      color = accentColor,
      fontSize = if (compactMode) 9.5.sp else 10.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
