package com.example.windows

import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AppLanguage
import com.example.model.RunwayCalculation
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Polygon
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.geom.Arc2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.util.Locale
import javax.swing.JPanel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive D3-style Dynamic Wind Vector & Crosswind Compass Rose panel for Windows Desktop.
 * Mirrors the Android D3WindCompassRoseCard with safe/exceedance crosswind limits,
 * gust ring, variable wind sector, orthogonal headwind/crosswind vector legs, and unit cycling.
 */
class WindVectorCompassPanel(
  private val onToggleUnit: () -> Unit = {},
) : JPanel() {

  private var calculation: RunwayCalculation? = null
  private var wind: WindData = WindData(directionDeg = null, isVariable = false, isCalm = true, speedKt = 0, speedMps = 0.0)
  private var windUnit: WindSpeedUnit = WindSpeedUnit.KT
  private var palette: DesktopPalette = DayDesktopPalette
  private var maxCrosswindKt: Int = 35
  private var language: AppLanguage = AppLanguage.RU
  private var hoverPoint: Point? = null

  init {
    isOpaque = true
    preferredSize = Dimension(340, 260)
    minimumSize = Dimension(260, 210)
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

    addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent) {
        onToggleUnit()
      }

      override fun mouseExited(e: MouseEvent) {
        hoverPoint = null
        repaint()
      }
    })

    addMouseMotionListener(object : MouseMotionAdapter() {
      override fun mouseMoved(e: MouseEvent) {
        hoverPoint = e.point
        repaint()
      }
    })
  }

  fun updateData(
    calculation: RunwayCalculation,
    wind: WindData,
    windUnit: WindSpeedUnit,
    palette: DesktopPalette,
    maxCrosswindKt: Int = 35,
    language: AppLanguage = AppLanguage.RU,
  ) {
    this.calculation = calculation
    this.wind = wind
    this.windUnit = windUnit
    this.palette = palette
    this.maxCrosswindKt = maxCrosswindKt.coerceIn(5, 80)
    this.language = language
    background = palette.panelSurface
    toolTipText = LocalizationManager.pick(
      language,
      "Клик для смены единицы ветра (kt / м/с / км/ч)",
      "Click to cycle wind unit (kt / m/s / km/h)",
      "Ýel birligini üýtgetmek üçin basyň (kt / m/s / km/sag)",
    )
    repaint()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g.create() as Graphics2D
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

      val w = width
      val h = height
      val pal = palette

      // Background card & border
      g2.color = pal.panelSurface
      g2.fillRect(0, 0, w, h)
      g2.color = pal.border
      g2.drawRect(0, 0, w - 1, h - 1)
      g2.color = pal.accentCyan
      g2.fillRect(1, 1, max(0, w - 2), 2)

      val calc = calculation
      val rwyHeading = calc?.headingDeg ?: 354
      val rwyDesignator = calc?.designator ?: "35L"

      val xwindKt = abs(calc?.crosswindKt ?: 0.0)
      val gustXwindKt = when {
        wind.gustKt == null -> 0.0
        wind.speedKt > 0 -> xwindKt * (wind.gustKt!!.toDouble() / wind.speedKt.toDouble())
        else -> wind.gustKt!!.toDouble()
      }
      val effectiveMaxXwKt = max(xwindKt, gustXwindKt)
      val isLimitExceeded = effectiveMaxXwKt > maxCrosswindKt.toDouble()

      // Header row
      g2.font = Font("SansSerif", Font.BOLD, 12)
      g2.color = pal.textPrimary
      val titleStr = LocalizationManager.pick(
        language,
        "Роза векторов · ВПП $rwyDesignator (${rwyHeading}°)",
        "Wind Vector Rose · RWY $rwyDesignator (${rwyHeading}°)",
        "Ýel wektory · ZPG $rwyDesignator (${rwyHeading}°)",
      )
      g2.drawString(titleStr, 10, 19)

      // Right badge (Limit / Unit)
      val unitPill = windUnit.localizedLabel(language)
      g2.font = Font("Monospaced", Font.BOLD, 11)
      val pillW = g2.fontMetrics.stringWidth(unitPill) + 12
      val pillX = w - pillW - 10
      g2.color = pal.secondaryFieldBackground
      g2.fill(RoundRectangle2D.Double(pillX.toDouble(), 6.0, pillW.toDouble(), 18.0, 6.0, 6.0))
      g2.color = pal.borderStrong
      g2.draw(RoundRectangle2D.Double(pillX.toDouble(), 6.0, pillW.toDouble(), 18.0, 6.0, 6.0))
      g2.color = pal.accentCyan
      g2.drawString(unitPill, pillX + 6, 19)

      if (isLimitExceeded) {
        val warnTxt = LocalizationManager.pick(language, "БОК. ЛИМИТ!", "XW LIMIT!", "GAPDAL ÇÄK!")
        val warnW = g2.fontMetrics.stringWidth(warnTxt) + 10
        val warnX = pillX - warnW - 6
        g2.color = Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 45)
        g2.fill(RoundRectangle2D.Double(warnX.toDouble(), 6.0, warnW.toDouble(), 18.0, 6.0, 6.0))
        g2.color = pal.tailwindNegative
        g2.draw(RoundRectangle2D.Double(warnX.toDouble(), 6.0, warnW.toDouble(), 18.0, 6.0, 6.0))
        g2.drawString(warnTxt, warnX + 5, 19)
      }

      // Compute dial center & radius (leaving top for title, bottom for telemetry strip)
      val topMargin = 28
      val bottomMargin = 42
      val availW = (w - 20).coerceAtLeast(100)
      val availH = (h - topMargin - bottomMargin).coerceAtLeast(100)
      val outerR = min(availW, availH) * 0.44f
      val cx = w / 2.0f
      val cy = topMargin + availH / 2.0f

      val speedVal = max(wind.speedKt, wind.gustKt ?: wind.speedKt).coerceAtLeast(10)
      val scaleMaxKt = (((speedVal + 5) / 10.0).let { kotlin.math.ceil(it) } * 10.0).coerceIn(20.0, 80.0)

      // 1. Safe corridor & exceedance shading
      val rwRad = Math.toRadians(rwyHeading.toDouble() - 90.0)
      val limitRatio = (maxCrosswindKt.toDouble() / scaleMaxKt).coerceIn(0.1, 1.0)
      val halfCorridorPx = (outerR * limitRatio).toFloat()

      val oldClip = g2.clip
      g2.clip(java.awt.geom.Ellipse2D.Float(cx - outerR, cy - outerR, outerR * 2, outerR * 2))

      // Subtle red tint for exceedance outer area if crosswind limit is small enough to appear inside dial
      if (limitRatio < 0.99) {
        g2.color = Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 24)
        g2.fillRect((cx - outerR).toInt(), (cy - outerR).toInt(), (outerR * 2).toInt(), (outerR * 2).toInt())

        // Rotated safe corridor along runway axis
        val corridorTf = g2.transform
        g2.rotate(rwRad + PI / 2.0, cx.toDouble(), cy.toDouble())
        g2.color = pal.panelSurface
        g2.fillRect(
          (cx - halfCorridorPx).toInt(),
          (cy - outerR * 1.2f).toInt(),
          (halfCorridorPx * 2f).toInt(),
          (outerR * 2.4f).toInt(),
        )
        g2.color = Color(pal.headwindPositive.red, pal.headwindPositive.green, pal.headwindPositive.blue, 26)
        g2.fillRect(
          (cx - halfCorridorPx).toInt(),
          (cy - outerR * 1.2f).toInt(),
          (halfCorridorPx * 2f).toInt(),
          (outerR * 2.4f).toInt(),
        )
        g2.color = Color(pal.headwindPositive.red, pal.headwindPositive.green, pal.headwindPositive.blue, 140)
        g2.stroke = BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 4f), 0f)
        g2.drawLine((cx - halfCorridorPx).toInt(), (cy - outerR).toInt(), (cx - halfCorridorPx).toInt(), (cy + outerR).toInt())
        g2.drawLine((cx + halfCorridorPx).toInt(), (cy - outerR).toInt(), (cx + halfCorridorPx).toInt(), (cy + outerR).toInt())
        g2.transform = corridorTf
      }
      g2.clip = oldClip

      // 2. Concentric speed rings
      val ringFractions = listOf(0.33f, 0.66f, 1.0f)
      ringFractions.forEachIndexed { idx, frac ->
        val r = outerR * frac
        g2.color = if (idx == 2) pal.compassStroke else pal.border
        g2.stroke = BasicStroke(if (idx == 2) 1.6f else 0.9f)
        g2.draw(java.awt.geom.Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2))
        if (idx < 2) {
          val ringKt = (scaleMaxKt * frac).roundToInt()
          val ringDisp = UnitConverter.formatWindSpeedValue(ringKt, windUnit).toString()
          g2.font = Font("Monospaced", Font.PLAIN, 9)
          g2.color = pal.textMuted
          g2.drawString(ringDisp, (cx + 3).toInt(), (cy - r + 10).toInt())
        }
      }

      // 3. Compass ticks & N/E/S/W labels
      for (deg in 0 until 360 step 10) {
        val rad = Math.toRadians(deg.toDouble() - 90.0)
        val isMajor = deg % 30 == 0
        val innerTick = if (isMajor) outerR - 8f else outerR - 4f
        g2.color = if (isMajor) pal.compassStroke else pal.border
        g2.stroke = BasicStroke(if (isMajor) 1.4f else 0.8f)
        g2.drawLine(
          (cx + cos(rad) * innerTick).roundToInt(),
          (cy + sin(rad) * innerTick).roundToInt(),
          (cx + cos(rad) * outerR).roundToInt(),
          (cy + sin(rad) * outerR).roundToInt(),
        )
      }

      g2.font = Font("SansSerif", Font.BOLD, 10)
      listOf(0 to "N", 90 to "E", 180 to "S", 270 to "W").forEach { (deg, lbl) ->
        val rad = Math.toRadians(deg.toDouble() - 90.0)
        val lr = outerR + 10f
        val fm = g2.fontMetrics
        g2.color = if (deg == 0) pal.metarAmber else pal.textSecondary
        val lx = (cx + cos(rad) * lr - fm.stringWidth(lbl) / 2.0).roundToInt()
        val ly = (cy + sin(rad) * lr + fm.ascent / 2.0 - 1).roundToInt()
        g2.drawString(lbl, lx, ly)
      }

      // 4. Active runway strip centered at (cx, cy)
      val savedTf = g2.transform
      g2.rotate(rwRad + PI / 2.0, cx.toDouble(), cy.toDouble())
      val rwyLen = outerR * 1.48f
      val rwyWid = max(14f, outerR * 0.17f)
      g2.color = pal.runwayFill
      g2.fill(RoundRectangle2D.Float(cx - rwyWid / 2f, cy - rwyLen / 2f, rwyWid, rwyLen, 4f, 4f))
      g2.color = pal.runwayStroke
      g2.stroke = BasicStroke(1.3f)
      g2.draw(RoundRectangle2D.Float(cx - rwyWid / 2f, cy - rwyLen / 2f, rwyWid, rwyLen, 4f, 4f))
      g2.color = pal.textMuted
      g2.stroke = BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(5f, 5f), 0f)
      g2.drawLine(cx.roundToInt(), (cy - rwyLen / 2f + 10).roundToInt(), cx.roundToInt(), (cy + rwyLen / 2f - 10).roundToInt())
      g2.transform = savedTf

      // 5. Variable wind sector (if VRB or varMinDeg..varMaxDeg)
      val varMin = wind.variableFromDeg
      val varMax = wind.variableToDeg
      if (wind.isVariable && !wind.isCalm && varMin == null) {
        g2.color = Color(pal.windArrow.red, pal.windArrow.green, pal.windArrow.blue, 34)
        val vR = (outerR * (wind.speedKt / scaleMaxKt).coerceIn(0.15, 0.95)).toFloat()
        g2.fill(java.awt.geom.Ellipse2D.Float(cx - vR, cy - vR, vR * 2, vR * 2))
      } else if (varMin != null && varMax != null) {
        var span = (varMax - varMin + 360) % 360
        if (span == 0) span = 60
        val startSwingDeg = 90.0 - varMin.toDouble()
        val arcR = (outerR * (max(wind.speedKt, 6) / scaleMaxKt).coerceIn(0.25, 0.96)).toFloat()
        g2.color = Color(pal.windArrow.red, pal.windArrow.green, pal.windArrow.blue, 48)
        g2.fill(Arc2D.Double((cx - arcR).toDouble(), (cy - arcR).toDouble(), (arcR * 2).toDouble(), (arcR * 2).toDouble(), startSwingDeg, -span.toDouble(), Arc2D.PIE))
      }

      // 6. Dynamic Wind Vector + Gust Ring + Orthogonal Headwind/Crosswind legs
      val wDir = wind.directionDeg
      if (wDir != null && wind.speedKt > 0 && !wind.isCalm) {
        val wRad = Math.toRadians(wDir.toDouble() - 90.0)
        val speedRatio = (wind.speedKt / scaleMaxKt).coerceIn(0.14, 1.0)
        val tipR = (outerR * speedRatio).toFloat()
        val tipX = (cx + cos(wRad) * tipR).toFloat()
        val tipY = (cy + sin(wRad) * tipR).toFloat()

        // Dashed gust outer ring
        val gKt = wind.gustKt
        if (gKt != null && gKt > wind.speedKt) {
          val gustR = (outerR * (gKt / scaleMaxKt).coerceIn(speedRatio + 0.05, 1.0)).toFloat()
          g2.color = Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 170)
          g2.stroke = BasicStroke(1.3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 3f), 0f)
          g2.draw(java.awt.geom.Ellipse2D.Float(cx - gustR, cy - gustR, gustR * 2, gustR * 2))
        }

        // Orthogonal projection point onto runway axis:
        val ux = cos(rwRad).toFloat()
        val uy = sin(rwRad).toFloat()
        val dx = tipX - cx
        val dy = tipY - cy
        val projDot = dx * ux + dy * uy
        val projX = cx + ux * projDot
        val projY = cy + uy * projDot

        // Headwind / Tailwind leg along runway axis from center to (projX, projY)
        val isHeadwind = (calc?.headwindKt ?: 0.0) >= 0.0
        g2.color = if (isHeadwind) pal.headwindPositive else pal.tailwindNegative
        g2.stroke = BasicStroke(2.2f)
        g2.drawLine(cx.roundToInt(), cy.roundToInt(), projX.roundToInt(), projY.roundToInt())

        // Crosswind leg perpendicular from (projX, projY) to wind vector tip
        g2.color = if (isLimitExceeded) pal.tailwindNegative else pal.metarAmber
        g2.stroke = BasicStroke(1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 3f), 0f)
        g2.drawLine(projX.roundToInt(), projY.roundToInt(), tipX.roundToInt(), tipY.roundToInt())

        // Main wind vector arrow from center outward toward wind FROM bearing
        g2.color = pal.windArrow
        g2.stroke = BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine(cx.roundToInt(), cy.roundToInt(), tipX.roundToInt(), tipY.roundToInt())

        // Arrowhead at (tipX, tipY)
        val arrowAngle = atan2((tipY - cy).toDouble(), (tipX - cx).toDouble())
        val aLen = 9.0
        val poly = Polygon().apply {
          addPoint(tipX.roundToInt(), tipY.roundToInt())
          addPoint((tipX - aLen * cos(arrowAngle - 0.42)).roundToInt(), (tipY - aLen * sin(arrowAngle - 0.42)).roundToInt())
          addPoint((tipX - aLen * cos(arrowAngle + 0.42)).roundToInt(), (tipY - aLen * sin(arrowAngle + 0.42)).roundToInt())
        }
        g2.fill(poly)

        // Small node at tip
        g2.color = pal.panelSurface
        g2.fillOval(tipX.roundToInt() - 2, tipY.roundToInt() - 2, 4, 4)
      } else {
        // Calm center ring
        g2.color = pal.headwindPositive
        g2.stroke = BasicStroke(1.8f)
        g2.draw(java.awt.geom.Ellipse2D.Float(cx - 12f, cy - 12f, 24f, 24f))
        g2.font = Font("SansSerif", Font.BOLD, 10)
        val calmTxt = LocalizationManager.pick(language, "ШТИЛЬ", "CALM", "ASUDA")
        val cw = g2.fontMetrics.stringWidth(calmTxt)
        g2.drawString(calmTxt, (cx - cw / 2f).roundToInt(), (cy + 4f).roundToInt())
      }

      // 7. Bottom component telemetry strip
      val barY = h - 34
      g2.color = pal.secondaryFieldBackground
      g2.fillRect(1, barY, max(0, w - 2), 33)
      g2.color = pal.border
      g2.drawLine(1, barY, w - 2, barY)

      val hwVal = calc?.headwindKt ?: 0.0
      val xwAbs = abs(calc?.crosswindKt ?: 0.0)
      val hwLabel = if (hwVal >= 0) {
        LocalizationManager.pick(language, "Встречн.", "Headwind", "Garşy")
      } else {
        LocalizationManager.pick(language, "Попутн.", "Tailwind", "Arka")
      }
      val xwLabel = LocalizationManager.pick(language, "Боковой", "Crosswind", "Gapdal")
      val limLabel = LocalizationManager.pick(language, "Лимит", "Limit", "Çäk")
      val gustLabel = wind.gustKt?.let {
        " G${UnitConverter.formatWindSpeedValue(it, windUnit)}"
      }.orEmpty()
      val hwFormatted = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(abs(hwVal), windUnit))
      val xwFormatted = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(xwAbs, windUnit))

      g2.font = Font("SansSerif", Font.PLAIN, 10)
      g2.color = pal.textSecondary
      g2.drawString("$hwLabel:", 10, barY + 13)
      g2.font = Font("Monospaced", Font.BOLD, 11)
      g2.color = if (hwVal >= 0) pal.headwindPositive else pal.tailwindNegative
      g2.drawString("$hwFormatted $unitPill", 10, barY + 27)

      val midX = w / 2 - 42
      g2.font = Font("SansSerif", Font.PLAIN, 10)
      g2.color = pal.textSecondary
      g2.drawString("$xwLabel ($limLabel ${UnitConverter.formatWindSpeedValue(maxCrosswindKt, windUnit)}):", midX, barY + 13)
      g2.font = Font("Monospaced", Font.BOLD, 11)
      g2.color = if (isLimitExceeded) pal.tailwindNegative else pal.metarAmber
      g2.drawString("$xwFormatted $unitPill$gustLabel", midX, barY + 27)

      // 8. Interactive hover angle readout
      val hp = hoverPoint
      if (hp != null && hp.y in topMargin..barY) {
        val dx = (hp.x - cx).toDouble()
        val dy = (hp.y - cy).toDouble()
        val dist = kotlin.math.hypot(dx, dy)
        if (dist <= outerR * 1.1) {
          var brg = Math.toDegrees(atan2(dy, dx)) + 90.0
          if (brg < 0) brg += 360.0
          val hovKt = ((dist / outerR) * scaleMaxKt).roundToInt().coerceIn(0, 120)
          val hovDisp = UnitConverter.formatWindSpeedValue(hovKt, windUnit).toString()
          val tip = String.format(Locale.US, "%03d° / %s %s", brg.roundToInt() % 360, hovDisp, unitPill)
          g2.font = Font("Monospaced", Font.BOLD, 10)
          val tw = g2.fontMetrics.stringWidth(tip) + 10
          val tx = (hp.x + 10).coerceAtMost(w - tw - 6)
          val ty = (hp.y - 10).coerceIn(28, barY - 6)
          g2.color = Color(pal.secondaryFieldBackground.red, pal.secondaryFieldBackground.green, pal.secondaryFieldBackground.blue, 235)
          g2.fill(RoundRectangle2D.Double(tx.toDouble(), (ty - 14).toDouble(), tw.toDouble(), 18.0, 5.0, 5.0))
          g2.color = pal.borderStrong
          g2.draw(RoundRectangle2D.Double(tx.toDouble(), (ty - 14).toDouble(), tw.toDouble(), 18.0, 5.0, 5.0))
          g2.color = pal.textPrimary
          g2.drawString(tip, tx + 5, ty - 1)
        }
      }
    } finally {
      g2.dispose()
    }
  }
}
