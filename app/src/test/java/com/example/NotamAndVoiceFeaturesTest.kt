package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.AirportCatalog
import com.example.domain.NotamFeedParser
import com.example.domain.VoiceAerodromeAction
import com.example.domain.VoiceAerodromeCommandParser
import com.example.domain.VoiceAerodromeCommandResult
import com.example.model.AppLanguage
import com.example.model.NotamCategory
import com.example.model.NotamSeverity
import com.example.ui.components.AirportSearchBar
import com.example.ui.components.NotamDashboardSection
import com.example.ui.theme.MeteoTabloTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotamAndVoiceFeaturesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `notam feed parser parses icao aftn blocks filters station ranks severity and extracts runways`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val rawFeed = """
      <html><body><pre>
      (A0415/26 NOTAMN
      Q) UTAA/QOBCE/IV/M/AE/000/005/3737N06154E005
      A) UTAM B) 2612070400 C) 2612151800
      D) 0400-1400 DAILY
      E) MOBILE CRANE ERECTED SE OF APRON, HGT 45M AGL)

      (A0412/26 NOTAMN
      Q) UTAA/QMRLC/IV/NBO/A/000/999/3737N06154E005
      A) UTAM B) 2612070600 C) 2612071800
      E) RWY 35L/17R CLSD DUE MAINT)

      (B0199/26 NOTAMN
      Q) UTAA/QFAXX/IV/NBO/A/000/999/3759N05821E005
      A) UTAA B) 2612070000 C) 2612102359
      E) JET A1 FUEL AVBL ONLY BY PPR)
      </pre></body></html>
    """.trimIndent()

    val notices = NotamFeedParser.parseFeed(
      rawFeed = rawFeed,
      station = utam,
      sourceLabel = "AFTN",
      language = AppLanguage.EN,
      onlyRelevantToStation = true,
    )

    assertEquals(2, notices.size)
    // CRITICAL closed runway notice must be sorted first
    assertEquals("A0412/26", notices[0].id)
    assertEquals(NotamSeverity.CRITICAL, notices[0].severity)
    assertEquals(NotamCategory.RUNWAY, notices[0].category)
    assertTrue(notices[0].affectedRunways.contains("35L"))
    assertTrue(notices[0].isImportantHighlight)

    assertEquals("A0415/26", notices[1].id)
    assertEquals(NotamSeverity.HIGH, notices[1].severity)
    assertEquals(NotamCategory.OBSTACLE_CRANE, notices[1].category)
    assertTrue(notices[1].scheduleText?.contains("0400-1400 DAILY") == true)
    assertFalse(notices.any { it.id == "B0199/26" })
  }

  @Test
  fun `notam feed parser decodes json feeds and Domestic condensed lines`() {
    val utaa = AirportCatalog.findOrDefault("UTAA")
    val jsonFeed = """
      {
        "items": [
          {
            "properties": {
              "coreNOTAMData": {
                "notam": {
                  "number": "A0880/26",
                  "icaoLocation": "UTAA",
                  "qCode": "QICAS",
                  "effectiveStart": "2612070500",
                  "effectiveEnd": "2612082000",
                  "text": "ILS RWY 12L U/S DUE CALIBRATION"
                }
              }
            }
          },
          {
            "properties": {
              "coreNOTAMData": {
                "notam": {
                  "number": "A0881/26",
                  "icaoLocation": "OMDB",
                  "text": "TWY B CLSD"
                }
              }
            }
          }
        ]
      }
    """.trimIndent()

    val parsed = NotamFeedParser.parseFeed(
      rawFeed = jsonFeed,
      station = utaa,
      sourceLabel = "FAA API",
      language = AppLanguage.TK,
      onlyRelevantToStation = true,
    )
    assertEquals(1, parsed.size)
    assertEquals("A0880/26", parsed.first().id)
    assertEquals(NotamSeverity.CRITICAL, parsed.first().severity)
    assertEquals(NotamCategory.NAVAID_ILS, parsed.first().category)
    assertTrue(parsed.first().affectedRunways.contains("12L"))
  }

  @Test
  fun `voice aerodrome command parser handles NATO phonetic city aliases and commands`() {
    val phonetic = VoiceAerodromeCommandParser.parse("Uniform Tango Alpha Mike")
    assertEquals("UTAM", phonetic.resolvedIcao)
    assertEquals(VoiceAerodromeAction.SWITCH_AIRPORT, phonetic.action)
    assertTrue(phonetic.hasMatch)

    val ruPhoneticNotam = VoiceAerodromeCommandParser.parse("открой нотам Юниформ Танго Альфа Альфа")
    assertEquals("UTAA", ruPhoneticNotam.resolvedIcao)
    assertEquals(VoiceAerodromeAction.OPEN_NOTAMS, ruPhoneticNotam.action)

    val tkCity = VoiceAerodromeCommandParser.parse("Aşgabat")
    assertEquals("UTAA", tkCity.resolvedIcao)
    assertEquals(VoiceAerodromeAction.SWITCH_AIRPORT, tkCity.action)

    val ruCityRefresh = VoiceAerodromeCommandParser.parse("обнови погоду Мары")
    assertEquals("UTAM", ruCityRefresh.resolvedIcao)
    assertEquals(VoiceAerodromeAction.REFRESH_WEATHER, ruCityRefresh.action)

    val compareCmd = VoiceAerodromeCommandParser.parse("compare airports")
    assertEquals(VoiceAerodromeAction.OPEN_COMPARISON, compareCmd.action)

    val tableCmd = VoiceAerodromeCommandParser.parse("покажи таблицу METAR")
    assertEquals(VoiceAerodromeAction.OPEN_METAR_TABLE, tableCmd.action)

    val rwyWindCmd = VoiceAerodromeCommandParser.parse("runway crosswind UTAA")
    assertEquals("UTAA", rwyWindCmd.resolvedIcao)
    assertEquals(VoiceAerodromeAction.OPEN_RUNWAY_WIND, rwyWindCmd.action)
  }

  @Test
  fun `notam dashboard section displays cards filters opens detail dialog and imports pasted feed`() {
    val utam = AirportCatalog.findOrDefault("UTAM")
    val notices = NotamFeedParser.parseFeed(
      rawFeed = """
        (A0412/26 NOTAMN
        Q) UTAA/QMRLC/IV/NBO/A/000/999/
        A) UTAM B) 2612070600 C) 2612071800
        E) RWY 35L CLSD DUE MAINT)

        (A0415/26 NOTAMN
        Q) UTAA/QAFXX/IV/NBO/A/000/999/
        A) UTAM B) 2612070400 C) 2612151800
        E) MET OFFICE WORKING HOURS AMENDED)
      """.trimIndent(),
      station = utam,
      sourceLabel = "AFTN",
      language = AppLanguage.EN,
    )
    var pastedFeed = ""

    composeTestRule.setContent {
      MeteoTabloTheme(appLanguage = AppLanguage.EN) {
        NotamDashboardSection(
          station = utam,
          notices = notices,
          isLoading = false,
          statusMessage = "Loaded 2 notices",
          onRefresh = {},
          onApplyRawNotamFeed = { pastedFeed = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("notam_dashboard_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notam_card_A0412/26").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notam_card_A0415/26").assertIsDisplayed()

    // Filter to Runway NOTAMs only -> A0415/26 hidden, A0412/26 stays visible
    composeTestRule.onNodeWithTag("notam_filter_runway").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notam_card_A0412/26").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("notam_card_A0415/26").fetchSemanticsNodes().size)

    // Tap NOTAM card to inspect full details
    composeTestRule.onNodeWithTag("notam_card_A0412/26").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notam_detail_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notam_detail_raw_text").assertTextContains("RWY 35L CLSD DUE MAINT", substring = true)
    composeTestRule.onNodeWithTag("notam_detail_close_button").performClick()
    composeTestRule.waitForIdle()

    // Paste a raw bulletin via dialog
    composeTestRule.onNodeWithTag("notam_import_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notam_import_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notam_import_input").performTextInput("(A0901/26 NOTAMN A) UTAM E) PAPI U/S)")
    composeTestRule.onNodeWithTag("notam_import_submit").performClick()
    composeTestRule.waitForIdle()
    assertTrue(pastedFeed.contains("A0901/26"))
  }

  @Test
  fun `airport search bar shows mic button and executes phonetic voice query`() {
    var selectedStation = ""
    var executedCommand: VoiceAerodromeCommandResult? = null

    composeTestRule.setContent {
      MeteoTabloTheme(appLanguage = AppLanguage.EN) {
        AirportSearchBar(
          currentIcao = "UTAA",
          favoriteIcaos = listOf("UTAM", "UTAA"),
          isLoading = false,
          onSelectStation = { selectedStation = it },
          onExecuteVoiceCommand = { executedCommand = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("airport_voice_search_mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("airport_icao_search_input").performTextInput("UNIFORM TANGO ALPHA MIKE")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("airport_icao_search_submit").performClick()
    composeTestRule.waitForIdle()

    assertEquals("UTAM", selectedStation)
    assertEquals(VoiceAerodromeAction.SWITCH_AIRPORT, executedCommand?.action)
    assertEquals("UTAM", executedCommand?.resolvedIcao)
  }
}
