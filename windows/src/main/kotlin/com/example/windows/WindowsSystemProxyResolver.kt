package com.example.windows

import com.example.network.NetworkProxyHelper
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Resolves native Windows proxy configuration (Registry Internet Settings,
 * AutoConfigURL/PAC, and WinHTTP) plus merges the Windows-ROOT enterprise
 * CA certificate store with the default JVM TrustManager.
 */
object WindowsSystemProxyResolver {

  data class WindowsProxySnapshot(
    val detectedAtMillis: Long,
    val sourceDescription: String,
    val proxyEnabled: Boolean,
    val httpProxyHost: String? = null,
    val httpProxyPort: Int? = null,
    val httpsProxyHost: String? = null,
    val httpsProxyPort: Int? = null,
    val socksProxyHost: String? = null,
    val socksProxyPort: Int? = null,
    val bypassPatterns: String? = null,
    val pacUrl: String? = null,
    val pacProxies: List<Proxy> = emptyList(),
  ) {
    fun primaryDisplaySummary(): String {
      val parts = mutableListOf<String>()
      httpProxyHost?.let { parts.add("HTTP=$it:${httpProxyPort ?: 8080}") }
      httpsProxyHost?.let { parts.add("HTTPS=$it:${httpsProxyPort ?: 8080}") }
      socksProxyHost?.let { parts.add("SOCKS=$it:${socksProxyPort ?: 1080}") }
      if (pacProxies.isNotEmpty()) {
        parts.add("PAC=${pacProxies.joinToString { "${it.type()}:${it.address()}" }}")
      } else if (!pacUrl.isNullOrBlank()) {
        parts.add("PAC=$pacUrl")
      }
      return if (parts.isEmpty()) sourceDescription else "$sourceDescription (${parts.joinToString(", ")})"
    }
  }

  private const val CACHE_TTL_MS = 30_000L

  @Volatile
  private var cachedSnapshot: WindowsProxySnapshot? = null

  private val mergedSslPair: Pair<SSLSocketFactory, X509TrustManager>? by lazy {
    buildCombinedWindowsSsl()
  }

  fun installHooks() {
    NetworkProxyHelper.osProxyResolver = { uri -> resolveForUri(uri) }
    NetworkProxyHelper.customSslSocketFactoryProvider = { mergedSslPair }
  }

  fun isWindowsOs(): Boolean {
    return System.getProperty("os.name").orEmpty().lowercase(Locale.US).contains("win")
  }

  fun detectSnapshot(forceRefresh: Boolean = false): WindowsProxySnapshot {
    val now = System.currentTimeMillis()
    val cached = cachedSnapshot
    if (!forceRefresh && cached != null && now - cached.detectedAtMillis < CACHE_TTL_MS) {
      return cached
    }
    val resolved = if (isWindowsOs()) {
      probeWindowsSettings(now)
    } else {
      WindowsProxySnapshot(
        detectedAtMillis = now,
        sourceDescription = "Non-Windows OS (JVM/ENV)",
        proxyEnabled = false,
      )
    }
    cachedSnapshot = resolved
    return resolved
  }

