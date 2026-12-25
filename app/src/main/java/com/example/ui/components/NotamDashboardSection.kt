package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LocalizationManager
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.NotamNotice
import com.example.model.NotamSeverity
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette

enum class NotamDashboardFilter {
  ALL,
  IMPORTANT,
  RUNWAY,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotamDashboardSection(
  station: AirportStation,
  notices: List<NotamNotice>,
  isLoading: Boolean,
  statusMessage: String?,
  onRefresh: () -> Unit,
  onApplyRawNotamFeed: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  var filter by remember { mutableStateOf(NotamDashboardFilter.ALL) }
  var selectedNotice by remember { mutableStateOf<NotamNotice?>(null) }
  var showImportDialog by remember { mutableStateOf(false) }

  fun pick(ru: String, en: String, tk: String): String = LocalizationManager.pick(lang, ru, en, tk)

  val criticalCount = remember(notices) { notices.count { it.severity == NotamSeverity.CRITICAL } }
  val highCount = remember(notices) { notices.count { it.severity == NotamSeverity.HIGH } }

  val filteredNotices = remember(notices, filter) {
    when (filter) {
      NotamDashboardFilter.ALL -> notices
      NotamDashboardFilter.IMPORTANT -> notices.filter {
        it.severity != NotamSeverity.INFO || it.isImportantHighlight
      }
      NotamDashboardFilter.RUNWAY -> notices.filter {
        it.affectedRunways.isNotEmpty() || it.category == com.example.model.NotamCategory.RUNWAY
      }
    }
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("notam_dashboard_section")
      .background(palette.panelSurface, RoundedCornerShape(4.dp))
      .border(1.dp, if (criticalCount > 0) palette.tailwindNegative else palette.border, RoundedCornerShape(4.dp))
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = if (criticalCount > 0) Icons.Filled.Warning else Icons.Filled.Campaign,
          contentDescription = "NOTAM",
          tint = when {
            criticalCount > 0 -> palette.tailwindNegative
            highCount > 0 -> palette.metarAmber
            else -> palette.accentCyan
          },
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = "NOTAM · ${station.icao} (${notices.size})",
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
          if (!statusMessage.isNullOrBlank()) {
            Text(
              text = statusMessage,
              color = palette.textSecondary,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("notam_status_text"),
            )
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (criticalCount > 0) {
          SeverityCountPill(
            label = "$criticalCount ${NotamSeverity.CRITICAL.localizedLabel(lang)}",
            color = palette.tailwindNegative,
          )
        }
        if (highCount > 0) {
          SeverityCountPill(
            label = "$highCount ${NotamSeverity.HIGH.localizedLabel(lang)}",
            color = palette.metarAmber,
          )
        }

        IconButton(
          onClick = { showImportDialog = true },
          modifier = Modifier
            .size(48.dp)
            .testTag("notam_import_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Input,
            contentDescription = pick("Вставить бюллетень NOTAM", "Paste NOTAM bulletin", "NOTAM býulleten giriz"),
            tint = palette.accentCyan,
            modifier = Modifier.size(19.dp),
          )
        }

        IconButton(
          onClick = onRefresh,
          enabled = !isLoading,
          modifier = Modifier
            .size(48.dp)
            .testTag("notam_refresh_button"),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              strokeWidth = 2.dp,
              color = palette.metarAmber,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Filled.Refresh,
              contentDescription = pick("Обновить NOTAM", "Refresh NOTAMs", "NOTAM täzele"),
              tint = palette.metarAmber,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    // Filter Chips Row
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    ) {
      NotamFilterChip(
        label = "${pick("Все", "All", "Hemmesi")} (${notices.size})",
        selected = filter == NotamDashboardFilter.ALL,
        onClick = { filter = NotamDashboardFilter.ALL },
        testTag = "notam_filter_all",
      )
      NotamFilterChip(
        label = "${pick("Важные", "Important", "Möhüm")} (${notices.count { it.severity != NotamSeverity.INFO || it.isImportantHighlight }})",
        selected = filter == NotamDashboardFilter.IMPORTANT,
        onClick = { filter = NotamDashboardFilter.IMPORTANT },
        testTag = "notam_filter_important",
      )
      NotamFilterChip(
        label = "${pick("ВПП / Полосы", "Runways", "UGZ / Zolaklar")} (${notices.count { it.affectedRunways.isNotEmpty() || it.category == com.example.model.NotamCategory.RUNWAY }})",
        selected = filter == NotamDashboardFilter.RUNWAY,
        onClick = { filter = NotamDashboardFilter.RUNWAY },
        testTag = "notam_filter_runway",
      )
    }

    // Clickable Cards Carousel or Empty State
    if (filteredNotices.isEmpty()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.secondaryFieldBackground, RoundedCornerShape(4.dp))
          .border(0.8.dp, palette.border, RoundedCornerShape(4.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("notam_empty_state"),
      ) {
        Text(
          text = if (isLoading) {
            pick(
              "Загрузка ленты NOTAM для ${station.icao}…",
              "Fetching live NOTAM feed for ${station.icao}…",
              "${station.icao} üçin NOTAM ýüklenýär…",
            )
          } else {
            pick(
              "Нет активных NOTAM для ${station.icao}. Нажмите обновление или вставьте AFTN/ICAO бюллетень.",
              "No active NOTAMs for ${station.icao}. Tap refresh or paste an AFTN/ICAO bulletin.",
              "${station.icao} üçin işjeň NOTAM ýok. Täzeläň ýa-da AFTN/ICAO býulleteni goýuň.",
            )
          },
          color = palette.textSecondary,
          fontSize = 12.sp,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
          onClick = { showImportDialog = true },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("notam_empty_paste_button"),
        ) {
          Text(
            text = pick("Вставить NOTAM", "Paste NOTAM", "NOTAM goý"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    } else {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        filteredNotices.forEach { notice ->
          NotamSummaryCard(
            notice = notice,
            lang = lang,
            onClick = { selectedNotice = notice },
          )
        }
      }
    }
  }

  selectedNotice?.let { activeNotice ->
    NotamDetailDialog(
      notice = activeNotice,
      lang = lang,
      onDismiss = { selectedNotice = null },
    )
  }

  if (showImportDialog) {
    NotamImportDialog(
      station = station,
      lang = lang,
      onApply = { raw ->
        onApplyRawNotamFeed(raw)
        showImportDialog = false
      },
      onDismiss = { showImportDialog = false },
    )
  }
}

@Composable
private fun SeverityCountPill(
  label: String,
  color: Color,
) {
  Box(
    modifier = Modifier
      .background(color.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
      .border(1.dp, color, RoundedCornerShape(4.dp))
      .padding(horizontal = 6.dp, vertical = 2.dp),
  ) {
    Text(
      text = label,
      color = color,
      fontSize = 10.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
    )
  }
}

@Composable
private fun NotamFilterChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val palette = LocalMeteoPalette.current
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .heightIn(min = 48.dp)
      .testTag(testTag)
      .clip(RoundedCornerShape(4.dp))
      .background(if (selected) palette.buttonActiveBackground else palette.fieldBackground)
      .border(1.dp, if (selected) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      color = if (selected) palette.textPrimary else palette.textSecondary,
      fontSize = 11.5.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotamSummaryCard(
  notice: NotamNotice,
  lang: AppLanguage,
  onClick: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val accentColor = when (notice.severity) {
    NotamSeverity.CRITICAL -> palette.tailwindNegative
    NotamSeverity.HIGH -> palette.metarAmber
    NotamSeverity.INFO -> palette.accentCyan
  }
  val bgColor = when (notice.severity) {
    NotamSeverity.CRITICAL -> palette.tailwindNegative.copy(alpha = 0.11f)
    NotamSeverity.HIGH -> palette.metarAmber.copy(alpha = 0.10f)
    NotamSeverity.INFO -> palette.fieldBackground
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier
      .width(276.dp)
      .heightIn(min = 136.dp)
      .testTag("notam_card_${notice.id}")
      .clip(RoundedCornerShape(6.dp))
      .background(bgColor)
      .border(if (notice.isImportantHighlight) 1.5.dp else 1.dp, accentColor, RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .padding(10.dp),
  ) {
    // Severity & ID row
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Box(
        modifier = Modifier
          .background(accentColor, RoundedCornerShape(3.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = notice.severity.localizedLabel(lang),
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
        )
      }
      Box(
        modifier = Modifier
          .background(palette.secondaryFieldBackground, RoundedCornerShape(3.dp))
          .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = notice.id,
          color = palette.textPrimary,
          fontSize = 10.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        )
      }
      if (notice.qCode.isNotBlank()) {
        Text(
          text = notice.qCode,
          color = palette.textMuted,
          fontSize = 10.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.align(Alignment.CenterVertically),
        )
      }
      notice.affectedRunways.take(2).forEach { rwy ->
        Box(
          modifier = Modifier
            .background(palette.metarAmber.copy(alpha = 0.18f), RoundedCornerShape(3.dp))
            .border(0.8.dp, palette.metarAmber, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
          Text(
            text = "RWY $rwy",
            color = palette.metarAmber,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }

    Text(
      text = notice.headline,
      color = accentColor,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    Text(
      text = notice.summary,
      color = palette.textPrimary,
      fontSize = 11.5.sp,
      lineHeight = 15.sp,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(modifier = Modifier.weight(1f, fill = false))

    Row(
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = "${notice.validFromUtc} → ${notice.validToUtc}",
        color = palette.textSecondary,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = LocalizationManager.pick(lang, "Открыть →", "Details →", "Aç →"),
        color = accentColor,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun NotamDetailDialog(
  notice: NotamNotice,
  lang: AppLanguage,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val clipboard = LocalClipboardManager.current
  val accentColor = when (notice.severity) {
    NotamSeverity.CRITICAL -> palette.tailwindNegative
    NotamSeverity.HIGH -> palette.metarAmber
    NotamSeverity.INFO -> palette.accentCyan
  }
  var copied by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("notam_detail_dialog"),
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "NOTAM ${notice.id} · ${notice.locationIcao}",
          fontSize = 17.sp,
          fontWeight = FontWeight.ExtraBold,
          fontFamily = FontFamily.Monospace,
        )
        Text(
          text = "${notice.severity.localizedLabel(lang)} · ${notice.headline}",
          color = accentColor,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        DetailMetaLine(
          label = LocalizationManager.pick(lang, "Действует (UTC):", "Valid (UTC):", "Güýji (UTC):"),
          value = "${notice.validFromUtc}  →  ${notice.validToUtc}",
        )
        if (!notice.scheduleText.isNullOrBlank()) {
          DetailMetaLine(
            label = LocalizationManager.pick(lang, "Расписание D):", "Schedule D):", "Tertip D):"),
            value = notice.scheduleText,
          )
        }
        if (!notice.lowerLimit.isNullOrBlank() || !notice.upperLimit.isNullOrBlank()) {
          DetailMetaLine(
            label = LocalizationManager.pick(lang, "Высоты F)–G):", "Vertical F)–G):", "Belentlik F)–G):"),
            value = "${notice.lowerLimit ?: "SFC"} — ${notice.upperLimit ?: "UNL"}",
          )
        }
        if (notice.affectedRunways.isNotEmpty()) {
          DetailMetaLine(
            label = LocalizationManager.pick(lang, "Затронутые ВПП:", "Affected RWYs:", "Täsin UGZ:"),
            value = notice.affectedRunways.joinToString(", "),
          )
        }
        if (notice.qCode.isNotBlank()) {
          DetailMetaLine(
            label = "Q-Code:",
            value = "${notice.qCode} (${notice.category.localizedLabel(lang)})",
          )
        }
        DetailMetaLine(
          label = LocalizationManager.pick(lang, "Источник:", "Source:", "Çeşme:"),
          value = notice.sourceLabel,
        )

        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = LocalizationManager.pick(lang, "Полный текст NOTAM:", "Raw NOTAM Text:", "Doly NOTAM teksti:"),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
        )
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.fieldBackground, RoundedCornerShape(4.dp))
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .padding(10.dp),
        ) {
          Text(
            text = notice.rawText,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 16.sp,
            modifier = Modifier.testTag("notam_detail_raw_text"),
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("notam_detail_close_button"),
      ) {
        Text(LocalizationManager.pick(lang, "Закрыть", "Close", "Ýap"), fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = {
          clipboard.setText(AnnotatedString(notice.rawText))
          copied = true
        },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("notam_copy_button"),
      ) {
        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (copied) {
            LocalizationManager.pick(lang, "Скопировано", "Copied", "Göçürildi")
          } else {
            LocalizationManager.pick(lang, "Копировать", "Copy", "Göçür")
          },
          fontWeight = FontWeight.Bold,
        )
      }
    },
  )
}

@Composable
private fun DetailMetaLine(
  label: String,
  value: String,
) {
  val palette = LocalMeteoPalette.current
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = value,
      color = palette.textPrimary,
      fontSize = 11.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun NotamImportDialog(
  station: AirportStation,
  lang: AppLanguage,
  onApply: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var rawInput by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("notam_import_dialog"),
    title = {
      Text(
        text = LocalizationManager.pick(
          lang,
          "Вставить бюллетень NOTAM (${station.icao})",
          "Paste NOTAM Bulletin (${station.icao})",
          "NOTAM Býulletenini Goý (${station.icao})",
        ),
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = LocalizationManager.pick(
            lang,
            "Вставьте текст ICAO/AFTN NOTAM (Q/A/B/C/E) или JSON — парсер автоматически отфильтрует и выделит сообщения для ${station.icao}.",
            "Paste raw ICAO/AFTN NOTAM text or JSON — notices relevant to ${station.icao} will be filtered and highlighted.",
            "ICAO/AFTN NOTAM tekstini ýa-da JSON goýuň — ${station.icao} üçin degişli habarlar süzüler we tapawutlandyrylar.",
          ),
          fontSize = 12.sp,
        )
        OutlinedTextField(
          value = rawInput,
          onValueChange = { rawInput = it },
          minLines = 5,
          maxLines = 9,
          placeholder = {
            Text(
              text = "(A0412/26 NOTAMN\nQ) UTAA/QMRLC/IV/NBO/A/000/999/\nA) ${station.icao} B) 2612070600 C) 2612071800\nE) RWY 35L CLSD DUE MAINT)",
              fontSize = 11.sp,
              fontFamily = FontFamily.Monospace,
            )
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("notam_import_input"),
        )
      }
    },
    confirmButton = {
      Button(
        enabled = rawInput.isNotBlank(),
        onClick = { onApply(rawInput) },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("notam_import_submit"),
      ) {
        Text(
          text = LocalizationManager.pick(lang, "Разобрать NOTAM", "Parse NOTAMs", "NOTAM Derňe"),
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(LocalizationManager.pick(lang, "Отмена", "Cancel", "Ýatyr"))
      }
    },
  )
}
