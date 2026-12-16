package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AirportRunwaysSerializer
import com.example.data.AutoRefreshInterval
import com.example.diagnostics.CrashReporter
import com.example.domain.AviationWeatherParser
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AircraftTypePreset
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.AuthorBrand
import com.example.model.CloudAltitudeUnit
import com.example.model.CockpitThemeMode
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.RunwayCalculation
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.components.RunwayOrientationWindVisualizer
import com.example.ui.components.calculateRunwayWindComponents
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  station: AirportStation,
  weather: DecodedWeather,
  primaryRunwayCalc: RunwayCalculation,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  isNightMode: Boolean,
  isFullscreen: Boolean,
  themeMode: CockpitThemeMode = if (isNightMode) CockpitThemeMode.NIGHT_RED else CockpitThemeMode.DAY,
  appLanguage: AppLanguage = AppLanguage.RU,
  cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
  visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
  alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
  autoRefreshEnabled: Boolean = true,
  autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  onBack: () -> Unit,
  onSelectUnitSystem: (UnitSystem) -> Unit,
  onSelectWindUnit: (WindSpeedUnit) -> Unit,
  onSelectPressureUnit: (PressureUnit) -> Unit,
  onSelectCloudAltitudeUnit: (CloudAltitudeUnit) -> Unit = {},
  onSelectVisibilityUnit: (VisibilityUnit) -> Unit = {},
  onToggleNight: () -> Unit,
  onSetNightMode: (Boolean) -> Unit = { desired -> if (desired != isNightMode) onToggleNight() },
  onSelectThemeMode: (CockpitThemeMode) -> Unit = { mode -> onSetNightMode(mode.isNight) },
  onSelectAppLanguage: (AppLanguage) -> Unit = {},
  onToggleFullscreen: () -> Unit,
  onToggleAutoRefresh: (Boolean) -> Unit = {},
  onSelectAutoRefreshInterval: (Int) -> Unit = {},
  onUpdateAlertConfig: (WeatherAlertConfig) -> Unit = {},
  onOpenServerSettings: () -> Unit,
  onOpenAlertsSettings: () -> Unit,
  onOpenThresholdConfig: () -> Unit = {},
  onOpenHistory24h: () -> Unit = {},
  onOpenExportDialog: () -> Unit = {},
  onOpenDecoder: () -> Unit = {},
  onOpenPressureUtility: () -> Unit = {},
  onOpenManageRunways: () -> Unit = {},
  onOpenAbbreviations: () -> Unit = {},
  selectedRunwayIndex: Int = 0,
  onSelectRunwayPair: (Int) -> Unit = {},
  onAddRunwayPair: (String, Int) -> Unit = { _, _ -> },
  onRemoveRunwayPair: (Int) -> Unit = {},
  onResetRunwaysToDefault: () -> Unit = {},
  modifier: Modifier = Modifier,
  autoRefreshIntervalSeconds: Int = 0,
) {
  BackHandler(onBack = onBack)

  val resolvedLang = if (appLanguage != AppLanguage.RU) appLanguage else LocalAppLanguage.current
  CompositionLocalProvider(LocalAppLanguage provides resolvedLang) {
  val lang = LocalAppLanguage.current
  val palette = LocalMeteoPalette.current
  val context = LocalContext.current
  val activeSystem = UnitConverter.resolveUnitSystem(
    windUnit = windUnit,
    pressureUnit = pressureUnit,
    cloudAltitudeUnit = cloudAltitudeUnit,
    visibilityUnit = visibilityUnit,
  )
  val activeBadge = activeSystem?.shortTag
    ?: "${cloudAltitudeUnit.label} · ${visibilityUnit.label} · ${windUnit.label} · ${pressureUnit.label}"

  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  val windVal = UnitConverter.formatWindSpeedValue(weather.wind.speedKt, windUnit)
  val gustText = weather.wind.gustKt?.let { g ->
    tr(
      " (порывы ${UnitConverter.formatWindSpeedValue(g, windUnit)} ${windUnit.label})",
      " (gusts ${UnitConverter.formatWindSpeedValue(g, windUnit)} ${windUnit.label})",
    )
  }.orEmpty()
  val previewWindText = if (weather.wind.isCalm) {
    tr("Штиль (0 ${windUnit.label})", "Calm (0 ${windUnit.label})")
  } else {
    "$windVal ${windUnit.label}$gustText"
  }
  val (qnhValue, qnhUnitLabel) = UnitConverter.formatPressurePrimary(
    hpa = weather.qnhHpa,
    inHg = weather.qnhInHg,
    unit = pressureUnit,
  )
  val previewPressureText = "$qnhValue $qnhUnitLabel"
  val (previewCeilVal, previewCeilUnit) = UnitConverter.formatCeilingValueAndUnit(
    ceilingMeters = weather.ceilingMeters,
    ceilingFeet = weather.ceilingFeet,
    isCavok = weather.isCavok,
    cloudAltitudeUnit = cloudAltitudeUnit,
  )
  val previewCloudsText = when {
    weather.clouds.isNotEmpty() -> {
      val first = weather.clouds.first()
      "${first.cover} ${UnitConverter.formatCloudLayerHeight(first.baseMeters, first.baseFeet, cloudAltitudeUnit)}"
    }
    weather.isCavok -> "CAVOK (${cloudAltitudeUnit.label})"
    else -> tr("ВНГО", "Ceiling") + " $previewCeilVal $previewCeilUnit"
  }
  val (previewVisVal, previewVisUnit) = UnitConverter.formatVisibility(
    visibilityMeters = weather.visibilityMeters,
    isCavok = weather.isCavok,
    visibilityUnit = visibilityUnit,
  )
  val previewVisText = "$previewVisVal $previewVisUnit"
  val crosswindConverted = UnitConverter.convertWindFromKnots(
    abs(primaryRunwayCalc.crosswindKt),
    windUnit,
  ).roundToInt()
  val headwindConverted = UnitConverter.convertWindFromKnots(
    abs(primaryRunwayCalc.headwindKt),
    windUnit,
  ).roundToInt()
  val previewRunwayText = tr(
    "ВПП ${primaryRunwayCalc.designator}: боковой $crosswindConverted ${windUnit.label} · встр./попутн. $headwindConverted ${windUnit.label}",
    "RWY ${primaryRunwayCalc.designator}: crosswind $crosswindConverted ${windUnit.label} · head/tail $headwindConverted ${windUnit.label}",
    "UGZ ${primaryRunwayCalc.designator}: gapdal $crosswindConverted ${windUnit.label} · öň/arka $headwindConverted ${windUnit.label}",
  )

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 980.dp)
        .align(Alignment.TopCenter),
    ) {
      // Top Navigation Bar (pinned)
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
              .testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад к табло", "Back to board"),
              tint = palette.textPrimary,
            )
          }
          Column {
            Text(
              text = tr("Настройки · ${AuthorBrand.APP_TITLE}", "Settings · ${AuthorBrand.APP_TITLE}"),
              color = palette.textPrimary,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Единицы измерения погоды, тема, язык и диагностика",
                "Weather units, cockpit theme, language & diagnostics",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonActiveBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = activeBadge,
            color = palette.metarAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("settings_active_system_badge"),
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {

      // Section 1: Metric vs Imperial Unit System Toggle
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_units_card")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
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
              imageVector = Icons.Filled.Speed,
              contentDescription = tr("Система единиц", "Unit system"),
              tint = palette.metarAmber,
              modifier = Modifier.size(20.dp),
            )
            Column {
              Text(
                text = tr("Система единиц измерения", "Measurement Unit System"),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = when (activeSystem) {
                  UnitSystem.METRIC -> tr(
                    "Активна метрическая система (м, hPa, м/с)",
                    "Metric system active (m, hPa, m/s)",
                  )
                  UnitSystem.IMPERIAL -> tr(
                    "Активна имперская система (ft, SM, inHg, knots)",
                    "Imperial system active (ft, SM, inHg, knots)",
                  )
                  null -> tr(
                    "Индивидуально: обл. ${cloudAltitudeUnit.label} · вид. ${visibilityUnit.label} · ветер ${windUnit.label} · давл. ${pressureUnit.label}",
                    "Custom: clouds ${cloudAltitudeUnit.label} · vis ${visibilityUnit.label} · wind ${windUnit.label} · press ${pressureUnit.label}",
                  )
                },
                color = palette.textSecondary,
                fontSize = 11.5.sp,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (activeSystem == UnitSystem.IMPERIAL) "Imperial" else "Metric",
              color = palette.metarAmber,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Switch(
              checked = activeSystem == UnitSystem.IMPERIAL,
              onCheckedChange = { useImperial ->
                onSelectUnitSystem(if (useImperial) UnitSystem.IMPERIAL else UnitSystem.METRIC)
              },
              modifier = Modifier.testTag("settings_metric_imperial_switch"),
            )
          }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val sideBySide = maxWidth >= 520.dp
          val metricTitle = tr("Метрическая (Metric)", "Metric")
          val metricDesc = tr(
            "Давление QNH/QFE в гектопаскалях (hPa), ВНГО и высоты в метрах (м), ветер в м/с.",
            "QNH/QFE pressure in hPa, cloud ceiling & altitudes in meters (m), wind in m/s.",
          )
          val imperialTitle = tr("Имперская (Imperial)", "Imperial")
          val imperialDesc = tr(
            "Давление QNH/QFE в дюймах (inHg), ВНГО и высоты в футах (ft), ветер в узлах (kt).",
            "QNH/QFE pressure in inHg, cloud ceiling & altitudes in feet (ft), wind in knots (kt).",
          )
          if (sideBySide) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              UnitSystemOptionCard(
                system = UnitSystem.METRIC,
                title = metricTitle,
                unitBadge = tr("hPa · м · м/с", "hPa · m · m/s"),
                description = metricDesc,
                selected = activeSystem == UnitSystem.METRIC,
                onClick = { onSelectUnitSystem(UnitSystem.METRIC) },
                modifier = Modifier.weight(1f),
              )
              UnitSystemOptionCard(
                system = UnitSystem.IMPERIAL,
                title = imperialTitle,
                unitBadge = "inHg · ft · knots",
                description = imperialDesc,
                selected = activeSystem == UnitSystem.IMPERIAL,
                onClick = { onSelectUnitSystem(UnitSystem.IMPERIAL) },
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              UnitSystemOptionCard(
                system = UnitSystem.METRIC,
                title = metricTitle,
                unitBadge = tr("hPa · м · м/с", "hPa · m · m/s"),
                description = metricDesc,
                selected = activeSystem == UnitSystem.METRIC,
                onClick = { onSelectUnitSystem(UnitSystem.METRIC) },
                modifier = Modifier.fillMaxWidth(),
              )
              UnitSystemOptionCard(
                system = UnitSystem.IMPERIAL,
                title = imperialTitle,
                unitBadge = "inHg · ft · knots",
                description = imperialDesc,
                selected = activeSystem == UnitSystem.IMPERIAL,
                onClick = { onSelectUnitSystem(UnitSystem.IMPERIAL) },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }

      // Section 2: Live Weather Display Preview
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
        Text(
          text = tr("ПРЕДПРОСМОТР ТАБЛО", "BOARD PREVIEW") + " · ${station.icao} (${station.localizedCity(lang)})",
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.5.sp,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.fieldBackground, RoundedCornerShape(4.dp))
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .padding(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Air,
                contentDescription = null,
                tint = palette.metarAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = tr("Ветер", "Wind"),
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = previewWindText,
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.testTag("settings_preview_wind"),
            )
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.fieldBackground, RoundedCornerShape(4.dp))
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .padding(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Compress,
                contentDescription = null,
                tint = palette.metarAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = tr("Давление QNH", "QNH Pressure"),
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = previewPressureText,
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.testTag("settings_preview_pressure"),
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.fieldBackground, RoundedCornerShape(4.dp))
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .padding(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Cloud,
                contentDescription = null,
                tint = palette.metarAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = tr("Облачность / ВНГО", "Clouds / Ceiling"),
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = previewCloudsText,
              color = palette.textPrimary,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.testTag("settings_preview_clouds"),
            )
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.fieldBackground, RoundedCornerShape(4.dp))
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .padding(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = null,
                tint = palette.metarAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = tr("Видимость MOR", "Visibility MOR"),
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = previewVisText,
              color = palette.textPrimary,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.testTag("settings_preview_visibility"),
            )
          }
        }
        Text(
          text = previewRunwayText,
          color = palette.textSecondary,
          fontSize = 12.sp,
          fontFamily = FontFamily.Monospace,
          modifier = Modifier.testTag("settings_preview_runway"),
        )
      }

      // Section 3: Fine-Grained Independent Unit Overrides (4 independent controls)
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
        Text(
          text = tr("Раздельная настройка единиц (4 параметра)", "Individual Unit Overrides (4 parameters)"),
          color = palette.textPrimary,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold,
        )

        // 1. Clouds / Ceiling Altitude
        Text(
          text = tr("1. Облачность и ВНГО (высота нижней границы):", "1. Clouds & Ceiling Altitude:"),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          CloudAltitudeUnit.entries.forEach { unit ->
            val selected = unit == cloudAltitudeUnit
            val label = if (unit == CloudAltitudeUnit.METERS) tr("м (метры)", "m (meters)") else tr("ft (футы)", "ft (feet)")
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_cloud_unit_${unit.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable { onSelectCloudAltitudeUnit(unit) }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
              Text(
                text = label,
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 2. Visibility / RVR
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = tr("2. Видимость (MOR) и видимость на ВПП (RVR):", "2. Visibility (MOR) & Runway Visual Range (RVR):"),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          VisibilityUnit.entries.forEach { unit ->
            val selected = unit == visibilityUnit
            val label = if (unit == VisibilityUnit.METERS) {
              tr("м / км (метры)", "m / km (meters)")
            } else {
              tr("SM / ft (мили и футы)", "SM / ft (miles & feet)")
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_visibility_unit_${unit.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable { onSelectVisibilityUnit(unit) }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
              Text(
                text = label,
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 3. Wind Speed
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = tr("3. Скорость ветра:", "3. Wind Speed:"),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          val windLabels = mapOf(
            WindSpeedUnit.MPS to tr("м/с (m/s)", "m/s"),
            WindSpeedUnit.KT to "kt (knots)",
            WindSpeedUnit.KPH to tr("км/ч (km/h)", "km/h"),
          )
          listOf(WindSpeedUnit.MPS, WindSpeedUnit.KT, WindSpeedUnit.KPH).forEach { unit ->
            val selected = unit == windUnit
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_wind_unit_${unit.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable { onSelectWindUnit(unit) }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
              Text(
                text = windLabels[unit] ?: unit.label,
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        // 4. Pressure QNH / QFE
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = tr("4. Атмосферное давление (QNH / QFE):", "4. Barometric Pressure (QNH / QFE):"),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          PressureUnit.entries.forEach { unit ->
            val selected = unit == pressureUnit
            val label = if (unit == PressureUnit.HPA) {
              tr("hPa (гПа · метрич.)", "hPa (metric)")
            } else {
              tr("inHg (дм · импер.)", "inHg (imperial)")
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_pressure_unit_${unit.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable { onSelectPressureUnit(unit) }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
              Text(
                text = label,
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      // Section 3.2: Aircraft Type & Maximum Crosswind Threshold Panel
      val calcComp = remember(primaryRunwayCalc.headingDeg, weather.wind) {
        calculateRunwayWindComponents(primaryRunwayCalc.headingDeg, weather.wind)
      }
      val crossExceeded = alertConfig.isCrosswindExceeded(
        crosswindKt = primaryRunwayCalc.crosswindKt,
        gustCrosswindKt = calcComp.gustCrosswindKt,
      )
      var limitInputText by remember(alertConfig.maxCrosswindKt) {
        mutableStateOf(alertConfig.maxCrosswindKt.toString())
      }
      var customAircraftText by remember(alertConfig.customAircraftName) {
        mutableStateOf(alertConfig.customAircraftName)
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_crosswind_limit_card")
          .background(palette.panelSurface)
          .border(
            width = if (crossExceeded) 1.5.dp else 1.dp,
            color = if (crossExceeded) palette.tailwindNegative else palette.border,
          )
          .padding(12.dp),
      ) {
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
              imageVector = Icons.Filled.Flight,
              contentDescription = tr("Лимит бокового ветра по типу ВС", "Aircraft crosswind limit"),
              tint = if (crossExceeded) palette.tailwindNegative else palette.metarAmber,
              modifier = Modifier.size(20.dp),
            )
            Column {
              Text(
                text = tr("Ограничение бокового ветра (Тип ВС)", "Crosswind Safety Limit (Aircraft Type)"),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = tr(
                  "Предупреждение при превышении боковой составляющей для ${alertConfig.resolvedAircraftName()}",
                  "Alert when crosswind exceeds limit for ${alertConfig.resolvedAircraftName()}",
                ),
                color = palette.textSecondary,
                fontSize = 11.5.sp,
              )
            }
          }
          Switch(
            checked = alertConfig.crosswindWarningEnabled,
            onCheckedChange = { enabled ->
              onUpdateAlertConfig(alertConfig.copy(crosswindWarningEnabled = enabled))
            },
            modifier = Modifier.testTag("settings_crosswind_switch"),
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          AircraftTypePreset.entries.forEach { preset ->
            val selected = alertConfig.aircraftTypeId == preset.id
            val presetDisp = UnitConverter.formatWindSpeedValue(preset.defaultMaxCrosswindKt, windUnit)
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .heightIn(min = 42.dp)
                .testTag("settings_aircraft_preset_${preset.id}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) palette.metarAmber else palette.border,
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable {
                  val nextLimit = if (preset == AircraftTypePreset.CUSTOM) {
                    alertConfig.maxCrosswindKt
                  } else {
                    preset.defaultMaxCrosswindKt
                  }
                  onUpdateAlertConfig(
                    alertConfig.copy(
                      aircraftTypeId = preset.id,
                      maxCrosswindKt = nextLimit,
                    ),
                  )
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Text(
                text = if (preset == AircraftTypePreset.CUSTOM) {
                  preset.localizedDisplayName(lang)
                } else {
                  "${preset.localizedDisplayName(lang)} (${presetDisp} ${windUnit.label})"
                },
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }

        if (alertConfig.aircraftTypeId == AircraftTypePreset.CUSTOM.id) {
          OutlinedTextField(
            value = customAircraftText,
            onValueChange = { raw ->
              customAircraftText = raw.take(28)
              onUpdateAlertConfig(alertConfig.copy(customAircraftName = customAircraftText))
            },
            label = { Text(tr("Название вашего ВС", "Custom Aircraft Name"), fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_custom_aircraft_input"),
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = {
              val next = (alertConfig.maxCrosswindKt - 2).coerceIn(5, 60)
              onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = next))
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("settings_crosswind_minus"),
          ) {
            Text("-2 kt", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }

          OutlinedTextField(
            value = limitInputText,
            onValueChange = { raw ->
              val digits = raw.filter { it.isDigit() }.take(2)
              limitInputText = digits
              val parsed = digits.toIntOrNull()
              if (parsed != null && parsed in 5..60) {
                onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = parsed))
              }
            },
            label = {
              val eqDisp = UnitConverter.formatWindSpeedValue(alertConfig.maxCrosswindKt, windUnit)
              Text(
                tr(
                  "Макс. бок. ветер (kt · ≈ $eqDisp ${windUnit.label})",
                  "Max crosswind (kt · ≈ $eqDisp ${windUnit.label})",
                ),
                fontSize = 10.5.sp,
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .weight(1f)
              .testTag("settings_crosswind_limit_input"),
          )

          OutlinedButton(
            onClick = {
              val next = (alertConfig.maxCrosswindKt + 2).coerceIn(5, 60)
              onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = next))
            },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("settings_crosswind_plus"),
          ) {
            Text("+2 kt", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        val currentCrossDisp = UnitConverter.convertWindFromKnots(primaryRunwayCalc.crosswindKt, windUnit)
        val limitDisp = UnitConverter.convertWindFromKnots(alertConfig.maxCrosswindKt.toDouble(), windUnit)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_crosswind_preview_status")
            .semantics(mergeDescendants = true) {}
            .background(
              if (crossExceeded) palette.tailwindNegative.copy(alpha = 0.14f) else palette.headwindPositive.copy(alpha = 0.10f),
              RoundedCornerShape(4.dp),
            )
            .border(
              1.dp,
              if (crossExceeded) palette.tailwindNegative else palette.headwindPositive.copy(alpha = 0.55f),
              RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
          Icon(
            imageVector = if (crossExceeded) Icons.Filled.Warning else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (crossExceeded) palette.tailwindNegative else palette.headwindPositive,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (crossExceeded) {
              String.format(
                Locale.US,
                tr(
                  "ПРЕВЫШЕНИЕ на ВПП %s: боковой %.1f %s > лимита %.0f %s (%s)",
                  "EXCEEDED on RWY %s: crosswind %.1f %s > limit %.0f %s (%s)",
                  "UGZ %s boýunça ÇÄKDEN GEÇDI: gapdal %.1f %s > çäk %.0f %s (%s)",
                ),
                primaryRunwayCalc.designator,
                currentCrossDisp,
                windUnit.label,
                limitDisp,
                windUnit.label,
                alertConfig.resolvedAircraftName(lang),
              )
            } else if (!alertConfig.crosswindWarningEnabled) {
              tr(
                "Контроль ограничения бокового ветра отключён",
                "Crosswind limit monitoring is disabled",
                "Gapdal şemal çäk gözegçiligi öçürilen",
              )
            } else {
              String.format(
                Locale.US,
                tr(
                  "В норме на ВПП %s: боковой %.1f %s ≤ лимита %.0f %s",
                  "Within limits on RWY %s: crosswind %.1f %s ≤ limit %.0f %s",
                  "UGZ %s kadaly: gapdal %.1f %s ≤ çäk %.0f %s",
                ),
                primaryRunwayCalc.designator,
                currentCrossDisp,
                windUnit.label,
                limitDisp,
                windUnit.label,
              )
            },
            color = if (crossExceeded) palette.tailwindNegative else palette.headwindPositive,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        RunwayOrientationWindVisualizer(
          runwayHeadingDeg = primaryRunwayCalc.headingDeg,
          runwayDesignator = primaryRunwayCalc.designator,
          wind = weather.wind,
          windUnit = windUnit,
          maxCrosswindKt = if (alertConfig.crosswindWarningEnabled) alertConfig.maxCrosswindKt else null,
          aircraftLabel = alertConfig.resolvedAircraftName(lang),
          onToggleUnit = {
            val nextUnit = when (windUnit) {
              WindSpeedUnit.KT -> WindSpeedUnit.MPS
              WindSpeedUnit.MPS -> WindSpeedUnit.KPH
              WindSpeedUnit.KPH -> WindSpeedUnit.KT
            }
            onSelectWindUnit(nextUnit)
          },
        )
      }

      // Section 3.3: Custom Runway Headings & Live Crosswind Calculation Panel
      var customRunwayDesignator by remember(station.icao) { mutableStateOf("") }
      var customRunwayHeading by remember(station.icao, primaryRunwayCalc.headingDeg) {
        mutableStateOf(String.format(Locale.US, "%03d", AirportRunwaysSerializer.normalizeHeading(primaryRunwayCalc.headingDeg)))
      }
      var customRunwayError by remember { mutableStateOf<String?>(null) }

      val parsedCustomHeading = customRunwayHeading.trim().toIntOrNull()?.takeIf { it in 1..360 }
      val previewCustomPair = remember(customRunwayDesignator, parsedCustomHeading) {
        parsedCustomHeading?.let { hdg ->
          AirportRunwaysSerializer.buildRunwayPair(
            primaryDesignatorInput = customRunwayDesignator,
            primaryMagneticHeadingDeg = hdg,
          )
        }
      }
      val previewCustomCalc = remember(previewCustomPair, weather) {
        previewCustomPair?.let { pair ->
          AviationWeatherParser.calculateRunwayComponents(
            designator = pair.primaryDesignator,
            runwayHeadingDeg = pair.primaryHeadingDeg,
            wind = weather.wind,
            frictionCoeff = weather.frictionCoeff,
            rvrMeters = weather.rvrPrimaryMeters,
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_custom_runways_card")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.Filled.Explore,
            contentDescription = tr("Пользовательские курсы ВПП", "Custom runway headings"),
            tint = palette.accentCyan,
            modifier = Modifier.size(20.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = tr(
                "Курсы ВПП и расчёт бокового ветра (${station.icao})",
                "Custom Runway Headings & Crosswind (${station.icao})",
                "UGZ ugurlary we gapdal şemal hasaby (${station.icao})",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Задайте свой магнитный курс (1–360°) для точного расчёта встречной и боковой составляющих",
                "Enter custom magnetic headings (1–360°) for accurate headwind & crosswind calculations",
                "Takyk öň/gapdal şemal hasaby üçin magnit ugruny (1–360°) giriziň",
              ),
              color = palette.textSecondary,
              fontSize = 11.5.sp,
            )
          }
        }

        // Configured runways list for current airport with live crosswind
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          station.runways.forEachIndexed { idx, pair ->
            val selected = idx == selectedRunwayIndex
            val rwyCalc = remember(pair, weather) {
              AviationWeatherParser.calculateRunwayComponents(
                designator = pair.primaryDesignator,
                runwayHeadingDeg = pair.primaryHeadingDeg,
                wind = weather.wind,
                frictionCoeff = weather.frictionCoeff,
                rvrMeters = weather.rvrPrimaryMeters,
              )
            }
            val rwyComp = remember(pair.primaryHeadingDeg, weather.wind) {
              calculateRunwayWindComponents(pair.primaryHeadingDeg, weather.wind)
            }
            val rwyExceeded = alertConfig.isCrosswindExceeded(rwyCalc.crosswindKt, rwyComp.gustCrosswindKt)
            val xwDisp = UnitConverter.convertWindFromKnots(rwyCalc.crosswindKt, windUnit)
            val hwDisp = UnitConverter.convertWindFromKnots(abs(rwyCalc.headwindKt), windUnit)
            val hwLabel = if (rwyCalc.headwindKt >= 0.0) tr("Встр.", "Head", "Öň") else tr("Поп.", "Tail", "Arka")

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_runway_item_$idx")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = when {
                    rwyExceeded -> palette.tailwindNegative
                    selected -> palette.metarAmber
                    else -> palette.border
                  },
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable { onSelectRunwayPair(idx) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${tr("ВПП", "RWY")} ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)}) / ${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})",
                  color = if (selected) palette.metarAmber else palette.textPrimary,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace,
                )
                Text(
                  text = String.format(
                    Locale.US,
                    tr(
                      "Бок.: %.1f %s · %s: %.1f %s",
                      "Cross: %.1f %s · %s: %.1f %s",
                      "Gapdal: %.1f %s · %s: %.1f %s",
                    ),
                    xwDisp,
                    windUnit.label,
                    hwLabel,
                    hwDisp,
                    windUnit.label,
                  ),
                  color = if (rwyExceeded) palette.tailwindNegative else palette.textSecondary,
                  fontSize = 11.sp,
                  fontFamily = FontFamily.Monospace,
                )
              }
              if (station.runways.size > 1) {
                IconButton(
                  onClick = { onRemoveRunwayPair(idx) },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_remove_runway_$idx"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = tr("Удалить ВПП ${pair.primaryDesignator}", "Remove RWY ${pair.primaryDesignator}"),
                    tint = palette.tailwindNegative,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        // Inputs for custom runway designator & magnetic heading
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedTextField(
            value = customRunwayDesignator,
            onValueChange = { raw ->
              customRunwayDesignator = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(4)
              customRunwayError = null
            },
            label = { Text(tr("ВПП (опц. 09L)", "RWY ID (opt. 09L)"), fontSize = 10.5.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier
              .weight(1f)
              .testTag("settings_custom_runway_designator_input"),
          )
          OutlinedTextField(
            value = customRunwayHeading,
            onValueChange = { raw ->
              customRunwayHeading = raw.filter(Char::isDigit).take(3)
              customRunwayError = null
            },
            label = { Text(tr("Курс 1..360°", "Mag HDG 1..360°"), fontSize = 10.5.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .weight(1f)
              .testTag("settings_custom_runway_heading_input"),
          )
        }

        // Quick heading nudge buttons (-5°, -1°, +1°, +5°)
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          listOf(-5 to "heading_step_minus5", -1 to "heading_step_minus1", 1 to "heading_step_plus1", 5 to "heading_step_plus5").forEach { (delta, suffix) ->
            OutlinedButton(
              onClick = {
                val base = customRunwayHeading.trim().toIntOrNull() ?: primaryRunwayCalc.headingDeg
                val next = AirportRunwaysSerializer.normalizeHeading(base + delta)
                customRunwayHeading = String.format(Locale.US, "%03d", next)
                customRunwayError = null
              },
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_$suffix"),
            ) {
              Text(
                text = if (delta > 0) "+${delta}°" else "${delta}°",
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        // Live Crosswind Preview Card for entered custom heading
        if (previewCustomPair != null && previewCustomCalc != null) {
          val previewComp = calculateRunwayWindComponents(previewCustomPair.primaryHeadingDeg, weather.wind)
          val previewExceeded = alertConfig.isCrosswindExceeded(previewCustomCalc.crosswindKt, previewComp.gustCrosswindKt)
          val xwVal = UnitConverter.convertWindFromKnots(previewCustomCalc.crosswindKt, windUnit)
          val hwVal = UnitConverter.convertWindFromKnots(abs(previewCustomCalc.headwindKt), windUnit)
          val hwType = if (previewCustomCalc.headwindKt >= 0.0) {
            tr("Встречный", "Headwind", "Öň şemal")
          } else {
            tr("Попутный", "Tailwind", "Arka şemal")
          }
          Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_custom_runway_preview")
              .semantics(mergeDescendants = true) {}
              .background(
                if (previewExceeded) palette.tailwindNegative.copy(alpha = 0.12f) else palette.fieldBackground,
                RoundedCornerShape(4.dp),
              )
              .border(
                1.dp,
                if (previewExceeded) palette.tailwindNegative else palette.accentCyan.copy(alpha = 0.7f),
                RoundedCornerShape(4.dp),
              )
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = "${tr("Предпросмотр ВПП", "Runway Preview", "UGZ öňünden görkeziş")}: ${previewCustomPair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(previewCustomPair.primaryHeadingDeg)}) / ${previewCustomPair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(previewCustomPair.reciprocalHeadingDeg)})",
              color = palette.accentCyan,
              fontSize = 11.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = String.format(
                Locale.US,
                tr(
                  "Расчёт ветра: Боковой %.1f %s · %s %.1f %s",
                  "Wind Calc: Crosswind %.1f %s · %s %.1f %s",
                  "Şemal hasaby: Gapdal %.1f %s · %s %.1f %s",
                ),
                xwVal,
                windUnit.label,
                hwType,
                hwVal,
                windUnit.label,
              ),
              color = if (previewExceeded) palette.tailwindNegative else palette.headwindPositive,
              fontSize = 12.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        if (!customRunwayError.isNullOrBlank()) {
          Text(
            text = customRunwayError.orEmpty(),
            color = palette.tailwindNegative,
            fontSize = 11.sp,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = {
              val hdg = customRunwayHeading.trim().toIntOrNull()
              if (hdg == null || hdg !in 1..360) {
                customRunwayError = LocalizationManager.pick(
                  lang,
                  "Введите магнитный курс от 1 до 360°",
                  "Enter magnetic heading from 1 to 360°",
                  "1°-dan 360°-a çenli magnit ugruny giriziň",
                )
              } else {
                onAddRunwayPair(customRunwayDesignator, hdg)
                customRunwayDesignator = ""
                customRunwayError = null
              }
            },
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_apply_custom_runway_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = tr("Добавить и применить ВПП", "Add & Apply Runway", "Goş we ulan"),
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }

          OutlinedButton(
            onClick = onResetRunwaysToDefault,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("settings_reset_runways_button"),
          ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text(tr("Сброс", "Reset", "Asyl"), fontSize = 12.sp)
          }
        }
      }

      // Section 3.5: Automatic Weather Refresh (60s, 5, 15, 30 min)
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_auto_refresh_card")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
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
              imageVector = Icons.Filled.Sync,
              contentDescription = tr("Автоматическое обновление данных", "Automatic weather refresh"),
              tint = if (autoRefreshEnabled) palette.metarAmber else palette.textMuted,
              modifier = Modifier.size(20.dp),
            )
            Column {
              Text(
                text = tr("Автообновление метеоданных", "Automatic Weather Refresh"),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              val resolvedAutoInterval = AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
              Text(
                text = if (autoRefreshEnabled) {
                  val desc = resolvedAutoInterval.localizedDescriptionLabel(lang)
                  tr(
                    "Активно: загрузка METAR/TAF каждые $desc",
                    "Active: fetch METAR/TAF every $desc",
                    "Işjeň: METAR/TAF her $desc ýüklenýär",
                  )
                } else {
                  tr(
                    "Отключено — обновляйте кнопкой «Обновить» на верхней панели",
                    "Disabled — tap Refresh in the top toolbar to update",
                  )
                },
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                modifier = Modifier.testTag("settings_auto_refresh_status"),
              )
            }
          }

          Switch(
            checked = autoRefreshEnabled,
            onCheckedChange = onToggleAutoRefresh,
            modifier = Modifier.testTag("settings_auto_refresh_switch"),
          )
        }

        Text(
          text = tr("Интервал автоматического обновления:", "Auto-refresh interval:"),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )

        val resolvedAutoInterval = AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          AutoRefreshInterval.entries.forEach { interval ->
            val selected = interval == resolvedAutoInterval
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("settings_auto_refresh_interval_${interval.tagKey}")
                .clip(RoundedCornerShape(4.dp))
                .background(
                  when {
                    selected && autoRefreshEnabled -> palette.buttonActiveBackground
                    selected -> palette.buttonBackground
                    else -> palette.secondaryFieldBackground
                  },
                )
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = when {
                    selected && autoRefreshEnabled -> palette.metarAmber
                    selected -> palette.borderStrong
                    else -> palette.border
                  },
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable { onSelectAutoRefreshInterval(interval.stateCode) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Text(
                text = interval.localizedLabel(lang),
                color = when {
                  selected && autoRefreshEnabled -> palette.metarAmber
                  selected -> palette.textPrimary
                  else -> palette.textSecondary
                },
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      // Section 4: Cockpit UI Theme (Day / Dark Blue / Night Red)
      val activeThemeMode = if (isNightMode && !themeMode.isNight) {
        CockpitThemeMode.NIGHT_RED
      } else if (!isNightMode && themeMode.isNight) {
        CockpitThemeMode.DAY
      } else {
        themeMode
      }
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_theme_card")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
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
              imageVector = if (activeThemeMode.isNight) Icons.Filled.DarkMode else Icons.Filled.LightMode,
              contentDescription = tr("Тема интерфейса кокпита", "Cockpit UI theme"),
              tint = palette.metarAmber,
              modifier = Modifier.size(20.dp),
            )
            Column {
              Text(
                text = tr("Тема интерфейса (Кокпит)", "Cockpit Interface Theme"),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = when (activeThemeMode) {
                  CockpitThemeMode.DAY -> tr(
                    "Активен дневной кокпит (Day · высокий контраст)",
                    "Active: Day Cockpit (High Contrast)",
                  )
                  CockpitThemeMode.NIGHT_DARK_BLUE -> tr(
                    "Активен ночной кокпит (Dark Blue · тёмно-синий)",
                    "Active: Night Dark Blue Cockpit",
                  )
                  CockpitThemeMode.NIGHT_RED -> tr(
                    "Активен ночной кокпит (Night Red · приглушённый красный)",
                    "Active: Night Red Cockpit (Dimmed Red)",
                  )
                },
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                modifier = Modifier.testTag("settings_theme_status"),
              )
            }
          }

          Switch(
            checked = activeThemeMode.isNight,
            onCheckedChange = { onSetNightMode(it) },
            modifier = Modifier.testTag("settings_night_mode_switch"),
          )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val sideBySide = maxWidth >= 520.dp
          if (sideBySide) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              CockpitThemeOptionCard(
                title = tr("Дневной (Day)", "Day"),
                subtitle = tr("Высокий контраст", "High contrast"),
                bgSwatch = Color(0xFFF3F5F8),
                accentSwatch = Color(0xFFC85A00),
                textSwatch = Color(0xFF0D1117),
                selected = activeThemeMode == CockpitThemeMode.DAY,
                testTag = "settings_theme_light",
                onClick = { onSelectThemeMode(CockpitThemeMode.DAY) },
                modifier = Modifier.weight(1f),
              )
              CockpitThemeOptionCard(
                title = tr("Тёмно-синий", "Dark Blue"),
                subtitle = tr("Синий кокпит", "Navy amber"),
                bgSwatch = Color(0xFF111A27),
                accentSwatch = Color(0xFFFF981A),
                textSwatch = Color(0xFFEBF2FA),
                selected = activeThemeMode == CockpitThemeMode.NIGHT_DARK_BLUE,
                testTag = "settings_theme_dark_blue",
                onClick = { onSelectThemeMode(CockpitThemeMode.NIGHT_DARK_BLUE) },
                modifier = Modifier.weight(1f),
              )
              CockpitThemeOptionCard(
                title = tr("Ночной (Night Red)", "Night Red"),
                subtitle = tr("Красный кокпит", "Dimmed red"),
                bgSwatch = Color(0xFF120709),
                accentSwatch = Color(0xFFFF5252),
                textSwatch = Color(0xFFF0C4C4),
                selected = activeThemeMode == CockpitThemeMode.NIGHT_RED,
                testTag = "settings_theme_dark",
                onClick = { onSelectThemeMode(CockpitThemeMode.NIGHT_RED) },
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              CockpitThemeOptionCard(
                title = tr("Дневной (Day)", "Day"),
                subtitle = tr("Высокий контраст", "High contrast"),
                bgSwatch = Color(0xFFF3F5F8),
                accentSwatch = Color(0xFFC85A00),
                textSwatch = Color(0xFF0D1117),
                selected = activeThemeMode == CockpitThemeMode.DAY,
                testTag = "settings_theme_light",
                onClick = { onSelectThemeMode(CockpitThemeMode.DAY) },
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                CockpitThemeOptionCard(
                  title = tr("Тёмно-синий", "Dark Blue"),
                  subtitle = tr("Синий кокпит", "Navy amber"),
                  bgSwatch = Color(0xFF111A27),
                  accentSwatch = Color(0xFFFF981A),
                  textSwatch = Color(0xFFEBF2FA),
                  selected = activeThemeMode == CockpitThemeMode.NIGHT_DARK_BLUE,
                  testTag = "settings_theme_dark_blue",
                  onClick = { onSelectThemeMode(CockpitThemeMode.NIGHT_DARK_BLUE) },
                  modifier = Modifier.weight(1f),
                )
                CockpitThemeOptionCard(
                  title = tr("Ночной (Night Red)", "Night Red"),
                  subtitle = tr("Красный кокпит", "Dimmed red"),
                  bgSwatch = Color(0xFF120709),
                  accentSwatch = Color(0xFFFF5252),
                  textSwatch = Color(0xFFF0C4C4),
                  selected = activeThemeMode == CockpitThemeMode.NIGHT_RED,
                  testTag = "settings_theme_dark",
                  onClick = { onSelectThemeMode(CockpitThemeMode.NIGHT_RED) },
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }

      // Section 4.5: Interface Language (Русский / English / Türkmençe)
      val currentLang = if (appLanguage != AppLanguage.RU) appLanguage else LocalAppLanguage.current
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_language_card")
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.Filled.Language,
            contentDescription = tr("Язык интерфейса", "Interface Language", "Interfeýs dili"),
            tint = palette.metarAmber,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = tr(
                "Язык интерфейса / Language / Dil",
                "Interface Language / Dil",
                "Interfeýs dili / Language",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Русский (по умолчанию), English или Türkmençe",
                "Russian (default), English or Türkmençe",
                "Rusça (deslapky), Iňlisçe ýa-da Türkmençe",
              ),
              color = palette.textSecondary,
              fontSize = 11.5.sp,
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          AppLanguage.entries.forEach { langOption ->
            val selected = currentLang == langOption
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_language_${langOption.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) palette.metarAmber else palette.border,
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable { onSelectAppLanguage(langOption) }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
              Text(
                text = when (langOption) {
                  AppLanguage.RU -> "Русский (RU)"
                  AppLanguage.EN -> "English (EN)"
                  AppLanguage.TK -> "Türkmençe (TK)"
                },
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      // Section 5: Display & Operational Preferences
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(12.dp),
      ) {
        Text(
          text = tr("Отображение табло и сервисы", "Board Display & Services"),
          color = palette.textPrimary,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold,
        )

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
              imageVector = Icons.Filled.Fullscreen,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = tr("Полноэкранный режим", "Fullscreen Mode"),
              color = palette.textPrimary,
              fontSize = 13.sp,
            )
          }
          Switch(
            checked = isFullscreen,
            onCheckedChange = { onToggleFullscreen() },
            modifier = Modifier.testTag("settings_fullscreen_switch"),
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = onOpenServerSettings,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_open_server_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Dns,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(tr("Сервер METAR", "METAR Server"), fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onOpenAlertsSettings,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_open_alerts_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.NotificationsActive,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(tr("Оповещения", "Alerts"), fontSize = 12.sp)
          }
        }

        val thresholdWindDisp = UnitConverter.formatWindSpeedValue(alertConfig.tableWindAlertKt, windUnit)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("settings_open_thresholds_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenThresholdConfig)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.Tune,
              contentDescription = tr("Пороги тревоги в таблице METAR/TAF", "METAR/TAF table alert thresholds"),
              tint = palette.metarAmber,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = tr("Пороги тревоги в таблице METAR/TAF", "METAR/TAF Table Alert Thresholds"),
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = if (alertConfig.tableAlertsEnabled) {
                  tr(
                    "Ветер ≥ $thresholdWindDisp ${windUnit.label} · Видимость ≤ ${alertConfig.tableVisibilityAlertMeters} м",
                    "Wind ≥ $thresholdWindDisp ${windUnit.label} · Visibility ≤ ${alertConfig.tableVisibilityAlertMeters} m",
                  )
                } else {
                  tr("Визуальное выделение порогов отключено", "Visual threshold highlighting disabled")
                },
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
          Text(
            text = tr("Настроить", "Configure"),
            color = palette.metarAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        OutlinedButton(
          onClick = onOpenHistory24h,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("settings_open_history_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.History,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(tr("История METAR / TAF за 24ч и тренд QNH", "24h METAR / TAF History & QNH Trend"), fontSize = 12.sp)
        }

        OutlinedButton(
          onClick = onOpenExportDialog,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("settings_export_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.PictureAsPdf,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(tr("Экспорт сводки и трендов (PDF / TXT)", "Export Summary & Trends (PDF / TXT)"), fontSize = 12.sp)
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = onOpenPressureUtility,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_pressure_utility_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Compress,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text("QNH / QFE", fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onOpenDecoder,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("settings_decoder_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Description,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(tr("Декодер METAR", "METAR Decoder"), fontSize = 12.sp)
          }
        }

        OutlinedButton(
          onClick = onOpenManageRunways,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("settings_manage_runways_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.FlightLand,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            tr(
              "ВПП аэродрома (${station.icao} · ${station.runways.size})",
              "Aerodrome Runways (${station.icao} · ${station.runways.size})",
            ),
            fontSize = 12.sp,
          )
        }

        OutlinedButton(
          onClick = onOpenAbbreviations,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("settings_abbreviations_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            tr(
              "Справочник сокращений METAR / TAF (явления и коды)",
              "Aviation Weather Abbreviations (METAR / TAF Glossary)",
            ),
            fontSize = 12.sp,
          )
        }
      }

      // Section 5: Discreet App Info & Crashlytics Diagnostics Card
      val diag = remember(windUnit, pressureUnit) { CrashReporter.getDiagnosticsSnapshot(context) }
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.statusBarBg)
          .border(1.dp, palette.border)
          .padding(12.dp)
          .testTag("settings_owner_info_card"),
      ) {
        Text(
          text = tr(
            "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} · Авиационное метеотабло",
            "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} · Aviation Weather Board",
          ),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = if (diag.isCrashlyticsActive) {
            tr(
              "Firebase Crashlytics: активен · этап: ${diag.currentLaunchStage} · событий: ${diag.breadcrumbCount}",
              "Firebase Crashlytics: active · stage: ${diag.currentLaunchStage} · events: ${diag.breadcrumbCount}",
            )
          } else {
            tr(
              "Диагностика сбоев: локальный режим · этап: ${diag.currentLaunchStage}",
              "Crash diagnostics: local mode · stage: ${diag.currentLaunchStage}",
            )
          },
          color = if (diag.isCrashlyticsActive) palette.metarAmber else palette.textMuted,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
          modifier = Modifier.testTag("settings_crashlytics_status"),
        )
      }
      }
    }
  }
  }
}

@Composable
private fun UnitSystemOptionCard(
  system: UnitSystem,
  title: String,
  unitBadge: String,
  description: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .heightIn(min = 96.dp)
      .testTag("settings_unit_system_${system.name}")
      .clip(RoundedCornerShape(6.dp))
      .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
      .border(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) palette.borderStrong else palette.border,
        shape = RoundedCornerShape(6.dp),
      )
      .clickable(onClick = onClick)
      .padding(12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
          contentDescription = null,
          tint = if (selected) palette.metarAmber else palette.textMuted,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = title,
          color = palette.textPrimary,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }

      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(3.dp))
          .background(palette.fieldBackground)
          .border(0.8.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 7.dp, vertical = 2.dp),
      ) {
        Text(
          text = unitBadge,
          color = if (selected) palette.metarAmber else palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          fontFamily = FontFamily.Monospace,
        )
      }
    }

    Text(
      text = description,
      color = palette.textSecondary,
      fontSize = 11.5.sp,
      lineHeight = 15.sp,
    )
  }
}

@Composable
private fun CockpitThemeOptionCard(
  title: String,
  subtitle: String,
  bgSwatch: Color,
  accentSwatch: Color,
  textSwatch: Color,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier
      .heightIn(min = 72.dp)
      .testTag(testTag)
      .clip(RoundedCornerShape(6.dp))
      .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
      .border(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) palette.metarAmber else palette.border,
        shape = RoundedCornerShape(6.dp),
      )
      .clickable(onClick = onClick)
      .padding(10.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
          contentDescription = null,
          tint = if (selected) palette.metarAmber else palette.textMuted,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = title,
          color = palette.textPrimary,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
        )
      }

      // Cockpit palette swatch preview
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .background(bgSwatch, RoundedCornerShape(3.dp))
          .border(1.dp, palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 6.dp, vertical = 3.dp),
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .background(accentSwatch, RoundedCornerShape(2.dp)),
        )
        Box(
          modifier = Modifier
            .size(8.dp)
            .background(textSwatch, RoundedCornerShape(2.dp)),
        )
      }
    }

    Text(
      text = subtitle,
      color = palette.textSecondary,
      fontSize = 11.sp,
    )
  }
}
