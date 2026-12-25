package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.FlightCategory
import com.example.domain.TafHourlyBlock
import com.example.domain.TafParser
import com.example.domain.TafTimelineHelper
import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.PressureUnit
import com.example.model.TafChangeType
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun TafTimelineBar(
  blocks: List<TafHourlyBlock>,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val scrollState = rememberScrollState()

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(palette.panelSurface)
      .border(1.dp, palette.border, RoundedCornerShape(8.dp))
      .padding(8.dp),
  ) {
    Text(
      text = tr(
        "TAF · Шкала периодов прогноза (VFR / MVFR / IFR)",
        "TAF · Forecast Timeline (VFR / MVFR / IFR)",
        "TAF · Çaklama şkalasy (VFR / MVFR / IFR)",
      ),
      color = palette.metarAmber,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      fontFamily = FontFamily.Monospace,
    )
    Spacer(modifier = Modifier.height(6.dp))

    if (blocks.isEmpty()) {
      Text(
        text = tr(
          "Нет активных периодов TAF для шкалы",
          "No active TAF periods for timeline",
          "Şkala üçin işjeň TAF döwri ýok",
        ),
        color = palette.textSecondary,
        fontSize = 11.sp,
      )
    } else {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(scrollState),
      ) {
        blocks.forEach { block ->
          val catColor = flightCategoryColor(block.category)
          val borderColor = if (block.isHazardous) palette.tailwindNegative else catColor
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .width(86.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(palette.fieldBackground)
              .border(if (block.isHazardous) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(6.dp))
              .padding(5.dp),
          ) {
            Text(
              text = block.rawToken,
              color = if (block.changeType == TafChangeType.TEMPO || block.changeType == TafChangeType.PROB) {
                palette.metarAmber
              } else {
                palette.accentCyan
              },
              fontSize = 9.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
            )
            Text(
              text = block.hourLabel,
              color = palette.textPrimary,
              fontSize = 10.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(catColor),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = block.category.code,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = block.description,
              color = palette.textSecondary,
              fontSize = 9.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
fun CompactTafTimelineStrip(
  rawTaf: String,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  cloudAltitudeUnit: CloudAltitudeUnit,
  visibilityUnit: VisibilityUnit,
  alertConfig: WeatherAlertConfig,
  onClick: () -> Unit,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang: AppLanguage = LocalAppLanguage.current
  val segments = remember(rawTaf, windUnit, pressureUnit, cloudAltitudeUnit, visibilityUnit, alertConfig, lang) {
    if (rawTaf.isBlank()) {
      emptyList()
    } else {
      val parsed = TafParser.parse(
        rawTafInput = rawTaf,
        windUnit = windUnit,
        alertConfig = alertConfig,
        pressureUnit = pressureUnit,
        cloudAltitudeUnit = cloudAltitudeUnit,
        visibilityUnit = visibilityUnit,
        language = lang,
      )
      TafTimelineHelper.buildTimelineSegments(parsed, lang)
    }
  }
  if (segments.isEmpty()) return

  val scrollState = rememberScrollState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = if (compactMode) 30.dp else 36.dp)
      .testTag("compact_taf_timeline_strip")
      .clip(RoundedCornerShape(5.dp))
      .background(palette.fieldBackground)
      .border(1.dp, palette.border, RoundedCornerShape(5.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = if (compactMode) 3.dp else 5.dp),
  ) {
    Text(
      text = "TAF",
      color = palette.accentCyan,
      fontSize = 10.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .weight(1f)
        .horizontalScroll(scrollState),
    ) {
      segments.forEach { seg ->
        val segColor = when (seg.category) {
          FlightCategory.VFR -> palette.headwindPositive
          FlightCategory.MVFR -> palette.metarAmber
          FlightCategory.IFR -> palette.tailwindNegative
          FlightCategory.UNKNOWN -> palette.textMuted
        }
        val tagBg = segColor.copy(alpha = if (seg.isHazardous) 0.24f else 0.16f)
        val borderCol = if (seg.isHazardous) palette.tailwindNegative else segColor.copy(alpha = 0.78f)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(tagBg)
            .border(1.dp, borderCol, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = if (compactMode) 1.5.dp else 2.5.dp),
        ) {
          Box(
            modifier = Modifier
              .width(5.dp)
              .height(if (compactMode) 10.dp else 12.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(segColor),
          )
          Text(
            text = "${seg.label} ${seg.timeRange}",
            color = palette.textPrimary,
            fontSize = if (compactMode) 9.sp else 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
          Text(
            text = seg.category.code,
            color = segColor,
            fontSize = if (compactMode) 8.5.sp else 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
    Text(
      text = tr("Декодер ›", "Open ›", "Aç ›"),
      color = palette.textSecondary,
      fontSize = 9.5.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )
  }
}
