package com.example.data

import com.example.model.SavedRoute
import org.json.JSONArray
import org.json.JSONObject

interface SavedRoutesStorage {
  fun loadRoutes(): List<SavedRoute>
  fun saveRoutes(routes: List<SavedRoute>)
}

class InMemorySavedRoutesStorage(
  initial: List<SavedRoute> = emptyList(),
) : SavedRoutesStorage {
  private var stored: List<SavedRoute> = initial

  override fun loadRoutes(): List<SavedRoute> = stored

  override fun saveRoutes(routes: List<SavedRoute>) {
    stored = routes.take(MAX_SAVED_ROUTES)
  }

  private companion object {
    const val MAX_SAVED_ROUTES = 25
  }
}

object SavedRouteSerializer {
  private const val MAX_SAVED_ROUTES = 25

  fun toJson(routes: List<SavedRoute>): String {
    val arr = JSONArray()
    routes.take(MAX_SAVED_ROUTES).forEach { r ->
      val cleanWps = SavedRoute.normalizeWaypoints(r.waypoints)
      if (cleanWps.size < 2) return@forEach
      arr.put(
        JSONObject().apply {
          put("id", r.id.ifBlank { SavedRoute.buildId(cleanWps, r.cruiseTasKt) })
          put("name", r.name.trim())
          put("waypoints", JSONArray(cleanWps))
          if (r.cruiseTasKt != null) {
            put("cruiseTasKt", r.cruiseTasKt.coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT))
          }
          put("createdAtMillis", r.createdAtMillis)
        },
      )
    }
    return arr.toString()
  }

  fun fromJson(raw: String?): List<SavedRoute> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val wpArr = obj.optJSONArray("waypoints") ?: continue
          val rawWps = buildList {
            for (j in 0 until wpArr.length()) {
              add(wpArr.optString(j))
            }
          }
          val cleanWps = SavedRoute.normalizeWaypoints(rawWps)
          if (cleanWps.size < 2) continue
          val tas = if (obj.has("cruiseTasKt") && !obj.isNull("cruiseTasKt")) {
            obj.optInt("cruiseTasKt").coerceIn(SavedRoute.MIN_TAS_KT, SavedRoute.MAX_TAS_KT)
          } else {
            null
          }
          val name = obj.optString("name", "").trim()
          val id = obj.optString("id", "").ifBlank { SavedRoute.buildId(cleanWps, tas) }
          add(
            SavedRoute(
              id = id,
              name = name,
              waypoints = cleanWps,
              cruiseTasKt = tas,
              createdAtMillis = obj.optLong("createdAtMillis", 0L),
            ),
          )
        }
      }.take(MAX_SAVED_ROUTES)
    }.getOrDefault(emptyList())
  }
}
