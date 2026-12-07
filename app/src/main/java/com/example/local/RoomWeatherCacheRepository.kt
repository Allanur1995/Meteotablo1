package com.example.local

import com.example.data.CachedWeatherRecord
import com.example.data.WeatherCacheRepository
import com.example.model.AirportStation
import com.example.model.DecodedWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomWeatherCacheRepository(
  private val daoProvider: () -> CachedWeatherDao,
) : WeatherCacheRepository {

  constructor(dao: CachedWeatherDao) : this({ dao })

  private val dao: CachedWeatherDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    daoProvider()
  }

  override suspend fun getCachedWeather(icao: String): CachedWeatherRecord? {
    val clean = icao.trim().uppercase()
    if (clean.length != 4) return null
    return withContext(Dispatchers.IO) {
      dao.getByIcao(clean)?.toRecord()
    }
  }

  override suspend fun getAllCachedWeather(): Map<String, CachedWeatherRecord> =
    withContext(Dispatchers.IO) {
      dao.getAll().associate { it.icao.uppercase() to it.toRecord() }
    }

  override suspend fun saveWeather(
    station: AirportStation,
    weather: DecodedWeather,
    cachedAtMillis: Long,
  ) {
    val clean = station.icao.trim().uppercase()
    if (clean.length != 4 || weather.rawMetar.isBlank()) return
    if (weather.observationTimeUtc == "--:--Z" ||
      weather.rawMetar.contains("нет данных", ignoreCase = true)
    ) {
      return
    }
    withContext(Dispatchers.IO) {
      dao.upsert(CachedWeatherEntity.from(station, weather, cachedAtMillis))
    }
  }

  override suspend fun clearAll() {
    withContext(Dispatchers.IO) {
      dao.clearAll()
    }
  }
}
