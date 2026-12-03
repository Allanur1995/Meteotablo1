package com.example.model

data class ShiftLogEntry(
  val id: String,
  val timestampLocal: String,
  val timestampMillis: Long,
  val icao: String,
  val eventType: String, // METAR, SPECI, HAZARD, CROSSWIND_ALERT
  val summary: String,
  val rawPayload: String,
  val severity: WeatherAlertSeverity = WeatherAlertSeverity.INFO,
)
