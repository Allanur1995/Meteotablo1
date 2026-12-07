package com.example.windows

import com.example.data.AirportCatalog
import com.example.domain.D3TrendChartPoint
import com.example.domain.D3TrendsChartDataBuilder
import com.example.domain.D3TrendsDashboardModel
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AppLanguage
import com.example.model.PressureUnit
import com.example.model.UnitSystem
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.geom.Path2D
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.SwingConstants
import javax.swing.table.DefaultTableModel
import kotlin.math.roundToInt

private enum class DesktopTrendChartMode {
  WIND_DIR,
  WIND_VIS,
  WIND_QNH,
}

class WindPressure24hChartPanel(
  private val onBackToBoard: () -> Unit,
  private val onSelectAirport: (String) -> Unit,
  private val onRefreshHistory: (String) -> Unit,
  private val onSelectUnitSystem: (UnitSystem) -> Unit,
  private val onOpenExport: () -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private val headerPanel = JPanel(BorderLayout(8, 4))
  private val titleLabel = JLabel("24ч История и Тренды ветра / QNH", SwingConstants.LEFT).apply {
    font = Font("Segoe UI", Font.BOLD, 15)
  }
  private val subtitleLabel = JLabel("", SwingConstants.LEFT).apply {
    font = Font("Consolas", Font.PLAIN, 11)
  }
  private val modeToggleBtn = JButton("Тренд: Скорость + Напр. °")
  private val windowButtons = listOf(3, 6, 12, 24).associateWith { hrs ->
    JButton("${hrs}ч")
  }
  private val backBtn = JButton("← На табло")
  private val refreshBtn = JButton("Обновить 24ч")
  private val unitToggleBtn = JButton("Metric / Imperial")
  private val exportBtn = JButton("Экспорт TXT / HTML")

  private val airportChipsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4))
  private val windKpiValue = JLabel("--", SwingConstants.LEFT).apply {
    font = Font("Consolas", Font.BOLD, 14)
  }
  private val visKpiValue = JLabel("--", SwingConstants.LEFT).apply {
    font = Font("Consolas", Font.BOLD, 14)
  }
  private val qnhKpiValue = JLabel("--", SwingConstants.LEFT).apply {
    font = Font("Consolas", Font.BOLD, 14)
  }
  private val countKpiValue = JLabel("--", SwingConstants.LEFT).apply {
    font = Font("Consolas", Font.BOLD, 14)
  }
  private val kpiRow = JPanel(GridLayout(1, 4, 8, 4))
  private val windKpiTitle = JLabel("Ветер и направление").apply { font = Font("Segoe UI", Font.BOLD, 11) }
  private val visKpiTitle = JLabel("Видимость").apply { font = Font("Segoe UI", Font.BOLD, 11) }
  private val qnhKpiTitle = JLabel("Давление QNH").apply { font = Font("Segoe UI", Font.BOLD, 11) }
  private val countKpiTitle = JLabel("Наблюдений").apply { font = Font("Segoe UI", Font.BOLD, 11) }
  private val windKpiCard = JPanel(BorderLayout(2, 2))
  private val visKpiCard = JPanel(BorderLayout(2, 2))
  private val qnhKpiCard = JPanel(BorderLayout(2, 2))
  private val countKpiCard = JPanel(BorderLayout(2, 2))

  private val chartCanvas = DualAxisChartCanvas()
  private val historyModel = object : DefaultTableModel(
    arrayOf("UTC", "Ветер", "Порывы", "Видимость", "ВНГО", "QNH", "T / DP", "METAR"),
    0,
  ) {
    override fun isCellEditable(row: Int, column: Int): Boolean = false
  }
  private val historyTable = JTable(historyModel).apply {
    rowHeight = 24
    font = Font("Consolas", Font.PLAIN, 11)
    tableHeader.font = Font("Segoe UI", Font.BOLD, 11)
  }

  private var currentActiveIcao: String = "UTAM"
  private var currentUnitSystem: UnitSystem = UnitSystem.IMPERIAL
  private var lastState: DesktopUiState? = null
  private var chartMode: DesktopTrendChartMode = DesktopTrendChartMode.WIND_DIR
  private var selectedWindowHours: Int = 24
  private var lastTableLanguage: AppLanguage? = null

  init {
    border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

    val titleStack = JPanel(GridLayout(2, 1)).apply {
      isOpaque = false
      add(titleLabel)
      add(subtitleLabel)
    }
    val actionRow = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 2)).apply {
      isOpaque = false
      windowButtons.values.forEach { add(it) }
      add(modeToggleBtn)
      add(unitToggleBtn)
      add(refreshBtn)
      add(exportBtn)
      add(backBtn)
    }
    headerPanel.add(titleStack, BorderLayout.WEST)
    headerPanel.add(actionRow, BorderLayout.EAST)

    windKpiCard.add(windKpiTitle, BorderLayout.NORTH)
    windKpiCard.add(windKpiValue, BorderLayout.CENTER)
    visKpiCard.add(visKpiTitle, BorderLayout.NORTH)
    visKpiCard.add(visKpiValue, BorderLayout.CENTER)
    qnhKpiCard.add(qnhKpiTitle, BorderLayout.NORTH)
    qnhKpiCard.add(qnhKpiValue, BorderLayout.CENTER)
    countKpiCard.add(countKpiTitle, BorderLayout.NORTH)
    countKpiCard.add(countKpiValue, BorderLayout.CENTER)

    kpiRow.isOpaque = false
    kpiRow.add(windKpiCard)
    kpiRow.add(visKpiCard)
    kpiRow.add(qnhKpiCard)
    kpiRow.add(countKpiCard)

    val topBlock = JPanel(BorderLayout(6, 6)).apply {
      isOpaque = false
      add(headerPanel, BorderLayout.NORTH)
      add(airportChipsPanel, BorderLayout.CENTER)
      add(kpiRow, BorderLayout.SOUTH)
    }

    val tableScroll = JScrollPane(historyTable).apply {
      preferredSize = Dimension(900, 175)
    }

    add(topBlock, BorderLayout.NORTH)
    add(chartCanvas, BorderLayout.CENTER)
    add(tableScroll, BorderLayout.SOUTH)

    backBtn.addActionListener { onBackToBoard() }
    refreshBtn.addActionListener { onRefreshHistory(currentActiveIcao) }
    exportBtn.addActionListener { onOpenExport() }
    modeToggleBtn.addActionListener {
      chartMode = when (chartMode) {
        DesktopTrendChartMode.WIND_DIR -> DesktopTrendChartMode.WIND_VIS
        DesktopTrendChartMode.WIND_VIS -> DesktopTrendChartMode.WIND_QNH
        DesktopTrendChartMode.WIND_QNH -> DesktopTrendChartMode.WIND_DIR
      }
      lastState?.let { applyState(it) }
    }
    windowButtons.forEach { (hrs, btn) ->
      btn.addActionListener {
        selectedWindowHours = hrs
        lastState?.let { applyState(it) }
      }
    }
    unitToggleBtn.addActionListener {
      val next = if (currentUnitSystem == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
      onSelectUnitSystem(next)
    }
  }

  fun applyState(state: DesktopUiState) {
    lastState = state
    val pal = state.palette
    background = pal.bezelSurface
    headerPanel.background = pal.panelSurface
    headerPanel.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(pal.border, 1),
      BorderFactory.createEmptyBorder(6, 10, 6, 10),
    )

    val airportTabs = (state.favoriteIcaos + state.station.icao)
      .map { it.trim().uppercase() }
      .filter { it.length == 4 }
      .distinct()
    val activeIcao = state.selectedD3TrendIcao.trim().uppercase().let { sel ->
      if (sel in airportTabs) sel else airportTabs.firstOrNull() ?: state.station.icao
    }
    currentActiveIcao = activeIcao
    currentUnitSystem = UnitConverter.resolveUnitSystem(
      state.windUnit,
      state.pressureUnit,
      state.cloudAltitudeUnit,
      state.visibilityUnit,
    ) ?: UnitSystem.IMPERIAL

    val targetStation = if (activeIcao.equals(state.station.icao, ignoreCase = true)) {
      state.station
    } else {
      AirportCatalog.findOrDefault(activeIcao)
    }
    val entries = state.weatherHistoryByIcaoMap[activeIcao].orEmpty()
    val fallback = if (activeIcao.equals(state.station.icao, ignoreCase = true)) {
      state.weather
    } else {
      state.mapWeatherByIcao[activeIcao]
    }
    val model = D3TrendsChartDataBuilder.build(
      station = targetStation,
      historyEntries = entries,
      liveFallbackWeather = fallback,
      windUnit = state.windUnit,
      pressureUnit = state.pressureUnit,
      windowHours = selectedWindowHours,
    )

    val lang = state.appLanguage
    val cityDisp = targetStation.localizedCity(lang)
    val windU = state.windUnit.localizedLabel(lang)
    val pressU = state.pressureUnit.localizedLabel(lang)
    val ptsLabel = LocalizationManager.pick(lang, "точек", "pts", "nokat")

    titleLabel.text = LocalizationManager.pick(
      lang,
      "${selectedWindowHours}ч История METAR и Тренды · ${model.icao} ($cityDisp)",
      "${selectedWindowHours}h METAR History & Trends · ${model.icao} ($cityDisp)",
      "$selectedWindowHours sag METAR Taryhy we Trendler · ${model.icao} ($cityDisp)",
    )
    titleLabel.foreground = pal.textPrimary
    subtitleLabel.text = when (chartMode) {
      DesktopTrendChartMode.WIND_DIR -> LocalizationManager.pick(
        lang,
        "Ось слева: Скорость/Порывы ($windU) · Ось справа: Направление (°) · ${model.points.size} $ptsLabel",
        "Left Axis: Wind/Gusts ($windU) · Right Axis: Direction (°) · ${model.points.size} $ptsLabel",
        "Çep ok: Şemal/Güýçlenme ($windU) · Sag ok: Ugry (°) · ${model.points.size} $ptsLabel",
      )
      DesktopTrendChartMode.WIND_VIS -> LocalizationManager.pick(
        lang,
        "Ось слева: Ветер/Порывы ($windU) · Ось справа: Видимость (км) · ${model.points.size} $ptsLabel",
        "Left Axis: Wind/Gusts ($windU) · Right Axis: Visibility (km) · ${model.points.size} $ptsLabel",
        "Çep ok: Şemal/Güýçlenme ($windU) · Sag ok: Görüş (km) · ${model.points.size} $ptsLabel",
      )
      DesktopTrendChartMode.WIND_QNH -> LocalizationManager.pick(
        lang,
        "Ось слева: Ветер/Порывы ($windU) · Ось справа: QNH ($pressU) · ${model.points.size} $ptsLabel",
        "Left Axis: Wind/Gusts ($windU) · Right Axis: QNH ($pressU) · ${model.points.size} $ptsLabel",
        "Çep ok: Şemal/Güýçlenme ($windU) · Sag ok: QNH ($pressU) · ${model.points.size} $ptsLabel",
      )
    }
    subtitleLabel.foreground = pal.textSecondary

    val isLoadingTarget = state.loadingHistoryIcao?.equals(activeIcao, ignoreCase = true) == true || state.isLoadingHistory
    refreshBtn.isEnabled = !isLoadingTarget
    refreshBtn.text = if (isLoadingTarget) {
      LocalizationManager.pick(lang, "Загрузка...", "Loading...", "Ýüklenýär...")
    } else {
      LocalizationManager.pick(lang, "Обновить 24ч", "Refresh 24h", "24 sag täzele")
    }
    modeToggleBtn.text = when (chartMode) {
      DesktopTrendChartMode.WIND_DIR -> LocalizationManager.pick(lang, "Тренд: Скорость + Напр. °", "Trend: Wind + Dir °", "Trend: Tizlik + Ugur °")
      DesktopTrendChartMode.WIND_VIS -> LocalizationManager.pick(lang, "Тренд: Ветер + Видимость", "Trend: Wind + Visibility", "Trend: Şemal + Görüş")
      DesktopTrendChartMode.WIND_QNH -> LocalizationManager.pick(lang, "Тренд: Ветер + QNH", "Trend: Wind + QNH", "Trend: Şemal + QNH")
    }
    unitToggleBtn.text = if (currentUnitSystem == UnitSystem.METRIC) {
      LocalizationManager.pick(lang, "Metric (гПа, м/с)", "Metric (hPa, m/s)", "Metrik (gPa, m/s)")
    } else {
      "Imperial (inHg, kt)"
    }
    exportBtn.text = LocalizationManager.pick(lang, "Экспорт TXT / HTML", "Export TXT / HTML", "Eksport TXT / HTML")
    backBtn.text = LocalizationManager.pick(lang, "← На табло", "← Board", "← Tablo")

    DesktopThemeHelper.applyThemeTree(this, pal, skipComponents = setOf(chartCanvas))
    background = pal.bezelSurface

    windowButtons.forEach { (hrs, btn) ->
      btn.text = LocalizationManager.pick(lang, "${hrs}ч", "${hrs}h", "$hrs sag")
      val isSel = hrs == selectedWindowHours
      DesktopThemeHelper.styleButton(
        btn = btn,
        pal = pal,
        isActive = isSel,
        accentBorder = if (isSel) pal.accentCyan else null,
        padding = java.awt.Insets(4, 8, 4, 8),
      )
    }
    listOf(modeToggleBtn, backBtn, refreshBtn, unitToggleBtn, exportBtn).forEach { btn ->
      DesktopThemeHelper.styleButton(
        btn = btn,
        pal = pal,
        isActive = btn == modeToggleBtn,
        accentBorder = if (btn == modeToggleBtn) pal.headwindPositive else null,
        padding = java.awt.Insets(4, 10, 4, 10),
      )
    }

    airportChipsPanel.background = pal.panelSurface
    airportChipsPanel.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(pal.border, 1),
      BorderFactory.createEmptyBorder(3, 6, 3, 6),
    )
    airportChipsPanel.removeAll()
    airportTabs.forEach { icao ->
      val selected = icao == activeIcao
      val isFav = icao in state.favoriteIcaos
      val chip = JButton(if (isFav) "★ $icao" else icao).apply {
        font = Font("Consolas", Font.BOLD, 12)
        if (selected) {
          putClientProperty("preserveForeground", true)
          foreground = pal.metarAmber
        } else {
          putClientProperty("preserveForeground", false)
        }
        DesktopThemeHelper.styleButton(
          btn = this,
          pal = pal,
          isActive = selected,
          accentBorder = if (selected) pal.metarAmber else null,
          padding = java.awt.Insets(4, 10, 4, 10),
        )
        addActionListener { onSelectAirport(icao) }
      }
      airportChipsPanel.add(chip)
    }
    airportChipsPanel.revalidate()
    airportChipsPanel.repaint()

    windKpiTitle.text = LocalizationManager.pick(lang, "Ветер (${selectedWindowHours}ч)", "Wind (${selectedWindowHours}h)", "Şemal ($selectedWindowHours sag)")
    visKpiTitle.text = LocalizationManager.pick(lang, "Видимость", "Visibility", "Görüş")
    qnhKpiTitle.text = LocalizationManager.pick(lang, "Давление QNH", "QNH Pressure", "QNH basyşy")
    countKpiTitle.text = LocalizationManager.pick(lang, "Наблюдений (${selectedWindowHours}ч)", "Observations (${selectedWindowHours}h)", "Syn ($selectedWindowHours sag)")
    listOf(windKpiCard, visKpiCard, qnhKpiCard, countKpiCard).forEach { card ->
      card.background = pal.fieldBackground
      card.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.border, 1),
        BorderFactory.createEmptyBorder(6, 10, 6, 10),
      )
      (card.getComponent(0) as? JLabel)?.foreground = pal.textSecondary
    }
    windKpiValue.text = "${model.formattedWindRange()} · ${model.formattedWindDirectionRange()}"
    windKpiValue.foreground = pal.metarAmber
    visKpiValue.text = model.formattedVisibilityRange()
    visKpiValue.foreground = pal.headwindPositive
    qnhKpiValue.text = "${model.formattedPressureRange()} · Δ ${model.formattedPressureDelta()}"
    qnhKpiValue.foreground = pal.accentCyan
    countKpiValue.text = LocalizationManager.pick(
      lang,
      "${model.points.size} точек (${entries.size} / 24ч)",
      "${model.points.size} pts (${entries.size} / 24h)",
      "${model.points.size} nokat (${entries.size} / 24 sag)",
    )
    countKpiValue.foreground = pal.textPrimary

    chartCanvas.updateModel(model, pal, chartMode, lang == AppLanguage.EN, lang)

    if (lastTableLanguage != lang) {
      lastTableLanguage = lang
      historyModel.setColumnIdentifiers(
        when (lang) {
          AppLanguage.RU -> arrayOf("UTC", "Ветер", "Порывы", "Видимость", "ВНГО", "QNH", "T / DP", "METAR")
          AppLanguage.EN -> arrayOf("UTC", "Wind", "Gusts", "Visibility", "Ceiling", "QNH", "T / DP", "METAR")
          AppLanguage.TK -> arrayOf("UTC", "Şemal", "Güýçlenme", "Görüş", "Aşaky araçäk", "QNH", "T / Çygl.", "METAR")
        },
      )
    }
    historyTable.background = pal.fieldBackground
    historyTable.foreground = pal.textPrimary
    historyTable.gridColor = pal.border
    historyTable.selectionBackground = pal.buttonActiveBackground
    historyTable.selectionForeground = pal.textPrimary
    historyTable.tableHeader?.let { hdr ->
      hdr.background = pal.secondaryFieldBackground
      hdr.foreground = pal.textPrimary
    }
    (historyTable.parent as? javax.swing.JViewport)?.background = pal.panelSurface
    historyModel.rowCount = 0
    val kmUnit = LocalizationManager.pick(lang, "км", "km", "km")
    val mUnit = LocalizationManager.pick(lang, "м", "m", "m")
    entries.sortedByDescending { it.observedAtMillis }.forEach { entry ->
      val spd = UnitConverter.formatWindSpeedValue(entry.windSpeedKt, state.windUnit)
      val dirStr = entry.windDirectionDeg?.let { String.format(Locale.US, "%03d° ", it) } ?: "VRB "
      val gust = entry.gustKt?.let { "${UnitConverter.formatWindSpeedValue(it, state.windUnit)} $windU" } ?: "—"
      val vis = entry.visibilityMeters?.let {
        if (it >= 9999) "≥10 $kmUnit" else "$it $mUnit"
      } ?: "—"
      val ceil = entry.ceilingFeet?.let { "$it ft" } ?: "—"
      val qnh = when (state.pressureUnit) {
        PressureUnit.HPA -> entry.qnhHpa?.let { "$it $pressU" } ?: "—"
        PressureUnit.INHG -> entry.qnhInHg?.let { String.format(Locale.US, "%.2f $pressU", it) } ?: "—"
      }
      val tdp = "${entry.temperatureC ?: "--"}/${entry.dewPointC ?: "--"} °C"
      historyModel.addRow(
        arrayOf(
          entry.observationTimeUtc,
          "$dirStr$spd $windU",
          gust,
          vis,
          ceil,
          qnh,
          tdp,
          entry.rawMetar,
        ),
      )
    }
  }
}

