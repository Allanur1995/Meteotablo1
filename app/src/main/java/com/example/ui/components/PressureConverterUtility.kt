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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.roundToInt

import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import com.example.domain.UnitConverter.PressureCalcUnit
import com.example.model.WindSpeedUnit

private enum class PressureCalcDirection(val label: String) {
  QNH_TO_QFE("QNH → QFE"),
  QFE_TO_QNH("QFE → QNH"),
}

private enum class CalcActiveField {
  PRESSURE,
  ELEVATION,
}

private fun PressureUnit.toCalcUnit(): PressureCalcUnit = when (this) {
  PressureUnit.HPA -> PressureCalcUnit.HPA
  PressureUnit.INHG -> PressureCalcUnit.INHG
}

private fun formatPressureForCalcUnit(hpa: Double, unit: PressureCalcUnit): String = when (unit) {
  PressureCalcUnit.HPA -> hpa.roundToInt().toString()
  PressureCalcUnit.INHG -> String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(hpa))
  PressureCalcUnit.MMHG -> UnitConverter.convertHpaToMmHgDouble(hpa).roundToInt().toString()
}

@Composable
fun PressureConversionUtilityDialog(
  station: AirportStation,
  weather: DecodedWeather,
  boardPressureUnit: PressureUnit,
  onSelectBoardPressureUnit: (PressureUnit) -> Unit,
  onDismiss: () -> Unit,
  boardWindUnit: WindSpeedUnit = WindSpeedUnit.KT,
  onSelectBoardWindUnit: ((WindSpeedUnit) -> Unit)? = null,
) {
  val palette = LocalMeteoPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Compress,
          contentDescription = null,
          tint = palette.metarAmber,
        )
        Text(
          text = tr(
            "Калькулятор-конвертер",
            "Unit Calculator",
            "Kalkulýator-öwüriji",
          ),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp)
          .verticalScroll(rememberScrollState())
          .testTag("pressure_utility_dialog"),
      ) {
        PressureConversionUtilityPanel(
          station = station,
          weather = weather,
          boardPressureUnit = boardPressureUnit,
          onSelectBoardPressureUnit = onSelectBoardPressureUnit,
          boardWindUnit = boardWindUnit,
          onSelectBoardWindUnit = onSelectBoardWindUnit,
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("pressure_utility_close_button"),
      ) {
        Text(tr("Закрыть", "Close", "Ýap"))
      }
    },
  )
}

