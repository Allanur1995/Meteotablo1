package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class RadarPhenomenonLayer(
  val id: String,
  val labelRu: String,
  val labelEn: String,
  val labelTk: String,
) {
  ALL("all", "Все явления", "All", "Ähli hadysalar"),
  PRECIPITATION("precip", "Осадки", "Precip", "Ygal"),
  CLOUDS_IR("clouds", "Облака / ИК", "Clouds / IR", "Bulut / IK"),
  WIND("wind", "Ветер", "Wind", "Şemal"),
  STORMS("storms", "Грозы / ⚡", "Storms / ⚡", "Ýyldyrym / ⚡"),
  PRESSURE_TEMP("pt", "Давл / T°", "Press / T°", "Basyş / T°"),
  SIGMET("sigmet", "SIGMET", "SIGMET", "SIGMET");

  fun localizedLabel(language: com.example.model.AppLanguage): String = when (language) {
    com.example.model.AppLanguage.RU -> labelRu
    com.example.model.AppLanguage.EN -> labelEn
    com.example.model.AppLanguage.TK -> labelTk
  }
}

enum class RadarSourceMode(
  val id: String,
  val shortLabel: String,
  val fullLabel: String,
  val requiresKey: Boolean = false,
) {
  AUTO("auto", "Авто", "Авто (RainViewer → LibreWXR → NASA GIBS + Open-Meteo, без ключа)"),
  RAINVIEWER("rainviewer", "RainViewer", "RainViewer (Радар + ИК облака до Z7, без ключа)"),
  LIBREWXR("librewxr", "LibreWXR", "LibreWXR (Глобальный радар + ИК + прогноз, без ключа)"),
  NASA_GIBS("nasa_gibs", "NASA GIBS", "NASA GIBS IMERG (Осадки со спутника + Open-Meteo, без ключа)"),
  OPENWEATHER("owm", "OWM (API)", "OpenWeatherMap (Слои осадков/облаков/ветра, нужен бесплатный API-ключ)", requiresKey = true);

  fun localizedShortLabel(language: com.example.model.AppLanguage): String = when (language) {
    com.example.model.AppLanguage.RU -> shortLabel
    com.example.model.AppLanguage.EN -> when (this) {
      AUTO -> "Auto"
      else -> shortLabel
    }
    com.example.model.AppLanguage.TK -> when (this) {
      AUTO -> "Awto"
      else -> shortLabel
    }
  }

  fun localizedFullLabel(language: com.example.model.AppLanguage): String = when (language) {
    com.example.model.AppLanguage.RU -> fullLabel
    com.example.model.AppLanguage.EN -> when (this) {
      AUTO -> "Auto (RainViewer → LibreWXR → NASA GIBS + Open-Meteo, no key)"
      RAINVIEWER -> "RainViewer (Radar + IR Clouds up to Z7, no key)"
      LIBREWXR -> "LibreWXR (Global Radar + IR + Forecast, no key)"
      NASA_GIBS -> "NASA GIBS IMERG (Satellite Precip + Open-Meteo, no key)"
      OPENWEATHER -> "OpenWeatherMap (Precip/Clouds/Wind layers, free API key)"
    }
    com.example.model.AppLanguage.TK -> when (this) {
      AUTO -> "Awto (RainViewer → LibreWXR → NASA GIBS + Open-Meteo, açarsyz)"
      RAINVIEWER -> "RainViewer (Radar + IK bulut Z7 çenli, açarsyz)"
      LIBREWXR -> "LibreWXR (Ählumumy radar + IK + çaklama, açarsyz)"
      NASA_GIBS -> "NASA GIBS IMERG (Hemra ygaly + Open-Meteo, açarsyz)"
      OPENWEATHER -> "OpenWeatherMap (Ygal/Bulut/Şemal gatlaklary, mugt API açar)"
    }
  }

  companion object {
    fun fromId(id: String?): RadarSourceMode =
      entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: AUTO
  }
}

