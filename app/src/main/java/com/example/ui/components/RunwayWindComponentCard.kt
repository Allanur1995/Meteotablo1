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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class RunwayWindComponents(
  val runwayHeadingDeg: Int,
  val headwindKt: Double,
  val crosswindKt: Double,
  val signedCrosswindKt: Double,
  val gustHeadwindKt: Double?,
  val gustCrosswindKt: Double?,
  val relativeAngleDeg: Int?,
  val isVariable: Boolean,
  val isCalm: Boolean,
) {
  val isTailwind: Boolean get() = headwindKt < -0.05
  val tailwindKt: Double get() = if (headwindKt < 0.0) abs(headwindKt) else 0.0
}

fun normalizeRunwayHeading(headingDeg: Int): Int {
  val mod = ((headingDeg % 360) + 360) % 360
  return if (mod == 0) 360 else mod
}

fun calculateRunwayWindComponents(
  runwayHeadingDeg: Int,
  wind: WindData,
): RunwayWindComponents {
  val normalizedHdg = normalizeRunwayHeading(runwayHeadingDeg)
  if (wind.isCalm || wind.speedKt == 0) {
    return RunwayWindComponents(
      runwayHeadingDeg = normalizedHdg,
      headwindKt = 0.0,
      crosswindKt = 0.0,
      signedCrosswindKt = 0.0,
      gustHeadwindKt = null,
      gustCrosswindKt = null,
      relativeAngleDeg = 0,
      isVariable = false,
      isCalm = true,
    )
  }

  val windDir = wind.directionDeg
  if (wind.isVariable || windDir == null) {
    return RunwayWindComponents(
      runwayHeadingDeg = normalizedHdg,
      headwindKt = 0.0,
      crosswindKt = wind.speedKt.toDouble(),
      signedCrosswindKt = wind.speedKt.toDouble(),
      gustHeadwindKt = null,
      gustCrosswindKt = wind.gustKt?.toDouble(),
      relativeAngleDeg = null,
      isVariable = true,
      isCalm = false,
    )
  }

  val signedDelta = (((windDir - normalizedHdg) % 360) + 540) % 360 - 180
  val diffRad = signedDelta * PI / 180.0
  val cosA = cos(diffRad)
  val sinA = sin(diffRad)

  val headKt = wind.speedKt * cosA
  val signedCrossKt = wind.speedKt * sinA
  val gustHeadKt = wind.gustKt?.let { it * cosA }
  val gustCrossKt = wind.gustKt?.let { abs(it * sinA) }

  return RunwayWindComponents(
    runwayHeadingDeg = normalizedHdg,
    headwindKt = headKt,
    crosswindKt = abs(signedCrossKt),
    signedCrosswindKt = signedCrossKt,
    gustHeadwindKt = gustHeadKt,
    gustCrosswindKt = gustCrossKt,
    relativeAngleDeg = signedDelta,
    isVariable = false,
    isCalm = false,
  )
}

/**
 * Graphical Canvas visualizer showing runway orientation relative to the live wind vector,
 * orthogonal headwind/tailwind & crosswind decomposition vectors, and aircraft crosswind
 * threshold warnings.
 */
