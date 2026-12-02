package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.domain.MapLayerStyle
import com.example.domain.TilePlacement
import java.io.File
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object AndroidMapTileLoader {
  private val memoryCache = object : LruCache<String, ImageBitmap>(180) {}
  private val inFlight: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

  @Volatile
  private var cachedVersion: Long = Long.MIN_VALUE

  @Volatile
  private var cachedClient: OkHttpClient? = null

  private val directClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    com.example.network.NetworkProxyHelper.applyProxy(
      OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS),
      externalOnly = true,
      forceDirect = true,
    ).build()
  }

  private fun activeClient(): OkHttpClient {
    val ver = com.example.network.NetworkProxyHelper.configVersion
    val existing = cachedClient
    if (existing != null && cachedVersion == ver) return existing
    return synchronized(this) {
      val recheck = cachedClient
      val latest = com.example.network.NetworkProxyHelper.configVersion
      if (recheck != null && cachedVersion == latest) {
        recheck
      } else {
        com.example.network.NetworkProxyHelper.applyProxy(
          OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS),
          externalOnly = true,
        ).build().also { created ->
          cachedVersion = latest
          cachedClient = created
        }
      }
    }
  }

  private fun executeBytes(request: Request): ByteArray? {
    val primary = runCatching {
      activeClient().newCall(request).execute().use { resp ->
        if (!resp.isSuccessful) null else resp.body?.bytes()
      }
    }.getOrNull()
    if (primary != null) return primary
    if (com.example.network.NetworkProxyHelper.activeConfig.proxyMode == com.example.data.ProxyMode.DIRECT) {
      return null
    }
    return runCatching {
      directClient.newCall(request).execute().use { resp ->
        if (!resp.isSuccessful) null else resp.body?.bytes()
      }
    }.getOrNull()
  }

  fun getCached(key: String): ImageBitmap? = memoryCache.get(key)

  suspend fun loadTile(
    context: Context,
    tile: TilePlacement,
    style: MapLayerStyle,
  ): ImageBitmap? {
    val key = tile.cacheKey(style)
    memoryCache.get(key)?.let { return it }
    if (!inFlight.add(key)) return null

    return try {
      withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "map_tiles/${style.id}")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val diskFile = File(cacheDir, "${tile.z}_${tile.x}_${tile.y}.png")

        if (diskFile.exists() && diskFile.length() > 100L) {
          val bytes = runCatching { diskFile.readBytes() }.getOrNull()
          val decoded = bytes?.let { decodeImageBitmap(it) }
          if (decoded != null) {
            memoryCache.put(key, decoded)
            return@withContext decoded
          }
        }

        val url = style.tileUrl(tile.z, tile.x, tile.y)
        val request = Request.Builder()
          .url(url)
          .header("User-Agent", "Meteotablo/1.0 (Aviation Weather Viewer)")
          .header("Accept", "image/png,image/*")
          .build()

        runCatching {
          val bytes = executeBytes(request) ?: return@runCatching null
          if (bytes.size < 100) return@runCatching null
          val decoded = decodeImageBitmap(bytes) ?: return@runCatching null
          runCatching { diskFile.writeBytes(bytes) }
          memoryCache.put(key, decoded)
          decoded
        }.getOrNull()
      }
    } finally {
      inFlight.remove(key)
    }
  }

  suspend fun loadUrlBitmap(
    cacheKey: String,
    url: String,
  ): ImageBitmap? {
    memoryCache.get(cacheKey)?.let { return it }
    if (!inFlight.add(cacheKey)) return null
    return try {
      withContext(Dispatchers.IO) {
        val request = Request.Builder()
          .url(url)
          .header("User-Agent", "Meteotablo/1.0 (Aviation Weather Radar)")
          .header("Accept", "image/png,image/*")
          .build()
        runCatching {
          val bytes = executeBytes(request) ?: return@runCatching null
          if (bytes.isEmpty()) return@runCatching null
          val decoded = decodeImageBitmap(bytes) ?: return@runCatching null
          memoryCache.put(cacheKey, decoded)
          decoded
        }.getOrNull()
      }
    } finally {
      inFlight.remove(cacheKey)
    }
  }

  private fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    return bmp.asImageBitmap()
  }
}

@Composable
fun rememberMapTileSnapshot(
  context: Context,
  tiles: List<TilePlacement>,
  style: MapLayerStyle,
): Int {
  var revision by remember { mutableIntStateOf(0) }
  val tileSignature = remember(tiles, style) {
    style.id + ":" + tiles.joinToString(",") { "${it.z}/${it.x}/${it.y}" }
  }

  LaunchedEffect(tileSignature) {
    val missing = tiles.filter { AndroidMapTileLoader.getCached(it.cacheKey(style)) == null }
    if (missing.isEmpty()) return@LaunchedEffect

    coroutineScope {
      missing.take(24).map { tile ->
        async {
          val loaded = AndroidMapTileLoader.loadTile(context, tile, style)
          if (loaded != null) {
            revision++
          }
        }
      }.awaitAll()
    }
  }
  return revision
}

@Composable
fun rememberRadarTileSnapshot(
  tiles: List<TilePlacement>,
  host: String,
  frame: com.example.data.RadarFrame?,
  owmApiKey: String = "",
  owmLayerOverride: String? = null,
): Int {
  var revision by remember { mutableIntStateOf(0) }
  val requests = remember(tiles, host, frame, owmApiKey, owmLayerOverride) {
    val f = frame ?: return@remember emptyList()
    tiles
      .map { tile -> f.resolveTileRequest(host, tile.z, tile.x, tile.y, owmApiKey, owmLayerOverride) }
      .distinctBy { it.cacheKey }
  }
  val signature = remember(requests, frame, owmLayerOverride) {
    if (frame == null) {
      "none"
    } else {
      "${frame.sourceMode.id}:${frame.layerKind}:${owmLayerOverride ?: frame.owmLayer}:${frame.timestampEpochSec}:${requests.joinToString(",") { it.cacheKey }}"
    }
  }

  LaunchedEffect(signature) {
    if (frame == null) return@LaunchedEffect
    val missing = requests.filter { AndroidMapTileLoader.getCached(it.cacheKey) == null }
    if (missing.isEmpty()) return@LaunchedEffect

    coroutineScope {
      missing.take(24).map { req ->
        async {
          val loaded = AndroidMapTileLoader.loadUrlBitmap(req.cacheKey, req.url)
          if (loaded != null) {
            revision++
          }
        }
      }.awaitAll()
    }
  }
  return revision
}