private class DualAxisChartCanvas : JPanel() {
  private var model: D3TrendsDashboardModel? = null
  private var palette: DesktopPalette = DayDesktopPalette
  private var hoveredIndex: Int? = null
  private var chartMode: DesktopTrendChartMode = DesktopTrendChartMode.WIND_DIR
  private var language: AppLanguage = AppLanguage.RU

  init {
    preferredSize = Dimension(880, 290)
    isOpaque = true
    addMouseMotionListener(object : MouseMotionAdapter() {
      override fun mouseMoved(e: MouseEvent) {
        updateHover(e.x)
      }
    })
    addMouseListener(object : MouseAdapter() {
      override fun mouseExited(e: MouseEvent) {
        hoveredIndex = null
        repaint()
      }
    })
  }

  fun updateModel(
    newModel: D3TrendsDashboardModel,
    newPalette: DesktopPalette,
    mode: DesktopTrendChartMode,
    isEnglish: Boolean = false,
    language: AppLanguage = if (isEnglish) AppLanguage.EN else AppLanguage.RU,
  ) {
    model = newModel
    palette = newPalette
    chartMode = mode
    this.language = language
    background = newPalette.fieldBackground
    border = BorderFactory.createLineBorder(newPalette.border, 1)
    repaint()
  }

  private fun updateHover(mouseX: Int) {
    val pts = model?.points.orEmpty()
    if (pts.isEmpty()) return
    val left = 56f
    val right = (width - 64f).coerceAtLeast(left + 20f)
    val span = (right - left).coerceAtLeast(1f)
    val rel = ((mouseX - left) / span).coerceIn(0f, 1f)
    val idx = if (pts.size == 1) 0 else (rel * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
    if (hoveredIndex != idx) {
      hoveredIndex = idx
      repaint()
    }
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val g2 = g.create() as Graphics2D
    try {
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

      val m = model
      val pts = m?.points.orEmpty()
      if (m == null || pts.isEmpty()) {
        g2.color = palette.textMuted
        g2.font = Font("Segoe UI", Font.PLAIN, 13)
        val msg = LocalizationManager.pick(
          language,
          "Нажмите «Обновить 24ч» для загрузки архивных сводок ветра, видимости и давления",
          "Click \"Refresh 24h\" to load archived wind, visibility and QNH reports",
          "24 sagat şemal, görüş we QNH taryhyny ýüklemek üçin «24 sag täzele» basyň",
        )
        val fm = g2.fontMetrics
        g2.drawString(msg, ((width - fm.stringWidth(msg)) / 2).coerceAtLeast(16), height / 2)
        return
      }

      val left = 58f
      val right = (width - 64f).coerceAtLeast(left + 40f)
      val top = 30f
      val bottom = (height - 32f).coerceAtLeast(top + 40f)
      val plotW = right - left
      val plotH = bottom - top

      val maxWind = pts.maxOf { maxOf(it.windDisplay, it.gustDisplay ?: it.windDisplay) }.let {
        (it * 1.25).coerceAtLeast(10.0)
      }
      val qnhVals = pts.mapNotNull { it.pressureDisplay }
      val isInHg = m.pressureUnit == PressureUnit.INHG
      var qMin = qnhVals.minOrNull() ?: if (isInHg) 29.70 else 1005.0
      var qMax = qnhVals.maxOrNull() ?: if (isInHg) 30.20 else 1022.0
      val qPad = if (isInHg) maxOf(0.06, (qMax - qMin) * 0.25) else maxOf(3.0, (qMax - qMin) * 0.25)
      qMin -= qPad * 0.6
      qMax += qPad * 0.6
      val qSpan = (qMax - qMin).coerceAtLeast(0.05)

      val visColor = Color(0x10, 0xB9, 0x81)
      val dirColor = Color(0x22, 0xD3, 0xEE)

      // Horizontal Grid + Axis Labels
      g2.font = Font("Consolas", Font.PLAIN, 10)
      for (i in 0..4) {
        val ratio = i / 4f
        val y = bottom - ratio * plotH
        g2.color = Color(palette.border.red, palette.border.green, palette.border.blue, 90)
        g2.stroke = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 4f), 0f)
        g2.drawLine(left.toInt(), y.toInt(), right.toInt(), y.toInt())

        val windTick = (maxWind * ratio).roundToInt()
        g2.color = palette.metarAmber
        g2.drawString("$windTick", 12, (y + 4).toInt())

        when (chartMode) {
          DesktopTrendChartMode.WIND_DIR -> {
            val degTick = (360 * ratio).roundToInt()
            g2.color = dirColor
            g2.drawString("${degTick}°", (right + 6).toInt(), (y + 4).toInt())
          }
          DesktopTrendChartMode.WIND_VIS -> {
            val visTick = (10.0 * ratio)
            g2.color = visColor
            val unitKm = LocalizationManager.pick(language, "км", "km", "km")
            g2.drawString("${String.format(Locale.US, "%.1f", visTick)}$unitKm", (right + 6).toInt(), (y + 4).toInt())
          }
          DesktopTrendChartMode.WIND_QNH -> {
            val qTick = qMin + qSpan * ratio
            val qStr = if (isInHg) String.format(Locale.US, "%.2f", qTick) else "${qTick.roundToInt()}"
            g2.color = palette.accentCyan
            g2.drawString(qStr, (right + 6).toInt(), (y + 4).toInt())
          }
        }
      }

      when (chartMode) {
        DesktopTrendChartMode.WIND_DIR -> {
          val southY = (bottom - 0.5f * plotH)
          g2.color = Color(dirColor.red, dirColor.green, dirColor.blue, 130)
          g2.stroke = BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(6f, 4f), 0f)
          g2.drawLine(left.toInt(), southY.toInt(), right.toInt(), southY.toInt())
        }
        DesktopTrendChartMode.WIND_VIS -> {
          // VFR 5 km dashed reference
          val vfrY = (bottom - 0.5f * plotH)
          g2.color = Color(visColor.red, visColor.green, visColor.blue, 140)
          g2.stroke = BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(6f, 4f), 0f)
          g2.drawLine(left.toInt(), vfrY.toInt(), right.toInt(), vfrY.toInt())
        }
        DesktopTrendChartMode.WIND_QNH -> {
          val isa = if (isInHg) 29.92 else 1013.25
          if (isa in qMin..qMax) {
            val isaY = (bottom - ((isa - qMin) / qSpan) * plotH).toFloat()
            g2.color = Color(palette.headwindPositive.red, palette.headwindPositive.green, palette.headwindPositive.blue, 140)
            g2.stroke = BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(6f, 4f), 0f)
            g2.drawLine(left.toInt(), isaY.toInt(), right.toInt(), isaY.toInt())
          }
        }
      }

      fun xAt(i: Int): Float = if (pts.size == 1) (left + right) / 2f else left + (i.toFloat() / pts.lastIndex) * plotW
      fun yWind(v: Double): Float = (bottom - (v / maxWind).coerceIn(0.0, 1.0) * plotH).toFloat()
      fun yDir(deg: Int): Float = (bottom - (deg.toDouble() / 360.0).coerceIn(0.0, 1.0) * plotH).toFloat()
      fun yQnh(v: Double): Float = (bottom - ((v - qMin) / qSpan).coerceIn(0.0, 1.0) * plotH).toFloat()
      fun yVis(km: Double): Float = (bottom - (km / 10.0).coerceIn(0.0, 1.0) * plotH).toFloat()

      // Wind Area + Line
      val areaPath = Path2D.Float()
      val windPath = Path2D.Float()
      pts.forEachIndexed { i, pt ->
        val x = xAt(i)
        val y = yWind(pt.windDisplay)
        if (i == 0) {
          areaPath.moveTo(x, bottom)
          areaPath.lineTo(x, y)
          windPath.moveTo(x, y)
        } else {
          areaPath.lineTo(x, y)
          windPath.lineTo(x, y)
        }
      }
      areaPath.lineTo(xAt(pts.lastIndex), bottom)
      areaPath.closePath()
      g2.paint = GradientPaint(
        0f,
        top,
        Color(palette.metarAmber.red, palette.metarAmber.green, palette.metarAmber.blue, 80),
        0f,
        bottom,
        Color(palette.metarAmber.red, palette.metarAmber.green, palette.metarAmber.blue, 6),
      )
      if (pts.size >= 2) g2.fill(areaPath)

      g2.color = palette.metarAmber
      g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
      if (pts.size >= 2) g2.draw(windPath)

      // Gust Dashed Line
      val gustIndices = pts.indices.filter { pts[it].gustDisplay != null }
      if (gustIndices.size >= 2) {
        val gustPath = Path2D.Float()
        gustIndices.forEachIndexed { k, idx ->
          val x = xAt(idx)
          val y = yWind(pts[idx].gustDisplay!!)
          if (k == 0) gustPath.moveTo(x, y) else gustPath.lineTo(x, y)
        }
        g2.color = palette.tailwindNegative
        g2.stroke = BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(5f, 4f), 0f)
        g2.draw(gustPath)
      }

      when (chartMode) {
        DesktopTrendChartMode.WIND_DIR -> {
          val dirIndices = pts.indices.filter { pts[it].windDirectionDeg != null }
          if (dirIndices.size >= 2) {
            val dirPath = Path2D.Float()
            dirIndices.forEachIndexed { k, idx ->
              val x = xAt(idx)
              val y = yDir(pts[idx].windDirectionDeg!!)
              if (k == 0) dirPath.moveTo(x, y) else dirPath.lineTo(x, y)
            }
            g2.color = dirColor
            g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.draw(dirPath)
          }
        }
        DesktopTrendChartMode.WIND_VIS -> {
          val visIndices = pts.indices.filter { pts[it].visibilityKm != null }
          if (visIndices.size >= 2) {
            val visPath = Path2D.Float()
            visIndices.forEachIndexed { k, idx ->
              val x = xAt(idx)
              val y = yVis(pts[idx].visibilityKm!!)
              if (k == 0) visPath.moveTo(x, y) else visPath.lineTo(x, y)
            }
            g2.color = visColor
            g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.draw(visPath)
          }
        }
        DesktopTrendChartMode.WIND_QNH -> {
          val qnhIndices = pts.indices.filter { pts[it].pressureDisplay != null }
          if (qnhIndices.size >= 2) {
            val qPath = Path2D.Float()
            qnhIndices.forEachIndexed { k, idx ->
              val x = xAt(idx)
              val y = yQnh(pts[idx].pressureDisplay!!)
              if (k == 0) qPath.moveTo(x, y) else qPath.lineTo(x, y)
            }
            g2.color = palette.accentCyan
            g2.stroke = BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.draw(qPath)
          }
        }
      }

      // Dots & Time Labels
      val stepLabel = (pts.size / 6).coerceAtLeast(1)
      pts.forEachIndexed { i, pt ->
        val x = xAt(i)
        val yW = yWind(pt.windDisplay)
        g2.color = palette.metarAmber
        g2.fillOval((x - 3).toInt(), (yW - 3).toInt(), 6, 6)
        when (chartMode) {
          DesktopTrendChartMode.WIND_DIR -> {
            pt.windDirectionDeg?.let { deg ->
              val yD = yDir(deg)
              g2.color = dirColor
              g2.fillOval((x - 3).toInt(), (yD - 3).toInt(), 6, 6)
            }
          }
          DesktopTrendChartMode.WIND_VIS -> {
            pt.visibilityKm?.let { km ->
              val yV = yVis(km)
              g2.color = visColor
              g2.fillOval((x - 3).toInt(), (yV - 3).toInt(), 6, 6)
            }
          }
          DesktopTrendChartMode.WIND_QNH -> {
            pt.pressureDisplay?.let { q ->
              val yQ = yQnh(q)
              g2.color = palette.accentCyan
              g2.fillOval((x - 3).toInt(), (yQ - 3).toInt(), 6, 6)
            }
          }
        }
        if (i % stepLabel == 0 || i == pts.lastIndex) {
          g2.color = palette.textMuted
          g2.font = Font("Consolas", Font.PLAIN, 10)
          g2.drawString(pt.observationTimeUtc, (x - 16).toInt().coerceIn(8, width - 56), (bottom + 18).toInt())
        }
      }

      // Legend Header
      val windU = m.windUnit.localizedLabel(language)
      val pressU = m.pressureUnit.localizedLabel(language)
      g2.font = Font("Segoe UI", Font.BOLD, 11)
      g2.color = palette.metarAmber
      g2.drawString(LocalizationManager.pick(language, "— Ветер ($windU)", "— Wind ($windU)", "— Şemal ($windU)"), left.toInt(), 16)
      g2.color = palette.tailwindNegative
      g2.drawString(LocalizationManager.pick(language, "-- Порывы", "-- Gusts", "-- Güýçl."), (left + 125).toInt(), 16)
      when (chartMode) {
        DesktopTrendChartMode.WIND_DIR -> {
          g2.color = dirColor
          g2.drawString(LocalizationManager.pick(language, "— Направление (°)", "— Wind Dir (°)", "— Şemal ugry (°)"), (left + 215).toInt(), 16)
        }
        DesktopTrendChartMode.WIND_VIS -> {
          g2.color = visColor
          g2.drawString(LocalizationManager.pick(language, "— Видимость (км)", "— Visibility (km)", "— Görüş (km)"), (left + 215).toInt(), 16)
        }
        DesktopTrendChartMode.WIND_QNH -> {
          g2.color = palette.accentCyan
          g2.drawString("— QNH ($pressU)", (left + 215).toInt(), 16)
        }
      }

      // Hover Crosshair & Tooltip
      val hIdx = hoveredIndex?.takeIf { it in pts.indices }
      if (hIdx != null) {
        val pt = pts[hIdx]
        val hx = xAt(hIdx)
        g2.color = palette.borderStrong
        g2.stroke = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(3f, 3f), 0f)
        g2.drawLine(hx.toInt(), top.toInt(), hx.toInt(), bottom.toInt())

        val gStr = pt.gustDisplay?.let { " (G${it.roundToInt()})" }.orEmpty()
        val rightTip = when (chartMode) {
          DesktopTrendChartMode.WIND_DIR -> {
            val dirWord = LocalizationManager.pick(language, "Напр.", "Dir.", "Ugur")
            val degStr = pt.windDirectionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
            "$dirWord $degStr"
          }
          DesktopTrendChartMode.WIND_VIS -> {
            val visWord = LocalizationManager.pick(language, "Вид.", "Vis.", "Gör.")
            "$visWord ${D3TrendsDashboardModel.formatVisibility(pt.visibilityMeters)}"
          }
          DesktopTrendChartMode.WIND_QNH -> {
            val qStr = pt.pressureDisplay?.let {
              if (isInHg) String.format(Locale.US, "%.2f", it) else "${it.roundToInt()}"
            } ?: "--"
            "QNH $qStr $pressU"
          }
        }
        val windLbl = LocalizationManager.pick(language, "Ветер", "Wind", "Şemal")
        val tip = "${pt.observationTimeUtc} · $windLbl ${pt.windDisplay.roundToInt()} $windU$gStr · $rightTip"
        g2.font = Font("Consolas", Font.BOLD, 11)
        val fm = g2.fontMetrics
        val boxW = fm.stringWidth(tip) + 16
        val boxX = (hx - boxW / 2f).toInt().coerceIn(left.toInt(), (right - boxW).toInt().coerceAtLeast(left.toInt()))
        g2.color = palette.panelSurface
        g2.fillRoundRect(boxX, 4, boxW, 20, 6, 6)
        g2.color = palette.metarAmber
        g2.drawRoundRect(boxX, 4, boxW, 20, 6, 6)
        g2.color = palette.textPrimary
        g2.drawString(tip, boxX + 8, 18)
      }
    } finally {
      g2.dispose()
    }
  }
}