data class RadarWeatherGridPoint(
  val latitude: Double,
  val longitude: Double,
  val label: String?,
  val temperatureC: Double?,
  val cloudCoverPct: Int?,
  val pressureMslHpa: Double?,
  val windSpeedKt: Double?,
  val windDirectionDeg: Int?,
  val windGustKt: Double?,
  val weatherCode: Int?,
  val capeJkg: Double?,
  val precipitationMm: Double?,
  val snowfallCm: Double?,
) {
  val isThunderstorm: Boolean
    get() = (weatherCode in setOf(95, 96, 99)) || ((capeJkg ?: 0.0) >= 650.0 && (cloudCoverPct ?: 0) >= 35)

  val hasLightning: Boolean
    get() = (weatherCode in setOf(95, 96, 99)) || ((capeJkg ?: 0.0) >= 900.0)

  val hasPrecipitation: Boolean
    get() = (precipitationMm ?: 0.0) > 0.05 || (snowfallCm ?: 0.0) > 0.01 ||
      (weatherCode in 51..67) || (weatherCode in 71..86) || (weatherCode in 95..99)

  val isSnowOrFreezing: Boolean
    get() = (snowfallCm ?: 0.0) > 0.01 || weatherCode in setOf(56, 57, 66, 67, 71, 73, 75, 77, 85, 86)

  val isFogOrMist: Boolean
    get() = weatherCode in setOf(45, 48)
}

data class RadarTileRequest(
  val url: String,
  val cacheKey: String,
  val fetchZ: Int,
  val fetchX: Int,
  val fetchY: Int,
  val subCol: Int,
  val subRow: Int,
  val subGridSize: Int,
)

data class RadarFrame(
  val timestampEpochSec: Long,
  val path: String,
  val timeUtcLabel: String,
  val isNowcast: Boolean,
  val maxTileZoom: Int = 7,
  val sourceMode: RadarSourceMode = RadarSourceMode.RAINVIEWER,
  val colorScheme: Int = 2,
  val tileOptions: String = "1_1",
  val customTileTemplate: String? = null,
  val layerKind: String = "radar",
  val owmLayer: String = "precipitation_new",
) {
  fun tileUrl(host: String, z: Int, x: Int, y: Int, owmApiKey: String = ""): String {
    return resolveTileRequest(host, z, x, y, owmApiKey).url
  }

  fun resolveTileRequest(
    host: String,
    z: Int,
    x: Int,
    y: Int,
    owmApiKey: String = "",
    owmLayerOverride: String? = null,
  ): RadarTileRequest {
    val safeMaxZ = maxTileZoom.coerceIn(1, 16)
    val fetchZ = z.coerceAtMost(safeMaxZ)
    val shift = (z - fetchZ).coerceAtLeast(0)
    val gridSize = 1 shl shift
    val nFetch = 1 shl fetchZ
    val fetchX = (((x shr shift) % nFetch) + nFetch) % nFetch
    val fetchY = (y shr shift).coerceIn(0, nFetch - 1)
    val subCol = if (shift == 0) 0 else x and (gridSize - 1)
    val subRow = if (shift == 0) 0 else y and (gridSize - 1)
    val resolvedOwmLayer = owmLayerOverride?.takeIf { it.isNotBlank() } ?: owmLayer

    val url = when {
      sourceMode == RadarSourceMode.OPENWEATHER -> {
        val cleanKey = owmApiKey.trim()
        "https://tile.openweathermap.org/map/$resolvedOwmLayer/$fetchZ/$fetchX/$fetchY.png?appid=$cleanKey"
      }
      !customTileTemplate.isNullOrBlank() -> {
        customTileTemplate
          .replace("{z}", fetchZ.toString())
          .replace("{x}", fetchX.toString())
          .replace("{y}", fetchY.toString())
      }
      else -> {
        val cleanHost = host.trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        "$cleanHost$cleanPath/256/$fetchZ/$fetchX/$fetchY/$colorScheme/$tileOptions.png"
      }
    }

    val key = if (layerKind == "radar" && resolvedOwmLayer == "precipitation_new") {
      "radar_${sourceMode.id}_${timestampEpochSec}_${fetchZ}_${fetchX}_${fetchY}"
    } else {
      "radar_${sourceMode.id}_${layerKind}_${resolvedOwmLayer}_${timestampEpochSec}_${fetchZ}_${fetchX}_${fetchY}"
    }
    return RadarTileRequest(
      url = url,
      cacheKey = key,
      fetchZ = fetchZ,
      fetchX = fetchX,
      fetchY = fetchY,
      subCol = subCol,
      subRow = subRow,
      subGridSize = gridSize,
    )
  }

  fun cacheKey(z: Int, x: Int, y: Int): String {
    val safeMaxZ = maxTileZoom.coerceIn(1, 16)
    val fetchZ = z.coerceAtMost(safeMaxZ)
    val shift = (z - fetchZ).coerceAtLeast(0)
    val nFetch = 1 shl fetchZ
    val fetchX = (((x shr shift) % nFetch) + nFetch) % nFetch
    val fetchY = (y shr shift).coerceIn(0, nFetch - 1)
    return if (layerKind == "radar" && owmLayer == "precipitation_new") {
      "radar_${sourceMode.id}_${timestampEpochSec}_${fetchZ}_${fetchX}_${fetchY}"
    } else {
      "radar_${sourceMode.id}_${layerKind}_${owmLayer}_${timestampEpochSec}_${fetchZ}_${fetchX}_${fetchY}"
    }
  }
}

