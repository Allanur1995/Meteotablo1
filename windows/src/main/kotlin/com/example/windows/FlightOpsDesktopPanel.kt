package com.example.windows

import com.example.domain.AirportMapProjection
import com.example.domain.AtisScriptGenerator
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.UnitConverter.AngleUnit
import com.example.domain.UnitConverter.LengthUnit
import com.example.domain.UnitConverter.PressureCalcUnit
import com.example.domain.UnitConverter.SpeedCalcUnit
import com.example.domain.UnitConverter.TemperatureUnit
import com.example.model.AppLanguage
import com.example.model.PressureUnit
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

enum class DesktopConvMode(val cardName: String) {
  PRESS("PRESS"),
  SPEED("SPEED"),
  DIST("DIST"),
  ANGLE("ANGLE"),
  TEMP("TEMP"),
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

  // Inline 5-mode Aviation Calculator-Converter state
  private var convMode = DesktopConvMode.PRESS
  private var convAutoSync = true
  private var convFromQnhToQfe = true
  private var convCalcUnit = PressureCalcUnit.HPA
  private var convElevFeetMode = false
  private var convTargetElevation = false
  private var convSpeedUnit = SpeedCalcUnit.KNOTS
  private var convSpeedAutoSync = true
  private var convDistUnit = LengthUnit.METERS
  private var convDistAutoSync = true
  private var convAngleUnit = AngleUnit.DEGREES
  private var convAngleAutoSync = true
  private var convTempUnit = TemperatureUnit.CELSIUS
  private var convTempAutoSync = true
  private var lastConvSyncedIcao: String? = null
  private var lastConvSyncedQnh: Int? = null
  private var lastConvSyncedWind: Int? = null
  private var lastConvSyncedVis: Int? = null
  private var lastConvSyncedTemp: Int? = null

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

  // Card 6: Calculator Converter (Pressure / Speed / Distance / Angle / Temperature)
  private val convCard = JPanel(BorderLayout(8, 8))
  private val convTitleLabel = JLabel("Калькулятор-конвертер")
  private val convModePressBtn = JButton("Давление")
  private val convModeSpeedBtn = JButton("Скорость")
  private val convModeDistBtn = JButton("Дистанция")
  private val convModeAngleBtn = JButton("Градусы")
  private val convModeTempBtn = JButton("Темп.")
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
  private val convDistSubPanel = JPanel(BorderLayout(6, 6))
  private val convAngleSubPanel = JPanel(BorderLayout(6, 6))
  private val convTempSubPanel = JPanel(BorderLayout(6, 6))
  private val convElevLabel = JLabel("Превыш.:")
  private val convPressLabel = JLabel("Давление:")
  private val convElevField = JTextField("222", 6)
  private val convPressField = JTextField("1013", 7)
  private val convQnhRes = JLabel("QNH: --")
  private val convQfeRes = JLabel("QFE: --")
  private val convPaRes = JLabel("PA: --")
  private val convDeltaRes = JLabel("Δ: --")

  // Speed sub-panel components (kt / m/s / km/h / mph)
  private val speedUnitKtBtn = JButton("kt")
  private val speedUnitMpsBtn = JButton("м/с")
  private val speedUnitKphBtn = JButton("км/ч")
  private val speedUnitMphBtn = JButton("mph")
  private val speedInputField = JTextField("10", 7)
  private val speedSyncMetarBtn = JButton("METAR")
  private val speedSyncTafBtn = JButton("TAF")
  private val speedResKt = JLabel("kt: --")
  private val speedResMps = JLabel("м/с: --")
  private val speedResKph = JLabel("км/ч: --")
  private val speedResMph = JLabel("mph: --")

  // Distance sub-panel components (m / ft / km / NM / SM)
  private val distUnitMBtn = JButton("м")
  private val distUnitFtBtn = JButton("ft")
  private val distUnitKmBtn = JButton("km")
  private val distUnitNmBtn = JButton("NM")
  private val distUnitSmBtn = JButton("SM")
  private val distInputField = JTextField("9999", 8)
  private val distSyncMorBtn = JButton("METAR MOR")
  private val distSyncElevBtn = JButton("Elev.")
  private val distResM = JLabel("m: --")
  private val distResFt = JLabel("ft: --")
  private val distResKm = JLabel("km: --")
  private val distResNm = JLabel("NM: --")
  private val distResSm = JLabel("SM: --")

  // Angle sub-panel components (° / rad / ±180°)
  private val angleUnitDegBtn = JButton("°")
  private val angleUnitRadBtn = JButton("rad")
  private val angleInputField = JTextField("180", 7)
  private val angleSyncWindBtn = JButton("Wind")
  private val angleSyncRwyBtn = JButton("RWY")
  private val angleRecipBtn = JButton("+180°")
  private val angleResDeg = JLabel("°: --")
  private val angleResRad = JLabel("rad: --")
  private val angleResRecip = JLabel("±180°: --")

