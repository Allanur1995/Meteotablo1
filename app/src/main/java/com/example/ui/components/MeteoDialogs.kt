package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AirportCatalog
import com.example.data.AutoRefreshInterval
import com.example.data.CustomMeteoServerClient
import com.example.data.DataSourceMode
import com.example.data.ProxyMode
import com.example.data.ServerConfig
import com.example.domain.UnitConverter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.diagnostics.CrashReporter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.AuthorBrand
import com.example.model.LogEntry
import com.example.model.PressureUnit
import com.example.model.SavedWeatherPreset
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherAlertSeverity
import com.example.model.WeatherChangeAlert
import com.example.model.WindSpeedUnit
import com.example.notifications.AndroidWeatherNotifier
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StationAndMetarDialog(
  currentStation: AirportStation,
  currentMetar: String,
  currentTaf: String,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  favoriteIcaos: List<String>,
  serverConfig: ServerConfig,
  selectedRunwayPairIndex: Int = 0,
  savedPresets: List<SavedWeatherPreset> = emptyList(),
  onSaveCurrentSetup: (String?) -> Unit = {},
  onApplySavedPreset: (String) -> Unit = {},
  onDeleteSavedPreset: (String) -> Unit = {},
  onSelectStation: (String) -> Unit,
  onApplyCustomMetar: (String, String) -> Unit,
  onSelectWindUnit: (WindSpeedUnit) -> Unit,
  onSelectPressureUnit: (PressureUnit) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onSaveServerConfig: (ServerConfig) -> Unit,
  onDismiss: () -> Unit,
  initialTab: Int = 0,
  autoRefreshEnabled: Boolean = true,
  autoRefreshIntervalMinutes: Int = AutoRefreshInterval.ONE_MIN.minutes,
  onToggleAutoRefresh: (Boolean) -> Unit = {},
  onSelectAutoRefreshInterval: (Int) -> Unit = {},
) {
  val palette = LocalMeteoPalette.current
  val context = LocalContext.current
  var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
  var customIcao by remember { mutableStateOf(currentStation.icao) }
  var presetNameInput by remember { mutableStateOf("") }
  var metarInput by remember { mutableStateOf(currentMetar) }
  var tafInput by remember { mutableStateOf(currentTaf) }
  var serverUrlInternal by remember(serverConfig) { mutableStateOf(serverConfig.url) }
  var serverUserInternal by remember(serverConfig) { mutableStateOf(serverConfig.username) }
  var serverPassInternal by remember(serverConfig) { mutableStateOf(serverConfig.password) }
  var sourceMode by remember(serverConfig) { mutableStateOf(serverConfig.resolvedMode()) }
  var useAwc by remember(serverConfig) { mutableStateOf(serverConfig.useAviationWeatherGov) }
  var useTgftp by remember(serverConfig) { mutableStateOf(serverConfig.useNoaaTgftp) }
  var useVatsim by remember(serverConfig) { mutableStateOf(serverConfig.useVatsimMetar) }
  var proxyMode by remember(serverConfig) { mutableStateOf(serverConfig.proxyMode) }
  var proxyHost by remember(serverConfig) { mutableStateOf(serverConfig.proxyHost) }
  var proxyPortText by remember(serverConfig) { mutableStateOf(serverConfig.proxyPort.toString()) }
  var proxyUser by remember(serverConfig) { mutableStateOf(serverConfig.proxyUsername) }
  var proxyPass by remember(serverConfig) { mutableStateOf(serverConfig.proxyPassword) }
  var proxyBypassLocalIp by remember(serverConfig) { mutableStateOf(serverConfig.proxyBypassLocalIp) }
  var proxyBypassCustomServer by remember(serverConfig) { mutableStateOf(serverConfig.proxyBypassCustomServer) }
  var isTestingIp by remember { mutableStateOf(false) }
  var ipTestReport by remember { mutableStateOf<CustomMeteoServerClient.ConnectionTestReport?>(null) }
  val dialogScope = rememberCoroutineScope()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = tr("Аэродром и данные METAR", "Aerodrome & METAR Data"),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        TabRow(selectedTabIndex = selectedTab) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text(tr("Аэродромы", "Airports"), maxLines = 1, fontSize = 11.sp) },
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("METAR", maxLines = 1, fontSize = 11.sp) },
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text(tr("Сервер", "Server"), maxLines = 1, fontSize = 11.sp) },
            modifier = Modifier.testTag("dialog_tab_server"),
          )
          Tab(
            selected = selectedTab == 3,
            onClick = { selectedTab = 3 },
            text = { Text(tr("Автор", "About"), maxLines = 1, fontSize = 11.sp) },
            modifier = Modifier.testTag("dialog_tab_about"),
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
          if (favoriteIcaos.isNotEmpty()) {
            Text(
              text = tr("Мои аэропорты (быстрый доступ):", "My Airports (Quick Access):"),
              color = palette.textSecondary,
              fontSize = 12.sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              favoriteIcaos.forEach { fav ->
                val isSelected = fav == currentStation.icao
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSelected) palette.buttonActiveBackground else palette.fieldBackground)
                    .border(1.dp, if (isSelected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp)),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                      .clickable {
                        onSelectStation(fav)
                        onDismiss()
                      }
                      .padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Star,
                      contentDescription = null,
                      tint = palette.metarAmber,
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text = fav,
                      color = palette.textPrimary,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .clickable { onToggleFavorite(fav) }
                      .padding(horizontal = 6.dp, vertical = 6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = tr("Удалить $fav", "Remove $fav"),
                      tint = palette.textMuted,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
          }

          val activePair = currentStation.runways.getOrElse(selectedRunwayPairIndex) { currentStation.runways.first() }
          val activeRunwayLabel = "${activePair.primaryDesignator}/${activePair.reciprocalDesignator}"
          Text(
            text = tr("Сохранённые профили (Аэропорт + ВПП):", "Saved Profiles (Airport + RWY):"),
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = tr(
              "Текущая: ${currentStation.icao} · ВПП $activeRunwayLabel · ${windUnit.label}, ${pressureUnit.label}",
              "Current: ${currentStation.icao} · RWY $activeRunwayLabel · ${windUnit.label}, ${pressureUnit.label}",
            ),
            color = palette.metarAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedTextField(
              value = presetNameInput,
              onValueChange = { presetNameInput = it },
              label = { Text(tr("Название (необяз.)", "Name (optional)")) },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("preset_name_input"),
            )
            Button(
              onClick = {
                onSaveCurrentSetup(presetNameInput.trim().takeIf { it.isNotBlank() })
                presetNameInput = ""
              },
              modifier = Modifier.testTag("save_weather_preset_button"),
            ) {
              Text(tr("Сохранить ВПП", "Save RWY"), fontSize = 11.sp)
            }
          }
          if (savedPresets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              savedPresets.forEach { preset ->
                val isCurrentPreset = preset.icao == currentStation.icao &&
                  preset.runwayPairIndex == selectedRunwayPairIndex &&
                  preset.windUnit == windUnit &&
                  preset.pressureUnit == pressureUnit
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isCurrentPreset) palette.buttonActiveBackground else palette.fieldBackground)
                    .border(1.dp, if (isCurrentPreset) palette.borderStrong else palette.border, RoundedCornerShape(4.dp)),
                ) {
                  Text(
                    text = preset.name,
                    color = palette.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = if (isCurrentPreset) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                      .testTag("recall_preset_${preset.id}")
                      .clickable {
                        onApplySavedPreset(preset.id)
                        onDismiss()
                      }
                      .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                  )
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .testTag("delete_preset_${preset.id}")
                      .clickable { onDeleteSavedPreset(preset.id) }
                      .padding(horizontal = 6.dp, vertical = 6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = tr("Удалить ${preset.name}", "Delete ${preset.name}"),
                      tint = palette.textMuted,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = tr("Быстрый выбор (Туркменистан и др.):", "Quick Select (Turkmenistan & Region):"),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
          Spacer(modifier = Modifier.height(8.dp))

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AirportCatalog.presets.forEach { preset ->
              val isSelected = preset.icao == currentStation.icao
              Column(
                modifier = Modifier
                  .testTag("station_chip_${preset.icao}")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (isSelected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                  .border(
                    width = 1.dp,
                    color = if (isSelected) palette.borderStrong else palette.border,
                    shape = RoundedCornerShape(4.dp),
                  )
                  .clickable {
                    onSelectStation(preset.icao)
                    onDismiss()
                  }
                  .padding(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Text(
                  text = preset.icao,
                  color = palette.textPrimary,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = preset.city,
                  color = palette.textSecondary,
                  fontSize = 11.sp,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedTextField(
              value = customIcao,
              onValueChange = { if (it.length <= 4) customIcao = it.uppercase() },
              label = { Text(tr("Код ICAO (4 буквы)", "ICAO Code (4 letters)")) },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("icao_input_field"),
            )
            val cleanIcao = customIcao.trim().uppercase()
            val isSaved = cleanIcao.length == 4 && cleanIcao in favoriteIcaos
            IconButton(
              enabled = cleanIcao.length == 4,
              onClick = { onToggleFavorite(cleanIcao) },
              modifier = Modifier.testTag("dialog_save_favorite_button"),
            ) {
              Icon(
                imageVector = if (isSaved) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = tr("Сохранить в избранное", "Save to favorites"),
                tint = if (isSaved) palette.metarAmber else palette.textSecondary,
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = tr("Единицы скорости ветра:", "Wind speed units:"),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            WindSpeedUnit.entries.forEach { unit ->
              val selected = unit == windUnit
              Text(
                text = unit.label,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                  .weight(1f)
                  .testTag("dialog_wind_unit_${unit.name}")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                  .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onSelectWindUnit(unit) }
                  .padding(vertical = 8.dp, horizontal = 8.dp),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = tr("Единицы давления QNH / QFE:", "Pressure units QNH / QFE:"),
            color = palette.textSecondary,
            fontSize = 12.sp,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            PressureUnit.entries.forEach { unit ->
              val selected = unit == pressureUnit
              val label = if (unit == PressureUnit.HPA) tr("hPa (гПа)", "hPa") else tr("inHg (дм)", "inHg")
              Text(
                text = label,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                  .weight(1f)
                  .testTag("dialog_pressure_unit_${unit.name}")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                  .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onSelectPressureUnit(unit) }
                  .padding(vertical = 8.dp, horizontal = 8.dp),
              )
            }
          }
        } else if (selectedTab == 1) {
          VoiceWeatherDictationBar(
            stationIcao = currentStation.icao,
            baseMetar = metarInput,
            baseTaf = tafInput,
            preferredWindUnit = windUnit,
            onApplyUpdatedMetar = { updated, _ ->
              metarInput = updated
            },
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = metarInput,
            onValueChange = { metarInput = it },
            label = { Text(tr("Строка METAR", "METAR String")) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("custom_metar_input"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = tafInput,
            onValueChange = { tafInput = it },
            label = { Text(tr("Строка TAF (необязательно)", "TAF String (optional)")) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
        } else if (selectedTab == 2) {
          Text(
            text = tr("Режим источника данных:", "Data source mode:"),
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            DataSourceMode.entries.forEach { mode ->
              val selected = mode == sourceMode
              Text(
                text = mode.displayName,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                  .testTag("dialog_source_mode_${mode.name}")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                  .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                  .clickable { sourceMode = mode }
                  .padding(vertical = 6.dp, horizontal = 8.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          val dialogLang = LocalAppLanguage.current
          Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(4.dp))
              .background(palette.secondaryFieldBackground)
              .border(1.dp, palette.border, RoundedCornerShape(4.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp)
              .testTag("dialog_auto_refresh_section"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = tr("Автообновление METAR/TAF:", "METAR/TAF Auto-Refresh:", "METAR/TAF awtotäzeleme:"),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = autoRefreshEnabled,
                onCheckedChange = onToggleAutoRefresh,
                modifier = Modifier.testTag("dialog_auto_refresh_switch"),
              )
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              AutoRefreshInterval.entries.forEach { interval ->
                val selected = interval.minutes == autoRefreshIntervalMinutes
                Text(
                  text = interval.localizedLabel(dialogLang),
                  color = if (selected && autoRefreshEnabled) palette.metarAmber else palette.textPrimary,
                  fontSize = 11.5.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  modifier = Modifier
                    .testTag("dialog_auto_refresh_interval_${interval.minutes}")
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
                    .border(
                      1.dp,
                      if (selected && autoRefreshEnabled) palette.metarAmber else palette.border,
                      RoundedCornerShape(4.dp),
                    )
                    .clickable {
                      onSelectAutoRefreshInterval(interval.minutes)
                      if (!autoRefreshEnabled) {
                        onToggleAutoRefresh(true)
                      }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("server_auto_auth_card")
              .clip(RoundedCornerShape(4.dp))
              .background(palette.secondaryFieldBackground)
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = tr("Автоматическая авторизация", "Automatic authentication"),
              tint = palette.headwindPositive,
              modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = tr("Ведомственный метеосервер · Авто-вход: активен", "Departmental Meteo Server · Auto-Login: Active"),
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = tr(
                  "Адрес, логин и пароль защищены и применяются автоматически",
                  "Host address, username and password are protected and applied automatically",
                ),
                color = palette.textSecondary,
                fontSize = 10.5.sp,
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            OutlinedButton(
              onClick = {
                isTestingIp = true
                ipTestReport = null
                val parsedPort = proxyPortText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                val probeCfg = ServerConfig(
                  url = serverUrlInternal,
                  username = serverUserInternal.trim(),
                  password = serverPassInternal,
                  sourceMode = DataSourceMode.AUTO_IP_FIRST,
                  useCustomServer = true,
                  fallbackToNoaa = true,
                  useAviationWeatherGov = useAwc,
                  useNoaaTgftp = useTgftp,
                  useVatsimMetar = useVatsim,
                  proxyMode = proxyMode,
                  proxyHost = proxyHost.trim(),
                  proxyPort = parsedPort,
                  proxyUsername = proxyUser.trim(),
                  proxyPassword = proxyPass,
                  proxyBypassLocalIp = proxyBypassLocalIp,
                  proxyBypassCustomServer = proxyBypassCustomServer,
                )
                dialogScope.launch {
                  val report = withContext(Dispatchers.IO) {
                    val wdr = CustomMeteoServerClient().testConnection(currentStation.icao, probeCfg)
                    val net = com.example.network.AviationWeatherNetworkManager().testInternetConnectivity(currentStation.icao, probeCfg)
                    CustomMeteoServerClient.ConnectionTestReport(
                      reachable = wdr.reachable || net.reachable,
                      httpCode = wdr.httpCode,
                      metarFound = wdr.metarFound || net.metarFound,
                      summary = "WDR: ${wdr.summary}\nInternet: ${net.summary}",
                      logs = (wdr.logs + net.logs).takeLast(12),
                    )
                  }
                  ipTestReport = report
                  isTestingIp = false
                }
              },
              enabled = !isTestingIp,
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("server_test_connection_button"),
            ) {
              Text(
                text = if (isTestingIp) tr("Проверка (${currentStation.icao})…", "Testing (${currentStation.icao})…")
                else tr("Тест: Инет + Сервер", "Test: Net + Server"),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            OutlinedButton(
              onClick = {
                sourceMode = DataSourceMode.AUTO_IP_FIRST
                serverUrlInternal = ServerConfig.DEFAULT_SERVER_URL
                serverUserInternal = ServerConfig.DEFAULT_USERNAME
                serverPassInternal = ServerConfig.DEFAULT_PASSWORD
                useAwc = true
                useTgftp = true
                useVatsim = true
                proxyMode = ProxyMode.SYSTEM
                proxyBypassLocalIp = true
                proxyBypassCustomServer = false
              },
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("server_reset_wdr_button"),
            ) {
              Text(
                text = tr("Авто по умолч.", "Auto Default"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          ipTestReport?.let { rep ->
            Spacer(modifier = Modifier.height(6.dp))
            Column(
              verticalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("server_test_result_card")
                .clip(RoundedCornerShape(4.dp))
                .background(palette.secondaryFieldBackground)
                .border(
                  1.dp,
                  if (rep.metarFound) palette.headwindPositive else palette.tailwindNegative,
                  RoundedCornerShape(4.dp),
                )
                .padding(8.dp),
            ) {
              Text(
                text = rep.summary,
                color = if (rep.metarFound) palette.headwindPositive else palette.tailwindNegative,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = rep.logs.takeLast(10).joinToString("\n"),
                color = palette.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = tr("Интернет-сайты METAR / TAF:", "Internet METAR / TAF Feeds:"),
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(text = "aviationweather.gov", color = palette.textPrimary, fontSize = 12.sp)
            Switch(checked = useAwc, onCheckedChange = { useAwc = it })
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(text = "NOAA (tgftp.nws.noaa.gov)", color = palette.textPrimary, fontSize = 12.sp)
            Switch(checked = useTgftp, onCheckedChange = { useTgftp = it })
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(text = "VATSIM (metar.vatsim.net)", color = palette.textPrimary, fontSize = 12.sp)
            Switch(checked = useVatsim, onCheckedChange = { useVatsim = it })
          }
          Spacer(modifier = Modifier.height(10.dp))
          val lang = LocalAppLanguage.current
          Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(4.dp))
              .background(palette.secondaryFieldBackground)
              .border(1.dp, palette.border, RoundedCornerShape(4.dp))
              .padding(8.dp)
              .testTag("proxy_settings_section"),
          ) {
            Text(
              text = tr("Прокси-сервер (корпоративная сеть / работа):", "Proxy Server (Corporate Network):"),
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              ProxyMode.entries.forEach { pMode ->
                val selected = pMode == proxyMode
                Text(
                  text = pMode.localizedLabel(lang),
                  color = palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  modifier = Modifier
                    .testTag("dialog_proxy_mode_${pMode.name}")
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
                    .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                    .clickable { proxyMode = pMode }
                    .padding(vertical = 6.dp, horizontal = 8.dp),
                )
              }
            }
            if (proxyMode == ProxyMode.HTTP || proxyMode == ProxyMode.SOCKS) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                OutlinedTextField(
                  value = proxyHost,
                  onValueChange = { proxyHost = it },
                  label = { Text(tr("Хост / IP прокси", "Proxy Host / IP"), fontSize = 11.sp) },
                  singleLine = true,
                  modifier = Modifier
                    .weight(2f)
                    .testTag("proxy_host_input"),
                )
                OutlinedTextField(
                  value = proxyPortText,
                  onValueChange = { next ->
                    if (next.length <= 5 && next.all(Char::isDigit)) proxyPortText = next
                  },
                  label = { Text(tr("Порт", "Port"), fontSize = 11.sp) },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_port_input"),
                )
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                OutlinedTextField(
                  value = proxyUser,
                  onValueChange = { proxyUser = it },
                  label = { Text(tr("Логин (необяз.)", "User (opt.)"), fontSize = 11.sp) },
                  singleLine = true,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_user_input"),
                )
                OutlinedTextField(
                  value = proxyPass,
                  onValueChange = { proxyPass = it },
                  label = { Text(tr("Пароль (необяз.)", "Pass (opt.)"), fontSize = 11.sp) },
                  singleLine = true,
                  visualTransformation = PasswordVisualTransformation(),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("proxy_pass_input"),
                )
              }
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = tr("Напрямую к внутренним / локальным IP", "Bypass proxy for local / internal IP"),
                color = palette.textPrimary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = proxyBypassLocalIp,
                onCheckedChange = { proxyBypassLocalIp = it },
                modifier = Modifier.testTag("proxy_bypass_local_switch"),
              )
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = tr("Напрямую к ведомственному серверу (WDR)", "Bypass proxy for departmental WDR server"),
                color = palette.textPrimary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = proxyBypassCustomServer,
                onCheckedChange = { proxyBypassCustomServer = it },
                modifier = Modifier.testTag("proxy_bypass_custom_server_switch"),
              )
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION}",
            color = palette.textMuted,
            fontSize = 10.sp,
          )
        } else {
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(palette.secondaryFieldBackground)
              .border(1.dp, palette.border, RoundedCornerShape(6.dp))
              .padding(12.dp)
              .testTag("about_author_card"),
          ) {
            Text(
              text = "${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION}",
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${tr("Автор", "Author")}: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})",
              color = palette.metarAmber,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Email: ${AuthorBrand.AUTHOR_EMAIL}",
              color = palette.textSecondary,
              fontSize = 12.sp,
            )
            Text(
              text = AuthorBrand.OWNERSHIP_NOTICE,
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
            val diag = remember(selectedTab) { CrashReporter.getDiagnosticsSnapshot(context) }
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
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.testTag("crashlytics_status_text"),
            )
            diag.lastCrashSummary?.let { lastCrash ->
              Text(
                text = tr("Последний сбой: $lastCrash", "Last crash: $lastCrash"),
                color = palette.tailwindNegative,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      if (selectedTab != 3) {
        Button(
          onClick = {
            when (selectedTab) {
              0 -> {
                if (customIcao.trim().length == 4) {
                  onSelectStation(customIcao.trim())
                }
              }
              1 -> onApplyCustomMetar(metarInput, tafInput)
              else -> onSaveServerConfig(
                ServerConfig(
                  url = serverUrlInternal,
                  username = serverUserInternal,
                  password = serverPassInternal,
                  useCustomServer = sourceMode != DataSourceMode.INTERNET_ONLY,
                  fallbackToNoaa = sourceMode != DataSourceMode.IP_ONLY,
                  sourceMode = sourceMode,
                  useAviationWeatherGov = useAwc,
                  useNoaaTgftp = useTgftp,
                  useVatsimMetar = useVatsim,
                  proxyMode = proxyMode,
                  proxyHost = proxyHost.trim(),
                  proxyPort = proxyPortText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
                  proxyUsername = proxyUser.trim(),
                  proxyPassword = proxyPass,
                  proxyBypassLocalIp = proxyBypassLocalIp,
                  proxyBypassCustomServer = proxyBypassCustomServer,
                ),
              )
            }
            onDismiss()
          },
          modifier = Modifier.testTag("confirm_station_dialog"),
        ) {
          Text(
            when (selectedTab) {
              0 -> tr("Выбрать", "Select")
              1 -> tr("Декодировать", "Decode")
              else -> tr("Сохранить и загрузить", "Save & Fetch")
            },
          )
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(tr("Закрыть", "Close"))
      }
    },
  )
}

@Composable
fun LogViewerDialog(
  logs: List<LogEntry>,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = tr("Журнал событий (Лог)", "Event Log"),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      if (logs.isEmpty()) {
        Text(tr("Записей пока нет.", "No log entries yet."), color = palette.textSecondary)
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp),
        ) {
          items(logs) { entry ->
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
                .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
                .padding(8.dp),
            ) {
              Text(
                text = "[${entry.timestamp}] ${entry.level}",
                color = if (entry.level == "ERR") palette.tailwindNegative else palette.metarAmber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
              )
              Text(
                text = entry.message,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(tr("Закрыть", "Close"))
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherAlertsDialog(
  favoriteIcaos: List<String>,
  alertConfig: WeatherAlertConfig,
  alerts: List<WeatherChangeAlert>,
  isCheckingFavorites: Boolean,
  onUpdateConfig: (WeatherAlertConfig) -> Unit,
  onCheckFavoritesNow: () -> Unit,
  onOpenAlertStation: (String) -> Unit,
  onMarkAllRead: () -> Unit,
  onClearAlerts: () -> Unit,
  onDismiss: () -> Unit,
  onToggleVfrMonitoredAirport: (String) -> Unit = {},
  onSetVfrMonitorAllFavorites: (Boolean) -> Unit = {},
  onCheckVfrNow: () -> Unit = {},
) {
  val palette = LocalMeteoPalette.current
  val context = LocalContext.current
  var hasPermission by remember {
    mutableStateOf(AndroidWeatherNotifier.hasNotificationPermission(context))
  }
  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasPermission = granted
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.NotificationsActive,
          contentDescription = null,
          tint = palette.metarAmber,
        )
        Text(
          text = tr("Метеооповещения и VFR минимумы", "Weather Alerts & VFR Minimums"),
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 410.dp)
          .verticalScroll(rememberScrollState())
          .testTag("weather_alerts_dialog"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = tr("Мониторинг избранных (${favoriteIcaos.size})", "Monitored favorites (${favoriteIcaos.size})"),
              color = palette.textPrimary,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = if (favoriteIcaos.isEmpty()) tr("Добавьте аэропорты в избранное ★", "Add airports to favorites ★")
              else favoriteIcaos.joinToString(" · "),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
          Switch(
            checked = alertConfig.enabled,
            onCheckedChange = { enabled ->
              onUpdateConfig(alertConfig.copy(enabled = enabled))
              if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            },
            modifier = Modifier.testTag("alerts_enabled_switch"),
          )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
              .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp))
              .padding(8.dp),
          ) {
            Text(
              text = tr("Для push-уведомлений нужно разрешение Android", "Android notification permission is required for alerts"),
              color = palette.metarAmber,
              fontSize = 11.sp,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              modifier = Modifier.testTag("request_notification_permission_button"),
            ) {
              Text(tr("Разрешить", "Allow"), fontSize = 11.sp)
            }
          }
        }

        Text(
          text = tr("Порог по ветру (сдвиг/порывы):", "Wind shift / gust threshold:"),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(5, 8, 12).forEach { kt ->
            val selected = alertConfig.windChangeThresholdKt == kt
            Text(
              text = "±$kt kt",
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
              modifier = Modifier
                .testTag("alert_wind_threshold_$kt")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable { onUpdateConfig(alertConfig.copy(windChangeThresholdKt = kt)) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        Text(
          text = tr("Порог видимости / ВНГО:", "Visibility / Ceiling threshold:"),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(1500 to 150, 3000 to 300, 5000 to 450).forEach { (visM, ceilM) ->
            val ceilFt = when (ceilM) {
              150 -> 500
              300 -> 1000
              450 -> 1500
              else -> (ceilM * 3.28084).toInt()
            }
            val selected = alertConfig.visibilityThresholdMeters == visM
            Text(
              text = "< ${visM}${tr("м", "m")} / ${ceilFt} ft",
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
              modifier = Modifier
                .testTag("alert_vis_threshold_$visM")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(1.dp, if (selected) palette.borderStrong else palette.border, RoundedCornerShape(4.dp))
                .clickable {
                  onUpdateConfig(
                    alertConfig.copy(
                      visibilityThresholdMeters = visM,
                      ceilingThresholdMeters = ceilM,
                    ),
                  )
                }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
        }

        // VFR Minimums Breach Monitoring Section
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(8.dp)
            .testTag("vfr_minimums_section"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = tr("Минимумы ПВП (VFR Minimums)", "VFR Minimums Watch"),
                color = palette.metarAmber,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = tr("Оповещение при падении METAR ниже VFR", "Alert when METAR drops below VFR"),
                color = palette.textSecondary,
                fontSize = 10.5.sp,
              )
            }
            Switch(
              checked = alertConfig.vfrAlertsEnabled,
              onCheckedChange = { vfrOn ->
                onUpdateConfig(alertConfig.copy(vfrAlertsEnabled = vfrOn))
              },
              modifier = Modifier.testTag("vfr_alerts_enabled_switch"),
            )
          }

          Text(
            text = tr("Видимость VFR (мин):", "Min VFR Visibility:"),
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3000, 5000, 8000).forEach { visM ->
              val selected = alertConfig.vfrMinVisibilityMeters == visM
              Text(
                text = "${visM} ${tr("м", "m")}",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                  .testTag("vfr_vis_$visM")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
                  .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onUpdateConfig(alertConfig.copy(vfrMinVisibilityMeters = visM)) }
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }

          Text(
            text = tr("ВНГО VFR (мин):", "Min VFR Ceiling:"),
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1000, 1500, 2500).forEach { ceilFt ->
              val selected = alertConfig.vfrMinCeilingFeet == ceilFt
              Text(
                text = "${ceilFt} ft",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                  .testTag("vfr_ceil_$ceilFt")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
                  .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onUpdateConfig(alertConfig.copy(vfrMinCeilingFeet = ceilFt)) }
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }

          Text(
            text = "Макс. ветер / порывы VFR:",
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15, 20, 25).forEach { windKt ->
              val selected = alertConfig.vfrMaxWindKt == windKt
              Text(
                text = "$windKt kt",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                  .testTag("vfr_wind_$windKt")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
                  .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onUpdateConfig(alertConfig.copy(vfrMaxWindKt = windKt)) }
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }

          Text(
            text = "Контролируемые аэродромы VFR:",
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
          val vfrCandidates = remember(favoriteIcaos) {
            (favoriteIcaos + AirportCatalog.presets.map { it.icao }).distinct().take(12)
          }
          val activeMonitored = alertConfig.resolvedVfrMonitoredIcaos(favoriteIcaos)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "Все избранные",
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = if (alertConfig.vfrMonitorAllFavorites) FontWeight.Bold else FontWeight.Normal,
              modifier = Modifier
                .testTag("vfr_monitor_all_chip")
                .clip(RoundedCornerShape(4.dp))
                .background(if (alertConfig.vfrMonitorAllFavorites) palette.buttonActiveBackground else palette.fieldBackground)
                .border(1.dp, if (alertConfig.vfrMonitorAllFavorites) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                .clickable { onSetVfrMonitorAllFavorites(!alertConfig.vfrMonitorAllFavorites) }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            )
            vfrCandidates.forEach { icao ->
              val isMonitored = icao in activeMonitored
              Text(
                text = icao,
                color = if (isMonitored) palette.metarAmber else palette.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isMonitored) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                  .testTag("vfr_airport_chip_$icao")
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (isMonitored) palette.buttonActiveBackground else palette.fieldBackground)
                  .border(1.dp, if (isMonitored) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
                  .clickable { onToggleVfrMonitoredAirport(icao) }
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }

          OutlinedButton(
            onClick = onCheckVfrNow,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("vfr_check_now_button"),
          ) {
            Text(tr("Проверить VFR минимумы сейчас", "Check VFR Minimums Now"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            enabled = favoriteIcaos.isNotEmpty() && !isCheckingFavorites,
            onClick = onCheckFavoritesNow,
            modifier = Modifier
              .weight(1f)
              .testTag("check_favorites_weather_button"),
          ) {
            Text(
              text = if (isCheckingFavorites) tr("Проверка...", "Checking...") else tr("Проверить избранные", "Check Favorites"),
              fontSize = 11.sp,
            )
          }
          if (alerts.isNotEmpty()) {
            OutlinedButton(
              onClick = onClearAlerts,
              modifier = Modifier.testTag("clear_alerts_button"),
            ) {
              Text(tr("Очистить", "Clear"), fontSize = 11.sp)
            }
          }
        }

        if (alerts.isEmpty()) {
          Text(
            text = tr(
              "Пока нет зафиксированных изменений погоды для избранных аэродромов.",
              "No weather change alerts recorded for favorite aerodromes yet.",
            ),
            color = palette.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp),
          )
        } else {
          alerts.forEach { alert ->
            val borderColor = when (alert.severity) {
              WeatherAlertSeverity.CRITICAL -> palette.tailwindNegative
              WeatherAlertSeverity.WARNING -> palette.metarAmber
              WeatherAlertSeverity.INFO -> palette.borderStrong
            }
            Column(
              verticalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("alert_item_${alert.id}")
                .clip(RoundedCornerShape(4.dp))
                .background(palette.secondaryFieldBackground)
                .border(1.dp, borderColor, RoundedCornerShape(4.dp))
                .clickable {
                  onOpenAlertStation(alert.icao)
                  onDismiss()
                }
                .padding(8.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "${alert.icao} (${alert.airportName}) · ${alert.severity.label}",
                  color = borderColor,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${alert.observationTimeUtc} (${alert.timestampLocal})",
                  color = palette.textMuted,
                  fontSize = 10.sp,
                )
              }
              Text(
                text = alert.summary,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = alert.rawMetar,
                color = palette.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      if (alerts.any { !it.isRead }) {
        TextButton(
          onClick = {
            onMarkAllRead()
            onDismiss()
          },
          modifier = Modifier.testTag("mark_alerts_read_button"),
        ) {
          Text(tr("Прочитано", "Mark Read"))
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(tr("Закрыть", "Close"))
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalCalculatorDialog(
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var activeCategory by remember { mutableStateOf(0) } // 0: Length, 1: Speed, 2: Pressure, 3: Angle
  var inputValue by remember { mutableStateOf("100") }
  
  // Length state
  var lenFrom by remember { mutableStateOf(UnitConverter.LengthUnit.METERS) }
  var lenTo by remember { mutableStateOf(UnitConverter.LengthUnit.FEET) }

  // Speed state
  var spdFrom by remember { mutableStateOf(UnitConverter.SpeedCalcUnit.KNOTS) }
  var spdTo by remember { mutableStateOf(UnitConverter.SpeedCalcUnit.MPS) }

  // Pressure state
  var prsFrom by remember { mutableStateOf(UnitConverter.PressureCalcUnit.HPA) }
  var prsTo by remember { mutableStateOf(UnitConverter.PressureCalcUnit.INHG) }

  // Angle state
  var angFrom by remember { mutableStateOf(UnitConverter.AngleUnit.DEGREES) }
  var angTo by remember { mutableStateOf(UnitConverter.AngleUnit.RADIANS) }

  val numVal = inputValue.replace(',', '.').toDoubleOrNull() ?: 0.0

  val convertedResult = when (activeCategory) {
    0 -> UnitConverter.convertLength(numVal, lenFrom, lenTo)
    1 -> UnitConverter.convertSpeedAdvanced(numVal, spdFrom, spdTo)
    2 -> UnitConverter.convertPressureCalc(numVal, prsFrom, prsTo)
    else -> UnitConverter.convertAngle(numVal, angFrom, angTo)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = tr("Универсальный калькулятор-конвертер", "Universal Unit Calculator", "Ähli taraplaýyn öwrüji kalkulýator"),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 440.dp)
          .verticalScroll(rememberScrollState())
          .testTag("universal_calculator_dialog"),
      ) {
        // Category tabs
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          val catNames = listOf(
            tr("Дистанция", "Length", "Uzaklyk"),
            tr("Скорость", "Speed", "Tizlik"),
            tr("Давление", "Pressure", "Basyş"),
            tr("Угол / Градус", "Angle", "Gradus"),
          )
          catNames.forEachIndexed { idx, name ->
            val isSel = activeCategory == idx
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .testTag("calc_cat_$idx")
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSel) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  width = if (isSel) 1.5.dp else 1.dp,
                  color = if (isSel) palette.accentCyan else palette.border,
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable { activeCategory = idx }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
              Text(
                text = name,
                color = if (isSel) palette.textPrimary else palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // From / To Unit Pickers
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(tr("Из единицы:", "From unit:"), color = palette.textSecondary, fontSize = 10.5.sp)
            Spacer(modifier = Modifier.height(2.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              when (activeCategory) {
                0 -> UnitConverter.LengthUnit.entries.forEach { u ->
                  val sel = u == lenFrom
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { lenFrom = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                1 -> UnitConverter.SpeedCalcUnit.entries.forEach { u ->
                  val sel = u == spdFrom
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { spdFrom = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                2 -> UnitConverter.PressureCalcUnit.entries.forEach { u ->
                  val sel = u == prsFrom
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { prsFrom = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                else -> UnitConverter.AngleUnit.entries.forEach { u ->
                  val sel = u == angFrom
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { angFrom = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(tr("В единицу:", "To unit:"), color = palette.textSecondary, fontSize = 10.5.sp)
            Spacer(modifier = Modifier.height(2.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              when (activeCategory) {
                0 -> UnitConverter.LengthUnit.entries.forEach { u ->
                  val sel = u == lenTo
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { lenTo = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                1 -> UnitConverter.SpeedCalcUnit.entries.forEach { u ->
                  val sel = u == spdTo
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { spdTo = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                2 -> UnitConverter.PressureCalcUnit.entries.forEach { u ->
                  val sel = u == prsTo
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { prsTo = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
                else -> UnitConverter.AngleUnit.entries.forEach { u ->
                  val sel = u == angTo
                  Text(
                    text = u.localizedLabel(lang),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (sel) palette.buttonActiveBackground else palette.fieldBackground)
                      .border(1.dp, if (sel) palette.borderStrong else palette.border, RoundedCornerShape(3.dp))
                      .clickable { angTo = u }
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Input & Output display
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.secondaryFieldBackground, RoundedCornerShape(6.dp))
              .border(1.dp, palette.border, RoundedCornerShape(6.dp))
              .padding(8.dp),
          ) {
            Text(tr("Значение:", "Input:"), color = palette.textSecondary, fontSize = 10.sp)
            Text(
              text = inputValue.ifEmpty { "0" },
              color = palette.textPrimary,
              fontSize = 18.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .background(palette.buttonActiveBackground, RoundedCornerShape(6.dp))
              .border(1.5.dp, palette.accentCyan, RoundedCornerShape(6.dp))
              .padding(8.dp),
          ) {
            Text(tr("Результат:", "Result:"), color = palette.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(
              text = String.format(Locale.US, "%.4f", convertedResult).trimEnd('0').trimEnd('.'),
              color = palette.textPrimary,
              fontSize = 18.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Calculator Keypad
        CalculatorKeypad(
          onKeyPress = { key ->
            inputValue = UnitConverter.applyCalculatorKey(
              current = inputValue,
              key = key,
              allowNegative = activeCategory == 2 || activeCategory == 3,
            )
          },
          tagPrefix = "univ_calc",
          allowNegative = activeCategory == 2 || activeCategory == 3,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("univ_calc_close_button"),
      ) {
        Text(tr("Готово", "Done"))
      }
    },
  )
}


