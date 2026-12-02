package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.AviationWeatherParser
import com.example.domain.LocalizationManager
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.CockpitThemeMode
import com.example.model.RunwayCalculation
import com.example.model.WeatherAlertConfig
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * D3-powered interactive wind vector & crosswind compass rose visualization card
 * with a crisp Jetpack Compose Canvas fallback for offline/headless rendering.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun D3WindCompassRoseCard(
  station: AirportStation,
  primaryCalc: RunwayCalculation,
  reciprocalCalc: RunwayCalculation,
  wind: WindData,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  themeMode: CockpitThemeMode,
  onToggleWindUnit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current

  val components = remember(primaryCalc.designator, primaryCalc.headingDeg, wind) {
    AviationWeatherParser.calculateRunwayComponents(
      designator = primaryCalc.designator,
      runwayHeadingDeg = primaryCalc.headingDeg,
      wind = wind,
      frictionCoeff = primaryCalc.frictionCoeff,
      rvrMeters = primaryCalc.rvrMeters,
    )
  }
  val signedHeadwindKt = components.headwindKt
  val isTailwind = signedHeadwindKt < -0.049
  val gustCrosswindKt = if (wind.gustKt != null && wind.speedKt > 0) {
    components.crosswindKt * (wind.gustKt.toDouble() / wind.speedKt.toDouble())
  } else {
    null
  }
  val signedCrosswindKt = if (!wind.isCalm && !wind.isVariable && wind.directionDeg != null) {
    wind.speedKt * sin((wind.directionDeg - primaryCalc.headingDeg) * PI / 180.0)
  } else {
    0.0
  }
  val limitKt = if (alertConfig.crosswindWarningEnabled) alertConfig.maxCrosswindKt else null
  val activeCrossKt = gustCrosswindKt ?: components.crosswindKt
  val crosswindExceeded = limitKt != null && activeCrossKt > limitKt + 0.05

  val speedDisp = UnitConverter.formatWindSpeedValue(wind.speedKt, windUnit)
  val gustDisp = wind.gustKt?.let { UnitConverter.formatWindSpeedValue(it, windUnit) }
  val unitLabel = windUnit.localizedLabel(lang)
  val headDisp = UnitConverter.convertWindFromKnots(abs(signedHeadwindKt), windUnit)
  val crossDisp = UnitConverter.convertWindFromKnots(components.crosswindKt, windUnit)
  val limitDisp = limitKt?.let { UnitConverter.convertWindFromKnots(it.toDouble(), windUnit) }

  val sideText = when {
    wind.isCalm -> ""
    wind.isVariable -> "(VRB)"
    signedCrosswindKt > 0.35 -> tr("справа", "right", "sagdan")
    signedCrosswindKt < -0.35 -> tr("слева", "left", "çepden")
    else -> tr("по оси", "axis", "ok boýunça")
  }

  val d3PayloadJson = remember(
    station.icao,
    primaryCalc.designator,
    reciprocalCalc.designator,
    primaryCalc.headingDeg,
    wind,
    windUnit,
    limitKt,
    themeMode,
    lang,
  ) {
    JSONObject().apply {
      put("icao", station.icao)
      put("runwayDesignator", primaryCalc.designator)
      put("reciprocalDesignator", reciprocalCalc.designator)
      put("runwayHeadingDeg", primaryCalc.headingDeg)
      if (wind.directionDeg != null) put("windDirDeg", wind.directionDeg) else put("windDirDeg", JSONObject.NULL)
      put("isCalm", wind.isCalm)
      put("isVariable", wind.isVariable)
      if (wind.variableFromDeg != null) put("variableFromDeg", wind.variableFromDeg) else put("variableFromDeg", JSONObject.NULL)
      if (wind.variableToDeg != null) put("variableToDeg", wind.variableToDeg) else put("variableToDeg", JSONObject.NULL)
      put("speedKt", wind.speedKt)
      if (wind.gustKt != null) put("gustKt", wind.gustKt) else put("gustKt", JSONObject.NULL)
      put("speedDisplay", speedDisp)
      if (gustDisp != null) put("gustDisplay", gustDisp) else put("gustDisplay", JSONObject.NULL)
      put("unitLabel", unitLabel)
      put("headwindDisplay", String.format(Locale.US, "%.1f", headDisp))
      put("isTailwind", isTailwind)
      put("crosswindDisplay", String.format(Locale.US, "%.1f", crossDisp))
      put("crosswindSide", sideText)
      put("crosswindExceeded", crosswindExceeded)
      if (limitKt != null) put("maxCrosswindKt", limitKt) else put("maxCrosswindKt", JSONObject.NULL)
      put("themeMode", themeMode.name)
      put(
        "labels",
        JSONObject().apply {
          put("wind", LocalizationManager.pick(lang, "Ветер", "Wind", "Şemal"))
          put("headwind", LocalizationManager.pick(lang, "Встречный", "Headwind", "Öň şemal"))
          put("tailwind", LocalizationManager.pick(lang, "Попутный", "Tailwind", "Arka şemal"))
          put("crosswind", LocalizationManager.pick(lang, "Боковой", "Crosswind", "Gapdal şemal"))
          put("calm", LocalizationManager.pick(lang, "Штиль", "Calm", "Asuda"))
          put("exceeded", LocalizationManager.pick(lang, "ПРЕВЫШЕНИЕ ЛИМИТА", "LIMIT EXCEEDED", "ÇÄKDEN GEÇDI"))
          put("safe", LocalizationManager.pick(lang, "В пределах нормы", "Within limits", "Kadaly çäklerde"))
        },
      )
    }.toString()
  }

  var pageLoaded by remember { mutableStateOf(false) }
  var webViewInitFailed by remember { mutableStateOf(false) }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("d3_wind_compass_card")
      .background(palette.panelSurface, RoundedCornerShape(4.dp))
      .border(1.dp, if (crosswindExceeded) palette.tailwindNegative else palette.border, RoundedCornerShape(4.dp))
      .padding(10.dp),
  ) {
    // Header Row
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Filled.Explore,
          contentDescription = tr("Роза ветров D3", "D3 wind vector compass", "D3 şemal kompasy"),
          tint = palette.metarAmber,
          modifier = Modifier.size(16.dp),
        )
        Column {
          Text(
            text = tr(
              "D3 РОЗА ВЕТРОВ И БОКОВАЯ СОСТАВЛЯЮЩАЯ",
              "D3 WIND VECTOR & CROSSWIND ROSE",
              "D3 ŞEMAL WEKTORY WE GAPDAL KOMPAS",
            ),
            color = palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          val windDesc = when {
            wind.isCalm -> tr("Штиль", "Calm", "Asuda")
            wind.isVariable -> "VRB $speedDisp $unitLabel"
            wind.directionDeg != null -> "${String.format(Locale.US, "%03d°", wind.directionDeg)} · $speedDisp${if (gustDisp != null) "G$gustDisp" else ""} $unitLabel"
            else -> "--"
          }
          Text(
            text = "${tr("ВПП", "RWY", "UGZ")} ${primaryCalc.designator} (${String.format(Locale.US, "%03d°", primaryCalc.headingDeg)}) · $windDesc",
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .heightIn(min = 36.dp)
          .testTag("d3_wind_rose_unit_toggle")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.buttonBackground)
          .border(1.dp, palette.border, RoundedCornerShape(4.dp))
          .clickable(onClick = onToggleWindUnit)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Text(
          text = unitLabel,
          color = palette.metarAmber,
          fontSize = 11.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // D3 WebView + Compose Canvas Fallback
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(230.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(palette.fieldBackground)
        .border(1.dp, palette.border, RoundedCornerShape(4.dp))
        .testTag("d3_wind_rose_webview_container"),
    ) {
      if (!webViewInitFailed) {
        AndroidView(
          factory = { ctx ->
            runCatching {
              WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.domStorageEnabled = true
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                  override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                    val quoted = JSONObject.quote(d3PayloadJson)
                    view?.evaluateJavascript("window.renderWindRose($quoted)", null)
                  }
                }
                loadUrl("file:///android_asset/d3_wind_rose.html")
              }
            }.getOrElse {
              webViewInitFailed = true
              android.view.View(ctx)
            }
          },
          update = { view ->
            if (view is WebView && pageLoaded) {
              val quoted = JSONObject.quote(d3PayloadJson)
              runCatching {
                view.evaluateJavascript("window.renderWindRose($quoted)", null)
              }
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }

      if (webViewInitFailed || !pageLoaded) {
        NativeWindRoseFallbackCanvas(
          runwayHeadingDeg = primaryCalc.headingDeg,
          wind = wind,
          maxCrosswindKt = limitKt,
          crosswindExceeded = crosswindExceeded,
          modifier = Modifier
            .fillMaxSize()
            .testTag("d3_wind_rose_canvas_fallback"),
        )
      }
    }

    // Component KPI Readout Row
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      val longColor = if (isTailwind) palette.tailwindNegative else palette.headwindPositive
      Column(
        modifier = Modifier
          .weight(1f)
          .semantics(mergeDescendants = true) {}
          .testTag("d3_wind_headwind_kpi")
          .background(palette.fieldBackground, RoundedCornerShape(4.dp))
          .border(1.dp, palette.border, RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Text(
          text = if (isTailwind) tr("Попутный", "Tailwind", "Arka şemal") else tr("Встречный", "Headwind", "Öň şemal"),
          color = palette.textSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "${String.format(Locale.US, "%.1f", headDisp)} $unitLabel",
          color = longColor,
          fontSize = 13.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
      }

      val xwColor = if (crosswindExceeded) palette.tailwindNegative else Color(0xFF0284C7)
      Column(
        modifier = Modifier
          .weight(1f)
          .semantics(mergeDescendants = true) {}
          .testTag("d3_wind_crosswind_kpi")
          .background(
            if (crosswindExceeded) palette.tailwindNegative.copy(alpha = 0.12f) else palette.fieldBackground,
            RoundedCornerShape(4.dp),
          )
          .border(1.dp, if (crosswindExceeded) palette.tailwindNegative else palette.border, RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        Text(
          text = "${tr("Боковой", "Crosswind", "Gapdal")} ${if (sideText.isNotBlank()) "($sideText)" else ""}",
          color = palette.textSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (crosswindExceeded) {
            Icon(
              imageVector = Icons.Filled.Warning,
              contentDescription = tr("Превышение бокового ветра", "Crosswind exceeded", "Gapdal şemal çäkden geçdi"),
              tint = palette.tailwindNegative,
              modifier = Modifier.size(13.dp),
            )
          }
          Text(
            text = buildString {
              append(String.format(Locale.US, "%.1f %s", crossDisp, unitLabel))
              if (limitDisp != null) {
                append(String.format(Locale.US, " / %.0f", limitDisp))
              }
            },
            color = xwColor,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }
  }
}

@Composable
private fun NativeWindRoseFallbackCanvas(
  runwayHeadingDeg: Int,
  wind: WindData,
  maxCrosswindKt: Int?,
  crosswindExceeded: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Canvas(modifier = modifier.padding(10.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = max(40f, min(size.width, size.height) * 0.43f)
    val maxScaleKt = max(25f, max((maxCrosswindKt ?: 20) * 1.4f, (wind.gustKt ?: wind.speedKt) * 1.2f))

    // Background compass circle
    drawCircle(
      color = palette.secondaryFieldBackground,
      radius = outerR,
      center = Offset(cx, cy),
    )
    drawCircle(
      color = palette.compassStroke,
      radius = outerR,
      center = Offset(cx, cy),
      style = Stroke(width = 2.5f),
    )
    drawCircle(
      color = palette.compassStroke.copy(alpha = 0.4f),
      radius = outerR * 0.6f,
      center = Offset(cx, cy),
      style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))),
    )

    // Ticks every 30 degrees
    for (deg in 0 until 360 step 30) {
      val rad = (deg - 90.0) * PI / 180.0
      val len = if (deg % 90 == 0) 12f else 7f
      drawLine(
        color = if (deg % 90 == 0) palette.metarAmber else palette.compassStroke,
        start = Offset(cx + (outerR - len) * cos(rad).toFloat(), cy + (outerR - len) * sin(rad).toFloat()),
        end = Offset(cx + outerR * cos(rad).toFloat(), cy + outerR * sin(rad).toFloat()),
        strokeWidth = if (deg % 90 == 0) 3f else 1.5f,
      )
    }

    // Runway strip rotated to runwayHeadingDeg
    rotate(degrees = runwayHeadingDeg.toFloat(), pivot = Offset(cx, cy)) {
      val rwyLen = outerR * 1.45f
      val rwyW = outerR * 0.18f
      drawRect(
        color = palette.runwayFill,
        topLeft = Offset(cx - rwyW / 2f, cy - rwyLen / 2f),
        size = Size(rwyW, rwyLen),
      )
      drawRect(
        color = palette.runwayStroke,
        topLeft = Offset(cx - rwyW / 2f, cy - rwyLen / 2f),
        size = Size(rwyW, rwyLen),
        style = Stroke(width = 2f),
      )
    }

    // Wind vector arrow
    if (!wind.isCalm && wind.directionDeg != null && wind.speedKt > 0) {
      val vecR = (wind.speedKt / maxScaleKt * outerR).coerceIn(outerR * 0.25f, outerR * 0.94f)
      val rad = (wind.directionDeg - 90.0) * PI / 180.0
      val wx = cx + vecR * cos(rad).toFloat()
      val wy = cy + vecR * sin(rad).toFloat()

      drawLine(
        color = if (crosswindExceeded) palette.tailwindNegative else palette.windArrow,
        start = Offset(wx, wy),
        end = Offset(cx, cy),
        strokeWidth = 5f,
        cap = StrokeCap.Round,
      )
      drawCircle(
        color = if (crosswindExceeded) palette.tailwindNegative else palette.windArrow,
        radius = 8f,
        center = Offset(wx, wy),
      )

      val tipAngle = kotlin.math.atan2((cy - wy).toDouble(), (cx - wx).toDouble())
      val headLen = 16f
      val p = Path().apply {
        moveTo(cx, cy)
        lineTo(cx - headLen * cos(tipAngle - 0.42).toFloat(), cy - headLen * sin(tipAngle - 0.42).toFloat())
        lineTo(cx - headLen * cos(tipAngle + 0.42).toFloat(), cy - headLen * sin(tipAngle + 0.42).toFloat())
        close()
      }
      drawPath(p, color = if (crosswindExceeded) palette.tailwindNegative else palette.windArrow)
    }
  }
}
