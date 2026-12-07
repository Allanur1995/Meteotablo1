package com.example.windows

import com.example.data.AirportCatalog
import com.example.domain.AviationWeatherParser
import com.example.domain.BrakingQuality
import com.example.domain.BrakingSimulationPreset
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RouteVerdict
import com.example.domain.RouteWeatherAnalyzer
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import java.awt.BorderLayout
import java.awt.Color
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import kotlin.math.abs
import kotlin.math.roundToInt

class RouteWeatherDesktopCard(
  private val onFetchRoute: (String, String, String?) -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private var lastStationIcao: String? = null
  private var lastState: DesktopUiState? = null
  private var cruiseKt: Int = 450

  private val titleLabel = JLabel("Маршрутная погода")
  private val subtitleLabel = JLabel("-- → --")
  private val fetchButton = JButton("Запросить")
  private val depField = JTextField("UTAM", 5)
  private val swapButton = JButton("⇄")
  private val destField = JTextField("UTAA", 5)
  private val altField = JTextField("UTAK", 5)
  private val quickPanel = JPanel(WrapFlowLayout(FlowLayout.LEFT, 5, 3))
  private val corridorGraphic = RouteCorridorGraphicPanel()
  private val telemetryLabel = JLabel("-- NM")
  private val subTelemetryLabel = JLabel("ETE --")
  private val verdictBadge = JLabel("GO", SwingConstants.CENTER)
  private val legsGrid = JPanel(GridLayout(1, 3, 6, 4))
  private val advisoryArea = JTextArea().apply {
    isEditable = false
    lineWrap = true
    wrapStyleWord = true
    font = Font("Segoe UI", Font.PLAIN, 11)
    border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
  }

  init {
    titleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    subtitleLabel.font = Font("Consolas", Font.BOLD, 11)
    subtitleLabel.putClientProperty("themeRole", "secondary")
    telemetryLabel.font = Font("Consolas", Font.BOLD, 12)
    subTelemetryLabel.font = Font("Consolas", Font.PLAIN, 11)
    subTelemetryLabel.putClientProperty("themeRole", "secondary")
    verdictBadge.isOpaque = true
    verdictBadge.font = Font("Segoe UI", Font.BOLD, 11)
    listOf(depField, destField, altField).forEach { tf ->
      tf.font = Font("Consolas", Font.BOLD, 13)
      tf.horizontalAlignment = SwingConstants.CENTER
    }
    quickPanel.isOpaque = false
    legsGrid.isOpaque = false

    val headerLeft = JPanel(GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(titleLabel)
      add(subtitleLabel)
    }
    val header = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(headerLeft, BorderLayout.CENTER)
      add(fetchButton, BorderLayout.EAST)
    }

    val inputsRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 2)).apply {
      isOpaque = false
      add(JLabel("DEP:").apply { putClientProperty("themeRole", "secondary") })
      add(depField)
      add(swapButton)
      add(JLabel("DEST:").apply { putClientProperty("themeRole", "secondary") })
      add(destField)
      add(JLabel("ALT:").apply { putClientProperty("themeRole", "secondary") })
      add(altField)
    }

    val telemetryRow = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      val leftTelemetry = JPanel(GridLayout(2, 1, 0, 2)).apply {
        isOpaque = false
        add(telemetryLabel)
        add(subTelemetryLabel)
      }
      add(leftTelemetry, BorderLayout.CENTER)
      add(verdictBadge, BorderLayout.EAST)
    }

    val centerStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(inputsRow)
      add(quickPanel)
      add(corridorGraphic)
      add(telemetryRow)
      add(legsGrid)
    }

    add(header, BorderLayout.NORTH)
    add(centerStack, BorderLayout.CENTER)
    add(advisoryArea, BorderLayout.SOUTH)

    fetchButton.addActionListener {
      val d = depField.text.trim().uppercase(Locale.US).take(4)
      val a = destField.text.trim().uppercase(Locale.US).take(4)
      val al = altField.text.trim().uppercase(Locale.US).take(4).takeIf { it.length == 4 }
      if (d.length == 4 && a.length == 4) {
        onFetchRoute(d, a, al)
      }
    }
    swapButton.addActionListener {
      val tmp = depField.text
      depField.text = destField.text
      destField.text = tmp
      lastState?.let { recalculate(it) }
    }
    val doc = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
      override fun removeUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
      override fun changedUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
    }
    listOf(depField, destField, altField).forEach { it.document.addDocumentListener(doc) }
  }

  fun customPaintedComponents(): Set<java.awt.Component> = setOf(corridorGraphic)

  fun applyState(state: DesktopUiState) {
    lastState = state
    if (lastStationIcao != state.station.icao) {
      lastStationIcao = state.station.icao
      depField.text = state.station.icao
      destField.text = if (state.station.icao == "UTAA") "UTAM" else "UTAA"
      altField.text = if (state.station.icao == "UTAK" || destField.text == "UTAK") "UTAV" else "UTAK"
    }
    recalculate(state)
  }

  private fun recalculate(state: DesktopUiState) {
    val lang = state.appLanguage
    val pal = state.palette
    DesktopThemeHelper.styleCard(this, pal, topAccent = pal.accentCyan, padding = Insets(10, 12, 10, 12))

    titleLabel.text = LocalizationManager.pick(lang, "Маршрутная погода (Коридор)", "Route Weather & Enroute Corridor", "Uçuş ugry boýunça howa")
    fetchButton.text = if (state.isRouteLoading) {
      LocalizationManager.pick(lang, "Загрузка...", "Loading...", "Ýüklenýär...")
    } else {
      LocalizationManager.pick(lang, "Запросить", "Fetch Route", "Ugry al")
    }
    fetchButton.isEnabled = !state.isRouteLoading

    val depCode = depField.text.trim().uppercase(Locale.US).take(4)
    val destCode = destField.text.trim().uppercase(Locale.US).take(4)
    val altCode = altField.text.trim().uppercase(Locale.US).take(4).takeIf { it.length == 4 }

    val depStation = if (depCode.length == 4) AirportCatalog.findOrDefault(depCode) else state.station
    val destStation = if (destCode.length == 4) AirportCatalog.findOrDefault(destCode) else AirportCatalog.findOrDefault("UTAA")
    val altStation = altCode?.let { AirportCatalog.findOrDefault(it) }

    val depWx = if (depStation.icao == state.station.icao) state.weather else state.mapWeatherByIcao[depStation.icao]
    val destWx = if (destStation.icao == state.station.icao) state.weather else state.mapWeatherByIcao[destStation.icao]
    val altWx = altStation?.let { if (it.icao == state.station.icao) state.weather else state.mapWeatherByIcao[it.icao] }

    subtitleLabel.text = "${depStation.icao} → ${destStation.icao}${altStation?.let { " (ALT ${it.icao})" }.orEmpty()}"

    val report = RouteWeatherAnalyzer.analyze(
      depStation = depStation,
      depWeather = depWx,
      destStation = destStation,
      destWeather = destWx,
      altStation = altStation,
      altWeather = altWx,
      cruiseSpeedKt = cruiseKt,
      alertConfig = state.alertConfig,
      language = lang,
    )

    corridorGraphic.updateData(
      dep = report.departure,
      dest = report.destination,
      alt = report.alternate,
      distanceNm = report.distanceNm,
      courseDeg = report.trueCourseDeg,
      eteMinutes = report.estimatedFlightMinutes,
      palette = pal,
    )

    val eteH = report.estimatedFlightMinutes / 60
    val eteM = report.estimatedFlightMinutes % 60
    val eteStr = if (eteH > 0) "${eteH}h ${String.format(Locale.US, "%02d", eteM)}m" else "${eteM}m"
    val windCompDisp = UnitConverter.convertWindFromKnots(abs(report.enrouteWindComponentKt), state.windUnit).roundToInt()
    val sign = if (report.enrouteWindComponentKt >= 0) "+" else "-"
    telemetryLabel.text = "${String.format(Locale.US, "%.0f", report.distanceNm)} NM (${String.format(Locale.US, "%.0f", report.distanceKm)} km) · ${String.format(Locale.US, "%03d°", report.trueCourseDeg)}"
    subTelemetryLabel.text = "ETE $eteStr · GS ${report.groundSpeedKt} kt · ${LocalizationManager.pick(lang, "Ветер", "Wind comp.", "Şemal")} $sign$windCompDisp ${state.windUnit.localizedLabel(lang)}"

    val vCol = when (report.verdict) {
      RouteVerdict.GO -> pal.headwindPositive
      RouteVerdict.CAUTION -> pal.metarAmber
      RouteVerdict.NO_GO -> pal.tailwindNegative
    }
    verdictBadge.text = when (report.verdict) {
      RouteVerdict.GO -> LocalizationManager.pick(lang, "GO · ОТКРЫТ", "GO · CLEAR", "GO · AÇYK")
      RouteVerdict.CAUTION -> LocalizationManager.pick(lang, "CAUTION", "CAUTION", "ÜNS BERIŇ")
      RouteVerdict.NO_GO -> LocalizationManager.pick(lang, "NO-GO", "NO-GO", "ÇÄKLI")
    }
    verdictBadge.background = Color(vCol.red, vCol.green, vCol.blue, 36)
    verdictBadge.putClientProperty("preserveForeground", true)
    verdictBadge.foreground = vCol
    verdictBadge.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(vCol, 1),
      BorderFactory.createEmptyBorder(4, 10, 4, 10),
    )

    quickPanel.removeAll()
    val quickIcaos = (listOf("UTAA", "UTAM", "UTAK", "UTAT", "UTAV", "OMDB", "LTFM") + state.favoriteIcaos)
      .distinct()
      .filter { !it.equals(depStation.icao, ignoreCase = true) }
      .take(6)
    quickIcaos.forEach { code ->
      val sel = destStation.icao.equals(code, ignoreCase = true)
      quickPanel.add(
        JButton(code).apply {
          font = Font("Consolas", Font.BOLD, 11)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) pal.accentCyan else null, padding = Insets(2, 7, 2, 7))
          addActionListener {
            destField.text = code
            lastState?.let { recalculate(it) }
          }
        },
      )
    }
    listOf(140, 250, 450).forEach { tas ->
      val sel = cruiseKt == tas
      quickPanel.add(
        JButton("${tas}kt").apply {
          font = Font("Consolas", Font.BOLD, 11)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) pal.metarAmber else null, padding = Insets(2, 7, 2, 7))
          addActionListener {
            cruiseKt = tas
            lastState?.let { recalculate(it) }
          }
        },
      )
    }

    legsGrid.removeAll()
    listOfNotNull(report.departure, report.destination, report.alternate).forEach { leg ->
      val catCol = when (leg.category) {
        FlightCategory.VFR -> pal.headwindPositive
        FlightCategory.MVFR -> pal.metarAmber
        FlightCategory.IFR -> pal.tailwindNegative
        FlightCategory.UNKNOWN -> pal.textMuted
      }
      val wx = leg.weather
      val windTxt = if (wx == null || wx.observationTimeUtc == "--:--Z") {
        "--"
      } else if (wx.wind.isCalm) {
        LocalizationManager.pick(lang, "Штиль", "Calm", "Asuda")
      } else {
        val dir = wx.wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
        val spd = UnitConverter.formatWindSpeedValue(wx.wind.speedKt, state.windUnit)
        "$dir $spd${state.windUnit.localizedLabel(lang)}"
      }
      val visTxt = when {
        wx == null || wx.observationTimeUtc == "--:--Z" -> LocalizationManager.pick(lang, "Нет METAR", "No METAR", "Ýok")
        wx.isCavok -> "CAVOK"
        wx.visibilityMeters != null -> "${wx.visibilityMeters}m"
        else -> "--"
      }
      val tile = JPanel(GridLayout(4, 1, 2, 2)).apply {
        isOpaque = true
        putClientProperty("surfaceRole", "field")
        putClientProperty("preserveBackground", true)
        background = pal.fieldBackground
        border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(catCol, 1),
          BorderFactory.createEmptyBorder(5, 7, 5, 7),
        )
        add(JLabel("${leg.role} · ${leg.category.code}").apply {
          font = Font("Segoe UI", Font.BOLD, 10)
          putClientProperty("preserveForeground", true)
          foreground = catCol
        })
        add(JLabel("${leg.station.icao} · ${leg.bestRunwayLabel}").apply {
          font = Font("Consolas", Font.BOLD, 12)
          putClientProperty("preserveForeground", true)
          foreground = pal.textPrimary
        })
        add(JLabel("$windTxt · $visTxt").apply {
          font = Font("Consolas", Font.PLAIN, 10)
          putClientProperty("preserveForeground", true)
          foreground = pal.textSecondary
        })
        add(JLabel(wx?.qnhHpa?.let { "QNH $it" } ?: "--").apply {
          font = Font("Consolas", Font.BOLD, 10)
          putClientProperty("preserveForeground", true)
          foreground = pal.metarAmber
        })
      }
      legsGrid.add(tile)
    }

    advisoryArea.text = report.advisoryNotes.joinToString("\n") { "• $it" }
    advisoryArea.background = pal.fieldBackground
    advisoryArea.foreground = pal.textSecondary
    DesktopThemeHelper.styleButton(fetchButton, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(5, 10, 5, 10))
    DesktopThemeHelper.styleButton(swapButton, pal, padding = Insets(4, 8, 4, 8))
    revalidate()
    repaint()
  }
}

