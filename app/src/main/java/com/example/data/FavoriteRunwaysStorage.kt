package com.example.data

import com.example.model.FavoriteRunway
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

interface FavoriteRunwaysStorage {
  fun loadFavoriteRunways(): List<FavoriteRunway>
  fun saveFavoriteRunways(runways: List<FavoriteRunway>)
}

class InMemoryFavoriteRunwaysStorage(
  initial: List<FavoriteRunway> = emptyList(),
) : FavoriteRunwaysStorage {
  private var stored: List<FavoriteRunway> = initial.toList()

  override fun loadFavoriteRunways(): List<FavoriteRunway> = stored.toList()

  override fun saveFavoriteRunways(runways: List<FavoriteRunway>) {
    stored = runways.distinctBy { it.id }
  }
}

object FavoriteRunwaysSerializer {

  fun createNormalized(
    icaoInput: String,
    designatorInput: String,
    headingDegInput: Int,
    noteInput: String = "",
    addedAtMillis: Long = System.currentTimeMillis(),
  ): FavoriteRunway? {
    val cleanIcao = icaoInput.trim().uppercase(Locale.US).filter { it.isLetter() }
    if (cleanIcao.length != 4) return null
    val normHeading = AirportRunwaysSerializer.normalizeHeading(headingDegInput)
    val cleanDes = AirportRunwaysSerializer.sanitizeDesignator(designatorInput, normHeading)
    val cleanNote = noteInput.trim().take(60)
    return FavoriteRunway(
      id = FavoriteRunway.buildId(cleanIcao, cleanDes, normHeading),
      icao = cleanIcao,
      designator = cleanDes,
      headingDeg = normHeading,
      note = cleanNote,
      addedAtMillis = addedAtMillis,
    )
  }

  fun toJson(runways: List<FavoriteRunway>): String {
    val arr = JSONArray()
    runways.distinctBy { it.id }.forEach { runway ->
      val cleanIcao = runway.icao.trim().uppercase(Locale.US)
      if (cleanIcao.length == 4) {
        val normHeading = runway.normalizedHeading()
        val cleanDes = AirportRunwaysSerializer.sanitizeDesignator(runway.designator, normHeading)
        arr.put(
          JSONObject().apply {
            put("id", FavoriteRunway.buildId(cleanIcao, cleanDes, normHeading))
            put("icao", cleanIcao)
            put("designator", cleanDes)
            put("headingDeg", normHeading)
            put("note", runway.note.trim().take(60))
            put("addedAtMillis", runway.addedAtMillis)
          },
        )
      }
    }
    return arr.toString()
  }

  fun fromJson(raw: String?): List<FavoriteRunway> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val icao = obj.optString("icao", "").trim().uppercase(Locale.US)
          val designator = obj.optString("designator", "").trim()
          val headingDeg = obj.optInt("headingDeg", -1)
          if (icao.length != 4 || headingDeg <= 0) continue
          val note = obj.optString("note", "").trim().take(60)
          val addedAt = obj.optLong("addedAtMillis", 0L).let {
            if (it > 0L) it else System.currentTimeMillis()
          }
          val normalized = createNormalized(
            icaoInput = icao,
            designatorInput = designator,
            headingDegInput = headingDeg,
            noteInput = note,
            addedAtMillis = addedAt,
          ) ?: continue
          add(normalized)
        }
      }.distinctBy { it.id }
    }.getOrDefault(emptyList())
  }
}
