package com.example.windows

import javax.swing.SwingUtilities
import javax.swing.UIManager

fun main() {
  System.setProperty("java.net.preferIPv4Stack", "true")
  System.setProperty("java.net.useSystemProxies", "true")
  System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "")
  System.setProperty("jdk.http.auth.proxying.disabledSchemes", "")
  System.setProperty("awt.useSystemAAFontSettings", "on")
  System.setProperty("swing.aatext", "true")
  System.setProperty("file.encoding", "UTF-8")
  WindowsSystemProxyResolver.installHooks()

  SwingUtilities.invokeLater {
    runCatching {
      UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
    }
    var controllerRef: DesktopController? = null
    val controller = DesktopController(
      favoriteStorage = DesktopFavoriteStorage(),
      serverConfigStorage = DesktopServerConfigStorage(),
      presetStorage = DesktopWeatherPresetStorage(),
      alertStorage = DesktopWeatherAlertStorage(),
      windHistoryStorage = DesktopWindHistoryStorage(),
      weatherNotifier = SystemTrayWeatherNotifier { icao ->
        controllerRef?.openAlertStation(icao)
      },
      autoFetch = true,
      unitPreferencesStorage = DesktopUnitPreferencesStorage(),
      weatherHistoryStorage = DesktopWeatherHistoryStorage(),
      recentSearchesStorage = DesktopRecentSearchesStorage(),
      weatherCacheRepository = DesktopWeatherCacheStorage(),
      airportRunwaysStorage = DesktopAirportRunwaysStorage(),
      favoriteRunwaysStorage = DesktopFavoriteRunwaysStorage(),
    )
    controllerRef = controller
    DesktopThemeHelper.syncUiManagerDefaults(controller.state.palette)
    DesktopSplashLauncher.showAndLaunch {
      MeteoDesktopFrame(controller).isVisible = true
    }
  }
}
