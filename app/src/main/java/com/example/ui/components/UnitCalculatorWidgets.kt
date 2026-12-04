package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.roundToInt

enum class UnitCalcCategory {
  PRESSURE,
  SPEED,
}

@Composable
fun CalculatorCategoryTabs(
  selected: UnitCalcCategory,
  onSelect: (UnitCalcCategory) -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    val items = listOf(
      Triple(
        UnitCalcCategory.PRESSURE,
        tr("Давление (hPa / inHg)", "Pressure (hPa / inHg)", "Basyş (gPa / inHg)"),
        Icons.Filled.Compress,
      ),
      Triple(
        UnitCalcCategory.SPEED,
        tr("Скорость (kt / м/с)", "Speed (kt / m/s)", "Tizlik (kt / m/s)"),
        Icons.Filled.Air,
      ),
    )
    items.forEach { (cat, label, icon) ->
      val isSel = cat == selected
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("${tagPrefix}_calc_mode_${cat.name}")
          .clip(RoundedCornerShape(6.dp))
          .background(if (isSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(
            width = if (isSel) 1.5.dp else 1.dp,
            color = if (isSel) palette.accentCyan else palette.border,
            shape = RoundedCornerShape(6.dp),
          )
          .clickable { onSelect(cat) }
          .padding(horizontal = 8.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (isSel) palette.accentCyan else palette.textSecondary,
          modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = label,
          color = if (isSel) palette.textPrimary else palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
fun CalculatorKeypad(
  onKeyPress: (String) -> Unit,
  tagPrefix: String,
  allowNegative: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val rows = listOf(
    listOf("7", "8", "9", "⌫"),
    listOf("4", "5", "6", "C"),
    listOf("1", "2", "3", if (allowNegative) "-" else "."),
    if (allowNegative) listOf("0", ".", "00") else listOf("0", "00", "."),
  )

  Column(
    verticalArrangement = Arrangement.spacedBy(5.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_calculator_keypad")
      .background(palette.secondaryFieldBackground, RoundedCornerShape(6.dp))
      .border(0.8.dp, palette.border, RoundedCornerShape(6.dp))
      .padding(6.dp),
  ) {
    rows.forEach { rowKeys ->
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        rowKeys.distinct().forEach { key ->
          val isAction = key == "C" || key == "⌫"
          val keyTag = when (key) {
            "⌫" -> "backspace"
            "C" -> "clear"
            "." -> "dot"
            "-" -> "minus"
            else -> key
          }
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .weight(if (key == "0" && rowKeys.distinct().size == 3) 1.4f else 1f)
              .heightIn(min = 48.dp)
              .testTag("${tagPrefix}_keypad_$keyTag")
              .clip(RoundedCornerShape(6.dp))
              .background(if (isAction) palette.buttonActiveBackground else palette.fieldBackground)
              .border(
                width = 1.dp,
                color = if (key == "C") palette.tailwindNegative.copy(alpha = 0.7f) else palette.borderStrong,
                shape = RoundedCornerShape(6.dp),
              )
              .clickable { onKeyPress(key) },
          ) {
            Text(
              text = key,
              color = when (key) {
                "C" -> palette.tailwindNegative
                "⌫" -> palette.metarAmber
                else -> palette.textPrimary
              },
              fontSize = 16.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
      }
    }
  }
}

@Composable
fun SpeedUnitCalculatorBody(
  station: AirportStation,
  weather: DecodedWeather,
  boardWindUnit: WindSpeedUnit,
  onSelectBoardWindUnit: ((WindSpeedUnit) -> Unit)? = null,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var activeUnit by remember(boardWindUnit) { mutableStateOf(boardWindUnit) }
  var autoSyncMetar by remember { mutableStateOf(true) }
  var speedInput by remember(station.icao) {
    val initKt = weather.wind.speedKt.toDouble()
    mutableStateOf(
      String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(initKt, boardWindUnit))
        .removeSuffix(".0"),
    )
  }

  val tafWindKt = remember(weather.rawTaf) {
    UnitConverter.extractFirstWindSpeedKt(weather.rawTaf)
  }

  LaunchedEffect(station.icao, weather.rawMetar, weather.wind.speedKt, autoSyncMetar) {
    if (autoSyncMetar) {
      val metarKt = UnitConverter.extractFirstWindSpeedKt(weather.rawMetar) ?: weather.wind.speedKt.toDouble()
      val conv = UnitConverter.convertWindFromKnots(metarKt, activeUnit)
      speedInput = String.format(Locale.US, "%.1f", conv).removeSuffix(".0")
    }
  }

  val switchUnit: (WindSpeedUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeUnit) {
      val parsed = speedInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val converted = UnitConverter.convertWind(parsed, activeUnit, targetUnit)
        speedInput = String.format(Locale.US, "%.1f", converted).removeSuffix(".0")
      }
      activeUnit = targetUnit
    }
  }

  val parsedVal = speedInput.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 500.0)
  val ktVal = parsedVal?.let { UnitConverter.convertWind(it, activeUnit, WindSpeedUnit.KT) }
  val mpsVal = parsedVal?.let { UnitConverter.convertWind(it, activeUnit, WindSpeedUnit.MPS) }
  val kphVal = parsedVal?.let { UnitConverter.convertWind(it, activeUnit, WindSpeedUnit.KPH) }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_speed_calculator_panel"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      WindSpeedUnit.entries.forEach { unit ->
        val selected = unit == activeUnit
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}_speed_unit_${unit.name}")
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else palette.border,
              shape = RoundedCornerShape(4.dp),
            )
            .clickable { switchUnit(unit) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
          Text(
            text = unit.localizedLabel(lang),
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
          )
        }
      }
    }

    OutlinedTextField(
      value = speedInput,
      onValueChange = { raw ->
        autoSyncMetar = false
        if (raw.length <= 8) speedInput = raw
      },
      label = {
        Text(
          text = tr(
            "Скорость ветра (${activeUnit.localizedLabel(lang)})",
            "Wind Speed (${activeUnit.localizedLabel(lang)})",
            "Şemal tizligi (${activeUnit.localizedLabel(lang)})",
          ),
          fontSize = 11.sp,
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_speed_input"),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedButton(
        onClick = {
          autoSyncMetar = true
          val metarKt = UnitConverter.extractFirstWindSpeedKt(weather.rawMetar) ?: weather.wind.speedKt.toDouble()
          val v = UnitConverter.convertWindFromKnots(metarKt, activeUnit)
          speedInput = String.format(Locale.US, "%.1f", v).removeSuffix(".0")
        },
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 44.dp)
          .testTag("${tagPrefix}_speed_sync_metar"),
      ) {
        Text(
          text = "METAR ${weather.wind.speedKt}kt",
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          maxLines = 1,
        )
      }

      OutlinedButton(
        enabled = tafWindKt != null,
        onClick = {
          autoSyncMetar = false
          tafWindKt?.let { kt ->
            val v = UnitConverter.convertWindFromKnots(kt, activeUnit)
            speedInput = String.format(Locale.US, "%.1f", v).removeSuffix(".0")
          }
        },
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 44.dp)
          .testTag("${tagPrefix}_speed_sync_taf"),
      ) {
        Text(
          text = tafWindKt?.let { "TAF ${it.roundToInt()}kt" } ?: "TAF --",
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          maxLines = 1,
        )
      }
    }

    // Calculator Keypad
    CalculatorKeypad(
      onKeyPress = { key ->
        autoSyncMetar = false
        speedInput = if (key == "00") {
          if (speedInput.isEmpty() || speedInput == "0") "0"
          else (speedInput + "00").take(8)
        } else {
          UnitConverter.applyCalculatorKey(speedInput, key, allowNegative = false)
        }
      },
      tagPrefix = "${tagPrefix}_speed",
      allowNegative = false,
    )

    // 3-unit Speed Output Row
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      SpeedResultCell(
        unitLabel = WindSpeedUnit.KT.localizedLabel(lang),
        valueText = ktVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
        highlighted = activeUnit == WindSpeedUnit.KT,
        tag = "${tagPrefix}_speed_result_KT",
        modifier = Modifier.weight(1f),
      )
      SpeedResultCell(
        unitLabel = WindSpeedUnit.MPS.localizedLabel(lang),
        valueText = mpsVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
        highlighted = activeUnit == WindSpeedUnit.MPS,
        tag = "${tagPrefix}_speed_result_MPS",
        modifier = Modifier.weight(1f),
      )
      SpeedResultCell(
        unitLabel = WindSpeedUnit.KPH.localizedLabel(lang),
        valueText = kphVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
        highlighted = activeUnit == WindSpeedUnit.KPH,
        tag = "${tagPrefix}_speed_result_KPH",
        modifier = Modifier.weight(1f),
      )
    }

    if (onSelectBoardWindUnit != null) {
      val synced = activeUnit == boardWindUnit
      Button(
        enabled = !synced,
        onClick = { onSelectBoardWindUnit(activeUnit) },
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("${tagPrefix}_speed_apply_unit_button"),
      ) {
        Icon(imageVector = Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (synced) {
            tr(
              "Табло отображает ${activeUnit.localizedLabel(lang)}",
              "Board displays ${activeUnit.localizedLabel(lang)}",
              "Tabloda ${activeUnit.localizedLabel(lang)} görkezilýär",
            )
          } else {
            tr(
              "Применить ${activeUnit.localizedLabel(lang)} ко всему табло",
              "Apply ${activeUnit.localizedLabel(lang)} to board",
              "Tablo üçin ${activeUnit.localizedLabel(lang)} saýla",
            )
          },
          fontSize = 12.sp,
        )
      }
    }
  }
}

@Composable
private fun SpeedResultCell(
  unitLabel: String,
  valueText: String,
  highlighted: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
    modifier = modifier
      .semantics(mergeDescendants = true) {}
      .testTag(tag)
      .background(
        if (highlighted) palette.buttonActiveBackground else palette.fieldBackground,
        RoundedCornerShape(6.dp),
      )
      .border(
        width = if (highlighted) 1.5.dp else 1.dp,
        color = if (highlighted) palette.accentCyan else palette.borderStrong,
        shape = RoundedCornerShape(6.dp),
      )
      .padding(horizontal = 6.dp, vertical = 8.dp),
  ) {
    Text(
      text = unitLabel,
      color = palette.textSecondary,
      fontSize = 10.5.sp,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = valueText,
      color = if (highlighted) palette.accentCyan else palette.textPrimary,
      fontSize = 16.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
    )
  }
}
