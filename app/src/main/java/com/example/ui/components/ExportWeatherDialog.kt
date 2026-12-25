package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.WeatherExportPayload
import com.example.domain.WeatherReportFormatter
import com.example.export.AndroidWeatherReportExporter
import com.example.model.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun ExportWeatherDialog(
  payload: WeatherExportPayload,
  onExportLogged: (String) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current

  val summaryText = remember(payload, lang) {
    WeatherReportFormatter.buildTextSummary(payload, language = lang)
  }
  val baseFileName = remember(payload) {
    WeatherReportFormatter.suggestedFileBaseName(payload.station, payload.weather)
  }

  var statusMessage by remember { mutableStateOf<String?>(null) }
  var isErrorStatus by remember { mutableStateOf(false) }

  val pdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri != null) {
      val result = AndroidWeatherReportExporter.exportPdfToUri(context, uri, payload, lang)
      result.onSuccess {
        val msg = com.example.domain.LocalizationManager.pick(
          lang,
          "PDF-сводка ${payload.station.icao} сохранена",
          "PDF summary ${payload.station.icao} saved",
          "${payload.station.icao} PDF hasabaty ýatda saklandy",
        )
        statusMessage = msg
        isErrorStatus = false
        onExportLogged(msg)
      }.onFailure { err ->
        val msg = com.example.domain.LocalizationManager.pick(
          lang,
          "Ошибка сохранения PDF: ${err.message ?: "неизвестная ошибка"}",
          "PDF save error: ${err.message ?: "unknown error"}",
          "PDF ýatda saklama ýalňyşlygy: ${err.message ?: "näbelli ýalňyşlyk"}",
        )
        statusMessage = msg
        isErrorStatus = true
        onExportLogged(msg)
      }
    }
  }

  val txtLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/plain"),
  ) { uri ->
    if (uri != null) {
      val result = AndroidWeatherReportExporter.exportTextToUri(context, uri, payload, lang)
      result.onSuccess {
        val msg = com.example.domain.LocalizationManager.pick(
          lang,
          "Текстовая сводка ${payload.station.icao} сохранена",
          "Text summary ${payload.station.icao} saved",
          "${payload.station.icao} tekst hasabaty ýatda saklandy",
        )
        statusMessage = msg
        isErrorStatus = false
        onExportLogged(msg)
      }.onFailure { err ->
        val msg = com.example.domain.LocalizationManager.pick(
          lang,
          "Ошибка сохранения TXT: ${err.message ?: "неизвестная ошибка"}",
          "TXT save error: ${err.message ?: "unknown error"}",
          "TXT ýatda saklama ýalňyşlygy: ${err.message ?: "näbelli ýalňyşlyk"}",
        )
        statusMessage = msg
        isErrorStatus = true
        onExportLogged(msg)
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = tr(
            "Экспорт сводки · ${payload.station.icao}",
            "Export Summary · ${payload.station.icao}",
            "Hasabat eksporty · ${payload.station.icao}",
          ),
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp,
        )
        Text(
          text = tr(
            "Текущая погода, ВПП и тренды 24ч в PDF или TXT",
            "Current weather, runways & 24h trends in PDF or TXT",
            "Häzirki howa, UGZ we 24s trendler PDF ýa-da TXT görnüşinde",
          ),
          color = palette.textSecondary,
          fontSize = 12.sp,
        )
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .testTag("export_report_dialog"),
      ) {
        if (statusMessage != null) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .semantics(mergeDescendants = true) {}
              .testTag("export_status_message")
              .background(
                if (isErrorStatus) palette.tailwindNegative.copy(alpha = 0.14f)
                else palette.headwindPositive.copy(alpha = 0.14f),
                RoundedCornerShape(4.dp),
              )
              .border(
                1.dp,
                if (isErrorStatus) palette.tailwindNegative else palette.headwindPositive,
                RoundedCornerShape(4.dp),
              )
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = statusMessage.orEmpty(),
              color = if (isErrorStatus) palette.tailwindNegative else palette.headwindPositive,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        // Primary Save Buttons (PDF & TXT)
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Button(
            onClick = { pdfLauncher.launch("$baseFileName.pdf") },
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("export_save_pdf_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.PictureAsPdf,
              contentDescription = tr("Сохранить в PDF", "Save as PDF", "PDF görnüşinde ýatda sakla"),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("PDF", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }

          Button(
            onClick = { txtLauncher.launch("$baseFileName.txt") },
            colors = ButtonDefaults.buttonColors(
              containerColor = palette.buttonActiveBackground,
              contentColor = palette.textPrimary,
            ),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("export_save_txt_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Description,
              contentDescription = tr("Сохранить в TXT", "Save as TXT", "TXT görnüşinde ýatda sakla"),
              tint = palette.metarAmber,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("TXT", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
          }
        }

        // One-tap Shift Briefing PDF Share button
        OutlinedButton(
          onClick = {
            AndroidWeatherReportExporter.shareShiftBriefingPdf(context, payload, lang)
              .onSuccess {
                val msg = com.example.domain.LocalizationManager.pick(
                  lang,
                  "PDF-брифинг смены ${payload.station.icao} готов к отправке",
                  "PDF shift briefing ${payload.station.icao} ready to share",
                  "${payload.station.icao} PDF çalşyk brifingi ibermäge taýýar",
                )
                statusMessage = msg
                isErrorStatus = false
                onExportLogged(msg)
              }
              .onFailure { err ->
                val msg = com.example.domain.LocalizationManager.pick(
                  lang,
                  "Ошибка отправки PDF: ${err.message ?: ""}",
                  "PDF share error: ${err.message ?: ""}",
                  "PDF paýlaşmak ýalňyşlygy: ${err.message ?: ""}",
                )
                statusMessage = msg
                isErrorStatus = true
                onExportLogged(msg)
              }
          },
          shape = RoundedCornerShape(4.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("export_share_pdf_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.PictureAsPdf,
            contentDescription = tr("Поделиться PDF-брифингом", "Share PDF Briefing", "PDF brifingini paýlaş"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = tr("Отправить PDF-брифинг смены", "Share Shift Briefing (PDF)", "Çalşyk brifingini ibermek (PDF)"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        // Quick Copy & Share Actions
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = {
              clipboardManager.setText(AnnotatedString(summaryText))
              statusMessage = com.example.domain.LocalizationManager.pick(
                lang,
                "Текстовая сводка ${payload.station.icao} скопирована в буфер",
                "Text summary ${payload.station.icao} copied to clipboard",
                "${payload.station.icao} tekst hasabaty göçürildi",
              )
              isErrorStatus = false
            },
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("export_copy_summary_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.ContentCopy,
              contentDescription = tr("Копировать сводку", "Copy summary", "Hasabaty göçür"),
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(tr("Копировать", "Copy", "Göçür"), fontSize = 12.sp)
          }

          OutlinedButton(
            onClick = {
              runCatching {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "METEO ${payload.station.icao} (${payload.weather.observationTimeUtc})")
                  putExtra(Intent.EXTRA_TEXT, summaryText)
                }
                context.startActivity(
                  Intent.createChooser(
                    shareIntent,
                    com.example.domain.LocalizationManager.pick(
                      lang,
                      "Поделиться сводкой ${payload.station.icao}",
                      "Share summary ${payload.station.icao}",
                      "${payload.station.icao} hasabatyny paýlaş",
                    ),
                  ),
                )
              }.onFailure { err ->
                statusMessage = com.example.domain.LocalizationManager.pick(
                  lang,
                  "Не удалось открыть меню отправки: ${err.message ?: ""}",
                  "Unable to open share sheet: ${err.message ?: ""}",
                  "Paýlaşmak menýusyny açyp bolmady: ${err.message ?: ""}",
                )
                isErrorStatus = true
              }
            },
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("export_share_summary_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Share,
              contentDescription = tr("Поделиться текстовой сводкой", "Share text summary", "Tekst hasabatyny paýlaş"),
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(tr("Поделиться", "Share", "Paýlaş"), fontSize = 12.sp)
          }
        }

        Text(
          text = tr("Предпросмотр отчёта:", "Report preview:", "Hasabatyň öňünden görnüşi:"),
          color = palette.textSecondary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
        )

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 90.dp, max = 140.dp)
            .background(palette.fieldBackground, RoundedCornerShape(4.dp))
            .border(1.dp, palette.border, RoundedCornerShape(4.dp))
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        ) {
          Text(
            text = summaryText,
            color = palette.textPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 15.sp,
            modifier = Modifier.testTag("export_summary_preview"),
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("export_close_button"),
      ) {
        Text(tr("Закрыть", "Close", "Ýapmak"))
      }
    },
  )
}