@Composable
fun RunwayOrientationWindVisualizer(
  runwayHeadingDeg: Int,
  wind: WindData,
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  runwayDesignator: String? = null,
  maxCrosswindKt: Int? = null,
  aircraftLabel: String? = null,
  onToggleUnit: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val textMeasurer = rememberTextMeasurer()
  val components = remember(runwayHeadingDeg, wind) {
    calculateRunwayWindComponents(runwayHeadingDeg = runwayHeadingDeg, wind = wind)
  }

  val animatedHeading by animateFloatAsState(
    targetValue = components.runwayHeadingDeg.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "orientationRwyHeading",
  )
  val animatedWindDir by animateFloatAsState(
    targetValue = (wind.directionDeg ?: 0).toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "orientationWindDir",
  )

  val limitExceeded = maxCrosswindKt != null && (
    components.crosswindKt > maxCrosswindKt + 0.05 ||
      (components.gustCrosswindKt != null && components.gustCrosswindKt > maxCrosswindKt + 0.05)
    )

  val crossValDisp = UnitConverter.convertWindFromKnots(components.crosswindKt, windUnit)
  val limitValDisp = maxCrosswindKt?.let { UnitConverter.convertWindFromKnots(it.toDouble(), windUnit) }
  val headingText = runwayDesignator?.let {
    String.format(Locale.US, tr("ВПП %s (%03d°)", "RWY %s (%03d°)"), it, components.runwayHeadingDeg)
  } ?: String.format(Locale.US, tr("Курс ВПП %03d°", "RWY HDG %03d°"), components.runwayHeadingDeg)

  val relAngleText = when {
    components.isCalm -> tr("Штиль", "Calm")
    components.isVariable -> tr("Переменный (VRB)", "Variable (VRB)")
    components.relativeAngleDeg != null -> {
      val deg = components.relativeAngleDeg
      when {
        deg > 0 -> tr("Ветер справа +${deg}°", "Wind from right +${deg}°")
        deg < 0 -> tr("Ветер слева ${deg}°", "Wind from left ${deg}°")
        else -> tr("Строго встречный 0°", "Direct headwind 0°")
      }
    }
    else -> "--"
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .clipToBounds()
      .testTag("runway_orientation_visualizer")
      .background(palette.fieldBackground, RoundedCornerShape(4.dp))
      .border(
        width = if (limitExceeded) 1.5.dp else 1.dp,
        color = if (limitExceeded) palette.tailwindNegative else palette.borderStrong,
        shape = RoundedCornerShape(4.dp),
      )
      .padding(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tr("ОРИЕНТАЦИЯ ВПП И ВЕТЕР · $headingText", "RUNWAY ORIENTATION & WIND · $headingText"),
          color = palette.textPrimary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          text = buildString {
            append(relAngleText)
            if (maxCrosswindKt != null && limitValDisp != null) {
              val ac = aircraftLabel?.takeIf { it.isNotBlank() } ?: tr("ВС", "AC")
              append(String.format(Locale.US, tr(" · Лимит %s: %.0f %s", " · Limit %s: %.0f %s"), ac, limitValDisp, windUnit.label))
            }
          },
          color = if (limitExceeded) palette.tailwindNegative else palette.textSecondary,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = if (limitExceeded) FontWeight.Bold else FontWeight.Medium,
        )
      }
      if (onToggleUnit != null) {
        Text(
          text = windUnit.label,
          color = palette.metarAmber,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(palette.secondaryFieldBackground)
            .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
            .clickable(onClick = onToggleUnit)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        )
      }
    }

    val crosswindWord = tr("боковой ветер", "crosswind")
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .widthIn(min = 180.dp, max = 260.dp)
          .fillMaxWidth()
          .heightIn(max = 260.dp)
          .aspectRatio(1.06f)
          .clip(RoundedCornerShape(4.dp))
          .clipToBounds()
          .background(palette.panelSurface)
          .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
          .semantics {
            contentDescription = "$headingText, $relAngleText, $crosswindWord ${String.format(Locale.US, "%.1f", crossValDisp)} ${windUnit.label}"
          },
      ) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .clipToBounds()
          .padding(12.dp)
          .testTag("runway_orientation_canvas"),
      ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = (minOf(size.width, size.height) * 0.35f).coerceAtLeast(1f)

        // Compass backdrop & radial rings
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(palette.secondaryFieldBackground, palette.panelSurface),
            center = Offset(cx, cy),
            radius = radius,
          ),
          radius = radius,
          center = Offset(cx, cy),
        )
        drawCircle(
          color = if (limitExceeded) palette.tailwindNegative.copy(alpha = 0.85f) else palette.compassStroke,
          radius = radius,
          center = Offset(cx, cy),
          style = Stroke(width = 1.5.dp.toPx()),
        )

        // Draw crosswind limit ring scaled against 45 kt
        if (maxCrosswindKt != null) {
          val limitRatio = (maxCrosswindKt.toFloat() / 45f).coerceIn(0.18f, 0.92f)
          drawCircle(
            color = if (limitExceeded) palette.tailwindNegative.copy(alpha = 0.65f) else palette.metarAmber.copy(alpha = 0.45f),
            radius = radius * limitRatio,
            center = Offset(cx, cy),
            style = Stroke(
              width = 1.2.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
            ),
          )
        }

        // Compass 30° ticks & cardinal letters
        for (deg in 0 until 360 step 30) {
          val rad = (deg - 90.0) * PI / 180.0
          val cosA = cos(rad).toFloat()
          val sinA = sin(rad).toFloat()
          drawLine(
            color = palette.compassStroke.copy(alpha = 0.75f),
            start = Offset(cx + (radius - 4.dp.toPx()) * cosA, cy + (radius - 4.dp.toPx()) * sinA),
            end = Offset(cx + (radius + 3.dp.toPx()) * cosA, cy + (radius + 3.dp.toPx()) * sinA),
            strokeWidth = 1.1.dp.toPx(),
          )
          val lbl = when (deg) {
            0 -> "N"
            90 -> "E"
            180 -> "S"
            270 -> "W"
            else -> String.format(Locale.US, "%02d", deg / 10)
          }
          val measured = textMeasurer.measure(
            text = lbl,
            style = TextStyle(
              color = if (deg % 90 == 0) palette.metarAmber else palette.textSecondary,
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
            ),
          )
          val lr = (radius + 10.5.dp.toPx()).coerceAtMost(minOf(cx, cy) - measured.size.height * 0.55f)
          drawText(
            measured,
            topLeft = Offset(cx + lr * cosA - measured.size.width / 2f, cy + lr * sinA - measured.size.height / 2f),
          )
        }

        // Oriented Runway Strip
        rotate(degrees = animatedHeading, pivot = Offset(cx, cy)) {
          val rw = radius * 0.22f
          val rl = radius * 1.66f
          val left = cx - rw / 2f
          val top = cy - rl / 2f
          drawRect(
            color = palette.runwayFill,
            topLeft = Offset(left, top),
            size = Size(rw, rl),
          )
          drawRect(
            color = palette.runwayStroke,
            topLeft = Offset(left, top),
            size = Size(rw, rl),
            style = Stroke(width = 1.3.dp.toPx()),
          )
          drawLine(
            color = palette.textPrimary.copy(alpha = 0.65f),
            start = Offset(cx, top + 6.dp.toPx()),
            end = Offset(cx, top + rl - 6.dp.toPx()),
            strokeWidth = 1.1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
          )
          // Runway heading triangle pointing toward runway departure end (up in rotated space)
          val dirHead = Path().apply {
            moveTo(cx, top + 4.dp.toPx())
            lineTo(cx - 4.5.dp.toPx(), top + 12.dp.toPx())
            lineTo(cx + 4.5.dp.toPx(), top + 12.dp.toPx())
            close()
          }
          drawPath(dirHead, color = palette.headwindPositive)
        }

        // Wind Vector & Orthogonal Headwind / Crosswind Components
        if (!wind.isCalm && !wind.isVariable && wind.directionDeg != null) {
          val speedScale = (wind.speedKt.toFloat() / 40f).coerceIn(0.28f, 0.92f)
          val windOriginDist = radius * speedScale
          val windRad = (animatedWindDir - 90.0) * PI / 180.0
          val ox = cx + windOriginDist * cos(windRad).toFloat()
          val oy = cy + windOriginDist * sin(windRad).toFloat()

          val rwyRad = (animatedHeading - 90.0) * PI / 180.0
          val ux = cos(rwyRad).toFloat()
          val uy = sin(rwyRad).toFloat()
          val dot = (ox - cx) * ux + (oy - cy) * uy
          val projX = cx + dot * ux
          val projY = cy + dot * uy

          // Longitudinal component line (headwind green / tailwind red)
          val headColor = if (components.isTailwind) palette.tailwindNegative else palette.headwindPositive
          drawLine(
            color = headColor,
            start = Offset(cx, cy),
            end = Offset(projX, projY),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
          )

          // Crosswind component dashed vector from runway projection to wind vector tip
          val xwColor = if (limitExceeded) palette.tailwindNegative else palette.metarAmber
          drawLine(
            color = xwColor,
            start = Offset(projX, projY),
            end = Offset(ox, oy),
            strokeWidth = 2.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f),
          )

          // Main incoming wind arrow pointing inward toward aircraft/runway center
          val arrowColor = if (limitExceeded) palette.tailwindNegative else palette.windArrow
          rotate(degrees = animatedWindDir, pivot = Offset(cx, cy)) {
            val outerY = cy - radius * 0.92f
            val innerY = cy - radius * 0.36f
            drawLine(
              color = arrowColor,
              start = Offset(cx, outerY),
              end = Offset(cx, innerY - 6.dp.toPx()),
              strokeWidth = 3.2.dp.toPx(),
              cap = StrokeCap.Round,
            )
            val head = Path().apply {
              moveTo(cx, innerY)
              lineTo(cx - 5.5.dp.toPx(), innerY - 9.dp.toPx())
              lineTo(cx + 5.5.dp.toPx(), innerY - 9.dp.toPx())
              close()
            }
            drawPath(head, color = arrowColor)
          }
        }
      }
      }
    }

    if (limitExceeded && maxCrosswindKt != null && limitValDisp != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("visualizer_crosswind_warning")
          .semantics(mergeDescendants = true) {}
          .background(palette.tailwindNegative.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
          .border(1.dp, palette.tailwindNegative, RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Warning,
          contentDescription = tr("Превышение ограничения бокового ветра", "Crosswind limit exceeded"),
          tint = palette.tailwindNegative,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = String.format(
            Locale.US,
            tr(
              "ПРЕВЫШЕНИЕ БОКОВОГО ВЕТРА (%s): %.1f %s > лимита %.0f %s",
              "CROSSWIND EXCEEDED (%s): %.1f %s > limit %.0f %s",
            ),
            aircraftLabel?.takeIf { it.isNotBlank() } ?: tr("ВС", "AC"),
            crossValDisp,
            windUnit.label,
            limitValDisp,
            windUnit.label,
          ),
          color = palette.tailwindNegative,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }
  }
}

