package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AirportMapProjection
import com.example.domain.BrakingSimulationPreset
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalMeteoPalette
import com.example.viewmodel.MeteoUiState

private enum class OpsHubCategory {
  ALL,
  BRIEFING_ATIS,
  ROUTE,
  RUNWAY_BRAKING,
  WIND_PRESSURE,
}

@Composable
fun FlightOpsHubScreen(
  uiState: MeteoUiState,
  onBackToBoard: () -> Unit,
  onGenerateAiBriefing: () -> Unit,
  onOpenSigmetDialog: () -> Unit,
  onOpenManageRunways: () -> Unit,
  onSelectRunwayPair: (Int) -> Unit,
  onToggleWindUnit: () -> Unit,
  onOpenFullPressureUtility: () -> Unit,
  onFetchRouteWeather: (String, String, String?) -> Unit,
  modifier: Modifier = Modifier,
  onSelectWindUnit: ((WindSpeedUnit) -> Unit)? = null,
  onOpenComparison: () -> Unit = {},
  onOpenNotams: () -> Unit = {},
  onOpenMetarTable: () -> Unit = {},
  onShareShiftBriefPdf: () -> Unit = {},
) {
  BackHandler(onBack = onBackToBoard)

  val palette = LocalMeteoPalette.current
  val lang = uiState.appLanguage
  var selectedCategory by remember { mutableStateOf(OpsHubCategory.ALL) }
  var brakingPreset by remember { mutableStateOf(BrakingSimulationPreset.LIVE_METAR) }

  val safeModifier = if (uiState.isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  val flightCat = AirportMapProjection.evaluateFlightCategory(uiState.weather)
  val catColor = when (flightCat) {
    FlightCategory.VFR -> palette.headwindPositive
    FlightCategory.MVFR -> palette.metarAmber
    FlightCategory.IFR -> palette.tailwindNegative
    FlightCategory.UNKNOWN -> palette.textMuted
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 10.dp, vertical = 8.dp)
      .testTag("flight_ops_hub_screen"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Dedicated Top Header Bar
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(palette.panelSurface)
        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        IconButton(
          onClick = onBackToBoard,
          modifier = Modifier.size(44.dp).testTag("ops_hub_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = LocalizationManager.pick(lang, "На табло", "Back to Board", "Tablo gaýt"),
            tint = palette.textPrimary,
          )
        }
        Column {
          Text(
            text = LocalizationManager.pick(
              lang,
              "Авиационные инструменты и AI",
              "Flight Ops, Route & AI Tools",
              "Uçuş gurallary we AI bölümi",
            ),
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "${uiState.station.icao} · ${uiState.station.localizedCity(lang)} · METAR ${uiState.weather.observationTimeUtc}",
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(catColor.copy(alpha = 0.14f))
          .border(1.dp, catColor, RoundedCornerShape(8.dp))
          .padding(horizontal = 10.dp, vertical = 5.dp),
      ) {
        Text(
          text = flightCat.code,
          color = catColor,
          fontSize = 11.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }

    // Category Filter Bar
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    ) {
      val tabs = listOf(
        Triple(OpsHubCategory.ALL, LocalizationManager.pick(lang, "Все", "All", "Ählisi"), Icons.Filled.AutoAwesome),
        Triple(OpsHubCategory.BRIEFING_ATIS, LocalizationManager.pick(lang, "AI и АТИС", "AI & ATIS", "AI we ATIS"), Icons.Filled.GraphicEq),
        Triple(OpsHubCategory.ROUTE, LocalizationManager.pick(lang, "Маршрут", "Route", "Ugur"), Icons.AutoMirrored.Filled.AltRoute),
        Triple(OpsHubCategory.RUNWAY_BRAKING, LocalizationManager.pick(lang, "ВПП и сцепление", "Braking", "Tormozlanma"), Icons.Filled.FlightLand),
        Triple(OpsHubCategory.WIND_PRESSURE, LocalizationManager.pick(lang, "Ветер и QNH/QFE", "Wind & QNH", "Şemal we QNH"), Icons.Filled.Explore),
      )
      tabs.forEach { (cat, label, icon) ->
        val sel = selectedCategory == cat
        FilterChip(
          selected = sel,
          onClick = { selectedCategory = cat },
          leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium) },
          modifier = Modifier.height(36.dp),
        )
      }
      AssistChip(
        onClick = onOpenComparison,
        leadingIcon = {
          Icon(
            Icons.AutoMirrored.Filled.CompareArrows,
            contentDescription = null,
            tint = palette.accentCyan,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = LocalizationManager.pick(lang, "Сравнить", "Compare", "Deňeşdir"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accentCyan,
          )
        },
        modifier = Modifier
          .height(36.dp)
          .testTag("ops_hub_compare_button"),
      )
      AssistChip(
        onClick = onOpenNotams,
        leadingIcon = {
          Icon(
            Icons.Filled.Campaign,
            contentDescription = null,
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = "NOTAM",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.metarAmber,
          )
        },
        modifier = Modifier
          .height(36.dp)
          .testTag("ops_hub_notam_button"),
      )
      AssistChip(
        onClick = onOpenMetarTable,
        leadingIcon = {
          Icon(
            Icons.Filled.TableChart,
            contentDescription = null,
            tint = palette.accentCyan,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = LocalizationManager.pick(lang, "Таблица", "Table", "Tablisa"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.accentCyan,
          )
        },
        modifier = Modifier
          .height(36.dp)
          .testTag("ops_hub_table_button"),
      )
      AssistChip(
        onClick = onShareShiftBriefPdf,
        leadingIcon = {
          Icon(
            Icons.Filled.PictureAsPdf,
            contentDescription = null,
            tint = palette.headwindPositive,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text = LocalizationManager.pick(lang, "Брифинг PDF", "PDF Brief", "PDF Brifing"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = palette.headwindPositive,
          )
        },
        modifier = Modifier
          .height(36.dp)
          .testTag("ops_hub_pdf_brief_button"),
      )
    }

    // Scrollable Operational Cards Grid
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isWide = maxWidth >= 720.dp
      val showBriefing = selectedCategory == OpsHubCategory.ALL || selectedCategory == OpsHubCategory.BRIEFING_ATIS
      val showRoute = selectedCategory == OpsHubCategory.ALL || selectedCategory == OpsHubCategory.ROUTE
      val showBraking = selectedCategory == OpsHubCategory.ALL || selectedCategory == OpsHubCategory.RUNWAY_BRAKING
      val showWindPressure = selectedCategory == OpsHubCategory.ALL || selectedCategory == OpsHubCategory.WIND_PRESSURE

      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(bottom = 16.dp),
      ) {
        if (showBriefing) {
          DispatcherBriefingCard(
            station = uiState.station,
            weather = uiState.weather,
            windUnit = uiState.windUnit,
            pressureUnit = uiState.pressureUnit,
            alertConfig = uiState.alertConfig,
            activeSigmets = uiState.activeSigmets,
            isLoadingSigmets = uiState.isLoadingSigmets,
            onOpenSigmetDialog = onOpenSigmetDialog,
            onOpenManageRunways = onOpenManageRunways,
            onSelectRunwayPair = onSelectRunwayPair,
          )

          if (isWide) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.Top,
              modifier = Modifier.fillMaxWidth(),
            ) {
              AiPilotBriefingCard(
                summaryText = uiState.aiSummaryText,
                isLoading = uiState.isAiSummaryLoading,
                errorMessage = uiState.aiSummaryError,
                language = uiState.appLanguage,
                onGenerate = onGenerateAiBriefing,
                modifier = Modifier.weight(1f),
              )
              AudioAtisCard(
                station = uiState.station,
                weather = uiState.weather,
                activeRunway = uiState.primaryRunwayCalc,
                windUnit = uiState.windUnit,
                pressureUnit = uiState.pressureUnit,
                brakingPreset = brakingPreset,
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            AiPilotBriefingCard(
              summaryText = uiState.aiSummaryText,
              isLoading = uiState.isAiSummaryLoading,
              errorMessage = uiState.aiSummaryError,
              language = uiState.appLanguage,
              onGenerate = onGenerateAiBriefing,
            )
            AudioAtisCard(
              station = uiState.station,
              weather = uiState.weather,
              activeRunway = uiState.primaryRunwayCalc,
              windUnit = uiState.windUnit,
              pressureUnit = uiState.pressureUnit,
              brakingPreset = brakingPreset,
            )
          }
        }

        if (showRoute || showBraking) {
          if (isWide && showRoute && showBraking) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.Top,
              modifier = Modifier.fillMaxWidth(),
            ) {
              RouteWeatherCard(
                currentStation = uiState.station,
                currentWeather = uiState.weather,
                weatherByIcao = uiState.mapWeatherByIcao,
                favoriteIcaos = uiState.favoriteIcaos,
                windUnit = uiState.windUnit,
                alertConfig = uiState.alertConfig,
                isFetchingRoute = uiState.isRouteLoading,
                onFetchRoute = onFetchRouteWeather,
                modifier = Modifier.weight(1.1f),
              )
              RunwayBrakingActionCard(
                station = uiState.station,
                weather = uiState.weather,
                activeRunway = uiState.primaryRunwayCalc,
                selectedPreset = brakingPreset,
                onSelectPreset = { brakingPreset = it },
                alertConfig = uiState.alertConfig,
                modifier = Modifier.weight(0.9f),
              )
            }
          } else {
            if (showRoute) {
              RouteWeatherCard(
                currentStation = uiState.station,
                currentWeather = uiState.weather,
                weatherByIcao = uiState.mapWeatherByIcao,
                favoriteIcaos = uiState.favoriteIcaos,
                windUnit = uiState.windUnit,
                alertConfig = uiState.alertConfig,
                isFetchingRoute = uiState.isRouteLoading,
                onFetchRoute = onFetchRouteWeather,
              )
            }
            if (showBraking) {
              RunwayBrakingActionCard(
                station = uiState.station,
                weather = uiState.weather,
                activeRunway = uiState.primaryRunwayCalc,
                selectedPreset = brakingPreset,
                onSelectPreset = { brakingPreset = it },
                alertConfig = uiState.alertConfig,
              )
            }
          }
        }

        if (showWindPressure) {
          if (isWide) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.Top,
              modifier = Modifier.fillMaxWidth(),
            ) {
              D3WindCompassRoseCard(
                station = uiState.station,
                primaryCalc = uiState.primaryRunwayCalc,
                reciprocalCalc = uiState.reciprocalRunwayCalc,
                wind = uiState.weather.wind,
                windUnit = uiState.windUnit,
                alertConfig = uiState.alertConfig,
                themeMode = uiState.themeMode,
                onToggleWindUnit = onToggleWindUnit,
                modifier = Modifier.weight(1f),
              )
              InlineQnhQfeConverterCard(
                station = uiState.station,
                weather = uiState.weather,
                boardPressureUnit = uiState.pressureUnit,
                onOpenFullCalculator = onOpenFullPressureUtility,
                boardWindUnit = uiState.windUnit,
                onSelectBoardWindUnit = onSelectWindUnit,
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            D3WindCompassRoseCard(
              station = uiState.station,
              primaryCalc = uiState.primaryRunwayCalc,
              reciprocalCalc = uiState.reciprocalRunwayCalc,
              wind = uiState.weather.wind,
              windUnit = uiState.windUnit,
              alertConfig = uiState.alertConfig,
              themeMode = uiState.themeMode,
              onToggleWindUnit = onToggleWindUnit,
            )
            InlineQnhQfeConverterCard(
              station = uiState.station,
              weather = uiState.weather,
              boardPressureUnit = uiState.pressureUnit,
              onOpenFullCalculator = onOpenFullPressureUtility,
              boardWindUnit = uiState.windUnit,
              onSelectBoardWindUnit = onSelectWindUnit,
            )
          }

          if (uiState.windTrend != null) {
            WindTrendIndicator(
              trend = uiState.windTrend,
              windUnit = uiState.windUnit,
              compactMode = false,
            )
          }

          CrosswindHeadwindCalculatorCard(
            station = uiState.station,
            weather = uiState.weather,
            windUnit = uiState.windUnit,
            onToggleWindUnit = onToggleWindUnit,
          )

          WindComponentAnalysisGraphCard(
            station = uiState.station,
            selectedRunwayPairIndex = uiState.selectedRunwayPairIndex,
            weather = uiState.weather,
            windTrend = uiState.windTrend,
            weatherHistory24h = uiState.weatherHistory24h,
            windUnit = uiState.windUnit,
            alertConfig = uiState.alertConfig,
            onToggleWindUnit = onToggleWindUnit,
          )

          AerodromePerformanceCard(
            station = uiState.station,
            weather = uiState.weather,
            primaryRunwayCalc = uiState.primaryRunwayCalc,
            cloudAltitudeUnit = uiState.cloudAltitudeUnit,
            windUnit = uiState.windUnit,
            alertConfig = uiState.alertConfig,
          )
        }
      }
    }
  }
}