data class RadarTimelineSnapshot(
  val host: String,
  val frames: List<RadarFrame>,
  val generatedAtMillis: Long,
  val sourceLabel: String = "RainViewer Weather Radar",
  val activeSourceMode: RadarSourceMode = RadarSourceMode.RAINVIEWER,
  val fallbackNotice: String? = null,
  val infraredFrames: List<RadarFrame> = emptyList(),
)

class WeatherRadarRepository(
  client: OkHttpClient? = null,
) {
  private val customClient: OkHttpClient? = client

  @Volatile
  private var cachedConfigVersion: Long = Long.MIN_VALUE

  @Volatile
  private var cachedClient: OkHttpClient? = client

  private val directFallbackClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    com.example.network.NetworkProxyHelper.applyProxy(
      OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS),
      externalOnly = true,
      forceDirect = true,
    ).build()
  }

  private fun activeClient(): OkHttpClient {
    customClient?.let { return it }
    val currentVersion = com.example.network.NetworkProxyHelper.configVersion
    val existing = cachedClient
    if (existing != null && cachedConfigVersion == currentVersion) {
      return existing
    }
    return synchronized(this) {
      val recheck = cachedClient
      val latestVersion = com.example.network.NetworkProxyHelper.configVersion
      if (recheck != null && cachedConfigVersion == latestVersion) {
        recheck
      } else {
        com.example.network.NetworkProxyHelper.applyProxy(
          OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS),
          externalOnly = true,
        ).build().also { created ->
          cachedConfigVersion = latestVersion
          cachedClient = created
        }
      }
    }
  }

  suspend fun fetchLatestTimeline(
    preferredSource: RadarSourceMode = RadarSourceMode.AUTO,
    owmApiKey: String = "",
    language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
  ): Result<RadarTimelineSnapshot> = withContext(Dispatchers.IO) {
    runCatching {
      when (preferredSource) {
        RadarSourceMode.NASA_GIBS -> buildNasaGibsSnapshot(language = language)
        RadarSourceMode.OPENWEATHER -> {
          val cleanKey = owmApiKey.trim()
          if (cleanKey.isBlank()) {
            error(
              com.example.domain.LocalizationManager.pick(
                language,
                "Укажите API-ключ OpenWeatherMap в окне «API» или выберите бесплатный источник (Авто / LibreWXR / NASA GIBS)",
                "Enter an OpenWeatherMap API key in «API» settings or pick a free source (Auto / LibreWXR / NASA GIBS)",
                "«API» penjiresinde OpenWeatherMap açaryny giriziň ýa-da mugt çeşme saýlaň (Awto / LibreWXR / NASA GIBS)",
              ),
            )
          }
          buildOpenWeatherSnapshot(cleanKey, language = language)
        }
        RadarSourceMode.LIBREWXR -> fetchLibreWxrSnapshot(language)
        RadarSourceMode.RAINVIEWER -> fetchRainViewerSnapshot(language)
        RadarSourceMode.AUTO -> fetchWithAutomaticFallback(language)
      }
    }
  }

  suspend fun fetchRegionalPhenomenaGrid(
    stations: List<com.example.model.AirportStation>,
    centerLat: Double,
    centerLon: Double,
    spanDeg: Double = 5.5,
  ): Result<List<RadarWeatherGridPoint>> = withContext(Dispatchers.IO) {
    runCatching {
      val clampedLat = centerLat.coerceIn(-75.0, 75.0)
      val clampedLon = centerLon.coerceIn(-175.0, 175.0)
      val halfSpan = spanDeg.coerceIn(1.8, 12.0)
      val step = (halfSpan / 2.0).coerceIn(0.8, 6.0)

      val targets = linkedMapOf<String, Pair<Pair<Double, Double>, String?>>()
      // First include up to 8 nearest stations around the camera center so airport weather matches exact coordinates
      stations
        .sortedBy { abs(it.latitude - clampedLat) + abs(it.longitude - clampedLon) }
        .take(8)
        .forEach { st ->
          val key = String.format(Locale.US, "%.2f,%.2f", st.latitude, st.longitude)
          targets[key] = (st.latitude to st.longitude) to st.icao
        }

      // Surround with 5x5 regional grid points so cloud shields, rain bands, winds & convection render smoothly
      val offsets = listOf(-2.0 * step, -step, 0.0, step, 2.0 * step)
      for (dLat in offsets) {
        for (dLon in offsets) {
          val lat = (clampedLat + dLat).coerceIn(-78.0, 78.0)
          val lon = (clampedLon + dLon * 1.2).coerceIn(-179.0, 179.0)
          val tooCloseToStation = targets.values.any { (coord, _) ->
            abs(coord.first - lat) < (step * 0.42) && abs(coord.second - lon) < (step * 0.42)
          }
          if (!tooCloseToStation && targets.size < 32) {
            val key = String.format(Locale.US, "%.2f,%.2f", lat, lon)
            targets[key] = (lat to lon) to null
          }
        }
      }

      val pointsList = targets.values.toList()
      if (pointsList.isEmpty()) return@runCatching emptyList()

      val latParam = pointsList.joinToString(",") { String.format(Locale.US, "%.3f", it.first.first) }
      val lonParam = pointsList.joinToString(",") { String.format(Locale.US, "%.3f", it.first.second) }
      val url = "https://api.open-meteo.com/v1/forecast" +
        "?latitude=$latParam&longitude=$lonParam" +
        "&current=temperature_2m,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,weather_code,cape,precipitation,snowfall" +
        "&wind_speed_unit=kn&timezone=UTC"
      val body = executeJsonGet(url, "Open-Meteo")
      parseOpenMeteoPhenomenaResponse(
        jsonBody = body,
        requestedPoints = pointsList.map { (coord, label) -> Triple(coord.first, coord.second, label) },
      )
    }
  }

  private fun fetchWithAutomaticFallback(
    language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
  ): RadarTimelineSnapshot {
    val rvAttempt = runCatching { fetchRainViewerSnapshot(language) }
    val rvSnap = rvAttempt.getOrNull()
    if (rvSnap != null && rvSnap.frames.isNotEmpty()) {
      return rvSnap
    }

    val lwAttempt = runCatching { fetchLibreWxrSnapshot(language) }
    val lwSnap = lwAttempt.getOrNull()
    if (lwSnap != null && lwSnap.frames.isNotEmpty()) {
      val reason = rvAttempt.exceptionOrNull()?.message?.take(60)
      return lwSnap.copy(
        fallbackNotice = if (reason != null) {
          com.example.domain.LocalizationManager.pick(
            language,
            "RainViewer недоступен ($reason) → LibreWXR + Open-Meteo (без ключа)",
            "RainViewer unavailable ($reason) → LibreWXR + Open-Meteo (no key)",
            "RainViewer elýeter däl ($reason) → LibreWXR + Open-Meteo (açarsyz)",
          )
        } else {
          com.example.domain.LocalizationManager.pick(
            language,
            "LibreWXR + Open-Meteo: радар, облака, ветер, грозы (без ключа)",
            "LibreWXR + Open-Meteo: radar, clouds, wind, storms (no key)",
            "LibreWXR + Open-Meteo: radar, bulut, şemal, ýyldyrym (açarsyz)",
          )
        },
      )
    }

    val reason = lwAttempt.exceptionOrNull()?.message ?: rvAttempt.exceptionOrNull()?.message
    return buildNasaGibsSnapshot(
      language = language,
      fallbackNotice = if (!reason.isNullOrBlank()) {
        com.example.domain.LocalizationManager.pick(
          language,
          "Живой радар ($reason) → NASA GIBS + Open-Meteo явления (без ключа)",
          "Live radar ($reason) → NASA GIBS + Open-Meteo phenomena (no key)",
          "Janly radar ($reason) → NASA GIBS + Open-Meteo hadysalary (açarsyz)",
        )
      } else {
        com.example.domain.LocalizationManager.pick(
          language,
          "NASA GIBS + Open-Meteo (осадки, облака, ветер, грозы, давление)",
          "NASA GIBS + Open-Meteo (precip, clouds, wind, storms, pressure)",
          "NASA GIBS + Open-Meteo (ygal, bulut, şemal, ýyldyrym, basyş)",
        )
      },
    )
  }

  private fun fetchRainViewerSnapshot(
    language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
  ): RadarTimelineSnapshot {
    val body = executeJsonGet(RAINVIEWER_MAPS_URL, "RainViewer")
    val snap = runCatching {
      parseRainViewerJson(body, sourceMode = RadarSourceMode.RAINVIEWER, language = language)
    }.getOrNull()
    if (snap == null || snap.frames.isEmpty()) {
      if (body.contains("api key", ignoreCase = true) || body.contains("required", ignoreCase = true)) {
        error(
          com.example.domain.LocalizationManager.pick(
            language,
            "RainViewer запросил API-ключ",
            "RainViewer requested an API key",
            "RainViewer API açaryny talap etdi",
          ),
        )
      }
      error(
        com.example.domain.LocalizationManager.pick(
          language,
          "RainViewer не вернул активных кадров",
          "RainViewer returned no active frames",
          "RainViewer işjeň kadr gaýtarmady",
        ),
      )
    }
    return snap
  }

  private fun fetchLibreWxrSnapshot(
    language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
  ): RadarTimelineSnapshot {
    val body = executeJsonGet(LIBREWXR_MAPS_URL, "LibreWXR")
    val snap = parseRainViewerJson(
      jsonBody = body,
      sourceMode = RadarSourceMode.LIBREWXR,
      defaultHost = LIBREWXR_HOST,
      sourceLabel = com.example.domain.LocalizationManager.pick(
        language,
        "LibreWXR Global Radar (без ключа)",
        "LibreWXR Global Radar (no key)",
        "LibreWXR Global Radar (açarsyz)",
      ),
      language = language,
    )
    if (snap.frames.isEmpty()) {
      error(
        com.example.domain.LocalizationManager.pick(
          language,
          "LibreWXR не вернул кадров",
          "LibreWXR returned no frames",
          "LibreWXR kadr gaýtarmady",
        ),
      )
    }
    return snap
  }

  private fun executeJsonGet(url: String, label: String): String {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", "Meteotablo/1.0")
      .get()
      .build()
    val primaryAttempt = runCatching { executeWithClient(activeClient(), req, label) }
    primaryAttempt.getOrNull()?.let { return it }
    val err = primaryAttempt.exceptionOrNull()!!
    if (customClient == null) {
      if (com.example.network.NetworkProxyHelper.activeConfig.proxyMode != ProxyMode.DIRECT &&
        com.example.network.NetworkProxyHelper.isProxyOrConnectFailure(err)
      ) {
        runCatching { executeWithClient(directFallbackClient, req, label) }.getOrNull()?.let { return it }
      }
      val urlRes = com.example.network.NetworkProxyHelper.executeHttpUrlConnection(
        urlString = url,
        bypassCustomServer = false,
        bypassLocalIp = false,
        timeoutMs = 12_000,
      )
      if (urlRes != null && urlRes.first in 200..299 && urlRes.second.isNotBlank()) {
        return urlRes.second
      }
    }
    throw err
  }

  private fun executeWithClient(httpClient: OkHttpClient, req: Request, label: String): String {
    httpClient.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        val hint = if (resp.code == 401 || resp.code == 403 || body.contains("api", ignoreCase = true)) {
          "$label: HTTP ${resp.code} (ограничение API)"
        } else {
          "$label: HTTP ${resp.code}"
        }
        error(hint)
      }
      if (body.isBlank()) {
        error("$label: пустой ответ")
      }
      return body
    }
  }

  companion object {
    const val RAINVIEWER_MAPS_URL = "https://api.rainviewer.com/public/weather-maps.json"
    const val LIBREWXR_MAPS_URL = "https://api.librewxr.net/public/weather-maps.json"
    const val LIBREWXR_HOST = "https://api.librewxr.net"
    const val NASA_GIBS_IMERG_TEMPLATE =
      "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/IMERG_Precipitation_Rate/default/default/GoogleMapsCompatible_Level6/{z}/{y}/{x}.png"

    fun nasaGibsCloudTopTemplate(nowMillis: Long = System.currentTimeMillis()): String {
      val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val dayStr = dateFmt.format(Date(nowMillis - 24L * 3600L * 1000L))
      return "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/MODIS_Terra_Cloud_Top_Temp_Day/default/$dayStr/GoogleMapsCompatible_Level6/{z}/{y}/{x}.png"
    }

    fun buildNasaGibsSnapshot(
      nowMillis: Long = System.currentTimeMillis(),
      fallbackNotice: String? = null,
      language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
    ): RadarTimelineSnapshot {
      val utcFmt = SimpleDateFormat("HH:mm'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val epochSec = nowMillis / 1000L
      val cloudTpl = nasaGibsCloudTopTemplate(nowMillis)
      return RadarTimelineSnapshot(
        host = "https://gibs.earthdata.nasa.gov",
        frames = listOf(
          RadarFrame(
            timestampEpochSec = epochSec,
            path = "/nasa_gibs/imerg",
            timeUtcLabel = "${utcFmt.format(Date(nowMillis))} (IMERG)",
            isNowcast = false,
            maxTileZoom = 6,
            sourceMode = RadarSourceMode.NASA_GIBS,
            customTileTemplate = NASA_GIBS_IMERG_TEMPLATE,
          ),
        ),
        infraredFrames = listOf(
          RadarFrame(
            timestampEpochSec = epochSec,
            path = "/nasa_gibs/cloud_top",
            timeUtcLabel = "${utcFmt.format(Date(nowMillis))} (IR Clouds)",
            isNowcast = false,
            maxTileZoom = 6,
            sourceMode = RadarSourceMode.NASA_GIBS,
            layerKind = "satellite",
            customTileTemplate = cloudTpl,
          ),
        ),
        generatedAtMillis = nowMillis,
        sourceLabel = com.example.domain.LocalizationManager.pick(
          language,
          "NASA GIBS · IMERG Precipitation (без ключа)",
          "NASA GIBS · IMERG Precipitation (no key)",
          "NASA GIBS · IMERG Ygal (açarsyz)",
        ),
        activeSourceMode = RadarSourceMode.NASA_GIBS,
        fallbackNotice = fallbackNotice,
      )
    }

    fun buildOpenWeatherSnapshot(
      owmApiKey: String,
      nowMillis: Long = System.currentTimeMillis(),
      language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
    ): RadarTimelineSnapshot {
      val utcFmt = SimpleDateFormat("HH:mm'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val epochSec = nowMillis / 1000L
      return RadarTimelineSnapshot(
        host = "https://tile.openweathermap.org",
        frames = listOf(
          RadarFrame(
            timestampEpochSec = epochSec,
            path = "/map/precipitation_new",
            timeUtcLabel = "${utcFmt.format(Date(nowMillis))} (OWM)",
            isNowcast = false,
            maxTileZoom = 10,
            sourceMode = RadarSourceMode.OPENWEATHER,
            owmLayer = "precipitation_new",
          ),
        ),
        infraredFrames = listOf(
          RadarFrame(
            timestampEpochSec = epochSec,
            path = "/map/clouds_new",
            timeUtcLabel = "${utcFmt.format(Date(nowMillis))} (OWM Clouds)",
            isNowcast = false,
            maxTileZoom = 10,
            sourceMode = RadarSourceMode.OPENWEATHER,
            layerKind = "satellite",
            owmLayer = "clouds_new",
          ),
        ),
        generatedAtMillis = nowMillis,
        sourceLabel = com.example.domain.LocalizationManager.pick(
          language,
          "OpenWeatherMap Multi-Layer (API-ключ)",
          "OpenWeatherMap Multi-Layer (API Key)",
          "OpenWeatherMap Multi-Layer (API açar)",
        ),
        activeSourceMode = RadarSourceMode.OPENWEATHER,
      )
    }

    fun parseRainViewerJson(
      jsonBody: String,
      nowMillis: Long = System.currentTimeMillis(),
      sourceMode: RadarSourceMode = RadarSourceMode.RAINVIEWER,
      defaultHost: String = "https://tilecache.rainviewer.com",
      language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
      sourceLabel: String = if (sourceMode == RadarSourceMode.LIBREWXR) {
        com.example.domain.LocalizationManager.pick(
          language,
          "LibreWXR Global Radar (без ключа)",
          "LibreWXR Global Radar (no key)",
          "LibreWXR Global Radar (açarsyz)",
        )
      } else {
        com.example.domain.LocalizationManager.pick(
          language,
          "RainViewer Weather Radar (до Z7, без ключа)",
          "RainViewer Weather Radar (to Z7, no key)",
          "RainViewer Howa Radary (Z7 çenli, açarsyz)",
        )
      },
    ): RadarTimelineSnapshot {
      val root = JSONObject(jsonBody)
      val host = root.optString("host", defaultHost)
        .trim()
        .ifBlank { defaultHost }
      val radarObj = root.optJSONObject("radar") ?: JSONObject()
      val pastArr = radarObj.optJSONArray("past")
      val nowcastArr = radarObj.optJSONArray("nowcast")
      val satObj = root.optJSONObject("satellite")
      val irArr = satObj?.optJSONArray("infrared")

      val maxZoom = if (sourceMode == RadarSourceMode.RAINVIEWER) 7 else 10
      val maxIrZoom = if (sourceMode == RadarSourceMode.RAINVIEWER) 7 else 8
      val radarColorScheme = if (sourceMode == RadarSourceMode.LIBREWXR) 4 else 2
      val utcFmt = SimpleDateFormat("HH:mm'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val frames = mutableListOf<RadarFrame>()

      if (pastArr != null) {
        val startIdx = (pastArr.length() - 10).coerceAtLeast(0)
        for (i in startIdx until pastArr.length()) {
          val obj = pastArr.optJSONObject(i) ?: continue
          val ts = obj.optLong("time", 0L)
          val path = obj.optString("path", "").trim()
          if (ts > 0L && path.isNotBlank()) {
            frames.add(
              RadarFrame(
                timestampEpochSec = ts,
                path = path,
                timeUtcLabel = utcFmt.format(Date(ts * 1000L)),
                isNowcast = false,
                maxTileZoom = maxZoom,
                sourceMode = sourceMode,
                colorScheme = radarColorScheme,
              ),
            )
          }
        }
      }

      // RainViewer free tier discontinued nowcast on Jan 2026; keep nowcast for LibreWXR
      if (nowcastArr != null && sourceMode != RadarSourceMode.RAINVIEWER) {
        val fcstSuffix = com.example.domain.LocalizationManager.pick(language, "прогн.", "fcst", "çak.")
        for (i in 0 until minOf(nowcastArr.length(), 4)) {
          val obj = nowcastArr.optJSONObject(i) ?: continue
          val ts = obj.optLong("time", 0L)
          val path = obj.optString("path", "").trim()
          if (ts > 0L && path.isNotBlank()) {
            frames.add(
              RadarFrame(
                timestampEpochSec = ts,
                path = path,
                timeUtcLabel = "${utcFmt.format(Date(ts * 1000L))} ($fcstSuffix)",
                isNowcast = true,
                maxTileZoom = maxZoom,
                sourceMode = sourceMode,
                colorScheme = radarColorScheme,
              ),
            )
          }
        }
      }

      val infraredFrames = mutableListOf<RadarFrame>()
      if (irArr != null) {
        val startIdx = (irArr.length() - 10).coerceAtLeast(0)
        for (i in startIdx until irArr.length()) {
          val obj = irArr.optJSONObject(i) ?: continue
          val ts = obj.optLong("time", 0L)
          val path = obj.optString("path", "").trim()
          if (ts > 0L && path.isNotBlank()) {
            infraredFrames.add(
              RadarFrame(
                timestampEpochSec = ts,
                path = path,
                timeUtcLabel = utcFmt.format(Date(ts * 1000L)),
                isNowcast = false,
                maxTileZoom = maxIrZoom,
                sourceMode = sourceMode,
                colorScheme = 0,
                tileOptions = "0_0",
                layerKind = "satellite",
              ),
            )
          }
        }
      }

      return RadarTimelineSnapshot(
        host = host,
        frames = frames,
        generatedAtMillis = nowMillis,
        sourceLabel = sourceLabel,
        activeSourceMode = sourceMode,
        infraredFrames = infraredFrames,
      )
    }

    fun parseOpenMeteoPhenomenaResponse(
      jsonBody: String,
      requestedPoints: List<Triple<Double, Double, String?>> = emptyList(),
    ): List<RadarWeatherGridPoint> {
      val trimmed = jsonBody.trim()
      if (trimmed.isEmpty()) return emptyList()
      val items = mutableListOf<JSONObject>()
      if (trimmed.startsWith("[")) {
        val arr = JSONArray(trimmed)
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { items.add(it) }
        }
      } else {
        items.add(JSONObject(trimmed))
      }

      val out = mutableListOf<RadarWeatherGridPoint>()
      items.forEachIndexed { idx, item ->
        val cur = item.optJSONObject("current") ?: return@forEachIndexed
        val fallback = requestedPoints.getOrNull(idx)
        val lat = if (item.has("latitude")) item.optDouble("latitude") else fallback?.first ?: return@forEachIndexed
        val lon = if (item.has("longitude")) item.optDouble("longitude") else fallback?.second ?: return@forEachIndexed
        if (lat.isNaN() || lon.isNaN()) return@forEachIndexed
        out.add(
          RadarWeatherGridPoint(
            latitude = lat,
            longitude = lon,
            label = fallback?.third,
            temperatureC = if (cur.has("temperature_2m") && !cur.isNull("temperature_2m")) cur.optDouble("temperature_2m") else null,
            cloudCoverPct = if (cur.has("cloud_cover") && !cur.isNull("cloud_cover")) cur.optInt("cloud_cover") else null,
            pressureMslHpa = if (cur.has("pressure_msl") && !cur.isNull("pressure_msl")) cur.optDouble("pressure_msl") else null,
            windSpeedKt = if (cur.has("wind_speed_10m") && !cur.isNull("wind_speed_10m")) cur.optDouble("wind_speed_10m") else null,
            windDirectionDeg = if (cur.has("wind_direction_10m") && !cur.isNull("wind_direction_10m")) cur.optInt("wind_direction_10m") else null,
            windGustKt = if (cur.has("wind_gusts_10m") && !cur.isNull("wind_gusts_10m")) cur.optDouble("wind_gusts_10m") else null,
            weatherCode = if (cur.has("weather_code") && !cur.isNull("weather_code")) cur.optInt("weather_code") else null,
            capeJkg = if (cur.has("cape") && !cur.isNull("cape")) cur.optDouble("cape") else null,
            precipitationMm = if (cur.has("precipitation") && !cur.isNull("precipitation")) cur.optDouble("precipitation") else null,
            snowfallCm = if (cur.has("snowfall") && !cur.isNull("snowfall")) cur.optDouble("snowfall") else null,
          ),
        )
      }
      return out
    }
  }
}
