package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AirportCatalog
import com.example.domain.AirportMapProjection
import com.example.domain.AviationPerformanceCalculator
import com.example.domain.AviationWeatherParser
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.VisibilityUnit
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale

private data class ComparisonEntry(
  val station: AirportStation,
  val weather: DecodedWeather?,
  val isPrimary: Boolean,
)

@Composable
fun MultiAirportComparisonScreen(
  currentStation: AirportStation,
  currentWeather: DecodedWeather,
  favoriteIcaos: List<String>,
  mapWeatherByIcao: Map<String, DecodedWeather>,
  windUnit: WindSpeedUnit,
  pressureUnit: PressureUnit,
  cloudAltitudeUnit: CloudAltitudeUnit,
  visibilityUnit: VisibilityUnit,
  alertConfig: WeatherAlertConfig,
  isRefreshing: Boolean,
  isFullscreen: Boolean,
  onBack: () -> Unit,
  onRefreshAirports: (List<String>) -> Unit,
  onFetchSingleAirport: (String) -> Unit,
  onOpenOnBoard: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  val comparedIcaos = remember(currentStation.icao, favoriteIcaos) {
    val initial = buildList {
      add(currentStation.icao)
      favoriteIcaos.forEach { fav ->
        val up = fav.trim().uppercase()
        if (up.length == 4 && up !in this) add(up)
      }
      listOf("UTAA", "UTAK", "UTAV", "UTAT", "UTAM").forEach { fallback ->
        if (size < 4 && fallback !in this) add(fallback)
      }
    }
    mutableStateListOf<String>().apply { addAll(initial.distinct()) }
  }
  if (!comparedIcaos.contains(currentStation.icao)) {
    comparedIcaos.add(0, currentStation.icao)
  }

  var addInput by remember { mutableStateOf("") }

  fun submitAddIcao(rawCode: String) {
    val clean = rawCode.trim().uppercase().filter { it.isLetter() }.take(4)
    if (clean.length == 4) {
      if (!comparedIcaos.contains(clean)) {
        comparedIcaos.add(clean)
      }
      onFetchSingleAirport(clean)
      addInput = ""
    }
  }

  val entries = remember(
    comparedIcaos.toList(),
    currentStation,
    currentWeather,
    mapWeatherByIcao,
  ) {
    comparedIcaos.map { code ->
      val isPrimary = code.equals(currentStation.icao, ignoreCase = true)
      val station = if (isPrimary) currentStation else AirportCatalog.findOrDefault(code)
      val wx = if (isPrimary) currentWeather else mapWeatherByIcao[code]
      ComparisonEntry(station = station, weather = wx, isPrimary = isPrimary)
    }
  }

  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier
      .fillMaxSize()
      .background(palette.bezelSurface)
      .then(safeModifier)
      .padding(horizontal = 10.dp, vertical = 8.dp)
      .testTag("multi_airport_comparison_screen"),
  ) {
    // Top Header
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(palette.panelSurface)
        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("comparison_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = pick("Назад", "Back", "Yza"),
            tint = palette.textPrimary,
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Filled.CompareArrows,
          contentDescription = null,
          tint = palette.accentCyan,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = pick(
              "Сравнение аэродромов (Основной / Запасные)",
              "Multi-Airport Side-by-Side Comparison",
              "Aerodromlary deňeşdirme tablosy (Esasy / Ätiýaçlyk)",
            ),
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = pick(
              "${entries.size} аэродромов · Основной: ${currentStation.icao} · Порог бок. ветра ${alertConfig.maxCrosswindKt} kt",
              "${entries.size} aerodromes · Primary: ${currentStation.icao} · XW limit ${alertConfig.maxCrosswindKt} kt",
              "${entries.size} aerodrom · Esasy: ${currentStation.icao} · Gapdal çäk ${alertConfig.maxCrosswindKt} kt",
            ),
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("comparison_refresh_all_button")
          .clip(RoundedCornerShape(6.dp))
          .background(palette.buttonActiveBackground)
          .border(1.dp, palette.accentCyan, RoundedCornerShape(6.dp))
          .clickable(enabled = !isRefreshing) { onRefreshAirports(comparedIcaos.toList()) }
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        if (isRefreshing) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = palette.accentCyan,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = pick("Обновить все аэродромы", "Refresh all aerodromes", "Ählisini täzele"),
            tint = palette.accentCyan,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = pick("Обновить все", "Refresh All", "Ählisini täzele"),
          color = palette.accentCyan,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Add Alternate ICAO & Preset Alternates Bar
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(palette.panelSurface)
        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        .padding(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedTextField(
          value = addInput,
          onValueChange = { raw ->
            addInput = raw.uppercase().filter { it.isLetter() }.take(4)
          },
          label = { Text(pick("Запасной ICAO (4 буквы)", "Alternate ICAO (4 letters)", "Ätiýaçlyk ICAO (4 harp)")) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            imeAction = ImeAction.Done,
          ),
          keyboardActions = KeyboardActions(onDone = { submitAddIcao(addInput) }),
          modifier = Modifier
            .weight(1f)
            .testTag("comparison_add_icao_input"),
        )
        Button(
          enabled = addInput.length == 4,
          onClick = { submitAddIcao(addInput) },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("comparison_add_icao_button"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(pick("Добавить", "Add", "Goş"), fontWeight = FontWeight.Bold)
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        Text(
          text = pick("Быстро:", "Quick:", "Çalt:"),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
        )
        listOf("UTAM", "UTAA", "UTAK", "UTAV", "UTAT", "UTAN", "OMDB", "UUDD").forEach { code ->
          val active = comparedIcaos.any { it.equals(code, ignoreCase = true) }
          FilterChip(
            selected = active,
            onClick = {
              if (active && !code.equals(currentStation.icao, ignoreCase = true) && comparedIcaos.size > 1) {
                comparedIcaos.removeAll { it.equals(code, ignoreCase = true) }
              } else {
                submitAddIcao(code)
              }
            },
            label = { Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
            modifier = Modifier
              .heightIn(min = 36.dp)
              .testTag("comparison_quick_chip_$code"),
          )
        }
      }
    }

    // Side-by-Side Comparison Matrix
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val labelColWidth = 148.dp
    val airportColWidth = 196.dp

    val rowsSpec = listOf(
      "cat" to pick("Категория", "Flight Cat", "Kategoriýa"),
      "obs" to pick("METAR UTC", "METAR UTC", "METAR UTC"),
      "wind" to pick("Ветер / Порыв", "Wind / Gust", "Şemal / Güýçl."),
      "rwy" to pick("ВПП / Бок. ветер", "Active RWY / XW", "UGZ / Gapdal"),
      "vis" to pick("Видимость / RVR", "Vis / RVR", "Görüş / RVR"),
      "ceil" to pick("ВНГО / База LCL", "Ceiling / LCL Base", "Araçäk / LCL"),
      "da" to pick("Выс. плотн. (DA)", "Density Alt (DA)", "Dykyzlyk (DA)"),
      "temp" to pick("T / Роса (ΔT)", "Temp / Dew Pt", "T / Çyglylyk"),
      "press" to pick("QNH / QFE", "QNH / QFE", "QNH / QFE"),
      "braking" to pick("SNOWTAM / Сцепл.", "SNOWTAM / RWYCC", "SNOWTAM / RWYCC"),
      "taf" to pick("Прогноз TAF", "TAF Summary", "TAF Çaklama"),
    )

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(palette.panelSurface)
        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        .verticalScroll(verticalScroll),
    ) {
      Column(
        modifier = Modifier.horizontalScroll(horizontalScroll),
      ) {
      // Header Row
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .background(palette.secondaryFieldBackground)
          .padding(vertical = 8.dp),
      ) {
        Text(
          text = pick("Параметр", "Parameter", "Görkeziji"),
          color = palette.textSecondary,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier
            .width(labelColWidth)
            .padding(horizontal = 10.dp),
        )
        entries.forEach { entry ->
          val roleTag = if (entry.isPrimary) pick("ОСН.", "MAIN", "ESASY") else pick("ЗАП.", "ALTN", "ÄTIÝ.")
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .width(airportColWidth)
              .padding(horizontal = 8.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = entry.station.icao,
                  color = if (entry.isPrimary) palette.metarAmber else palette.accentCyan,
                  fontSize = 14.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.ExtraBold,
                )
                Text(
                  text = roleTag,
                  color = if (entry.isPrimary) palette.metarAmber else palette.textMuted,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier
                    .background(palette.fieldBackground, RoundedCornerShape(4.dp))
                    .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
              Text(
                text = entry.station.localizedCity(lang),
                color = palette.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(4.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (entry.isPrimary) palette.buttonActiveBackground else palette.buttonBackground)
                  .border(1.dp, if (entry.isPrimary) palette.metarAmber else palette.accentCyan, RoundedCornerShape(5.dp))
                  .clickable { onOpenOnBoard(entry.station.icao) }
                  .testTag("comparison_open_${entry.station.icao}")
                  .padding(horizontal = 8.dp, vertical = 5.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.FlightLand,
                  contentDescription = null,
                  tint = if (entry.isPrimary) palette.metarAmber else palette.accentCyan,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (entry.isPrimary) pick("Активен", "Active", "Işjeň") else pick("На табло", "Open Board", "Tablo aç"),
                  color = palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
            if (!entry.isPrimary && entries.size > 1) {
              IconButton(
                onClick = { comparedIcaos.removeAll { it.equals(entry.station.icao, ignoreCase = true) } },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("comparison_remove_${entry.station.icao}"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = pick("Убрать ${entry.station.icao}", "Remove ${entry.station.icao}", "${entry.station.icao} aýyr"),
                  tint = palette.textMuted,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = palette.borderStrong)

      // Parameter Rows
      rowsSpec.forEachIndexed { idx, (key, rowLabel) ->
        val rowBg = if (idx % 2 == 0) palette.panelSurface else palette.fieldBackground.copy(alpha = 0.6f)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .background(rowBg)
            .padding(vertical = 7.dp),
        ) {
          Text(
            text = rowLabel,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
              .width(labelColWidth)
              .padding(horizontal = 10.dp),
          )
          entries.forEach { entry ->
            val wx = entry.weather
            Box(
              modifier = Modifier
                .width(airportColWidth)
                .padding(horizontal = 8.dp),
            ) {
              if (wx == null) {
                Text(
                  text = pick("Нет данных · нажмите Обновить", "No data · tap Refresh", "Maglumat ýok"),
                  color = palette.textMuted,
                  fontSize = 10.5.sp,
                )
              } else {
                when (key) {
                  "cat" -> {
                    val cat = AirportMapProjection.evaluateFlightCategory(wx!!)
                    val col = when (cat) {
                      FlightCategory.VFR -> palette.headwindPositive
                      FlightCategory.MVFR -> palette.metarAmber
                      FlightCategory.IFR -> palette.tailwindNegative
                      FlightCategory.UNKNOWN -> palette.textMuted
                    }
                    Text(
                      text = cat.localizedCode(lang),
                      color = col,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier
                        .background(col.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                        .border(1.dp, col, RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                  }
                  "obs" -> {
                    Text(
                      text = "${wx!!.observationTimeUtc} · ${wx.sourceLabel.take(18)}",
                      color = palette.textPrimary,
                      fontSize = 11.sp,
                      fontFamily = FontFamily.Monospace,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  "wind" -> {
                    val spd = UnitConverter.formatWindSpeedValue(wx!!.wind.speedKt, windUnit)
                    val gust = wx.wind.gustKt?.let { " G${UnitConverter.formatWindSpeedValue(it, windUnit)}" }.orEmpty()
                    val dirStr = when {
                      wx.wind.isCalm -> pick("Штиль", "Calm", "Ýelsiz")
                      wx.wind.isVariable -> "VRB $spd$gust"
                      else -> "${String.format(Locale.US, "%03d°", wx.wind.directionDeg ?: 0)} $spd$gust"
                    }
                    val unitLbl = windUnit.localizedLabel(lang)
                    val windAlert = alertConfig.tableAlertsEnabled &&
                      maxOf(wx.wind.speedKt, wx.wind.gustKt ?: wx.wind.speedKt) >= alertConfig.tableWindAlertKt
                    Text(
                      text = if (wx.wind.isCalm) dirStr else "$dirStr $unitLbl",
                      color = if (windAlert) palette.tailwindNegative else palette.textPrimary,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = if (windAlert) FontWeight.ExtraBold else FontWeight.SemiBold,
                    )
                  }
                  "rwy" -> {
                    val pair = entry.station.runways.first()
                    val c1 = AviationWeatherParser.calculateRunwayComponents(
                      pair.primaryDesignator,
                      pair.primaryHeadingDeg,
                      wx!!.wind,
                      wx.frictionCoeff,
                      wx.rvrPrimaryMeters,
                    )
                    val c2 = AviationWeatherParser.calculateRunwayComponents(
                      pair.reciprocalDesignator,
                      pair.reciprocalHeadingDeg,
                      wx.wind,
                      wx.frictionCoeff,
                      wx.rvrReciprocalMeters,
                    )
                    val best = if (c1.headwindKt >= c2.headwindKt) c1 else c2
                    val xwDisp = UnitConverter.convertWindFromKnots(best.crosswindKt, windUnit)
                    val xwBreach = alertConfig.isCrosswindExceeded(best.crosswindKt, null)
                    val uLbl = windUnit.localizedLabel(lang)
                    Text(
                      text = "${best.designator}: XW ${String.format(Locale.US, "%.1f", xwDisp)} $uLbl${if (xwBreach) " ⚠" else ""}",
                      color = if (xwBreach) palette.tailwindNegative else palette.headwindPositive,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = if (xwBreach) FontWeight.ExtraBold else FontWeight.Bold,
                    )
                  }
                  "vis" -> {
                    val (visV, visU) = UnitConverter.formatVisibility(wx!!.visibilityMeters, wx.isCavok, visibilityUnit)
                    val minRvr = listOfNotNull(wx.rvrPrimaryMeters, wx.rvrReciprocalMeters).minOrNull()
                    val rvrLow = alertConfig.snowtamAlertsEnabled && minRvr != null && minRvr <= alertConfig.rvrAlertMeters
                    val visLow = alertConfig.tableAlertsEnabled && wx.visibilityMeters != null && wx.visibilityMeters <= alertConfig.tableVisibilityAlertMeters
                    val rvrStr = minRvr?.let { " · RVR ${it}m" }.orEmpty()
                    Text(
                      text = "$visV $visU$rvrStr",
                      color = if (rvrLow || visLow) palette.tailwindNegative else palette.textPrimary,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = if (rvrLow || visLow) FontWeight.ExtraBold else FontWeight.Normal,
                    )
                  }
                  "ceil" -> {
                    val perf = AviationPerformanceCalculator.calculate(entry.station, wx!!)
                    val (cVal, cUnit) = UnitConverter.formatCeilingValueAndUnit(wx.ceilingMeters, wx.ceilingFeet, wx.isCavok, cloudAltitudeUnit)
                    val lclStr = perf.calculatedCloudBaseMeters?.let { m ->
                      if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) "${m}m" else "${perf.calculatedCloudBaseFeet}ft"
                    } ?: "--"
                    Text(
                      text = "$cVal $cUnit (LCL $lclStr)",
                      color = palette.textPrimary,
                      fontSize = 11.sp,
                      fontFamily = FontFamily.Monospace,
                    )
                  }
                  "da" -> {
                    val perf = AviationPerformanceCalculator.calculate(entry.station, wx!!)
                    val daText = perf.densityAltitudeFeet?.let { ft ->
                      if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
                        "${UnitConverter.feetToMeters(ft)}m ($ft ft)"
                      } else {
                        "$ft ft (${UnitConverter.feetToMeters(ft)}m)"
                      }
                    } ?: "--"
                    Text(
                      text = daText,
                      color = if (perf.highDensityAltitudeWarning) palette.metarAmber else palette.accentCyan,
                      fontSize = 11.sp,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                  "temp" -> {
                    val tStr = wx!!.temperatureC?.let { "$it°" } ?: "--"
                    val dpStr = wx.dewPointC?.let { "$it°" } ?: "--"
                    val sp = if (wx.temperatureC != null && wx.dewPointC != null) wx.temperatureC - wx.dewPointC else null
                    Text(
                      text = "$tStr / $dpStr${sp?.let { " (Δ$it°)" }.orEmpty()}",
                      color = if (sp != null && sp <= 2) palette.metarAmber else palette.textPrimary,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                    )
                  }
                  "press" -> {
                    val qnhText = when (pressureUnit) {
                      PressureUnit.HPA -> wx!!.qnhHpa?.let { "$it hPa" } ?: "--"
                      PressureUnit.INHG -> wx!!.qnhInHg?.let { String.format(Locale.US, "%.2f\"", it) } ?: "--"
                    }
                    val qfeText = wx.qfeMmHg?.let { "$it мм" } ?: "--"
                    Text(
                      text = "$qnhText · $qfeText",
                      color = palette.textPrimary,
                      fontSize = 11.5.sp,
                      fontFamily = FontFamily.Monospace,
                    )
                  }
                  "braking" -> {
                    val dispAlert = RunwayBrakingAnalyzer.evaluateDispatcherAlert(
                      weather = wx!!,
                      primaryRunwayDesignator = entry.station.runways.first().primaryDesignator,
                      alertConfig = alertConfig,
                      language = lang,
                    )
                    val col = if (dispAlert.isCritical) {
                      palette.tailwindNegative
                    } else if (dispAlert.isAlert) {
                      palette.metarAmber
                    } else {
                      palette.headwindPositive
                    }
                    Text(
                      text = dispAlert.brakingReport.primaryState.summaryLine(lang),
                      color = col,
                      fontSize = 10.5.sp,
                      fontWeight = if (dispAlert.isAlert) FontWeight.ExtraBold else FontWeight.SemiBold,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  "taf" -> {
                    Text(
                      text = wx!!.rawTaf.ifBlank { "--" },
                      color = palette.textSecondary,
                      fontSize = 10.sp,
                      fontFamily = FontFamily.Monospace,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
        HorizontalDivider(color = palette.border)
      }
      }
    }
  }
}
