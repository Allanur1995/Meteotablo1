package com.example.windows

import com.example.domain.BrakingQuality
import com.example.domain.FlightCategory
import com.example.domain.RouteLegAnalysis
import com.example.model.AppLanguage
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Insets
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.util.Locale
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import kotlin.math.roundToInt

/**
 * Custom-painted enroute airway corridor diagram for Windows Route Weather card.
 */
class RouteCorridorGraphicPanel : JPanel() {
  private var dep: RouteLegAnalysis? = null
  private var dest: RouteLegAnalysis? = null
  private var alt: RouteLegAnalysis? = null
  private var distanceNm: Double = 0.0
  private var courseDeg: Int = 360
  private var eteMinutes: Int = 0
  private var palette: DesktopPalette = DayDesktopPalette

  init {
    isOpaque = true
    preferredSize = Dimension(320, 84)
    minimumSize = Dimension(220, 78)
  }

  fun updateData(
    dep: RouteLegAnalysis,
    dest: RouteLegAnalysis,
    alt: RouteLegAnalysis?,
    distanceNm: Double,
    courseDeg: Int,
    eteMinutes: Int,
    palette: DesktopPalette,
  ) {
    this.dep = dep
    this.dest = dest
    this.alt = alt
    this.distanceNm = distanceNm
    this.courseDeg = courseDeg
    this.eteMinutes = eteMinutes
    this.palette = palette
    background = palette.fieldBackground
    repaint()
  }

  private fun catColor(c: FlightCategory, pal: DesktopPalette): Color = when (c) {
    FlightCategory.VFR -> pal.headwindPositive
    FlightCategory.MVFR -> pal.metarAmber
    FlightCategory.IFR -> pal.tailwindNegative
    FlightCategory.UNKNOWN -> pal.textMuted
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g.create() as Graphics2D
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

      val pal = palette
      val w = width
      val h = height
      g2.color = pal.fieldBackground
      g2.fillRoundRect(0, 0, w, h, 10, 10)
      g2.color = pal.border
      g2.drawRoundRect(0, 0, (w - 1).coerceAtLeast(1), (h - 1).coerceAtLeast(1), 10, 10)

      val d = dep ?: return
      val a = dest ?: return
      val al = alt

      val yLine = (h * 0.48f).roundToInt()
      val depX = 34
      val altX = w - 34
      val destX = if (al != null) (w * 0.65f).roundToInt() else altX

      // Airway track
      g2.color = pal.accentCyan
      g2.stroke = BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
      g2.drawLine(depX, yLine, destX, yLine)

      if (al != null) {
        g2.color = Color(pal.metarAmber.red, pal.metarAmber.green, pal.metarAmber.blue, 200)
        g2.stroke = BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(6f, 5f), 0f)
        g2.drawLine(destX, yLine, altX, yLine)
      }

      // Midpoint course & ETE label
      val midTxt = "${String.format(Locale.US, "%03d°", courseDeg)} · ${String.format(Locale.US, "%.0f", distanceNm)} NM · ${eteMinutes}m"
      g2.font = Font("Consolas", Font.BOLD, 11)
      val fmMid = g2.fontMetrics
      val midX = ((depX + destX) / 2) - (fmMid.stringWidth(midTxt) / 2)
      g2.color = pal.textSecondary
      g2.drawString(midTxt, midX.coerceIn(10, (w - fmMid.stringWidth(midTxt) - 10).coerceAtLeast(10)), yLine - 11)

      val nodes = listOfNotNull(
        Triple(depX, d.station.icao, catColor(d.category, pal)),
        Triple(destX, a.station.icao, catColor(a.category, pal)),
        al?.let { Triple(altX, it.station.icao, catColor(it.category, pal)) },
      )
      g2.font = Font("Consolas", Font.BOLD, 11)
      val fmNode = g2.fontMetrics
      nodes.forEach { (nx, icao, col) ->
        g2.color = pal.panelSurface
        g2.fillOval(nx - 9, yLine - 9, 18, 18)
        g2.color = col
        g2.fillOval(nx - 6, yLine - 6, 12, 12)
        g2.color = pal.textPrimary
        val tw = fmNode.stringWidth(icao)
        g2.drawString(icao, (nx - tw / 2).coerceIn(6, (w - tw - 6).coerceAtLeast(6)), yLine + 23)
      }
    } finally {
      g2.dispose()
    }
  }
}

