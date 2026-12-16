package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Data Transfer Object matching aviationweather.gov `/api/data/metar?format=json`.
 */
data class AwcMetarDto(
  @param:Json(name = "icaoId") val icaoId: String? = null,
  @param:Json(name = "rawOb") val rawOb: String? = null,
  @param:Json(name = "obsTime") val obsTime: Long? = null,
  @param:Json(name = "temp") val temp: Double? = null,
  @param:Json(name = "dewp") val dewp: Double? = null,
  @param:Json(name = "wdir") val wdir: Any? = null,
  @param:Json(name = "wspd") val wspd: Int? = null,
  @param:Json(name = "wgst") val wgst: Int? = null,
  @param:Json(name = "visib") val visib: Any? = null,
  @param:Json(name = "altim") val altim: Double? = null,
  @param:Json(name = "slp") val slp: Double? = null,
  @param:Json(name = "lat") val lat: Double? = null,
  @param:Json(name = "lon") val lon: Double? = null,
  @param:Json(name = "elev") val elev: Int? = null,
  @param:Json(name = "name") val name: String? = null,
  @param:Json(name = "fltcat") val fltcat: String? = null,
  @param:Json(name = "wxString") val wxString: String? = null,
)

/**
 * Data Transfer Object matching aviationweather.gov `/api/data/taf?format=json`.
 */
data class AwcTafDto(
  @param:Json(name = "icaoId") val icaoId: String? = null,
  @param:Json(name = "rawTAF") val rawTaf: String? = null,
  @param:Json(name = "issueTime") val issueTime: Long? = null,
  @param:Json(name = "validTimeFrom") val validTimeFrom: Long? = null,
  @param:Json(name = "validTimeTo") val validTimeTo: Long? = null,
  @param:Json(name = "lat") val lat: Double? = null,
  @param:Json(name = "lon") val lon: Double? = null,
  @param:Json(name = "elev") val elev: Int? = null,
  @param:Json(name = "name") val name: String? = null,
)

/**
 * Dedicated Retrofit service interface for fetching METAR and TAF reports from
 * the NOAA/NWS Aviation Weather Center (`aviationweather.gov`) API.
 */
interface AviationWeatherGovService {

  @GET("api/data/airport")
  suspend fun fetchAirports(
    @Query("ids") icaoIds: String,
    @Query("format") format: String = "json",
  ): Response<List<AwcAirportDto>>

  @GET("api/data/metar")
  suspend fun fetchMetar(
    @Query("ids") icaoIds: String,
    @Query("format") format: String = "json",
    @Query("hours") hours: Int? = null,
  ): Response<List<AwcMetarDto>>

  @GET("api/data/taf")
  suspend fun fetchTaf(
    @Query("ids") icaoIds: String,
    @Query("format") format: String = "json",
    @Query("hours") hours: Int? = null,
  ): Response<List<AwcTafDto>>
}

object AviationWeatherGovServiceFactory {
  const val BASE_URL = "https://aviationweather.gov/"

  fun createMoshi(): Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  fun createOkHttpClient(baseUrl: String = BASE_URL): OkHttpClient {
    val logging = HttpLoggingInterceptor().apply {
      level = HttpLoggingInterceptor.Level.BASIC
    }
    val targetUri = runCatching { java.net.URI(baseUrl) }.getOrNull()
    return NetworkProxyHelper.applyProxy(
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(logging),
      targetUri = targetUri,
      externalOnly = true,
    ).build()
  }

  fun createOkHttpClient(): OkHttpClient = createOkHttpClient(BASE_URL)

  fun create(
    baseUrl: String = BASE_URL,
    okHttpClient: OkHttpClient = createOkHttpClient(baseUrl),
    moshi: Moshi = createMoshi(),
  ): AviationWeatherGovService {
    val normalizedUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
      .baseUrl(normalizedUrl)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(AviationWeatherGovService::class.java)
  }
}