class RunwayBrakingDesktopCard(
  private val onPresetChanged: (BrakingSimulationPreset) -> Unit = {},
) : JPanel(BorderLayout(8, 8)) {

  var selectedPreset: BrakingSimulationPreset = BrakingSimulationPreset.LIVE_METAR
    private set
  private var lastState: DesktopUiState? = null

  private val titleLabel = JLabel("Состояние ВПП и сцепление")
  private val subtitleLabel = JLabel("--")
  private val rwyccBadge = JLabel("RWYCC --", SwingConstants.CENTER)
  private val snowtamAlertBanner = JLabel("", SwingConstants.LEFT)
  private val presetsPanel = JPanel(WrapFlowLayout(FlowLayout.LEFT, 5, 3))
  private val frictionTitleLabel = JLabel("μ --")
  private val qualityTitleLabel = JLabel("GOOD", SwingConstants.RIGHT)
  private val frictionGauge = FrictionGaugePanel()
  private val detailsGrid = JPanel(GridLayout(1, 3, 6, 4))
  private val depositValue = JLabel("--")
  private val extentValue = JLabel("--")
  private val stopDistValue = JLabel("1.0x")
  private val advisoryArea = JTextArea().apply {
    isEditable = false
    lineWrap = true
    wrapStyleWord = true
    font = Font("Segoe UI", Font.PLAIN, 11)
    border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
  }

  init {
    titleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    subtitleLabel.font = Font("Consolas", Font.BOLD, 11)
    subtitleLabel.putClientProperty("themeRole", "secondary")
    rwyccBadge.isOpaque = true
    rwyccBadge.font = Font("Consolas", Font.BOLD, 12)
    snowtamAlertBanner.isOpaque = true
    snowtamAlertBanner.font = Font("Segoe UI", Font.BOLD, 11)
    snowtamAlertBanner.isVisible = false
    frictionTitleLabel.font = Font("Consolas", Font.BOLD, 12)
    qualityTitleLabel.font = Font("Segoe UI", Font.BOLD, 12)
    presetsPanel.isOpaque = false
    detailsGrid.isOpaque = false

    val headerLeft = JPanel(GridLayout(2, 1, 0, 1)).apply {
      isOpaque = false
      add(titleLabel)
      add(subtitleLabel)
    }
    val header = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(headerLeft, BorderLayout.CENTER)
      add(rwyccBadge, BorderLayout.EAST)
    }

    val gaugeHeader = JPanel(BorderLayout(6, 0)).apply {
      isOpaque = false
      add(frictionTitleLabel, BorderLayout.WEST)
      add(qualityTitleLabel, BorderLayout.EAST)
    }

    val centerStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(snowtamAlertBanner)
      add(presetsPanel)
      add(gaugeHeader)
      add(frictionGauge)
      add(detailsGrid)
    }

    add(header, BorderLayout.NORTH)
    add(centerStack, BorderLayout.CENTER)
    add(advisoryArea, BorderLayout.SOUTH)
  }

  fun customPaintedComponents(): Set<java.awt.Component> = setOf(frictionGauge)

  fun applyState(state: DesktopUiState) {
    lastState = state
    val lang = state.appLanguage
    val pal = state.palette
    val dispatchAlert = RunwayBrakingAnalyzer.evaluateDispatcherAlert(
      weather = state.weather,
      primaryRunwayDesignator = state.primaryRunwayCalc.designator,
      alertConfig = state.alertConfig,
      language = lang,
      preset = selectedPreset,
    )
    val report = dispatchAlert.brakingReport
    val primary = report.primaryState
    val qCol = when (primary.quality) {
      BrakingQuality.GOOD, BrakingQuality.NOT_REPORTED -> pal.headwindPositive
      BrakingQuality.MEDIUM_TO_GOOD -> Color(0x02, 0x84, 0xC7)
      BrakingQuality.MEDIUM -> pal.metarAmber
      BrakingQuality.MEDIUM_TO_POOR, BrakingQuality.POOR, BrakingQuality.UNRELIABLE -> pal.tailwindNegative
    }

    DesktopThemeHelper.styleCard(this, pal, topAccent = qCol, padding = Insets(10, 12, 10, 12))
    titleLabel.text = LocalizationManager.pick(lang, "Состояние ВПП и сцепление", "Runway Surface & Braking Action", "UGZ örtügi we tormozlanma")
    subtitleLabel.text = "${state.station.icao} · ${primary.rawToken}"

    rwyccBadge.text = "RWYCC ${primary.rwycc ?: "--"}"
    rwyccBadge.background = Color(qCol.red, qCol.green, qCol.blue, 36)
    rwyccBadge.putClientProperty("preserveForeground", true)
    rwyccBadge.foreground = qCol
    rwyccBadge.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(qCol, 1),
      BorderFactory.createEmptyBorder(4, 10, 4, 10),
    )

    snowtamAlertBanner.isVisible = dispatchAlert.isAlert
    if (dispatchAlert.isAlert) {
      val aCol = if (dispatchAlert.isCritical) pal.tailwindNegative else pal.metarAmber
      val details = dispatchAlert.reasons.joinToString(" · ")
      snowtamAlertBanner.text = "⚠ ${dispatchAlert.severityLabel}${if (details.isNotBlank()) " — $details" else ""}"
      snowtamAlertBanner.putClientProperty("preserveForeground", true)
      snowtamAlertBanner.putClientProperty("preserveBackground", true)
      snowtamAlertBanner.foreground = aCol
      snowtamAlertBanner.background = Color(aCol.red, aCol.green, aCol.blue, 36)
      snowtamAlertBanner.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(aCol, 1),
        BorderFactory.createEmptyBorder(4, 8, 4, 8),
      )
    }

    presetsPanel.removeAll()
    BrakingSimulationPreset.entries.forEach { preset ->
      val sel = preset == selectedPreset
      presetsPanel.add(
        JButton(preset.localizedLabel(lang)).apply {
          font = Font("Segoe UI", Font.BOLD, 10)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) qCol else null, padding = Insets(2, 7, 2, 7))
          addActionListener {
            selectedPreset = preset
            onPresetChanged(preset)
            lastState?.let { applyState(it) }
          }
        },
      )
    }

    frictionTitleLabel.text = "${LocalizationManager.pick(lang, "Коэфф. (μ)", "Friction (μ)", "Sürtülme (μ)")}: ${primary.frictionCoeff?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}"
    qualityTitleLabel.text = primary.quality.localizedLabel(lang).uppercase(Locale.US)
    qualityTitleLabel.putClientProperty("preserveForeground", true)
    qualityTitleLabel.foreground = qCol
    frictionGauge.updateData(primary.frictionCoeff, primary.quality, pal)

    detailsGrid.removeAll()
    val tiles = listOf(
      Triple(LocalizationManager.pick(lang, "Покрытие", "Deposit", "Örtük"), primary.localizedDeposit(lang), pal.textPrimary),
      Triple(LocalizationManager.pick(lang, "Охват / Слой", "Extent / Depth", "Meýdan / Galyň."), "${primary.extentLabel} · ${primary.depthLabel}", pal.textPrimary),
      Triple(LocalizationManager.pick(lang, "Дист. торм.", "Stop Dist.", "Durma aralygy"), primary.quality.stoppingFactor, qCol),
    )
    tiles.forEach { (lbl, value, valCol) ->
      detailsGrid.add(
        JPanel(GridLayout(2, 1, 2, 2)).apply {
          isOpaque = true
          putClientProperty("preserveBackground", true)
          background = pal.fieldBackground
          border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(pal.border, 1),
            BorderFactory.createEmptyBorder(5, 7, 5, 7),
          )
          add(JLabel(lbl).apply {
            font = Font("Segoe UI", Font.PLAIN, 10)
            putClientProperty("preserveForeground", true)
            foreground = pal.textMuted
          })
          add(JLabel("<html>$value</html>").apply {
            font = Font("Segoe UI", Font.BOLD, 11)
            putClientProperty("preserveForeground", true)
            foreground = valCol
          })
        },
      )
    }

    advisoryArea.text = report.advisoryNote
    advisoryArea.putClientProperty("preserveBackground", true)
    advisoryArea.background = Color(
      ((pal.fieldBackground.red * 4 + qCol.red) / 5).coerceIn(0, 255),
      ((pal.fieldBackground.green * 4 + qCol.green) / 5).coerceIn(0, 255),
      ((pal.fieldBackground.blue * 4 + qCol.blue) / 5).coerceIn(0, 255),
    )
    advisoryArea.foreground = pal.textPrimary
    revalidate()
    repaint()
  }
}

