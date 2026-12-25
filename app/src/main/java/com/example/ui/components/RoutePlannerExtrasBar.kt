package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SavedRoute
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import kotlin.math.roundToInt

/**
 * Shared compact controls for cruise TAS (synced to selected aircraft with manual slider override)
 * and saved multi-leg routes, embedded inside Map and Radar route planner overlays.
 */
@Composable
fun RoutePlannerTasAndSavedBar(
  aircraftName: String,
  aircraftDefaultTasKt: Int,
  customTasOverrideKt: Int?,
  activeWaypoints: List<String>,
  savedRoutes: List<SavedRoute>,
  onTasOverrideChange: (Int?) -> Unit,
  onSaveRoute: (name: String, waypoints: List<String>, tasKt: Int?) -> Unit,
  onLoadRoute: (SavedRoute) -> Unit,
  onDeleteRoute: (String) -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val effectiveTas = (customTasOverrideKt ?: aircraftDefaultTasKt)
    .coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
  val isSyncedToAircraft = customTasOverrideKt == null
  var showSaveDialog by remember { mutableStateOf(false) }
  var routeNameDraft by remember { mutableStateOf("") }

  Column(
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier
      .widthIn(max = 360.dp)
      .fillMaxWidth()
      .padding(horizontal = 8.dp, vertical = 4.dp),
  ) {
    // TAS row: indicator + Sync chip + Save route button
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(
        imageVector = Icons.Filled.Flight,
        contentDescription = null,
        tint = palette.metarAmber,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = if (isSyncedToAircraft) {
          tr(
            "TAS $effectiveTas kt ($aircraftName)",
            "TAS $effectiveTas kt ($aircraftName)",
            "TAS $effectiveTas kt ($aircraftName)",
          )
        } else {
          tr(
            "TAS $effectiveTas kt (ручн.)",
            "TAS $effectiveTas kt (manual)",
            "TAS $effectiveTas kt (elki)",
          )
        },
        color = if (isSyncedToAircraft) palette.metarAmber else palette.accentCyan,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
          .weight(1f)
          .testTag("${tagPrefix}_tas_label"),
      )

      if (!isSyncedToAircraft) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("${tagPrefix}_tas_sync_button")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp))
            .clickable { onTasOverrideChange(null) }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Sync,
            contentDescription = tr("Синхр. с ВС", "Sync to aircraft", "Uçar bilen deňleşdir"),
            tint = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "${aircraftDefaultTasKt}kt",
            color = palette.metarAmber,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (activeWaypoints.size >= 2) {
        IconButton(
          onClick = {
            routeNameDraft = activeWaypoints.joinToString(" → ")
            showSaveDialog = true
          },
          modifier = Modifier
            .size(48.dp)
            .testTag("${tagPrefix}_route_save_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.BookmarkAdd,
            contentDescription = tr("Сохранить маршрут", "Save route", "Ugry ýatda sakla"),
            tint = palette.headwindPositive,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // TAS Slider (80..540 kt, snapped to 5 kt increments)
    Slider(
      value = effectiveTas.toFloat(),
      onValueChange = { raw ->
        val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
        onTasOverrideChange(snapped)
      },
      valueRange = SavedRoute.MIN_TAS_KT.toFloat()..SavedRoute.MAX_TAS_KT.toFloat(),
      colors = SliderDefaults.colors(
        thumbColor = if (isSyncedToAircraft) palette.metarAmber else palette.accentCyan,
        activeTrackColor = if (isSyncedToAircraft) palette.metarAmber else palette.accentCyan,
        inactiveTrackColor = palette.border,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_tas_slider"),
    )

    // Saved multi-leg route chips
    if (savedRoutes.isNotEmpty()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .testTag("${tagPrefix}_saved_routes_row"),
      ) {
        savedRoutes.forEach { saved ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("${tagPrefix}_saved_route_${saved.id}")
              .clip(RoundedCornerShape(4.dp))
              .background(palette.secondaryFieldBackground)
              .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
              .clickable { onLoadRoute(saved) }
              .padding(start = 8.dp, end = 2.dp),
          ) {
            Column(modifier = Modifier.padding(vertical = 2.dp)) {
              Text(
                text = saved.displayLabel(),
                color = palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
              )
              val tasInfo = saved.cruiseTasKt?.let { " · ${it}kt" }.orEmpty()
              Text(
                text = "${saved.waypoints.joinToString("→")}$tasInfo",
                color = palette.accentCyan,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
              )
            }
            Spacer(modifier = Modifier.size(2.dp))
            IconButton(
              onClick = { onDeleteRoute(saved.id) },
              modifier = Modifier
                .size(48.dp)
                .testTag("${tagPrefix}_delete_route_${saved.id}"),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = tr("Удалить маршрут", "Delete saved route", "Ugry poz"),
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }
  }

  if (showSaveDialog) {
    AlertDialog(
      onDismissRequest = { showSaveDialog = false },
      title = {
        Text(
          text = tr("Сохранить маршрут", "Save Multi-Leg Route", "Ugry ýatda sakla"),
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = activeWaypoints.joinToString(" → ") + " · TAS $effectiveTas kt",
            color = palette.accentCyan,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          OutlinedTextField(
            value = routeNameDraft,
            onValueChange = { routeNameDraft = it },
            singleLine = true,
            label = {
              Text(tr("Название маршрута", "Route name", "Ugur ady"))
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("${tagPrefix}_save_route_name_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSaveRoute(routeNameDraft, activeWaypoints, customTasOverrideKt)
            showSaveDialog = false
          },
          modifier = Modifier.testTag("${tagPrefix}_save_route_confirm_button"),
        ) {
          Text(tr("Сохранить", "Save", "Ýatda sakla"))
        }
      },
      dismissButton = {
        TextButton(onClick = { showSaveDialog = false }) {
          Text(tr("Отмена", "Cancel", "Ýatyr"))
        }
      },
    )
  }
}
