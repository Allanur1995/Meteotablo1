package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LocalizationManager
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale
import kotlin.math.*

@Composable
fun CrosswindHeadwindCalculatorCard(
  station: AirportStation,
  weather: DecodedWeather,
  windUnit: WindSpeedUnit,
  onToggleWindUnit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val defaultRwy = station.runways.firstOrNull()?.primaryHeadingDeg ?: 354

  var runwayHeadingInput by remember(station.icao) { mutableStateOf(defaultRwy.toString()) }
  var windDirInput by remember(weather.wind) {
    mutableStateOf(weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: "270")
  }
  var windSpeedInput by remember(weather.wind) {
    mutableStateOf(
      when (windUnit) {
        WindSpeedUnit.KT -> weather.wind.speedKt.toString()
        WindSpeedUnit.MPS -> String.format(Locale.US, "%.1f", weather.wind.speedMps)
        WindSpeedUnit.KPH -> String.format(Locale.US, "%.0f", weather.wind.speedKt * 1.852)
      },
    )
  }
  var gustSpeedInput by remember(weather.wind) {
    mutableStateOf(
      weather.wind.gustKt?.let { g ->
        when (windUnit) {
          WindSpeedUnit.KT -> g.toString()
          WindSpeedUnit.MPS -> String.format(Locale.US, "%.1f", g * 0.514444)
          WindSpeedUnit.KPH -> String.format(Locale.US, "%.0f", g * 1.852)
        }
      } ?: "",
    )
  }
  var selectedLimitKt by remember { mutableIntStateOf(20) }

  val parsedRwyHdg = runwayHeadingInput.toIntOrNull()?.let { normalizeRunwayHeading(it) } ?: defaultRwy
  val parsedWindDir = windDirInput.toIntOrNull()?.let { normalizeRunwayHeading(it) }
  val parsedSpeed = windSpeedInput.toDoubleOrNull() ?: 0.0
  val parsedGust = gustSpeedInput.toDoubleOrNull()

  val effectiveSpeedKt = when (windUnit) {
    WindSpeedUnit.KT -> parsedSpeed
    WindSpeedUnit.MPS -> parsedSpeed * 1.94384
    WindSpeedUnit.KPH -> parsedSpeed * 0.539957
  }

  val effectiveGustKt = parsedGust?.let {
    when (windUnit) {
      WindSpeedUnit.KT -> it
      WindSpeedUnit.MPS -> it * 1.94384
      WindSpeedUnit.KPH -> it * 0.539957
    }
  }

  val simulatedWind = WindData(
    directionDeg = parsedWindDir,
    isVariable = false,
    isCalm = effectiveSpeedKt < 0.5,
    speedKt = effectiveSpeedKt.roundToInt(),
    gustKt = effectiveGustKt?.roundToInt(),
    speedMps = effectiveSpeedKt * 0.514444,
    gustMps = effectiveGustKt?.let { it * 0.514444 },
  )

  val comp = calculateRunwayWindComponents(parsedRwyHdg, simulatedWind)

  fun formatWindValue(ktVal: Double): String {
    val converted = when (windUnit) {
      WindSpeedUnit.KT -> ktVal
      WindSpeedUnit.MPS -> ktVal * 0.514444
      WindSpeedUnit.KPH -> ktVal * 1.852
    }
    return String.format(Locale.US, "%.1f %s", converted, windUnit.localizedLabel(lang))
  }

  val isTailwind = comp.headwindKt < -0.1
  val peakCrosswindKt = max(comp.crosswindKt, comp.gustCrosswindKt ?: 0.0)
  val isExceeded = peakCrosswindKt > selectedLimitKt
  val isCaution = peakCrosswindKt > selectedLimitKt * 0.75 && !isExceeded
  val activeRunwayDesignator = station.runways.firstOrNull {
    it.primaryHeadingDeg == parsedRwyHdg
  }?.primaryDesignator ?: station.runways.firstOrNull {
    it.reciprocalHeadingDeg == parsedRwyHdg
  }?.reciprocalDesignator ?: String.format(Locale.US, "%02d", ((parsedRwyHdg + 5) / 10).let { if (it == 0) 36 else it })

  val angleDiffDeg = parsedWindDir?.let { wDir ->
    val diff = abs(wDir - parsedRwyHdg) % 360
    if (diff > 180) 360 - diff else diff
  } ?: 0

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = androidx.compose.foundation.BorderStroke(
      width = if (isExceeded) 1.5.dp else 1.dp,
      color = if (isExceeded) palette.tailwindNegative else palette.border,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("crosswind_headwind_calculator_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(palette.accentCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Air,
              contentDescription = null,
              tint = palette.accentCyan,
              modifier = Modifier.size(19.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = LocalizationManager.pick(
                lang,
                "Калькулятор бокового и встречного ветра",
                "Crosswind & Headwind Calculator",
                "Gapdal we garşylykly şemal kalkulýatory",
              ),
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              color = palette.textPrimary,
            )
            Text(
              text = LocalizationManager.pick(
                lang,
                "Интерактивный расчёт для курса ${String.format(Locale.US, "%03d°", parsedRwyHdg)} · Угол ветра Δ${angleDiffDeg}°",
                "Interactive vectors for HDG ${String.format(Locale.US, "%03d°", parsedRwyHdg)} · Wind angle Δ${angleDiffDeg}°",
                "Ugur ${String.format(Locale.US, "%03d°", parsedRwyHdg)} üçin hasap · Şemal burçy Δ${angleDiffDeg}°",
              ),
              fontSize = 11.sp,
              color = palette.textSecondary,
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onToggleWindUnit,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.height(34.dp).testTag("calculator_unit_toggle"),
          ) {
            Text(windUnit.localizedLabel(lang), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
          }

          FilledTonalButton(
            onClick = {
              windDirInput = weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: "270"
              windSpeedInput = when (windUnit) {
                WindSpeedUnit.KT -> weather.wind.speedKt.toString()
                WindSpeedUnit.MPS -> String.format(Locale.US, "%.1f", weather.wind.speedMps)
                WindSpeedUnit.KPH -> String.format(Locale.US, "%.0f", weather.wind.speedKt * 1.852)
              }
              gustSpeedInput = weather.wind.gustKt?.let { g ->
                when (windUnit) {
                  WindSpeedUnit.KT -> g.toString()
                  WindSpeedUnit.MPS -> String.format(Locale.US, "%.1f", g * 0.514444)
                  WindSpeedUnit.KPH -> String.format(Locale.US, "%.0f", g * 1.852)
                }
              } ?: ""
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(34.dp).testTag("sync_metar_wind_button"),
          ) {
            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("METAR", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }

      // Quick Runway Presets (scrollable cleanly)
      if (station.runways.isNotEmpty()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = LocalizationManager.pick(lang, "ВПП:", "RWY:", "UGZ:"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textSecondary,
          )
          station.runways.forEach { rwy ->
            val isPrimary = parsedRwyHdg == rwy.primaryHeadingDeg
            val isRecip = parsedRwyHdg == rwy.reciprocalHeadingDeg

            FilterChip(
              selected = isPrimary,
              onClick = { runwayHeadingInput = rwy.primaryHeadingDeg.toString() },
              label = { Text("${rwy.primaryDesignator} (${rwy.primaryHeadingDeg}°)", fontSize = 11.sp) },
              modifier = Modifier.height(32.dp),
            )
            FilterChip(
              selected = isRecip,
              onClick = { runwayHeadingInput = rwy.reciprocalHeadingDeg.toString() },
              label = { Text("${rwy.reciprocalDesignator} (${rwy.reciprocalHeadingDeg}°)", fontSize = 11.sp) },
              modifier = Modifier.height(32.dp),
            )
          }
        }
      }

      // Spacious 2x2 Input Grid (prevents cramped label clipping!)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = runwayHeadingInput,
            onValueChange = { raw -> runwayHeadingInput = raw.filter { it.isDigit() }.take(3) },
            label = {
              Text(
                LocalizationManager.pick(lang, "Курс ВПП (°)", "Runway Hdg (°)", "UGZ ugry (°)"),
                fontSize = 11.5.sp,
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("calculator_runway_heading_input"),
          )

          OutlinedTextField(
            value = windDirInput,
            onValueChange = { raw -> windDirInput = raw.filter { it.isDigit() }.take(3) },
            label = {
              Text(
                LocalizationManager.pick(lang, "Направл. ветра (°)", "Wind Direction (°)", "Şemal ugry (°)"),
                fontSize = 11.5.sp,
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("calculator_wind_dir_input"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = windSpeedInput,
            onValueChange = { raw ->
              windSpeedInput = raw.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(5)
            },
            label = {
              Text(
                "${LocalizationManager.pick(lang, "Скорость ветра", "Wind Speed", "Şemal tizligi")} (${windUnit.localizedLabel(lang)})",
                fontSize = 11.5.sp,
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("calculator_wind_speed_input"),
          )

          OutlinedTextField(
            value = gustSpeedInput,
            onValueChange = { raw ->
              gustSpeedInput = raw.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(5)
            },
            label = {
              Text(
                "${LocalizationManager.pick(lang, "Порывы", "Gusts", "Öwüsgin")} (${windUnit.localizedLabel(lang)})",
                fontSize = 11.5.sp,
              )
            },
            placeholder = { Text("--", fontSize = 11.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("calculator_gust_speed_input"),
          )
        }
      }

      // Component KPI Badges
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val headColor = if (isTailwind) palette.tailwindNegative else palette.headwindPositive
        val headLabel = if (isTailwind) {
          LocalizationManager.pick(lang, "ПОПУТНЫЙ ВЕТЕР", "TAILWIND", "ARKA ŞEMAL")
        } else {
          LocalizationManager.pick(lang, "ВСТРЕЧНЫЙ ВЕТЕР", "HEADWIND", "GARŞYLYKLY ŞEMAL")
        }

        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = headColor.copy(alpha = 0.12f)),
          border = androidx.compose.foundation.BorderStroke(1.dp, headColor.copy(alpha = 0.5f)),
          modifier = Modifier.weight(1f).testTag("calculator_headwind_badge"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(text = headLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = headColor)
            Text(
              text = formatWindValue(abs(comp.headwindKt)),
              fontSize = 18.sp,
              fontWeight = FontWeight.Black,
              fontFamily = FontFamily.Monospace,
              color = headColor,
            )
            comp.gustHeadwindKt?.let { gustHw ->
              Text(
                text = "${LocalizationManager.pick(lang, "порывы:", "gusts:", "öwüsgin:")} ${formatWindValue(abs(gustHw))}",
                fontSize = 10.5.sp,
                color = headColor.copy(alpha = 0.85f),
              )
            }
          }
        }

        val sideLabel = when {
          comp.signedCrosswindKt > 0.5 -> LocalizationManager.pick(lang, "СПРАВА", "RIGHT", "SAGDAN")
          comp.signedCrosswindKt < -0.5 -> LocalizationManager.pick(lang, "СЛЕВА", "LEFT", "ÇEPDEN")
          else -> LocalizationManager.pick(lang, "ПО ОСИ", "AXIS", "OKDA")
        }

        val xwColor = when {
          isExceeded -> palette.tailwindNegative
          isCaution -> palette.metarAmber
          else -> Color(0xFF0284C7)
        }

        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = xwColor.copy(alpha = 0.12f)),
          border = androidx.compose.foundation.BorderStroke(1.dp, xwColor.copy(alpha = 0.5f)),
          modifier = Modifier.weight(1f).testTag("calculator_crosswind_badge"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = LocalizationManager.pick(lang, "БОКОВОЙ", "CROSSWIND", "GAPDAL"),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = xwColor,
              )
              Text(text = sideLabel, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = xwColor)
            }
            Text(
              text = formatWindValue(comp.crosswindKt),
              fontSize = 18.sp,
              fontWeight = FontWeight.Black,
              fontFamily = FontFamily.Monospace,
              color = xwColor,
            )
            comp.gustCrosswindKt?.let { gustXw ->
              Text(
                text = "${LocalizationManager.pick(lang, "порывы:", "gusts:", "öwüsgin:")} ${formatWindValue(gustXw)}",
                fontSize = 10.5.sp,
                color = xwColor.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      // Safety Limit Status & Threshold Presets
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(
            if (isExceeded) palette.tailwindNegative.copy(alpha = 0.14f)
            else if (isCaution) palette.metarAmber.copy(alpha = 0.14f)
            else palette.headwindPositive.copy(alpha = 0.11f),
          )
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = if (isExceeded) Icons.Default.Warning else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = if (isExceeded) palette.tailwindNegative else if (isCaution) palette.metarAmber else palette.headwindPositive,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = when {
              isExceeded -> LocalizationManager.pick(lang, "ПРЕВЫШЕНИЕ (> $selectedLimitKt kt)", "LIMIT EXCEEDED (> $selectedLimitKt kt)", "ÇÄK GEÇILDI (> $selectedLimitKt kt)")
              isCaution -> LocalizationManager.pick(lang, "Близко к лимиту ($selectedLimitKt kt)", "Near limit ($selectedLimitKt kt)", "Çäge ýakyn ($selectedLimitKt kt)")
              else -> LocalizationManager.pick(lang, "Норма (Лимит $selectedLimitKt kt)", "Safe (Limit $selectedLimitKt kt)", "Howpsuz (Çäk $selectedLimitKt kt)")
            },
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isExceeded) palette.tailwindNegative else if (isCaution) palette.metarAmber else palette.headwindPositive,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf(15, 20, 25, 30).forEach { limit ->
            val sel = selectedLimitKt == limit
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (sel) palette.metarAmber else palette.secondaryFieldBackground)
                .clickable { selectedLimitKt = limit }
                .padding(horizontal = 7.dp, vertical = 4.dp),
            ) {
              Text(
                text = "${limit}kt",
                fontSize = 10.5.sp,
                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                color = if (sel) Color.White else palette.textSecondary,
              )
            }
          }
        }
      }

      // Upgraded Cockpit Vector Diagram + Telemetry Readout
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(
            Brush.verticalGradient(
              colors = listOf(palette.fieldBackground, palette.secondaryFieldBackground),
            ),
          )
          .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
      ) {
        CrosswindVectorCanvas(
          runwayDesignator = activeRunwayDesignator,
          runwayHeadingDeg = parsedRwyHdg,
          windDirDeg = parsedWindDir ?: 0,
          windSpeedKt = effectiveSpeedKt,
          gustKt = effectiveGustKt,
          maxLimitKt = selectedLimitKt,
          isExceeded = isExceeded,
          isTailwind = isTailwind,
          language = lang,
          palette = palette,
          modifier = Modifier
            .fillMaxSize()
            .testTag("crosswind_vector_canvas"),
        )
      }
    }
  }
}

