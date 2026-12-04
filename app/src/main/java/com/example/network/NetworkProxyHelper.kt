package com.example.network

import com.example.data.ProxyMode
import com.example.data.ServerConfig
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Shared proxy configuration & dynamic OkHttp ProxySelector / ProxyAuthenticator
 * for both Android and Windows Desktop builds.
 */
object NetworkProxyHelper {

  private val defaultOsProxySelector: ProxySelector? = runCatching { ProxySelector.getDefault() }.getOrNull()

  @Volatile
  var activeConfig: ServerConfig = ServerConfig()
    private set

  @Volatile
  var configVersion: Long = 0L
    private set

  /**
   * Optional platform hook (set by Windows Desktop on startup) to inspect OS-native
   * proxy settings (e.g., Windows Registry Internet Settings, PAC scripts, WinHTTP).
   */
  @Volatile
  var osProxyResolver: ((URI) -> List<Proxy>)? = null

  /**
   * Optional platform hook (set by Windows Desktop on startup) to supply an SSLSocketFactory
   * and X509TrustManager combining default Java CAs with Windows-ROOT corporate CAs.
   */
  @Volatile
  var customSslSocketFactoryProvider: (() -> Pair<SSLSocketFactory, X509TrustManager>?)? = null

  fun updateActiveConfig(config: ServerConfig) {
    activeConfig = config
    configVersion += 1L
  }