class InteractiveCrosswindDesktopCard(
  private val onToggleWindUnit: () -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private var lastState: DesktopUiState? = null
  private var lastSyncedStationKey: String? = null
  private var crosswindLimitKt: Int = 20

  private val titleLabel = JLabel("Калькулятор бокового/встречного ветра")
  private val unitBtn = JButton("kt")
  private val syncBtn = JButton("METAR")
  private val rwyHeadingField = JTextField("354", 5)
  private val windDirField = JTextField("300", 5)
  private val speedField = JTextField("10", 5)
  private val gustField = JTextField("", 5)
  private val headReadout = JLabel("--")
  private val crossReadout = JLabel("--")
  private val statusBadge = JLabel("OK")
  private val limitButtonsPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0))
  private val compassPanel = WindVectorCompassPanel { onToggleWindUnit() }

  init {
    titleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    headReadout.font = Font("Consolas", Font.BOLD, 15)
    crossReadout.font = Font("Consolas", Font.BOLD, 15)
    statusBadge.font = Font("Segoe UI", Font.BOLD, 11)
    listOf(rwyHeadingField, windDirField, speedField, gustField).forEach {
      it.font = Font("Consolas", Font.BOLD, 13)
      it.horizontalAlignment = SwingConstants.CENTER
    }
    limitButtonsPanel.isOpaque = false

    val headerBtns = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
      isOpaque = false
      add(syncBtn)
      add(unitBtn)
    }
    val header = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(titleLabel, BorderLayout.CENTER)
      add(headerBtns, BorderLayout.EAST)
    }

    val inputsGrid = JPanel(GridLayout(2, 4, 6, 4)).apply {
      isOpaque = false
      add(JLabel("ВПП (°):").apply { putClientProperty("themeRole", "secondary") })
      add(rwyHeadingField)
      add(JLabel("Ветер (°):").apply { putClientProperty("themeRole", "secondary") })
      add(windDirField)
      add(JLabel("Скор.:").apply { putClientProperty("themeRole", "secondary") })
      add(speedField)
      add(JLabel("Порыв:").apply { putClientProperty("themeRole", "secondary") })
      add(gustField)
    }

    val readoutsGrid = JPanel(GridLayout(1, 2, 8, 4)).apply {
      isOpaque = false
      add(headReadout)
      add(crossReadout)
    }

    val limitRow = JPanel(BorderLayout(6, 2)).apply {
      isOpaque = false
      add(statusBadge, BorderLayout.CENTER)
      add(limitButtonsPanel, BorderLayout.EAST)
    }

    val topBlock = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(inputsGrid)
      add(readoutsGrid)
      add(limitRow)
    }

    val body = JPanel(GridBagLayout()).apply {
      isOpaque = false
      val gbc = GridBagConstraints().apply {
        fill = GridBagConstraints.BOTH
        weightx = 1.0
        gridx = 0
      }
      gbc.gridy = 0; gbc.weighty = 0.0
      add(topBlock, gbc)
      gbc.gridy = 1; gbc.weighty = 1.0; gbc.insets = Insets(6, 0, 0, 0)
      add(compassPanel, gbc)
    }

    add(header, BorderLayout.NORTH)
    add(body, BorderLayout.CENTER)

    unitBtn.addActionListener { onToggleWindUnit() }
    syncBtn.addActionListener {
      lastSyncedStationKey = null
      lastState?.let { applyState(it) }
    }
    val doc = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
      override fun removeUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
      override fun changedUpdate(e: DocumentEvent?) { lastState?.let { recalculate(it) } }
    }
    listOf(rwyHeadingField, windDirField, speedField, gustField).forEach { it.document.addDocumentListener(doc) }
  }

  fun customPaintedComponents(): Set<java.awt.Component> = setOf(compassPanel)

  fun applyState(state: DesktopUiState) {
    lastState = state
    val key = "${state.station.icao}_${state.primaryRunwayCalc.headingDeg}_${state.metarFetchSeq}"
    if (lastSyncedStationKey != key) {
      lastSyncedStationKey = key
      rwyHeadingField.text = String.format(Locale.US, "%03d", state.primaryRunwayCalc.headingDeg)
      windDirField.text = state.weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: ""
      speedField.text = UnitConverter.formatWindSpeedValue(state.weather.wind.speedKt, state.windUnit).toString()
      gustField.text = state.weather.wind.gustKt?.let { UnitConverter.formatWindSpeedValue(it, state.windUnit).toString() } ?: ""
    }
    recalculate(state)
  }

  private fun recalculate(state: DesktopUiState) {
    val pal = state.palette
    val lang = state.appLanguage
    DesktopThemeHelper.styleCard(this, pal, topAccent = pal.accentCyan, padding = Insets(10, 12, 10, 12))
    titleLabel.text = LocalizationManager.pick(
      lang,
      "Калькулятор ветра · ВПП ${state.primaryRunwayCalc.designator}",
      "Crosswind / Headwind · RWY ${state.primaryRunwayCalc.designator}",
      "Şemal kalkulýatory · ZPG ${state.primaryRunwayCalc.designator}",
    )
    unitBtn.text = state.windUnit.localizedLabel(lang)
    syncBtn.text = "METAR"

    val rwyHdg = rwyHeadingField.text.trim().toIntOrNull()?.coerceIn(0, 360) ?: state.primaryRunwayCalc.headingDeg
    val wDir = windDirField.text.trim().toIntOrNull()?.coerceIn(0, 360)
    val spdDisplay = speedField.text.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
    val gustDisplay = gustField.text.trim().replace(',', '.').toDoubleOrNull()
    val spdKt = toKnots(spdDisplay, state.windUnit).roundToInt().coerceAtLeast(0)
    val gustKt = gustDisplay?.let { toKnots(it, state.windUnit).roundToInt().coerceAtLeast(spdKt) }

    val customWind = WindData(
      directionDeg = wDir,
      isVariable = wDir == null && spdKt > 0,
      isCalm = spdKt == 0,
      speedKt = spdKt,
      speedMps = UnitConverter.convertWindFromKnots(spdKt.toDouble(), WindSpeedUnit.MPS),
      gustKt = gustKt,
    )
    val calc = AviationWeatherParser.calculateRunwayComponents(
      designator = String.format(Locale.US, "%02d", ((rwyHdg + 5) / 10).let { if (it == 0) 36 else it }),
      runwayHeadingDeg = rwyHdg,
      wind = customWind,
      frictionCoeff = state.weather.frictionCoeff,
      rvrMeters = state.weather.rvrPrimaryMeters,
    )

    val unitLbl = state.windUnit.localizedLabel(lang)
    val hwAbs = UnitConverter.convertWindFromKnots(abs(calc.headwindKt), state.windUnit)
    val xwAbs = UnitConverter.convertWindFromKnots(abs(calc.crosswindKt), state.windUnit)
    val isHead = calc.headwindKt >= 0.0
    headReadout.text = "${if (isHead) LocalizationManager.pick(lang, "Встречн.", "Headwind", "Garşy") else LocalizationManager.pick(lang, "Попутн.", "Tailwind", "Arka")}: ${String.format(Locale.US, "%.1f", hwAbs)} $unitLbl"
    headReadout.putClientProperty("preserveForeground", true)
    headReadout.foreground = if (isHead) pal.headwindPositive else pal.tailwindNegative

    val exceeded = abs(calc.crosswindKt) > crosswindLimitKt.toDouble()
    val angleSin = if (wDir != null) kotlin.math.sin(Math.toRadians((wDir - rwyHdg).toDouble())) else 0.0
    val sideTxt = when {
      abs(calc.crosswindKt) < 0.2 || wDir == null -> ""
      angleSin < 0 -> LocalizationManager.pick(lang, "СЛЕВА", "LEFT", "ÇEPDEN")
      else -> LocalizationManager.pick(lang, "СПРАВА", "RIGHT", "SAGDAN")
    }
    crossReadout.text = "${LocalizationManager.pick(lang, "Боковой", "Crosswind", "Gapdal")} $sideTxt: ${String.format(Locale.US, "%.1f", xwAbs)} $unitLbl"
    crossReadout.putClientProperty("preserveForeground", true)
    crossReadout.foreground = if (exceeded) pal.tailwindNegative else pal.metarAmber

    val limStr = "${UnitConverter.formatWindSpeedValue(crosswindLimitKt, state.windUnit)} $unitLbl"
    statusBadge.text = if (exceeded) {
      LocalizationManager.pick(lang, "⚠ ПРЕВЫШЕН ($limStr)", "⚠ EXCEEDED ($limStr)", "⚠ ÇÄK GEÇILDI ($limStr)")
    } else {
      LocalizationManager.pick(lang, "✓ В норме (лимит $limStr)", "✓ Within limits ($limStr)", "✓ Kadaly ($limStr)")
    }
    statusBadge.putClientProperty("preserveForeground", true)
    statusBadge.foreground = if (exceeded) pal.tailwindNegative else pal.headwindPositive

    limitButtonsPanel.removeAll()
    listOf(15, 20, 25, 30).forEach { lim ->
      val sel = crosswindLimitKt == lim
      limitButtonsPanel.add(
        JButton("${lim}kt").apply {
          font = Font("Consolas", Font.BOLD, 10)
          DesktopThemeHelper.styleButton(this, pal, isActive = sel, accentBorder = if (sel) pal.accentCyan else null, padding = Insets(2, 6, 2, 6))
          addActionListener {
            crosswindLimitKt = lim
            lastState?.let { recalculate(it) }
          }
        },
      )
    }

    compassPanel.updateData(
      calculation = calc,
      wind = customWind,
      windUnit = state.windUnit,
      palette = pal,
      maxCrosswindKt = crosswindLimitKt,
      language = lang,
    )
    DesktopThemeHelper.styleButton(unitBtn, pal, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(syncBtn, pal, padding = Insets(4, 8, 4, 8))
    revalidate()
    repaint()
  }

  private fun toKnots(v: Double, unit: WindSpeedUnit): Double = when (unit) {
    WindSpeedUnit.KT -> v
    WindSpeedUnit.MPS -> v * 1.943844
    WindSpeedUnit.KPH -> v * 0.539957
  }
}