/**
 * Custom-painted horizontal runway friction coefficient (μ) bar gauge.
 */
class FrictionGaugePanel : JPanel() {
  private var frictionCoeff: Double? = null
  private var quality: BrakingQuality = BrakingQuality.GOOD
  private var palette: DesktopPalette = DayDesktopPalette

  init {
    isOpaque = true
    preferredSize = Dimension(260, 22)
    minimumSize = Dimension(160, 20)
  }

  fun updateData(
    frictionCoeff: Double?,
    quality: BrakingQuality,
    palette: DesktopPalette,
  ) {
    this.frictionCoeff = frictionCoeff
    this.quality = quality
    this.palette = palette
    repaint()
  }

  private fun qualityColor(pal: DesktopPalette): Color = when (quality) {
    BrakingQuality.GOOD, BrakingQuality.NOT_REPORTED -> pal.headwindPositive
    BrakingQuality.MEDIUM_TO_GOOD -> Color(0x02, 0x84, 0xC7)
    BrakingQuality.MEDIUM -> pal.metarAmber
    BrakingQuality.MEDIUM_TO_POOR, BrakingQuality.POOR, BrakingQuality.UNRELIABLE -> pal.tailwindNegative
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g.create() as Graphics2D
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      val pal = palette
      val w = width.coerceAtLeast(24)
      val h = height.coerceAtLeast(14)

      g2.color = pal.secondaryFieldBackground
      g2.fill(RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), 10f, 10f))
      g2.color = pal.border
      g2.draw(RoundRectangle2D.Float(0f, 0f, (w - 1).toFloat(), (h - 1).toFloat(), 10f, 10f))

      val pad = 3f
      val innerW = (w - pad * 2f).coerceAtLeast(10f)
      val innerH = (h - pad * 2f).coerceAtLeast(8f)

      g2.paint = GradientPaint(
        pad,
        0f,
        Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 55),
        pad + innerW,
        0f,
        Color(pal.headwindPositive.red, pal.headwindPositive.green, pal.headwindPositive.blue, 55),
      )
      g2.fill(RoundRectangle2D.Float(pad, pad, innerW, innerH, 8f, 8f))

      val mu = frictionCoeff ?: 0.50
      val norm = ((mu - 0.10) / 0.58).coerceIn(0.05, 1.0)
      val qCol = qualityColor(pal)
      g2.color = qCol
      g2.fill(RoundRectangle2D.Float(pad, pad, (innerW * norm).toFloat(), innerH, 8f, 8f))
    } finally {
      g2.dispose()
    }
  }
}

/**
 * Interactive Recharts-style Java2D dual-series Area/Line Wind Component Analysis panel
 * displaying Headwind/Tailwind and Crosswind trends + Crosswind Limit threshold + hover tooltip.
 */
class WindComponentTrendCanvasPanel : JPanel() {
  private var series: com.example.domain.WindComponentAnalysisSeries? = null
  private var palette: DesktopPalette = DayDesktopPalette
  private var language: AppLanguage = AppLanguage.RU
  private var hoveredIndex: Int? = null

  init {
    isOpaque = true
    preferredSize = Dimension(420, 196)
    minimumSize = Dimension(260, 170)
    val mouseAdapter = object : java.awt.event.MouseAdapter() {
      override fun mouseMoved(e: java.awt.event.MouseEvent) = updateHover(e.x)
      override fun mousePressed(e: java.awt.event.MouseEvent) = updateHover(e.x)
      override fun mouseExited(e: java.awt.event.MouseEvent) {
        if (hoveredIndex != null) {
          hoveredIndex = null
          repaint()
        }
      }
    }
    addMouseMotionListener(mouseAdapter)
    addMouseListener(mouseAdapter)
  }

  private fun updateHover(mouseX: Int) {
    val s = series ?: return
    if (s.points.isEmpty()) return
    val leftPad = 42f
    val rightPad = 14f
    val plotW = (width - leftPad - rightPad).coerceAtLeast(24f)
    val ratio = ((mouseX - leftPad) / plotW).coerceIn(0f, 1f)
    val idx = (ratio * (s.points.size - 1)).roundToInt().coerceIn(0, s.points.lastIndex)
    if (hoveredIndex != idx) {
      hoveredIndex = idx
      repaint()
    }
  }

