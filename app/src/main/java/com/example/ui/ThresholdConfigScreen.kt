package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.TafParser
import com.example.domain.UnitConverter
import com.example.model.AircraftTypePreset
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.components.calculateRunwayWindComponents
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThresholdConfigScreen(
  station: AirportStation,
  weather: DecodedWeather,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  isFullscreen: Boolean,
  onUpdateAlertConfig: (WeatherAlertConfig) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  val windThresholdDisplay = UnitConverter.formatWindSpeedValue(alertConfig.tableWindAlertKt, windUnit)
  var windInputText by remember { mutableStateOf(windThresholdDisplay.toString()) }
  var visInputText by remember { mutableStateOf(alertConfig.tableVisibilityAlertMeters.toString()) }

  LaunchedEffect(alertConfig.tableWindAlertKt, windUnit) {
    windInputText = UnitConverter.formatWindSpeedValue(alertConfig.tableWindAlertKt, windUnit).toString()
  }
  LaunchedEffect(alertConfig.tableVisibilityAlertMeters) {
    visInputText = alertConfig.tableVisibilityAlertMeters.toString()
  }

  fun toKnotsFromDisplay(displayVal: Int): Int {
    val rawKt = when (windUnit) {
      WindSpeedUnit.KT -> displayVal.toDouble()
      WindSpeedUnit.MPS -> displayVal / 0.514444
      WindSpeedUnit.KPH -> displayVal / 1.852
    }
    return rawKt.roundToInt().coerceIn(5, 80)
  }

  fun updateWindKt(newKt: Int) {
    onUpdateAlertConfig(alertConfig.copy(tableWindAlertKt = newKt.coerceIn(5, 80)))
  }

  fun updateVisibilityMeters(newMeters: Int) {
    onUpdateAlertConfig(alertConfig.copy(tableVisibilityAlertMeters = newMeters.coerceIn(200, 9999)))
  }

  val lang = LocalAppLanguage.current
  val decodedTafPreview = remember(weather.rawTaf, windUnit, alertConfig, lang) {
    TafParser.parse(weather.rawTaf, windUnit, alertConfig, language = lang)
  }
  val currentPeakWindKt = weather.wind.gustKt ?: weather.wind.speedKt
  val metarWindTriggered = alertConfig.tableAlertsEnabled && currentPeakWindKt >= alertConfig.tableWindAlertKt
  val metarVisTriggered = alertConfig.tableAlertsEnabled &&
    !weather.isCavok &&
    weather.visibilityMeters != null &&
    weather.visibilityMeters <= alertConfig.tableVisibilityAlertMeters
  val tafWindTriggeredCount = decodedTafPreview.periods.count { it.isWindAlert }
  val tafVisTriggeredCount = decodedTafPreview.periods.count { it.isVisibilityAlert }
  val primaryPair = station.runways.firstOrNull()
  val primaryWindComp = remember(primaryPair, weather.wind) {
    primaryPair?.let { calculateRunwayWindComponents(it.primaryHeadingDeg, weather.wind) }
  }
  val metarCrosswindTriggered = primaryWindComp != null &&
    alertConfig.isCrosswindExceeded(primaryWindComp.crosswindKt, primaryWindComp.gustCrosswindKt)
  val brakingAlert = remember(weather, primaryPair, alertConfig, lang) {
    RunwayBrakingAnalyzer.evaluateDispatcherAlert(
      weather = weather,
      primaryRunwayDesignator = primaryPair?.primaryDesignator ?: "--",
      alertConfig = alertConfig,
      language = lang,
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("threshold_config_screen")
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 920.dp)
        .align(Alignment.TopCenter),
    ) {
      // Top Navigation Bar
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
              .testTag("thresholds_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад", "Back", "Yza"),
              tint = palette.textPrimary,
            )
          }
          Column {
            Text(
              text = tr("Пороги тревоги METAR / TAF", "METAR / TAF Alert Thresholds", "METAR / TAF duýduryş çäkleri"),
              color = palette.textPrimary,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Визуальное выделение опасного ветра и видимости в таблице",
                "Highlight critical wind and visibility conditions in the table",
                "Tablisada howply şemaly we görşi tapawutlandyrmak",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (alertConfig.tableAlertsEnabled) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
          Text(
            text = if (alertConfig.tableAlertsEnabled) {
              "≥$windThresholdDisplay ${windUnit.label} · ≤${alertConfig.tableVisibilityAlertMeters} ${tr("м", "m", "m")}"
            } else {
              tr("ОТКЛ", "OFF", "ÖÇÜK")
            },
            color = if (alertConfig.tableAlertsEnabled) palette.metarAmber else palette.textMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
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
        // Master Switch Card
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = tr("Подсветка порогов в таблице METAR/TAF", "Table Threshold Highlighting (METAR/TAF)", "METAR/TAF tablisasynda çäkleri görkez"),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Выделяет строки красной рамкой и меткой ⚠ при превышении заданных значений.",
                "Highlights rows with a red border and ⚠ badge when configured thresholds are exceeded.",
                "Bellenen çäkler geçilende setirleri gyzyl çarçuwa we ⚠ belligi bilen görkezýär.",
              ),
              color = palette.textSecondary,
              fontSize = 11.5.sp,
            )
          }
          Switch(
            checked = alertConfig.tableAlertsEnabled,
            onCheckedChange = { enabled ->
              onUpdateAlertConfig(alertConfig.copy(tableAlertsEnabled = enabled))
            },
            modifier = Modifier.testTag("thresholds_enabled_switch"),
          )
        }

        // Wind Speed Threshold Card
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_wind_card")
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
            ) {
              Icon(
                imageVector = Icons.Filled.Air,
                contentDescription = tr("Порог скорости ветра", "Wind speed threshold", "Şemal tizliginiň çägi"),
                tint = palette.metarAmber,
                modifier = Modifier.size(20.dp),
              )
              Column {
                Text(
                  text = tr("Порог сильного ветра / порывов", "High Wind / Gust Threshold", "Güýçli şemal / güýçlenme çägi"),
                  color = palette.textPrimary,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = tr("Срабатывает при ветре или порыве ≥ порога", "Triggers when wind or gust ≥ threshold", "Şemal ýa-da güýçlenme ≥ çäk bolanda işleýär"),
                  color = palette.textSecondary,
                  fontSize = 11.sp,
                )
              }
            }
            Text(
              text = "$windThresholdDisplay ${windUnit.label} (${alertConfig.tableWindAlertKt} kt)",
              color = palette.metarAmber,
              fontSize = 13.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.testTag("threshold_wind_value_label"),
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(10, 15, 20, 25, 30).forEach { presetKt ->
              val selected = alertConfig.tableWindAlertKt == presetKt
              val disp = UnitConverter.formatWindSpeedValue(presetKt, windUnit)
              ThresholdPresetChip(
                text = "$disp ${windUnit.label}",
                selected = selected,
                testTag = "threshold_wind_chip_$presetKt",
                onClick = { updateWindKt(presetKt) },
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            IconButton(
              onClick = { updateWindKt(alertConfig.tableWindAlertKt - 1) },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_wind_minus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = tr("Уменьшить порог ветра", "Decrease wind threshold", "Şemal çägini azalt"),
                tint = palette.textPrimary,
              )
            }

            Slider(
              value = alertConfig.tableWindAlertKt.toFloat(),
              onValueChange = { v -> updateWindKt(v.roundToInt()) },
              valueRange = 5f..80f,
              modifier = Modifier
                .weight(1f)
                .testTag("threshold_wind_slider"),
            )

            IconButton(
              onClick = { updateWindKt(alertConfig.tableWindAlertKt + 1) },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_wind_plus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = tr("Увеличить порог ветра", "Increase wind threshold", "Şemal çägini köpelt"),
                tint = palette.textPrimary,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedTextField(
              value = windInputText,
              onValueChange = { txt -> windInputText = txt.filter { it.isDigit() }.take(3) },
              label = { Text(tr("Точный порог (${windUnit.label})", "Exact threshold (${windUnit.label})", "Takyk çäk (${windUnit.label})")) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier
                .weight(1f)
                .testTag("threshold_wind_input"),
            )
            Button(
              onClick = {
                val parsed = windInputText.toIntOrNull()
                if (parsed != null) {
                  updateWindKt(toKnotsFromDisplay(parsed))
                }
              },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("threshold_wind_apply"),
            ) {
              Text(tr("Применить", "Apply", "Ulan"))
            }
          }
        }

        // Visibility Threshold Card
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_visibility_card")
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
            ) {
              Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = tr("Порог видимости", "Visibility threshold", "Görüş çägi"),
                tint = palette.metarAmber,
                modifier = Modifier.size(20.dp),
              )
              Column {
                Text(
                  text = tr("Порог ограниченной видимости (MOR)", "Low Visibility Threshold (MOR)", "Çäkli görüş çägi (MOR)"),
                  color = palette.textPrimary,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = tr("Срабатывает при видимости ≤ порога (м)", "Triggers when visibility ≤ threshold (m)", "Görüş ≤ çäk bolanda işleýär (m)"),
                  color = palette.textSecondary,
                  fontSize = 11.sp,
                )
              }
            }
            Text(
              text = "≤ ${alertConfig.tableVisibilityAlertMeters} ${tr("м", "m", "m")}",
              color = palette.metarAmber,
              fontSize = 13.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.testTag("threshold_vis_value_label"),
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(800, 1500, 3000, 5000, 8000).forEach { presetMeters ->
              val selected = alertConfig.tableVisibilityAlertMeters == presetMeters
              ThresholdPresetChip(
                text = "$presetMeters ${tr("м", "m", "m")}",
                selected = selected,
                testTag = "threshold_vis_chip_$presetMeters",
                onClick = { updateVisibilityMeters(presetMeters) },
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            IconButton(
              onClick = { updateVisibilityMeters(alertConfig.tableVisibilityAlertMeters - 100) },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_vis_minus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = tr("Уменьшить порог видимости", "Decrease visibility threshold", "Görüş çägini azalt"),
                tint = palette.textPrimary,
              )
            }

            Slider(
              value = alertConfig.tableVisibilityAlertMeters.toFloat(),
              onValueChange = { v ->
                val snapped = ((v / 100f).roundToInt() * 100).coerceIn(200, 9999)
                updateVisibilityMeters(snapped)
              },
              valueRange = 200f..9999f,
              modifier = Modifier
                .weight(1f)
                .testTag("threshold_vis_slider"),
            )

            IconButton(
              onClick = { updateVisibilityMeters(alertConfig.tableVisibilityAlertMeters + 100) },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_vis_plus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = tr("Увеличить порог видимости", "Increase visibility threshold", "Görüş çägini köpelt"),
                tint = palette.textPrimary,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedTextField(
              value = visInputText,
              onValueChange = { txt -> visInputText = txt.filter { it.isDigit() }.take(4) },
              label = { Text(tr("Точный порог видимости (м)", "Exact visibility threshold (m)", "Takyk görüş çägi (m)")) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier
                .weight(1f)
                .testTag("threshold_vis_input"),
            )
            Button(
              onClick = {
                val parsed = visInputText.toIntOrNull()
                if (parsed != null) {
                  updateVisibilityMeters(parsed)
                }
              },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("threshold_vis_apply"),
            ) {
              Text(tr("Применить", "Apply", "Ulan"))
            }
          }
        }

        // Crosswind Component & Aircraft Limit Card
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_crosswind_card")
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = tr(
                  "Лимит бокового ветра по типу ВС",
                  "Aircraft Crosswind Component Limit",
                  "Uçar görnüşi boýunça gapdal şemal çägi",
                ),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = tr(
                  "Выделяет превышение боковой составляющей на табло и в таблице",
                  "Highlights crosswind limit breaches on board and weather table",
                  "Gapdal şemal çäkden geçende tabloda we tablisada görkezýär",
                ),
                color = palette.textSecondary,
                fontSize = 11.sp,
              )
            }
            Switch(
              checked = alertConfig.crosswindWarningEnabled,
              onCheckedChange = { enabled ->
                onUpdateAlertConfig(alertConfig.copy(crosswindWarningEnabled = enabled))
              },
              modifier = Modifier.testTag("threshold_crosswind_switch"),
            )
          }

          val xwLimitDisp = UnitConverter.formatWindSpeedValue(alertConfig.maxCrosswindKt, windUnit)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = alertConfig.resolvedAircraftName(lang),
              color = palette.textSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "XW ≥ $xwLimitDisp ${windUnit.label} (${alertConfig.maxCrosswindKt} kt)",
              color = palette.metarAmber,
              fontSize = 13.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.testTag("threshold_crosswind_value_label"),
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(
              AircraftTypePreset.CESSNA_172,
              AircraftTypePreset.AN_2,
              AircraftTypePreset.ATR_72,
              AircraftTypePreset.B738,
              AircraftTypePreset.A320_B737,
              AircraftTypePreset.B777_WIDE,
            ).forEach { preset ->
              val selected = alertConfig.aircraftTypeId == preset.id
              ThresholdPresetChip(
                text = "${preset.localizedDisplayName(lang)} (${preset.defaultMaxCrosswindKt}kt)",
                selected = selected,
                testTag = "threshold_aircraft_${preset.id}",
                onClick = {
                  onUpdateAlertConfig(
                    alertConfig.copy(
                      aircraftTypeId = preset.id,
                      maxCrosswindKt = preset.defaultMaxCrosswindKt,
                    ),
                  )
                },
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            IconButton(
              onClick = {
                onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = (alertConfig.maxCrosswindKt - 1).coerceIn(5, 60)))
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_crosswind_minus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = tr("Уменьшить лимит бокового ветра", "Decrease crosswind limit", "Gapdal şemal çägini azalt"),
                tint = palette.textPrimary,
              )
            }

            Slider(
              value = alertConfig.maxCrosswindKt.toFloat(),
              onValueChange = { v ->
                onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = v.roundToInt().coerceIn(5, 60)))
              },
              valueRange = 5f..60f,
              modifier = Modifier
                .weight(1f)
                .testTag("threshold_crosswind_slider"),
            )

            IconButton(
              onClick = {
                onUpdateAlertConfig(alertConfig.copy(maxCrosswindKt = (alertConfig.maxCrosswindKt + 1).coerceIn(5, 60)))
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("threshold_crosswind_plus")
                .background(palette.buttonBackground, RoundedCornerShape(4.dp))
                .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = tr("Увеличить лимит бокового ветра", "Increase crosswind limit", "Gapdal şemal çägini köpelt"),
                tint = palette.textPrimary,
              )
            }
          }
        }

        // SNOWTAM / Runway Braking & RVR Dispatcher Threshold Card
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_snowtam_rvr_card")
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = tr(
                  "SNOWTAM / Сцепление ВПП и минимум RVR",
                  "SNOWTAM / Runway Braking & RVR Minimums",
                  "SNOWTAM / UGZ tormozlanmasy we RVR minimumy",
                ),
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = tr(
                  "Диспетчерское предупреждение при низком RWYCC, КСц < 0.36 или падении RVR",
                  "Dispatcher alert when RWYCC drops, μ < 0.36, or RVR falls below limit",
                  "RWYCC peselende, μ < 0.36 bolanda ýa-da RVR aşak düşende dispetçer duýduryşy",
                ),
                color = palette.textSecondary,
                fontSize = 11.sp,
              )
            }
            Switch(
              checked = alertConfig.snowtamAlertsEnabled,
              onCheckedChange = { enabled ->
                onUpdateAlertConfig(alertConfig.copy(snowtamAlertsEnabled = enabled))
              },
              modifier = Modifier.testTag("threshold_snowtam_switch"),
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = tr("Минимум RVR (м)", "RVR Minimum (m)", "RVR minimumy (m)"),
              color = palette.textSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "RVR ≤ ${alertConfig.rvrAlertMeters} ${tr("м", "m", "m")} · RWYCC ≤ ${alertConfig.minRwyccAlert}",
              color = palette.metarAmber,
              fontSize = 12.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.testTag("threshold_rvr_value_label"),
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(300, 550, 800, 1200).forEach { presetRvr ->
              ThresholdPresetChip(
                text = "RVR ≤ $presetRvr ${tr("м", "m", "m")}",
                selected = alertConfig.rvrAlertMeters == presetRvr,
                testTag = "threshold_rvr_chip_$presetRvr",
                onClick = { onUpdateAlertConfig(alertConfig.copy(rvrAlertMeters = presetRvr)) },
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(1, 2, 3, 4).forEach { rwyccLim ->
              ThresholdPresetChip(
                text = "RWYCC ≤ $rwyccLim",
                selected = alertConfig.minRwyccAlert == rwyccLim,
                testTag = "threshold_rwycc_chip_$rwyccLim",
                onClick = { onUpdateAlertConfig(alertConfig.copy(minRwyccAlert = rwyccLim)) },
              )
            }
          }
        }

        // Configurable QNH Drop, Wind Shift & Gust Spread Thresholds Card
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_qnh_windshift_card")
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(12.dp),
        ) {
          Column {
            Text(
              text = tr(
                "Пороги падения QNH, сдвига ветра и порывов",
                "QNH Drop, Wind Shift & Gust Spread Limits",
                "QNH peselmesi, şemal üýtgemesi we güýçlenme çäkleri",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Настраивает баннеры предупреждений на основном табло",
                "Controls active warning banners on the main weather board",
                "Esasy tagtodaky duýduryş zolaklaryny sazlaýar",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }

          ThresholdStepperRow(
            label = tr("Падение QNH (за 3ч)", "QNH Drop (3h)", "QNH peselmesi (3s)"),
            valueText = "≥ ${alertConfig.qnhDropThresholdHpa} ${tr("гПа", "hPa", "gPa")}",
            minusTestTag = "threshold_qnh_drop_minus",
            plusTestTag = "threshold_qnh_drop_plus",
            valueTestTag = "threshold_qnh_drop_value",
            onMinus = {
              onUpdateAlertConfig(
                alertConfig.copy(qnhDropThresholdHpa = (alertConfig.qnhDropThresholdHpa - 1).coerceIn(2, 8)),
              )
            },
            onPlus = {
              onUpdateAlertConfig(
                alertConfig.copy(qnhDropThresholdHpa = (alertConfig.qnhDropThresholdHpa + 1).coerceIn(2, 8)),
              )
            },
          )

          HorizontalDivider(color = palette.border)

          ThresholdStepperRow(
            label = tr("Сдвиг направления ветра", "Wind Direction Shift", "Şemal ugrunyň üýtgemesi"),
            valueText = "≥ ${alertConfig.windShiftThresholdDeg}°",
            minusTestTag = "threshold_wind_shift_minus",
            plusTestTag = "threshold_wind_shift_plus",
            valueTestTag = "threshold_wind_shift_value",
            onMinus = {
              onUpdateAlertConfig(
                alertConfig.copy(windShiftThresholdDeg = (alertConfig.windShiftThresholdDeg - 5).coerceIn(20, 90)),
              )
            },
            onPlus = {
              onUpdateAlertConfig(
                alertConfig.copy(windShiftThresholdDeg = (alertConfig.windShiftThresholdDeg + 5).coerceIn(20, 90)),
              )
            },
          )

          HorizontalDivider(color = palette.border)

          val gustSpreadDisp = UnitConverter.formatWindSpeedValue(alertConfig.gustSpreadThresholdKt, windUnit)
          ThresholdStepperRow(
            label = tr("Разброс порывов (G−V)", "Gust Spread (G−V)", "Güýçlenme tapawudy (G−V)"),
            valueText = "≥ $gustSpreadDisp ${windUnit.label} (${alertConfig.gustSpreadThresholdKt} kt)",
            minusTestTag = "threshold_gust_spread_minus",
            plusTestTag = "threshold_gust_spread_plus",
            valueTestTag = "threshold_gust_spread_value",
            onMinus = {
              onUpdateAlertConfig(
                alertConfig.copy(gustSpreadThresholdKt = (alertConfig.gustSpreadThresholdKt - 1).coerceIn(5, 25)),
              )
            },
            onPlus = {
              onUpdateAlertConfig(
                alertConfig.copy(gustSpreadThresholdKt = (alertConfig.gustSpreadThresholdKt + 1).coerceIn(5, 25)),
              )
            },
          )
        }

        // Live Preview Card against current station's METAR & TAF
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("threshold_live_preview_card")
            .background(palette.panelSurface)
            .border(1.dp, palette.borderStrong)
            .padding(12.dp),
        ) {
          Text(
            text = tr(
              "ПРОВЕРКА ПО ТЕКУЩЕЙ ПОГОДЕ · ${station.icao}",
              "LIVE WEATHER CHECK · ${station.icao}",
              "HÄZIRKI HOWA BOÝUNÇA BARLAG · ${station.icao}",
            ),
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
          )
          val curWindDisp = UnitConverter.formatWindSpeedValue(currentPeakWindKt, windUnit)
          val curVisText = when {
            weather.isCavok -> tr("CAVOK (≥ 10 км)", "CAVOK (≥ 10 km)", "CAVOK (≥ 10 km)")
            weather.visibilityMeters != null -> "${weather.visibilityMeters} ${tr("м", "m", "m")}"
            else -> tr("нет данных", "no data", "maglumat ýok")
          }
          PreviewStatusRow(
            label = tr("METAR Ветер ($curWindDisp ${windUnit.label})", "METAR Wind ($curWindDisp ${windUnit.label})", "METAR şemal ($curWindDisp ${windUnit.label})"),
            triggered = metarWindTriggered,
            triggerText = tr("ТРЕВОГА (≥ $windThresholdDisplay ${windUnit.label})", "ALERT (≥ $windThresholdDisplay ${windUnit.label})", "DUÝDURYŞ (≥ $windThresholdDisplay ${windUnit.label})"),
            okText = tr("В норме", "Normal", "Kadaly"),
          )
          HorizontalDivider(color = palette.border)
          val curXwText = primaryWindComp?.let {
            val valU = UnitConverter.convertWindFromKnots(it.crosswindKt, windUnit)
            String.format(java.util.Locale.US, "%.1f %s", valU, windUnit.label)
          } ?: "--"
          val xwLimitDisp2 = UnitConverter.formatWindSpeedValue(alertConfig.maxCrosswindKt, windUnit)
          PreviewStatusRow(
            label = tr("Боковой ветер ${primaryPair?.primaryDesignator ?: ""} ($curXwText)", "Crosswind ${primaryPair?.primaryDesignator ?: ""} ($curXwText)", "Gapdal şemal ${primaryPair?.primaryDesignator ?: ""} ($curXwText)"),
            triggered = metarCrosswindTriggered,
            triggerText = tr("ПРЕВЫШЕНИЕ (> $xwLimitDisp2 ${windUnit.label})", "EXCEEDED (> $xwLimitDisp2 ${windUnit.label})", "ÇÄKDEN GEÇDI (> $xwLimitDisp2 ${windUnit.label})"),
            okText = tr("В норме", "Normal", "Kadaly"),
          )
          HorizontalDivider(color = palette.border)
          PreviewStatusRow(
            label = tr("METAR Видимость ($curVisText)", "METAR Visibility ($curVisText)", "METAR görüş ($curVisText)"),
            triggered = metarVisTriggered,
            triggerText = tr("ТРЕВОГА (≤ ${alertConfig.tableVisibilityAlertMeters} м)", "ALERT (≤ ${alertConfig.tableVisibilityAlertMeters} m)", "DUÝDURYŞ (≤ ${alertConfig.tableVisibilityAlertMeters} m)"),
            okText = tr("В норме", "Normal", "Kadaly"),
          )
          HorizontalDivider(color = palette.border)
          PreviewStatusRow(
            label = tr("SNOWTAM / Сцепление и RVR", "SNOWTAM / Braking & RVR", "SNOWTAM / Tormoz we RVR"),
            triggered = brakingAlert.isAlert,
            triggerText = brakingAlert.reasons.firstOrNull() ?: brakingAlert.severityLabel,
            okText = tr("ВПП и RVR в норме", "RWY & RVR normal", "UGZ we RVR kadaly"),
          )
          HorizontalDivider(color = palette.border)
          val tafAlertTotal = tafWindTriggeredCount + tafVisTriggeredCount
          PreviewStatusRow(
            label = tr("TAF Прогноз (${decodedTafPreview.periods.size} пер.)", "TAF Forecast (${decodedTafPreview.periods.size} per.)", "TAF çaklamasy (${decodedTafPreview.periods.size} döw.)"),
            triggered = alertConfig.tableAlertsEnabled && tafAlertTotal > 0,
            triggerText = tr("Срабатываний в TAF: $tafAlertTotal", "TAF triggers: $tafAlertTotal", "TAF duýduryşlary: $tafAlertTotal"),
            okText = tr("Опасных периодов нет", "No critical periods", "Howply döwür ýok"),
          )
        }

        // Bottom Actions Row
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = {
              onUpdateAlertConfig(
                alertConfig.copy(
                  tableAlertsEnabled = true,
                  tableWindAlertKt = 20,
                  tableVisibilityAlertMeters = 3000,
                  crosswindWarningEnabled = true,
                  maxCrosswindKt = AircraftTypePreset.fromId(alertConfig.aircraftTypeId).defaultMaxCrosswindKt,
                  rvrAlertMeters = 550,
                  minRwyccAlert = 3,
                  snowtamAlertsEnabled = true,
                  qnhDropThresholdHpa = 3,
                  windShiftThresholdDeg = 45,
                  gustSpreadThresholdKt = 10,
                ),
              )
            },
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("thresholds_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Restore,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(tr("Сбросить пороги", "Reset defaults", "Aslyna gaýtar"), fontSize = 12.sp)
          }

          Button(
            onClick = onBack,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("thresholds_done_button"),
          ) {
            Text(tr("Готово", "Done", "Taýýar"))
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
      }
    }
  }
}

