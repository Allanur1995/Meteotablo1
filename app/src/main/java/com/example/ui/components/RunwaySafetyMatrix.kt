package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.RunwaySafetyMatrixHelper
import com.example.domain.RunwaySafetyMatrixRow
import com.example.domain.RunwaySafetyStatus
import com.example.domain.UnitConverter
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.RunwaySurfaceCondition
import com.example.model.WeatherAlertConfig
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.abs

@Composable
fun BestRunwayRecommendationStrip(
  station: AirportStation,
  weather: DecodedWeather,
  alertConfig: WeatherAlertConfig,
  activeLeftDesignator: String,
  windUnit: WindSpeedUnit,
  onApplyRunwayEnd: (Int) -> Unit,
  onOpenMatrix: () -> Unit,
  onCycleSurfaceCondition: ((RunwaySurfaceCondition) -> Unit)? = null,
  onOpen3dPreview: (() -> Unit)? = null,
  compactMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val rows = remember(station, weather, alertConfig) {
    RunwaySafetyMatrixHelper.rankRunwayEnds(station, weather, alertConfig)
  }
  val best = rows.firstOrNull() ?: return
  val isBestActive = best.option.designator.equals(activeLeftDesignator, ignoreCase = true)
  val statusColor = when (best.status) {
    RunwaySafetyStatus.SAFE -> palette.headwindPositive
    RunwaySafetyStatus.CAUTION -> palette.metarAmber
    RunwaySafetyStatus.EXCEEDED -> palette.tailwindNegative
  }
  val activeSurface = alertConfig.resolvedSurfaceCondition()
  val surfaceColor = when (activeSurface) {
    RunwaySurfaceCondition.DRY -> palette.textSecondary
    RunwaySurfaceCondition.WET -> palette.accentCyan
    RunwaySurfaceCondition.SLUSH_SNOW -> palette.metarAmber
    RunwaySurfaceCondition.ICE -> palette.tailwindNegative
  }
  val xwDisp = UnitConverter.convertWindFromKnots(best.crosswindKt, windUnit)
  val marginDisp = UnitConverter.convertWindFromKnots(best.safetyMarginKt, windUnit)
  val marginSign = if (marginDisp >= 0.0) "+" else ""
  val wUnit = windUnit.localizedLabel(lang)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = if (compactMode) 30.dp else 36.dp)
        .testTag("best_runway_badge")
        .clip(RoundedCornerShape(4.dp))
        .background(statusColor.copy(alpha = if (isBestActive) 0.20f else 0.12f))
        .border(if (isBestActive) 1.3.dp else 0.9.dp, statusColor, RoundedCornerShape(4.dp))
        .clickable { onApplyRunwayEnd(best.endIndex) }
        .padding(horizontal = 7.dp, vertical = if (compactMode) 2.dp else 4.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = tr("Лучшая ВПП", "Best runway", "Iň gowy UGZ"),
        tint = statusColor,
        modifier = Modifier.size(if (compactMode) 12.dp else 14.dp),
      )
      Text(
        text = String.format(
          Locale.US,
          tr(
            "Лучш.: %s (%03d°) · Бок. %.1f %s · Запас %s%.1f",
            "Best: %s (%03d°) · XW %.1f %s · Margin %s%.1f",
            "Iň gowy: %s (%03d°) · Gap. %.1f %s · Gorag %s%.1f",
          ),
          best.option.designator,
          best.option.headingDeg,
          xwDisp,
          wUnit,
          marginSign,
          marginDisp,
        ),
        color = palette.textPrimary,
        fontSize = if (compactMode) 9.5.sp else 11.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (!isBestActive) {
        Text(
          text = tr("Выбрать", "Use", "Saýla"),
          color = statusColor,
          fontSize = if (compactMode) 9.sp else 10.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
        )
      }
    }

    if (onCycleSurfaceCondition != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
          .heightIn(min = if (compactMode) 30.dp else 36.dp)
          .testTag("quick_runway_surface_pill")
          .clip(RoundedCornerShape(4.dp))
          .background(
            if (activeSurface == RunwaySurfaceCondition.DRY) {
              palette.secondaryFieldBackground
            } else {
              surfaceColor.copy(alpha = 0.18f)
            },
          )
          .border(
            width = if (activeSurface == RunwaySurfaceCondition.DRY) 1.dp else 1.3.dp,
            color = if (activeSurface == RunwaySurfaceCondition.DRY) palette.borderStrong else surfaceColor,
            shape = RoundedCornerShape(4.dp),
          )
          .clickable {
            val next = when (activeSurface) {
              RunwaySurfaceCondition.DRY -> RunwaySurfaceCondition.WET
              RunwaySurfaceCondition.WET -> RunwaySurfaceCondition.SLUSH_SNOW
              RunwaySurfaceCondition.SLUSH_SNOW -> RunwaySurfaceCondition.ICE
              RunwaySurfaceCondition.ICE -> RunwaySurfaceCondition.DRY
            }
            onCycleSurfaceCondition(next)
          }
          .padding(horizontal = 7.dp, vertical = if (compactMode) 2.dp else 4.dp),
      ) {
        Text(
          text = "${activeSurface.localizedShortLabel(lang)} ${(activeSurface.factor * 100).toInt()}%",
          color = if (activeSurface == RunwaySurfaceCondition.DRY) palette.textPrimary else surfaceColor,
          fontSize = if (compactMode) 9.sp else 10.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          softWrap = false,
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .heightIn(min = if (compactMode) 30.dp else 36.dp)
        .testTag("open_runway_matrix_button")
        .clip(RoundedCornerShape(4.dp))
        .background(palette.secondaryFieldBackground)
        .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
        .clickable(onClick = onOpenMatrix)
        .padding(horizontal = 8.dp, vertical = if (compactMode) 2.dp else 4.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.GridView,
        contentDescription = tr("Матрица всех ВПП", "All runways matrix", "Ähli UGZ matrisasy"),
        tint = palette.accentCyan,
        modifier = Modifier.size(if (compactMode) 12.dp else 14.dp),
      )
      Text(
        text = tr(
          "Все ВПП (${rows.size})",
          "Matrix (${rows.size})",
          "UGZ (${rows.size})",
        ),
        color = palette.accentCyan,
        fontSize = if (compactMode) 9.5.sp else 10.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
      )
    }

    if (onOpen3dPreview != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
          .heightIn(min = if (compactMode) 30.dp else 36.dp)
          .testTag("open_3d_runway_preview_button")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.accentCyan.copy(alpha = 0.14f))
          .border(1.dp, palette.accentCyan, RoundedCornerShape(4.dp))
          .clickable(onClick = onOpen3dPreview)
          .padding(horizontal = 7.dp, vertical = if (compactMode) 2.dp else 4.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.ViewInAr,
          contentDescription = tr("3D огни ВПП и снос", "3D runway lighting & drift", "3D UGZ çyralary"),
          tint = palette.accentCyan,
          modifier = Modifier.size(if (compactMode) 12.dp else 14.dp),
        )
        Text(
          text = "3D",
          color = palette.accentCyan,
          fontSize = if (compactMode) 9.5.sp else 10.5.sp,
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
fun RunwaySafetyMatrixDialog(
  station: AirportStation,
  weather: DecodedWeather,
  alertConfig: WeatherAlertConfig,
  activeLeftDesignator: String,
  windUnit: WindSpeedUnit,
  onSelectRunwayEnd: (Int) -> Unit,
  onSelectSurfaceCondition: (RunwaySurfaceCondition) -> Unit = {},
  onOpen3dPreview: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val rows = remember(station, weather, alertConfig) {
    RunwaySafetyMatrixHelper.rankRunwayEnds(station, weather, alertConfig)
  }
  val wUnit = windUnit.localizedLabel(lang)
  val activeSurface = alertConfig.resolvedSurfaceCondition()
  val limitDisp = UnitConverter.convertWindFromKnots(alertConfig.effectiveMaxCrosswindKt(), windUnit)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp)
        .widthIn(max = 620.dp)
        .testTag("runway_safety_matrix_dialog")
        .clip(RoundedCornerShape(10.dp))
        .background(palette.panelSurface)
        .border(1.2.dp, palette.borderStrong, RoundedCornerShape(10.dp))
        .padding(14.dp),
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
            imageVector = Icons.Filled.FlightLand,
            contentDescription = null,
            tint = palette.accentCyan,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = tr(
                "Матрица безопасности ВПП · ${station.icao}",
                "Runway Safety Matrix · ${station.icao}",
                "UGZ howpsuzlyk matrisasy · ${station.icao}",
              ),
              color = palette.textPrimary,
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = String.format(
                Locale.US,
                tr(
                  "%s · Лимит бок.: %.1f %s (%s)",
                  "%s · Effective XW limit: %.1f %s (%s)",
                  "%s · Gapdal çägi: %.1f %s (%s)",
                ),
                alertConfig.resolvedAircraftName(lang),
                limitDisp,
                wUnit,
                activeSurface.localizedLabel(lang),
              ),
              color = if (activeSurface != RunwaySurfaceCondition.DRY) palette.metarAmber else palette.textSecondary,
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
          }
        }
        if (onOpen3dPreview != null) {
          IconButton(
            onClick = onOpen3dPreview,
            modifier = Modifier.testTag("matrix_open_3d_preview_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.ViewInAr,
              contentDescription = tr("3D огни ВПП и снос", "3D runway lighting & drift", "3D UGZ çyralary"),
              tint = palette.accentCyan,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("runway_matrix_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = tr("Закрыть", "Close", "Ýap"),
            tint = palette.textSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        RunwaySurfaceCondition.entries.forEach { surface ->
          val selected = surface == activeSurface
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("surface_chip_${surface.id}")
              .clip(RoundedCornerShape(6.dp))
              .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(
                width = if (selected) 1.4.dp else 1.dp,
                color = if (selected) palette.metarAmber else palette.border,
                shape = RoundedCornerShape(6.dp),
              )
              .clickable { onSelectSurfaceCondition(surface) }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = surface.localizedLabel(lang),
              color = if (selected) palette.metarAmber else palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      if (rows.isEmpty()) {
        Text(
          text = tr(
            "Для этого аэродрома нет данных о ВПП.",
            "No runways configured for this station.",
            "Bu aeroport üçin UGZ maglumaty ýok.",
          ),
          color = palette.textSecondary,
          fontSize = 12.sp,
          modifier = Modifier.padding(vertical = 12.dp),
        )
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp),
        ) {
          items(rows, key = { "${it.option.designator}_${it.option.headingDeg}_${it.endIndex}" }) { row ->
            RunwaySafetyMatrixRowCard(
              row = row,
              windUnit = windUnit,
              isSelected = row.option.designator.equals(activeLeftDesignator, ignoreCase = true),
              onClick = {
                onSelectRunwayEnd(row.endIndex)
                onDismiss()
              },
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = tr(
          "Нажмите на строку, чтобы сразу переключить активную ВПП на табло.",
          "Tap any runway row to switch it active on the main board.",
          "Esasy tagtada işjeň UGZ hökmünde saýlamak üçin setire basyň.",
        ),
        color = palette.textMuted,
        fontSize = 10.5.sp,
      )
    }
  }
}

@Composable
private fun RunwaySafetyMatrixRowCard(
  row: RunwaySafetyMatrixRow,
  windUnit: WindSpeedUnit,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val wUnit = windUnit.localizedLabel(lang)
  val statusColor = when (row.status) {
    RunwaySafetyStatus.SAFE -> palette.headwindPositive
    RunwaySafetyStatus.CAUTION -> palette.metarAmber
    RunwaySafetyStatus.EXCEEDED -> palette.tailwindNegative
  }
  val statusLabel = when (row.status) {
    RunwaySafetyStatus.SAFE -> tr("НОРМА", "SAFE", "KADA")
    RunwaySafetyStatus.CAUTION -> tr("ВНИМ.", "CAUTION", "ÜNS")
    RunwaySafetyStatus.EXCEEDED -> tr("ПРЕВЫШ.", "LIMIT", "ÇÄKDEN")
  }
  val xwDisp = UnitConverter.convertWindFromKnots(row.crosswindKt, windUnit)
  val gustNote = row.gustCrosswindKt?.let { g ->
    String.format(Locale.US, " (G%.1f)", UnitConverter.convertWindFromKnots(g, windUnit))
  }.orEmpty()
  val hwDisp = UnitConverter.convertWindFromKnots(abs(row.headwindKt), windUnit)
  val hwLabel = if (row.headwindKt >= 0.0) {
    tr("Вст.", "HW", "Öň")
  } else {
    tr("Поп.", "TW", "Arka")
  }
  val marginDisp = UnitConverter.convertWindFromKnots(row.safetyMarginKt, windUnit)
  val marginSign = if (marginDisp >= 0.0) "+" else ""

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .testTag("runway_matrix_row_${row.option.designator}")
      .clip(RoundedCornerShape(6.dp))
      .background(if (isSelected) statusColor.copy(alpha = 0.16f) else palette.fieldBackground)
      .border(if (row.isBest || isSelected) 1.4.dp else 0.9.dp, statusColor.copy(alpha = if (row.isBest || isSelected) 1f else 0.55f), RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(28.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(statusColor.copy(alpha = 0.18f)),
    ) {
      Text(
        text = "#${row.rank}",
        color = statusColor,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
      )
    }

    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = String.format(Locale.US, "RWY %s · %03d°", row.option.designator, row.option.headingDeg),
          color = palette.textPrimary,
          fontSize = 12.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
        if (row.isBest) {
          Text(
            text = tr("ЛУЧШАЯ", "BEST", "IŇ GOWY"),
            color = palette.headwindPositive,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
              .background(palette.headwindPositive.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
              .padding(horizontal = 4.dp, vertical = 1.dp),
          )
        }
      }
      Text(
        text = String.format(
          Locale.US,
          tr(
            "Бок. %.1f%s %s · %s %.1f %s",
            "XW %.1f%s %s · %s %.1f %s",
            "Gap. %.1f%s %s · %s %.1f %s",
          ),
          xwDisp,
          gustNote,
          wUnit,
          hwLabel,
          hwDisp,
          wUnit,
        ),
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
      )
    }

    Column(horizontalAlignment = Alignment.End) {
      Text(
        text = statusLabel,
        color = statusColor,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
      )
      Text(
        text = String.format(Locale.US, "%s%.1f %s", marginSign, marginDisp, wUnit),
        color = statusColor,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