  fun updateData(
    series: com.example.domain.WindComponentAnalysisSeries,
    palette: DesktopPalette,
    language: AppLanguage,
  ) {
    this.series = series
    this.palette = palette
    this.language = language
    background = palette.fieldBackground
    repaint()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g.create() as Graphics2D
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
      val pal = palette
      val w = width.coerceAtLeast(60)
      val h = height.coerceAtLeast(60)

      g2.color = pal.fieldBackground
      g2.fill(RoundRectangle2D.Float(0f, 0f, w.toFloat(), h.toFloat(), 10f, 10f))
      g2.color = pal.border
      g2.draw(RoundRectangle2D.Float(0f, 0f, (w - 1).toFloat(), (h - 1).toFloat(), 10f, 10f))

      val s = series ?: return
      val pts = s.points
      if (pts.isEmpty()) {
        g2.color = pal.textSecondary
        g2.font = Font("Segoe UI", Font.PLAIN, 12)
        val msg = com.example.domain.LocalizationManager.pick(
          language,
          "Ожидание наблюдений METAR для анализа ветра",
          "Awaiting METAR observations for wind trend graph",
          "Şemal grafigi üçin METAR maglumatlaryna garaşylýar",
        )
        val fm = g2.fontMetrics
        g2.drawString(msg, ((w - fm.stringWidth(msg)) / 2).coerceAtLeast(10), h / 2)
        return
      }

      val yValues = buildList {
        add(0.0)
        pts.forEach {
          add(it.headwindDisplay)
          add(it.crosswindDisplay)
          it.gustCrosswindDisplay?.let { g -> add(g) }
        }
        s.crosswindLimitDisplay?.let { add(it) }
      }
      val minY = kotlin.math.min(0.0, kotlin.math.floor((yValues.minOrNull() ?: 0.0) / 5.0) * 5.0 - 2.0)
      val maxY = kotlin.math.max(10.0, kotlin.math.ceil((yValues.maxOrNull() ?: 20.0) / 5.0) * 5.0 + 2.0)
      val spanY = (maxY - minY).coerceAtLeast(5.0)

      val leftPad = 42.0
      val rightPad = 14.0
      val topPad = 14.0
      val bottomPad = 24.0
      val plotW = (w - leftPad - rightPad).coerceAtLeast(24.0)
      val plotH = (h - topPad - bottomPad).coerceAtLeast(24.0)

      fun yFor(v: Double): Double = topPad + plotH * (1.0 - ((v - minY) / spanY).coerceIn(0.0, 1.0))
      fun xFor(idx: Int): Double = if (pts.size <= 1) leftPad + plotW / 2.0 else leftPad + plotW * (idx.toDouble() / (pts.size - 1))

      // Horizontal dashed gridlines & Y ticks
      g2.font = Font("Consolas", Font.PLAIN, 10)
      val dashed = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 4f), 0f)
      for (step in 0..4) {
        val v = minY + spanY * (step / 4.0)
        val y = yFor(v)
        g2.color = Color(pal.border.red, pal.border.green, pal.border.blue, 140)
        g2.stroke = dashed
        g2.drawLine(leftPad.roundToInt(), y.roundToInt(), (leftPad + plotW).roundToInt(), y.roundToInt())
        val lbl = v.roundToInt().toString()
        val fm = g2.fontMetrics
        g2.color = pal.textMuted
        g2.drawString(lbl, (leftPad - fm.stringWidth(lbl) - 6).roundToInt().coerceAtLeast(2), (y + fm.ascent / 2.0 - 1).roundToInt())
      }

      // Zero baseline
      val zeroY = yFor(0.0)
      g2.color = pal.borderStrong
      g2.stroke = BasicStroke(1.3f)
      g2.drawLine(leftPad.roundToInt(), zeroY.roundToInt(), (leftPad + plotW).roundToInt(), zeroY.roundToInt())

      // Crosswind limit threshold dashed line
      s.crosswindLimitDisplay?.let { lim ->
        if (lim in minY..maxY) {
          val limY = yFor(lim)
          g2.color = Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 210)
          g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(7f, 5f), 0f)
          g2.drawLine(leftPad.roundToInt(), limY.roundToInt(), (leftPad + plotW).roundToInt(), limY.roundToInt())
          g2.font = Font("Consolas", Font.BOLD, 10)
          g2.drawString("MAX ${lim.roundToInt()}", leftPad.roundToInt() + 4, (limY - 4).roundToInt().coerceAtLeast(12))
        }
      }

      // Headwind area & curve + Crosswind area & curve
      val headColor = pal.headwindPositive
      val crossColor = pal.metarAmber

      if (pts.size >= 2) {
        val headArea = java.awt.geom.Path2D.Double().apply {
          moveTo(xFor(0), zeroY)
          pts.indices.forEach { i -> lineTo(xFor(i), yFor(pts[i].headwindDisplay)) }
          lineTo(xFor(pts.lastIndex), zeroY)
          closePath()
        }
        g2.paint = GradientPaint(
          0f,
          topPad.toFloat(),
          Color(headColor.red, headColor.green, headColor.blue, 72),
          0f,
          (topPad + plotH).toFloat(),
          Color(headColor.red, headColor.green, headColor.blue, 8),
        )
        g2.fill(headArea)

        val headLine = java.awt.geom.Path2D.Double().apply {
          moveTo(xFor(0), yFor(pts[0].headwindDisplay))
          for (i in 1 until pts.size) {
            val px = xFor(i - 1)
            val py = yFor(pts[i - 1].headwindDisplay)
            val cx = xFor(i)
            val cy = yFor(pts[i].headwindDisplay)
            val mx = (px + cx) / 2.0
            curveTo(mx, py, mx, cy, cx, cy)
          }
        }
        g2.color = headColor
        g2.stroke = BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.draw(headLine)

        val crossArea = java.awt.geom.Path2D.Double().apply {
          moveTo(xFor(0), zeroY)
          pts.indices.forEach { i -> lineTo(xFor(i), yFor(pts[i].crosswindDisplay)) }
          lineTo(xFor(pts.lastIndex), zeroY)
          closePath()
        }
        g2.paint = GradientPaint(
          0f,
          topPad.toFloat(),
          Color(crossColor.red, crossColor.green, crossColor.blue, 64),
          0f,
          (topPad + plotH).toFloat(),
          Color(crossColor.red, crossColor.green, crossColor.blue, 8),
        )
        g2.fill(crossArea)

        val crossLine = java.awt.geom.Path2D.Double().apply {
          moveTo(xFor(0), yFor(pts[0].crosswindDisplay))
          for (i in 1 until pts.size) {
            val px = xFor(i - 1)
            val py = yFor(pts[i - 1].crosswindDisplay)
            val cx = xFor(i)
            val cy = yFor(pts[i].crosswindDisplay)
            val mx = (px + cx) / 2.0
            curveTo(mx, py, mx, cy, cx, cy)
          }
        }
        g2.color = crossColor
        g2.stroke = BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.draw(crossLine)
      }

      // Crosshair on active/hovered point
      val activeIdx = (hoveredIndex ?: pts.lastIndex).coerceIn(0, pts.lastIndex)
      val ax = xFor(activeIdx)
      g2.color = Color(pal.accentCyan.red, pal.accentCyan.green, pal.accentCyan.blue, 140)
      g2.stroke = BasicStroke(1.2f)
      g2.drawLine(ax.roundToInt(), topPad.roundToInt(), ax.roundToInt(), (topPad + plotH).roundToInt())

      // Dots
      pts.indices.forEach { i ->
        val r = if (i == activeIdx) 4 else 3
        val hx = xFor(i).roundToInt()
        val hy = yFor(pts[i].headwindDisplay).roundToInt()
        val cy = yFor(pts[i].crosswindDisplay).roundToInt()
        g2.color = if (pts[i].isTailwind) pal.tailwindNegative else headColor
        g2.fillOval(hx - r, hy - r, r * 2, r * 2)
        g2.color = if (pts[i].limitExceeded) pal.tailwindNegative else crossColor
        g2.fillOval(hx - r, cy - r, r * 2, r * 2)
      }

      // X-axis time labels
      g2.font = Font("Consolas", Font.PLAIN, 10)
      g2.color = pal.textMuted
      val fmX = g2.fontMetrics
      buildSet {
        add(0)
        if (pts.size >= 3) add(pts.size / 2)
        add(pts.lastIndex)
      }.forEach { idx ->
        val lbl = pts[idx].observationTimeUtc.removeSuffix("Z")
        val lx = (xFor(idx) - fmX.stringWidth(lbl) / 2.0).roundToInt().coerceIn(leftPad.roundToInt(), (w - fmX.stringWidth(lbl) - 4).coerceAtLeast(4))
        g2.drawString(lbl, lx, h - 6)
      }

      // Floating tooltip readout pill in upper right
      val pt = pts[activeIdx]
      val unitLbl = s.unit.localizedLabel(language)
      val tipText = String.format(
        Locale.US,
        "%s | HW %+.1f %s | XW %.1f %s",
        pt.observationTimeUtc,
        pt.headwindDisplay,
        unitLbl,
        pt.crosswindDisplay,
        unitLbl,
      )
      g2.font = Font("Consolas", Font.BOLD, 10)
      val fmTip = g2.fontMetrics
      val tw = fmTip.stringWidth(tipText) + 12
      val tx = (w - tw - 10).coerceAtLeast(leftPad.roundToInt() + 4)
      g2.color = Color(pal.panelSurface.red, pal.panelSurface.green, pal.panelSurface.blue, 225)
      g2.fillRoundRect(tx, 6, tw, 18, 6, 6)
      g2.color = pal.borderStrong
      g2.stroke = BasicStroke(1f)
      g2.drawRoundRect(tx, 6, tw, 18, 6, 6)
      g2.color = pal.textPrimary
      g2.drawString(tipText, tx + 6, 19)
    } finally {
      g2.dispose()
    }
  }
}

