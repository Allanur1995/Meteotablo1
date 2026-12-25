package com.example.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AviationWeatherGlossary
import com.example.domain.GlossaryCategory
import com.example.domain.WeatherAbbreviationEntry
import com.example.model.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun WeatherAbbreviationsScreen(
  isFullscreen: Boolean,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val palette = LocalMeteoPalette.current
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf(GlossaryCategory.ALL) }

  val filteredEntries = remember(query, selectedCategory) {
    AviationWeatherGlossary.filter(query = query, category = selectedCategory)
  }
  val listState = rememberLazyListState()
  LaunchedEffect(query, selectedCategory) {
    if (filteredEntries.isNotEmpty()) {
      listState.scrollToItem(0)
    }
  }

  val safeModifier = if (isFullscreen) {
    Modifier
  } else {
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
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
      // Header bar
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
              .testTag("abbreviations_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = tr("Назад", "Back", "Yza"),
              tint = palette.textPrimary,
            )
          }
          Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = palette.metarAmber,
            modifier = Modifier
              .size(20.dp)
              .padding(end = 2.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Column {
            Text(
              text = tr("Справочник сокращений METAR / TAF", "METAR / TAF Abbreviations Glossary", "METAR / TAF gysgaltmalar sözlügi"),
              color = palette.textPrimary,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = tr(
                "Явления погоды, облачность, RVR, состояние ВПП и торможение",
                "Weather, clouds, RVR, runway state & braking action",
                "Howa hadysalary, bulut, RVR, UGZ ýagdaýy we tormoz koeffisiyenti",
              ),
              color = palette.textSecondary,
              fontSize = 11.sp,
            )
          }
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.buttonActiveBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Text(
            text = "${filteredEntries.size} / ${AviationWeatherGlossary.entries.size}",
            color = palette.metarAmber,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("abbreviations_count_badge"),
          )
        }
      }

      // Search & Category filter panel
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .padding(10.dp),
      ) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it.take(40) },
          singleLine = true,
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = tr("Поиск сокращения", "Search abbreviation", "Gysgaltma gözle"),
              tint = palette.textSecondary,
            )
          },
          trailingIcon = {
            if (query.isNotEmpty()) {
              IconButton(
                onClick = { query = "" },
                modifier = Modifier
                  .size(48.dp)
                  .testTag("abbreviations_search_clear"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Clear,
                  contentDescription = tr("Очистить поиск", "Clear search", "Gözlegi arassala"),
                  tint = palette.textSecondary,
                )
              }
            }
          },
          placeholder = {
            Text(
              text = tr(
                "Поиск: TS, FG, CLRD, RWYCC, торможение, КСц, 91…",
                "Search: TS, FG, CLRD, RWYCC, braking, friction, 91…",
                "Gözle: TS, FG, CLRD, RWYCC, tormoz, sürtülme, 91…",
              ),
              fontSize = 12.5.sp,
            )
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("abbreviations_search_input"),
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        ) {
          val lang = LocalAppLanguage.current
          GlossaryCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("abbreviations_cat_${category.name}")
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) palette.buttonActiveBackground else palette.secondaryFieldBackground)
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) palette.metarAmber else palette.border,
                  shape = RoundedCornerShape(4.dp),
                )
                .clickable { selectedCategory = category }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = category.localizedTitle(lang),
                color = if (selected) palette.metarAmber else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }

      // Entries list
      if (filteredEntries.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .background(palette.panelSurface)
            .border(1.dp, palette.border)
            .padding(24.dp),
        ) {
          Text(
            text = tr("Ничего не найдено по запросу «$query»", "Nothing found for «$query»", "«$query» boýunça hiç zat tapylmady"),
            color = palette.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      } else {
        LazyColumn(
          state = listState,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("abbreviations_list"),
        ) {
          itemsIndexed(
            items = filteredEntries,
            key = { _, item -> "${item.category.name}_${item.code}" },
          ) { index, entry ->
            AbbreviationEntryCard(
              entry = entry,
              index = index,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AbbreviationEntryCard(
  entry: WeatherAbbreviationEntry,
  index: Int,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val borderColor = if (entry.isHazardous) palette.tailwindNegative.copy(alpha = 0.7f) else palette.border

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("abbreviations_card_$index")
      .background(palette.panelSurface, RoundedCornerShape(4.dp))
      .border(if (entry.isHazardous) 1.2.dp else 1.dp, borderColor, RoundedCornerShape(4.dp))
      .padding(12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(if (entry.isHazardous) palette.tailwindNegative.copy(alpha = 0.14f) else palette.buttonActiveBackground)
          .border(
            1.dp,
            if (entry.isHazardous) palette.tailwindNegative else palette.borderStrong,
            RoundedCornerShape(4.dp),
          )
          .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = entry.code,
          color = if (entry.isHazardous) palette.tailwindNegative else palette.metarAmber,
          fontSize = 13.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.localizedTitle(lang),
          color = palette.textPrimary,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = entry.category.localizedTitle(lang),
          color = palette.textMuted,
          fontSize = 10.5.sp,
        )
      }

      if (entry.isHazardous) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .background(palette.tailwindNegative.copy(alpha = 0.14f), RoundedCornerShape(3.dp))
            .border(0.8.dp, palette.tailwindNegative, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = tr("Опасное явление", "Hazardous phenomenon", "Howply hadysa"),
            tint = palette.tailwindNegative,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = tr("ОПАСНО / СМУ", "HAZARD / IMC", "HOWPLY"),
            color = palette.tailwindNegative,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }

    Text(
      text = entry.localizedDescription(lang),
      color = palette.textSecondary,
      fontSize = 12.5.sp,
      lineHeight = 17.sp,
    )

    if (entry.example.isNotBlank()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.fieldBackground, RoundedCornerShape(3.dp))
          .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Text(
          text = tr("Пример:", "Example:", "Mysal:"),
          color = palette.textMuted,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = entry.example,
          color = palette.textPrimary,
          fontSize = 11.5.sp,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}
