package com.example.windows

import com.example.data.AirportCatalog
import com.example.data.AutoRefreshInterval
import com.example.data.DataSourceMode
import com.example.domain.AirportMapProjection
import com.example.domain.DispatcherBriefingHelper
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.VoiceAerodromeAction
import com.example.domain.VoiceAerodromeCommandResult
import com.example.domain.WeatherExportPayload
import com.example.domain.WeatherReportFormatter
import com.example.domain.WindTrendAnalyzer
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.AuthorBrand
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.PressureUnit
import com.example.model.RunwayCalculation
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendDirection
import com.example.model.WindTrendSummary
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.geom.Path2D
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlin.math.abs
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBoxMenuItem
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JSeparator
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

enum class DesktopCenterView {
  BOARD,
  MAP,
  RADAR,
  TRENDS,
  MY_AIRPORTS,
  FLIGHT_OPS,
  COMPARE,
}

class MeteoDesktopFrame(
  private val controller: DesktopController,
) : JFrame("${AuthorBrand.APP_TITLE} — Авиационная метеостанция") {

  private var suppressingEvents = false
  private var currentCenterView = DesktopCenterView.BOARD
  private var lastSourceComboLang: AppLanguage? = null
  private var lastStationItemsKey: String? = null
  private var lastSelectedStationIcao: String? = null
  private var lastRunwayItemsKey: String? = null
  private var lastSelectedRunwayIdx: Int = -1
  private var lastRecentKey: String? = null
  private var lastMyAirportsKey: String? = null
  private var lastAppliedPaletteMode: CockpitThemeMode? = null
  private var lastAppliedLang: AppLanguage? = null
  private var lastTreeCenterView: DesktopCenterView? = null
  private var lastTreeHasStatusBanner: Boolean? = null
  private var lastTreeHasAlertBanner: Boolean? = null
  private var lastTreeHasCrosswindBanner: Boolean? = null
  private var lastTreeHasSnowtamBanner: Boolean? = null
  private var lastTreeCoordVisible: Boolean? = null

  // Toolbar controls
  private val rootPanel = JPanel(BorderLayout(8, 8))
  private val toolbarPanel = JPanel(BorderLayout(8, 6))
  private val toolsStripPanel = JPanel(WrapFlowLayout(FlowLayout.LEFT, 5, 2))
  private val titleButton = JButton(AuthorBrand.APP_TITLE)
  private val stationCombo = JComboBox<String>()
  private val favoriteButton = JButton("☆")
  private val metarUtcLabel = JLabel("METAR --:--Z")
  private val sourceModeCombo = JComboBox(DataSourceMode.entries.map { it.shortLabel }.toTypedArray())
  private val autoRefreshBadgeButton = JButton("АВТО 60с")
  private val refreshButton = JButton("Обновить")
  private val nightButton = JButton("Тема: День")
  private val langButton = JButton("RU")

  // Secondary Aviation Tools Strip
  private val unitSystemButton = JButton("Imperial")
  private val windUnitButton = JButton("kt")
  private val pressureUnitButton = JButton("гПа")
  private val cloudUnitButton = JButton("Обл: м")
  private val visUnitButton = JButton("Вид: м")
  private val myAirportsButton = JButton("Мои")
  private val mapButton = JButton("Карта")
  private val radarButton = JButton("Радар")
  private val trendsButton = JButton("Графики 24ч")
  private val flightOpsButton = JButton("Инструменты и AI")
  private val runwaysButton = JButton("ВПП")
  private val compareButton = JButton("Сравнение")
  private val dualRoseButton = JButton("ВПП Роза")
  private val crosswindButton = JButton("Бок. ветер")
  private val sigmetButton = JButton("SIGMET")
  private val decoderButton = JButton("Декодер")
  private val abbreviationsButton = JButton("Сокр. METAR")
  private val pressureConvButton = JButton("QNH/QFE")
  private val tableButton = JButton("Таблица")
  private val shareButton = JButton("Поделиться")
  private val exportButton = JButton("Экспорт")
  private val alertsButton = JButton("Оповещ.")
  private val logButton = JButton("Лог")
  private val presetsButton = JButton("Профили")
  private val serverButton = JButton("Сервер")

  // Top ICAO Search Bar + Manual Coordinates Entry
  private val searchBarPanel = JPanel(BorderLayout(8, 4))
  private val searchPromptLabel = JLabel("ICAO / Поиск:")
  private val searchField = JTextField()
  private val searchClearBtn = JButton("×")
  private val searchSubmitBtn = JButton("Найти METAR")
  private val voiceHelper = WindowsVoiceSearchHelper()
  private val voiceSearchBtn = JButton("🎙 Голос")
  private val voiceStatusLabel = JLabel("")
  private val coordToggleBtn = JButton("Lat / Lon")
  private val notamDesktopSection = NotamDesktopSection(
    onRefresh = { controller.refreshNotams(force = true) },
    onApplyRawFeed = { raw -> controller.applyCustomNotamFeed(raw) },
  )
  private val coordEntryPanel = JPanel(FlowLayout(FlowLayout.LEFT, 6, 2))
  private val coordLatLabel = JLabel("Широта (Lat):")
  private val coordLonLabel = JLabel("Долгота (Lon):")
  private val latField = JTextField(8)
  private val lonField = JTextField(8)
  private val coordFetchBtn = JButton("Загрузить по коорд.")
  private val detectedLocationLabel = JLabel("")
  private val recentSearchesPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 2))
  private val recentLabel = JLabel("🕒 Недавние:")
  private val recentSearchesChipsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0))
  private val recentSearchesClearBtn = JButton("×")
  private val searchSuggestionsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 6, 2))

  // Dedicated My Airports panel (moved off the main board)
  private val myAirportsViewPanel = JPanel(BorderLayout(8, 8))
  private val myAirportsBackBtn = JButton("← На табло")
  private val myAirportsTitleLabel = JLabel("★ Мои аэропорты")
  private val myAirportsOpenMapBtn = JButton("Карта")
  private val myAirportsToggleCurrentBtn = JButton("★ В мои")
  private val myAirportsAddIcaoField = JTextField(6)
  private val myAirportsAddFavBtn = JButton("+ ICAO")
  private val myAirportsChipsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 8, 8))
  private var myAirportsChipsScroll: JScrollPane? = null

  // Crosswind Exceedance Banner
  private val crosswindBannerPanel = JPanel(BorderLayout(8, 4))
  private val crosswindBannerLabel = JLabel()
  private val crosswindBannerCalcBtn = JButton("Калькулятор")

  // SNOWTAM / Braking Action & RVR Dispatcher Alert Banner
  private val snowtamBannerPanel = JPanel(BorderLayout(8, 4))
  private val snowtamBannerLabel = JLabel()
  private val snowtamBannerBtn = JButton("Пороги / ВПП")

  // Weather Alert Banner
  private val alertBannerPanel = JPanel(BorderLayout(8, 4))
  private val alertBannerLabel = JLabel()
  private val alertBannerOpenBtn = JButton("Открыть")
  private val alertBannerOkBtn = JButton("OK")

  // Status Banner
  private val bannerPanel = JPanel(BorderLayout(8, 4))
  private val bannerLabel = JLabel()
  private val bannerOkBtn = JButton("OK")

  // Center Deck: Board vs Airport Map View vs 24h Wind & Pressure Trends
  private val centerCardLayout = CardLayout()
  private val centerDeckPanel = JPanel(centerCardLayout)
  private val boardRootContainer = JPanel(BorderLayout(6, 6))
  private val dispatcherBriefingPanel = JPanel(BorderLayout(8, 4))
  private val briefingCatBadge = JLabel("VFR", SwingConstants.CENTER)
  private val briefingTextLabel = JLabel("--")
  private val briefingRunwaysBtn = JButton("ВПП")
  private val briefingSigmetBtn = JButton("SIGMET")
  private val briefingOpsBtn = JButton("AI / Маршрут / АТИС →")
  private val boardPanel = JPanel(GridBagLayout())
  private val flightOpsGatewayCard = JPanel(BorderLayout(10, 4))
  private val flightOpsGatewayTitle = JLabel("Авиационные инструменты, Маршрут, АТИС и AI")
  private val flightOpsGatewaySub = JLabel("AI-сводка · Голосовой АТИС · Коридор маршрута · Сцепление ВПП · Боковой ветер · QNH↔QFE")
  private val flightOpsGatewayBtn = JButton("Открыть раздел →")
  private var boardScrollPane: JScrollPane? = null
  private val mapPanel = AirportMapDesktopPanel(
    onBackToBoard = { setCenterView(DesktopCenterView.BOARD) },
    onOpenStationOnBoard = { icao ->
      controller.selectStation(icao)
      setCenterView(DesktopCenterView.BOARD)
    },
    onRefreshAllStations = { controller.refreshMapWeather() },
    onRefreshSingleStation = { icao -> controller.fetchStationWeatherForMap(icao) },
    onToggleFavorite = { icao -> controller.toggleFavorite(icao) },
  )
  private val radarPanel = WeatherRadarDesktopPanel(
    onBackToBoard = { setCenterView(DesktopCenterView.BOARD) },
    onSelectStationOnBoard = { icao ->
      controller.selectStation(icao)
      setCenterView(DesktopCenterView.BOARD)
    },
  )
  private val trendsPanel = WindPressure24hChartPanel(
    onBackToBoard = { setCenterView(DesktopCenterView.BOARD) },
    onSelectAirport = { icao -> controller.selectD3TrendAirport(icao) },
    onRefreshHistory = { icao -> controller.load24hHistoryForIcao(icao, force = true) },
    onSelectUnitSystem = { sys -> controller.applyUnitSystem(sys) },
    onOpenExport = { DesktopDialogs.showExportDialog(this, controller) },
  )
  private val flightOpsPanel = FlightOpsDesktopPanel(
    onBackToBoard = { setCenterView(DesktopCenterView.BOARD) },
    onOpenRunways = { DesktopDialogs.showRunwaysDialog(this, controller) },
    onOpenSigmets = {
      controller.refreshSigmets(targetStation = controller.state.station, force = true)
      DesktopDialogs.showSigmetsAndBriefingDialog(this, controller)
    },
    onOpenFullPressure = { DesktopDialogs.showPressureConverterDialog(this, controller) },
    onGenerateAiBriefing = { controller.generateAiBriefing() },
    onFetchRouteWeather = { dep, dest, alt -> controller.fetchRouteWeather(dep, dest, alt) },
    onToggleWindUnit = { controller.toggleWindUnit() },
  )
  private val comparisonPanel = MultiAirportComparisonPanel(
    onBackToBoard = { setCenterView(DesktopCenterView.BOARD) },
    onOpenStationOnBoard = { icao ->
      controller.selectStation(icao)
      setCenterView(DesktopCenterView.BOARD)
    },
    onRefreshAirports = { icaos -> controller.refreshComparisonAirports(icaos) },
    onFetchSingleAirport = { icao -> controller.fetchStationWeatherForMap(icao) },
  )
  private val leftRunwayHeader = JLabel("", SwingConstants.CENTER)
  private val leftRunwayCombo = JComboBox<String>()
  private val leftWindRose = RunwayWindRosePanel { controller.toggleWindUnit() }
  private val leftRvrValue = JLabel("--", SwingConstants.CENTER)
  private val leftStatsPanel = JPanel(GridLayout(2, 2, 6, 4))
  private val leftHeadwindField = JTextField("--")
  private val leftCrosswindField = JTextField("--")

  private val rightRunwayHeader = JLabel("", SwingConstants.CENTER)
  private val rightRunwaySpacer = JLabel("", SwingConstants.CENTER)
  private val rightWindRose = RunwayWindRosePanel { controller.toggleWindUnit() }
  private val rightRvrValue = JLabel("--", SwingConstants.CENTER)
  private val rightStatsPanel = JPanel(GridLayout(2, 2, 6, 4))
  private val rightHeadwindField = JTextField("--")
  private val rightCrosswindField = JTextField("--")

  // Top Slim Station/METAR Strip + Compact Center UTC Clock between Runway Circles
  private val topClockBannerPanel = JPanel(BorderLayout(10, 2))
  private val utcClockPanel = JPanel(BorderLayout(2, 1))
  private val utcClockTitleLabel = JLabel("ВРЕМЯ UTC", SwingConstants.CENTER)
  private val centerPanel = JPanel(BorderLayout(6, 4))
  private val localClockLabel = JLabel("--:--Z", SwingConstants.CENTER)
  private val flightCatBadge = JLabel("Н/Д", SwingConstants.CENTER)
  private val stationSubtitleLabel = JLabel("", SwingConstants.LEFT)
  private val metarObsBannerLabel = JLabel("METAR --:--Z", SwingConstants.RIGHT)
  private val qnhLabelTitle = JLabel("QNH:")
  private val qfeLabelTitle = JLabel("QFE:")
  private val visLabelTitle = JLabel("Видимость:")
  private val cloudsLabelTitle = JLabel("Облачность:")
  private val ceilingLabelTitle = JLabel("ВНГО:")
  private val weatherLabelTitle = JLabel("Явления:")
  private val tempLabelTitle = JLabel("Температура:")
  private val dewLabelTitle = JLabel("Точка росы:")
  private val sunLabelTitle = JLabel("Восх. / Зак. (UTC):")
  private val sourceLabelTitle = JLabel("Источник:")
  private val leftHwLabel = JLabel("Встр./Попут.:")
  private val leftXwLabel = JLabel("Боковой:")
  private val rightHwLabel = JLabel("Встр./Попут.:")
  private val rightXwLabel = JLabel("Боковой:")

  private val visField = createReadonlyField()
  private val cloudsField = createReadonlyField()
  private val ceilingField = createReadonlyField()
  private val weatherField = createReadonlyField()
  private val tempField = createReadonlyField()
  private val dewField = createReadonlyField()
  private val qnhField = createReadonlyField()
  private val qfeField = createReadonlyField()
  private val sunField = createReadonlyField()
  private val sourceField = createReadonlyField()
  private val windTrendPanel = WindTrendSparklinePanel()

  // Bottom METAR/TAF footer (full one-screen wrapped TAF & METAR without "..." truncation)
  private val footerPanel = JPanel()
  private val tafBadgeLabel = JLabel("TAF", SwingConstants.CENTER)
  private val metarBadgeLabel = JLabel("METAR", SwingConstants.CENTER)
  private val tafArea = JTextArea("TAF: --")
  private val metarArea = JTextArea("METAR: --")
  private val ownerFooterPanel = JPanel(BorderLayout())
  private val ownerLeftLabel = JLabel("${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} · ${AuthorBrand.SUBTITLE}")
  private val ownerRightLabel = JLabel("QNH / QFE · METAR / TAF · О программе")

  init {
    defaultCloseOperation = EXIT_ON_CLOSE
    minimumSize = Dimension(980, 680)
    setSize(1280, 800)
    setLocationRelativeTo(null)

    buildUi()
    wireActions()

    controller.addListener { state ->
      applyState(state)
    }

    addWindowListener(object : WindowAdapter() {
      override fun windowClosing(e: WindowEvent?) {
        voiceHelper.cancel()
        flightOpsPanel.dispose()
        controller.shutdown()
      }
    })
  }

  private fun buildUi() {
    rootPanel.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    contentPane = rootPanel

    // Toolbar Top Row: Brand/Station left, Sync/Theme right
    val leftTool = JPanel(FlowLayout(FlowLayout.LEFT, 6, 2)).apply {
      isOpaque = false
      titleButton.font = Font("Segoe UI", Font.BOLD, 14)
      titleButton.toolTipText = "Выбор аэропорта и ввод METAR"
      stationCombo.font = Font("Segoe UI", Font.BOLD, 12)
      favoriteButton.font = Font("Segoe UI", Font.BOLD, 14)
      favoriteButton.toolTipText = "Добавить/удалить из избранного"
      add(titleButton)
      add(stationCombo)
      add(favoriteButton)
    }

    val rightTool = JPanel(FlowLayout(FlowLayout.RIGHT, 5, 2)).apply {
      isOpaque = false
      metarUtcLabel.font = Font("Consolas", Font.BOLD, 13)
      metarUtcLabel.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
      sourceModeCombo.font = Font("Segoe UI", Font.BOLD, 11)
      sourceModeCombo.toolTipText = "Источник данных: ведомственный метеосервер и/или Интернет-сайты"
      autoRefreshBadgeButton.font = Font("Consolas", Font.BOLD, 11)
      autoRefreshBadgeButton.toolTipText = "Автообновление 60с / 5 / 15 / 30 мин (нажмите для настройки)"
      add(metarUtcLabel)
      add(sourceModeCombo)
      add(autoRefreshBadgeButton)
      add(refreshButton)
      add(nightButton)
      add(langButton)
    }

    val topToolbarRow = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      add(leftTool, BorderLayout.WEST)
      add(rightTool, BorderLayout.EAST)
    }

    toolsStripPanel.isOpaque = false
    toolsStripPanel.add(unitSystemButton)
    toolsStripPanel.add(windUnitButton)
    toolsStripPanel.add(pressureUnitButton)
    toolsStripPanel.add(cloudUnitButton)
    toolsStripPanel.add(visUnitButton)
    toolsStripPanel.add(myAirportsButton)
    toolsStripPanel.add(compareButton)
    toolsStripPanel.add(trendsButton)
    toolsStripPanel.add(flightOpsButton)
    toolsStripPanel.add(runwaysButton)
    toolsStripPanel.add(dualRoseButton)
    toolsStripPanel.add(crosswindButton)
    toolsStripPanel.add(sigmetButton)
    toolsStripPanel.add(decoderButton)
    toolsStripPanel.add(abbreviationsButton)
    toolsStripPanel.add(pressureConvButton)
    toolsStripPanel.add(tableButton)
    toolsStripPanel.add(shareButton)
    toolsStripPanel.add(exportButton)
    toolsStripPanel.add(alertsButton)
    toolsStripPanel.add(logButton)
    toolsStripPanel.add(presetsButton)
    toolsStripPanel.add(serverButton)

    toolbarPanel.border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    toolbarPanel.add(topToolbarRow, BorderLayout.NORTH)
    toolbarPanel.add(toolsStripPanel, BorderLayout.SOUTH)

    // Top ICAO Search Bar + Manual Coordinates Entry
    searchPromptLabel.font = Font("Segoe UI", Font.BOLD, 12)
    searchField.font = Font("Segoe UI", Font.BOLD, 13)
    searchField.toolTipText = "Введите 4-буквенный код ICAO (напр. UTAA, OMDB, KJFK) или название города"
    searchClearBtn.font = Font("Segoe UI", Font.BOLD, 13)
    searchClearBtn.isVisible = false
    searchSubmitBtn.font = Font("Segoe UI", Font.BOLD, 12)
    voiceSearchBtn.font = Font("Segoe UI", Font.BOLD, 12)
    voiceSearchBtn.toolTipText = "Голосовой ввод ICAO, города или команды (напр. «Мары», «Uniform Tango Alpha Mike», «NOTAM»)"
    voiceStatusLabel.font = Font("Segoe UI", Font.BOLD, 11)
    voiceStatusLabel.isVisible = false
    coordToggleBtn.font = Font("Segoe UI", Font.BOLD, 11)
    coordToggleBtn.toolTipText = "Ввести широту и долготу вручную для удалённых аэродромов"

    val searchInputWrap = JPanel(BorderLayout(6, 0)).apply {
      isOpaque = false
      add(searchPromptLabel, BorderLayout.WEST)
      add(searchField, BorderLayout.CENTER)
      add(
        JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
          isOpaque = false
          add(searchClearBtn)
          add(voiceSearchBtn)
          add(searchSubmitBtn)
          add(coordToggleBtn)
        },
        BorderLayout.EAST,
      )
    }

    latField.font = Font("Consolas", Font.BOLD, 12)
    lonField.font = Font("Consolas", Font.BOLD, 12)
    latField.text = String.format(Locale.US, "%.4f", controller.state.station.latitude)
    lonField.text = String.format(Locale.US, "%.4f", controller.state.station.longitude)
    detectedLocationLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    coordEntryPanel.isOpaque = false
    coordEntryPanel.isVisible = false
    coordEntryPanel.add(coordLatLabel)
    coordEntryPanel.add(latField)
    coordEntryPanel.add(coordLonLabel)
    coordEntryPanel.add(lonField)
    coordEntryPanel.add(coordFetchBtn)
    coordEntryPanel.add(detectedLocationLabel)

    recentSearchesPanel.isOpaque = false
    recentSearchesPanel.isVisible = false
    recentSearchesChipsPanel.isOpaque = false
    recentSearchesClearBtn.font = Font("Segoe UI", Font.BOLD, 11)
    recentSearchesClearBtn.toolTipText = "Очистить недавние запросы ICAO"
    recentLabel.font = Font("Segoe UI", Font.BOLD, 11)
    recentSearchesPanel.add(recentLabel)
    recentSearchesPanel.add(recentSearchesChipsPanel)
    recentSearchesPanel.add(recentSearchesClearBtn)

    val searchSouthStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(voiceStatusLabel)
      add(coordEntryPanel)
      add(recentSearchesPanel)
      add(searchSuggestionsPanel)
    }
    searchSuggestionsPanel.isOpaque = false
    searchSuggestionsPanel.isVisible = false
    searchBarPanel.border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    searchBarPanel.add(searchInputWrap, BorderLayout.CENTER)
    searchBarPanel.add(searchSouthStack, BorderLayout.SOUTH)

    // Dedicated My Airports View Panel
    val myAirportsHeaderLeft = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      add(myAirportsBackBtn)
      myAirportsTitleLabel.font = Font("Segoe UI", Font.BOLD, 15)
      add(myAirportsTitleLabel)
    }
    val myAirportsHeaderRight = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 2)).apply {
      isOpaque = false
      myAirportsAddIcaoField.font = Font("Consolas", Font.BOLD, 12)
      myAirportsAddIcaoField.toolTipText = "Введите 4-буквенный ICAO (напр. UTAA)"
      add(JLabel("ICAO:"))
      add(myAirportsAddIcaoField)
      add(myAirportsAddFavBtn)
      add(myAirportsToggleCurrentBtn)
    }
    val myAirportsTopBar = JPanel(BorderLayout(8, 4)).apply {
      isOpaque = false
      add(myAirportsHeaderLeft, BorderLayout.WEST)
      add(myAirportsHeaderRight, BorderLayout.EAST)
    }
    myAirportsChipsScroll = JScrollPane(myAirportsChipsPanel)
    myAirportsViewPanel.border = BorderFactory.createEmptyBorder(10, 12, 10, 12)
    myAirportsViewPanel.add(myAirportsTopBar, BorderLayout.NORTH)
    myAirportsViewPanel.add(myAirportsChipsScroll!!, BorderLayout.CENTER)

    // Crosswind Exceedance Banner
    crosswindBannerPanel.border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    crosswindBannerLabel.font = Font("Segoe UI", Font.BOLD, 12)
    crosswindBannerPanel.add(crosswindBannerLabel, BorderLayout.CENTER)
    crosswindBannerPanel.add(crosswindBannerCalcBtn, BorderLayout.EAST)
    crosswindBannerPanel.isVisible = false

    // SNOWTAM & RVR Dispatcher Alert Banner
    snowtamBannerPanel.border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    snowtamBannerLabel.font = Font("Segoe UI", Font.BOLD, 12)
    snowtamBannerPanel.add(snowtamBannerLabel, BorderLayout.CENTER)
    snowtamBannerPanel.add(snowtamBannerBtn, BorderLayout.EAST)
    snowtamBannerPanel.isVisible = false

    // Weather Alert Banner
    alertBannerPanel.border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    alertBannerLabel.font = Font("Segoe UI", Font.BOLD, 12)
    val alertActions = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
      isOpaque = false
      add(alertBannerOpenBtn)
      add(alertBannerOkBtn)
    }
    alertBannerPanel.add(alertBannerLabel, BorderLayout.CENTER)
    alertBannerPanel.add(alertActions, BorderLayout.EAST)
    alertBannerPanel.isVisible = false

    // Banner
    bannerPanel.border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    bannerLabel.font = Font("Segoe UI", Font.BOLD, 12)
    bannerPanel.add(bannerLabel, BorderLayout.CENTER)
    bannerPanel.add(bannerOkBtn, BorderLayout.EAST)
    bannerPanel.isVisible = false

    val northStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(toolbarPanel)
      add(Box.createVerticalStrut(4))
      add(searchBarPanel)
      add(Box.createVerticalStrut(3))
      add(crosswindBannerPanel)
      add(snowtamBannerPanel)
      add(alertBannerPanel)
      add(bannerPanel)
    }
    rootPanel.add(northStack, BorderLayout.NORTH)

    // Left Runway Column
    val leftCol = buildRunwayColumn(
      headerLabel = leftRunwayHeader,
      selector = leftRunwayCombo,
      windRose = leftWindRose,
      rvrValue = leftRvrValue,
      headwindField = leftHeadwindField,
      crosswindField = leftCrosswindField,
      statsPanel = leftStatsPanel,
    )

    // Right Runway Column
    val rightCol = buildRunwayColumn(
      headerLabel = rightRunwayHeader,
      selector = rightRunwaySpacer,
      windRose = rightWindRose,
      rvrValue = rightRvrValue,
      headwindField = rightHeadwindField,
      crosswindField = rightCrosswindField,
      statsPanel = rightStatsPanel,
    )

    // Slim Top Station & METAR Observation Header Strip (no giant clock space wasted at top)
    utcClockTitleLabel.font = Font("Segoe UI", Font.BOLD, 11)
    localClockLabel.font = Font("Consolas", Font.BOLD, 29)
    flightCatBadge.font = Font("Segoe UI", Font.BOLD, 13)
    flightCatBadge.isOpaque = true
    flightCatBadge.border = BorderFactory.createEmptyBorder(2, 10, 2, 10)
    stationSubtitleLabel.font = Font("Segoe UI", Font.BOLD, 14)
    metarObsBannerLabel.font = Font("Consolas", Font.BOLD, 13)

    val topBannerLeft = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      add(stationSubtitleLabel)
    }
    val topBannerRight = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 2)).apply {
      isOpaque = false
      add(metarObsBannerLabel)
      add(flightCatBadge)
    }
    topClockBannerPanel.border = BorderFactory.createEmptyBorder(2, 6, 2, 6)
    topClockBannerPanel.add(topBannerLeft, BorderLayout.WEST)
    topClockBannerPanel.add(topBannerRight, BorderLayout.EAST)

    // Compact UTC Clock neatly placed INSIDE centerPanel directly between the two runway circles
    utcClockPanel.add(utcClockTitleLabel, BorderLayout.NORTH)
    utcClockPanel.add(localClockLabel, BorderLayout.CENTER)

    // Center Weather Column (clock at top between circles, high-contrast telemetry, Sunrise/Sunset at bottom)
    val telemetryGrid = JPanel(GridLayout(9, 2, 8, 5)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 6, 4, 6)
      listOf(
        visLabelTitle, cloudsLabelTitle, ceilingLabelTitle, weatherLabelTitle,
        tempLabelTitle, dewLabelTitle, qnhLabelTitle, qfeLabelTitle, sourceLabelTitle,
      ).forEach {
        it.font = Font("Segoe UI", Font.BOLD, 13)
        it.putClientProperty("themeRole", "secondary")
      }
      add(visLabelTitle); add(visField)
      add(cloudsLabelTitle); add(cloudsField)
      add(ceilingLabelTitle); add(ceilingField)
      add(weatherLabelTitle); add(weatherField)
      add(tempLabelTitle); add(tempField)
      add(dewLabelTitle); add(dewField)
      add(qnhLabelTitle); add(qnhField)
      add(qfeLabelTitle); add(qfeField)
      add(sourceLabelTitle); add(sourceField)
    }
    sunLabelTitle.font = Font("Segoe UI", Font.BOLD, 13)
    sunLabelTitle.putClientProperty("themeRole", "secondary")
    val sunBottomRow = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(4, 6, 4, 6)
      add(sunLabelTitle, BorderLayout.WEST)
      add(sunField, BorderLayout.CENTER)
    }
    centerPanel.border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    centerPanel.add(utcClockPanel, BorderLayout.NORTH)
    centerPanel.add(telemetryGrid, BorderLayout.CENTER)
    centerPanel.add(sunBottomRow, BorderLayout.SOUTH)

    val gbc = GridBagConstraints().apply {
      fill = GridBagConstraints.BOTH
      weighty = 1.0
      insets = Insets(4, 4, 4, 4)
    }
    gbc.gridx = 0; gbc.weightx = 0.37
    boardPanel.add(leftCol, gbc)
    gbc.gridx = 1; gbc.weightx = 0.26
    boardPanel.add(centerPanel, gbc)
    gbc.gridx = 2; gbc.weightx = 0.37
    boardPanel.add(rightCol, gbc)

    boardRootContainer.isOpaque = false
    boardRootContainer.add(topClockBannerPanel, BorderLayout.NORTH)
    boardRootContainer.add(boardPanel, BorderLayout.CENTER)
    boardRootContainer.add(notamDesktopSection, BorderLayout.SOUTH)

    val scroll = JScrollPane(
      boardRootContainer,
      JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
      JScrollPane.HORIZONTAL_SCROLLBAR_NEVER,
    ).apply {
      border = null
      verticalScrollBar.unitIncrement = 16
    }
    boardScrollPane = scroll

    centerDeckPanel.isOpaque = false
    centerDeckPanel.add(scroll, DesktopCenterView.BOARD.name)
    centerDeckPanel.add(mapPanel, DesktopCenterView.MAP.name)
    centerDeckPanel.add(radarPanel, DesktopCenterView.RADAR.name)
    centerDeckPanel.add(trendsPanel, DesktopCenterView.TRENDS.name)
    centerDeckPanel.add(myAirportsViewPanel, DesktopCenterView.MY_AIRPORTS.name)
    centerDeckPanel.add(flightOpsPanel, DesktopCenterView.FLIGHT_OPS.name)
    centerDeckPanel.add(comparisonPanel, DesktopCenterView.COMPARE.name)
    centerCardLayout.show(centerDeckPanel, DesktopCenterView.BOARD.name)
    rootPanel.add(centerDeckPanel, BorderLayout.CENTER)

    // Footer (word-wrapped full TAF & METAR visible cleanly on one screen without truncation)
    footerPanel.layout = BoxLayout(footerPanel, BoxLayout.Y_AXIS)
    footerPanel.border = BorderFactory.createEmptyBorder(8, 12, 8, 12)
    footerPanel.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    footerPanel.toolTipText = "Нажмите для открытия таблицы METAR или расшифровки"

    listOf(tafBadgeLabel, metarBadgeLabel).forEach { lbl ->
      lbl.font = Font("Consolas", Font.BOLD, 13)
      lbl.preferredSize = Dimension(68, 26)
      lbl.verticalAlignment = SwingConstants.TOP
      lbl.border = BorderFactory.createEmptyBorder(3, 6, 3, 6)
    }
    listOf(tafArea, metarArea).forEach { area ->
      area.isEditable = false
      area.isOpaque = false
      area.lineWrap = true
      area.wrapStyleWord = true
      area.border = BorderFactory.createEmptyBorder(2, 6, 2, 4)
      area.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    }
    tafArea.font = Font("Consolas", Font.BOLD, 14)
    metarArea.font = Font("Consolas", Font.BOLD, 14.5f.toInt())

    val tafRow = JPanel(BorderLayout(6, 0)).apply {
      isOpaque = false
      add(tafBadgeLabel, BorderLayout.WEST)
      add(tafArea, BorderLayout.CENTER)
    }
    val metarRow = JPanel(BorderLayout(6, 0)).apply {
      isOpaque = false
      add(metarBadgeLabel, BorderLayout.WEST)
      add(metarArea, BorderLayout.CENTER)
    }
    footerPanel.add(tafRow)
    footerPanel.add(Box.createVerticalStrut(5))
    footerPanel.add(metarRow)

    ownerLeftLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    ownerRightLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    ownerFooterPanel.isOpaque = false
    ownerFooterPanel.border = BorderFactory.createEmptyBorder(3, 4, 0, 4)
    ownerFooterPanel.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    ownerFooterPanel.toolTipText = "О программе"
    ownerFooterPanel.add(ownerLeftLabel, BorderLayout.WEST)
    ownerFooterPanel.add(ownerRightLabel, BorderLayout.EAST)

    val southStack = JPanel(BorderLayout()).apply {
      isOpaque = false
      add(footerPanel, BorderLayout.CENTER)
      add(ownerFooterPanel, BorderLayout.SOUTH)
    }
    rootPanel.add(southStack, BorderLayout.SOUTH)
  }

  private fun buildRunwayColumn(
    headerLabel: JLabel,
    selector: java.awt.Component,
    windRose: RunwayWindRosePanel,
    rvrValue: JLabel,
    headwindField: JTextField,
    crosswindField: JTextField,
    statsPanel: JPanel,
  ): JPanel {
    val col = JPanel(BorderLayout(6, 6)).apply {
      border = BorderFactory.createEmptyBorder(6, 6, 6, 6)
    }
    headerLabel.font = Font("Segoe UI", Font.BOLD, 20)
    val topBar = JPanel(BorderLayout(4, 2)).apply {
      isOpaque = false
      add(headerLabel, BorderLayout.CENTER)
      add(selector, BorderLayout.EAST)
    }
    col.add(topBar, BorderLayout.NORTH)
    col.add(windRose, BorderLayout.CENTER)

    configureReadonlyBox(headwindField)
    configureReadonlyBox(crosswindField)
    rvrValue.font = Font("Segoe UI", Font.BOLD, 14)
    statsPanel.isOpaque = false
    val isLeft = statsPanel === leftStatsPanel
    leftHwLabel.font = Font("Segoe UI", Font.BOLD, 13)
    leftXwLabel.font = Font("Segoe UI", Font.BOLD, 13)
    rightHwLabel.font = Font("Segoe UI", Font.BOLD, 13)
    rightXwLabel.font = Font("Segoe UI", Font.BOLD, 13)
    statsPanel.add(if (isLeft) leftHwLabel else rightHwLabel)
    statsPanel.add(headwindField)
    statsPanel.add(if (isLeft) leftXwLabel else rightXwLabel)
    statsPanel.add(crosswindField)

    val bottom = JPanel(BorderLayout(4, 4)).apply {
      isOpaque = false
      add(statsPanel, BorderLayout.CENTER)
      add(rvrValue, BorderLayout.SOUTH)
    }
    col.add(bottom, BorderLayout.SOUTH)
    return col
  }

  private fun wireActions() {
    titleButton.addActionListener {
      DesktopDialogs.showStationAndServerDialog(this, controller, initialTab = 0)
    }
    metarUtcLabel.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        DesktopDialogs.showStationAndServerDialog(this@MeteoDesktopFrame, controller, initialTab = 1)
      }
    })
    stationCombo.addActionListener {
      if (suppressingEvents) return@addActionListener
      val item = stationCombo.selectedItem as? String ?: return@addActionListener
      val icao = item.substringBefore(" ").trim()
      if (icao.length == 4 && icao != controller.state.station.icao) {
        controller.selectStation(icao)
      }
    }
    sourceModeCombo.addActionListener {
      if (suppressingEvents) return@addActionListener
      val selected = DataSourceMode.entries.getOrElse(sourceModeCombo.selectedIndex) {
        DataSourceMode.AUTO_IP_FIRST
      }
      if (selected != controller.state.serverConfig.resolvedMode()) {
        controller.setDataSourceMode(selected, fetchNow = true)
      }
    }
    autoRefreshBadgeButton.addActionListener {
      val menu = JPopupMenu()
      val st = controller.state
      val lang = st.appLanguage
      val countdown = AutoRefreshInterval.formatCountdown(
        nextRefreshEpochMs = st.nextAutoRefreshEpochMs,
        enabled = st.autoRefreshEnabled,
        language = lang,
      )
      menu.add(
        JCheckBoxMenuItem(
          if (st.autoRefreshEnabled) {
            LocalizationManager.pick(
              lang,
              "Автообновление: ВКЛ (след. $countdown)",
              "Auto-Refresh: ON (next $countdown)",
              "Awtotäzeleme: AÇYK (indiki $countdown)",
            )
          } else {
            LocalizationManager.pick(
              lang,
              "Автообновление: ВЫКЛ",
              "Auto-Refresh: OFF",
              "Awtotäzeleme: ÖÇÜK",
            )
          },
          st.autoRefreshEnabled,
        ).apply {
          addActionListener { controller.setAutoRefreshEnabled(!st.autoRefreshEnabled) }
        },
      )
      menu.add(JSeparator())
      val resolvedInterval = st.resolvedAutoRefreshInterval()
      AutoRefreshInterval.entries.forEach { interval ->
        val selected = interval == resolvedInterval
        val prefix = if (selected) "✓ " else "   "
        val label = interval.localizedLabel(lang)
        menu.add(
          JMenuItem("$prefix$label").apply {
            addActionListener {
              controller.setAutoRefreshInterval(interval)
              if (!controller.state.autoRefreshEnabled) {
                controller.setAutoRefreshEnabled(true)
              }
            }
          },
        )
      }
      menu.add(JSeparator())
      menu.add(
        JMenuItem(
          LocalizationManager.pick(
            lang,
            "↻ Обновить METAR/TAF сейчас",
            "↻ Refresh METAR/TAF Now",
            "↻ METAR/TAF häzir täzele",
          ),
        ).apply {
          addActionListener { controller.refresh() }
        },
      )
      menu.add(
        JMenuItem(
          LocalizationManager.pick(
            lang,
            "Настройки сервера, прокси и интервала...",
            "Server, Proxy & Interval Settings...",
            "Serwer, proksi we interwal sazlamalary...",
          ),
        ).apply {
          addActionListener {
            DesktopDialogs.showStationAndServerDialog(this@MeteoDesktopFrame, controller, initialTab = 2)
          }
        },
      )
      menu.show(autoRefreshBadgeButton, 0, autoRefreshBadgeButton.height)
    }
    leftRunwayCombo.addActionListener {
      if (suppressingEvents) return@addActionListener
      val idx = leftRunwayCombo.selectedIndex
      if (idx >= 0 && idx != controller.state.selectedRunwayPairIndex) {
        controller.selectRunwayPair(idx)
      }
    }
    favoriteButton.addActionListener { controller.toggleFavorite() }
    refreshButton.addActionListener { controller.refresh() }
    nightButton.toolTipText = "Выбор темы: Дневная / Тёмно-синяя / Ночная красная"
    nightButton.addActionListener {
      val menu = JPopupMenu()
      val lang = controller.state.appLanguage
      CockpitThemeMode.entries.forEach { mode ->
        val selected = controller.state.themeMode == mode
        val prefix = if (selected) "✓ " else "   "
        val txt = "$prefix${mode.localizedLabel(lang)}"
        menu.add(
          JMenuItem(txt).apply {
            addActionListener { controller.setThemeMode(mode) }
          },
        )
      }
      DesktopThemeHelper.stylePopupMenu(menu, controller.state.palette)
      menu.show(nightButton, 0, nightButton.height)
    }
    langButton.toolTipText = "Переключить язык / Switch Language / Dili çalyş (RU / EN / TK)"
    langButton.addActionListener {
      controller.cycleAppLanguage()
    }

    unitSystemButton.addActionListener {
      val currentSys = UnitConverter.resolveUnitSystem(
        controller.state.windUnit,
        controller.state.pressureUnit,
        controller.state.cloudAltitudeUnit,
        controller.state.visibilityUnit,
      )
      val nextSys = if (currentSys == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
      controller.applyUnitSystem(nextSys)
    }
    windUnitButton.addActionListener { controller.toggleWindUnit() }
    pressureUnitButton.addActionListener { controller.togglePressureUnit() }
    cloudUnitButton.addActionListener { controller.toggleCloudAltitudeUnit() }
    visUnitButton.addActionListener { controller.toggleVisibilityUnit() }
    myAirportsButton.addActionListener {
      setCenterView(
        if (currentCenterView == DesktopCenterView.MY_AIRPORTS) DesktopCenterView.BOARD
        else DesktopCenterView.MY_AIRPORTS,
      )
    }
    myAirportsBackBtn.addActionListener { setCenterView(DesktopCenterView.BOARD) }
    myAirportsOpenMapBtn.addActionListener { setCenterView(DesktopCenterView.MAP) }
    myAirportsToggleCurrentBtn.addActionListener { controller.toggleFavorite() }
    myAirportsAddFavBtn.addActionListener {
      val code = myAirportsAddIcaoField.text.trim().uppercase()
      if (code.length == 4 && code.all { it.isLetter() }) {
        controller.addFavorite(code, selectAfterAdd = true)
        myAirportsAddIcaoField.text = ""
      }
    }
    myAirportsAddIcaoField.addActionListener { myAirportsAddFavBtn.doClick() }

    mapButton.addActionListener {
      setCenterView(if (currentCenterView == DesktopCenterView.MAP) DesktopCenterView.BOARD else DesktopCenterView.MAP)
    }
    radarButton.addActionListener {
      setCenterView(if (currentCenterView == DesktopCenterView.RADAR) DesktopCenterView.BOARD else DesktopCenterView.RADAR)
    }
    trendsButton.addActionListener {
      if (currentCenterView == DesktopCenterView.TRENDS) {
        setCenterView(DesktopCenterView.BOARD)
      } else {
        setCenterView(DesktopCenterView.TRENDS)
        val trendIcao = controller.state.selectedD3TrendIcao.ifBlank { controller.state.station.icao }
        controller.load24hHistoryForIcao(trendIcao, force = false)
      }
    }
    flightOpsButton.addActionListener {
      setCenterView(
        if (currentCenterView == DesktopCenterView.FLIGHT_OPS) DesktopCenterView.BOARD
        else DesktopCenterView.FLIGHT_OPS,
      )
    }
    compareButton.addActionListener {
      setCenterView(
        if (currentCenterView == DesktopCenterView.COMPARE) DesktopCenterView.BOARD
        else DesktopCenterView.COMPARE,
      )
    }
    briefingOpsBtn.addActionListener { setCenterView(DesktopCenterView.FLIGHT_OPS) }
    flightOpsGatewayBtn.addActionListener { setCenterView(DesktopCenterView.FLIGHT_OPS) }
    runwaysButton.addActionListener { DesktopDialogs.showRunwaysDialog(this, controller) }
    dualRoseButton.addActionListener { DesktopDialogs.showDualWindRoseDialog(this, controller) }
    crosswindButton.addActionListener { DesktopDialogs.showCrosswindCalculatorDialog(this, controller) }
    sigmetButton.addActionListener {
      controller.refreshSigmets(targetStation = controller.state.station, force = true)
      DesktopDialogs.showSigmetsAndBriefingDialog(this, controller)
    }
    decoderButton.addActionListener { DesktopDialogs.showDecoderDialog(this, controller) }
    abbreviationsButton.addActionListener { DesktopDialogs.showAbbreviationsDialog(this, controller) }
    pressureConvButton.addActionListener { DesktopDialogs.showPressureConverterDialog(this, controller) }
    tableButton.addActionListener { DesktopDialogs.showMetarTableDialog(this, controller) }
    shareButton.addActionListener {
      val st = controller.state
      val payload = WeatherExportPayload(
        station = st.station,
        weather = st.weather,
        primaryRunwayCalc = st.primaryRunwayCalc,
        reciprocalRunwayCalc = st.reciprocalRunwayCalc,
        windUnit = st.windUnit,
        pressureUnit = st.pressureUnit,
        windTrend = st.windTrend,
        qnhTrend24h = st.qnhTrend24h,
        weatherHistory24h = st.weatherHistory24h,
      )
      val summary = WeatherReportFormatter.buildTextSummary(payload, language = st.appLanguage)
      Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(summary), null)
      val lang = st.appLanguage
      controller.showStatusMessage(
        LocalizationManager.pick(
          lang,
          "Сводка ${st.station.icao} скопирована в буфер для отправки",
          "Summary for ${st.station.icao} copied to clipboard",
          "${st.station.icao} maglumaty paýlaşmak üçin göçürildi",
        ),
      )
    }
    exportButton.addActionListener { DesktopDialogs.showExportDialog(this, controller) }
    alertsButton.addActionListener { DesktopDialogs.showAlertsDialog(this, controller) }
    logButton.addActionListener { DesktopDialogs.showLogDialog(this, controller) }
    presetsButton.addActionListener { showPresetsPopup() }
    serverButton.addActionListener { DesktopDialogs.showStationAndServerDialog(this, controller, initialTab = 2) }

    crosswindBannerCalcBtn.addActionListener { DesktopDialogs.showCrosswindCalculatorDialog(this, controller) }
    snowtamBannerBtn.addActionListener { DesktopDialogs.showAlertsDialog(this, controller) }
    briefingRunwaysBtn.addActionListener { DesktopDialogs.showRunwaysDialog(this, controller) }
    briefingSigmetBtn.addActionListener {
      controller.refreshSigmets(targetStation = controller.state.station, force = true)
      DesktopDialogs.showSigmetsAndBriefingDialog(this, controller)
    }

    coordToggleBtn.addActionListener {
      coordEntryPanel.isVisible = !coordEntryPanel.isVisible
      if (coordEntryPanel.isVisible) {
        latField.text = String.format(Locale.US, "%.4f", controller.state.station.latitude)
        lonField.text = String.format(Locale.US, "%.4f", controller.state.station.longitude)
      }
      searchBarPanel.revalidate()
      searchBarPanel.repaint()
    }
    coordFetchBtn.addActionListener {
      val lat = latField.text.trim().replace(',', '.').toDoubleOrNull()
      val lon = lonField.text.trim().replace(',', '.').toDoubleOrNull()
      if (lat == null || lon == null) {
        controller.fetchWeatherByCoordinates(999.0, 999.0)
      } else {
        controller.fetchWeatherByCoordinates(lat, lon)
      }
    }

    alertBannerOpenBtn.addActionListener {
      controller.state.latestWeatherAlert?.icao?.let { controller.openAlertStation(it) }
    }
    alertBannerOkBtn.addActionListener { controller.dismissLatestWeatherAlert() }
    bannerOkBtn.addActionListener { controller.dismissBanner() }

    searchField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = refreshSearchSuggestions()
      override fun removeUpdate(e: DocumentEvent?) = refreshSearchSuggestions()
      override fun changedUpdate(e: DocumentEvent?) = refreshSearchSuggestions()
    })
    searchField.addActionListener { submitSearchQuery() }
    searchSubmitBtn.addActionListener { submitSearchQuery() }
    voiceSearchBtn.addActionListener { triggerDesktopVoiceSearch() }
    searchClearBtn.addActionListener {
      searchField.text = ""
      voiceStatusLabel.text = ""
      voiceStatusLabel.isVisible = false
      refreshSearchSuggestions()
    }
    recentSearchesClearBtn.addActionListener {
      controller.clearRecentSearches()
    }

    qnhField.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    qnhField.toolTipText = "Нажмите для смены единиц QNH (гПа ↔ дм)"
    qnhField.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        controller.togglePressureUnit()
      }
    })
    visField.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    visField.toolTipText = "Нажмите для смены единиц видимости (м ↔ SM)"
    visField.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        controller.toggleVisibilityUnit()
      }
    })
    cloudsField.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    cloudsField.toolTipText = "Нажмите для смены единиц облачности (м ↔ ft)"
    cloudsField.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        controller.toggleCloudAltitudeUnit()
      }
    })
    ceilingField.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    ceilingField.toolTipText = "Нажмите для смены единиц ВНГО (м ↔ ft)"
    ceilingField.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        controller.toggleCloudAltitudeUnit()
      }
    })
    val openTableMouseAdapter = object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        DesktopDialogs.showMetarTableDialog(this@MeteoDesktopFrame, controller)
      }
    }
    footerPanel.addMouseListener(openTableMouseAdapter)
    tafArea.addMouseListener(openTableMouseAdapter)
    metarArea.addMouseListener(openTableMouseAdapter)
    ownerFooterPanel.addMouseListener(object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        DesktopDialogs.showStationAndServerDialog(this@MeteoDesktopFrame, controller, initialTab = 3)
      }
    })
  }

  fun setCenterView(view: DesktopCenterView) {
    currentCenterView = view
    centerCardLayout.show(centerDeckPanel, view.name)
    applyButtonTheme(controller.state)
    when (view) {
      DesktopCenterView.BOARD -> Unit
      DesktopCenterView.MAP -> mapPanel.applyState(controller.state)
      DesktopCenterView.RADAR -> radarPanel.onShown(controller.state)
      DesktopCenterView.TRENDS -> trendsPanel.applyState(controller.state)
      DesktopCenterView.MY_AIRPORTS -> rebuildMyAirportsBar(controller.state)
      DesktopCenterView.FLIGHT_OPS -> flightOpsPanel.applyState(controller.state)
      DesktopCenterView.COMPARE -> comparisonPanel.applyState(controller.state)
    }
  }

  fun setMapViewVisible(visible: Boolean) {
    setCenterView(if (visible) DesktopCenterView.MAP else DesktopCenterView.BOARD)
  }

  private fun triggerDesktopVoiceSearch() {
    val lang = controller.state.appLanguage
    val pal = controller.state.palette
    if (voiceHelper.isListening) {
      voiceHelper.cancel()
      voiceSearchBtn.text = LocalizationManager.pick(lang, "🎙 Голос", "🎙 Voice", "🎙 Ses")
      voiceStatusLabel.isVisible = false
      applyButtonTheme(controller.state)
      searchBarPanel.revalidate()
      searchBarPanel.repaint()
      return
    }
    voiceSearchBtn.text = LocalizationManager.pick(lang, "🎙 Слушаю…", "🎙 Listening…", "🎙 Diňlenýär…")
    voiceStatusLabel.text = LocalizationManager.pick(
      lang,
      "🎙 Говорите код ICAO, название города или команду (напр. «Мары», «Uniform Tango Alpha Mike», «NOTAM»)…",
      "🎙 Speak ICAO code, airport city or command (e.g. \"Uniform Tango Alpha Mike\", \"open NOTAMs\")…",
      "🎙 ICAO koduny, şäheri ýa-da buýrugy aýdyň (mys. «Aşgabat», «Uniform Tango Alpha Mike», «NOTAM»)…",
    )
    voiceStatusLabel.putClientProperty("preserveForeground", true)
    voiceStatusLabel.foreground = pal.accentCyan
    voiceStatusLabel.isVisible = true
    applyButtonTheme(controller.state)
    searchBarPanel.revalidate()
    searchBarPanel.repaint()

    voiceHelper.startOnce(
      language = lang,
      onTranscript = { spoken ->
        searchField.text = spoken
        voiceSearchBtn.text = LocalizationManager.pick(controller.state.appLanguage, "🎙 Голос", "🎙 Voice", "🎙 Ses")
        handleDesktopVoiceOrSearchCommand(spoken)
        applyButtonTheme(controller.state)
      },
      onError = { errMsg ->
        voiceSearchBtn.text = LocalizationManager.pick(controller.state.appLanguage, "🎙 Голос", "🎙 Voice", "🎙 Ses")
        voiceStatusLabel.text = errMsg
        voiceStatusLabel.putClientProperty("preserveForeground", true)
        voiceStatusLabel.foreground = controller.state.palette.metarAmber
        voiceStatusLabel.isVisible = true
        applyButtonTheme(controller.state)
        searchBarPanel.revalidate()
        searchBarPanel.repaint()
      },
    )
  }

  private fun handleDesktopVoiceOrSearchCommand(phrase: String): Boolean {
    val result: VoiceAerodromeCommandResult = controller.executeVoiceAerodromeCommand(phrase)
    val lang = controller.state.appLanguage
    val pal = controller.state.palette
    voiceStatusLabel.text = "🎙 \"${phrase.trim()}\" → ${result.localizedSummary(lang)}"
    voiceStatusLabel.putClientProperty("preserveForeground", true)
    voiceStatusLabel.foreground = if (result.hasMatch) pal.accentCyan else pal.metarAmber
    voiceStatusLabel.isVisible = true
    searchBarPanel.revalidate()
    searchBarPanel.repaint()

    if (!result.hasMatch) return false

    when (result.action) {
      VoiceAerodromeAction.OPEN_NOTAMS -> {
        setCenterView(DesktopCenterView.BOARD)
        SwingUtilities.invokeLater {
          boardScrollPane?.verticalScrollBar?.let { sb -> sb.value = sb.maximum }
        }
      }
      VoiceAerodromeAction.OPEN_COMPARISON -> setCenterView(DesktopCenterView.COMPARE)
      VoiceAerodromeAction.OPEN_METAR_TABLE -> DesktopDialogs.showMetarTableDialog(this, controller)
      VoiceAerodromeAction.OPEN_TAF_FORECAST -> DesktopDialogs.showDecoderDialog(this, controller)
      VoiceAerodromeAction.OPEN_RUNWAY_WIND -> DesktopDialogs.showCrosswindCalculatorDialog(this, controller)
      VoiceAerodromeAction.SWITCH_AIRPORT, VoiceAerodromeAction.REFRESH_WEATHER -> {
        result.resolvedIcao?.let { code ->
          if (currentCenterView == DesktopCenterView.MAP) {
            mapPanel.selectPin(code)
          }
        }
      }
      VoiceAerodromeAction.UNKNOWN -> Unit
    }
    return true
  }

  private fun submitSearchQuery() {
    val rawText = searchField.text.trim()
    val raw = rawText.uppercase()
    val firstMatch = AirportCatalog.search(raw, controller.state.favoriteIcaos).firstOrNull()?.icao
    val target = when {
      raw.length == 4 && raw.all { it.isLetter() } -> raw
      firstMatch != null && !rawText.contains(" ") -> firstMatch
      else -> null
    }
    if (target != null) {
      controller.selectStation(target)
      searchField.text = ""
      voiceStatusLabel.isVisible = false
      refreshSearchSuggestions()
      if (currentCenterView == DesktopCenterView.MAP) {
        mapPanel.selectPin(target)
      }
    } else if (rawText.isNotBlank() && handleDesktopVoiceOrSearchCommand(rawText)) {
      searchField.text = ""
      refreshSearchSuggestions()
    }
  }

  private fun refreshSearchSuggestions() {
    val query = searchField.text.trim().uppercase()
    val pal = controller.state.palette
    searchClearBtn.isVisible = query.isNotEmpty()
    searchSuggestionsPanel.removeAll()
    if (query.isEmpty()) {
      searchSuggestionsPanel.isVisible = false
      searchBarPanel.revalidate()
      searchBarPanel.repaint()
      return
    }
    val lang = controller.state.appLanguage
    val matches = AirportCatalog.search(query, controller.state.favoriteIcaos).take(8)
    matches.forEach { st ->
      val chip = JButton("${st.icao} · ${st.localizedCity(lang)}").apply {
        font = Font("Segoe UI", Font.BOLD, 11)
        DesktopThemeHelper.styleButton(
          btn = this,
          pal = pal,
          padding = Insets(3, 8, 3, 8),
        )
        addActionListener {
          controller.selectStation(st.icao)
          searchField.text = ""
          refreshSearchSuggestions()
          if (currentCenterView == DesktopCenterView.MAP) {
            mapPanel.selectPin(st.icao)
          }
        }
      }
      searchSuggestionsPanel.add(chip)
    }
    searchSuggestionsPanel.isVisible = matches.isNotEmpty()
    searchBarPanel.revalidate()
    searchBarPanel.repaint()
  }

  private fun rebuildMyAirportsBar(state: DesktopUiState) {
    val pal = state.palette
    val lang = state.appLanguage
    myAirportsViewPanel.background = pal.panelSurface
    myAirportsViewPanel.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(pal.border, 1),
      BorderFactory.createEmptyBorder(10, 12, 10, 12),
    )
    myAirportsChipsPanel.background = pal.panelSurface
    myAirportsChipsScroll?.background = pal.panelSurface
    myAirportsChipsScroll?.viewport?.background = pal.panelSurface
    myAirportsChipsScroll?.border = BorderFactory.createLineBorder(pal.border, 1)
    myAirportsAddIcaoField.background = pal.fieldBackground
    myAirportsAddIcaoField.foreground = pal.textPrimary
    myAirportsAddIcaoField.caretColor = pal.textPrimary
    myAirportsAddIcaoField.border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(pal.border, 1),
      BorderFactory.createEmptyBorder(3, 6, 3, 6),
    )
    myAirportsTitleLabel.text = LocalizationManager.pick(lang, "★ Мои аэропорты", "★ My Airports", "★ Aerodromlarym")
    myAirportsBackBtn.text = LocalizationManager.pick(lang, "← На табло", "← Board", "← Tablo")
    myAirportsOpenMapBtn.text = LocalizationManager.pick(lang, "Карта", "Map", "Karta")
    myAirportsAddIcaoField.toolTipText = LocalizationManager.pick(
      lang,
      "Введите 4-буквенный ICAO (напр. UTAA)",
      "Enter 4-letter ICAO (e.g. UTAA)",
      "4 harply ICAO giriziň (mys. UTAA)",
    )
    myAirportsToggleCurrentBtn.text = if (state.isCurrentStationFavorite) {
      LocalizationManager.pick(lang, "★ Убрать ${state.station.icao}", "★ Remove ${state.station.icao}", "★ Aýyr ${state.station.icao}")
    } else {
      LocalizationManager.pick(lang, "☆ В мои ${state.station.icao}", "☆ Add ${state.station.icao}", "☆ Goş ${state.station.icao}")
    }
    applyLabelTheme(myAirportsViewPanel, pal)

    myAirportsChipsPanel.removeAll()
    val favs = state.favoriteIcaos
    if (favs.isEmpty()) {
      myAirportsChipsPanel.add(
        JLabel(
          LocalizationManager.pick(
            lang,
            "Список «Мои аэропорты» пуст. Введите код ICAO справа и нажмите «+ ICAO» или ☆ на панели.",
            "My Airports list is empty. Enter an ICAO code on the right and click «+ ICAO» or ☆.",
            "«Aerodromlarym» sanawy boş. Sagda ICAO koduny girizip «+ ICAO» ýa-da ☆ basyň.",
          ),
        ).apply {
          font = Font("Segoe UI", Font.PLAIN, 12)
          foreground = pal.textMuted
        },
      )
    } else {
      favs.forEach { icao ->
        val selected = icao.equals(state.station.icao, ignoreCase = true)
        val city = AirportCatalog.findKnown(icao)?.localizedCity(lang)
        val label = if (city != null) "★ $icao · $city" else "★ $icao"
        val chipGroup = JPanel(FlowLayout(FlowLayout.LEFT, 2, 0)).apply {
          isOpaque = false
        }
        val chip = JButton(label).apply {
          font = Font("Segoe UI", Font.BOLD, 12)
          if (selected) {
            putClientProperty("preserveForeground", true)
            foreground = pal.accentCyan
          } else {
            putClientProperty("preserveForeground", false)
          }
          DesktopThemeHelper.styleButton(
            btn = this,
            pal = pal,
            isActive = selected,
            accentBorder = if (selected) pal.accentCyan else null,
            padding = Insets(6, 12, 6, 12),
          )
          addActionListener {
            controller.selectStation(icao)
            setCenterView(DesktopCenterView.BOARD)
          }
        }
        val rmBtn = JButton("×").apply {
          font = Font("Segoe UI", Font.BOLD, 12)
          toolTipText = LocalizationManager.pick(
            lang,
            "Удалить $icao из избранного",
            "Remove $icao from favorites",
            "$icao saýlananlardan aýyr",
          )
          DesktopThemeHelper.styleButton(
            btn = this,
            pal = pal,
            padding = Insets(6, 7, 6, 7),
          )
          addActionListener { controller.removeFavorite(icao) }
        }
        chipGroup.add(chip)
        chipGroup.add(rmBtn)
        myAirportsChipsPanel.add(chipGroup)
      }
    }
    myAirportsViewPanel.revalidate()
    myAirportsViewPanel.repaint()
  }

  private fun rebuildRecentSearchesBar(state: DesktopUiState) {
    val pal = state.palette
    val lang = state.appLanguage
    val items = state.recentSearches.take(5)
    recentSearchesChipsPanel.removeAll()
    recentSearchesPanel.isVisible = items.isNotEmpty()
    items.forEach { icao ->
      val selected = icao.equals(state.station.icao, ignoreCase = true)
      val city = AirportCatalog.findKnown(icao)?.localizedCity(lang)
      val label = if (city != null) "$icao · $city" else icao
      val chip = JButton(label).apply {
        font = Font("Segoe UI", Font.BOLD, 11)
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
          padding = Insets(2, 8, 2, 8),
        )
        addActionListener {
          controller.selectStation(icao)
          if (currentCenterView == DesktopCenterView.TRENDS) {
            controller.selectD3TrendAirport(icao)
          } else if (currentCenterView == DesktopCenterView.MAP) {
            mapPanel.selectPin(icao)
          }
        }
      }
      recentSearchesChipsPanel.add(chip)
    }
    recentSearchesPanel.revalidate()
    recentSearchesPanel.repaint()
  }

  private fun applyState(state: DesktopUiState) {
    suppressingEvents = true
    try {
      val pal = state.palette
      val lang = state.appLanguage
      val en = lang == AppLanguage.EN

      rootPanel.background = pal.bezelSurface
      toolbarPanel.background = pal.panelSurface
      toolbarPanel.border = BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(2, 0, 0, 0, pal.accentCyan),
        BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.border, 1),
          BorderFactory.createEmptyBorder(6, 10, 6, 10),
        ),
      )
      searchBarPanel.background = pal.panelSurface
      searchBarPanel.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.border, 1),
        BorderFactory.createEmptyBorder(5, 10, 5, 10),
      )
      listOf(searchField, latField, lonField).forEach { tf ->
        tf.background = pal.fieldBackground
        tf.foreground = pal.textPrimary
        tf.caretColor = pal.textPrimary
        tf.border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.border, 1),
          BorderFactory.createEmptyBorder(4, 8, 4, 8),
        )
      }
      detectedLocationLabel.text = state.detectedLocationSummary?.let {
        "${LocalizationManager.pick(lang, "Гео", "Geo", "Geo")}: $it"
      }.orEmpty()
      detectedLocationLabel.putClientProperty("preserveForeground", true)
      detectedLocationLabel.foreground = pal.accentCyan
      applyLabelTheme(searchBarPanel, pal)
      if (lastAppliedPaletteMode != state.themeMode) {
        DesktopThemeHelper.styleComboBox(stationCombo, pal)
        DesktopThemeHelper.styleComboBox(sourceModeCombo, pal)
        DesktopThemeHelper.styleComboBox(leftRunwayCombo, pal)
      }
      val recentKey = state.recentSearches.take(5).joinToString(",") + "|${state.station.icao}|${state.themeMode.name}|${lang.code}"
      if (recentKey != lastRecentKey) {
        lastRecentKey = recentKey
        rebuildRecentSearchesBar(state)
      }
      val myAirportsKey = state.favoriteIcaos.joinToString(",") + "|${state.station.icao}|${state.themeMode.name}|${lang.code}"
      if (myAirportsKey != lastMyAirportsKey && (currentCenterView == DesktopCenterView.MY_AIRPORTS || lastMyAirportsKey == null)) {
        lastMyAirportsKey = myAirportsKey
        rebuildMyAirportsBar(state)
      }

      boardScrollPane?.background = pal.bezelSurface
      boardScrollPane?.viewport?.background = pal.bezelSurface
      boardPanel.background = pal.bezelSurface
      DesktopThemeHelper.styleCard(
        panel = topClockBannerPanel,
        pal = pal,
        topAccent = pal.accentCyan,
        padding = Insets(4, 12, 4, 12),
      )
      DesktopThemeHelper.styleCard(
        panel = utcClockPanel,
        pal = pal,
        topAccent = pal.accentCyan,
        padding = Insets(4, 8, 4, 8),
      )
      centerPanel.background = pal.panelSurface
      centerPanel.border = BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(2, 0, 0, 0, pal.metarAmber),
        BorderFactory.createLineBorder(pal.border, 1),
      )
      DesktopThemeHelper.styleCard(
        panel = dispatcherBriefingPanel,
        pal = pal,
        topAccent = pal.accentCyan,
        padding = Insets(5, 10, 5, 10),
      )
      DesktopThemeHelper.styleCard(
        panel = flightOpsGatewayCard,
        pal = pal,
        topAccent = pal.accentCyan,
        padding = Insets(8, 12, 8, 12),
      )
      footerPanel.background = pal.panelSurface
      footerPanel.border = BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(2, 0, 0, 0, pal.accentCyan),
        BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.border, 1),
          BorderFactory.createEmptyBorder(7, 10, 7, 10),
        ),
      )

      // Crosswind Exceedance Banner
      val w = state.weather
      val gustFactor = if (w.wind.gustKt != null && w.wind.speedKt > 0) {
        w.wind.gustKt!!.toDouble() / w.wind.speedKt.toDouble()
      } else {
        1.0
      }
      val primaryGustXw = w.wind.gustKt?.let { state.primaryRunwayCalc.crosswindKt * gustFactor }
      val recipGustXw = w.wind.gustKt?.let { state.reciprocalRunwayCalc.crosswindKt * gustFactor }
      val primaryXwExceeded = state.alertConfig.isCrosswindExceeded(state.primaryRunwayCalc.crosswindKt, primaryGustXw)
      val recipXwExceeded = state.alertConfig.isCrosswindExceeded(state.reciprocalRunwayCalc.crosswindKt, recipGustXw)
      val showXwBanner = state.alertConfig.crosswindWarningEnabled && (primaryXwExceeded || recipXwExceeded)
      crosswindBannerPanel.isVisible = showXwBanner
      if (showXwBanner) {
        val worstCalc = if (state.primaryRunwayCalc.crosswindKt >= state.reciprocalRunwayCalc.crosswindKt) {
          state.primaryRunwayCalc
        } else {
          state.reciprocalRunwayCalc
        }
        val worstGust = if (worstCalc === state.primaryRunwayCalc) primaryGustXw else recipGustXw
        val worstKt = maxOf(worstCalc.crosswindKt, worstGust ?: 0.0)
        val xwValStr = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(worstKt, state.windUnit))
        val limStr = UnitConverter.formatWindSpeedValue(state.alertConfig.maxCrosswindKt, state.windUnit).toString()
        val unitU = state.windUnit.localizedLabel(lang)
        val bannerBg = Color(
          ((pal.panelSurface.red * 3 + pal.tailwindNegative.red) / 4).coerceIn(0, 255),
          ((pal.panelSurface.green * 3 + pal.tailwindNegative.green) / 4).coerceIn(0, 255),
          ((pal.panelSurface.blue * 3 + pal.tailwindNegative.blue) / 4).coerceIn(0, 255),
        )
        crosswindBannerPanel.background = bannerBg
        crosswindBannerPanel.border = BorderFactory.createLineBorder(pal.tailwindNegative, 1)
        crosswindBannerLabel.putClientProperty("preserveForeground", true)
        crosswindBannerLabel.foreground = pal.tailwindNegative
        crosswindBannerLabel.text = LocalizationManager.pick(
          lang,
          "⚠ ПРЕВЫШЕНИЕ БОКОВОГО ВЕТРА на ВПП ${worstCalc.designator}: $xwValStr $unitU (лимит $limStr $unitU)",
          "⚠ CROSSWIND LIMIT EXCEEDED on RWY ${worstCalc.designator}: $xwValStr $unitU (limit $limStr $unitU)",
          "⚠ GAPDAL ŞEMAL ÇÄGI GEÇILDI (ZPG ${worstCalc.designator}): $xwValStr $unitU (çäk $limStr $unitU)",
        )
        crosswindBannerCalcBtn.text = LocalizationManager.pick(lang, "Калькулятор", "Calculator", "Kalkulýator")
      }

      // SNOWTAM & RVR Dispatcher Alert Banner
      val snowtamAlert = RunwayBrakingAnalyzer.evaluateDispatcherAlert(
        weather = w,
        primaryRunwayDesignator = state.primaryRunwayCalc.designator,
        alertConfig = state.alertConfig,
        language = lang,
      )
      snowtamBannerPanel.isVisible = snowtamAlert.isAlert
      if (snowtamAlert.isAlert) {
        val aCol = if (snowtamAlert.isCritical) pal.tailwindNegative else pal.metarAmber
        snowtamBannerPanel.background = Color(
          ((pal.panelSurface.red * 3 + aCol.red) / 4).coerceIn(0, 255),
          ((pal.panelSurface.green * 3 + aCol.green) / 4).coerceIn(0, 255),
          ((pal.panelSurface.blue * 3 + aCol.blue) / 4).coerceIn(0, 255),
        )
        snowtamBannerPanel.border = BorderFactory.createLineBorder(aCol, 1)
        snowtamBannerLabel.putClientProperty("preserveForeground", true)
        snowtamBannerLabel.foreground = aCol
        val reasonStr = snowtamAlert.reasons.joinToString(" · ")
        snowtamBannerLabel.text = "⚠ ${snowtamAlert.severityLabel}${if (reasonStr.isNotBlank()) " — $reasonStr" else ""}"
        snowtamBannerBtn.text = LocalizationManager.pick(lang, "Пороги", "Thresholds", "Çäkler")
      }

      val latestAlert = state.latestWeatherAlert
      alertBannerPanel.background = pal.fieldBackground
      val alertAccent = if (latestAlert?.severity == com.example.model.WeatherAlertSeverity.CRITICAL) {
        pal.tailwindNegative
      } else {
        pal.metarAmber
      }
      alertBannerPanel.border = BorderFactory.createLineBorder(alertAccent, 1)
      alertBannerLabel.putClientProperty("preserveForeground", true)
      alertBannerLabel.foreground = alertAccent
      alertBannerPanel.isVisible = latestAlert != null
      alertBannerOpenBtn.text = LocalizationManager.pick(lang, "Открыть", "Open", "Aç")
      if (latestAlert != null) {
        alertBannerLabel.text = "⚠ ${latestAlert.icao} (${latestAlert.observationTimeUtc}): ${latestAlert.summary}"
      }

      bannerPanel.background = pal.fieldBackground
      bannerPanel.border = BorderFactory.createLineBorder(pal.metarAmber, 1)
      bannerLabel.putClientProperty("preserveForeground", true)
      bannerLabel.foreground = pal.metarAmber
      bannerPanel.isVisible = !state.statusBanner.isNullOrBlank()
      bannerLabel.text = state.statusBanner.orEmpty()

      // Rebuild station selector items ONLY when list changes & popup is closed (prevents 15s tick collapse/jump)
      val stationItems = buildList {
        val added = mutableSetOf<String>()
        AirportCatalog.presets.forEach { p ->
          if (added.add(p.icao)) add("${p.icao} — ${p.localizedCity(lang)}")
        }
        state.favoriteIcaos.forEach { fav ->
          if (added.add(fav)) add(fav)
        }
        if (added.add(state.station.icao)) {
          add("${state.station.icao} — ${state.station.localizedCity(lang)}")
        }
      }
      val stationItemsKey = stationItems.joinToString("|") + "@${lang.code}"
      if (!stationCombo.isPopupVisible) {
        if (stationItemsKey != lastStationItemsKey) {
          lastStationItemsKey = stationItemsKey
          stationCombo.removeAllItems()
          stationItems.forEach { stationCombo.addItem(it) }
          lastSelectedStationIcao = null
        }
        val targetPrefix = state.station.icao
        val currentComboSel = stationCombo.selectedItem?.toString().orEmpty()
        if (lastSelectedStationIcao != targetPrefix || !currentComboSel.startsWith(targetPrefix)) {
          for (i in 0 until stationCombo.itemCount) {
            if (stationCombo.getItemAt(i).startsWith(targetPrefix)) {
              stationCombo.selectedIndex = i
              lastSelectedStationIcao = targetPrefix
              break
            }
          }
        }
      }

      favoriteButton.text = if (state.isCurrentStationFavorite) "★" else "☆"
      metarUtcLabel.text = "METAR ${w.observationTimeUtc}"
      metarUtcLabel.putClientProperty("preserveForeground", true)
      metarUtcLabel.foreground = pal.metarAmber
      if (lastSourceComboLang != lang && !sourceModeCombo.isPopupVisible) {
        lastSourceComboLang = lang
        sourceModeCombo.removeAllItems()
        DataSourceMode.entries.forEach { sourceModeCombo.addItem(it.localizedShortLabel(lang)) }
      }
      val modeIdx = state.serverConfig.resolvedMode().ordinal
      if (!sourceModeCombo.isPopupVisible && modeIdx in 0 until sourceModeCombo.itemCount && sourceModeCombo.selectedIndex != modeIdx) {
        sourceModeCombo.selectedIndex = modeIdx
      }
      title = LocalizationManager.pick(
        lang,
        "${AuthorBrand.APP_TITLE} — Авиационная метеостанция",
        "${AuthorBrand.APP_TITLE} — Aviation Weather Workstation",
        "${AuthorBrand.APP_TITLE} — Awiasiýa howa stansiýasy",
      )
      titleButton.toolTipText = LocalizationManager.pick(lang, "Выбор аэропорта и ввод METAR", "Airport selection & METAR input", "Aeroport saýlamak we METAR girizmek")
      favoriteButton.toolTipText = LocalizationManager.pick(lang, "Добавить/удалить из избранного", "Add / remove from favorites", "Saýlananlara goş / aýyr")
      sourceModeCombo.toolTipText = LocalizationManager.pick(
        lang,
        "Источник данных: ведомственный метеосервер и/или Интернет-сайты",
        "Data source: institutional weather server and/or Internet sites",
        "Maglumat çeşmesi: edara serweri we/ýa-da Internet",
      )
      autoRefreshBadgeButton.toolTipText = LocalizationManager.pick(
        lang,
        "Автообновление 60с / 5 / 15 / 30 мин (нажмите для настройки)",
        "Auto-refresh 60s / 5 / 15 / 30 min (click to configure)",
        "Awto-täzeleme 60s / 5 / 15 / 30 min (sazlamak üçin basyň)",
      )
      nightButton.toolTipText = LocalizationManager.pick(
        lang,
        "Выбор темы: Дневная / Тёмно-синяя / Ночная красная",
        "Select theme: Day / Night Dark Blue / Night Red",
        "Tema saýlaň: Gündizki / Goýy gök / Gijeki gyzyl",
      )
      searchField.toolTipText = LocalizationManager.pick(
        lang,
        "Введите 4-буквенный код ICAO (напр. UTAA, OMDB, KJFK) или название города",
        "Enter 4-letter ICAO code (e.g. UTAA, OMDB, KJFK) or city name",
        "4 harply ICAO kody (mys. UTAA, OMDB) ýa-da şäher adyny giriziň",
      )
      coordToggleBtn.toolTipText = LocalizationManager.pick(
        lang,
        "Ввести широту и долготу вручную для удалённых аэродромов",
        "Enter latitude & longitude manually for remote airfields",
        "Uzakdaky aerodromlar üçin koordinat girizmek",
      )
      recentSearchesClearBtn.toolTipText = LocalizationManager.pick(lang, "Очистить недавние запросы ICAO", "Clear recent ICAO searches", "Ýakyndaky ICAO gözlegleri arassala")
      qnhField.toolTipText = LocalizationManager.pick(lang, "Нажмите для смены единиц QNH (гПа ↔ дм)", "Click to toggle QNH units (hPa ↔ inHg)", "QNH birligini üýtgetmek üçin basyň")
      visField.toolTipText = LocalizationManager.pick(lang, "Нажмите для смены единиц видимости (м ↔ SM)", "Click to toggle visibility units (m ↔ SM)", "Görüş birligini üýtgetmek üçin basyň")
      cloudsField.toolTipText = LocalizationManager.pick(lang, "Нажмите для смены единиц облачности (м ↔ ft)", "Click to toggle cloud altitude units (m ↔ ft)", "Bulut birligini üýtgetmek üçin basyň")
      ceilingField.toolTipText = LocalizationManager.pick(lang, "Нажмите для смены единиц ВНГО (м ↔ ft)", "Click to toggle ceiling units (m ↔ ft)", "Aşaky araçäk birligini üýtgetmek üçin basyň")
      footerPanel.toolTipText = LocalizationManager.pick(lang, "Нажмите для открытия таблицы METAR или расшифровки", "Click to open METAR Table or Decoder", "METAR tablisasyny ýa-da dekoderi açmak üçin basyň")
      ownerFooterPanel.toolTipText = LocalizationManager.pick(lang, "О программе", "About", "Programma barada")

      autoRefreshBadgeButton.text = if (state.autoRefreshEnabled) {
        val intervalLbl = state.resolvedAutoRefreshInterval().localizedShortLabel(lang)
        "${LocalizationManager.pick(lang, "АВТО", "AUTO", "AWTO")} $intervalLbl"
      } else {
        LocalizationManager.pick(lang, "РУЧН.", "MANUAL", "ELKI")
      }
      refreshButton.text = if (state.isLoading) {
        LocalizationManager.pick(lang, "⟳ Загрузка…", "⟳ Loading…", "⟳ Ýüklenýär…")
      } else {
        LocalizationManager.pick(lang, "Обновить", "Refresh", "Täzele")
      }
      refreshButton.isEnabled = true
      nightButton.text = when (state.themeMode) {
        CockpitThemeMode.DAY -> LocalizationManager.pick(lang, "Тема: День", "Theme: Day", "Tema: Gündiz")
        CockpitThemeMode.NIGHT_DARK_BLUE -> LocalizationManager.pick(lang, "Тема: Синяя", "Theme: Blue", "Tema: Gök")
        CockpitThemeMode.NIGHT_RED -> LocalizationManager.pick(lang, "Тема: Красная", "Theme: Red", "Tema: Gyzyl")
      }
      langButton.text = lang.code.uppercase()

      val curUnitSys = UnitConverter.resolveUnitSystem(
        state.windUnit,
        state.pressureUnit,
        state.cloudAltitudeUnit,
        state.visibilityUnit,
      )
      unitSystemButton.text = when (curUnitSys) {
        UnitSystem.METRIC -> LocalizationManager.pick(lang, "Metric (Всё)", "Metric (All)", "Metrik (Ähli)")
        UnitSystem.IMPERIAL -> LocalizationManager.pick(lang, "Imperial (Всё)", "Imperial (All)", "Imperiýa (Ähli)")
        else -> LocalizationManager.pick(lang, "Ед.: Свои", "Units: Custom", "Birlik: Ýörite")
      }
      windUnitButton.text = state.windUnit.localizedLabel(lang)
      pressureUnitButton.text = state.pressureUnit.localizedLabel(lang)
      cloudUnitButton.text = "${LocalizationManager.pick(lang, "Обл", "Cloud", "Bul")}: ${state.cloudAltitudeUnit.localizedLabel(lang)}"
      visUnitButton.text = "${LocalizationManager.pick(lang, "Вид", "Vis", "Gör")}: ${state.visibilityUnit.localizedLabel(lang)}"
      myAirportsButton.text = LocalizationManager.pick(lang, "Мои", "My", "Aerodromlarym")
      compareButton.text = LocalizationManager.pick(lang, "Сравнение", "Compare", "Deňeşdir")
      mapButton.text = LocalizationManager.pick(lang, "Карта", "Map", "Karta")
      radarButton.text = LocalizationManager.pick(lang, "Радар", "Radar", "Radar")
      trendsButton.text = LocalizationManager.pick(lang, "Графики 24ч", "24h Charts", "24 sag grafik")
      flightOpsButton.text = LocalizationManager.pick(lang, "Инструменты и Конв.", "Tools & Converter", "Gurallar we Konw.")
      runwaysButton.text = LocalizationManager.pick(lang, "ВПП", "Runways", "Zolaklar")
      dualRoseButton.text = LocalizationManager.pick(lang, "ВПП Роза", "Dual Rose", "Zolak güli")
      crosswindButton.text = LocalizationManager.pick(lang, "Бок. ветер", "Crosswind", "Gapdal şemal")
      sigmetButton.text = if (state.activeSigmets.isNotEmpty()) "SIGMET (${state.activeSigmets.size})" else "SIGMET"
      decoderButton.text = LocalizationManager.pick(lang, "Декодер", "Decoder", "Dekoder")
      abbreviationsButton.text = LocalizationManager.pick(lang, "Сокр. METAR", "Abbr.", "Gysg. METAR")
      pressureConvButton.text = LocalizationManager.pick(lang, "Конвертер", "Converter", "Konwerter")
      tableButton.text = LocalizationManager.pick(lang, "Таблица", "Table", "Tablisa")
      shareButton.text = LocalizationManager.pick(lang, "Поделиться", "Share", "Paýlaş")
      exportButton.text = LocalizationManager.pick(lang, "Экспорт", "Export", "Eksport")
      alertsButton.text = if (state.unreadAlertCount > 0) {
        "${LocalizationManager.pick(lang, "Тревога", "Alerts", "Duýduryş")} (${state.unreadAlertCount})"
      } else {
        LocalizationManager.pick(lang, "Оповещ.", "Alerts", "Duýduryş")
      }
      presetsButton.text = if (state.savedPresets.isEmpty()) {
        LocalizationManager.pick(lang, "Профили", "Presets", "Profiller")
      } else {
        "${LocalizationManager.pick(lang, "Профили", "Presets", "Profiller")} (${state.savedPresets.size})"
      }
      logButton.text = LocalizationManager.pick(lang, "Лог", "Log", "Ýazgy")
      serverButton.text = LocalizationManager.pick(lang, "Сервер", "Server", "Serwer")
      searchPromptLabel.text = LocalizationManager.pick(lang, "ICAO / Поиск:", "ICAO / Search:", "ICAO / Gözleg:")
      searchSubmitBtn.text = LocalizationManager.pick(lang, "Найти METAR", "Fetch METAR", "METAR tap")
      if (!voiceHelper.isListening) {
        voiceSearchBtn.text = LocalizationManager.pick(lang, "🎙 Голос", "🎙 Voice", "🎙 Ses")
      }
      voiceSearchBtn.toolTipText = LocalizationManager.pick(
        lang,
        "Голосовой поиск аэродрома или команды (ICAO, фонетика НАТО, «Мары», «NOTAM»)",
        "Voice search for aerodrome or command (ICAO, NATO phonetic, city, \"open NOTAMs\")",
        "Aerodrom ýa-da buýruk üçin sesli gözleg (ICAO, NATO, şäher, «NOTAM»)",
      )
      coordLatLabel.text = LocalizationManager.pick(lang, "Широта (Lat):", "Latitude (Lat):", "Giňlik (Lat):")
      coordLonLabel.text = LocalizationManager.pick(lang, "Долгота (Lon):", "Longitude (Lon):", "Uzynlyk (Lon):")
      coordFetchBtn.text = LocalizationManager.pick(lang, "Загрузить по коорд.", "Fetch by Coords", "Koord. boýunça al")
      recentLabel.text = LocalizationManager.pick(lang, "🕒 Недавние:", "🕒 Recent:", "🕒 Ýakynda:")
      visLabelTitle.text = LocalizationManager.pick(lang, "Видимость:", "Visibility:", "Görüş:")
      cloudsLabelTitle.text = LocalizationManager.pick(lang, "Облачность:", "Clouds:", "Bulutlylyk:")
      ceilingLabelTitle.text = LocalizationManager.pick(lang, "ВНГО:", "Ceiling:", "Aşaky araçäk:")
      weatherLabelTitle.text = LocalizationManager.pick(lang, "Явления:", "Phenomena:", "Hadysalar:")
      tempLabelTitle.text = LocalizationManager.pick(lang, "Температура:", "Temperature:", "Temperatura:")
      dewLabelTitle.text = LocalizationManager.pick(lang, "Точка росы:", "Dew Point:", "Çyglylyk nokady:")
      sunLabelTitle.text = LocalizationManager.pick(lang, "Восх. / Зак. (UTC):", "Rise / Set (UTC):", "Doguş / Ýaşyş (UTC):")
      sourceLabelTitle.text = LocalizationManager.pick(lang, "Источник:", "Source:", "Çeşme:")
      leftHwLabel.text = LocalizationManager.pick(lang, "Встр./Попут.:", "Head/Tail:", "Garşy/Arka:")
      leftXwLabel.text = LocalizationManager.pick(lang, "Боковой:", "Crosswind:", "Gapdal:")
      rightHwLabel.text = LocalizationManager.pick(lang, "Встр./Попут.:", "Head/Tail:", "Garşy/Arka:")
      rightXwLabel.text = LocalizationManager.pick(lang, "Боковой:", "Crosswind:", "Gapdal:")
      ownerRightLabel.text = LocalizationManager.pick(
        lang,
        "QNH / QFE · METAR / TAF · О программе",
        "QNH / QFE · METAR / TAF · About",
        "QNH / QFE · METAR / TAF · Programma barada",
      )

      // Runway selector (memoized + guard popup)
      val runwayLabels = state.station.runways.map { "${it.primaryDesignator}/${it.reciprocalDesignator}" }
      val runwayItemsKey = runwayLabels.joinToString("|")
      if (!leftRunwayCombo.isPopupVisible) {
        if (runwayItemsKey != lastRunwayItemsKey) {
          lastRunwayItemsKey = runwayItemsKey
          leftRunwayCombo.removeAllItems()
          runwayLabels.forEach { leftRunwayCombo.addItem(it) }
          lastSelectedRunwayIdx = -1
        }
        if (state.selectedRunwayPairIndex in 0 until leftRunwayCombo.itemCount &&
          (lastSelectedRunwayIdx != state.selectedRunwayPairIndex || leftRunwayCombo.selectedIndex != state.selectedRunwayPairIndex)
        ) {
          leftRunwayCombo.selectedIndex = state.selectedRunwayPairIndex
          lastSelectedRunwayIdx = state.selectedRunwayPairIndex
        }
      }

      // Runway Panels
      updateRunwayPanel(
        header = leftRunwayHeader,
        windRose = leftWindRose,
        headwindField = leftHeadwindField,
        crosswindField = leftCrosswindField,
        rvrLabel = leftRvrValue,
        calc = state.primaryRunwayCalc,
        state = state,
      )
      updateRunwayPanel(
        header = rightRunwayHeader,
        windRose = rightWindRose,
        headwindField = rightHeadwindField,
        crosswindField = rightCrosswindField,
        rvrLabel = rightRvrValue,
        calc = state.reciprocalRunwayCalc,
        state = state,
      )
      val elevStr = UnitConverter.formatElevation(state.station.elevationMeters, state.cloudAltitudeUnit).let {
        if (lang != AppLanguage.RU) it.replace(" м", " m") else it
      }
      rightRunwaySpacer.text = "${state.station.icao} · $elevStr"
      rightRunwaySpacer.putClientProperty("preserveForeground", true)
      rightRunwaySpacer.foreground = pal.textSecondary

      // Top UTC Clock Header + Center Telemetry
      utcClockTitleLabel.text = LocalizationManager.pick(lang, "ВРЕМЯ UTC", "UTC TIME", "UTC WAGTY")
      utcClockTitleLabel.putClientProperty("preserveForeground", true)
      utcClockTitleLabel.foreground = pal.metarAmber
      localClockLabel.text = state.liveLocalClock
      localClockLabel.putClientProperty("preserveForeground", true)
      localClockLabel.foreground = pal.accentCyan
      val cat = AirportMapProjection.evaluateFlightCategory(w)
      val catColor = when (cat) {
        FlightCategory.VFR -> pal.headwindPositive
        FlightCategory.MVFR -> pal.metarAmber
        FlightCategory.IFR -> pal.tailwindNegative
        FlightCategory.UNKNOWN -> pal.textMuted
      }
      flightCatBadge.text = if (cat == FlightCategory.UNKNOWN) {
        LocalizationManager.pick(lang, "Н/Д", "N/A", "Ýok")
      } else {
        cat.code
      }
      flightCatBadge.background = Color(catColor.red, catColor.green, catColor.blue, 36)
      flightCatBadge.putClientProperty("preserveForeground", true)
      flightCatBadge.foreground = catColor
      flightCatBadge.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(catColor, 1),
        BorderFactory.createEmptyBorder(2, 8, 2, 8),
      )
      stationSubtitleLabel.text = "${state.station.icao} · ${state.station.localizedCity(lang)} · ${state.station.elevationMeters} ${if (lang == AppLanguage.RU) "м" else "m"}"
      stationSubtitleLabel.putClientProperty("preserveForeground", true)
      stationSubtitleLabel.foreground = pal.textPrimary
      metarObsBannerLabel.text = "METAR ${w.observationTimeUtc} UTC"
      metarObsBannerLabel.putClientProperty("preserveForeground", true)
      metarObsBannerLabel.foreground = pal.textSecondary

      val (visVal, visUnit) = UnitConverter.formatVisibility(w.visibilityMeters, w.isCavok, state.visibilityUnit)
      val visUnitDisp = if (lang != AppLanguage.RU && visUnit == "м") "m" else visUnit
      visField.text = when {
        w.isCavok -> if (state.visibilityUnit == VisibilityUnit.METERS) {
          "CAVOK (> 10 ${if (lang == AppLanguage.RU) "км" else "km"})"
        } else {
          "CAVOK (≥ 6 SM)"
        }
        visVal == "----" -> "--"
        else -> "$visVal $visUnitDisp"
      }
      cloudsField.font = Font("Consolas", Font.BOLD, 16)
      if (w.clouds.isEmpty()) {
        cloudsField.text = if (w.isCavok) LocalizationManager.pick(lang, "Нет значимой", "None sig.", "Möhim ýok") else "--"
        cloudsField.putClientProperty("preserveForeground", false)
        cloudsField.putClientProperty("preserveBorder", false)
      } else {
        cloudsField.text = w.clouds.joinToString(" · ") { c ->
          if (state.cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
            "${c.cover} ${UnitConverter.feetToMeters(c.baseFeet)}${if (lang == AppLanguage.RU) "м" else "m"}"
          } else {
            "${c.cover} ${c.baseFeet}ft"
          }
        }
        val hasSignificantLayers = w.clouds.any {
          it.cover == "BKN" || it.cover == "OVC" || it.cover == "VV" ||
            it.rawToken.contains("CB", ignoreCase = true) || it.rawToken.contains("TCU", ignoreCase = true)
        }
        cloudsField.putClientProperty("preserveForeground", true)
        cloudsField.putClientProperty("preserveBorder", true)
        cloudsField.foreground = if (hasSignificantLayers) pal.metarAmber else pal.textPrimary
        cloudsField.border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(if (hasSignificantLayers) pal.metarAmber else pal.borderStrong, 2),
          BorderFactory.createEmptyBorder(3, 6, 3, 6),
        )
      }
      val (ceilVal, ceilUnit) = UnitConverter.formatCeilingValueAndUnit(
        w.ceilingMeters,
        w.ceilingFeet,
        w.isCavok,
        state.cloudAltitudeUnit,
      )
      val ceilUnitDisp = if (lang != AppLanguage.RU && ceilUnit == "м") "m" else ceilUnit
      val ceilCodeSuffix = w.ceilingCode?.let { " ($it)" }.orEmpty()
      ceilingField.text = if (ceilVal == "---") "--" else "$ceilVal $ceilUnitDisp$ceilCodeSuffix"
      weatherField.text = w.weatherPhenomena
      tempField.text = w.temperatureC?.let { "$it °C" } ?: "--"
      dewField.text = w.dewPointC?.let { "$it °C" } ?: "--"
      qnhField.text = when (state.pressureUnit) {
        PressureUnit.HPA -> w.qnhHpa?.let { "$it ${PressureUnit.HPA.localizedLabel(lang)}" } ?: "--"
        PressureUnit.INHG -> w.qnhInHg?.let {
          val loc = if (lang == AppLanguage.RU) Locale.forLanguageTag("ru-RU") else Locale.US
          String.format(loc, "%.2f ${PressureUnit.INHG.localizedLabel(lang)}", it)
        } ?: "--"
      }
      qfeField.text = w.qfeMmHg?.let {
        val mmU = if (lang == AppLanguage.RU) "мм" else "mmHg"
        val hpaU = PressureUnit.HPA.localizedLabel(lang)
        "$it $mmU / ${w.qfeHpa ?: "--"} $hpaU"
      } ?: "--"
      val solarExtended = com.example.domain.SolarCalculator.calculateSunriseSunset(
        latitude = state.station.latitude,
        longitude = state.station.longitude,
        utcOffsetHours = state.station.utcOffsetHours,
        appendZuluSuffix = true,
      )
      sunField.text = if (solarExtended.daylightDurationFormatted != "--:--") {
        "${w.sunriseLocal} / ${w.sunsetLocal} (${solarExtended.daylightDurationFormatted})"
      } else {
        "${w.sunriseLocal} / ${w.sunsetLocal}"
      }
      sunField.toolTipText = LocalizationManager.pick(
        lang,
        "Восход: ${w.sunriseLocal} · Заход: ${w.sunsetLocal} · Световой день: ${solarExtended.daylightDurationFormatted} · Полдень: ${solarExtended.solarNoonLocal} · Сумерки: ${solarExtended.civilDawnLocal}–${solarExtended.civilDuskLocal}",
        "Sunrise: ${w.sunriseLocal} · Sunset: ${w.sunsetLocal} · Daylight: ${solarExtended.daylightDurationFormatted} · Solar noon: ${solarExtended.solarNoonLocal} · Civil tw.: ${solarExtended.civilDawnLocal}–${solarExtended.civilDuskLocal}",
        "Gün doguşy: ${w.sunriseLocal} · Gün ýaşyşy: ${w.sunsetLocal} · Gündiz: ${solarExtended.daylightDurationFormatted} · Günorta: ${solarExtended.solarNoonLocal} · Şapak: ${solarExtended.civilDawnLocal}–${solarExtended.civilDuskLocal}",
      )
      sourceField.text = w.sourceLabel

      // Full recursive contrast sync only on theme/language/view/banner transitions (not every 15s clock tick)
      val treeNeedsRefresh = lastAppliedPaletteMode != state.themeMode ||
        lastAppliedLang != lang ||
        lastTreeCenterView != currentCenterView ||
        lastTreeHasStatusBanner != !state.statusBanner.isNullOrBlank() ||
        lastTreeHasAlertBanner != (state.latestWeatherAlert != null) ||
        lastTreeHasCrosswindBanner != showXwBanner ||
        lastTreeHasSnowtamBanner != snowtamAlert.isAlert ||
        lastTreeCoordVisible != coordEntryPanel.isVisible
      if (treeNeedsRefresh) {
        DesktopThemeHelper.applyThemeTree(
          rootPanel,
          pal,
          skipComponents = setOf(leftWindRose, rightWindRose, windTrendPanel, mapPanel, radarPanel, trendsPanel, flightOpsPanel, comparisonPanel, notamDesktopSection),
        )
        rootPanel.background = pal.bezelSurface
        boardPanel.background = pal.bezelSurface
        boardScrollPane?.background = pal.bezelSurface
        boardScrollPane?.viewport?.background = pal.bezelSurface
        applyButtonTheme(state)
        lastAppliedPaletteMode = state.themeMode
        lastAppliedLang = lang
        lastTreeCenterView = currentCenterView
        lastTreeHasStatusBanner = !state.statusBanner.isNullOrBlank()
        lastTreeHasAlertBanner = (state.latestWeatherAlert != null)
        lastTreeHasCrosswindBanner = showXwBanner
        lastTreeHasSnowtamBanner = snowtamAlert.isAlert
        lastTreeCoordVisible = coordEntryPanel.isVisible
      } else {
        // Keep dynamic status styling fresh without touching unrelated controls
        favoriteButton.foreground = if (state.isCurrentStationFavorite) pal.metarAmber else pal.textMuted
        autoRefreshBadgeButton.foreground = if (state.autoRefreshEnabled) pal.accentCyan else pal.textMuted
        alertsButton.foreground = if (state.unreadAlertCount > 0) pal.tailwindNegative else pal.textPrimary
      }

      listOf(
        visField, cloudsField, ceilingField, weatherField,
        tempField, dewField, qnhField, qfeField, sunField, sourceField,
        leftHeadwindField, leftCrosswindField, rightHeadwindField, rightCrosswindField,
      ).forEach { tf ->
        tf.background = pal.fieldBackground
        if (tf.getClientProperty("preserveForeground") != true) {
          tf.foreground = pal.textPrimary
        }
        if (tf.getClientProperty("preserveBorder") != true) {
          tf.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(pal.border, 1),
            BorderFactory.createEmptyBorder(2, 6, 2, 6),
          )
        }
      }
      applyLabelTheme(centerPanel, pal)
      applyLabelTheme(boardPanel, pal)

      tafBadgeLabel.putClientProperty("preserveForeground", true)
      tafBadgeLabel.foreground = pal.accentCyan
      metarBadgeLabel.putClientProperty("preserveForeground", true)
      metarBadgeLabel.foreground = pal.metarAmber
      tafArea.text = w.rawTaf
      tafArea.foreground = pal.textPrimary
      metarArea.text = w.rawMetar
      metarArea.foreground = pal.textPrimary
      ownerLeftLabel.foreground = pal.textMuted
      ownerRightLabel.foreground = pal.textMuted

      if (currentCenterView == DesktopCenterView.MAP) {
        mapPanel.applyState(state)
      } else if (currentCenterView == DesktopCenterView.RADAR) {
        radarPanel.applyState(state)
      }
      trendsPanel.applyState(state)
      flightOpsPanel.applyState(state)
      notamDesktopSection.applyState(state)
      if (currentCenterView == DesktopCenterView.COMPARE) {
        comparisonPanel.applyState(state)
      }
    } finally {
      suppressingEvents = false
    }
  }

  private fun applyButtonTheme(state: DesktopUiState) {
    val pal = state.palette
    val standardButtons = listOf(
      titleButton, favoriteButton, autoRefreshBadgeButton, refreshButton, nightButton, langButton,
      unitSystemButton, windUnitButton, pressureUnitButton, cloudUnitButton, visUnitButton,
      myAirportsButton, compareButton, mapButton, radarButton, trendsButton, flightOpsButton,
      runwaysButton, dualRoseButton, crosswindButton, sigmetButton, decoderButton, abbreviationsButton, pressureConvButton,
      tableButton, shareButton, exportButton, alertsButton, logButton, presetsButton, serverButton,
      coordToggleBtn, coordFetchBtn, crosswindBannerCalcBtn, snowtamBannerBtn, briefingRunwaysBtn, briefingSigmetBtn, briefingOpsBtn,
      flightOpsGatewayBtn,
      searchClearBtn, voiceSearchBtn, recentSearchesClearBtn, alertBannerOpenBtn, alertBannerOkBtn, bannerOkBtn,
      myAirportsBackBtn, myAirportsOpenMapBtn, myAirportsToggleCurrentBtn, myAirportsAddFavBtn,
    )
    standardButtons.forEach { btn ->
      btn.putClientProperty("preserveForeground", false)
      DesktopThemeHelper.styleButton(
        btn = btn,
        pal = pal,
        padding = Insets(4, 8, 4, 8),
      )
    }
    favoriteButton.putClientProperty("preserveForeground", true)
    favoriteButton.foreground = if (state.isCurrentStationFavorite) pal.metarAmber else pal.textMuted
    autoRefreshBadgeButton.putClientProperty("preserveForeground", true)
    autoRefreshBadgeButton.foreground = if (state.autoRefreshEnabled) pal.accentCyan else pal.textMuted
    alertsButton.putClientProperty("preserveForeground", true)
    alertsButton.foreground = if (state.unreadAlertCount > 0) pal.tailwindNegative else pal.textPrimary
    if (state.activeSigmets.isNotEmpty()) {
      sigmetButton.putClientProperty("preserveForeground", true)
      sigmetButton.foreground = pal.tailwindNegative
      DesktopThemeHelper.styleButton(sigmetButton, pal, isActive = true, accentBorder = pal.tailwindNegative, padding = Insets(4, 8, 4, 8))
      briefingSigmetBtn.putClientProperty("preserveForeground", true)
      briefingSigmetBtn.foreground = pal.tailwindNegative
      DesktopThemeHelper.styleButton(briefingSigmetBtn, pal, isActive = true, accentBorder = pal.tailwindNegative, padding = Insets(4, 8, 4, 8))
    }

    if (currentCenterView == DesktopCenterView.MAP) {
      DesktopThemeHelper.styleButton(mapButton, pal, isActive = true, accentBorder = pal.metarAmber, padding = Insets(4, 8, 4, 8))
    }
    if (currentCenterView == DesktopCenterView.RADAR) {
      DesktopThemeHelper.styleButton(radarButton, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(4, 8, 4, 8))
    }
    if (currentCenterView == DesktopCenterView.TRENDS) {
      DesktopThemeHelper.styleButton(trendsButton, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(4, 8, 4, 8))
    }
    if (currentCenterView == DesktopCenterView.MY_AIRPORTS) {
      DesktopThemeHelper.styleButton(myAirportsButton, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(4, 8, 4, 8))
    }
    if (currentCenterView == DesktopCenterView.COMPARE) {
      DesktopThemeHelper.styleButton(compareButton, pal, isActive = true, accentBorder = pal.accentCyan, padding = Insets(4, 8, 4, 8))
    }
    DesktopThemeHelper.styleButton(
      btn = flightOpsButton,
      pal = pal,
      isActive = currentCenterView == DesktopCenterView.FLIGHT_OPS,
      accentBorder = pal.accentCyan,
      padding = Insets(4, 10, 4, 10),
    )
    DesktopThemeHelper.styleButton(
      btn = pressureConvButton,
      pal = pal,
      isActive = false,
      accentBorder = pal.metarAmber,
      padding = Insets(4, 10, 4, 10),
    )
    if (coordEntryPanel.isVisible) {
      coordToggleBtn.putClientProperty("preserveForeground", true)
      coordToggleBtn.foreground = pal.accentCyan
      DesktopThemeHelper.styleButton(coordToggleBtn, pal, isActive = true, padding = Insets(4, 8, 4, 8))
    }
    refreshButton.putClientProperty("preserveForeground", true)
    DesktopThemeHelper.styleAccentButton(
      btn = refreshButton,
      bg = pal.accentCyan,
      fg = Color.WHITE,
      padding = Insets(5, 12, 5, 12),
    )
    DesktopThemeHelper.styleAccentButton(
      btn = searchSubmitBtn,
      bg = pal.metarAmber,
      fg = Color.WHITE,
      padding = Insets(5, 12, 5, 12),
    )
    if (voiceHelper.isListening) {
      DesktopThemeHelper.styleAccentButton(
        btn = voiceSearchBtn,
        bg = pal.tailwindNegative,
        fg = Color.WHITE,
        padding = Insets(4, 10, 4, 10),
      )
    } else {
      DesktopThemeHelper.styleButton(
        btn = voiceSearchBtn,
        pal = pal,
        isActive = false,
        accentBorder = pal.accentCyan,
        padding = Insets(4, 10, 4, 10),
      )
    }
  }

  private fun updateRunwayPanel(
    header: JLabel,
    windRose: RunwayWindRosePanel,
    headwindField: JTextField,
    crosswindField: JTextField,
    rvrLabel: JLabel,
    calc: RunwayCalculation,
    state: DesktopUiState,
  ) {
    val pal = state.palette
    val lang = state.appLanguage
    val windUnitDisp = state.windUnit.localizedLabel(lang)
    header.text = "${LocalizationManager.pick(lang, "ВПП", "RWY", "UGZ")} ${calc.designator} (${String.format(Locale.US, "%03d°", calc.headingDeg)})"
    header.putClientProperty("preserveForeground", true)
    header.foreground = pal.textPrimary
    windRose.updateData(calc, state.weather.wind, state.windUnit, pal, state.metarFetchSeq, isEnglish = lang == AppLanguage.EN, language = lang)

    val headVal = UnitConverter.convertWindFromKnots(calc.headwindKt, state.windUnit)
    val crossVal = UnitConverter.convertWindFromKnots(calc.crosswindKt, state.windUnit)
    headwindField.text = String.format(Locale.US, "%.1f %s", headVal, windUnitDisp)

    val crosswindExceeded = state.alertConfig.isCrosswindExceeded(calc.crosswindKt, null)
    if (crosswindExceeded) {
      crosswindField.text = String.format(Locale.US, "⚠ %.1f %s", crossVal, windUnitDisp)
      crosswindField.putClientProperty("preserveForeground", true)
      crosswindField.putClientProperty("preserveBorder", true)
      crosswindField.foreground = pal.tailwindNegative
      crosswindField.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.tailwindNegative, 2),
        BorderFactory.createEmptyBorder(1, 5, 1, 5),
      )
    } else {
      crosswindField.text = String.format(Locale.US, "%.1f %s", crossVal, windUnitDisp)
      crosswindField.putClientProperty("preserveForeground", false)
      crosswindField.putClientProperty("preserveBorder", false)
      crosswindField.foreground = pal.textPrimary
      crosswindField.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.border, 1),
        BorderFactory.createEmptyBorder(2, 6, 2, 6),
      )
    }

    val (rvrVal, rvrUnit) = UnitConverter.formatRvrValueAndUnit(calc.rvrMeters, state.visibilityUnit)
    val rvrUnitDisp = if (lang != AppLanguage.RU && rvrUnit == "м") "m" else rvrUnit
    rvrLabel.text = "RVR: $rvrVal $rvrUnitDisp"
    rvrLabel.putClientProperty("preserveForeground", true)
    rvrLabel.foreground = pal.textSecondary

    (windRose.parent as? JPanel)?.apply {
      background = pal.panelSurface
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(2, 0, 0, 0, if (crosswindExceeded) pal.tailwindNegative else pal.accentCyan),
        BorderFactory.createLineBorder(if (crosswindExceeded) pal.tailwindNegative else pal.border, 1),
      )
    }
  }

  private fun applyLabelTheme(container: java.awt.Container, pal: DesktopPalette) {
    container.components.forEach { comp ->
      if (comp is JLabel &&
        comp !== localClockLabel &&
        comp !== metarUtcLabel &&
        comp !== bannerLabel &&
        comp !== flightCatBadge &&
        comp !== leftRunwayHeader &&
        comp !== rightRunwayHeader &&
        comp !== detectedLocationLabel
      ) {
        comp.foreground = pal.textSecondary
      } else if (comp is java.awt.Container && comp !== mapPanel && comp !== radarPanel && comp !== trendsPanel && comp !== flightOpsPanel && comp !== comparisonPanel) {
        applyLabelTheme(comp, pal)
      }
    }
  }

  private fun createReadonlyField(): JTextField = JTextField("--").apply {
    configureReadonlyBox(this)
  }

  private fun configureReadonlyBox(tf: JTextField) {
    tf.isEditable = false
    tf.horizontalAlignment = SwingConstants.CENTER
    tf.font = Font("Segoe UI", Font.BOLD, 15)
  }

  private fun showPresetsPopup() {
    val cur = controller.state
    val lang = cur.appLanguage
    val pair = cur.activeRunwayPair
    val menu = JPopupMenu()
    menu.add(
      JMenuItem(
        LocalizationManager.pick(
          lang,
          "+ Сохранить (${cur.station.icao} · ВПП ${pair.primaryDesignator}/${pair.reciprocalDesignator})",
          "+ Save (${cur.station.icao} · RWY ${pair.primaryDesignator}/${pair.reciprocalDesignator})",
          "+ Ýatda sakla (${cur.station.icao} · UGZ ${pair.primaryDesignator}/${pair.reciprocalDesignator})",
        ),
      ).apply {
        addActionListener { controller.saveCurrentSetup() }
      },
    )
    if (cur.savedPresets.isNotEmpty()) {
      menu.addSeparator()
      cur.savedPresets.forEach { preset ->
        menu.add(
          JMenuItem("★ ${preset.name}").apply {
            addActionListener { controller.applySavedPreset(preset.id) }
          },
        )
      }
    }
    menu.addSeparator()
    menu.add(
      JMenuItem(LocalizationManager.pick(lang, "Управление профилями…", "Manage presets…", "Profilleri dolandyr…")).apply {
        addActionListener { DesktopDialogs.showStationAndServerDialog(this@MeteoDesktopFrame, controller, initialTab = 0) }
      },
    )
    DesktopThemeHelper.stylePopupMenu(menu, cur.palette)
    menu.show(presetsButton, 0, presetsButton.height)
  }
}

