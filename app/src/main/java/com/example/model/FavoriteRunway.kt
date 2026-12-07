package com.example.model

import java.util.Locale

data class FavoriteRunway(
  val id: String,
  val icao: String,
  val designator: String,
  val headingDeg: Int,
  val note: String = "",
  val addedAtMillis: Long = System.currentTimeMillis(),
) {
  fun normalizedHeading(): Int {
    val mod = ((headingDeg % 360) + 360) % 360
    return if (mod == 0) 360 else mod
  }

  fun formattedHeading(): String =
    String.format(Locale.US, "%03d°", normalizedHeading())

  fun localizedChipLabel(language: AppLanguage): String = when (language) {
    AppLanguage.RU -> "$icao · ВПП $designator (${formattedHeading()})"
    AppLanguage.EN -> "$icao · RWY $designator (${formattedHeading()})"
    AppLanguage.TK -> "$icao · UGZ $designator (${formattedHeading()})"
  }

  companion object {
    fun buildId(icao: String, designator: String, headingDeg: Int): String {
      val cleanIcao = icao.trim().uppercase(Locale.US)
      val cleanDes = designator.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
      val mod = ((headingDeg % 360) + 360) % 360
      val normHdg = if (mod == 0) 360 else mod
      return "${cleanIcao}_${cleanDes}_$normHdg"
    }
  }
}
