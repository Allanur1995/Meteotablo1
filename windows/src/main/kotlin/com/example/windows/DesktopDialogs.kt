package com.example.windows

import com.example.data.AirportCatalog
import com.example.data.AirportRunwaysSerializer
import com.example.data.AutoRefreshInterval
import com.example.data.DataSourceMode
import com.example.data.ProxyMode
import com.example.data.ServerConfig
import com.example.domain.AviationWeatherGlossary
import com.example.domain.AviationWeatherParser
import com.example.domain.DecodedTokenSeverity
import com.example.domain.DispatcherBriefingHelper
import com.example.domain.GlossaryCategory
import com.example.domain.MetarTafDecoder
import com.example.domain.UnitConverter
import com.example.domain.WeatherExportPayload
import com.example.domain.WeatherReportFormatter
import com.example.model.AircraftTypePreset
import com.example.model.AirportStation
import com.example.model.AppLanguage
import com.example.model.AuthorBrand
import com.example.model.CloudAltitudeUnit
import com.example.model.DecodedWeather
import com.example.model.PressureUnit
import com.example.model.UnitSystem
import com.example.model.VisibilityUnit
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Frame
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JDialog
import javax.swing.JFileChooser
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JScrollPane
import javax.swing.JSpinner
import javax.swing.JTabbedPane
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SpinnerNumberModel
import javax.swing.SwingConstants
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.filechooser.FileNameExtensionFilter
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.DefaultTableModel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object DesktopDialogs {

  private fun windLabel(unit: WindSpeedUnit, en: Boolean): String = if (!en) unit.label else when (unit) {
    WindSpeedUnit.KT -> "kt"
    WindSpeedUnit.MPS -> "m/s"
    WindSpeedUnit.KPH -> "km/h"
  }

  private fun pressureLabel(unit: PressureUnit, en: Boolean): String = if (!en) unit.label else when (unit) {
    PressureUnit.HPA -> "hPa"
    PressureUnit.INHG -> "inHg"
  }

  private fun cloudLabel(unit: CloudAltitudeUnit, en: Boolean): String =
    if (!en) unit.label else if (unit == CloudAltitudeUnit.METERS) "m" else "ft"

  private fun autoRefreshLabel(interval: AutoRefreshInterval, en: Boolean): String = if (!en) {
    interval.label
  } else when (interval) {
    AutoRefreshInterval.ONE_MIN -> "Every 60 sec (1 min)"
    AutoRefreshInterval.FIVE_MIN -> "Every 5 min"
    AutoRefreshInterval.FIFTEEN_MIN -> "Every 15 min"
    AutoRefreshInterval.THIRTY_MIN -> "Every 30 min"
  }

  fun showStationAndServerDialog(
    owner: Frame,
    controller: DesktopController,
    initialTab: Int = 0,
  ) {
    val state = controller.state
    val palette = state.palette
    val en = state.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      if (en) "Station, METAR, Server, Proxy & Auto-Refresh" else "Станция, METAR, Сервер и Автообновление",
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(760, 640)
    dialog.setLocationRelativeTo(owner)

    val tabs = JTabbedPane()

    // Tab 1: Stations + Favorites + Coordinates
    val stationPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = palette.panelSurface
    }
    val customIcaoRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
      background = palette.panelSurface
      val icaoField = JTextField(state.station.icao, 8)
      val applyIcaoBtn = JButton(if (en) "Open ICAO" else "Открыть ICAO").apply {
        addActionListener {
          val code = icaoField.text.trim().uppercase()
          if (code.length == 4) {
            controller.selectStation(code)
            dialog.dispose()
          }
        }
      }
      val addFavBtn = JButton(if (en) "★ Favorite" else "★ В избранное").apply {
        addActionListener {
          val code = icaoField.text.trim().uppercase()
          if (code.length == 4) {
            controller.addFavorite(code, selectAfterAdd = true)
            dialog.dispose()
          }
        }
      }
      add(JLabel(if (en) "ICAO Code:" else "Код ICAO:"))
      add(icaoField)
      add(applyIcaoBtn)
      add(addFavBtn)
    }

    val coordRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
      background = palette.panelSurface
      val latField = JTextField(String.format(Locale.US, "%.4f", state.station.latitude), 9)
      val lonField = JTextField(String.format(Locale.US, "%.4f", state.station.longitude), 9)
      val fetchCoordBtn = JButton(if (en) "Fetch by Coords" else "Загрузить по координатам").apply {
        addActionListener {
          val lat = latField.text.trim().replace(',', '.').toDoubleOrNull()
          val lon = lonField.text.trim().replace(',', '.').toDoubleOrNull()
          if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            JOptionPane.showMessageDialog(
              dialog,
              if (en) "Enter valid coordinates: latitude -90..90, longitude -180..180"
              else "Введите корректные координаты: широта -90..90, долгота -180..180",
              if (en) "Coordinate Error" else "Ошибка координат",
              JOptionPane.WARNING_MESSAGE,
            )
          } else {
            controller.fetchWeatherByCoordinates(lat, lon)
            dialog.dispose()
          }
        }
      }
      add(JLabel(if (en) "Lat:" else "Широта:"))
      add(latField)
      add(JLabel(if (en) "Lon:" else "Долгота:"))
      add(lonField)
      add(fetchCoordBtn)
    }

    val presetsPanel = JPanel(GridLayout(0, 2, 6, 6)).apply {
      background = palette.panelSurface
      AirportCatalog.presets.forEach { preset ->
        val isCurrent = preset.icao == state.station.icao
        val isFav = preset.icao in state.favoriteIcaos
        val btn = JButton(
          "${if (isFav) "★ " else ""}${preset.icao} — ${preset.localizedCity(en)} (${preset.name})",
        ).apply {
          horizontalAlignment = SwingConstants.LEFT
          font = Font("Segoe UI", if (isCurrent) Font.BOLD else Font.PLAIN, 12)
          addActionListener {
            controller.selectStation(preset.icao)
            dialog.dispose()
          }
        }
        add(btn)
      }
    }
    val presetsListPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4)).apply {
      background = palette.panelSurface
      state.savedPresets.forEach { preset ->
        val applyBtn = JButton("★ ${preset.name}").apply {
          font = Font("Segoe UI", Font.PLAIN, 11)
          margin = Insets(2, 6, 2, 6)
          addActionListener {
            controller.applySavedPreset(preset.id)
            dialog.dispose()
          }
        }
        val delBtn = JButton("×").apply {
          font = Font("Segoe UI", Font.BOLD, 11)
          margin = Insets(2, 4, 2, 4)
          toolTipText = if (en) "Delete preset" else "Удалить профиль"
          addActionListener {
            controller.deleteSavedPreset(preset.id)
            dialog.dispose()
            showStationAndServerDialog(owner, controller, initialTab = 0)
          }
        }
        add(applyBtn)
        add(delBtn)
      }
    }

    val activePair = state.activeRunwayPair
    val presetNameField = JTextField(14)
    val savePresetBtn = JButton(
      if (en) "Save RWY (${state.station.icao} ${activePair.primaryDesignator}/${activePair.reciprocalDesignator})"
      else "Сохранить ВПП (${state.station.icao} ${activePair.primaryDesignator}/${activePair.reciprocalDesignator})",
    ).apply {
      addActionListener {
        controller.saveCurrentSetup(presetNameField.text.trim().takeIf { it.isNotBlank() })
        dialog.dispose()
        showStationAndServerDialog(owner, controller, initialTab = 0)
      }
    }

    val savePresetRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
      background = palette.panelSurface
      add(JLabel(if (en) "Preset Name:" else "Название профиля:"))
      add(presetNameField)
      add(savePresetBtn)
    }

    val northSection = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      background = palette.panelSurface
      add(customIcaoRow)
      add(coordRow)
      add(savePresetRow)
      if (state.savedPresets.isNotEmpty()) {
        add(presetsListPanel)
      }
    }

    stationPanel.add(northSection, BorderLayout.NORTH)
    stationPanel.add(JScrollPane(presetsPanel), BorderLayout.CENTER)
    tabs.addTab(if (en) "Stations / Coords" else "Станции / Коорд.", stationPanel)

    // Tab 2: Manual METAR / TAF
    val metarPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    }
    val metarArea = JTextArea(state.weather.rawMetar, 4, 48).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 13)
    }
    val tafArea = JTextArea(state.weather.rawTaf, 5, 48).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 13)
    }
    val metarFields = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      add(JLabel(if (en) "Raw METAR:" else "Сырой METAR:"))
      add(Box.createVerticalStrut(4))
      add(JScrollPane(metarArea))
      add(Box.createVerticalStrut(10))
      add(JLabel(if (en) "Raw TAF:" else "Сырой TAF:"))
      add(Box.createVerticalStrut(4))
      add(JScrollPane(tafArea))
    }
    val applyMetarBtn = JButton(if (en) "Apply METAR / TAF" else "Применить METAR / TAF").apply {
      addActionListener {
        controller.applyCustomMetar(metarArea.text, tafArea.text)
        dialog.dispose()
      }
    }
    metarPanel.add(metarFields, BorderLayout.CENTER)
    metarPanel.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply { add(applyMetarBtn) },
      BorderLayout.SOUTH,
    )
    tabs.addTab("METAR / TAF", metarPanel)

    // Tab 3: Custom Server, Auto-Refresh, Corporate Proxy & Internet Sites Config
    val serverPanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 12, 10, 12)
      background = palette.panelSurface
    }
    val cfg = state.serverConfig
    var resetToDefaultInternal = false
    val modeCombo = JComboBox(DataSourceMode.entries.map { it.localizedDisplayName(en) }.toTypedArray()).apply {
      selectedIndex = cfg.resolvedMode().ordinal
    }
    val autoAuthStatusLabel = JLabel(
      if (en) "Departmental Meteo Server · Auto-Login: Active (credentials protected)"
      else "Ведомственный метеосервер · Авто-вход: активен (реквизиты скрыты)",
    ).apply {
      font = Font("Segoe UI", Font.BOLD, 12)
      putClientProperty("preserveForeground", true)
      foreground = palette.headwindPositive
    }
    val awcCheck = JCheckBox("aviationweather.gov (JSON API)", cfg.useAviationWeatherGov).apply {
      isOpaque = false
    }
    val tgftpCheck = JCheckBox("NOAA (tgftp.nws.noaa.gov)", cfg.useNoaaTgftp).apply {
      isOpaque = false
    }
    val vatsimCheck = JCheckBox("VATSIM (metar.vatsim.net)", cfg.useVatsimMetar).apply {
      isOpaque = false
    }
    val autoRefreshCheck = JCheckBox(
      if (en) "Board auto-refresh enabled" else "Автообновление табло включено",
      state.autoRefreshEnabled,
    ).apply {
      isOpaque = false
    }
    val intervalCombo = JComboBox(AutoRefreshInterval.entries.map { autoRefreshLabel(it, en) }.toTypedArray()).apply {
      selectedIndex = AutoRefreshInterval.entries.indexOf(
        AutoRefreshInterval.fromMinutes(state.autoRefreshIntervalMinutes),
      ).coerceAtLeast(0)
    }

    // Corporate / Workplace Proxy settings
    val proxyModeCombo = JComboBox(ProxyMode.entries.map { it.localizedLabel(en) }.toTypedArray()).apply {
      selectedIndex = cfg.proxyMode.ordinal
    }
    val proxyHostField = JTextField(cfg.proxyHost, 16).apply {
      toolTipText = if (en) "Proxy hostname or IP (e.g. proxy.company.local)" else "Адрес прокси (напр. proxy.company.local)"
    }
    val proxyPortSpinner = JSpinner(SpinnerNumberModel(cfg.proxyPort.coerceIn(1, 65535), 1, 65535, 1)).apply {
      editor = JSpinner.NumberEditor(this, "#")
    }
    val proxyUserField = JTextField(cfg.proxyUsername, 11)
    val proxyPassField = JPasswordField(cfg.proxyPassword, 11)
    val proxyBypassLocalCheck = JCheckBox(
      if (en) "Bypass proxy for local/internal IP (10.x, 192.168.x, 127.0.0.1)"
      else "Напрямую для локальных/внутр. IP (10.x, 192.168.x, 127.0.0.1)",
      cfg.proxyBypassLocalIp,
    ).apply {
      isOpaque = false
    }
    val proxyBypassWdrCheck = JCheckBox(
      if (en) "Bypass proxy for departmental WDR server (connect direct)"
      else "Напрямую к ведомственному серверу WDR (в обход прокси)",
      cfg.proxyBypassCustomServer,
    ).apply {
      isOpaque = false
    }

    val proxyManualPanel = JPanel(GridBagLayout()).apply {
      isOpaque = false
      val pgbc = GridBagConstraints().apply {
        insets = Insets(2, 4, 2, 4)
        anchor = GridBagConstraints.WEST
        fill = GridBagConstraints.HORIZONTAL
      }
      pgbc.gridx = 0; pgbc.gridy = 0; pgbc.weightx = 0.0
      add(JLabel(if (en) "Proxy Host:" else "Хост прокси:"), pgbc)
      pgbc.gridx = 1; pgbc.weightx = 1.0
      add(proxyHostField, pgbc)
      pgbc.gridx = 2; pgbc.weightx = 0.0
      add(JLabel(if (en) "Port:" else "Порт:"), pgbc)
      pgbc.gridx = 3; pgbc.weightx = 0.3
      add(proxyPortSpinner, pgbc)

      pgbc.gridx = 0; pgbc.gridy = 1; pgbc.weightx = 0.0
      add(JLabel(if (en) "Proxy User (opt.):" else "Логин (опц.):"), pgbc)
      pgbc.gridx = 1; pgbc.weightx = 1.0
      add(proxyUserField, pgbc)
      pgbc.gridx = 2; pgbc.weightx = 0.0
      add(JLabel(if (en) "Password:" else "Пароль:"), pgbc)
      pgbc.gridx = 3; pgbc.weightx = 0.3
      add(proxyPassField, pgbc)
    }

    fun updateProxyFieldVisibility() {
      val selectedProxyMode = ProxyMode.entries.getOrElse(proxyModeCombo.selectedIndex) { ProxyMode.SYSTEM }
      val showManual = selectedProxyMode == ProxyMode.HTTP || selectedProxyMode == ProxyMode.SOCKS
      proxyManualPanel.isVisible = showManual
      proxyHostField.isEnabled = showManual
      proxyPortSpinner.isEnabled = showManual
      proxyUserField.isEnabled = showManual
      proxyPassField.isEnabled = showManual
      proxyBypassLocalCheck.isVisible = selectedProxyMode != ProxyMode.DIRECT
      proxyBypassWdrCheck.isVisible = selectedProxyMode != ProxyMode.DIRECT
      serverPanel.revalidate()
      serverPanel.repaint()
    }
    proxyModeCombo.addActionListener { updateProxyFieldVisibility() }
    updateProxyFieldVisibility()

    val diagnosticArea = JTextArea(5, 42).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 11)
      background = palette.fieldBackground
      putClientProperty("preserveForeground", true)
      foreground = palette.textSecondary
      border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
      val osSnap = WindowsSystemProxyResolver.detectSnapshot(forceRefresh = false)
      text = if (en) {
        "Detected OS route: ${osSnap.primaryDisplaySummary()}\nSupports Windows Registry/PAC/WinHTTP proxy and direct bypass for WDR + all 7 airports."
      } else {
        "Определённый маршрут ОС: ${osSnap.primaryDisplaySummary()}\nПоддерживается прокси Windows (реестр/PAC/WinHTTP) + обход для WDR и всех 7 аэропортов."
      }
    }
    val diagnosticScroll = JScrollPane(diagnosticArea).apply {
      preferredSize = Dimension(560, 88)
      border = BorderFactory.createLineBorder(palette.border, 1)
    }

    val gbc = GridBagConstraints().apply {
      insets = Insets(3, 6, 3, 6)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0
    serverPanel.add(JLabel(if (en) "Source Mode:" else "Режим источника:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(modeCombo, gbc)

    gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0
    serverPanel.add(JLabel(if (en) "Authentication:" else "Авторизация:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(autoAuthStatusLabel, gbc)

    gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0
    serverPanel.add(JLabel(if (en) "Auto-Refresh:" else "Автообновление:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(
      JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)).apply {
        isOpaque = false
        add(autoRefreshCheck)
        add(intervalCombo)
      },
      gbc,
    )

    gbc.gridx = 0; gbc.gridy = 3; gbc.weightx = 0.0
    serverPanel.add(JLabel(if (en) "Internet Feeds:" else "Интернет-сайты:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(
      JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
        isOpaque = false
        add(awcCheck)
        add(tgftpCheck)
        add(vatsimCheck)
      },
      gbc,
    )

    gbc.gridx = 0; gbc.gridy = 4; gbc.weightx = 0.0
    serverPanel.add(JLabel(if (en) "Corporate Proxy:" else "Прокси-сервер:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(
      JPanel(BorderLayout(6, 0)).apply {
        isOpaque = false
        add(proxyModeCombo, BorderLayout.CENTER)
        val detectProxyBtn = JButton(if (en) "Detect Windows Proxy" else "Определить прокси ОС").apply {
          font = Font("Segoe UI", Font.PLAIN, 11)
          addActionListener {
            val snap = WindowsSystemProxyResolver.detectSnapshot(forceRefresh = true)
            val detectedHost = snap.httpsProxyHost ?: snap.httpProxyHost ?: snap.socksProxyHost
            val detectedPort = snap.httpsProxyPort ?: snap.httpProxyPort ?: snap.socksProxyPort ?: 8080
            if (detectedHost != null) {
              if (!snap.httpsProxyHost.isNullOrBlank() || !snap.httpProxyHost.isNullOrBlank()) {
                proxyHostField.text = snap.httpsProxyHost ?: snap.httpProxyHost
                proxyPortSpinner.value = (snap.httpsProxyPort ?: snap.httpProxyPort ?: 8080).coerceIn(1, 65535)
              } else if (!snap.socksProxyHost.isNullOrBlank()) {
                proxyHostField.text = snap.socksProxyHost
                proxyPortSpinner.value = (snap.socksProxyPort ?: 1080).coerceIn(1, 65535)
              }
              proxyModeCombo.selectedIndex = ProxyMode.SYSTEM.ordinal
              proxyBypassWdrCheck.isSelected = true
              updateProxyFieldVisibility()
              diagnosticArea.foreground = palette.headwindPositive
              diagnosticArea.text = if (en) {
                "Detected: ${snap.primaryDisplaySummary()}\nSwitched to System Proxy (OS) with direct WDR bypass."
              } else {
                "Обнаружен прокси: ${snap.primaryDisplaySummary()}\nВыбран «Системный прокси (ОС)» + прямой доступ к WDR."
              }
            } else {
              proxyModeCombo.selectedIndex = ProxyMode.SYSTEM.ordinal
              updateProxyFieldVisibility()
              diagnosticArea.foreground = palette.metarAmber
              diagnosticArea.text = if (en) {
                "Windows status: ${snap.primaryDisplaySummary()}"
              } else {
                "Статус Windows: ${snap.primaryDisplaySummary()}"
              }
            }
          }
        }
        add(detectProxyBtn, BorderLayout.EAST)
      },
      gbc,
    )

    gbc.gridx = 1; gbc.gridy = 5; gbc.weightx = 1.0
    serverPanel.add(proxyManualPanel, gbc)

    gbc.gridx = 1; gbc.gridy = 6; gbc.weightx = 1.0
    serverPanel.add(
      JPanel(GridLayout(2, 1, 0, 2)).apply {
        isOpaque = false
        add(proxyBypassLocalCheck)
        add(proxyBypassWdrCheck)
      },
      gbc,
    )

    gbc.gridx = 0; gbc.gridy = 7; gbc.gridwidth = 2; gbc.weightx = 1.0
    serverPanel.add(diagnosticScroll, gbc)

    fun buildEditedProxyConfig(): ServerConfig {
      runCatching { proxyPortSpinner.commitEdit() }
      val selectedProxyMode = ProxyMode.entries.getOrElse(proxyModeCombo.selectedIndex) { ProxyMode.SYSTEM }
      val proxyPort = (proxyPortSpinner.value as? Number)?.toInt()?.coerceIn(1, 65535) ?: 8080
      return cfg.copy(
        proxyMode = selectedProxyMode,
        proxyHost = proxyHostField.text.trim(),
        proxyPort = proxyPort,
        proxyUsername = proxyUserField.text.trim(),
        proxyPassword = String(proxyPassField.password),
        proxyBypassLocalIp = proxyBypassLocalCheck.isSelected,
        proxyBypassCustomServer = proxyBypassWdrCheck.isSelected,
      )
    }

    val serverButtons = JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
      isOpaque = false
      val testAllBtn = JButton(
        if (en) "Test Internet + Server (${state.station.icao})" else "Тест: Интернет + Сервер (${state.station.icao})",
      )
      testAllBtn.addActionListener {
        testAllBtn.isEnabled = false
        testAllBtn.text = if (en) "Testing (${state.station.icao})…" else "Проверка (${state.station.icao})…"
        diagnosticArea.foreground = palette.textSecondary
        diagnosticArea.text = if (en) {
          "Checking Windows proxy, public Internet feeds and departmental WDR server…"
        } else {
          "Проверка прокси Windows, интернет-сайтов и ведомственного сервера WDR…"
        }
        val activeUrl = if (resetToDefaultInternal) ServerConfig.DEFAULT_SERVER_URL else cfg.url
        val activeUser = if (resetToDefaultInternal) ServerConfig.DEFAULT_USERNAME else cfg.username
        val activePass = if (resetToDefaultInternal) ServerConfig.DEFAULT_PASSWORD else cfg.password
        val proxySnap = buildEditedProxyConfig()
        val probeCfg = proxySnap.copy(
          url = activeUrl,
          username = activeUser,
          password = activePass,
          sourceMode = DataSourceMode.AUTO_IP_FIRST,
          useCustomServer = true,
          fallbackToNoaa = true,
          useAviationWeatherGov = awcCheck.isSelected,
          useNoaaTgftp = tgftpCheck.isSelected,
          useVatsimMetar = vatsimCheck.isSelected,
        )
        controller.testFullNetworkConnectivity(state.station.icao, probeCfg) { report ->
          diagnosticArea.foreground = if (report.internetOk || report.serverOk) {
            palette.headwindPositive
          } else {
            palette.tailwindNegative
          }
          diagnosticArea.text = (report.summaryLines + report.logs.takeLast(4)).joinToString("\n")
          testAllBtn.isEnabled = true
          testAllBtn.text = if (en) "Test Internet + Server (${state.station.icao})" else "Тест: Интернет + Сервер (${state.station.icao})"
        }
      }
      val resetBtn = JButton(if (en) "Auto Default" else "Авто по умолч.").apply {
        addActionListener {
          resetToDefaultInternal = true
          modeCombo.selectedIndex = DataSourceMode.AUTO_IP_FIRST.ordinal
          awcCheck.isSelected = true
          tgftpCheck.isSelected = true
          vatsimCheck.isSelected = true
          proxyModeCombo.selectedIndex = ProxyMode.SYSTEM.ordinal
          proxyHostField.text = ""
          proxyPortSpinner.value = 8080
          proxyBypassLocalCheck.isSelected = true
          proxyBypassWdrCheck.isSelected = true
          updateProxyFieldVisibility()
        }
      }
      val saveBtn = JButton(if (en) "Save & Refresh" else "Сохранить и обновить").apply {
        addActionListener {
          val selectedMode = DataSourceMode.entries.getOrElse(modeCombo.selectedIndex) {
            DataSourceMode.AUTO_IP_FIRST
          }
          val interval = AutoRefreshInterval.entries.getOrElse(intervalCombo.selectedIndex) {
            AutoRefreshInterval.ONE_MIN
          }
          controller.setAutoRefreshEnabled(autoRefreshCheck.isSelected)
          controller.setAutoRefreshInterval(interval.minutes)
          val activeUrl = if (resetToDefaultInternal) ServerConfig.DEFAULT_SERVER_URL else cfg.url
          val activeUser = if (resetToDefaultInternal) ServerConfig.DEFAULT_USERNAME else cfg.username
          val activePass = if (resetToDefaultInternal) ServerConfig.DEFAULT_PASSWORD else cfg.password
          val proxySnap = buildEditedProxyConfig()
          controller.updateServerConfig(
            proxySnap.copy(
              url = activeUrl,
              username = activeUser,
              password = activePass,
              useCustomServer = selectedMode != DataSourceMode.INTERNET_ONLY,
              fallbackToNoaa = selectedMode != DataSourceMode.IP_ONLY,
              sourceMode = selectedMode,
              useAviationWeatherGov = awcCheck.isSelected,
              useNoaaTgftp = tgftpCheck.isSelected,
              useVatsimMetar = vatsimCheck.isSelected,
            ),
            fetchNow = true,
          )
          dialog.dispose()
        }
      }
      add(testAllBtn)
      add(resetBtn)
      add(saveBtn)
    }
    gbc.gridx = 0; gbc.gridy = 8; gbc.gridwidth = 2; gbc.anchor = GridBagConstraints.EAST
    serverPanel.add(serverButtons, gbc)

    tabs.addTab(if (en) "Server & Proxy" else "Сервер и Прокси", JScrollPane(serverPanel).apply {
      border = null
    })

    // Tab 4: About / Author Attribution
    val aboutPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(14, 14, 14, 14)
    }
    val aboutInfo = JTextArea(
      buildString {
        appendLine("${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} (${AuthorBrand.SUBTITLE})")
        appendLine()
        appendLine(
          if (en) "Author / Developer: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})"
          else "Автор / Разработчик: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})",
        )
        appendLine("Email: ${AuthorBrand.AUTHOR_EMAIL}")
        appendLine("GitHub: ${AuthorBrand.AUTHOR_URL}")
        appendLine(if (en) "Copyright: ${AuthorBrand.COPYRIGHT_LINE}" else "Копирайт: ${AuthorBrand.COPYRIGHT_LINE}")
        appendLine()
        append(AuthorBrand.OWNERSHIP_NOTICE)
      },
    ).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      font = Font("Segoe UI", Font.PLAIN, 13)
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    }
    aboutPanel.add(JScrollPane(aboutInfo), BorderLayout.CENTER)
    tabs.addTab(if (en) "About" else "Автор", aboutPanel)

    tabs.selectedIndex = initialTab.coerceIn(0, 3)

    dialog.contentPane.layout = BorderLayout()
    dialog.contentPane.add(tabs, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, palette)
    dialog.isVisible = true
  }

  fun showMetarTableDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val initEn = controller.state.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      if (initEn) "METAR Table, Alert Thresholds & Wind Rose" else "Таблица METAR, пороги тревоги и Роза ветров",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(980, 640)
    dialog.setLocationRelativeTo(owner)

    val root = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    }

    val favoritesBar = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
    val addIcaoField = JTextField(6)
    val addFavBtn = JButton(if (initEn) "+ Add" else "+ Добавить").apply {
      addActionListener {
        val code = addIcaoField.text.trim().uppercase()
        if (code.length == 4 && code.all { it.isLetter() }) {
          controller.addFavorite(code, selectAfterAdd = true)
          addIcaoField.text = ""
        }
      }
    }

    val titleLabel = JLabel().apply { font = Font("Segoe UI", Font.BOLD, 15) }
    val windToggleBtn = JButton().apply { addActionListener { controller.toggleWindUnit() } }
    val pressureToggleBtn = JButton().apply { addActionListener { controller.togglePressureUnit() } }
    val cloudToggleBtn = JButton().apply { addActionListener { controller.toggleCloudAltitudeUnit() } }
    val visToggleBtn = JButton().apply { addActionListener { controller.toggleVisibilityUnit() } }
    val decoderBtn = JButton(if (initEn) "Decoder" else "Декодер").apply {
      addActionListener { showDecoderDialog(owner, controller) }
    }
    val thresholdsBtn = JButton(if (initEn) "Thresholds" else "Пороги").apply {
      addActionListener { showAlertsDialog(owner, controller) }
    }
    val copyBtn = JButton(if (initEn) "Copy" else "Копировать").apply {
      addActionListener {
        val sel = StringSelection(controller.state.weather.rawMetar)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
      }
    }
    val editBtn = JButton(if (initEn) "Edit METAR" else "Изменить METAR").apply {
      addActionListener {
        showStationAndServerDialog(owner, controller, initialTab = 1)
      }
    }
    val closeBtn = JButton(if (initEn) "Close" else "Закрыть").apply {
      addActionListener { dialog.dispose() }
    }

    val headerBar = JPanel(BorderLayout(6, 4))
    headerBar.add(titleLabel, BorderLayout.WEST)
    headerBar.add(
      JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
        add(windToggleBtn)
        add(pressureToggleBtn)
        add(cloudToggleBtn)
        add(visToggleBtn)
        add(decoderBtn)
        add(thresholdsBtn)
        add(copyBtn)
        add(editBtn)
      },
      BorderLayout.EAST,
    )

    val favScroll = JScrollPane(favoritesBar).apply {
      preferredSize = Dimension(920, 46)
      border = BorderFactory.createTitledBorder(if (initEn) "My Airports" else "Мои аэропорты")
    }
    val topStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      add(headerBar)
      add(favScroll)
    }

    val windRosePanel = WindRoseDetailPanel(onToggleUnit = { controller.toggleWindUnit() })
    val tableModel = object : DefaultTableModel(
      if (initEn) arrayOf("Parameter", "Value", "Details", "Code")
      else arrayOf("Параметр", "Значение", "Детали", "Код"),
      0,
    ) {
      override fun isCellEditable(row: Int, column: Int): Boolean = false
    }
    var lastTableEnglish: Boolean? = initEn
    var windBreached = false
    var visBreached = false

    val table = JTable(tableModel).apply {
      rowHeight = 28
      font = Font("Segoe UI", Font.PLAIN, 12.5f.toInt())
      tableHeader.font = Font("Segoe UI", Font.BOLD, 12)
      columnModel.getColumn(0).preferredWidth = 150
      columnModel.getColumn(1).preferredWidth = 170
      columnModel.getColumn(2).preferredWidth = 220
      columnModel.getColumn(3).preferredWidth = 90
      setDefaultRenderer(
        Any::class.java,
        object : DefaultTableCellRenderer() {
          override fun getTableCellRendererComponent(
            t: JTable,
            value: Any?,
            isSelected: Boolean,
            hasFocus: Boolean,
            row: Int,
            column: Int,
          ): Component {
            val comp = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column)
            val pal = controller.state.palette
            val param = t.getValueAt(row, 0)?.toString().orEmpty()
            val isRowAlert = ((param == "Ветер" || param == "Wind") && windBreached) ||
              ((param == "Видимость" || param == "Visibility") && visBreached)
            if (!isSelected) {
              background = if (isRowAlert) Color(217, 119, 6, 48) else pal.fieldBackground
              foreground = if (isRowAlert) pal.tailwindNegative else pal.textPrimary
            }
            return comp
          }
        },
      )
    }

    val rawArea = JTextArea(4, 60).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.BOLD, 13)
    }

    val centerSplit = JPanel(BorderLayout(10, 8)).apply {
      add(windRosePanel, BorderLayout.WEST)
      add(JScrollPane(table), BorderLayout.CENTER)
      add(JScrollPane(rawArea), BorderLayout.SOUTH)
    }

    root.add(topStack, BorderLayout.NORTH)
    root.add(centerSplit, BorderLayout.CENTER)
    root.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(closeBtn)
      },
      BorderLayout.SOUTH,
    )

    val listener: (DesktopUiState) -> Unit = { st ->
      val pal = st.palette
      val en = st.appLanguage == AppLanguage.EN
      dialog.title = if (en) {
        "METAR Table, Alert Thresholds & Wind Rose"
      } else {
        "Таблица METAR, пороги тревоги и Роза ветров"
      }
      root.background = pal.bezelSurface
      titleLabel.text = "${if (en) "METAR Table" else "Таблица METAR"} · ${st.station.icao} (${st.station.name})"
      windToggleBtn.text = "${if (en) "Wind" else "Ветер"}: ${windLabel(st.windUnit, en)}"
      pressureToggleBtn.text = "${if (en) "Pressure" else "Давление"}: ${pressureLabel(st.pressureUnit, en)}"
      cloudToggleBtn.text = "${if (en) "Clouds" else "Облака"}: ${cloudLabel(st.cloudAltitudeUnit, en)}"
      visToggleBtn.text = "${if (en) "Vis." else "Вид."}: ${if (st.visibilityUnit == VisibilityUnit.METERS) (if (en) "m" else "м") else "SM"}"
      decoderBtn.text = if (en) "Decoder" else "Декодер"
      thresholdsBtn.text = if (en) "Thresholds" else "Пороги"
      copyBtn.text = if (en) "Copy" else "Копировать"
      editBtn.text = if (en) "Edit METAR" else "Изменить METAR"
      addFavBtn.text = if (en) "+ Add" else "+ Добавить"
      closeBtn.text = if (en) "Close" else "Закрыть"
      favScroll.border = BorderFactory.createTitledBorder(if (en) "My Airports" else "Мои аэропорты")

      if (lastTableEnglish != en) {
        lastTableEnglish = en
        tableModel.setColumnIdentifiers(
          if (en) arrayOf("Parameter", "Value", "Details", "Code")
          else arrayOf("Параметр", "Значение", "Детали", "Код"),
        )
        table.columnModel.getColumn(0).preferredWidth = 150
        table.columnModel.getColumn(1).preferredWidth = 170
        table.columnModel.getColumn(2).preferredWidth = 220
        table.columnModel.getColumn(3).preferredWidth = 90
      }

      val w = st.weather
      val windPeakKt = maxOf(w.wind.speedKt, w.wind.gustKt ?: w.wind.speedKt)
      val visMeters = when {
        w.isCavok -> 10000
        else -> w.visibilityMeters
      }
      windBreached = st.alertConfig.tableAlertsEnabled && windPeakKt >= st.alertConfig.tableWindAlertKt
      visBreached = st.alertConfig.tableAlertsEnabled &&
        visMeters != null && visMeters <= st.alertConfig.tableVisibilityAlertMeters

      favoritesBar.removeAll()
      st.favoriteIcaos.forEach { icao ->
        val isSel = icao == st.station.icao
        val chipBtn = JButton(if (isSel) "● $icao" else icao).apply {
          font = Font("Segoe UI", if (isSel) Font.BOLD else Font.PLAIN, 11)
          margin = Insets(2, 6, 2, 6)
          addActionListener { controller.selectStation(icao) }
        }
        val rmBtn = JButton("×").apply {
          font = Font("Segoe UI", Font.BOLD, 11)
          margin = Insets(2, 4, 2, 4)
          toolTipText = if (en) "Remove $icao from favorites" else "Удалить $icao из избранного"
          addActionListener { controller.removeFavorite(icao) }
        }
        favoritesBar.add(chipBtn)
        favoritesBar.add(rmBtn)
      }
      favoritesBar.add(JLabel("  ICAO:"))
      favoritesBar.add(addIcaoField)
      favoritesBar.add(addFavBtn)
      favoritesBar.revalidate()
      favoritesBar.repaint()

      windRosePanel.updateData(st.weather.wind, st.windUnit, pal, st.metarFetchSeq, isEnglish = en)
      tableModel.rowCount = 0
      buildTableRows(
        st.station,
        st.weather,
        st.windUnit,
        st.pressureUnit,
        st.cloudAltitudeUnit,
        st.visibilityUnit,
        isEnglish = en,
      ).forEach { row ->
        tableModel.addRow(row)
      }
      table.repaint()
      rawArea.background = pal.fieldBackground
      rawArea.foreground = pal.textPrimary
      rawArea.text = "${st.weather.rawMetar}\n${st.weather.rawTaf}"
      DesktopThemeHelper.applyThemeTree(root, pal)
      table.repaint()
    }

    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    dialog.contentPane = root
    dialog.isVisible = true
  }

  fun showDecoderDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val en = st.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      "${if (en) "METAR / TAF Decoder" else "Открытый декодер METAR / TAF"} · ${st.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(820, 600)
    dialog.setLocationRelativeTo(owner)

    val metarRes = MetarTafDecoder.decodeMetar(st.weather.rawMetar, st.station)
    val tafRes = MetarTafDecoder.decodeTaf(st.weather.rawTaf, st.station)

    val tabs = JTabbedPane()

    fun buildDecodedPanel(res: com.example.domain.DecodedMessageResult): JPanel {
      val p = JPanel(BorderLayout(8, 8)).apply {
        border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
        background = pal.panelSurface
      }
      val summaryPrefix = if (en) "Summary" else "Сводка"
      val summaryArea = JTextArea("${res.rawText}\n\n$summaryPrefix: ${res.plainSummaryParagraph}").apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        font = Font("Consolas", Font.BOLD, 12.5f.toInt())
        background = pal.fieldBackground
        foreground = pal.textPrimary
        border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.border, 1),
          BorderFactory.createEmptyBorder(8, 8, 8, 8),
        )
      }
      val cols = if (en) arrayOf("Code", "Category", "Value", "Detailed Explanation")
      else arrayOf("Код", "Категория", "Значение", "Подробная расшифровка")
      val model = object : DefaultTableModel(cols, 0) {
        override fun isCellEditable(row: Int, column: Int): Boolean = false
      }
      res.items.forEach { item ->
        model.addRow(arrayOf(item.rawCode, item.category, item.shortValue, item.fullExplanation))
      }
      val table = JTable(model).apply {
        rowHeight = 28
        font = Font("Segoe UI", Font.PLAIN, 12)
        tableHeader.font = Font("Segoe UI", Font.BOLD, 12)
        columnModel.getColumn(0).preferredWidth = 110
        columnModel.getColumn(1).preferredWidth = 115
        columnModel.getColumn(2).preferredWidth = 135
        columnModel.getColumn(3).preferredWidth = 390
        setDefaultRenderer(
          Any::class.java,
          object : DefaultTableCellRenderer() {
            override fun getTableCellRendererComponent(
              t: JTable,
              value: Any?,
              isSelected: Boolean,
              hasFocus: Boolean,
              row: Int,
              column: Int,
            ): Component {
              val c = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column)
              val sev = res.items.getOrNull(row)?.severity ?: DecodedTokenSeverity.NORMAL
              if (!isSelected) {
                background = pal.fieldBackground
                foreground = when (sev) {
                  DecodedTokenSeverity.HAZARD -> pal.tailwindNegative
                  DecodedTokenSeverity.CAUTION -> pal.metarAmber
                  DecodedTokenSeverity.NORMAL -> pal.textPrimary
                }
              }
              return c
            }
          },
        )
      }
      p.add(JScrollPane(summaryArea).apply { preferredSize = Dimension(780, 96) }, BorderLayout.NORTH)
      p.add(JScrollPane(table), BorderLayout.CENTER)
      return p
    }

    val grpUnit = if (en) "groups" else "групп"
    tabs.addTab("METAR (${metarRes.items.size} $grpUnit)", buildDecodedPanel(metarRes))
    tabs.addTab("TAF (${tafRes.items.size} $grpUnit)", buildDecodedPanel(tafRes))

    val copyFullBtn = JButton(if (en) "Copy Full Decoding" else "Копировать расшифровку").apply {
      addActionListener {
        val text = MetarTafDecoder.formatPlainTextReport(st.weather.rawMetar, st.weather.rawTaf, st.station)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
      }
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(tabs, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(copyFullBtn)
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  fun showPressureConverterDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val en = st.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      if (en) "QNH / QFE Pressure Converter (hPa ↔ inHg ↔ mmHg)"
      else "Конвертер давления QNH / QFE (hPa ↔ inHg ↔ mmHg)",
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(580, 420)
    dialog.setLocationRelativeTo(owner)

    val initialQnh = st.weather.qnhHpa?.toDouble() ?: 1013.25
    val qnhHpaField = JTextField(String.format(Locale.US, "%.2f", initialQnh), 10)
    val qnhInHgField = JTextField(String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(initialQnh)), 10)
    val elevField = JTextField(st.station.elevationMeters.toString(), 8)
    val qfeResultLabel = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Consolas", Font.BOLD, 14)
      putClientProperty("preserveForeground", true)
      foreground = pal.accentCyan
    }
    val isaDiffLabel = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Consolas", Font.PLAIN, 12)
      putClientProperty("preserveForeground", true)
      foreground = pal.textSecondary
    }
    var updating = false
    var autoSyncMetar = true

    fun updateDerived(qnhHpa: Double, curEn: Boolean = controller.state.appLanguage == AppLanguage.EN) {
      val elevM = elevField.text.trim().toIntOrNull() ?: controller.state.station.elevationMeters
      val qfeHpa = UnitConverter.computeQfeFromQnhHpa(qnhHpa, elevM)
      val qfeInHg = UnitConverter.convertHpaToInHg(qfeHpa)
      val qfeMm = UnitConverter.convertHpaToMmHg(qfeHpa.roundToInt())
      val qnhMm = UnitConverter.convertHpaToMmHg(qnhHpa.roundToInt())
      qfeResultLabel.text = if (curEn) {
        String.format(Locale.US, "QFE (%d m): %.1f hPa · %.2f inHg · %d mmHg", elevM, qfeHpa, qfeInHg, qfeMm)
      } else {
        String.format(Locale.US, "QFE (%d м): %.1f hPa · %.2f inHg · %d мм рт.ст.", elevM, qfeHpa, qfeInHg, qfeMm)
      }
      val deltaIsa = qnhHpa - 1013.25
      val sign = if (deltaIsa >= 0) "+" else ""
      isaDiffLabel.text = if (curEn) {
        String.format(Locale.US, "QNH: %d mmHg · ISA Deviation (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
      } else {
        String.format(Locale.US, "QNH: %d мм рт.ст. · Отклонение от ISA (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
      }
    }

    fun syncFromHpaInput(markManual: Boolean = false) {
      if (updating) return
      val hpa = qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
      if (markManual) autoSyncMetar = false
      updating = true
      qnhInHgField.text = String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(hpa))
      updateDerived(hpa)
      updating = false
    }

    fun syncFromInHgInput(markManual: Boolean = false) {
      if (updating) return
      val inhg = qnhInHgField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
      if (markManual) autoSyncMetar = false
      val hpa = UnitConverter.convertInHgToHpa(inhg)
      updating = true
      qnhHpaField.text = String.format(Locale.US, "%.2f", hpa)
      updateDerived(hpa)
      updating = false
    }

    qnhHpaField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = syncFromHpaInput(markManual = true)
      override fun removeUpdate(e: DocumentEvent?) = syncFromHpaInput(markManual = true)
      override fun changedUpdate(e: DocumentEvent?) = syncFromHpaInput(markManual = true)
    })
    qnhInHgField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = syncFromInHgInput(markManual = true)
      override fun removeUpdate(e: DocumentEvent?) = syncFromInHgInput(markManual = true)
      override fun changedUpdate(e: DocumentEvent?) = syncFromInHgInput(markManual = true)
    })
    elevField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) {
        val hpa = qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
        updateDerived(hpa)
      }
      override fun removeUpdate(e: DocumentEvent?) {
        val hpa = qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
        updateDerived(hpa)
      }
      override fun changedUpdate(e: DocumentEvent?) {
        val hpa = qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
        updateDerived(hpa)
      }
    })
    qnhHpaField.addActionListener { syncFromHpaInput(markManual = true) }
    qnhInHgField.addActionListener { syncFromInHgInput(markManual = true) }

    val panel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(14, 14, 14, 14)
      background = pal.panelSurface
    }
    val gbc = GridBagConstraints().apply {
      insets = Insets(6, 6, 6, 6)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0
    panel.add(JLabel(if (en) "QNH (hPa):" else "QNH (hPa / гПа):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(qnhHpaField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(JButton(if (en) "From METAR" else "Из METAR").apply {
      addActionListener {
        autoSyncMetar = true
        val curQnh = controller.state.weather.qnhHpa?.toDouble() ?: 1013.25
        updating = true
        qnhHpaField.text = String.format(Locale.US, "%.2f", curQnh)
        qnhInHgField.text = String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(curQnh))
        elevField.text = controller.state.station.elevationMeters.toString()
        updateDerived(curQnh)
        updating = false
      }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0
    panel.add(JLabel("Altimeter (inHg):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(qnhInHgField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(JButton("→ hPa").apply {
      addActionListener { syncFromInHgInput(markManual = true) }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0
    panel.add(JLabel(if (en) "Elevation (m):" else "Превышение (м):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(elevField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(JButton(if (en) "Recalc QFE" else "Пересчёт QFE").apply {
      addActionListener { syncFromHpaInput(markManual = false) }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 3
    panel.add(qfeResultLabel, gbc)
    gbc.gridy = 4
    panel.add(isaDiffLabel, gbc)

    gbc.gridy = 5
    panel.add(
      JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
        isOpaque = false
        add(JLabel(if (en) "Board units:" else "Единицы на табло:"))
        add(JButton(if (en) "hPa" else "hPa (гПа)").apply {
          addActionListener { controller.setPressureUnit(PressureUnit.HPA) }
        })
        add(JButton(if (en) "inHg" else "inHg (дюймы)").apply {
          addActionListener { controller.setPressureUnit(PressureUnit.INHG) }
        })
      },
      gbc,
    )

    updateDerived(initialQnh, en)

    val listener: (DesktopUiState) -> Unit = { nextState ->
      if (autoSyncMetar) {
        val nextQnh = nextState.weather.qnhHpa?.toDouble()
        if (nextQnh != null) {
          updating = true
          qnhHpaField.text = String.format(Locale.US, "%.2f", nextQnh)
          qnhInHgField.text = String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(nextQnh))
          updateDerived(nextQnh, nextState.appLanguage == AppLanguage.EN)
          updating = false
        }
      }
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, nextState.palette)
    }
    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    dialog.contentPane.layout = BorderLayout()
    dialog.contentPane.add(panel, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  fun showCrosswindCalculatorDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val en = st.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      "${if (en) "Crosswind Calculator" else "Калькулятор бокового ветра"} · ${st.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(580, 390)
    dialog.setLocationRelativeTo(owner)

    val defaultHeading = st.primaryRunwayCalc.headingDeg
    val headingField = JTextField(String.format(Locale.US, "%03d", defaultHeading), 6)
    val windDirField = JTextField(
      st.weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: "270",
      6,
    )
    val windSpeedField = JTextField(
      UnitConverter.formatWindSpeedValue(st.weather.wind.speedKt, st.windUnit).toString(),
      6,
    )
    val unitBtn = JButton(windLabel(st.windUnit, en))
    var useCustomWind = false

    val headwindResultLabel = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Consolas", Font.BOLD, 15)
      putClientProperty("preserveForeground", true)
    }
    val crosswindResultLabel = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Consolas", Font.BOLD, 15)
      putClientProperty("preserveForeground", true)
    }
    val limitBannerLabel = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Segoe UI", Font.BOLD, 12)
      putClientProperty("preserveForeground", true)
    }

    fun normalizeHeading(deg: Int): Int {
      val m = ((deg % 360) + 360) % 360
      return if (m == 0) 360 else m
    }

    fun recalculate(curState: DesktopUiState) {
      val activePal = curState.palette
      val curEn = curState.appLanguage == AppLanguage.EN
      val wLabel = windLabel(curState.windUnit, curEn)
      val rwyHdg = normalizeHeading(headingField.text.trim().toIntOrNull() ?: defaultHeading)
      val windDir = windDirField.text.trim().toIntOrNull()?.let { normalizeHeading(it) }
        ?: (curState.weather.wind.directionDeg ?: 270)
      val windDispSpeed = windSpeedField.text.trim().replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 200.0) ?: 0.0
      val speedKt = UnitConverter.convertWind(windDispSpeed, curState.windUnit, WindSpeedUnit.KT).roundToInt()

      val windData = if (!useCustomWind && (curState.weather.wind.isCalm || curState.weather.wind.isVariable)) {
        curState.weather.wind
      } else {
        WindData(
          directionDeg = windDir,
          speedKt = speedKt,
          gustKt = if (!useCustomWind) curState.weather.wind.gustKt else null,
          speedMps = UnitConverter.convertKnotsToMps(speedKt.toDouble()),
          isVariable = false,
          isCalm = speedKt == 0,
        )
      }

      val calc = AviationWeatherParser.calculateRunwayComponents(
        designator = String.format(Locale.US, "%02d", ((rwyHdg + 4) / 10).coerceIn(1, 36)),
        runwayHeadingDeg = rwyHdg,
        wind = windData,
        frictionCoeff = null,
        rvrMeters = null,
      )
      val headVal = UnitConverter.convertWindFromKnots(abs(calc.headwindKt), curState.windUnit)
      val crossVal = UnitConverter.convertWindFromKnots(calc.crosswindKt, curState.windUnit)
      val isTailwind = calc.headwindKt < -0.05
      val headPrefix = when {
        windData.isCalm -> if (curEn) "Calm" else "Штиль"
        windData.isVariable -> if (curEn) "VRB (variable)" else "VRB (поперечный)"
        isTailwind -> if (curEn) "Tailwind: -" else "Попутный (Tailwind): -"
        else -> if (curEn) "Headwind: +" else "Встречный (Headwind): +"
      }
      headwindResultLabel.text = if (windData.isCalm || windData.isVariable) {
        headPrefix
      } else if (curEn) {
        String.format(Locale.US, "%s%.1f %s (RWY %03d° / wind %03d°)", headPrefix, headVal, wLabel, rwyHdg, windDir)
      } else {
        String.format(Locale.US, "%s%.1f %s (ВПП %03d° / ветер %03d°)", headPrefix, headVal, wLabel, rwyHdg, windDir)
      }
      headwindResultLabel.foreground = when {
        windData.isCalm || windData.isVariable -> activePal.textSecondary
        isTailwind -> activePal.tailwindNegative
        else -> activePal.headwindPositive
      }

      val sinVal = if (!windData.isCalm && !windData.isVariable && windData.directionDeg != null) {
        sin((windDir - rwyHdg) * PI / 180.0)
      } else 0.0
      val sideText = when {
        windData.isCalm -> ""
        windData.isVariable -> if (curEn) " (var.)" else " (перем.)"
        sinVal > 0.02 -> if (curEn) " from right" else " справа"
        sinVal < -0.02 -> if (curEn) " from left" else " слева"
        else -> if (curEn) " on centerline" else " по оси"
      }
      val exceeded = curState.alertConfig.isCrosswindExceeded(calc.crosswindKt, null)
      crosswindResultLabel.text = String.format(
        Locale.US,
        "%s%s: %.1f %s",
        if (curEn) "Crosswind" else "Боковой (Crosswind)",
        sideText,
        crossVal,
        wLabel,
      )
      crosswindResultLabel.foreground = when {
        exceeded || calc.crosswindKt >= 20.0 -> activePal.tailwindNegative
        calc.crosswindKt >= 12.0 -> activePal.metarAmber
        else -> activePal.accentCyan
      }

      val limitDisp = UnitConverter.convertWindFromKnots(curState.alertConfig.maxCrosswindKt.toDouble(), curState.windUnit)
      val acName = curState.alertConfig.resolvedAircraftName()
      if (exceeded) {
        limitBannerLabel.text = if (curEn) {
          String.format(Locale.US, "⚠ LIMIT EXCEEDED for %s: max %.0f %s", acName, limitDisp, wLabel)
        } else {
          String.format(Locale.US, "⚠ ПРЕВЫШЕНИЕ для %s: лимит %.0f %s", acName, limitDisp, wLabel)
        }
        limitBannerLabel.foreground = activePal.tailwindNegative
      } else {
        limitBannerLabel.text = if (curEn) {
          String.format(Locale.US, "Limit %s: %.0f %s — within limits", acName, limitDisp, wLabel)
        } else {
          String.format(Locale.US, "Ограничение %s: %.0f %s — в допуске", acName, limitDisp, wLabel)
        }
        limitBannerLabel.foreground = activePal.headwindPositive
      }
    }

    val panel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(14, 14, 14, 14)
    }
    val gbc = GridBagConstraints().apply {
      insets = Insets(6, 6, 6, 6)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }

    gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0
    panel.add(JLabel(if (en) "Runway Heading (°):" else "Курс ВПП (°):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(headingField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(
      JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
        isOpaque = false
        add(JButton("-10°").apply {
          addActionListener {
            val cur = headingField.text.trim().toIntOrNull() ?: defaultHeading
            headingField.text = String.format(Locale.US, "%03d", normalizeHeading(cur - 10))
          }
        })
        add(JButton("+10°").apply {
          addActionListener {
            val cur = headingField.text.trim().toIntOrNull() ?: defaultHeading
            headingField.text = String.format(Locale.US, "%03d", normalizeHeading(cur + 10))
          }
        })
        add(JButton("180°").apply {
          addActionListener {
            val cur = headingField.text.trim().toIntOrNull() ?: defaultHeading
            headingField.text = String.format(Locale.US, "%03d", normalizeHeading(cur + 180))
          }
        })
      },
      gbc,
    )

    gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0
    panel.add(JLabel(if (en) "Wind Direction (°):" else "Направление ветра (°):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(windDirField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(
      JButton(if (en) "From METAR" else "Из METAR").apply {
        addActionListener {
          useCustomWind = false
          val cur = controller.state
          windDirField.text = cur.weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: "270"
          windSpeedField.text = UnitConverter.formatWindSpeedValue(cur.weather.wind.speedKt, cur.windUnit).toString()
          recalculate(cur)
        }
      },
      gbc,
    )

    gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0
    panel.add(JLabel(if (en) "Wind Speed:" else "Скорость ветра:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(windSpeedField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    unitBtn.addActionListener { controller.toggleWindUnit() }
    panel.add(unitBtn, gbc)

    gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 3
    panel.add(headwindResultLabel, gbc)
    gbc.gridy = 4
    panel.add(crosswindResultLabel, gbc)
    gbc.gridy = 5
    panel.add(limitBannerLabel, gbc)

    val liveDocListener = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) {
        useCustomWind = true
        recalculate(controller.state)
      }
      override fun removeUpdate(e: DocumentEvent?) {
        useCustomWind = true
        recalculate(controller.state)
      }
      override fun changedUpdate(e: DocumentEvent?) {
        useCustomWind = true
        recalculate(controller.state)
      }
    }
    headingField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = recalculate(controller.state)
      override fun removeUpdate(e: DocumentEvent?) = recalculate(controller.state)
      override fun changedUpdate(e: DocumentEvent?) = recalculate(controller.state)
    })
    windDirField.document.addDocumentListener(liveDocListener)
    windSpeedField.document.addDocumentListener(liveDocListener)

    val stateListener: (DesktopUiState) -> Unit = { nextState ->
      unitBtn.text = windLabel(nextState.windUnit, nextState.appLanguage == AppLanguage.EN)
      if (!useCustomWind) {
        windDirField.text = nextState.weather.wind.directionDeg?.let { String.format(Locale.US, "%03d", it) } ?: "270"
        windSpeedField.text = UnitConverter.formatWindSpeedValue(nextState.weather.wind.speedKt, nextState.windUnit).toString()
      }
      recalculate(nextState)
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, nextState.palette)
    }
    controller.addListener(stateListener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(stateListener)
      }
    })

    recalculate(st)
    dialog.contentPane.layout = BorderLayout()
    dialog.contentPane.add(panel, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  fun showDualWindRoseDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val initEn = st.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      "${if (initEn) "Dual Runway Wind Rose" else "Двойная Роза Ветров ВПП"} · ${st.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(860, 560)
    dialog.setLocationRelativeTo(owner)

    val pairSelector = JComboBox(st.station.runways.map { "${it.primaryDesignator} / ${it.reciprocalDesignator}" }.toTypedArray()).apply {
      selectedIndex = st.selectedRunwayPairIndex.coerceIn(0, st.station.runways.lastIndex)
    }
    val leftRose = RunwayWindRosePanel { controller.toggleWindUnit() }
    val rightRose = RunwayWindRosePanel { controller.toggleWindUnit() }
    val summaryLabel = JLabel("", SwingConstants.CENTER).apply {
      font = Font("Consolas", Font.BOLD, 13)
    }
    val runwayLbl = JLabel(if (initEn) "Runway Pair:" else "Полоса ВПП:")
    val toggleWindBtn = JButton(if (initEn) "Switch Wind Unit" else "Сменить ед. ветра").apply {
      addActionListener { controller.toggleWindUnit() }
    }
    val closeBtn = JButton(if (initEn) "Close" else "Закрыть").apply {
      addActionListener { dialog.dispose() }
    }

    val centerGrid = JPanel(GridLayout(1, 2, 12, 8)).apply {
      border = BorderFactory.createEmptyBorder(8, 12, 8, 12)
      add(leftRose)
      add(rightRose)
    }

    var syncingSelector = false
    fun refreshRoses(stateSnap: DesktopUiState) {
      val curPal = stateSnap.palette
      val en = stateSnap.appLanguage == AppLanguage.EN
      val wLabel = windLabel(stateSnap.windUnit, en)
      dialog.title = "${if (en) "Dual Runway Wind Rose" else "Двойная Роза Ветров ВПП"} · ${stateSnap.station.icao}"
      runwayLbl.text = if (en) "Runway Pair:" else "Полоса ВПП:"
      toggleWindBtn.text = if (en) "Switch Wind Unit ($wLabel)" else "Сменить ед. ветра ($wLabel)"
      closeBtn.text = if (en) "Close" else "Закрыть"

      syncingSelector = true
      try {
        val expectedItems = stateSnap.station.runways.map { "${it.primaryDesignator} / ${it.reciprocalDesignator}" }
        val needsRebuild = pairSelector.itemCount != expectedItems.size ||
          expectedItems.indices.any { pairSelector.getItemAt(it) != expectedItems[it] }
        if (needsRebuild) {
          pairSelector.removeAllItems()
          expectedItems.forEach { pairSelector.addItem(it) }
        }
        val targetIdx = stateSnap.selectedRunwayPairIndex.coerceIn(0, stateSnap.station.runways.lastIndex)
        if (pairSelector.selectedIndex != targetIdx) {
          pairSelector.selectedIndex = targetIdx
        }
      } finally {
        syncingSelector = false
      }

      val idx = pairSelector.selectedIndex.coerceIn(0, stateSnap.station.runways.lastIndex)
      val pair = stateSnap.station.runways[idx]
      val primary = AviationWeatherParser.calculateRunwayComponents(
        designator = pair.primaryDesignator,
        runwayHeadingDeg = pair.primaryHeadingDeg,
        wind = stateSnap.weather.wind,
        frictionCoeff = stateSnap.weather.frictionCoeff,
        rvrMeters = stateSnap.weather.rvrPrimaryMeters,
      )
      val reciprocal = AviationWeatherParser.calculateRunwayComponents(
        designator = pair.reciprocalDesignator,
        runwayHeadingDeg = pair.reciprocalHeadingDeg,
        wind = stateSnap.weather.wind,
        frictionCoeff = stateSnap.weather.frictionCoeff,
        rvrMeters = stateSnap.weather.rvrReciprocalMeters,
      )
      leftRose.updateData(primary, stateSnap.weather.wind, stateSnap.windUnit, curPal, stateSnap.metarFetchSeq, isEnglish = en)
      rightRose.updateData(reciprocal, stateSnap.weather.wind, stateSnap.windUnit, curPal, stateSnap.metarFetchSeq, isEnglish = en)

      val h1 = UnitConverter.convertWindFromKnots(primary.headwindKt, stateSnap.windUnit)
      val c1 = UnitConverter.convertWindFromKnots(primary.crosswindKt, stateSnap.windUnit)
      val h2 = UnitConverter.convertWindFromKnots(reciprocal.headwindKt, stateSnap.windUnit)
      val c2 = UnitConverter.convertWindFromKnots(reciprocal.crosswindKt, stateSnap.windUnit)
      summaryLabel.text = if (en) {
        String.format(
          Locale.US,
          "RWY %s: HW %.1f / XW %.1f %s   |   RWY %s: HW %.1f / XW %.1f %s",
          primary.designator, h1, c1, wLabel,
          reciprocal.designator, h2, c2, wLabel,
        )
      } else {
        String.format(
          Locale.US,
          "ВПП %s: Встр %.1f / Бок %.1f %s   |   ВПП %s: Встр %.1f / Бок %.1f %s",
          primary.designator, h1, c1, wLabel,
          reciprocal.designator, h2, c2, wLabel,
        )
      }
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, curPal, skipComponents = setOf(leftRose, rightRose))
    }

    pairSelector.addActionListener {
      if (!syncingSelector && pairSelector.selectedIndex >= 0) {
        controller.selectRunwayPair(pairSelector.selectedIndex)
      }
    }

    val topBar = JPanel(FlowLayout(FlowLayout.LEFT, 10, 6)).apply {
      add(runwayLbl)
      add(pairSelector)
      add(toggleWindBtn)
    }

    dialog.contentPane.layout = BorderLayout(6, 6)
    dialog.contentPane.add(topBar, BorderLayout.NORTH)
    dialog.contentPane.add(centerGrid, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(BorderLayout(6, 6)).apply {
        border = BorderFactory.createEmptyBorder(4, 10, 8, 10)
        add(summaryLabel, BorderLayout.CENTER)
        add(closeBtn, BorderLayout.EAST)
      },
      BorderLayout.SOUTH,
    )

    val stateListener: (DesktopUiState) -> Unit = { stateSnap ->
      refreshRoses(stateSnap)
    }
    controller.addListener(stateListener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(stateListener)
      }
    })
    refreshRoses(st)
    dialog.isVisible = true
  }

  fun showExportDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val en = st.appLanguage == AppLanguage.EN
    val payload = WeatherExportPayload(
      station = st.station,
      weather = st.weather,
      primaryRunwayCalc = st.primaryRunwayCalc,
      reciprocalRunwayCalc = st.reciprocalRunwayCalc,
      windUnit = st.windUnit,
      pressureUnit = st.pressureUnit,
      windTrend = st.windTrend,
      qnhTrend24h = st.qnhTrend24h,
      weatherHistory24h = st.weatherHistory24h,
    )
    val summaryText = WeatherReportFormatter.buildTextSummary(payload)
    val baseName = WeatherReportFormatter.suggestedFileBaseName(st.station, st.weather)

    val dialog = JDialog(
      owner,
      "${if (en) "Export Weather Report & Trends" else "Экспорт метеосводки и трендов"} · ${st.station.icao}",
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(720, 520)
    dialog.setLocationRelativeTo(owner)

    val previewArea = JTextArea(summaryText).apply {
      isEditable = false
      font = Font("Consolas", Font.PLAIN, 12)
      background = pal.fieldBackground
      foreground = pal.textPrimary
      border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    }

    val saveTxtBtn = JButton(if (en) "Save .TXT" else "Сохранить .TXT").apply {
      addActionListener {
        val chooser = JFileChooser().apply {
          selectedFile = File("$baseName.txt")
          fileFilter = FileNameExtensionFilter(if (en) "Text file (*.txt)" else "Текстовый файл (*.txt)", "txt")
        }
        if (chooser.showSaveDialog(dialog) == JFileChooser.APPROVE_OPTION) {
          val file = chooser.selectedFile.let {
            if (it.name.endsWith(".txt", ignoreCase = true)) it else File("${it.absolutePath}.txt")
          }
          file.writeText(summaryText, StandardCharsets.UTF_8)
          JOptionPane.showMessageDialog(
            dialog,
            if (en) "Summary saved:\n${file.absolutePath}" else "Сводка сохранена:\n${file.absolutePath}",
          )
        }
      }
    }

    val saveHtmlBtn = JButton(if (en) "Save .HTML Report" else "Сохранить отчёт .HTML").apply {
      addActionListener {
        val chooser = JFileChooser().apply {
          selectedFile = File("$baseName.html")
          fileFilter = FileNameExtensionFilter(
            if (en) "HTML print / PDF report (*.html)" else "HTML отчёт для печати / PDF (*.html)",
            "html",
          )
        }
        if (chooser.showSaveDialog(dialog) == JFileChooser.APPROVE_OPTION) {
          val file = chooser.selectedFile.let {
            if (it.name.endsWith(".html", ignoreCase = true)) it else File("${it.absolutePath}.html")
          }
          val html = WeatherReportFormatter.buildPrintableHtml(payload)
          file.writeText(html, StandardCharsets.UTF_8)
          JOptionPane.showMessageDialog(
            dialog,
            if (en) "HTML report saved:\n${file.absolutePath}" else "HTML-отчёт сохранён:\n${file.absolutePath}",
          )
        }
      }
    }

    val copyBtn = JButton(if (en) "Copy Text" else "Копировать текст").apply {
      addActionListener {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(summaryText), null)
      }
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(JScrollPane(previewArea), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
        add(copyBtn)
        add(saveTxtBtn)
        add(saveHtmlBtn)
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  fun showLogDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val pal = controller.state.palette
    val en = controller.state.appLanguage == AppLanguage.EN
    val dialog = JDialog(owner, if (en) "Event Log" else "Журнал событий (Лог)", true)
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(680, 420)
    dialog.setLocationRelativeTo(owner)

    val logsText = controller.state.logs.joinToString("\n") { entry ->
      "[${entry.timestamp}] [${entry.level}] ${entry.message}"
    }
    val area = JTextArea(logsText).apply {
      isEditable = false
      font = Font("Consolas", Font.PLAIN, 12)
      lineWrap = true
      wrapStyleWord = true
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(JScrollPane(area), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  fun showAlertsDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val state = controller.state
    val en = state.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      if (en) "Weather Alerts, Aircraft Crosswind Limits, Table & VFR Minimums"
      else "Оповещения, ВС (боковой ветер), таблица и минимумы VFR",
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(780, 620)
    dialog.setLocationRelativeTo(owner)

    val cfg = state.alertConfig
    val enabledCheck = JCheckBox(
      "${if (en) "Enable alerts" else "Включить оповещения"} (${state.favoriteIcaos.joinToString(", ")})",
      cfg.enabled,
    )
    val windCombo = JComboBox(arrayOf("±5 kt", "±8 kt", "±12 kt")).apply {
      selectedIndex = when (cfg.windChangeThresholdKt) {
        5 -> 0
        12 -> 2
        else -> 1
      }
    }
    val visCombo = JComboBox(
      if (en) arrayOf("< 1500 m / 500 ft", "< 3000 m / 1000 ft", "< 5000 m / 1500 ft")
      else arrayOf("< 1500 м / 500 ft", "< 3000 м / 1000 ft", "< 5000 м / 1500 ft"),
    ).apply {
      selectedIndex = when (cfg.visibilityThresholdMeters) {
        1500 -> 0
        5000 -> 2
        else -> 1
      }
    }

    val crosswindWarnCheck = JCheckBox(
      if (en) "Warn on crosswind limit exceeded" else "Предупреждать о превышении бок. ветра",
      cfg.crosswindWarningEnabled,
    )
    val aircraftPresets = AircraftTypePreset.entries
    val aircraftCombo = JComboBox(aircraftPresets.map { "${it.displayName} (${it.defaultMaxCrosswindKt} kt)" }.toTypedArray()).apply {
      selectedIndex = aircraftPresets.indexOfFirst { it.id == cfg.aircraftTypeId }.coerceAtLeast(0)
    }
    val maxCrosswindSpinner = JSpinner(SpinnerNumberModel(cfg.maxCrosswindKt.coerceIn(5, 60), 5, 60, 1))
    val customAircraftField = JTextField(cfg.customAircraftName, 14)

    val tableAlertCheck = JCheckBox(
      if (en) "Highlight in METAR Table" else "Подсветка в таблице METAR",
      cfg.tableAlertsEnabled,
    )
    val tableWindCombo = JComboBox(arrayOf("≥ 15 kt", "≥ 20 kt", "≥ 25 kt", "≥ 30 kt")).apply {
      selectedIndex = when (cfg.tableWindAlertKt) {
        15 -> 0
        20 -> 1
        30 -> 3
        else -> 2
      }
    }
    val tableVisCombo = JComboBox(
      if (en) arrayOf("≤ 1500 m", "≤ 3000 m", "≤ 5000 m")
      else arrayOf("≤ 1500 м", "≤ 3000 м", "≤ 5000 м"),
    ).apply {
      selectedIndex = when (cfg.tableVisibilityAlertMeters) {
        1500 -> 0
        5000 -> 2
        else -> 1
      }
    }

    val vfrCheck = JCheckBox(
      if (en) "VFR Alerts (Minimums)" else "Оповещения VFR (ПВП минимумы)",
      cfg.vfrAlertsEnabled,
    )
    val vfrVisCombo = JComboBox(
      if (en) arrayOf("3000 m", "5000 m", "8000 m")
      else arrayOf("3000 м", "5000 м", "8000 м"),
    ).apply {
      selectedIndex = when (cfg.vfrMinVisibilityMeters) {
        3000 -> 0
        8000 -> 2
        else -> 1
      }
    }
    val vfrCeilCombo = JComboBox(arrayOf("1000 ft", "1500 ft", "2500 ft")).apply {
      selectedIndex = when (cfg.vfrMinCeilingFeet) {
        1000 -> 0
        2500 -> 2
        else -> 1
      }
    }
    val vfrWindCombo = JComboBox(arrayOf("15 kt", "20 kt", "25 kt")).apply {
      selectedIndex = when (cfg.vfrMaxWindKt) {
        15 -> 0
        25 -> 2
        else -> 1
      }
    }
    val vfrAllCheck = JCheckBox(
      if (en) "All Favorite Airports VFR" else "Все избранные аэропорты VFR",
      cfg.vfrMonitorAllFavorites,
    )

    var syncingUi = false

    fun applyAlertPrefs() {
      if (syncingUi) return
      val windKt = when (windCombo.selectedIndex) {
        0 -> 5
        2 -> 12
        else -> 8
      }
      val (visM, ceilM) = when (visCombo.selectedIndex) {
        0 -> 1500 to 150
        2 -> 5000 to 450
        else -> 3000 to 300
      }
      val tWind = when (tableWindCombo.selectedIndex) {
        0 -> 15
        1 -> 20
        3 -> 30
        else -> 25
      }
      val tVis = when (tableVisCombo.selectedIndex) {
        0 -> 1500
        2 -> 5000
        else -> 3000
      }
      val vVis = when (vfrVisCombo.selectedIndex) {
        0 -> 3000
        2 -> 8000
        else -> 5000
      }
      val vCeil = when (vfrCeilCombo.selectedIndex) {
        0 -> 1000
        2 -> 2500
        else -> 1500
      }
      val vWind = when (vfrWindCombo.selectedIndex) {
        0 -> 15
        2 -> 25
        else -> 20
      }
      val selPreset = aircraftPresets.getOrElse(aircraftCombo.selectedIndex) { AircraftTypePreset.ATR_72 }
      val maxCrossKt = (maxCrosswindSpinner.value as? Int ?: cfg.maxCrosswindKt).coerceIn(5, 60)
      controller.updateAlertConfig(
        controller.state.alertConfig.copy(
          enabled = enabledCheck.isSelected,
          windChangeThresholdKt = windKt,
          visibilityThresholdMeters = visM,
          ceilingThresholdMeters = ceilM,
          crosswindWarningEnabled = crosswindWarnCheck.isSelected,
          aircraftTypeId = selPreset.id,
          customAircraftName = customAircraftField.text.trim().ifBlank { if (en) "My Aircraft" else "Мой самолёт" },
          maxCrosswindKt = maxCrossKt,
          tableAlertsEnabled = tableAlertCheck.isSelected,
          tableWindAlertKt = tWind,
          tableVisibilityAlertMeters = tVis,
          vfrAlertsEnabled = vfrCheck.isSelected,
          vfrMinVisibilityMeters = vVis,
          vfrMinCeilingFeet = vCeil,
          vfrMaxWindKt = vWind,
          vfrMonitorAllFavorites = vfrAllCheck.isSelected,
        ),
      )
    }

    aircraftCombo.addActionListener {
      if (syncingUi) return@addActionListener
      val selPreset = aircraftPresets.getOrElse(aircraftCombo.selectedIndex) { AircraftTypePreset.ATR_72 }
      syncingUi = true
      if (selPreset != AircraftTypePreset.CUSTOM) {
        maxCrosswindSpinner.value = selPreset.defaultMaxCrosswindKt.coerceIn(5, 60)
      }
      syncingUi = false
      applyAlertPrefs()
    }
    maxCrosswindSpinner.addChangeListener { applyAlertPrefs() }
    crosswindWarnCheck.addActionListener { applyAlertPrefs() }
    customAircraftField.addActionListener { applyAlertPrefs() }
    enabledCheck.addActionListener { applyAlertPrefs() }
    windCombo.addActionListener { applyAlertPrefs() }
    visCombo.addActionListener { applyAlertPrefs() }
    tableAlertCheck.addActionListener { applyAlertPrefs() }
    tableWindCombo.addActionListener { applyAlertPrefs() }
    tableVisCombo.addActionListener { applyAlertPrefs() }
    vfrCheck.addActionListener { applyAlertPrefs() }
    vfrVisCombo.addActionListener { applyAlertPrefs() }
    vfrCeilCombo.addActionListener { applyAlertPrefs() }
    vfrWindCombo.addActionListener { applyAlertPrefs() }
    vfrAllCheck.addActionListener { applyAlertPrefs() }

    val topPanel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
      add(enabledCheck)
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(JLabel(if (en) "Wind Shift:" else "Сдвиг ветра:"))
          add(windCombo)
          add(JLabel(if (en) "Visibility Threshold:" else "Порог видимости:"))
          add(visCombo)
        },
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(crosswindWarnCheck)
          add(JLabel(if (en) "Aircraft:" else "Тип ВС:"))
          add(aircraftCombo)
          add(JLabel(if (en) "Limit (kt):" else "Лимит (kt):"))
          add(maxCrosswindSpinner)
          add(customAircraftField)
        },
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(tableAlertCheck)
          add(JLabel(if (en) "Wind:" else "Ветер:"))
          add(tableWindCombo)
          add(JLabel(if (en) "Vis.:" else "Вид.:"))
          add(tableVisCombo)
        },
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(vfrCheck)
          add(vfrVisCombo)
          add(vfrCeilCombo)
          add(vfrWindCombo)
          add(vfrAllCheck)
        },
      )
    }

    val listPanel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    }
    if (state.weatherAlerts.isEmpty()) {
      listPanel.add(
        JLabel(
          if (en) "No weather change alerts or VFR breaches recorded yet."
          else "Пока нет зафиксированных изменений погоды или нарушений VFR.",
        ),
      )
    } else {
      state.weatherAlerts.forEach { alert ->
        val card = JPanel(BorderLayout(6, 4)).apply {
          putClientProperty("preserveBackground", true)
          background = state.palette.secondaryFieldBackground
          border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(
              if (alert.severity == com.example.model.WeatherAlertSeverity.CRITICAL) Color(0xC6, 0x28, 0x28)
              else Color(0xC9, 0x7A, 0x00),
              1,
            ),
            BorderFactory.createEmptyBorder(6, 8, 6, 8),
          )
          maximumSize = Dimension(Int.MAX_VALUE, 96)
        }
        val titleLbl = JLabel("${alert.icao} (${alert.airportName}) · ${alert.severity.localizedLabel(en)} · ${alert.observationTimeUtc}").apply {
          font = Font("Segoe UI", Font.BOLD, 12)
        }
        val bodyLbl = JLabel().apply {
          font = Font("Segoe UI", Font.PLAIN, 11)
          putClientProperty("htmlBody", "<b>${alert.summary}</b><br/><code>${alert.rawMetar}</code>")
        }
        val openBtn = JButton(if (en) "Open" else "Открыть").apply {
          addActionListener {
            controller.openAlertStation(alert.icao)
            dialog.dispose()
          }
        }
        card.add(titleLbl, BorderLayout.NORTH)
        card.add(bodyLbl, BorderLayout.CENTER)
        card.add(openBtn, BorderLayout.EAST)
        listPanel.add(card)
        listPanel.add(Box.createVerticalStrut(6))
      }
    }

    val footerRow = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
      add(
        JButton(if (en) "Check VFR / Favorites" else "Проверить VFR / Избранные").apply {
          addActionListener {
            controller.checkVfrMinimumsNow()
            dialog.dispose()
          }
        },
      )
      if (state.weatherAlerts.isNotEmpty()) {
        add(
          JButton(if (en) "Clear" else "Очистить").apply {
            addActionListener {
              controller.clearWeatherAlerts()
              dialog.dispose()
            }
          },
        )
        add(
          JButton(if (en) "Mark Read" else "Прочитано").apply {
            addActionListener {
              controller.markAllAlertsRead()
              dialog.dispose()
            }
          },
        )
      }
      add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(topPanel, BorderLayout.NORTH)
    dialog.contentPane.add(JScrollPane(listPanel), BorderLayout.CENTER)
    dialog.contentPane.add(footerRow, BorderLayout.SOUTH)
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, state.palette)
    dialog.isVisible = true
  }

  fun showRunwaysDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val initEn = controller.state.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      "${if (initEn) "Runway Manager" else "Управление ВПП аэропорта"} · ${controller.state.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(680, 480)
    dialog.setLocationRelativeTo(owner)

    val listPanel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    }
    val desigField = JTextField(6)
    val hdgField = JTextField("120", 5)
    val recipField = JTextField(6)
    val previewLbl = JLabel("", SwingConstants.LEFT).apply {
      font = Font("Consolas", Font.PLAIN, 12)
    }

    fun updatePreview() {
      val curEn = controller.state.appLanguage == AppLanguage.EN
      val hdg = hdgField.text.trim().toIntOrNull()
      if (hdg == null || hdg !in 1..360) {
        previewLbl.text = if (curEn) "Enter magnetic heading 1–360°" else "Введите магнитный курс 1–360°"
      } else {
        val pair = AirportRunwaysSerializer.buildRunwayPair(
          primaryDesignatorInput = desigField.text,
          primaryMagneticHeadingDeg = hdg,
          reciprocalDesignatorInput = recipField.text.takeIf { it.isNotBlank() },
        )
        previewLbl.text = if (curEn) {
          "Will add pair: ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)}) / " +
            "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})"
        } else {
          "Будет добавлена пара: ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)}) / " +
            "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})"
        }
      }
    }

    val previewDoc = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = updatePreview()
      override fun removeUpdate(e: DocumentEvent?) = updatePreview()
      override fun changedUpdate(e: DocumentEvent?) = updatePreview()
    }
    desigField.document.addDocumentListener(previewDoc)
    hdgField.document.addDocumentListener(previewDoc)
    recipField.document.addDocumentListener(previewDoc)
    updatePreview()

    val addBtn = JButton(if (initEn) "+ Add RWY" else "+ Добавить ВПП").apply {
      addActionListener {
        val curEn = controller.state.appLanguage == AppLanguage.EN
        val hdg = hdgField.text.trim().toIntOrNull()
        if (hdg == null || hdg !in 1..360) {
          JOptionPane.showMessageDialog(
            dialog,
            if (curEn) "Enter magnetic heading (1 to 360)" else "Укажите магнитный курс ВПП (число от 1 до 360)",
            if (curEn) "Invalid Heading" else "Некорректный курс",
            JOptionPane.WARNING_MESSAGE,
          )
          return@addActionListener
        }
        controller.addRunwayPair(
          primaryDesignator = desigField.text.trim(),
          primaryHeadingDeg = hdg,
          reciprocalDesignator = recipField.text.trim().takeIf { it.isNotBlank() },
        )
        desigField.text = ""
        recipField.text = ""
      }
    }

    val resetBtn = JButton(if (initEn) "Reset to Default" else "Сбросить к справочнику").apply {
      addActionListener { controller.resetRunwaysToDefault() }
    }
    val closeBtn = JButton(if (initEn) "Close" else "Закрыть").apply {
      addActionListener { dialog.dispose() }
    }

    val addFormPanel = JPanel(BorderLayout(6, 4)).apply {
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createTitledBorder(if (initEn) "Add New Runway (RWY)" else "Добавить новую полосу (ВПП)"),
        BorderFactory.createEmptyBorder(6, 8, 6, 8),
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 6, 3)).apply {
          add(JLabel(if (initEn) "Designator (e.g. 12L):" else "Обозначение (напр. 12L):"))
          add(desigField)
          add(JLabel(if (initEn) "Mag. Hdg (°):" else "Магн. курс (°):"))
          add(hdgField)
          add(JLabel(if (initEn) "Recip. (opt.):" else "Обратный (опц.):"))
          add(recipField)
          add(addBtn)
        },
        BorderLayout.NORTH,
      )
      add(previewLbl, BorderLayout.SOUTH)
    }

    val listener: (DesktopUiState) -> Unit = { st ->
      val pal = st.palette
      val en = st.appLanguage == AppLanguage.EN
      dialog.title = "${if (en) "Runway Manager" else "Управление ВПП аэропорта"} · ${st.station.icao} (${st.station.localizedCity(en)})"
      listPanel.removeAll()
      st.station.runways.forEachIndexed { idx, pair ->
        val isSel = idx == st.selectedRunwayPairIndex
        val row = JPanel(BorderLayout(8, 4)).apply {
          putClientProperty("preserveBackground", true)
          background = if (isSel) pal.buttonActiveBackground else pal.secondaryFieldBackground
          border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(if (isSel) pal.accentCyan else pal.border, if (isSel) 2 else 1),
            BorderFactory.createEmptyBorder(6, 10, 6, 10),
          )
          maximumSize = Dimension(Int.MAX_VALUE, 52)
        }
        val rwyPrefix = if (en) "RWY" else "ВПП"
        val lbl = JLabel(
          "${if (isSel) "● " else ""}$rwyPrefix ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)})  ↔  " +
            "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})",
        ).apply {
          font = Font("Segoe UI", if (isSel) Font.BOLD else Font.PLAIN, 13)
        }
        val btns = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
          isOpaque = false
          add(JButton(if (isSel) (if (en) "Active" else "Активна") else (if (en) "Select" else "Выбрать")).apply {
            isEnabled = !isSel
            addActionListener { controller.selectRunwayPair(idx) }
          })
          if (st.station.runways.size > 1) {
            add(JButton(if (en) "Delete" else "Удалить").apply {
              addActionListener { controller.removeRunwayPair(idx) }
            })
          }
        }
        row.add(lbl, BorderLayout.CENTER)
        row.add(btns, BorderLayout.EAST)
        listPanel.add(row)
        listPanel.add(Box.createVerticalStrut(6))
      }
      listPanel.revalidate()
      listPanel.repaint()
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    }

    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(addFormPanel, BorderLayout.NORTH)
    dialog.contentPane.add(JScrollPane(listPanel), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
        add(resetBtn)
        add(closeBtn)
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, controller.state.palette)
    dialog.isVisible = true
  }

  fun showSigmetsAndBriefingDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val initEn = controller.state.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      "${if (initEn) "Dispatcher Briefing & SIGMET" else "Диспетчерский брифинг и SIGMET"} · ${controller.state.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(780, 600)
    dialog.setLocationRelativeTo(owner)

    val briefingArea = JTextArea(7, 60).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 12)
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    }
    val sigmetHeaderLbl = JLabel(
      if (initEn) "Active SIGMET / AIRSIGMET" else "Активные SIGMET / AIRSIGMET",
    ).apply {
      font = Font("Segoe UI", Font.BOLD, 13)
    }
    val refreshSigmetBtn = JButton(if (initEn) "↻ Refresh SIGMET" else "↻ Обновить SIGMET").apply {
      addActionListener { controller.refreshSigmets(targetStation = controller.state.station, force = true) }
    }
    val sigmetListPanel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    }

    val listener: (DesktopUiState) -> Unit = { st ->
      val pal = st.palette
      val en = st.appLanguage == AppLanguage.EN
      val wLabel = windLabel(st.windUnit, en)
      dialog.title = "${if (en) "Dispatcher Briefing & SIGMET" else "Диспетчерский брифинг и SIGMET"} · ${st.station.icao}"
      val summary = DispatcherBriefingHelper.evaluate(st.station, st.weather, st.alertConfig)
      val bestText = summary.recommendedRunway?.let { rwy ->
        val h = UnitConverter.convertWindFromKnots(rwy.headwindKt, st.windUnit)
        val c = UnitConverter.convertWindFromKnots(rwy.crosswindKt, st.windUnit)
        val within = !st.alertConfig.isCrosswindExceeded(rwy.crosswindKt, null)
        val status = if (within) (if (en) "WITHIN LIMIT" else "В ДОПУСКЕ") else (if (en) "⚠ EXCEEDED" else "⚠ ПРЕВЫШЕНИЕ")
        if (en) {
          String.format(Locale.US, "RWY %s (%03d°): HW %.1f / XW %.1f %s [%s]", rwy.designator, rwy.headingDeg, h, c, wLabel, status)
        } else {
          String.format(Locale.US, "ВПП %s (%03d°): Встр %.1f / Бок %.1f %s [%s]", rwy.designator, rwy.headingDeg, h, c, wLabel, status)
        }
      } ?: "--"
      val ageText = summary.metarAgeMinutes?.let { min ->
        if (en) "$min min ago${if (summary.isMetarStale) " (STALE)" else ""}"
        else "$min мин назад${if (summary.isMetarStale) " (УСТАРЕЛ)" else ""}"
      } ?: (if (en) "no data" else "нет данных")
      val spreadText = summary.tempDewSpreadC?.let { "$it°C" } ?: "--"
      val gustText = summary.gustSpreadKt?.let { "+$it kt" } ?: (if (en) "none" else "нет")
      val limitDisp = UnitConverter.convertWindFromKnots(st.alertConfig.maxCrosswindKt.toDouble(), st.windUnit)
      val elevDisp = UnitConverter.formatElevation(st.station.elevationMeters, st.cloudAltitudeUnit).let {
        if (en) it.replace(" м", " m") else it
      }
      briefingArea.text = if (en) {
        buildString {
          appendLine("Station: ${st.station.icao} (${st.station.name}) · Elevation: $elevDisp")
          appendLine("Flight Category: ${summary.flightCategory.code} · METAR Age: $ageText")
          appendLine("Recommended RWY: $bestText")
          appendLine(String.format(Locale.US, "Aircraft / Crosswind Limit: %s (≤ %.0f %s)", st.alertConfig.resolvedAircraftName(), limitDisp, wLabel))
          appendLine("T−Td Spread: $spreadText · Gust Factor: $gustText")
          if (summary.hazards.isEmpty()) {
            append("METAR Hazards: none identified")
          } else {
            append("Hazards: ${summary.hazards.joinToString("; ")}")
          }
        }
      } else {
        buildString {
          appendLine("Станция: ${st.station.icao} (${st.station.name}) · Превышение: $elevDisp")
          appendLine("Категория полётов: ${summary.flightCategory.code} · Возраст METAR: $ageText")
          appendLine("Рекомендуемая ВПП: $bestText")
          appendLine(String.format(Locale.US, "ВС / Лимит бок. ветра: %s (≤ %.0f %s)", st.alertConfig.resolvedAircraftName(), limitDisp, wLabel))
          appendLine("T−Td спред: $spreadText · Порывистость: $gustText")
          if (summary.hazards.isEmpty()) {
            append("Опасные факторы по METAR: не выявлено")
          } else {
            append("Опасные факторы: ${summary.hazards.joinToString("; ")}")
          }
        }
      }

      refreshSigmetBtn.isEnabled = !st.isLoadingSigmets
      refreshSigmetBtn.text = if (st.isLoadingSigmets) (if (en) "Loading…" else "Загрузка…") else (if (en) "↻ Refresh SIGMET" else "↻ Обновить SIGMET")
      sigmetHeaderLbl.text = "${if (en) "Active SIGMET / AIRSIGMET" else "Активные SIGMET / AIRSIGMET"} (${st.activeSigmets.size})"

      sigmetListPanel.removeAll()
      if (st.activeSigmets.isEmpty()) {
        sigmetListPanel.add(
          JLabel(
            if (st.isLoadingSigmets) {
              if (en) "Fetching active SIGMETs from aviationweather.gov…" else "Запрос активных SIGMET с aviationweather.gov…"
            } else {
              if (en) "No active SIGMETs detected near ${st.station.icao}." else "Активных SIGMET рядом с ${st.station.icao} не обнаружено."
            },
          ),
        )
      } else {
        st.activeSigmets.forEach { s ->
          val card = JPanel(BorderLayout(6, 4)).apply {
            putClientProperty("preserveBackground", true)
            background = pal.secondaryFieldBackground
            border = BorderFactory.createCompoundBorder(
              BorderFactory.createLineBorder(if (s.hazard.isSevere) Color(0xC6, 0x28, 0x28) else pal.metarAmber, 1),
              BorderFactory.createEmptyBorder(6, 8, 6, 8),
            )
            maximumSize = Dimension(Int.MAX_VALUE, 120)
          }
          val distPart = s.distanceKm?.let { " · ~$it ${if (en) "km" else "км"}" }.orEmpty()
          val typeTag = if (s.isAirmet) "AIRSIGMET" else "SIGMET"
          val hazardLbl = if (en) s.hazard.code else s.hazard.label
          val hdr = JLabel("[$typeTag · $hazardLbl] ${s.icaoId} ${s.firName}$distPart · ${s.altitudeRangeLabel(st.pressureUnit)}").apply {
            font = Font("Segoe UI", Font.BOLD, 12)
          }
          val body = JLabel().apply {
            font = Font("Consolas", Font.PLAIN, 11)
            putClientProperty("htmlBody", "${s.validFromUtc}–${s.validToUtc} (${s.qualifier})<br/>${s.rawText}")
          }
          card.add(hdr, BorderLayout.NORTH)
          card.add(body, BorderLayout.CENTER)
          sigmetListPanel.add(card)
          sigmetListPanel.add(Box.createVerticalStrut(6))
        }
      }
      sigmetListPanel.revalidate()
      sigmetListPanel.repaint()
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    }

    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    val sigmetTopRow = JPanel(BorderLayout(8, 4)).apply {
      border = BorderFactory.createEmptyBorder(4, 10, 4, 10)
      add(sigmetHeaderLbl, BorderLayout.WEST)
      add(refreshSigmetBtn, BorderLayout.EAST)
    }
    val topContainer = JPanel(BorderLayout(4, 4)).apply {
      add(JScrollPane(briefingArea).apply {
        preferredSize = Dimension(740, 148)
        border = BorderFactory.createTitledBorder(if (initEn) "Dispatcher Operational Briefing" else "Оперативный брифинг диспетчера")
      }, BorderLayout.CENTER)
      add(sigmetTopRow, BorderLayout.SOUTH)
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(topContainer, BorderLayout.NORTH)
    dialog.contentPane.add(JScrollPane(sigmetListPanel), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (initEn) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, controller.state.palette)
    dialog.isVisible = true
  }

  fun showAbbreviationsDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val en = st.appLanguage == AppLanguage.EN
    val dialog = JDialog(
      owner,
      if (en) "METAR / TAF Abbreviations Glossary · Aviation Meteorology"
      else "Справочник сокращений METAR / TAF · Авиационная метеорология",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(900, 620)
    dialog.setLocationRelativeTo(owner)

    val searchField = JTextField(24)
    val categoryCombo = JComboBox(GlossaryCategory.entries.map { it.localizedTitle(en) }.toTypedArray())
    val countLabel = JLabel().apply { font = Font("Consolas", Font.BOLD, 12) }

    val tableModel = object : DefaultTableModel(
      if (en) arrayOf("Code", "Category", "Term", "Explanation & Example")
      else arrayOf("Код", "Категория", "Термин", "Пояснение и пример"),
      0,
    ) {
      override fun isCellEditable(row: Int, column: Int): Boolean = false
    }
    var currentRows = emptyList<com.example.domain.WeatherAbbreviationEntry>()

    val table = JTable(tableModel).apply {
      rowHeight = 44
      font = Font("Segoe UI", Font.PLAIN, 12)
      tableHeader.font = Font("Segoe UI", Font.BOLD, 12)
      columnModel.getColumn(0).preferredWidth = 85
      columnModel.getColumn(1).preferredWidth = 135
      columnModel.getColumn(2).preferredWidth = 175
      columnModel.getColumn(3).preferredWidth = 460
      setDefaultRenderer(
        Any::class.java,
        object : DefaultTableCellRenderer() {
          override fun getTableCellRendererComponent(
            t: JTable,
            value: Any?,
            isSelected: Boolean,
            hasFocus: Boolean,
            row: Int,
            column: Int,
          ): Component {
            val comp = super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column)
            val curPal = controller.state.palette
            val entry = currentRows.getOrNull(row)
            if (!isSelected) {
              background = if (entry?.isHazardous == true) Color(217, 119, 6, 36) else curPal.fieldBackground
              foreground = when {
                column == 0 && entry?.isHazardous == true -> curPal.tailwindNegative
                column == 0 -> curPal.metarAmber
                else -> curPal.textPrimary
              }
            }
            if (column == 0) {
              font = Font("Consolas", Font.BOLD, 13)
            } else {
              font = Font("Segoe UI", Font.PLAIN, 12)
            }
            return comp
          }
        },
      )
    }

    fun reloadGlossary() {
      val curEn = controller.state.appLanguage == AppLanguage.EN
      val cat = GlossaryCategory.entries.getOrElse(categoryCombo.selectedIndex) { GlossaryCategory.ALL }
      currentRows = AviationWeatherGlossary.filter(searchField.text, cat)
      countLabel.text = "${if (curEn) "Found" else "Найдено"}: ${currentRows.size}"
      tableModel.rowCount = 0
      currentRows.forEach { item ->
        val hazardTag = if (item.isHazardous) (if (curEn) " [HAZARD]" else " [ОПАСНО]") else ""
        val details = buildString {
          append(item.localizedDescription(curEn))
          if (item.example.isNotBlank()) {
            append(" | ${if (curEn) "Ex." else "Пример"}: ${item.example}")
          }
        }
        tableModel.addRow(
          arrayOf(
            item.code,
            item.category.localizedTitle(curEn) + hazardTag,
            item.localizedTitle(curEn),
            details,
          ),
        )
      }
      table.repaint()
    }

    searchField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = reloadGlossary()
      override fun removeUpdate(e: DocumentEvent?) = reloadGlossary()
      override fun changedUpdate(e: DocumentEvent?) = reloadGlossary()
    })
    categoryCombo.addActionListener { reloadGlossary() }

    val topFilterBar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 6)).apply {
      add(JLabel(if (en) "Search (code / term):" else "Поиск (код / явление):"))
      add(searchField)
      add(JLabel(if (en) "Section:" else "Раздел:"))
      add(categoryCombo)
      add(countLabel)
    }

    reloadGlossary()

    val listener: (DesktopUiState) -> Unit = { nextState ->
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, nextState.palette)
      table.repaint()
    }
    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(topFilterBar, BorderLayout.NORTH)
    dialog.contentPane.add(JScrollPane(table), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(if (en) "Reset Filter" else "Сбросить фильтр").apply {
          addActionListener {
            searchField.text = ""
            categoryCombo.selectedIndex = 0
            reloadGlossary()
          }
        })
        add(JButton(if (en) "Close" else "Закрыть").apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  private fun buildTableRows(
    station: AirportStation,
    weather: DecodedWeather,
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
    visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
    isEnglish: Boolean = false,
  ): List<Array<String>> {
    val w = weather.wind
    val wLabel = windLabel(windUnit, isEnglish)
    val dirStr = when {
      w.isCalm -> if (isEnglish) "Calm" else "Штиль"
      w.isVariable -> if (isEnglish) "Variable (VRB)" else "Переменный (VRB)"
      w.directionDeg != null -> String.format(Locale.US, "%03d°", w.directionDeg)
      else -> "--"
    }
    val spd = UnitConverter.formatWindSpeedValue(w.speedKt, windUnit)
    val gust = w.gustKt?.let {
      " ${if (isEnglish) "gusts" else "порывы"} ${UnitConverter.formatWindSpeedValue(it, windUnit)} $wLabel"
    }.orEmpty()
    val (visVal, visUnit) = UnitConverter.formatVisibility(weather.visibilityMeters, weather.isCavok, visibilityUnit)
    val visUnitDisp = if (isEnglish && visUnit == "м") "m" else visUnit
    val visText = if (weather.isCavok) {
      if (visibilityUnit == VisibilityUnit.METERS) {
        if (isEnglish) "CAVOK (> 10 km)" else "CAVOK (> 10 км)"
      } else {
        "CAVOK (≥ 6 SM)"
      }
    } else if (visVal == "----") {
      "--"
    } else {
      "$visVal $visUnitDisp"
    }
    val cloudText = if (weather.clouds.isEmpty()) {
      if (weather.isCavok) (if (isEnglish) "None sig." else "Нет значимой") else "--"
    } else {
      weather.clouds.joinToString(", ") { c ->
        if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
          "${c.cover} ${UnitConverter.feetToMeters(c.baseFeet)} ${if (isEnglish) "m" else "м"}"
        } else {
          "${c.cover} ${c.baseFeet} ft"
        }
      }
    }
    val (ceilVal, ceilUnit) = UnitConverter.formatCeilingValueAndUnit(
      weather.ceilingMeters,
      weather.ceilingFeet,
      weather.isCavok,
      cloudAltitudeUnit,
    )
    val ceilUnitDisp = if (isEnglish && ceilUnit == "м") "m" else ceilUnit
    val elevText = UnitConverter.formatElevation(station.elevationMeters, cloudAltitudeUnit).let {
      if (isEnglish) it.replace(" м", " m") else it
    }
    val qnhPrimary = when (pressureUnit) {
      PressureUnit.HPA -> weather.qnhHpa?.let { "$it ${if (isEnglish) "hPa" else "гПа"}" } ?: "--"
      PressureUnit.INHG -> weather.qnhInHg?.let {
        if (isEnglish) String.format(Locale.US, "%.2f inHg", it) else String.format(Locale.forLanguageTag("ru-RU"), "%.2f дм", it)
      } ?: "--"
    }
    val qfeText = weather.qfeMmHg?.let {
      if (isEnglish) "$it mmHg (${weather.qfeHpa ?: "--"} hPa)" else "$it мм рт.ст. (${weather.qfeHpa ?: "--"} гПа)"
    } ?: "--"
    val tempText = weather.temperatureC?.let { "$it°C" } ?: "--"
    val dewText = weather.dewPointC?.let { "$it°C" } ?: "--"

    return if (isEnglish) {
      listOf(
        arrayOf("Time (UTC / Local)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Wind", "$dirStr, $spd $wLabel$gust", if (w.variableFromDeg != null) "${w.variableFromDeg}°..${w.variableToDeg}°" else "", ""),
        arrayOf("Visibility", visText, weather.weatherPhenomena, ""),
        arrayOf("Clouds / Ceiling", cloudText, "Ceiling: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Temp / Dew Point", "$tempText / $dewText", "Elevation: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Sun (Rise / Set)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
      )
    } else {
      listOf(
        arrayOf("Время (UTC / Мест.)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Ветер", "$dirStr, $spd $wLabel$gust", if (w.variableFromDeg != null) "${w.variableFromDeg}°..${w.variableToDeg}°" else "", ""),
        arrayOf("Видимость", visText, weather.weatherPhenomena, ""),
        arrayOf("Облачность / ВНГО", cloudText, "ВНГО: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Температура / Роса", "$tempText / $dewText", "Превышение: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Солнце (Восх. / Зак.)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
      )
    }
  }
}
