package com.example.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RadarPhenomenonLayer
import com.example.data.RadarSourceMode
import com.example.data.RadarTimelineSnapshot
import com.example.data.RadarWeatherGridPoint
import com.example.data.WeatherRadarRepository
import com.example.domain.AirportMapProjection
import com.example.domain.MapLayerStyle
import com.example.domain.MapRegionPreset
import com.example.domain.MapRulerHelper
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.SavedRoute
import com.example.model.SigmetAlert
import com.example.model.WindSpeedUnit
import com.example.ui.components.AndroidMapTileLoader
import com.example.ui.components.RoutePlannerTasAndSavedBar
import com.example.ui.components.flightCategoryColor
import com.example.ui.components.rememberMapTileSnapshot
import com.example.ui.components.rememberRadarTileSnapshot
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WeatherRadarScreen(
  stations: List<AirportStation>,
  activeStation: AirportStation,
  isNightMode: Boolean,
  isFullscreen: Boolean,
  onSelectStationOnBoard: (String) -> Unit,
  onBack: () -> Unit,
  initialTimeline: RadarTimelineSnapshot? = null,
  autoLoadTimeline: Boolean = initialTimeline == null,
  activeSigmets: List<SigmetAlert> = emptyList(),
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  pressureUnit: PressureUnit = PressureUnit.HPA,
  initialPhenomenaGrid: List<RadarWeatherGridPoint> = emptyList(),
  weatherByIcao: Map<String, DecodedWeather> = emptyMap(),
  aircraftName: String = "ATR 72 / An-24",
  aircraftDefaultTasKt: Int = 250,
  routeCruiseTasOverrideKt: Int? = null,
  savedRoutes: List<SavedRoute> = emptyList(),
  onTasOverrideChange: (Int?) -> Unit = {},
  onSaveRoute: (name: String, waypoints: List<String>, tasKt: Int?) -> Unit = { _, _, _ -> },
  onDeleteSavedRoute: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var isMapFullscreen by remember { mutableStateOf(false) }
  var rulerEnabled by remember { mutableStateOf(false) }
  var routeWaypoints by remember { mutableStateOf<List<String>>(emptyList()) }
  var showRouteExtras by remember { mutableStateOf(false) }
  val activeCruiseTasKt = (routeCruiseTasOverrideKt ?: aircraftDefaultTasKt)
    .coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
  var popupStationIcao by remember { mutableStateOf<String?>(null) }
  BackHandler(enabled = !isMapFullscreen && popupStationIcao == null, onBack = onBack)
  BackHandler(enabled = popupStationIcao != null) { popupStationIcao = null }
  BackHandler(enabled = isMapFullscreen && popupStationIcao == null) { isMapFullscreen = false }

  val palette = LocalMeteoPalette.current
  val appLanguage = LocalAppLanguage.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val radarRepo = remember { WeatherRadarRepository() }
  val textMeasurer = rememberTextMeasurer()
  val prefs = remember(context) {
    context.getSharedPreferences("meteotablo_radar", Context.MODE_PRIVATE)
  }

  var sourceMode by remember {
    mutableStateOf(RadarSourceMode.fromId(prefs.getString("radar_source", RadarSourceMode.AUTO.id)))
  }
  var owmApiKey by remember {
    mutableStateOf(prefs.getString("owm_api_key", "").orEmpty())
  }
  var activePhenomenon by remember {
    mutableStateOf(RadarPhenomenonLayer.ALL)
  }
  var showApiSettingsDialog by remember { mutableStateOf(false) }

  var timeline by remember(initialTimeline) { mutableStateOf(initialTimeline) }
  var phenomenaGrid by remember(initialPhenomenaGrid) { mutableStateOf(initialPhenomenaGrid) }
  var isLoadingRadar by remember { mutableStateOf(false) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var frameIndex by remember(initialTimeline) {
    mutableIntStateOf((initialTimeline?.frames?.lastIndex ?: 0).coerceAtLeast(0))
  }
  var sweepAngleDeg by remember { mutableStateOf(38f) }
  var isPlaying by remember { mutableStateOf(false) }
  var layerStyle by remember(isNightMode) {
    mutableStateOf(if (isNightMode) MapLayerStyle.CARTO_DARK else MapLayerStyle.CARTO_VOYAGER)
  }
  var viewportPx by remember { mutableStateOf(IntSize.Zero) }
  var camera by remember(activeStation.icao) {
    mutableStateOf(
      AirportMapProjection.cameraForRegion(
        preset = if (activeStation.icao.startsWith("UT")) MapRegionPreset.TURKMENISTAN else MapRegionPreset.REGIONAL,
        stations = listOf(activeStation) + stations,
        widthPx = 900f,
        heightPx = 560f,
      ).copy(centerLat = activeStation.latitude, centerLon = activeStation.longitude, zoom = 5.5),
    )
  }

  fun loadTimeline(
    targetSource: RadarSourceMode = sourceMode,
    targetKey: String = owmApiKey,
    targetLat: Double = camera.centerLat,
    targetLon: Double = camera.centerLon,
    targetZoom: Double = camera.zoom,
  ) {
    scope.launch {
      isLoadingRadar = true
      errorMsg = null
      val dynamicSpanDeg = (12.5 - targetZoom).coerceIn(2.6, 11.0)
      val timelineDeferred = async {
        radarRepo.fetchLatestTimeline(
          preferredSource = targetSource,
          owmApiKey = targetKey,
          language = appLanguage,
        )
      }
      val gridDeferred = async {
        radarRepo.fetchRegionalPhenomenaGrid(
          stations = (listOf(activeStation) + stations).distinctBy { it.icao },
          centerLat = targetLat,
          centerLon = targetLon,
          spanDeg = dynamicSpanDeg,
        )
      }
      val timelineRes = timelineDeferred.await()
      val gridRes = gridDeferred.await()

      gridRes.onSuccess { pts ->
        if (pts.isNotEmpty()) {
          phenomenaGrid = pts
        }
      }
      timelineRes.onSuccess { snap ->
        timeline = snap
        frameIndex = (snap.frames.lastIndex).coerceAtLeast(0)
        isLoadingRadar = false
      }.onFailure { err ->
        isLoadingRadar = false
        errorMsg = err.message ?: com.example.domain.LocalizationManager.pick(
          appLanguage,
          "Не удалось загрузить кадры радара",
          "Failed to load radar frames",
          "Radar kadrlaryny ýükläp bolmady",
        )
      }
    }
  }

  LaunchedEffect(autoLoadTimeline) {
    if (autoLoadTimeline && timeline == null) {
      loadTimeline()
    }
  }

  val frames = timeline?.frames.orEmpty()
  val irFrames = timeline?.infraredFrames.orEmpty()
  val safeIdx = if (frames.isEmpty()) 0 else frameIndex.coerceIn(0, frames.lastIndex)
  val activeFrame = frames.getOrNull(safeIdx)
  val activeIrFrame = if (irFrames.isEmpty()) {
    null
  } else {
    val irIdx = if (frames.size <= 1) irFrames.lastIndex else (safeIdx * irFrames.size / frames.size.coerceAtLeast(1)).coerceIn(0, irFrames.lastIndex)
    irFrames.getOrNull(irIdx)
  }

  val showPrecip = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.PRECIPITATION
  val showClouds = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.CLOUDS_IR
  val showWind = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.WIND
  val showStorms = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.STORMS
  val showPressureTemp = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.PRESSURE_TEMP
  val showSigmet = activePhenomenon == RadarPhenomenonLayer.ALL || activePhenomenon == RadarPhenomenonLayer.SIGMET

  LaunchedEffect(isPlaying, frames.size) {
    if (!isPlaying || frames.size <= 1) return@LaunchedEffect
    while (isPlaying) {
      delay(650L)
      frameIndex = (frameIndex + 1) % frames.size
      sweepAngleDeg = (sweepAngleDeg + 32f) % 360f
    }
  }

  val safeModifier = if (isFullscreen || isMapFullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)

  Column(
    verticalArrangement = Arrangement.spacedBy(if (isMapFullscreen) 0.dp else 6.dp),
    modifier = modifier
      .fillMaxSize()
      .testTag("weather_radar_screen")
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = if (isMapFullscreen) 0.dp else 8.dp, vertical = if (isMapFullscreen) 0.dp else 6.dp),
  ) {
    // Top Header
    if (!isMapFullscreen) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.panelSurface)
        .border(1.dp, palette.border)
        .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("radar_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = tr("Назад к табло", "Back to board"),
            tint = palette.textPrimary,
          )
        }
        Icon(
          imageVector = Icons.Filled.CloudQueue,
          contentDescription = null,
          tint = palette.metarAmber,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
          Text(
            text = "${tr("Метеорадар", "Weather Radar", "Howa radary")} · ${activeStation.icao} (${activeStation.localizedCity(appLanguage)})",
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
          )
          val activeLabel = timeline?.sourceLabel ?: tr(
            "Без ключа: RainViewer / LibreWXR / NASA GIBS + Open-Meteo",
            "No key: RainViewer / LibreWXR / NASA GIBS + Open-Meteo",
            "Açarsyz: RainViewer / LibreWXR / NASA GIBS + Open-Meteo",
          )
          Text(
            text = activeFrame?.let {
              "$activeLabel · ${it.timeUtcLabel} (${safeIdx + 1}/${frames.size})"
            } ?: activeLabel,
            color = if (activeFrame?.isNowcast == true) palette.metarAmber else palette.textSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Radar source / API button
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("radar_source_api_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .clickable { showApiSettingsDialog = true }
            .padding(horizontal = 10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Key, contentDescription = tr("Источник радара и API", "Radar source & API"), tint = palette.metarAmber, modifier = Modifier.size(15.dp))
            Text(sourceMode.localizedShortLabel(appLanguage), color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .clickable {
              val next = when (layerStyle) {
                MapLayerStyle.OSM -> MapLayerStyle.CARTO_DARK
                MapLayerStyle.CARTO_DARK -> MapLayerStyle.CARTO_VOYAGER
                MapLayerStyle.CARTO_VOYAGER -> MapLayerStyle.ESRI_SATELLITE
                MapLayerStyle.ESRI_SATELLITE -> MapLayerStyle.OSM
              }
              layerStyle = next
            }
            .padding(horizontal = 10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Layers, contentDescription = tr("Слой карты", "Map layer"), tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            Text(layerStyle.localizedLabel(appLanguage), color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }

        IconButton(
          onClick = { isMapFullscreen = !isMapFullscreen },
          modifier = Modifier
            .size(48.dp)
            .testTag("radar_fullscreen_toggle_button"),
        ) {
          Icon(
            imageVector = if (isMapFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
            contentDescription = tr("Полный экран радара", "Fullscreen radar", "Radary doly ekranda gör"),
            tint = palette.metarAmber,
          )
        }

        IconButton(
          onClick = { loadTimeline() },
          modifier = Modifier
            .size(48.dp)
            .testTag("radar_refresh_button"),
        ) {
          if (isLoadingRadar) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = tr("Обновить кадры метеорадара", "Refresh weather radar frames"),
              tint = palette.metarAmber,
            )
          }
        }
      }
    }
    }

    // Weather Phenomena Filter Bar (All / Precip / Clouds IR / Wind / Storms ⚡ / Press T° / SIGMET)
    if (!isMapFullscreen) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .background(palette.panelSurface)
        .border(1.dp, palette.border)
        .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
      RadarPhenomenonLayer.entries.forEach { layer ->
        val selected = activePhenomenon == layer
        val label = layer.localizedLabel(appLanguage)
        val extra = if (layer == RadarPhenomenonLayer.SIGMET && activeSigmets.isNotEmpty()) {
          " (${activeSigmets.size})"
        } else {
          ""
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .testTag("radar_layer_chip_${layer.id}")
            .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
            .clickable { activePhenomenon = layer }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = "$label$extra",
            color = if (selected) palette.metarAmber else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
          )
        }
      }
    }
    }

    val notice = timeline?.fallbackNotice
    if (!isMapFullscreen && errorMsg != null) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.tailwindNegative)
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text(
          text = errorMsg.orEmpty(),
          color = palette.tailwindNegative,
          fontSize = 11.5.sp,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = tr("Источник", "Source", "Çeşme"),
          color = palette.metarAmber,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clickable { showApiSettingsDialog = true }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Text(
          text = tr("Повтор", "Retry", "Gaýtadan"),
          color = palette.metarAmber,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clickable { loadTimeline() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    } else if (!isMapFullscreen && !notice.isNullOrBlank()) {
      Text(
        text = notice,
        color = palette.metarAmber,
        fontSize = 11.sp,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }

    // Interactive Map + Multi-Phenomena Radar Overlay Canvas
    BoxWithConstraints(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .then(
          if (isMapFullscreen) {
            Modifier.clipToBounds().background(palette.panelSurface)
          } else {
            Modifier
              .clip(RoundedCornerShape(4.dp))
              .clipToBounds()
              .background(palette.panelSurface)
              .border(1.dp, palette.border, RoundedCornerShape(4.dp))
          },
        ),
    ) {
      val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
      viewportPx = IntSize(widthPx.roundToInt(), heightPx.roundToInt())

      val tiles = remember(camera, viewportPx) {
        AirportMapProjection.visibleTiles(
          camera = camera,
          widthPx = widthPx,
          heightPx = heightPx,
        )
      }
      val baseRevision = rememberMapTileSnapshot(context = context, tiles = tiles, style = layerStyle)
      val irRevision = rememberRadarTileSnapshot(
        tiles = tiles,
        host = timeline?.host ?: "https://tilecache.rainviewer.com",
        frame = if (showClouds) activeIrFrame else null,
        owmApiKey = owmApiKey,
      )
      val owmExtraLayer = when {
        sourceMode == RadarSourceMode.OPENWEATHER && activePhenomenon == RadarPhenomenonLayer.WIND -> "wind_new"
        sourceMode == RadarSourceMode.OPENWEATHER && activePhenomenon == RadarPhenomenonLayer.PRESSURE_TEMP -> "pressure_new"
        else -> null
      }
      val radarRevision = rememberRadarTileSnapshot(
        tiles = tiles,
        host = timeline?.host ?: "https://tilecache.rainviewer.com",
        frame = if (showPrecip || owmExtraLayer != null) activeFrame else null,
        owmApiKey = owmApiKey,
        owmLayerOverride = owmExtraLayer,
      )

      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(widthPx, heightPx) {
            detectTransformGestures { _, pan, zoom, _ ->
              val nextZoom = (camera.zoom + kotlin.math.ln(zoom.toDouble().coerceAtLeast(0.1)) / kotlin.math.ln(2.0)).coerceIn(2.0, 10.0)
              camera = AirportMapProjection.panCamera(
                camera = camera.copy(zoom = nextZoom),
                dxPx = pan.x,
                dyPx = pan.y,
              )
            }
          },
      ) {
        val touchRev = baseRevision + radarRevision + irRevision
        if (touchRev >= 0) {
          drawRect(color = Color(0xFF0E1726))
        }
        val activeHost = timeline?.host ?: "https://tilecache.rainviewer.com"

        // 1. Base map + Infrared Clouds + Precipitation radar tiles
        tiles.forEach { tile ->
          val baseBmp = AndroidMapTileLoader.getCached(tile.cacheKey(layerStyle))
          if (baseBmp != null) {
            drawImage(
              image = baseBmp,
              dstOffset = IntOffset(tile.drawX.roundToInt(), tile.drawY.roundToInt()),
              dstSize = IntSize(tile.tileSizePx.roundToInt() + 1, tile.tileSizePx.roundToInt() + 1),
            )
          }

          if (showClouds && activeIrFrame != null) {
            val irReq = activeIrFrame.resolveTileRequest(activeHost, tile.z, tile.x, tile.y, owmApiKey)
            val irBmp = AndroidMapTileLoader.getCached(irReq.cacheKey)
            if (irBmp != null) {
              val srcW = (irBmp.width / irReq.subGridSize).coerceAtLeast(1)
              val srcH = (irBmp.height / irReq.subGridSize).coerceAtLeast(1)
              val srcX = (irReq.subCol * srcW).coerceIn(0, (irBmp.width - srcW).coerceAtLeast(0))
              val srcY = (irReq.subRow * srcH).coerceIn(0, (irBmp.height - srcH).coerceAtLeast(0))
              drawImage(
                image = irBmp,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset(tile.drawX.roundToInt(), tile.drawY.roundToInt()),
                dstSize = IntSize(tile.tileSizePx.roundToInt() + 1, tile.tileSizePx.roundToInt() + 1),
                alpha = if (activePhenomenon == RadarPhenomenonLayer.CLOUDS_IR) 0.65f else 0.40f,
              )
            }
          }

          if ((showPrecip || owmExtraLayer != null) && activeFrame != null) {
            val req = activeFrame.resolveTileRequest(activeHost, tile.z, tile.x, tile.y, owmApiKey, owmExtraLayer)
            val radarBmp = AndroidMapTileLoader.getCached(req.cacheKey)
            if (radarBmp != null) {
              val srcW = (radarBmp.width / req.subGridSize).coerceAtLeast(1)
              val srcH = (radarBmp.height / req.subGridSize).coerceAtLeast(1)
              val srcX = (req.subCol * srcW).coerceIn(0, (radarBmp.width - srcW).coerceAtLeast(0))
              val srcY = (req.subRow * srcH).coerceIn(0, (radarBmp.height - srcH).coerceAtLeast(0))
              drawImage(
                image = radarBmp,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset(tile.drawX.roundToInt(), tile.drawY.roundToInt()),
                dstSize = IntSize(tile.tileSizePx.roundToInt() + 1, tile.tileSizePx.roundToInt() + 1),
                alpha = 0.72f,
              )
            }
          }
        }

        // 2. Subtle contrast scrim over satellite / imagery base
        if (layerStyle == MapLayerStyle.ESRI_SATELLITE) {
          drawRect(color = Color(0xFF060C16).copy(alpha = 0.22f))
        }

        val isDarkBase = layerStyle == MapLayerStyle.CARTO_DARK || layerStyle == MapLayerStyle.ESRI_SATELLITE
        val basePlumeRadius = (46f * 2.0.pow((camera.zoom - 5.0) * 0.35).toFloat()).coerceIn(34f, 126f)

        // 3a. Feathered Cloud Shields (IR / Synoptic Cover)
        if (showClouds) {
          phenomenaGrid.forEach { gp ->
            val cover = (gp.cloudCoverPct ?: 0).coerceIn(0, 100)
            if (cover < 15) return@forEach
            val pt = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, size.width, size.height)
            if (pt.x < -basePlumeRadius || pt.x > size.width + basePlumeRadius || pt.y < -basePlumeRadius || pt.y > size.height + basePlumeRadius) {
              return@forEach
            }
            val r = basePlumeRadius * (0.72f + cover / 140f)
            val peakAlpha = ((cover / 100f) * if (activePhenomenon == RadarPhenomenonLayer.CLOUDS_IR) 0.56f else 0.32f).coerceIn(0.08f, 0.58f)
            val cloudBase = if (isDarkBase) Color(0xFFE0EEFC) else Color(0xFF94A3B8)
            drawCircle(
              brush = Brush.radialGradient(
                0.0f to cloudBase.copy(alpha = peakAlpha),
                0.55f to cloudBase.copy(alpha = peakAlpha * 0.45f),
                1.0f to cloudBase.copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              ),
              radius = r,
              center = Offset(pt.x, pt.y),
            )
          }
        }

        // 3b. NEXRAD dBZ Precipitation Plumes & Convective Cores
        if (showPrecip) {
          phenomenaGrid.forEach { gp ->
            if (!gp.hasPrecipitation && !gp.isFogOrMist) return@forEach
            val pt = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, size.width, size.height)
            if (pt.x < -basePlumeRadius || pt.x > size.width + basePlumeRadius || pt.y < -basePlumeRadius || pt.y > size.height + basePlumeRadius) {
              return@forEach
            }
            val precipMm = gp.precipitationMm ?: 0.0
            val r = (basePlumeRadius * (0.75f + (precipMm.coerceAtMost(8.0) / 10.0).toFloat())).coerceIn(36f, 134f)
            val plumeBrush = when {
              gp.isSnowOrFreezing -> Brush.radialGradient(
                0.00f to Color(0xFFBAE6FD).copy(alpha = 0.82f),
                0.36f to Color(0xFF38BDF8).copy(alpha = 0.65f),
                0.72f to Color(0xFF2563EB).copy(alpha = 0.36f),
                1.00f to Color(0xFF2563EB).copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              )
              gp.isFogOrMist -> Brush.radialGradient(
                0.00f to Color(0xFFFDE047).copy(alpha = 0.54f),
                0.55f to Color(0xFFCBD5E1).copy(alpha = 0.36f),
                1.00f to Color(0xFF94A3B8).copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              )
              precipMm >= 2.5 || gp.isThunderstorm -> Brush.radialGradient(
                0.00f to Color(0xFFEC4899).copy(alpha = 0.88f),
                0.24f to Color(0xFFEF4444).copy(alpha = 0.78f),
                0.50f to Color(0xFFF59E0B).copy(alpha = 0.62f),
                0.78f to Color(0xFF22C55E).copy(alpha = 0.35f),
                1.00f to Color(0xFF22C55E).copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              )
              precipMm >= 0.6 -> Brush.radialGradient(
                0.00f to Color(0xFFFACC15).copy(alpha = 0.80f),
                0.42f to Color(0xFF22C55E).copy(alpha = 0.64f),
                0.76f to Color(0xFF10B981).copy(alpha = 0.33f),
                1.00f to Color(0xFF10B981).copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              )
              else -> Brush.radialGradient(
                0.00f to Color(0xFF22C55E).copy(alpha = 0.68f),
                0.56f to Color(0xFF10B981).copy(alpha = 0.40f),
                1.00f to Color(0xFF10B981).copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = r,
              )
            }
            drawCircle(brush = plumeBrush, radius = r, center = Offset(pt.x, pt.y))
          }
        }

        // 3c. Convective Storm / Lightning Glow Cells
        if (showStorms) {
          phenomenaGrid.forEach { gp ->
            if (!gp.isThunderstorm && !gp.hasLightning && (gp.capeJkg ?: 0.0) < 450.0) return@forEach
            val pt = AirportMapProjection.projectMercator(gp.latitude, gp.longitude, camera, size.width, size.height)
            if (pt.x < -80f || pt.x > size.width + 80f || pt.y < -80f || pt.y > size.height + 80f) return@forEach
            val stormRadius = if (gp.hasLightning) 52f else 38f
            val stormColor = if (gp.hasLightning) Color(0xFFEF4444) else Color(0xFFA855F7)
            drawCircle(
              brush = Brush.radialGradient(
                0.0f to stormColor.copy(alpha = if (gp.hasLightning) 0.65f else 0.50f),
                0.55f to stormColor.copy(alpha = 0.22f),
                1.0f to stormColor.copy(alpha = 0f),
                center = Offset(pt.x, pt.y),
                radius = stormRadius,
              ),
              radius = stormRadius,
              center = Offset(pt.x, pt.y),
            )
            drawCircle(
              color = stormColor.copy(alpha = 0.86f),
              radius = stormRadius * 0.72f,
              center = Offset(pt.x, pt.y),
              style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
            )
          }
        }

        // 4. Active Station PPI Radar Scope (100 / 250 km Range Rings, Sweep Wedge, Runway Heading) & SIGMET Perimeter
        val centerPt = AirportMapProjection.projectMercator(
          lat = activeStation.latitude,
          lon = activeStation.longitude,
          camera = camera,
          widthPx = size.width,
          heightPx = size.height,
        )
        val pxPerDegLat = abs(
          AirportMapProjection.projectMercator(
            lat = activeStation.latitude + 1.0,
            lon = activeStation.longitude,
            camera = camera,
            widthPx = size.width,
            heightPx = size.height,
          ).y - centerPt.y,
        ).coerceAtLeast(18f)
        val r100Px = pxPerDegLat * (100f / 111.32f)
        val r250Px = pxPerDegLat * (250f / 111.32f)

        // PPI sweep wedge (Android startAngle clockwise: map counter-clockwise display nicely)
        val sweepExtent = 44f
        val screenSweepStart = -sweepAngleDeg - sweepExtent
        val sweepRad = (sweepAngleDeg * PI / 180.0)
        val beamTip = Offset(
          centerPt.x + (cos(sweepRad) * r250Px).toFloat(),
          centerPt.y - (sin(sweepRad) * r250Px).toFloat(),
        )
        drawArc(
          brush = Brush.linearGradient(
            colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.22f), Color(0xFF22C55E).copy(alpha = 0.05f)),
            start = Offset(centerPt.x, centerPt.y),
            end = beamTip,
          ),
          startAngle = screenSweepStart,
          sweepAngle = sweepExtent,
          useCenter = true,
          topLeft = Offset(centerPt.x - r250Px, centerPt.y - r250Px),
          size = Size(r250Px * 2f, r250Px * 2f),
        )
        drawLine(
          color = Color(0xFF38BDF8).copy(alpha = 0.52f),
          start = Offset(centerPt.x, centerPt.y),
          end = beamTip,
          strokeWidth = 1.5f,
        )

        val ringColor = if (isDarkBase) Color(0xFF7DD3FC).copy(alpha = 0.42f) else Color(0xFF0F172A).copy(alpha = 0.36f)
        val ringStroke = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        drawCircle(color = ringColor, radius = r100Px, center = Offset(centerPt.x, centerPt.y), style = ringStroke)
        drawCircle(color = ringColor, radius = r250Px, center = Offset(centerPt.x, centerPt.y), style = ringStroke)
        val kmWord = if (appLanguage == AppLanguage.RU) "км" else "km"
        val ringTextColor = if (isDarkBase) Color(0xFFBAE6FD).copy(alpha = 0.78f) else Color(0xFF0F172A).copy(alpha = 0.78f)
        drawRadarBadge(textMeasurer, "100 $kmWord", Offset(centerPt.x + r100Px * 0.70f, centerPt.y - r100Px * 0.70f), Color(0x6609111B), ringTextColor)
        drawRadarBadge(textMeasurer, "250 $kmWord", Offset(centerPt.x + r250Px * 0.70f, centerPt.y - r250Px * 0.70f), Color(0x6609111B), ringTextColor)

        activeStation.runways.firstOrNull()?.let { rwy ->
          val rwyRad = (rwy.primaryHeadingDeg - 90.0) * PI / 180.0
          val halfLen = 24f
          drawLine(
            color = Color(0xFFFF981A),
            start = Offset(centerPt.x - (cos(rwyRad) * halfLen).toFloat(), centerPt.y - (sin(rwyRad) * halfLen).toFloat()),
            end = Offset(centerPt.x + (cos(rwyRad) * halfLen).toFloat(), centerPt.y + (sin(rwyRad) * halfLen).toFloat()),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
          )
        }

        if (showSigmet && activeSigmets.isNotEmpty()) {
          val sigR = (r100Px * 1.15f).coerceIn(64f, 130f)
          drawCircle(
            color = Color(0xFFEF4444).copy(alpha = 0.14f),
            radius = sigR,
            center = Offset(centerPt.x, centerPt.y),
          )
          drawCircle(
            color = Color(0xFFEF4444).copy(alpha = 0.85f),
            radius = sigR,
            center = Offset(centerPt.x, centerPt.y),
            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
          )
          val sigSummary = activeSigmets.take(2).joinToString(" / ") { it.hazard.code }
          drawRadarBadge(
            textMeasurer = textMeasurer,
            text = "⚠ SIGMET: $sigSummary",
            center = Offset(centerPt.x, centerPt.y - sigR - 10f),
            bgColor = Color(0xDD991B1B),
            textColor = Color.White,
          )
        }

        // 5. Crisp Wind Barbs, Streamlines & Decluttered Telemetry Badges
        phenomenaGrid.forEach { gp ->
          val pt = AirportMapProjection.projectMercator(
            lat = gp.latitude,
            lon = gp.longitude,
            camera = camera,
            widthPx = size.width,
            heightPx = size.height,
          )
          if (pt.x < -45f || pt.x > size.width + 45f || pt.y < -45f || pt.y > size.height + 45f) return@forEach

          if (showWind && gp.windSpeedKt != null && gp.windDirectionDeg != null) {
            val windColor = if ((gp.windGustKt ?: gp.windSpeedKt) >= 25.0) Color(0xFFFF981A) else Color(0xFF38BDF8)
            val flowRad = (gp.windDirectionDeg + 90.0) * PI / 180.0
            val streamLen = (18f + gp.windSpeedKt.toFloat() * 0.7f).coerceIn(18f, 48f)
            val streamEnd = Offset(
              pt.x + (cos(flowRad) * streamLen).toFloat(),
              pt.y + (sin(flowRad) * streamLen).toFloat(),
            )
            drawLine(
              brush = Brush.linearGradient(
                colors = listOf(windColor.copy(alpha = 0.58f), windColor.copy(alpha = 0f)),
                start = Offset(pt.x, pt.y),
                end = streamEnd,
              ),
              start = Offset(pt.x, pt.y),
              end = streamEnd,
              strokeWidth = 1.6f,
              cap = StrokeCap.Round,
            )
            drawWindBarb(
              center = Offset(pt.x, pt.y),
              directionFromDeg = gp.windDirectionDeg,
              speedKt = gp.windSpeedKt,
              color = windColor,
            )
            if (activePhenomenon == RadarPhenomenonLayer.WIND || gp.label != null) {
              val spdConv = UnitConverter.convertWindFromKnots(gp.windSpeedKt, windUnit).roundToInt()
              val gustSuffix = gp.windGustKt?.takeIf { it > gp.windSpeedKt + 4.0 }?.let {
                "G${UnitConverter.convertWindFromKnots(it, windUnit).roundToInt()}"
              }.orEmpty()
              drawRadarBadge(
                textMeasurer = textMeasurer,
                text = "${spdConv}$gustSuffix",
                center = Offset(pt.x + 22f, pt.y + 12f),
                bgColor = Color(0xCC0F172A),
                textColor = Color(0xFF7DD3FC),
              )
            }
          }

          if (showClouds && (activePhenomenon == RadarPhenomenonLayer.CLOUDS_IR || gp.label != null)) {
            val cover = (gp.cloudCoverPct ?: 0).coerceIn(0, 100)
            if (cover >= 15) {
              drawRadarBadge(
                textMeasurer = textMeasurer,
                text = "☁ $cover%",
                center = Offset(pt.x, pt.y - if (showWind) 18f else 0f),
                bgColor = Color(0xCC1E293B),
                textColor = Color(0xFFE2E8F0),
              )
            }
          }

          if (showPrecip && (gp.hasPrecipitation || gp.isFogOrMist) &&
            (activePhenomenon == RadarPhenomenonLayer.PRECIPITATION || gp.label != null || (gp.precipitationMm ?: 0.0) >= 0.4)
          ) {
            val tagText = when {
              gp.isSnowOrFreezing -> "❄ ${String.format(Locale.US, "%.1f", gp.snowfallCm ?: gp.precipitationMm ?: 0.0)}"
              gp.isFogOrMist -> "🌫 FG"
              else -> "🌧 ${String.format(Locale.US, "%.1f", gp.precipitationMm ?: 0.0)}mm"
            }
            val badgeBg = if (gp.isSnowOrFreezing) Color(0xCC0369A1) else Color(0xCC1D4ED8)
            drawRadarBadge(
              textMeasurer = textMeasurer,
              text = tagText,
              center = Offset(pt.x, pt.y + 18f),
              bgColor = badgeBg,
              textColor = Color.White,
            )
          }

          if (showStorms && (gp.isThunderstorm || gp.hasLightning || (gp.capeJkg ?: 0.0) >= 450.0)) {
            val capeVal = (gp.capeJkg ?: 0.0).roundToInt()
            val stormLabel = if (gp.hasLightning) "⚡ TS" else "CB $capeVal"
            drawRadarBadge(
              textMeasurer = textMeasurer,
              text = stormLabel,
              center = Offset(pt.x, pt.y - 20f),
              bgColor = Color(0xDD4C1D95),
              textColor = Color(0xFFFDE047),
            )
          }

          if (showPressureTemp && gp.pressureMslHpa != null && gp.temperatureC != null &&
            (activePhenomenon == RadarPhenomenonLayer.PRESSURE_TEMP || gp.label != null)
          ) {
            val pressStr = if (pressureUnit == PressureUnit.HPA) {
              "${gp.pressureMslHpa.roundToInt()}"
            } else {
              String.format(Locale.US, "%.2f", gp.pressureMslHpa * 0.02953)
            }
            val tempStr = "${gp.temperatureC.roundToInt()}°"
            drawRadarBadge(
              textMeasurer = textMeasurer,
              text = "$pressStr · $tempStr",
              center = Offset(pt.x, pt.y + if (showWind) 26f else 12f),
              bgColor = Color(0xCC111827),
              textColor = Color(0xFFFBBF24),
            )
          }
        }

        // 6. Airport Markers on Top
        stations.forEach { st ->
          val pt = AirportMapProjection.projectMercator(
            lat = st.latitude,
            lon = st.longitude,
            camera = camera,
            widthPx = size.width,
            heightPx = size.height,
          )
          if (pt.x < -30f || pt.x > size.width + 30f || pt.y < -30f || pt.y > size.height + 30f) return@forEach
          val isCur = st.icao == activeStation.icao
          drawCircle(
            color = if (isCur) Color(0xFFFF981A) else Color(0xFF38BDF8),
            radius = if (isCur) 8f else 5.5f,
            center = Offset(pt.x, pt.y),
          )
          drawCircle(
            color = Color.Black,
            radius = if (isCur) 9f else 6.5f,
            center = Offset(pt.x, pt.y),
            style = Stroke(width = 1.5f),
          )
          drawRadarBadge(
            textMeasurer = textMeasurer,
            text = st.icao,
            center = Offset(pt.x, pt.y - 16f),
            bgColor = Color(0xCC090F18),
            textColor = if (isCur) Color(0xFFFFB74D) else Color(0xFFE2E8F0),
          )
        }

        // 7. Multi-leg Route Planner Overlay
        if (rulerEnabled && routeWaypoints.isNotEmpty()) {
          val wpStations = routeWaypoints.mapNotNull { code -> stations.firstOrNull { it.icao == code } }
          val routeDash = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f)
          val wpRoute = MapRulerHelper.measureRouteWithWind(wpStations, weatherByIcao, activeCruiseTasKt.toDouble())
          wpStations.zipWithNext().forEachIndexed { idx, (stA, stB) ->
            val pA = AirportMapProjection.projectMercator(stA.latitude, stA.longitude, camera, size.width, size.height)
            val pB = AirportMapProjection.projectMercator(stB.latitude, stB.longitude, camera, size.width, size.height)
            drawLine(
              color = palette.accentCyan,
              start = Offset(pA.x, pA.y),
              end = Offset(pB.x, pB.y),
              strokeWidth = 4.2f,
              pathEffect = routeDash,
            )
            val leg = wpRoute.legs.getOrNull(idx)
            if (leg != null) {
              drawRadarBadge(
                textMeasurer = textMeasurer,
                text = String.format(
                  Locale.US,
                  "%.0fNM %03d° GS%d %dm",
                  leg.base.distanceNm,
                  leg.base.bearingTrueDeg,
                  kotlin.math.round(leg.groundspeedKt).toInt(),
                  leg.windAdjustedEteMinutes,
                ),
                center = Offset((pA.x + pB.x) / 2f, (pA.y + pB.y) / 2f - 14f),
                bgColor = Color(0xE60B192C),
                textColor = Color(0xFF38BDF8),
              )
            }
          }
          wpStations.forEach { st ->
            val pt = AirportMapProjection.projectMercator(st.latitude, st.longitude, camera, size.width, size.height)
            drawCircle(color = palette.accentCyan, radius = 15f, center = Offset(pt.x, pt.y), style = Stroke(width = 3f))
          }
        }
      }

      // Interactive 48dp hit targets over visible airport pins on the radar canvas
      val radarDensity = LocalDensity.current
      val pinHalfPx = with(radarDensity) { 24.dp.toPx() }
      stations.forEach { st ->
        val pt = AirportMapProjection.projectMercator(
          lat = st.latitude,
          lon = st.longitude,
          camera = camera,
          widthPx = widthPx,
          heightPx = heightPx,
        )
        if (pt.x in -pinHalfPx..(widthPx + pinHalfPx) && pt.y in -pinHalfPx..(heightPx + pinHalfPx)) {
          Box(
            modifier = Modifier
              .offset { IntOffset((pt.x - pinHalfPx).roundToInt(), (pt.y - pinHalfPx).roundToInt()) }
              .size(48.dp)
              .testTag("radar_pin_${st.icao}")
              .clickable {
                if (rulerEnabled) {
                  if (routeWaypoints.lastOrNull() != st.icao) {
                    routeWaypoints = routeWaypoints + st.icao
                  }
                } else {
                  popupStationIcao = st.icao
                }
              },
          )
        }
      }

      // Quick station chips overlay + zoom controls
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .align(Alignment.TopStart)
          .then(if (isMapFullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
          .padding(8.dp),
      ) {
        if (!isMapFullscreen || rulerEnabled) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
          ) {
            stations.take(10).forEach { st ->
              val isRulerSelected = rulerEnabled && st.icao in routeWaypoints
              val isCur = st.icao == activeStation.icao
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(
                    when {
                      isRulerSelected -> palette.accentCyan.copy(alpha = 0.25f)
                      isCur -> palette.buttonActiveBackground
                      else -> palette.panelSurface.copy(alpha = 0.9f)
                    },
                  )
                  .border(
                    1.dp,
                    when {
                      isRulerSelected -> palette.accentCyan
                      isCur -> palette.metarAmber
                      else -> palette.border
                    },
                    RoundedCornerShape(4.dp),
                  )
                  .clickable {
                    if (rulerEnabled) {
                      if (routeWaypoints.lastOrNull() != st.icao) {
                        routeWaypoints = routeWaypoints + st.icao
                      }
                    } else {
                      popupStationIcao = st.icao
                      camera = camera.copy(centerLat = st.latitude, centerLon = st.longitude)
                    }
                  }
                  .padding(horizontal = 8.dp, vertical = 6.dp),
              ) {
                Text(
                  text = st.icao,
                  color = when {
                    isRulerSelected -> palette.accentCyan
                    isCur -> palette.metarAmber
                    else -> palette.textPrimary
                  },
                  fontSize = 11.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        if (rulerEnabled) {
          val wpStations = routeWaypoints.mapNotNull { code -> stations.firstOrNull { it.icao == code } }
          val route = remember(wpStations, weatherByIcao, activeCruiseTasKt) {
            MapRulerHelper.measureRouteWithWind(wpStations, weatherByIcao, activeCruiseTasKt.toDouble())
          }
          val lang = com.example.ui.theme.LocalAppLanguage.current
          val rulerText = when {
            wpStations.isEmpty() -> tr(
              "Маршрут: выберите 1-й аэродром",
              "Route: select 1st airport",
              "Ugur: 1-nji aeroporty saýlaň",
            )
            wpStations.size == 1 -> tr(
              "Маршрут: ${wpStations.first().icao} → добавьте точки",
              "Route: ${wpStations.first().icao} → add waypoints",
              "Ugur: ${wpStations.first().icao} → nokat goşuň",
            )
            else -> route.formatCompactWithWind(windUnit)
          }
          Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier
              .testTag("radar_ruler_readout")
              .clip(RoundedCornerShape(6.dp))
              .background(palette.panelSurface.copy(alpha = 0.95f))
              .border(1.3.dp, palette.accentCyan, RoundedCornerShape(6.dp))
              .padding(start = 10.dp, end = 2.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Icon(Icons.Filled.Straighten, contentDescription = null, tint = palette.accentCyan, modifier = Modifier.size(16.dp))
              Text(
                text = rulerText,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
              )
              if (route.legs.isNotEmpty()) {
                IconButton(
                  onClick = {
                    val planText = route.formatShareableFlightPlan(lang, windUnit)
                    if (planText.isNotBlank()) {
                      runCatching {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                          type = "text/plain"
                          putExtra(Intent.EXTRA_SUBJECT, wpStations.joinToString(" → ") { it.icao })
                          putExtra(Intent.EXTRA_TEXT, planText)
                        }
                        val chooser = Intent.createChooser(
                          shareIntent,
                          com.example.domain.LocalizationManager.pick(
                            lang,
                            "Поделиться маршрутом",
                            "Share Flight Plan",
                            "Ugur meýilnamasyny paýlaş",
                          ),
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        context.startActivity(chooser)
                      }
                    }
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("radar_route_share_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = tr("Поделиться маршрутом", "Share route plan", "Ugry paýlaş"),
                    tint = palette.accentCyan,
                    modifier = Modifier.size(17.dp),
                  )
                }
              }
              if (wpStations.isNotEmpty()) {
                IconButton(
                  onClick = {
                    routeWaypoints = if (routeWaypoints.size > 1) routeWaypoints.dropLast(1) else emptyList()
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("radar_route_undo_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = tr("Удалить последнюю точку", "Undo last waypoint", "Soňky nokady poz"),
                    tint = palette.metarAmber,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Text(
                text = "${activeCruiseTasKt}kt",
                color = if (routeCruiseTasOverrideKt == null) palette.metarAmber else palette.accentCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("radar_route_tas_toggle")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (showRouteExtras) palette.buttonActiveBackground else Color.Transparent)
                  .clickable { showRouteExtras = !showRouteExtras }
                  .padding(horizontal = 6.dp, vertical = 14.dp),
              )
              IconButton(
                onClick = {
                  rulerEnabled = false
                  routeWaypoints = emptyList()
                },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(Icons.Filled.Close, contentDescription = tr("Закрыть маршрут", "Close route planner", "Ugry ýap"), tint = palette.textSecondary, modifier = Modifier.size(16.dp))
              }
            }
            if (route.legs.size >= 2) {
              Text(
                text = route.formatLegsSummaryWithWind(),
                color = palette.accentCyan,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(bottom = 4.dp, end = 8.dp),
              )
            }
            if (showRouteExtras) {
              RoutePlannerTasAndSavedBar(
                aircraftName = aircraftName,
                aircraftDefaultTasKt = aircraftDefaultTasKt,
                customTasOverrideKt = routeCruiseTasOverrideKt,
                activeWaypoints = routeWaypoints,
                savedRoutes = savedRoutes,
                onTasOverrideChange = onTasOverrideChange,
                onSaveRoute = onSaveRoute,
                onLoadRoute = { saved ->
                  routeWaypoints = saved.waypoints
                  onTasOverrideChange(saved.cruiseTasKt)
                },
                onDeleteRoute = onDeleteSavedRoute,
                tagPrefix = "radar",
              )
            }
          }
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .then(if (isMapFullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
          .padding(8.dp),
      ) {
        IconButton(
          onClick = { isMapFullscreen = !isMapFullscreen },
          modifier = Modifier
            .size(48.dp)
            .testTag(if (isMapFullscreen) "radar_fullscreen_exit_button" else "radar_canvas_fullscreen_button")
            .background(palette.panelSurface.copy(alpha = 0.92f), RoundedCornerShape(4.dp))
            .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp)),
        ) {
          Icon(
            imageVector = if (isMapFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
            contentDescription = if (isMapFullscreen) {
              tr("Выйти из полного экрана", "Exit fullscreen", "Doly ekrandan çyk")
            } else {
              tr("Полный экран радара", "Fullscreen radar", "Radary doly ekranda gör")
            },
            tint = palette.metarAmber,
          )
        }
        IconButton(
          onClick = {
            if (rulerEnabled) {
              rulerEnabled = false
              routeWaypoints = emptyList()
            } else {
              rulerEnabled = true
              popupStationIcao = null
              routeWaypoints = listOf(activeStation.icao)
            }
          },
          modifier = Modifier
            .size(48.dp)
            .testTag("radar_ruler_toggle_button")
            .background(
              if (rulerEnabled) palette.accentCyan.copy(alpha = 0.24f) else palette.panelSurface.copy(alpha = 0.92f),
              RoundedCornerShape(4.dp),
            )
            .border(1.dp, if (rulerEnabled) palette.accentCyan else palette.border, RoundedCornerShape(4.dp)),
        ) {
          Icon(
            imageVector = Icons.Filled.Straighten,
            contentDescription = tr("Линейка расстояний и курса", "Distance & bearing ruler", "Aralyk we ugur çyzgyjy"),
            tint = if (rulerEnabled) palette.accentCyan else palette.textPrimary,
          )
        }
        IconButton(
          onClick = { camera = camera.copy(zoom = (camera.zoom + 0.8).coerceAtMost(10.0)) },
          modifier = Modifier
            .size(48.dp)
            .background(palette.panelSurface.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
            .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
        ) {
          Icon(Icons.Filled.Add, contentDescription = tr("Приблизить", "Zoom in"), tint = palette.textPrimary)
        }
        IconButton(
          onClick = { camera = camera.copy(zoom = (camera.zoom - 0.8).coerceAtLeast(2.0)) },
          modifier = Modifier
            .size(48.dp)
            .background(palette.panelSurface.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
            .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
        ) {
          Icon(Icons.Filled.Remove, contentDescription = tr("Отдалить", "Zoom out"), tint = palette.textPrimary)
        }
        IconButton(
          onClick = {
            camera = camera.copy(centerLat = activeStation.latitude, centerLon = activeStation.longitude, zoom = 5.5)
            loadTimeline(targetLat = activeStation.latitude, targetLon = activeStation.longitude, targetZoom = 5.5)
          },
          modifier = Modifier
            .size(48.dp)
            .background(palette.panelSurface.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
            .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
        ) {
          Icon(Icons.Filled.CenterFocusStrong, contentDescription = tr("Центр на аэродром", "Center on airport"), tint = palette.metarAmber)
        }
      }

      // Realistic dBZ Colorbar & Attribution Pill at bottom-left
      Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(8.dp)
          .background(palette.panelSurface.copy(alpha = 0.90f), RoundedCornerShape(6.dp))
          .border(1.dp, palette.border, RoundedCornerShape(6.dp))
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .width(86.dp)
              .heightIn(min = 7.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(
                Brush.horizontalGradient(
                  listOf(
                    Color(0xFF38BDF8),
                    Color(0xFF22C55E),
                    Color(0xFFFACC15),
                    Color(0xFFEF4444),
                    Color(0xFFEC4899),
                  ),
                ),
              ),
          )
          Text(
            text = tr("dBZ: Слаб → Сильн / TS", "dBZ: Light → Heavy / TS", "dBZ: Ýeňil → Güýçli / TS"),
            color = palette.textPrimary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }
        val layerAttr = when (layerStyle) {
          MapLayerStyle.ESRI_SATELLITE -> "Esri World Imagery · NASA / RainViewer / Open-Meteo"
          MapLayerStyle.OSM -> "OpenStreetMap · RainViewer / Open-Meteo"
          else -> "CartoDB · RainViewer / NASA GIBS / Open-Meteo"
        }
        Text(
          text = layerAttr,
          color = palette.textMuted,
          fontSize = 9.sp,
          fontFamily = FontFamily.Monospace,
        )
      }

      // Compact floating play/timestamp pill when in fullscreen
      if (isMapFullscreen) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.panelSurface.copy(alpha = 0.92f))
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(start = 2.dp, end = 10.dp),
        ) {
          IconButton(
            onClick = { if (frames.size > 1) isPlaying = !isPlaying },
            modifier = Modifier
              .size(48.dp)
              .testTag("radar_fs_play_pause_button"),
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (isPlaying) {
                tr("Пауза анимации радара", "Pause radar animation", "Animasiýany sakla")
              } else {
                tr("Запустить анимацию радара", "Play radar animation", "Animasiýany işlet")
              },
              tint = palette.metarAmber,
            )
          }
          Text(
            text = activeFrame?.timeUtcLabel ?: "--:--Z",
            color = palette.metarAmber,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Live METAR Popup Card when tapping any airport pin on Radar
      val popupStation = popupStationIcao?.let { code -> stations.firstOrNull { it.icao == code } }
      if (popupStation != null) {
        val popupWx = weatherByIcao[popupStation.icao]
        val cat = AirportMapProjection.evaluateFlightCategory(popupWx)
        val catColor = flightCategoryColor(cat)
        Column(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .then(if (isMapFullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
            .padding(start = 8.dp, end = 8.dp, bottom = if (isMapFullscreen) 64.dp else 54.dp)
            .fillMaxWidth()
            .testTag("radar_metar_popup")
            .clip(RoundedCornerShape(8.dp))
            .background(palette.panelSurface.copy(alpha = 0.96f))
            .border(1.4.dp, catColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = popupStation.icao,
              color = palette.metarAmber,
              fontSize = 14.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text = cat.localizedCode(appLanguage),
              color = catColor,
              fontSize = 10.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier
                .background(catColor.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
                .border(0.8.dp, catColor, RoundedCornerShape(3.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
            )
            Text(
              text = popupStation.localizedCity(appLanguage),
              color = palette.textSecondary,
              fontSize = 11.5.sp,
              maxLines = 1,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { popupStationIcao = null },
              modifier = Modifier
                .size(48.dp)
                .testTag("radar_metar_popup_close"),
            ) {
              Icon(Icons.Filled.Close, contentDescription = tr("Закрыть", "Close", "Ýap"), tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
          }
          val wxLine = if (popupWx != null && popupWx.observationTimeUtc != "--:--Z") {
            val wDir = popupWx.wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
            val wSpd = UnitConverter.formatWindSpeedValue(popupWx.wind.speedKt, windUnit)
            val wU = windUnit.localizedLabel(appLanguage)
            val tStr = popupWx.temperatureC?.let { "$it°C" } ?: "—"
            val qStr = popupWx.qnhHpa?.let {
              val (pVal, pLbl) = UnitConverter.formatPressurePrimary(it, popupWx.qnhInHg, pressureUnit)
              "$pVal $pLbl"
            } ?: "—"
            "${popupWx.observationTimeUtc} · $wDir $wSpd $wU · $tStr · QNH $qStr"
          } else {
            tr("METAR не загружен", "No METAR loaded", "METAR ýüklenmedi")
          }
          Text(
            text = wxLine,
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          if (popupWx != null && popupWx.rawMetar.isNotBlank()) {
            Text(
              text = popupWx.rawMetar,
              color = palette.metarAmber,
              fontSize = 10.5.sp,
              fontFamily = FontFamily.Monospace,
              maxLines = 2,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(palette.buttonActiveBackground)
              .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp))
              .clickable {
                popupStationIcao = null
                onSelectStationOnBoard(popupStation.icao)
              }
              .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Icon(Icons.Filled.FlightTakeoff, contentDescription = null, tint = palette.metarAmber, modifier = Modifier.size(16.dp))
            Text(
              text = tr("Открыть ${popupStation.icao} на табло", "Open ${popupStation.icao} on Board", "${popupStation.icao} tagtada aç"),
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }

    // Bottom Playback & UTC Frame Timeline Bar
    if (!isMapFullscreen) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.panelSurface)
        .border(1.dp, palette.border)
        .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
      IconButton(
        onClick = { if (frames.size > 1) isPlaying = !isPlaying },
        modifier = Modifier
          .size(48.dp)
          .testTag("radar_play_pause_button"),
      ) {
        Icon(
          imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
          contentDescription = if (isPlaying) {
            tr("Пауза анимации радара", "Pause radar animation")
          } else {
            tr("Запустить анимацию радара", "Play radar animation")
          },
          tint = palette.metarAmber,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Slider(
          value = safeIdx.toFloat(),
          onValueChange = { v ->
            isPlaying = false
            val nextIdx = v.roundToInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            frameIndex = nextIdx
            sweepAngleDeg = (nextIdx * 34f + 24f) % 360f
          },
          valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
          enabled = frames.size > 1,
          modifier = Modifier.testTag("radar_timeline_slider"),
        )
        Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = frames.firstOrNull()?.timeUtcLabel ?: "--:--Z",
            color = palette.textMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
          )
          Text(
            text = activeFrame?.timeUtcLabel ?: tr("Ожидание кадров…", "Waiting for frames…"),
            color = palette.metarAmber,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = frames.lastOrNull()?.timeUtcLabel ?: "--:--Z",
            color = palette.textMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }
    }
    }
  }

  if (showApiSettingsDialog) {
    var draftMode by remember(showApiSettingsDialog) { mutableStateOf(sourceMode) }
    var draftKey by remember(showApiSettingsDialog) { mutableStateOf(owmApiKey) }

    AlertDialog(
      onDismissRequest = { showApiSettingsDialog = false },
      containerColor = palette.panelSurface,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textPrimary,
      title = {
        Text(
          text = tr("Источник метеорадара и API", "Weather Radar Source & API", "Howa radarynyň çeşmesi we API"),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        ) {
          Text(
            text = tr(
              "Режимы «Авто», «RainViewer (до Z7)», «LibreWXR» и «NASA GIBS» + явления Open-Meteo (ветер, грозы, облачность, давление) работают бесплатно БЕЗ API-ключа.",
              "Auto, RainViewer (to Z7), LibreWXR & NASA GIBS + Open-Meteo phenomena (wind, storms, clouds, pressure) work for free with NO API key.",
              "Awto, RainViewer (Z7 çenli), LibreWXR we NASA GIBS + Open-Meteo hadysalary (şemal, ýyldyrym, bulut, basyş) API açarsyz mugt işleýär.",
            ),
            color = palette.textSecondary,
            fontSize = 11.5.sp,
          )

          RadarSourceMode.entries.forEach { mode ->
            val selected = draftMode == mode
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                .clickable { draftMode = mode }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
              Text(
                text = mode.localizedFullLabel(appLanguage),
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
              )
            }
          }

          if (draftMode == RadarSourceMode.OPENWEATHER) {
            Text(
              text = tr(
                "Бесплатный ключ OpenWeatherMap можно получить после регистрации на openweathermap.org/api (раздел «My API keys»).",
                "A free OpenWeatherMap API key can be created at openweathermap.org/api («My API keys»).",
                "Mugt OpenWeatherMap açaryny openweathermap.org/api sahypasynda («My API keys» bölümi) alyp bilersiňiz.",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
            OutlinedTextField(
              value = draftKey,
              onValueChange = { draftKey = it.trim() },
              label = { Text(tr("OpenWeatherMap API Key (необязательно)", "OpenWeatherMap API Key (optional)", "OpenWeatherMap API açary (hökmany däl)"), fontSize = 11.sp) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            sourceMode = draftMode
            owmApiKey = draftKey.trim()
            prefs.edit()
              .putString("radar_source", sourceMode.id)
              .putString("owm_api_key", owmApiKey)
              .apply()
            showApiSettingsDialog = false
            loadTimeline(sourceMode, owmApiKey)
          },
        ) {
          Text(tr("Применить", "Apply", "Ulan"))
        }
      },
      dismissButton = {
        TextButton(onClick = { showApiSettingsDialog = false }) {
          Text(tr("Закрыть", "Close", "Ýapmak"))
        }
      },
    )
  }
}

private fun DrawScope.drawWindBarb(
  center: Offset,
  directionFromDeg: Int,
  speedKt: Double,
  color: Color,
) {
  val rad = (directionFromDeg - 90.0) * PI / 180.0
  val ux = cos(rad).toFloat()
  val uy = sin(rad).toFloat()
  val shaftLen = 28f
  val tip = Offset(center.x + ux * shaftLen, center.y + uy * shaftLen)
  drawLine(color = color, start = center, end = tip, strokeWidth = 2.2f, cap = StrokeCap.Round)

  // Perpendicular clockwise for Northern Hemisphere barbs
  val px = -uy
  val py = ux
  var rem = speedKt.roundToInt().coerceAtLeast(0)
  var posAlong = 0f

  while (rem >= 50 && posAlong < shaftLen - 6f) {
    val base1 = Offset(tip.x - ux * posAlong, tip.y - uy * posAlong)
    val base2 = Offset(tip.x - ux * (posAlong + 7f), tip.y - uy * (posAlong + 7f))
    val outer = Offset(base1.x + px * 10f - ux * 3.5f, base1.y + py * 10f - uy * 3.5f)
    drawLine(color = color, start = base1, end = outer, strokeWidth = 2.5f)
    drawLine(color = color, start = outer, end = base2, strokeWidth = 2.5f)
    rem -= 50
    posAlong += 9f
  }
  while (rem >= 10 && posAlong < shaftLen - 4f) {
    val base = Offset(tip.x - ux * posAlong, tip.y - uy * posAlong)
    val end = Offset(base.x + px * 9.5f + ux * 2.5f, base.y + py * 9.5f + uy * 2.5f)
    drawLine(color = color, start = base, end = end, strokeWidth = 2.0f, cap = StrokeCap.Round)
    rem -= 10
    posAlong += 5.5f
  }
  if (rem >= 5 && posAlong < shaftLen - 2f) {
    val base = Offset(tip.x - ux * posAlong, tip.y - uy * posAlong)
    val end = Offset(base.x + px * 5.5f + ux * 1.5f, base.y + py * 5.5f + uy * 1.5f)
    drawLine(color = color, start = base, end = end, strokeWidth = 2.0f, cap = StrokeCap.Round)
  }
}

private fun DrawScope.drawRadarBadge(
  textMeasurer: TextMeasurer,
  text: String,
  center: Offset,
  bgColor: Color,
  textColor: Color,
) {
  val measured = textMeasurer.measure(
    text = text,
    style = TextStyle(
      color = textColor,
      fontSize = 9.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
    ),
  )
  val padX = 4f
  val padY = 2f
  val boxW = measured.size.width + padX * 2f
  val boxH = measured.size.height + padY * 2f
  val left = center.x - boxW / 2f
  val top = center.y - boxH / 2f
  drawRoundRect(
    color = bgColor,
    topLeft = Offset(left, top),
    size = Size(boxW, boxH),
    cornerRadius = CornerRadius(4f, 4f),
  )
  drawText(
    textLayoutResult = measured,
    topLeft = Offset(left + padX, top + padY),
  )
}
