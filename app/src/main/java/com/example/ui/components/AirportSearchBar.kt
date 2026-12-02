package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.AirportCatalog
import com.example.model.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr

@Composable
fun AirportSearchBar(
  currentIcao: String,
  favoriteIcaos: List<String>,
  isLoading: Boolean,
  onSelectStation: (String) -> Unit,
  compactMode: Boolean = false,
  isDetectingLocation: Boolean = false,
  detectedLocationSummary: String? = null,
  onDetectGpsLocation: () -> Unit = {},
  onFetchByCoordinates: (Double, Double) -> Unit = { _, _ -> },
  recentSearches: List<String> = emptyList(),
  onClearRecentSearches: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  var query by remember { mutableStateOf("") }
  var isFocused by remember { mutableStateOf(false) }
  var showCoordEntry by remember { mutableStateOf(false) }
  var latInput by remember { mutableStateOf("") }
  var lonInput by remember { mutableStateOf("") }
  var coordError by remember { mutableStateOf<String?>(null) }
  var locationPermissionDeniedHint by remember { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
    val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (fineGranted || coarseGranted) {
      locationPermissionDeniedHint = false
      onDetectGpsLocation()
    } else {
      locationPermissionDeniedHint = true
    }
  }

  fun requestGpsLocation() {
    val fineGranted = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarseGranted = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (fineGranted || coarseGranted) {
      locationPermissionDeniedHint = false
      onDetectGpsLocation()
    } else {
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
      )
    }
  }

  val normalizedLetters = remember(query) {
    query.trim().uppercase().filter { it.isLetterOrDigit() }.take(4)
  }
  val isValidIcao = normalizedLetters.length == 4 && normalizedLetters.all { it.isLetter() }
  val suggestions = remember(query, favoriteIcaos) {
    AirportCatalog.search(query = query, extraIcaos = favoriteIcaos)
  }
  val hasExactSuggestion = suggestions.any { it.icao.equals(normalizedLetters, ignoreCase = true) }

  fun submit(targetIcao: String? = null) {
    val candidate = (targetIcao ?: when {
      isValidIcao -> normalizedLetters
      suggestions.size == 1 && query.isNotBlank() -> suggestions.first().icao
      else -> null
    }) ?: return
    onSelectStation(candidate)
    query = ""
    isFocused = false
    focusManager.clearFocus()
    keyboardController?.hide()
  }

  fun submitCoordinates() {
    val parsedLat = latInput.trim().replace(',', '.').toDoubleOrNull()
    val parsedLon = lonInput.trim().replace(',', '.').toDoubleOrNull()
    if (parsedLat == null || parsedLon == null || parsedLat !in -90.0..90.0 || parsedLon !in -180.0..180.0) {
      coordError = com.example.domain.LocalizationManager.pick(
        lang,
        "Введите корректные координаты: широта -90..90, долгота -180..180",
        "Enter valid coordinates: latitude -90..90, longitude -180..180",
        "Dogry koordinatalary giriziň: giňlik -90..90, uzaklyk -180..180",
      )
      return
    }
    coordError = null
    focusManager.clearFocus()
    keyboardController?.hide()
    onFetchByCoordinates(parsedLat, parsedLon)
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("airport_icao_search_bar"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .background(palette.panelSurface)
        .border(
          width = 1.dp,
          color = if (isFocused) palette.borderStrong else palette.border,
        )
        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Search,
        contentDescription = tr("Поиск аэропорта по коду ICAO", "Search airport by ICAO code"),
        tint = if (isFocused || isValidIcao) palette.metarAmber else palette.textSecondary,
        modifier = Modifier.size(18.dp),
      )

      Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 40.dp)
          .background(palette.fieldBackground, RoundedCornerShape(3.dp))
          .border(0.8.dp, palette.border, RoundedCornerShape(3.dp))
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        if (query.isEmpty()) {
          Text(
            text = tr(
              "Поиск по ICAO (напр. UTAA, OMDB, KJFK)… Сейчас: $currentIcao",
              "Search by ICAO (e.g. UTAA, OMDB, KJFK)… Now: $currentIcao",
            ),
            color = palette.textMuted,
            fontSize = if (compactMode) 11.5.sp else 12.5.sp,
            maxLines = 1,
          )
        }
        BasicTextField(
          value = query,
          onValueChange = { raw ->
            query = raw.uppercase().take(24)
          },
          singleLine = true,
          textStyle = TextStyle(
            color = palette.textPrimary,
            fontSize = if (compactMode) 12.5.sp else 13.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          ),
          cursorBrush = SolidColor(palette.metarAmber),
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            imeAction = ImeAction.Search,
          ),
          keyboardActions = KeyboardActions(
            onSearch = { submit() },
          ),
          modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .testTag("airport_icao_search_input"),
        )
      }

      if (query.isNotEmpty()) {
        IconButton(
          onClick = { query = "" },
          modifier = Modifier
            .size(48.dp)
            .testTag("airport_icao_search_clear"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = tr("Очистить поиск ICAO", "Clear ICAO search"),
            tint = palette.textSecondary,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      val canSubmit = isValidIcao || (suggestions.size == 1 && query.isNotBlank())
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("airport_icao_search_submit")
          .clip(RoundedCornerShape(3.dp))
          .background(if (canSubmit) palette.buttonActiveBackground else palette.buttonBackground)
          .border(
            1.dp,
            if (canSubmit) palette.borderStrong else palette.border,
            RoundedCornerShape(3.dp),
          )
          .clickable(enabled = canSubmit) { submit() }
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.FlightTakeoff,
            contentDescription = tr("Загрузить погоду аэропорта", "Fetch airport weather"),
            tint = if (canSubmit) palette.metarAmber else palette.textMuted,
            modifier = Modifier.size(15.dp),
          )
        }
        Text(
          text = if (isValidIcao) "METAR $normalizedLetters" else tr("Найти", "Search"),
          color = if (canSubmit) palette.textPrimary else palette.textMuted,
          fontSize = 12.sp,
          fontWeight = if (canSubmit) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
        )
      }

      // GPS / Play Services Location button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("location_gps_detect_button")
          .clip(RoundedCornerShape(3.dp))
          .background(if (isDetectingLocation) palette.buttonActiveBackground else palette.buttonBackground)
          .border(1.dp, if (isDetectingLocation) palette.metarAmber else palette.border, RoundedCornerShape(3.dp))
          .clickable(enabled = !isDetectingLocation) { requestGpsLocation() }
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        if (isDetectingLocation) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = palette.metarAmber,
            modifier = Modifier.size(14.dp),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.MyLocation,
            contentDescription = tr("Определить аэропорт по GPS", "Detect nearest airport by GPS"),
            tint = palette.metarAmber,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = if (compactMode) "GPS" else tr("Моё место", "My Location"),
          color = palette.textPrimary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }

      // Manual Coordinates Toggle button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("coord_toggle_button")
          .clip(RoundedCornerShape(3.dp))
          .background(if (showCoordEntry) palette.buttonActiveBackground else palette.buttonBackground)
          .border(1.dp, if (showCoordEntry) palette.metarAmber else palette.border, RoundedCornerShape(3.dp))
          .clickable { showCoordEntry = !showCoordEntry }
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Explore,
          contentDescription = tr("Ввод широты и долготы", "Enter latitude and longitude"),
          tint = if (showCoordEntry) palette.metarAmber else palette.textSecondary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Lat/Lon",
          color = palette.textPrimary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }

    AnimatedVisibility(visible = recentSearches.isNotEmpty()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 8.dp, vertical = 4.dp)
          .testTag("recent_searches_row"),
      ) {
        Icon(
          imageVector = Icons.Filled.History,
          contentDescription = tr("Недавние запросы ICAO", "Recent ICAO searches"),
          tint = palette.metarAmber,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = tr("Недавние:", "Recent:"),
          color = palette.textSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
        )
        recentSearches.take(5).forEach { recentIcao ->
          val isCurrent = recentIcao.equals(currentIcao, ignoreCase = true)
          val cityLabel = AirportCatalog.findKnown(recentIcao)?.city
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("recent_search_chip_$recentIcao")
              .clip(RoundedCornerShape(4.dp))
              .background(
                if (isCurrent) palette.buttonActiveBackground else palette.secondaryFieldBackground,
              )
              .border(
                1.dp,
                if (isCurrent) palette.metarAmber else palette.border,
                RoundedCornerShape(4.dp),
              )
              .clickable { submit(recentIcao) }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = recentIcao,
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
            if (!cityLabel.isNullOrBlank()) {
              Text(
                text = cityLabel,
                color = palette.textPrimary,
                fontSize = 11.sp,
                maxLines = 1,
              )
            }
          }
        }
        IconButton(
          onClick = onClearRecentSearches,
          modifier = Modifier
            .size(48.dp)
            .testTag("recent_searches_clear"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = tr("Очистить недавние поиски", "Clear recent searches"),
            tint = palette.textMuted,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }

    if (locationPermissionDeniedHint) {
      Text(
        text = tr(
          "Для автоопределения аэропорта разрешите геолокацию или введите координаты Lat/Lon вручную.",
          "Allow location permission to auto-detect nearest airport, or enter Lat/Lon coordinates manually.",
        ),
        color = palette.metarAmber,
        fontSize = 11.sp,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.metarAmber)
          .padding(horizontal = 10.dp, vertical = 6.dp)
          .testTag("location_permission_hint"),
      )
    }

    if (!detectedLocationSummary.isNullOrBlank()) {
      Text(
        text = "${tr("Геолокация", "Location")}: $detectedLocationSummary",
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.secondaryFieldBackground)
          .border(0.8.dp, palette.border)
          .padding(horizontal = 10.dp, vertical = 4.dp)
          .testTag("detected_location_summary"),
      )
    }

    AnimatedVisibility(visible = showCoordEntry) {
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.borderStrong)
          .padding(8.dp)
          .testTag("coord_entry_panel"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          CoordinateField(
            value = latInput,
            onValueChange = { latInput = it },
            placeholder = tr("Широта (напр. 39.0933)", "Latitude (e.g. 39.0933)"),
            testTag = "coord_lat_input",
            modifier = Modifier.weight(1f),
          )
          CoordinateField(
            value = lonInput,
            onValueChange = { lonInput = it },
            placeholder = tr("Долгота (напр. 63.6133)", "Longitude (e.g. 63.6133)"),
            testTag = "coord_lon_input",
            modifier = Modifier.weight(1f),
          )
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("coord_fetch_button")
              .clip(RoundedCornerShape(3.dp))
              .background(palette.buttonActiveBackground)
              .border(1.dp, palette.metarAmber, RoundedCornerShape(3.dp))
              .clickable { submitCoordinates() }
              .padding(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Text(
              text = tr("По коорд.", "By Coords"),
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        coordError?.let { err ->
          Text(
            text = err,
            color = palette.tailwindNegative,
            fontSize = 11.sp,
            modifier = Modifier.testTag("coord_error_text"),
          )
        }
      }
    }

    AnimatedVisibility(visible = isFocused || query.isNotBlank()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.panelSurface)
          .border(1.dp, palette.border)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 8.dp, vertical = 6.dp)
          .testTag("airport_icao_suggestions_row"),
      ) {
        if (isValidIcao && !hasExactSuggestion) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("airport_search_suggestion_$normalizedLetters")
              .clip(RoundedCornerShape(4.dp))
              .background(palette.buttonActiveBackground)
              .border(1.dp, palette.metarAmber, RoundedCornerShape(4.dp))
              .clickable { submit(normalizedLetters) }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = "$normalizedLetters · ${tr("Загрузить METAR", "Fetch METAR")}",
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        suggestions.forEach { station ->
          val isCurrent = station.icao == currentIcao
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("airport_search_suggestion_${station.icao}")
              .clip(RoundedCornerShape(4.dp))
              .background(
                if (isCurrent) palette.buttonActiveBackground else palette.secondaryFieldBackground,
              )
              .border(
                1.dp,
                if (isCurrent) palette.borderStrong else palette.border,
                RoundedCornerShape(4.dp),
              )
              .clickable { submit(station.icao) }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = station.icao,
              color = palette.metarAmber,
              fontSize = 12.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text = station.localizedCity(lang),
              color = palette.textPrimary,
              fontSize = 11.5.sp,
            )
          }
        }

        if (suggestions.isEmpty() && !isValidIcao) {
          Text(
            text = tr(
              "Введите 4 буквы ICAO (например: KJFK, EGLL, UTAA)",
              "Enter 4 ICAO letters (e.g.: KJFK, EGLL, UTAA)",
            ),
            color = palette.textMuted,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CoordinateField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalMeteoPalette.current
  Box(
    contentAlignment = Alignment.CenterStart,
    modifier = modifier
      .heightIn(min = 44.dp)
      .background(palette.fieldBackground, RoundedCornerShape(3.dp))
      .border(1.dp, palette.border, RoundedCornerShape(3.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    if (value.isEmpty()) {
      Text(
        text = placeholder,
        color = palette.textMuted,
        fontSize = 11.5.sp,
        maxLines = 1,
      )
    }
    BasicTextField(
      value = value,
      onValueChange = { raw ->
        onValueChange(raw.filter { it.isDigit() || it == '.' || it == ',' || it == '-' }.take(12))
      },
      singleLine = true,
      textStyle = TextStyle(
        color = palette.textPrimary,
        fontSize = 12.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
      ),
      cursorBrush = SolidColor(palette.metarAmber),
      keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Decimal,
        imeAction = ImeAction.Done,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag(testTag),
    )
  }
}