  fun applyProxy(
    builder: OkHttpClient.Builder,
    configProvider: () -> ServerConfig = { activeConfig },
    targetUri: URI? = null,
    externalOnly: Boolean = false,
    forceDirect: Boolean = false,
  ): OkHttpClient.Builder {
    applyCustomSslIfPresent(builder)
    if (forceDirect) {
      return builder.proxy(Proxy.NO_PROXY)
    }

    val initialCfg = configProvider()
    val effectiveCfg = if (externalOnly) initialCfg.copy(proxyBypassLocalIp = false) else initialCfg
    val explicitProxy = if (targetUri != null || externalOnly) {
      resolveExplicitProxy(config = effectiveCfg, targetUri = targetUri)
    } else {
      null
    }
    if (explicitProxy != null) {
      builder.proxy(explicitProxy)
    }
    return builder
      .proxySelector(
        object : ProxySelector() {
          override fun select(uri: URI?): List<Proxy> {
            val cfg = configProvider()
            return resolveProxies(uri, cfg)
          }

          override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
            runCatching { defaultOsProxySelector?.connectFailed(uri, sa, ioe) }
          }
        },
      )
      .proxyAuthenticator { route, response ->
        if (response.request.header("Proxy-Authorization") != null) {
          return@proxyAuthenticator null
        }
        val cfg = configProvider()
        val targetRouteUri = runCatching { route?.address?.url?.toUri() }.getOrNull()
        val creds = resolveCredentials(cfg, targetRouteUri) ?: return@proxyAuthenticator null
        val basic = Credentials.basic(creds.first, creds.second)
        response.request.newBuilder()
          .header("Proxy-Authorization", basic)
          .build()
      }
  }

  fun applyCustomSslIfPresent(builder: OkHttpClient.Builder): OkHttpClient.Builder {
    val pair = runCatching { customSslSocketFactoryProvider?.invoke() }.getOrNull() ?: return builder
    return builder.sslSocketFactory(pair.first, pair.second)
  }

  fun isProxyOrConnectFailure(t: Throwable): Boolean {
    var cur: Throwable? = t
    var depth = 0
    while (cur != null && depth < 8) {
      if (cur is ConnectException ||
        cur is SocketTimeoutException ||
        cur is UnknownHostException ||
        cur is NoRouteToHostException ||
        cur is SSLException ||
        cur is java.io.EOFException ||
        cur is java.net.ProtocolException ||
        cur is java.net.SocketException
      ) {
        return true
      }
      val msg = cur.message.orEmpty().lowercase(Locale.US)
      if (msg.contains("proxy") ||
        msg.contains("timed out") ||
        msg.contains("connect") ||
        msg.contains("407") ||
        msg.contains("unexpected end of stream") ||
        msg.contains("stream was reset")
      ) {
        return true
      }
      cur = cur.cause
      depth++
    }
    return false
  }

  fun resolveSystemFallbackProxy(
    uri: URI,
    envProvider: (String) -> String? = { System.getenv(it) },
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Proxy? {
    val candidates = resolveSystemProxies(
      uri = uri,
      bypassLocal = false,
      envProvider = envProvider,
      propProvider = propProvider,
    )
    return candidates.firstOrNull { it != Proxy.NO_PROXY }
  }

  fun hasAnyConfiguredOrSystemProxy(
    uri: URI,
    config: ServerConfig = activeConfig,
    envProvider: (String) -> String? = { System.getenv(it) },
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Boolean {
    if (config.proxyHost.trim().isNotEmpty()) return true
    return resolveSystemFallbackProxy(uri, envProvider, propProvider) != null
  }

  fun executeHttpUrlConnection(
    urlString: String,
    config: ServerConfig = activeConfig,
    method: String = "GET",
    formParams: Map<String, String>? = null,
    headers: Map<String, String> = emptyMap(),
    bypassCustomServer: Boolean = config.proxyBypassCustomServer,
    bypassLocalIp: Boolean = config.proxyBypassLocalIp,
    timeoutMs: Int = 12_000,
    logs: MutableList<String>? = null,
    cookieJar: CookieJar? = null,
  ): Pair<Int, String>? {
    val res = executeBinaryUrlConnection(
      urlString = urlString,
      config = config,
      method = method,
      formParams = formParams,
      headers = headers,
      bypassCustomServer = bypassCustomServer,
      bypassLocalIp = bypassLocalIp,
      timeoutMs = timeoutMs,
      logs = logs,
      cookieJar = cookieJar,
    ) ?: return null
    val code = res.first
    val bytes = res.second
    val contentType = res.third
    return code to decodeSmartCharset(bytes, contentType)
  }

  fun executeBinaryUrlConnection(
    urlString: String,
    config: ServerConfig = activeConfig,
    method: String = "GET",
    formParams: Map<String, String>? = null,
    headers: Map<String, String> = emptyMap(),
    bypassCustomServer: Boolean = config.proxyBypassCustomServer,
    bypassLocalIp: Boolean = config.proxyBypassLocalIp,
    timeoutMs: Int = 12_000,
    logs: MutableList<String>? = null,
    cookieJar: CookieJar? = null,
  ): Triple<Int, ByteArray, String?>? {
    val uri = runCatching { URI(urlString) }.getOrNull() ?: return null
    val url = runCatching { uri.toURL() }.getOrNull() ?: return null
    val httpUrl = urlString.toHttpUrlOrNull()
    val effectiveCfg = config.copy(
      proxyBypassCustomServer = bypassCustomServer,
      proxyBypassLocalIp = bypassLocalIp,
    )
    val candidates = LinkedHashSet<Proxy>()
    resolveProxies(uri, effectiveCfg).forEach { candidates.add(it) }
    resolveSystemFallbackProxy(uri)?.let { candidates.add(it) }
    candidates.add(Proxy.NO_PROXY)

    val sslPair = runCatching { customSslSocketFactoryProvider?.invoke() }.getOrNull()
    val creds = resolveCredentials(effectiveCfg, uri)
    if (creds != null) {
      runCatching {
        java.net.Authenticator.setDefault(
          object : java.net.Authenticator() {
            override fun getPasswordAuthentication(): java.net.PasswordAuthentication? {
              return if (requestorType == RequestorType.PROXY) {
                java.net.PasswordAuthentication(creds.first, creds.second.toCharArray())
              } else {
                null
              }
            }
          },
        )
      }
    }

    for (proxy in candidates) {
      val authAttempts = if (creds != null && proxy != Proxy.NO_PROXY) listOf(true, false) else listOf(false)
      for (sendBasicHeader in authAttempts) {
        try {
          val conn = (url.openConnection(proxy) as? java.net.HttpURLConnection) ?: break
          if (conn is javax.net.ssl.HttpsURLConnection && sslPair != null) {
            conn.sslSocketFactory = sslPair.first
          }
          conn.requestMethod = method
          conn.instanceFollowRedirects = true
          conn.connectTimeout = timeoutMs
          conn.readTimeout = timeoutMs
          conn.useCaches = false
          conn.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; Meteotablo/1.0)")
          headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
          if (cookieJar != null && httpUrl != null && headers.keys.none { it.equals("Cookie", ignoreCase = true) }) {
            val jarCookies = cookieJar.loadForRequest(httpUrl)
            if (jarCookies.isNotEmpty()) {
              conn.setRequestProperty("Cookie", jarCookies.joinToString("; ") { "${it.name}=${it.value}" })
            }
          }
          if (sendBasicHeader && creds != null) {
            conn.setRequestProperty("Proxy-Authorization", Credentials.basic(creds.first, creds.second))
          }
          if (method.equals("POST", ignoreCase = true) && formParams != null) {
            conn.doOutput = true
            // Legacy Perl cgi-lib.pl strictly requires exact "application/x-www-form-urlencoded" without charset parameter
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val encoded = formParams.entries.joinToString("&") { (k, v) ->
              "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
            }
            val payloadBytes = encoded.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(payloadBytes.size)
            conn.outputStream.use { out -> out.write(payloadBytes) }
          }
          val code = conn.responseCode
          if (cookieJar != null && httpUrl != null) {
            val headersBuilder = Headers.Builder()
            conn.headerFields?.forEach { (key, values) ->
              if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                values?.forEach { rawCookie ->
                  if (!rawCookie.isNullOrBlank()) {
                    headersBuilder.add("Set-Cookie", rawCookie)
                  }
                }
              }
            }
            val parsedCookies = Cookie.parseAll(httpUrl, headersBuilder.build())
            if (parsedCookies.isNotEmpty()) {
              cookieJar.saveFromResponse(httpUrl, parsedCookies)
            }
          }
          val contentType = conn.contentType
          val stream = if (code in 200..399) conn.inputStream else conn.errorStream
          val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
          conn.disconnect()
          if (code == 407) {
            logs?.add("UrlConn proxy $proxy HTTP 407 (basic=$sendBasicHeader)")
            continue
          }
          logs?.add("UrlConn [$proxy] HTTP $code (${bytes.size}B)")
          return Triple(code, bytes, contentType)
        } catch (e: Throwable) {
          logs?.add("UrlConn [$proxy] ошибка: ${e.message ?: e::class.simpleName}")
          break
        }
      }
    }
    return null
  }

  private fun decodeSmartCharset(bytes: ByteArray, contentType: String?): String {
    if (bytes.isEmpty()) return ""
    if (!contentType.isNullOrBlank()) {
      val charsetName = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)
        .find(contentType)
        ?.groupValues
        ?.getOrNull(1)
      val cs = charsetName?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() }
      if (cs != null) return String(bytes, cs)
    }
    val strictUtf8 = runCatching {
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        .decode(java.nio.ByteBuffer.wrap(bytes))
        .toString()
    }.getOrNull()
    if (strictUtf8 != null) return strictUtf8
    return runCatching { String(bytes, java.nio.charset.Charset.forName("KOI8-R")) }
      .recoverCatching { String(bytes, java.nio.charset.Charset.forName("windows-1251")) }
      .getOrElse { String(bytes, Charsets.UTF_8) }
  }

  /**
   * Builds an OkHttp [Proxy] (`Proxy.Type.HTTP`) directly from standard JVM system properties
   * (`http.proxyHost`, `http.proxyPort`, `https.proxyHost`, `https.proxyPort`, `http.nonProxyHosts`).
   */
  fun createHttpProxyFromSystemProperties(
    scheme: String = "https",
    targetHost: String? = null,
    bypassLocal: Boolean = true,
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Proxy? {
    if (bypassLocal && isLocalOrInternalHost(targetHost)) {
      return null
    }
    val nonProxyHosts = propProvider("http.nonProxyHosts")
    if (!targetHost.isNullOrBlank() && matchesNoProxyList(targetHost, nonProxyHosts)) {
      return null
    }
    val lowerScheme = scheme.lowercase(Locale.US)
    val httpsHost = propProvider("https.proxyHost")?.trim()?.takeIf { it.isNotEmpty() }
    val httpHost = propProvider("http.proxyHost")?.trim()?.takeIf { it.isNotEmpty() }

    val selectedHost: String?
    val selectedPort: Int
    if (lowerScheme == "http") {
      selectedHost = httpHost
      selectedPort = propProvider("http.proxyPort")?.trim()?.toIntOrNull() ?: 8080
    } else {
      if (httpsHost != null) {
        selectedHost = httpsHost
        selectedPort = propProvider("https.proxyPort")?.trim()?.toIntOrNull()
          ?: propProvider("http.proxyPort")?.trim()?.toIntOrNull()
          ?: 8080
      } else {
        selectedHost = httpHost
        selectedPort = propProvider("http.proxyPort")?.trim()?.toIntOrNull() ?: 8080
      }
    }
    val cleanHost = selectedHost?.let(::sanitizeProxyHost)?.takeIf { it.isNotEmpty() } ?: return null
    val safePort = selectedPort.coerceIn(1, 65535)
    return Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(cleanHost, safePort))
  }

  fun isCustomServerTarget(uri: URI?, config: ServerConfig): Boolean {
    val targetHost = uri?.host?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return false
    val cfgHost = runCatching {
      URI(ServerConfig.normalizeServerUrl(config.url)).host?.trim()?.lowercase(Locale.US)
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return false
    return targetHost == cfgHost
  }

  fun shouldBypassProxy(
    uri: URI?,
    config: ServerConfig,
    propProvider: (String) -> String? = { System.getProperty(it) },
    envProvider: (String) -> String? = { System.getenv(it) },
  ): Boolean {
    val host = uri?.host
    if (config.proxyBypassLocalIp && isLocalOrInternalHost(host)) return true
    if (config.proxyBypassCustomServer && isCustomServerTarget(uri, config)) return true
    val noProxyRaw = envProvider("NO_PROXY") ?: envProvider("no_proxy") ?: propProvider("http.nonProxyHosts")
    if (!host.isNullOrBlank() && matchesNoProxyList(host, noProxyRaw)) return true
    return false
  }

  fun resolveExplicitProxy(
    config: ServerConfig = activeConfig,
    targetUri: URI? = null,
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Proxy? {
    val host = targetUri?.host
    if (targetUri != null && config.proxyBypassCustomServer && isCustomServerTarget(targetUri, config)) {
      return Proxy.NO_PROXY
    }
    return when (config.proxyMode) {
      ProxyMode.DIRECT -> Proxy.NO_PROXY
      ProxyMode.HTTP, ProxyMode.SOCKS -> {
        if (targetUri != null && config.proxyBypassLocalIp && isLocalOrInternalHost(host)) {
          Proxy.NO_PROXY
        } else if (targetUri != null || !config.proxyBypassLocalIp) {
          val (cleanProxyHost, resolvedPort) = extractHostAndPort(config.proxyHost, config.proxyPort)
          if (cleanProxyHost.isBlank()) {
            null
          } else {
            val type = if (config.proxyMode == ProxyMode.SOCKS) Proxy.Type.SOCKS else Proxy.Type.HTTP
            Proxy(type, InetSocketAddress.createUnresolved(cleanProxyHost, resolvedPort))
          }
        } else {
          null
        }
      }
      ProxyMode.SYSTEM -> {
        val nonProxyRaw = propProvider("http.nonProxyHosts")
        if (targetUri != null &&
          ((config.proxyBypassLocalIp && isLocalOrInternalHost(host)) || matchesNoProxyList(host.orEmpty(), nonProxyRaw))
        ) {
          return Proxy.NO_PROXY
        }
        if (targetUri == null && (!nonProxyRaw.isNullOrBlank() || config.proxyBypassLocalIp)) {
          return null
        }
        val propProxy = createHttpProxyFromSystemProperties(
          scheme = targetUri?.scheme ?: "https",
          targetHost = host,
          bypassLocal = config.proxyBypassLocalIp && targetUri != null,
          propProvider = propProvider,
        )
        if (propProxy != null) return propProxy

        // On desktop platforms with OS registry/PAC resolver, also resolve explicit proxy for single-host URLs
        if (targetUri != null) {
          val osCandidates = runCatching { osProxyResolver?.invoke(targetUri) }.getOrNull().orEmpty()
          val firstProxy = osCandidates.firstOrNull { it != Proxy.NO_PROXY }
          if (firstProxy != null) return firstProxy
        }
        null
      }
    }
  }

  fun resolveProxies(
    uri: URI?,
    config: ServerConfig = activeConfig,
    envProvider: (String) -> String? = { System.getenv(it) },
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): List<Proxy> {
    val host = uri?.host
    if (config.proxyBypassCustomServer && isCustomServerTarget(uri, config)) {
      return listOf(Proxy.NO_PROXY)
    }
    return when (config.proxyMode) {
      ProxyMode.DIRECT -> listOf(Proxy.NO_PROXY)
      ProxyMode.HTTP -> {
        if (config.proxyBypassLocalIp && isLocalOrInternalHost(host)) {
          listOf(Proxy.NO_PROXY)
        } else {
          buildManualProxyList(Proxy.Type.HTTP, config.proxyHost, config.proxyPort)
        }
      }
      ProxyMode.SOCKS -> {
        if (config.proxyBypassLocalIp && isLocalOrInternalHost(host)) {
          listOf(Proxy.NO_PROXY)
        } else {
          buildManualProxyList(Proxy.Type.SOCKS, config.proxyHost, config.proxyPort)
        }
      }
      ProxyMode.SYSTEM -> resolveSystemProxies(
        uri = uri,
        bypassLocal = config.proxyBypassLocalIp,
        envProvider = envProvider,
        propProvider = propProvider,
      )
    }
  }

  fun resolveCredentials(
    config: ServerConfig = activeConfig,
    uri: URI? = null,
    envProvider: (String) -> String? = { System.getenv(it) },
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Pair<String, String>? {
    if (config.proxyMode == ProxyMode.DIRECT) return null
    val manualUser = config.proxyUsername.trim()
    if (manualUser.isNotEmpty()) {
      return manualUser to config.proxyPassword
    }
    if (config.proxyMode == ProxyMode.SYSTEM) {
      val parsed = parseSystemEnvProxy(uri, envProvider)
      if (parsed != null && !parsed.username.isNullOrBlank()) {
        return parsed.username to parsed.password.orEmpty()
      }
      val scheme = uri?.scheme?.lowercase(Locale.US)
      val propUser = when (scheme) {
        "https" -> propProvider("https.proxyUser") ?: propProvider("http.proxyUser")
        else -> propProvider("http.proxyUser") ?: propProvider("https.proxyUser")
      }?.trim()
      val propPass = when (scheme) {
        "https" -> propProvider("https.proxyPassword") ?: propProvider("http.proxyPassword")
        else -> propProvider("http.proxyPassword") ?: propProvider("https.proxyPassword")
      }.orEmpty()
      if (!propUser.isNullOrBlank()) {
        return propUser to propPass
      }
    }
    return null
  }

  fun describeActiveRouteSummary(
    uri: URI = URI("https://aviationweather.gov/"),
    config: ServerConfig = activeConfig,
  ): String {
    val selected = resolveProxies(uri, config)
    val first = selected.firstOrNull() ?: Proxy.NO_PROXY
    return when {
      config.proxyMode == ProxyMode.DIRECT -> "DIRECT"
      first.type() == Proxy.Type.DIRECT -> "DIRECT"
      else -> "${first.type()} ${first.address()}"
    }
  }

  private fun buildManualProxyList(type: Proxy.Type, rawHost: String, rawPort: Int): List<Proxy> {
    val (cleanHost, resolvedPort) = extractHostAndPort(rawHost, rawPort)
    if (cleanHost.isBlank()) return listOf(Proxy.NO_PROXY)
    return listOf(Proxy(type, InetSocketAddress.createUnresolved(cleanHost, resolvedPort)))
  }

  private fun extractHostAndPort(raw: String, fallbackPort: Int): Pair<String, Int> {
    var host = raw.trim()
    val schemeIdx = host.indexOf("://")
    if (schemeIdx >= 0) {
      host = host.substring(schemeIdx + 3)
    }
    host = host.substringBefore('/').substringBefore('?')
    if (host.contains('@')) {
      host = host.substringAfterLast('@')
    }
    var extractedPort: Int? = null
    if (host.startsWith("[") && host.contains("]")) {
      val endIdx = host.indexOf(']')
      val after = host.substring(endIdx + 1).trim()
      if (after.startsWith(":")) {
        extractedPort = after.substring(1).toIntOrNull()?.takeIf { it in 1..65535 }
      }
      host = host.substring(1, endIdx)
    } else if (host.count { it == ':' } == 1) {
      extractedPort = host.substringAfter(':').trim().toIntOrNull()?.takeIf { it in 1..65535 }
      host = host.substringBefore(':')
    }
    return host.trim() to (extractedPort ?: fallbackPort).coerceIn(1, 65535)
  }

  private fun sanitizeProxyHost(raw: String): String = extractHostAndPort(raw, 8080).first

  private fun resolveSystemProxies(
    uri: URI?,
    bypassLocal: Boolean,
    envProvider: (String) -> String?,
    propProvider: (String) -> String?,
  ): List<Proxy> {
    val targetHost = uri?.host
    if (bypassLocal && isLocalOrInternalHost(targetHost)) {
      return listOf(Proxy.NO_PROXY)
    }
    val noProxyRaw = envProvider("NO_PROXY") ?: envProvider("no_proxy") ?: propProvider("http.nonProxyHosts")
    if (!targetHost.isNullOrBlank() && matchesNoProxyList(targetHost, noProxyRaw)) {
      return listOf(Proxy.NO_PROXY)
    }

    val scheme = uri?.scheme?.lowercase(Locale.US) ?: "https"
    // 1. Explicit JVM proxy system properties
    val sysHttpProxy = createHttpProxyFromSystemProperties(
      scheme = scheme,
      targetHost = targetHost,
      bypassLocal = bypassLocal,
      propProvider = propProvider,
    )
    if (sysHttpProxy != null) {
      return listOf(sysHttpProxy, Proxy.NO_PROXY)
    }
    val propSocksHost = propProvider("socksProxyHost")?.trim()?.takeIf { it.isNotEmpty() }
    if (propSocksHost != null) {
      val port = propProvider("socksProxyPort")?.toIntOrNull() ?: 1080
      return buildManualProxyList(Proxy.Type.SOCKS, propSocksHost, port) + Proxy.NO_PROXY
    }

    // 2. Environment variables (HTTPS_PROXY / HTTP_PROXY / ALL_PROXY)
    val envProxy = parseSystemEnvProxy(uri, envProvider)
    if (envProxy != null) {
      return buildManualProxyList(envProxy.type, envProxy.host, envProxy.port) + Proxy.NO_PROXY
    }

    // 3. Platform-specific OS resolver (e.g. Windows Registry / PAC / WinHTTP)
    if (uri != null) {
      val osResolved = runCatching { osProxyResolver?.invoke(uri) }.getOrNull()
      if (!osResolved.isNullOrEmpty()) {
        val withDirectFallback = if (Proxy.NO_PROXY in osResolved) osResolved else (osResolved + Proxy.NO_PROXY)
        return withDirectFallback
      }
    }

    // 4. JVM default OS ProxySelector (java.net.useSystemProxies=true, or Android system proxy)
    val selected = runCatching {
      if (uri != null) defaultOsProxySelector?.select(uri) else null
    }.getOrNull()
    if (!selected.isNullOrEmpty()) {
      return if (Proxy.NO_PROXY in selected) selected else (selected + Proxy.NO_PROXY)
    }
    return listOf(Proxy.NO_PROXY)
  }

  private data class ParsedProxySpec(
    val type: Proxy.Type,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
  )

  private fun parseSystemEnvProxy(
    uri: URI?,
    envProvider: (String) -> String?,
  ): ParsedProxySpec? {
    val scheme = uri?.scheme?.lowercase(Locale.US)
    val raw = when (scheme) {
      "https" -> envProvider("HTTPS_PROXY") ?: envProvider("https_proxy")
        ?: envProvider("HTTP_PROXY") ?: envProvider("http_proxy")
        ?: envProvider("ALL_PROXY") ?: envProvider("all_proxy")
      else -> envProvider("HTTP_PROXY") ?: envProvider("http_proxy")
        ?: envProvider("HTTPS_PROXY") ?: envProvider("https_proxy")
        ?: envProvider("ALL_PROXY") ?: envProvider("all_proxy")
    }?.trim()?.takeIf { it.isNotEmpty() } ?: return null

    val withScheme = if (raw.contains("://")) raw else "http://$raw"
    val parsedUri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    val host = parsedUri.host?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val proxyScheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
    val type = if (proxyScheme.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP
    val port = if (parsedUri.port in 1..65535) {
      parsedUri.port
    } else if (type == Proxy.Type.SOCKS) {
      1080
    } else if (proxyScheme == "https") {
      443
    } else {
      8080
    }
    var user: String? = null
    var pass: String? = null
    val userInfo = parsedUri.rawUserInfo
    if (!userInfo.isNullOrBlank()) {
      val sep = userInfo.indexOf(':')
      if (sep >= 0) {
        user = decodeUrlPart(userInfo.substring(0, sep))
        pass = decodeUrlPart(userInfo.substring(sep + 1))
      } else {
        user = decodeUrlPart(userInfo)
      }
    }
    return ParsedProxySpec(type = type, host = host, port = port, username = user, password = pass)
  }

  private fun decodeUrlPart(value: String): String {
    return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
  }

  fun matchesNoProxyList(host: String, rawNoProxy: String?): Boolean {
    if (rawNoProxy.isNullOrBlank()) return false
    val lowerHost = host.lowercase(Locale.US)
    val tokens = rawNoProxy.split(',', '|', ';').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
    return tokens.any { pattern ->
      when {
        pattern == "*" || pattern == "<local>" -> pattern == "*" || isLocalOrInternalHost(lowerHost)
        pattern.contains('*') -> {
          val regexStr = pattern.split('*').joinToString(".*") { Regex.escape(it) }
          Regex("^$regexStr$").matches(lowerHost) ||
            (pattern.startsWith("*.") && lowerHost == pattern.removePrefix("*."))
        }
        pattern.startsWith(".") -> lowerHost.endsWith(pattern) || lowerHost == pattern.removePrefix(".")
        else -> lowerHost == pattern || lowerHost.endsWith(".$pattern")
      }
    }
  }

  fun isLocalOrInternalHost(host: String?): Boolean {
    val clean = host?.trim()?.trim('[', ']')?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return false
    if (clean == "localhost" ||
      clean == "::1" ||
      clean == "0:0:0:0:0:0:0:1" ||
      clean.endsWith(".local") ||
      clean.endsWith(".internal") ||
      clean.endsWith(".lan") ||
      clean.startsWith("fe80:") ||
      clean.startsWith("fc00:") ||
      clean.startsWith("fd")
    ) {
      return true
    }
    val parts = clean.split('.')
    if (parts.size == 4) {
      val octets = parts.map { it.toIntOrNull() }
      if (octets.all { it != null && it in 0..255 }) {
        val a = octets[0]!!
        val b = octets[1]!!
        if (a == 127 || a == 10 || a == 0) return true
        if (a == 192 && b == 168) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
      }
    }
    return false
  }
}
