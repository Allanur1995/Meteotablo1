package com.example.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BackupRestoreSummary
import com.example.data.DataSourceMode
import com.example.data.ServerConfig
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.WeatherExportPayload
import com.example.domain.WeatherReportFormatter
import com.example.export.AndroidWeatherReportExporter
import com.example.notifications.AlertFeedbackHelper
import com.example.notifications.AlertSpeechFormatter
import com.example.notifications.AlertSpeechReader
import com.example.model.AircraftTypePreset
import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.FavoriteRunway
import com.example.model.PressureUnit
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherAlertSeverity
import com.example.model.WindSpeedUnit
import com.example.ui.components.AirportSearchBar
import com.example.ui.components.BestRunwayRecommendationStrip
import com.example.ui.components.BoardStationHeaderStrip
import com.example.ui.components.BoardUtcClockHeader
import com.example.ui.components.CenterWeatherPanel
import com.example.ui.components.CompactTafTimelineStrip
import com.example.ui.components.CrosswindCalculatorDialog
import com.example.ui.components.CustomActiveRunwayDialog
import com.example.ui.components.DaylightProgressBar
import com.example.ui.components.DualRunwayWindRosePanel
import com.example.ui.components.ExportWeatherDialog
import com.example.ui.components.FavoriteAirportsStrip
import com.example.ui.components.FlightOpsHubScreen
import com.example.ui.components.LogViewerDialog
import com.example.ui.components.RunwaySafetyMatrixDialog
import com.example.ui.components.MetarTafFooter
import com.example.ui.components.MeteoTopToolbar
import com.example.ui.components.PressureConversionUtilityDialog
import com.example.ui.components.RecentSearchesStrip
import com.example.ui.components.RunwayColumnPanel
import com.example.ui.components.RunwayManagerDialog
import com.example.ui.components.SigmetAlertsDialog
import com.example.ui.components.StationAndMetarDialog
import com.example.ui.components.WeatherAlertsDialog
import com.example.ui.components.calculateRunwayWindComponents
import com.example.domain.VoiceAerodromeAction
import com.example.domain.VoiceAerodromeCommandResult
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import com.example.viewmodel.MeteoUiState
import com.example.viewmodel.MeteoViewModel
import java.util.Locale

@Composable
fun MeteoTabloScreen(
  viewModel: MeteoViewModel,
  onFullscreenChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  MeteoTabloContent(
    uiState = uiState,
    onRefresh = viewModel::refresh,
    onToggleNight = viewModel::toggleNightMode,
    onSetNightMode = viewModel::setNightMode,
    onSelectThemeMode = viewModel::setThemeMode,
    onSelectAppLanguage = viewModel::setAppLanguage,
    onToggleFullscreen = {
      val next = !uiState.isFullscreen
      viewModel.toggleFullscreen()
      onFullscreenChanged(next)
    },
    onSelectRunwayPair = viewModel::selectRunwayPair,
    onSelectLeftRunwayEnd = viewModel::selectLeftRunwayEnd,
    onSelectRightRunwayEnd = viewModel::selectRightRunwayEnd,
    onSelectCustomActiveRunwayHeading = viewModel::selectCustomActiveRunwayHeading,
    onSelectStation = viewModel::selectStation,
    onApplyCustomMetar = viewModel::applyCustomMetar,
    onToggleWindUnit = viewModel::toggleWindUnit,
    onSelectWindUnit = viewModel::setWindUnit,
    onTogglePressureUnit = viewModel::togglePressureUnit,
    onSelectPressureUnit = viewModel::setPressureUnit,
    onToggleCloudAltitudeUnit = viewModel::toggleCloudAltitudeUnit,
    onSelectCloudAltitudeUnit = viewModel::setCloudAltitudeUnit,
    onToggleVisibilityUnit = viewModel::toggleVisibilityUnit,
    onSelectVisibilityUnit = viewModel::setVisibilityUnit,
    onSelectUnitSystem = viewModel::applyUnitSystem,
    onToggleAutoRefresh = viewModel::setAutoRefreshEnabled,
    onSelectAutoRefreshInterval = viewModel::setAutoRefreshInterval,
    onToggleFavorite = viewModel::toggleFavorite,
    onAddFavorite = { icao -> viewModel.addFavorite(icao, selectAfterAdd = true) },
    onRemoveFavorite = viewModel::removeFavorite,
    onSelectSourceMode = { mode -> viewModel.setDataSourceMode(mode, fetchNow = true) },
    onSaveServerConfig = { cfg -> viewModel.updateServerConfig(cfg, fetchNow = true) },
    onSaveCurrentSetup = viewModel::saveCurrentSetup,
    onApplySavedPreset = viewModel::applySavedPreset,
    onDeleteSavedPreset = viewModel::deleteSavedPreset,
    onUpdateAlertConfig = viewModel::updateAlertConfig,
    onCheckFavoritesNow = viewModel::checkFavoritesWeatherNow,
    onOpenAlertStation = viewModel::openAlertStation,
    onMarkAllAlertsRead = viewModel::markAllAlertsRead,
    onClearAlerts = viewModel::clearWeatherAlerts,
    onDismissWeatherAlertBanner = viewModel::dismissLatestWeatherAlert,
    onDismissBanner = viewModel::dismissBanner,
    onRefreshMapWeather = viewModel::refreshMapWeather,
    onRefreshMapStation = viewModel::fetchStationWeatherForMap,
    onLoad24hHistory = viewModel::load24hHistory,
    onSelectD3TrendAirport = { icao -> viewModel.selectD3TrendAirport(icao) },
    onLoad24hHistoryForIcao = { icao -> viewModel.load24hHistoryForIcao(icao, force = true) },
    onDetectGpsLocation = viewModel::detectLocationAndUpdateWeather,
    onFetchByCoordinates = { lat, lon -> viewModel.fetchWeatherByCoordinates(lat, lon) },
    onToggleVfrMonitoredAirport = viewModel::toggleVfrMonitoredAirport,
    onSetVfrMonitorAllFavorites = viewModel::setVfrMonitorAllFavorites,
    onCheckVfrNow = viewModel::checkVfrMinimumsNow,
    onClearRecentSearches = viewModel::clearRecentSearches,
    onAddRunwayPair = viewModel::addRunwayPair,
    onRemoveRunwayPair = viewModel::removeRunwayPair,
    onResetRunwaysToDefault = viewModel::resetRunwaysToDefault,
    onAddFavoriteRunway = { icao, des, hdg, note -> viewModel.addFavoriteRunway(icao, des, hdg, note, selectAfterAdd = true) },
    onRemoveFavoriteRunway = viewModel::removeFavoriteRunway,
    onToggleActiveRunwayFavorite = viewModel::toggleActiveRunwayFavorite,
    onSelectFavoriteRunway = viewModel::selectFavoriteRunway,
    onRefreshSigmets = { viewModel.refreshSigmets() },
    onRefreshNotams = { viewModel.refreshNotams() },
    onApplyCustomNotamFeed = viewModel::applyCustomNotamFeed,
    onGenerateAiBriefing = viewModel::generateAiBriefing,
    onFetchRouteWeather = viewModel::fetchRouteWeather,
    onRefreshComparison = viewModel::refreshComparisonAirports,
    onExportBackupJson = viewModel::exportBackupJson,
    onImportBackupJson = viewModel::importBackupJson,
    onToggleAutoThemeBySun = viewModel::setAutoThemeBySun,
    onToggleKeepScreenAwake = viewModel::setKeepScreenAwake,
    onCockpitDimLevelChange = viewModel::setCockpitDimLevel,
    onTasOverrideChange = viewModel::setRouteCruiseTasOverride,
    onSaveRoute = viewModel::saveRoute,
    onDeleteSavedRoute = viewModel::deleteSavedRoute,
    onAddShiftNote = { note -> viewModel.addShiftNote(note) },
    onClearShiftLogs = viewModel::clearShiftLogs,
    modifier = modifier,
  )
}

