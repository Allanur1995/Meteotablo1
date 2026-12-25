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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RunwayWindRose(
  calculation: RunwayCalculation,
  wind: WindData,
  windUnit: WindSpeedUnit,
  onToggleUnit: () -> Unit,
  maxCrosswindKt: Int? = null,
  compactMode: Boolean = false,
  metarFetchSeq: Long = 0L,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val textMeasurer = rememberTextMeasurer()

  val animatedHeading by animateFloatAsState(
    targetValue = calculation.headingDeg.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "runwayHeading",
  )
  val animatedWindDir by animateFloatAsState(
    targetValue = (wind.directionDeg ?: 0).toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "windDir",
  )
  val fetchRotatePulse = remember { Animatable(0f) }
  var lastFetchSeq by remember { mutableLongStateOf(metarFetchSeq) }
  LaunchedEffect(metarFetchSeq) {
    if (metarFetchSeq > 0L && metarFetchSeq != lastFetchSeq) {
      lastFetchSeq = metarFetchSeq
      fetchRotatePulse.snapTo(-9f)
      fetchRotatePulse.animateTo(
        targetValue = 0f,
        animationSpec = spring(
          dampingRatio = 0.52f,
          stiffness = Spring.StiffnessMediumLow,
        ),
      )
    }
  }

  val crosswindVal = UnitConverter.convertWindFromKnots(calculation.crosswindKt, windUnit)
  val headwindVal = UnitConverter.convertWindFromKnots(calculation.headwindKt, windUnit)
  val speedMain = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)
  val gustMain = wind.gustKt?.let { UnitConverter.formatWindSpeedValue(it, windUnit) }

  val gustCrosswindKt = wind.gustKt?.let { gust ->
    if (wind.isVariable || wind.directionDeg == null) {
      gust.toDouble()
    } else {
      kotlin.math.abs(gust * kotlin.math.sin((wind.directionDeg - calculation.headingDeg) * Math.PI / 180.0))
    }
  }
  val peakCrosswindKt = maxOf(calculation.crosswindKt, gustCrosswindKt ?: 0.0)
  val crosswindExceeded = maxCrosswindKt != null && peakCrosswindKt > maxCrosswindKt + 0.05

  val windDirHeader = when {
    wind.isCalm -> tr("Штиль", "Calm", "Asuda")
    wind.isVariable -> "VRB"
    wind.directionDeg != null -> String.format(Locale.US, "%03d°", wind.directionDeg)
    else -> "---°"
  }
  val windSpeedFooter = when {
    wind.isCalm -> "0 ${windUnit.label}"
    gustMain != null -> "$speedMain G$gustMain ${windUnit.label}"
    else -> "$speedMain ${windUnit.label}"
  }

  val isTailwind = headwindVal < -0.049
  val headwindColor = when {
    isTailwind -> palette.tailwindNegative
    headwindVal > 0.05 -> palette.headwindPositive
    else -> palette.textPrimary
  }

  val crosswindText = String.format(Locale.US, "%.1f", crosswindVal)
  val headwindText = if (isTailwind) {
    String.format(Locale.US, "-%.1f", kotlin.math.abs(headwindVal))
  } else {
    String.format(Locale.US, "%.1f", kotlin.math.abs(headwindVal))
  }
  val frictionText = calculation.frictionCoeff?.let { String.format(Locale.US, "%.2f", it) } ?: "--"

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clipToBounds()
      .then(
        if (compactMode) {
          Modifier.aspectRatio(1.22f)
        } else {
          Modifier.aspectRatio(1.08f)
        },
      )
      .background(palette.panelSurface),
  ) {
    // Top-left Crosswind ("Бок.")
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(start = 6.dp, top = 4.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .widthIn(min = 48.dp)
          .background(
            if (crosswindExceeded) palette.tailwindNegative.copy(alpha = 0.16f) else palette.fieldBackground,
            RoundedCornerShape(3.dp),
          )
          .then(
            if (crosswindExceeded) {
              Modifier.border(1.dp, palette.tailwindNegative, RoundedCornerShape(3.dp))
            } else {
              Modifier
            },
          )
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = crosswindText,
          color = if (crosswindExceeded) palette.tailwindNegative else palette.textPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = if (crosswindExceeded) tr("Бок.!", "XW!", "Gap.!") else tr("Бок.", "XW", "Gap."),
        color = if (crosswindExceeded) palette.tailwindNegative else palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = if (crosswindExceeded) FontWeight.Bold else FontWeight.Medium,
      )
    }

    // Top-right Headwind / Tailwind ("Вст." / "Поп.")
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(end = 6.dp, top = 4.dp),
    ) {
      val hwBorderColor = when {
        isTailwind -> palette.tailwindNegative
        headwindVal > 0.05 -> palette.headwindPositive.copy(alpha = 0.7f)
        else -> palette.border
      }
      val hwBgColor = when {
        isTailwind -> palette.tailwindNegative.copy(alpha = 0.16f)
        headwindVal > 0.05 -> palette.headwindPositive.copy(alpha = 0.12f)
        else -> palette.fieldBackground
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .widthIn(min = 48.dp)
          .background(hwBgColor, RoundedCornerShape(3.dp))
          .border(1.dp, hwBorderColor, RoundedCornerShape(3.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = headwindText,
          color = headwindColor,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = if (isTailwind) tr("Поп.", "TW", "Ark.") else tr("Вст.", "HW", "Gar."),
        color = if (isTailwind) palette.tailwindNegative else palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = if (isTailwind) FontWeight.Bold else FontWeight.Medium,
      )
    }

    // Bottom-left Safety Limit Status ("SAFE / WARN / LIMIT!")
    val cautionCrosswind = maxCrosswindKt != null && !crosswindExceeded && peakCrosswindKt >= maxCrosswindKt * 0.75
    val statusColor = when {
      crosswindExceeded -> palette.tailwindNegative
      cautionCrosswind -> palette.metarAmber
      else -> palette.headwindPositive
    }
    val statusLabel = when {
      crosswindExceeded -> "LIMIT!"
      cautionCrosswind -> "WARN"
      else -> "SAFE"
    }
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(start = 6.dp, bottom = 4.dp),
    ) {
      Text(
        text = maxCrosswindKt?.let { "LIM ${UnitConverter.convertWindFromKnots(it.toDouble(), windUnit).roundToInt()}" } ?: tr("СТАТУС", "STATUS", "ÝAGDAÝ"),
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .widthIn(min = 52.dp)
          .background(
            when {
              crosswindExceeded -> palette.tailwindNegative.copy(alpha = 0.2f)
              cautionCrosswind -> palette.metarAmber.copy(alpha = 0.16f)
              else -> palette.headwindPositive.copy(alpha = 0.1f)
            },
            RoundedCornerShape(4.dp),
          )
          .border(
            width = if (crosswindExceeded || cautionCrosswind) 1.4.dp else 1.dp,
            color = if (crosswindExceeded || cautionCrosswind) statusColor else palette.borderStrong,
            shape = RoundedCornerShape(4.dp),
          )
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = statusLabel,
          color = statusColor,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }

    // Bottom-right Friction Coefficient ("КСц")
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 6.dp, bottom = 4.dp),
    ) {
      Text(
        text = tr("КСц", "BA/MU", "Sürt."),
        color = palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .widthIn(min = 52.dp)
          .background(palette.fieldBackground, RoundedCornerShape(4.dp))
          .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = frictionText,
          color = palette.textPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Compass Dial + Runway + Arrows Canvas
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .clipToBounds()
        .padding(
          horizontal = if (compactMode) 4.dp else 8.dp,
          vertical = if (compactMode) 4.dp else 6.dp,
        ),
    ) {
      if (size.width <= 1f || size.height <= 1f) return@Canvas
      val cx = size.width / 2f
      val cy = size.height / 2f
      val radius = (minOf(size.width, size.height) * 0.44f).coerceAtLeast(1f)
      val innerTrackR = (radius - if (compactMode) 18.dp.toPx() else 22.dp.toPx()).coerceAtLeast(radius * 0.65f)

      // Outer bezel ring + warning glow rim + radial gradient dial + inner compass track
      if (crosswindExceeded || cautionCrosswind) {
        drawCircle(
          color = statusColor.copy(alpha = if (crosswindExceeded) 0.35f else 0.24f),
          radius = radius + 4.dp.toPx(),
          center = Offset(cx, cy),
          style = Stroke(width = 4.dp.toPx()),
        )
      }
      drawCircle(
        color = if (crosswindExceeded || cautionCrosswind) statusColor else palette.borderStrong,
        radius = radius + 2.5.dp.toPx(),
        center = Offset(cx, cy),
        style = Stroke(width = if (crosswindExceeded) 1.8.dp.toPx() else 1.2.dp.toPx()),
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            palette.fieldBackground.copy(alpha = 0.85f),
            palette.secondaryFieldBackground.copy(alpha = 0.92f),
          ),
          center = Offset(cx, cy),
          radius = radius,
        ),
        radius = radius,
        center = Offset(cx, cy),
      )
      drawCircle(
        color = if (crosswindExceeded) statusColor else palette.compassStroke,
        radius = radius,
        center = Offset(cx, cy),
        style = Stroke(width = 2.2.dp.toPx()),
      )
      drawCircle(
        color = palette.borderStrong.copy(alpha = 0.65f),
        radius = innerTrackR,
        center = Offset(cx, cy),
        style = Stroke(width = 1.dp.toPx()),
      )

      // Subtle N-S and E-W crosshair guides inside inner radar circle
      drawLine(
        color = palette.border.copy(alpha = 0.55f),
        start = Offset(cx, cy - innerTrackR),
        end = Offset(cx, cy + innerTrackR),
        strokeWidth = 0.9.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f), 0f),
      )
      drawLine(
        color = palette.border.copy(alpha = 0.55f),
        start = Offset(cx - innerTrackR, cy),
        end = Offset(cx + innerTrackR, cy),
        strokeWidth = 0.9.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f), 0f),
      )

      // Crosswind safety limit radar ring inside dial
      if (maxCrosswindKt != null && maxCrosswindKt > 0) {
        val ratio = (maxCrosswindKt.toFloat() / maxOf(maxCrosswindKt.toFloat() * 1.35f, wind.speedKt.toFloat(), 25f)).coerceIn(0.32f, 0.88f)
        drawCircle(
          color = statusColor.copy(alpha = 0.55f),
          radius = innerTrackR * ratio,
          center = Offset(cx, cy),
          style = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)),
        )
      }

      // Compass ticks every 5 deg (micro), 10 deg (med), 30 deg (major) + interior headings (no corner overlap!)
      val dialPulseDeg = fetchRotatePulse.value * 0.6f
      rotate(degrees = dialPulseDeg, pivot = Offset(cx, cy)) {
        for (deg in 0 until 360 step 5) {
          val rad = (deg - 90.0) * PI / 180.0
          val cosA = cos(rad).toFloat()
          val sinA = sin(rad).toFloat()
          val isMajor = deg % 30 == 0
          val isMed = deg % 10 == 0
          val isCardinal = deg % 90 == 0
          val tickLen = when {
            isMajor -> 6.5.dp.toPx()
            isMed -> 4.dp.toPx()
            else -> 2.dp.toPx()
          }
          val innerR = radius - tickLen
          val outerR = radius

          drawLine(
            color = if (isCardinal) palette.accentCyan else if (isMajor) palette.textPrimary else if (isMed) palette.compassStroke else palette.borderStrong.copy(alpha = 0.65f),
            start = Offset(cx + innerR * cosA, cy + innerR * sinA),
            end = Offset(cx + outerR * cosA, cy + outerR * sinA),
            strokeWidth = if (isMajor) 2.1.dp.toPx() else if (isMed) 1.2.dp.toPx() else 0.8.dp.toPx(),
          )
        }
      }
      for (deg in 0 until 360 step 30) {
        val rad = (deg - 90.0) * PI / 180.0
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val label = when (deg) {
          0 -> "N"
          90 -> "E"
          180 -> "S"
          270 -> "W"
          else -> String.format(Locale.US, "%02d", deg / 10)
        }
        val labelColor = when (deg) {
          0 -> palette.metarAmber
          90, 180, 270 -> palette.accentCyan
          else -> palette.textPrimary
        }
        val measured = textMeasurer.measure(
          text = label,
          style = TextStyle(
            color = labelColor,
            fontSize = if (deg % 90 == 0) (if (compactMode) 10.sp else 11.5.sp) else (if (compactMode) 9.sp else 10.sp),
            fontWeight = if (deg % 90 == 0) FontWeight.ExtraBold else FontWeight.SemiBold,
          ),
        )
        val labelR = radius - (if (compactMode) 12.dp.toPx() else 14.5.dp.toPx())
        val lx = cx + labelR * cosA - measured.size.width / 2f
        val ly = cy + labelR * sinA - measured.size.height / 2f
        drawText(measured, topLeft = Offset(lx, ly))
      }

      // Variable wind sector arc if dddVddd is reported
      val varFrom = wind.variableFromDeg
      val varTo = wind.variableToDeg
      if (varFrom != null && varTo != null) {
        val sweep = ((varTo - varFrom + 360) % 360).toFloat()
        drawArc(
          color = palette.windArrow.copy(alpha = 0.22f),
          startAngle = varFrom - 90f,
          sweepAngle = sweep,
          useCenter = true,
          topLeft = Offset(cx - innerTrackR, cy - innerTrackR),
          size = Size(innerTrackR * 2f, innerTrackR * 2f),
        )
      }

      // Rotated Aviation Runway strip with shoulder, threshold piano keys, centerline & landing arrow
      rotate(degrees = animatedHeading, pivot = Offset(cx, cy)) {
        val rwyWidth = radius * 0.24f
        val rwyLength = innerTrackR * 1.82f
        val left = cx - rwyWidth / 2f
        val top = cy - rwyLength / 2f

        // Subtle apron shoulder
        drawRect(
          color = palette.panelSurface,
          topLeft = Offset(left - 2.5.dp.toPx(), top - 2.dp.toPx()),
          size = Size(rwyWidth + 5.dp.toPx(), rwyLength + 4.dp.toPx()),
        )
        drawRect(
          color = palette.runwayFill,
          topLeft = Offset(left, top),
          size = Size(rwyWidth, rwyLength),
        )
        drawRect(
          color = palette.runwayStroke,
          topLeft = Offset(left, top),
          size = Size(rwyWidth, rwyLength),
          style = Stroke(width = 1.6.dp.toPx()),
        )

        // Threshold zebra piano keys at both ends
        val stripeH = rwyLength * 0.055f
        for (endTop in listOf(top + 3.dp.toPx(), top + rwyLength - stripeH - 3.dp.toPx())) {
          for (frac in listOf(-0.33f, -0.17f, 0f, 0.17f, 0.33f)) {
            val sx = cx + frac * rwyWidth
            drawLine(
              color = palette.runwayStroke,
              start = Offset(sx, endTop),
              end = Offset(sx, endTop + stripeH),
              strokeWidth = 1.4.dp.toPx(),
            )
          }
        }

        // Dashed runway centerline
        drawLine(
          color = palette.borderStrong.copy(alpha = 0.65f),
          start = Offset(cx, top + rwyLength * 0.14f),
          end = Offset(cx, top + rwyLength * 0.86f),
          strokeWidth = 1.4.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
        )

        // Crisp landing approach arrow entering the approach end (pointing UP toward heading)
        val arrowStartY = cy + rwyLength * 0.56f
        val arrowEndY = cy + rwyLength * 0.45f
        drawLine(
          color = palette.accentCyan,
          start = Offset(cx, arrowStartY),
          end = Offset(cx, arrowEndY + 3.dp.toPx()),
          strokeWidth = 2.4.dp.toPx(),
        )
        val rwyHead = Path().apply {
          moveTo(cx, arrowEndY)
          lineTo(cx - 4.5.dp.toPx(), arrowEndY + 6.5.dp.toPx())
          lineTo(cx + 4.5.dp.toPx(), arrowEndY + 6.5.dp.toPx())
          close()
        }
        drawPath(rwyHead, color = palette.accentCyan)
      }

      // Real-world aviation active threshold designator badge (e.g. 35L at approach end = animatedHeading + 90°)
      val desRad = (animatedHeading + 90.0) * PI / 180.0
      val desR = (innerTrackR * 0.67f).coerceAtLeast(36.dp.toPx())
      val desX = cx + desR * cos(desRad).toFloat()
      val desY = cy + desR * sin(desRad).toFloat()
      val desMeasured = textMeasurer.measure(
        text = calculation.designator,
        style = TextStyle(
          color = palette.accentCyan,
          fontSize = if (compactMode) 8.5.sp else 9.5.sp,
          fontWeight = FontWeight.ExtraBold,
        ),
      )
      val desPadH = 3.5.dp.toPx()
      val desPadV = 1.dp.toPx()
      drawRoundRect(
        color = palette.fieldBackground.copy(alpha = 0.94f),
        topLeft = Offset(desX - desMeasured.size.width / 2f - desPadH, desY - desMeasured.size.height / 2f - desPadV),
        size = Size(desMeasured.size.width + desPadH * 2f, desMeasured.size.height + desPadV * 2f),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      )
      drawRoundRect(
        color = palette.accentCyan,
        topLeft = Offset(desX - desMeasured.size.width / 2f - desPadH, desY - desMeasured.size.height / 2f - desPadV),
        size = Size(desMeasured.size.width + desPadH * 2f, desMeasured.size.height + desPadV * 2f),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
      )
      drawText(desMeasured, topLeft = Offset(desX - desMeasured.size.width / 2f, desY - desMeasured.size.height / 2f))

      // Orange wind direction arrow pointing INWARD + rim azimuth pip + headwind/crosswind component guides
      if (!wind.isCalm && !wind.isVariable && wind.directionDeg != null) {
        val windRad = (animatedWindDir + fetchRotatePulse.value - 90.0) * PI / 180.0
        val rwyRad = (animatedHeading - 90.0) * PI / 180.0
        val tipR = innerTrackR * 0.92f
        val tipX = cx + tipR * cos(windRad).toFloat()
        val tipY = cy + tipR * sin(windRad).toFloat()
        val ux = cos(rwyRad).toFloat()
        val uy = sin(rwyRad).toFloat()
        val dot = (tipX - cx) * ux + (tipY - cy) * uy
        val projX = cx + dot * ux
        val projY = cy + dot * uy

        val headGuideColor = if (isTailwind) palette.tailwindNegative else palette.headwindPositive
        val crossGuideColor = if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber
        drawLine(
          color = headGuideColor.copy(alpha = 0.72f),
          start = Offset(cx, cy),
          end = Offset(projX, projY),
          strokeWidth = 2.2.dp.toPx(),
          cap = StrokeCap.Round,
        )
        drawLine(
          color = crossGuideColor.copy(alpha = 0.72f),
          start = Offset(tipX, tipY),
          end = Offset(projX, projY),
          strokeWidth = 1.7.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
        )

        rotate(degrees = animatedWindDir + fetchRotatePulse.value, pivot = Offset(cx, cy)) {
          // Rim azimuth pointer triangle on outer ring
          val rimTip = Path().apply {
            moveTo(cx, cy - radius + 2.dp.toPx())
            lineTo(cx - 4.5.dp.toPx(), cy - radius - 5.dp.toPx())
            lineTo(cx + 4.5.dp.toPx(), cy - radius - 5.dp.toPx())
            close()
          }
          drawPath(rimTip, color = palette.windArrow)

          val outerTipY = cy - innerTrackR * 0.96f
          val innerTipY = cy - innerTrackR * 0.54f

          drawLine(
            color = palette.fieldBackground,
            start = Offset(cx, outerTipY),
            end = Offset(cx, innerTipY - 7.dp.toPx()),
            strokeWidth = 6.dp.toPx(),
            cap = StrokeCap.Butt,
          )
          drawLine(
            color = palette.windArrow,
            start = Offset(cx, outerTipY),
            end = Offset(cx, innerTipY - 7.dp.toPx()),
            strokeWidth = 4.2.dp.toPx(),
            cap = StrokeCap.Butt,
          )

          val head = Path().apply {
            moveTo(cx, innerTipY)
            lineTo(cx - 7.5.dp.toPx(), innerTipY - 11.dp.toPx())
            lineTo(cx + 7.5.dp.toPx(), innerTipY - 11.dp.toPx())
            close()
          }
          drawPath(head, color = palette.windArrow)
        }
      } else if (wind.isVariable) {
        drawCircle(
          color = palette.windArrow,
          radius = innerTrackR * 0.76f,
          center = Offset(cx, cy),
          style = Stroke(
            width = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
          ),
        )
      }
    }

    // Center Wind Readout Overlay Box: Top = Wind Direction (080°), Bottom = Wind Speed in knots (4 kt)
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .align(Alignment.Center)
        .testTag("wind_center_box_${calculation.designator}")
        .clip(RoundedCornerShape(4.dp))
        .clickable(onClick = onToggleUnit),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .widthIn(min = if (compactMode) 72.dp else 84.dp)
          .background(palette.fieldBackground, RoundedCornerShape(4.dp))
          .border(1.4.dp, if (crosswindExceeded) palette.tailwindNegative else palette.borderStrong, RoundedCornerShape(4.dp)),
      ) {
        Box(
          modifier = Modifier
            .widthIn(min = if (compactMode) 72.dp else 84.dp)
            .height(2.5.dp)
            .background(if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber),
        )
        Text(
          text = windDirHeader,
          color = if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber,
          fontSize = if (compactMode) 15.sp else 18.sp,
          fontWeight = FontWeight.ExtraBold,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(
            top = if (compactMode) 2.dp else 3.dp,
            bottom = if (compactMode) 1.dp else 2.dp,
            start = 6.dp,
            end = 6.dp,
          ),
        )
        androidx.compose.material3.HorizontalDivider(
          thickness = 1.dp,
          color = palette.borderStrong,
          modifier = Modifier.widthIn(min = if (compactMode) 72.dp else 84.dp, max = 98.dp),
        )
        Text(
          text = windSpeedFooter,
          color = if (gustMain != null) palette.metarAmber else palette.textPrimary,
          fontSize = if (compactMode) 14.sp else 17.sp,
          fontWeight = FontWeight.ExtraBold,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(
            top = if (compactMode) 1.dp else 2.dp,
            bottom = if (compactMode) 2.dp else 3.dp,
            start = 6.dp,
            end = 6.dp,
          ),
        )
      }
    }
  }
}
