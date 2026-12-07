package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.BrakingQuality
import com.example.domain.BrakingSimulationPreset
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.RunwayCalculation
import com.example.model.WeatherAlertConfig
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale

@Composable
fun RunwayBrakingActionCard(
  station: AirportStation,
  weather: DecodedWeather,
  activeRunway: RunwayCalculation,
  selectedPreset: BrakingSimulationPreset,
  onSelectPreset: (BrakingSimulationPreset) -> Unit,
  modifier: Modifier = Modifier,
  alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current

  val dispatchAlert = remember(weather, activeRunway.designator, alertConfig, selectedPreset, lang) {
    RunwayBrakingAnalyzer.evaluateDispatcherAlert(
      weather = weather,
      primaryRunwayDesignator = activeRunway.designator,
      alertConfig = alertConfig,
      language = lang,
      preset = selectedPreset,
    )
  }
  val report = dispatchAlert.brakingReport
  val primary = report.primaryState

  val qualityColor = when (primary.quality) {
    BrakingQuality.GOOD, BrakingQuality.NOT_REPORTED -> palette.headwindPositive
    BrakingQuality.MEDIUM_TO_GOOD -> Color(0xFF0284C7)
    BrakingQuality.MEDIUM -> palette.metarAmber
    BrakingQuality.MEDIUM_TO_POOR, BrakingQuality.POOR, BrakingQuality.UNRELIABLE -> palette.tailwindNegative
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = BorderStroke(
      width = if (primary.quality == BrakingQuality.POOR || primary.quality == BrakingQuality.UNRELIABLE) 1.5.dp else 1.dp,
      color = if (primary.quality == BrakingQuality.POOR || primary.quality == BrakingQuality.UNRELIABLE) qualityColor else palette.border,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("runway_braking_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      // Header + RWYCC Pill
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
              .background(qualityColor.copy(alpha = 0.14f)),
          ) {
            Icon(
              imageVector = if (primary.quality == BrakingQuality.POOR || primary.quality == BrakingQuality.UNRELIABLE) Icons.Filled.Warning else Icons.Filled.FlightLand,
              contentDescription = null,
              tint = qualityColor,
              modifier = Modifier.size(19.dp),
            )
          }
          Column {
            Text(
              text = LocalizationManager.pick(
                lang,
                "Состояние ВПП и сцепление",
                "Runway Surface & Braking Action",
                "UGZ örtügi we tormozlanma",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${station.icao} · ${primary.rawToken}",
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .testTag("rwycc_badge")
            .semantics(mergeDescendants = true) {}
            .clip(RoundedCornerShape(10.dp))
            .background(qualityColor.copy(alpha = 0.16f))
            .border(1.dp, qualityColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = "RWYCC ${primary.rwycc ?: "--"}",
            color = qualityColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
        }
      }

      // Preset Chips (Live METAR vs Contamination Presets)
      if (dispatchAlert.isAlert) {
        val alertCol = if (dispatchAlert.isCritical) palette.tailwindNegative else palette.metarAmber
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("snowtam_rvr_alert_badge")
            .clip(RoundedCornerShape(8.dp))
            .background(alertCol.copy(alpha = 0.14f))
            .border(1.2.dp, alertCol, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = dispatchAlert.severityLabel,
            tint = alertCol,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = dispatchAlert.severityLabel,
              color = alertCol,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.ExtraBold,
            )
            if (dispatchAlert.reasons.isNotEmpty()) {
              Text(
                text = dispatchAlert.reasons.joinToString(" · "),
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        BrakingSimulationPreset.entries.forEach { preset ->
          FilterChip(
            selected = selectedPreset == preset,
            onClick = { onSelectPreset(preset) },
            label = { Text(preset.localizedLabel(lang), fontSize = 11.sp) },
            modifier = Modifier.height(30.dp),
          )
        }
      }

      // Visual Friction Gauge Bar (0.10 .. 0.70)
      val mu = primary.frictionCoeff ?: 0.50
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "${LocalizationManager.pick(lang, "Коэфф. сцепления (μ)", "Friction Coeff (μ)", "Sürtülme (μ)")}: ${primary.frictionCoeff?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}",
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = primary.quality.localizedLabel(lang).uppercase(Locale.US),
            color = qualityColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
          )
        }

        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .testTag("braking_friction_gauge"),
        ) {
          val pad = 2.dp.toPx()
          val w = size.width - pad * 2f
          val h = size.height - pad * 2f
          drawRoundRect(
            brush = Brush.horizontalGradient(
              colors = listOf(
                palette.tailwindNegative.copy(alpha = 0.25f),
                palette.metarAmber.copy(alpha = 0.25f),
                palette.headwindPositive.copy(alpha = 0.25f),
              ),
            ),
            topLeft = Offset(pad, pad),
            size = Size(w, h),
            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
          )
          val norm = ((mu - 0.10) / 0.58).toFloat().coerceIn(0.05f, 1.0f)
          drawRoundRect(
            color = qualityColor,
            topLeft = Offset(pad, pad),
            size = Size(w * norm, h),
            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
          )
        }
      }

      // Surface Details Grid (Deposit, Extent, Depth, Stopping Distance Multiplier)
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        BrakingDetailTile(
          label = LocalizationManager.pick(lang, "Покрытие", "Deposit", "Örtük"),
          value = primary.localizedDeposit(lang),
          palette = palette,
          modifier = Modifier.weight(1.4f),
        )
        BrakingDetailTile(
          label = LocalizationManager.pick(lang, "Охват / Слой", "Extent / Depth", "Meýdan / Galyň."),
          value = "${primary.extentLabel} · ${primary.depthLabel}",
          palette = palette,
          modifier = Modifier.weight(1f),
        )
        BrakingDetailTile(
          label = LocalizationManager.pick(lang, "Дист. торм.", "Stop Dist.", "Durma aralygy"),
          value = primary.quality.stoppingFactor,
          palette = palette,
          valueColor = qualityColor,
          modifier = Modifier.weight(0.75f),
        )
      }

      // Operational Advisory Note
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(qualityColor.copy(alpha = 0.10f))
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        Text(
          text = report.advisoryNote,
          color = palette.textPrimary,
          fontSize = 11.5.sp,
          lineHeight = 16.sp,
        )
      }
    }
  }
}

@Composable
private fun BrakingDetailTile(
  label: String,
  value: String,
  palette: com.example.ui.theme.MeteoPalette,
  valueColor: Color = palette.textPrimary,
  modifier: Modifier = Modifier,
) {
  Column(
    verticalArrangement = Arrangement.spacedBy(2.dp),
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(palette.fieldBackground)
      .border(1.dp, palette.border, RoundedCornerShape(8.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Text(text = label, color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
    Text(
      text = value,
      color = valueColor,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 2,
    )
  }
}