@Composable
fun MeteoTabloContent(
  uiState: MeteoUiState,
  onRefresh: () -> Unit,
  onToggleNight: () -> Unit,
  onSetNightMode: (Boolean) -> Unit = {},
  onSelectThemeMode: (CockpitThemeMode) -> Unit = {},
  onSelectAppLanguage: (AppLanguage) -> Unit = {},
  onToggleFullscreen: () -> Unit,
  onSelectRunwayPair: (Int) -> Unit,
  onSelectLeftRunwayEnd: (Int) -> Unit = {},
  onSelectRightRunwayEnd: (Int) -> Unit = {},
  onSelectCustomActiveRunwayHeading: (Boolean, Int, String?, Boolean) -> Unit = { _, _, _, _ -> },
  onSelectStation: (String) -> Unit,
  onApplyCustomMetar: (String, String) -> Unit,
  onToggleWindUnit: () -> Unit,
  onSelectWindUnit: (WindSpeedUnit) -> Unit,
  onTogglePressureUnit: () -> Unit,
  onSelectPressureUnit: (PressureUnit) -> Unit,
  onToggleCloudAltitudeUnit: () -> Unit = {},
  onSelectCloudAltitudeUnit: (CloudAltitudeUnit) -> Unit = {},
  onToggleVisibilityUnit: () -> Unit = {},
  onSelectVisibilityUnit: (VisibilityUnit) -> Unit = {},
  onSelectUnitSystem: (UnitSystem) -> Unit = {},
  onToggleAutoRefresh: (Boolean) -> Unit = {},
  onSelectAutoRefreshInterval: (Int) -> Unit = {},
  onToggleFavorite: (String) -> Unit,
  onAddFavorite: (String) -> Unit,
  onRemoveFavorite: (String) -> Unit,
  onSelectSourceMode: (DataSourceMode) -> Unit,
  onSaveServerConfig: (ServerConfig) -> Unit,
  onSaveCurrentSetup: (String?) -> Unit = {},
  onApplySavedPreset: (String) -> Unit = {},
  onDeleteSavedPreset: (String) -> Unit = {},
  onUpdateAlertConfig: (WeatherAlertConfig) -> Unit = {},
  onCheckFavoritesNow: () -> Unit = {},
  onOpenAlertStation: (String) -> Unit = {},
  onMarkAllAlertsRead: () -> Unit = {},
  onClearAlerts: () -> Unit = {},
  onDismissWeatherAlertBanner: () -> Unit = {},
  onDismissBanner: () -> Unit,
  onRefreshMapWeather: () -> Unit = {},
  onRefreshMapStation: (String) -> Unit = {},
  onLoad24hHistory: (Boolean) -> Unit = {},
  onSelectD3TrendAirport: (String) -> Unit = {},
  onLoad24hHistoryForIcao: (String) -> Unit = {},
  onDetectGpsLocation: () -> Unit = {},
  onFetchByCoordinates: (Double, Double) -> Unit = { _, _ -> },
  onToggleVfrMonitoredAirport: (String) -> Unit = {},
  onSetVfrMonitorAllFavorites: (Boolean) -> Unit = {},
  onCheckVfrNow: () -> Unit = {},
  onClearRecentSearches: () -> Unit = {},
  onAddRunwayPair: (String, Int) -> Unit = { _, _ -> },
  onRemoveRunwayPair: (Int) -> Unit = {},
  onResetRunwaysToDefault: () -> Unit = {},
  onAddFavoriteRunway: (String, String, Int, String) -> Unit = { _, _, _, _ -> },
  onRemoveFavoriteRunway: (String) -> Unit = {},
  onToggleActiveRunwayFavorite: () -> Unit = {},
  onSelectFavoriteRunway: (String) -> Unit = {},
  onRefreshSigmets: () -> Unit = {},
  onRefreshNotams: () -> Unit = {},
  onApplyCustomNotamFeed: (String) -> Unit = {},
  onGenerateAiBriefing: () -> Unit = {},
  onFetchRouteWeather: (String, String, String?) -> Unit = { _, _, _ -> },
  onRefreshComparison: (List<String>) -> Unit = {},
  onExportBackupJson: () -> String = { "" },
  onImportBackupJson: (String) -> Result<BackupRestoreSummary> = { Result.failure(IllegalStateException("Unavailable")) },
  onToggleAutoThemeBySun: (Boolean) -> Unit = {},
  onToggleKeepScreenAwake: (Boolean) -> Unit = {},
  onCockpitDimLevelChange: (Float) -> Unit = {},
  onTasOverrideChange: (Int?) -> Unit = {},
  onSaveRoute: (String, List<String>, Int?) -> Unit = { _, _, _ -> },
  onDeleteSavedRoute: (String) -> Unit = {},
  onAddShiftNote: (String) -> Unit = {},
  onClearShiftLogs: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val context = LocalContext.current
  val bannerSpeechReader = remember(context) { AlertSpeechReader(context) }
  val isBannerSpeaking by bannerSpeechReader.isSpeaking.collectAsState()
  val activeBannerUtteranceId by bannerSpeechReader.activeUtteranceId.collectAsState()
  DisposableEffect(bannerSpeechReader) {
    onDispose { bannerSpeechReader.shutdown() }
  }
  val boardScrollState = rememberScrollState()
  var showStationDialog by remember { mutableStateOf(false) }
  var stationDialogInitialTab by remember { mutableIntStateOf(0) }
  var showLogDialog by remember { mutableStateOf(false) }
  var showAlertsDialog by remember { mutableStateOf(false) }
  var showRunway3dPreview by remember { mutableStateOf(false) }
  var showMetarTable by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showMapScreen by remember { mutableStateOf(false) }
  var showRadarScreen by remember { mutableStateOf(false) }
  var showHistory24h by remember { mutableStateOf(false) }
  var showThresholdConfig by remember { mutableStateOf(false) }
  var showExportDialog by remember { mutableStateOf(false) }
  var showDecoderScreen by remember { mutableStateOf(false) }
  var showPressureUtility by remember { mutableStateOf(false) }
  var showDualWindRose by remember { mutableStateOf(false) }
  var showMyAirportsScreen by remember { mutableStateOf(false) }
  var showD3TrendsScreen by remember { mutableStateOf(false) }
  var showCrosswindCalculator by remember { mutableStateOf(false) }
  var showRunwayManagerDialog by remember { mutableStateOf(false) }
  var showSigmetDialog by remember { mutableStateOf(false) }
  var showAbbreviationsScreen by remember { mutableStateOf(false) }
  var showFlightOpsHub by remember { mutableStateOf(false) }
  var showComparisonScreen by remember { mutableStateOf(false) }
  var showNotamScreen by remember { mutableStateOf(false) }
  var showSectionsHub by remember { mutableStateOf(false) }
  var showShiftLogbookScreen by remember { mutableStateOf(false) }
  var showRunwayMatrixDialog by remember { mutableStateOf(false) }
  var customRunwayDialogSideIsLeft by remember { mutableStateOf<Boolean?>(null) }

  fun buildCurrentExportPayload(): WeatherExportPayload = WeatherExportPayload(
    station = uiState.station,
    weather = uiState.weather,
    primaryRunwayCalc = uiState.primaryRunwayCalc,
    reciprocalRunwayCalc = uiState.reciprocalRunwayCalc,
    windUnit = uiState.windUnit,
    pressureUnit = uiState.pressureUnit,
    windTrend = uiState.windTrend,
    qnhTrend24h = uiState.qnhTrend24h,
    weatherHistory24h = uiState.weatherHistory24h,
    surfaceCondition = uiState.alertConfig.resolvedSurfaceCondition(),
  )

  fun launchWeatherShareSheet() {
    val payload = buildCurrentExportPayload()
    val summaryText = WeatherReportFormatter.buildTextSummary(payload, language = uiState.appLanguage)
    val shareTitle = com.example.domain.LocalizationManager.pick(
      uiState.appLanguage,
      "Поделиться сводкой ${uiState.station.icao}",
      "Share weather report ${uiState.station.icao}",
      "${uiState.station.icao} howa hasabatyny paýlaş",
    )
    runCatching {
      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "METEO ${uiState.station.icao} (${uiState.weather.observationTimeUtc})")
        putExtra(Intent.EXTRA_TEXT, summaryText)
      }
      context.startActivity(
        Intent.createChooser(shareIntent, shareTitle),
      )
    }
  }

  fun launchShiftBriefPdfShare() {
    val payload = buildCurrentExportPayload()
    AndroidWeatherReportExporter.shareShiftBriefingPdf(context, payload, uiState.appLanguage)
      .onFailure {
        launchWeatherShareSheet()
      }
  }

  if (showShiftLogbookScreen) {
    ShiftLogbookScreen(
      shiftLogs = uiState.shiftLogs,
      activeIcao = uiState.station.icao,
      isFullscreen = uiState.isFullscreen,
      onAddNote = onAddShiftNote,
      onClearLogs = onClearShiftLogs,
      onBack = { showShiftLogbookScreen = false },
      modifier = modifier,
    )
  } else if (showNotamScreen) {
    NotamScreen(
      station = uiState.station,
      notices = uiState.notamNotices,
      isLoading = uiState.isLoadingNotams,
      statusMessage = uiState.notamStatusMessage,
      isFullscreen = uiState.isFullscreen,
      onRefresh = onRefreshNotams,
      onApplyRawNotamFeed = onApplyCustomNotamFeed,
      onBack = { showNotamScreen = false },
      modifier = modifier,
    )
  } else if (showAbbreviationsScreen) {
    WeatherAbbreviationsScreen(
      isFullscreen = uiState.isFullscreen,
      onBack = { showAbbreviationsScreen = false },
      modifier = modifier,
    )
  } else if (showDecoderScreen) {
    MetarTafDecoderScreen(
      station = uiState.station,
      weather = uiState.weather,
      isFullscreen = uiState.isFullscreen,
      onBack = { showDecoderScreen = false },
      modifier = modifier,
    )
  } else if (showThresholdConfig) {
    ThresholdConfigScreen(
      station = uiState.station,
      weather = uiState.weather,
      windUnit = uiState.windUnit,
      alertConfig = uiState.alertConfig,
      isFullscreen = uiState.isFullscreen,
      onUpdateAlertConfig = onUpdateAlertConfig,
      onBack = { showThresholdConfig = false },
      modifier = modifier,
    )
  } else if (showHistory24h) {
    WeatherHistory24hScreen(
      station = uiState.station,
      entries = uiState.weatherHistory24h,
      qnhTrend = uiState.qnhTrend24h,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      alertConfig = uiState.alertConfig,
      isFullscreen = uiState.isFullscreen,
      isLoading = uiState.isLoadingHistory,
      cloudAltitudeUnit = uiState.cloudAltitudeUnit,
      visibilityUnit = uiState.visibilityUnit,
      statusMessage = uiState.historyStatusMessage,
      onBack = { showHistory24h = false },
      onRefresh24h = { onLoad24hHistory(true) },
      onToggleWindUnit = onToggleWindUnit,
      onTogglePressureUnit = onTogglePressureUnit,
      onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
      onToggleVisibilityUnit = onToggleVisibilityUnit,
      onSelectUnitSystem = onSelectUnitSystem,
      onOpenThresholdConfig = { showThresholdConfig = true },
      onOpenExportDialog = { showExportDialog = true },
      modifier = modifier,
    )
  } else if (showSettings) {
    SettingsScreen(
      station = uiState.station,
      weather = uiState.weather,
      primaryRunwayCalc = uiState.primaryRunwayCalc,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      cloudAltitudeUnit = uiState.cloudAltitudeUnit,
      visibilityUnit = uiState.visibilityUnit,
      isNightMode = uiState.isNightMode,
      themeMode = uiState.themeMode,
      appLanguage = uiState.appLanguage,
      isFullscreen = uiState.isFullscreen,
      alertConfig = uiState.alertConfig,
      autoRefreshEnabled = uiState.autoRefreshEnabled,
      autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
      autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
      onBack = { showSettings = false },
      onSelectUnitSystem = onSelectUnitSystem,
      onSelectWindUnit = onSelectWindUnit,
      onSelectPressureUnit = onSelectPressureUnit,
      onSelectCloudAltitudeUnit = onSelectCloudAltitudeUnit,
      onSelectVisibilityUnit = onSelectVisibilityUnit,
      onToggleNight = onToggleNight,
      onSetNightMode = onSetNightMode,
      onSelectThemeMode = onSelectThemeMode,
      onSelectAppLanguage = onSelectAppLanguage,
      onToggleFullscreen = onToggleFullscreen,
      onToggleAutoRefresh = onToggleAutoRefresh,
      onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
      onUpdateAlertConfig = onUpdateAlertConfig,
      onOpenServerSettings = {
        stationDialogInitialTab = 2
        showStationDialog = true
      },
      onOpenAlertsSettings = { showAlertsDialog = true },
      onOpenThresholdConfig = { showThresholdConfig = true },
      onOpenHistory24h = {
        showHistory24h = true
        onLoad24hHistory(false)
      },
      onOpenExportDialog = { showExportDialog = true },
      onOpenDecoder = { showDecoderScreen = true },
      onOpenAbbreviations = { showAbbreviationsScreen = true },
      onOpenPressureUtility = { showPressureUtility = true },
      onOpenManageRunways = { showRunwayManagerDialog = true },
      selectedRunwayIndex = uiState.selectedRunwayPairIndex,
      onSelectRunwayPair = onSelectRunwayPair,
      onAddRunwayPair = onAddRunwayPair,
      onRemoveRunwayPair = onRemoveRunwayPair,
      onResetRunwaysToDefault = onResetRunwaysToDefault,
      onExportBackupJson = onExportBackupJson,
      onImportBackupJson = onImportBackupJson,
      autoThemeBySun = uiState.autoThemeBySun,
      keepScreenAwake = uiState.keepScreenAwake,
      onToggleAutoThemeBySun = onToggleAutoThemeBySun,
      onToggleKeepScreenAwake = onToggleKeepScreenAwake,
      cockpitDimLevel = uiState.cockpitDimLevel,
      onCockpitDimLevelChange = onCockpitDimLevelChange,
      modifier = modifier,
    )
    if (showStationDialog) {
      StationAndMetarDialog(
        currentStation = uiState.station,
        currentMetar = uiState.weather.rawMetar,
        currentTaf = uiState.weather.rawTaf,
        windUnit = uiState.windUnit,
        pressureUnit = uiState.pressureUnit,
        favoriteIcaos = uiState.favoriteIcaos,
        serverConfig = uiState.serverConfig,
        selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
        savedPresets = uiState.savedPresets,
        onSaveCurrentSetup = onSaveCurrentSetup,
        onApplySavedPreset = onApplySavedPreset,
        onDeleteSavedPreset = onDeleteSavedPreset,
        onSelectStation = onSelectStation,
        onApplyCustomMetar = onApplyCustomMetar,
        onSelectWindUnit = onSelectWindUnit,
        onSelectPressureUnit = onSelectPressureUnit,
        onToggleFavorite = onToggleFavorite,
        onSaveServerConfig = onSaveServerConfig,
        onDismiss = { showStationDialog = false },
        initialTab = stationDialogInitialTab,
        autoRefreshEnabled = uiState.autoRefreshEnabled,
        autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
        autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
        onToggleAutoRefresh = onToggleAutoRefresh,
        onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
      )
    }
    if (showAlertsDialog) {
      WeatherAlertsDialog(
        favoriteIcaos = uiState.favoriteIcaos,
        alertConfig = uiState.alertConfig,
        alerts = uiState.weatherAlerts,
        isCheckingFavorites = uiState.isCheckingFavorites,
        onUpdateConfig = onUpdateAlertConfig,
        onCheckFavoritesNow = onCheckFavoritesNow,
        onOpenAlertStation = onOpenAlertStation,
        onMarkAllRead = onMarkAllAlertsRead,
        onClearAlerts = onClearAlerts,
        onDismiss = { showAlertsDialog = false },
        onToggleVfrMonitoredAirport = onToggleVfrMonitoredAirport,
        onSetVfrMonitorAllFavorites = onSetVfrMonitorAllFavorites,
        onCheckVfrNow = onCheckVfrNow,
      )
    }
  } else if (showMetarTable) {
    MetarTableScreen(
      station = uiState.station,
      weather = uiState.weather,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      favoriteIcaos = uiState.favoriteIcaos,
      isCurrentFavorite = uiState.isCurrentStationFavorite,
      isFullscreen = uiState.isFullscreen,
      cloudAltitudeUnit = uiState.cloudAltitudeUnit,
      visibilityUnit = uiState.visibilityUnit,
      windTrend = uiState.windTrend,
      activeRunway = uiState.primaryRunwayCalc,
      reciprocalRunway = uiState.reciprocalRunwayCalc,
      selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
      alertConfig = uiState.alertConfig,
      qnhTrend24h = uiState.qnhTrend24h,
      onBack = { showMetarTable = false },
      onEditRawMetar = { showStationDialog = true },
      onToggleWindUnit = onToggleWindUnit,
      onTogglePressureUnit = onTogglePressureUnit,
      onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
      onToggleVisibilityUnit = onToggleVisibilityUnit,
      onSelectUnitSystem = onSelectUnitSystem,
      onSelectRunwayPair = onSelectRunwayPair,
      onToggleFavorite = { onToggleFavorite(uiState.station.icao) },
      onSelectFavoriteStation = onSelectStation,
      onAddFavorite = onAddFavorite,
      onRemoveFavorite = onRemoveFavorite,
      favoriteRunways = uiState.favoriteRunways,
      onSelectFavoriteRunway = onSelectFavoriteRunway,
      onToggleActiveRunwayFavorite = onToggleActiveRunwayFavorite,
      onAddFavoriteRunway = onAddFavoriteRunway,
      onRemoveFavoriteRunway = onRemoveFavoriteRunway,
      onOpenThresholdConfig = { showThresholdConfig = true },
      onOpenHistory24h = {
        showHistory24h = true
        onLoad24hHistory(false)
      },
      onOpenExportDialog = { showExportDialog = true },
      onOpenDecoder = { showDecoderScreen = true },
      onOpenPressureUtility = { showPressureUtility = true },
      weatherHistory24h = uiState.weatherHistory24h,
      onApplyCustomMetar = onApplyCustomMetar,
      metarFetchSeq = uiState.metarFetchSeq,
      autoRefreshEnabled = uiState.autoRefreshEnabled,
      autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
      autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
      nextAutoRefreshEpochMs = uiState.nextAutoRefreshEpochMs,
      lastAutoRefreshUtc = uiState.lastAutoRefreshUtc,
      isLoading = uiState.isLoading,
      onToggleAutoRefresh = onToggleAutoRefresh,
      onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
      onRefreshNow = onRefresh,
      onOpen3dPreview = { showRunway3dPreview = true },
      modifier = modifier,
    )
    if (showRunway3dPreview) {
      com.example.ui.components.Runway3dLightingPreviewDialog(
        station = uiState.station,
        weather = uiState.weather,
        runwayDesignator = uiState.primaryRunwayCalc.designator,
        runwayHeadingDeg = uiState.primaryRunwayCalc.headingDeg,
        alertConfig = uiState.alertConfig,
        windUnit = uiState.windUnit,
        isNightMode = uiState.isNightMode,
        onSelectSurfaceCondition = { surface ->
          onUpdateAlertConfig(uiState.alertConfig.copy(runwaySurfaceConditionId = surface.id))
        },
        onDismiss = { showRunway3dPreview = false },
      )
    }
    if (showStationDialog) {
      StationAndMetarDialog(
        currentStation = uiState.station,
        currentMetar = uiState.weather.rawMetar,
        currentTaf = uiState.weather.rawTaf,
        windUnit = uiState.windUnit,
        pressureUnit = uiState.pressureUnit,
        favoriteIcaos = uiState.favoriteIcaos,
        serverConfig = uiState.serverConfig,
        selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
        savedPresets = uiState.savedPresets,
        onSaveCurrentSetup = onSaveCurrentSetup,
        onApplySavedPreset = onApplySavedPreset,
        onDeleteSavedPreset = onDeleteSavedPreset,
        onSelectStation = onSelectStation,
        onApplyCustomMetar = onApplyCustomMetar,
        onSelectWindUnit = onSelectWindUnit,
        onSelectPressureUnit = onSelectPressureUnit,
        onToggleFavorite = onToggleFavorite,
        onSaveServerConfig = onSaveServerConfig,
        onDismiss = { showStationDialog = false },
        autoRefreshEnabled = uiState.autoRefreshEnabled,
        autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
        autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
        onToggleAutoRefresh = onToggleAutoRefresh,
        onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
      )
    }
  } else if (showMapScreen) {
    AirportMapScreen(
      stations = uiState.mapStations,
      weatherByIcao = uiState.mapWeatherByIcao,
      activeStationIcao = uiState.station.icao,
      favoriteIcaos = uiState.favoriteIcaos,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      isFullscreen = uiState.isFullscreen,
      isRefreshingMap = uiState.isRefreshingMap,
      loadingMapIcao = uiState.loadingMapIcao,
      isNightMode = uiState.isNightMode,
      onBack = { showMapScreen = false },
      onSelectStationOnBoard = { icao ->
        onSelectStation(icao)
        showMapScreen = false
      },
      onRefreshAll = onRefreshMapWeather,
      onRefreshStation = onRefreshMapStation,
      onToggleFavorite = onToggleFavorite,
      aircraftName = uiState.alertConfig.resolvedAircraftName(uiState.appLanguage),
      aircraftDefaultTasKt = AircraftTypePreset.fromId(uiState.alertConfig.aircraftTypeId).defaultCruiseTasKt,
      routeCruiseTasOverrideKt = uiState.routeCruiseTasOverrideKt,
      savedRoutes = uiState.savedRoutes,
      onTasOverrideChange = onTasOverrideChange,
      onSaveRoute = onSaveRoute,
      onDeleteSavedRoute = onDeleteSavedRoute,
      modifier = modifier,
    )
  } else if (showRadarScreen) {
    WeatherRadarScreen(
      stations = uiState.mapStations,
      activeStation = uiState.station,
      isNightMode = uiState.isNightMode,
      isFullscreen = uiState.isFullscreen,
      onSelectStationOnBoard = { icao ->
        onSelectStation(icao)
        showRadarScreen = false
      },
      onBack = { showRadarScreen = false },
      activeSigmets = uiState.activeSigmets,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      weatherByIcao = uiState.mapWeatherByIcao,
      aircraftName = uiState.alertConfig.resolvedAircraftName(uiState.appLanguage),
      aircraftDefaultTasKt = AircraftTypePreset.fromId(uiState.alertConfig.aircraftTypeId).defaultCruiseTasKt,
      routeCruiseTasOverrideKt = uiState.routeCruiseTasOverrideKt,
      savedRoutes = uiState.savedRoutes,
      onTasOverrideChange = onTasOverrideChange,
      onSaveRoute = onSaveRoute,
      onDeleteSavedRoute = onDeleteSavedRoute,
      modifier = modifier,
    )
  } else if (showMyAirportsScreen) {
    MyAirportsScreen(
      currentStation = uiState.station,
      favoriteIcaos = uiState.favoriteIcaos,
      weatherByIcao = uiState.mapWeatherByIcao,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      isNightMode = uiState.isNightMode,
      isFullscreen = uiState.isFullscreen,
      onSelectStation = onSelectStation,
      onToggleCurrentAirport = { onToggleFavorite(uiState.station.icao) },
      onAddAirport = onAddFavorite,
      onRemoveAirport = onRemoveFavorite,
      onOpenMap = {
        showMyAirportsScreen = false
        showMapScreen = true
        onRefreshMapWeather()
      },
      onBack = { showMyAirportsScreen = false },
      modifier = modifier,
    )
  } else if (showD3TrendsScreen) {
    D3TrendsScreen(
      currentStation = uiState.station,
      currentWeather = uiState.weather,
      favoriteIcaos = uiState.favoriteIcaos,
      selectedD3Icao = uiState.selectedD3TrendIcao,
      weatherHistoryByIcao = uiState.weatherHistoryByIcaoMap,
      mapWeatherByIcao = uiState.mapWeatherByIcao,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      isNightMode = uiState.isNightMode,
      isFullscreen = uiState.isFullscreen,
      loadingHistoryIcao = uiState.loadingHistoryIcao,
      onSelectD3Airport = onSelectD3TrendAirport,
      onRefreshD3AirportHistory = onLoad24hHistoryForIcao,
      onOpenHistory24h = {
        showD3TrendsScreen = false
        showHistory24h = true
        onLoad24hHistory(false)
      },
      onOpenExportDialog = { showExportDialog = true },
      onBack = { showD3TrendsScreen = false },
      modifier = modifier,
    )
  } else if (showComparisonScreen) {
    MultiAirportComparisonScreen(
      currentStation = uiState.station,
      currentWeather = uiState.weather,
      favoriteIcaos = uiState.favoriteIcaos,
      mapWeatherByIcao = uiState.mapWeatherByIcao,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      cloudAltitudeUnit = uiState.cloudAltitudeUnit,
      visibilityUnit = uiState.visibilityUnit,
      alertConfig = uiState.alertConfig,
      isRefreshing = uiState.isRefreshingMap,
      isFullscreen = uiState.isFullscreen,
      onBack = { showComparisonScreen = false },
      onRefreshAirports = onRefreshComparison,
      onFetchSingleAirport = onRefreshMapStation,
      onOpenOnBoard = { icao ->
        onSelectStation(icao)
        showComparisonScreen = false
      },
      modifier = modifier,
    )
  } else if (showFlightOpsHub) {
    FlightOpsHubScreen(
      uiState = uiState,
      onBackToBoard = { showFlightOpsHub = false },
      onGenerateAiBriefing = onGenerateAiBriefing,
      onOpenSigmetDialog = {
        showSigmetDialog = true
        onRefreshSigmets()
      },
      onOpenManageRunways = { showRunwayManagerDialog = true },
      onSelectRunwayPair = onSelectRunwayPair,
      onToggleWindUnit = onToggleWindUnit,
      onSelectWindUnit = onSelectWindUnit,
      onOpenFullPressureUtility = { showPressureUtility = true },
      onFetchRouteWeather = onFetchRouteWeather,
      onOpenComparison = {
        showFlightOpsHub = false
        showComparisonScreen = true
      },
      onOpenNotams = {
        showFlightOpsHub = false
        showNotamScreen = true
        onRefreshNotams()
      },
      onOpenMetarTable = {
        showFlightOpsHub = false
        showMetarTable = true
      },
      onShareShiftBriefPdf = { launchShiftBriefPdfShare() },
      modifier = modifier,
    )
  } else {

  val safeModifier = if (uiState.isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 6.dp, vertical = 3.dp),
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 1280.dp)
        .align(Alignment.TopCenter),
    ) {
      val isWideLayout = maxWidth >= 560.dp || maxWidth > maxHeight
      val isCompactHeight = isWideLayout && maxHeight < 520.dp

      Column(
        verticalArrangement = Arrangement.spacedBy(if (isWideLayout) 3.dp else 6.dp),
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(boardScrollState),
      ) {
        // Top Toolbar
        MeteoTopToolbar(
          station = uiState.station,
          metarObsUtc = uiState.weather.observationTimeUtc,
          isNightMode = uiState.isNightMode,
          isFullscreen = uiState.isFullscreen,
          isLoading = uiState.isLoading,
          windUnit = uiState.windUnit,
          pressureUnit = uiState.pressureUnit,
          isFavorite = uiState.isCurrentStationFavorite,
          serverConfig = uiState.serverConfig,
          cloudAltitudeUnit = uiState.cloudAltitudeUnit,
          visibilityUnit = uiState.visibilityUnit,
          autoRefreshEnabled = uiState.autoRefreshEnabled,
          autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
          autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
          nextAutoRefreshEpochMs = uiState.nextAutoRefreshEpochMs,
          onToggleAutoRefresh = onToggleAutoRefresh,
          onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
          savedPresets = uiState.savedPresets,
          unreadAlertCount = uiState.unreadAlertCount,
          alertsEnabled = uiState.alertConfig.enabled,
          activeSigmetCount = uiState.activeSigmets.size,
          notamCount = uiState.notamNotices.size,
          criticalNotamCount = uiState.notamNotices.count { it.severity == com.example.model.NotamSeverity.CRITICAL },
          onOpenSectionsHub = { showSectionsHub = true },
          onSaveCurrentSetup = { onSaveCurrentSetup(null) },
          onApplySavedPreset = onApplySavedPreset,
          onOpenAlertsDialog = { showAlertsDialog = true },
          onRefresh = onRefresh,
          onToggleNight = onToggleNight,
          onOpenLog = { showLogDialog = true },
          onOpenMetarTable = { showMetarTable = true },
          onToggleFullscreen = onToggleFullscreen,
          onToggleWindUnit = onToggleWindUnit,
          onTogglePressureUnit = onTogglePressureUnit,
          onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
          onToggleVisibilityUnit = onToggleVisibilityUnit,
          onToggleFavorite = { onToggleFavorite(uiState.station.icao) },
          onSelectStation = onSelectStation,
          onSelectSourceMode = onSelectSourceMode,
          onOpenStationDialog = {
            stationDialogInitialTab = 0
            showStationDialog = true
          },
          onOpenServerDialog = {
            stationDialogInitialTab = 2
            showStationDialog = true
          },
          onOpenAboutDialog = {
            stationDialogInitialTab = 3
            showStationDialog = true
          },
          onOpenSettings = { showSettings = true },
          onOpenAbbreviations = { showAbbreviationsScreen = true },
          onOpenMap = {
            showMapScreen = true
            onRefreshMapWeather()
          },
          onOpenRadar = { showRadarScreen = true },
          onOpenSigmetDialog = {
            showSigmetDialog = true
            onRefreshSigmets()
          },
          onOpenHistory24h = {
            showHistory24h = true
            onLoad24hHistory(false)
          },
          onOpenExportDialog = { showExportDialog = true },
          onOpenDecoder = { showDecoderScreen = true },
          onOpenPressureUtility = { showPressureUtility = true },
          onOpenMyAirports = { showMyAirportsScreen = true },
          onOpenD3Trends = {
            showD3TrendsScreen = true
            val trendIcao = uiState.selectedD3TrendIcao.ifBlank { uiState.station.icao }
            onLoad24hHistoryForIcao(trendIcao)
          },
          onOpenCrosswindCalculator = { showCrosswindCalculator = true },
          onOpenComparison = { showComparisonScreen = true },
          onShareWeather = { launchWeatherShareSheet() },
          onShareShiftBriefPdf = { launchShiftBriefPdfShare() },
          favoriteIcaos = uiState.favoriteIcaos,
          recentSearches = uiState.recentSearches,
          cachedWeatherByIcao = uiState.mapWeatherByIcao,
          showDualWindRose = showDualWindRose,
          onToggleDualWindRose = { showDualWindRose = !showDualWindRose },
          compactMode = isWideLayout,
        )

        val executeVoiceCommand: (VoiceAerodromeCommandResult) -> Unit = { cmd ->
          cmd.resolvedIcao?.let { icao ->
            if (!icao.equals(uiState.station.icao, ignoreCase = true)) {
              onSelectStation(icao)
            }
          }
          when (cmd.action) {
            VoiceAerodromeAction.OPEN_NOTAMS -> {
              showNotamScreen = true
              onRefreshNotams()
            }
            VoiceAerodromeAction.OPEN_COMPARISON -> showComparisonScreen = true
            VoiceAerodromeAction.OPEN_TAF_FORECAST -> showDecoderScreen = true
            VoiceAerodromeAction.OPEN_METAR_TABLE -> showMetarTable = true
            VoiceAerodromeAction.OPEN_RUNWAY_WIND -> showCrosswindCalculator = true
            VoiceAerodromeAction.REFRESH_WEATHER -> onRefresh()
            VoiceAerodromeAction.SWITCH_AIRPORT, VoiceAerodromeAction.UNKNOWN -> Unit
          }
        }

        if (isWideLayout) {
          // Single-row compact strip combining AirportSearchBar + Section Switcher so wind rose circles lift cleanly into view
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            AirportSearchBar(
              currentIcao = uiState.station.icao,
              favoriteIcaos = uiState.favoriteIcaos,
              isLoading = uiState.isLoading,
              onSelectStation = onSelectStation,
              compactMode = true,
              showRecentRow = false,
              isDetectingLocation = uiState.isDetectingLocation,
              detectedLocationSummary = uiState.detectedLocationSummary,
              onDetectGpsLocation = onDetectGpsLocation,
              onFetchByCoordinates = onFetchByCoordinates,
              recentSearches = uiState.recentSearches,
              onClearRecentSearches = onClearRecentSearches,
              onExecuteVoiceCommand = executeVoiceCommand,
              modifier = Modifier.weight(1f),
            )

            Row(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.testTag("main_section_switcher"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                  .heightIn(min = 36.dp)
                  .background(palette.buttonActiveBackground, RoundedCornerShape(6.dp))
                  .border(1.2.dp, palette.metarAmber, RoundedCornerShape(6.dp))
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Dashboard,
                  contentDescription = null,
                  tint = palette.metarAmber,
                  modifier = Modifier
                    .padding(end = 4.dp)
                    .size(14.dp),
                )
                Text(
                  text = tr("Табло", "Board", "Tablo"),
                  color = palette.textPrimary,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                  .heightIn(min = 36.dp)
                  .testTag("switch_to_flight_ops_button")
                  .background(palette.panelSurface, RoundedCornerShape(6.dp))
                  .border(1.2.dp, palette.accentCyan, RoundedCornerShape(6.dp))
                  .clickable { showFlightOpsHub = true }
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  tint = palette.accentCyan,
                  modifier = Modifier
                    .padding(end = 4.dp)
                    .size(14.dp),
                )
                Text(
                  text = tr("Инстр. · AI", "Tools · AI", "Gurallar · AI"),
                  color = palette.accentCyan,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
          }
        } else {
          // Portrait Layout: Sleek Section Switcher + Search Bar
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("main_section_switcher"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 38.dp)
                .background(palette.buttonActiveBackground, RoundedCornerShape(7.dp))
                .border(1.2.dp, palette.metarAmber, RoundedCornerShape(7.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Dashboard,
                contentDescription = null,
                tint = palette.metarAmber,
                modifier = Modifier
                  .padding(end = 5.dp)
                  .size(15.dp),
              )
              Text(
                text = tr("Табло METAR / TAF", "METAR / TAF Board", "METAR / TAF Tablo"),
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 38.dp)
                .testTag("switch_to_flight_ops_button")
                .background(palette.panelSurface, RoundedCornerShape(7.dp))
                .border(1.2.dp, palette.accentCyan, RoundedCornerShape(7.dp))
                .clickable { showFlightOpsHub = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = palette.accentCyan,
                modifier = Modifier
                  .padding(end = 5.dp)
                  .size(15.dp),
              )
              Text(
                text = tr("Инструменты · Конвертер · AI", "Tools · Converter · AI", "Gurallar · Konwerter · AI"),
                color = palette.accentCyan,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }

          AirportSearchBar(
            currentIcao = uiState.station.icao,
            favoriteIcaos = uiState.favoriteIcaos,
            isLoading = uiState.isLoading,
            onSelectStation = onSelectStation,
            compactMode = false,
            showRecentRow = true,
            isDetectingLocation = uiState.isDetectingLocation,
            detectedLocationSummary = uiState.detectedLocationSummary,
            onDetectGpsLocation = onDetectGpsLocation,
            onFetchByCoordinates = onFetchByCoordinates,
            recentSearches = uiState.recentSearches,
            onClearRecentSearches = onClearRecentSearches,
            onExecuteVoiceCommand = executeVoiceCommand,
          )
        }

        // Significant weather change alert banner for favorite stations
        val latestAlert = uiState.latestWeatherAlert
        AnimatedVisibility(visible = latestAlert != null) {
          if (latestAlert != null) {
            val accent = if (latestAlert.severity == WeatherAlertSeverity.CRITICAL) {
              palette.tailwindNegative
            } else {
              palette.metarAmber
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("weather_alert_banner")
                .background(palette.fieldBackground, RoundedCornerShape(3.dp))
                .border(1.dp, accent, RoundedCornerShape(3.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Text(
                text = "⚠ ${latestAlert.icao} (${latestAlert.observationTimeUtc}): ${latestAlert.summary}",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                  .weight(1f)
                  .clickable { onOpenAlertStation(latestAlert.icao) },
              )
              Text(
                text = tr("Открыть", "Open", "Aç"),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                  .clickable { onOpenAlertStation(latestAlert.icao) }
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              )
              Text(
                text = "OK",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                  .clickable(onClick = onDismissWeatherAlertBanner)
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }

        // Offline cached weather fallback banner showing cached METAR age
        AnimatedVisibility(visible = uiState.isOfflineCachedWeather) {
          val cachedStaleness = remember(uiState.weather.observationTimeUtc, uiState.weather.rawMetar) {
            com.example.domain.MetarStalenessHelper.evaluate(
              observationTimeUtc = uiState.weather.observationTimeUtc,
              rawMetar = uiState.weather.rawMetar,
            )
          }
          val agePart = if (cachedStaleness.freshness != com.example.domain.MetarFreshness.UNKNOWN) {
            " · ${cachedStaleness.shortLabel(uiState.appLanguage)}"
          } else {
            ""
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("offline_cached_banner")
              .background(palette.metarAmber.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
              .border(1.dp, palette.metarAmber, RoundedCornerShape(3.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = tr("Офлайн-режим", "Offline cached data", "Oflaýn tertip"),
              tint = palette.metarAmber,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = tr(
                "Офлайн-кэш: METAR ${uiState.weather.observationTimeUtc}$agePart",
                "Offline cache: METAR ${uiState.weather.observationTimeUtc}$agePart",
                "Oflaýn keş: METAR ${uiState.weather.observationTimeUtc}$agePart",
              ),
              color = palette.metarAmber,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = tr("Повторить", "Retry", "Gaýtalat"),
              color = palette.textPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier
                .testTag("offline_retry_button")
                .clickable(onClick = onRefresh)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        // Optional transient network warning banner
        AnimatedVisibility(visible = uiState.statusBanner != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .background(palette.fieldBackground, RoundedCornerShape(3.dp))
              .border(1.dp, palette.metarAmber, RoundedCornerShape(3.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = uiState.statusBanner.orEmpty(),
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "OK",
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier
                .clickable(onClick = onDismissBanner)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        // Aircraft Maximum Crosswind Threshold Warning Banner (checks BOTH left & right selected runways)
        val leftWindComp = remember(uiState.primaryRunwayCalc.headingDeg, uiState.weather.wind) {
          calculateRunwayWindComponents(uiState.primaryRunwayCalc.headingDeg, uiState.weather.wind)
        }
        val rightWindComp = remember(uiState.reciprocalRunwayCalc.headingDeg, uiState.weather.wind) {
          calculateRunwayWindComponents(uiState.reciprocalRunwayCalc.headingDeg, uiState.weather.wind)
        }
        val leftXwExceeded = uiState.alertConfig.isCrosswindExceeded(
          crosswindKt = uiState.primaryRunwayCalc.crosswindKt,
          gustCrosswindKt = leftWindComp.gustCrosswindKt,
        )
        val rightXwExceeded = uiState.alertConfig.isCrosswindExceeded(
          crosswindKt = uiState.reciprocalRunwayCalc.crosswindKt,
          gustCrosswindKt = rightWindComp.gustCrosswindKt,
        )
        val crosswindExceeded = leftXwExceeded || rightXwExceeded
        val activeCrosswindLimitKt = if (uiState.alertConfig.crosswindWarningEnabled) {
          uiState.alertConfig.effectiveMaxCrosswindKt().toInt().coerceAtLeast(1)
        } else {
          null
        }
        val brakingRvrAlert = remember(
          uiState.weather,
          uiState.primaryRunwayCalc.designator,
          uiState.alertConfig,
          uiState.appLanguage,
        ) {
          RunwayBrakingAnalyzer.evaluateDispatcherAlert(
            weather = uiState.weather,
            primaryRunwayDesignator = uiState.primaryRunwayCalc.designator,
            alertConfig = uiState.alertConfig,
            language = uiState.appLanguage,
          )
        }
        val anyActiveLimitBreach = crosswindExceeded || brakingRvrAlert.isAlert
        var previousBreachActive by remember { mutableStateOf(false) }
        LaunchedEffect(anyActiveLimitBreach, uiState.alertConfig.alertSoundEnabled) {
          if (anyActiveLimitBreach && !previousBreachActive && uiState.alertConfig.alertSoundEnabled) {
            AlertFeedbackHelper.playAlertChime()
          }
          previousBreachActive = anyActiveLimitBreach
        }
        val pulseTransition = rememberInfiniteTransition(label = "limit_breach_pulse")
        val pulseFraction by pulseTransition.animateFloat(
          initialValue = 0.14f,
          targetValue = 0.34f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
          ),
          label = "limit_breach_bg_alpha",
        )
        val pulseBorderAlpha by pulseTransition.animateFloat(
          initialValue = 0.65f,
          targetValue = 1.0f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
          ),
          label = "limit_breach_border_alpha",
        )

        AnimatedVisibility(visible = crosswindExceeded) {
          val worstPair = when {
            leftXwExceeded && rightXwExceeded -> {
              val leftPeak = maxOf(uiState.primaryRunwayCalc.crosswindKt, leftWindComp.gustCrosswindKt ?: 0.0)
              val rightPeak = maxOf(uiState.reciprocalRunwayCalc.crosswindKt, rightWindComp.gustCrosswindKt ?: 0.0)
              val rwyLabel = listOf(uiState.primaryRunwayCalc.designator, uiState.reciprocalRunwayCalc.designator).distinct().joinToString("/")
              if (rightPeak > leftPeak) {
                Triple(rwyLabel, uiState.reciprocalRunwayCalc.crosswindKt, rightWindComp.gustCrosswindKt)
              } else {
                Triple(rwyLabel, uiState.primaryRunwayCalc.crosswindKt, leftWindComp.gustCrosswindKt)
              }
            }
            rightXwExceeded -> Triple(
              uiState.reciprocalRunwayCalc.designator,
              uiState.reciprocalRunwayCalc.crosswindKt,
              rightWindComp.gustCrosswindKt,
            )
            else -> Triple(
              uiState.primaryRunwayCalc.designator,
              uiState.primaryRunwayCalc.crosswindKt,
              leftWindComp.gustCrosswindKt,
            )
          }
          val crossVal = UnitConverter.convertWindFromKnots(worstPair.second, uiState.windUnit)
          val effectiveLimitKt = uiState.alertConfig.effectiveMaxCrosswindKt()
          val activeSurface = uiState.alertConfig.resolvedSurfaceCondition()
          val limitVal = UnitConverter.convertWindFromKnots(effectiveLimitKt, uiState.windUnit)
          val surfaceTag = if (activeSurface != com.example.model.RunwaySurfaceCondition.DRY) {
            " · ${activeSurface.localizedShortLabel(uiState.appLanguage)}"
          } else {
            ""
          }
          val gustNote = worstPair.third?.let { gKt ->
            if (gKt > effectiveLimitKt + 0.05) {
              String.format(
                Locale.US,
                tr(" (порывы %.1f)", " (gusts %.1f)", " (güýçl. %.1f)"),
                UnitConverter.convertWindFromKnots(gKt, uiState.windUnit),
              )
            } else {
              ""
            }
          }.orEmpty()
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("crosswind_limit_warning_banner")
              .background(palette.tailwindNegative.copy(alpha = pulseFraction), RoundedCornerShape(3.dp))
              .border(1.4.dp, palette.tailwindNegative.copy(alpha = pulseBorderAlpha), RoundedCornerShape(3.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = tr("Превышение бокового ветра", "Crosswind limit exceeded", "Gapdal şemal çäkden geçdi"),
              tint = palette.tailwindNegative,
            )
            Text(
              text = String.format(
                Locale.US,
                tr(
                  "ПРЕВЫШЕНИЕ БОКОВОГО ВЕТРА (%s · ВПП %s%s): %.1f%s %s > лимита %.1f %s",
                  "CROSSWIND LIMIT EXCEEDED (%s · RWY %s%s): %.1f%s %s > limit %.1f %s",
                  "GAPDAL ŞEMAL ÇÄKDEN GEÇDI (%s · UGZ %s%s): %.1f%s %s > çäk %.1f %s",
                ),
                uiState.alertConfig.resolvedAircraftName(uiState.appLanguage),
                worstPair.first,
                surfaceTag,
                crossVal,
                gustNote,
                uiState.windUnit.localizedLabel(uiState.appLanguage),
                limitVal,
                uiState.windUnit.localizedLabel(uiState.appLanguage),
              ),
              color = palette.tailwindNegative,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = tr("Лимиты", "Limits", "Çäkler"),
              color = palette.textPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier
                .clickable { showSettings = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        // Dispatcher SNOWTAM / Braking Action & RVR Minimum Alert Banner
        AnimatedVisibility(visible = brakingRvrAlert.isAlert) {
          val alertCol = if (brakingRvrAlert.isCritical) palette.tailwindNegative else palette.metarAmber
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("snowtam_rvr_alert_banner")
              .background(alertCol.copy(alpha = pulseFraction), RoundedCornerShape(4.dp))
              .border(1.4.dp, alertCol.copy(alpha = pulseBorderAlpha), RoundedCornerShape(4.dp))
              .clickable { showFlightOpsHub = true }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = brakingRvrAlert.severityLabel,
              tint = alertCol,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = brakingRvrAlert.severityLabel,
                color = alertCol,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
              )
              if (brakingRvrAlert.reasons.isNotEmpty()) {
                Text(
                  text = brakingRvrAlert.reasons.joinToString(" · "),
                  color = palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
            Text(
              text = LocalizationManager.pick(uiState.appLanguage, "Пороги", "Limits", "Çäkler"),
              color = palette.textPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier
                .clickable { showThresholdConfig = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        // Wind Direction Shift, Variable Sector & Gust Spread Warning Banner
        val windShiftAlert = remember(
          uiState.weather,
          uiState.windTrend,
          uiState.alertConfig.windShiftThresholdDeg,
          uiState.alertConfig.gustSpreadThresholdKt,
        ) {
          com.example.domain.WindShiftAnalyzer.evaluate(
            weather = uiState.weather,
            windTrend = uiState.windTrend,
            minShiftDeg = uiState.alertConfig.windShiftThresholdDeg,
            minGustSpreadKt = uiState.alertConfig.gustSpreadThresholdKt,
          )
        }
        AnimatedVisibility(visible = windShiftAlert.isAlert) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("wind_shift_gust_warning_banner")
              .background(palette.metarAmber.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
              .border(1.2.dp, palette.metarAmber, RoundedCornerShape(4.dp))
              .padding(horizontal = 10.dp, vertical = 5.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = tr("Сдвиг ветра / порывы", "Wind shift / gusts", "Şemal üýtgemesi / güýçl."),
              tint = palette.metarAmber,
            )
            Text(
              text = windShiftAlert.formatSummary(uiState.appLanguage, uiState.windUnit),
              color = palette.metarAmber,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            val readingWindShift = isBannerSpeaking && activeBannerUtteranceId == "wind_shift_banner"
            IconButton(
              onClick = {
                val spoken = AlertSpeechFormatter.formatBanner(
                  icao = uiState.station.icao,
                  text = windShiftAlert.formatSummary(uiState.appLanguage, uiState.windUnit),
                  language = uiState.appLanguage,
                )
                bannerSpeechReader.toggleSpeak(spoken, "wind_shift_banner", uiState.appLanguage)
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("wind_shift_speak_button"),
            ) {
              Icon(
                imageVector = if (readingWindShift) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = tr("Озвучить предупреждение", "Read warning aloud", "Duýduryşy oka"),
                tint = if (readingWindShift) palette.tailwindNegative else palette.metarAmber,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        // Rapid QNH Drop & Dewpoint Fog Risk Warning Banner
        val pressureFogAlert = remember(
          uiState.weather,
          uiState.qnhTrend24h,
          uiState.alertConfig.qnhDropThresholdHpa,
        ) {
          com.example.domain.PressureFogAlertAnalyzer.evaluate(
            weather = uiState.weather,
            qnhTrend = uiState.qnhTrend24h,
            qnhDropThresholdHpa = uiState.alertConfig.qnhDropThresholdHpa,
          )
        }
        AnimatedVisibility(visible = pressureFogAlert.isAlert) {
          val pfColor = if (pressureFogAlert.isCritical) palette.tailwindNegative else palette.metarAmber
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("pressure_fog_warning_banner")
              .background(pfColor.copy(alpha = if (pressureFogAlert.isCritical) pulseFraction else 0.14f), RoundedCornerShape(4.dp))
              .border(1.2.dp, pfColor, RoundedCornerShape(4.dp))
              .padding(horizontal = 10.dp, vertical = 5.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = tr("Падение QNH / риск тумана", "QNH drop / fog risk", "QNH peselmesi / duman howpy"),
              tint = pfColor,
            )
            Text(
              text = pressureFogAlert.formatSummary(uiState.appLanguage, uiState.pressureUnit),
              color = pfColor,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.weight(1f),
            )
            val readingPf = isBannerSpeaking && activeBannerUtteranceId == "pressure_fog_banner"
            IconButton(
              onClick = {
                val spoken = AlertSpeechFormatter.formatBanner(
                  icao = uiState.station.icao,
                  text = pressureFogAlert.formatSummary(uiState.appLanguage, uiState.pressureUnit),
                  language = uiState.appLanguage,
                )
                bannerSpeechReader.toggleSpeak(spoken, "pressure_fog_banner", uiState.appLanguage)
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("pressure_fog_speak_button"),
            ) {
              Icon(
                imageVector = if (readingPf) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = tr("Озвучить предупреждение", "Read warning aloud", "Duýduryşy oka"),
                tint = if (readingPf) palette.tailwindNegative else pfColor,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        // Main Instrument Board Container
        Column(
          verticalArrangement = Arrangement.spacedBy(if (isWideLayout) 4.dp else 8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(if (isWideLayout) 5.dp else 8.dp),
        ) {
          if (isWideLayout && uiState.recentSearches.isNotEmpty()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              BoardStationHeaderStrip(
                station = uiState.station,
                weather = uiState.weather,
                compactMode = true,
                modifier = Modifier.weight(1f),
              )
              RecentSearchesStrip(
                currentIcao = uiState.station.icao,
                recentSearches = uiState.recentSearches,
                onSelectStation = onSelectStation,
                onClearRecentSearches = onClearRecentSearches,
                compact = true,
                modifier = Modifier.widthIn(max = 360.dp),
              )
            }
          } else {
            BoardStationHeaderStrip(
              station = uiState.station,
              weather = uiState.weather,
              compactMode = isWideLayout,
            )
          }

          if (uiState.favoriteIcaos.isNotEmpty()) {
            FavoriteAirportsStrip(
              currentIcao = uiState.station.icao,
              favoriteIcaos = uiState.favoriteIcaos,
              cachedWeatherByIcao = uiState.mapWeatherByIcao,
              windUnit = uiState.windUnit,
              onSelectStation = onSelectStation,
              compactMode = isWideLayout,
            )
          }

          BestRunwayRecommendationStrip(
            station = uiState.station,
            weather = uiState.weather,
            alertConfig = uiState.alertConfig,
            activeLeftDesignator = uiState.primaryRunwayCalc.designator,
            windUnit = uiState.windUnit,
            onApplyRunwayEnd = { endIdx -> onSelectLeftRunwayEnd(endIdx) },
            onOpenMatrix = { showRunwayMatrixDialog = true },
            onCycleSurfaceCondition = { nextSurface ->
              onUpdateAlertConfig(uiState.alertConfig.copy(runwaySurfaceConditionId = nextSurface.id))
            },
            onOpen3dPreview = { showRunway3dPreview = true },
            compactMode = isWideLayout,
          )

          if (isWideLayout) {
            // 3-Column Classic Meteotablo (Landscape / Tablet) — large circles flanking center telemetry + compact UTC clock between circles
            Row(
              horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp),
              verticalAlignment = Alignment.Top,
              modifier = Modifier.fillMaxWidth(),
            ) {
              RunwayColumnPanel(
                station = uiState.station,
                selectedRunwayIndex = uiState.selectedRunwayPairIndex,
                calculation = uiState.primaryRunwayCalc,
                weather = uiState.weather,
                windUnit = uiState.windUnit,
                pressureUnit = uiState.pressureUnit,
                isPrimarySelector = true,
                onSelectRunwayPair = onSelectRunwayPair,
                onSelectRunwayEnd = onSelectLeftRunwayEnd,
                onOpenCrosswindBreakdown = { showCrosswindCalculator = true },
                onOpenCustomRunwayDialog = { customRunwayDialogSideIsLeft = true },
                onSelectStation = onSelectStation,
                onOpenStationDialog = { showStationDialog = true },
                onToggleUnit = onToggleWindUnit,
                onTogglePressureUnit = onTogglePressureUnit,
                visibilityUnit = uiState.visibilityUnit,
                onToggleVisibilityUnit = onToggleVisibilityUnit,
                onOpenManageRunways = { showRunwayManagerDialog = true },
                maxCrosswindKt = activeCrosswindLimitKt,
                compactMode = isCompactHeight,
                metarFetchSeq = uiState.metarFetchSeq,
                modifier = Modifier.weight(1.22f),
              )

              CenterWeatherPanel(
                weather = uiState.weather,
                localClock = uiState.liveLocalClock,
                pressureUnit = uiState.pressureUnit,
                onTogglePressureUnit = onTogglePressureUnit,
                cloudAltitudeUnit = uiState.cloudAltitudeUnit,
                visibilityUnit = uiState.visibilityUnit,
                onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
                onToggleVisibilityUnit = onToggleVisibilityUnit,
                station = uiState.station,
                windTrend = uiState.windTrend,
                windUnit = uiState.windUnit,
                compactMode = isCompactHeight,
                showEmbeddedClock = true,
                modifier = Modifier.weight(0.76f),
              )

              RunwayColumnPanel(
                station = uiState.station,
                selectedRunwayIndex = uiState.selectedRunwayPairIndex,
                calculation = uiState.reciprocalRunwayCalc,
                weather = uiState.weather,
                windUnit = uiState.windUnit,
                pressureUnit = uiState.pressureUnit,
                isPrimarySelector = false,
                onSelectRunwayPair = onSelectRunwayPair,
                onSelectRunwayEnd = onSelectRightRunwayEnd,
                onOpenCrosswindBreakdown = { showCrosswindCalculator = true },
                onOpenCustomRunwayDialog = { customRunwayDialogSideIsLeft = false },
                onSelectStation = onSelectStation,
                onOpenStationDialog = { showStationDialog = true },
                onToggleUnit = onToggleWindUnit,
                onTogglePressureUnit = onTogglePressureUnit,
                visibilityUnit = uiState.visibilityUnit,
                onToggleVisibilityUnit = onToggleVisibilityUnit,
                onOpenManageRunways = { showRunwayManagerDialog = true },
                maxCrosswindKt = activeCrosswindLimitKt,
                compactMode = isCompactHeight,
                metarFetchSeq = uiState.metarFetchSeq,
                modifier = Modifier.weight(1.22f),
              )
            }
          } else {
            // Compact Portrait Phone Layout: Both Runways + compact UTC clock neatly between / above telemetry
            RunwayColumnPanel(
              station = uiState.station,
              selectedRunwayIndex = uiState.selectedRunwayPairIndex,
              calculation = uiState.primaryRunwayCalc,
              weather = uiState.weather,
              windUnit = uiState.windUnit,
              pressureUnit = uiState.pressureUnit,
              isPrimarySelector = true,
              onSelectRunwayPair = onSelectRunwayPair,
              onSelectRunwayEnd = onSelectLeftRunwayEnd,
              onOpenCrosswindBreakdown = { showCrosswindCalculator = true },
              onOpenCustomRunwayDialog = { customRunwayDialogSideIsLeft = true },
              onSelectStation = onSelectStation,
              onOpenStationDialog = { showStationDialog = true },
              onToggleUnit = onToggleWindUnit,
              onTogglePressureUnit = onTogglePressureUnit,
              visibilityUnit = uiState.visibilityUnit,
              onToggleVisibilityUnit = onToggleVisibilityUnit,
              onOpenManageRunways = { showRunwayManagerDialog = true },
              maxCrosswindKt = activeCrosswindLimitKt,
              metarFetchSeq = uiState.metarFetchSeq,
            )

            BoardUtcClockHeader(
              station = uiState.station,
              weather = uiState.weather,
              localClock = uiState.liveLocalClock,
              compactMode = true,
              compactBetweenCircles = true,
            )

            RunwayColumnPanel(
              station = uiState.station,
              selectedRunwayIndex = uiState.selectedRunwayPairIndex,
              calculation = uiState.reciprocalRunwayCalc,
              weather = uiState.weather,
              windUnit = uiState.windUnit,
              pressureUnit = uiState.pressureUnit,
              isPrimarySelector = false,
              onSelectRunwayPair = onSelectRunwayPair,
              onSelectRunwayEnd = onSelectRightRunwayEnd,
              onOpenCrosswindBreakdown = { showCrosswindCalculator = true },
              onOpenCustomRunwayDialog = { customRunwayDialogSideIsLeft = false },
              onSelectStation = onSelectStation,
              onOpenStationDialog = { showStationDialog = true },
              onToggleUnit = onToggleWindUnit,
              onTogglePressureUnit = onTogglePressureUnit,
              visibilityUnit = uiState.visibilityUnit,
              onToggleVisibilityUnit = onToggleVisibilityUnit,
              onOpenManageRunways = { showRunwayManagerDialog = true },
              maxCrosswindKt = activeCrosswindLimitKt,
              metarFetchSeq = uiState.metarFetchSeq,
            )

            CenterWeatherPanel(
              weather = uiState.weather,
              localClock = uiState.liveLocalClock,
              pressureUnit = uiState.pressureUnit,
              onTogglePressureUnit = onTogglePressureUnit,
              cloudAltitudeUnit = uiState.cloudAltitudeUnit,
              visibilityUnit = uiState.visibilityUnit,
              onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
              onToggleVisibilityUnit = onToggleVisibilityUnit,
              station = uiState.station,
              windTrend = uiState.windTrend,
              windUnit = uiState.windUnit,
              showEmbeddedClock = false,
            )
          }

          if (!isCompactHeight) {
            Spacer(modifier = Modifier.height(2.dp))
          }

          AnimatedVisibility(visible = showDualWindRose) {
            DualRunwayWindRosePanel(
              station = uiState.station,
              selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
              primaryCalc = uiState.primaryRunwayCalc,
              reciprocalCalc = uiState.reciprocalRunwayCalc,
              wind = uiState.weather.wind,
              windUnit = uiState.windUnit,
              onSelectRunwayPair = onSelectRunwayPair,
              onToggleUnit = onToggleWindUnit,
              alertConfig = uiState.alertConfig,
              metarFetchSeq = uiState.metarFetchSeq,
              onOpen3dPreview = { showRunway3dPreview = true },
            )
          }

          DaylightProgressBar(
            latitude = uiState.station.latitude,
            longitude = uiState.station.longitude,
            compactMode = isCompactHeight,
          )

          CompactTafTimelineStrip(
            rawTaf = uiState.weather.rawTaf,
            windUnit = uiState.windUnit,
            pressureUnit = uiState.pressureUnit,
            cloudAltitudeUnit = uiState.cloudAltitudeUnit,
            visibilityUnit = uiState.visibilityUnit,
            alertConfig = uiState.alertConfig,
            onClick = { showDecoderScreen = true },
            compactMode = isCompactHeight,
          )

          // Bottom TAF + METAR + Status Footer
          MetarTafFooter(
            weather = uiState.weather,
            station = uiState.station,
            onOpenMetarTable = { showMetarTable = true },
            onOpenAboutDialog = {
              stationDialogInitialTab = 3
              showStationDialog = true
            },
            compactMode = isCompactHeight,
          )
        }
      }
    }
  }

  if (showRunwayMatrixDialog) {
    RunwaySafetyMatrixDialog(
      station = uiState.station,
      weather = uiState.weather,
      alertConfig = uiState.alertConfig,
      activeLeftDesignator = uiState.primaryRunwayCalc.designator,
      windUnit = uiState.windUnit,
      onSelectRunwayEnd = { endIdx -> onSelectLeftRunwayEnd(endIdx) },
      onSelectSurfaceCondition = { surface ->
        onUpdateAlertConfig(uiState.alertConfig.copy(runwaySurfaceConditionId = surface.id))
      },
      onOpen3dPreview = {
        showRunwayMatrixDialog = false
        showRunway3dPreview = true
      },
      onDismiss = { showRunwayMatrixDialog = false },
    )
  }

  if (showRunway3dPreview) {
    com.example.ui.components.Runway3dLightingPreviewDialog(
      station = uiState.station,
      weather = uiState.weather,
      runwayDesignator = uiState.primaryRunwayCalc.designator,
      runwayHeadingDeg = uiState.primaryRunwayCalc.headingDeg,
      alertConfig = uiState.alertConfig,
      windUnit = uiState.windUnit,
      isNightMode = uiState.isNightMode,
      onSelectSurfaceCondition = { surface ->
        onUpdateAlertConfig(uiState.alertConfig.copy(runwaySurfaceConditionId = surface.id))
      },
      onDismiss = { showRunway3dPreview = false },
    )
  }

  if (showStationDialog) {
    StationAndMetarDialog(
      currentStation = uiState.station,
      currentMetar = uiState.weather.rawMetar,
      currentTaf = uiState.weather.rawTaf,
      windUnit = uiState.windUnit,
      pressureUnit = uiState.pressureUnit,
      favoriteIcaos = uiState.favoriteIcaos,
      serverConfig = uiState.serverConfig,
      selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
      savedPresets = uiState.savedPresets,
      onSaveCurrentSetup = onSaveCurrentSetup,
      onApplySavedPreset = onApplySavedPreset,
      onDeleteSavedPreset = onDeleteSavedPreset,
      onSelectStation = onSelectStation,
      onApplyCustomMetar = onApplyCustomMetar,
      onSelectWindUnit = onSelectWindUnit,
      onSelectPressureUnit = onSelectPressureUnit,
      onToggleFavorite = onToggleFavorite,
      onSaveServerConfig = onSaveServerConfig,
      onDismiss = { showStationDialog = false },
      initialTab = stationDialogInitialTab,
      autoRefreshEnabled = uiState.autoRefreshEnabled,
      autoRefreshIntervalMinutes = uiState.autoRefreshIntervalMinutes,
      autoRefreshIntervalSeconds = uiState.autoRefreshIntervalSeconds,
      onToggleAutoRefresh = onToggleAutoRefresh,
      onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
    )
  }

  if (showLogDialog) {
    LogViewerDialog(
      logs = uiState.logs,
      onDismiss = { showLogDialog = false },
    )
  }

  if (showAlertsDialog) {
    WeatherAlertsDialog(
      favoriteIcaos = uiState.favoriteIcaos,
      alertConfig = uiState.alertConfig,
      alerts = uiState.weatherAlerts,
      isCheckingFavorites = uiState.isCheckingFavorites,
      onUpdateConfig = onUpdateAlertConfig,
      onCheckFavoritesNow = onCheckFavoritesNow,
      onOpenAlertStation = onOpenAlertStation,
      onMarkAllRead = onMarkAllAlertsRead,
      onClearAlerts = onClearAlerts,
      onDismiss = { showAlertsDialog = false },
      onToggleVfrMonitoredAirport = onToggleVfrMonitoredAirport,
      onSetVfrMonitorAllFavorites = onSetVfrMonitorAllFavorites,
      onCheckVfrNow = onCheckVfrNow,
    )
  }
  }

  if (showExportDialog) {
    val exportPayload = remember(
      uiState.station,
      uiState.weather,
      uiState.primaryRunwayCalc,
      uiState.reciprocalRunwayCalc,
      uiState.windUnit,
      uiState.pressureUnit,
      uiState.windTrend,
      uiState.qnhTrend24h,
      uiState.weatherHistory24h,
      uiState.alertConfig.runwaySurfaceConditionId,
    ) {
      WeatherExportPayload(
        station = uiState.station,
        weather = uiState.weather,
        primaryRunwayCalc = uiState.primaryRunwayCalc,
        reciprocalRunwayCalc = uiState.reciprocalRunwayCalc,
        windUnit = uiState.windUnit,
        pressureUnit = uiState.pressureUnit,
        windTrend = uiState.windTrend,
        qnhTrend24h = uiState.qnhTrend24h,
        weatherHistory24h = uiState.weatherHistory24h,
        surfaceCondition = uiState.alertConfig.resolvedSurfaceCondition(),
      )
    }
    ExportWeatherDialog(
      payload = exportPayload,
      onDismiss = { showExportDialog = false },
    )
  }

  if (showPressureUtility) {
    PressureConversionUtilityDialog(
      station = uiState.station,
      weather = uiState.weather,
      boardPressureUnit = uiState.pressureUnit,
      onSelectBoardPressureUnit = onSelectPressureUnit,
      boardWindUnit = uiState.windUnit,
      onSelectBoardWindUnit = onSelectWindUnit,
      onDismiss = { showPressureUtility = false },
    )
  }

  if (showCrosswindCalculator) {
    val activeLimit = if (uiState.alertConfig.crosswindWarningEnabled) uiState.alertConfig.maxCrosswindKt else null
    CrosswindCalculatorDialog(
      station = uiState.station,
      wind = uiState.weather.wind,
      defaultHeadingDeg = uiState.primaryRunwayCalc.headingDeg,
      windUnit = uiState.windUnit,
      onToggleUnit = onToggleWindUnit,
      maxCrosswindKt = activeLimit,
      aircraftLabel = uiState.alertConfig.resolvedAircraftName(uiState.appLanguage),
      onApplyRunwayToBoard = { hdg, des ->
        onSelectCustomActiveRunwayHeading(true, hdg, des, false)
      },
      onDismiss = { showCrosswindCalculator = false },
    )
  }

  customRunwayDialogSideIsLeft?.let { isLeftSide ->
    val activeCalc = if (isLeftSide) uiState.primaryRunwayCalc else uiState.reciprocalRunwayCalc
    val activeLimit = if (uiState.alertConfig.crosswindWarningEnabled) uiState.alertConfig.maxCrosswindKt else null
    CustomActiveRunwayDialog(
      station = uiState.station,
      wind = uiState.weather.wind,
      currentDesignator = activeCalc.designator,
      currentHeadingDeg = activeCalc.headingDeg,
      isLeftSide = isLeftSide,
      windUnit = uiState.windUnit,
      onToggleUnit = onToggleWindUnit,
      maxCrosswindKt = activeLimit,
      onSelectPresetEnd = { endIdx ->
        if (isLeftSide) {
          onSelectLeftRunwayEnd(endIdx)
        } else {
          onSelectRightRunwayEnd(endIdx)
        }
      },
      onApplyCustomHeading = { hdg, des, alsoSave ->
        onSelectCustomActiveRunwayHeading(isLeftSide, hdg, des, alsoSave)
      },
      onDismiss = { customRunwayDialogSideIsLeft = null },
    )
  }

  if (showRunwayManagerDialog) {
    RunwayManagerDialog(
      station = uiState.station,
      selectedRunwayIndex = uiState.selectedRunwayPairIndex,
      onSelectRunwayPair = onSelectRunwayPair,
      onAddRunwayPair = onAddRunwayPair,
      onRemoveRunwayPair = onRemoveRunwayPair,
      onResetRunwaysToDefault = onResetRunwaysToDefault,
      onDismiss = { showRunwayManagerDialog = false },
    )
  }

  if (showSigmetDialog) {
    SigmetAlertsDialog(
      station = uiState.station,
      pressureUnit = uiState.pressureUnit,
      sigmets = uiState.activeSigmets,
      isLoading = uiState.isLoadingSigmets,
      onRefresh = onRefreshSigmets,
      onDismiss = { showSigmetDialog = false },
    )
  }

  if (showSectionsHub) {
    SectionsHubDialog(
      station = uiState.station,
      notamCount = uiState.notamNotices.size,
      criticalNotamCount = uiState.notamNotices.count { it.severity == com.example.model.NotamSeverity.CRITICAL },
      activeSigmetCount = uiState.activeSigmets.size,
      unreadAlertCount = uiState.unreadAlertCount,
      favoriteCount = uiState.favoriteIcaos.size,
      savedPresets = uiState.savedPresets,
      showDualWindRose = showDualWindRose,
      isFullscreen = uiState.isFullscreen,
      onDismiss = { showSectionsHub = false },
      onOpenNotams = {
        showNotamScreen = true
        onRefreshNotams()
      },
      onOpenFlightOpsHub = { showFlightOpsHub = true },
      onOpenMetarTable = { showMetarTable = true },
      onOpenDecoder = { showDecoderScreen = true },
      onOpenAbbreviations = { showAbbreviationsScreen = true },
      onOpenCrosswindCalculator = { showCrosswindCalculator = true },
      onToggleDualWindRose = { showDualWindRose = !showDualWindRose },
      onOpenSigmetDialog = {
        showSigmetDialog = true
        onRefreshSigmets()
      },
      onOpenAlertsDialog = { showAlertsDialog = true },
      onOpenMap = {
        showMapScreen = true
        onRefreshMapWeather()
      },
      onOpenRadar = { showRadarScreen = true },
      onOpenComparison = { showComparisonScreen = true },
      onOpenMyAirports = { showMyAirportsScreen = true },
      onOpenD3Trends = {
        showD3TrendsScreen = true
        val trendIcao = uiState.selectedD3TrendIcao.ifBlank { uiState.station.icao }
        onLoad24hHistoryForIcao(trendIcao)
      },
      onOpenHistory24h = {
        showHistory24h = true
        onLoad24hHistory(false)
      },
      onSaveCurrentSetup = { onSaveCurrentSetup(null) },
      onApplySavedPreset = onApplySavedPreset,
      onOpenManagePresets = {
        stationDialogInitialTab = 0
        showStationDialog = true
      },
      onOpenPressureUtility = { showPressureUtility = true },
      onOpenManageRunways = { showRunwayManagerDialog = true },
      onOpenExportDialog = { showExportDialog = true },
      onShareWeather = { launchWeatherShareSheet() },
      onShareShiftBriefPdf = { launchShiftBriefPdfShare() },
      onOpenLog = { showLogDialog = true },
      shiftLogCount = uiState.shiftLogs.size,
      onOpenShiftLogbook = { showShiftLogbookScreen = true },
      onToggleFullscreen = onToggleFullscreen,
      onOpenAboutDialog = {
        stationDialogInitialTab = 3
        showStationDialog = true
      },
    )
  }
}