class WindComponentTrendDesktopCard(
  private val onToggleWindUnit: () -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private var useReciprocal = false
  private var lastIcao: String? = null
  private var lastState: DesktopUiState? = null

  private val titleLabel = JLabel("График составляющих ветра")
  private val subLabel = JLabel("Встречный / попутный и боковой тренд")
  private val primaryBtn = JButton("35L")
  private val recipBtn = JButton("17R")
  private val unitBtn = JButton("kt")
  private val summaryLabel = JLabel(" ")
  private val canvasPanel = WindComponentTrendCanvasPanel()

  init {
    titleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    subLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    subLabel.putClientProperty("themeRole", "secondary")
    summaryLabel.font = Font("Consolas", Font.BOLD, 11)

    val headLeft = JPanel(java.awt.GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(titleLabel)
      add(subLabel)
    }
    val headRight = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 2)).apply {
      isOpaque = false
      add(primaryBtn)
      add(recipBtn)
      add(unitBtn)
    }
    val top = JPanel(BorderLayout(6, 4)).apply {
      isOpaque = false
      add(headLeft, BorderLayout.CENTER)
      add(headRight, BorderLayout.EAST)
    }
    val north = JPanel(BorderLayout(4, 4)).apply {
      isOpaque = false
      add(top, BorderLayout.NORTH)
      add(summaryLabel, BorderLayout.SOUTH)
    }
    add(north, BorderLayout.NORTH)
    add(canvasPanel, BorderLayout.CENTER)

    primaryBtn.addActionListener {
      useReciprocal = false
      lastState?.let { applyState(it) }
    }
    recipBtn.addActionListener {
      useReciprocal = true
      lastState?.let { applyState(it) }
    }
    unitBtn.addActionListener { onToggleWindUnit() }
  }

  fun customPaintedComponents(): Set<java.awt.Component> = setOf(canvasPanel)

  fun applyState(state: DesktopUiState) {
    lastState = state
    if (lastIcao != state.station.icao) {
      lastIcao = state.station.icao
      useReciprocal = false
    }
    val pal = state.palette
    val lang = state.appLanguage
    DesktopThemeHelper.styleCard(this, pal, topAccent = pal.accentCyan, padding = Insets(10, 12, 10, 12))

    val pair = state.activeRunwayPair
    val desig = if (useReciprocal) pair.reciprocalDesignator else pair.primaryDesignator
    val hdg = if (useReciprocal) pair.reciprocalHeadingDeg else pair.primaryHeadingDeg
    val series = com.example.domain.WindComponentAnalysisBuilder.build(
      station = state.station,
      runwayDesignator = desig,
      runwayHeadingDeg = hdg,
      windTrend = state.windTrend,
      weatherHistory24h = state.weatherHistory24h,
      liveWeather = state.weather,
      windUnit = state.windUnit,
      alertConfig = state.alertConfig,
    )

    titleLabel.text = com.example.domain.LocalizationManager.pick(
      lang,
      "График составляющих ветра",
      "Wind Component Analysis Graph",
      "Şemal düzüjileriniň seljerme grafigi",
    )
    subLabel.text = "${state.station.icao} · ${com.example.domain.LocalizationManager.pick(lang, "ВПП", "RWY", "UGZ")} ${series.runwayDesignator} (${String.format(Locale.US, "%03d°", series.runwayHeadingDeg)})"
    primaryBtn.text = pair.primaryDesignator
    recipBtn.text = pair.reciprocalDesignator
    unitBtn.text = state.windUnit.localizedLabel(lang)

    DesktopThemeHelper.styleButton(primaryBtn, pal, isActive = !useReciprocal, accentBorder = if (!useReciprocal) pal.accentCyan else null, padding = Insets(3, 8, 3, 8))
    DesktopThemeHelper.styleButton(recipBtn, pal, isActive = useReciprocal, accentBorder = if (useReciprocal) pal.accentCyan else null, padding = Insets(3, 8, 3, 8))
    DesktopThemeHelper.styleButton(unitBtn, pal, padding = Insets(3, 8, 3, 8))

    val uLbl = state.windUnit.localizedLabel(lang)
    summaryLabel.text = String.format(
      Locale.US,
      "%s: %+.1f %s  |  %s: %.1f %s  |  %s: %.1f %s",
      com.example.domain.LocalizationManager.pick(lang, "Встреч.", "Headwind", "Garşy"),
      series.latestHeadwindDisplay,
      uLbl,
      com.example.domain.LocalizationManager.pick(lang, "Бок.", "Cross", "Gapdal"),
      series.latestCrosswindDisplay,
      uLbl,
      com.example.domain.LocalizationManager.pick(lang, "Макс. бок.", "Peak XW", "Maks."),
      series.maxCrosswindDisplay,
      uLbl,
    )
    summaryLabel.putClientProperty("preserveForeground", true)
    summaryLabel.foreground = if (series.crosswindLimitExceededCount > 0) pal.tailwindNegative else pal.accentCyan

    canvasPanel.updateData(series, pal, lang)
  }
}

