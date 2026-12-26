package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CatMinimumEvaluation
import com.example.domain.Runway3dApproachAnalyzer
import com.example.domain.WindShearEvaluation
import com.example.domain.WindShearRiskLevel
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tan

@Composable
fun RunwayGlideslopeProfileView(
  runwayDesignator: String,
  glideAngleDeg: Float,
  approachSpeedKt: Int,
  headwindKt: Double,
  approachPhase: Float,
  windFlowPhase: Float,
  catEval: CatMinimumEvaluation,
  shearEval: WindShearEvaluation,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val textMeasurer = rememberTextMeasurer()

  val groundSpeedKt = (approachSpeedKt - headwindKt).coerceAtLeast(35.0)
  val vsFpm = Runway3dApproachAnalyzer.computeGlidepathVerticalSpeedFpm(groundSpeedKt, glideAngleDeg)
  val devCode = Runway3dApproachAnalyzer.classifyGlideDeviation(glideAngleDeg)
  val devText = when (devCode) {
    0 -> tr("НА ГЛИССАДЕ", "ON GP", "GLISSADADA")
    1 -> tr("ВЫШЕ", "HIGH", "ÝOKARDA")
    else -> tr("НИЖЕ", "LOW", "PESDE")
  }
  val devColor = when (devCode) {
    0 -> palette.headwindPositive
    1 -> palette.metarAmber
    else -> palette.tailwindNegative
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(Color(0xFF0A111A))
      .border(1.dp, palette.borderStrong, RoundedCornerShape(6.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp)
      .testTag("runway_3d_side_profile_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = tr(
          "ПРОФИЛЬ ГЛИССАДЫ · RWY $runwayDesignator · ${catEval.category.label} DH ${catEval.category.dhFeet} ft",
          "GLIDESLOPE PROFILE · RWY $runwayDesignator · ${catEval.category.label} DH ${catEval.category.dhFeet} ft",
          "GLISSADA PROFILI · RWY $runwayDesignator · ${catEval.category.label} DH ${catEval.category.dhFeet} ft",
        ),
        color = Color(0xFFCBD5E1),
        fontSize = 9.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = String.format(Locale.US, "%s · %.1f° · %d fpm", devText, glideAngleDeg, vsFpm),
        color = devColor,
        fontSize = 9.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
      )
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(104.dp),
    ) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .testTag("runway_3d_side_profile_canvas"),
      ) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        // World Z: -2000m (approach) to +850m (TDZ), World Y: 0..160m AGL
        val minZ = -2000f
        val maxZ = 850f
        val maxY = 155f
        val groundY = h - 18f
        val topPad = 8f

        fun toX(z: Float): Float = ((z - minZ) / (maxZ - minZ)) * w
        fun toY(altM: Float): Float = (groundY - (altM / maxY) * (groundY - topPad)).coerceIn(2f, groundY)

        // Subtle atmospheric gradient
        drawRect(
          brush = Brush.verticalGradient(listOf(Color(0xFF060C16), Color(0xFF101D2E))),
          size = Size(w, groundY),
        )

        // Altitude reference grid lines (100ft, 200ft, 300ft, 400ft)
        listOf(100, 200, 300, 400).forEach { ft ->
          val yPx = toY(ft * 0.3048f)
          drawLine(
            color = Color(0x2894A3B8),
            start = Offset(0f, yPx),
            end = Offset(w, yPx),
            strokeWidth = 0.8f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f), 0f),
          )
          val lbl = textMeasurer.measure(
            "${ft}ft",
            TextStyle(color = Color(0x8894A3B8), fontSize = 8.sp, fontFamily = FontFamily.Monospace),
          )
          drawText(lbl, topLeft = Offset(3f, yPx - lbl.size.height - 1f))
        }

        // Low-level Wind Shear / Gust Band (0..400 ft AGL)
        if (shearEval.isActive) {
          val shearColor = if (shearEval.level == WindShearRiskLevel.SEVERE) Color(0xFFFF3B30) else Color(0xFFFFB74D)
          val bandTop = toY(115f)
          drawRect(
            color = shearColor.copy(alpha = 0.14f + 0.06f * sin(windFlowPhase * 2f * PI.toFloat())),
            topLeft = Offset(0f, bandTop),
            size = Size(toX(200f), groundY - bandTop),
          )
          // Animated horizontal shear wave lines
          for (rowIdx in 0..2) {
            val altM = 28f + rowIdx * 34f
            val waveY = toY(altM)
            val path = Path()
            val offsetPhase = (windFlowPhase + rowIdx * 0.33f) * 2f * PI.toFloat()
            for (step in 0..18) {
              val z = minZ + (step / 18f) * (200f - minZ)
              val sx = toX(z)
              val sy = waveY + sin(step * 0.9f + offsetPhase) * 3.5f
              if (step == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            drawPath(path, color = shearColor.copy(alpha = 0.65f), style = Stroke(width = 1.4f))
          }
        }

        // Ground line & Runway Slab (0..850m) + TDZ highlight
        drawRect(color = Color(0xFF1A252E), topLeft = Offset(0f, groundY), size = Size(w, h - groundY))
        drawLine(Color(0xFF64748B), Offset(0f, groundY), Offset(w, groundY), strokeWidth = 1.4f)
        val thrX = toX(0f)
        val tdzEndX = toX(850f)
        drawRect(color = Color(0xFF334155), topLeft = Offset(thrX, groundY - 3f), size = Size(tdzEndX - thrX, 6f))
        // Green threshold dot
        drawCircle(Color(0xFF00E676), radius = 3.5f, center = Offset(thrX, groundY))
        val thrLbl = textMeasurer.measure(
          "THR",
          TextStyle(color = Color(0xFF00E676), fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
        )
        drawText(thrLbl, topLeft = Offset(thrX - thrLbl.size.width / 2f, groundY + 4f))

        // Ideal 3.0° Glideslope wedge (aiming at +280m TDZ)
        val aimZ = 280f
        val idealStartAlt = (aimZ - minZ) * tan(Math.toRadians(3.0)).toFloat()
        val highStartAlt = (aimZ - minZ) * tan(Math.toRadians(3.35)).toFloat()
        val lowStartAlt = (aimZ - minZ) * tan(Math.toRadians(2.65)).toFloat()
        val wedgePath = Path().apply {
          moveTo(toX(minZ), toY(highStartAlt))
          lineTo(toX(aimZ), groundY)
          lineTo(toX(minZ), toY(lowStartAlt))
          close()
        }
        drawPath(wedgePath, color = Color(0x1E00E676))
        drawLine(
          color = Color(0xCC00E676),
          start = Offset(toX(minZ), toY(idealStartAlt)),
          end = Offset(toX(aimZ), groundY),
          strokeWidth = 1.6f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
        )

        // Active CAT I / II / III Decision Height Gate
        val gateZ = aimZ - catEval.category.gateDistanceBeforeThresholdM
        val gateX = toX(gateZ)
        val gateTopY = toY(catEval.category.dhMeters)
        val gateColor = if (catEval.isAboveMinimums) Color(0xFFFFB74D) else Color(0xFFFF3B30)
        drawLine(
          color = gateColor,
          start = Offset(gateX, gateTopY),
          end = Offset(gateX, groundY),
          strokeWidth = 2.0f,
        )
        drawCircle(gateColor, radius = 3.5f, center = Offset(gateX, gateTopY))
        val dhLbl = textMeasurer.measure(
          "DH ${catEval.category.dhFeet}'",
          TextStyle(color = gateColor, fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
        )
        drawText(dhLbl, topLeft = Offset((gateX - dhLbl.size.width / 2f).coerceIn(2f, w - dhLbl.size.width - 2f), (gateTopY - 12f).coerceAtLeast(1f)))

        // Actual Camera Glidepath Line & Animated Aircraft Marker
        val actualStartAlt = (aimZ - minZ) * tan(Math.toRadians(glideAngleDeg.toDouble())).toFloat()
        drawLine(
          color = devColor.copy(alpha = 0.85f),
          start = Offset(toX(minZ), toY(actualStartAlt)),
          end = Offset(toX(aimZ), groundY),
          strokeWidth = 2.0f,
        )
        val acZ = minZ + approachPhase * (aimZ - minZ)
        val acAlt = (aimZ - acZ) * tan(Math.toRadians(glideAngleDeg.toDouble())).toFloat()
        val acPos = Offset(toX(acZ), toY(acAlt))
        drawCircle(devColor.copy(alpha = 0.3f), radius = 8f, center = acPos)
        drawLine(
          color = Color.White,
          start = Offset(acPos.x - 8f, acPos.y - 2f),
          end = Offset(acPos.x + 8f, acPos.y + 2f),
          strokeWidth = 2.8f,
          cap = StrokeCap.Round,
        )
        drawCircle(Color.White, radius = 2.5f, center = acPos)
      }
    }
  }
}
