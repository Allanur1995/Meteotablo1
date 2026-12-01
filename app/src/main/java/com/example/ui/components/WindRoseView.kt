package com.example.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.UnitConverter
import com.example.model.RunwayCalculation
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

/**
 * Custom Canvas Composable that visually displays wind direction, wind speed / gusts,
 * and orthogonal headwind / tailwind / crosswind vectors relative to a selected runway heading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WindRoseView(
  windDirectionDeg: Int?,
  windSpeedKt: Int,
  runwayHeadingDeg: Int,
  modifier: Modifier = Modifier,
  runwayDesignator: String = formatRunwayDesignator(runwayHeadingDeg),
  gustSpeedKt: Int? = null,
  isVariable: Boolean = false,
  isCalm: Boolean = windSpeedKt == 0,
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  maxCrosswindKt: Int? = null,
  metarFetchSeq: Long = 0L,
  onToggleUnit: (() -> Unit)? = null,
) {
  val palette = LocalMeteoPalette.current
  val textMeasurer = rememberTextMeasurer()

  val normalizedHeading = ((runwayHeadingDeg % 360) + 360) % 360
  val normalizedWindDir = windDirectionDeg?.let { ((it % 360) + 360) % 360 }

  val windData = remember(normalizedWindDir, windSpeedKt, gustSpeedKt, isVariable, isCalm) {
    WindData(
      directionDeg = normalizedWindDir,
      isVariable = isVariable,
      isCalm = isCalm,
      speedKt = windSpeedKt.coerceAtLeast(0),
      gustKt = gustSpeedKt,
      speedMps = UnitConverter.convertKnotsToMps(windSpeedKt.coerceAtLeast(0).toDouble()),
    )
  }
  val components = remember(windData, normalizedHeading) {
    calculateRunwayWindComponents(
      runwayHeadingDeg = normalizedHeading,
      wind = windData,
    )
  }

  val maxScaleSpeed = when (windUnit) {
    WindSpeedUnit.KT -> 40f
    WindSpeedUnit.MPS -> 20f
    WindSpeedUnit.KPH -> 80f
  }
  val ringSteps = when (windUnit) {
    WindSpeedUnit.KT -> listOf(10, 20, 30, 40)
    WindSpeedUnit.MPS -> listOf(5, 10, 15, 20)
    WindSpeedUnit.KPH -> listOf(20, 40, 60, 80)
  }

  val speedDisplay = UnitConverter.convertWindFromKnots(windData.speedKt, windUnit)
  val gustDisplay = windData.gustKt?.let { UnitConverter.convertWindFromKnots(it, windUnit) }
  val headwindDisplay = UnitConverter.convertWindFromKnots(components.headwindKt, windUnit)
  val crosswindDisplay = UnitConverter.convertWindFromKnots(components.crosswindKt, windUnit)
  val isTailwind = components.headwindKt < -0.049
  val crosswindExceeded = maxCrosswindKt != null && components.crosswindKt > maxCrosswindKt + 0.05

  val animatedRunwayHeading by animateFloatAsState(
    targetValue = normalizedHeading.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "windRoseViewHeading",
  )
  val animatedWindDir by animateFloatAsState(
    targetValue = (normalizedWindDir ?: normalizedHeading).toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "windRoseViewWindDir",
  )
  val animatedSpeedRatio by animateFloatAsState(
    targetValue = (speedDisplay.toFloat() / maxScaleSpeed).coerceIn(0f, 1f),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "windRoseViewSpeedRatio",
  )
  val animatedGustRatio by animateFloatAsState(
    targetValue = ((gustDisplay?.toFloat() ?: 0f) / maxScaleSpeed).coerceIn(0f, 1f),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "windRoseViewGustRatio",
  )

  val fetchRotatePulse = remember { Animatable(0f) }
  var lastFetchSeq by remember { mutableLongStateOf(metarFetchSeq) }
  LaunchedEffect(metarFetchSeq) {
    if (metarFetchSeq > 0L && metarFetchSeq != lastFetchSeq) {
      lastFetchSeq = metarFetchSeq
      fetchRotatePulse.snapTo(-8f)
      fetchRotatePulse.animateTo(
        targetValue = 0f,
        animationSpec = spring(
          dampingRatio = 0.55f,
          stiffness = Spring.StiffnessMediumLow,
        ),
      )
    }
  }

  val windSummaryText = when {
    windData.isCalm -> "${tr("Штиль", "Calm")} · 0 ${windUnit.label}"
    windData.isVariable -> "VRB · ${speedDisplay.roundToInt()} ${windUnit.label}"
    normalizedWindDir != null -> {
      val spd = speedDisplay.roundToInt()
      val gustTxt = gustDisplay?.let { " G${it.roundToInt()}" }.orEmpty()
      String.format(Locale.US, "%03d° / %d%s %s", normalizedWindDir, spd, gustTxt, windUnit.label)
    }
    else -> "---° / ${speedDisplay.roundToInt()} ${windUnit.label}"
  }

  val headwindText = if (isTailwind) {
    String.format(Locale.US, tr("Попутный %.1f %s", "Tailwind %.1f %s"), abs(headwindDisplay), windUnit.label)
  } else {
    String.format(Locale.US, tr("Встречный %.1f %s", "Headwind %.1f %s"), abs(headwindDisplay), windUnit.label)
  }
  val crosswindText = String.format(Locale.US, tr("Боковой %.1f %s", "Crosswind %.1f %s"), crosswindDisplay, windUnit.label)

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .clipToBounds()
      .testTag("wind_rose_view")
      .background(palette.panelSurface, RoundedCornerShape(4.dp))
      .border(1.dp, palette.border, RoundedCornerShape(4.dp))
      .padding(10.dp),
  ) {
    // Top bar: Runway heading badge + wind telemetry + interactive unit toggle
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("wind_rose_view_header"),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tr(
            "ВПП $runwayDesignator · Курс ${String.format(Locale.US, "%03d°", normalizedHeading)}",
            "RWY $runwayDesignator · HDG ${String.format(Locale.US, "%03d°", normalizedHeading)}",
          ),
          color = palette.textPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "${tr("Ветер", "Wind")}: $windSummaryText",
          color = palette.metarAmber,
          fontSize = 11.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
        )
      }

      if (onToggleUnit != null) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("wind_rose_view_unit_toggle")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onToggleUnit)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = windUnit.label,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    // Canvas Wind Rose + Runway Axis + Orthogonal Wind Component Vectors
    val canvasContentDesc = tr(
      "Роза ветров относительно ВПП $runwayDesignator: $windSummaryText, $headwindText, $crosswindText",
      "Wind rose relative to RWY $runwayDesignator: $windSummaryText, $headwindText, $crosswindText",
    )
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
          .aspectRatio(1f)
          .testTag("wind_rose_view_canvas")
          .clip(RoundedCornerShape(4.dp))
          .clipToBounds()
          .background(palette.secondaryFieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(4.dp))
          .semantics {
            contentDescription = canvasContentDesc
          }
          .then(if (onToggleUnit != null) Modifier.clickable(onClick = onToggleUnit) else Modifier),
      ) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .clipToBounds()
          .padding(12.dp),
      ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val center = Offset(cx, cy)
        val radius = size.minDimension * 0.36f
        if (radius <= 2f) return@Canvas

        // Background radial dial gradient
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              palette.metarAmber.copy(alpha = 0.08f),
              palette.fieldBackground.copy(alpha = 0.72f),
              palette.panelSurface,
            ),
            center = center,
            radius = radius,
          ),
          radius = radius,
          center = center,
        )

        // Concentric speed scale rings
        ringSteps.forEachIndexed { idx, stepValue ->
          val frac = (idx + 1).toFloat() / ringSteps.size.toFloat()
          val r = radius * frac
          drawCircle(
            color = if (idx == ringSteps.lastIndex) palette.borderStrong else palette.border.copy(alpha = 0.6f),
            radius = r,
            center = center,
            style = Stroke(width = if (idx == ringSteps.lastIndex) 1.5.dp.toPx() else 0.9.dp.toPx()),
          )
          val ringLabel = textMeasurer.measure(
            text = "$stepValue",
            style = TextStyle(
              color = palette.textMuted,
              fontSize = 8.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Medium,
            ),
          )
          drawText(
            textLayoutResult = ringLabel,
            topLeft = Offset(cx + 3.dp.toPx(), cy - r + 2.dp.toPx()),
          )
        }

        // Compass graduations every 10° / 30°
        for (deg in 0 until 360 step 10) {
          val isMajor = deg % 30 == 0
          val rad = (deg - 90.0) * PI / 180.0
          val cosA = cos(rad).toFloat()
          val sinA = sin(rad).toFloat()
          val innerR = if (isMajor) radius * 0.89f else radius * 0.94f
          drawLine(
            color = if (isMajor) palette.textPrimary else palette.textMuted.copy(alpha = 0.7f),
            start = Offset(cx + innerR * cosA, cy + innerR * sinA),
            end = Offset(cx + radius * cosA, cy + radius * sinA),
            strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
          )
          if (isMajor) {
            val labelText = when (deg) {
              0 -> "N"
              90 -> "E"
              180 -> "S"
              270 -> "W"
              else -> String.format(Locale.US, "%02d", deg / 10)
            }
            val measured = textMeasurer.measure(
              text = labelText,
              style = TextStyle(
                color = if (deg % 90 == 0) palette.metarAmber else palette.textSecondary,
                fontSize = if (deg % 90 == 0) 10.sp else 9.sp,
                fontWeight = FontWeight.Bold,
              ),
            )
            val labelR = (radius + 10.5.dp.toPx()).coerceAtMost(size.minDimension * 0.5f - measured.size.height * 0.55f)
            drawText(
              textLayoutResult = measured,
              topLeft = Offset(
                cx + labelR * cosA - measured.size.width / 2f,
                cy + labelR * sinA - measured.size.height / 2f,
              ),
            )
          }
        }

        // Runway strip rotated along runwayHeadingDeg
        rotate(degrees = animatedRunwayHeading, pivot = center) {
          val rwyWidth = (radius * 0.16f).coerceIn(14.dp.toPx(), 26.dp.toPx())
          val rwyLen = radius * 1.56f
          drawRoundRect(
            color = palette.runwayFill.copy(alpha = 0.94f),
            topLeft = Offset(cx - rwyWidth / 2f, cy - rwyLen / 2f),
            size = Size(rwyWidth, rwyLen),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
          drawRoundRect(
            color = palette.runwayStroke,
            topLeft = Offset(cx - rwyWidth / 2f, cy - rwyLen / 2f),
            size = Size(rwyWidth, rwyLen),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
          )
          // Runway dashed centerline
          drawLine(
            color = palette.runwayStroke,
            start = Offset(cx, cy - rwyLen * 0.42f),
            end = Offset(cx, cy + rwyLen * 0.42f),
            strokeWidth = 1.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
          )
          // Threshold piano keys at approach end (bottom of runway heading axis)
          val thresholdY = cy + rwyLen * 0.43f
          for (barOffset in listOf(-0.28f, 0f, 0.28f)) {
            val bx = cx + rwyWidth * barOffset
            drawLine(
              color = palette.runwayStroke,
              start = Offset(bx, thresholdY - 5.dp.toPx()),
              end = Offset(bx, thresholdY + 3.dp.toPx()),
              strokeWidth = 1.6.dp.toPx(),
            )
          }
          // Direction pointer chevron at departure end of runway
          val tipY = cy - rwyLen * 0.47f
          val rwyArrow = Path().apply {
            moveTo(cx, tipY - 5.dp.toPx())
            lineTo(cx - 4.5.dp.toPx(), tipY + 3.dp.toPx())
            lineTo(cx + 4.5.dp.toPx(), tipY + 3.dp.toPx())
            close()
          }
          drawPath(path = rwyArrow, color = palette.metarAmber)
        }

        // Wind Vector & Orthogonal Headwind/Crosswind Decomposition relative to runway
        if (windData.isCalm) {
          drawCircle(
            color = palette.headwindPositive,
            radius = radius * 0.14f,
            center = center,
            style = Stroke(width = 2.5.dp.toPx()),
          )
        } else if (windData.isVariable || normalizedWindDir == null) {
          val vrbR = radius * animatedSpeedRatio.coerceAtLeast(0.18f)
          drawCircle(
            color = palette.metarAmber,
            radius = vrbR,
            center = center,
            style = Stroke(
              width = 2.4.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx())),
            ),
          )
        } else {
          // Draw Gust Range Ring & Radial Tip if gusts exist
          if (gustDisplay != null && gustDisplay > speedDisplay) {
            val gustR = radius * animatedGustRatio.coerceIn(0.15f, 1f)
            drawCircle(
              color = palette.tailwindNegative.copy(alpha = 0.28f),
              radius = gustR,
              center = center,
              style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
              ),
            )
          }

          val windFromRad = (animatedWindDir + fetchRotatePulse.value - 90f) * (PI.toFloat() / 180f)
          val windLen = radius * animatedSpeedRatio.coerceIn(0.20f, 1f)
          val windTip = Offset(
            cx + windLen * cos(windFromRad),
            cy + windLen * sin(windFromRad),
          )

          // Relative angle between wind and runway heading determines headwind & crosswind projection
          val relRad = ((animatedWindDir + fetchRotatePulse.value - animatedRunwayHeading) * PI / 180.0).toFloat()
          val rwyUnitRad = (animatedRunwayHeading - 90f) * (PI.toFloat() / 180f)
          val rwyUx = cos(rwyUnitRad)
          val rwyUy = sin(rwyUnitRad)
          val headProjLen = windLen * cos(relRad)
          val projOnRunway = Offset(
            cx + headProjLen * rwyUx,
            cy + headProjLen * rwyUy,
          )

          // Headwind / Tailwind projection segment along runway axis
          val hwColor = if (isTailwind) palette.tailwindNegative else palette.headwindPositive
          drawLine(
            color = hwColor,
            start = center,
            end = projOnRunway,
            strokeWidth = 3.2.dp.toPx(),
            cap = StrokeCap.Round,
          )

          // Crosswind projection segment perpendicular from runway projection to wind vector tip
          val xwColor = if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber
          drawLine(
            color = xwColor,
            start = projOnRunway,
            end = windTip,
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 4.dp.toPx())),
          )

          // Primary Wind Vector Shaft (from wind origin inward toward center, plus full radial stem)
          drawLine(
            color = palette.metarAmber.copy(alpha = 0.35f),
            start = center,
            end = windTip,
            strokeWidth = 2.dp.toPx(),
          )
          rotate(degrees = animatedWindDir + fetchRotatePulse.value, pivot = center) {
            val shaftOuterY = cy - windLen
            val shaftInnerY = cy - (radius * 0.14f).coerceAtMost(windLen * 0.45f)
            drawLine(
              color = palette.metarAmber,
              start = Offset(cx, shaftOuterY),
              end = Offset(cx, shaftInnerY),
              strokeWidth = 3.dp.toPx(),
              cap = StrokeCap.Round,
            )
            val headSize = 8.dp.toPx()
            val arrowHead = Path().apply {
              moveTo(cx, shaftInnerY + 3.dp.toPx())
              lineTo(cx - headSize * 0.62f, shaftInnerY - headSize)
              lineTo(cx + headSize * 0.62f, shaftInnerY - headSize)
              close()
            }
            drawPath(path = arrowHead, color = palette.metarAmber)
          }
          drawCircle(
            color = palette.metarAmber,
            radius = 4.dp.toPx(),
            center = windTip,
          )
        }

        // Center hub
        drawCircle(color = palette.panelSurface, radius = 4.5.dp.toPx(), center = center)
        drawCircle(color = palette.metarAmber, radius = 2.5.dp.toPx(), center = center)
      }
      }
    }

    // Bottom component breakdown chips: Headwind/Tailwind + Crosswind
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("wind_rose_view_components"),
    ) {
      Box(
        modifier = Modifier
          .background(
            if (isTailwind) palette.tailwindNegative.copy(alpha = 0.14f) else palette.headwindPositive.copy(alpha = 0.14f),
            RoundedCornerShape(4.dp),
          )
          .border(
            1.dp,
            if (isTailwind) palette.tailwindNegative else palette.headwindPositive,
            RoundedCornerShape(4.dp),
          )
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Text(
          text = headwindText,
          color = if (isTailwind) palette.tailwindNegative else palette.headwindPositive,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
        )
      }

      Box(
        modifier = Modifier
          .background(
            if (crosswindExceeded) palette.tailwindNegative.copy(alpha = 0.16f) else palette.buttonActiveBackground,
            RoundedCornerShape(4.dp),
          )
          .border(
            1.dp,
            if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber,
            RoundedCornerShape(4.dp),
          )
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Text(
          text = if (crosswindExceeded) "$crosswindText (${tr("ПРЕВЫШЕНИЕ", "EXCEEDED")})" else crosswindText,
          color = if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
fun WindRoseView(
  wind: WindData,
  runway: RunwayCalculation,
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  maxCrosswindKt: Int? = null,
  metarFetchSeq: Long = 0L,
  onToggleUnit: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  WindRoseView(
    windDirectionDeg = wind.directionDeg,
    windSpeedKt = wind.speedKt,
    runwayHeadingDeg = runway.headingDeg,
    runwayDesignator = runway.designator,
    gustSpeedKt = wind.gustKt,
    isVariable = wind.isVariable,
    isCalm = wind.isCalm,
    windUnit = windUnit,
    maxCrosswindKt = maxCrosswindKt,
    metarFetchSeq = metarFetchSeq,
    onToggleUnit = onToggleUnit,
    modifier = modifier,
  )
}

private fun formatRunwayDesignator(headingDeg: Int): String {
  val norm = ((headingDeg % 360) + 360) % 360
  val num = ((norm + 5) / 10).let { if (it == 0) 36 else it }.coerceIn(1, 36)
  return String.format(Locale.US, "%02d", num)
}
