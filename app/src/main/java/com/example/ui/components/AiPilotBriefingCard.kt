package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.LocalizationManager
import com.example.model.AppLanguage
import com.example.ui.theme.LocalMeteoPalette

@Composable
fun AiPilotBriefingCard(
  summaryText: String?,
  isLoading: Boolean,
  errorMessage: String?,
  language: AppLanguage,
  onGenerate: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("ai_briefing_card"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface),
    border = BorderStroke(1.dp, palette.accentCyan.copy(alpha = 0.45f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(palette.accentCyan.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = palette.accentCyan,
              modifier = Modifier.size(18.dp),
            )
          }
          Column {
            Text(
              text = LocalizationManager.pick(
                language,
                "AI Сводка Погоды для Пилота",
                "AI Pilot Briefing Summary",
                "AI Uçuşçy Howa Maglumaty",
              ),
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary,
            )
            Text(
              text = LocalizationManager.pick(
                language,
                "Краткая интерпретация METAR / TAF простым языком",
                "Plain-language situational summary of METAR & TAF",
                "METAR we TAF maglumatlarynyň düşnükli beýany",
              ),
              fontSize = 11.sp,
              color = palette.textSecondary,
            )
          }
        }

        FilledTonalButton(
          onClick = onGenerate,
          enabled = !isLoading,
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = palette.accentCyan.copy(alpha = 0.18f),
            contentColor = palette.accentCyan,
          ),
          modifier = Modifier.testTag("generate_ai_briefing_button"),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(15.dp),
              strokeWidth = 2.dp,
              color = palette.accentCyan,
            )
            Spacer(modifier = Modifier.width(6.dp))
          } else {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text(
            text = LocalizationManager.pick(
              language,
              if (summaryText == null) "Сформировать" else "Обновить",
              if (summaryText == null) "Generate" else "Refresh",
              if (summaryText == null) "Döret" else "Täzele",
            ),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(palette.fieldBackground)
          .padding(12.dp),
      ) {
        if (summaryText != null) {
          Text(
            text = summaryText,
            fontSize = 12.5.sp,
            color = palette.textPrimary,
            lineHeight = 19.sp,
            modifier = Modifier.testTag("ai_briefing_text"),
          )
        } else if (errorMessage != null && !errorMessage.contains("App Check", ignoreCase = true)) {
          Text(
            text = errorMessage,
            fontSize = 12.5.sp,
            color = palette.tailwindNegative,
            modifier = Modifier.testTag("ai_briefing_error"),
          )
        } else {
          Text(
            text = LocalizationManager.pick(
              language,
              "Нажмите кнопку «Сформировать», чтобы получить мгновенную интерпретацию METAR и TAF в понятном для пилота виде.",
              "Tap 'Generate' to get an instant plain-language pilot briefing interpreting the METAR and TAF stream.",
              "METAR we TAF maglumatlarynyň uçuşçy üçin düşnükli gysgaça beýanyny almak üçin «Döret» düwmesine basyň.",
            ),
            fontSize = 12.sp,
            color = palette.textSecondary,
            lineHeight = 17.sp,
            modifier = Modifier.testTag("ai_briefing_placeholder"),
          )
        }
      }
    }
  }
}
