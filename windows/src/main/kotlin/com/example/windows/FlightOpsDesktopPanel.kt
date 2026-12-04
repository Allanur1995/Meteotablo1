package com.example.windows

import com.example.domain.AirportMapProjection
import com.example.domain.AtisScriptGenerator
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.UnitConverter.PressureCalcUnit
import com.example.model.AppLanguage
import com.example.model.PressureUnit
import com.example.model.WindSpeedUnit
import java.awt.BorderLayout
import java.awt.CardLayout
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
import kotlin.math.roundToInt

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

  // Inline QNH <-> QFE & Wind Speed Calculator state (moved off Main Board)
  private var convSpeedMode = false
  private var convAutoSync = true
  private var convFromQnhToQfe = true
  private var convCalcUnit = PressureCalcUnit.HPA
  private var convElevFeetMode = false
  private var convTargetElevation = false
  private var convSpeedUnit = WindSpeedUnit.KT
  private var convSpeedAutoSync = true
  private var lastConvSyncedIcao: String? = null
  private var lastConvSyncedQnh: Int? = null
  private var lastConvSyncedWind: Int? = null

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

  // Card 6: Calculator Converter (Pressure hPa/inHg/mmHg & Speed kt/m/s/km/h)
  private val convCard = JPanel(BorderLayout(8, 8))
  private val convTitleLabel = JLabel("Калькулятор-конвертер")
  private val convModePressBtn = JButton("Давление")
  private val convModeSpeedBtn = JButton("Скорость")
  private val convDirBtn = JButton("QNH → QFE")
  private val convUnitBtn = JButton("гПа")
  private val convElevUnitBtn = JButton("м")
  private val convSyncBtn = JButton("METAR")
  private val convStdBtn = JButton("STD 1013.25")
  private val convFullBtn = JButton("⊞")
  private val convModeCardsLayout = CardLayout()
  private val convModeCardsPanel = JPanel(convModeCardsLayout)
  private val convPressSubPanel = JPanel(BorderLayout(6, 6))
  private val convSpeedSubPanel = JPanel(BorderLayout(6, 6))
  private val convElevLabel = JLabel("Превыш.:")
  private val convPressLabel = JLabel("Давление:")
  private val convElevField = JTextField("222", 6)
  private val convPressField = JTextField("1013", 7)
  private val convQnhRes = JLabel("QNH: --")
  private val convQfeRes = JLabel("QFE: --")
  private val convPaRes = JLabel("PA: --")
  private val convDeltaRes = JLabel("Δ: --")

  // Speed sub-panel components
  private val speedUnitKtBtn = JButton("kt")
  private val speedUnitMpsBtn = JButton("м/с")
  private val speedUnitKphBtn = JButton("км/ч")
  private val speedInputField = JTextField("10", 7)
  private val speedSyncMetarBtn = JButton("METAR")
  private val speedSyncTafBtn = JButton("TAF")
  private val speedResKt = JLabel("kt: --")
  private val speedResMps = JLabel("м/с: --")
  private val speedResKph = JLabel("км/ч: --")
  private val keypadPanel = JPanel(GridLayout(4, 4, 4, 4))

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

    // Converter Card (Calculator Style: Pressure + Wind Speed + Keypad)
    convTitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    convElevField.font = Font("Consolas", Font.BOLD, 13)
    convPressField.font = Font("Consolas", Font.BOLD, 13)
    speedInputField.font = Font("Consolas", Font.BOLD, 14)
    listOf(convQnhRes, convQfeRes, convPaRes, convDeltaRes, speedResKt, speedResMps, speedResKph).forEach {
      it.font = Font("Consolas", Font.BOLD, 12)
    }

    val convHeader = JPanel(BorderLayout(6, 4)).apply {
      isOpaque = false
      val topRow = JPanel(BorderLayout(6, 2)).apply {
        isOpaque = false
        add(convTitleLabel, BorderLayout.WEST)
        add(
          JPanel(WrapFlowLayout(FlowLayout.RIGHT, 4, 2)).apply {
            isOpaque = false
            add(convModePressBtn); add(convModeSpeedBtn); add(convFullBtn)
          },
          BorderLayout.EAST,
        )
      }
      add(topRow, BorderLayout.NORTH)
    }

    // Pressure Sub-Panel
    val pressToolbar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
      isOpaque = false
      add(convDirBtn); add(convUnitBtn); add(convElevUnitBtn); add(convSyncBtn); add(convStdBtn)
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
    convPressSubPanel.isOpaque = false
    convPressSubPanel.add(pressToolbar, BorderLayout.NORTH)
    convPressSubPanel.add(convInputs, BorderLayout.CENTER)
    convPressSubPanel.add(convResults, BorderLayout.SOUTH)

    // Speed Sub-Panel
    val speedTopBtns = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
      isOpaque = false
      add(speedUnitKtBtn); add(speedUnitMpsBtn); add(speedUnitKphBtn)
      add(speedSyncMetarBtn); add(speedSyncTafBtn)
    }
    val speedInputRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      add(speedInputField)
    }
    val speedResultsRow = JPanel(GridLayout(1, 3, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(speedResKt); add(speedResMps); add(speedResKph)
    }
    convSpeedSubPanel.isOpaque = false
    convSpeedSubPanel.add(speedTopBtns, BorderLayout.NORTH)
    convSpeedSubPanel.add(speedInputRow, BorderLayout.CENTER)
    convSpeedSubPanel.add(speedResultsRow, BorderLayout.SOUTH)

    convModeCardsPanel.isOpaque = false
    convModeCardsPanel.add(convPressSubPanel, "PRESS")
    convModeCardsPanel.add(convSpeedSubPanel, "SPEED")

    // Built-in Calculator Keypad
    keypadPanel.isOpaque = false
    listOf("7", "8", "9", "⌫", "4", "5", "6", "C", "1", "2", "3", "±", "0", "00", ".", "METAR").forEach { keyLabel ->
      val btn = JButton(keyLabel).apply {
        font = Font("Consolas", Font.BOLD, 12)
        margin = Insets(4, 4, 4, 4)
        addActionListener { handleCalculatorKeypad(keyLabel) }
      }
      keypadPanel.add(btn)
    }

    convCard.add(convHeader, BorderLayout.NORTH)
    convCard.add(convModeCardsPanel, BorderLayout.CENTER)
    convCard.add(keypadPanel, BorderLayout.SOUTH)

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

    convModePressBtn.addActionListener {
      convSpeedMode = false
      convModeCardsLayout.show(convModeCardsPanel, "PRESS")
      lastState?.let { recalculateConverter(it) }
    }
    convModeSpeedBtn.addActionListener {
      convSpeedMode = true
      convModeCardsLayout.show(convModeCardsPanel, "SPEED")
      lastState?.let { recalculateConverter(it) }
    }

    convElevField.addFocusListener(object : java.awt.event.FocusAdapter() {
      override fun focusGained(e: java.awt.event.FocusEvent?) { convTargetElevation = true }
    })
    convPressField.addFocusListener(object : java.awt.event.FocusAdapter() {
      override fun focusGained(e: java.awt.event.FocusEvent?) { convTargetElevation = false }
    })

    convDirBtn.addActionListener {
      convFromQnhToQfe = !convFromQnhToQfe
      lastState?.let {
        syncConverterFromState(it, force = true)
        recalculateConverter(it)
      }
    }
    convUnitBtn.addActionListener {
      val parsed = convPressField.text.trim().replace(',', '.').toDoubleOrNull()
      val units = PressureCalcUnit.entries
      val nextUnit = units[(convCalcUnit.ordinal + 1) % units.size]
      if (parsed != null) {
        val hpa = UnitConverter.convertPressureToHpa(parsed, convCalcUnit)
        suppressingEvents = true
        convPressField.text = formatCalcPressure(hpa, nextUnit)
        suppressingEvents = false
      }
      convCalcUnit = nextUnit
      lastState?.let { recalculateConverter(it) }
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
      convPressField.text = formatCalcPressure(1013.25, convCalcUnit)
      suppressingEvents = false
      lastState?.let { recalculateConverter(it) }
    }
    convFullBtn.addActionListener { onOpenFullPressure() }

    val switchSpeedUnit: (WindSpeedUnit) -> Unit = { target ->
      val parsed = speedInputField.text.trim().replace(',', '.').toDoubleOrNull()
      if (parsed != null && target != convSpeedUnit) {
        val conv = UnitConverter.convertWind(parsed, convSpeedUnit, target)
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", conv).removeSuffix(".0")
        suppressingEvents = false
      }
      convSpeedUnit = target
      lastState?.let { recalculateConverter(it) }
    }
    speedUnitKtBtn.addActionListener { switchSpeedUnit(WindSpeedUnit.KT) }
    speedUnitMpsBtn.addActionListener { switchSpeedUnit(WindSpeedUnit.MPS) }
    speedUnitKphBtn.addActionListener { switchSpeedUnit(WindSpeedUnit.KPH) }
    speedSyncMetarBtn.addActionListener {
      convSpeedAutoSync = true
      lastState?.let { st ->
        val kt = UnitConverter.extractFirstWindSpeedKt(st.weather.rawMetar) ?: st.weather.wind.speedKt.toDouble()
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(kt, convSpeedUnit)).removeSuffix(".0")
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    speedSyncTafBtn.addActionListener {
      convSpeedAutoSync = false
      lastState?.let { st ->
        val kt = UnitConverter.extractFirstWindSpeedKt(st.weather.rawTaf) ?: return@let
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(kt, convSpeedUnit)).removeSuffix(".0")
        suppressingEvents = false
        recalculateConverter(st)
      }
    }

    val convDoc = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onConvTyped()
      override fun removeUpdate(e: DocumentEvent?) = onConvTyped()
      override fun changedUpdate(e: DocumentEvent?) = onConvTyped()
    }
    convElevField.document.addDocumentListener(convDoc)
    convPressField.document.addDocumentListener(convDoc)
    speedInputField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onSpeedTyped()
      override fun removeUpdate(e: DocumentEvent?) = onSpeedTyped()
      override fun changedUpdate(e: DocumentEvent?) = onSpeedTyped()
    })
  }

  private fun onConvTyped() {
    if (suppressingEvents) return
    convAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  private fun onSpeedTyped() {
    if (suppressingEvents) return
    convSpeedAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  private fun handleCalculatorKeypad(keyLabel: String) {
    val state = lastState ?: return
    if (keyLabel == "METAR") {
      if (convSpeedMode) speedSyncMetarBtn.doClick() else convSyncBtn.doClick()
      return
    }
    val mappedKey = if (keyLabel == "±") "-" else keyLabel
    if (convSpeedMode) {
      convSpeedAutoSync = false
      suppressingEvents = true
      speedInputField.text = if (mappedKey == "00") {
        (speedInputField.text + "00").take(8)
      } else {
        UnitConverter.applyCalculatorKey(speedInputField.text, mappedKey, allowNegative = false)
      }
      suppressingEvents = false
      recalculateConverter(state)
    } else if (convTargetElevation) {
      convAutoSync = false
      suppressingEvents = true
      convElevField.text = if (mappedKey == "00") {
        (convElevField.text + "00").take(5)
      } else {
        UnitConverter.applyCalculatorKey(convElevField.text, mappedKey, allowNegative = true, maxLength = 5)
      }
      suppressingEvents = false
      recalculateConverter(state)
    } else {
      convAutoSync = false
      suppressingEvents = true
      convPressField.text = if (mappedKey == "00") {
        (convPressField.text + "00").take(8)
      } else {
        UnitConverter.applyCalculatorKey(convPressField.text, mappedKey, allowNegative = false)
      }
      suppressingEvents = false
      recalculateConverter(state)
    }
  }

  private fun formatCalcPressure(hpa: Double, unit: PressureCalcUnit): String = when (unit) {
    PressureCalcUnit.HPA -> String.format(Locale.US, "%.1f", hpa).removeSuffix(".0")
    PressureCalcUnit.INHG -> String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(hpa))
    PressureCalcUnit.MMHG -> UnitConverter.convertHpaToMmHgDouble(hpa).roundToInt().toString()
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
    val windVal = state.weather.wind.speedKt
    val stChanged = lastConvSyncedIcao != state.station.icao
    val qnhChanged = lastConvSyncedQnh != qnhVal
    val windChanged = lastConvSyncedWind != windVal
    if (!force && !convAutoSync && !convSpeedAutoSync && !stChanged) return

    lastConvSyncedIcao = state.station.icao
    if (stChanged) {
      convAutoSync = true
      convSpeedAutoSync = true
    }

    val prev = suppressingEvents
    suppressingEvents = true
    try {
      if (force || convAutoSync || stChanged || qnhChanged) {
        lastConvSyncedQnh = qnhVal
        convElevField.text = if (convElevFeetMode) UnitConverter.metersToFeet(state.station.elevationMeters).toString() else state.station.elevationMeters.toString()
        val hpa = if (convFromQnhToQfe) (qnhVal?.toDouble() ?: 1013.25) else (state.weather.qfeHpa?.toDouble() ?: UnitConverter.computeQfeFromQnhHpa(qnhVal?.toDouble() ?: 1013.25, state.station.elevationMeters))
        convPressField.text = formatCalcPressure(hpa, convCalcUnit)
      }
      if (force || convSpeedAutoSync || stChanged || windChanged) {
        lastConvSyncedWind = windVal
        val metarKt = UnitConverter.extractFirstWindSpeedKt(state.weather.rawMetar) ?: windVal.toDouble()
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(metarKt, convSpeedUnit)).removeSuffix(".0")
      }
    } finally {
      suppressingEvents = prev
    }
  }

  private fun recalculateConverter(state: DesktopUiState) {
    val lang = state.appLanguage
    val pal = state.palette
    convTitleLabel.text = LocalizationManager.pick(lang, "Калькулятор-конвертер", "Unit Calculator", "Kalkulýator-öwüriji")
    convModePressBtn.text = LocalizationManager.pick(lang, "Давление", "Pressure", "Basyş")
    convModeSpeedBtn.text = LocalizationManager.pick(lang, "Скорость", "Speed", "Tizlik")
    DesktopThemeHelper.styleButton(convModePressBtn, pal, isActive = !convSpeedMode, accentBorder = if (!convSpeedMode) pal.metarAmber else null, padding = Insets(4, 10, 4, 10))
    DesktopThemeHelper.styleButton(convModeSpeedBtn, pal, isActive = convSpeedMode, accentBorder = if (convSpeedMode) pal.accentCyan else null, padding = Insets(4, 10, 4, 10))
    convModeCardsLayout.show(convModeCardsPanel, if (convSpeedMode) "SPEED" else "PRESS")

    // Pressure calculation
    convDirBtn.text = if (convFromQnhToQfe) "QNH → QFE" else "QFE → QNH"
    convUnitBtn.text = convCalcUnit.localizedLabel(lang)
    convElevUnitBtn.text = if (convElevFeetMode) "ft" else (if (lang == AppLanguage.RU) "м" else "m")
    convElevLabel.text = "${LocalizationManager.pick(lang, "Превыш.", "Elev.", "Beýik.")} (${convElevUnitBtn.text}):"
    convPressLabel.text = "${if (convFromQnhToQfe) "QNH" else "QFE"} (${convCalcUnit.localizedLabel(lang)}):"

    val elevM = parseElevMeters()
    val pressVal = convPressField.text.trim().replace(',', '.').toDoubleOrNull()
    val hpaVal = pressVal?.let { UnitConverter.convertPressureToHpa(it, convCalcUnit) }
    val valid = hpaVal != null && hpaVal in 500.0..1150.0
    if (elevM == null || !valid) {
      convQnhRes.text = "QNH: --"; convQfeRes.text = "QFE: --"; convDeltaRes.text = "Δ: --"
      convPaRes.text = LocalizationManager.pick(lang, "Введите корректное давление", "Enter valid pressure", "Dogry basyşy giriziň")
      convPaRes.putClientProperty("preserveForeground", true)
      convPaRes.foreground = pal.tailwindNegative
    } else {
      val res = UnitConverter.convertQnhQfe(hpaVal!!, PressureUnit.HPA, elevM, convFromQnhToQfe)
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

    // Speed calculation
    speedUnitKtBtn.text = WindSpeedUnit.KT.localizedLabel(lang)
    speedUnitMpsBtn.text = WindSpeedUnit.MPS.localizedLabel(lang)
    speedUnitKphBtn.text = WindSpeedUnit.KPH.localizedLabel(lang)
    DesktopThemeHelper.styleButton(speedUnitKtBtn, pal, isActive = convSpeedUnit == WindSpeedUnit.KT, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(speedUnitMpsBtn, pal, isActive = convSpeedUnit == WindSpeedUnit.MPS, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(speedUnitKphBtn, pal, isActive = convSpeedUnit == WindSpeedUnit.KPH, padding = Insets(4, 8, 4, 8))
    val tafKt = UnitConverter.extractFirstWindSpeedKt(state.weather.rawTaf)
    speedSyncMetarBtn.text = "METAR ${state.weather.wind.speedKt}kt"
    speedSyncTafBtn.isEnabled = tafKt != null
    speedSyncTafBtn.text = tafKt?.let { "TAF ${kotlin.math.round(it).toInt()}kt" } ?: "TAF --"

    val enteredSpd = speedInputField.text.trim().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 500.0)
    if (enteredSpd == null) {
      speedResKt.text = "kt: --"; speedResMps.text = "${WindSpeedUnit.MPS.localizedLabel(lang)}: --"; speedResKph.text = "${WindSpeedUnit.KPH.localizedLabel(lang)}: --"
    } else {
      val sKt = UnitConverter.convertWind(enteredSpd, convSpeedUnit, WindSpeedUnit.KT)
      val sMps = UnitConverter.convertWind(enteredSpd, convSpeedUnit, WindSpeedUnit.MPS)
      val sKph = UnitConverter.convertWind(enteredSpd, convSpeedUnit, WindSpeedUnit.KPH)
      speedResKt.text = String.format(Locale.US, "%.1f %s", sKt, WindSpeedUnit.KT.localizedLabel(lang))
      speedResMps.text = String.format(Locale.US, "%.1f %s", sMps, WindSpeedUnit.MPS.localizedLabel(lang))
      speedResKph.text = String.format(Locale.US, "%.1f %s", sKph, WindSpeedUnit.KPH.localizedLabel(lang))
      speedResKt.putClientProperty("preserveForeground", true); speedResKt.foreground = pal.accentCyan
      speedResMps.putClientProperty("preserveForeground", true); speedResMps.foreground = pal.metarAmber
      speedResKph.putClientProperty("preserveForeground", true); speedResKph.foreground = pal.headwindPositive
    }
  }
}
