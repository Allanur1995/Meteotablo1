package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.TafHourlyBlock
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun TafTimelineBar(
  blocks: List<TafHourlyBlock>,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val scrollState = rememberScrollState()

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(palette.panelSurface)
      .border(1.dp, palette.border, RoundedCornerShape(8.dp))
      .padding(8.dp),
  ) {
    Text(
      text = tr("TAF · Почасовая шкала прогноза (VFR / MVFR / IFR)", "TAF · Hourly Forecast Timeline (VFR / MVFR / IFR)"),
      color = palette.metarAmber,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      fontFamily = FontFamily.Monospace,
    )
    Spacer(modifier = Modifier.height(6.dp))

    if (blocks.isEmpty()) {
      Text(
        text = tr("Нет активных периодов TAF для шкалы", "No active TAF periods for timeline"),
        color = palette.textSecondary,
        fontSize = 11.sp,
      )
    } else {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(scrollState),
      ) {
        blocks.forEach { block ->
          val catColor = flightCategoryColor(block.category)
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .width(72.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(palette.fieldBackground)
              .border(1.dp, catColor, RoundedCornerShape(6.dp))
              .padding(4.dp),
          ) {
            Text(
              text = block.hourLabel,
              color = palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(catColor),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = block.category.code,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = block.description,
              color = palette.textSecondary,
              fontSize = 9.sp,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}
