package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AirportCatalog
import com.example.data.AutoRefreshInterval
import com.example.data.DataSourceMode
import com.example.data.ServerConfig
import com.example.domain.UnitConverter
import com.example.model.AppLanguage
import com.example.model.AirportStation
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.RunwayCalculation
import com.example.model.SavedWeatherPreset
import com.example.model.VisibilityUnit
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import androidx.compose.material.icons.automirrored.filled.MenuBook

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeteoTopToolbar(
  station: AirportStation,
  metarObsUtc: String,
  isNightMode: Boolean,
  isFullscreen: Boolean,
  isLoading: Boolean,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  isFavorite: Boolean,
  serverConfig: ServerConfig,
  cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  autoRefreshEnabled: Boolean = true,
  autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  autoRefreshIntervalSeconds: Int = 0,
  nextAutoRefreshEpochMs: Long? = null,
  onToggleAutoRefresh: (Boolean) -> Unit = {},
  onSelectAutoRefreshInterval: (Int) -> Unit = {},
  onRefresh: () -> Unit,
  onToggleNight: () -> Unit,
  onOpenLog: () -> Unit = {},
  onOpenMetarTable: () -> Unit = {},
  onToggleFullscreen: () -> Unit = {},
  onToggleWindUnit: () -> Unit,
  onTogglePressureUnit: () -> Unit,
  onToggleCloudAltitudeUnit: () -> Unit = {},
  onToggleVisibilityUnit: () -> Unit = {},
  onToggleFavorite: () -> Unit,
  onSelectStation: (String) -> Unit,
  onSelectSourceMode: (DataSourceMode) -> Unit,
  favoriteIcaos: List<String> = emptyList(),
  recentSearches: List<String> = emptyList(),
  cachedWeatherByIcao: Map<String, DecodedWeather> = emptyMap(),
  savedPresets: List<SavedWeatherPreset> = emptyList(),
  unreadAlertCount: Int = 0,
  alertsEnabled: Boolean = true,
  activeSigmetCount: Int = 0,
  notamCount: Int = 0,
  criticalNotamCount: Int = 0,
  onOpenSectionsHub: () -> Unit = {},
  onSaveCurrentSetup: () -> Unit = {},
  onApplySavedPreset: (String) -> Unit = {},
  onOpenAlertsDialog: () -> Unit = {},
  onOpenStationDialog: () -> Unit,
  onOpenServerDialog: () -> Unit,
  onOpenAboutDialog: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onOpenAbbreviations: () -> Unit = {},
  onOpenMap: () -> Unit = {},
  onOpenRadar: () -> Unit = {},
  onOpenSigmetDialog: () -> Unit = {},
  onOpenHistory24h: () -> Unit = {},
  onOpenExportDialog: () -> Unit = {},
  onOpenDecoder: () -> Unit = {},
  onOpenPressureUtility: () -> Unit = {},
  onOpenMyAirports: () -> Unit = {},
  onOpenD3Trends: () -> Unit = {},
  onOpenCrosswindCalculator: () -> Unit = {},
  onOpenComparison: () -> Unit = {},
  onShareWeather: () -> Unit = {},
  onShareShiftBriefPdf: (() -> Unit)? = null,
  showDualWindRose: Boolean = false,
  onToggleDualWindRose: () -> Unit = {},
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var stationMenuExpanded by remember { mutableStateOf(false) }
  var seenMenuExpanded by remember { mutableStateOf(false) }
  var sourceMenuExpanded by remember { mutableStateOf(false) }
  var autoRefreshMenuExpanded by remember { mutableStateOf(false) }
  val activeMode = serverConfig.resolvedMode()
  val seenAirports = remember(station.icao, recentSearches, cachedWeatherByIcao) {
    buildList {
      add(station.icao)
      recentSearches.forEach { code ->
        val up = code.trim().uppercase()
        if (up.length == 4 && up !in this) add(up)
      }
      cachedWeatherByIcao.keys.forEach { code ->
        val up = code.trim().uppercase()
        if (up.length == 4 && up !in this) add(up)
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(palette.panelSurface)
      .border(1.dp, palette.border)
      .padding(horizontal = 6.dp, vertical = if (compactMode) 3.dp else 4.dp),
  ) {
    // Single Unified Compact Toolbar Row (wraps automatically on narrow portrait phones; 1 row on wide/landscape)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(end = 1.dp),
      ) {
        Text(
          text = com.example.model.AuthorBrand.APP_TITLE,
          color = palette.textPrimary,
          fontSize = if (compactMode) 12.5.sp else 13.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .widthIn(max = 110.dp)
            .testTag("toolbar_brand_title")
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenStationDialog)
            .padding(horizontal = 3.dp, vertical = 3.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Box {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .testTag("toolbar_station_selector")
              .heightIn(min = 30.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(palette.secondaryFieldBackground)
              .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
              .clickable { stationMenuExpanded = true }
              .padding(start = 5.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
          ) {
            Text(
              text = station.icao,
              color = palette.textPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Icon(
              imageVector = Icons.Filled.ArrowDropDown,
              contentDescription = tr("Выбрать аэропорт", "Select airport", "Aeroport saýla"),
              tint = palette.textSecondary,
              modifier = Modifier.size(15.dp),
            )
          }
          DropdownMenu(
            expanded = stationMenuExpanded,
            onDismissRequest = { stationMenuExpanded = false },
          ) {
            if (savedPresets.isNotEmpty()) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = tr("Сохранённые ВПП / профили:", "Saved runways / profiles:", "Ýatda saklanan UGZ / profiller:"),
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                  )
                },
                enabled = false,
                onClick = {},
              )
              savedPresets.forEach { preset ->
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "★ ${preset.name}",
                      fontWeight = FontWeight.SemiBold,
                    )
                  },
                  onClick = {
                    stationMenuExpanded = false
                    onApplySavedPreset(preset.id)
                  },
                  modifier = Modifier.testTag("station_menu_preset_${preset.id}"),
                )
              }
              HorizontalDivider()
            }
            AirportCatalog.presets.filter { it.icao.startsWith("UT") }.forEach { preset ->
              DropdownMenuItem(
                text = {
                  Text(
                    text = "${preset.icao} — ${preset.localizedCity(lang)}",
                    fontWeight = if (preset.icao == station.icao) FontWeight.Bold else FontWeight.Normal,
                  )
                },
                onClick = {
                  stationMenuExpanded = false
                  onSelectStation(preset.icao)
                },
                modifier = Modifier.testTag("toolbar_station_item_${preset.icao}"),
              )
            }
            if (seenAirports.isNotEmpty()) {
              HorizontalDivider()
              DropdownMenuItem(
                text = {
                  Text(
                    text = tr("Просмотренные аэропорты (${seenAirports.size}):", "Seen airports (${seenAirports.size}):", "Görlen aeroportlar (${seenAirports.size}):"),
                    color = palette.accentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                  )
                },
                enabled = false,
                onClick = {},
              )
              seenAirports.forEach { icaoCode ->
                val stInfo = AirportCatalog.findOrDefault(icaoCode)
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "$icaoCode — ${stInfo.localizedCity(lang)}",
                      fontWeight = if (icaoCode == station.icao) FontWeight.Bold else FontWeight.Normal,
                    )
                  },
                  onClick = {
                    stationMenuExpanded = false
                    onSelectStation(icaoCode)
                  },
                )
              }
            }
            HorizontalDivider()
            DropdownMenuItem(
              text = { Text(tr("Все аэропорты / Ввод METAR…", "All airports / Enter METAR…", "Ähli aeroportlar / METAR giriz…")) },
              onClick = {
                stationMenuExpanded = false
                onOpenStationDialog()
              },
            )
          }
        }
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
          imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
          contentDescription = if (isFavorite) {
            tr("Убрать из Моих аэропортов", "Remove from My Airports", "Aerodromlarymdan aýyr")
          } else {
            tr("Добавить в Мои аэропорты", "Add to My Airports", "Aerodromlaryma goş")
          },
          tint = if (isFavorite) palette.metarAmber else palette.textMuted,
          modifier = Modifier
            .size(24.dp)
            .testTag("toolbar_favorite_toggle")
            .clickable(onClick = onToggleFavorite)
            .padding(2.dp),
        )
      }

      Text(
        text = "METAR $metarObsUtc",
        color = palette.metarAmber,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .testTag("metar_timestamp_badge")
          .clickable(onClick = onOpenStationDialog)
          .padding(horizontal = 2.dp, vertical = 4.dp),
      )

      // Quick Seen / Visited Airports Dropdown ("Görlen aeroportlar")
      Box {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier
            .testTag("toolbar_seen_airports_button")
            .heightIn(min = 30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(palette.buttonBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(3.dp))
            .clickable { seenMenuExpanded = true }
            .padding(start = 5.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.History,
            contentDescription = tr("Просмотренные аэропорты", "Seen airports", "Görlen aeroportlar"),
            tint = palette.accentCyan,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = tr(
              "Просм.(${seenAirports.size})",
              "Seen(${seenAirports.size})",
              "Gör.(${seenAirports.size})",
            ),
            color = palette.textPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(14.dp),
          )
        }

        DropdownMenu(
          expanded = seenMenuExpanded,
          onDismissRequest = { seenMenuExpanded = false },
          modifier = Modifier.testTag("seen_airports_dropdown_menu"),
        ) {
          DropdownMenuItem(
            text = {
              Text(
                text = tr(
                  "Просмотренные аэропорты (${seenAirports.size})",
                  "Visited / Seen Airports (${seenAirports.size})",
                  "Görlen aeroportlar (${seenAirports.size})",
                ),
                color = palette.metarAmber,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
            },
            enabled = false,
            onClick = {},
          )
          HorizontalDivider()
          seenAirports.forEach { icaoCode ->
            val stInfo = AirportCatalog.findOrDefault(icaoCode)
            val cached = cachedWeatherByIcao[icaoCode]
            val isCurrent = icaoCode.equals(station.icao, ignoreCase = true)
            val windBrief = cached?.let { wx ->
              if (wx.wind.isCalm) tr("Штиль", "Calm", "Asuda")
              else if (wx.wind.isVariable) "VRB ${UnitConverter.formatWindSpeedValue(wx.wind.speedKt, windUnit)} ${windUnit.label}"
              else String.format(
                Locale.US,
                "%03d° %d %s · %s",
                wx.wind.directionDeg ?: 0,
                UnitConverter.formatWindSpeedValue(wx.wind.speedKt, windUnit),
                windUnit.label,
                wx.observationTimeUtc,
              )
            }
            DropdownMenuItem(
              text = {
                Column {
                  Text(
                    text = "$icaoCode — ${stInfo.localizedCity(lang)}",
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) palette.accentCyan else palette.textPrimary,
                  )
                  if (windBrief != null) {
                    Text(
                      text = windBrief,
                      fontSize = 10.5.sp,
                      fontFamily = FontFamily.Monospace,
                      color = palette.textSecondary,
                    )
                  }
                }
              },
              trailingIcon = {
                if (isCurrent) {
                  Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.accentCyan,
                  )
                }
              },
              onClick = {
                seenMenuExpanded = false
                onSelectStation(icaoCode)
              },
              modifier = Modifier.testTag("seen_airport_item_$icaoCode"),
            )
          }
        }
      }

      // Direct Source Selector Chip
      Box {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(1.dp),
          modifier = Modifier
            .testTag("toolbar_source_selector")
            .heightIn(min = 30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(palette.buttonActiveBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(3.dp))
            .clickable { sourceMenuExpanded = true }
            .padding(start = 5.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
        ) {
          Text(
            text = activeMode.localizedShortLabel(lang),
            color = palette.textPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = tr("Выбрать источник данных", "Select data source", "Maglumat çeşmesini saýla"),
            tint = palette.textSecondary,
            modifier = Modifier.size(14.dp),
          )
        }

        DropdownMenu(
          expanded = sourceMenuExpanded,
          onDismissRequest = { sourceMenuExpanded = false },
        ) {
          DataSourceMode.entries.forEach { mode ->
            DropdownMenuItem(
              text = {
                Text(
                  text = mode.localizedDisplayName(lang),
                  fontWeight = if (mode == activeMode) FontWeight.Bold else FontWeight.Normal,
                )
              },
              onClick = {
                sourceMenuExpanded = false
                onSelectSourceMode(mode)
              },
              modifier = Modifier.testTag("source_mode_item_${mode.name}"),
            )
          }
          HorizontalDivider()
          DropdownMenuItem(
            text = {
              Text(
                tr("Источники данных и авто-вход…", "Data sources & auto-login…", "Maglumat çeşmeleri we awto-giriş…"),
                color = palette.metarAmber,
                fontWeight = FontWeight.SemiBold,
              )
            },
            onClick = {
              sourceMenuExpanded = false
              onOpenServerDialog()
            },
            modifier = Modifier.testTag("source_mode_open_settings"),
          )
          DropdownMenuItem(
            text = { Text(tr("О программе…", "About…", "Programma barada…")) },
            onClick = {
              sourceMenuExpanded = false
              onOpenAboutDialog()
            },
            modifier = Modifier.testTag("source_mode_open_about"),
          )
        }
      }

      ToolbarButton(
        label = tr("Обн.", "Refr.", "Täz."),
        isActive = true,
        isLoading = isLoading,
        icon = {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = tr("Обновить метеоданные вручную", "Refresh weather data manually", "Howa maglumatlaryny el bilen täzele"),
            tint = palette.metarAmber,
            modifier = Modifier.size(13.dp),
          )
        },
        testTag = "refresh_button",
        onClick = onRefresh,
      )

      val resolvedAutoInterval = AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
      val autoIntervalLabel = resolvedAutoInterval.localizedShortLabel(lang)
      Box {
        Text(
          text = if (autoRefreshEnabled) tr("АВТО $autoIntervalLabel", "AUTO $autoIntervalLabel", "AWTO $autoIntervalLabel") else tr("РУЧН.", "MANUAL", "ELKI"),
          color = if (autoRefreshEnabled) palette.headwindPositive else palette.textMuted,
          fontSize = 10.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .testTag("toolbar_auto_refresh_badge")
            .heightIn(min = 30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(palette.secondaryFieldBackground)
            .border(
              0.8.dp,
              if (autoRefreshEnabled) palette.borderStrong else palette.border,
              RoundedCornerShape(3.dp),
            )
            .clickable { autoRefreshMenuExpanded = true }
            .padding(horizontal = 5.dp, vertical = 6.dp),
        )

        DropdownMenu(
          expanded = autoRefreshMenuExpanded,
          onDismissRequest = { autoRefreshMenuExpanded = false },
          modifier = Modifier.testTag("toolbar_auto_refresh_menu"),
        ) {
          var nowMs by remember(autoRefreshMenuExpanded, nextAutoRefreshEpochMs) {
            mutableLongStateOf(System.currentTimeMillis())
          }
          LaunchedEffect(autoRefreshMenuExpanded, nextAutoRefreshEpochMs, autoRefreshEnabled) {
            if (autoRefreshMenuExpanded && autoRefreshEnabled && nextAutoRefreshEpochMs != null) {
              while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
              }
            }
          }
          val countdown = AutoRefreshInterval.formatCountdown(
            nextRefreshEpochMs = nextAutoRefreshEpochMs,
            enabled = autoRefreshEnabled,
            language = lang,
            nowMs = nowMs,
          )

          DropdownMenuItem(
            text = {
              Column {
                Text(
                  text = if (autoRefreshEnabled) {
                    tr("Автообновление: ВКЛ", "Auto-Refresh: ON", "Awtotäzeleme: AÇYK")
                  } else {
                    tr("Автообновление: ВЫКЛ", "Auto-Refresh: OFF", "Awtotäzeleme: ÖÇÜK")
                  },
                  fontWeight = FontWeight.Bold,
                  color = if (autoRefreshEnabled) palette.headwindPositive else palette.textPrimary,
                )
                Text(
                  text = if (autoRefreshEnabled && nextAutoRefreshEpochMs != null) {
                    tr("След. обновление через $countdown", "Next update in $countdown", "Indiki täzeleme: $countdown")
                  } else {
                    tr("Нажмите для включения", "Tap to enable", "Açmak üçin basyň")
                  },
                  fontSize = 11.sp,
                  color = palette.textSecondary,
                )
              }
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Sync,
                contentDescription = null,
                tint = if (autoRefreshEnabled) palette.headwindPositive else palette.textMuted,
              )
            },
            onClick = {
              onToggleAutoRefresh(!autoRefreshEnabled)
            },
            modifier = Modifier.testTag("toolbar_auto_refresh_menu_toggle"),
          )

          HorizontalDivider()

          AutoRefreshInterval.entries.forEach { interval ->
            val isSelected = interval == resolvedAutoInterval
            DropdownMenuItem(
              text = {
                Text(
                  text = interval.localizedLabel(lang),
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected) palette.metarAmber else palette.textPrimary,
                )
              },
              trailingIcon = {
                if (isSelected) {
                  Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.metarAmber,
                  )
                }
              },
              onClick = {
                onSelectAutoRefreshInterval(interval.stateCode)
                if (!autoRefreshEnabled) {
                  onToggleAutoRefresh(true)
                }
                autoRefreshMenuExpanded = false
              },
              modifier = Modifier.testTag("toolbar_auto_refresh_menu_interval_${interval.tagKey}"),
            )
          }

          HorizontalDivider()

          DropdownMenuItem(
            text = {
              Text(
                text = tr("Обновить METAR/TAF сейчас", "Refresh METAR/TAF Now", "METAR/TAF häzir täzele"),
                fontWeight = FontWeight.SemiBold,
              )
            },
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, tint = palette.metarAmber)
            },
            onClick = {
              autoRefreshMenuExpanded = false
              onRefresh()
            },
            modifier = Modifier.testTag("toolbar_auto_refresh_menu_refresh"),
          )

          DropdownMenuItem(
            text = {
              Text(tr("Все настройки...", "All Settings...", "Ähli sazlamalar..."))
            },
            leadingIcon = {
              Icon(imageVector = Icons.Filled.Settings, contentDescription = null)
            },
            onClick = {
              autoRefreshMenuExpanded = false
              onOpenSettings()
            },
            modifier = Modifier.testTag("toolbar_auto_refresh_menu_settings"),
          )
        }
      }

      // Compact Unit Toggles, Theme, Alerts, Settings & Sections Hub right inside the same FlowRow
      ToolbarButton(
        label = windUnit.label,
        isActive = windUnit != WindSpeedUnit.KT,
        testTag = "toolbar_wind_unit_toggle",
        onClick = onToggleWindUnit,
      )

      ToolbarButton(
        label = pressureUnit.label,
        isActive = pressureUnit != PressureUnit.HPA,
        testTag = "toolbar_pressure_unit_toggle",
        onClick = onTogglePressureUnit,
      )

      ToolbarButton(
        label = tr("Обл:", "Cld:", "Bul:") + cloudAltitudeUnit.label,
        isActive = cloudAltitudeUnit != CloudAltitudeUnit.METERS,
        testTag = "toolbar_cloud_unit_toggle",
        onClick = onToggleCloudAltitudeUnit,
      )

      ToolbarButton(
        label = tr("Вид:", "Vis:", "Gör:") + if (visibilityUnit == VisibilityUnit.METERS) tr("м", "m", "m") else "SM",
        isActive = visibilityUnit != VisibilityUnit.METERS,
        testTag = "toolbar_visibility_unit_toggle",
        onClick = onToggleVisibilityUnit,
      )

      ToolbarButton(
        label = if (isNightMode) tr("День", "Day", "Gün") else tr("Ночь", "Night", "Gije"),
        icon = {
          Icon(
            imageVector = if (isNightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            contentDescription = if (isNightMode) tr("Дневной режим", "Day mode", "Gündizki tertip") else tr("Ночной режим", "Night mode", "Gijeki tertip"),
            tint = palette.textPrimary,
            modifier = Modifier.size(12.dp),
          )
        },
        testTag = "night_mode_button",
        onClick = onToggleNight,
      )

      ToolbarButton(
        label = if (unreadAlertCount > 0) tr("Тревога ($unreadAlertCount)", "Alert ($unreadAlertCount)", "Howp ($unreadAlertCount)") else tr("Опов.", "Alerts", "Duýd."),
        isActive = unreadAlertCount > 0,
        icon = {
          Icon(
            imageVector = if (unreadAlertCount > 0) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
            contentDescription = tr("Метеооповещения избранных аэродромов", "Favorite airport weather alerts", "Saýlanan aerodromlaryň howa duýduryşlary"),
            tint = when {
              unreadAlertCount > 0 -> palette.tailwindNegative
              alertsEnabled -> palette.metarAmber
              else -> palette.textMuted
            },
            modifier = Modifier.size(12.dp),
          )
        },
        testTag = "toolbar_alerts_button",
        onClick = onOpenAlertsDialog,
      )

      if (onShareShiftBriefPdf != null) {
        ToolbarButton(
          label = tr("PDF", "PDF", "PDF"),
          icon = {
            Icon(
              imageVector = Icons.Filled.PictureAsPdf,
              contentDescription = tr("Поделиться PDF-брифингом смены", "Share PDF shift briefing", "PDF çalşyk brifingini paýlaş"),
              tint = palette.metarAmber,
              modifier = Modifier.size(12.dp),
            )
          },
          testTag = "toolbar_quick_share_button",
          onClick = onShareShiftBriefPdf,
        )
      }

      ToolbarButton(
        label = tr("Настр.", "Set.", "Sazl."),
        icon = {
          Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = tr("Настройки единиц, темы и обновления", "Unit, theme & refresh settings", "Birlik, tema we täzeleme sazlamalary"),
            tint = palette.textPrimary,
            modifier = Modifier.size(12.dp),
          )
        },
        testTag = "toolbar_settings_button",
        onClick = onOpenSettings,
      )

      // Consolidated Sections & NOTAM Hub Button (replaces overflowing horizontal row)
      val sectionsBadge = when {
        criticalNotamCount > 0 -> "!$criticalNotamCount"
        activeSigmetCount > 0 -> "SIG $activeSigmetCount"
        notamCount > 0 -> "NTM $notamCount"
        else -> null
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .testTag("toolbar_sections_button")
          .heightIn(min = 30.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(palette.buttonActiveBackground)
          .border(
            width = 1.2.dp,
            color = if (criticalNotamCount > 0) palette.tailwindNegative else palette.accentCyan,
            shape = RoundedCornerShape(3.dp),
          )
          .clickable(onClick = onOpenSectionsHub)
          .padding(horizontal = 7.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Apps,
          contentDescription = tr("Все разделы и NOTAM", "All sections & NOTAM", "Ähli bölümler we NOTAM"),
          tint = if (criticalNotamCount > 0) palette.tailwindNegative else palette.accentCyan,
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = tr("Разделы", "Sections", "Bölümler"),
          color = palette.textPrimary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
        if (!sectionsBadge.isNullOrBlank()) {
          Text(
            text = sectionsBadge,
            color = if (criticalNotamCount > 0) palette.tailwindNegative else palette.metarAmber,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ToolbarButton(
  label: String,
  isActive: Boolean = false,
  isLoading: Boolean = false,
  icon: (@Composable () -> Unit)? = null,
  testTag: String,
  onClick: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val bg = if (isActive) palette.buttonActiveBackground else palette.buttonBackground

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    modifier = Modifier
      .testTag(testTag)
      .heightIn(min = 30.dp)
      .clip(RoundedCornerShape(3.dp))
      .background(bg)
      .border(1.dp, if (isActive) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 4.dp),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        strokeWidth = 2.dp,
        color = palette.metarAmber,
        modifier = Modifier.size(12.dp),
      )
    } else if (icon != null) {
      icon()
    }
    Text(
      text = label,
      color = palette.textPrimary,
      fontSize = 10.5.sp,
      fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@Composable
fun RunwayColumnPanel(
  station: AirportStation,
  selectedRunwayIndex: Int,
  calculation: RunwayCalculation,
  weather: DecodedWeather,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  isPrimarySelector: Boolean,
  onSelectRunwayPair: (Int) -> Unit,
  onSelectRunwayEnd: ((Int) -> Unit)? = null,
  onOpenCrosswindBreakdown: (() -> Unit)? = null,
  onOpenCustomRunwayDialog: (() -> Unit)? = null,
  onSelectStation: (String) -> Unit,
  onOpenStationDialog: () -> Unit,
  onToggleUnit: () -> Unit,
  onTogglePressureUnit: () -> Unit,
  visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  onToggleVisibilityUnit: (() -> Unit)? = null,
  onOpenManageRunways: (() -> Unit)? = null,
  maxCrosswindKt: Int? = null,
  compactMode: Boolean = false,
  metarFetchSeq: Long = 0L,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var dropdownExpanded by remember { mutableStateOf(false) }
  val allRunwayEnds = remember(station) { station.allRunwayEnds() }
  val headerTag = if (isPrimarySelector) "runway_dropdown_button" else "right_runway_dropdown_button"
  val sidePrefix = if (isPrimarySelector) "left" else "right"
  val gustCrosswindKt = remember(weather.wind, calculation.headingDeg) {
    weather.wind.gustKt?.let { gust ->
      if (weather.wind.isVariable || weather.wind.directionDeg == null) {
        gust.toDouble()
      } else {
        kotlin.math.abs(gust * kotlin.math.sin((weather.wind.directionDeg - calculation.headingDeg) * Math.PI / 180.0))
      }
    }
  }
  val peakCrosswindKt = maxOf(calculation.crosswindKt, gustCrosswindKt ?: 0.0)
  val crosswindExceeded = maxCrosswindKt != null && peakCrosswindKt > maxCrosswindKt + 0.05
  val crosswindCaution = maxCrosswindKt != null && !crosswindExceeded && peakCrosswindKt >= maxCrosswindKt * 0.75

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier.fillMaxWidth(),
  ) {
    // Interactive Runway End Selector Dropdown on BOTH left and right wind rose panels
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = if (compactMode) 3.dp else 6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .testTag(headerTag)
          .heightIn(min = if (compactMode) 28.dp else 36.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(if (crosswindExceeded) palette.tailwindNegative.copy(alpha = 0.14f) else palette.fieldBackground)
          .border(
            width = if (crosswindExceeded) 1.5.dp else 1.dp,
            color = if (crosswindExceeded) palette.tailwindNegative else if (crosswindCaution) palette.metarAmber else palette.border,
            shape = RoundedCornerShape(3.dp),
          )
          .clickable { dropdownExpanded = true }
          .padding(horizontal = 10.dp, vertical = if (compactMode) 3.dp else 5.dp),
      ) {
        Text(
          text = String.format(Locale.US, "%s %s · %03d°", station.icao, calculation.designator, calculation.headingDeg),
          color = if (crosswindExceeded) palette.tailwindNegative else palette.textPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.Filled.ArrowDropDown,
          contentDescription = tr("Выбрать ВПП или аэропорт", "Select runway or airport", "UGZ ýa-da aerodrom saýla"),
          tint = palette.textSecondary,
          modifier = Modifier.size(18.dp),
        )
      }

      DropdownMenu(
        expanded = dropdownExpanded,
        onDismissRequest = { dropdownExpanded = false },
      ) {
        allRunwayEnds.forEachIndexed { endIdx, endOpt ->
          val isCurrentEnd = endOpt.designator == calculation.designator &&
            endOpt.headingDeg == calculation.headingDeg
          val endComp = calculateRunwayWindComponents(endOpt.headingDeg, weather.wind)
          val hwStr = String.format(
            Locale.US,
            "%s%.1f",
            if (endComp.isTailwind) "-" else "+",
            UnitConverter.convertWindFromKnots(kotlin.math.abs(endComp.headwindKt), windUnit),
          )
          val xwStr = String.format(
            Locale.US,
            "%.1f",
            UnitConverter.convertWindFromKnots(endComp.crosswindKt, windUnit),
          )
          val endExceeded = maxCrosswindKt != null && endComp.crosswindKt > maxCrosswindKt + 0.05
          DropdownMenuItem(
            text = {
              Column {
                Text(
                  text = String.format(
                    Locale.US,
                    "%s %s (%03d°)  ↔  %s (%03d°)",
                    station.icao,
                    endOpt.designator,
                    endOpt.headingDeg,
                    endOpt.oppositeDesignator,
                    endOpt.oppositeHeadingDeg,
                  ),
                  fontWeight = if (isCurrentEnd) FontWeight.Bold else FontWeight.Normal,
                  color = if (isCurrentEnd) palette.accentCyan else palette.textPrimary,
                )
                Text(
                  text = "HW $hwStr ${windUnit.label} · XW $xwStr ${windUnit.label}",
                  fontSize = 10.sp,
                  fontFamily = FontFamily.Monospace,
                  color = if (endExceeded) palette.tailwindNegative else palette.textSecondary,
                )
              }
            },
            trailingIcon = {
              if (isCurrentEnd) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = null,
                  tint = palette.accentCyan,
                )
              }
            },
            onClick = {
              dropdownExpanded = false
              if (onSelectRunwayEnd != null) {
                onSelectRunwayEnd(endIdx)
              } else {
                onSelectRunwayPair(endOpt.pairIndex)
              }
            },
            modifier = Modifier.testTag("runway_end_item_${sidePrefix}_${endOpt.designator}"),
          )
        }
        if (onOpenCustomRunwayDialog != null) {
          HorizontalDivider()
          DropdownMenuItem(
            text = {
              Text(
                text = tr("Ввести свой курс ВПП (001°–360°)…", "Custom runway heading (001°–360°)…", "Öz UGZ kursiňizi giriziň (001°–360°)…"),
                color = palette.metarAmber,
                fontWeight = FontWeight.Bold,
              )
            },
            onClick = {
              dropdownExpanded = false
              onOpenCustomRunwayDialog()
            },
            modifier = Modifier.testTag("runway_custom_heading_${sidePrefix}_item"),
          )
        }
        if (onOpenCrosswindBreakdown != null) {
          HorizontalDivider()
          DropdownMenuItem(
            text = {
              Text(
                text = tr("Разбор ветра всех ВПП…", "Crosswind breakdown of all runways…", "Ähli UGZ şemal seljermesi…"),
                color = palette.accentCyan,
                fontWeight = FontWeight.SemiBold,
              )
            },
            onClick = {
              dropdownExpanded = false
              onOpenCrosswindBreakdown()
            },
            modifier = Modifier.testTag("runway_breakdown_${sidePrefix}_open"),
          )
        }
        HorizontalDivider()
        AirportCatalog.presets.filter { it.icao.startsWith("UT") }.forEach { preset ->
          DropdownMenuItem(
            text = {
              Text(
                text = "${preset.icao} — ${preset.localizedCity(lang)}",
                fontWeight = if (preset.icao == station.icao) FontWeight.Bold else FontWeight.Normal,
              )
            },
            onClick = {
              dropdownExpanded = false
              onSelectStation(preset.icao)
            },
          )
        }
        HorizontalDivider()
        if (onOpenManageRunways != null) {
          DropdownMenuItem(
            text = {
              Text(
                text = tr("Управлять ВПП (${station.icao})…", "Manage runways (${station.icao})…", "UGZ dolandyr (${station.icao})…"),
                color = palette.metarAmber,
                fontWeight = FontWeight.SemiBold,
              )
            },
            onClick = {
              dropdownExpanded = false
              onOpenManageRunways()
            },
            modifier = Modifier.testTag("runway_manage_button"),
          )
          HorizontalDivider()
        }
        DropdownMenuItem(
          text = { Text(tr("Другой аэропорт / Ввести METAR…", "Other airport / Enter METAR…", "Başga aeroport / METAR giriz…")) },
          onClick = {
            dropdownExpanded = false
            onOpenStationDialog()
          },
        )
      }
    }

    if ((crosswindExceeded || crosswindCaution) && maxCrosswindKt != null) {
      val warnColor = if (crosswindExceeded) palette.tailwindNegative else palette.metarAmber
      val peakDisp = UnitConverter.convertWindFromKnots(peakCrosswindKt, windUnit)
      val limitDisp = UnitConverter.convertWindFromKnots(maxCrosswindKt.toDouble(), windUnit)
      val unitLbl = windUnit.localizedLabel(lang)
      val isGustTriggered = gustCrosswindKt != null && gustCrosswindKt > calculation.crosswindKt + 0.05 && gustCrosswindKt > maxCrosswindKt + 0.05
      val warnText = if (crosswindExceeded) {
        if (isGustTriggered) {
          String.format(
            Locale.US,
            tr(
              "ПРЕВЫШЕН БОК. (ПОРЫВ): %.1f > %.0f %s",
              "XW EXCEEDED (GUST): %.1f > %.0f %s",
              "GAPDAL ÇÄKDEN GEÇDI (GÜÝÇ.): %.1f > %.0f %s",
            ),
            peakDisp,
            limitDisp,
            unitLbl,
          )
        } else {
          String.format(
            Locale.US,
            tr(
              "ПРЕВЫШЕН БОК. ВЕТЕР: %.1f > %.0f %s",
              "CROSSWIND EXCEEDED: %.1f > %.0f %s",
              "GAPDAL ŞEMAL ÇÄKDEN GEÇDI: %.1f > %.0f %s",
            ),
            peakDisp,
            limitDisp,
            unitLbl,
          )
        }
      } else {
        String.format(
          Locale.US,
          tr(
            "БОК. ВНИМАНИЕ: %.1f / %.0f %s",
            "CROSSWIND CAUTION: %.1f / %.0f %s",
            "GAPDAL ÜNS: %.1f / %.0f %s",
          ),
          peakDisp,
          limitDisp,
          unitLbl,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("runway_crosswind_warning_${sidePrefix}")
          .padding(bottom = 3.dp)
          .background(warnColor.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
          .border(1.dp, warnColor, RoundedCornerShape(3.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.WarningAmber,
          contentDescription = warnText,
          tint = warnColor,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = warnText,
          color = warnColor,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }

    // Wind Rose Dial Box
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .border(
          width = if (crosswindExceeded) 2.dp else if (crosswindCaution) 1.5.dp else 1.dp,
          color = if (crosswindExceeded) palette.tailwindNegative else if (crosswindCaution) palette.metarAmber else palette.border,
        )
        .background(palette.panelSurface),
    ) {
      RunwayWindRose(
        calculation = calculation,
        wind = weather.wind,
        windUnit = windUnit,
        onToggleUnit = onToggleUnit,
        maxCrosswindKt = maxCrosswindKt,
        compactMode = compactMode,
        metarFetchSeq = metarFetchSeq,
        modifier = Modifier.widthIn(max = if (compactMode) 330.dp else 400.dp),
      )
    }

    Spacer(modifier = Modifier.height(if (compactMode) 4.dp else 8.dp))

    // RVR & QFE Block
    Column(
      verticalArrangement = Arrangement.spacedBy(if (compactMode) 3.dp else 5.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      val (rvrVal, rvrUnit) = UnitConverter.formatRvrValueAndUnit(calculation.rvrMeters, visibilityUnit)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .then(
            if (onToggleVisibilityUnit != null) Modifier.clickable(onClick = onToggleVisibilityUnit)
            else Modifier,
          ),
      ) {
        InstrumentValueRow(
          label = "RVR",
          value = rvrVal,
          unit = rvrUnit,
          isHighlighted = true,
          compactMode = compactMode,
        )
      }
      val (qfeVal, qfeUnit) = UnitConverter.formatPressurePrimary(
        hpa = weather.qfeHpa,
        inHg = weather.qfeInHg,
        unit = pressureUnit,
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onTogglePressureUnit),
      ) {
        InstrumentValueRow(
          label = "QFE",
          value = qfeVal,
          unit = qfeUnit,
          isHighlighted = true,
          compactMode = compactMode,
        )
      }
      if (compactMode) {
        val secondaryQfe = UnitConverter.formatPressureSecondary(
          hpa = weather.qfeHpa,
          mmHg = weather.qfeMmHg,
          inHg = weather.qfeInHg,
          activeUnit = pressureUnit,
        )
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.secondaryFieldBackground)
            .padding(vertical = 2.dp, horizontal = 6.dp),
        ) {
          Text(
            text = secondaryQfe,
            color = palette.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
          )
        }
      } else {
        InstrumentValueRow(
          label = "",
          value = weather.qfeMmHg?.toString() ?: "---",
          unit = tr("мм.", "mm"),
          isHighlighted = false,
        )
        val altValue = if (pressureUnit == PressureUnit.HPA) {
          weather.qfeInHg?.let { String.format(Locale("ru"), "%.2f", it) } ?: "--,--"
        } else {
          weather.qfeHpa?.toString() ?: "----"
        }
        val altUnit = if (pressureUnit == PressureUnit.HPA) tr("дм.", "in") else tr("гПа", "hPa")
        InstrumentValueRow(
          label = "",
          value = altValue,
          unit = altUnit,
          isHighlighted = false,
        )
      }
    }
  }
}

@Composable
fun BoardStationHeaderStrip(
  station: AirportStation,
  weather: DecodedWeather,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var nowMillis by remember(weather.observationTimeUtc, weather.rawMetar) {
    mutableLongStateOf(System.currentTimeMillis())
  }
  LaunchedEffect(weather.observationTimeUtc, weather.rawMetar) {
    while (true) {
      delay(30_000L)
      nowMillis = System.currentTimeMillis()
    }
  }
  val staleness = remember(weather.observationTimeUtc, weather.rawMetar, nowMillis) {
    com.example.domain.MetarStalenessHelper.evaluate(
      observationTimeUtc = weather.observationTimeUtc,
      rawMetar = weather.rawMetar,
      nowMillis = nowMillis,
    )
  }
  val freshnessColor = when (staleness.freshness) {
    com.example.domain.MetarFreshness.FRESH -> palette.headwindPositive
    com.example.domain.MetarFreshness.AGING -> palette.metarAmber
    com.example.domain.MetarFreshness.STALE -> palette.tailwindNegative
    com.example.domain.MetarFreshness.UNKNOWN -> palette.textMuted
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("board_station_header_strip")
      .background(palette.fieldBackground, RoundedCornerShape(4.dp))
      .border(1.dp, palette.border, RoundedCornerShape(4.dp))
      .padding(horizontal = 8.dp, vertical = if (compactMode) 2.dp else 3.dp),
  ) {
    Text(
      text = "${station.icao} · ${station.localizedCity(lang)}",
      color = palette.textPrimary,
      fontSize = if (compactMode) 11.sp else 12.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = "METAR ${weather.observationTimeUtc} · ${tr("Превыш.", "Elev.", "Beý.")} ${station.elevationMeters}${tr("м", "m", "m")}",
      color = palette.metarAmber,
      fontSize = if (compactMode) 10.sp else 11.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
    )
    if (staleness.freshness != com.example.domain.MetarFreshness.UNKNOWN) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .testTag("metar_staleness_badge")
          .background(freshnessColor.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
          .border(0.8.dp, freshnessColor, RoundedCornerShape(3.dp))
          .padding(horizontal = 5.dp, vertical = 1.dp),
      ) {
        Text(
          text = staleness.shortLabel(lang),
          color = freshnessColor,
          fontSize = if (compactMode) 9.sp else 10.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

@Composable
fun FavoriteAirportsStrip(
  currentIcao: String,
  favoriteIcaos: List<String>,
  cachedWeatherByIcao: Map<String, DecodedWeather>,
  windUnit: WindSpeedUnit,
  onSelectStation: (String) -> Unit,
  compactMode: Boolean = true,
  modifier: Modifier = Modifier,
) {
  if (favoriteIcaos.isEmpty()) return
  val palette = LocalMeteoPalette.current
  val scrollState = rememberScrollState()

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("favorite_airports_strip")
      .horizontalScroll(scrollState)
      .padding(vertical = if (compactMode) 1.dp else 2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier.padding(end = 2.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = tr("Избранные аэропорты", "Favorite airports", "Saýlanan aeroportlar"),
        tint = palette.metarAmber,
        modifier = Modifier.size(12.dp),
      )
      Text(
        text = tr("Избр.:", "Fav:", "Saýl.:"),
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }

    favoriteIcaos.distinct().forEach { rawIcao ->
      val icao = rawIcao.trim().uppercase()
      val isSelected = icao.equals(currentIcao, ignoreCase = true)
      val cached = cachedWeatherByIcao[icao]
      val category = cached?.let { com.example.domain.AirportMapProjection.evaluateFlightCategory(it) }
      val dotColor = when (category) {
        com.example.domain.FlightCategory.VFR -> palette.headwindPositive
        com.example.domain.FlightCategory.MVFR -> palette.metarAmber
        com.example.domain.FlightCategory.IFR -> palette.tailwindNegative
        else -> palette.textMuted
      }
      val windTag = cached?.wind?.let { w ->
        when {
          w.isCalm -> "CLM"
          w.isVariable -> "VRB/${UnitConverter.formatWindSpeedValue(w.speedKt, windUnit)}"
          w.directionDeg != null -> String.format(
            Locale.US,
            "%03d/%s",
            w.directionDeg,
            UnitConverter.formatWindSpeedValue(w.speedKt, windUnit),
          )
          else -> null
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .testTag("favorite_airport_chip_$icao")
          .heightIn(min = if (compactMode) 26.dp else 30.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (isSelected) palette.buttonActiveBackground else palette.fieldBackground)
          .border(
            width = if (isSelected) 1.4.dp else 1.dp,
            color = if (isSelected) palette.accentCyan else palette.borderStrong,
            shape = RoundedCornerShape(4.dp),
          )
          .clickable { onSelectStation(icao) }
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .clip(RoundedCornerShape(50))
            .background(dotColor),
        )
        Text(
          text = icao,
          color = if (isSelected) palette.accentCyan else palette.textPrimary,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
        )
        if (windTag != null) {
          Text(
            text = windTag,
            color = palette.textSecondary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
fun BoardUtcClockHeader(
  station: AirportStation,
  weather: DecodedWeather,
  localClock: String,
  compactMode: Boolean = false,
  compactBetweenCircles: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  if (compactBetweenCircles) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(1.dp),
      modifier = modifier
        .fillMaxWidth()
        .testTag("board_utc_clock_card")
        .background(palette.fieldBackground, RoundedCornerShape(6.dp))
        .border(1.2.dp, palette.borderStrong, RoundedCornerShape(6.dp))
        .padding(horizontal = 8.dp, vertical = if (compactMode) 4.dp else 6.dp),
    ) {
      Text(
        text = tr("Время UTC", "Time UTC", "Wagt UTC"),
        color = palette.metarAmber,
        fontSize = if (compactMode) 10.sp else 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        textAlign = TextAlign.Center,
      )
      Text(
        text = localClock,
        color = palette.accentCyan,
        fontSize = if (compactMode) 22.sp else 26.sp,
        lineHeight = if (compactMode) 25.sp else 29.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.5.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.testTag("board_utc_clock_value"),
      )
    }
    return
  }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(if (compactMode) 2.dp else 4.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("board_utc_clock_card")
      .background(palette.fieldBackground, RoundedCornerShape(8.dp))
      .border(1.5.dp, palette.borderStrong, RoundedCornerShape(8.dp))
      .padding(horizontal = 16.dp, vertical = if (compactMode) 6.dp else 12.dp),
  ) {
    Text(
      text = "${station.icao} · ${station.localizedCity(lang)} · METAR ${weather.observationTimeUtc} UTC · ${tr("Превыш.", "Elev.", "Beýik.")} ${station.elevationMeters} ${tr("м", "m", "m")}",
      color = palette.textSecondary,
      fontSize = if (compactMode) 11.5.sp else 13.5.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = tr("Время UTC", "Time UTC", "Wagt UTC"),
      color = palette.metarAmber,
      fontSize = if (compactMode) 11.sp else 12.5.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 1.4.sp,
      textAlign = TextAlign.Center,
    )
    Text(
      text = localClock,
      color = palette.accentCyan,
      fontSize = if (compactMode) 36.sp else 48.sp,
      lineHeight = if (compactMode) 40.sp else 52.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 2.sp,
      textAlign = TextAlign.Center,
      maxLines = 1,
      modifier = Modifier.testTag("board_utc_clock_value"),
    )
  }
}

@Composable
fun CenterWeatherPanel(
  weather: DecodedWeather,
  localClock: String,
  pressureUnit: PressureUnit,
  onTogglePressureUnit: () -> Unit,
  cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  onToggleCloudAltitudeUnit: (() -> Unit)? = null,
  onToggleVisibilityUnit: (() -> Unit)? = null,
  station: AirportStation? = null,
  windTrend: WindTrendSummary? = null,
  windUnit: WindSpeedUnit = WindSpeedUnit.KT,
  compactMode: Boolean = false,
  showEmbeddedClock: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val sunTimes = remember(station?.latitude, station?.longitude) {
    station?.let {
      com.example.domain.SolarCalculator.calculateSunriseSunset(
        latitude = it.latitude,
        longitude = it.longitude,
        utcOffsetHours = 0,
        appendZuluSuffix = true,
      )
    }
  }
  val cloudsSummary = if (weather.clouds.isNotEmpty()) {
    weather.clouds.joinToString(" · ") { layer ->
      "${layer.cover} ${UnitConverter.formatCloudLayerHeight(layer.baseMeters, layer.baseFeet, cloudAltitudeUnit)}"
    }
  } else if (weather.isCavok) {
    "CAVOK"
  } else {
    "NSC"
  }

  if (compactMode) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = modifier.fillMaxWidth(),
    ) {
      if (showEmbeddedClock && station != null) {
        BoardUtcClockHeader(
          station = station,
          weather = weather,
          localClock = localClock,
          compactMode = true,
          compactBetweenCircles = true,
        )
      }
      // QNH + secondary mmHg/inHg/hPa
      val (qnhVal, qnhUnit) = UnitConverter.formatPressurePrimary(
        hpa = weather.qnhHpa,
        inHg = weather.qnhInHg,
        unit = pressureUnit,
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onTogglePressureUnit),
      ) {
        InstrumentValueRow(
          label = "QNH",
          value = qnhVal,
          unit = qnhUnit,
          isHighlighted = true,
          compactMode = true,
        )
      }
      val qnhSecondary = UnitConverter.formatPressureSecondary(
        hpa = weather.qnhHpa,
        mmHg = weather.qnhMmHg,
        inHg = weather.qnhInHg,
        activeUnit = pressureUnit,
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.secondaryFieldBackground)
          .padding(vertical = 2.dp, horizontal = 6.dp),
      ) {
        Text(
          text = qnhSecondary,
          color = palette.textSecondary,
          fontSize = 11.sp,
          maxLines = 1,
        )
      }

      // Row 3: T & DP side by side
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        CompactInlineMetric(
          label = "T",
          value = weather.temperatureC?.toString() ?: "--",
          unit = "°C",
          modifier = Modifier.weight(1f),
        )
        CompactInlineMetric(
          label = "DP",
          value = weather.dewPointC?.toString() ?: "--",
          unit = "°C",
          modifier = Modifier.weight(1f),
        )
      }

      // Row 4: Явления погоды
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = tr("Явления", "Weather"),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.width(56.dp),
        )
        Box(
          contentAlignment = Alignment.CenterStart,
          modifier = Modifier
            .weight(1f)
            .background(palette.fieldBackground)
            .border(1.dp, palette.border)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = weather.weatherPhenomena,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Row 5: MOR & ВНГО side by side
      val (compactMorVal, compactMorUnit) = UnitConverter.formatVisibility(
        visibilityMeters = weather.visibilityMeters,
        isCavok = weather.isCavok,
        visibilityUnit = visibilityUnit,
      )
      val (compactCeilVal, compactCeilUnit) = UnitConverter.formatCeilingValueAndUnit(
        ceilingMeters = weather.ceilingMeters,
        ceilingFeet = weather.ceilingFeet,
        isCavok = weather.isCavok,
        cloudAltitudeUnit = cloudAltitudeUnit,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        CompactInlineMetric(
          label = "MOR",
          value = compactMorVal,
          unit = compactMorUnit,
          modifier = Modifier
            .weight(1f)
            .then(
              if (onToggleVisibilityUnit != null) Modifier.clickable(onClick = onToggleVisibilityUnit)
              else Modifier,
            ),
        )
        CompactInlineMetric(
          label = tr("ВНГО", "Ceil"),
          value = compactCeilVal,
          unit = if (weather.ceilingFeet != null || weather.ceilingMeters != null) compactCeilUnit else "",
          modifier = Modifier
            .weight(1f)
            .then(
              if (onToggleCloudAltitudeUnit != null) Modifier.clickable(onClick = onToggleCloudAltitudeUnit)
              else Modifier,
            ),
        )
      }

      // Row 6: Enlarged, clear Cloud Layers badge
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.fieldBackground)
          .border(1.2.dp, palette.borderStrong)
          .then(
            if (onToggleCloudAltitudeUnit != null) Modifier.clickable(onClick = onToggleCloudAltitudeUnit)
            else Modifier,
          )
          .padding(vertical = 5.dp, horizontal = 8.dp),
      ) {
        Text(
          text = cloudsSummary,
          color = palette.textPrimary,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.ExtraBold,
          lineHeight = 17.sp,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Bottom Row: Восход UTC / Заход UTC + Daylight
      Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("center_sunrise_sunset_row"),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          CompactLabeledBox(label = tr("Восход UTC", "Sunrise UTC", "Gün dogýan UTC"), value = weather.sunriseLocal, strong = false, modifier = Modifier.weight(1f))
          CompactLabeledBox(label = tr("Заход UTC", "Sunset UTC", "Gün ýaşýan UTC"), value = weather.sunsetLocal, strong = false, modifier = Modifier.weight(1f))
        }
        if (sunTimes != null && sunTimes.daylightDurationFormatted != "--:--") {
          Text(
            text = tr(
              "День: ${sunTimes.daylightDurationFormatted} · Сумерки: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
              "Day: ${sunTimes.daylightDurationFormatted} · Twilight: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
              "Gündiz: ${sunTimes.daylightDurationFormatted} · Şapak: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
            ),
            color = palette.textSecondary,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
    return
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    if (showEmbeddedClock && station != null) {
      BoardUtcClockHeader(
        station = station,
        weather = weather,
        localClock = localClock,
        compactMode = false,
        compactBetweenCircles = true,
      )
    }
    // QNH (гПа, мм, дм)
    val (qnhValFull, qnhUnitFull) = UnitConverter.formatPressurePrimary(
      hpa = weather.qnhHpa,
      inHg = weather.qnhInHg,
      unit = pressureUnit,
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onTogglePressureUnit),
    ) {
      InstrumentValueRow(
        label = "QNH",
        value = qnhValFull,
        unit = qnhUnitFull,
        isHighlighted = true,
      )
    }
    InstrumentValueRow(
      label = "",
      value = weather.qnhMmHg?.toString() ?: "---",
      unit = tr("мм.", "mm"),
      isHighlighted = false,
    )
    val qnhAltVal = if (pressureUnit == PressureUnit.HPA) {
      weather.qnhInHg?.let { String.format(Locale("ru"), "%.2f", it) } ?: "--,--"
    } else {
      weather.qnhHpa?.toString() ?: "----"
    }
    val qnhAltUnit = if (pressureUnit == PressureUnit.HPA) tr("дм.", "in") else tr("гПа", "hPa")
    InstrumentValueRow(
      label = "",
      value = qnhAltVal,
      unit = qnhAltUnit,
      isHighlighted = false,
    )

    // T & DP
    InstrumentValueRow(
      label = "T",
      value = weather.temperatureC?.toString() ?: "--",
      unit = "°C",
      isHighlighted = true,
    )
    InstrumentValueRow(
      label = "DP",
      value = weather.dewPointC?.toString() ?: "--",
      unit = "°C",
      isHighlighted = true,
    )

    // Явления погоды
    Text(
      text = tr("Явления погоды", "Weather Phenomena"),
      color = palette.textSecondary,
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.padding(top = 2.dp),
    )
    Box(
      contentAlignment = Alignment.CenterStart,
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.fieldBackground)
        .border(1.dp, palette.border)
        .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
      Text(
        text = weather.weatherPhenomena,
        color = palette.textPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    // MOR & ВНГО
    val (morVal, morUnit) = UnitConverter.formatVisibility(
      visibilityMeters = weather.visibilityMeters,
      isCavok = weather.isCavok,
      visibilityUnit = visibilityUnit,
    )
    val (ceilVal, ceilUnit) = UnitConverter.formatCeilingValueAndUnit(
      ceilingMeters = weather.ceilingMeters,
      ceilingFeet = weather.ceilingFeet,
      isCavok = weather.isCavok,
      cloudAltitudeUnit = cloudAltitudeUnit,
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .then(
          if (onToggleVisibilityUnit != null) Modifier.clickable(onClick = onToggleVisibilityUnit)
          else Modifier,
        ),
    ) {
      InstrumentValueRow(
        label = "MOR",
        value = morVal,
        unit = morUnit,
        isHighlighted = true,
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .then(
          if (onToggleCloudAltitudeUnit != null) Modifier.clickable(onClick = onToggleCloudAltitudeUnit)
          else Modifier,
        ),
    ) {
      InstrumentValueRow(
        label = tr("ВНГО", "Ceiling"),
        value = ceilVal,
        unit = if (weather.ceilingFeet != null || weather.ceilingMeters != null) ceilUnit else "",
        isHighlighted = true,
      )
    }

    // Enlarged Cloud Layers Box (easy to read at a glance)
    Text(
      text = tr("Слои облачности", "Cloud Layers", "Bulut gatlaklary"),
      color = palette.textSecondary,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = 2.dp),
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.fieldBackground)
        .border(1.2.dp, palette.borderStrong)
        .then(
          if (onToggleCloudAltitudeUnit != null) Modifier.clickable(onClick = onToggleCloudAltitudeUnit)
          else Modifier,
        )
        .padding(vertical = 7.dp, horizontal = 10.dp),
    ) {
      Text(
        text = cloudsSummary,
        color = palette.textPrimary,
        fontSize = 15.5.sp,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    // Bottom Row: Восход / Заход (UTC) + Daylight & Civil Twilight
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 4.dp)
        .testTag("center_sunrise_sunset_row"),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = tr("Восход UTC", "Sunrise UTC", "Gün dogýan UTC"),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .background(palette.fieldBackground)
              .border(1.dp, palette.border)
              .padding(vertical = 5.dp),
          ) {
            Text(
              text = weather.sunriseLocal,
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = tr("Заход UTC", "Sunset UTC", "Gün ýaşýan UTC"),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .background(palette.fieldBackground)
              .border(1.dp, palette.border)
              .padding(vertical = 5.dp),
          ) {
            Text(
              text = weather.sunsetLocal,
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
      if (sunTimes != null && sunTimes.daylightDurationFormatted != "--:--") {
        Text(
          text = tr(
            "Световой день: ${sunTimes.daylightDurationFormatted} · Сумерки: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
            "Daylight: ${sunTimes.daylightDurationFormatted} · Civil tw.: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
            "Gündiz dowamlylygy: ${sunTimes.daylightDurationFormatted} · Şapak: ${sunTimes.civilDawnLocal}–${sunTimes.civilDuskLocal}",
          ),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun CompactLabeledBox(
  label: String,
  value: String,
  strong: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = 10.5.sp,
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.fieldBackground)
        .border(1.dp, if (strong) palette.borderStrong else palette.border)
        .padding(vertical = 3.dp),
    ) {
      Text(
        text = value,
        color = palette.textPrimary,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun CompactInlineMetric(
  label: String,
  value: String,
  unit: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier,
  ) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.width(34.dp),
    )
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(1f)
        .background(palette.fieldBackground)
        .border(1.dp, palette.borderStrong)
        .padding(vertical = 3.dp, horizontal = 4.dp),
    ) {
      Text(
        text = value,
        color = palette.textPrimary,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
    if (unit.isNotEmpty()) {
      Text(
        text = unit,
        color = palette.textSecondary,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(start = 3.dp),
      )
    }
  }
}

@Composable
fun InstrumentValueRow(
  label: String,
  value: String,
  unit: String,
  isHighlighted: Boolean,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = if (compactMode) 12.sp else 14.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.width(if (compactMode) 38.dp else 48.dp),
    )

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(1f)
        .background(if (isHighlighted) palette.fieldBackground else palette.secondaryFieldBackground)
        .then(
          if (isHighlighted) {
            Modifier.border(1.dp, palette.borderStrong)
          } else {
            Modifier
          },
        )
        .padding(vertical = if (compactMode) 3.dp else 6.dp, horizontal = 6.dp),
    ) {
      Text(
        text = value,
        color = if (isHighlighted) palette.textPrimary else palette.textSecondary,
        fontSize = when {
          compactMode && isHighlighted -> 15.sp
          compactMode -> 13.sp
          isHighlighted -> 18.sp
          else -> 15.sp
        },
        fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
    }

    Text(
      text = unit,
      color = palette.textSecondary,
      fontSize = if (compactMode) 11.5.sp else 12.5.sp,
      modifier = Modifier
        .width(if (compactMode) 30.dp else 36.dp)
        .padding(start = 5.dp),
    )
  }
}

@Composable
fun MetarTafFooter(
  weather: DecodedWeather,
  station: AirportStation,
  onOpenMetarTable: () -> Unit,
  onOpenAboutDialog: () -> Unit = {},
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val textFontSize = if (compactMode) 12.5.sp else 13.5.sp
  val textLineHeight = if (compactMode) 16.5.sp else 18.sp

  Column(
    verticalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 7.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    // Full-screen wrapped TAF card (no single-line truncation or side-label split)
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("taf_footer_row")
        .background(palette.fieldBackground, RoundedCornerShape(6.dp))
        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
        .padding(horizontal = 10.dp, vertical = if (compactMode) 6.dp else 8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "TAF",
          color = palette.accentCyan,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier
            .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
            .border(0.8.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(
          text = "${station.icao} · ${tr("Полный прогноз", "Full forecast", "Doly çaklama")}",
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = weather.rawTaf,
        color = palette.textPrimary,
        fontSize = textFontSize,
        fontFamily = FontFamily.Monospace,
        lineHeight = textLineHeight,
        softWrap = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // METAR card (full-width, no "META\nR" split, tappable to open structured METAR table)
    Column(
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("metar_footer_row")
        .clip(RoundedCornerShape(6.dp))
        .background(palette.fieldBackground, RoundedCornerShape(6.dp))
        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
        .clickable(onClick = onOpenMetarTable)
        .padding(horizontal = 10.dp, vertical = if (compactMode) 6.dp else 8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "METAR",
          color = palette.metarAmber,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier
            .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
            .border(0.8.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(
          text = "${station.icao} · ${tr("Таблица METAR ▾", "METAR Table ▾", "METAR Tablisasy ▾")}",
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = weather.rawMetar,
        color = palette.textPrimary,
        fontSize = textFontSize,
        fontFamily = FontFamily.Monospace,
        lineHeight = textLineHeight,
        softWrap = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    // Status bar
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.statusBarBg)
        .border(1.dp, palette.border)
        .padding(horizontal = 6.dp, vertical = if (compactMode) 2.5.dp else 4.dp),
    ) {
      Text(
        text = tr(
          "Источник: ${weather.sourceLabel} · Особые условия: ${weather.specialConditions} · наблюдение ${weather.observationTimeUtc} (UTC) · получено ${weather.receivedTimeLocal}",
          "Source: ${weather.sourceLabel} · Special: ${weather.specialConditions} · obs ${weather.observationTimeUtc} (UTC) · rx ${weather.receivedTimeLocal}",
        ),
        color = palette.textSecondary,
        fontSize = if (compactMode) 10.sp else 11.sp,
        lineHeight = if (compactMode) 12.sp else 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    // Discreet application info footer (opens Author tab on tap)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(3.dp))
        .clickable(onClick = onOpenAboutDialog)
        .padding(horizontal = 4.dp, vertical = if (compactMode) 1.dp else 2.dp)
        .testTag("board_owner_footer"),
    ) {
      Text(
        text = "${com.example.model.AuthorBrand.APP_TITLE} v${com.example.model.AuthorBrand.APP_VERSION}",
        color = palette.textMuted,
        fontSize = if (compactMode) 9.5.sp else 10.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier.padding(end = 8.dp),
      )
      Text(
        text = tr("О программе", "About"),
        color = palette.textMuted,
        fontSize = if (compactMode) 9.5.sp else 10.sp,
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}
