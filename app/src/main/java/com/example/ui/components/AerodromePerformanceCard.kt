package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AviationPerformanceCalculator
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.RunwayCalculation
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale
import kotlin.math.max

/**
 * Flight Performance & Density Altitude card using AviationPerformanceCalculator:
 * Density Altitude (DA), Pressure Altitude (PA), ISA Deviation (ΔISA), Relative Humidity,
 * Dew Point Spread, and Aircraft Crosswind Safety Margin %.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AerodromePerformanceCard(
  station: AirportStation,
  weather: DecodedWeather,
  primaryRunwayCalc: RunwayCalculation,
  cloudAltitudeUnit: CloudAltitudeUnit,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  val perf = remember(station, weather) {
    AviationPerformanceCalculator.calculate(station = station, weather = weather)
  }
  val activeComps = remember(primaryRunwayCalc.headingDeg, weather.wind) {
    calculateRunwayWindComponents(primaryRunwayCalc.headingDeg, weather.wind)
  }
  val peakCrosswindKt = max(activeComps.crosswindKt, activeComps.gustCrosswindKt ?: activeComps.crosswindKt)
  val xwLimitKt = if (alertConfig.crosswindWarningEnabled && alertConfig.maxCrosswindKt > 0) {
    alertConfig.maxCrosswindKt
  } else {
    25
  }
  val xwUsedRatio = (peakCrosswindKt / xwLimitKt.toDouble()).toFloat().coerceIn(0f, 1.5f)
  val marginPct = (((xwLimitKt - peakCrosswindKt) / xwLimitKt.toDouble()) * 100.0).toInt().coerceIn(-100, 100)

  val hasAnyAdvisory = perf.highDensityAltitudeWarning || perf.fogRiskWarning || perf.icingRiskWarning
  val accentColor = when {
    marginPct < 0 || perf.icingRiskWarning -> palette.tailwindNegative
    hasAnyAdvisory || marginPct < 25 -> palette.metarAmber
    else -> palette.headwindPositive
  }

  fun formatAlt(feet: Int?): String {
    if (feet == null) return "--"
    return if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
      "${UnitConverter.feetToMeters(feet)} ${pick("м", "m", "m")} ($feet ft)"
    } else {
      "$feet ft (${UnitConverter.feetToMeters(feet)} ${pick("м", "m", "m")})"
    }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("aerodrome_performance_card")
      .clip(RoundedCornerShape(12.dp))
      .background(palette.panelSurface)
      .border(1.dp, palette.borderStrong, RoundedCornerShape(12.dp))
      .padding(12.dp),
  ) {
    val lowCloudBase = (perf.calculatedCloudBaseMeters ?: Int.MAX_VALUE) <= 450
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
          imageVector = Icons.Filled.Speed,
          contentDescription = pick("Облачная база (LCL) и высота плотности (DA)", "Cloud base (LCL) & density altitude", "Bulut esasy (LCL) we dykyzlyk beýikligi"),
          tint = accentColor,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = pick(
              "Облачная база (LCL) и Высота плотности (DA)",
              "Cloud Base (LCL) & Density Altitude (DA)",
              "Bulut esasy (LCL) we Dykyzlyk beýikligi (DA)",
            ),
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "${station.icao} · ${pick("Превыш.", "Elev", "Beýik.")} ${UnitConverter.formatElevation(station.elevationMeters, cloudAltitudeUnit)} · ${perf.advisorySummary(lang)}",
            color = if (hasAnyAdvisory) palette.metarAmber else palette.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      if (hasAnyAdvisory || lowCloudBase) {
        Icon(
          imageVector = Icons.Filled.Warning,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    val cloudBaseValue = if (perf.calculatedCloudBaseMeters != null && perf.calculatedCloudBaseFeet != null) {
      if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
        "${perf.calculatedCloudBaseMeters} ${pick("м", "m", "m")} (${perf.calculatedCloudBaseFeet} ft)"
      } else {
        "${perf.calculatedCloudBaseFeet} ft (${perf.calculatedCloudBaseMeters} ${pick("м", "m", "m")})"
      }
    } else {
      "--"
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      PerfMetricTile(
        title = pick("Выс. плотности (DA)", "Density Alt (DA)", "Dykyzlyk (DA)"),
        value = formatAlt(perf.densityAltitudeFeet),
        accent = if (perf.highDensityAltitudeWarning) palette.metarAmber else palette.accentCyan,
        modifier = Modifier.weight(1f, fill = true),
      )
      PerfMetricTile(
        title = pick("База облаков (LCL)", "Cloud Base (LCL)", "Bulut esasy (LCL)"),
        value = cloudBaseValue,
        accent = if (lowCloudBase) palette.metarAmber else palette.headwindPositive,
        modifier = Modifier
          .weight(1f, fill = true)
          .testTag("perf_cloud_base_tile"),
      )
      PerfMetricTile(
        title = pick("Барометр. выс. (PA)", "Pressure Alt (PA)", "Basyş beýik. (PA)"),
        value = formatAlt(perf.pressureAltitudeFeet),
        accent = palette.textPrimary,
        modifier = Modifier.weight(1f, fill = true),
      )
      PerfMetricTile(
        title = pick("Откл. МСА (ΔISA)", "ISA Deviation", "ISA tapawudy"),
        value = perf.isaDeviationC?.let { String.format(Locale.US, "%+d °C", it) } ?: "--",
        accent = if ((perf.isaDeviationC ?: 0) >= 15) palette.metarAmber else palette.headwindPositive,
        modifier = Modifier.weight(0.8f, fill = true),
      )
      PerfMetricTile(
        title = pick("Влажн. / Разн. T-DP", "RH % / T-DP Spread", "Çyglylyk / T-DP"),
        value = "${perf.relativeHumidityPercent?.let { "$it%" } ?: "--"} · Δ${perf.dewPointSpreadC?.let { "$it°" } ?: "--"}",
        accent = if (perf.fogRiskWarning) palette.metarAmber else palette.textPrimary,
        modifier = Modifier.weight(0.9f, fill = true),
      )
    }

    // Crosswind Limit Margin Bar
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(palette.fieldBackground)
        .border(0.8.dp, palette.border, RoundedCornerShape(8.dp))
        .padding(8.dp),
    ) {
      val dispPeak = UnitConverter.convertWindFromKnots(peakCrosswindKt, windUnit)
      val dispLim = UnitConverter.convertWindFromKnots(xwLimitKt.toDouble(), windUnit)
      val unitLbl = windUnit.localizedLabel(lang)
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${pick("Запас по боковому ветру", "Crosswind Safety Margin", "Gapdal şemal ätiýaçlygy")} (${alertConfig.resolvedAircraftName(lang)})",
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = String.format(
            Locale.US,
            "%.1f / %.0f %s (%d%%)",
            dispPeak,
            dispLim,
            unitLbl,
            marginPct,
          ),
          color = accentColor,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(palette.secondaryFieldBackground),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth(xwUsedRatio.coerceIn(0.04f, 1f))
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(accentColor),
        )
      }
    }
  }
}

@Composable
private fun PerfMetricTile(
  title: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Column(
    verticalArrangement = Arrangement.spacedBy(2.dp),
    modifier = modifier
      .semantics(mergeDescendants = true) {}
      .clip(RoundedCornerShape(8.dp))
      .background(palette.fieldBackground)
      .border(0.8.dp, palette.border, RoundedCornerShape(8.dp))
      .padding(horizontal = 9.dp, vertical = 7.dp),
  ) {
    Text(
      text = title,
      color = palette.textSecondary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
    )
    Text(
      text = value,
      color = accent,
      fontSize = 12.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
    )
  }
}
