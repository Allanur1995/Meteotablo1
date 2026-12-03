package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ShiftLogEntry
import com.example.model.WeatherAlertSeverity
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun ShiftLogbookScreen(
  shiftLogs: List<ShiftLogEntry>,
  isFullscreen: Boolean,
  onClearLogs: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val clipboardManager = LocalClipboardManager.current
  var copiedFeedback by remember { mutableStateOf(false) }

  val safeModifier = if (isFullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("shift_logbook_screen")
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
          IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад", "Back"),
              tint = palette.textPrimary,
            )
          }
          Column {
            Text(
              text = tr("Журнал смены (Shift Logbook)", "Shift Logbook · Weather & METAR Log"),
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr("Все принятые метеосводки, SPECI и опасные факторы смены", "All received weather reports, SPECI and shift hazards"),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(onClick = onClearLogs, modifier = Modifier.size(48.dp)) {
            Icon(
              imageVector = Icons.Filled.Delete,
              contentDescription = tr("Очистить журнал", "Clear log"),
              tint = palette.tailwindNegative,
            )
          }
          IconButton(
            onClick = {
              val text = shiftLogs.joinToString("\n\n") { "[${it.timestampLocal}] [${it.icao}] ${it.eventType}: ${it.summary}\n${it.rawPayload}" }
              clipboardManager.setText(AnnotatedString(text))
              copiedFeedback = true
            },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.ContentCopy,
              contentDescription = tr("Копировать смену", "Copy shift report"),
              tint = palette.metarAmber,
            )
          }
        }
      }

      // Content List
      if (shiftLogs.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(palette.panelSurface)
            .border(1.dp, palette.border),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Filled.ListAlt,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = tr("Журнал смены пуст. Записи появятся при обновлении погоды.", "Shift logbook is empty. Entries will appear upon weather updates."),
              color = palette.textSecondary,
              fontSize = 13.sp,
            )
          }
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxSize()
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(8.dp),
        ) {
          items(shiftLogs.reversed()) { entry ->
            val accent = when (entry.severity) {
              WeatherAlertSeverity.CRITICAL -> palette.tailwindNegative
              WeatherAlertSeverity.WARNING -> palette.metarAmber
              WeatherAlertSeverity.INFO -> palette.metarAmber
            }
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.fieldBackground)
                .border(1.dp, accent, RoundedCornerShape(6.dp))
                .padding(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "[${entry.timestampLocal}] ${entry.icao} · ${entry.eventType}",
                  color = accent,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace,
                )
                Text(
                  text = entry.severity.name,
                  color = palette.textSecondary,
                  fontSize = 10.sp,
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = entry.summary,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
              )
              if (entry.rawPayload.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = entry.rawPayload,
                  color = palette.textSecondary,
                  fontSize = 11.sp,
                  fontFamily = FontFamily.Monospace,
                )
              }
            }
          }
        }
      }
    }
  }
}