@Composable
private fun ThresholdPresetChip(
  text: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .testTag(testTag)
      .clip(RoundedCornerShape(4.dp))
      .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
      .border(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) MaterialTheme.colorScheme.primary else palette.border,
        shape = RoundedCornerShape(4.dp),
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Text(
      text = text,
      color = if (selected) palette.metarAmber else palette.textPrimary,
      fontSize = 12.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
    )
  }
}

@Composable
private fun PreviewStatusRow(
  label: String,
  triggered: Boolean,
  triggerText: String,
  okText: String,
) {
  val palette = LocalMeteoPalette.current
  val statusColor = if (triggered) palette.tailwindNegative else palette.headwindPositive
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      color = palette.textPrimary,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (triggered) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
        contentDescription = if (triggered) triggerText else okText,
        tint = statusColor,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = if (triggered) triggerText else okText,
        color = statusColor,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun ThresholdStepperRow(
  label: String,
  valueText: String,
  minusTestTag: String,
  plusTestTag: String,
  valueTestTag: String,
  onMinus: () -> Unit,
  onPlus: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        color = palette.textPrimary,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = valueText,
        color = palette.metarAmber,
        fontSize = 12.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.testTag(valueTestTag),
      )
    }
    IconButton(
      onClick = onMinus,
      modifier = Modifier
        .size(48.dp)
        .testTag(minusTestTag)
        .background(palette.buttonBackground, RoundedCornerShape(4.dp))
        .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
    ) {
      Icon(
        imageVector = Icons.Filled.Remove,
        contentDescription = tr("Уменьшить $label", "Decrease $label", "Azalt: $label"),
        tint = palette.textPrimary,
      )
    }
    IconButton(
      onClick = onPlus,
      modifier = Modifier
        .size(48.dp)
        .testTag(plusTestTag)
        .background(palette.buttonBackground, RoundedCornerShape(4.dp))
        .border(1.dp, palette.border, RoundedCornerShape(4.dp)),
    ) {
      Icon(
        imageVector = Icons.Filled.Add,
        contentDescription = tr("Увеличить $label", "Increase $label", "Köpelt: $label"),
        tint = palette.textPrimary,
      )
    }
  }
}
