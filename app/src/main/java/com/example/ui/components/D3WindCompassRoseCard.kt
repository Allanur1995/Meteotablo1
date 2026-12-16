package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AviationWeatherParser
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CockpitThemeMode
import com.example.model.RunwayCalculation
import com.example.model.WeatherAlertConfig
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Interactive vector wind & crosswind compass rose card rendered natively in Jetpack Compose
 * so it never blanks out on scroll or hardware-accelerated layers, complete with N/E/S/W ticks,
 * safe/exceedance crosswind corridor, runway designators, gust ring, and orthogonal vector legs.
 */
@Composable
fun D3WindCompassRoseCard(
  station: AirportStation,
  primaryCalc: RunwayCalculation,
  reciprocalCalc: RunwayCalculation,
  wind: WindData,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  themeMode: CockpitThemeMode,
  onToggleWindUnit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current

  val components = remember(primaryCalc.designator, primaryCalc.headingDeg, wind) {
    AviationWeatherParser.calculateRunwayComponents(
      designator = primaryCalc.designator,
      runwayHeadingDeg = primaryCalc.headingDeg,
      wind = wind,
      frictionCoeff = primaryCalc.frictionCoeff,
      rvrMeters = primaryCalc.rvrMeters,
    )
  }
  val signedHeadwindKt = components.headwindKt
  val isTailwind = signedHeadwindKt < -0.049
  val gustCrosswindKt = if (wind.gustKt != null && wind.speedKt > 0) {
    components.crosswindKt * (wind.gustKt.toDouble() / wind.speedKt.toDouble())
  } else {
    null
  }
  val signedCrosswindKt = if (!wind.isCalm && !wind.isVariable && wind.directionDeg != null) {
    wind.speedKt * sin((wind.directionDeg - primaryCalc.headingDeg) * PI / 180.0)
  } else {
    0.0
  }
  val limitKt = if (alertConfig.crosswindWarningEnabled) alertConfig.maxCrosswindKt else null
  val activeCrossKt = gustCrosswindKt ?: components.crosswindKt
  val crosswindExceeded = limitKt != null && activeCrossKt > limitKt + 0.05

  val speedDisp = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)
  val gustDisp = wind.gustKt?.let { UnitConverter.formatWindSpeedValue(it, windUnit) }
  val unitLabel = windUnit.localizedLabel(lang)
  val headDisp = UnitConverter.convertWindFromKnots(abs(signedHeadwindKt), windUnit)
  val crossDisp = UnitConverter.convertWindFromKnots(components.crosswindKt, windUnit)
  val limitDisp = limitKt?.let { UnitConverter.convertWindFromKnots(it.toDouble(), windUnit) }

  val sideText = when {
    wind.isCalm -> ""
    wind.isVariable -> "(VRB)"
    signedCrosswindKt > 0.35 -> tr("справа", "right", "sagdan")
    signedCrosswindKt < -0.35 -> tr("слева", "left", "çepden")
    else -> tr("по оси", "axis", "ok boýunça")
  }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = androidx.compose.foundation.BorderStroke(
      width = if (crosswindExceeded) 1.5.dp else 1.dp,
      color = if (crosswindExceeded) palette.tailwindNegative else palette.border,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("d3_wind_compass_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      // Header Row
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
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(32.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(palette.metarAmber.copy(alpha = 0.14f)),
          ) {
            Icon(
              imageVector = Icons.Filled.Explore,
              contentDescription = tr("Роза ветров", "Wind vector compass", "Şemal kompasy"),
              tint = palette.metarAmber,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = tr(
                "РОЗА ВЕТРОВ И ВЕКТОР ВПП",
                "WIND VECTOR & RUNWAY ROSE",
                "ŞEMAL WEKTORY WE UGZ KOMPASY",
              ),
              color = palette.textPrimary,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
            )
            val windDesc = when {
              wind.isCalm -> tr("Штиль", "Calm", "Asuda")
              wind.isVariable -> "VRB $speedDisp $unitLabel"
              wind.directionDeg != null -> "${String.format(Locale.US, "%03d°", wind.directionDeg)} · $speedDisp${if (gustDisp != null) "G$gustDisp" else ""} $unitLabel"
              else -> "--"
            }
            Text(
              text = "${station.icao} · ${tr("ВПП", "RWY", "UGZ")} ${primaryCalc.designator} (${String.format(Locale.US, "%03d°", primaryCalc.headingDeg)}) · $windDesc",
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
              maxLines = 1,
            )
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 36.dp)
            .testTag("d3_wind_rose_unit_toggle")
            .clip(RoundedCornerShape(8.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onToggleWindUnit)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = unitLabel,
            color = palette.metarAmber,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Rich Native Aviation Vector Rose Canvas (zero WebView white-box artifacts)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(236.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            Brush.radialGradient(
              colors = listOf(
                palette.fieldBackground,
                palette.secondaryFieldBackground,
              ),
            ),
          )
          .border(1.dp, palette.border, RoundedCornerShape(10.dp))
          .testTag("d3_wind_rose_webview_container"),
      ) {
        NativeAviationWindRoseCanvas(
          primaryDesignator = primaryCalc.designator,
          reciprocalDesignator = reciprocalCalc.designator,
          runwayHeadingDeg = primaryCalc.headingDeg,
          wind = wind,
          windUnit = windUnit,
          maxCrosswindKt = limitKt ?: alertConfig.maxCrosswindKt,
          crosswindExceeded = crosswindExceeded,
          isTailwind = isTailwind,
          language = lang,
          modifier = Modifier
            .fillMaxSize()
            .testTag("d3_wind_rose_canvas_fallback"),
        )
      }

      // Component KPI Readout Row
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val longColor = if (isTailwind) palette.tailwindNegative else palette.headwindPositive
        Column(
          modifier = Modifier
            .weight(1f)
            .semantics(mergeDescendants = true) {}
            .testTag("d3_wind_headwind_kpi")
            .clip(RoundedCornerShape(10.dp))
            .background(longColor.copy(alpha = 0.10f))
            .border(1.dp, longColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Text(
            text = if (isTailwind) tr("ПОПУТНЫЙ", "TAILWIND", "ARKA ŞEMAL") else tr("ВСТРЕЧНЫЙ", "HEADWIND", "GARŞY ŞEMAL"),
            color = longColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${String.format(Locale.US, "%.1f", headDisp)} $unitLabel",
            color = longColor,
            fontSize = 15.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
          )
        }

        val xwColor = if (crosswindExceeded) palette.tailwindNegative else Color(0xFF0284C7)
        Column(
          modifier = Modifier
            .weight(1f)
            .semantics(mergeDescendants = true) {}
            .testTag("d3_wind_crosswind_kpi")
            .clip(RoundedCornerShape(10.dp))
            .background(xwColor.copy(alpha = if (crosswindExceeded) 0.14f else 0.10f))
            .border(1.dp, xwColor.copy(alpha = 0.50f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Text(
            text = "${tr("БОКОВОЙ", "CROSSWIND", "GAPDAL")} ${if (sideText.isNotBlank()) "($sideText)" else ""}",
            color = xwColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (crosswindExceeded) {
              Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = tr("Превышение бокового ветра", "Crosswind exceeded", "Gapdal şemal çäkden geçdi"),
                tint = palette.tailwindNegative,
                modifier = Modifier.size(14.dp),
              )
            }
            Text(
              text = buildString {
                append(String.format(Locale.US, "%.1f %s", crossDisp, unitLabel))
                if (limitDisp != null) {
                  append(String.format(Locale.US, " / %.0f", limitDisp))
                }
              },
              color = xwColor,
              fontSize = 15.sp,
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
internal fun NativeAviationWindRoseCanvas(
  primaryDesignator: String,
  reciprocalDesignator: String,
  runwayHeadingDeg: Int,
  wind: WindData,
  windUnit: WindSpeedUnit,
  maxCrosswindKt: Int,
  crosswindExceeded: Boolean,
  isTailwind: Boolean,
  language: AppLanguage,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val textMeasurer = rememberTextMeasurer()

  val animHeading by animateFloatAsState(
    targetValue = runwayHeadingDeg.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "roseRwyHdg",
  )
  val animWindDir by animateFloatAsState(
    targetValue = (wind.directionDeg ?: 0).toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "roseWindDir",
  )

  val nLabel = if (language == AppLanguage.RU) "С" else "N"
  val eLabel = if (language == AppLanguage.RU) "В" else "E"
  val sLabel = if (language == AppLanguage.RU) "Ю" else "S"
  val wLabel = if (language == AppLanguage.RU) "З" else "W"

  Canvas(modifier = modifier.padding(8.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = max(46f, min(size.width, size.height) * 0.41f)
    val speedMax = max(wind.speedKt, wind.gustKt ?: wind.speedKt).coerceAtLeast(10)
    val scaleMaxKt = (ceil((speedMax + 6) / 10.0) * 10.0).coerceIn(20.0, 60.0).toFloat()

    // 1. Safe corridor vs exceedance tint inside compass circle
    val circleClip = Path().apply {
      addOval(androidx.compose.ui.geometry.Rect(cx - outerR, cy - outerR, cx + outerR, cy + outerR))
    }
    clipPath(circleClip) {
      drawCircle(color = palette.fieldBackground, radius = outerR, center = Offset(cx, cy))
      val limitRatio = (maxCrosswindKt.toFloat() / scaleMaxKt).coerceIn(0.12f, 1.0f)
      if (limitRatio < 0.99f) {
        drawCircle(
          color = palette.tailwindNegative.copy(alpha = 0.08f),
          radius = outerR,
          center = Offset(cx, cy),
        )
        rotate(degrees = animHeading, pivot = Offset(cx, cy)) {
          val halfW = outerR * limitRatio
          drawRect(
            color = palette.fieldBackground,
            topLeft = Offset(cx - halfW, cy - outerR * 1.1f),
            size = Size(halfW * 2f, outerR * 2.2f),
          )
          drawLine(
            color = palette.tailwindNegative.copy(alpha = 0.45f),
            start = Offset(cx - halfW, cy - outerR),
            end = Offset(cx - halfW, cy + outerR),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
          )
          drawLine(
            color = palette.tailwindNegative.copy(alpha = 0.45f),
            start = Offset(cx + halfW, cy - outerR),
            end = Offset(cx + halfW, cy + outerR),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
          )
        }
      }
    }

    // 2. Speed scale rings + outer rim
    drawCircle(
      color = palette.compassStroke,
      radius = outerR,
      center = Offset(cx, cy),
      style = Stroke(width = 2.dp.toPx()),
    )
    listOf(0.35f, 0.68f).forEach { frac ->
      drawCircle(
        color = palette.compassStroke.copy(alpha = 0.38f),
        radius = outerR * frac,
        center = Offset(cx, cy),
        style = Stroke(
          width = 1.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
        ),
      )
    }

    // 3. Degree ticks (every 10° / 30° / 90°)
    for (deg in 0 until 360 step 10) {
      val rad = (deg - 90.0) * PI / 180.0
      val len = when {
        deg % 90 == 0 -> 10.dp.toPx()
        deg % 30 == 0 -> 6.dp.toPx()
        else -> 3.dp.toPx()
      }
      drawLine(
        color = if (deg % 90 == 0) palette.metarAmber else palette.compassStroke.copy(alpha = 0.7f),
        start = Offset(cx + (outerR - len) * cos(rad).toFloat(), cy + (outerR - len) * sin(rad).toFloat()),
        end = Offset(cx + outerR * cos(rad).toFloat(), cy + outerR * sin(rad).toFloat()),
        strokeWidth = if (deg % 90 == 0) 2.2.dp.toPx() else if (deg % 30 == 0) 1.4.dp.toPx() else 0.9.dp.toPx(),
      )
    }

    // 4. Cardinal labels N / E / S / W
    val cardinalStyle = TextStyle(
      color = palette.metarAmber,
      fontSize = 11.sp,
      fontWeight = FontWeight.ExtraBold,
      fontFamily = FontFamily.Monospace,
    )
    listOf(
      Triple(nLabel, 0.0, outerR + 9.dp.toPx()),
      Triple(eLabel, 90.0, outerR + 10.dp.toPx()),
      Triple(sLabel, 180.0, outerR + 9.dp.toPx()),
      Triple(wLabel, 270.0, outerR + 10.dp.toPx()),
    ).forEach { (lbl, deg, dist) ->
      val rad = (deg - 90.0) * PI / 180.0
      val measured = textMeasurer.measure(lbl, cardinalStyle)
      val tx = cx + dist * cos(rad).toFloat() - measured.size.width / 2f
      val ty = cy + dist * sin(rad).toFloat() - measured.size.height / 2f
      drawText(measured, topLeft = Offset(tx, ty))
    }

    // 5. Variable wind arc sector
    if (wind.isVariable && wind.variableFromDeg != null && wind.variableToDeg != null) {
      val span = ((wind.variableToDeg - wind.variableFromDeg + 360) % 360).toFloat().coerceAtLeast(25f)
      drawArc(
        color = palette.metarAmber.copy(alpha = 0.22f),
        startAngle = (wind.variableFromDeg - 90).toFloat(),
        sweepAngle = span,
        useCenter = true,
        topLeft = Offset(cx - outerR * 0.85f, cy - outerR * 0.85f),
        size = Size(outerR * 1.7f, outerR * 1.7f),
      )
    }

    // 6. Rotated Runway Strip + Threshold Markings
    rotate(degrees = animHeading, pivot = Offset(cx, cy)) {
      val rwyLen = outerR * 1.48f
      val rwyW = max(14.dp.toPx(), outerR * 0.17f)
      drawRoundRect(
        color = palette.runwayFill,
        topLeft = Offset(cx - rwyW / 2f, cy - rwyLen / 2f),
        size = Size(rwyW, rwyLen),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      )
      drawRoundRect(
        color = palette.runwayStroke,
        topLeft = Offset(cx - rwyW / 2f, cy - rwyLen / 2f),
        size = Size(rwyW, rwyLen),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        style = Stroke(width = 1.6.dp.toPx()),
      )
      drawLine(
        color = palette.runwayStroke.copy(alpha = 0.78f),
        start = Offset(cx, cy - rwyLen / 2f + 14.dp.toPx()),
        end = Offset(cx, cy + rwyLen / 2f - 14.dp.toPx()),
        strokeWidth = 1.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
      )
    }

    // Runway Designator Pills at real-world aviation thresholds (approach end = heading + 90°)
    listOf(
      Triple(primaryDesignator, animHeading + 90.0, true),
      Triple(reciprocalDesignator, animHeading - 90.0, false),
    ).forEach { (des, deg, isActiveEnd) ->
      val rad = deg * PI / 180.0
      val px = cx + (outerR * 0.83f) * cos(rad).toFloat()
      val py = cy + (outerR * 0.83f) * sin(rad).toFloat()
      val rwyTextStyle = TextStyle(
        color = if (isActiveEnd) palette.accentCyan else palette.textSecondary,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
      )
      val m = textMeasurer.measure(des, rwyTextStyle)
      drawRoundRect(
        color = palette.panelSurface.copy(alpha = 0.94f),
        topLeft = Offset(px - m.size.width / 2f - 4.dp.toPx(), py - m.size.height / 2f - 1.dp.toPx()),
        size = Size(m.size.width + 8.dp.toPx(), m.size.height + 2.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      )
      if (isActiveEnd) {
        drawRoundRect(
          color = palette.accentCyan,
          topLeft = Offset(px - m.size.width / 2f - 4.dp.toPx(), py - m.size.height / 2f - 1.dp.toPx()),
          size = Size(m.size.width + 8.dp.toPx(), m.size.height + 2.dp.toPx()),
          cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
          style = Stroke(width = 1.dp.toPx()),
        )
      }
      drawText(m, topLeft = Offset(px - m.size.width / 2f, py - m.size.height / 2f))
    }

    // 7. Wind vector arrow + gust ring + orthogonal component legs
    if (!wind.isCalm && wind.directionDeg != null && wind.speedKt > 0) {
      val vecR = (wind.speedKt / scaleMaxKt * outerR).coerceIn(outerR * 0.24f, outerR * 0.92f)
      val windRad = (animWindDir - 90.0) * PI / 180.0
      val wx = cx + vecR * cos(windRad).toFloat()
      val wy = cy + vecR * sin(windRad).toFloat()

      if (wind.gustKt != null && wind.gustKt > wind.speedKt) {
        val gustR = (wind.gustKt / scaleMaxKt * outerR).coerceIn(vecR + 4f, outerR * 0.97f)
        drawCircle(
          color = palette.metarAmber.copy(alpha = 0.55f),
          radius = gustR,
          center = Offset(cx, cy),
          style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
        )
      }

      // Orthogonal projections onto runway axis
      val relAngleRad = ((animWindDir - animHeading) * PI / 180.0)
      val headProjLen = vecR * cos(relAngleRad).toFloat()
      val rwyAxisRad = (animHeading - 90.0) * PI / 180.0
      val hx = cx + headProjLen * cos(rwyAxisRad).toFloat()
      val hy = cy + headProjLen * sin(rwyAxisRad).toFloat()

      // Headwind/Tailwind leg
      drawLine(
        color = if (isTailwind) palette.tailwindNegative else palette.headwindPositive,
        start = Offset(cx, cy),
        end = Offset(hx, hy),
        strokeWidth = 2.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
      )
      // Crosswind leg
      drawLine(
        color = if (crosswindExceeded) palette.tailwindNegative else Color(0xFF0284C7),
        start = Offset(hx, hy),
        end = Offset(wx, wy),
        strokeWidth = 2.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
      )

      val arrowColor = if (crosswindExceeded) palette.tailwindNegative else palette.windArrow
      drawLine(
        color = arrowColor,
        start = Offset(wx, wy),
        end = Offset(cx, cy),
        strokeWidth = 3.6.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawCircle(color = arrowColor, radius = 5.dp.toPx(), center = Offset(wx, wy))

      val tipAngle = atan2((cy - wy).toDouble(), (cx - wx).toDouble())
      val headLen = 11.dp.toPx()
      val headPath = Path().apply {
        moveTo(cx, cy)
        lineTo(cx - headLen * cos(tipAngle - 0.42).toFloat(), cy - headLen * sin(tipAngle - 0.42).toFloat())
        lineTo(cx - headLen * cos(tipAngle + 0.42).toFloat(), cy - headLen * sin(tipAngle + 0.42).toFloat())
        close()
      }
      drawPath(headPath, color = arrowColor)
    }

    // Center hub + corner scale pill
    drawCircle(color = palette.textPrimary, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
    val maxDisp = UnitConverter.convertWindFromKnots(scaleMaxKt.toDouble(), windUnit).toInt()
    val scaleBadge = "MAX ${maxDisp} ${windUnit.localizedLabel(language)}"
    val scaleMeasured = textMeasurer.measure(
      scaleBadge,
      TextStyle(color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace),
    )
    drawText(scaleMeasured, topLeft = Offset(6.dp.toPx(), size.height - scaleMeasured.size.height - 2.dp.toPx()))
  }
}
