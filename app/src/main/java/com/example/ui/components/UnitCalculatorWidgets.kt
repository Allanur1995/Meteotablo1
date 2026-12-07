package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Thermostat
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
import com.example.domain.UnitConverter.AngleUnit
import com.example.domain.UnitConverter.LengthUnit
import com.example.domain.UnitConverter.SpeedCalcUnit
import com.example.domain.UnitConverter.TemperatureUnit
import com.example.model.AirportStation
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.roundToInt

enum class UnitCalcCategory {
  PRESSURE,
  SPEED,
  DISTANCE,
  ANGLE,
  TEMPERATURE,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalculatorCategoryTabs(
  selected: UnitCalcCategory,
  onSelect: (UnitCalcCategory) -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val items = listOf(
    Triple(UnitCalcCategory.PRESSURE, tr("Давление", "Pressure", "Basyş"), Icons.Filled.Compress),
    Triple(UnitCalcCategory.SPEED, tr("Скорость", "Speed", "Tizlik"), Icons.Filled.Air),
    Triple(UnitCalcCategory.DISTANCE, tr("Дистанция", "Distance", "Uzaklyk"), Icons.Filled.Straighten),
    Triple(UnitCalcCategory.ANGLE, tr("Угол / °", "Angle / °", "Gradus / °"), Icons.Filled.Explore),
    Triple(UnitCalcCategory.TEMPERATURE, tr("Темп. °C", "Temp. °C", "Temp. °C"), Icons.Filled.Thermostat),
  )
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    items.forEach { (cat, label, icon) ->
      val isSel = cat == selected
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .heightIn(min = 42.dp)
          .testTag("${tagPrefix}_calc_mode_${cat.name}")
          .clip(RoundedCornerShape(6.dp))
          .background(if (isSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(
            width = if (isSel) 1.5.dp else 1.dp,
            color = if (isSel) palette.accentCyan else palette.border,
            shape = RoundedCornerShape(6.dp),
          )
          .clickable { onSelect(cat) }
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (isSel) palette.accentCyan else palette.textSecondary,
          modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = label,
          color = if (isSel) palette.textPrimary else palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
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

private fun WindSpeedUnit.toCalcUnit(): SpeedCalcUnit = when (this) {
  WindSpeedUnit.KT -> SpeedCalcUnit.KNOTS
  WindSpeedUnit.MPS -> SpeedCalcUnit.MPS
  WindSpeedUnit.KPH -> SpeedCalcUnit.KPH
}

private fun SpeedCalcUnit.toBoardUnitOrNull(): WindSpeedUnit? = when (this) {
  SpeedCalcUnit.KNOTS -> WindSpeedUnit.KT
  SpeedCalcUnit.MPS -> WindSpeedUnit.MPS
  SpeedCalcUnit.KPH -> WindSpeedUnit.KPH
  SpeedCalcUnit.MPH -> null
}

private fun SpeedCalcUnit.resultTagSuffix(): String = when (this) {
  SpeedCalcUnit.KNOTS -> "KT"
  SpeedCalcUnit.MPS -> "MPS"
  SpeedCalcUnit.KPH -> "KPH"
  SpeedCalcUnit.MPH -> "MPH"
}

private fun formatCleanNumber(value: Double, decimals: Int = 2): String {
  val raw = String.format(Locale.US, "%.${decimals}f", value)
  return if ('.' in raw) raw.trimEnd('0').trimEnd('.') else raw
}

@OptIn(ExperimentalLayoutApi::class)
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
  var activeUnit by remember(boardWindUnit) { mutableStateOf(boardWindUnit.toCalcUnit()) }
  var autoSyncMetar by remember { mutableStateOf(true) }
  var speedInput by remember(station.icao) {
    val initKt = weather.wind.speedKt.toDouble()
    mutableStateOf(
      formatCleanNumber(UnitConverter.convertSpeedAdvanced(initKt, SpeedCalcUnit.KNOTS, boardWindUnit.toCalcUnit()), 1),
    )
  }

  val tafWindKt = remember(weather.rawTaf) {
    UnitConverter.extractFirstWindSpeedKt(weather.rawTaf)
  }

  LaunchedEffect(station.icao, weather.rawMetar, weather.wind.speedKt, autoSyncMetar) {
    if (autoSyncMetar) {
      val metarKt = UnitConverter.extractFirstWindSpeedKt(weather.rawMetar) ?: weather.wind.speedKt.toDouble()
      val conv = UnitConverter.convertSpeedAdvanced(metarKt, SpeedCalcUnit.KNOTS, activeUnit)
      speedInput = formatCleanNumber(conv, 1)
    }
  }

  val switchUnit: (SpeedCalcUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeUnit) {
      val parsed = speedInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val converted = UnitConverter.convertSpeedAdvanced(parsed, activeUnit, targetUnit)
        speedInput = formatCleanNumber(converted, 1)
      }
      activeUnit = targetUnit
    }
  }

  val parsedVal = speedInput.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 2000.0)
  val ktVal = parsedVal?.let { UnitConverter.convertSpeedAdvanced(it, activeUnit, SpeedCalcUnit.KNOTS) }
  val mpsVal = parsedVal?.let { UnitConverter.convertSpeedAdvanced(it, activeUnit, SpeedCalcUnit.MPS) }
  val kphVal = parsedVal?.let { UnitConverter.convertSpeedAdvanced(it, activeUnit, SpeedCalcUnit.KPH) }
  val mphVal = parsedVal?.let { UnitConverter.convertSpeedAdvanced(it, activeUnit, SpeedCalcUnit.MPH) }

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
      SpeedCalcUnit.entries.forEach { unit ->
        val selected = unit == activeUnit
        val tagName = unit.toBoardUnitOrNull()?.name ?: unit.name
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}_speed_unit_$tagName")
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else palette.border,
              shape = RoundedCornerShape(4.dp),
            )
            .clickable { switchUnit(unit) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
          Text(
            text = unit.label,
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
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
            "Скорость (${activeUnit.localizedLabel(lang)})",
            "Speed (${activeUnit.localizedLabel(lang)})",
            "Tizlik (${activeUnit.localizedLabel(lang)})",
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
          val v = UnitConverter.convertSpeedAdvanced(metarKt, SpeedCalcUnit.KNOTS, activeUnit)
          speedInput = formatCleanNumber(v, 1)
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
            val v = UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, activeUnit)
            speedInput = formatCleanNumber(v, 1)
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

    // 2x2 Speed Output Grid (kt, m/s, km/h, mph)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        CalcResultCell(
          unitLabel = WindSpeedUnit.KT.localizedLabel(lang),
          valueText = ktVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
          highlighted = activeUnit == SpeedCalcUnit.KNOTS,
          tag = "${tagPrefix}_speed_result_${SpeedCalcUnit.KNOTS.resultTagSuffix()}",
          modifier = Modifier.weight(1f),
        )
        CalcResultCell(
          unitLabel = WindSpeedUnit.MPS.localizedLabel(lang),
          valueText = mpsVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
          highlighted = activeUnit == SpeedCalcUnit.MPS,
          tag = "${tagPrefix}_speed_result_${SpeedCalcUnit.MPS.resultTagSuffix()}",
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        CalcResultCell(
          unitLabel = WindSpeedUnit.KPH.localizedLabel(lang),
          valueText = kphVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
          highlighted = activeUnit == SpeedCalcUnit.KPH,
          tag = "${tagPrefix}_speed_result_${SpeedCalcUnit.KPH.resultTagSuffix()}",
          modifier = Modifier.weight(1f),
        )
        CalcResultCell(
          unitLabel = SpeedCalcUnit.MPH.label,
          valueText = mphVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
          highlighted = activeUnit == SpeedCalcUnit.MPH,
          tag = "${tagPrefix}_speed_result_${SpeedCalcUnit.MPH.resultTagSuffix()}",
          modifier = Modifier.weight(1f),
        )
      }
    }

    val mappedBoardUnit = activeUnit.toBoardUnitOrNull()
    if (onSelectBoardWindUnit != null && mappedBoardUnit != null) {
      val synced = mappedBoardUnit == boardWindUnit
      Button(
        enabled = !synced,
        onClick = { onSelectBoardWindUnit(mappedBoardUnit) },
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
              "Табло отображает ${mappedBoardUnit.localizedLabel(lang)}",
              "Board displays ${mappedBoardUnit.localizedLabel(lang)}",
              "Tabloda ${mappedBoardUnit.localizedLabel(lang)} görkezilýär",
            )
          } else {
            tr(
              "Применить ${mappedBoardUnit.localizedLabel(lang)} ко всему табло",
              "Apply ${mappedBoardUnit.localizedLabel(lang)} to board",
              "Tablo üçin ${mappedBoardUnit.localizedLabel(lang)} saýla",
            )
          },
          fontSize = 12.sp,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DistanceUnitCalculatorBody(
  station: AirportStation,
  weather: DecodedWeather,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var activeUnit by remember { mutableStateOf(LengthUnit.METERS) }
  var distanceInput by remember(station.icao) {
    val initMeters = (weather.visibilityMeters ?: station.elevationMeters).toDouble()
    mutableStateOf(formatCleanNumber(initMeters, 1))
  }

  val switchUnit: (LengthUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeUnit) {
      val parsed = distanceInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val converted = UnitConverter.convertLength(parsed, activeUnit, targetUnit)
        distanceInput = formatCleanNumber(converted, 3)
      }
      activeUnit = targetUnit
    }
  }

  val parsedVal = distanceInput.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 5_000_000.0)

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_distance_calculator_panel"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      LengthUnit.entries.forEach { unit ->
        val selected = unit == activeUnit
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}_distance_unit_${unit.name}")
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else palette.border,
              shape = RoundedCornerShape(4.dp),
            )
            .clickable { switchUnit(unit) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        ) {
          Text(
            text = unit.label,
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
        }
      }
    }

    OutlinedTextField(
      value = distanceInput,
      onValueChange = { raw -> if (raw.length <= 10) distanceInput = raw },
      label = {
        Text(
          text = tr(
            "Длина / Высота / Дистанция (${activeUnit.localizedLabel(lang)})",
            "Length / Altitude / Distance (${activeUnit.localizedLabel(lang)})",
            "Uzynlyk / Beýiklik / Uzaklyk (${activeUnit.localizedLabel(lang)})",
          ),
          fontSize = 11.sp,
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_distance_input"),
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedButton(
        onClick = {
          val m = (weather.visibilityMeters ?: if (weather.isCavok) 9999 else 1000).toDouble()
          distanceInput = formatCleanNumber(UnitConverter.convertLength(m, LengthUnit.METERS, activeUnit), 2)
        },
        modifier = Modifier.heightIn(min = 42.dp).testTag("${tagPrefix}_distance_sync_vis"),
      ) {
        Text("MOR ${weather.visibilityMeters ?: 9999}м", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
      }
      OutlinedButton(
        enabled = weather.ceilingFeet != null || weather.ceilingMeters != null,
        onClick = {
          val m = (weather.ceilingMeters ?: weather.ceilingFeet?.let { UnitConverter.feetToMeters(it) } ?: 0).toDouble()
          distanceInput = formatCleanNumber(UnitConverter.convertLength(m, LengthUnit.METERS, activeUnit), 2)
        },
        modifier = Modifier.heightIn(min = 42.dp).testTag("${tagPrefix}_distance_sync_ceil"),
      ) {
        Text(
          text = tr("ВНГО ", "Ceil ", "Bulut ") + (weather.ceilingMeters?.let { "${it}м" } ?: "--"),
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
      OutlinedButton(
        onClick = {
          val m = station.elevationMeters.toDouble()
          distanceInput = formatCleanNumber(UnitConverter.convertLength(m, LengthUnit.METERS, activeUnit), 2)
        },
        modifier = Modifier.heightIn(min = 42.dp).testTag("${tagPrefix}_distance_sync_elev"),
      ) {
        Text(
          text = "${station.icao} ${station.elevationMeters}м",
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
    }

    CalculatorKeypad(
      onKeyPress = { key ->
        distanceInput = if (key == "00") {
          if (distanceInput.isEmpty() || distanceInput == "0") "0" else (distanceInput + "00").take(10)
        } else {
          UnitConverter.applyCalculatorKey(distanceInput, key, allowNegative = false, maxLength = 10)
        }
      },
      tagPrefix = "${tagPrefix}_distance",
      allowNegative = false,
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      LengthUnit.entries.forEach { unit ->
        val v = parsedVal?.let { UnitConverter.convertLength(it, activeUnit, unit) }
        val dec = if (unit == LengthUnit.METERS || unit == LengthUnit.FEET) 1 else 3
        CalcResultCell(
          unitLabel = unit.label,
          valueText = v?.let { formatCleanNumber(it, dec) } ?: "--",
          highlighted = unit == activeUnit,
          tag = "${tagPrefix}_distance_result_${unit.name}",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
fun AngleUnitCalculatorBody(
  station: AirportStation,
  weather: DecodedWeather,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var activeUnit by remember { mutableStateOf(AngleUnit.DEGREES) }
  var angleInput by remember(station.icao) {
    val initDeg = (station.runways.firstOrNull()?.primaryHeadingDeg ?: weather.wind.directionDeg ?: 0).toDouble()
    mutableStateOf(formatCleanNumber(initDeg, 1))
  }

  val switchUnit: (AngleUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeUnit) {
      val parsed = angleInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val converted = UnitConverter.convertAngle(parsed, activeUnit, targetUnit)
        angleInput = formatCleanNumber(converted, if (targetUnit == AngleUnit.RADIANS) 4 else 1)
      }
      activeUnit = targetUnit
    }
  }

  val parsedVal = angleInput.replace(',', '.').toDoubleOrNull()
  val degVal = parsedVal?.let { UnitConverter.convertAngle(it, activeUnit, AngleUnit.DEGREES) }
  val radVal = parsedVal?.let { UnitConverter.convertAngle(it, activeUnit, AngleUnit.RADIANS) }
  val recipVal = degVal?.let { UnitConverter.reciprocalCourse(it) }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_angle_calculator_panel"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      AngleUnit.entries.forEach { unit ->
        val selected = unit == activeUnit
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}_angle_unit_${unit.name}")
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
            text = "${unit.localizedLabel(lang)} (${unit.label})",
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
        }
      }
    }

    OutlinedTextField(
      value = angleInput,
      onValueChange = { raw -> if (raw.length <= 10) angleInput = raw },
      label = {
        Text(
          text = tr(
            "Угол / Курс (${activeUnit.localizedLabel(lang)})",
            "Angle / Heading (${activeUnit.localizedLabel(lang)})",
            "Burç / Ugur (${activeUnit.localizedLabel(lang)})",
          ),
          fontSize = 11.sp,
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_angle_input"),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedButton(
        enabled = weather.wind.directionDeg != null,
        onClick = {
          val d = (weather.wind.directionDeg ?: 0).toDouble()
          angleInput = formatCleanNumber(UnitConverter.convertAngle(d, AngleUnit.DEGREES, activeUnit), if (activeUnit == AngleUnit.RADIANS) 4 else 1)
        },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("${tagPrefix}_angle_sync_wind"),
      ) {
        Text(
          text = tr("Ветер ", "Wind ", "Şemal ") + (weather.wind.directionDeg?.let { "${it}°" } ?: "--"),
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
      val rwyHdg = station.runways.firstOrNull()?.primaryHeadingDeg
      OutlinedButton(
        enabled = rwyHdg != null,
        onClick = {
          val d = (rwyHdg ?: 0).toDouble()
          angleInput = formatCleanNumber(UnitConverter.convertAngle(d, AngleUnit.DEGREES, activeUnit), if (activeUnit == AngleUnit.RADIANS) 4 else 1)
        },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("${tagPrefix}_angle_sync_runway"),
      ) {
        Text(
          text = tr("ВПП ", "RWY ", "UGZ ") + (rwyHdg?.let { String.format(Locale.US, "%03d°", it) } ?: "--"),
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
      OutlinedButton(
        enabled = degVal != null,
        onClick = {
          recipVal?.let { r ->
            angleInput = formatCleanNumber(UnitConverter.convertAngle(r, AngleUnit.DEGREES, activeUnit), if (activeUnit == AngleUnit.RADIANS) 4 else 1)
          }
        },
        modifier = Modifier.heightIn(min = 44.dp).testTag("${tagPrefix}_angle_add_180"),
      ) {
        Text("+180°", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
      }
    }

    CalculatorKeypad(
      onKeyPress = { key ->
        angleInput = if (key == "00") {
          if (angleInput.isEmpty() || angleInput == "0") "0" else (angleInput + "00").take(10)
        } else {
          UnitConverter.applyCalculatorKey(angleInput, key, allowNegative = true, maxLength = 10)
        }
      },
      tagPrefix = "${tagPrefix}_angle",
      allowNegative = true,
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      CalcResultCell(
        unitLabel = AngleUnit.DEGREES.label,
        valueText = degVal?.let { "${formatCleanNumber(it, 2)}°" } ?: "--",
        highlighted = activeUnit == AngleUnit.DEGREES,
        tag = "${tagPrefix}_angle_result_DEGREES",
        modifier = Modifier.weight(1f),
      )
      CalcResultCell(
        unitLabel = AngleUnit.RADIANS.label,
        valueText = radVal?.let { formatCleanNumber(it, 4) } ?: "--",
        highlighted = activeUnit == AngleUnit.RADIANS,
        tag = "${tagPrefix}_angle_result_RADIANS",
        modifier = Modifier.weight(1f),
      )
      CalcResultCell(
        unitLabel = tr("Обратный ±180°", "Reciprocal ±180°", "Ters ugur ±180°"),
        valueText = recipVal?.let { String.format(Locale.US, "%03.0f°", it) } ?: "--",
        highlighted = false,
        tag = "${tagPrefix}_angle_result_RECIPROCAL",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun TemperatureUnitCalculatorBody(
  station: AirportStation,
  weather: DecodedWeather,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var activeUnit by remember { mutableStateOf(TemperatureUnit.CELSIUS) }
  var tempInput by remember(station.icao) {
    val initC = (weather.temperatureC ?: 15).toDouble()
    mutableStateOf(formatCleanNumber(initC, 1))
  }

  val switchUnit: (TemperatureUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeUnit) {
      val parsed = tempInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val converted = UnitConverter.convertTemperature(parsed, activeUnit, targetUnit)
        tempInput = formatCleanNumber(converted, 1)
      }
      activeUnit = targetUnit
    }
  }

  val parsedVal = tempInput.replace(',', '.').toDoubleOrNull()?.coerceIn(-1000.0, 10000.0)
  val cVal = parsedVal?.let { UnitConverter.convertTemperature(it, activeUnit, TemperatureUnit.CELSIUS) }
  val fVal = parsedVal?.let { UnitConverter.convertTemperature(it, activeUnit, TemperatureUnit.FAHRENHEIT) }
  val kVal = parsedVal?.let { UnitConverter.convertTemperature(it, activeUnit, TemperatureUnit.KELVIN) }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_temperature_calculator_panel"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      TemperatureUnit.entries.forEach { unit ->
        val selected = unit == activeUnit
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("${tagPrefix}_temp_unit_${unit.name}")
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
            text = unit.symbol,
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
          )
        }
      }
    }

    OutlinedTextField(
      value = tempInput,
      onValueChange = { raw -> if (raw.length <= 8) tempInput = raw },
      label = {
        Text(
          text = tr(
            "Температура (${activeUnit.localizedLabel(lang)})",
            "Temperature (${activeUnit.localizedLabel(lang)})",
            "Temperatura (${activeUnit.localizedLabel(lang)})",
          ),
          fontSize = 11.sp,
        )
      },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_temp_input"),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedButton(
        enabled = weather.temperatureC != null,
        onClick = {
          val c = (weather.temperatureC ?: 0).toDouble()
          tempInput = formatCleanNumber(UnitConverter.convertTemperature(c, TemperatureUnit.CELSIUS, activeUnit), 1)
        },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("${tagPrefix}_temp_sync_t"),
      ) {
        Text("T ${weather.temperatureC ?: "--"}°C", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
      }
      OutlinedButton(
        enabled = weather.dewPointC != null,
        onClick = {
          val c = (weather.dewPointC ?: 0).toDouble()
          tempInput = formatCleanNumber(UnitConverter.convertTemperature(c, TemperatureUnit.CELSIUS, activeUnit), 1)
        },
        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("${tagPrefix}_temp_sync_dp"),
      ) {
        Text("DP ${weather.dewPointC ?: "--"}°C", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
      }
      OutlinedButton(
        onClick = {
          tempInput = formatCleanNumber(UnitConverter.convertTemperature(15.0, TemperatureUnit.CELSIUS, activeUnit), 1)
        },
        modifier = Modifier.heightIn(min = 44.dp).testTag("${tagPrefix}_temp_isa"),
      ) {
        Text("ISA +15°C", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
      }
    }

    CalculatorKeypad(
      onKeyPress = { key ->
        tempInput = if (key == "00") {
          if (tempInput.isEmpty() || tempInput == "0") "0" else (tempInput + "00").take(8)
        } else {
          UnitConverter.applyCalculatorKey(tempInput, key, allowNegative = true, maxLength = 8)
        }
      },
      tagPrefix = "${tagPrefix}_temp",
      allowNegative = true,
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      CalcResultCell(
        unitLabel = TemperatureUnit.CELSIUS.symbol,
        valueText = cVal?.let { formatCleanNumber(it, 1) } ?: "--",
        highlighted = activeUnit == TemperatureUnit.CELSIUS,
        tag = "${tagPrefix}_temp_result_CELSIUS",
        modifier = Modifier.weight(1f),
      )
      CalcResultCell(
        unitLabel = TemperatureUnit.FAHRENHEIT.symbol,
        valueText = fVal?.let { formatCleanNumber(it, 1) } ?: "--",
        highlighted = activeUnit == TemperatureUnit.FAHRENHEIT,
        tag = "${tagPrefix}_temp_result_FAHRENHEIT",
        modifier = Modifier.weight(1f),
      )
      CalcResultCell(
        unitLabel = TemperatureUnit.KELVIN.symbol,
        valueText = kVal?.let { formatCleanNumber(it, 2) } ?: "--",
        highlighted = activeUnit == TemperatureUnit.KELVIN,
        tag = "${tagPrefix}_temp_result_KELVIN",
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun CalcResultCell(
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
      maxLines = 1,
    )
    Text(
      text = valueText,
      color = if (highlighted) palette.accentCyan else palette.textPrimary,
      fontSize = 15.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
    )
  }
}
