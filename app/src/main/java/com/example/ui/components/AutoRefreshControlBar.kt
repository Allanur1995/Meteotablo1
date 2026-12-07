package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutoRefreshInterval
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoRefreshControlBar(
  autoRefreshEnabled: Boolean,
  autoRefreshIntervalMinutes: Int,
  nextAutoRefreshEpochMs: Long? = null,
  lastAutoRefreshUtc: String? = null,
  isLoading: Boolean = false,
  onToggleAutoRefresh: (Boolean) -> Unit,
  onSelectAutoRefreshInterval: (Int) -> Unit,
  onRefreshNow: () -> Unit,
  modifier: Modifier = Modifier,
  autoRefreshIntervalSeconds: Int = 0,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val resolvedInterval = AutoRefreshInterval.resolve(autoRefreshIntervalSeconds, autoRefreshIntervalMinutes)

  var nowMs by remember(nextAutoRefreshEpochMs, autoRefreshEnabled) {
    mutableLongStateOf(System.currentTimeMillis())
  }
  LaunchedEffect(autoRefreshEnabled, nextAutoRefreshEpochMs) {
    if (autoRefreshEnabled && nextAutoRefreshEpochMs != null) {
      while (true) {
        nowMs = System.currentTimeMillis()
        delay(1_000L)
      }
    }
  }

  val countdownText = remember(nextAutoRefreshEpochMs, autoRefreshEnabled, lang, nowMs) {
    AutoRefreshInterval.formatCountdown(
      nextRefreshEpochMs = nextAutoRefreshEpochMs,
      enabled = autoRefreshEnabled,
      language = lang,
      nowMs = nowMs,
    )
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("metar_table_auto_refresh_bar")
      .background(palette.panelSurface)
      .border(1.dp, if (autoRefreshEnabled) palette.borderStrong else palette.border)
      .padding(horizontal = 10.dp, vertical = 8.dp),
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
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (autoRefreshEnabled) palette.headwindPositive else palette.textMuted),
        )
        Icon(
          imageVector = Icons.Filled.Sync,
          contentDescription = tr(
            "Автообновление таблиц METAR/TAF",
            "METAR/TAF tables auto-refresh",
            "METAR/TAF tablisalaryny awtotäzelemek",
          ),
          tint = if (autoRefreshEnabled) palette.metarAmber else palette.textMuted,
          modifier = Modifier.size(18.dp),
        )
        Column {
          Text(
            text = tr(
              "Автообновление таблиц METAR/TAF",
              "METAR/TAF Table Auto-Refresh",
              "METAR/TAF tablisa awtotäzeleme",
            ),
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
          )
          val syncSuffix = lastAutoRefreshUtc?.let {
            " · " + tr("синхр. $it", "synced $it", "täzel. $it")
          }.orEmpty()
          val statusDesc = if (autoRefreshEnabled) {
            val desc = resolvedInterval.localizedDescriptionLabel(lang)
            tr(
              "Каждые $desc$syncSuffix",
              "Every $desc$syncSuffix",
              "Her $desc$syncSuffix",
            )
          } else {
            tr(
              "Отключено (только вручную)$syncSuffix",
              "Paused (manual refresh)$syncSuffix",
              "Öçürilen (diňe elki)$syncSuffix",
            )
          }
          Text(
            text = statusDesc,
            color = palette.textSecondary,
            fontSize = 11.sp,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .testTag("metar_table_auto_refresh_countdown")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(
              1.dp,
              if (autoRefreshEnabled) palette.headwindPositive.copy(alpha = 0.65f) else palette.border,
              RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Schedule,
            contentDescription = null,
            tint = if (autoRefreshEnabled) palette.headwindPositive else palette.textMuted,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = if (autoRefreshEnabled && nextAutoRefreshEpochMs != null) {
              tr("След: $countdownText", "Next: $countdownText", "Indiki: $countdownText")
            } else {
              countdownText
            },
            color = if (autoRefreshEnabled) palette.headwindPositive else palette.textMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }

        Switch(
          checked = autoRefreshEnabled,
          onCheckedChange = onToggleAutoRefresh,
          modifier = Modifier.testTag("metar_table_auto_refresh_switch"),
        )
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      AutoRefreshInterval.entries.forEach { interval ->
        val isSelected = interval == resolvedInterval
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag("metar_table_auto_refresh_interval_${interval.tagKey}")
            .clip(RoundedCornerShape(4.dp))
            .background(
              when {
                isSelected && autoRefreshEnabled -> palette.buttonActiveBackground
                isSelected -> palette.buttonBackground
                else -> palette.secondaryFieldBackground
              },
            )
            .border(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = when {
                isSelected && autoRefreshEnabled -> palette.metarAmber
                isSelected -> palette.borderStrong
                else -> palette.border
              },
              shape = RoundedCornerShape(4.dp),
            )
            .clickable {
              onSelectAutoRefreshInterval(interval.stateCode)
              if (!autoRefreshEnabled) {
                onToggleAutoRefresh(true)
              }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Text(
            text = interval.localizedLabel(lang),
            color = when {
              isSelected && autoRefreshEnabled -> palette.metarAmber
              isSelected -> palette.textPrimary
              else -> palette.textSecondary
            },
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .heightIn(min = 48.dp)
          .testTag("metar_table_refresh_now_button")
          .clip(RoundedCornerShape(4.dp))
          .background(palette.buttonBackground)
          .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
          .clickable(onClick = onRefreshNow)
          .padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = tr("Обновить METAR/TAF сейчас", "Refresh METAR/TAF now", "METAR/TAF häzir täzele"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = tr("Обновить", "Refresh", "Täzele"),
          color = palette.textPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}
