package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AirportCatalog
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RouteLegAnalysis
import com.example.domain.RouteVerdict
import com.example.domain.RouteWeatherAnalyzer
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RouteWeatherCard(
  currentStation: AirportStation,
  currentWeather: DecodedWeather,
  weatherByIcao: Map<String, DecodedWeather>,
  favoriteIcaos: List<String>,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  isFetchingRoute: Boolean,
  onFetchRoute: (depIcao: String, destIcao: String, altIcao: String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current

  var depInput by remember(currentStation.icao) { mutableStateOf(currentStation.icao) }
  var destInput by remember(currentStation.icao) {
    mutableStateOf(if (currentStation.icao == "UTAA") "UTAM" else "UTAA")
  }
  var altInput by remember(currentStation.icao) {
    mutableStateOf(if (currentStation.icao == "UTAK" || destInput == "UTAK") "UTAV" else "UTAK")
  }
  var cruiseKt by remember { mutableIntStateOf(450) }

  val depCode = depInput.trim().uppercase(Locale.US).take(4)
  val destCode = destInput.trim().uppercase(Locale.US).take(4)
  val altCode = altInput.trim().uppercase(Locale.US).take(4).takeIf { it.length == 4 }

  val depStation = remember(depCode) {
    if (depCode.length == 4) AirportCatalog.findOrDefault(depCode) else currentStation
  }
  val destStation = remember(destCode) {
    if (destCode.length == 4) AirportCatalog.findOrDefault(destCode) else AirportCatalog.findOrDefault("UTAA")
  }
  val altStation = remember(altCode) {
    altCode?.let { AirportCatalog.findOrDefault(it) }
  }

  val depWx = if (depStation.icao == currentStation.icao) currentWeather else weatherByIcao[depStation.icao]
  val destWx = if (destStation.icao == currentStation.icao) currentWeather else weatherByIcao[destStation.icao]
  val altWx = altStation?.let { if (it.icao == currentStation.icao) currentWeather else weatherByIcao[it.icao] }

  val report = remember(
    depStation, depWx, destStation, destWx, altStation, altWx, cruiseKt, alertConfig, lang,
  ) {
    RouteWeatherAnalyzer.analyze(
      depStation = depStation,
      depWeather = depWx,
      destStation = destStation,
      destWeather = destWx,
      altStation = altStation,
      altWeather = altWx,
      cruiseSpeedKt = cruiseKt,
      alertConfig = alertConfig,
      language = lang,
    )
  }

  val verdictColor = when (report.verdict) {
    RouteVerdict.GO -> palette.headwindPositive
    RouteVerdict.CAUTION -> palette.metarAmber
    RouteVerdict.NO_GO -> palette.tailwindNegative
  }
  val verdictLabel = when (report.verdict) {
    RouteVerdict.GO -> LocalizationManager.pick(lang, "GO · МАРШРУТ ОТКРЫТ", "GO · ROUTE CLEAR", "GO · UGUR AÇYK")
    RouteVerdict.CAUTION -> LocalizationManager.pick(lang, "CAUTION · ВНИМАНИЕ", "CAUTION · ADVERSE", "CAUTION · ÜNS BERIŇ")
    RouteVerdict.NO_GO -> LocalizationManager.pick(lang, "NO-GO · ОГРАНИЧЕНИЯ", "NO-GO · LIMIT EXCEEDED", "NO-GO · ÇÄKLENDIRILEN")
  }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = BorderStroke(1.dp, palette.border),
    modifier = modifier
      .fillMaxWidth()
      .testTag("route_weather_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      // Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(palette.accentCyan.copy(alpha = 0.14f)),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.AltRoute,
              contentDescription = null,
              tint = palette.accentCyan,
              modifier = Modifier.size(19.dp),
            )
          }
          Column {
            Text(
              text = LocalizationManager.pick(
                lang,
                "Маршрутная погода (Коридор)",
                "Route Weather & Enroute Corridor",
                "Uçuş ugry boýunça howa (Geçelge)",
              ),
              color = palette.textPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${depStation.icao} → ${destStation.icao}${altStation?.let { " (ALT ${it.icao})" }.orEmpty()}",
              color = palette.textSecondary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
          }
        }

        FilledTonalButton(
          onClick = { onFetchRoute(depStation.icao, destStation.icao, altStation?.icao) },
          enabled = !isFetchingRoute && depStation.icao.length == 4 && destStation.icao.length == 4,
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = palette.accentCyan.copy(alpha = 0.16f),
            contentColor = palette.accentCyan,
          ),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("route_fetch_button"),
        ) {
          if (isFetchingRoute) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = palette.accentCyan)
          } else {
            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
          }
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = LocalizationManager.pick(lang, "Запросить", "Fetch Route", "Ugry al"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      // Route Airport Inputs (DEP ⇄ DEST + ALT)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedTextField(
          value = depInput,
          onValueChange = { raw -> depInput = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(4) },
          label = { Text(LocalizationManager.pick(lang, "Вылет", "DEP", "Uçuş"), fontSize = 11.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          modifier = Modifier.weight(1f).testTag("route_dep_input"),
        )

        IconButton(
          onClick = {
            val prevDep = depInput
            depInput = destInput
            destInput = prevDep
          },
          modifier = Modifier.size(40.dp).testTag("route_swap_button"),
        ) {
          Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap", tint = palette.metarAmber)
        }

        OutlinedTextField(
          value = destInput,
          onValueChange = { raw -> destInput = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(4) },
          label = { Text(LocalizationManager.pick(lang, "Прилёт", "DEST", "Barmaly"), fontSize = 11.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          modifier = Modifier.weight(1f).testTag("route_dest_input"),
        )

        OutlinedTextField(
          value = altInput,
          onValueChange = { raw -> altInput = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(4) },
          label = { Text(LocalizationManager.pick(lang, "Зап.", "ALT", "Ätiýaç"), fontSize = 11.sp) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          modifier = Modifier.weight(0.9f).testTag("route_alt_input"),
        )
      }

      // Quick Destination Presets + Cruise Speed
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        val quickIcaos = (listOf("UTAA", "UTAM", "UTAK", "UTAT", "UTAV", "OMDB", "LTFM", "UUDD") + favoriteIcaos)
          .distinct()
          .filter { !it.equals(depStation.icao, ignoreCase = true) }
          .take(7)
        Text(
          text = LocalizationManager.pick(lang, "Пункт:", "To:", "Ugur:"),
          fontSize = 11.sp,
          color = palette.textSecondary,
        )
        quickIcaos.forEach { code ->
          FilterChip(
            selected = destStation.icao.equals(code, ignoreCase = true),
            onClick = { destInput = code },
            label = { Text(code, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
            modifier = Modifier.height(30.dp),
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        listOf(140, 250, 450).forEach { tas ->
          FilterChip(
            selected = cruiseKt == tas,
            onClick = { cruiseKt = tas },
            label = { Text("${tas}kt", fontSize = 10.5.sp, fontFamily = FontFamily.Monospace) },
            modifier = Modifier.height(30.dp),
          )
        }
      }

      // Visual Enroute Corridor Profile Diagram
      RouteCorridorProfileCanvas(
        dep = report.departure,
        dest = report.destination,
        alt = report.alternate,
        distanceNm = report.distanceNm,
        courseDeg = report.trueCourseDeg,
        eteMinutes = report.estimatedFlightMinutes,
        palette = palette,
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(palette.fieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
      )

      // Route Telemetry Strip + Verdict
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val windCompDisp = UnitConverter.convertWindFromKnots(kotlin.math.abs(report.enrouteWindComponentKt), windUnit).roundToInt()
        val windSign = if (report.enrouteWindComponentKt >= 0) "+" else "-"
        val eteH = report.estimatedFlightMinutes / 60
        val eteM = report.estimatedFlightMinutes % 60
        val eteStr = if (eteH > 0) "${eteH}h ${String.format(Locale.US, "%02d", eteM)}m" else "${eteM}m"

        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.secondaryFieldBackground)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Text(
            text = "${String.format(Locale.US, "%.0f", report.distanceNm)} NM (${String.format(Locale.US, "%.0f", report.distanceKm)} km) · ${String.format(Locale.US, "%03d°", report.trueCourseDeg)}",
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "ETE $eteStr · GS ${report.groundSpeedKt} kt · ${LocalizationManager.pick(lang, "Попут./встр.", "Wind comp.", "Şemal")} $windSign$windCompDisp ${windUnit.localizedLabel(lang)}",
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(verdictColor.copy(alpha = 0.14f))
            .border(1.dp, verdictColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("route_verdict_badge"),
        ) {
          Icon(
            imageVector = if (report.verdict == RouteVerdict.GO) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = verdictColor,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = verdictLabel,
            color = verdictColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }

      // Side-by-side Leg Cards
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        listOfNotNull(report.departure, report.destination, report.alternate).forEach { leg ->
          RouteLegSummaryTile(
            leg = leg,
            windUnit = windUnit,
            lang = lang,
            palette = palette,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Advisories
      Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(palette.fieldBackground)
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        report.advisoryNotes.forEach { note ->
          Text(
            text = "• $note",
            color = palette.textSecondary,
            fontSize = 11.sp,
            lineHeight = 15.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun RouteLegSummaryTile(
  leg: RouteLegAnalysis,
  windUnit: WindSpeedUnit,
  lang: AppLanguage,
  palette: com.example.ui.theme.MeteoPalette,
  modifier: Modifier = Modifier,
) {
  val catColor = when (leg.category) {
    FlightCategory.VFR -> palette.headwindPositive
    FlightCategory.MVFR -> palette.metarAmber
    FlightCategory.IFR -> palette.tailwindNegative
    FlightCategory.UNKNOWN -> palette.textMuted
  }
  val w = leg.weather
  val windLine = when {
    w == null || w.observationTimeUtc == "--:--Z" -> "--"
    w.wind.isCalm -> LocalizationManager.pick(lang, "Штиль", "Calm", "Asuda")
    else -> {
      val dir = w.wind.directionDeg?.let { String.format(Locale.US, "%03d°", it) } ?: "VRB"
      val spd = UnitConverter.formatWindSpeedValue(w.wind.speedKt, windUnit)
      "$dir $spd${windUnit.localizedLabel(lang)}"
    }
  }
  val visLine = when {
    w == null || w.observationTimeUtc == "--:--Z" -> LocalizationManager.pick(lang, "Нет METAR", "No METAR", "METAR ýok")
    w.isCavok -> "CAVOK"
    w.visibilityMeters != null -> "${w.visibilityMeters}m"
    else -> "--"
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(palette.fieldBackground)
      .border(1.dp, catColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
      .padding(8.dp),
  ) {
    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = leg.role,
        color = palette.textMuted,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = leg.category.code,
        color = catColor,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.ExtraBold,
      )
    }
    Text(
      text = "${leg.station.icao} · ${leg.bestRunwayLabel}",
      color = palette.textPrimary,
      fontSize = 12.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
    )
    Text(
      text = "$windLine · $visLine",
      color = palette.textSecondary,
      fontSize = 10.sp,
      fontFamily = FontFamily.Monospace,
      maxLines = 1,
    )
    Text(
      text = w?.qnhHpa?.let { "QNH $it" } ?: "--",
      color = palette.metarAmber,
      fontSize = 10.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun RouteCorridorProfileCanvas(
  dep: RouteLegAnalysis,
  dest: RouteLegAnalysis,
  alt: RouteLegAnalysis?,
  distanceNm: Double,
  courseDeg: Int,
  eteMinutes: Int,
  palette: com.example.ui.theme.MeteoPalette,
  modifier: Modifier = Modifier,
) {
  val textMeasurer = rememberTextMeasurer()

  fun catColor(c: FlightCategory): Color = when (c) {
    FlightCategory.VFR -> palette.headwindPositive
    FlightCategory.MVFR -> palette.metarAmber
    FlightCategory.IFR -> palette.tailwindNegative
    FlightCategory.UNKNOWN -> palette.textMuted
  }

  Canvas(modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
    val yLine = size.height * 0.45f
    val depX = 24.dp.toPx()
    val destX = if (alt != null) size.width * 0.66f else size.width - 24.dp.toPx()
    val altX = size.width - 24.dp.toPx()

    // Main airway line
    drawLine(
      color = palette.accentCyan,
      start = Offset(depX, yLine),
      end = Offset(destX, yLine),
      strokeWidth = 3.dp.toPx(),
      cap = StrokeCap.Round,
    )
    if (alt != null) {
      drawLine(
        color = palette.metarAmber.copy(alpha = 0.75f),
        start = Offset(destX, yLine),
        end = Offset(altX, yLine),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
      )
    }

    // Midpoint cruise callout
    val midTxt = "${String.format(Locale.US, "%03d°", courseDeg)} · ${String.format(Locale.US, "%.0f", distanceNm)} NM · ${eteMinutes}m"
    val midM = textMeasurer.measure(
      midTxt,
      TextStyle(color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
    )
    drawText(
      midM,
      topLeft = Offset(((depX + destX) / 2f) - midM.size.width / 2f, yLine - midM.size.height - 8.dp.toPx()),
    )

    // Airport nodes
    val nodes = listOfNotNull(
      Triple(depX, dep.station.icao, catColor(dep.category)),
      Triple(destX, dest.station.icao, catColor(dest.category)),
      alt?.let { Triple(altX, it.station.icao, catColor(it.category)) },
    )
    nodes.forEach { (nx, icao, col) ->
      drawCircle(color = palette.panelSurface, radius = 9.dp.toPx(), center = Offset(nx, yLine))
      drawCircle(color = col, radius = 6.5.dp.toPx(), center = Offset(nx, yLine))
      val m = textMeasurer.measure(
        icao,
        TextStyle(color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace),
      )
      drawText(m, topLeft = Offset((nx - m.size.width / 2f).coerceIn(0f, size.width - m.size.width), yLine + 12.dp.toPx()))
    }
  }
}