class AerodromePerformanceDesktopCard : JPanel(BorderLayout(8, 8)) {
  private val titleLabel = JLabel("Облачная база (LCL) и Высота плотности (DA)")
  private val subLabel = JLabel("")
  private val daLabel = JLabel("DA: --")
  private val cloudBaseLabel = JLabel("LCL: --")
  private val paLabel = JLabel("PA: --")
  private val isaLabel = JLabel("ΔISA: --")
  private val rhLabel = JLabel("RH / T-DP: --")
  private val ceilingCompLabel = JLabel("Ceiling: --")
  private val marginLabel = JLabel("")

  init {
    titleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    subLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    subLabel.putClientProperty("themeRole", "secondary")
    listOf(daLabel, cloudBaseLabel, paLabel, isaLabel, rhLabel, ceilingCompLabel, marginLabel).forEach {
      it.font = Font("Consolas", Font.BOLD, 12)
    }

    val head = JPanel(java.awt.GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(titleLabel)
      add(subLabel)
    }
    val grid = JPanel(java.awt.GridLayout(3, 2, 8, 6)).apply {
      isOpaque = false
      add(daLabel)
      add(cloudBaseLabel)
      add(paLabel)
      add(isaLabel)
      add(rhLabel)
      add(ceilingCompLabel)
    }
    add(head, BorderLayout.NORTH)
    add(grid, BorderLayout.CENTER)
    add(marginLabel, BorderLayout.SOUTH)
  }

