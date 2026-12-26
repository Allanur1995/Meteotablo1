package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.ApproachCategoryMinimum
import com.example.domain.Runway3dApproachAnalyzer
import com.example.domain.UnitConverter
import com.example.domain.WindShearRiskLevel
import com.example.model.AircraftTypePreset
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.RunwaySurfaceCondition
import com.example.model.WeatherAlertConfig
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalMeteoPalette
import com.example.ui.theme.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class Runway3dEnvironmentMode {
  NIGHT,
  DUSK,
  DAY,
}

enum class Runway3dCameraPreset(
  val yawDeg: Float,
  val pitchDeg: Float,
  val distanceMeters: Float,
) {
  FINAL_APPROACH(0f, 7.5f, 820f),
  TDZ_LOW(0f, 3.8f, 340f),
  TOWER_SIDE(28f, 16f, 690f),
  OVERHEAD_DRIFT(0f, 34f, 640f),
}

data class Projected3dPoint(
  val x: Float,
  val y: Float,
  val depth: Float,
  val scale: Float,
)

data class ApproachDriftMetrics(
  val runwayHeadingDeg: Int,
  val approachSpeedKt: Int,
  val headwindKt: Double,
  val signedCrosswindKt: Double,
  val absCrosswindKt: Double,
  val gustCrosswindKt: Double?,
  val crabAngleDeg: Double,
  val crabHeadingDeg: Int,
  val effectiveCrosswindLimitKt: Double,
  val isLimitExceeded: Boolean,
  val papiWhiteFlags: List<Boolean>,
)

object Runway3dMath {
  const val RUNWAY_LENGTH_M = 2800f
  const val RUNWAY_HALF_WIDTH_M = 22.5f
  const val TDZ_LENGTH_M = 900f

  fun defaultApproachSpeedKt(preset: AircraftTypePreset): Int = when (preset) {
    AircraftTypePreset.CESSNA_172 -> 65
    AircraftTypePreset.AN_2 -> 60
    AircraftTypePreset.PIPER_PA28 -> 65
    AircraftTypePreset.BEECH_KING_AIR -> 105
    AircraftTypePreset.ATR_72 -> 115
    AircraftTypePreset.B737 -> 136
    AircraftTypePreset.B738 -> 140
    AircraftTypePreset.A320_B737 -> 138
    AircraftTypePreset.B773 -> 148
    AircraftTypePreset.B777_WIDE -> 148
    AircraftTypePreset.CUSTOM -> 125
  }

  /**
   * Computes 4-lamp PAPI state from inner (closest to runway) to outer lamp.
   * Standard 3.0° glideslope yields 2 white / 2 red.
   */
  fun computePapiLights(glideAngleDeg: Float): List<Boolean> {
    val whiteCount = when {
      glideAngleDeg >= 3.5f -> 4
      glideAngleDeg >= 3.17f -> 3
      glideAngleDeg >= 2.83f -> 2
      glideAngleDeg >= 2.5f -> 1
      else -> 0
    }
    return List(4) { idx -> idx < whiteCount }
  }

  fun computeApproachDrift(
    runwayHeadingDeg: Int,
    wind: WindData,
    alertConfig: WeatherAlertConfig,
    glideAngleDeg: Float = 3.0f,
  ): ApproachDriftMetrics {
    val comps = calculateRunwayWindComponents(runwayHeadingDeg, wind)
    val preset = AircraftTypePreset.fromId(alertConfig.aircraftTypeId)
    val vApp = defaultApproachSpeedKt(preset).coerceAtLeast(50)
    // Wind blowing from right (+signedCrosswindKt) requires crabbing RIGHT (+WCA)
    val sinCrab = (comps.signedCrosswindKt / vApp.toDouble()).coerceIn(-0.65, 0.65)
    val crabDeg = Math.toDegrees(asin(sinCrab))
    val crabHdg = normalizeRunwayHeading((runwayHeadingDeg + crabDeg).roundToInt())
    val effLimit = alertConfig.effectiveMaxCrosswindKt()
    val exceeded = alertConfig.isCrosswindExceeded(comps.crosswindKt, comps.gustCrosswindKt)
    return ApproachDriftMetrics(
      runwayHeadingDeg = comps.runwayHeadingDeg,
      approachSpeedKt = vApp,
      headwindKt = comps.headwindKt,
      signedCrosswindKt = comps.signedCrosswindKt,
      absCrosswindKt = comps.crosswindKt,
      gustCrosswindKt = comps.gustCrosswindKt,
      crabAngleDeg = crabDeg,
      crabHeadingDeg = crabHdg,
      effectiveCrosswindLimitKt = effLimit,
      isLimitExceeded = exceeded,
      papiWhiteFlags = computePapiLights(glideAngleDeg),
    )
  }

  /**
   * Projects a 3D world point (x=lateral m, y=elevation m, z=forward distance m from threshold)
   * onto canvas coordinates using a yaw/pitch orbit camera anchored above the TDZ center.
   */
  fun project(
    worldX: Float,
    worldY: Float,
    worldZ: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    yawDeg: Float,
    pitchDeg: Float,
    cameraDistanceM: Float,
    targetZ: Float = 260f,
    fovDeg: Float = 50f,
  ): Projected3dPoint? {
    val yawRad = yawDeg * PI.toFloat() / 180f
    val pitchRad = pitchDeg * PI.toFloat() / 180f

    // Orbit camera around (0, 0, targetZ)
    val relX = worldX
    val relY = worldY
    val relZ = worldZ - targetZ

    // Rotate by -yaw around Y axis
    val cosY = cos(-yawRad)
    val sinY = sin(-yawRad)
    val rx = relX * cosY - relZ * sinY
    val rz = relX * sinY + relZ * cosY

    // Translate camera back along Z
    val tz = rz + cameraDistanceM
    // Rotate by pitch around X axis
    val cosP = cos(pitchRad)
    val sinP = sin(pitchRad)
    val camY = sinP * cameraDistanceM
    val ry = relY - camY

    val finalY = ry * cosP + tz * sinP
    val finalZ = -ry * sinP + tz * cosP

    if (finalZ <= 12f) return null

    val focalPx = (viewportHeight * 0.5f) / tan((fovDeg * 0.5f) * PI.toFloat() / 180f)
    val scale = focalPx / finalZ
    val sx = viewportWidth * 0.5f + rx * scale
    val sy = viewportHeight * 0.62f - finalY * scale
    return Projected3dPoint(x = sx, y = sy, depth = finalZ, scale = scale)
  }
}

