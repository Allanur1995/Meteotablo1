package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.LocalizationManager
import com.example.model.AirportStation
import com.example.model.AuthorBrand
import com.example.model.NotamNotice
import com.example.model.NotamSeverity
import com.example.model.SavedWeatherPreset
import com.example.ui.components.NotamDashboardSection
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun NotamScreen(
  station: AirportStation,
  notices: List<NotamNotice>,
  isLoading: Boolean,
  statusMessage: String?,
  isFullscreen: Boolean,
  onRefresh: () -> Unit,
  onApplyRawNotamFeed: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  val criticalCount = remember(notices) { notices.count { it.severity == NotamSeverity.CRITICAL } }
  val highCount = remember(notices) { notices.count { it.severity == NotamSeverity.HIGH } }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("notam_screen")
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 980.dp)
        .align(Alignment.TopCenter),
    ) {
      // Top Pinned Navigation Bar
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
              .testTag("notam_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = pick("Назад к табло", "Back to board", "Tablo gaýt"),
              tint = palette.textPrimary,
            )
          }
          Column {
            Text(
              text = "NOTAM · ${station.icao} · ${station.localizedCity(lang)}",
              color = palette.textPrimary,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = pick(
                "Отдельный раздел активных извещений NOTAM и ручной разбор",
                "Dedicated NOTAM feed, severity filter & manual parser",
                "Aýratyn NOTAM bölümi, möhümlik süzgüji we el bilen derňew",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(palette.buttonActiveBackground)
              .border(
                1.dp,
                when {
                  criticalCount > 0 -> palette.tailwindNegative
                  highCount > 0 -> palette.metarAmber
                  else -> palette.borderStrong
                },
                RoundedCornerShape(4.dp),
              )
              .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            Text(
              text = if (criticalCount > 0) {
                "${notices.size} · CRIT $criticalCount"
              } else {
                "${notices.size} NOTAM"
              },
              color = if (criticalCount > 0) palette.tailwindNegative else palette.metarAmber,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
            )
          }

          IconButton(
            onClick = onRefresh,
            enabled = !isLoading,
            modifier = Modifier
              .size(48.dp)
              .testTag("notam_screen_refresh_button"),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = palette.metarAmber,
                modifier = Modifier.size(18.dp),
              )
            } else {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = pick("Обновить NOTAM", "Refresh NOTAMs", "NOTAM täzele"),
                tint = palette.metarAmber,
              )
            }
          }
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {
        NotamDashboardSection(
          station = station,
          notices = notices,
          isLoading = isLoading,
          statusMessage = statusMessage,
          onRefresh = onRefresh,
          onApplyRawNotamFeed = onApplyRawNotamFeed,
        )
      }
    }
  }
}

private enum class HubCategory {
  ALL,
  BRIEFING_AI,
  WEATHER_MAPS,
  WIND_RUNWAYS,
  EXPORT_SYSTEM,
}

private data class HubTileSpec(
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val accentColor: Color,
  val category: HubCategory,
  val testTag: String,
  val badgeText: String? = null,
  val isHighlighted: Boolean = false,
  val onClick: () -> Unit,
)

