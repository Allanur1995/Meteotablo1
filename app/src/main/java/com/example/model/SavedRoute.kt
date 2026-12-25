package com.example.model

data class SavedRoute(
  val id: String,
  val name: String,
  val waypoints: List<String>,
  val cruiseTasKt: Int? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  fun displayLabel(): String {
    val cleanName = name.trim()
    return if (cleanName.isNotEmpty()) cleanName else waypoints.joinToString(" → ")
  }

  companion object {
    const val MIN_TAS_KT = 80
    const val MAX_TAS_KT = 540

    fun normalizeWaypoints(waypoints: List<String>): List<String> =
      waypoints
        .map { it.trim().uppercase() }
        .filter { it.length == 4 && it.all(Char::isLetter) }
        .fold(mutableListOf<String>()) { acc, code ->
          if (acc.lastOrNull() != code) acc.add(code)
          acc
        }

    fun buildId(waypoints: List<String>, cruiseTasKt: Int?): String {
      val path = normalizeWaypoints(waypoints).joinToString("_")
      val tasTag = cruiseTasKt?.coerceIn(MIN_TAS_KT, MAX_TAS_KT)?.toString() ?: "AUTO"
      return "${path}_$tasTag"
    }
  }
}
