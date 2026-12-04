package com.example.network

import com.example.data.ServerConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.Response as OkHttpResponse
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import okio.BufferedSink
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Url

interface MeteoServerApi {

  @GET(".")
  suspend fun getRootPage(): Response<ResponseBody>

  @GET
  suspend fun fetchPage(@Url url: String): Response<ResponseBody>

  @GET
  suspend fun fetchPageWithQuery(
    @Url url: String,
    @QueryMap query: Map<String, String>,
  ): Response<ResponseBody>

  @FormUrlEncoded
  @POST
  suspend fun submitLoginForm(
    @Url url: String,
    @FieldMap fields: Map<String, String>,
  ): Response<ResponseBody>

  @POST("login")
  suspend fun loginJson(@Body request: MeteoLoginRequest): Response<MeteoLoginResponse>

  @GET("api/weather")
  suspend fun getStationWeather(@Query("icao") icao: String): Response<ServerWeatherEnvelopeDto>

  @GET("api/metar")
  suspend fun getMetarList(@Query("ids") icao: String): Response<List<ServerStationWeatherDto>>
}

class SessionCookieJar : CookieJar {
  private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

  override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
    val list = store.getOrPut(url.host) { mutableListOf() }
    synchronized(list) {
      cookies.forEach { newCookie ->
        list.removeAll { it.name == newCookie.name && it.path == newCookie.path }
        if (newCookie.expiresAt >= System.currentTimeMillis()) {
          list.add(newCookie)
        }
      }
    }
  }

  override fun loadForRequest(url: HttpUrl): List<Cookie> {
    val list = store[url.host] ?: return emptyList()
    val now = System.currentTimeMillis()
    synchronized(list) {
      list.removeAll { it.expiresAt < now }
      return list.filter { it.matches(url) }
    }
  }
}

class BasicAuthInterceptor(
  private val username: String,
  private val password: String,
  private val preemptive: Boolean = true,
) : Interceptor {
  override fun intercept(chain: Interceptor.Chain): OkHttpResponse {
    val original = chain.request()
    val builder = original.newBuilder()
    if (original.header("User-Agent") == null) {
      builder.header("User-Agent", "Mozilla/5.0 (compatible; Meteotablo/1.0)")
    }
    if (preemptive && username.isNotBlank() && original.header("Authorization") == null) {
      builder.header("Authorization", Credentials.basic(username, password))
    }
    return chain.proceed(builder.build())
  }
}

/**
 * Legacy Perl `cgi-lib.pl` strictly rejects `application/x-www-form-urlencoded; charset=...`.
 * Ensures every form POST goes out with exact `Content-Type: application/x-www-form-urlencoded`.
 */
class RawFormContentTypeInterceptor : Interceptor {
  override fun intercept(chain: Interceptor.Chain): OkHttpResponse {
    val request = chain.request()
    val body = request.body
    val mediaType = body?.contentType()
    val isForm = (mediaType?.type.equals("application", ignoreCase = true) &&
      mediaType?.subtype.equals("x-www-form-urlencoded", ignoreCase = true)) ||
      request.header("Content-Type")?.startsWith("application/x-www-form-urlencoded", ignoreCase = true) == true
    if (body == null || !isForm) {
      return chain.proceed(request)
    }
    val wrappedBody = object : RequestBody() {
      override fun contentType(): MediaType = RAW_FORM_MEDIA_TYPE
      override fun contentLength(): Long = body.contentLength()
      override fun writeTo(sink: BufferedSink) {
        body.writeTo(sink)
      }
    }
    val rebuilt = request.newBuilder()
      .header("Content-Type", RAW_FORM_TYPE_STRING)
      .method(request.method, wrappedBody)
      .build()
    return chain.proceed(rebuilt)
  }

  companion object {
    const val RAW_FORM_TYPE_STRING = "application/x-www-form-urlencoded"
    val RAW_FORM_MEDIA_TYPE: MediaType = RAW_FORM_TYPE_STRING.toMediaType()
  }
}

object MeteoServerRetrofitFactory {

  fun createMoshi(): Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  fun createOkHttpClient(
    config: ServerConfig,
    cookieJar: CookieJar = SessionCookieJar(),
  ): OkHttpClient {
    val logging = HttpLoggingInterceptor().apply {
      level = HttpLoggingInterceptor.Level.BASIC
    }
    val targetUri = runCatching { java.net.URI(ServerConfig.normalizeServerUrl(config.url)) }.getOrNull()
    return NetworkProxyHelper.applyProxy(
      OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .addInterceptor(RawFormContentTypeInterceptor())
        .addInterceptor(BasicAuthInterceptor(config.username, config.password, preemptive = false))
        .authenticator { _, response ->
          if (config.username.isBlank() || response.request.header("Authorization") != null) {
            null
          } else {
            val challenges = response.challenges()
            if (challenges.any { it.scheme.equals("Basic", ignoreCase = true) }) {
              response.request.newBuilder()
                .header("Authorization", Credentials.basic(config.username, config.password))
                .build()
            } else {
              null
            }
          }
        }
        .addInterceptor(logging)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS),
      configProvider = { config },
      targetUri = targetUri,
    ).build()
  }

  fun create(
    config: ServerConfig = ServerConfig(),
    cookieJar: CookieJar = SessionCookieJar(),
    moshi: Moshi = createMoshi(),
  ): MeteoServerApi {
    val baseUrl = ServerConfig.retrofitBaseUrl(config.url)
    val client = createOkHttpClient(config, cookieJar)
    return Retrofit.Builder()
      .baseUrl(baseUrl)
      .client(client)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(MeteoServerApi::class.java)
  }
}
