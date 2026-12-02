package com.example.data

import com.example.domain.AviationWeatherParser
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import com.example.model.RunwayPair
import com.example.network.AviationWeatherGovService
import com.example.network.AviationWeatherGovServiceFactory
import com.example.network.AwcMetarDto
import com.example.network.AwcTafDto
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Repository responsible for fetching and decoding METAR and TAF reports from the
 * aviationweather.gov REST API via [AviationWeatherGovService].
 */
class AviationWeatherGovRepository(
  service: AviationWeatherGovService? = null,
  private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val customService: AviationWeatherGovService? = service

  @Volatile
  private var cachedConfigVersion: Long = Long.MIN_VALUE

  @Volatile
  private var cachedService: AviationWeatherGovService? = service

  private val service: AviationWeatherGovService
    get() {
      customService?.let { return it }
      val currentVersion = com.example.network.NetworkProxyHelper.configVersion
      val existing = cachedService
      if (existing != null && cachedConfigVersion == currentVersion) {
        return existing
      }
      return synchronized(this) {
        val recheck = cachedService
        val latestVersion = com.example.network.NetworkProxyHelper.configVersion
        if (recheck != null && cachedConfigVersion == latestVersion) {
          recheck
        } else {
          AviationWeatherGovServiceFactory.create().also { created ->
            cachedConfigVersion = latestVersion
            cachedService = created
          }
        }
      }
    }

  data class MetarTafFetchResult(
    val icao: String,
    val rawMetar: String?,
    val rawTaf: String?,
    val metarDto: AwcMetarDto?,
    val tafDto: AwcTafDto?,
    val decodedWeather: DecodedWeather?,
    val station: AirportStation,
    val sourceLabel: String = "aviationweather.gov",
  )

  suspend fun fetchMetar(icao: String): Result<AwcMetarDto?> = withContext(dispatcher) {
    val cleanIcao = normalizeIcao(icao)
      ?: return@withContext Result.failure(IllegalArgumentException("Некорректный код ICAO: $icao"))
    try {
      val response = service.fetchMetar(icaoIds = cleanIcao)
      if (!response.isSuccessful) {
        return@withContext Result.failure(
          IllegalStateException("aviationweather.gov METAR HTTP ${response.code()}"),
        )
      }
      val dto = response.body().orEmpty().firstOrNull { !it.rawOb.isNullOrBlank() }
      Result.success(dto)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  suspend fun fetchTaf(icao: String): Result<AwcTafDto?> = withContext(dispatcher) {
    val cleanIcao = normalizeIcao(icao)
      ?: return@withContext Result.failure(IllegalArgumentException("Некорректный код ICAO: $icao"))
    try {
      val response = service.fetchTaf(icaoIds = cleanIcao)
      if (!response.isSuccessful) {
        return@withContext Result.failure(
          IllegalStateException("aviationweather.gov TAF HTTP ${response.code()}"),
        )
      }
      val dto = response.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() }
      Result.success(dto)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  suspend fun fetchMetarAndTaf(
    icao: String,
    stationHint: AirportStation? = null,
  ): Result<MetarTafFetchResult> = withContext(dispatcher) {
    val cleanIcao = normalizeIcao(icao)
      ?: return@withContext Result.failure(IllegalArgumentException("Некорректный код ICAO: $icao"))

    try {
      val (metarOutcome, tafOutcome) = coroutineScope {
        val metarDeferred = async {
          val resp = service.fetchMetar(icaoIds = cleanIcao)
          if (resp.isSuccessful) {
            Result.success(resp.body().orEmpty().firstOrNull { !it.rawOb.isNullOrBlank() })
          } else {
            Result.failure(IllegalStateException("METAR HTTP ${resp.code()}"))
          }
        }
        val tafDeferred = async {
          val resp = service.fetchTaf(icaoIds = cleanIcao)
          if (resp.isSuccessful) {
            Result.success(resp.body().orEmpty().firstOrNull { !it.rawTaf.isNullOrBlank() })
          } else {
            Result.failure(IllegalStateException("TAF HTTP ${resp.code()}"))
          }
        }
        metarDeferred.await() to tafDeferred.await()
      }

      val metarDto = metarOutcome.getOrNull()
      val tafDto = tafOutcome.getOrNull()
      val rawMetar = metarDto?.rawOb?.trim()?.takeIf { it.isNotBlank() }
      val rawTaf = tafDto?.rawTaf?.trim()?.takeIf { it.isNotBlank() }

      if (rawMetar == null && rawTaf == null) {
        val errMsg = listOfNotNull(
          metarOutcome.exceptionOrNull()?.message,
          tafOutcome.exceptionOrNull()?.message,
        ).joinToString("; ").ifBlank { "Нет METAR и TAF для $cleanIcao на aviationweather.gov" }
        return@withContext Result.failure(IllegalStateException(errMsg))
      }

      val resolvedStation = resolveStation(cleanIcao, stationHint, metarDto, tafDto)
      val decodedWeather = if (rawMetar != null) {
        AviationWeatherParser.parse(
          rawMetarInput = rawMetar,
          rawTafInput = rawTaf ?: "TAF $cleanIcao — нет данных",
          station = resolvedStation,
          sourceLabel = "aviationweather.gov",
        )
      } else {
        null
      }

      Result.success(
        MetarTafFetchResult(
          icao = cleanIcao,
          rawMetar = rawMetar,
          rawTaf = rawTaf,
          metarDto = metarDto,
          tafDto = tafDto,
          decodedWeather = decodedWeather,
          station = resolvedStation,
        ),
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  private fun normalizeIcao(icao: String): String? {
    val clean = icao.trim().uppercase(Locale.US)
    return if (ICAO_REGEX.matches(clean)) clean else null
  }

  private fun resolveStation(
    icao: String,
    stationHint: AirportStation?,
    metarDto: AwcMetarDto?,
    tafDto: AwcTafDto?,
  ): AirportStation {
    val catalogMatch = stationHint ?: AirportCatalog.findKnown(icao)
    val lat = metarDto?.lat ?: tafDto?.lat ?: catalogMatch?.latitude ?: 0.0
    val lon = metarDto?.lon ?: tafDto?.lon ?: catalogMatch?.longitude ?: 0.0
    val elev = metarDto?.elev ?: tafDto?.elev ?: catalogMatch?.elevationMeters ?: 0
    val name = metarDto?.name?.takeIf { it.isNotBlank() }
      ?: tafDto?.name?.takeIf { it.isNotBlank() }
      ?: catalogMatch?.name
      ?: "$icao Airport"

    if (catalogMatch != null) {
      return catalogMatch.copy(
        latitude = if (metarDto?.lat != null && catalogMatch.icao !in AirportCatalog.presets.map { it.icao }) lat else catalogMatch.latitude,
        longitude = if (metarDto?.lon != null && catalogMatch.icao !in AirportCatalog.presets.map { it.icao }) lon else catalogMatch.longitude,
        elevationMeters = if (metarDto?.elev != null && catalogMatch.icao !in AirportCatalog.presets.map { it.icao }) elev else catalogMatch.elevationMeters,
      )
    }

    val approxUtcOffset = (lon / 15.0).roundToInt().coerceIn(-12, 14)
    val tzLabel = if (approxUtcOffset >= 0) "UTC+$approxUtcOffset" else "UTC$approxUtcOffset"
    return AirportStation(
      icao = icao,
      name = name,
      city = name,
      latitude = lat,
      longitude = lon,
      elevationMeters = elev,
      utcOffsetHours = approxUtcOffset,
      timezoneLabel = tzLabel,
      runways = listOf(RunwayPair("36", 360, "18", 180)),
    )
  }

  companion object {
    private val ICAO_REGEX = Regex("^[A-Z0-9]{4}$")
  }
}
