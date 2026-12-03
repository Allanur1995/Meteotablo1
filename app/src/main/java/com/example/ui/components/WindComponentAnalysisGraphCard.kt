package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LocalizationManager
import com.example.domain.WindComponentAnalysisBuilder
import com.example.domain.WindComponentTrendPoint
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.DecodedWeather
import com.example.model.WeatherAlertConfig
import com.example.model.WeatherHistoryEntry
import com.example.model.WindSpeedUnit
import com.example.model.WindTrendSummary
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Recharts-inspired interactive dual-series Area/Line Wind Component Analysis Graph
 * visualizing Headwind/Tailwind and Crosswind trends (plus gust & limit overlays)
 * derived from station history and live METAR wind observations.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WindComponentAnalysisGraphCard(
  station: AirportStation,
  selectedRunwayPairIndex: Int,
  weather: DecodedWeather,
  windTrend: WindTrendSummary,
  weatherHistory24h: List<WeatherHistoryEntry>,
  windUnit: WindSpeedUnit,
  alertConfig: WeatherAlertConfig,
  onToggleWindUnit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val textMeasurer = rememberTextMeasurer()

  val pair = remember(station, selectedRunwayPairIndex) {
    station.runways.getOrElse(selectedRunwayPairIndex) { station.runways.first() }
  }
  var useReciprocal by remember(station.icao, selectedRunwayPairIndex) { mutableStateOf(false) }
  val activeDesignator = if (useReciprocal) pair.reciprocalDesignator else pair.primaryDesignator
  val activeHeading = if (useReciprocal) pair.reciprocalHeadingDeg else pair.primaryHeadingDeg

  val series = remember(
    station,
    activeDesignator,
    activeHeading,
    windTrend,
    weatherHistory24h,
    weather,
    windUnit,
    alertConfig,
  ) {
    WindComponentAnalysisBuilder.build(
      station = station,
      runwayDesignator = activeDesignator,
      runwayHeadingDeg = activeHeading,
      windTrend = windTrend,
      weatherHistory24h = weatherHistory24h,
      liveWeather = weather,
      windUnit = windUnit,
      alertConfig = alertConfig,
    )
  }

  var selectedIdx by remember(series.points.size, activeDesignator) { mutableStateOf<Int?>(null) }
  var canvasWidthPx by remember { mutableStateOf(0f) }

  val unitLbl = windUnit.localizedLabel(lang)
  val headwindColor = palette.headwindPositive
  val tailwindAlertColor = palette.tailwindNegative
  val crosswindColor = palette.metarAmber
  val gustColor = palette.accentCyan

  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("wind_component_analysis_graph_card")
      .clip(RoundedCornerShape(12.dp))
      .background(palette.panelSurface)
      .border(1.dp, palette.borderStrong, RoundedCornerShape(12.dp))
      .padding(12.dp),
  ) {
    // Header Row + Runway End Switcher + Unit Toggle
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
          imageVector = Icons.AutoMirrored.Filled.ShowChart,
          contentDescription = pick(
            "График анализа составляющих ветра",
            "Wind component analysis trend graph",
            "Şemal düzüjileriniň seljerme grafigi",
          ),
          tint = palette.accentCyan,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = pick(
              "График составляющих ветра",
              "Wind Component Analysis Graph",
              "Şemal düzüjileriniň seljerme grafigi",
            ),
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "${station.icao} · ${pick("ВПП", "RWY", "UGZ")} ${series.runwayDesignator} (${String.format(Locale.US, "%03d°", series.runwayHeadingDeg)}) · ${series.points.size} ${pick("набл.", "obs", "gözeg.")}",
            color = palette.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        listOf(false to pair.primaryDesignator, true to pair.reciprocalDesignator).forEach { (isRecip, lbl) ->
          val active = useReciprocal == isRecip
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .testTag("wind_graph_rwy_$lbl")
              .clip(RoundedCornerShape(6.dp))
              .background(if (active) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(1.dp, if (active) palette.accentCyan else palette.border, RoundedCornerShape(6.dp))
              .clickable { useReciprocal = isRecip }
              .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            Text(
              text = lbl,
              color = if (active) palette.accentCyan else palette.textPrimary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .testTag("wind_graph_unit_toggle")
            .clip(RoundedCornerShape(6.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onToggleWindUnit)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
          Text(
            text = unitLbl,
            color = palette.metarAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    // Legend & Summary KPI Pills
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      WindLegendChip(
        dotColor = if (series.latestHeadwindDisplay < -0.05) tailwindAlertColor else headwindColor,
        label = if (series.latestHeadwindDisplay < -0.05) {
          "${pick("Попутн.", "Tailwind", "Arka şemal")}: -${String.format(Locale.US, "%.1f", abs(series.latestHeadwindDisplay))} $unitLbl"
        } else {
          "${pick("Встреч.", "Headwind", "Garşy şemal")}: +${String.format(Locale.US, "%.1f", series.latestHeadwindDisplay)} $unitLbl"
        },
        paletteBorder = palette.border,
        paletteBg = palette.secondaryFieldBackground,
        textColor = palette.textPrimary,
      )
      WindLegendChip(
        dotColor = crosswindColor,
        label = "${pick("Боковой", "Crosswind", "Gapdal şemal")}: ${String.format(Locale.US, "%.1f", series.latestCrosswindDisplay)} $unitLbl",
        paletteBorder = palette.border,
        paletteBg = palette.secondaryFieldBackground,
        textColor = palette.textPrimary,
      )
      WindLegendChip(
        dotColor = gustColor,
        label = "${pick("Макс. бок.", "Peak XW", "Maks. gapdal")}: ${String.format(Locale.US, "%.1f", series.maxCrosswindDisplay)} $unitLbl",
        paletteBorder = palette.border,
        paletteBg = palette.secondaryFieldBackground,
        textColor = palette.textSecondary,
      )
      series.crosswindLimitDisplay?.let { lim ->
        val breached = series.crosswindLimitExceededCount > 0
        WindLegendChip(
          dotColor = if (breached) tailwindAlertColor else palette.textMuted,
          label = "${pick("Лимит", "Limit", "Çäk")}: ${String.format(Locale.US, "%.0f", lim)} $unitLbl",
          paletteBorder = if (breached) tailwindAlertColor else palette.border,
          paletteBg = if (breached) tailwindAlertColor.copy(alpha = 0.12f) else palette.secondaryFieldBackground,
          textColor = if (breached) tailwindAlertColor else palette.textSecondary,
        )
      }
    }

    if (series.points.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(150.dp)
          .background(palette.fieldBackground, RoundedCornerShape(8.dp))
          .border(1.dp, palette.border, RoundedCornerShape(8.dp))
          .padding(16.dp),
      ) {
        Text(
          text = pick(
            "Ожидание наблюдений METAR для построения графика составляющих ветра",
            "Awaiting METAR observations to plot headwind and crosswind trends",
            "Şemal düzüjileriniň grafigini gurmak üçin METAR maglumatlaryna garaşylýar",
          ),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
      }
    } else {
      val inspected = selectedIdx?.let { series.points.getOrNull(it) } ?: series.points.last()
      val inspectedIdx = (selectedIdx ?: (series.points.lastIndex)).coerceIn(0, series.points.lastIndex)

      // Tooltip Readout Bar (updates dynamically on touch/drag like Recharts Tooltip)
      InspectTooltipBanner(
        point = inspected,
        unitLbl = unitLbl,
        limitDisplay = series.crosswindLimitDisplay,
        lang = lang,
      )

      // Interactive Dual-Series Recharts-Style AreaChart Canvas
      val pts = series.points
      val yValues = buildList {
        add(0.0)
        pts.forEach { pt ->
          add(pt.headwindDisplay)
          add(pt.crosswindDisplay)
          pt.gustCrosswindDisplay?.let { add(it) }
        }
        series.crosswindLimitDisplay?.let { add(it) }
      }
      val rawMinY = yValues.minOrNull() ?: 0.0
      val rawMaxY = yValues.maxOrNull() ?: 20.0
      val minY = min(0.0, floor(rawMinY / 5.0) * 5.0 - 2.0)
      val maxY = max(10.0, ceil(rawMaxY / 5.0) * 5.0 + 2.0)
      val spanY = (maxY - minY).coerceAtLeast(5.0)

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(188.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(palette.fieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(8.dp))
          .testTag("wind_component_chart_canvas")
          .semantics {
            contentDescription = "${station.icao} ${series.runwayDesignator} headwind crosswind chart"
          }
          .onSizeChanged { canvasWidthPx = it.width.toFloat() }
          .pointerInput(pts.size) {
            detectTapGestures { offset ->
              selectedIdx = mapTapToPointIndex(offset.x, canvasWidthPx, pts.size)
            }
          }
          .pointerInput(pts.size) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              selectedIdx = mapTapToPointIndex(change.position.x, canvasWidthPx, pts.size)
            }
          },
      ) {
        val leftPad = 40.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(24f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(24f)

        fun yFor(value: Double): Float {
          val norm = ((value - minY) / spanY).toFloat().coerceIn(0f, 1f)
          return topPad + plotH * (1f - norm)
        }

        fun xFor(index: Int): Float {
          if (pts.size <= 1) return leftPad + plotW / 2f
          return leftPad + plotW * (index.toFloat() / (pts.size - 1).toFloat())
        }

        // Horizontal gridlines & Y ticks (4 intervals)
        val gridSteps = 4
        for (s in 0..gridSteps) {
          val v = minY + spanY * (s.toFloat() / gridSteps.toFloat())
          val y = yFor(v)
          drawLine(
            color = palette.border.copy(alpha = 0.55f),
            start = Offset(leftPad, y),
            end = Offset(leftPad + plotW, y),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f),
          )
          val lbl = v.roundToInt().toString()
          val m = textMeasurer.measure(
            text = lbl,
            style = TextStyle(color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace),
          )
          drawText(m, topLeft = Offset((leftPad - m.size.width - 5.dp.toPx()).coerceAtLeast(2f), y - m.size.height / 2f))
        }

        // Zero baseline (separates Headwind > 0 from Tailwind < 0)
        val zeroY = yFor(0.0)
        drawLine(
          color = palette.borderStrong,
          start = Offset(leftPad, zeroY),
          end = Offset(leftPad + plotW, zeroY),
          strokeWidth = 1.2.dp.toPx(),
        )

        // Optional Crosswind Limit dashed threshold line
        series.crosswindLimitDisplay?.let { lim ->
          if (lim in minY..maxY) {
            val limY = yFor(lim)
            drawLine(
              color = tailwindAlertColor.copy(alpha = 0.85f),
              start = Offset(leftPad, limY),
              end = Offset(leftPad + plotW, limY),
              strokeWidth = 1.4.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f),
            )
            val limTxt = "MAX ${lim.roundToInt()}"
            val lm = textMeasurer.measure(
              text = limTxt,
              style = TextStyle(
                color = tailwindAlertColor,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              ),
            )
            drawText(lm, topLeft = Offset(leftPad + 4.dp.toPx(), (limY - lm.size.height - 2.dp.toPx()).coerceAtLeast(2f)))
          }
        }

        // Build paths for Headwind area/line and Crosswind area/line
        val headPoints = pts.indices.map { i -> Offset(xFor(i), yFor(pts[i].headwindDisplay)) }
        val crossPoints = pts.indices.map { i -> Offset(xFor(i), yFor(pts[i].crosswindDisplay)) }

        if (headPoints.size >= 2) {
          val headArea = Path().apply {
            moveTo(headPoints.first().x, zeroY)
            headPoints.forEach { p -> lineTo(p.x, p.y) }
            lineTo(headPoints.last().x, zeroY)
            close()
          }
          drawPath(
            path = headArea,
            brush = Brush.verticalGradient(
              colors = listOf(headwindColor.copy(alpha = 0.28f), headwindColor.copy(alpha = 0.03f)),
              startY = topPad,
              endY = topPad + plotH,
            ),
          )
          val headStroke = Path().apply {
            moveTo(headPoints.first().x, headPoints.first().y)
            for (i in 1 until headPoints.size) {
              val prev = headPoints[i - 1]
              val curr = headPoints[i]
              val midX = (prev.x + curr.x) / 2f
              cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
          }
          drawPath(
            path = headStroke,
            color = headwindColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }

        if (crossPoints.size >= 2) {
          val crossArea = Path().apply {
            moveTo(crossPoints.first().x, zeroY)
            crossPoints.forEach { p -> lineTo(p.x, p.y) }
            lineTo(crossPoints.last().x, zeroY)
            close()
          }
          drawPath(
            path = crossArea,
            brush = Brush.verticalGradient(
              colors = listOf(crosswindColor.copy(alpha = 0.24f), crosswindColor.copy(alpha = 0.03f)),
              startY = topPad,
              endY = topPad + plotH,
            ),
          )
          val crossStroke = Path().apply {
            moveTo(crossPoints.first().x, crossPoints.first().y)
            for (i in 1 until crossPoints.size) {
              val prev = crossPoints[i - 1]
              val curr = crossPoints[i]
              val midX = (prev.x + curr.x) / 2f
              cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
          }
          drawPath(
            path = crossStroke,
            color = crosswindColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }

        // Gust crosswind dashed envelope if present
        val gustPoints = pts.mapIndexedNotNull { idx, pt ->
          pt.gustCrosswindDisplay?.let { g -> Offset(xFor(idx), yFor(g)) }
        }
        if (gustPoints.size >= 2) {
          val gustPath = Path().apply {
            moveTo(gustPoints.first().x, gustPoints.first().y)
            gustPoints.drop(1).forEach { lineTo(it.x, it.y) }
          }
          drawPath(
            path = gustPath,
            color = gustColor.copy(alpha = 0.85f),
            style = Stroke(
              width = 1.4.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
            ),
          )
        }

        // Active crosshair vertical line
        val activeX = xFor(inspectedIdx)
        drawLine(
          color = palette.accentCyan.copy(alpha = 0.55f),
          start = Offset(activeX, topPad),
          end = Offset(activeX, topPad + plotH),
          strokeWidth = 1.2.dp.toPx(),
        )

        // Data dots & highlight ring
        pts.indices.forEach { i ->
          val isSel = i == inspectedIdx
          val hp = headPoints[i]
          val cp = crossPoints[i]
          val hDotCol = if (pts[i].isTailwind) tailwindAlertColor else headwindColor
          val cDotCol = if (pts[i].limitExceeded) tailwindAlertColor else crosswindColor

          drawCircle(
            color = hDotCol,
            radius = if (isSel) 4.8.dp.toPx() else 3.dp.toPx(),
            center = hp,
          )
          drawCircle(
            color = cDotCol,
            radius = if (isSel) 4.8.dp.toPx() else 3.dp.toPx(),
            center = cp,
          )
          if (isSel) {
            drawCircle(
              color = palette.textPrimary,
              radius = 6.5.dp.toPx(),
              center = cp,
              style = Stroke(width = 1.3.dp.toPx()),
            )
          }
        }

        // X-axis time labels (first, middle, last)
        val xIndices = buildSet {
          add(0)
          if (pts.size >= 3) add(pts.size / 2)
          add(pts.lastIndex)
        }
        xIndices.forEach { idx ->
          val txt = pts[idx].observationTimeUtc.removeSuffix("Z")
          val tm = textMeasurer.measure(
            text = txt,
            style = TextStyle(color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace),
          )
          val tx = (xFor(idx) - tm.size.width / 2f).coerceIn(leftPad, (size.width - tm.size.width - 4f).coerceAtLeast(leftPad))
          drawText(tm, topLeft = Offset(tx, size.height - tm.size.height - 4.dp.toPx()))
        }
      }
    }
  }
}

@Composable
private fun WindLegendChip(
  dotColor: Color,
  label: String,
  paletteBorder: Color,
  paletteBg: Color,
  textColor: Color,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .background(paletteBg)
      .border(0.8.dp, paletteBorder, RoundedCornerShape(6.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp),
  ) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(dotColor),
    )
    Text(
      text = label,
      color = textColor,
      fontSize = 10.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun InspectTooltipBanner(
  point: WindComponentTrendPoint,
  unitLbl: String,
  limitDisplay: Double?,
  lang: AppLanguage,
) {
  val palette = LocalMeteoPalette.current
  val headLbl = if (point.isTailwind) {
    LocalizationManager.pick(lang, "Попутный", "Tailwind", "Arka şemal")
  } else {
    LocalizationManager.pick(lang, "Встречный", "Headwind", "Garşy şemal")
  }
  val xwLbl = LocalizationManager.pick(lang, "Боковой", "Crosswind", "Gapdal")
  val headTxt = String.format(Locale.US, "%+.1f %s", point.headwindDisplay, unitLbl)
  val xwTxt = String.format(Locale.US, "%.1f %s", point.crosswindDisplay, unitLbl)
  val gustTxt = point.gustCrosswindDisplay?.let { String.format(Locale.US, " (G %.1f)", it) }.orEmpty()
  val limWarn = if (point.limitExceeded && limitDisplay != null) " ⚠ > ${limitDisplay.roundToInt()}" else ""

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(palette.secondaryFieldBackground)
      .border(1.dp, if (point.limitExceeded) palette.tailwindNegative else palette.border, RoundedCornerShape(6.dp))
      .padding(horizontal = 10.dp, vertical = 5.dp),
  ) {
    Text(
      text = "${point.observationTimeUtc} · ${point.rawWindToken}",
      color = palette.accentCyan,
      fontSize = 11.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = "$headLbl $headTxt · $xwLbl $xwTxt$gustTxt$limWarn",
      color = if (point.limitExceeded) palette.tailwindNegative else palette.textPrimary,
      fontSize = 11.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

private fun mapTapToPointIndex(tapX: Float, widthPx: Float, count: Int): Int {
  if (count <= 1 || widthPx <= 0f) return 0
  val ratio = (tapX / widthPx).coerceIn(0f, 1f)
  return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
