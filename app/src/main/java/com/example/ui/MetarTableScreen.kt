package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutoRefreshInterval
import com.example.domain.AviationWeatherParser
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.FavoriteRunway
import com.example.model.PressureUnit
import com.example.model.QnhTrendSummary
import com.example.model.RunwayCalculation
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherHistoryEntry
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import com.example.ui.components.AutoRefreshControlBar
import com.example.ui.components.AviationTableTab
import com.example.ui.components.AviationWeatherTable
import com.example.ui.components.DualRunwayWindRosePanel
import com.example.ui.components.QnhHistoryLineChart
import com.example.ui.components.VoiceWeatherDictationBar
import com.example.ui.components.WindComponentAnalysisGraphCard
import com.example.ui.components.WindRoseCard
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetarTableScreen(
  station: AirportStation,
  weather: DecodedWeather,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  favoriteIcaos: List<String>,
  isCurrentFavorite: Boolean,
  isFullscreen: Boolean,
  cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  windTrend: WindTrendSummary? = null,
  activeRunway: RunwayCalculation? = null,
  reciprocalRunway: RunwayCalculation? = null,
  selectedRunwayPairIndex: Int = 0,
  alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
  qnhTrend24h: QnhTrendSummary? = null,
  onBack: () -> Unit,
  onEditRawMetar: () -> Unit,
  onToggleWindUnit: () -> Unit,
  onTogglePressureUnit: () -> Unit,
  onToggleCloudAltitudeUnit: () -> Unit = {},
  onToggleVisibilityUnit: () -> Unit = {},
  onSelectUnitSystem: (UnitSystem) -> Unit = {},
  onSelectRunwayPair: (Int) -> Unit = {},
  onToggleFavorite: () -> Unit,
  onSelectFavoriteStation: (String) -> Unit,
  onAddFavorite: (String) -> Unit,
  onRemoveFavorite: (String) -> Unit,
  onOpenThresholdConfig: () -> Unit = {},
  onOpenHistory24h: () -> Unit = {},
  onOpenExportDialog: () -> Unit = {},
  onOpenDecoder: () -> Unit = {},
  onOpenPressureUtility: () -> Unit = {},
  weatherHistory24h: List<WeatherHistoryEntry> = emptyList(),
  onApplyCustomMetar: (String, String) -> Unit = { _, _ -> },
  metarFetchSeq: Long = 0L,
  autoRefreshEnabled: Boolean = true,
  autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  nextAutoRefreshEpochMs: Long? = null,
  lastAutoRefreshUtc: String? = null,
  isLoading: Boolean = false,
  onToggleAutoRefresh: (Boolean) -> Unit = {},
  onSelectAutoRefreshInterval: (Int) -> Unit = {},
  onRefreshNow: () -> Unit = {},
  modifier: Modifier = Modifier,
  autoRefreshIntervalSeconds: Int = 0,
  favoriteRunways: List<FavoriteRunway> = emptyList(),
  onSelectFavoriteRunway: (String) -> Unit = {},
  onToggleActiveRunwayFavorite: () -> Unit = {},
  onAddFavoriteRunway: (String, String, Int, String) -> Unit = { _, _, _, _ -> },
  onRemoveFavoriteRunway: (String) -> Unit = {},
  onOpen3dPreview: (() -> Unit)? = null,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val clipboardManager = LocalClipboardManager.current
  var copiedFeedback by remember { mutableStateOf(false) }
  var showAddFavoriteDialog by remember { mutableStateOf(false) }
  var showAddFavoriteRunwayDialog by remember { mutableStateOf(false) }

  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  val tokens = remember(weather.rawMetar) {
    weather.rawMetar.split(" ").filter { it.isNotBlank() }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 980.dp)
        .align(Alignment.TopCenter)
        .verticalScroll(rememberScrollState()),
    ) {
      // Top Navigation & Actions Bar
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("metar_table_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад к табло", "Back to board"),
              tint = palette.textPrimary,
            )
          }

          Column {
            Text(
              text = "${tr("Таблица METAR", "METAR Table")} · ${station.icao}",
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            val lang = LocalAppLanguage.current
            Text(
              text = "${station.name} (${station.localizedCity(lang)}, ${UnitConverter.formatElevation(station.elevationMeters, cloudAltitudeUnit)})",
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "METAR ${weather.observationTimeUtc}",
            color = palette.metarAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 4.dp),
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("metar_table_unit_toggle")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable(onClick = onToggleWindUnit)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = windUnit.label,
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("metar_table_pressure_toggle")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable(onClick = onTogglePressureUnit)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = pressureUnit.label,
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("metar_table_cloud_toggle")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable(onClick = onToggleCloudAltitudeUnit)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = "${tr("Обл", "Cld")}:${cloudAltitudeUnit.label}",
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("metar_table_visibility_toggle")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable(onClick = onToggleVisibilityUnit)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = "${tr("Вид", "Vis")}:${if (visibilityUnit == VisibilityUnit.METERS) tr("м", "m") else "SM"}",
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }

          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
              .size(48.dp)
              .testTag("metar_table_favorite_toggle"),
          ) {
            Icon(
              imageVector = if (isCurrentFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
              contentDescription = if (isCurrentFavorite) tr("Убрать из избранного", "Remove from favorites") else tr("Сохранить в избранное", "Save to favorites"),
              tint = if (isCurrentFavorite) palette.metarAmber else palette.textSecondary,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("metar_table_edit_button")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonBackground)
              .border(1.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable(onClick = onEditRawMetar)
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Edit,
              contentDescription = tr("Изменить METAR", "Edit METAR"),
              tint = palette.textPrimary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = tr("Ввод", "Input"),
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      // Favorite Airports Quick-Access Bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("favorite_airports_bar")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Star,
          contentDescription = tr("Избранные аэропорты", "Favorite airports"),
          tint = palette.metarAmber,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = tr("Избранные:", "Favorites:"),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
        )

        if (favoriteIcaos.isEmpty()) {
          Text(
            text = tr("нет сохранённых ICAO", "no saved ICAO"),
            color = palette.textMuted,
            fontSize = 11.5.sp,
          )
        } else {
          favoriteIcaos.forEach { icao ->
            val isActive = icao == station.icao
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(if (isActive) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  1.dp,
                  if (isActive) palette.borderStrong else palette.border,
                  RoundedCornerShape(3.dp),
                ),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .testTag("favorite_chip_$icao")
                  .clickable { onSelectFavoriteStation(icao) }
                  .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
              ) {
                Text(
                  text = icao,
                  color = palette.textPrimary,
                  fontSize = 12.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                )
              }
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .testTag("remove_favorite_$icao")
                  .clickable { onRemoveFavorite(icao) }
                  .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = tr("Удалить $icao из избранного", "Remove $icao from favorites"),
                  tint = palette.textMuted,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .testTag("add_favorite_chip")
            .clip(RoundedCornerShape(3.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.border, RoundedCornerShape(3.dp))
            .clickable { showAddFavoriteDialog = true }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = tr("Добавить ICAO в избранное", "Add ICAO to favorites"),
            tint = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "ICAO",
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      // Favorite Runways Quick-Access Bar
      val currentPair = remember(station, selectedRunwayPairIndex) {
        station.runways.getOrElse(selectedRunwayPairIndex) { station.runways.first() }
      }
      val isCurrentRunwayFavorited = remember(favoriteRunways, station.icao, currentPair) {
        favoriteRunways.any { fav ->
          fav.icao.equals(station.icao, ignoreCase = true) && (
            (fav.designator.equals(currentPair.primaryDesignator, ignoreCase = true) && fav.normalizedHeading() == currentPair.primaryHeadingDeg) ||
              (fav.designator.equals(currentPair.reciprocalDesignator, ignoreCase = true) && fav.normalizedHeading() == currentPair.reciprocalHeadingDeg)
            )
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("favorite_runways_bar")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .testTag("toggle_active_runway_favorite")
            .clip(RoundedCornerShape(3.dp))
            .background(if (isCurrentRunwayFavorited) palette.buttonActiveBackground else palette.buttonBackground)
            .border(
              1.dp,
              if (isCurrentRunwayFavorited) palette.metarAmber else palette.border,
              RoundedCornerShape(3.dp),
            )
            .clickable(onClick = onToggleActiveRunwayFavorite)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Icon(
            imageVector = if (isCurrentRunwayFavorited) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = LocalizationManager.pick(
              lang,
              "Добавить или убрать активную ВПП в избранное",
              "Toggle active runway in favorites",
              "Işjeň UGZ-ni saýlananlara goş/aýyr",
            ),
            tint = if (isCurrentRunwayFavorited) palette.metarAmber else palette.textSecondary,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = LocalizationManager.pick(
              lang,
              "ВПП ${currentPair.primaryDesignator}",
              "RWY ${currentPair.primaryDesignator}",
              "UGZ ${currentPair.primaryDesignator}",
            ),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        Text(
          text = LocalizationManager.pick(lang, "Избр. ВПП:", "Fav. RWY:", "Saýl. UGZ:"),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
        )

        if (favoriteRunways.isEmpty()) {
          Text(
            text = LocalizationManager.pick(lang, "нет сохранённых ВПП", "no saved runways", "saklanan UGZ ýok"),
            color = palette.textMuted,
            fontSize = 11.5.sp,
          )
        } else {
          favoriteRunways.forEach { favRunway ->
            val isSelectedRunway = favRunway.icao.equals(station.icao, ignoreCase = true) && (
              (favRunway.designator.equals(currentPair.primaryDesignator, ignoreCase = true) && favRunway.normalizedHeading() == currentPair.primaryHeadingDeg) ||
                (favRunway.designator.equals(currentPair.reciprocalDesignator, ignoreCase = true) && favRunway.normalizedHeading() == currentPair.reciprocalHeadingDeg)
              )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(if (isSelectedRunway) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  1.dp,
                  if (isSelectedRunway) palette.metarAmber else palette.border,
                  RoundedCornerShape(3.dp),
                ),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .testTag("favorite_runway_chip_${favRunway.id}")
                  .clickable { onSelectFavoriteRunway(favRunway.id) }
                  .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
              ) {
                val noteSuffix = if (favRunway.note.isNotBlank()) " · ${favRunway.note}" else ""
                Text(
                  text = "${favRunway.localizedChipLabel(lang)}$noteSuffix",
                  color = if (isSelectedRunway) palette.metarAmber else palette.textPrimary,
                  fontSize = 11.5.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = if (isSelectedRunway) FontWeight.ExtraBold else FontWeight.SemiBold,
                )
              }
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .testTag("remove_favorite_runway_${favRunway.id}")
                  .clickable { onRemoveFavoriteRunway(favRunway.id) }
                  .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = LocalizationManager.pick(
                    lang,
                    "Удалить ВПП ${favRunway.designator} из избранного",
                    "Remove RWY ${favRunway.designator} from favorites",
                    "UGZ ${favRunway.designator} saýlananlardan aýyr",
                  ),
                  tint = palette.textMuted,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .testTag("add_favorite_runway_button")
            .clip(RoundedCornerShape(3.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.border, RoundedCornerShape(3.dp))
            .clickable { showAddFavoriteRunwayDialog = true }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = LocalizationManager.pick(lang, "Добавить ВПП в избранное", "Add favorite runway", "Saýlanan UGZ goş"),
            tint = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = LocalizationManager.pick(lang, "ВПП", "RWY", "UGZ"),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      // Quick Operational Actions Strip: Threshold Alerts & 24h History
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .testTag("metar_table_thresholds_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenThresholdConfig)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Tune,
            contentDescription = tr("Настроить пороги видимости и ветра", "Configure visibility and wind thresholds"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (alertConfig.tableAlertsEnabled) {
              tr(
                "Пороги тревоги (≥${alertConfig.tableWindAlertKt} kt · ≤${alertConfig.tableVisibilityAlertMeters} м)",
                "Alert Thresholds (≥${alertConfig.tableWindAlertKt} kt · ≤${alertConfig.tableVisibilityAlertMeters} m)",
              )
            } else {
              tr("Пороги тревоги (выкл.)", "Alert Thresholds (off)")
            },
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .testTag("metar_table_history_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenHistory24h)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.History,
            contentDescription = tr("История METAR/TAF за 24 часа", "24h METAR/TAF history"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = tr("История 24ч · QNH", "24h History · QNH"),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .testTag("metar_table_export_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenExportDialog)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.PictureAsPdf,
            contentDescription = tr("Экспорт погоды в PDF или TXT", "Export weather to PDF or TXT"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = tr("Экспорт (PDF/TXT)", "Export (PDF/TXT)"),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .testTag("metar_table_decoder_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenDecoder)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Description,
            contentDescription = tr("Открытый декодер METAR и TAF", "Open METAR/TAF decoder"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = tr("Декодер METAR/TAF", "METAR/TAF Decoder"),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .testTag("metar_table_pressure_utility_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenPressureUtility)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Compress,
            contentDescription = tr("Конвертер QNH/QFE", "QNH/QFE Converter"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "QNH / QFE",
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Configurable Auto-Refresh Control Bar (10s..30 min) for METAR/TAF tables
      AutoRefreshControlBar(
        autoRefreshEnabled = autoRefreshEnabled,
        autoRefreshIntervalMinutes = autoRefreshIntervalMinutes,
        nextAutoRefreshEpochMs = nextAutoRefreshEpochMs,
        lastAutoRefreshUtc = lastAutoRefreshUtc,
        isLoading = isLoading,
        onToggleAutoRefresh = onToggleAutoRefresh,
        onSelectAutoRefreshInterval = onSelectAutoRefreshInterval,
        onRefreshNow = onRefreshNow,
        autoRefreshIntervalSeconds = autoRefreshIntervalSeconds,
      )

      // Voice Weather Dictation Bar for Rapid Table Entry
      VoiceWeatherDictationBar(
        stationIcao = station.icao,
        baseMetar = weather.rawMetar,
        baseTaf = weather.rawTaf,
        preferredWindUnit = windUnit,
        onApplyUpdatedMetar = onApplyCustomMetar,
      )

      // Raw METAR Banner & Token Strip
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = tr("ИСХОДНАЯ СВОДКА METAR (RAW)", "RAW METAR REPORT"),
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .testTag("copy_raw_metar_button")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.secondaryFieldBackground)
              .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable {
                clipboardManager.setText(AnnotatedString(weather.rawMetar))
                copiedFeedback = true
              }
              .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.ContentCopy,
              contentDescription = tr("Копировать METAR", "Copy METAR"),
              tint = palette.textSecondary,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = if (copiedFeedback) tr("Скопировано", "Copied") else tr("Копировать", "Copy"),
              color = if (copiedFeedback) palette.headwindPositive else palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("raw_metar_full_text")
            .background(palette.fieldBackground)
            .border(1.dp, palette.borderStrong)
            .padding(10.dp),
        ) {
          Text(
            text = weather.rawMetar,
            color = palette.textPrimary,
            fontSize = 14.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp,
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val lang = LocalAppLanguage.current
          tokens.forEach { token ->
            val category = classifyMetarToken(token, lang)
            val isKeyMetric = category in setOf("Ветер", "Wind", "Şemal", "Видимость", "Visibility", "Görüş", "QNH")
            Column(
              modifier = Modifier
                .background(
                  if (isKeyMetric) palette.buttonActiveBackground else palette.secondaryFieldBackground,
                  RoundedCornerShape(3.dp),
                )
                .border(
                  0.8.dp,
                  if (isKeyMetric) palette.borderStrong else palette.border,
                  RoundedCornerShape(3.dp),
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
              Text(
                text = token,
                color = palette.textPrimary,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = category,
                color = if (isKeyMetric) palette.metarAmber else palette.textMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
      }

      val selectedPair = remember(station, selectedRunwayPairIndex) {
        station.runways.getOrElse(selectedRunwayPairIndex) { station.runways.first() }
      }
      val resolvedPrimaryRunway = remember(activeRunway, selectedPair, weather) {
        activeRunway ?: AviationWeatherParser.calculateRunwayComponents(
          designator = selectedPair.primaryDesignator,
          runwayHeadingDeg = selectedPair.primaryHeadingDeg,
          wind = weather.wind,
          frictionCoeff = weather.frictionCoeff,
          rvrMeters = weather.rvrPrimaryMeters,
        )
      }
      val resolvedReciprocalRunway = remember(reciprocalRunway, selectedPair, weather) {
        reciprocalRunway ?: AviationWeatherParser.calculateRunwayComponents(
          designator = selectedPair.reciprocalDesignator,
          runwayHeadingDeg = selectedPair.reciprocalHeadingDeg,
          wind = weather.wind,
          frictionCoeff = weather.frictionCoeff,
          rvrMeters = weather.rvrReciprocalMeters,
        )
      }

      // Graphical Wind Rose Card (Canvas) with Runway Wind Overlay
      WindRoseCard(
        wind = weather.wind,
        windUnit = windUnit,
        onToggleUnit = onToggleWindUnit,
        windTrend = windTrend,
        activeRunway = resolvedPrimaryRunway,
        metarFetchSeq = metarFetchSeq,
      )

      // Dual Runway Wind Rose Visualization for Real-Time Headwind/Crosswind Analysis
      DualRunwayWindRosePanel(
        station = station,
        selectedRunwayPairIndex = selectedRunwayPairIndex,
        primaryCalc = resolvedPrimaryRunway,
        reciprocalCalc = resolvedReciprocalRunway,
        wind = weather.wind,
        windUnit = windUnit,
        onSelectRunwayPair = onSelectRunwayPair,
        onToggleUnit = onToggleWindUnit,
        alertConfig = alertConfig,
        metarFetchSeq = metarFetchSeq,
        onOpen3dPreview = onOpen3dPreview,
      )

      // Compact 24h QNH Trend Chart when available
      if (qnhTrend24h != null) {
        QnhHistoryLineChart(
          trend = qnhTrend24h,
          pressureUnit = pressureUnit,
          onTogglePressureUnit = onTogglePressureUnit,
          compactMode = true,
        )
      }

      // Wind Component Analysis Graph (Headwind & Crosswind Trends)
      WindComponentAnalysisGraphCard(
        station = station,
        selectedRunwayPairIndex = selectedRunwayPairIndex,
        weather = weather,
        windTrend = windTrend ?: WindTrendSummary(
          icao = station.icao,
          direction = com.example.model.WindTrendDirection.INSUFFICIENT,
          deltaKt = 0,
          currentSpeedKt = weather.wind.speedKt,
          previousSpeedKt = null,
          minSpeedKt = weather.wind.speedKt,
          maxSpeedKt = weather.wind.speedKt,
          entries = emptyList(),
        ),
        weatherHistory24h = weatherHistory24h,
        windUnit = windUnit,
        alertConfig = alertConfig,
        onToggleWindUnit = onToggleWindUnit,
      )

      // Reusable Aviation Weather Table (Parsed METAR + TAF Periods)
      AviationWeatherTable(
        station = station,
        weather = weather,
        windUnit = windUnit,
        pressureUnit = pressureUnit,
        cloudAltitudeUnit = cloudAltitudeUnit,
        visibilityUnit = visibilityUnit,
        initialTab = AviationTableTab.ALL,
        windTrend = windTrend,
        alertConfig = alertConfig,
        activeRunwayIndex = selectedRunwayPairIndex,
        onToggleWindUnit = onToggleWindUnit,
        onTogglePressureUnit = onTogglePressureUnit,
        onToggleCloudAltitudeUnit = onToggleCloudAltitudeUnit,
        onToggleVisibilityUnit = onToggleVisibilityUnit,
        onSelectUnitSystem = onSelectUnitSystem,
        onOpenThresholdConfig = onOpenThresholdConfig,
      )

      // Footer Status
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.statusBarBg)
          .border(1.dp, palette.border)
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        Text(
          text = tr(
            "Источник: ${weather.sourceLabel} · наблюдение ${weather.observationTimeUtc} (UTC) · получено ${weather.receivedTimeLocal}",
            "Source: ${weather.sourceLabel} · observed ${weather.observationTimeUtc} (UTC) · received ${weather.receivedTimeLocal}",
          ),
          color = palette.textSecondary,
          fontSize = 11.sp,
        )
      }
    }
  }

  if (showAddFavoriteDialog) {
    var newIcao by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddFavoriteDialog = false },
      title = { Text(tr("Добавить аэропорт (ICAO)", "Add Airport (ICAO)")) },
      text = {
        OutlinedTextField(
          value = newIcao,
          onValueChange = { filtered ->
            val clean = filtered.uppercase().filter { it.isLetter() }.take(4)
            newIcao = clean
          },
          label = { Text(tr("Код ICAO (4 буквы, напр. UTAV)", "ICAO Code (4 letters, e.g. UTAV)")) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("add_favorite_icao_input"),
        )
      },
      confirmButton = {
        Button(
          enabled = newIcao.length == 4,
          onClick = {
            onAddFavorite(newIcao)
            showAddFavoriteDialog = false
          },
          modifier = Modifier.testTag("confirm_add_favorite_button"),
        ) {
          Text(tr("Сохранить", "Save"))
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddFavoriteDialog = false }) {
          Text(tr("Отмена", "Cancel"))
        }
      },
    )
  }

  if (showAddFavoriteRunwayDialog) {
    val activePair = station.runways.getOrElse(selectedRunwayPairIndex) { station.runways.first() }
    var rwyIcao by remember { mutableStateOf(station.icao) }
    var rwyDesignator by remember { mutableStateOf(activePair.primaryDesignator) }
    var rwyHeading by remember { mutableStateOf(activePair.primaryHeadingDeg.toString()) }
    var rwyNote by remember { mutableStateOf("") }
    val headingInt = rwyHeading.trim().toIntOrNull()
    val canSave = rwyIcao.length == 4 && rwyDesignator.isNotBlank() && headingInt != null && headingInt in 1..360

    AlertDialog(
      onDismissRequest = { showAddFavoriteRunwayDialog = false },
      modifier = Modifier.testTag("favorite_runway_editor_dialog"),
      title = {
        Text(
          LocalizationManager.pick(
            lang,
            "Добавить избранную ВПП",
            "Add Favorite Runway",
            "Saýlanan UGZ goşmak",
          ),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = rwyIcao,
            onValueChange = { raw ->
              rwyIcao = raw.uppercase().filter { it.isLetter() }.take(4)
            },
            label = { Text(LocalizationManager.pick(lang, "Код ICAO (4 буквы)", "ICAO Code (4 letters)", "ICAO kody (4 harp)")) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("favorite_runway_icao_input"),
          )
          OutlinedTextField(
            value = rwyDesignator,
            onValueChange = { raw ->
              rwyDesignator = raw.uppercase().filter { it.isLetterOrDigit() }.take(3)
            },
            label = { Text(LocalizationManager.pick(lang, "Полоса (напр. 17L, 35)", "Runway (e.g. 17L, 35)", "UGZ (mys. 17L, 35)")) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("favorite_runway_designator_input"),
          )
          OutlinedTextField(
            value = rwyHeading,
            onValueChange = { raw ->
              rwyHeading = raw.filter { it.isDigit() }.take(3)
            },
            label = { Text(LocalizationManager.pick(lang, "Курс МПУ (1–360°)", "Magnetic Heading (1–360°)", "Magnit ugry (1–360°)")) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("favorite_runway_heading_input"),
          )
          OutlinedTextField(
            value = rwyNote,
            onValueChange = { raw -> rwyNote = raw.take(60) },
            label = { Text(LocalizationManager.pick(lang, "Заметка (необязательно)", "Note (optional)", "Bellik (hökmany däl)")) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("favorite_runway_note_input"),
          )
        }
      },
      confirmButton = {
        Button(
          enabled = canSave,
          onClick = {
            val hdg = headingInt ?: return@Button
            onAddFavoriteRunway(rwyIcao, rwyDesignator, hdg, rwyNote)
            showAddFavoriteRunwayDialog = false
          },
          modifier = Modifier.testTag("confirm_add_favorite_runway_button"),
        ) {
          Text(LocalizationManager.pick(lang, "Сохранить", "Save", "Ýatda sakla"))
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddFavoriteRunwayDialog = false }) {
          Text(LocalizationManager.pick(lang, "Отмена", "Cancel", "Ýatyr"))
        }
      },
    )
  }
}


private fun classifyMetarToken(token: String, language: AppLanguage = AppLanguage.RU): String {
  fun l(ru: String, en: String, tk: String): String = when (language) {
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
    AppLanguage.TK -> tk
  }
  return when {
    token == "METAR" || token == "SPECI" -> l("Тип", "Type", "Görnüş")
    Regex("^[A-Z]{4}$").matches(token) && token !in setOf("CAVOK", "NOSIG", "TEMPO", "BECMG") -> "ICAO"
    Regex("^\\d{6}Z$").matches(token) -> l("Время", "Time", "Wagt")
    Regex("^(\\d{3}|VRB)\\d{2,3}(G\\d{2,3})?(KT|MPS)$").matches(token) -> l("Ветер", "Wind", "Şemal")
    Regex("^\\d{3}V\\d{3}$").matches(token) -> l("Сектор", "Sector", "Sektor")
    token == "CAVOK" || Regex("^(\\d{4}|\\d+SM)$").matches(token) -> l("Видимость", "Visibility", "Görüş")
    Regex("^(FEW|SCT|BKN|OVC|VV)\\d{3}.*$").matches(token) -> l("Облака", "Clouds", "Bulutlar")
    Regex("^M?\\d{2}/M?\\d{2}$").matches(token) -> "T / DP"
    Regex("^[QA]\\d{4}$").matches(token) -> "QNH"
    Regex("^R\\d{2}[LRC]?/.*$").matches(token) -> l("ВПП", "RWY", "UGZ")
    token in setOf("NOSIG", "TEMPO", "BECMG") -> l("Тренд", "Trend", "Trend")
    else -> l("Код", "Code", "Kod")
  }
}