@Composable
private fun CrosswindVectorCanvas(
  runwayDesignator: String,
  runwayHeadingDeg: Int,
  windDirDeg: Int,
  windSpeedKt: Double,
  gustKt: Double?,
  maxLimitKt: Int,
  isExceeded: Boolean,
  isTailwind: Boolean,
  language: AppLanguage,
  palette: com.example.ui.theme.MeteoPalette,
  modifier: Modifier = Modifier,
) {
  val textMeasurer = rememberTextMeasurer()
  val animRwyHdg by animateFloatAsState(
    targetValue = runwayHeadingDeg.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "calcRwyHdg",
  )
  val animWindDir by animateFloatAsState(
    targetValue = windDirDeg.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "calcWindDir",
  )

  val nLbl = if (language == AppLanguage.RU) "С" else "N"
  val eLbl = if (language == AppLanguage.RU) "В" else "E"
  val sLbl = if (language == AppLanguage.RU) "Ю" else "S"
  val wLbl = if (language == AppLanguage.RU) "З" else "W"

  Canvas(modifier = modifier.padding(10.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val radius = max(50f, min(cx, cy) * 0.80f)
    val scaleMax = max(maxLimitKt * 1.45, max(windSpeedKt, gustKt ?: windSpeedKt) * 1.15).coerceIn(25.0, 65.0)

    // Shaded safe crosswind corridor
    val circlePath = Path().apply {
      addOval(androidx.compose.ui.geometry.Rect(cx - radius, cy - radius, cx + radius, cy + radius))
    }
    clipPath(circlePath) {
      drawCircle(color = palette.tailwindNegative.copy(alpha = 0.08f), radius = radius, center = Offset(cx, cy))
      val corridorFrac = (maxLimitKt / scaleMax).toFloat().coerceIn(0.15f, 1.0f)
      rotate(animRwyHdg, pivot = Offset(cx, cy)) {
        val halfW = radius * corridorFrac
        drawRect(
          color = palette.fieldBackground,
          topLeft = Offset(cx - halfW, cy - radius * 1.1f),
          size = Size(halfW * 2f, radius * 2.2f),
        )
        drawLine(
          color = palette.tailwindNegative.copy(alpha = 0.5f),
          start = Offset(cx - halfW, cy - radius),
          end = Offset(cx - halfW, cy + radius),
          strokeWidth = 1.2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
        )
        drawLine(
          color = palette.tailwindNegative.copy(alpha = 0.5f),
          start = Offset(cx + halfW, cy - radius),
          end = Offset(cx + halfW, cy + radius),
          strokeWidth = 1.2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
        )
      }
    }

    // Outer & inner rings
    drawCircle(
      color = palette.compassStroke,
      radius = radius,
      center = Offset(cx, cy),
      style = Stroke(width = 1.8.dp.toPx()),
    )
    drawCircle(
      color = palette.compassStroke.copy(alpha = 0.35f),
      radius = radius * 0.55f,
      center = Offset(cx, cy),
      style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
    )

    // Compass ticks
    for (deg in 0 until 360 step 15) {
      val rad = (deg - 90.0) * PI / 180.0
      val len = if (deg % 90 == 0) 9.dp.toPx() else if (deg % 30 == 0) 5.5.dp.toPx() else 3.dp.toPx()
      drawLine(
        color = if (deg % 90 == 0) palette.metarAmber else palette.compassStroke.copy(alpha = 0.65f),
        start = Offset(cx + (radius - len) * cos(rad).toFloat(), cy + (radius - len) * sin(rad).toFloat()),
        end = Offset(cx + radius * cos(rad).toFloat(), cy + radius * sin(rad).toFloat()),
        strokeWidth = if (deg % 90 == 0) 2.dp.toPx() else 1.1.dp.toPx(),
      )
    }

    // Cardinal labels N / E / S / W
    val cardinalStyle = TextStyle(color = palette.metarAmber, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
    listOf(nLbl to 0.0, eLbl to 90.0, sLbl to 180.0, wLbl to 270.0).forEach { (lbl, deg) ->
      val rad = (deg - 90.0) * PI / 180.0
      val dist = radius + 9.dp.toPx()
      val m = textMeasurer.measure(lbl, cardinalStyle)
      drawText(m, topLeft = Offset(cx + dist * cos(rad).toFloat() - m.size.width / 2f, cy + dist * sin(rad).toFloat() - m.size.height / 2f))
    }

    // Runway rectangle + centerline
    rotate(animRwyHdg, pivot = Offset(cx, cy)) {
      val rwyWidth = 15.dp.toPx()
      val rwyLen = radius * 1.48f
      drawRoundRect(
        color = palette.runwayFill,
        topLeft = Offset(cx - rwyWidth / 2f, cy - rwyLen / 2f),
        size = Size(rwyWidth, rwyLen),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      )
      drawRoundRect(
        color = palette.runwayStroke,
        topLeft = Offset(cx - rwyWidth / 2f, cy - rwyLen / 2f),
        size = Size(rwyWidth, rwyLen),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        style = Stroke(width = 1.5.dp.toPx()),
      )
      drawLine(
        color = palette.runwayStroke.copy(alpha = 0.8f),
        start = Offset(cx, cy - rwyLen / 2f + 10.dp.toPx()),
        end = Offset(cx, cy + rwyLen / 2f - 10.dp.toPx()),
        strokeWidth = 1.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
      )
    }

    // Runway designator badge
    val desRad = (animRwyHdg - 90.0) * PI / 180.0
    val desM = textMeasurer.measure(
      runwayDesignator,
      TextStyle(color = palette.textPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
    )
    drawRoundRect(
      color = palette.panelSurface.copy(alpha = 0.92f),
      topLeft = Offset(cx + radius * 0.8f * cos(desRad).toFloat() - desM.size.width / 2f - 3.dp.toPx(), cy + radius * 0.8f * sin(desRad).toFloat() - desM.size.height / 2f - 1.dp.toPx()),
      size = Size(desM.size.width + 6.dp.toPx(), desM.size.height + 2.dp.toPx()),
      cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
    )
    drawText(
      desM,
      topLeft = Offset(cx + radius * 0.8f * cos(desRad).toFloat() - desM.size.width / 2f, cy + radius * 0.8f * sin(desRad).toFloat() - desM.size.height / 2f),
    )

    // Wind Vector + Orthogonal Component Legs
    if (windSpeedKt > 0.4) {
      val windRad = (animWindDir - 90.0) * PI / 180.0
      val arrowLen = (radius * (windSpeedKt / scaleMax)).toFloat().coerceIn(radius * 0.25f, radius * 0.94f)
      val wx = cx + (cos(windRad) * arrowLen).toFloat()
      val wy = cy + (sin(windRad) * arrowLen).toFloat()

      if (gustKt != null && gustKt > windSpeedKt) {
        val gR = (radius * (gustKt / scaleMax)).toFloat().coerceIn(arrowLen + 4f, radius * 0.97f)
        drawCircle(
          color = palette.metarAmber.copy(alpha = 0.55f),
          radius = gR,
          center = Offset(cx, cy),
          style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
        )
      }

      val relRad = (animWindDir - animRwyHdg) * PI / 180.0
      val hwLen = arrowLen * cos(relRad).toFloat()
      val rwyAxisRad = (animRwyHdg - 90.0) * PI / 180.0
      val hx = cx + hwLen * cos(rwyAxisRad).toFloat()
      val hy = cy + hwLen * sin(rwyAxisRad).toFloat()

      drawLine(
        color = if (isTailwind) palette.tailwindNegative else palette.headwindPositive,
        start = Offset(cx, cy),
        end = Offset(hx, hy),
        strokeWidth = 2.2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
      )
      drawLine(
        color = if (isExceeded) palette.tailwindNegative else Color(0xFF0284C7),
        start = Offset(hx, hy),
        end = Offset(wx, wy),
        strokeWidth = 2.2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
      )

      val vecColor = if (isExceeded) palette.tailwindNegative else palette.windArrow
      drawLine(
        color = vecColor,
        start = Offset(wx, wy),
        end = Offset(cx, cy),
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawCircle(color = vecColor, radius = 4.5.dp.toPx(), center = Offset(wx, wy))

      val headAngle = atan2((cy - wy).toDouble(), (cx - wx).toDouble())
      val headLen = 10.dp.toPx()
      val headPath = Path().apply {
        moveTo(cx, cy)
        lineTo((cx - headLen * cos(headAngle - Math.PI / 6)).toFloat(), (cy - headLen * sin(headAngle - Math.PI / 6)).toFloat())
        lineTo((cx - headLen * cos(headAngle + Math.PI / 6)).toFloat(), (cy - headLen * sin(headAngle + Math.PI / 6)).toFloat())
        close()
      }
      drawPath(headPath, color = vecColor)
    }

    drawCircle(color = palette.textPrimary, radius = 3.dp.toPx(), center = Offset(cx, cy))

    // Left/right telemetry corner labels so canvas uses full width harmoniously
    val leftTag = textMeasurer.measure(
      "${LocalizationManager.pick(language, "ВПП", "RWY", "UGZ")} ${String.format(Locale.US, "%03d°", runwayHeadingDeg)}",
      TextStyle(color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
    )
    drawText(leftTag, topLeft = Offset(4.dp.toPx(), 4.dp.toPx()))

    val rightTxt = "${LocalizationManager.pick(language, "Ветер", "Wind", "Şemal")} ${String.format(Locale.US, "%03d°", windDirDeg)} / ${windSpeedKt.roundToInt()}kt"
    val rightTag = textMeasurer.measure(
      rightTxt,
      TextStyle(color = palette.metarAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
    )
    drawText(rightTag, topLeft = Offset(size.width - rightTag.size.width - 4.dp.toPx(), 4.dp.toPx()))
  }
}