  fun resolveForUri(uri: URI): List<Proxy> {
    val host = uri.host?.trim().orEmpty()
    val scheme = uri.scheme?.lowercase(Locale.US) ?: "https"
    val snap = detectSnapshot(forceRefresh = false)
    if (host.isNotEmpty() && !snap.bypassPatterns.isNullOrBlank()) {
      if (NetworkProxyHelper.matchesNoProxyList(host, snap.bypassPatterns)) {
        return listOf(Proxy.NO_PROXY)
      }
    }
    if (snap.proxyEnabled) {
      val list = mutableListOf<Proxy>()
      if (scheme == "https" && !snap.httpsProxyHost.isNullOrBlank()) {
        list.add(
          Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(snap.httpsProxyHost, snap.httpsProxyPort ?: 8080)),
        )
      }
      if (!snap.httpProxyHost.isNullOrBlank()) {
        val candidate = Proxy(
          Proxy.Type.HTTP,
          InetSocketAddress.createUnresolved(snap.httpProxyHost, snap.httpProxyPort ?: 8080),
        )
        if (candidate !in list) list.add(candidate)
      }
      if (!snap.socksProxyHost.isNullOrBlank()) {
        val candidate = Proxy(
          Proxy.Type.SOCKS,
          InetSocketAddress.createUnresolved(snap.socksProxyHost, snap.socksProxyPort ?: 1080),
        )
        if (candidate !in list) list.add(candidate)
      }
      if (list.isNotEmpty()) return list
    }
    if (snap.pacProxies.isNotEmpty()) {
      return snap.pacProxies
    }
    return emptyList()
  }

  private fun probeWindowsSettings(now: Long): WindowsProxySnapshot {
    val registryKeys = listOf(
      "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings",
      "HKCU\\Software\\Policies\\Microsoft\\Windows\\CurrentVersion\\Internet Settings",
      "HKLM\\Software\\Policies\\Microsoft\\Windows\\CurrentVersion\\Internet Settings",
      "HKLM\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings",
    )
    var firstPacCandidate: WindowsProxySnapshot? = null
    var autoDetectEnabled = false

    for (regKey in registryKeys) {
      val regOutput = runQuietCommand(listOf("reg", "query", regKey)) ?: continue
      if (regOutput.isBlank()) continue
      val parsed = parseRegistryOutput(regOutput, now)
      if (parsed.proxyEnabled &&
        (!parsed.httpProxyHost.isNullOrBlank() ||
          !parsed.httpsProxyHost.isNullOrBlank() ||
          !parsed.socksProxyHost.isNullOrBlank())
      ) {
        return parsed
      }
      if (!parsed.pacUrl.isNullOrBlank()) {
        val pacProxies = fetchAndParsePacProxies(parsed.pacUrl)
        if (pacProxies.isNotEmpty()) {
          return parsed.copy(
            sourceDescription = "Windows AutoConfig PAC",
            pacProxies = pacProxies,
          )
        }
        if (firstPacCandidate == null) firstPacCandidate = parsed
      }
      if (regOutput.contains(Regex("""\bAutoDetect\s+REG_DWORD\s+(0x1|1)\b""", RegexOption.IGNORE_CASE))) {
        autoDetectEnabled = true
      }
    }

    val winHttpOutput = runQuietCommand(listOf("netsh", "winhttp", "show", "proxy"))
    if (!winHttpOutput.isNullOrBlank()) {
      val winHttpSnap = parseWinHttpOutput(winHttpOutput, now)
      if (winHttpSnap != null) return winHttpSnap
    }

    if (autoDetectEnabled) {
      val wpadProxies = fetchAndParsePacProxies("http://wpad/wpad.dat")
      if (wpadProxies.isNotEmpty()) {
        return WindowsProxySnapshot(
          detectedAtMillis = now,
          sourceDescription = "Windows WPAD AutoDetect",
          proxyEnabled = true,
          pacUrl = "http://wpad/wpad.dat",
          pacProxies = wpadProxies,
        )
      }
    }

    if (firstPacCandidate != null) {
      return firstPacCandidate
    }

    return WindowsProxySnapshot(
      detectedAtMillis = now,
      sourceDescription = "Windows Direct (no system proxy)",
      proxyEnabled = false,
    )
  }

  internal fun parseRegistryOutput(output: String, now: Long = System.currentTimeMillis()): WindowsProxySnapshot {
    var proxyEnable = false
    var proxyServer: String? = null
    var proxyOverride: String? = null
    var autoConfigUrl: String? = null

    output.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      val match = REG_VALUE_LINE.find(line) ?: return@forEach
      val name = match.groupValues[1].trim()
      val value = match.groupValues[3].trim()
      when {
        name.equals("ProxyEnable", ignoreCase = true) -> {
          proxyEnable = value == "0x1" || value == "1" || value.equals("true", ignoreCase = true)
        }
        name.equals("ProxyServer", ignoreCase = true) -> proxyServer = value.ifBlank { null }
        name.equals("ProxyOverride", ignoreCase = true) -> proxyOverride = value.ifBlank { null }
        name.equals("AutoConfigURL", ignoreCase = true) -> autoConfigUrl = value.ifBlank { null }
      }
    }

    var httpHost: String? = null
    var httpPort: Int? = null
    var httpsHost: String? = null
    var httpsPort: Int? = null
    var socksHost: String? = null
    var socksPort: Int? = null

    val rawServer = proxyServer?.trim().orEmpty()
    if (rawServer.isNotEmpty()) {
      if (rawServer.contains("=")) {
        rawServer.split(';', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() }.forEach { entry ->
          val eqIdx = entry.indexOf('=')
          if (eqIdx > 0) {
            val proto = entry.substring(0, eqIdx).trim().lowercase(Locale.US)
            val hp = parseHostPort(entry.substring(eqIdx + 1), defaultPort = if (proto == "socks" || proto == "socks5") 1080 else 8080)
            if (hp != null) {
              when (proto) {
                "http" -> { httpHost = hp.first; httpPort = hp.second }
                "https" -> { httpsHost = hp.first; httpsPort = hp.second }
                "socks", "socks5" -> { socksHost = hp.first; socksPort = hp.second }
              }
            }
          }
        }
      } else {
        val hp = parseHostPort(rawServer.substringBefore(';'), defaultPort = 8080)
        if (hp != null) {
          httpHost = hp.first
          httpPort = hp.second
          httpsHost = hp.first
          httpsPort = hp.second
        }
      }
    }

    return WindowsProxySnapshot(
      detectedAtMillis = now,
      sourceDescription = if (proxyEnable) "Windows Registry Internet Settings" else "Windows Direct",
      proxyEnabled = proxyEnable,
      httpProxyHost = httpHost,
      httpProxyPort = httpPort,
      httpsProxyHost = httpsHost,
      httpsProxyPort = httpsPort,
      socksProxyHost = socksHost,
      socksProxyPort = socksPort,
      bypassPatterns = proxyOverride,
      pacUrl = autoConfigUrl,
    )
  }

  internal fun parseWinHttpOutput(output: String, now: Long = System.currentTimeMillis()): WindowsProxySnapshot? {
    if (output.contains("Direct access", ignoreCase = true) ||
      output.contains("Прямой доступ", ignoreCase = true)
    ) {
      return null
    }
    var serverLine: String? = null
    var bypassLine: String? = null
    output.lineSequence().forEach { raw ->
      val line = raw.trim()
      if (line.contains("Proxy Server", ignoreCase = true) || line.contains("Прокси-сервер", ignoreCase = true)) {
        serverLine = line.substringAfter(':').trim()
      } else if (line.contains("Bypass List", ignoreCase = true) || line.contains("Список обхода", ignoreCase = true)) {
        bypassLine = line.substringAfter(':').trim()
          .takeIf { it.isNotBlank() && !it.contains("none", ignoreCase = true) && !it.contains("нет", ignoreCase = true) }
      }
    }
    val rawServer = serverLine?.takeIf { it.isNotBlank() } ?: return null
    val token = rawServer.substringBefore(';').trim()
    val cleanedServer = if (token.contains('=')) token.substringAfter('=').trim() else token
    val hp = parseHostPort(cleanedServer, defaultPort = 8080) ?: return null
    return WindowsProxySnapshot(
      detectedAtMillis = now,
      sourceDescription = "Windows WinHTTP",
      proxyEnabled = true,
      httpProxyHost = hp.first,
      httpProxyPort = hp.second,
      httpsProxyHost = hp.first,
      httpsProxyPort = hp.second,
      bypassPatterns = bypassLine,
    )
  }

  internal fun parsePacScriptProxies(pacBody: String): List<Proxy> {
    if (pacBody.isBlank()) return emptyList()
    val out = mutableListOf<Proxy>()
    PAC_DIRECTIVE_REGEX.findAll(pacBody).forEach { match ->
      val kind = match.groupValues[1].uppercase(Locale.US)
      val hostPort = parseHostPort(match.groupValues[2], defaultPort = if (kind.startsWith("SOCKS")) 1080 else 8080)
      if (hostPort != null) {
        val type = if (kind.startsWith("SOCKS")) Proxy.Type.SOCKS else Proxy.Type.HTTP
        val proxy = Proxy(type, InetSocketAddress.createUnresolved(hostPort.first, hostPort.second))
        if (proxy !in out) out.add(proxy)
      }
    }
    return out
  }

  private fun fetchAndParsePacProxies(pacUrl: String): List<Proxy> {
    return runCatching {
      val cleanUrl = pacUrl.trim()
      if (cleanUrl.startsWith("file:", ignoreCase = true)) {
        val file = java.io.File(URI(cleanUrl))
        if (file.isFile) {
          return@runCatching parsePacScriptProxies(file.readText(Charsets.UTF_8))
        }
      }
      val conn = URI(cleanUrl).toURL().openConnection(Proxy.NO_PROXY)
      conn.connectTimeout = 3000
      conn.readTimeout = 3000
      conn.getInputStream().bufferedReader(Charsets.UTF_8).use { reader ->
        parsePacScriptProxies(reader.readText())
      }
    }.getOrDefault(emptyList())
  }

  internal fun parseHostPort(raw: String, defaultPort: Int = 8080): Pair<String, Int>? {
    var clean = raw.trim()
    val schemeIdx = clean.indexOf("://")
    if (schemeIdx >= 0) clean = clean.substring(schemeIdx + 3)
    clean = clean.substringBefore('/').substringBefore('?').trim()
    if (clean.isEmpty()) return null

    if (clean.startsWith("[")) {
      val endBracket = clean.indexOf(']')
      if (endBracket > 1) {
        val host = clean.substring(1, endBracket).trim()
        val after = clean.substring(endBracket + 1).trim()
        val port = if (after.startsWith(":")) {
          after.substring(1).toIntOrNull()?.coerceIn(1, 65535) ?: defaultPort
        } else {
          defaultPort
        }
        return host to port
      }
    }

    val colonIdx = clean.lastIndexOf(':')
    return if (colonIdx > 0 && colonIdx < clean.length - 1) {
      val host = clean.substring(0, colonIdx).trim()
      val port = clean.substring(colonIdx + 1).trim().toIntOrNull()?.coerceIn(1, 65535) ?: defaultPort
      if (host.isNotEmpty()) host to port else null
    } else {
      clean to defaultPort
    }
  }

  internal fun decodeConsoleOutput(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    val utf8 = runCatching {
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        .decode(java.nio.ByteBuffer.wrap(bytes))
        .toString()
    }.getOrNull()
    if (utf8 != null) return utf8
    return runCatching { String(bytes, java.nio.charset.Charset.forName("IBM866")) }
      .recoverCatching { String(bytes, java.nio.charset.Charset.forName("windows-1251")) }
      .getOrElse { String(bytes, Charsets.UTF_8) }
  }

  private fun runQuietCommand(cmd: List<String>): String? {
    return runCatching {
      val proc = ProcessBuilder(cmd)
        .redirectErrorStream(true)
        .start()
      val finished = proc.waitFor(2500L, TimeUnit.MILLISECONDS)
      if (!finished) {
        proc.destroyForcibly()
        return@runCatching null
      }
      val bytes = proc.inputStream.use { it.readBytes() }
      decodeConsoleOutput(bytes)
    }.getOrNull()
  }

  private fun buildCombinedWindowsSsl(): Pair<SSLSocketFactory, X509TrustManager>? {
    return runCatching {
      val defaultTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(null as KeyStore?)
      }
      val defaultTm = defaultTmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
        ?: return@runCatching null

      val winTm = if (isWindowsOs()) {
        runCatching {
          val ks = KeyStore.getInstance("Windows-ROOT")
          ks.load(null, null)
          TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(ks)
          }.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
        }.getOrNull()
      } else {
        null
      }

      if (winTm == null) {
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(defaultTm), null)
        return@runCatching ctx.socketFactory to defaultTm
      }

      val combinedTm = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
          try {
            defaultTm.checkClientTrusted(chain, authType)
          } catch (_: CertificateException) {
            winTm.checkClientTrusted(chain, authType)
          }
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
          try {
            defaultTm.checkServerTrusted(chain, authType)
          } catch (primaryErr: CertificateException) {
            try {
              winTm.checkServerTrusted(chain, authType)
            } catch (_: CertificateException) {
              throw primaryErr
            }
          }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> {
          return (defaultTm.acceptedIssuers.toList() + winTm.acceptedIssuers.toList()).toTypedArray()
        }
      }

      val ctx = SSLContext.getInstance("TLS")
      ctx.init(null, arrayOf(combinedTm), null)
      ctx.socketFactory to combinedTm
    }.getOrNull()
  }

  private val REG_VALUE_LINE = Regex("""^(\S+)\s+(REG_[A-Z_]+)\s+(.*)$""")
  private val PAC_DIRECTIVE_REGEX = Regex("""\b(PROXY|HTTPS|SOCKS|SOCKS5)\s+([A-Za-z0-9.\-:\[\]]+)""", RegexOption.IGNORE_CASE)
}