@Composable
fun SectionsHubDialog(
  station: AirportStation,
  notamCount: Int,
  criticalNotamCount: Int,
  activeSigmetCount: Int,
  unreadAlertCount: Int,
  favoriteCount: Int,
  savedPresets: List<SavedWeatherPreset>,
  showDualWindRose: Boolean,
  isFullscreen: Boolean,
  onDismiss: () -> Unit,
  onOpenNotams: () -> Unit,
  onOpenFlightOpsHub: () -> Unit = {},
  onOpenMetarTable: () -> Unit,
  onOpenDecoder: () -> Unit,
  onOpenAbbreviations: () -> Unit,
  onOpenCrosswindCalculator: () -> Unit,
  onToggleDualWindRose: () -> Unit,
  onOpenSigmetDialog: () -> Unit,
  onOpenAlertsDialog: () -> Unit,
  onOpenMap: () -> Unit,
  onOpenRadar: () -> Unit,
  onOpenComparison: () -> Unit,
  onOpenMyAirports: () -> Unit,
  onOpenD3Trends: () -> Unit,
  onOpenHistory24h: () -> Unit,
  onSaveCurrentSetup: () -> Unit,
  onApplySavedPreset: (String) -> Unit,
  onOpenManagePresets: () -> Unit,
  onOpenPressureUtility: () -> Unit,
  onOpenManageRunways: () -> Unit,
  onOpenExportDialog: () -> Unit,
  onShareWeather: () -> Unit,
  onShareShiftBriefPdf: () -> Unit = {},
  onOpenLog: () -> Unit,
  shiftLogCount: Int = 0,
  onOpenShiftLogbook: () -> Unit = {},
  onToggleFullscreen: () -> Unit,
  onOpenAboutDialog: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var presetsMenuExpanded by remember { mutableStateOf(false) }
  var selectedCategory by remember { mutableStateOf(HubCategory.ALL) }

  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  val tiles = listOf(
    HubTileSpec(
      title = pick("AI Брифинг · ATIS · Маршрут", "AI Briefing · ATIS · Route", "AI Brifing · ATIS · Ugur"),
      subtitle = pick("Сводка, голос ATIS и сцепление", "Briefing, Audio ATIS & braking", "AI brifing, ATIS we tormozlanma"),
      icon = Icons.Filled.AutoAwesome,
      accentColor = palette.accentCyan,
      category = HubCategory.BRIEFING_AI,
      testTag = "sections_hub_flight_ops_button",
      badgeText = "AI",
      isHighlighted = true,
      onClick = {
        onDismiss()
        onOpenFlightOpsHub()
      },
    ),
    HubTileSpec(
      title = "NOTAM (${station.icao})",
      subtitle = pick("Активные NOTAM и разбор", "Active NOTAMs & parser", "Işjeň NOTAM we derňew"),
      icon = if (criticalNotamCount > 0) Icons.Filled.Warning else Icons.Filled.Campaign,
      accentColor = if (criticalNotamCount > 0) palette.tailwindNegative else palette.metarAmber,
      category = HubCategory.BRIEFING_AI,
      testTag = "sections_hub_notam_button",
      badgeText = if (criticalNotamCount > 0) "$notamCount · !$criticalNotamCount" else notamCount.toString(),
      isHighlighted = criticalNotamCount > 0,
      onClick = {
        onDismiss()
        onOpenNotams()
      },
    ),
    HubTileSpec(
      title = pick("Таблица METAR / TAF", "METAR / TAF Table", "METAR / TAF Tablisa"),
      subtitle = pick("Структурированная сводка", "Structured weather table", "Tertipleşdirilen howa tablisasy"),
      icon = Icons.Filled.TableChart,
      accentColor = palette.accentCyan,
      category = HubCategory.BRIEFING_AI,
      testTag = "metar_table_button",
      onClick = {
        onDismiss()
        onOpenMetarTable()
      },
    ),
    HubTileSpec(
      title = pick("Декодер METAR / TAF", "METAR / TAF Decoder", "METAR / TAF Dekoder"),
      subtitle = pick("Пословная расшифровка", "Plain-language breakdown", "Sözme-söz düşündiriş"),
      icon = Icons.Filled.Description,
      accentColor = palette.metarAmber,
      category = HubCategory.BRIEFING_AI,
      testTag = "toolbar_decoder_button",
      onClick = {
        onDismiss()
        onOpenDecoder()
      },
    ),
    HubTileSpec(
      title = pick("Коды и сокращения", "Abbreviations / Codes", "Gysgaltmalar / Kodlar"),
      subtitle = pick("Справочник явлений (BR, FG…)", "Weather glossary (BR, FG…)", "Hadysa düşündirişleri"),
      icon = Icons.AutoMirrored.Filled.MenuBook,
      accentColor = palette.metarAmber,
      category = HubCategory.BRIEFING_AI,
      testTag = "toolbar_abbreviations_button",
      onClick = {
        onDismiss()
        onOpenAbbreviations()
      },
    ),
    HubTileSpec(
      title = pick("Боковой ветер", "Crosswind Breakdown", "Gapdal şemal hasaby"),
      subtitle = pick("Разбор ветра по всем ВПП", "Headwind & crosswind by RWY", "UGZ boýunça vektor derňewi"),
      icon = Icons.Filled.Air,
      accentColor = palette.metarAmber,
      category = HubCategory.WIND_RUNWAYS,
      testTag = "toolbar_crosswind_button",
      onClick = {
        onDismiss()
        onOpenCrosswindCalculator()
      },
    ),
    HubTileSpec(
      title = pick("2× Роза ВПП", "2× Runway Wind Rose", "2× UGZ Şemal güli"),
      subtitle = pick("Оба торца полосы рядом", "Show dual runway wind rose", "Iki başy bilelikde görkez"),
      icon = Icons.Filled.FlightLand,
      accentColor = if (showDualWindRose) palette.headwindPositive else palette.accentCyan,
      category = HubCategory.WIND_RUNWAYS,
      testTag = "toolbar_dual_wind_rose_button",
      badgeText = if (showDualWindRose) "ON" else null,
      isHighlighted = showDualWindRose,
      onClick = {
        onToggleDualWindRose()
        onDismiss()
      },
    ),
    HubTileSpec(
      title = "SIGMET / AIRMET",
      subtitle = pick("Опасные явления в полёте", "Enroute hazard advisories", "Uçuş howp duýduryşlary"),
      icon = Icons.Filled.WarningAmber,
      accentColor = if (activeSigmetCount > 0) palette.tailwindNegative else palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_sigmet_button",
      badgeText = if (activeSigmetCount > 0) activeSigmetCount.toString() else null,
      isHighlighted = activeSigmetCount > 0,
      onClick = {
        onDismiss()
        onOpenSigmetDialog()
      },
    ),
    HubTileSpec(
      title = pick("Уведомления и лимиты", "Alerts & Thresholds", "Duýduryşlar we çäkler"),
      subtitle = pick("Боковой ветер, IMC и VFR", "Crosswind, IMC & VFR drops", "Gapdal şemal, IMC we VFR"),
      icon = if (unreadAlertCount > 0) Icons.Filled.NotificationsActive else Icons.Filled.Notifications,
      accentColor = if (unreadAlertCount > 0) palette.tailwindNegative else palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "sections_hub_alerts_button",
      badgeText = if (unreadAlertCount > 0) unreadAlertCount.toString() else null,
      isHighlighted = unreadAlertCount > 0,
      onClick = {
        onDismiss()
        onOpenAlertsDialog()
      },
    ),
    HubTileSpec(
      title = pick("Карта аэропортов", "Airports Map", "Aeroportlar kartasy"),
      subtitle = pick("Погода на карте станций", "Interactive station map", "Stansiýalaryň kartasy"),
      icon = Icons.Filled.Map,
      accentColor = palette.accentCyan,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_map_button",
      onClick = {
        onDismiss()
        onOpenMap()
      },
    ),
    HubTileSpec(
      title = pick("Радар погоды", "Weather Radar", "Howa radary"),
      subtitle = pick("Осадки и фронты", "Precipitation & wind radar", "Ygal we front radary"),
      icon = Icons.Filled.Radar,
      accentColor = palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_radar_button",
      onClick = {
        onDismiss()
        onOpenRadar()
      },
    ),
    HubTileSpec(
      title = pick("Сравнение аэродромов", "Compare Airports", "Aerodromlary deňeşdir"),
      subtitle = pick("Запасные и маршрут рядом", "Alternates side-by-side", "Ätiýaçlyk aeroportlar"),
      icon = Icons.AutoMirrored.Filled.CompareArrows,
      accentColor = palette.accentCyan,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_compare_button",
      onClick = {
        onDismiss()
        onOpenComparison()
      },
    ),
    HubTileSpec(
      title = pick("Мои аэропорты", "My Airports", "Meniň aeroportlarym"),
      subtitle = pick("Избранные станции ($favoriteCount)", "Favorite stations ($favoriteCount)", "Saýlanan stansiýalar ($favoriteCount)"),
      icon = Icons.Filled.Bookmarks,
      accentColor = palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_my_airports_button",
      badgeText = if (favoriteCount > 0) favoriteCount.toString() else null,
      onClick = {
        onDismiss()
        onOpenMyAirports()
      },
    ),
    HubTileSpec(
      title = pick("D3 · Графики 24ч", "D3 · 24h Trends", "D3 · 24s Grafik"),
      subtitle = pick("Динамика давления и ветра", "Wind, gusts & QNH charts", "Şemal we basyş dinamikasy"),
      icon = Icons.AutoMirrored.Filled.ShowChart,
      accentColor = palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_d3_trends_button",
      onClick = {
        onDismiss()
        onOpenD3Trends()
      },
    ),
    HubTileSpec(
      title = pick("История 24ч", "24h History & QNH", "24 sagat taryhy"),
      subtitle = pick("Архив METAR за сутки", "24-hour observation log", "Gije-gündiz METAR taryhy"),
      icon = Icons.Filled.History,
      accentColor = palette.metarAmber,
      category = HubCategory.WEATHER_MAPS,
      testTag = "toolbar_history_24h_button",
      onClick = {
        onDismiss()
        onOpenHistory24h()
      },
    ),
    HubTileSpec(
      title = pick("Конвертер QNH / QFE", "QNH / QFE Converter", "QNH / QFE Konwerter"),
      subtitle = pick("hPa / inHg · kt / м/с", "Pressure & speed converter", "Basyş we tizlik konwerteri"),
      icon = Icons.Filled.Compress,
      accentColor = palette.metarAmber,
      category = HubCategory.WIND_RUNWAYS,
      testTag = "toolbar_pressure_utility_button",
      onClick = {
        onDismiss()
        onOpenPressureUtility()
      },
    ),
    HubTileSpec(
      title = pick("ВПП и курсы", "Manage Runways", "UGZ we ugurlar"),
      subtitle = pick("Полосы ${station.icao} (${station.runways.size})", "${station.icao} runways (${station.runways.size})", "${station.icao} zolaklary (${station.runways.size})"),
      icon = Icons.Filled.FlightLand,
      accentColor = palette.accentCyan,
      category = HubCategory.WIND_RUNWAYS,
      testTag = "sections_hub_runways_button",
      onClick = {
        onDismiss()
        onOpenManageRunways()
      },
    ),
    HubTileSpec(
      title = pick("Сменный брифинг (PDF)", "Shift Brief (PDF)", "Smena brifingi (PDF)"),
      subtitle = pick("Мгновенно отправить PDF-отчёт", "One-tap share PDF report", "PDF hasabaty bir basyşda iber"),
      icon = Icons.Filled.PictureAsPdf,
      accentColor = palette.headwindPositive,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "sections_hub_shift_brief_pdf_button",
      badgeText = "PDF",
      onClick = {
        onDismiss()
        onShareShiftBriefPdf()
      },
    ),
    HubTileSpec(
      title = pick("Экспорт PDF / TXT", "Export PDF / TXT", "PDF / TXT eksport"),
      subtitle = pick("Сохранить или скопировать", "Save, preview or copy", "Ýatda sakla ýa-da göçür"),
      icon = Icons.Filled.Description,
      accentColor = palette.metarAmber,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "toolbar_export_button",
      onClick = {
        onDismiss()
        onOpenExportDialog()
      },
    ),
    HubTileSpec(
      title = pick("Поделиться сводкой", "Share Text Brief", "Tekst hasabaty paýlaş"),
      subtitle = pick("Отправить текст METAR/TAF", "One-tap text briefing share", "METAR/TAF tekstini iber"),
      icon = Icons.Filled.Share,
      accentColor = palette.metarAmber,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "toolbar_share_button",
      onClick = {
        onDismiss()
        onShareWeather()
      },
    ),
    HubTileSpec(
      title = pick("Журнал смены", "Shift Logbook", "Smena žurnaly"),
      subtitle = pick("Сводки, оповещения и заметки", "Reports, alerts & notes", "Hasabat, duýduryş we bellik"),
      icon = Icons.Filled.History,
      accentColor = palette.headwindPositive,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "sections_hub_shift_logbook_button",
      badgeText = if (shiftLogCount > 0) shiftLogCount.toString() else null,
      onClick = {
        onDismiss()
        onOpenShiftLogbook()
      },
    ),
    HubTileSpec(
      title = pick("Лог запросов", "Network Log", "Ulgam žurnaly"),
      subtitle = pick("Журнал загрузки METAR/TAF", "Request & sync diagnostics", "Täzeleme ýazgylary"),
      icon = Icons.Filled.Terminal,
      accentColor = palette.textSecondary,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "log_button",
      onClick = {
        onDismiss()
        onOpenLog()
      },
    ),
    HubTileSpec(
      title = if (isFullscreen) pick("Оконный режим", "Window Mode", "Penjire görnüşi") else pick("Весь экран", "Fullscreen", "Doly ekran"),
      subtitle = pick("Скрыть/показать системные панели", "Toggle immersive fullscreen", "Doly ekran tertibi"),
      icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
      accentColor = palette.textPrimary,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "fullscreen_button",
      onClick = {
        onToggleFullscreen()
        onDismiss()
      },
    ),
    HubTileSpec(
      title = pick("О программе", "About", "Programma barada"),
      subtitle = "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION}",
      icon = Icons.Filled.Info,
      accentColor = palette.textSecondary,
      category = HubCategory.EXPORT_SYSTEM,
      testTag = "sections_hub_about_button",
      onClick = {
        onDismiss()
        onOpenAboutDialog()
      },
    ),
  )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .widthIn(max = 760.dp)
        .testTag("sections_hub_dialog")
        .clip(RoundedCornerShape(8.dp))
        .background(palette.panelSurface)
        .border(1.5.dp, palette.borderStrong, RoundedCornerShape(8.dp))
        .padding(12.dp),
    ) {
      // Dialog Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Apps,
            contentDescription = null,
            tint = palette.accentCyan,
            modifier = Modifier.size(22.dp),
          )
          Column {
            Text(
              text = pick("Разделы и инструменты", "Sections & Aviation Tools", "Bölümler we awiasiýa gurallary"),
              color = palette.textPrimary,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text = "${station.icao} · ${station.localizedCity(lang)}",
              color = palette.textSecondary,
              fontSize = 11.5.sp,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .testTag("sections_hub_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = pick("Закрыть", "Close", "Ýap"),
            tint = palette.textPrimary,
          )
        }
      }

      HorizontalDivider(color = palette.border)

      // Profiles Quick Bar (preserves toolbar_presets_button + dropdown inside unified hub)
      Box(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("toolbar_presets_button")
            .clip(RoundedCornerShape(6.dp))
            .background(if (savedPresets.isNotEmpty()) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(1.dp, if (savedPresets.isNotEmpty()) palette.metarAmber else palette.borderStrong, RoundedCornerShape(6.dp))
            .clickable { presetsMenuExpanded = true }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.Bookmark,
              contentDescription = null,
              tint = palette.metarAmber,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = if (savedPresets.isEmpty()) {
                  pick("Профили ВПП и единиц", "Saved Runway & Unit Profiles", "Saklanan UGZ profilleri")
                } else {
                  pick("Профили (${savedPresets.size})", "Profiles (${savedPresets.size})", "Profiller (${savedPresets.size})")
                },
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = pick("Быстрое переключение аэродрома, полосы и единиц", "Quick switch station, runway & units", "Aeroport, UGZ we birlikleri çalt çalyş"),
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Text(
            text = "▾",
            color = palette.metarAmber,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        DropdownMenu(
          expanded = presetsMenuExpanded,
          onDismissRequest = { presetsMenuExpanded = false },
        ) {
          DropdownMenuItem(
            text = {
              Text(
                text = pick("+ Сохранить текущую ВПП (${station.icao})", "+ Save current RWY (${station.icao})", "+ Häzirki UGZ ýatda sakla (${station.icao})"),
                color = palette.metarAmber,
                fontWeight = FontWeight.Bold,
              )
            },
            onClick = {
              presetsMenuExpanded = false
              onSaveCurrentSetup()
              onDismiss()
            },
            modifier = Modifier.testTag("preset_menu_save_current"),
          )
          savedPresets.forEach { preset ->
            DropdownMenuItem(
              text = { Text(preset.name) },
              onClick = {
                presetsMenuExpanded = false
                onApplySavedPreset(preset.id)
                onDismiss()
              },
              modifier = Modifier.testTag("preset_menu_item_${preset.id}"),
            )
          }
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text(pick("Управление профилями…", "Manage profiles…", "Profilleri dolandyrmak…")) },
            onClick = {
              presetsMenuExpanded = false
              onDismiss()
              onOpenManagePresets()
            },
            modifier = Modifier.testTag("preset_menu_manage"),
          )
        }
      }

      // Unified Category Filter Pills
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .testTag("sections_hub_category_tabs"),
      ) {
        val categoryItems = listOf(
          HubCategory.ALL to pick("Все", "All", "Ählisi"),
          HubCategory.BRIEFING_AI to pick("Брифинг и AI", "Briefing & AI", "Brifing we AI"),
          HubCategory.WEATHER_MAPS to pick("Погода и карты", "Weather & Maps", "Howa we karta"),
          HubCategory.WIND_RUNWAYS to pick("Ветер и ВПП", "Wind & Runways", "Şemal we UGZ"),
          HubCategory.EXPORT_SYSTEM to pick("Экспорт и система", "Export & System", "Eksport we ulgam"),
        )
        categoryItems.forEach { (cat, label) ->
          val isSelected = selectedCategory == cat
          FilterChip(
            selected = isSelected,
            onClick = { selectedCategory = cat },
            label = {
              Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              )
            },
            modifier = Modifier
              .heightIn(min = 36.dp)
              .testTag("sections_hub_tab_${cat.name.lowercase()}"),
          )
        }
      }

      // Categorized 2-Column Scrollable Grid
      val categoryOrder = listOf(
        HubCategory.BRIEFING_AI to pick("Брифинг, AI и сводки", "Briefing, AI & Bulletins", "Brifing, AI we habarnama"),
        HubCategory.WEATHER_MAPS to pick("Погода, карты и оповещения", "Weather, Maps & Alerts", "Howa, karta we duýduryşlar"),
        HubCategory.WIND_RUNWAYS to pick("Ветер, ВПП и давление", "Wind, Runways & Pressure", "Şemal, UGZ we basyş"),
        HubCategory.EXPORT_SYSTEM to pick("Сменный брифинг и система", "Shift Briefing & System", "Smena brifingi we ulgam"),
      )
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp),
      ) {
        val columns = if (maxWidth >= 420.dp) 2 else 1
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        ) {
          categoryOrder.forEach { (cat, headerLabel) ->
            if (selectedCategory == HubCategory.ALL || selectedCategory == cat) {
              val sectionTiles = tiles.filter { it.category == cat }
              if (sectionTiles.isNotEmpty()) {
                Text(
                  text = headerLabel,
                  color = palette.metarAmber,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.4.sp,
                  modifier = Modifier.padding(top = 4.dp, bottom = 1.dp),
                )
                sectionTiles.chunked(columns).forEach { rowTiles ->
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    rowTiles.forEach { spec ->
                      HubSectionTile(
                        spec = spec,
                        modifier = Modifier.weight(1f),
                      )
                    }
                    if (rowTiles.size < columns) {
                      Spacer(modifier = Modifier.weight(1f))
                    }
                  }
                }
              }
            }
          }
        }
      }

      HorizontalDivider(color = palette.border)

      // Footer with Author & Close
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} · ${AuthorBrand.COPYRIGHT_LINE}",
          color = palette.textMuted,
          fontSize = 10.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(
            text = pick("Закрыть", "Close", "Ýap"),
            color = palette.metarAmber,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun HubSectionTile(
  spec: HubTileSpec,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .heightIn(min = 60.dp)
      .testTag(spec.testTag)
      .clip(RoundedCornerShape(6.dp))
      .background(if (spec.isHighlighted) palette.buttonActiveBackground else palette.secondaryFieldBackground)
      .border(
        width = if (spec.isHighlighted) 1.3.dp else 1.dp,
        color = if (spec.isHighlighted) spec.accentColor else palette.borderStrong,
        shape = RoundedCornerShape(6.dp),
      )
      .clickable(onClick = spec.onClick)
      .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Icon(
      imageVector = spec.icon,
      contentDescription = null,
      tint = spec.accentColor,
      modifier = Modifier.size(20.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = spec.title,
        color = palette.textPrimary,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = spec.subtitle,
        color = palette.textSecondary,
        fontSize = 10.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!spec.badgeText.isNullOrBlank()) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(palette.fieldBackground)
          .border(0.8.dp, spec.accentColor, RoundedCornerShape(4.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = spec.badgeText,
          color = spec.accentColor,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          fontFamily = FontFamily.Monospace,
        )
      }
    }
  }
}