@Composable
fun Runway3dLightingPreviewDialog(
  station: AirportStation,
  weather: DecodedWeather,
  runwayDesignator: String,
  runwayHeadingDeg: Int,
  alertConfig: WeatherAlertConfig,
  windUnit: WindSpeedUnit,
  isNightMode: Boolean,
  onSelectSurfaceCondition: (RunwaySurfaceCondition) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalMeteoPalette.current
  val lang = LocalAppLanguage.current
  val textMeasurer = rememberTextMeasurer()

  var envMode by remember(isNightMode) {
    mutableStateOf(if (isNightMode) Runway3dEnvironmentMode.NIGHT else Runway3dEnvironmentMode.DUSK)
  }
  var yawDeg by remember { mutableFloatStateOf(Runway3dCameraPreset.FINAL_APPROACH.yawDeg) }
  var pitchDeg by remember { mutableFloatStateOf(Runway3dCameraPreset.FINAL_APPROACH.pitchDeg) }
  var distanceM by remember { mutableFloatStateOf(Runway3dCameraPreset.FINAL_APPROACH.distanceMeters) }
  var showDriftVectors by remember { mutableStateOf(true) }
  var animateApproach by remember { mutableStateOf(true) }
  var selectedCat by remember { mutableStateOf(ApproachCategoryMinimum.CAT_I) }
  var showSideProfile by remember { mutableStateOf(true) }

  val activeSurface = alertConfig.resolvedSurfaceCondition()
  // Map camera pitch roughly into glideslope angle when looking down final
  val displayGlideAngle = (pitchDeg * 0.42f).coerceIn(1.5f, 5.2f)
  val metrics = remember(runwayHeadingDeg, weather.wind, alertConfig, displayGlideAngle) {
    Runway3dMath.computeApproachDrift(
      runwayHeadingDeg = runwayHeadingDeg,
      wind = weather.wind,
      alertConfig = alertConfig,
      glideAngleDeg = displayGlideAngle,
    )
  }
  val catEval = remember(selectedCat, weather) {
    Runway3dApproachAnalyzer.evaluateCatMinimums(selectedCat, weather)
  }
  val shearEval = remember(weather) {
    Runway3dApproachAnalyzer.evaluateWindShear(weather)
  }

  val infinite = rememberInfiniteTransition(label = "rwy3dAnim")
  val strobePhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
    label = "alsStrobe",
  )
  val approachPhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
    label = "approachCycle",
  )
  val windFlowPhase by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
    label = "windRibbons",
  )

  val statusColor = when {
    metrics.isLimitExceeded -> palette.tailwindNegative
    metrics.absCrosswindKt >= metrics.effectiveCrosswindLimitKt * 0.75 -> palette.metarAmber
    else -> palette.headwindPositive
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth(0.96f)
        .widthIn(max = 860.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(palette.panelSurface)
        .border(1.4.dp, if (metrics.isLimitExceeded || shearEval.level == WindShearRiskLevel.SEVERE) palette.tailwindNegative else palette.borderStrong, RoundedCornerShape(10.dp))
        .verticalScroll(rememberScrollState())
        .padding(10.dp)
        .testTag("runway_3d_preview_dialog"),
    ) {
      // Header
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
            imageVector = Icons.Filled.ViewInAr,
            contentDescription = null,
            tint = palette.accentCyan,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = tr(
                "3D Огни ВПП и снос ветром · ${station.icao} RWY $runwayDesignator",
                "3D TDZ Lighting & Crosswind Drift · ${station.icao} RWY $runwayDesignator",
                "3D UGZ çyralary we şemal süýşmesi · ${station.icao} RWY $runwayDesignator",
              ),
              color = palette.textPrimary,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = tr(
                "Сведение пальцев: масштаб · Перетаскивание: обзор · PAPI реагирует на глиссаду",
                "Pinch to zoom · Drag to orbit & tilt · PAPI reacts to camera glide angle",
                "Çümmükle: ýakynlaşdyr · Süýre: kamerany aýla · PAPI glissada görä işleýär",
              ),
              color = palette.textSecondary,
              fontSize = 10.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .testTag("runway_3d_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = tr("Закрыть 3D обзор", "Close 3D preview", "3D synlamany ýap"),
            tint = palette.textPrimary,
          )
        }
      }

      // Controls row: Camera presets + Environment mode + Wind vector toggle
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        val presets = listOf(
          Runway3dCameraPreset.FINAL_APPROACH to tr("Глиссада", "Final", "Glissada"),
          Runway3dCameraPreset.TDZ_LOW to tr("TDZ низко", "TDZ Low", "TDZ pes"),
          Runway3dCameraPreset.TOWER_SIDE to tr("Вышка", "Tower", "Diň"),
          Runway3dCameraPreset.OVERHEAD_DRIFT to tr("Снос сверху", "Drift Top", "Ýokardan"),
        )
        presets.forEach { (preset, label) ->
          val active = abs(yawDeg - preset.yawDeg) < 2f && abs(pitchDeg - preset.pitchDeg) < 1.5f
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("runway_3d_preset_${preset.name}")
              .clip(RoundedCornerShape(4.dp))
              .background(if (active) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(1.dp, if (active) palette.accentCyan else palette.border, RoundedCornerShape(4.dp))
              .clickable {
                yawDeg = preset.yawDeg
                pitchDeg = preset.pitchDeg
                distanceM = preset.distanceMeters
              }
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = label,
              color = if (active) palette.accentCyan else palette.textPrimary,
              fontSize = 11.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }

        // Environment toggle buttons
        val envItems = listOf(
          Triple(Runway3dEnvironmentMode.NIGHT, Icons.Filled.NightsStay, tr("Ночь", "Night", "Gije")),
          Triple(Runway3dEnvironmentMode.DUSK, Icons.Filled.WbTwilight, tr("Сумерки", "Dusk", "Iňrik")),
          Triple(Runway3dEnvironmentMode.DAY, Icons.Filled.LightMode, tr("День", "Day", "Gündiz")),
        )
        envItems.forEach { (mode, icon, label) ->
          val active = envMode == mode
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("runway_3d_env_${mode.name}")
              .clip(RoundedCornerShape(4.dp))
              .background(if (active) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(1.dp, if (active) palette.metarAmber else palette.border, RoundedCornerShape(4.dp))
              .clickable { envMode = mode }
              .padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Icon(icon, contentDescription = label, tint = if (active) palette.metarAmber else palette.textSecondary, modifier = Modifier.size(14.dp))
            Text(label, color = if (active) palette.metarAmber else palette.textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
          }
        }

        // Wind drift vectors toggle
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("runway_3d_vectors_toggle")
            .clip(RoundedCornerShape(4.dp))
            .background(if (showDriftVectors) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(1.dp, if (showDriftVectors) statusColor else palette.border, RoundedCornerShape(4.dp))
            .clickable { showDriftVectors = !showDriftVectors }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Icon(Icons.Filled.Air, contentDescription = null, tint = if (showDriftVectors) statusColor else palette.textSecondary, modifier = Modifier.size(14.dp))
          Text(
            text = tr("Вектор сноса", "Drift Vector", "Şemal ugry"),
            color = if (showDriftVectors) statusColor else palette.textPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        // CAT I / II / IIIA approach minimums selector
        ApproachCategoryMinimum.entries.forEach { cat ->
          val active = selectedCat == cat
          val catEvalChip = Runway3dApproachAnalyzer.evaluateCatMinimums(cat, weather)
          val chipColor = when {
            active && catEvalChip.isAboveMinimums -> palette.headwindPositive
            active && !catEvalChip.isAboveMinimums -> palette.tailwindNegative
            else -> palette.textPrimary
          }
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("runway_3d_cat_${cat.name}")
              .clip(RoundedCornerShape(4.dp))
              .background(if (active) palette.buttonActiveBackground else palette.secondaryFieldBackground)
              .border(1.dp, if (active) chipColor else palette.border, RoundedCornerShape(4.dp))
              .clickable { selectedCat = cat }
              .padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            Text(
              text = cat.label,
              color = chipColor,
              fontSize = 10.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
            )
          }
        }

        // Side-profile glideslope view toggle
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("runway_3d_profile_toggle")
            .clip(RoundedCornerShape(4.dp))
            .background(if (showSideProfile) palette.buttonActiveBackground else palette.secondaryFieldBackground)
            .border(1.dp, if (showSideProfile) palette.accentCyan else palette.border, RoundedCornerShape(4.dp))
            .clickable { showSideProfile = !showSideProfile }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, tint = if (showSideProfile) palette.accentCyan else palette.textSecondary, modifier = Modifier.size(14.dp))
          Text(
            text = tr("Профиль", "Profile", "Profil"),
            color = if (showSideProfile) palette.accentCyan else palette.textPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        // Cycle surface condition right inside 3D preview
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("runway_3d_surface_pill")
            .clip(RoundedCornerShape(4.dp))
            .background(palette.secondaryFieldBackground)
            .border(1.dp, palette.borderStrong, RoundedCornerShape(4.dp))
            .clickable {
              val next = when (activeSurface) {
                RunwaySurfaceCondition.DRY -> RunwaySurfaceCondition.WET
                RunwaySurfaceCondition.WET -> RunwaySurfaceCondition.SLUSH_SNOW
                RunwaySurfaceCondition.SLUSH_SNOW -> RunwaySurfaceCondition.ICE
                RunwaySurfaceCondition.ICE -> RunwaySurfaceCondition.DRY
              }
              onSelectSurfaceCondition(next)
            }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        ) {
          Text(
            text = "${activeSurface.localizedShortLabel(lang)} ${(activeSurface.factor * 100).toInt()}%",
            color = palette.textPrimary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
        }

        IconButton(
          onClick = { animateApproach = !animateApproach },
          modifier = Modifier
            .size(48.dp)
            .testTag("runway_3d_anim_toggle"),
        ) {
          Icon(
            imageVector = Icons.Filled.FlightLand,
            contentDescription = tr("Анимация захода", "Toggle approach animation", "Gonuwyň animasiýasy"),
            tint = if (animateApproach) palette.headwindPositive else palette.textSecondary,
          )
        }

        IconButton(
          onClick = {
            yawDeg = Runway3dCameraPreset.FINAL_APPROACH.yawDeg
            pitchDeg = Runway3dCameraPreset.FINAL_APPROACH.pitchDeg
            distanceM = Runway3dCameraPreset.FINAL_APPROACH.distanceMeters
          },
          modifier = Modifier
            .size(48.dp)
            .testTag("runway_3d_reset_camera"),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = tr("Сброс камеры", "Reset camera", "Kamerany başa al"),
            tint = palette.textSecondary,
          )
        }
      }

      // Main Interactive 3D Viewport
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(if (showSideProfile) 235.dp else 275.dp)
          .clip(RoundedCornerShape(8.dp))
          .clipToBounds()
          .border(1.dp, palette.borderStrong, RoundedCornerShape(8.dp))
          .pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
              yawDeg = (yawDeg + pan.x * 0.22f).coerceIn(-48f, 48f)
              pitchDeg = (pitchDeg + pan.y * 0.14f).coerceIn(3f, 42f)
              if (zoom != 1f) {
                distanceM = (distanceM / zoom).coerceIn(220f, 1400f)
              }
            }
          }
          .testTag("runway_3d_canvas_container"),
      ) {
        val visMeters = weather.visibilityMeters ?: 9999
        val fogAlpha = when {
          visMeters <= 550 -> 0.52f
          visMeters <= 1200 -> 0.34f
          visMeters <= 3000 -> 0.20f
          visMeters <= 6000 -> 0.08f
          else -> 0.0f
        }
        val lightBoost = when (envMode) {
          Runway3dEnvironmentMode.NIGHT -> 1.0f
          Runway3dEnvironmentMode.DUSK -> 0.85f
          Runway3dEnvironmentMode.DAY -> 0.58f
        }
        val wetReflectionAlpha = when (activeSurface) {
          RunwaySurfaceCondition.DRY -> 0.0f
          RunwaySurfaceCondition.WET -> 0.28f
          RunwaySurfaceCondition.SLUSH_SNOW -> 0.18f
          RunwaySurfaceCondition.ICE -> 0.42f
        }

        Canvas(
          modifier = Modifier
            .fillMaxSize()
            .testTag("runway_3d_lighting_canvas"),
        ) {
          val w = size.width
          val h = size.height
          if (w <= 4f || h <= 4f) return@Canvas

          fun proj(wx: Float, wy: Float, wz: Float): Projected3dPoint? =
            Runway3dMath.project(
              worldX = wx,
              worldY = wy,
              worldZ = wz,
              viewportWidth = w,
              viewportHeight = h,
              yawDeg = yawDeg,
              pitchDeg = pitchDeg,
              cameraDistanceM = distanceM,
            )

          // 1. Sky & Ground Atmosphere
          val skyColors = when (envMode) {
            Runway3dEnvironmentMode.NIGHT -> listOf(Color(0xFF040914), Color(0xFF0B1628), Color(0xFF132238))
            Runway3dEnvironmentMode.DUSK -> listOf(Color(0xFF0F1B35), Color(0xFF2B2D52), Color(0xFF7B4A3E))
            Runway3dEnvironmentMode.DAY -> listOf(Color(0xFF2A5C92), Color(0xFF6B9EC8), Color(0xFFBBD4E6))
          }
          val horizonY = (h * (0.36f + pitchDeg * 0.0085f)).coerceIn(h * 0.18f, h * 0.65f)
          drawRect(
            brush = Brush.verticalGradient(skyColors, startY = 0f, endY = horizonY),
            size = androidx.compose.ui.geometry.Size(w, horizonY),
          )
          val groundColors = when (envMode) {
            Runway3dEnvironmentMode.NIGHT -> listOf(Color(0xFF0C151D), Color(0xFF060B10))
            Runway3dEnvironmentMode.DUSK -> listOf(Color(0xFF1A2226), Color(0xFF0F1418))
            Runway3dEnvironmentMode.DAY -> listOf(Color(0xFF4A6347), Color(0xFF2E4030))
          }
          drawRect(
            brush = Brush.verticalGradient(groundColors, startY = horizonY, endY = h),
            topLeft = Offset(0f, horizonY),
            size = androidx.compose.ui.geometry.Size(w, h - horizonY),
          )

          // 2. Runway Asphalt Quad (0..2800m)
          val hw = Runway3dMath.RUNWAY_HALF_WIDTH_M
          val rLen = Runway3dMath.RUNWAY_LENGTH_M
          val asphaltNearL = proj(-hw, 0f, 0f)
          val asphaltNearR = proj(hw, 0f, 0f)
          val asphaltFarR = proj(hw, 0f, rLen)
          val asphaltFarL = proj(-hw, 0f, rLen)
          if (asphaltNearL != null && asphaltNearR != null && asphaltFarR != null && asphaltFarL != null) {
            val rwyPath = Path().apply {
              moveTo(asphaltNearL.x, asphaltNearL.y)
              lineTo(asphaltNearR.x, asphaltNearR.y)
              lineTo(asphaltFarR.x, asphaltFarR.y)
              lineTo(asphaltFarL.x, asphaltFarL.y)
              close()
            }
            val asphaltColor = when (activeSurface) {
              RunwaySurfaceCondition.DRY -> if (envMode == Runway3dEnvironmentMode.DAY) Color(0xFF3E454C) else Color(0xFF1A1F26)
              RunwaySurfaceCondition.WET -> if (envMode == Runway3dEnvironmentMode.DAY) Color(0xFF2D3642) else Color(0xFF111822)
              RunwaySurfaceCondition.SLUSH_SNOW -> Color(0xFF5D6975)
              RunwaySurfaceCondition.ICE -> Color(0xFF465E73)
            }
            drawPath(rwyPath, color = asphaltColor)
            drawPath(rwyPath, color = Color(0x6694A3B8), style = Stroke(width = 1.2f))

            // Runway shoulder lines
            val shL1 = proj(-hw + 1.5f, 0f, 0f)
            val shL2 = proj(-hw + 1.5f, 0f, rLen)
            val shR1 = proj(hw - 1.5f, 0f, 0f)
            val shR2 = proj(hw - 1.5f, 0f, rLen)
            if (shL1 != null && shL2 != null) drawLine(Color(0xBBFFFFFF), Offset(shL1.x, shL1.y), Offset(shL2.x, shL2.y), strokeWidth = 1.2f)
            if (shR1 != null && shR2 != null) drawLine(Color(0xBBFFFFFF), Offset(shR1.x, shR1.y), Offset(shR2.x, shR2.y), strokeWidth = 1.2f)
          }

          // 3. Runway Painted Markings (piano keys, centerline dashes, aiming points, TDZ bars)
          for (i in -5..5) {
            if (i == 0) continue
            val kx = i * 3.5f
            val p1 = proj(kx - 0.9f, 0.05f, 6f)
            val p2 = proj(kx + 0.9f, 0.05f, 6f)
            val p3 = proj(kx + 0.9f, 0.05f, 52f)
            val p4 = proj(kx - 0.9f, 0.05f, 52f)
            if (p1 != null && p2 != null && p3 != null && p4 != null) {
              drawPath(
                Path().apply {
                  moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close()
                },
                color = Color(0xCCFFFFFF),
              )
            }
          }
          // Centerline paint stripes
          for (zStart in 140..2700 step 110) {
            val c1 = proj(0f, 0.05f, zStart.toFloat())
            val c2 = proj(0f, 0.05f, (zStart + 55).toFloat())
            if (c1 != null && c2 != null) {
              drawLine(Color(0xBBFFFFFF), Offset(c1.x, c1.y), Offset(c2.x, c2.y), strokeWidth = (c1.scale * 1.1f).coerceIn(1f, 3.5f))
            }
          }
          // Aiming point blocks (300 m)
          listOf(-11f, 11f).forEach { ax ->
            val a1 = proj(ax - 3.5f, 0.05f, 290f)
            val a2 = proj(ax + 3.5f, 0.05f, 290f)
            val a3 = proj(ax + 3.5f, 0.05f, 345f)
            val a4 = proj(ax - 3.5f, 0.05f, 345f)
            if (a1 != null && a2 != null && a3 != null && a4 != null) {
              drawPath(
                Path().apply {
                  moveTo(a1.x, a1.y); lineTo(a2.x, a2.y); lineTo(a3.x, a3.y); lineTo(a4.x, a4.y); close()
                },
                color = Color(0xCCFFFFFF),
              )
            }
          }
          // Runway designator painted near threshold
          val desigPos = proj(0f, 0.2f, 96f)
          if (desigPos != null) {
            val txtSizeSp = (desigPos.scale * 10.5f).coerceIn(8f, 22f).sp
            val measured = textMeasurer.measure(
              runwayDesignator,
              TextStyle(
                color = Color(0xEEFFFFFF),
                fontSize = txtSizeSp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
              ),
            )
            drawText(measured, topLeft = Offset(desigPos.x - measured.size.width / 2f, desigPos.y - measured.size.height / 2f))
          }

          fun drawLightBulb(p: Projected3dPoint, color: Color, baseRadiusM: Float = 1.6f) {
            val r = (p.scale * baseRadiusM).coerceIn(1.2f, 6.2f)
            // Specular reflection streak on wet/icy runway
            if (wetReflectionAlpha > 0f && p.y > horizonY) {
              drawLine(
                color = color.copy(alpha = wetReflectionAlpha * lightBoost),
                start = Offset(p.x, p.y),
                end = Offset(p.x, (p.y + r * 4.5f).coerceAtMost(h)),
                strokeWidth = (r * 0.9f).coerceAtLeast(1f),
                cap = StrokeCap.Round,
              )
            }
            // Glow halo
            drawCircle(color = color.copy(alpha = 0.26f * lightBoost), radius = r * 2.8f, center = Offset(p.x, p.y))
            // Core lamp
            drawCircle(color = color.copy(alpha = 0.95f * lightBoost), radius = r, center = Offset(p.x, p.y))
            drawCircle(color = Color.White.copy(alpha = 0.85f * lightBoost), radius = (r * 0.45f).coerceAtLeast(0.6f), center = Offset(p.x, p.y))
          }

          // 4. ALSF-2 Approach Lighting System (z = -600..-30m) + Sequenced Rabbit Strobe
          val rabbitZ = -600f + strobePhase * 580f
          for (z in -600..-30 step 30) {
            val zf = z.toFloat()
            val isStrobeHot = abs(zf - rabbitZ) < 42f
            // Centerline 5-lamp barrette
            val barColor = if (isStrobeHot) Color(0xFFE0F7FF) else Color(0xFFFFF4D6)
            listOf(-4f, -2f, 0f, 2f, 4f).forEach { bx ->
              proj(bx, 0.6f, zf)?.let {
                drawLightBulb(it, barColor, if (isStrobeHot && bx == 0f) 3.4f else 1.25f)
              }
            }
            // Red side-row barrettes (last 300 m)
            if (z >= -270) {
              listOf(-18f, -15f, -12f, 12f, 15f, 18f).forEach { rx ->
                proj(rx, 0.6f, zf)?.let { drawLightBulb(it, Color(0xFFFF3B30), 1.35f) }
              }
            }
            // Wide crossbar at 300 m
            if (z == -300) {
              for (cx in -26..26 step 4) {
                proj(cx.toFloat(), 0.7f, zf)?.let { drawLightBulb(it, Color(0xFFFFF4D6), 1.4f) }
              }
            }
          }

          // 5. Green Threshold Lights (z = 0) & Red Runway End Lights (z = rLen)
          for (tx in -22..22 step 4) {
            proj(tx.toFloat(), 0.6f, 0f)?.let { drawLightBulb(it, Color(0xFF00E676), 1.65f) }
            proj(tx.toFloat(), 0.6f, rLen)?.let { drawLightBulb(it, Color(0xFFFF3B30), 1.55f) }
          }

          // 6. Touchdown Zone (TDZ) Dual 3-Bar High-Intensity Lights (z = 60..900m)
          for (z in 60..900 step 60) {
            val zf = z.toFloat()
            listOf(-11.5f, -9.5f, -7.5f, 7.5f, 9.5f, 11.5f).forEach { tx ->
              proj(tx, 0.3f, zf)?.let { drawLightBulb(it, Color(0xFFFFF9E6), 1.3f) }
            }
          }

          // 7. Runway Centerline Lights (distance-coded White -> Alt Red/White -> Red)
          for (z in 30..2760 step 60) {
            val rem = rLen - z
            val cColor = when {
              rem < 300f -> Color(0xFFFF3B30)
              rem < 900f && (z / 60) % 2 == 0 -> Color(0xFFFF3B30)
              else -> Color(0xFFFFF9E6)
            }
            proj(0f, 0.2f, z.toFloat())?.let { drawLightBulb(it, cColor, 1.15f) }
          }

          // 8. Runway Edge Lights (White -> Amber final 600 m)
          for (z in 0..2800 step 80) {
            val rem = rLen - z
            val eColor = if (rem <= 600f) Color(0xFFFFB300) else Color(0xFFFFF7E0)
            proj(-hw - 1.5f, 0.6f, z.toFloat())?.let { drawLightBulb(it, eColor, 1.45f) }
            proj(hw + 1.5f, 0.6f, z.toFloat())?.let { drawLightBulb(it, eColor, 1.45f) }
          }

          // 9. PAPI 4-Lamp Box (left side, z = 300 m)
          metrics.papiWhiteFlags.forEachIndexed { idx, isWhite ->
            val px = -hw - 10f - idx * 5.2f
            proj(px, 1.0f, 300f)?.let {
              drawLightBulb(it, if (isWhite) Color(0xFFFFFFFF) else Color(0xFFFF2D20), 2.3f)
            }
          }

          // 10. 3D Crosswind Drift Vector, Wind Ribbons, Track vs Heading & Approach Aircraft
          if (showDriftVectors) {
            // Animated crosswind stream ribbons blowing across the TDZ (pulsed by gusts)
            val xwSigned = metrics.signedCrosswindKt.toFloat()
            val windNormDir = if (abs(xwSigned) < 0.5f) 0f else if (xwSigned > 0f) -1f else 1f
            val gustSpread = shearEval.gustSpreadKt.toFloat()
            val gustPulseBoost = if (gustSpread > 0f) {
              gustSpread * (0.55f + 0.45f * sin(windFlowPhase * 2f * PI.toFloat()))
            } else {
              0f
            }
            // Note: Wind FROM right (+signedCrosswind) blows TO the left (-X)!
            if (windNormDir != 0f) {
              val baseRibbonColor = if (shearEval.level == WindShearRiskLevel.SEVERE) Color(0xFFFF3B30) else statusColor
              val ribbonColor = baseRibbonColor.copy(alpha = (0.68f + (if (gustSpread >= 10f) 0.24f * abs(sin(windFlowPhase * 2f * PI.toFloat())) else 0f)).coerceAtMost(0.95f))
              for (i in 0..5) {
                val zPos = 40f + i * 145f
                val progress = ((windFlowPhase + i * 0.17f) % 1f)
                val startX = (-windNormDir * 68f) + windNormDir * progress * 136f
                val endX = startX + windNormDir * (20f + (abs(xwSigned) + gustPulseBoost * 0.6f).coerceAtMost(48f))
                val rp1 = proj(startX, 14f, zPos)
                val rp2 = proj(endX, 14f, zPos)
                if (rp1 != null && rp2 != null) {
                  drawLine(
                    color = ribbonColor,
                    start = Offset(rp1.x, rp1.y),
                    end = Offset(rp2.x, rp2.y),
                    strokeWidth = if (gustSpread >= 12f) 3.1f else 2.4f,
                    cap = StrokeCap.Round,
                  )
                  drawCircle(color = ribbonColor, radius = if (gustSpread >= 12f) 3.8f else 3.2f, center = Offset(rp2.x, rp2.y))
                }
              }
            }

            // Track centerline vs Crabbed Heading vector from aircraft descending on glidepath
            val glideProg = if (animateApproach) approachPhase else 0.45f
            val acZ = -440f + glideProg * 680f // Descends from -440m toward +240m (TDZ!)
            val acY = ((320f - acZ) * 0.055f).coerceAtLeast(6f)
            // Track line projected down to TDZ
            val trkStart = proj(0f, acY, acZ)
            val trkEnd = proj(0f, 1.5f, acZ + 220f)
            if (trkStart != null && trkEnd != null) {
              drawLine(
                color = Color(0xFF38BDF8),
                start = Offset(trkStart.x, trkStart.y),
                end = Offset(trkEnd.x, trkEnd.y),
                strokeWidth = 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f),
              )
            }
            // Heading vector (crabbed into wind!)
            val crabRad = metrics.crabAngleDeg.toFloat() * PI.toFloat() / 180f
            val noseX = sin(crabRad) * 140f
            val noseZ = acZ + cos(crabRad) * 140f
            val hdgEnd = proj(noseX, acY - 4f, noseZ)
            if (trkStart != null && hdgEnd != null) {
              drawLine(
                color = Color(0xFFFFB74D),
                start = Offset(trkStart.x, trkStart.y),
                end = Offset(hdgEnd.x, hdgEnd.y),
                strokeWidth = 3.0f,
                cap = StrokeCap.Round,
              )
            }

            // 3D Crabbed Aircraft Silhouette (wings + tail fin)
            val wingSpan = 19f
            val cosC = cos(crabRad)
            val sinC = sin(crabRad)
            val leftW = proj(-wingSpan * cosC, acY, acZ + wingSpan * sinC)
            val rightW = proj(wingSpan * cosC, acY, acZ - wingSpan * sinC)
            val tailTop = proj(-sinC * 6f, acY + 6.5f, acZ - cosC * 6f)
            val nosePt = proj(sinC * 12f, acY, acZ + cosC * 12f)
            if (leftW != null && rightW != null && tailTop != null && nosePt != null && trkStart != null) {
              // Drop shadow onto runway centerline
              proj(0f, 0.2f, acZ)?.let { sh ->
                drawCircle(
                  color = Color.Black.copy(alpha = 0.45f),
                  radius = (sh.scale * 7f).coerceIn(3f, 16f),
                  center = Offset(sh.x, sh.y),
                )
              }
              drawLine(Color(0xFFFFFFFF), Offset(leftW.x, leftW.y), Offset(rightW.x, rightW.y), strokeWidth = 3.8f, cap = StrokeCap.Round)
              drawLine(Color(0xFFFFB74D), Offset(trkStart.x, trkStart.y), Offset(nosePt.x, nosePt.y), strokeWidth = 3.5f, cap = StrokeCap.Round)
              drawLine(Color(0xFF38BDF8), Offset(trkStart.x, trkStart.y), Offset(tailTop.x, tailTop.y), strokeWidth = 3.0f, cap = StrokeCap.Round)
              // Wingtip strobe nav lights (Red left, Green right)
              drawCircle(Color(0xFFFF3B30), radius = 3.2f, center = Offset(leftW.x, leftW.y))
              drawCircle(Color(0xFF00E676), radius = 3.2f, center = Offset(rightW.x, rightW.y))
            }
          }

          // 10b. 3D CAT I / II / IIIA Decision Height (DH) Gate Arch
          val gateZ = when (selectedCat) {
            ApproachCategoryMinimum.CAT_I -> -400f
            ApproachCategoryMinimum.CAT_II -> -235f
            ApproachCategoryMinimum.CAT_III -> -95f
          }
          val gateHeightM = when (selectedCat) {
            ApproachCategoryMinimum.CAT_I -> 36f
            ApproachCategoryMinimum.CAT_II -> 22f
            ApproachCategoryMinimum.CAT_III -> 13f
          }
          val gateHalfW = 30f
          val gateColor = when {
            !catEval.isAboveMinimums -> Color(0xFFFF3B30)
            selectedCat == ApproachCategoryMinimum.CAT_I -> Color(0xFFFFB74D)
            else -> Color(0xFF00E676)
          }
          val gBotL = proj(-gateHalfW, 0.5f, gateZ)
          val gBotR = proj(gateHalfW, 0.5f, gateZ)
          val gTopL = proj(-gateHalfW, gateHeightM, gateZ)
          val gTopR = proj(gateHalfW, gateHeightM, gateZ)
          if (gBotL != null && gBotR != null && gTopL != null && gTopR != null) {
            val gateVeil = Path().apply {
              moveTo(gBotL.x, gBotL.y)
              lineTo(gTopL.x, gTopL.y)
              lineTo(gTopR.x, gTopR.y)
              lineTo(gBotR.x, gBotR.y)
              close()
            }
            drawPath(gateVeil, color = gateColor.copy(alpha = if (catEval.isAboveMinimums) 0.08f else 0.16f))
            drawLine(gateColor.copy(alpha = 0.9f), Offset(gBotL.x, gBotL.y), Offset(gTopL.x, gTopL.y), strokeWidth = 2.4f)
            drawLine(gateColor.copy(alpha = 0.9f), Offset(gBotR.x, gBotR.y), Offset(gTopR.x, gTopR.y), strokeWidth = 2.4f)
            drawLine(
              color = gateColor,
              start = Offset(gTopL.x, gTopL.y),
              end = Offset(gTopR.x, gTopR.y),
              strokeWidth = 2.8f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
            )
            drawCircle(gateColor, radius = 3.8f, center = Offset(gTopL.x, gTopL.y))
            drawCircle(gateColor, radius = 3.8f, center = Offset(gTopR.x, gTopR.y))
            val dhTxt = textMeasurer.measure(
              "${selectedCat.label} DH ${selectedCat.dhFeet}'",
              TextStyle(color = gateColor, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold),
            )
            drawText(
              dhTxt,
              topLeft = Offset(
                ((gTopL.x + gTopR.x) * 0.5f - dhTxt.size.width * 0.5f).coerceIn(4f, w - dhTxt.size.width - 4f),
                (minOf(gTopL.y, gTopR.y) - dhTxt.size.height - 2f).coerceAtLeast(2f),
              ),
            )
          }

          // 10c. Wind Shear & Turbulence Vortex Overlay above Threshold / TDZ
          if (shearEval.isActive) {
            val shearColor = if (shearEval.level == WindShearRiskLevel.SEVERE) Color(0xFFFF3B30) else Color(0xFFFFB74D)
            val pulseAlpha = 0.35f + 0.35f * abs(sin(windFlowPhase * 2f * PI.toFloat()))
            listOf(-150f, 70f, 300f).forEachIndexed { idx, sz ->
              val phaseShift = (windFlowPhase + idx * 0.31f) * 2f * PI.toFloat()
              val vortexPath = Path()
              var started = false
              for (step in 0..16) {
                val frac = step / 16f
                val vx = -52f + frac * 104f
                val vy = 22f + sin(frac * 4f * PI.toFloat() + phaseShift) * (if (shearEval.level == WindShearRiskLevel.SEVERE) 11f else 7f)
                val vp = proj(vx, vy, sz)
                if (vp != null) {
                  if (!started) {
                    vortexPath.moveTo(vp.x, vp.y)
                    started = true
                  } else {
                    vortexPath.lineTo(vp.x, vp.y)
                  }
                }
              }
              if (started) {
                drawPath(
                  vortexPath,
                  color = shearColor.copy(alpha = pulseAlpha),
                  style = Stroke(width = if (shearEval.level == WindShearRiskLevel.SEVERE) 2.5f else 1.8f, cap = StrokeCap.Round),
                )
              }
            }
          }

          // 11. METAR Visibility Fog / Mist Veil
          if (fogAlpha > 0f) {
            val fogBase = if (envMode == Runway3dEnvironmentMode.NIGHT) Color(0xFF1C2733) else Color(0xFFDDE6EE)
            drawRect(
              brush = Brush.verticalGradient(
                colors = listOf(fogBase.copy(alpha = fogAlpha * 1.15f), fogBase.copy(alpha = fogAlpha * 0.2f)),
                startY = 0f,
                endY = h,
              ),
              size = androidx.compose.ui.geometry.Size(w, h),
            )
          }
        }

        // Top-left live camera, zoom distance & PAPI badge overlay
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xCC0A111A))
            .border(0.8.dp, Color(0x6694A3B8), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Text(
            text = String.format(Locale.US, "GS %.1f° · YAW %+.0f° · %dm", displayGlideAngle, yawDeg, distanceM.roundToInt()),
            color = Color(0xFFE2E8F0),
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          )
          // Mini PAPI indicator dots
          Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            metrics.papiWhiteFlags.forEach { isWhite ->
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(RoundedCornerShape(50))
                  .background(if (isWhite) Color.White else Color(0xFFFF3B30)),
              )
            }
          }
        }

        // Top-right Exceedance & CAT Minimums badge overlays
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(statusColor.copy(alpha = 0.22f))
              .border(1.dp, statusColor, RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
          ) {
            Text(
              text = if (metrics.isLimitExceeded) {
                tr("ПРЕВЫШЕНИЕ БОК.", "XW EXCEEDED", "GAP. ÇÄKDEN GEÇDI")
              } else {
                tr("В ДОПУСКЕ", "WITHIN LIMIT", "ÇÄGIŇ IÇINDE")
              },
              color = statusColor,
              fontSize = 9.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
          }

          val catBadgeColor = if (catEval.isAboveMinimums) Color(0xFF00E676) else Color(0xFFFF3B30)
          Box(
            modifier = Modifier
              .testTag("runway_3d_cat_status_badge")
              .clip(RoundedCornerShape(4.dp))
              .background(Color(0xCC0A111A))
              .border(1.dp, catBadgeColor, RoundedCornerShape(4.dp))
              .padding(horizontal = 7.dp, vertical = 2.dp),
          ) {
            Text(
              text = if (catEval.isAboveMinimums) {
                "${selectedCat.label}: ${tr("ВЫШЕ МИН.", "ABOVE MIN", "MIN. ÝOKARDA")}"
              } else {
                "${selectedCat.label}: ${tr("НИЖЕ МИН.", "BELOW MIN", "MIN. AŞAKDA")}"
              },
              color = catBadgeColor,
              fontSize = 9.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }

        // Bottom-left active wind shear warning pill
        if (shearEval.isActive) {
          val shearColor = if (shearEval.level == WindShearRiskLevel.SEVERE) Color(0xFFFF3B30) else Color(0xFFFFB74D)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(8.dp)
              .testTag("runway_3d_shear_badge")
              .clip(RoundedCornerShape(4.dp))
              .background(Color(0xDD1A0909))
              .border(1.dp, shearColor, RoundedCornerShape(4.dp))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = shearColor, modifier = Modifier.size(12.dp))
            Text(
              text = shearEval.localizedSummary(lang),
              color = shearColor,
              fontSize = 9.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
      }

      // Live Side-Profile Glideslope View
      if (showSideProfile) {
        RunwayGlideslopeProfileView(
          runwayDesignator = runwayDesignator,
          glideAngleDeg = displayGlideAngle,
          approachSpeedKt = metrics.approachSpeedKt,
          headwindKt = metrics.headwindKt,
          approachPhase = if (animateApproach) approachPhase else 0.45f,
          windFlowPhase = windFlowPhase,
          catEval = catEval,
          shearEval = shearEval,
        )
      }

      // Live Telemetry HUD Strip
      val wLbl = windUnit.localizedLabel(lang)
      val xwDisp = UnitConverter.convertWindFromKnots(metrics.absCrosswindKt, windUnit)
      val hwDisp = UnitConverter.convertWindFromKnots(abs(metrics.headwindKt), windUnit)
      val limDisp = UnitConverter.convertWindFromKnots(metrics.effectiveCrosswindLimitKt, windUnit)
      val hwTag = if (metrics.headwindKt >= 0.0) "HW" else "TW"
      val xwSide = when {
        metrics.signedCrosswindKt > 0.3 -> "R"
        metrics.signedCrosswindKt < -0.3 -> "L"
        else -> ""
      }
      val visText = weather.visibilityMeters?.let { if (it >= 9999) "10km+" else "${it}m" } ?: "--"

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .clip(RoundedCornerShape(6.dp))
          .background(palette.secondaryFieldBackground)
          .border(1.dp, palette.border, RoundedCornerShape(6.dp))
          .padding(horizontal = 10.dp, vertical = 7.dp)
          .testTag("runway_3d_telemetry_hud"),
      ) {
        HudMetricCell(
          label = tr("УГОЛ СНОСА", "CRAB (WCA)", "SÜÝŞME BURÇY"),
          value = String.format(Locale.US, "%+.1f°", metrics.crabAngleDeg),
          color = palette.metarAmber,
        )
        HudMetricCell(
          label = tr("КУРС ЗАХОДА", "HDG TO FLY", "UÇUŞ KURSY"),
          value = String.format(Locale.US, "%03d°", metrics.crabHeadingDeg),
          color = palette.accentCyan,
        )
        HudMetricCell(
          label = "Vapp",
          value = "${metrics.approachSpeedKt} kt",
          color = palette.textPrimary,
        )
        HudMetricCell(
          label = hwTag,
          value = String.format(Locale.US, "%.1f %s", hwDisp, wLbl),
          color = if (metrics.headwindKt >= 0.0) palette.headwindPositive else palette.tailwindNegative,
        )
        HudMetricCell(
          label = tr("БОК. ($xwSide)", "XW ($xwSide)", "GAP. ($xwSide)"),
          value = String.format(Locale.US, "%.1f/%.0f %s", xwDisp, limDisp, wLbl),
          color = statusColor,
        )
        HudMetricCell(
          label = tr("ВИДИМОСТЬ", "VIS", "GÖRÜNME"),
          value = visText,
          color = palette.textPrimary,
        )
        HudMetricCell(
          label = "${selectedCat.label} MIN",
          value = "DH ${selectedCat.dhFeet}' / ${selectedCat.minVisibilityMeters}m",
          color = if (catEval.isAboveMinimums) palette.headwindPositive else palette.tailwindNegative,
        )
        if (shearEval.isActive) {
          HudMetricCell(
            label = tr("СДВИГ", "SHEAR", "SÜÝŞME"),
            value = if (shearEval.hasRawWsToken) "WS" else "+${shearEval.gustSpreadKt} kt",
            color = if (shearEval.level == WindShearRiskLevel.SEVERE) palette.tailwindNegative else palette.metarAmber,
          )
        }
      }
    }
  }
}

@Composable
private fun HudMetricCell(
  label: String,
  value: String,
  color: Color,
) {
  val palette = LocalMeteoPalette.current
  Column(horizontalAlignment = Alignment.Start) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = 8.5.sp,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = value,
      color = color,
      fontSize = 11.5.sp,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
    )
  }
}
