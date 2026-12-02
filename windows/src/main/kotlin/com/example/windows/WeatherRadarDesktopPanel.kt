package com.example.windows

import com.example.data.RadarPhenomenonLayer
import com.example.data.RadarSourceMode
import com.example.data.RadarTimelineSnapshot
import com.example.data.RadarWeatherGridPoint
import com.example.data.WeatherRadarRepository
import com.example.domain.AirportMapProjection
import com.example.domain.LocalizationManager
import com.example.domain.MapLayerStyle
import com.example.domain.MapRegionPreset
import com.example.domain.MapViewportCamera
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.PressureUnit
import com.example.model.SigmetAlert
import com.example.model.WindSpeedUnit
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Insets
import java.awt.LinearGradientPaint
import java.awt.Point
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.geom.Arc2D
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.io.File
import java.util.Locale
import java.util.Properties
import java.util.concurrent.Executors
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JSlider
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

class WeatherRadarDesktopPanel(
  private val onBackToBoard: () -> Unit,
  private val onSelectStationOnBoard: (String) -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private val radarRepo = WeatherRadarRepository()
  private val bgExecutor = Executors.newSingleThreadExecutor { r ->
    Thread(r, "MeteotabloRadarMeta").apply { isDaemon = true }
  }
  private val configFile = File(System.getProperty("user.home"), ".meteotablo/radar.properties")

  private var sourceMode: RadarSourceMode = RadarSourceMode.AUTO
  private var owmApiKey: String = ""
  private var activePhenomenon: RadarPhenomenonLayer = RadarPhenomenonLayer.ALL
  private var timeline: RadarTimelineSnapshot? = null
  private var phenomenaGrid: List<RadarWeatherGridPoint> = emptyList()
  private var selectedFrameIndex: Int = 0
  private var sweepAngleDeg: Float = 38f
  private var isPlaying: Boolean = false
  private var isLoading: Boolean = false
  private var errorMessage: String? = null
  private var activeLayerStyle: MapLayerStyle = MapLayerStyle.CARTO_DARK
  private var layerManuallyChosen: Boolean = false
  private var currentState: DesktopUiState? = null

  private val topBar = JPanel(BorderLayout(8, 4))
  private val filterBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 5, 3))
  private val filterButtons = linkedMapOf<RadarPhenomenonLayer, JButton>()
  private val layerButtons = linkedMapOf<MapLayerStyle, JButton>()
  private val backBtn = JButton("← На табло")
  private val titleLbl = JLabel("Метеорадар (осадки, ИК облака, ветер, грозы, давление)")
  private val apiSourceBtn = JButton("Источник / API")
  private val centerAirportBtn = JButton("Центр")
  private val refreshBtn = JButton("↻ Обновить")
  private val statusLbl = JLabel("Загрузка кадров радара…")

  private val canvas = RadarMapCanvas { icao -> onSelectStationOnBoard(icao) }
  private val zoomInBtn = JButton("+")
  private val zoomOutBtn = JButton("−")
  private val controlsBar = JPanel(BorderLayout(8, 4))
  private val playBtn = JButton("▶ Старт")
  private val frameSlider = JSlider(0, 0, 0)
  private val frameTimeLbl = JLabel("--:--Z")

  private val animTimer = Timer(680) {
    val frames = timeline?.frames ?: return@Timer
    if (frames.isEmpty()) return@Timer
    selectedFrameIndex = (selectedFrameIndex + 1) % frames.size
    sweepAngleDeg = (sweepAngleDeg + 32f) % 360f
    updateTimelineUi()
  }

  init {
    loadSavedRadarSettings()
    border = BorderFactory.createEmptyBorder(4, 4, 4, 4)

    val leftHdr = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      titleLbl.font = Font("Segoe UI", Font.BOLD, 14)
      add(backBtn)
      add(titleLbl)
    }
    val rightHdr = JPanel(WrapFlowLayout(FlowLayout.RIGHT, 4, 2)).apply {
      isOpaque = false
      add(apiSourceBtn)
      MapLayerStyle.entries.forEach { style ->
        val btn = JButton(style.label).apply {
          font = Font("Segoe UI", Font.BOLD, 11)
          addActionListener {
            activeLayerStyle = style
            layerManuallyChosen = true
            saveRadarSettings()
            refreshUi()
          }
        }
        layerButtons[style] = btn
        add(btn)
      }
      add(centerAirportBtn)
      add(refreshBtn)
    }
    topBar.border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    topBar.add(leftHdr, BorderLayout.WEST)
    topBar.add(rightHdr, BorderLayout.CENTER)

    RadarPhenomenonLayer.entries.forEach { layer ->
      val btn = JButton(layer.labelRu).apply {
        font = Font("Segoe UI", Font.BOLD, 11)
        addActionListener {
          activePhenomenon = layer
          updateTimelineUi()
          refreshUi()
        }
      }
      filterButtons[layer] = btn
      filterBar.add(btn)
    }

    val northStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(topBar)
      add(filterBar)
    }

    statusLbl.font = Font("Segoe UI", Font.PLAIN, 11)
    statusLbl.border = BorderFactory.createEmptyBorder(2, 6, 2, 6)

    val zoomControls = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 4)).apply {
      isOpaque = false
      zoomInBtn.font = Font("Segoe UI", Font.BOLD, 13)
      zoomOutBtn.font = Font("Segoe UI", Font.BOLD, 13)
      zoomInBtn.addActionListener { canvas.adjustZoom(0.7) }
      zoomOutBtn.addActionListener { canvas.adjustZoom(-0.7) }
      add(zoomInBtn)
      add(zoomOutBtn)
    }
    canvas.layout = BorderLayout()
    canvas.add(zoomControls, BorderLayout.NORTH)
    canvas.preferredSize = Dimension(680, 440)

    frameTimeLbl.font = Font("Consolas", Font.BOLD, 13)
    frameSlider.isOpaque = false
    controlsBar.border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    controlsBar.add(playBtn, BorderLayout.WEST)
    controlsBar.add(frameSlider, BorderLayout.CENTER)
    controlsBar.add(frameTimeLbl, BorderLayout.EAST)

    val southPanel = JPanel(BorderLayout(4, 4)).apply {
      isOpaque = false
      add(controlsBar, BorderLayout.CENTER)
      add(statusLbl, BorderLayout.SOUTH)
    }

    add(northStack, BorderLayout.NORTH)
    add(canvas, BorderLayout.CENTER)
    add(southPanel, BorderLayout.SOUTH)

    wireActions()
  }

  private fun activeLang(): AppLanguage = currentState?.appLanguage ?: AppLanguage.RU

  private fun loadSavedRadarSettings() {
    runCatching {
      if (configFile.exists()) {
        val props = Properties()
        configFile.inputStream().use { props.load(it) }
        sourceMode = RadarSourceMode.fromId(props.getProperty("radar_source"))
        owmApiKey = props.getProperty("owm_api_key", "").orEmpty().trim()
        val savedLayer = props.getProperty("radar_layer", "").orEmpty().trim()
        if (savedLayer.isNotBlank()) {
          MapLayerStyle.entries.firstOrNull { it.id == savedLayer }?.let {
            activeLayerStyle = it
            layerManuallyChosen = true
          }
        }
      }
    }
  }

  private fun saveRadarSettings() {
    runCatching {
      configFile.parentFile?.mkdirs()
      val props = Properties().apply {
        setProperty("radar_source", sourceMode.id)
        setProperty("owm_api_key", owmApiKey)
        if (layerManuallyChosen) {
          setProperty("radar_layer", activeLayerStyle.id)
        }
      }
      configFile.outputStream().use { props.store(it, "Meteotablo Radar Settings") }
    }
  }

  private fun wireActions() {
    backBtn.addActionListener {
      setPlaying(false)
      onBackToBoard()
    }
    apiSourceBtn.addActionListener { showSourceAndApiDialog() }
    refreshBtn.addActionListener { loadTimeline() }
    centerAirportBtn.addActionListener {
      currentState?.station?.let {
        canvas.centerOn(it)
        loadTimeline()
      }
    }
    playBtn.addActionListener { setPlaying(!isPlaying) }
    frameSlider.addChangeListener {
      val idx = frameSlider.value
      val frames = timeline?.frames.orEmpty()
      if (idx in frames.indices && idx != selectedFrameIndex) {
        selectedFrameIndex = idx
        sweepAngleDeg = (idx * 34f + 24f) % 360f
        updateTimelineUi()
      }
    }
  }

  private fun showSourceAndApiDialog() {
    val owner = SwingUtilities.getWindowAncestor(this)
    val pal = currentState?.palette ?: NightDesktopPalette
    val lang = activeLang()
    val dialog = JDialog(
      owner,
      LocalizationManager.pick(
        lang,
        "Источник метеорадара и API",
        "Weather Radar Source & API",
        "Howa radarynyň çeşmesi we API",
      ),
    )
    dialog.isModal = true
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    DesktopDialogs.fitDialogToScreen(dialog, this, 580, 340)

    val root = JPanel(BorderLayout(10, 10)).apply {
      border = BorderFactory.createEmptyBorder(12, 14, 12, 14)
    }
    val infoLbl = JLabel().apply {
      putClientProperty(
        "htmlBody",
        LocalizationManager.pick(
          lang,
          "<b>API-ключ НЕ требуется</b> для режимов «Авто», «RainViewer (до Z7)», «LibreWXR» и «NASA GIBS» + явления Open-Meteo (ветер, грозы/⚡, облака, давление).<br/>Опциональный бесплатный ключ OpenWeatherMap: <i>openweathermap.org/api</i>.",
          "<b>NO API key required</b> for Auto, RainViewer (to Z7), LibreWXR & NASA GIBS + Open-Meteo weather phenomena (wind, storms/⚡, clouds, pressure).<br/>Optional free OpenWeatherMap key: <i>openweathermap.org/api</i>.",
          "Awto, RainViewer (Z7 çenli), LibreWXR we NASA GIBS + Open-Meteo hadysalary (şemal, ýyldyrym/⚡, bulut, basyş) üçin <b>API açar gerek DÄL</b>.<br/>Islege görä mugt OpenWeatherMap açary: <i>openweathermap.org/api</i>.",
        ),
      )
    }
    val form = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
    }
    val sourceCombo = JComboBox(RadarSourceMode.entries.map { it.localizedFullLabel(lang) }.toTypedArray()).apply {
      selectedIndex = sourceMode.ordinal
    }
    val keyField = JTextField(owmApiKey, 32)
    form.add(JLabel(LocalizationManager.pick(lang, "Источник радиолокации:", "Radar source:", "Radar çeşmesi:")))
    form.add(sourceCombo)
    form.add(
      JLabel(
        LocalizationManager.pick(
          lang,
          "OpenWeatherMap API Key (только для режима OpenWeatherMap):",
          "OpenWeatherMap API Key (OWM mode only):",
          "OpenWeatherMap API Key (diňe OWM tertibinde):",
        ),
      ),
    )
    form.add(keyField)

    val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0)).apply {
      val saveBtn = JButton(LocalizationManager.pick(lang, "Применить", "Apply", "Ulan")).apply {
        putClientProperty("accentStyled", true)
        addActionListener {
          sourceMode = RadarSourceMode.entries[sourceCombo.selectedIndex.coerceIn(0, RadarSourceMode.entries.lastIndex)]
          owmApiKey = keyField.text.trim()
          saveRadarSettings()
          dialog.dispose()
          loadTimeline()
        }
      }
      val cancelBtn = JButton(LocalizationManager.pick(lang, "Закрыть", "Close", "Ýapmak")).apply {
        addActionListener { dialog.dispose() }
      }
      add(cancelBtn)
      add(saveBtn)
    }

    root.add(infoLbl, BorderLayout.NORTH)
    root.add(form, BorderLayout.CENTER)
    root.add(buttons, BorderLayout.SOUTH)
    dialog.contentPane = root
    DesktopThemeHelper.applyThemeTree(dialog, pal)
    dialog.isVisible = true
  }

  private fun setPlaying(play: Boolean) {
    isPlaying = play
    if (play) {
      if (!animTimer.isRunning) animTimer.start()
    } else {
      if (animTimer.isRunning) animTimer.stop()
    }
    val lang = activeLang()
    playBtn.text = if (isPlaying) {
      LocalizationManager.pick(lang, "❚❚ Пауза", "❚❚ Pause", "❚❚ Sägin")
    } else {
      LocalizationManager.pick(lang, "▶ Старт", "▶ Play", "▶ Başla")
    }
  }

  fun onShown(state: DesktopUiState) {
    applyState(state)
    if (timeline == null && !isLoading) {
      loadTimeline()
    }
  }

  fun loadTimeline() {
    if (isLoading) return
    isLoading = true
    errorMessage = null
    refreshUi()
    val targetSource = sourceMode
    val targetKey = owmApiKey
    val targetLang = activeLang()
    val targetStations = currentState?.let { listOf(it.station) + it.mapStations }?.distinctBy { it.icao }.orEmpty()
    val cam = canvas.currentCamera()
    val dynamicSpanDeg = (12.5 - cam.zoom).coerceIn(2.6, 11.0)
    bgExecutor.submit {
      val (res, gridRes) = kotlinx.coroutines.runBlocking {
        val tRes = radarRepo.fetchLatestTimeline(preferredSource = targetSource, owmApiKey = targetKey, language = targetLang)
        val gRes = radarRepo.fetchRegionalPhenomenaGrid(
          stations = targetStations,
          centerLat = currentState?.station?.latitude ?: cam.centerLat,
          centerLon = currentState?.station?.longitude ?: cam.centerLon,
          spanDeg = dynamicSpanDeg,
        )
        tRes to gRes
      }
      SwingUtilities.invokeLater {
        isLoading = false
        gridRes.onSuccess { pts ->
          if (pts.isNotEmpty()) phenomenaGrid = pts
        }
        res.onSuccess { snap ->
          timeline = snap
          selectedFrameIndex = (snap.frames.lastIndex).coerceAtLeast(0)
          errorMessage = null
        }.onFailure { err ->
          errorMessage = err.message ?: LocalizationManager.pick(
            activeLang(),
            "Ошибка загрузки данных радара",
            "Radar fetch error",
            "Radar maglumatyny ýüklemekde säwlik",
          )
        }
        updateTimelineUi()
        refreshUi()
      }
    }
  }

  fun applyState(state: DesktopUiState) {
    currentState = state
    if (!layerManuallyChosen) {
      activeLayerStyle = if (state.isNightMode) MapLayerStyle.CARTO_DARK else MapLayerStyle.CARTO_VOYAGER
    }
    refreshUi()
  }

  private fun activeIrFrame(frames: List<com.example.data.RadarFrame>): com.example.data.RadarFrame? {
    val irFrames = timeline?.infraredFrames.orEmpty()
    if (irFrames.isEmpty()) return null
    val irIdx = if (frames.size <= 1) irFrames.lastIndex else (selectedFrameIndex * irFrames.size / frames.size.coerceAtLeast(1)).coerceIn(0, irFrames.lastIndex)
    return irFrames.getOrNull(irIdx)
  }

  private fun updateTimelineUi() {
    val frames = timeline?.frames.orEmpty()
    val maxIdx = (frames.lastIndex).coerceAtLeast(0)
    if (frameSlider.maximum != maxIdx) {
      frameSlider.maximum = maxIdx
    }
    if (frameSlider.value != selectedFrameIndex.coerceIn(0, maxIdx)) {
      frameSlider.value = selectedFrameIndex.coerceIn(0, maxIdx)
    }
    val curFrame = frames.getOrNull(selectedFrameIndex)
    frameTimeLbl.text = curFrame?.timeUtcLabel ?: "--:--Z"
    canvas.updateFrames(
      frame = curFrame,
      irFrame = activeIrFrame(frames),
      phenomena = phenomenaGrid,
      phenomenonFilter = activePhenomenon,
      sweepAngleDeg = sweepAngleDeg,
    )
  }

  private fun refreshUi() {
    val state = currentState ?: return
    val pal = state.palette
    val lang = state.appLanguage
    background = pal.bezelSurface
    topBar.background = pal.panelSurface
    topBar.border = BorderFactory.createLineBorder(pal.border, 1)
    filterBar.background = pal.panelSurface
    filterBar.border = BorderFactory.createLineBorder(pal.border, 1)
    controlsBar.background = pal.panelSurface
    controlsBar.border = BorderFactory.createLineBorder(pal.border, 1)

    backBtn.text = LocalizationManager.pick(lang, "← На табло", "← Board", "← Tablo")
    titleLbl.text = LocalizationManager.pick(
      lang,
      "Метеорадар · ${state.station.icao}",
      "Weather Radar · ${state.station.icao}",
      "Howa radary · ${state.station.icao}",
    )
    apiSourceBtn.text = "${LocalizationManager.pick(lang, "Источник", "Source", "Çeşme")}: ${sourceMode.localizedShortLabel(lang)}"
    refreshBtn.text = if (isLoading) {
      LocalizationManager.pick(lang, "Загрузка…", "Loading…", "Ýüklenýär…")
    } else {
      LocalizationManager.pick(lang, "↻ Обновить", "↻ Refresh", "↻ Täzele")
    }
    refreshBtn.isEnabled = !isLoading
    centerAirportBtn.text = "${LocalizationManager.pick(lang, "Центр", "Center", "Merkez")} ${state.station.icao}"
    playBtn.text = if (isPlaying) {
      LocalizationManager.pick(lang, "❚❚ Пауза", "❚❚ Pause", "❚❚ Sägin")
    } else {
      LocalizationManager.pick(lang, "▶ Старт", "▶ Play", "▶ Başla")
    }

    val frames = timeline?.frames.orEmpty()
    val curFrame = frames.getOrNull(selectedFrameIndex)
    val srcName = timeline?.sourceLabel ?: sourceMode.localizedShortLabel(lang)
    val notice = timeline?.fallbackNotice
    val frameWord = LocalizationManager.pick(lang, "Кадр", "Frame", "Kadr")
    val gridWord = LocalizationManager.pick(lang, "Точек явлений", "Grid", "Nokat sany")
    statusLbl.text = when {
      errorMessage != null -> "⚠ $errorMessage"
      isLoading -> LocalizationManager.pick(
        lang,
        "Обновление снимков радара и явлений…",
        "Refreshing radar & phenomena grid…",
        "Radar we howa hadysalary täzelenýär…",
      )
      !notice.isNullOrBlank() && curFrame != null -> "$notice · $frameWord ${selectedFrameIndex + 1}/${frames.size} (${curFrame.timeUtcLabel})"
      curFrame != null -> "$frameWord ${selectedFrameIndex + 1}/${frames.size} · $srcName (${curFrame.timeUtcLabel}) · $gridWord: ${phenomenaGrid.size}"
      else -> LocalizationManager.pick(
        lang,
        "Нажмите «Обновить» для загрузки карты явлений",
        "Click Refresh to load weather radar & phenomena",
        "Howa radaryny ýüklemek üçin «Täzele» basyň",
      )
    }

    canvas.updateData(
      stations = state.mapStations,
      activeStation = state.station,
      frame = curFrame,
      irFrame = activeIrFrame(frames),
      phenomena = phenomenaGrid,
      activeSigmets = state.activeSigmets,
      phenomenonFilter = activePhenomenon,
      windUnit = state.windUnit,
      pressureUnit = state.pressureUnit,
      layerStyle = activeLayerStyle,
      appLanguage = lang,
      palette = pal,
      sweepAngleDeg = sweepAngleDeg,
    )
    DesktopThemeHelper.applyThemeTree(this, pal, skipComponents = setOf(canvas))
    DesktopThemeHelper.styleButton(zoomInBtn, pal, padding = Insets(4, 10, 4, 10))
    DesktopThemeHelper.styleButton(zoomOutBtn, pal, padding = Insets(4, 10, 4, 10))
    background = pal.bezelSurface

    layerButtons.forEach { (style, btn) ->
      val selected = style == activeLayerStyle
      btn.text = style.localizedLabel(lang)
      btn.putClientProperty("preserveForeground", selected)
      if (selected) btn.foreground = pal.metarAmber
      DesktopThemeHelper.styleButton(
        btn = btn,
        pal = pal,
        isActive = selected,
        accentBorder = if (selected) pal.metarAmber else null,
        padding = Insets(3, 8, 3, 8),
      )
    }

    filterButtons.forEach { (layer, btn) ->
      val selected = layer == activePhenomenon
      val label = layer.localizedLabel(lang)
      val suffix = if (layer == RadarPhenomenonLayer.SIGMET && state.activeSigmets.isNotEmpty()) " (${state.activeSigmets.size})" else ""
      btn.text = "$label$suffix"
      btn.putClientProperty("preserveForeground", selected)
      if (selected) btn.foreground = pal.metarAmber
      DesktopThemeHelper.styleButton(
        btn = btn,
        pal = pal,
        isActive = selected,
        accentBorder = if (selected) pal.metarAmber else null,
        padding = Insets(3, 8, 3, 8),
      )
    }

    statusLbl.foreground = when {
      errorMessage != null -> pal.tailwindNegative
      !notice.isNullOrBlank() -> pal.metarAmber
      else -> pal.textSecondary
    }
    frameTimeLbl.foreground = pal.metarAmber
  }

  private inner class RadarMapCanvas(
    private val onSelectPin: (String) -> Unit,
  ) : JPanel() {

    private var stations: List<AirportStation> = emptyList()
    private var activeStation: AirportStation? = null
    private var frame: com.example.data.RadarFrame? = null
    private var irFrame: com.example.data.RadarFrame? = null
    private var phenomena: List<RadarWeatherGridPoint> = emptyList()
    private var activeSigmets: List<SigmetAlert> = emptyList()
    private var phenomenonFilter: RadarPhenomenonLayer = RadarPhenomenonLayer.ALL
    private var windUnit: WindSpeedUnit = WindSpeedUnit.KT
    private var pressureUnit: PressureUnit = PressureUnit.HPA
    private var layerStyle: MapLayerStyle = MapLayerStyle.CARTO_DARK
    private var appLanguage: AppLanguage = AppLanguage.RU
    private var palette: DesktopPalette = NightDesktopPalette
    private var sweepAngleDeg: Float = 38f
    private var camera: MapViewportCamera = MapViewportCamera(centerLat = 39.0, centerLon = 58.0, zoom = 5.0)
    private var cameraInitialized = false
    private var lastDrag: Point? = null
    private val pinHits = mutableListOf<Pair<String, Rectangle>>()

    init {
      isOpaque = true
      cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
      addMouseListener(object : MouseAdapter() {
        override fun mousePressed(e: MouseEvent) {
          lastDrag = e.point
        }
        override fun mouseReleased(e: MouseEvent) {
          lastDrag = null
        }
        override fun mouseClicked(e: MouseEvent) {
          val hit = pinHits.lastOrNull { (_, r) -> r.contains(e.point) }
          if (hit != null) onSelectPin(hit.first)
        }
      })
      addMouseMotionListener(object : MouseAdapter() {
        override fun mouseDragged(e: MouseEvent) {
          val prev = lastDrag ?: e.point
          val dx = (e.x - prev.x).toFloat()
          val dy = (e.y - prev.y).toFloat()
          lastDrag = e.point
          if (abs(dx) > 0.5f || abs(dy) > 0.5f) {
            camera = AirportMapProjection.panCamera(camera, dx, dy)
            repaint()
          }
        }
      })
      addMouseWheelListener { e: MouseWheelEvent ->
        adjustZoom(-e.preciseWheelRotation * 0.45)
      }
    }

    fun currentCamera(): MapViewportCamera = camera

    fun adjustZoom(delta: Double) {
      camera = camera.copy(zoom = (camera.zoom + delta).coerceIn(2.0, 10.0))
      repaint()
    }

    fun centerOn(station: AirportStation) {
      camera = MapViewportCamera(centerLat = station.latitude, centerLon = station.longitude, zoom = 6.2)
      cameraInitialized = true
      repaint()
    }

    fun updateFrames(
      frame: com.example.data.RadarFrame?,
      irFrame: com.example.data.RadarFrame?,
      phenomena: List<RadarWeatherGridPoint>,
      phenomenonFilter: RadarPhenomenonLayer,
      sweepAngleDeg: Float,
    ) {
      this.frame = frame
      this.irFrame = irFrame
      this.phenomena = phenomena
      this.phenomenonFilter = phenomenonFilter
      this.sweepAngleDeg = sweepAngleDeg
      repaint()
    }

    fun updateData(
      stations: List<AirportStation>,
      activeStation: AirportStation,
      frame: com.example.data.RadarFrame?,
      irFrame: com.example.data.RadarFrame?,
      phenomena: List<RadarWeatherGridPoint>,
      activeSigmets: List<SigmetAlert>,
      phenomenonFilter: RadarPhenomenonLayer,
      windUnit: WindSpeedUnit,
      pressureUnit: PressureUnit,
      layerStyle: MapLayerStyle,
      appLanguage: AppLanguage,
      palette: DesktopPalette,
      sweepAngleDeg: Float,
    ) {
      this.stations = stations
      this.activeStation = activeStation
      this.frame = frame
      this.irFrame = irFrame
      this.phenomena = phenomena
      this.activeSigmets = activeSigmets
      this.phenomenonFilter = phenomenonFilter
      this.windUnit = windUnit
      this.pressureUnit = pressureUnit
      this.layerStyle = layerStyle
      this.appLanguage = appLanguage
      this.palette = palette
      this.sweepAngleDeg = sweepAngleDeg
      repaint()
    }

    override fun paintComponent(g: Graphics) {
      super.paintComponent(g)
      val g2 = g.create() as Graphics2D
      try {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w < 8f || h < 8f) return

        if (!cameraInitialized) {
          val st = activeStation
          camera = if (st != null) {
            MapViewportCamera(centerLat = st.latitude, centerLon = st.longitude, zoom = 5.4)
          } else {
            AirportMapProjection.cameraForRegion(MapRegionPreset.TURKMENISTAN, stations, w, h)
          }
          cameraInitialized = true
        }

        val showPrecip = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.PRECIPITATION
        val showClouds = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.CLOUDS_IR
        val showWind = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.WIND
        val showStorms = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.STORMS
        val showPressureTemp = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.PRESSURE_TEMP
        val showSigmet = phenomenonFilter == RadarPhenomenonLayer.ALL || phenomenonFilter == RadarPhenomenonLayer.SIGMET

        val isDark = layerStyle == MapLayerStyle.CARTO_DARK || layerStyle == MapLayerStyle.ESRI_SATELLITE
        g2.color = when (layerStyle) {
          MapLayerStyle.ESRI_SATELLITE -> Color(0x09, 0x13, 0x1E)
          MapLayerStyle.CARTO_DARK -> Color(0x0D, 0x15, 0x20)
          else -> Color(0xEC, 0xEF, 0xEA)
        }
        g2.fillRect(0, 0, width, height)

        AirportMapProjection.waterPolygons.forEach { poly ->
          if (poly.points.size >= 3) {
            val path = Path2D.Float()
            poly.points.forEachIndexed { idx, (lat, lon) ->
              val p = AirportMapProjection.projectMercator(lat, lon, camera, w, h)
              if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.closePath()
            g2.color = if (isDark) Color(0x13, 0x24, 0x38) else Color(0xBF, 0xD9, 0xEE)
            g2.fill(path)
          }
        }

        val tiles = AirportMapProjection.visibleTiles(camera, w, h)
        val radarHost = timeline?.host ?: "https://tilecache.rainviewer.com"
        val owmExtraLayer = when {
          sourceMode == RadarSourceMode.OPENWEATHER && phenomenonFilter == RadarPhenomenonLayer.WIND -> "wind_new"
          sourceMode == RadarSourceMode.OPENWEATHER && phenomenonFilter == RadarPhenomenonLayer.PRESSURE_TEMP -> "pressure_new"
          else -> null
        }

        tiles.forEach { tile ->
          val baseImg = DesktopMapTileCache.getOrFetch(layerStyle, tile.z, tile.x, tile.y) { repaint() }
          val dx = tile.drawX.toInt()
          val dy = tile.drawY.toInt()
          val sizePx = kotlin.math.ceil(tile.tileSizePx.toDouble()).toInt() + 1
          if (baseImg != null) {
            g2.drawImage(baseImg, dx, dy, sizePx, sizePx, null)
          }

          val cloudFrame = if (showClouds) irFrame else null
          if (cloudFrame != null) {
            val irReq = cloudFrame.resolveTileRequest(radarHost, tile.z, tile.x, tile.y, owmApiKey)
            val irImg = DesktopMapTileCache.getOrFetchUrl(irReq.cacheKey, irReq.url) { repaint() }
            if (irImg != null) {
              val srcW = (irImg.width / irReq.subGridSize).coerceAtLeast(1)
              val srcH = (irImg.height / irReq.subGridSize).coerceAtLeast(1)
              val sx1 = (irReq.subCol * srcW).coerceIn(0, (irImg.width - srcW).coerceAtLeast(0))
              val sy1 = (irReq.subRow * srcH).coerceIn(0, (irImg.height - srcH).coerceAtLeast(0))
              val prevComp = g2.composite
              g2.composite = AlphaComposite.getInstance(
                AlphaComposite.SRC_OVER,
                if (phenomenonFilter == RadarPhenomenonLayer.CLOUDS_IR) 0.70f else 0.45f,
              )
              g2.drawImage(irImg, dx, dy, dx + sizePx, dy + sizePx, sx1, sy1, sx1 + srcW, sy1 + srcH, null)
              g2.composite = prevComp
            }
          }

          val radarFrame = if (showPrecip || owmExtraLayer != null) frame else null
          if (radarFrame != null) {
            val req = radarFrame.resolveTileRequest(radarHost, tile.z, tile.x, tile.y, owmApiKey, owmExtraLayer)
            val radarImg = DesktopMapTileCache.getOrFetchUrl(req.cacheKey, req.url) { repaint() }
            if (radarImg != null) {
              val srcW = (radarImg.width / req.subGridSize).coerceAtLeast(1)
              val srcH = (radarImg.height / req.subGridSize).coerceAtLeast(1)
              val sx1 = (req.subCol * srcW).coerceIn(0, (radarImg.width - srcW).coerceAtLeast(0))
              val sy1 = (req.subRow * srcH).coerceIn(0, (radarImg.height - srcH).coerceAtLeast(0))
              val prevComp = g2.composite
              g2.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.78f)
              g2.drawImage(radarImg, dx, dy, dx + sizePx, dy + sizePx, sx1, sy1, sx1 + srcW, sy1 + srcH, null)
              g2.composite = prevComp
            }
          }
        }

        // Subtle contrast scrim over Satellite / Light base so glowing radar returns stay readable
        if (layerStyle == MapLayerStyle.ESRI_SATELLITE) {
          g2.color = Color(6, 12, 22, 48)
          g2.fillRect(0, 0, width, height)
        }

        // Pass 1: Smooth feathered Cloud Shields (IR / Synoptic Cover)
        val basePlumeRadius = (42f * 2.0.pow((camera.zoom - 5.0) * 0.35).toFloat()).coerceIn(32f, 118f)
        if (showClouds) {
          phenomena.forEach { gp ->
            val cover = (gp.cloudCoverPct ?: 0).coerceIn(0, 100)
            if (cover < 15) return@forEach
            val p = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, w, h)
            if (p.x < -basePlumeRadius || p.x > w + basePlumeRadius || p.y < -basePlumeRadius || p.y > h + basePlumeRadius) return@forEach
            val r = basePlumeRadius * (0.72f + cover / 140f)
            val peakAlpha = ((cover / 100f) * if (phenomenonFilter == RadarPhenomenonLayer.CLOUDS_IR) 138 else 78).toInt().coerceIn(22, 145)
            val cloudTint = if (isDark) Color(224, 238, 252, peakAlpha) else Color(148, 163, 184, peakAlpha)
            val midTint = Color(cloudTint.red, cloudTint.green, cloudTint.blue, (peakAlpha * 0.45f).toInt())
            val edgeTint = Color(cloudTint.red, cloudTint.green, cloudTint.blue, 0)
            g2.paint = RadialGradientPaint(
              Point2D.Float(p.x, p.y),
              r,
              floatArrayOf(0f, 0.55f, 1f),
              arrayOf(cloudTint, midTint, edgeTint),
            )
            g2.fillOval((p.x - r).toInt(), (p.y - r).toInt(), (r * 2f).toInt(), (r * 2f).toInt())
          }
        }

        // Pass 2: Realistic NEXRAD dBZ Precipitation Plumes & Convective Cores
        if (showPrecip) {
          phenomena.forEach { gp ->
            if (!gp.hasPrecipitation && !gp.isFogOrMist) return@forEach
            val p = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, w, h)
            if (p.x < -basePlumeRadius || p.x > w + basePlumeRadius || p.y < -basePlumeRadius || p.y > h + basePlumeRadius) return@forEach
            val precipMm = gp.precipitationMm ?: 0.0
            val r = (basePlumeRadius * (0.75f + (precipMm.coerceAtMost(8.0) / 10.0).toFloat())).coerceIn(34f, 128f)
            val (colors, stops) = when {
              gp.isSnowOrFreezing -> arrayOf(
                Color(186, 230, 253, 210),
                Color(56, 189, 248, 165),
                Color(37, 99, 235, 95),
                Color(37, 99, 235, 0),
              ) to floatArrayOf(0f, 0.35f, 0.72f, 1f)
              gp.isFogOrMist -> arrayOf(
                Color(253, 224, 71, 140),
                Color(203, 213, 225, 95),
                Color(148, 163, 184, 0),
              ) to floatArrayOf(0f, 0.55f, 1f)
              precipMm >= 2.5 || gp.isThunderstorm -> arrayOf(
                Color(236, 72, 153, 225),
                Color(239, 68, 68, 200),
                Color(245, 158, 11, 160),
                Color(34, 197, 94, 90),
                Color(34, 197, 94, 0),
              ) to floatArrayOf(0f, 0.24f, 0.5f, 0.78f, 1f)
              precipMm >= 0.6 -> arrayOf(
                Color(250, 204, 21, 205),
                Color(34, 197, 94, 165),
                Color(16, 185, 129, 85),
                Color(16, 185, 129, 0),
              ) to floatArrayOf(0f, 0.42f, 0.76f, 1f)
              else -> arrayOf(
                Color(34, 197, 94, 175),
                Color(16, 185, 129, 105),
                Color(16, 185, 129, 0),
              ) to floatArrayOf(0f, 0.56f, 1f)
            }
            g2.paint = RadialGradientPaint(Point2D.Float(p.x, p.y), r, stops, colors)
            g2.fillOval((p.x - r).toInt(), (p.y - r).toInt(), (r * 2f).toInt(), (r * 2f).toInt())
          }
        }

        // Pass 3: Convective Storms / Lightning Glow Cells
        if (showStorms) {
          phenomena.forEach { gp ->
            if (!gp.isThunderstorm && !gp.hasLightning && (gp.capeJkg ?: 0.0) < 450.0) return@forEach
            val p = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, w, h)
            if (p.x < -80 || p.x > w + 80 || p.y < -80 || p.y > h + 80) return@forEach
            val sr = if (gp.hasLightning) 48f else 36f
            val core = if (gp.hasLightning) Color(239, 68, 68, 165) else Color(168, 85, 247, 130)
            val edge = Color(core.red, core.green, core.blue, 0)
            g2.paint = RadialGradientPaint(Point2D.Float(p.x, p.y), sr, floatArrayOf(0f, 0.55f, 1f), arrayOf(core, Color(core.red, core.green, core.blue, 55), edge))
            g2.fillOval((p.x - sr).toInt(), (p.y - sr).toInt(), (sr * 2).toInt(), (sr * 2).toInt())
            g2.color = Color(core.red, core.green, core.blue, 220)
            g2.stroke = BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(5f, 4f), 0f)
            g2.drawOval((p.x - sr * 0.72f).toInt(), (p.y - sr * 0.72f).toInt(), (sr * 1.44f).toInt(), (sr * 1.44f).toInt())
          }
        }

        // Pass 4: Active Station PPI Radar Scope (Range Rings 100 / 250 km, Active Runway Heading & Sweep Beam)
        val curSt = activeStation
        if (curSt != null) {
          val cp = AirportMapProjection.projectMercator(curSt.latitude, curSt.longitude, camera, w, h)
          val pxPerDegLat = abs(
            AirportMapProjection.projectMercator(curSt.latitude + 1.0, curSt.longitude, camera, w, h).y - cp.y,
          ).coerceAtLeast(18f)
          val r100Px = pxPerDegLat * (100f / 111.32f)
          val r250Px = pxPerDegLat * (250f / 111.32f)

          // Sweep Sector Wedge
          val sweepExtent = 44.0
          val sweepCenter = Point2D.Float(cp.x, cp.y)
          val sweepRad = (sweepAngleDeg * PI / 180.0)
          val beamTipX = (cp.x + cos(sweepRad) * r250Px).toFloat()
          val beamTipY = (cp.y - sin(sweepRad) * r250Px).toFloat()
          g2.paint = LinearGradientPaint(
            sweepCenter,
            Point2D.Float(beamTipX, beamTipY),
            floatArrayOf(0f, 1f),
            arrayOf(Color(56, 189, 248, 52), Color(34, 197, 94, 14)),
          )
          g2.fill(Arc2D.Float(cp.x - r250Px, cp.y - r250Px, r250Px * 2f, r250Px * 2f, sweepAngleDeg - sweepExtent.toFloat(), sweepExtent.toFloat(), Arc2D.PIE))
          g2.color = Color(56, 189, 248, 125)
          g2.stroke = BasicStroke(1.3f)
          g2.drawLine(cp.x.toInt(), cp.y.toInt(), beamTipX.toInt(), beamTipY.toInt())

          // Concentric 100 km and 250 km dashed range rings
          val ringColor = if (isDark) Color(125, 211, 252, 95) else Color(15, 23, 42, 80)
          g2.color = ringColor
          g2.stroke = BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(5f, 5f), 0f)
          g2.drawOval((cp.x - r100Px).toInt(), (cp.y - r100Px).toInt(), (r100Px * 2f).toInt(), (r100Px * 2f).toInt())
          g2.drawOval((cp.x - r250Px).toInt(), (cp.y - r250Px).toInt(), (r250Px * 2f).toInt(), (r250Px * 2f).toInt())
          val kmLabel = if (appLanguage == AppLanguage.RU) "км" else "km"
          g2.font = Font("Consolas", Font.BOLD, 10)
          g2.color = if (isDark) Color(186, 230, 253, 185) else Color(15, 23, 42, 180)
          g2.drawString("100 $kmLabel", (cp.x + r100Px * 0.70f).toInt(), (cp.y - r100Px * 0.70f).toInt())
          g2.drawString("250 $kmLabel", (cp.x + r250Px * 0.70f).toInt(), (cp.y - r250Px * 0.70f).toInt())

          // Active Runway Orientation Vector on Center Airport (e.g. UTAM 354° / 174°)
          val activeRwy = curSt.runways.firstOrNull()
          if (activeRwy != null) {
            val rwyRad = (activeRwy.primaryHeadingDeg - 90.0) * PI / 180.0
            val halfLen = 22f
            val rx1 = (cp.x - cos(rwyRad) * halfLen).toFloat()
            val ry1 = (cp.y - sin(rwyRad) * halfLen).toFloat()
            val rx2 = (cp.x + cos(rwyRad) * halfLen).toFloat()
            val ry2 = (cp.y + sin(rwyRad) * halfLen).toFloat()
            g2.color = palette.metarAmber
            g2.stroke = BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.drawLine(rx1.toInt(), ry1.toInt(), rx2.toInt(), ry2.toInt())
          }

          // Active SIGMET warning perimeter
          if (showSigmet && activeSigmets.isNotEmpty()) {
            val sr = (r100Px * 1.15f).coerceIn(58f, 120f)
            g2.color = Color(239, 68, 68, 34)
            g2.fillOval((cp.x - sr).toInt(), (cp.y - sr).toInt(), (sr * 2).toInt(), (sr * 2).toInt())
            g2.color = Color(239, 68, 68, 225)
            g2.stroke = BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(7f, 5f), 0f)
            g2.drawOval((cp.x - sr).toInt(), (cp.y - sr).toInt(), (sr * 2).toInt(), (sr * 2).toInt())
            val sigSummary = activeSigmets.take(2).joinToString(" / ") { it.hazard.code }
            drawBadge(g2, "⚠ SIGMET: $sigSummary", cp.x.toInt(), (cp.y - sr - 10f).toInt(), Color(153, 27, 27, 230), Color.WHITE)
          }
        }

        // Pass 5: Crisp Wind Barbs + Streamline Trails + Telemetry Badges
        phenomena.forEach { gp ->
          val p = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, w, h)
          if (p.x < -45 || p.x > w + 45 || p.y < -45 || p.y > h + 45) return@forEach

          if (showWind && gp.windSpeedKt != null && gp.windDirectionDeg != null) {
            val windClr = if ((gp.windGustKt ?: gp.windSpeedKt) >= 25.0) Color(255, 152, 26) else Color(56, 189, 248)
            // Subtle upwind flow streamline tail showing wind motion vector
            val flowRad = (gp.windDirectionDeg + 90.0) * PI / 180.0
            val streamLen = (18f + gp.windSpeedKt.toFloat() * 0.7f).coerceIn(18f, 48f)
            val sx2 = (p.x + cos(flowRad) * streamLen).toFloat()
            val sy2 = (p.y + sin(flowRad) * streamLen).toFloat()
            g2.paint = LinearGradientPaint(
              Point2D.Float(p.x, p.y),
              Point2D.Float(sx2, sy2),
              floatArrayOf(0f, 1f),
              arrayOf(Color(windClr.red, windClr.green, windClr.blue, 145), Color(windClr.red, windClr.green, windClr.blue, 0)),
            )
            g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.drawLine(p.x.toInt(), p.y.toInt(), sx2.toInt(), sy2.toInt())

            drawWindBarb(g2, p.x, p.y, gp.windDirectionDeg, gp.windSpeedKt, windClr)
            if (phenomenonFilter == RadarPhenomenonLayer.WIND || gp.label != null) {
              val spdConv = UnitConverter.convertWindFromKnots(gp.windSpeedKt, windUnit).roundToInt()
              val gustSuffix = gp.windGustKt?.takeIf { it > gp.windSpeedKt + 4.0 }?.let {
                "G${UnitConverter.convertWindFromKnots(it, windUnit).roundToInt()}"
              }.orEmpty()
              drawBadge(g2, "$spdConv$gustSuffix", (p.x + 20).toInt(), (p.y + 12).toInt(), Color(15, 23, 42, 210), Color(125, 211, 252))
            }
          }

          if (showClouds && (phenomenonFilter == RadarPhenomenonLayer.CLOUDS_IR || gp.label != null)) {
            val cover = (gp.cloudCoverPct ?: 0).coerceIn(0, 100)
            if (cover >= 15) {
              drawBadge(g2, "☁ $cover%", p.x.toInt(), (p.y - if (showWind) 19 else 0).toInt(), Color(30, 41, 59, 210), Color(226, 232, 240))
            }
          }

          if (showPrecip && (gp.hasPrecipitation || gp.isFogOrMist) && (phenomenonFilter == RadarPhenomenonLayer.PRECIPITATION || gp.label != null || (gp.precipitationMm ?: 0.0) >= 0.4)) {
            val txt = when {
              gp.isSnowOrFreezing -> "❄ ${String.format(Locale.US, "%.1f", gp.snowfallCm ?: gp.precipitationMm ?: 0.0)}"
              gp.isFogOrMist -> "🌫 FG"
              else -> "🌧 ${String.format(Locale.US, "%.1f", gp.precipitationMm ?: 0.0)}mm"
            }
            val bg = if (gp.isSnowOrFreezing) Color(3, 105, 161, 220) else Color(29, 78, 216, 220)
            drawBadge(g2, txt, p.x.toInt(), (p.y + 18).toInt(), bg, Color.WHITE)
          }

          if (showStorms && (gp.isThunderstorm || gp.hasLightning || (gp.capeJkg ?: 0.0) >= 450.0)) {
            val capeVal = (gp.capeJkg ?: 0.0).roundToInt()
            val lbl = if (gp.hasLightning) "⚡ TS" else "CB $capeVal"
            drawBadge(g2, lbl, p.x.toInt(), (p.y - 22).toInt(), Color(76, 29, 149, 230), Color(253, 224, 71))
          }

          if (showPressureTemp && gp.pressureMslHpa != null && gp.temperatureC != null && (phenomenonFilter == RadarPhenomenonLayer.PRESSURE_TEMP || gp.label != null)) {
            val pStr = if (pressureUnit == PressureUnit.HPA) "${gp.pressureMslHpa.roundToInt()}" else String.format(Locale.US, "%.2f", gp.pressureMslHpa * 0.02953)
            val tStr = "${gp.temperatureC.roundToInt()}°"
            drawBadge(g2, "$pStr · $tStr", p.x.toInt(), (p.y + if (showWind) 28 else 12).toInt(), Color(17, 24, 39, 215), Color(251, 191, 36))
          }
        }

        // Pass 6: Airport Markers on top
        pinHits.clear()
        stations.forEach { st ->
          val p = AirportMapProjection.projectMercator(st.latitude, st.longitude, camera, w, h)
          if (p.x < -60 || p.x > w + 60 || p.y < -40 || p.y > h + 40) return@forEach
          val isAct = st.icao == activeStation?.icao
          val r = if (isAct) 7 else 5
          g2.color = if (isAct) palette.metarAmber else palette.accentCyan
          g2.fillOval((p.x - r).toInt(), (p.y - r).toInt(), r * 2, r * 2)
          g2.color = Color.WHITE
          g2.stroke = BasicStroke(1.5f)
          g2.drawOval((p.x - r).toInt(), (p.y - r).toInt(), r * 2, r * 2)

          g2.font = Font("Consolas", Font.BOLD, 11)
          val fm = g2.fontMetrics
          val tw = fm.stringWidth(st.icao)
          val bx = (p.x - tw / 2f - 4f).toInt()
          val by = (p.y + r + 3f).toInt()
          g2.color = Color(10, 16, 24, 205)
          g2.fillRoundRect(bx, by, tw + 8, 15, 4, 4)
          g2.color = if (isAct) palette.metarAmber else Color(235, 242, 250)
          g2.drawString(st.icao, bx + 4, by + 12)

          pinHits.add(st.icao to Rectangle((p.x - 24).toInt(), (p.y - 16).toInt(), 48, 38))
        }

        // Pass 7: dBZ Colorbar & Map Layer Attribution HUD at Bottom-Left
        drawDbzLegendHud(g2, h.toInt())
      } finally {
        g2.dispose()
      }
    }

    private fun drawDbzLegendHud(g2: Graphics2D, canvasHeight: Int) {
      val pad = 10
      val barW = 248
      val barH = 38
      val bx = pad
      val by = (canvasHeight - barH - pad).coerceAtLeast(8)
      g2.color = Color(9, 15, 24, 210)
      g2.fillRoundRect(bx, by, barW, barH, 6, 6)
      g2.color = Color(71, 85, 105, 180)
      g2.stroke = BasicStroke(1f)
      g2.drawRoundRect(bx, by, barW, barH, 6, 6)

      val scaleX = bx + 8
      val scaleY = by + 7
      val scaleW = 112
      val scaleH = 8
      g2.paint = LinearGradientPaint(
        Point2D.Float(scaleX.toFloat(), scaleY.toFloat()),
        Point2D.Float((scaleX + scaleW).toFloat(), scaleY.toFloat()),
        floatArrayOf(0f, 0.28f, 0.54f, 0.78f, 1f),
        arrayOf(Color(56, 189, 248), Color(34, 197, 94), Color(250, 204, 21), Color(239, 68, 68), Color(236, 72, 153)),
      )
      g2.fillRoundRect(scaleX, scaleY, scaleW, scaleH, 4, 4)

      g2.font = Font("Consolas", Font.BOLD, 9)
      g2.color = Color(203, 213, 225)
      val scaleTitle = LocalizationManager.pick(appLanguage, "dBZ: Слаб → Сильн / Гроза", "dBZ: Light → Heavy / TS", "dBZ: Ýeňil → Güýçli / TS")
      g2.drawString(scaleTitle, scaleX + scaleW + 6, scaleY + 8)

      val attrText = when (layerStyle) {
        MapLayerStyle.ESRI_SATELLITE -> "Esri World Imagery · NASA / RainViewer / Open-Meteo"
        MapLayerStyle.OSM -> "OpenStreetMap · RainViewer / Open-Meteo"
        else -> "CartoDB · RainViewer / NASA GIBS / Open-Meteo"
      }
      g2.font = Font("Segoe UI", Font.PLAIN, 9)
      g2.color = Color(148, 163, 184)
      g2.drawString(attrText, bx + 8, by + 31)
    }

    private fun drawBadge(g2: Graphics2D, text: String, cx: Int, cy: Int, bg: Color, fg: Color) {
      g2.font = Font("Consolas", Font.BOLD, 10)
      val fm = g2.fontMetrics
      val tw = fm.stringWidth(text)
      val boxW = tw + 8
      val boxH = 14
      val bx = cx - boxW / 2
      val by = cy - boxH / 2
      g2.color = bg
      g2.fillRoundRect(bx, by, boxW, boxH, 4, 4)
      g2.color = fg
      g2.drawString(text, bx + 4, by + 11)
    }

    private fun drawWindBarb(g2: Graphics2D, cx: Float, cy: Float, dirFromDeg: Int, speedKt: Double, color: Color) {
      val rad = (dirFromDeg - 90.0) * PI / 180.0
      val ux = cos(rad).toFloat()
      val uy = sin(rad).toFloat()
      val shaftLen = 26f
      val tipX = cx + ux * shaftLen
      val tipY = cy + uy * shaftLen
      g2.color = color
      g2.stroke = BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
      g2.drawLine(cx.toInt(), cy.toInt(), tipX.toInt(), tipY.toInt())

      val px = -uy
      val py = ux
      var rem = speedKt.roundToInt().coerceAtLeast(0)
      var pos = 0f
      while (rem >= 50 && pos < shaftLen - 6f) {
        val b1x = tipX - ux * pos
        val b1y = tipY - uy * pos
        val b2x = tipX - ux * (pos + 6.5f)
        val b2y = tipY - uy * (pos + 6.5f)
        val ox = b1x + px * 9f - ux * 3f
        val oy = b1y + py * 9f - uy * 3f
        g2.drawLine(b1x.toInt(), b1y.toInt(), ox.toInt(), oy.toInt())
        g2.drawLine(ox.toInt(), oy.toInt(), b2x.toInt(), b2y.toInt())
        rem -= 50
        pos += 8.5f
      }
      while (rem >= 10 && pos < shaftLen - 4f) {
        val bx = tipX - ux * pos
        val by = tipY - uy * pos
        val ex = bx + px * 9f + ux * 2.5f
        val ey = by + py * 9f + uy * 2.5f
        g2.drawLine(bx.toInt(), by.toInt(), ex.toInt(), ey.toInt())
        rem -= 10
        pos += 5f
      }
      if (rem >= 5 && pos < shaftLen - 2f) {
        val bx = tipX - ux * pos
        val by = tipY - uy * pos
        val ex = bx + px * 5f + ux * 1.5f
        val ey = by + py * 5f + uy * 1.5f
        g2.drawLine(bx.toInt(), by.toInt(), ex.toInt(), ey.toInt())
      }
    }
  }
}
