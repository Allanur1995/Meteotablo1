package com.example.windows

import com.example.domain.AirportMapProjection
import com.example.domain.AtisScriptGenerator
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.model.AppLanguage
import com.example.model.PressureUnit
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

enum class DesktopOpsHubCategory {
  ALL,
  BRIEFING_ATIS,
  ROUTE,
  RUNWAY_BRAKING,
  WIND_PRESSURE,
}

class FlightOpsDesktopPanel(
  private val onBackToBoard: () -> Unit,
  private val onOpenRunways: () -> Unit,
  private val onOpenSigmets: () -> Unit,
  private val onOpenFullPressure: () -> Unit,
  private val onGenerateAiBriefing: () -> Unit,
  private val onFetchRouteWeather: (String, String, String?) -> Unit,
  private val onToggleWindUnit: () -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private var lastState: DesktopUiState? = null
  private var selectedCategory = DesktopOpsHubCategory.ALL
  private var suppressingEvents = false

  // Audio ATIS state
  private var atisLetter: Char = 'A'
  private var atisIcaoScript: Boolean = false
  @Volatile
  private var ttsProcess: Process? = null
  @Volatile
  private var isSpeakingAtis: Boolean = false

  // Inline QNH <-> QFE state (moved off Main Board)
  private var convAutoSync = true
  private var convFromQnhToQfe = true
  private var convUnit = PressureUnit.HPA
  private var convElevFeetMode = false
  private var lastConvSyncedIcao: String? = null
  private var lastConvSyncedQnh: Int? = null

  // Header & Filter bar
  private val headerCard = JPanel(BorderLayout(8, 6))
  private val backButton = JButton("← На табло")
  private val hubTitleLabel = JLabel("Авиационные инструменты, Маршрут и AI")
  private val hubSubtitleLabel = JLabel("UTAM")
  private val catBadge = JLabel("VFR", SwingConstants.CENTER)
  private val runwaysQuickBtn = JButton("ВПП")
  private val sigmetQuickBtn = JButton("SIGMET")
  private val filterRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4))

  // Card 1: AI Pilot Briefing
  private val aiCard = JPanel(BorderLayout(8, 8))
  private val aiTitleLabel = JLabel("AI Сводка Погоды для Пилота")
  private val aiSubLabel = JLabel("Краткая интерпретация METAR / TAF")
  private val aiGenerateBtn = JButton("Сформировать")
  private val aiSummaryArea = JTextArea().apply {
    isEditable = false
    lineWrap = true
    wrapStyleWord = true
    font = Font("Segoe UI", Font.PLAIN, 12)
    border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
  }

  // Card 2: Audio ATIS Broadcast
  private val atisCard = JPanel(BorderLayout(8, 8))
  private val atisTitleLabel = JLabel("Голосовой АТИС (Audio ATIS)")
  private val atisSubLabel = JLabel("Информация A (Alpha)")
  private val atisSpeakBtn = JButton("Озвучить")
  private val atisPrevBtn = JButton("‹")
  private val atisNextBtn = JButton("›")
  private val atisScriptBtn = JButton("RU")
  private val atisLettersPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
  private val atisTranscriptArea = JTextArea().apply {
    isEditable = false
    lineWrap = true
    wrapStyleWord = true
    font = Font("Consolas", Font.PLAIN, 11)
    border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
  }
  private val atisStatusLabel = JLabel("")

  // Cards 3, 4, 5, 7, 8
  private val routeCard = RouteWeatherDesktopCard(onFetchRouteWeather)
  private val brakingCard = RunwayBrakingDesktopCard { lastState?.let { refreshAtis(it) } }
  private val crosswindCard = InteractiveCrosswindDesktopCard(onToggleWindUnit)
  private val windTrendCard = WindComponentTrendDesktopCard(onToggleWindUnit)
  private val perfCard = AerodromePerformanceDesktopCard()

  // Card 6: QNH <-> QFE Altimeter Converter
  private val convCard = JPanel(BorderLayout(8, 8))
  private val convTitleLabel = JLabel("Конвертер QNH ↔ QFE")
  private val convDirBtn = JButton("QNH → QFE")
  private val convUnitBtn = JButton("гПа")
  private val convElevUnitBtn = JButton("м")
  private val convSyncBtn = JButton("METAR")
  private val convStdBtn = JButton("STD 1013.25")
  private val convFullBtn = JButton("⊞")
  private val convElevLabel = JLabel("Превыш.:")
  private val convPressLabel = JLabel("Давление:")
  private val convElevField = JTextField("222", 6)
  private val convPressField = JTextField("1013", 7)
  private val convQnhRes = JLabel("QNH: --")
  private val convQfeRes = JLabel("QFE: --")
  private val convPaRes = JLabel("PA: --")
  private val convDeltaRes = JLabel("Δ: --")

  // Scrollable sections
  private val scrollContent = ScrollableCardColumn()
  private val scrollPane = JScrollPane(
    scrollContent,
    JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER,
  ).apply {
    border = null
    verticalScrollBar.unitIncrement = 20
  }
  private val rowBriefing = JPanel(GridBagLayout())
  private val rowRouteBraking = JPanel(GridBagLayout())
  private val rowWindPressure = JPanel(GridBagLayout())
  private val rowWindTrendPerf = JPanel(GridBagLayout())

  init {
    border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
    buildLayout()
    wireActions()
  }

  private fun buildLayout() {
    hubTitleLabel.font = Font("Segoe UI", Font.BOLD, 15)
    hubSubtitleLabel.font = Font("Consolas", Font.BOLD, 11)
    hubSubtitleLabel.putClientProperty("themeRole", "secondary")
    catBadge.isOpaque = true
    catBadge.font = Font("Consolas", Font.BOLD, 12)
    filterRow.isOpaque = false

    val headerLeft = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      add(backButton)
      val txtStack = JPanel(GridLayout(2, 1, 0, 1)).apply {
        isOpaque = false
        add(hubTitleLabel)
        add(hubSubtitleLabel)
      }
      add(txtStack)
    }
    val headerRight = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 2)).apply {
      isOpaque = false
      add(runwaysQuickBtn)
      add(sigmetQuickBtn)
      add(catBadge)
    }
    val topBar = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      add(headerLeft, BorderLayout.WEST)
      add(headerRight, BorderLayout.EAST)
    }
    headerCard.add(topBar, BorderLayout.NORTH)
    headerCard.add(filterRow, BorderLayout.SOUTH)
    add(headerCard, BorderLayout.NORTH)

    // AI Card
    aiTitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    aiSubLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    aiSubLabel.putClientProperty("themeRole", "secondary")
    val aiHeadLeft = JPanel(GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(aiTitleLabel)
      add(aiSubLabel)
    }
    val aiHeader = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(aiHeadLeft, BorderLayout.CENTER)
      add(aiGenerateBtn, BorderLayout.EAST)
    }
    aiCard.add(aiHeader, BorderLayout.NORTH)
    aiCard.add(aiSummaryArea, BorderLayout.CENTER)

    // ATIS Card
    atisTitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    atisSubLabel.font = Font("Consolas", Font.BOLD, 11)
    atisSubLabel.putClientProperty("themeRole", "amber")
    atisLettersPanel.isOpaque = false
    atisStatusLabel.font = Font("Segoe UI", Font.PLAIN, 10)
    atisStatusLabel.putClientProperty("themeRole", "amber")
    val atisHeadLeft = JPanel(GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(atisTitleLabel)
      add(atisSubLabel)
    }
    val atisHeader = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(atisHeadLeft, BorderLayout.CENTER)
      add(atisSpeakBtn, BorderLayout.EAST)
    }
    val atisControlsRow = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      val nav = JPanel(FlowLayout(FlowLayout.LEFT, 3, 2)).apply {
        isOpaque = false
        add(atisPrevBtn)
        add(atisLettersPanel)
        add(atisNextBtn)
      }
      add(nav, BorderLayout.CENTER)
      add(atisScriptBtn, BorderLayout.EAST)
    }
    val atisCenter = JPanel(BorderLayout(4, 6)).apply {
      isOpaque = false
      add(atisControlsRow, BorderLayout.NORTH)
      add(atisTranscriptArea, BorderLayout.CENTER)
      add(atisStatusLabel, BorderLayout.SOUTH)
    }
    atisCard.add(atisHeader, BorderLayout.NORTH)
    atisCard.add(atisCenter, BorderLayout.CENTER)

    // Converter Card
    convTitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    convElevField.font = Font("Consolas", Font.BOLD, 13)
    convPressField.font = Font("Consolas", Font.BOLD, 13)
    listOf(convQnhRes, convQfeRes, convPaRes, convDeltaRes).forEach {
      it.font = Font("Consolas", Font.BOLD, 12)
    }
    val convHeader = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(convTitleLabel, BorderLayout.WEST)
      add(
        JPanel(WrapFlowLayout(FlowLayout.RIGHT, 4, 2)).apply {
          isOpaque = false
          add(convDirBtn); add(convUnitBtn); add(convElevUnitBtn); add(convSyncBtn); add(convStdBtn); add(convFullBtn)
        },
        BorderLayout.EAST,
      )
    }
    val convInputs = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      convElevLabel.putClientProperty("themeRole", "secondary")
      convPressLabel.putClientProperty("themeRole", "secondary")
      add(convElevLabel); add(convElevField)
      add(convPressLabel); add(convPressField)
    }
    val convResults = JPanel(GridLayout(2, 2, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(convQnhRes); add(convQfeRes); add(convPaRes); add(convDeltaRes)
    }
    convCard.add(convHeader, BorderLayout.NORTH)
    convCard.add(convInputs, BorderLayout.CENTER)
    convCard.add(convResults, BorderLayout.SOUTH)

    addTwoColRow(rowBriefing, aiCard, atisCard, 0.48, 0.52)
    addTwoColRow(rowRouteBraking, routeCard, brakingCard, 0.54, 0.46)
    addTwoColRow(rowWindPressure, crosswindCard, convCard, 0.56, 0.44)
    addTwoColRow(rowWindTrendPerf, windTrendCard, perfCard, 0.58, 0.42)

    scrollContent.apply {
      isOpaque = true
      border = BorderFactory.createEmptyBorder(6, 2, 12, 2)
      add(rowBriefing)
      add(Box.createVerticalStrut(10))
      add(rowRouteBraking)
      add(Box.createVerticalStrut(10))
      add(rowWindPressure)
      add(Box.createVerticalStrut(10))
      add(rowWindTrendPerf)
    }
    add(scrollPane, BorderLayout.CENTER)
  }

  private fun addTwoColRow(
    container: JPanel,
    left: JPanel,
    right: JPanel,
    wLeft: Double,
    wRight: Double,
  ) {
    container.isOpaque = false
    val gbc = GridBagConstraints().apply {
      fill = GridBagConstraints.BOTH
      weighty = 1.0
      insets = Insets(0, 0, 0, 8)
    }
    gbc.gridx = 0; gbc.weightx = wLeft
    container.add(left, gbc)
    gbc.gridx = 1; gbc.weightx = wRight; gbc.insets = Insets(0, 0, 0, 0)
    container.add(right, gbc)
  }

  private fun wireActions() {
    backButton.addActionListener { onBackToBoard() }
    runwaysQuickBtn.addActionListener { onOpenRunways() }
    sigmetQuickBtn.addActionListener { onOpenSigmets() }
    aiGenerateBtn.addActionListener { onGenerateAiBriefing() }

    atisPrevBtn.addActionListener {
      atisLetter = if (atisLetter == 'A') 'Z' else (atisLetter.code - 1).toChar()
      lastState?.let { applyState(it) }
    }
    atisNextBtn.addActionListener {
      atisLetter = if (atisLetter == 'Z') 'A' else (atisLetter.code + 1).toChar()
      lastState?.let { applyState(it) }
    }
    atisScriptBtn.addActionListener {
      atisIcaoScript = !atisIcaoScript
      lastState?.let { applyState(it) }
    }
    atisSpeakBtn.addActionListener { toggleAtisSpeech() }

    convDirBtn.addActionListener {
      convFromQnhToQfe = !convFromQnhToQfe
      lastState?.let {
        syncConverterFromState(it, force = true)
        recalculateConverter(it)
      }
    }
    convUnitBtn.addActionListener {
      convUnit = UnitConverter.cyclePressureUnit(convUnit)
      lastState?.let {
        syncConverterFromState(it, force = true)
        recalculateConverter(it)
      }
    }
    convElevUnitBtn.addActionListener {
      val elevM = parseElevMeters() ?: lastState?.station?.elevationMeters ?: 0
      convElevFeetMode = !convElevFeetMode
      suppressingEvents = true
      convElevField.text = if (convElevFeetMode) UnitConverter.metersToFeet(elevM).toString() else elevM.toString()
      suppressingEvents = false
      lastState?.let { recalculateConverter(it) }
    }
    convSyncBtn.addActionListener {
      convAutoSync = true
      lastState?.let {
        syncConverterFromState(it, force = true)
        recalculateConverter(it)
      }
    }
    convStdBtn.addActionListener {
      convAutoSync = false
      suppressingEvents = true
      convPressField.text = if (convUnit == PressureUnit.HPA) "1013.25" else "29.92"
      suppressingEvents = false
      lastState?.let { recalculateConverter(it) }
    }
    convFullBtn.addActionListener { onOpenFullPressure() }

    val convDoc = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onConvTyped()
      override fun removeUpdate(e: DocumentEvent?) = onConvTyped()
      override fun changedUpdate(e: DocumentEvent?) = onConvTyped()
    }
    convElevField.document.addDocumentListener(convDoc)
    convPressField.document.addDocumentListener(convDoc)
  }

  private fun onConvTyped() {
    if (suppressingEvents) return
    convAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  fun applyState(state: DesktopUiState) {
    lastState = state
    val pal = state.palette
    val lang = state.appLanguage

    background = pal.bezelSurface
    scrollContent.background = pal.bezelSurface
    scrollPane.background = pal.bezelSurface
    scrollPane.viewport.background = pal.bezelSurface
    DesktopThemeHelper.styleCard(headerCard, pal, topAccent = pal.accentCyan, padding = Insets(8, 12, 8, 12))
    DesktopThemeHelper.styleCard(aiCard, pal, topAccent = pal.accentCyan, padding = Insets(10, 12, 10, 12))
    DesktopThemeHelper.styleCard(
      atisCard,
      pal,
      topAccent = if (isSpeakingAtis) pal.headwindPositive else pal.metarAmber,
      padding = Insets(10, 12, 10, 12),
    )
    DesktopThemeHelper.styleCard(convCard, pal, topAccent = pal.metarAmber, padding = Insets(10, 12, 10, 12))

    backButton.text = LocalizationManager.pick(lang, "← На табло", "← Back to Board", "← Tablo gaýt")
    hubTitleLabel.text = LocalizationManager.pick(lang, "Авиационные инструменты, Маршрут и AI", "Flight Ops, Route & AI Hub", "Uçuş gurallary, Ugur we AI")
    hubSubtitleLabel.text = "${state.station.icao} · ${state.station.localizedCity(lang)} · METAR ${state.weather.observationTimeUtc}"
    runwaysQuickBtn.text = LocalizationManager.pick(lang, "ВПП (${state.station.runways.size})", "Runways (${state.station.runways.size})", "Zolaklar (${state.station.runways.size})")
    sigmetQuickBtn.text = if (state.activeSigmets.isNotEmpty()) "SIGMET (${state.activeSigmets.size})" else "SIGMET"

    val cat = AirportMapProjection.evaluateFlightCategory(state.weather)
    val catCol = when (cat) {
      FlightCategory.VFR -> pal.headwindPositive
      FlightCategory.MVFR -> pal.metarAmber
      FlightCategory.IFR -> pal.tailwindNegative
      FlightCategory.UNKNOWN -> pal.textMuted
    }
    catBadge.text = cat.code
    catBadge.background = Color(catCol.red, catCol.green, catCol.blue, 36)
    catBadge.putClientProperty("preserveForeground", true)
    catBadge.foreground = catCol
    catBadge.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(catCol, 1),
      BorderFactory.createEmptyBorder(3, 10, 3, 10),
    )

    // Filter tabs
    filterRow.removeAll()
    listOf(
      DesktopOpsHubCategory.ALL to LocalizationManager.pick(lang, "Все", "All", "Ählisi"),
      DesktopOpsHubCategory.BRIEFING_ATIS to LocalizationManager.pick(lang, "AI и АТИС", "AI & ATIS", "AI we ATIS"),
      DesktopOpsHubCategory.ROUTE to LocalizationManager.pick(lang, "Маршрут", "Route", "Ugur"),
      DesktopOpsHubCategory.RUNWAY_BRAKING to LocalizationManager.pick(lang, "ВПП и сцепление", "Braking", "Tormozlanma"),
      DesktopOpsHubCategory.WIND_PRESSURE to LocalizationManager.pick(lang, "Ветер и QNH/QFE", "Wind & QNH", "Şemal we QNH"),
    ).forEach { (tab, lbl) ->
      val sel = selectedCategory == tab
      filterRow.add(
        JButton(lbl).apply {
          font = Font("Segoe UI", Font.BOLD, 11)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) pal.accentCyan else null, padding = Insets(4, 10, 4, 10))
          addActionListener {
            selectedCategory = tab
            applyState(state)
          }
        },
      )
    }

    val showAll = selectedCategory == DesktopOpsHubCategory.ALL
    rowBriefing.isVisible = showAll || selectedCategory == DesktopOpsHubCategory.BRIEFING_ATIS
    aiCard.isVisible = rowBriefing.isVisible
    atisCard.isVisible = rowBriefing.isVisible
    routeCard.isVisible = showAll || selectedCategory == DesktopOpsHubCategory.ROUTE
    brakingCard.isVisible = showAll || selectedCategory == DesktopOpsHubCategory.RUNWAY_BRAKING
    rowRouteBraking.isVisible = routeCard.isVisible || brakingCard.isVisible
    rowWindPressure.isVisible = showAll || selectedCategory == DesktopOpsHubCategory.WIND_PRESSURE
    rowWindTrendPerf.isVisible = rowWindPressure.isVisible

    // AI Briefing card
    aiTitleLabel.text = LocalizationManager.pick(lang, "AI Сводка Погоды для Пилота", "AI Pilot Briefing Summary", "AI Uçuşçy Howa Maglumaty")
    aiSubLabel.text = LocalizationManager.pick(lang, "Краткая интерпретация METAR / TAF", "Plain-language METAR / TAF summary", "METAR we TAF düşnükli beýany")
    aiGenerateBtn.text = LocalizationManager.pick(
      lang,
      if (state.aiSummaryText == null) "Сформировать" else "Обновить",
      if (state.aiSummaryText == null) "Generate" else "Refresh",
      if (state.aiSummaryText == null) "Döret" else "Täzele",
    )
    aiSummaryArea.text = state.aiSummaryText ?: LocalizationManager.pick(
      lang,
      "Нажмите «Сформировать», чтобы получить мгновенную интерпретацию METAR и TAF для пилота.",
      "Click 'Generate' to synthesize an instant plain-language METAR & TAF pilot briefing.",
      "METAR we TAF gysgaça beýanyny döretmek üçin «Döret» düwmesine basyň.",
    )
    aiSummaryArea.background = pal.fieldBackground
    aiSummaryArea.foreground = if (state.aiSummaryText != null) pal.textPrimary else pal.textSecondary

    // ATIS card
    refreshAtis(state)

    // Modular operational cards
    routeCard.applyState(state)
    brakingCard.applyState(state)
    crosswindCard.applyState(state)
    windTrendCard.applyState(state)
    perfCard.applyState(state)

    // Converter card
    syncConverterFromState(state, force = false)
    recalculateConverter(state)

    val customSkip = buildSet {
      addAll(routeCard.customPaintedComponents())
      addAll(brakingCard.customPaintedComponents())
      addAll(crosswindCard.customPaintedComponents())
      addAll(windTrendCard.customPaintedComponents())
    }
    DesktopThemeHelper.applyThemeTree(this, pal, skipComponents = customSkip)
    background = pal.bezelSurface
    scrollContent.background = pal.bezelSurface
    scrollPane.background = pal.bezelSurface
    scrollPane.viewport.background = pal.bezelSurface
    DesktopThemeHelper.styleAccentButton(
      btn = atisSpeakBtn,
      bg = if (isSpeakingAtis) pal.tailwindNegative else pal.headwindPositive,
      fg = Color.WHITE,
      padding = Insets(5, 12, 5, 12),
    )
    DesktopThemeHelper.styleButton(aiGenerateBtn, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(5, 10, 5, 10))
    DesktopThemeHelper.styleButton(backButton, pal, padding = Insets(4, 10, 4, 10))

    revalidate()
    repaint()
  }

  private fun refreshAtis(state: DesktopUiState) {
    val lang = state.appLanguage
    val pal = state.palette
    val brakingReport = RunwayBrakingAnalyzer.analyze(
      weather = state.weather,
      primaryRunwayDesignator = state.primaryRunwayCalc.designator,
      preset = brakingCard.selectedPreset,
      language = lang,
    )
    val broadcast = AtisScriptGenerator.generate(
      station = state.station,
      weather = state.weather,
      infoLetter = atisLetter,
      activeRunway = state.primaryRunwayCalc,
      windUnit = state.windUnit,
      pressureUnit = state.pressureUnit,
      brakingReport = brakingReport,
      language = lang,
    )
    atisTitleLabel.text = LocalizationManager.pick(lang, "Голосовой АТИС (Audio ATIS)", "Audio ATIS Broadcast", "Sesli ATIS ýaýlymy")
    atisSubLabel.text = "${state.station.icao} · ${LocalizationManager.pick(lang, "Информация", "Information", "Maglumat")} ${broadcast.infoLetter} (${broadcast.phoneticWord})"
    atisSpeakBtn.text = if (isSpeakingAtis) {
      LocalizationManager.pick(lang, "Стоп", "Stop", "Duruz")
    } else {
      LocalizationManager.pick(lang, "Озвучить", "Broadcast", "Oka")
    }
    atisScriptBtn.text = if (atisIcaoScript) "ICAO EN" else lang.code.uppercase(Locale.US)
    atisTranscriptArea.text = if (atisIcaoScript) broadcast.icaoSpeechText else broadcast.localizedDisplayText
    atisTranscriptArea.background = pal.fieldBackground
    atisTranscriptArea.foreground = pal.textPrimary

    atisLettersPanel.removeAll()
    listOf('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H').forEach { ch ->
      val sel = atisLetter == ch
      atisLettersPanel.add(
        JButton(ch.toString()).apply {
          font = Font("Consolas", Font.BOLD, 11)
          preferredSize = Dimension(28, 24)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) pal.metarAmber else null, padding = Insets(1, 4, 1, 4))
          addActionListener {
            atisLetter = ch
            applyState(state)
          }
        },
      )
    }
  }

  private fun toggleAtisSpeech() {
    val state = lastState ?: return
    val lang = state.appLanguage
    if (isSpeakingAtis) {
      stopAtisSpeech()
      applyState(state)
      return
    }
    val brakingReport = RunwayBrakingAnalyzer.analyze(state.weather, state.primaryRunwayCalc.designator, brakingCard.selectedPreset, lang)
    val broadcast = AtisScriptGenerator.generate(
      station = state.station,
      weather = state.weather,
      infoLetter = atisLetter,
      activeRunway = state.primaryRunwayCalc,
      windUnit = state.windUnit,
      pressureUnit = state.pressureUnit,
      brakingReport = brakingReport,
      language = lang,
    )
    val isWindows = System.getProperty("os.name").lowercase(Locale.US).contains("win")
    if (!isWindows) {
      atisStatusLabel.text = LocalizationManager.pick(
        lang,
        "Синтезатор речи Windows (System.Speech) активен только в Windows.",
        "Windows Speech Synthesizer runs natively on Windows OS.",
        "Sesli okama diňe Windows ulgamynda işleýär.",
      )
      return
    }
    isSpeakingAtis = true
    atisStatusLabel.text = ""
    applyState(state)
    val safeSpeech = broadcast.icaoSpeechText.replace("'", "''")
    Thread {
      try {
        val psCmd = "Add-Type -AssemblyName System.Speech; \$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; \$s.Rate = -1; \$s.Speak('$safeSpeech')"
        val proc = ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", psCmd)
          .redirectErrorStream(true)
          .start()
        ttsProcess = proc
        proc.waitFor()
      } catch (_: Exception) {
        SwingUtilities.invokeLater {
          atisStatusLabel.text = LocalizationManager.pick(lang, "Не удалось запустить озвучку ATIS", "Unable to launch speech synthesizer", "Sesli okama başlap bilmedi")
        }
      } finally {
        ttsProcess = null
        isSpeakingAtis = false
        SwingUtilities.invokeLater {
          lastState?.let { applyState(it) }
        }
      }
    }.apply {
      isDaemon = true
      name = "AtisTtsThread"
      start()
    }
  }

  fun dispose() {
    stopAtisSpeech()
  }

  private fun stopAtisSpeech() {
    isSpeakingAtis = false
    runCatching { ttsProcess?.destroyForcibly() }
    ttsProcess = null
  }

  private fun parseElevMeters(): Int? {
    val v = convElevField.text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return if (convElevFeetMode) UnitConverter.feetToMeters(v.toInt()) else v.toInt()
  }

  private fun syncConverterFromState(state: DesktopUiState, force: Boolean) {
    val qnhVal = state.weather.qnhHpa
    val stChanged = lastConvSyncedIcao != state.station.icao
    val qnhChanged = lastConvSyncedQnh != qnhVal
    if (!force && !convAutoSync && !stChanged) return
    if (!force && !stChanged && !qnhChanged) return
    lastConvSyncedIcao = state.station.icao
    lastConvSyncedQnh = qnhVal
    if (stChanged) convAutoSync = true

    val prev = suppressingEvents
    suppressingEvents = true
    try {
      convElevField.text = if (convElevFeetMode) UnitConverter.metersToFeet(state.station.elevationMeters).toString() else state.station.elevationMeters.toString()
      val hpa = if (convFromQnhToQfe) (qnhVal?.toDouble() ?: 1013.25) else (state.weather.qfeHpa?.toDouble() ?: UnitConverter.computeQfeFromQnhHpa(qnhVal?.toDouble() ?: 1013.25, state.station.elevationMeters))
      convPressField.text = if (convUnit == PressureUnit.HPA) String.format(Locale.US, "%.1f", hpa) else String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(hpa))
    } finally {
      suppressingEvents = prev
    }
  }

  private fun recalculateConverter(state: DesktopUiState) {
    val lang = state.appLanguage
    val pal = state.palette
    convTitleLabel.text = LocalizationManager.pick(lang, "Конвертер QNH ↔ QFE", "QNH ↔ QFE Converter", "QNH ↔ QFE Öwüriji")
    convDirBtn.text = if (convFromQnhToQfe) "QNH → QFE" else "QFE → QNH"
    convUnitBtn.text = convUnit.localizedLabel(lang)
    convElevUnitBtn.text = if (convElevFeetMode) "ft" else (if (lang == AppLanguage.RU) "м" else "m")
    convElevLabel.text = "${LocalizationManager.pick(lang, "Превыш.", "Elev.", "Beýik.")} (${convElevUnitBtn.text}):"
    convPressLabel.text = "${if (convFromQnhToQfe) "QNH" else "QFE"} (${convUnit.localizedLabel(lang)}):"

    val elevM = parseElevMeters()
    val pressVal = convPressField.text.trim().replace(',', '.').toDoubleOrNull()
    val valid = pressVal != null && ((convUnit == PressureUnit.HPA && pressVal in 500.0..1150.0) || (convUnit == PressureUnit.INHG && pressVal in 15.0..35.0))
    if (elevM == null || !valid) {
      convQnhRes.text = "QNH: --"; convQfeRes.text = "QFE: --"; convDeltaRes.text = "Δ: --"
      convPaRes.text = LocalizationManager.pick(lang, "Введите корректное давление", "Enter valid pressure", "Dogry basyşy giriziň")
      convPaRes.putClientProperty("preserveForeground", true)
      convPaRes.foreground = pal.tailwindNegative
      return
    }
    val res = UnitConverter.convertQnhQfe(pressVal!!, convUnit, elevM, convFromQnhToQfe)
    val hpaU = PressureUnit.HPA.localizedLabel(lang)
    val inU = PressureUnit.INHG.localizedLabel(lang)
    val mmU = if (lang == AppLanguage.RU) "мм" else "mmHg"
    convQnhRes.text = String.format(Locale.US, "QNH: %.1f %s · %d %s · %.2f %s", res.qnhHpa, hpaU, res.qnhMmHg, mmU, res.qnhInHg, inU)
    convQfeRes.text = String.format(Locale.US, "QFE: %.1f %s · %d %s · %.2f %s", res.qfeHpa, hpaU, res.qfeMmHg, mmU, res.qfeInHg, inU)
    convPaRes.text = "PA: ${res.pressureAltitudeFeet} ft (${UnitConverter.feetToMeters(res.pressureAltitudeFeet)} ${if (lang == AppLanguage.RU) "м" else "m"})"
    convDeltaRes.text = String.format(Locale.US, "Δ (QNH−QFE): %+.1f %s", res.baricOffsetHpa, hpaU)
    convQnhRes.putClientProperty("preserveForeground", true); convQnhRes.foreground = pal.accentCyan
    convQfeRes.putClientProperty("preserveForeground", true); convQfeRes.foreground = pal.metarAmber
    convPaRes.putClientProperty("preserveForeground", true); convPaRes.foreground = pal.textPrimary
    convDeltaRes.putClientProperty("preserveForeground", true); convDeltaRes.foreground = pal.textSecondary
  }
}
