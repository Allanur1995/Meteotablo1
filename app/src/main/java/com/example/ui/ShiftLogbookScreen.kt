package com.example.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ShiftLogEntry
import com.example.model.WeatherAlertSeverity
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import kotlinx.coroutines.delay

private enum class ShiftLogFilter(
  val id: String,
  val ru: String,
  val en: String,
  val tk: String,
) {
  ALL("ALL", "Все", "All", "Ählisi"),
  CRITICAL("CRITICAL", "Критично", "Critical", "Howply"),
  WARNING("WARNING", "Внимание", "Warning", "Üns"),
  INFO("INFO", "Инфо", "Info", "Maglumat"),
  NOTE("NOTE", "Заметки", "Notes", "Bellikler"),
}

@Composable
fun ShiftLogbookScreen(
  shiftLogs: List<ShiftLogEntry>,
  activeIcao: String = "",
  isFullscreen: Boolean,
  onAddNote: (String) -> Unit = {},
  onClearLogs: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current

  var copiedFeedback by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedFilter by remember { mutableStateOf(ShiftLogFilter.ALL) }
  var noteDraft by remember { mutableStateOf("") }

  LaunchedEffect(copiedFeedback) {
    if (copiedFeedback) {
      delay(2000L)
      copiedFeedback = false
    }
  }

  val filteredLogs = remember(shiftLogs, searchQuery, selectedFilter) {
    val q = searchQuery.trim().lowercase()
    shiftLogs.asReversed().filter { entry ->
      val matchesFilter = when (selectedFilter) {
        ShiftLogFilter.ALL -> true
        ShiftLogFilter.CRITICAL -> entry.severity == WeatherAlertSeverity.CRITICAL
        ShiftLogFilter.WARNING -> entry.severity == WeatherAlertSeverity.WARNING
        ShiftLogFilter.INFO -> entry.severity == WeatherAlertSeverity.INFO && !entry.eventType.equals("NOTE", ignoreCase = true)
        ShiftLogFilter.NOTE -> entry.eventType.equals("NOTE", ignoreCase = true)
      }
      val matchesQuery = q.isEmpty() ||
        entry.icao.lowercase().contains(q) ||
        entry.eventType.lowercase().contains(q) ||
        entry.summary.lowercase().contains(q) ||
        entry.rawPayload.lowercase().contains(q)
      matchesFilter && matchesQuery
    }
  }

  fun buildExportText(entries: List<ShiftLogEntry>): String {
    if (entries.isEmpty()) return ""
    return entries.joinToString("\n\n") { entry ->
      val payload = if (entry.rawPayload.isNotBlank()) "\n${entry.rawPayload}" else ""
      "[${entry.timestampLocal}] [${entry.icao}] ${entry.eventType} (${entry.severity.localizedLabel(lang)}): ${entry.summary}$payload"
    }
  }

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
      verticalArrangement = Arrangement.spacedBy(6.dp),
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
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .testTag("shift_log_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад", "Back", "Yza"),
              tint = palette.textPrimary,
            )
          }
          Column {
            Text(
              text = tr(
                "Журнал смены (${filteredLogs.size}/${shiftLogs.size})",
                "Shift Logbook (${filteredLogs.size}/${shiftLogs.size})",
                "Smena žurnaly (${filteredLogs.size}/${shiftLogs.size})",
              ),
              color = palette.textPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = tr(
                "METAR, SPECI, оповещения и заметки диспетчера",
                "METAR, SPECI, alerts & dispatcher notes",
                "METAR, SPECI, duýduryşlar we dispetçer bellikleri",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          IconButton(
            onClick = {
              val exportText = buildExportText(filteredLogs)
              if (exportText.isNotBlank()) {
                val shareTitle = when (lang) {
                  com.example.model.AppLanguage.RU -> "Отправить журнал смены"
                  com.example.model.AppLanguage.EN -> "Share shift logbook"
                  com.example.model.AppLanguage.TK -> "Smena žurnalyny paýlaş"
                }
                val subject = if (activeIcao.isNotBlank()) {
                  "Shift Logbook · $activeIcao"
                } else {
                  "Shift Logbook"
                }
                runCatching {
                  val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, exportText)
                  }
                  context.startActivity(Intent.createChooser(intent, shareTitle))
                }
              }
            },
            enabled = filteredLogs.isNotEmpty(),
            modifier = Modifier
              .size(48.dp)
              .testTag("shift_log_share_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = tr("Поделиться журналом", "Share logbook", "Žurnaly paýlaş"),
              tint = if (filteredLogs.isNotEmpty()) palette.accentCyan else palette.textMuted,
            )
          }
          IconButton(
            onClick = {
              val text = buildExportText(filteredLogs)
              if (text.isNotBlank()) {
                clipboardManager.setText(AnnotatedString(text))
                copiedFeedback = true
              }
            },
            enabled = filteredLogs.isNotEmpty(),
            modifier = Modifier
              .size(48.dp)
              .testTag("shift_log_copy_button"),
          ) {
            Icon(
              imageVector = if (copiedFeedback) Icons.Filled.Check else Icons.Filled.ContentCopy,
              contentDescription = tr("Копировать смену", "Copy shift report", "Hasabaty göçür"),
              tint = if (copiedFeedback) palette.headwindPositive else palette.metarAmber,
            )
          }
          IconButton(
            onClick = onClearLogs,
            enabled = shiftLogs.isNotEmpty(),
            modifier = Modifier
              .size(48.dp)
              .testTag("shift_log_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Delete,
              contentDescription = tr("Очистить журнал", "Clear log", "Žurnaly arassala"),
              tint = if (shiftLogs.isNotEmpty()) palette.tailwindNegative else palette.textMuted,
            )
          }
        }
      }

      // Search & Filter Bar
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              text = tr(
                "Поиск по ICAO, событию или тексту…",
                "Search ICAO, event or text…",
                "ICAO, waka ýa-da tekst boýunça gözleg…",
              ),
              fontSize = 12.sp,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = tr("Поиск", "Search", "Gözle"),
              tint = palette.textSecondary,
              modifier = Modifier.size(18.dp),
            )
          },
          trailingIcon = if (searchQuery.isNotEmpty()) {
            {
              IconButton(
                onClick = { searchQuery = "" },
                modifier = Modifier.size(48.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = tr("Очистить поиск", "Clear search", "Gözlegi arassala"),
                  tint = palette.textSecondary,
                )
              }
            }
          } else null,
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("shift_log_search_input"),
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        ) {
          ShiftLogFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            val label = when (lang) {
              com.example.model.AppLanguage.RU -> filter.ru
              com.example.model.AppLanguage.EN -> filter.en
              com.example.model.AppLanguage.TK -> filter.tk
            }
            val accent = when (filter) {
              ShiftLogFilter.CRITICAL -> palette.tailwindNegative
              ShiftLogFilter.WARNING -> palette.metarAmber
              ShiftLogFilter.NOTE -> palette.headwindPositive
              else -> palette.accentCyan
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("shift_log_filter_${filter.id}")
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) accent.copy(alpha = 0.2f) else palette.secondaryFieldBackground)
                .border(
                  width = if (selected) 1.4.dp else 1.dp,
                  color = if (selected) accent else palette.border,
                  shape = RoundedCornerShape(6.dp),
                )
                .clickable { selectedFilter = filter }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Text(
                text = label,
                color = if (selected) accent else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }

      // Manual Dispatcher Note Composer
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        OutlinedTextField(
          value = noteDraft,
          onValueChange = { noteDraft = it.take(240) },
          placeholder = {
            Text(
              text = tr(
                "Добавить заметку диспетчера${if (activeIcao.isNotBlank()) " ($activeIcao)" else ""}…",
                "Add dispatcher note${if (activeIcao.isNotBlank()) " ($activeIcao)" else ""}…",
                "Dispetçer bellik goş${if (activeIcao.isNotBlank()) " ($activeIcao)" else ""}…",
              ),
              fontSize = 12.sp,
            )
          },
          singleLine = true,
          modifier = Modifier
            .weight(1f)
            .testTag("shift_log_note_input"),
        )
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .testTag("shift_log_add_note_button")
            .clip(RoundedCornerShape(6.dp))
            .background(
              if (noteDraft.isNotBlank()) palette.headwindPositive.copy(alpha = 0.22f) else palette.secondaryFieldBackground,
            )
            .border(
              1.dp,
              if (noteDraft.isNotBlank()) palette.headwindPositive else palette.border,
              RoundedCornerShape(6.dp),
            )
            .clickable(enabled = noteDraft.isNotBlank()) {
              val trimmed = noteDraft.trim()
              if (trimmed.isNotEmpty()) {
                onAddNote(trimmed)
                noteDraft = ""
              }
            },
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = tr("Добавить заметку", "Add note", "Bellik goş"),
            tint = if (noteDraft.isNotBlank()) palette.headwindPositive else palette.textMuted,
          )
        }
      }

      // Content List
      if (filteredLogs.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(palette.panelSurface)
            .border(1.dp, palette.border),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ListAlt,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = if (shiftLogs.isEmpty()) {
                tr(
                  "Журнал смены пуст. Добавьте заметку или обновите погоду.",
                  "Shift logbook is empty. Add a note or refresh weather.",
                  "Smena žurnaly boş. Bellik goşuň ýa-da howany täzeläň.",
                )
              } else {
                tr(
                  "Нет записей по выбранному фильтру или поиску.",
                  "No entries match the current filter or search.",
                  "Saýlanan süzgüç ýa-da gözleg boýunça ýazgy ýok.",
                )
              },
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
            .testTag("shift_log_list")
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(8.dp),
        ) {
          items(filteredLogs, key = { it.id }) { entry ->
            val isNote = entry.eventType.equals("NOTE", ignoreCase = true)
            val accent = when {
              isNote -> palette.headwindPositive
              entry.severity == WeatherAlertSeverity.CRITICAL -> palette.tailwindNegative
              entry.severity == WeatherAlertSeverity.WARNING -> palette.metarAmber
              else -> palette.accentCyan
            }
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("shift_log_entry_${entry.eventType}")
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
                  modifier = Modifier.weight(1f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (isNote) {
                    tr("ЗАМЕТКА", "NOTE", "BELLIK")
                  } else {
                    entry.severity.localizedLabel(lang)
                  },
                  color = accent,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = entry.summary,
                color = palette.textPrimary,
                fontSize = 12.5.sp,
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