/**
 * Reusable Composable that calculates and displays crosswind and headwind/tailwind
 * components for a given runway heading based on the current METAR wind speed and direction.
 */
@Composable
fun RunwayWindComponentsDisplay(
  runwayHeadingDeg: Int,
  wind: WindData,
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  runwayLabel: String? = null,
  maxCrosswindKt: Int? = null,
  onToggleUnit: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val components = remember(runwayHeadingDeg, wind) {
    calculateRunwayWindComponents(runwayHeadingDeg = runwayHeadingDeg, wind = wind)
  }

  val headVal = UnitConverter.convertWindFromKnots(abs(components.headwindKt), windUnit)
  val crossVal = UnitConverter.convertWindFromKnots(components.crosswindKt, windUnit)
  val gustHeadVal = components.gustHeadwindKt?.let { UnitConverter.convertWindFromKnots(abs(it), windUnit) }
  val gustCrossVal = components.gustCrosswindKt?.let { UnitConverter.convertWindFromKnots(it, windUnit) }

  val headTitle = when {
    components.isCalm -> tr("Штиль", "Calm")
    components.isVariable -> tr("Продольн. (VRB)", "Longit. (VRB)")
    components.isTailwind -> tr("Попутный (Tailwind)", "Tailwind")
    else -> tr("Встречный (Headwind)", "Headwind")
  }
  val headColor = when {
    components.isCalm || components.isVariable -> palette.textSecondary
    components.isTailwind -> palette.tailwindNegative
    else -> palette.headwindPositive
  }
  val crossSide = when {
    components.isCalm -> ""
    components.isVariable -> tr(" (макс.)", " (max)")
    components.signedCrosswindKt > 0.35 -> tr(" · справа", " · right")
    components.signedCrosswindKt < -0.35 -> tr(" · слева", " · left")
    else -> tr(" · по оси", " · on axis")
  }
  val limitExceeded = maxCrosswindKt != null && (
    components.crosswindKt > maxCrosswindKt + 0.05 ||
      (components.gustCrosswindKt != null && components.gustCrosswindKt > maxCrosswindKt + 0.05)
    )
  val crossWarningColor = when {
    limitExceeded || components.crosswindKt >= 20.0 -> palette.tailwindNegative
    components.crosswindKt >= 12.0 -> palette.metarAmber
    else -> palette.textPrimary
  }

  val metarWindStr = when {
    wind.isCalm -> "${tr("Штиль", "Calm")} 0 ${windUnit.label}"
    wind.isVariable -> "VRB ${UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)} ${windUnit.label}"
    wind.directionDeg != null -> {
      val spd = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)
      val gst = wind.gustKt?.let { " G${UnitConverter.formatWindSpeedValue(it, windUnit)}" }.orEmpty()
      String.format(Locale.US, "%03d° %d%s %s", wind.directionDeg, spd, gst, windUnit.label)
    }
    else -> "--"
  }
  val headingLabel = runwayLabel ?: String.format(Locale.US, tr("Курс %03d°", "HDG %03d°"), components.runwayHeadingDeg)

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .clipToBounds()
      .testTag("runway_wind_components_display")
      .background(palette.fieldBackground, RoundedCornerShape(4.dp))
      .border(1.dp, if (limitExceeded) palette.tailwindNegative else palette.border, RoundedCornerShape(4.dp))
      .padding(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Filled.Air,
          contentDescription = null,
          tint = palette.metarAmber,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = "$headingLabel · METAR $metarWindStr",
          color = palette.textPrimary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
      if (onToggleUnit != null) {
        Text(
          text = windUnit.label,
          color = palette.metarAmber,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(palette.secondaryFieldBackground)
            .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
            .clickable(onClick = onToggleUnit)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier
          .weight(1f)
          .semantics(mergeDescendants = true) {}
          .testTag("rwy_component_headwind_box")
          .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
          .border(1.dp, headColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Text(
          text = headTitle,
          color = palette.textSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
        )
        val sign = if (components.isTailwind) "-" else if (components.headwindKt > 0.05) "+" else ""
        val gustSuffix = gustHeadVal?.let { String.format(Locale.US, " (G%.1f)", it) }.orEmpty()
        Text(
          text = String.format(Locale.US, "%s%.1f %s%s", sign, headVal, windUnit.label, gustSuffix),
          color = headColor,
          fontSize = 13.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .semantics(mergeDescendants = true) {}
          .testTag("rwy_component_crosswind_box")
          .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
          .border(1.dp, crossWarningColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Text(
          text = "${tr("Боковой (Crosswind)", "Crosswind")}$crossSide",
          color = palette.textSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
        )
        val gustCrossSuffix = gustCrossVal?.let { String.format(Locale.US, " (G%.1f)", it) }.orEmpty()
        Text(
          text = String.format(Locale.US, "%.1f %s%s", crossVal, windUnit.label, gustCrossSuffix),
          color = crossWarningColor,
          fontSize = 13.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }
  }
}

@Composable
fun InteractiveRunwayHeadingWindCard(
  wind: WindData,
  defaultHeadingDeg: Int,
  windUnit: WindSpeedUnit,
  onToggleUnit: () -> Unit,
  maxCrosswindKt: Int? = null,
  aircraftLabel: String? = null,
  runwayDesignator: String? = null,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  var headingInput by remember { mutableStateOf(String.format(Locale.US, "%03d", normalizeRunwayHeading(defaultHeadingDeg))) }
  var useCustomWind by remember { mutableStateOf(false) }
  var windDirInput by remember {
    mutableStateOf(wind.directionDeg?.let { String.format(Locale.US, "%03d", normalizeRunwayHeading(it)) } ?: "270")
  }
  var windSpeedInput by remember {
    mutableStateOf(UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit).toString())
  }

  LaunchedEffect(defaultHeadingDeg) {
    headingInput = String.format(Locale.US, "%03d", normalizeRunwayHeading(defaultHeadingDeg))
  }

  LaunchedEffect(wind, windUnit, useCustomWind) {
    if (!useCustomWind) {
      windDirInput = wind.directionDeg?.let { String.format(Locale.US, "%03d", normalizeRunwayHeading(it)) } ?: "270"
      windSpeedInput = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit).toString()
    }
  }

  val activeHeading = headingInput.toIntOrNull()?.let { normalizeRunwayHeading(it) }
    ?: normalizeRunwayHeading(defaultHeadingDeg)

  val effectiveWind = remember(useCustomWind, windDirInput, windSpeedInput, wind, windUnit) {
    if (!useCustomWind) {
      wind
    } else {
      val parsedDir = windDirInput.toIntOrNull()?.let { normalizeRunwayHeading(it) }
        ?: (wind.directionDeg ?: 270)
      val parsedDispSpeed = windSpeedInput.trim().toDoubleOrNull()?.coerceIn(0.0, 200.0) ?: 0.0
      val speedKt = UnitConverter.convertWind(parsedDispSpeed, windUnit, WindSpeedUnit.KT).roundToInt()
      WindData(
        directionDeg = parsedDir,
        speedKt = speedKt,
        gustKt = null,
        speedMps = UnitConverter.convertKnotsToMps(speedKt.toDouble()),
        isVariable = false,
        isCalm = speedKt == 0,
      )
    }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .clipToBounds()
      .testTag("interactive_runway_heading_calculator")
      .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
      .border(1.dp, palette.border, RoundedCornerShape(4.dp))
      .padding(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = headingInput,
        onValueChange = { raw ->
          headingInput = raw.filter { it.isDigit() }.take(3)
        },
        label = { Text(tr("Курс ВПП (°)", "RWY HDG (°)"), fontSize = 10.5.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
          .width(120.dp)
          .testTag("custom_runway_heading_input"),
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.weight(1f),
      ) {
        OutlinedButton(
          onClick = {
            val next = normalizeRunwayHeading(activeHeading - 10)
            headingInput = String.format(Locale.US, "%03d", next)
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("custom_runway_heading_minus10"),
        ) {
          Text("-10°", fontSize = 11.sp, textAlign = TextAlign.Center)
        }
        OutlinedButton(
          onClick = {
            val next = normalizeRunwayHeading(activeHeading + 10)
            headingInput = String.format(Locale.US, "%03d", next)
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("custom_runway_heading_plus10"),
        ) {
          Text("+10°", fontSize = 11.sp, textAlign = TextAlign.Center)
        }
        OutlinedButton(
          onClick = {
            val rev = normalizeRunwayHeading(activeHeading + 180)
            headingInput = String.format(Locale.US, "%03d", rev)
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag("custom_runway_heading_flip"),
        ) {
          Icon(
            imageVector = Icons.Filled.SwapVert,
            contentDescription = tr("Обратный курс ВПП +180°", "Flip runway heading +180°"),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(2.dp))
          Text("180°", fontSize = 11.sp)
        }
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      OutlinedTextField(
        value = windDirInput,
        onValueChange = { raw ->
          useCustomWind = true
          windDirInput = raw.filter { it.isDigit() }.take(3)
        },
        label = { Text(tr("Напр. ветра (°)", "Wind Dir (°)"), fontSize = 10.5.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
          .weight(1f)
          .testTag("custom_wind_dir_input"),
      )
      OutlinedTextField(
        value = windSpeedInput,
        onValueChange = { raw ->
          useCustomWind = true
          windSpeedInput = raw.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(5)
        },
        label = { Text("${tr("Скор.", "Speed")} (${windUnit.label})", fontSize = 10.5.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .weight(1f)
          .testTag("custom_wind_speed_input"),
      )
      OutlinedButton(
        onClick = {
          useCustomWind = false
          windDirInput = wind.directionDeg?.let { String.format(Locale.US, "%03d", normalizeRunwayHeading(it)) } ?: "270"
          windSpeedInput = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit).toString()
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("custom_wind_reset_metar_button"),
      ) {
        Text(tr("Из METAR", "From METAR"), fontSize = 11.sp)
      }
    }

    RunwayWindComponentsDisplay(
      runwayHeadingDeg = activeHeading,
      wind = effectiveWind,
      windUnit = windUnit,
      runwayLabel = runwayDesignator?.let {
        String.format(Locale.US, tr("ВПП %s · %03d°", "RWY %s · %03d°", "UGZ %s · %03d°"), it, activeHeading)
      },
      maxCrosswindKt = maxCrosswindKt,
      onToggleUnit = onToggleUnit,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val sideBySideVisualizers = maxWidth >= 560.dp
      if (sideBySideVisualizers) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
          modifier = Modifier.fillMaxWidth(),
        ) {
          RunwayOrientationWindVisualizer(
            runwayHeadingDeg = activeHeading,
            wind = effectiveWind,
            windUnit = windUnit,
            maxCrosswindKt = maxCrosswindKt,
            aircraftLabel = aircraftLabel,
            onToggleUnit = onToggleUnit,
            modifier = Modifier.weight(1f),
          )
          WindRoseView(
            windDirectionDeg = effectiveWind.directionDeg,
            windSpeedKt = effectiveWind.speedKt,
            runwayHeadingDeg = activeHeading,
            gustSpeedKt = effectiveWind.gustKt,
            isVariable = effectiveWind.isVariable,
            isCalm = effectiveWind.isCalm,
            windUnit = windUnit,
            maxCrosswindKt = maxCrosswindKt,
            onToggleUnit = onToggleUnit,
            modifier = Modifier.weight(1f),
          )
        }
      } else {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          RunwayOrientationWindVisualizer(
            runwayHeadingDeg = activeHeading,
            wind = effectiveWind,
            windUnit = windUnit,
            maxCrosswindKt = maxCrosswindKt,
            aircraftLabel = aircraftLabel,
            onToggleUnit = onToggleUnit,
          )
          WindRoseView(
            windDirectionDeg = effectiveWind.directionDeg,
            windSpeedKt = effectiveWind.speedKt,
            runwayHeadingDeg = activeHeading,
            gustSpeedKt = effectiveWind.gustKt,
            isVariable = effectiveWind.isVariable,
            isCalm = effectiveWind.isCalm,
            windUnit = windUnit,
            maxCrosswindKt = maxCrosswindKt,
            onToggleUnit = onToggleUnit,
          )
        }
      }
    }
  }
}

@Composable
fun CrosswindCalculatorDialog(
  station: AirportStation,
  wind: WindData,
  defaultHeadingDeg: Int,
  windUnit: WindSpeedUnit,
  onToggleUnit: () -> Unit,
  maxCrosswindKt: Int? = null,
  aircraftLabel: String? = null,
  onApplyRunwayToBoard: ((headingDeg: Int, designator: String?) -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val runwayEnds = remember(station) { station.allRunwayEnds() }
  val initialSelection = remember(station, defaultHeadingDeg) {
    runwayEnds.firstOrNull { normalizeRunwayHeading(it.headingDeg) == normalizeRunwayHeading(defaultHeadingDeg) }
      ?: runwayEnds.firstOrNull()
  }
  var selectedDesignator by remember(station, defaultHeadingDeg) {
    mutableStateOf(initialSelection?.designator)
  }
  var selectedHeadingDeg by remember(station, defaultHeadingDeg) {
    mutableStateOf(normalizeRunwayHeading(initialSelection?.headingDeg ?: defaultHeadingDeg))
  }
  var activeDropdownExpanded by remember { mutableStateOf(false) }

  val breakdownRows = remember(runwayEnds, wind) {
    runwayEnds.map { endOpt ->
      endOpt to calculateRunwayWindComponents(endOpt.headingDeg, wind)
    }
  }
  val optimalEndDesignator = remember(breakdownRows) {
    breakdownRows.maxWithOrNull(
      compareBy<Pair<com.example.model.RunwayEndOption, RunwayWindComponents>> { it.second.headwindKt }
        .thenBy { -it.second.crosswindKt },
    )?.first?.designator
  }
  val effectiveLimitKt = (maxCrosswindKt ?: 35).coerceAtLeast(1)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = palette.panelSurface,
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .widthIn(max = 860.dp)
        .heightIn(max = 680.dp)
        .border(1.5.dp, palette.borderStrong, RoundedCornerShape(10.dp))
        .testTag("crosswind_calculator_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Header bar
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.fieldBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${tr("Разбор бокового и встречного ветра", "Runway Crosswind & Headwind Breakdown", "Gapdal we garşy şemal seljermesi")} · ${station.icao}",
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Все настроенные ВПП аэродрома · нажмите на ВПП для графического вектора ветра",
                "All configured runways · tap any runway to inspect its graphical wind vector",
                "Aerodromyň ähli UGZ-lary · grafiki şemal wektoryny görmek üçin saýlaň",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            OutlinedButton(
              onClick = onToggleUnit,
              modifier = Modifier
                .heightIn(min = 40.dp)
                .testTag("crosswind_dialog_unit_toggle"),
            ) {
              Text(windUnit.label, fontWeight = FontWeight.Bold, color = palette.metarAmber)
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("crosswind_dialog_close_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = tr("Закрыть", "Close", "Ýap"),
                tint = palette.textPrimary,
              )
            }
          }
        }
        HorizontalDivider(color = palette.border)

        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        ) {
          // Quick Active Runway Dropdown Selector + Apply to Board
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Box(modifier = Modifier.weight(1f)) {
              val selLabel = if (!selectedDesignator.isNullOrBlank()) {
                String.format(Locale.US, "%s · %s (%03d°)", station.icao, selectedDesignator, selectedHeadingDeg)
              } else {
                String.format(Locale.US, "%s · %03d°", station.icao, selectedHeadingDeg)
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("crosswind_active_runway_dropdown")
                  .clip(RoundedCornerShape(6.dp))
                  .background(palette.fieldBackground)
                  .border(1.dp, palette.accentCyan.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                  .clickable { activeDropdownExpanded = true }
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = tr("Активная ВПП (выбор)", "Active Runway Selector", "Işjeň UGZ saýlawy"),
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = selLabel,
                    color = palette.accentCyan,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                  )
                }
                Icon(
                  imageVector = Icons.Filled.ArrowDropDown,
                  contentDescription = tr("Выбрать активную ВПП", "Select active runway"),
                  tint = palette.accentCyan,
                )
              }
              DropdownMenu(
                expanded = activeDropdownExpanded,
                onDismissRequest = { activeDropdownExpanded = false },
              ) {
                breakdownRows.forEach { (endOpt, comp) ->
                  val isCur = selectedDesignator == endOpt.designator &&
                    normalizeRunwayHeading(selectedHeadingDeg) == normalizeRunwayHeading(endOpt.headingDeg)
                  val hwStr = String.format(
                    Locale.US,
                    "%s%.1f",
                    if (comp.isTailwind) "-" else "+",
                    UnitConverter.convertWindFromKnots(abs(comp.headwindKt), windUnit),
                  )
                  val xwStr = String.format(
                    Locale.US,
                    "%.1f",
                    UnitConverter.convertWindFromKnots(comp.crosswindKt, windUnit),
                  )
                  DropdownMenuItem(
                    text = {
                      Column {
                        Text(
                          text = String.format(
                            Locale.US,
                            "%s %s (%03d°)  ↔  %s (%03d°)",
                            station.icao,
                            endOpt.designator,
                            endOpt.headingDeg,
                            endOpt.oppositeDesignator,
                            endOpt.oppositeHeadingDeg,
                          ),
                          fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                          color = if (isCur) palette.accentCyan else palette.textPrimary,
                        )
                        Text(
                          text = "HW $hwStr ${windUnit.label} · XW $xwStr ${windUnit.label}",
                          fontSize = 10.5.sp,
                          fontFamily = FontFamily.Monospace,
                          color = if (comp.crosswindKt > effectiveLimitKt + 0.05) palette.tailwindNegative else palette.textSecondary,
                        )
                      }
                    },
                    trailingIcon = {
                      if (isCur) {
                        Icon(
                          imageVector = Icons.Filled.Check,
                          contentDescription = null,
                          tint = palette.accentCyan,
                        )
                      }
                    },
                    onClick = {
                      activeDropdownExpanded = false
                      selectedDesignator = endOpt.designator
                      selectedHeadingDeg = normalizeRunwayHeading(endOpt.headingDeg)
                    },
                    modifier = Modifier.testTag("crosswind_dropdown_item_${endOpt.designator}"),
                  )
                }
              }
            }
            if (onApplyRunwayToBoard != null) {
              OutlinedButton(
                onClick = {
                  onApplyRunwayToBoard(selectedHeadingDeg, selectedDesignator)
                  onDismiss()
                },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("crosswind_apply_to_board_button"),
              ) {
                Text(
                  text = tr("На табло", "Apply", "Tablo"),
                  color = palette.metarAmber,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                )
              }
            }
          }

          // Section 1: Configured Runways Component Breakdown
          Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("crosswind_configured_runways_section")
              .background(palette.secondaryFieldBackground, RoundedCornerShape(6.dp))
              .border(1.dp, palette.border, RoundedCornerShape(6.dp))
              .padding(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = tr(
                  "Настроенные ВПП (${breakdownRows.size}) · Лимит: ${UnitConverter.formatWindSpeedValue(effectiveLimitKt, windUnit)} ${windUnit.label}",
                  "Configured Runways (${breakdownRows.size}) · Limit: ${UnitConverter.formatWindSpeedValue(effectiveLimitKt, windUnit)} ${windUnit.label}",
                  "Sazlanan UGZ-lar (${breakdownRows.size}) · Çäk: ${UnitConverter.formatWindSpeedValue(effectiveLimitKt, windUnit)} ${windUnit.label}",
                ),
                color = palette.metarAmber,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
              if (aircraftLabel != null) {
                Text(
                  text = aircraftLabel,
                  color = palette.textSecondary,
                  fontSize = 10.5.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }

            breakdownRows.forEach { (endOpt, comp) ->
              val isSelected = selectedDesignator == endOpt.designator &&
                normalizeRunwayHeading(selectedHeadingDeg) == normalizeRunwayHeading(endOpt.headingDeg)
              val isOptimal = endOpt.designator == optimalEndDesignator && !comp.isCalm
              val xwRatio = (comp.crosswindKt / effectiveLimitKt.toDouble()).toFloat().coerceIn(0f, 1.35f)
              val pct = (comp.crosswindKt * 100.0 / effectiveLimitKt.toDouble()).roundToInt()
              val statusColor = when {
                comp.crosswindKt > effectiveLimitKt + 0.05 -> palette.tailwindNegative
                comp.crosswindKt >= effectiveLimitKt * 0.75 -> palette.metarAmber
                else -> palette.headwindPositive
              }
              val statusLabel = when {
                comp.crosswindKt > effectiveLimitKt + 0.05 -> tr("ЛИМИТ", "LIMIT", "ÇÄK")
                comp.crosswindKt >= effectiveLimitKt * 0.75 -> tr("ВНИМ", "WARN", "ÜNS")
                else -> tr("НОРМА", "SAFE", "GOWY")
              }
              val hwVal = UnitConverter.convertWindFromKnots(abs(comp.headwindKt), windUnit)
              val xwVal = UnitConverter.convertWindFromKnots(comp.crosswindKt, windUnit)
              val hwPrefix = if (comp.isTailwind) "↓ TW -" else "↑ HW +"
              val xwDirArrow = when {
                comp.signedCrosswindKt > 0.35 -> "←R "
                comp.signedCrosswindKt < -0.35 -> "→L "
                else -> ""
              }

              Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (isSelected) palette.buttonActiveBackground else palette.fieldBackground)
                  .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) palette.accentCyan else palette.border,
                    shape = RoundedCornerShape(5.dp),
                  )
                  .clickable {
                    selectedDesignator = endOpt.designator
                    selectedHeadingDeg = normalizeRunwayHeading(endOpt.headingDeg)
                  }
                  .padding(horizontal = 10.dp, vertical = 7.dp)
                  .testTag("crosswind_breakdown_row_${endOpt.designator}"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.widthIn(min = 108.dp),
                  ) {
                    Text(
                      text = String.format(Locale.US, "%s · %03d°", endOpt.designator, endOpt.headingDeg),
                      color = if (isSelected) palette.accentCyan else palette.textPrimary,
                      fontSize = 12.5.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.ExtraBold,
                    )
                    if (isOptimal) {
                      Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = tr("Оптимальная ВПП", "Optimal runway"),
                        tint = palette.headwindPositive,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }

                  Text(
                    text = String.format(Locale.US, "%s%.1f %s", hwPrefix, hwVal, windUnit.label),
                    color = if (comp.isTailwind) palette.tailwindNegative else palette.headwindPositive,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                  )

                  Text(
                    text = String.format(Locale.US, "XW %s%.1f %s", xwDirArrow, xwVal, windUnit.label),
                    color = statusColor,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                  )

                  Text(
                    text = "$statusLabel $pct%",
                    color = statusColor,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                      .background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
                      .border(0.8.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }

                LinearProgressIndicator(
                  progress = { xwRatio.coerceIn(0f, 1f) },
                  color = statusColor,
                  trackColor = palette.secondaryFieldBackground,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                )
              }
            }
          }

          // Section 2: Interactive Graphical Wind Vector & Compass Rose Visualizer
          InteractiveRunwayHeadingWindCard(
            wind = wind,
            defaultHeadingDeg = selectedHeadingDeg,
            windUnit = windUnit,
            onToggleUnit = onToggleUnit,
            maxCrosswindKt = maxCrosswindKt,
            aircraftLabel = aircraftLabel,
            runwayDesignator = selectedDesignator,
          )
        }
      }
    }
  }
}

@Composable
fun CustomActiveRunwayDialog(
  station: AirportStation,
  wind: WindData,
  currentDesignator: String,
  currentHeadingDeg: Int,
  isLeftSide: Boolean,
  windUnit: WindSpeedUnit,
  onToggleUnit: () -> Unit,
  maxCrosswindKt: Int? = null,
  onSelectPresetEnd: (Int) -> Unit,
  onApplyCustomHeading: (headingDeg: Int, designator: String?, alsoSavePair: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val runwayEnds = remember(station) { station.allRunwayEnds() }
  var presetDropdownExpanded by remember { mutableStateOf(false) }
  var headingInput by remember(currentHeadingDeg) {
    mutableStateOf(String.format(Locale.US, "%03d", normalizeRunwayHeading(currentHeadingDeg)))
  }
  var designatorInput by remember(currentDesignator) {
    mutableStateOf(currentDesignator)
  }
  var designatorTouched by remember { mutableStateOf(false) }
  var alsoSaveToStation by remember { mutableStateOf(false) }

  val parsedHeading = headingInput.toIntOrNull()?.let { normalizeRunwayHeading(it) }
  val activeHeading = parsedHeading ?: normalizeRunwayHeading(currentHeadingDeg)
  val effectiveDesignator = designatorInput.trim().uppercase().ifBlank {
    val num = ((activeHeading + 5) / 10).let { if (it <= 0 || it > 36) 36 else it }
    String.format(Locale.US, "%02d", num)
  }
  val components = remember(activeHeading, wind) {
    calculateRunwayWindComponents(activeHeading, wind)
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = palette.panelSurface,
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 560.dp)
        .border(1.5.dp, palette.borderStrong, RoundedCornerShape(10.dp))
        .testTag("custom_active_runway_dialog"),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(14.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = tr(
                if (isLeftSide) "Активная ВПП (Левый круг) · ${station.icao}" else "Активная ВПП (Правый круг) · ${station.icao}",
                if (isLeftSide) "Active Runway (Left Rose) · ${station.icao}" else "Active Runway (Right Rose) · ${station.icao}",
                if (isLeftSide) "Işjeň UGZ (Çep tegelek) · ${station.icao}" else "Işjeň UGZ (Sag tegelek) · ${station.icao}",
              ),
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Выберите полосу из списка или введите точный курс ВПП (001°–360°)",
                "Pick an active runway or enter any custom runway heading (001°–360°)",
                "Sanawdan UGZ saýlaň ýa-da öz kursiňizi giriziň (001°–360°)",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("custom_active_runway_close_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = tr("Закрыть", "Close", "Ýap"),
              tint = palette.textPrimary,
            )
          }
        }

        // Configured Active Runway Dropdown
        Box(modifier = Modifier.fillMaxWidth()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("custom_active_runway_dropdown")
              .clip(RoundedCornerShape(6.dp))
              .background(palette.fieldBackground)
              .border(1.dp, palette.borderStrong, RoundedCornerShape(6.dp))
              .clickable { presetDropdownExpanded = true }
              .padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Text(
              text = tr("Быстрый выбор ВПП аэродрома (${runwayEnds.size})", "Quick Select Station Runway (${runwayEnds.size})", "Aerodromyň UGZ sanawy (${runwayEnds.size})"),
              color = palette.accentCyan,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Icon(
              imageVector = Icons.Filled.ArrowDropDown,
              contentDescription = null,
              tint = palette.accentCyan,
            )
          }
          DropdownMenu(
            expanded = presetDropdownExpanded,
            onDismissRequest = { presetDropdownExpanded = false },
          ) {
            runwayEnds.forEachIndexed { idx, endOpt ->
              val comp = calculateRunwayWindComponents(endOpt.headingDeg, wind)
              val hwVal = UnitConverter.convertWindFromKnots(abs(comp.headwindKt), windUnit)
              val xwVal = UnitConverter.convertWindFromKnots(comp.crosswindKt, windUnit)
              val hwTag = if (comp.isTailwind) "TW -" else "HW +"
              DropdownMenuItem(
                text = {
                  Column {
                    Text(
                      text = String.format(
                        Locale.US,
                        "%s %s (%03d°)  ↔  %s (%03d°)",
                        station.icao,
                        endOpt.designator,
                        endOpt.headingDeg,
                        endOpt.oppositeDesignator,
                        endOpt.oppositeHeadingDeg,
                      ),
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = String.format(Locale.US, "%s%.1f %s · XW %.1f %s", hwTag, hwVal, windUnit.label, xwVal, windUnit.label),
                      fontSize = 10.5.sp,
                      fontFamily = FontFamily.Monospace,
                      color = palette.textSecondary,
                    )
                  }
                },
                onClick = {
                  presetDropdownExpanded = false
                  onSelectPresetEnd(idx)
                  onDismiss()
                },
                modifier = Modifier.testTag("custom_active_preset_${endOpt.designator}"),
              )
            }
          }
        }

        // Custom Heading & Designator Inputs
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedTextField(
            value = headingInput,
            onValueChange = { raw ->
              val clean = raw.filter { it.isDigit() }.take(3)
              headingInput = clean
              if (!designatorTouched) {
                clean.toIntOrNull()?.let { deg ->
                  val h = normalizeRunwayHeading(deg)
                  val num = ((h + 5) / 10).let { if (it <= 0 || it > 36) 36 else it }
                  designatorInput = String.format(Locale.US, "%02d", num)
                }
              }
            },
            label = { Text(tr("Курс ВПП (°)", "RWY HDG (°)"), fontSize = 11.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .weight(1f)
              .testTag("custom_active_runway_heading_input"),
          )
          OutlinedTextField(
            value = designatorInput,
            onValueChange = { raw ->
              designatorTouched = true
              designatorInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(4)
            },
            label = { Text(tr("Обозн. (напр. 17R)", "RWY ID (e.g. 17R)"), fontSize = 11.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier
              .weight(1f)
              .testTag("custom_active_runway_designator_input"),
          )
          OutlinedButton(
            onClick = {
              val flipped = normalizeRunwayHeading(activeHeading + 180)
              headingInput = String.format(Locale.US, "%03d", flipped)
              if (!designatorTouched) {
                val num = ((flipped + 5) / 10).let { if (it <= 0 || it > 36) 36 else it }
                designatorInput = String.format(Locale.US, "%02d", num)
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("custom_active_runway_flip_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.SwapVert,
              contentDescription = tr("Обратный курс +180°", "Reciprocal +180°"),
              tint = palette.metarAmber,
            )
          }
        }

        // Live Component Preview
        Box(modifier = Modifier.testTag("custom_active_runway_preview")) {
          RunwayWindComponentsDisplay(
            runwayHeadingDeg = activeHeading,
            wind = wind,
            windUnit = windUnit,
            runwayLabel = String.format(Locale.US, "%s · %03d°", effectiveDesignator, activeHeading),
            maxCrosswindKt = maxCrosswindKt,
            onToggleUnit = onToggleUnit,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { alsoSaveToStation = !alsoSaveToStation }
            .padding(vertical = 2.dp),
        ) {
          Checkbox(
            checked = alsoSaveToStation,
            onCheckedChange = { alsoSaveToStation = it },
          )
          Text(
            text = tr(
              "Сохранить эту полосу в список ВПП ${station.icao}",
              "Also save this runway to ${station.icao} runways",
              "Bu zolagy ${station.icao} UGZ sanawynda ýatda sakla",
            ),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
          modifier = Modifier.fillMaxWidth(),
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(tr("Отмена", "Cancel", "Ýatyr"), color = palette.textSecondary)
          }
          Button(
            enabled = parsedHeading != null,
            onClick = {
              if (parsedHeading != null) {
                onApplyCustomHeading(parsedHeading, effectiveDesignator, alsoSaveToStation)
                onDismiss()
              }
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("custom_active_runway_apply_button"),
          ) {
            Text(
              text = tr("Применить к табло", "Apply to Board", "Tablo ulan"),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}