  // Temperature sub-panel components (°C / °F / K)
  private val tempUnitCBtn = JButton("°C")
  private val tempUnitFBtn = JButton("°F")
  private val tempUnitKBtn = JButton("K")
  private val tempInputField = JTextField("15", 7)
  private val tempSyncTBtn = JButton("T")
  private val tempSyncDpBtn = JButton("DP")
  private val tempSyncIsaBtn = JButton("ISA 15°C")
  private val tempResC = JLabel("°C: --")
  private val tempResF = JLabel("°F: --")
  private val tempResK = JLabel("K: --")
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

    // Converter Card (5-mode Aviation Calculator + Keypad)
    convTitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    listOf(convElevField, convPressField, speedInputField, distInputField, angleInputField, tempInputField).forEach {
      it.font = Font("Consolas", Font.BOLD, 13)
    }
    listOf(
      convQnhRes, convQfeRes, convPaRes, convDeltaRes,
      speedResKt, speedResMps, speedResKph, speedResMph,
      distResM, distResFt, distResKm, distResNm, distResSm,
      angleResDeg, angleResRad, angleResRecip,
      tempResC, tempResF, tempResK,
    ).forEach {
      it.font = Font("Consolas", Font.BOLD, 12)
    }

    val convHeader = JPanel(BorderLayout(6, 4)).apply {
      isOpaque = false
      val topRow = JPanel(BorderLayout(6, 2)).apply {
        isOpaque = false
        add(convTitleLabel, BorderLayout.WEST)
        add(convFullBtn, BorderLayout.EAST)
      }
      val modeRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
        isOpaque = false
        add(convModePressBtn)
        add(convModeSpeedBtn)
        add(convModeDistBtn)
        add(convModeAngleBtn)
        add(convModeTempBtn)
      }
      add(topRow, BorderLayout.NORTH)
      add(modeRow, BorderLayout.SOUTH)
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
      add(speedUnitKtBtn); add(speedUnitMpsBtn); add(speedUnitKphBtn); add(speedUnitMphBtn)
      add(speedSyncMetarBtn); add(speedSyncTafBtn)
    }
    val speedInputRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      add(speedInputField)
    }
    val speedResultsRow = JPanel(GridLayout(2, 2, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(speedResKt); add(speedResMps); add(speedResKph); add(speedResMph)
    }
    convSpeedSubPanel.isOpaque = false
    convSpeedSubPanel.add(speedTopBtns, BorderLayout.NORTH)
    convSpeedSubPanel.add(speedInputRow, BorderLayout.CENTER)
    convSpeedSubPanel.add(speedResultsRow, BorderLayout.SOUTH)

    // Distance Sub-Panel
    val distTopBtns = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
      isOpaque = false
      add(distUnitMBtn); add(distUnitFtBtn); add(distUnitKmBtn); add(distUnitNmBtn); add(distUnitSmBtn)
      add(distSyncMorBtn); add(distSyncElevBtn)
    }
    val distInputRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      add(distInputField)
    }
    val distResultsRow = JPanel(GridLayout(2, 3, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(distResM); add(distResFt); add(distResKm); add(distResNm); add(distResSm)
    }
    convDistSubPanel.isOpaque = false
    convDistSubPanel.add(distTopBtns, BorderLayout.NORTH)
    convDistSubPanel.add(distInputRow, BorderLayout.CENTER)
    convDistSubPanel.add(distResultsRow, BorderLayout.SOUTH)

    // Angle Sub-Panel
    val angleTopBtns = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
      isOpaque = false
      add(angleUnitDegBtn); add(angleUnitRadBtn)
      add(angleSyncWindBtn); add(angleSyncRwyBtn); add(angleRecipBtn)
    }
    val angleInputRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      add(angleInputField)
    }
    val angleResultsRow = JPanel(GridLayout(1, 3, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(angleResDeg); add(angleResRad); add(angleResRecip)
    }
    convAngleSubPanel.isOpaque = false
    convAngleSubPanel.add(angleTopBtns, BorderLayout.NORTH)
    convAngleSubPanel.add(angleInputRow, BorderLayout.CENTER)
    convAngleSubPanel.add(angleResultsRow, BorderLayout.SOUTH)

    // Temperature Sub-Panel
    val tempTopBtns = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
      isOpaque = false
      add(tempUnitCBtn); add(tempUnitFBtn); add(tempUnitKBtn)
      add(tempSyncTBtn); add(tempSyncDpBtn); add(tempSyncIsaBtn)
    }
    val tempInputRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
      isOpaque = false
      add(tempInputField)
    }
    val tempResultsRow = JPanel(GridLayout(1, 3, 8, 6)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
      add(tempResC); add(tempResF); add(tempResK)
    }
    convTempSubPanel.isOpaque = false
    convTempSubPanel.add(tempTopBtns, BorderLayout.NORTH)
    convTempSubPanel.add(tempInputRow, BorderLayout.CENTER)
    convTempSubPanel.add(tempResultsRow, BorderLayout.SOUTH)

    convModeCardsPanel.isOpaque = false
    convModeCardsPanel.add(convPressSubPanel, DesktopConvMode.PRESS.cardName)
    convModeCardsPanel.add(convSpeedSubPanel, DesktopConvMode.SPEED.cardName)
    convModeCardsPanel.add(convDistSubPanel, DesktopConvMode.DIST.cardName)
    convModeCardsPanel.add(convAngleSubPanel, DesktopConvMode.ANGLE.cardName)
    convModeCardsPanel.add(convTempSubPanel, DesktopConvMode.TEMP.cardName)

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

    val switchConvMode: (DesktopConvMode) -> Unit = { target ->
      convMode = target
      convModeCardsLayout.show(convModeCardsPanel, target.cardName)
      lastState?.let { recalculateConverter(it) }
    }
    convModePressBtn.addActionListener { switchConvMode(DesktopConvMode.PRESS) }
    convModeSpeedBtn.addActionListener { switchConvMode(DesktopConvMode.SPEED) }
    convModeDistBtn.addActionListener { switchConvMode(DesktopConvMode.DIST) }
    convModeAngleBtn.addActionListener { switchConvMode(DesktopConvMode.ANGLE) }
    convModeTempBtn.addActionListener { switchConvMode(DesktopConvMode.TEMP) }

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

    // Speed handlers
    val switchSpeedUnit: (SpeedCalcUnit) -> Unit = { target ->
      val parsed = speedInputField.text.trim().replace(',', '.').toDoubleOrNull()
      if (parsed != null && target != convSpeedUnit) {
        val conv = UnitConverter.convertSpeedAdvanced(parsed, convSpeedUnit, target)
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", conv).removeSuffix(".0")
        suppressingEvents = false
      }
      convSpeedUnit = target
      lastState?.let { recalculateConverter(it) }
    }
    speedUnitKtBtn.addActionListener { switchSpeedUnit(SpeedCalcUnit.KNOTS) }
    speedUnitMpsBtn.addActionListener { switchSpeedUnit(SpeedCalcUnit.MPS) }
    speedUnitKphBtn.addActionListener { switchSpeedUnit(SpeedCalcUnit.KPH) }
    speedUnitMphBtn.addActionListener { switchSpeedUnit(SpeedCalcUnit.MPH) }
    speedSyncMetarBtn.addActionListener {
      convSpeedAutoSync = true
      lastState?.let { st ->
        val kt = UnitConverter.extractFirstWindSpeedKt(st.weather.rawMetar) ?: st.weather.wind.speedKt.toDouble()
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, convSpeedUnit)).removeSuffix(".0")
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    speedSyncTafBtn.addActionListener {
      convSpeedAutoSync = false
      lastState?.let { st ->
        val kt = UnitConverter.extractFirstWindSpeedKt(st.weather.rawTaf) ?: return@let
        suppressingEvents = true
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, convSpeedUnit)).removeSuffix(".0")
        suppressingEvents = false
        recalculateConverter(st)
      }
    }

    // Distance handlers
    val switchDistUnit: (LengthUnit) -> Unit = { target ->
      val parsed = distInputField.text.trim().replace(',', '.').toDoubleOrNull()
      if (parsed != null && target != convDistUnit) {
        val conv = UnitConverter.convertLength(parsed, convDistUnit, target)
        val dec = if (target == LengthUnit.METERS || target == LengthUnit.FEET) 1 else 3
        suppressingEvents = true
        distInputField.text = formatCleanDesktopCalc(conv, dec)
        suppressingEvents = false
      }
      convDistUnit = target
      lastState?.let { recalculateConverter(it) }
    }
    distUnitMBtn.addActionListener { switchDistUnit(LengthUnit.METERS) }
    distUnitFtBtn.addActionListener { switchDistUnit(LengthUnit.FEET) }
    distUnitKmBtn.addActionListener { switchDistUnit(LengthUnit.KILOMETERS) }
    distUnitNmBtn.addActionListener { switchDistUnit(LengthUnit.NAUTICAL_MILES) }
    distUnitSmBtn.addActionListener { switchDistUnit(LengthUnit.STATUTE_MILES) }
    distSyncMorBtn.addActionListener {
      convDistAutoSync = true
      lastState?.let { st ->
        val visM = (st.weather.visibilityMeters ?: 9999).toDouble()
        val dec = if (convDistUnit == LengthUnit.METERS || convDistUnit == LengthUnit.FEET) 1 else 3
        suppressingEvents = true
        distInputField.text = formatCleanDesktopCalc(UnitConverter.convertLength(visM, LengthUnit.METERS, convDistUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    distSyncElevBtn.addActionListener {
      convDistAutoSync = false
      lastState?.let { st ->
        val elevM = st.station.elevationMeters.toDouble()
        val dec = if (convDistUnit == LengthUnit.METERS || convDistUnit == LengthUnit.FEET) 1 else 3
        suppressingEvents = true
        distInputField.text = formatCleanDesktopCalc(UnitConverter.convertLength(elevM, LengthUnit.METERS, convDistUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }

    // Angle handlers
    val switchAngleUnit: (AngleUnit) -> Unit = { target ->
      val parsed = angleInputField.text.trim().replace(',', '.').toDoubleOrNull()
      if (parsed != null && target != convAngleUnit) {
        val conv = UnitConverter.convertAngle(parsed, convAngleUnit, target)
        val dec = if (target == AngleUnit.DEGREES) 1 else 4
        suppressingEvents = true
        angleInputField.text = formatCleanDesktopCalc(conv, dec)
        suppressingEvents = false
      }
      convAngleUnit = target
      lastState?.let { recalculateConverter(it) }
    }
    angleUnitDegBtn.addActionListener { switchAngleUnit(AngleUnit.DEGREES) }
    angleUnitRadBtn.addActionListener { switchAngleUnit(AngleUnit.RADIANS) }
    angleSyncWindBtn.addActionListener {
      convAngleAutoSync = true
      lastState?.let { st ->
        val deg = (st.weather.wind.directionDeg ?: st.primaryRunwayCalc.headingDeg).toDouble()
        val dec = if (convAngleUnit == AngleUnit.DEGREES) 1 else 4
        suppressingEvents = true
        angleInputField.text = formatCleanDesktopCalc(UnitConverter.convertAngle(deg, AngleUnit.DEGREES, convAngleUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    angleSyncRwyBtn.addActionListener {
      convAngleAutoSync = false
      lastState?.let { st ->
        val deg = st.primaryRunwayCalc.headingDeg.toDouble()
        val dec = if (convAngleUnit == AngleUnit.DEGREES) 1 else 4
        suppressingEvents = true
        angleInputField.text = formatCleanDesktopCalc(UnitConverter.convertAngle(deg, AngleUnit.DEGREES, convAngleUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    angleRecipBtn.addActionListener {
      convAngleAutoSync = false
      val raw = angleInputField.text.trim().replace(',', '.').toDoubleOrNull() ?: return@addActionListener
      val deg = UnitConverter.convertAngle(raw, convAngleUnit, AngleUnit.DEGREES)
      val recip = UnitConverter.reciprocalCourse(deg)
      val dec = if (convAngleUnit == AngleUnit.DEGREES) 1 else 4
      suppressingEvents = true
      angleInputField.text = formatCleanDesktopCalc(UnitConverter.convertAngle(recip, AngleUnit.DEGREES, convAngleUnit), dec)
      suppressingEvents = false
      lastState?.let { recalculateConverter(it) }
    }

    // Temperature handlers
    val switchTempUnit: (TemperatureUnit) -> Unit = { target ->
      val parsed = tempInputField.text.trim().replace(',', '.').toDoubleOrNull()
      if (parsed != null && target != convTempUnit) {
        val conv = UnitConverter.convertTemperature(parsed, convTempUnit, target)
        val dec = if (target == TemperatureUnit.KELVIN) 2 else 1
        suppressingEvents = true
        tempInputField.text = formatCleanDesktopCalc(conv, dec)
        suppressingEvents = false
      }
      convTempUnit = target
      lastState?.let { recalculateConverter(it) }
    }
    tempUnitCBtn.addActionListener { switchTempUnit(TemperatureUnit.CELSIUS) }
    tempUnitFBtn.addActionListener { switchTempUnit(TemperatureUnit.FAHRENHEIT) }
    tempUnitKBtn.addActionListener { switchTempUnit(TemperatureUnit.KELVIN) }
    tempSyncTBtn.addActionListener {
      convTempAutoSync = true
      lastState?.let { st ->
        val tc = (st.weather.temperatureC ?: 15).toDouble()
        val dec = if (convTempUnit == TemperatureUnit.KELVIN) 2 else 1
        suppressingEvents = true
        tempInputField.text = formatCleanDesktopCalc(UnitConverter.convertTemperature(tc, TemperatureUnit.CELSIUS, convTempUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    tempSyncDpBtn.addActionListener {
      convTempAutoSync = false
      lastState?.let { st ->
        val dp = (st.weather.dewPointC ?: st.weather.temperatureC ?: 5).toDouble()
        val dec = if (convTempUnit == TemperatureUnit.KELVIN) 2 else 1
        suppressingEvents = true
        tempInputField.text = formatCleanDesktopCalc(UnitConverter.convertTemperature(dp, TemperatureUnit.CELSIUS, convTempUnit), dec)
        suppressingEvents = false
        recalculateConverter(st)
      }
    }
    tempSyncIsaBtn.addActionListener {
      convTempAutoSync = false
      val dec = if (convTempUnit == TemperatureUnit.KELVIN) 2 else 1
      suppressingEvents = true
      tempInputField.text = formatCleanDesktopCalc(UnitConverter.convertTemperature(15.0, TemperatureUnit.CELSIUS, convTempUnit), dec)
      suppressingEvents = false
      lastState?.let { recalculateConverter(it) }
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
    distInputField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onDistTyped()
      override fun removeUpdate(e: DocumentEvent?) = onDistTyped()
      override fun changedUpdate(e: DocumentEvent?) = onDistTyped()
    })
    angleInputField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onAngleTyped()
      override fun removeUpdate(e: DocumentEvent?) = onAngleTyped()
      override fun changedUpdate(e: DocumentEvent?) = onAngleTyped()
    })
    tempInputField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = onTempTyped()
      override fun removeUpdate(e: DocumentEvent?) = onTempTyped()
      override fun changedUpdate(e: DocumentEvent?) = onTempTyped()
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

  private fun onDistTyped() {
    if (suppressingEvents) return
    convDistAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  private fun onAngleTyped() {
    if (suppressingEvents) return
    convAngleAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  private fun onTempTyped() {
    if (suppressingEvents) return
    convTempAutoSync = false
    lastState?.let { recalculateConverter(it) }
  }

  private fun handleCalculatorKeypad(keyLabel: String) {
    val state = lastState ?: return
    if (keyLabel == "METAR") {
      when (convMode) {
        DesktopConvMode.PRESS -> convSyncBtn.doClick()
        DesktopConvMode.SPEED -> speedSyncMetarBtn.doClick()
        DesktopConvMode.DIST -> distSyncMorBtn.doClick()
        DesktopConvMode.ANGLE -> angleSyncWindBtn.doClick()
        DesktopConvMode.TEMP -> tempSyncTBtn.doClick()
      }
      return
    }
    val mappedKey = if (keyLabel == "±") "-" else keyLabel
    val targetField: JTextField
    val allowNeg: Boolean
    val maxLen: Int
    when (convMode) {
      DesktopConvMode.SPEED -> {
        convSpeedAutoSync = false
        targetField = speedInputField
        allowNeg = false
        maxLen = 8
      }
      DesktopConvMode.DIST -> {
        convDistAutoSync = false
        targetField = distInputField
        allowNeg = false
        maxLen = 9
      }
      DesktopConvMode.ANGLE -> {
        convAngleAutoSync = false
        targetField = angleInputField
        allowNeg = true
        maxLen = 8
      }
      DesktopConvMode.TEMP -> {
        convTempAutoSync = false
        targetField = tempInputField
        allowNeg = true
        maxLen = 7
      }
      DesktopConvMode.PRESS -> {
        convAutoSync = false
        if (convTargetElevation) {
          targetField = convElevField
          allowNeg = true
          maxLen = 5
        } else {
          targetField = convPressField
          allowNeg = false
          maxLen = 8
        }
      }
    }
    suppressingEvents = true
    targetField.text = if (mappedKey == "00") {
      (targetField.text + "00").take(maxLen)
    } else {
      UnitConverter.applyCalculatorKey(targetField.text, mappedKey, allowNegative = allowNeg, maxLength = maxLen)
    }
    suppressingEvents = false
    recalculateConverter(state)
  }

  private fun formatCleanDesktopCalc(value: Double, decimals: Int): String {
    val raw = String.format(Locale.US, "%.${decimals}f", value)
    return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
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
    val visVal = state.weather.visibilityMeters
    val tempVal = state.weather.temperatureC
    val stChanged = lastConvSyncedIcao != state.station.icao
    val qnhChanged = lastConvSyncedQnh != qnhVal
    val windChanged = lastConvSyncedWind != windVal
    val visChanged = lastConvSyncedVis != visVal
    val tempChanged = lastConvSyncedTemp != tempVal
    if (!force && !convAutoSync && !convSpeedAutoSync && !convDistAutoSync && !convAngleAutoSync && !convTempAutoSync && !stChanged) return

    lastConvSyncedIcao = state.station.icao
    if (stChanged) {
      convAutoSync = true
      convSpeedAutoSync = true
      convDistAutoSync = true
      convAngleAutoSync = true
      convTempAutoSync = true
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
        speedInputField.text = String.format(Locale.US, "%.1f", UnitConverter.convertSpeedAdvanced(metarKt, SpeedCalcUnit.KNOTS, convSpeedUnit)).removeSuffix(".0")
      }
      if (force || convDistAutoSync || stChanged || visChanged) {
        lastConvSyncedVis = visVal
        val visM = (visVal ?: 9999).toDouble()
        val dec = if (convDistUnit == LengthUnit.METERS || convDistUnit == LengthUnit.FEET) 1 else 3
        distInputField.text = formatCleanDesktopCalc(UnitConverter.convertLength(visM, LengthUnit.METERS, convDistUnit), dec)
      }
      if (force || convAngleAutoSync || stChanged) {
        val deg = (state.weather.wind.directionDeg ?: state.primaryRunwayCalc.headingDeg).toDouble()
        val dec = if (convAngleUnit == AngleUnit.DEGREES) 1 else 4
        angleInputField.text = formatCleanDesktopCalc(UnitConverter.convertAngle(deg, AngleUnit.DEGREES, convAngleUnit), dec)
      }
      if (force || convTempAutoSync || stChanged || tempChanged) {
        lastConvSyncedTemp = tempVal
        val tc = (tempVal ?: 15).toDouble()
        val dec = if (convTempUnit == TemperatureUnit.KELVIN) 2 else 1
        tempInputField.text = formatCleanDesktopCalc(UnitConverter.convertTemperature(tc, TemperatureUnit.CELSIUS, convTempUnit), dec)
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
    convModeDistBtn.text = LocalizationManager.pick(lang, "Дистанция", "Distance", "Uzaklyk")
    convModeAngleBtn.text = LocalizationManager.pick(lang, "Градусы", "Angle", "Gradus")
    convModeTempBtn.text = LocalizationManager.pick(lang, "Темп.", "Temp", "Temp.")
    DesktopThemeHelper.styleButton(convModePressBtn, pal, isActive = convMode == DesktopConvMode.PRESS, accentBorder = if (convMode == DesktopConvMode.PRESS) pal.metarAmber else null, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(convModeSpeedBtn, pal, isActive = convMode == DesktopConvMode.SPEED, accentBorder = if (convMode == DesktopConvMode.SPEED) pal.accentCyan else null, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(convModeDistBtn, pal, isActive = convMode == DesktopConvMode.DIST, accentBorder = if (convMode == DesktopConvMode.DIST) pal.headwindPositive else null, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(convModeAngleBtn, pal, isActive = convMode == DesktopConvMode.ANGLE, accentBorder = if (convMode == DesktopConvMode.ANGLE) pal.accentCyan else null, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(convModeTempBtn, pal, isActive = convMode == DesktopConvMode.TEMP, accentBorder = if (convMode == DesktopConvMode.TEMP) pal.metarAmber else null, padding = Insets(4, 8, 4, 8))
    convModeCardsLayout.show(convModeCardsPanel, convMode.cardName)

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

    // Speed calculation (kt / m/s / km/h / mph)
    speedUnitKtBtn.text = SpeedCalcUnit.KNOTS.label
    speedUnitMpsBtn.text = SpeedCalcUnit.MPS.localizedLabel(lang)
    speedUnitKphBtn.text = SpeedCalcUnit.KPH.localizedLabel(lang)
    speedUnitMphBtn.text = SpeedCalcUnit.MPH.localizedLabel(lang)
    DesktopThemeHelper.styleButton(speedUnitKtBtn, pal, isActive = convSpeedUnit == SpeedCalcUnit.KNOTS, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(speedUnitMpsBtn, pal, isActive = convSpeedUnit == SpeedCalcUnit.MPS, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(speedUnitKphBtn, pal, isActive = convSpeedUnit == SpeedCalcUnit.KPH, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(speedUnitMphBtn, pal, isActive = convSpeedUnit == SpeedCalcUnit.MPH, padding = Insets(4, 8, 4, 8))
    val tafKt = UnitConverter.extractFirstWindSpeedKt(state.weather.rawTaf)
    speedSyncMetarBtn.text = "METAR ${state.weather.wind.speedKt}kt"
    speedSyncTafBtn.isEnabled = tafKt != null
    speedSyncTafBtn.text = tafKt?.let { "TAF ${kotlin.math.round(it).toInt()}kt" } ?: "TAF --"

    val enteredSpd = speedInputField.text.trim().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 999.0)
    if (enteredSpd == null) {
      speedResKt.text = "kt: --"
      speedResMps.text = "${SpeedCalcUnit.MPS.localizedLabel(lang)}: --"
      speedResKph.text = "${SpeedCalcUnit.KPH.localizedLabel(lang)}: --"
      speedResMph.text = "${SpeedCalcUnit.MPH.localizedLabel(lang)}: --"
    } else {
      val sKt = UnitConverter.convertSpeedAdvanced(enteredSpd, convSpeedUnit, SpeedCalcUnit.KNOTS)
      val sMps = UnitConverter.convertSpeedAdvanced(enteredSpd, convSpeedUnit, SpeedCalcUnit.MPS)
      val sKph = UnitConverter.convertSpeedAdvanced(enteredSpd, convSpeedUnit, SpeedCalcUnit.KPH)
      val sMph = UnitConverter.convertSpeedAdvanced(enteredSpd, convSpeedUnit, SpeedCalcUnit.MPH)
      speedResKt.text = String.format(Locale.US, "%.1f %s", sKt, SpeedCalcUnit.KNOTS.label)
      speedResMps.text = String.format(Locale.US, "%.1f %s", sMps, SpeedCalcUnit.MPS.localizedLabel(lang))
      speedResKph.text = String.format(Locale.US, "%.1f %s", sKph, SpeedCalcUnit.KPH.localizedLabel(lang))
      speedResMph.text = String.format(Locale.US, "%.1f %s", sMph, SpeedCalcUnit.MPH.localizedLabel(lang))
      speedResKt.putClientProperty("preserveForeground", true); speedResKt.foreground = pal.accentCyan
      speedResMps.putClientProperty("preserveForeground", true); speedResMps.foreground = pal.metarAmber
      speedResKph.putClientProperty("preserveForeground", true); speedResKph.foreground = pal.headwindPositive
      speedResMph.putClientProperty("preserveForeground", true); speedResMph.foreground = pal.textPrimary
    }

    // Distance calculation (m / ft / km / NM / SM)
    distUnitMBtn.text = if (lang == AppLanguage.RU) "м" else "m"
    distUnitFtBtn.text = "ft"
    distUnitKmBtn.text = if (lang == AppLanguage.RU) "км" else "km"
    distUnitNmBtn.text = "NM"
    distUnitSmBtn.text = "SM"
    DesktopThemeHelper.styleButton(distUnitMBtn, pal, isActive = convDistUnit == LengthUnit.METERS, padding = Insets(4, 7, 4, 7))
    DesktopThemeHelper.styleButton(distUnitFtBtn, pal, isActive = convDistUnit == LengthUnit.FEET, padding = Insets(4, 7, 4, 7))
    DesktopThemeHelper.styleButton(distUnitKmBtn, pal, isActive = convDistUnit == LengthUnit.KILOMETERS, padding = Insets(4, 7, 4, 7))
    DesktopThemeHelper.styleButton(distUnitNmBtn, pal, isActive = convDistUnit == LengthUnit.NAUTICAL_MILES, padding = Insets(4, 7, 4, 7))
    DesktopThemeHelper.styleButton(distUnitSmBtn, pal, isActive = convDistUnit == LengthUnit.STATUTE_MILES, padding = Insets(4, 7, 4, 7))
    distSyncMorBtn.text = "MOR ${state.weather.visibilityMeters ?: 9999}m"
    distSyncElevBtn.text = "${LocalizationManager.pick(lang, "Прев.", "Elev.", "Beý.")} ${state.station.elevationMeters}m"

    val enteredDist = distInputField.text.trim().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 1_000_000.0)
    if (enteredDist == null) {
      distResM.text = "m: --"; distResFt.text = "ft: --"; distResKm.text = "km: --"; distResNm.text = "NM: --"; distResSm.text = "SM: --"
    } else {
      val dm = UnitConverter.convertLength(enteredDist, convDistUnit, LengthUnit.METERS)
      val dft = UnitConverter.convertLength(enteredDist, convDistUnit, LengthUnit.FEET)
      val dkm = UnitConverter.convertLength(enteredDist, convDistUnit, LengthUnit.KILOMETERS)
      val dnm = UnitConverter.convertLength(enteredDist, convDistUnit, LengthUnit.NAUTICAL_MILES)
      val dsm = UnitConverter.convertLength(enteredDist, convDistUnit, LengthUnit.STATUTE_MILES)
      distResM.text = "${formatCleanDesktopCalc(dm, 1)} ${if (lang == AppLanguage.RU) "м" else "m"}"
      distResFt.text = "${formatCleanDesktopCalc(dft, 1)} ft"
      distResKm.text = "${formatCleanDesktopCalc(dkm, 3)} ${if (lang == AppLanguage.RU) "км" else "km"}"
      distResNm.text = "${formatCleanDesktopCalc(dnm, 3)} NM"
      distResSm.text = "${formatCleanDesktopCalc(dsm, 3)} SM"
      distResM.putClientProperty("preserveForeground", true); distResM.foreground = pal.accentCyan
      distResFt.putClientProperty("preserveForeground", true); distResFt.foreground = pal.metarAmber
      distResKm.putClientProperty("preserveForeground", true); distResKm.foreground = pal.headwindPositive
      distResNm.putClientProperty("preserveForeground", true); distResNm.foreground = pal.textPrimary
      distResSm.putClientProperty("preserveForeground", true); distResSm.foreground = pal.textSecondary
    }

    // Angle calculation (° / rad / ±180°)
    angleUnitDegBtn.text = LocalizationManager.pick(lang, "Град °", "Deg °", "Gradus °")
    angleUnitRadBtn.text = "rad"
    DesktopThemeHelper.styleButton(angleUnitDegBtn, pal, isActive = convAngleUnit == AngleUnit.DEGREES, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(angleUnitRadBtn, pal, isActive = convAngleUnit == AngleUnit.RADIANS, padding = Insets(4, 8, 4, 8))
    angleSyncWindBtn.text = LocalizationManager.pick(lang, "Ветер", "Wind", "Şemal")
    angleSyncRwyBtn.text = "RWY ${state.primaryRunwayCalc.headingDeg}°"

    val enteredAngle = angleInputField.text.trim().replace(',', '.').toDoubleOrNull()
    if (enteredAngle == null) {
      angleResDeg.text = "°: --"; angleResRad.text = "rad: --"; angleResRecip.text = "±180°: --"
    } else {
      val deg = UnitConverter.convertAngle(enteredAngle, convAngleUnit, AngleUnit.DEGREES)
      val rad = UnitConverter.convertAngle(enteredAngle, convAngleUnit, AngleUnit.RADIANS)
      val recip = UnitConverter.reciprocalCourse(deg)
      angleResDeg.text = "${formatCleanDesktopCalc(deg, 1)}°"
      angleResRad.text = "${formatCleanDesktopCalc(rad, 4)} rad"
      angleResRecip.text = "±180°: ${formatCleanDesktopCalc(recip, 0)}°"
      angleResDeg.putClientProperty("preserveForeground", true); angleResDeg.foreground = pal.accentCyan
      angleResRad.putClientProperty("preserveForeground", true); angleResRad.foreground = pal.metarAmber
      angleResRecip.putClientProperty("preserveForeground", true); angleResRecip.foreground = pal.headwindPositive
    }

    // Temperature calculation (°C / °F / K)
    DesktopThemeHelper.styleButton(tempUnitCBtn, pal, isActive = convTempUnit == TemperatureUnit.CELSIUS, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(tempUnitFBtn, pal, isActive = convTempUnit == TemperatureUnit.FAHRENHEIT, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(tempUnitKBtn, pal, isActive = convTempUnit == TemperatureUnit.KELVIN, padding = Insets(4, 8, 4, 8))
    tempSyncTBtn.text = "T ${state.weather.temperatureC?.let { "$it°C" } ?: "--"}"
    tempSyncDpBtn.text = "DP ${state.weather.dewPointC?.let { "$it°C" } ?: "--"}"

    val enteredTemp = tempInputField.text.trim().replace(',', '.').toDoubleOrNull()
    if (enteredTemp == null) {
      tempResC.text = "°C: --"; tempResF.text = "°F: --"; tempResK.text = "K: --"
    } else {
      val c = UnitConverter.convertTemperature(enteredTemp, convTempUnit, TemperatureUnit.CELSIUS)
      val f = UnitConverter.convertTemperature(enteredTemp, convTempUnit, TemperatureUnit.FAHRENHEIT)
      val k = UnitConverter.convertTemperature(enteredTemp, convTempUnit, TemperatureUnit.KELVIN)
      tempResC.text = "${formatCleanDesktopCalc(c, 1)} °C"
      tempResF.text = "${formatCleanDesktopCalc(f, 1)} °F"
      tempResK.text = "${formatCleanDesktopCalc(k, 2)} K"
      tempResC.putClientProperty("preserveForeground", true); tempResC.foreground = pal.accentCyan
      tempResF.putClientProperty("preserveForeground", true); tempResF.foreground = pal.metarAmber
      tempResK.putClientProperty("preserveForeground", true); tempResK.foreground = pal.headwindPositive
    }
  }
}