@Composable
fun PressureConversionUtilityPanel(
  station: AirportStation,
  weather: DecodedWeather,
  boardPressureUnit: PressureUnit,
  onSelectBoardPressureUnit: ((PressureUnit) -> Unit)? = null,
  modifier: Modifier = Modifier,
  boardWindUnit: WindSpeedUnit = WindSpeedUnit.KT,
  onSelectBoardWindUnit: ((WindSpeedUnit) -> Unit)? = null,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var calcCategory by remember { mutableStateOf(UnitCalcCategory.PRESSURE) }
  var activeCalcUnit by remember(boardPressureUnit) { mutableStateOf(boardPressureUnit.toCalcUnit()) }
  var direction by remember { mutableStateOf(PressureCalcDirection.QNH_TO_QFE) }
  var autoSyncMetar by remember { mutableStateOf(true) }
  var activeKeypadField by remember { mutableStateOf(CalcActiveField.PRESSURE) }
  var elevationInput by remember(station.icao) { mutableStateOf(station.elevationMeters.toString()) }
  var pressureInput by remember(station.icao) {
    val initialHpa = (weather.qnhHpa ?: 1013).toDouble()
    mutableStateOf(formatPressureForCalcUnit(initialHpa, boardPressureUnit.toCalcUnit()))
  }

  LaunchedEffect(station.icao) {
    elevationInput = station.elevationMeters.toString()
  }

  LaunchedEffect(station.icao, weather.rawMetar, weather.qnhHpa, weather.qfeHpa, autoSyncMetar) {
    if (autoSyncMetar) {
      val sourceHpa = when (direction) {
        PressureCalcDirection.QNH_TO_QFE -> (weather.qnhHpa ?: 1013).toDouble()
        PressureCalcDirection.QFE_TO_QNH -> {
          val eMeters = elevationInput.toIntOrNull()?.coerceIn(-500, 6000) ?: station.elevationMeters
          (weather.qfeHpa?.toDouble()) ?: UnitConverter.computeQfeFromQnhHpa((weather.qnhHpa ?: 1013).toDouble(), eMeters)
        }
      }
      pressureInput = formatPressureForCalcUnit(sourceHpa, activeCalcUnit)
    }
  }

  val switchCalcUnit: (PressureCalcUnit) -> Unit = { targetUnit ->
    if (targetUnit != activeCalcUnit) {
      val parsed = pressureInput.replace(',', '.').toDoubleOrNull()
      if (parsed != null) {
        val hpa = UnitConverter.convertPressureToHpa(parsed, activeCalcUnit)
        pressureInput = formatPressureForCalcUnit(hpa, targetUnit)
      }
      activeCalcUnit = targetUnit
    }
  }

  val elevMeters = elevationInput.toIntOrNull()?.coerceIn(-500, 6000) ?: station.elevationMeters
  val elevFeet = (elevMeters * 3.28084).roundToInt()

  val rawEntered = pressureInput.replace(',', '.').toDoubleOrNull()
  val conversion = rawEntered?.let { value ->
    val hpaEntered = UnitConverter.convertPressureToHpa(value, activeCalcUnit)
    UnitConverter.convertQnhQfe(
      pressureValue = hpaEntered,
      unit = PressureUnit.HPA,
      elevationMeters = elevMeters,
      fromQnhToQfe = direction == PressureCalcDirection.QNH_TO_QFE,
    )
  }

  val qnhHpaExact = conversion?.qnhHpa
  val qfeHpaExact = conversion?.qfeHpa
  val qnhInHgExact = conversion?.qnhInHg
  val qnhMmHg = conversion?.qnhMmHg
  val qfeInHgExact = conversion?.qfeInHg
  val qfeMmHg = conversion?.qfeMmHg
  val pressureAltFt = conversion?.pressureAltitudeFeet
  val deltaHpa = conversion?.baricOffsetHpa

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("pressure_conversion_utility")
      .background(palette.panelSurface, RoundedCornerShape(4.dp))
      .border(1.dp, palette.border, RoundedCornerShape(4.dp))
      .padding(10.dp),
  ) {
    // Calculator Category Switcher: Pressure (hPa/inHg/mmHg) vs Speed (kt/m/s/km/h)
    CalculatorCategoryTabs(
      selected = calcCategory,
      onSelect = { calcCategory = it },
      tagPrefix = "pressure_utility",
    )

    when (calcCategory) {
      UnitCalcCategory.SPEED -> {
        SpeedUnitCalculatorBody(
          station = station,
          weather = weather,
          boardWindUnit = boardWindUnit,
          onSelectBoardWindUnit = onSelectBoardWindUnit,
          tagPrefix = "pressure_utility",
        )
        return@Column
      }
      UnitCalcCategory.DISTANCE -> {
        DistanceUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "pressure_utility",
        )
        return@Column
      }
      UnitCalcCategory.ANGLE -> {
        AngleUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "pressure_utility",
        )
        return@Column
      }
      UnitCalcCategory.TEMPERATURE -> {
        TemperatureUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "pressure_utility",
        )
        return@Column
      }
      UnitCalcCategory.PRESSURE -> Unit
    }

    // Live METAR auto-update banner + switch
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
        .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
        .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tr("Авто-обновление от METAR (${station.icao})", "Auto-sync from METAR (${station.icao})"),
          color = palette.textPrimary,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = tr(
            "METAR ${weather.observationTimeUtc} · QNH ${weather.qnhHpa ?: "--"} гПа",
            "METAR ${weather.observationTimeUtc} · QNH ${weather.qnhHpa ?: "--"} hPa",
          ),
          color = palette.textSecondary,
          fontSize = 10.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
      Switch(
        checked = autoSyncMetar,
        onCheckedChange = { autoSyncMetar = it },
        modifier = Modifier.testTag("pressure_utility_auto_sync_switch"),
      )
    }
    // Unit Toggle: hPa <-> inHg <-> mmHg
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("pressure_utility_unit_toggle"),
    ) {
      PressureCalcUnit.entries.forEach { unit ->
        val selected = unit == activeCalcUnit
        val label = when (unit) {
          PressureCalcUnit.HPA -> tr("hPa (гПа)", "hPa", "gPa")
          PressureCalcUnit.INHG -> "inHg"
          PressureCalcUnit.MMHG -> tr("mmHg (мм)", "mmHg", "mm.s.s.")
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("pressure_utility_unit_${unit.name}")
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else palette.border,
              shape = RoundedCornerShape(4.dp),
            )
            .clickable { switchCalcUnit(unit) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
          Text(
            text = label,
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
        }
      }
    }

    // Conversion Direction Toggle: QNH -> QFE vs QFE -> QNH
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("pressure_utility_mode_toggle"),
    ) {
      PressureCalcDirection.entries.forEach { mode ->
        val selected = mode == direction
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("pressure_utility_mode_${mode.name}")
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
            .border(
              width = if (selected) 1.4.dp else 1.dp,
              color = if (selected) palette.borderStrong else palette.border,
              shape = RoundedCornerShape(4.dp),
            )
            .clickable { direction = mode }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Text(
            text = mode.label,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    // Pressure Input & Field Elevation Input
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = pressureInput,
        onValueChange = { raw ->
          autoSyncMetar = false
          if (raw.length <= 8) pressureInput = raw
        },
        label = {
          Text(
            text = "${if (direction == PressureCalcDirection.QNH_TO_QFE) "QNH" else "QFE"} (${activeCalcUnit.localizedLabel(lang)})",
            fontSize = 11.sp,
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .weight(1.1f)
          .onFocusChanged { if (it.isFocused) activeKeypadField = CalcActiveField.PRESSURE }
          .testTag("pressure_utility_value_input"),
      )

      OutlinedTextField(
        value = elevationInput,
        onValueChange = { raw ->
          val cleaned = raw.filterIndexed { idx, c -> c.isDigit() || (idx == 0 && c == '-') }.take(5)
          elevationInput = cleaned
        },
        label = { Text(tr("Превыш. (м)", "Elev. (m)"), fontSize = 11.sp) },
        supportingText = {
          Text(
            text = "${elevFeet} ft",
            fontSize = 10.sp,
            color = palette.textMuted,
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
          .weight(0.9f)
          .onFocusChanged { if (it.isFocused) activeKeypadField = CalcActiveField.ELEVATION }
          .testTag("pressure_utility_elevation_input"),
      )
    }

    // Active Keypad Target selector + Calculator Keypad
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      val pressTargetSel = activeKeypadField == CalcActiveField.PRESSURE
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 34.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (pressTargetSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(1.dp, if (pressTargetSel) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
          .clickable { activeKeypadField = CalcActiveField.PRESSURE }
          .padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Text(
          text = tr("Ввод: Давление", "Edit: Pressure", "Giriz: Basyş"),
          color = if (pressTargetSel) palette.metarAmber else palette.textSecondary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      val elevTargetSel = activeKeypadField == CalcActiveField.ELEVATION
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 34.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (elevTargetSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(1.dp, if (elevTargetSel) palette.accentCyan else palette.border, RoundedCornerShape(4.dp))
          .clickable { activeKeypadField = CalcActiveField.ELEVATION }
          .padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Text(
          text = tr("Ввод: Превыш. (м)", "Edit: Elev. (m)", "Giriz: Beýiklik (m)"),
          color = if (elevTargetSel) palette.accentCyan else palette.textSecondary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    CalculatorKeypad(
      onKeyPress = { key ->
        if (activeKeypadField == CalcActiveField.PRESSURE) {
          autoSyncMetar = false
          pressureInput = if (key == "00") {
            if (pressureInput.isEmpty() || pressureInput == "0") "0" else (pressureInput + "00").take(8)
          } else {
            UnitConverter.applyCalculatorKey(pressureInput, key, allowNegative = false)
          }
        } else {
          elevationInput = if (key == "00") {
            if (elevationInput.isEmpty() || elevationInput == "0") "0" else (elevationInput + "00").take(5)
          } else {
            UnitConverter.applyCalculatorKey(elevationInput, key, allowNegative = true, maxLength = 5)
          }
        }
      },
      tagPrefix = "pressure_utility",
      allowNegative = activeKeypadField == CalcActiveField.ELEVATION,
    )

    // Quick Presets + Elevation Nudge Strip
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedButton(
        onClick = {
          autoSyncMetar = false
          pressureInput = formatPressureForCalcUnit(1013.25, activeCalcUnit)
        },
        modifier = Modifier
          .heightIn(min = 38.dp)
          .testTag("pressure_utility_std_button"),
      ) {
        Text(
          text = when (activeCalcUnit) {
            PressureCalcUnit.HPA -> "STD 1013"
            PressureCalcUnit.INHG -> "STD 29.92"
            PressureCalcUnit.MMHG -> "STD 760"
          },
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
        )
      }

      OutlinedButton(
        onClick = {
          val qnh = (weather.qnhHpa ?: 1013).toDouble()
          direction = PressureCalcDirection.QNH_TO_QFE
          elevationInput = station.elevationMeters.toString()
          pressureInput = formatPressureForCalcUnit(qnh, activeCalcUnit)
        },
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 38.dp)
          .testTag("pressure_utility_sync_metar_button"),
      ) {
        Text(
          text = "METAR ${station.icao}",
          fontSize = 10.5.sp,
          maxLines = 1,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(38.dp)
            .testTag("pressure_utility_elev_minus")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .clickable { elevationInput = (elevMeters - 50).coerceAtLeast(-300).toString() },
        ) {
          Text("-50", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(38.dp)
            .testTag("pressure_utility_elev_plus")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .clickable { elevationInput = (elevMeters + 50).coerceAtMost(5000).toString() },
        ) {
          Text("+50", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
      }
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    // Results Grid: QNH vs QFE in hPa, inHg, mmHg
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      PressureResultCard(
        title = tr("QNH (Уровень моря)", "QNH (Sea Level)"),
        primaryText = when {
          qnhHpaExact == null -> "---"
          activeCalcUnit == PressureCalcUnit.HPA -> "${qnhHpaExact.roundToInt()} " + tr("гПа", "hPa", "gPa")
          activeCalcUnit == PressureCalcUnit.INHG -> "${String.format(Locale.US, "%.2f", qnhInHgExact)} inHg"
          else -> "$qnhMmHg " + tr("мм рт. ст.", "mmHg", "mm.s.s.")
        },
        secondaryText = when {
          qnhHpaExact == null -> tr("Введите корректное давление", "Enter a valid pressure")
          activeCalcUnit == PressureCalcUnit.HPA ->
            "${String.format(Locale.US, "%.2f", qnhInHgExact)} inHg · $qnhMmHg " + tr("мм рт. ст.", "mmHg")
          activeCalcUnit == PressureCalcUnit.INHG ->
            "${qnhHpaExact.roundToInt()} " + tr("гПа", "hPa") + " · $qnhMmHg " + tr("мм рт. ст.", "mmHg")
          else ->
            "${qnhHpaExact.roundToInt()} " + tr("гПа", "hPa") + " · ${String.format(Locale.US, "%.2f", qnhInHgExact)} inHg"
        },
        isHighlighted = direction == PressureCalcDirection.QFE_TO_QNH,
        testTag = "pressure_utility_qnh_result",
        modifier = Modifier.weight(1f),
      )

      PressureResultCard(
        title = tr("QFE (Порог ВПП)", "QFE (Field Level)"),
        primaryText = when {
          qfeHpaExact == null -> "---"
          activeCalcUnit == PressureCalcUnit.HPA -> "${qfeHpaExact.roundToInt()} " + tr("гПа", "hPa", "gPa")
          activeCalcUnit == PressureCalcUnit.INHG -> "${String.format(Locale.US, "%.2f", qfeInHgExact)} inHg"
          else -> "$qfeMmHg " + tr("мм рт. ст.", "mmHg", "mm.s.s.")
        },
        secondaryText = when {
          qfeHpaExact == null -> tr("Введите корректное давление", "Enter a valid pressure")
          activeCalcUnit == PressureCalcUnit.HPA ->
            "${String.format(Locale.US, "%.2f", qfeInHgExact)} inHg · $qfeMmHg " + tr("мм рт. ст.", "mmHg")
          activeCalcUnit == PressureCalcUnit.INHG ->
            "${qfeHpaExact.roundToInt()} " + tr("гПа", "hPa") + " · $qfeMmHg " + tr("мм рт. ст.", "mmHg")
          else ->
            "${qfeHpaExact.roundToInt()} " + tr("гПа", "hPa") + " · ${String.format(Locale.US, "%.2f", qfeInHgExact)} inHg"
        },
        isHighlighted = direction == PressureCalcDirection.QNH_TO_QFE,
        testTag = "pressure_utility_qfe_result",
        modifier = Modifier.weight(1f),
      )
    }

    // Flight Planning Metrics Summary (Pressure Altitude + Baric Offset)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) {}
        .testTag("pressure_utility_planning_metrics")
        .background(palette.fieldBackground, RoundedCornerShape(4.dp))
        .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
      Column {
        Text(
          text = tr("Баром. высота (PA)", "Pressure Altitude (PA)"),
          color = palette.textMuted,
          fontSize = 10.sp,
        )
        Text(
          text = pressureAltFt?.let { paFt ->
            val paM = (paFt / 3.28084).roundToInt()
            "$paFt ft ($paM ${tr("м", "m")})"
          } ?: "---",
          color = palette.textPrimary,
          fontSize = 12.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = tr("Поправка (QNH − QFE)", "Offset (QNH − QFE)"),
          color = palette.textMuted,
          fontSize = 10.sp,
        )
        Text(
          text = deltaHpa?.let { dHpa ->
            val dIn = UnitConverter.convertHpaToInHg(dHpa)
            String.format(Locale.US, "+%.1f %s / +%.2f inHg", dHpa, PressureUnit.HPA.localizedLabel(lang), dIn)
          } ?: "---",
          color = palette.metarAmber,
          fontSize = 11.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Apply Selected Pressure Unit to Main Board
    val mappedBoardUnit = when (activeCalcUnit) {
      PressureCalcUnit.HPA -> PressureUnit.HPA
      PressureCalcUnit.INHG -> PressureUnit.INHG
      PressureCalcUnit.MMHG -> null
    }
    if (onSelectBoardPressureUnit != null && mappedBoardUnit != null) {
      val alreadySynced = mappedBoardUnit == boardPressureUnit
      Button(
        enabled = !alreadySynced,
        onClick = { onSelectBoardPressureUnit(mappedBoardUnit) },
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 44.dp)
          .testTag("pressure_utility_apply_unit_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.SwapHoriz,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (alreadySynced) {
            tr("Табло отображает ${mappedBoardUnit.label}", "Board displays ${mappedBoardUnit.label}")
          } else {
            tr("Применить ${mappedBoardUnit.label} ко всему табло", "Apply ${mappedBoardUnit.label} to entire board")
          },
          fontSize = 12.sp,
        )
      }
    }
  }
}

@Composable
private fun PressureResultCard(
  title: String,
  primaryText: String,
  secondaryText: String,
  isHighlighted: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Column(
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier
      .semantics(mergeDescendants = true) {}
      .testTag(testTag)
      .background(
        if (isHighlighted) palette.buttonActiveBackground else palette.fieldBackground,
        RoundedCornerShape(4.dp),
      )
      .border(
        width = if (isHighlighted) 1.4.dp else 1.dp,
        color = if (isHighlighted) palette.metarAmber else palette.borderStrong,
        shape = RoundedCornerShape(4.dp),
      )
      .padding(horizontal = 9.dp, vertical = 7.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Terrain,
        contentDescription = null,
        tint = if (isHighlighted) palette.metarAmber else palette.textMuted,
        modifier = Modifier.size(12.dp),
      )
      Text(
        text = title,
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
      )
    }
    Text(
      text = primaryText,
      color = if (isHighlighted) palette.metarAmber else palette.textPrimary,
      fontSize = 15.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
    )
    Text(
      text = secondaryText,
      color = palette.textSecondary,
      fontSize = 10.5.sp,
      fontFamily = FontFamily.Monospace,
      lineHeight = 13.5.sp,
    )
  }
}

/**
 * Compact embeddable QNH <-> QFE Altimeter Converter card rendered directly on the main cockpit screen.
 * Allows pilots/dispatchers to enter airfield elevation and atmospheric pressure for instant QNH/QFE conversion.
 */
@Composable
fun InlineQnhQfeConverterCard(
  station: AirportStation,
  weather: DecodedWeather,
  boardPressureUnit: PressureUnit,
  onOpenFullCalculator: () -> Unit,
  modifier: Modifier = Modifier,
  boardWindUnit: WindSpeedUnit = WindSpeedUnit.KT,
  onSelectBoardWindUnit: ((WindSpeedUnit) -> Unit)? = null,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current

  var calcCategory by remember { mutableStateOf(UnitCalcCategory.PRESSURE) }
  var activeCalcUnit by remember(boardPressureUnit) { mutableStateOf(boardPressureUnit.toCalcUnit()) }
  var direction by remember { mutableStateOf(PressureCalcDirection.QNH_TO_QFE) }
  var manualOverride by remember(station.icao) { mutableStateOf(false) }
  var activeKeypadField by remember { mutableStateOf(CalcActiveField.PRESSURE) }
  var elevationInput by remember(station.icao) { mutableStateOf(station.elevationMeters.toString()) }
  var pressureInput by remember(station.icao) {
    val initialHpa = (weather.qnhHpa ?: 1013).toDouble()
    mutableStateOf(formatPressureForCalcUnit(initialHpa, boardPressureUnit.toCalcUnit()))
  }

  LaunchedEffect(station.icao, weather.rawMetar, weather.qnhHpa, weather.qfeHpa, manualOverride, direction, activeCalcUnit) {
    if (!manualOverride) {
      elevationInput = station.elevationMeters.toString()
      val eMeters = station.elevationMeters
      val sourceHpa = when (direction) {
        PressureCalcDirection.QNH_TO_QFE -> (weather.qnhHpa ?: 1013).toDouble()
        PressureCalcDirection.QFE_TO_QNH -> {
          (weather.qfeHpa?.toDouble()) ?: UnitConverter.computeQfeFromQnhHpa((weather.qnhHpa ?: 1013).toDouble(), eMeters)
        }
      }
      pressureInput = formatPressureForCalcUnit(sourceHpa, activeCalcUnit)
    }
  }

  val switchUnit: () -> Unit = {
    val units = PressureCalcUnit.entries
    val targetUnit = units[(activeCalcUnit.ordinal + 1) % units.size]
    val parsed = pressureInput.replace(',', '.').toDoubleOrNull()
    if (parsed != null) {
      val hpa = UnitConverter.convertPressureToHpa(parsed, activeCalcUnit)
      pressureInput = formatPressureForCalcUnit(hpa, targetUnit)
    }
    activeCalcUnit = targetUnit
  }

  val elevMeters = elevationInput.toIntOrNull()?.coerceIn(-500, 6000) ?: station.elevationMeters
  val elevFeet = (elevMeters * 3.28084).roundToInt()
  val rawEntered = pressureInput.replace(',', '.').toDoubleOrNull()
  val conversion = rawEntered?.let { value ->
    val hpaEntered = UnitConverter.convertPressureToHpa(value, activeCalcUnit)
    UnitConverter.convertQnhQfe(
      pressureValue = hpaEntered,
      unit = PressureUnit.HPA,
      elevationMeters = elevMeters,
      fromQnhToQfe = direction == PressureCalcDirection.QNH_TO_QFE,
    )
  }

  val hpaLabel = PressureUnit.HPA.localizedLabel(lang)
  val mLabel = if (lang == AppLanguage.RU) "м" else "m"
  val mmLabel = tr("мм", "mmHg", "mm sim.")

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("main_qnh_qfe_card")
      .clip(RoundedCornerShape(14.dp))
      .background(palette.panelSurface, RoundedCornerShape(14.dp))
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(14.dp),
  ) {
    // Header row
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Filled.Compress,
          contentDescription = tr("Конвертер величин", "Unit converter", "Birlik konwerteri"),
          tint = palette.metarAmber,
          modifier = Modifier.size(16.dp),
        )
        Column {
          Text(
            text = tr(
              "КАЛЬКУЛЯТОР-КОНВЕРТЕР",
              "UNIT CALCULATOR",
              "KALKULÝATOR-ÖWÜRIJI",
            ),
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "${station.icao} · ${tr("Превышение", "Elev", "Beýiklik")} ${station.elevationMeters} $mLabel (${(station.elevationMeters * 3.28084).roundToInt()} ft)",
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (calcCategory == UnitCalcCategory.PRESSURE) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 36.dp)
              .testTag("main_qnh_qfe_unit_toggle")
              .clip(RoundedCornerShape(4.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(4.dp))
              .clickable(onClick = switchUnit)
              .padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text(
              text = activeCalcUnit.localizedLabel(lang),
              color = palette.metarAmber,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 36.dp)
            .testTag("main_qnh_qfe_open_full_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonActiveBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenFullCalculator)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Text(
            text = tr("Подробнее", "Full", "Giňişleýin"),
            color = palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }

    CalculatorCategoryTabs(
      selected = calcCategory,
      onSelect = { calcCategory = it },
      tagPrefix = "main_qnh_qfe",
    )

    when (calcCategory) {
      UnitCalcCategory.SPEED -> {
        SpeedUnitCalculatorBody(
          station = station,
          weather = weather,
          boardWindUnit = boardWindUnit,
          onSelectBoardWindUnit = onSelectBoardWindUnit,
          tagPrefix = "main_qnh_qfe",
        )
        return@Column
      }
      UnitCalcCategory.DISTANCE -> {
        DistanceUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "main_qnh_qfe",
        )
        return@Column
      }
      UnitCalcCategory.ANGLE -> {
        AngleUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "main_qnh_qfe",
        )
        return@Column
      }
      UnitCalcCategory.TEMPERATURE -> {
        TemperatureUnitCalculatorBody(
          station = station,
          weather = weather,
          tagPrefix = "main_qnh_qfe",
        )
        return@Column
      }
      UnitCalcCategory.PRESSURE -> Unit
    }

    // Input row: Elevation + Pressure + Direction toggle + Reset/STD
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = elevationInput,
        onValueChange = { raw ->
          manualOverride = true
          elevationInput = raw.filterIndexed { idx, c -> c.isDigit() || (idx == 0 && c == '-') }.take(5)
        },
        label = {
          Text(
            text = tr("Превыш. (м · ${elevFeet}ft)", "Elev (m · ${elevFeet}ft)", "Beýik. (m · ${elevFeet}ft)"),
            fontSize = 10.sp,
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
          .weight(0.9f)
          .onFocusChanged { if (it.isFocused) activeKeypadField = CalcActiveField.ELEVATION }
          .testTag("main_qnh_qfe_elevation_input"),
      )

      OutlinedTextField(
        value = pressureInput,
        onValueChange = { raw ->
          manualOverride = true
          if (raw.length <= 8) pressureInput = raw
        },
        label = {
          Text(
            text = "${if (direction == PressureCalcDirection.QNH_TO_QFE) "QNH" else "QFE"} (${activeCalcUnit.localizedLabel(lang)})",
            fontSize = 10.sp,
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .weight(1.0f)
          .onFocusChanged { if (it.isFocused) activeKeypadField = CalcActiveField.PRESSURE }
          .testTag("main_qnh_qfe_pressure_input"),
      )
    }

    // Keypad target switcher + interactive Calculator Keypad
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      val pressSel = activeKeypadField == CalcActiveField.PRESSURE
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 34.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (pressSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(1.dp, if (pressSel) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
          .clickable { activeKeypadField = CalcActiveField.PRESSURE }
          .padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Text(
          text = tr("Клав.: Давление", "Pad: Pressure", "Klaw.: Basyş"),
          color = if (pressSel) palette.metarAmber else palette.textSecondary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      val elevSel = activeKeypadField == CalcActiveField.ELEVATION
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 34.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (elevSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
          .border(1.dp, if (elevSel) palette.accentCyan else palette.border, RoundedCornerShape(4.dp))
          .clickable { activeKeypadField = CalcActiveField.ELEVATION }
          .padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Text(
          text = tr("Клав.: Превыш.", "Pad: Elevation", "Klaw.: Beýiklik"),
          color = if (elevSel) palette.accentCyan else palette.textSecondary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    CalculatorKeypad(
      onKeyPress = { key ->
        manualOverride = true
        if (activeKeypadField == CalcActiveField.PRESSURE) {
          pressureInput = if (key == "00") {
            if (pressureInput.isEmpty() || pressureInput == "0") "0" else (pressureInput + "00").take(8)
          } else {
            UnitConverter.applyCalculatorKey(pressureInput, key, allowNegative = false)
          }
        } else {
          elevationInput = if (key == "00") {
            if (elevationInput.isEmpty() || elevationInput == "0") "0" else (elevationInput + "00").take(5)
          } else {
            UnitConverter.applyCalculatorKey(elevationInput, key, allowNegative = true, maxLength = 5)
          }
        }
      },
      tagPrefix = "main_qnh_qfe",
      allowNegative = activeKeypadField == CalcActiveField.ELEVATION,
    )

    // Quick controls: Direction flip, Auto METAR, STD 1013
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1.2f)
          .heightIn(min = 42.dp)
          .testTag("main_qnh_qfe_direction_toggle")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.buttonActiveBackground)
          .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp))
          .clickable {
            manualOverride = true
            direction = if (direction == PressureCalcDirection.QNH_TO_QFE) {
              PressureCalcDirection.QFE_TO_QNH
            } else {
              PressureCalcDirection.QNH_TO_QFE
            }
          }
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.SwapHoriz,
            contentDescription = tr("Переключить направление", "Swap conversion direction", "Ugry çalyş"),
            tint = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = direction.label,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 42.dp)
          .testTag("main_qnh_qfe_metar_sync_button")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.secondaryFieldBackground)
          .border(1.dp, if (!manualOverride) palette.headwindPositive else palette.border, RoundedCornerShape(4.dp))
          .clickable {
            manualOverride = false
            direction = PressureCalcDirection.QNH_TO_QFE
            elevationInput = station.elevationMeters.toString()
            val qnh = (weather.qnhHpa ?: 1013).toDouble()
            pressureInput = formatPressureForCalcUnit(qnh, activeCalcUnit)
          }
          .padding(horizontal = 6.dp, vertical = 6.dp),
      ) {
        Text(
          text = "METAR ${station.icao}",
          color = if (!manualOverride) palette.headwindPositive else palette.textPrimary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      }

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .heightIn(min = 42.dp)
          .testTag("main_qnh_qfe_std_button")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.secondaryFieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(4.dp))
          .clickable {
            manualOverride = true
            pressureInput = formatPressureForCalcUnit(1013.25, activeCalcUnit)
          }
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text(
          text = when (activeCalcUnit) {
            PressureCalcUnit.HPA -> "STD 1013"
            PressureCalcUnit.INHG -> "29.92"
            PressureCalcUnit.MMHG -> "760"
          },
          color = palette.textPrimary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    // Result cards: QNH | QFE | PA & Delta
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("main_qnh_qfe_results"),
    ) {
      PressureResultCard(
        title = "QNH (${tr("море", "MSL", "deňiz")})",
        primaryText = conversion?.let {
          when (activeCalcUnit) {
            PressureCalcUnit.HPA -> "${it.qnhHpa.roundToInt()} $hpaLabel"
            PressureCalcUnit.INHG -> "${String.format(Locale.US, "%.2f", it.qnhInHg)} inHg"
            PressureCalcUnit.MMHG -> "${it.qnhMmHg} $mmLabel"
          }
        } ?: "---",
        secondaryText = conversion?.let {
          "${it.qnhHpa.roundToInt()} $hpaLabel · ${it.qnhMmHg} $mmLabel · ${String.format(Locale.US, "%.2f", it.qnhInHg)} inHg"
        } ?: "--",
        isHighlighted = direction == PressureCalcDirection.QFE_TO_QNH,
        testTag = "main_qnh_result_box",
        modifier = Modifier.weight(1f),
      )

      PressureResultCard(
        title = "QFE (${tr("порог", "Field", "zolak")})",
        primaryText = conversion?.let {
          when (activeCalcUnit) {
            PressureCalcUnit.HPA -> "${it.qfeHpa.roundToInt()} $hpaLabel"
            PressureCalcUnit.INHG -> "${String.format(Locale.US, "%.2f", it.qfeInHg)} inHg"
            PressureCalcUnit.MMHG -> "${it.qfeMmHg} $mmLabel"
          }
        } ?: "---",
        secondaryText = conversion?.let {
          "${it.qfeHpa.roundToInt()} $hpaLabel · ${it.qfeMmHg} $mmLabel · ${String.format(Locale.US, "%.2f", it.qfeInHg)} inHg"
        } ?: "--",
        isHighlighted = direction == PressureCalcDirection.QNH_TO_QFE,
        testTag = "main_qfe_result_box",
        modifier = Modifier.weight(1f),
      )
    }

    if (conversion != null) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.secondaryFieldBackground, RoundedCornerShape(3.dp))
          .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 8.dp, vertical = 4.dp),
      ) {
        Text(
          text = "PA: ${conversion.pressureAltitudeFeet} ft (${(conversion.pressureAltitudeFeet / 3.28084).roundToInt()} $mLabel)",
          color = palette.textSecondary,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
        )
        Text(
          text = String.format(Locale.US, "ΔQNH−QFE: +%.1f %s", conversion.baricOffsetHpa, hpaLabel),
          color = palette.metarAmber,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}
