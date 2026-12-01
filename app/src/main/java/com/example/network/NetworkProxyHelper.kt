package com.example.network

import com.example.data.ProxyMode
import com.example.data.ServerConfig
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import okhttp3.Credentials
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

  fun updateActiveConfig(config: ServerConfig) {
    activeConfig = config
    configVersion += 1L
  }

  fun applyProxy(
    builder: OkHttpClient.Builder,
    configProvider: () -> ServerConfig = { activeConfig },
    targetUri: URI? = null,
    externalOnly: Boolean = false,
  ): OkHttpClient.Builder {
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
          override fun select(uri: URI?): List<Proxy> = resolveProxies(uri, configProvider())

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

  fun resolveExplicitProxy(
    config: ServerConfig = activeConfig,
    targetUri: URI? = null,
    propProvider: (String) -> String? = { System.getProperty(it) },
  ): Proxy? {
    val host = targetUri?.host
    return when (config.proxyMode) {
      ProxyMode.DIRECT -> Proxy.NO_PROXY
      ProxyMode.HTTP, ProxyMode.SOCKS -> {
        if (targetUri != null && config.proxyBypassLocalIp && isLocalOrInternalHost(host)) {
          Proxy.NO_PROXY
        } else if (targetUri != null || !config.proxyBypassLocalIp) {
          val cleanProxyHost = sanitizeProxyHost(config.proxyHost)
          if (cleanProxyHost.isBlank()) {
            null
          } else {
            val type = if (config.proxyMode == ProxyMode.SOCKS) Proxy.Type.SOCKS else Proxy.Type.HTTP
            Proxy(type, InetSocketAddress.createUnresolved(cleanProxyHost, config.proxyPort.coerceIn(1, 65535)))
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
        createHttpProxyFromSystemProperties(
          scheme = targetUri?.scheme ?: "https",
          targetHost = host,
          bypassLocal = config.proxyBypassLocalIp && targetUri != null,
          propProvider = propProvider,
        )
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

  private fun buildManualProxyList(type: Proxy.Type, rawHost: String, rawPort: Int): List<Proxy> {
    val cleanHost = sanitizeProxyHost(rawHost)
    if (cleanHost.isBlank()) return listOf(Proxy.NO_PROXY)
    val port = rawPort.coerceIn(1, 65535)
    return listOf(Proxy(type, InetSocketAddress.createUnresolved(cleanHost, port)))
  }

  private fun sanitizeProxyHost(raw: String): String {
    var host = raw.trim()
    val schemeIdx = host.indexOf("://")
    if (schemeIdx >= 0) {
      host = host.substring(schemeIdx + 3)
    }
    host = host.substringBefore('/').substringBefore('?')
    if (host.contains('@')) {
      host = host.substringAfterLast('@')
    }
    if (host.startsWith("[") && host.contains("]")) {
      host = host.substring(1, host.indexOf(']'))
    } else if (host.count { it == ':' } == 1) {
      host = host.substringBefore(':')
    }
    return host.trim()
  }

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
      return listOf(sysHttpProxy)
    }
    val propSocksHost = propProvider("socksProxyHost")?.trim()?.takeIf { it.isNotEmpty() }
    if (propSocksHost != null) {
      val port = propProvider("socksProxyPort")?.toIntOrNull() ?: 1080
      return buildManualProxyList(Proxy.Type.SOCKS, propSocksHost, port)
    }

    // 2. Environment variables (HTTPS_PROXY / HTTP_PROXY / ALL_PROXY)
    val envProxy = parseSystemEnvProxy(uri, envProvider)
    if (envProxy != null) {
      return buildManualProxyList(envProxy.type, envProxy.host, envProxy.port)
    }

    // 3. OS native ProxySelector (Windows WinHTTP/IE settings via java.net.useSystemProxies=true, or Android system proxy)
    val selected = runCatching {
      if (uri != null) defaultOsProxySelector?.select(uri) else null
    }.getOrNull()
    if (!selected.isNullOrEmpty()) {
      return selected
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

  private fun matchesNoProxyList(host: String, rawNoProxy: String?): Boolean {
    if (rawNoProxy.isNullOrBlank()) return false
    val lowerHost = host.lowercase(Locale.US)
    val tokens = rawNoProxy.split(',', '|', ';').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
    return tokens.any { pattern ->
      when {
        pattern == "*" -> true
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
