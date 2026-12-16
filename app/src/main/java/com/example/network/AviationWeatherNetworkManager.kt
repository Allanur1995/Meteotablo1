package com.example.network

import com.example.model.AirportStation
import com.squareup.moshi.Moshi
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/**
 * Centralized Networking manager responsible for configuring Retrofit/OkHttp and fetching
 * aviation weather (METAR, TAF, coordinate bounding-box lookups, and 24-hour history) from
 * public APIs.
 */
class AviationWeatherNetworkManager(
  awcBaseUrl: String = DEFAULT_AWC_BASE_URL,
  moshi: Moshi? = null,
  okHttpClient: OkHttpClient? = null,
) {

  data class PublicWeatherResponse(
    val rawMetar: String,
    val rawTaf: String?,
    val sourceLabel: String,
    val resolvedLat: Double? = null,
    val resolvedLon: Double? = null,
    val resolvedElevMeters: Int? = null,
    val resolvedName: String? = null,
    val resolvedRunways: List<com.example.model.RunwayPair> = emptyList(),
  )

  data class CoordinateMetarCandidate(
    val icao: String,
    val rawMetar: String,
    val rawTaf: String?,
    val stationLat: Double?,
    val stationLon: Double?,
    val elevationMeters: Int?,
    val name: String?,
    val distanceKm: Double,
    val runways: List<com.example.model.RunwayPair> = emptyList(),
  )

  data class HistoricalPublicData(
    val metars: List<PublicMetarDto>,
    val tafs: List<PublicTafDto>,
  )

  data class InternetTestReport(
    val reachable: Boolean,
    val metarFound: Boolean,
    val summary: String,
    val routeUsed: String,
    val logs: List<String>,
  )

  private val baseUrlNormalized = if (awcBaseUrl.endsWith("/")) awcBaseUrl else "$awcBaseUrl/"
  private val resolvedMoshi: Moshi by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    moshi ?: MeteoServerRetrofitFactory.createMoshi()
  }
  private val customOkHttpClient: OkHttpClient? = okHttpClient

  @Volatile
  private var cachedConfigVersion: Long = Long.MIN_VALUE

  @Volatile
  private var cachedApi: PublicAviationWeatherApi? = null

  private val directFallbackApi: PublicAviationWeatherApi by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    val directClient = defaultOkHttpClient(forceDirect = true)
    Retrofit.Builder()
      .baseUrl(baseUrlNormalized)
      .client(directClient)
      .addConverterFactory(MoshiConverterFactory.create(resolvedMoshi))
      .build()
      .create(PublicAviationWeatherApi::class.java)
  }

  private fun activeApi(): PublicAviationWeatherApi {
    val currentVersion = NetworkProxyHelper.configVersion
    val existing = cachedApi
    if (existing != null && (customOkHttpClient != null || cachedConfigVersion == currentVersion)) {
      return existing
    }
    synchronized(this) {
      val recheck = cachedApi
      val latestVersion = NetworkProxyHelper.configVersion
      if (recheck != null && (customOkHttpClient != null || cachedConfigVersion == latestVersion)) {
        return recheck
      }
      val client = customOkHttpClient ?: defaultOkHttpClient()
      val created = Retrofit.Builder()
        .baseUrl(baseUrlNormalized)
        .client(client)
        .addConverterFactory(MoshiConverterFactory.create(resolvedMoshi))
        .build()
        .create(PublicAviationWeatherApi::class.java)
      cachedConfigVersion = latestVersion
      cachedApi = created
      return created
    }
  }

  val api: PublicAviationWeatherApi
    get() = activeApi()

  suspend fun fetchLatestWeather(
    icao: String,
    useAviationWeatherGov: Boolean = true,
    useNoaaTgftp: Boolean = true,
    useVatsimMetar: Boolean = true,
    logs: MutableList<String> = mutableListOf(),
  ): PublicWeatherResponse? {
    val cleanIcao = icao.trim().uppercase(Locale.US)
    var rawMetar: String? = null
    var rawTaf: String? = null
    var sourceSite = "интернет"
    var resolvedLat: Double? = null
    var resolvedLon: Double? = null
    var resolvedElev: Int? = null
    var resolvedName: String? = null

    if (useAviationWeatherGov) {
      logs.add("Retrofit GET api/data/metar?ids=$cleanIcao")
      runCatching {
        val resp = api.getMetars(ids = cleanIcao)
        logs.add("aviationweather.gov METAR HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val first = resp.body().orEmpty().firstOrNull { !it.rawOb.isNullOrBlank() }
          if (first != null) {
            rawMetar = first.rawOb?.trim()
            sourceSite = "интернет (aviationweather.gov)"
            resolvedLat = first.lat
            resolvedLon = first.lon
            resolvedElev = first.elev
            resolvedName = first.name?.takeIf { it.isNotBlank() }
          }
        }
      }.onFailure { err ->
        logs.add("aviationweather.gov ошибка: ${err.message ?: err::class.simpleName}")
      }
    }

    if (rawMetar.isNullOrBlank() && useNoaaTgftp) {
      val noaaUrl = "https://tgftp.nws.noaa.gov/data/observations/metar/stations/$cleanIcao.TXT"
      logs.add("Retrofit GET $noaaUrl")
      runCatching {
        val resp = api.fetchRawTextFeed(noaaUrl)
        logs.add("tgftp.nws.noaa.gov METAR HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val lines = resp.body()?.string().orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
          val matched = lines.lastOrNull { it.contains(cleanIcao, ignoreCase = true) } ?: lines.lastOrNull()
          if (!matched.isNullOrBlank()) {
            rawMetar = matched
            sourceSite = "интернет (noaa.gov)"
          }
        }
      }.onFailure { err ->
        logs.add("tgftp.nws.noaa.gov ошибка: ${err.message ?: err::class.simpleName}")
      }
    }

    if (rawMetar.isNullOrBlank() && useVatsimMetar) {
      val vatsimUrl = "https://metar.vatsim.net/metar.php?id=$cleanIcao"
      logs.add("Retrofit GET $vatsimUrl")
      runCatching {
        val resp = api.fetchRawTextFeed(vatsimUrl)
        logs.add("metar.vatsim.net HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val matched = resp.body()?.string().orEmpty()
            .lines()
            .map { it.trim() }
            .firstOrNull { it.contains(cleanIcao, ignoreCase = true) }
          if (!matched.isNullOrBlank()) {
            rawMetar = matched
            sourceSite = "интернет (vatsim.net)"
          }
        }
      }.onFailure { err ->
        logs.add("metar.vatsim.net ошибка: ${err.message ?: err::class.simpleName}")
      }
    }

    if (useAviationWeatherGov) {
      runCatching {
        val resp = api.getTafs(ids = cleanIcao)
        logs.add("aviationweather.gov TAF HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          rawTaf = resp.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() }?.rawTaf?.trim()
        }
      }
    }

    if (rawTaf.isNullOrBlank() && useNoaaTgftp) {
      val noaaTafUrl = "https://tgftp.nws.noaa.gov/data/forecasts/taf/stations/$cleanIcao.TXT"
      runCatching {
        val resp = api.fetchRawTextFeed(noaaTafUrl)
        if (resp.isSuccessful) {
          val lines = resp.body()?.string().orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.matches(Regex("\\d{4}/\\d{2}/\\d{2}.*")) }
          if (lines.isNotEmpty()) {
            rawTaf = lines.joinToString(" ")
          }
        }
      }
    }

    var finalMetar = rawMetar?.takeIf { it.isNotBlank() }
    if (finalMetar == null &&
      customOkHttpClient == null &&
      NetworkProxyHelper.activeConfig.proxyMode != com.example.data.ProxyMode.DIRECT
    ) {
      logs.add("Повтор интернет-запроса напрямую (без прокси)…")
      val directResult = fetchUsingApi(
        clientApi = directFallbackApi,
        cleanIcao = cleanIcao,
        useAviationWeatherGov = useAviationWeatherGov,
        useNoaaTgftp = useNoaaTgftp,
        useVatsimMetar = useVatsimMetar,
        logs = logs,
      )
      if (directResult != null) {
        return directResult.copy(sourceLabel = "${directResult.sourceLabel} (прямой)")
      }
    }
    if (finalMetar == null && customOkHttpClient == null) {
      val sysProxy = NetworkProxyHelper.resolveSystemFallbackProxy(java.net.URI(DEFAULT_AWC_BASE_URL))
      if (sysProxy != null) {
        logs.add("Повтор интернет-запроса через системный прокси (${sysProxy.address()})…")
        val sysClient = defaultOkHttpClient(
          forceDirect = false,
          config = NetworkProxyHelper.activeConfig.copy(proxyMode = com.example.data.ProxyMode.SYSTEM),
        )
        val sysApi = Retrofit.Builder()
          .baseUrl(baseUrlNormalized)
          .client(sysClient)
          .addConverterFactory(MoshiConverterFactory.create(resolvedMoshi))
          .build()
          .create(PublicAviationWeatherApi::class.java)
        val sysResult = fetchUsingApi(
          clientApi = sysApi,
          cleanIcao = cleanIcao,
          useAviationWeatherGov = useAviationWeatherGov,
          useNoaaTgftp = useNoaaTgftp,
          useVatsimMetar = useVatsimMetar,
          logs = logs,
        )
        if (sysResult != null) {
          return sysResult.copy(sourceLabel = "${sysResult.sourceLabel} (sys-proxy)")
        }
      }

      val urlConnResult = fetchUsingUrlConnectionFallback(
        cleanIcao = cleanIcao,
        useAviationWeatherGov = useAviationWeatherGov,
        useNoaaTgftp = useNoaaTgftp,
        useVatsimMetar = useVatsimMetar,
        logs = logs,
      )
      if (urlConnResult != null) {
        return urlConnResult
      }
    }
    var resolvedRunways: List<com.example.model.RunwayPair> = emptyList()
    if (finalMetar != null && useAviationWeatherGov && !com.example.data.AirportCatalog.isPreset(cleanIcao)) {
      val airportDto = fetchAirportDtoUsingApi(api, cleanIcao, logs)
      if (airportDto != null) {
        resolvedLat = airportDto.lat ?: resolvedLat
        resolvedLon = airportDto.lon ?: resolvedLon
        resolvedElev = airportDto.elev?.let { kotlin.math.round(it).toInt() } ?: resolvedElev
        resolvedName = airportDto.name?.takeIf { it.isNotBlank() } ?: resolvedName
        resolvedRunways = parseRunwaysFromDto(airportDto)
      }
    }

    finalMetar ?: return null
    return PublicWeatherResponse(
      rawMetar = finalMetar,
      rawTaf = rawTaf,
      sourceLabel = sourceSite,
      resolvedLat = resolvedLat,
      resolvedLon = resolvedLon,
      resolvedElevMeters = resolvedElev,
      resolvedName = resolvedName,
      resolvedRunways = resolvedRunways,
    )
  }

  private suspend fun fetchAirportDtoUsingApi(
    clientApi: PublicAviationWeatherApi,
    cleanIcao: String,
    logs: MutableList<String>,
  ): AwcAirportDto? {
    return runCatching {
      logs.add("Retrofit GET api/data/airport?ids=$cleanIcao")
      val resp = clientApi.getAirports(ids = cleanIcao)
      logs.add("aviationweather.gov AIRPORT HTTP ${resp.code()}")
      if (resp.isSuccessful) {
        resp.body().orEmpty().firstOrNull {
          it.icaoId.equals(cleanIcao, ignoreCase = true) || !it.name.isNullOrBlank()
        }
      } else {
        null
      }
    }.getOrNull()
  }

  private fun parseRunwaysFromDto(dto: AwcAirportDto): List<com.example.model.RunwayPair> {
    return dto.runways.orEmpty().mapNotNull { rwy ->
      com.example.data.AirportCatalog.parseAwcRunwayIdPair(rwy.id, rwy.alignment)
    }.distinctBy { "${it.primaryDesignator}_${it.reciprocalDesignator}" }
  }

  private fun fetchUsingUrlConnectionFallback(
    cleanIcao: String,
    useAviationWeatherGov: Boolean,
    useNoaaTgftp: Boolean,
    useVatsimMetar: Boolean,
    logs: MutableList<String>,
    overrideConfig: com.example.data.ServerConfig = NetworkProxyHelper.activeConfig,
  ): PublicWeatherResponse? {
    val cfg = overrideConfig
    var rawMetar: String? = null
    var rawTaf: String? = null
    var sourceSite = "интернет"
    var resolvedLat: Double? = null
    var resolvedLon: Double? = null
    var resolvedElev: Int? = null
    var resolvedName: String? = null

    if (useAviationWeatherGov) {
      val metarUrl = "${baseUrlNormalized}api/data/metar?ids=$cleanIcao&format=json"
      val res = NetworkProxyHelper.executeHttpUrlConnection(
        urlString = metarUrl,
        config = cfg,
        bypassCustomServer = false,
        bypassLocalIp = false,
        logs = logs,
      )
      if (res != null && res.first in 200..299 && res.second.isNotBlank()) {
        runCatching {
          val arr = org.json.JSONArray(res.second.trim())
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ob = obj.optString("rawOb", "").trim()
            if (ob.isNotBlank()) {
              rawMetar = ob
              sourceSite = "интернет (aviationweather.gov)"
              if (obj.has("lat")) resolvedLat = obj.optDouble("lat").takeIf { !it.isNaN() }
              if (obj.has("lon")) resolvedLon = obj.optDouble("lon").takeIf { !it.isNaN() }
              if (obj.has("elev")) resolvedElev = obj.optInt("elev", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
              resolvedName = obj.optString("name", "").takeIf { it.isNotBlank() }
              break
            }
          }
        }
      }
    }

    if (rawMetar.isNullOrBlank() && useNoaaTgftp) {
      val noaaUrl = "https://tgftp.nws.noaa.gov/data/observations/metar/stations/$cleanIcao.TXT"
      val res = NetworkProxyHelper.executeHttpUrlConnection(
        urlString = noaaUrl,
        config = cfg,
        bypassCustomServer = false,
        bypassLocalIp = false,
        logs = logs,
      )
      if (res != null && res.first in 200..299 && res.second.isNotBlank()) {
        val lines = res.second.lines().map { it.trim() }.filter { it.isNotBlank() }
        val matched = lines.lastOrNull { it.contains(cleanIcao, ignoreCase = true) } ?: lines.lastOrNull()
        if (!matched.isNullOrBlank()) {
          rawMetar = matched
          sourceSite = "интернет (noaa.gov)"
        }
      }
    }

    if (rawMetar.isNullOrBlank() && useVatsimMetar) {
      val vatsimUrl = "https://metar.vatsim.net/metar.php?id=$cleanIcao"
      val res = NetworkProxyHelper.executeHttpUrlConnection(
        urlString = vatsimUrl,
        config = cfg,
        bypassCustomServer = false,
        bypassLocalIp = false,
        logs = logs,
      )
      if (res != null && res.first in 200..299 && res.second.isNotBlank()) {
        val matched = res.second.lines().map { it.trim() }.firstOrNull { it.contains(cleanIcao, ignoreCase = true) }
        if (!matched.isNullOrBlank()) {
          rawMetar = matched
          sourceSite = "интернет (vatsim.net)"
        }
      }
    }

    val metar = rawMetar?.takeIf { it.isNotBlank() } ?: return null
    if (useAviationWeatherGov) {
      val tafUrl = "${baseUrlNormalized}api/data/taf?ids=$cleanIcao&format=json"
      val res = NetworkProxyHelper.executeHttpUrlConnection(
        urlString = tafUrl,
        config = cfg,
        bypassCustomServer = false,
        bypassLocalIp = false,
      )
      if (res != null && res.first in 200..299 && res.second.isNotBlank()) {
        runCatching {
          val arr = org.json.JSONArray(res.second.trim())
          for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i)?.optString("rawTAF", "")?.trim().orEmpty()
            if (t.isNotBlank()) {
              rawTaf = t
              break
            }
          }
        }
      }
    }
    var resolvedRunways: List<com.example.model.RunwayPair> = emptyList()
    if (useAviationWeatherGov && !com.example.data.AirportCatalog.isPreset(cleanIcao)) {
      val airportUrl = "${baseUrlNormalized}api/data/airport?ids=$cleanIcao&format=json"
      val res = NetworkProxyHelper.executeHttpUrlConnection(
        urlString = airportUrl,
        config = cfg,
        bypassCustomServer = false,
        bypassLocalIp = false,
      )
      if (res != null && res.first in 200..299 && res.second.isNotBlank()) {
        runCatching {
          val arr = org.json.JSONArray(res.second.trim())
          val obj = arr.optJSONObject(0)
          if (obj != null) {
            if (obj.has("lat")) resolvedLat = obj.optDouble("lat").takeIf { !it.isNaN() } ?: resolvedLat
            if (obj.has("lon")) resolvedLon = obj.optDouble("lon").takeIf { !it.isNaN() } ?: resolvedLon
            if (obj.has("elev")) {
              val e = obj.optDouble("elev", Double.NaN)
              if (!e.isNaN()) resolvedElev = kotlin.math.round(e).toInt()
            }
            resolvedName = obj.optString("name", "").takeIf { it.isNotBlank() } ?: resolvedName
            val rwyArr = obj.optJSONArray("runways")
            if (rwyArr != null) {
              val parsedRwys = mutableListOf<com.example.model.RunwayPair>()
              for (i in 0 until rwyArr.length()) {
                val rObj = rwyArr.optJSONObject(i) ?: continue
                val align = if (rObj.has("alignment") && !rObj.isNull("alignment")) rObj.optInt("alignment") else null
                com.example.data.AirportCatalog.parseAwcRunwayIdPair(rObj.optString("id", ""), align)
                  ?.let { parsedRwys.add(it) }
              }
              resolvedRunways = parsedRwys.distinctBy { "${it.primaryDesignator}_${it.reciprocalDesignator}" }
            }
          }
        }
      }
    }
    return PublicWeatherResponse(
      rawMetar = metar,
      rawTaf = rawTaf,
      sourceLabel = sourceSite,
      resolvedLat = resolvedLat,
      resolvedLon = resolvedLon,
      resolvedElevMeters = resolvedElev,
      resolvedName = resolvedName,
      resolvedRunways = resolvedRunways,
    )
  }

  private suspend fun fetchUsingApi(
    clientApi: PublicAviationWeatherApi,
    cleanIcao: String,
    useAviationWeatherGov: Boolean,
    useNoaaTgftp: Boolean,
    useVatsimMetar: Boolean,
    logs: MutableList<String>,
  ): PublicWeatherResponse? {
    var rawMetar: String? = null
    var rawTaf: String? = null
    var sourceSite = "интернет"
    var resolvedLat: Double? = null
    var resolvedLon: Double? = null
    var resolvedElev: Int? = null
    var resolvedName: String? = null

    if (useAviationWeatherGov) {
      runCatching {
        val resp = clientApi.getMetars(ids = cleanIcao)
        logs.add("Direct AWC METAR HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val first = resp.body().orEmpty().firstOrNull { !it.rawOb.isNullOrBlank() }
          if (first != null) {
            rawMetar = first.rawOb?.trim()
            sourceSite = "интернет (aviationweather.gov)"
            resolvedLat = first.lat
            resolvedLon = first.lon
            resolvedElev = first.elev
            resolvedName = first.name?.takeIf { it.isNotBlank() }
          }
        }
      }.onFailure { err ->
        logs.add("Direct AWC ошибка: ${err.message ?: err::class.simpleName}")
      }
    }
    if (rawMetar.isNullOrBlank() && useNoaaTgftp) {
      val noaaUrl = "https://tgftp.nws.noaa.gov/data/observations/metar/stations/$cleanIcao.TXT"
      runCatching {
        val resp = clientApi.fetchRawTextFeed(noaaUrl)
        logs.add("Direct NOAA METAR HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val lines = resp.body()?.string().orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }
          val matched = lines.lastOrNull { it.contains(cleanIcao, ignoreCase = true) } ?: lines.lastOrNull()
          if (!matched.isNullOrBlank()) {
            rawMetar = matched
            sourceSite = "интернет (noaa.gov)"
          }
        }
      }.onFailure { err ->
        logs.add("Direct NOAA ошибка: ${err.message ?: err::class.simpleName}")
      }
    }
    if (rawMetar.isNullOrBlank() && useVatsimMetar) {
      val vatsimUrl = "https://metar.vatsim.net/metar.php?id=$cleanIcao"
      runCatching {
        val resp = clientApi.fetchRawTextFeed(vatsimUrl)
        logs.add("Direct VATSIM HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val matched = resp.body()?.string().orEmpty().lines().map { it.trim() }
            .firstOrNull { it.contains(cleanIcao, ignoreCase = true) }
          if (!matched.isNullOrBlank()) {
            rawMetar = matched
            sourceSite = "интернет (vatsim.net)"
          }
        }
      }
    }
    if (useAviationWeatherGov) {
      runCatching {
        val resp = clientApi.getTafs(ids = cleanIcao)
        if (resp.isSuccessful) {
          rawTaf = resp.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() }?.rawTaf?.trim()
        }
      }
    }
    val finalMetar = rawMetar?.takeIf { it.isNotBlank() } ?: return null
    var resolvedRunways: List<com.example.model.RunwayPair> = emptyList()
    if (useAviationWeatherGov && !com.example.data.AirportCatalog.isPreset(cleanIcao)) {
      val airportDto = fetchAirportDtoUsingApi(clientApi, cleanIcao, logs)
      if (airportDto != null) {
        resolvedLat = airportDto.lat ?: resolvedLat
        resolvedLon = airportDto.lon ?: resolvedLon
        resolvedElev = airportDto.elev?.let { kotlin.math.round(it).toInt() } ?: resolvedElev
        resolvedName = airportDto.name?.takeIf { it.isNotBlank() } ?: resolvedName
        resolvedRunways = parseRunwaysFromDto(airportDto)
      }
    }
    return PublicWeatherResponse(
      rawMetar = finalMetar,
      rawTaf = rawTaf,
      sourceLabel = sourceSite,
      resolvedLat = resolvedLat,
      resolvedLon = resolvedLon,
      resolvedElevMeters = resolvedElev,
      resolvedName = resolvedName,
      resolvedRunways = resolvedRunways,
    )
  }

  suspend fun testInternetConnectivity(
    icao: String,
    probeConfig: com.example.data.ServerConfig = NetworkProxyHelper.activeConfig,
  ): InternetTestReport {
    val cleanIcao = icao.trim().uppercase(Locale.US)
    val logs = mutableListOf<String>()
    val routeDesc = NetworkProxyHelper.describeActiveRouteSummary(
      uri = java.net.URI(DEFAULT_AWC_BASE_URL),
      config = probeConfig,
    )
    logs.add("Маршрут ($routeDesc): проверка aviationweather.gov / NOAA / VATSIM…")

    val probeClient = defaultOkHttpClient(config = probeConfig)
    val probeApi = Retrofit.Builder()
      .baseUrl(baseUrlNormalized)
      .client(probeClient)
      .addConverterFactory(MoshiConverterFactory.create(resolvedMoshi))
      .build()
      .create(PublicAviationWeatherApi::class.java)

    val configuredRes = fetchUsingApi(
      clientApi = probeApi,
      cleanIcao = cleanIcao,
      useAviationWeatherGov = probeConfig.useAviationWeatherGov,
      useNoaaTgftp = probeConfig.useNoaaTgftp,
      useVatsimMetar = probeConfig.useVatsimMetar,
      logs = logs,
    )
    if (configuredRes != null) {
      return InternetTestReport(
        reachable = true,
        metarFound = true,
        summary = "Интернет OK ($routeDesc): ${configuredRes.rawMetar}",
        routeUsed = routeDesc,
        logs = logs,
      )
    }
    if (probeConfig.proxyMode != com.example.data.ProxyMode.DIRECT) {
      logs.add("Проверка прямого маршрута (DIRECT)…")
      val directRes = fetchUsingApi(
        clientApi = directFallbackApi,
        cleanIcao = cleanIcao,
        useAviationWeatherGov = probeConfig.useAviationWeatherGov,
        useNoaaTgftp = probeConfig.useNoaaTgftp,
        useVatsimMetar = probeConfig.useVatsimMetar,
        logs = logs,
      )
      if (directRes != null) {
        return InternetTestReport(
          reachable = true,
          metarFound = true,
          summary = "DIRECT работает (выберите «Без прокси»): ${directRes.rawMetar}",
          routeUsed = "DIRECT",
          logs = logs,
        )
      }
    }
    logs.add("Проверка системного канала HttpURLConnection / SSPI…")
    val urlConnRes = fetchUsingUrlConnectionFallback(
      cleanIcao = cleanIcao,
      useAviationWeatherGov = probeConfig.useAviationWeatherGov,
      useNoaaTgftp = probeConfig.useNoaaTgftp,
      useVatsimMetar = probeConfig.useVatsimMetar,
      logs = logs,
      overrideConfig = probeConfig,
    )
    if (urlConnRes != null) {
      return InternetTestReport(
        reachable = true,
        metarFound = true,
        summary = "Интернет OK (HttpURLConnection / Windows SSPI): ${urlConnRes.rawMetar}",
        routeUsed = "HttpURLConnection",
        logs = logs,
      )
    }
    return InternetTestReport(
      reachable = false,
      metarFound = false,
      summary = "Интернет недоступен ($routeDesc)",
      routeUsed = routeDesc,
      logs = logs,
    )
  }

  suspend fun fetchLatestTafOnly(
    icao: String,
    useAviationWeatherGov: Boolean = true,
    useNoaaTgftp: Boolean = true,
    logs: MutableList<String> = mutableListOf(),
  ): String? {
    val cleanIcao = icao.trim().uppercase(Locale.US)
    var rawTaf: String? = null

    if (useAviationWeatherGov) {
      runCatching {
        val resp = api.getTafs(ids = cleanIcao)
        logs.add("aviationweather.gov TAF-добор HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          rawTaf = resp.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() }?.rawTaf?.trim()
        }
      }
    }

    if (rawTaf.isNullOrBlank() && useNoaaTgftp) {
      val noaaTafUrl = "https://tgftp.nws.noaa.gov/data/forecasts/taf/stations/$cleanIcao.TXT"
      runCatching {
        val resp = api.fetchRawTextFeed(noaaTafUrl)
        if (resp.isSuccessful) {
          val lines = resp.body()?.string().orEmpty()
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.matches(Regex("\\d{4}/\\d{2}/\\d{2}.*")) }
          if (lines.isNotEmpty()) {
            rawTaf = lines.joinToString(" ")
          }
        }
      }
    }

    return rawTaf?.takeIf { it.isNotBlank() }
  }

  suspend fun fetchNearestByCoordinates(
    latitude: Double,
    longitude: Double,
    useAviationWeatherGov: Boolean = true,
    logs: MutableList<String> = mutableListOf(),
  ): CoordinateMetarCandidate? {
    if (!useAviationWeatherGov) return null
    val clampedLat = latitude.coerceIn(-89.9, 89.9)
    val clampedLon = longitude.coerceIn(-180.0, 180.0)

    var best: CoordinateMetarCandidate? = null
    for (delta in listOf(1.2, 3.0)) {
      if (best != null) break
      val minLat = (clampedLat - delta).coerceAtLeast(-89.9)
      val maxLat = (clampedLat + delta).coerceAtMost(89.9)
      val minLon = (clampedLon - delta).coerceAtLeast(-180.0)
      val maxLon = (clampedLon + delta).coerceAtMost(180.0)
      val bbox = String.format(Locale.US, "%.3f,%.3f,%.3f,%.3f", minLat, minLon, maxLat, maxLon)
      logs.add("Retrofit GET api/data/metar?bbox=$bbox")
      runCatching {
        val resp = api.getMetarsByBoundingBox(bbox = bbox)
        logs.add("AWC bbox HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val candidates = resp.body().orEmpty()
          candidates.forEachIndexed { idx, dto ->
            val rawOb = dto.rawOb?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            val id = dto.icaoId?.trim()?.uppercase(Locale.US)?.takeIf { it.length == 4 } ?: return@forEachIndexed
            val sLat = dto.lat
            val sLon = dto.lon
            val distKm = if (sLat != null && sLon != null) {
              com.example.domain.AirportMapProjection.haversineKm(clampedLat, clampedLon, sLat, sLon).toDouble()
            } else {
              1000.0 + idx
            }
            if (best == null || distKm < best!!.distanceKm) {
              best = CoordinateMetarCandidate(
                icao = id,
                rawMetar = rawOb,
                rawTaf = null,
                stationLat = sLat,
                stationLon = sLon,
                elevationMeters = dto.elev,
                name = dto.name?.takeIf { it.isNotBlank() },
                distanceKm = distKm,
              )
            }
          }
        }
      }.onFailure { err ->
        logs.add("AWC bbox ошибка: ${err.message ?: err::class.simpleName}")
      }
    }

    val matched = best ?: return null
    val tafText = runCatching {
      val tafResp = api.getTafs(ids = matched.icao)
      if (tafResp.isSuccessful) {
        tafResp.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() }?.rawTaf?.trim()
      } else {
        null
      }
    }.getOrNull()
    val airportDto = if (!com.example.data.AirportCatalog.isPreset(matched.icao)) {
      fetchAirportDtoUsingApi(api, matched.icao, logs)
    } else {
      null
    }
    return matched.copy(
      rawTaf = tafText,
      stationLat = airportDto?.lat ?: matched.stationLat,
      stationLon = airportDto?.lon ?: matched.stationLon,
      elevationMeters = airportDto?.elev?.let { kotlin.math.round(it).toInt() } ?: matched.elevationMeters,
      name = airportDto?.name?.takeIf { it.isNotBlank() } ?: matched.name,
      runways = airportDto?.let { parseRunwaysFromDto(it) }.orEmpty(),
    )
  }

  suspend fun fetch24hHistory(
    icao: String,
    useAviationWeatherGov: Boolean = true,
    logs: MutableList<String> = mutableListOf(),
  ): HistoricalPublicData {
    if (!useAviationWeatherGov) return HistoricalPublicData(emptyList(), emptyList())
    val cleanIcao = icao.trim().uppercase(Locale.US)

    val tafs = runCatching {
      logs.add("Retrofit GET api/data/taf?ids=$cleanIcao&hours=24")
      val resp = api.getTafs(ids = cleanIcao, hours = 24)
      if (resp.isSuccessful) resp.body().orEmpty() else emptyList()
    }.getOrDefault(emptyList())

    val metars = runCatching {
      logs.add("Retrofit GET api/data/metar?ids=$cleanIcao&hours=24")
      val resp = api.getMetars(ids = cleanIcao, hours = 24)
      logs.add("aviationweather.gov 24h METAR HTTP ${resp.code()}")
      if (resp.isSuccessful) resp.body().orEmpty() else emptyList()
    }.onFailure { err ->
      logs.add("aviationweather.gov 24ч ошибка: ${err.message ?: err::class.simpleName}")
    }.getOrDefault(emptyList())

    return HistoricalPublicData(metars = metars, tafs = tafs)
  }

  suspend fun fetchActiveSigmets(
    station: AirportStation,
    logs: MutableList<String> = mutableListOf(),
  ): List<com.example.model.SigmetAlert> {
    val all = mutableListOf<com.example.model.SigmetAlert>()
    runCatching {
      logs.add("Retrofit GET api/data/isigmet?format=json")
      val resp = api.getISigmets()
      logs.add("AWC isigmet HTTP ${resp.code()}")
      if (resp.isSuccessful) {
        val body = resp.body()?.string().orEmpty()
        all.addAll(parseSigmetsJson(body, station = station, isAirmet = false))
      }
    }.onFailure { err ->
      logs.add("isigmet ошибка: ${err.message ?: err::class.simpleName}")
    }

    runCatching {
      logs.add("Retrofit GET api/data/airsigmet?format=json")
      val resp = api.getAirSigmets()
      logs.add("AWC airsigmet HTTP ${resp.code()}")
      if (resp.isSuccessful) {
        val body = resp.body()?.string().orEmpty()
        all.addAll(parseSigmetsJson(body, station = station, isAirmet = true))
      }
    }.onFailure { err ->
      logs.add("airsigmet ошибка: ${err.message ?: err::class.simpleName}")
    }

    return all
      .distinctBy { "${it.icaoId}_${it.validFromUtc}_${it.rawText.take(64)}" }
      .sortedWith(compareBy({ it.distanceKm ?: Int.MAX_VALUE }, { !it.hazard.isSevere }))
      .take(25)
  }

  suspend fun fetchActiveNotams(
    station: AirportStation,
    language: com.example.model.AppLanguage = com.example.model.AppLanguage.RU,
    logs: MutableList<String> = mutableListOf(),
  ): List<com.example.model.NotamNotice> {
    val cleanIcao = station.icao.trim().uppercase(Locale.US)
    if (cleanIcao.length != 4) return emptyList()

    val collected = mutableListOf<com.example.model.NotamNotice>()

    // 1. FAA DINS Raw ICAO NOTAM Retrieval (standard ICAO A/Q/B/C/E/F/G blocks)
    runCatching {
      val faaUrl =
        "https://www.notams.faa.gov/dinsQueryWeb/queryRetrievalMapAction.do?reportType=Raw&retrieveLocId=$cleanIcao&actionType=notamRetrievalByICAOs"
      logs.add("GET FAA DINS NOTAM ($cleanIcao)")
      val resp = api.fetchRawTextFeed(faaUrl)
      logs.add("FAA NOTAM HTTP ${resp.code()}")
      if (resp.isSuccessful) {
        val body = resp.body()?.string().orEmpty()
        collected.addAll(
          com.example.domain.NotamFeedParser.parseFeed(
            rawFeed = body,
            station = station,
            sourceLabel = "FAA NOTAM ($cleanIcao)",
            language = language,
            onlyRelevantToStation = true,
          ),
        )
      }
    }.onFailure { err ->
      logs.add("FAA NOTAM ошибка: ${err.message ?: err::class.simpleName}")
    }

    // 2. Public JSON NOTAM feed fallback (aviationweather.gov / autorouter-compatible structure)
    if (collected.isEmpty()) {
      runCatching {
        val awcNotamUrl = "${DEFAULT_AWC_BASE_URL}api/data/notam?ids=$cleanIcao&format=json"
        logs.add("GET api/data/notam?ids=$cleanIcao")
        val resp = api.fetchRawTextFeed(awcNotamUrl)
        logs.add("AWC NOTAM HTTP ${resp.code()}")
        if (resp.isSuccessful) {
          val body = resp.body()?.string().orEmpty()
          collected.addAll(
            com.example.domain.NotamFeedParser.parseFeed(
              rawFeed = body,
              station = station,
              sourceLabel = "aviationweather.gov NOTAM",
              language = language,
              onlyRelevantToStation = true,
            ),
          )
        }
      }.onFailure { err ->
        logs.add("AWC NOTAM ошибка: ${err.message ?: err::class.simpleName}")
      }
    }

    return collected
      .distinctBy { "${it.id}_${it.locationIcao}_${it.rawText.take(64)}" }
      .take(40)
  }

  companion object {
    const val DEFAULT_AWC_BASE_URL = "https://aviationweather.gov/"

    fun parseSigmetsJson(
      jsonText: String,
      station: AirportStation,
      isAirmet: Boolean = false,
      maxDistanceKm: Double = 1400.0,
    ): List<com.example.model.SigmetAlert> {
      val trimmed = jsonText.trim()
      if (trimmed.isBlank() || trimmed == "[]") return emptyList()
      val array = runCatching {
        if (trimmed.startsWith("{")) {
          org.json.JSONObject(trimmed).optJSONArray("features") ?: org.json.JSONArray()
        } else {
          org.json.JSONArray(trimmed)
        }
      }.getOrNull() ?: return emptyList()

      val stationIcao = station.icao.trim().uppercase(Locale.US)
      val stationPrefix2 = stationIcao.take(2)
      val utcFmt = java.text.SimpleDateFormat("dd HH:mm'Z'", Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
      }
      val out = mutableListOf<com.example.model.SigmetAlert>()

      for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val props = item.optJSONObject("properties") ?: item
        val raw = (props.optString("rawSigmet", "").ifBlank {
          props.optString("rawAirSigmet", "").ifBlank {
            props.optString("rawText", "")
          }
        }).trim()
        if (raw.isBlank()) continue

        val icaoId = props.optString("icaoId", "").trim().uppercase(Locale.US)
          .ifBlank { props.optString("airSigmetType", if (isAirmet) "AIRSIG" else "SIGMET") }
        val firName = props.optString("firName", "").ifBlank {
          props.optString("firId", "")
        }.trim()
        val qualifier = props.optString("qualifier", "").trim()
        val hazardRaw = props.optString("hazard", "").ifBlank {
          props.optString("sigmetType", "")
        }
        val hazard = com.example.model.SigmetHazardType.fromRaw("$hazardRaw $raw")

        val validFromEpoch = props.optLong("validTimeFrom", 0L)
        val validToEpoch = props.optLong("validTimeTo", 0L)
        val fromLabel = if (validFromEpoch > 0L) utcFmt.format(java.util.Date(validFromEpoch * 1000L)) else "--:--Z"
        val toLabel = if (validToEpoch > 0L) utcFmt.format(java.util.Date(validToEpoch * 1000L)) else "--:--Z"

        val baseFt = props.optInt("altitudeLow1", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
          ?: props.optInt("base", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
        val topFt = props.optInt("altitudeHi1", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
          ?: props.optInt("top", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }

        val minDistKm = extractMinDistanceKm(item, props, station.latitude, station.longitude)
        val textMentionsStation = raw.contains(stationIcao, ignoreCase = true) ||
          firName.contains(stationIcao, ignoreCase = true) ||
          (stationPrefix2.length == 2 && icaoId.startsWith(stationPrefix2))
        val isNear = minDistKm != null && minDistKm <= maxDistanceKm

        if (textMentionsStation || isNear) {
          out.add(
            com.example.model.SigmetAlert(
              id = props.optString("seriesId", "").ifBlank { "${icaoId}_$i" },
              icaoId = icaoId,
              firName = firName,
              qualifier = qualifier,
              hazard = hazard,
              rawText = raw,
              validFromUtc = fromLabel,
              validToUtc = toLabel,
              minAltitudeFt = baseFt,
              maxAltitudeFt = topFt,
              distanceKm = minDistKm?.toInt(),
              isAirmet = isAirmet || qualifier.equals("AIRMET", ignoreCase = true),
            ),
          )
        }
      }
      return out
    }

    private fun extractMinDistanceKm(
      item: org.json.JSONObject,
      props: org.json.JSONObject,
      targetLat: Double,
      targetLon: Double,
    ): Double? {
      var minKm: Double? = null
      fun considerPoint(lat: Double, lon: Double) {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        val d = com.example.domain.AirportMapProjection.haversineKm(targetLat, targetLon, lat, lon).toDouble()
        if (minKm == null || d < minKm!!) {
          minKm = d
        }
      }

      // 1. AWC JSON "coords": [{"lat": ..., "lon": ...}]
      val coordsArr = props.optJSONArray("coords") ?: item.optJSONArray("coords")
      if (coordsArr != null) {
        for (j in 0 until coordsArr.length()) {
          val pt = coordsArr.optJSONObject(j) ?: continue
          val lat = pt.optDouble("lat", Double.NaN)
          val lon = pt.optDouble("lon", Double.NaN)
          if (!lat.isNaN() && !lon.isNaN()) considerPoint(lat, lon)
        }
      }

      // 2. Optional GeoJSON geometry.coordinates [[[lon, lat], ...]]
      val geom = item.optJSONObject("geometry")
      val geomCoords = geom?.optJSONArray("coordinates")
      if (geomCoords != null) {
        fun walk(arr: org.json.JSONArray) {
          if (arr.length() >= 2 && arr.opt(0) is Number && arr.opt(1) is Number) {
            considerPoint(arr.optDouble(1), arr.optDouble(0))
          } else {
            for (k in 0 until arr.length()) {
              val child = arr.optJSONArray(k) ?: continue
              walk(child)
            }
          }
        }
        walk(geomCoords)
      }
      return minKm
    }

    fun defaultOkHttpClient(
      forceDirect: Boolean = false,
      config: com.example.data.ServerConfig? = null,
    ): OkHttpClient {
      val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
      }
      val targetUri = runCatching { java.net.URI(DEFAULT_AWC_BASE_URL) }.getOrNull()
      return NetworkProxyHelper.applyProxy(
        OkHttpClient.Builder()
          .connectionSpecs(
            listOf(
              okhttp3.ConnectionSpec.MODERN_TLS,
              okhttp3.ConnectionSpec.COMPATIBLE_TLS,
              okhttp3.ConnectionSpec.CLEARTEXT,
            ),
          )
          .addInterceptor { chain ->
            val req = chain.request().newBuilder()
              .header("User-Agent", "Meteotablo/1.0")
              .build()
            chain.proceed(req)
          }
          .addInterceptor(logging)
          .connectTimeout(10, TimeUnit.SECONDS)
          .readTimeout(12, TimeUnit.SECONDS),
        configProvider = { config ?: NetworkProxyHelper.activeConfig },
        targetUri = targetUri,
        externalOnly = true,
        forceDirect = forceDirect,
      ).build()
    }
  }
}