class WindTrendSparklinePanel : JPanel() {
  private var trend: WindTrendSummary = WindTrendAnalyzer.analyze("UTAM", emptyList())
  private var windUnit: WindSpeedUnit = WindSpeedUnit.KT
  private var palette: DesktopPalette = DayDesktopPalette
  private var isEnglish: Boolean = false
  private var language: AppLanguage = AppLanguage.RU

  init {
    preferredSize = Dimension(240, 74)
    minimumSize = Dimension(180, 68)
    isOpaque = true
  }

  fun updateData(
    newTrend: WindTrendSummary,
    newUnit: WindSpeedUnit,
    newPalette: DesktopPalette,
    isEnglish: Boolean = false,
    language: AppLanguage = if (isEnglish) AppLanguage.EN else AppLanguage.RU,
  ) {
    trend = newTrend
    windUnit = newUnit
    palette = newPalette
    this.isEnglish = language == AppLanguage.EN
    this.language = language
    background = newPalette.fieldBackground
    border = BorderFactory.createLineBorder(newPalette.border, 1)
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
      if (w < 40 || h < 30) return

      val accent = when (trend.direction) {
        WindTrendDirection.INCREASING -> Color(0xE5, 0x39, 0x35)
        WindTrendDirection.DECREASING -> Color(0x2E, 0x7D, 0x32)
        WindTrendDirection.STEADY -> palette.metarAmber
        WindTrendDirection.INSUFFICIENT -> palette.textMuted
      }

      val windUnitLabel = windUnit.localizedLabel(language)

      val deltaPrefix = when {
        trend.deltaKt > 0 -> "+"
        trend.deltaKt < 0 -> "-"
        else -> ""
      }
      val deltaStr = UnitConverter.formatWindSpeedValue(abs(trend.deltaKt), windUnit)
      val dirLabel = trend.direction.localizedLabel(language)
      val badge = when (trend.direction) {
        WindTrendDirection.INSUFFICIENT -> "${trend.direction.arrow} $dirLabel"
        WindTrendDirection.STEADY -> "${trend.direction.arrow} $dirLabel"
        else -> "${trend.direction.arrow} $dirLabel $deltaPrefix$deltaStr $windUnitLabel"
      }

      g2.font = Font("Segoe UI", Font.BOLD, 11)
      g2.color = palette.textSecondary
      g2.drawString(LocalizationManager.pick(language, "Тренд ветра", "Wind Trend", "Şemal trendi"), 8, 15)

      val badgeFm = g2.fontMetrics
      val badgeW = badgeFm.stringWidth(badge)
      g2.color = accent
      g2.drawString(badge, (w - badgeW - 8).coerceAtLeast(90), 15)

      val minValStr = UnitConverter.formatWindSpeedValue(trend.minSpeedKt, windUnit)
      val maxValStr = UnitConverter.formatWindSpeedValue(trend.maxSpeedKt, windUnit)
      val obsUnit = LocalizationManager.pick(language, "зам.", "obs", "syn")
      val footer = when {
        trend.entries.isEmpty() -> LocalizationManager.pick(language, "Ожидание METAR", "Awaiting METAR", "METAR garaşylýar")
        trend.entries.size == 1 -> LocalizationManager.pick(
          language,
          "1 замер (${trend.entries.first().observationTimeUtc})",
          "1 obs (${trend.entries.first().observationTimeUtc})",
          "1 syn (${trend.entries.first().observationTimeUtc})",
        )
        else -> "$minValStr–$maxValStr $windUnitLabel · ${trend.entries.size} $obsUnit"
      }
      g2.font = Font("Segoe UI", Font.PLAIN, 10)
      g2.color = palette.textMuted
      g2.drawString(footer, 8, h - 5)

      val plotLeft = 10f
      val plotRight = (w - 10f).coerceAtLeast(plotLeft + 10f)
      val plotTop = 22f
      val plotBottom = (h - 18f).coerceAtLeast(plotTop + 10f)
      val plotW = plotRight - plotLeft
      val plotH = plotBottom - plotTop

      g2.color = Color(palette.border.red, palette.border.green, palette.border.blue, 120)
      g2.stroke = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 4f), 0f)
      val midY = (plotTop + plotBottom) / 2f
      g2.drawLine(plotLeft.toInt(), midY.toInt(), plotRight.toInt(), midY.toInt())

      val entries = trend.entries
      if (entries.isEmpty()) return

      val minSpeed = entries.minOf { it.speedKt }.toFloat()
      val maxSpeed = entries.maxOf { maxOf(it.speedKt, it.gustKt ?: it.speedKt) }.toFloat()
      val span = (maxSpeed - minSpeed).coerceAtLeast(2f)

      val xs = mutableListOf<Float>()
      val ys = mutableListOf<Float>()
      if (entries.size == 1) {
        xs.add(plotLeft)
        ys.add(midY)
        xs.add(plotRight)
        ys.add(midY)
      } else {
        entries.forEachIndexed { idx, entry ->
          val x = plotLeft + (idx.toFloat() / (entries.size - 1).toFloat()) * plotW
          val norm = ((entry.speedKt - minSpeed) / span).coerceIn(0f, 1f)
          val y = plotTop + plotH * (1f - norm)
          xs.add(x)
          ys.add(y)
        }
      }

      val fillPath = Path2D.Float().apply {
        moveTo(xs.first(), ys.first())
        for (i in 1 until xs.size) lineTo(xs[i], ys[i])
        lineTo(xs.last(), plotBottom)
        lineTo(xs.first(), plotBottom)
        closePath()
      }
      g2.paint = GradientPaint(
        0f,
        plotTop,
        Color(accent.red, accent.green, accent.blue, 70),
        0f,
        plotBottom,
        Color(accent.red, accent.green, accent.blue, 5),
      )
      g2.fill(fillPath)

      val strokePath = Path2D.Float().apply {
        moveTo(xs.first(), ys.first())
        for (i in 1 until xs.size) lineTo(xs[i], ys[i])
      }
      g2.color = accent
      g2.stroke = BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
      g2.draw(strokePath)

      if (entries.size >= 2) {
        for (i in xs.indices) {
          val r = if (i == xs.lastIndex) 4 else 2
          g2.color = if (i == xs.lastIndex) accent else palette.panelSurface
          g2.fillOval((xs[i] - r).toInt(), (ys[i] - r).toInt(), r * 2, r * 2)
          if (i != xs.lastIndex) {
            g2.color = accent
            g2.stroke = BasicStroke(1.2f)
            g2.drawOval((xs[i] - r).toInt(), (ys[i] - r).toInt(), r * 2, r * 2)
          }
        }
      } else {
        g2.color = accent
        g2.fillOval((xs.last() - 3).toInt(), (ys.last() - 3).toInt(), 6, 6)
      }
    } finally {
      g2.dispose()
    }
  }
}