  fun applyState(state: DesktopUiState) {
    val pal = state.palette
    val lang = state.appLanguage
    val perf = com.example.domain.AviationPerformanceCalculator.calculate(state.station, state.weather)
    val lowCloudBase = (perf.calculatedCloudBaseMeters ?: Int.MAX_VALUE) <= 450
    val hasWarn = perf.highDensityAltitudeWarning || perf.fogRiskWarning || perf.icingRiskWarning || lowCloudBase
    DesktopThemeHelper.styleCard(
      this,
      pal,
      topAccent = if (hasWarn) pal.metarAmber else pal.headwindPositive,
      padding = Insets(10, 12, 10, 12),
    )

    titleLabel.text = com.example.domain.LocalizationManager.pick(
      lang,
      "Облачная база (LCL) и Высота плотности (DA)",
      "Cloud Base (LCL) & Density Altitude (DA)",
      "Bulut esasy (LCL) we Dykyzlyk beýikligi (DA)",
    )
    subLabel.text = "${state.station.icao} · ${com.example.domain.LocalizationManager.pick(lang, "Превыш.", "Elev", "Beýik.")} ${com.example.domain.UnitConverter.formatElevation(state.station.elevationMeters, state.cloudAltitudeUnit)} · ${perf.advisorySummary(lang)}"
    daLabel.text = "DA: ${perf.densityAltitudeFeet?.let { "$it ft (${com.example.domain.UnitConverter.feetToMeters(it)} m)" } ?: "--"}"
    cloudBaseLabel.text = if (perf.calculatedCloudBaseMeters != null && perf.calculatedCloudBaseFeet != null) {
      val lclPrefix = com.example.domain.LocalizationManager.pick(lang, "База LCL", "LCL Base", "LCL Esas")
      if (state.cloudAltitudeUnit == com.example.model.CloudAltitudeUnit.METERS) {
        "$lclPrefix: ${perf.calculatedCloudBaseMeters} m (${perf.calculatedCloudBaseFeet} ft)"
      } else {
        "$lclPrefix: ${perf.calculatedCloudBaseFeet} ft (${perf.calculatedCloudBaseMeters} m)"
      }
    } else {
      "${com.example.domain.LocalizationManager.pick(lang, "База LCL", "LCL Base", "LCL Esas")}: --"
    }
    cloudBaseLabel.putClientProperty("preserveForeground", true)
    cloudBaseLabel.foreground = if (lowCloudBase) pal.metarAmber else pal.headwindPositive

    paLabel.text = "PA: ${perf.pressureAltitudeFeet?.let { "$it ft (${com.example.domain.UnitConverter.feetToMeters(it)} m)" } ?: "--"}"
    isaLabel.text = "ΔISA: ${perf.isaDeviationC?.let { String.format(Locale.US, "%+d °C", it) } ?: "--"}"
    rhLabel.text = "RH: ${perf.relativeHumidityPercent?.let { "$it%" } ?: "--"} · Δ(T-DP): ${perf.dewPointSpreadC?.let { "$it°C" } ?: "--"}"
    val (cVal, cUnit) = com.example.domain.UnitConverter.formatCeilingValueAndUnit(
      state.weather.ceilingMeters,
      state.weather.ceilingFeet,
      state.weather.isCavok,
      state.cloudAltitudeUnit,
    )
    ceilingCompLabel.text = "${com.example.domain.LocalizationManager.pick(lang, "ВНГО факт", "Obs Ceil", "Faktiki")}: $cVal $cUnit"

    val limKt = if (state.alertConfig.crosswindWarningEnabled && state.alertConfig.maxCrosswindKt > 0) state.alertConfig.maxCrosswindKt else 25
    val curXwKt = state.primaryRunwayCalc.crosswindKt
    val marginPct = (((limKt - curXwKt) / limKt.toDouble()) * 100.0).toInt().coerceIn(-100, 100)
    marginLabel.text = String.format(
      Locale.US,
      "%s (%s): %.1f / %d kt (%d%%)",
      com.example.domain.LocalizationManager.pick(lang, "Запас бокового ветра", "Crosswind Margin", "Gapdal ätiýaçlyk"),
      state.alertConfig.resolvedAircraftName(lang),
      curXwKt,
      limKt,
      marginPct,
    )
    marginLabel.putClientProperty("preserveForeground", true)
    marginLabel.foreground = if (marginPct < 0) pal.tailwindNegative else if (marginPct < 25) pal.metarAmber else pal.headwindPositive
  }
}

