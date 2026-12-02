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
import com.example.domain.LocalizationManager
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

  private fun tr(lang: AppLanguage, ru: String, en: String, tk: String): String =
    LocalizationManager.pick(lang, ru, en, tk)

  private fun windLabel(unit: WindSpeedUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun pressureLabel(unit: PressureUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun cloudLabel(unit: CloudAltitudeUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun visUnitLabel(unit: VisibilityUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun autoRefreshLabel(interval: AutoRefreshInterval, lang: AppLanguage): String = when (lang) {
    AppLanguage.RU -> interval.label
    AppLanguage.EN -> when (interval) {
      AutoRefreshInterval.ONE_MIN -> "Every 60 sec (1 min)"
      AutoRefreshInterval.FIVE_MIN -> "Every 5 min"
      AutoRefreshInterval.FIFTEEN_MIN -> "Every 15 min"
      AutoRefreshInterval.THIRTY_MIN -> "Every 30 min"
    }
    AppLanguage.TK -> when (interval) {
      AutoRefreshInterval.ONE_MIN -> "Her 60 sek (1 min)"
      AutoRefreshInterval.FIVE_MIN -> "Her 5 min"
      AutoRefreshInterval.FIFTEEN_MIN -> "Her 15 min"
      AutoRefreshInterval.THIRTY_MIN -> "Her 30 min"
    }
  }

  fun showStationAndServerDialog(
    owner: Frame,
    controller: DesktopController,
    initialTab: Int = 0,
  ) {
    val state = controller.state
    val palette = state.palette
    val lang = state.appLanguage
    val dialog = JDialog(
      owner,
      tr(
        lang,
        "Станция, METAR, Сервер, Прокси и Автообновление",
        "Station, METAR, Server, Proxy & Auto-Refresh",
        "Stansiýa, METAR, Serwer, Proksi we Awtotäzeleme",
      ),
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
      val applyIcaoBtn = JButton(tr(lang, "Открыть ICAO", "Open ICAO", "ICAO aç")).apply {
        addActionListener {
          val code = icaoField.text.trim().uppercase()
          if (code.length == 4) {
            controller.selectStation(code)
            dialog.dispose()
          }
        }
      }
      val addFavBtn = JButton(tr(lang, "★ В избранное", "★ Favorite", "★ Saýlananlara")).apply {
        addActionListener {
          val code = icaoField.text.trim().uppercase()
          if (code.length == 4) {
            controller.addFavorite(code, selectAfterAdd = true)
            dialog.dispose()
          }
        }
      }
      add(JLabel(tr(lang, "Код ICAO:", "ICAO Code:", "ICAO kody:")))
      add(icaoField)
      add(applyIcaoBtn)
      add(addFavBtn)
    }

    val coordRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
      background = palette.panelSurface
      val latField = JTextField(String.format(Locale.US, "%.4f", state.station.latitude), 9)
      val lonField = JTextField(String.format(Locale.US, "%.4f", state.station.longitude), 9)
      val fetchCoordBtn = JButton(
        tr(lang, "Загрузить по координатам", "Fetch by Coords", "Koordinat boýunça ýükle"),
      ).apply {
        addActionListener {
          val lat = latField.text.trim().replace(',', '.').toDoubleOrNull()
          val lon = lonField.text.trim().replace(',', '.').toDoubleOrNull()
          if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            JOptionPane.showMessageDialog(
              dialog,
              tr(
                lang,
                "Введите корректные координаты: широта -90..90, долгота -180..180",
                "Enter valid coordinates: latitude -90..90, longitude -180..180",
                "Dogry koordinatlary giriziň: giňlik -90..90, uzynlyk -180..180",
              ),
              tr(lang, "Ошибка координат", "Coordinate Error", "Koordinat ýalňyşy"),
              JOptionPane.WARNING_MESSAGE,
            )
          } else {
            controller.fetchWeatherByCoordinates(lat, lon)
            dialog.dispose()
          }
        }
      }
      add(JLabel(tr(lang, "Широта:", "Lat:", "Giňlik:")))
      add(latField)
      add(JLabel(tr(lang, "Долгота:", "Lon:", "Uzynlyk:")))
      add(lonField)
      add(fetchCoordBtn)
    }

    val presetsPanel = JPanel(GridLayout(0, 2, 6, 6)).apply {
      background = palette.panelSurface
      AirportCatalog.presets.forEach { preset ->
        val isCurrent = preset.icao == state.station.icao
        val isFav = preset.icao in state.favoriteIcaos
        val btn = JButton(
          "${if (isFav) "★ " else ""}${preset.icao} — ${preset.localizedCity(lang)} (${preset.name})",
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
          toolTipText = tr(lang, "Удалить профиль", "Delete preset", "Profili poz")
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
      tr(
        lang,
        "Сохранить ВПП (${state.station.icao} ${activePair.primaryDesignator}/${activePair.reciprocalDesignator})",
        "Save RWY (${state.station.icao} ${activePair.primaryDesignator}/${activePair.reciprocalDesignator})",
        "UGZ ýatda sakla (${state.station.icao} ${activePair.primaryDesignator}/${activePair.reciprocalDesignator})",
      ),
    ).apply {
      addActionListener {
        controller.saveCurrentSetup(presetNameField.text.trim().takeIf { it.isNotBlank() })
        dialog.dispose()
        showStationAndServerDialog(owner, controller, initialTab = 0)
      }
    }

    val savePresetRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
      background = palette.panelSurface
      add(JLabel(tr(lang, "Название профиля:", "Preset Name:", "Profiliň ady:")))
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
    tabs.addTab(tr(lang, "Станции / Коорд.", "Stations / Coords", "Stansiýalar / Koord."), stationPanel)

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
      add(JLabel(tr(lang, "Сырой METAR:", "Raw METAR:", "Çig METAR:")))
      add(Box.createVerticalStrut(4))
      add(JScrollPane(metarArea))
      add(Box.createVerticalStrut(10))
      add(JLabel(tr(lang, "Сырой TAF:", "Raw TAF:", "Çig TAF:")))
      add(Box.createVerticalStrut(4))
      add(JScrollPane(tafArea))
    }
    val applyMetarBtn = JButton(tr(lang, "Применить METAR / TAF", "Apply METAR / TAF", "METAR / TAF ulan")).apply {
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
    val modeCombo = JComboBox(DataSourceMode.entries.map { it.localizedDisplayName(lang) }.toTypedArray()).apply {
      selectedIndex = cfg.resolvedMode().ordinal
    }
    val autoAuthStatusLabel = JLabel(
      tr(
        lang,
        "Ведомственный метеосервер · Авто-вход: активен (реквизиты скрыты)",
        "Departmental Meteo Server · Auto-Login: Active (credentials protected)",
        "Wedomstwo meteo serweri · Awto-giriş: işjeň (maglumatlar goralan)",
      ),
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
      tr(lang, "Автообновление табло включено", "Board auto-refresh enabled", "Tablony awtotäzeleme açyk"),
      state.autoRefreshEnabled,
    ).apply {
      isOpaque = false
    }
    val intervalCombo = JComboBox(AutoRefreshInterval.entries.map { autoRefreshLabel(it, lang) }.toTypedArray()).apply {
      selectedIndex = AutoRefreshInterval.entries.indexOf(
        AutoRefreshInterval.fromMinutes(state.autoRefreshIntervalMinutes),
      ).coerceAtLeast(0)
    }

    // Corporate / Workplace Proxy settings
    val proxyModeCombo = JComboBox(ProxyMode.entries.map { it.localizedLabel(lang) }.toTypedArray()).apply {
      selectedIndex = cfg.proxyMode.ordinal
    }
    val proxyHostField = JTextField(cfg.proxyHost, 16).apply {
      toolTipText = tr(
        lang,
        "Адрес прокси (напр. proxy.company.local)",
        "Proxy hostname or IP (e.g. proxy.company.local)",
        "Proksi salgysy (mysal: proxy.company.local)",
      )
    }
    val proxyPortSpinner = JSpinner(SpinnerNumberModel(cfg.proxyPort.coerceIn(1, 65535), 1, 65535, 1)).apply {
      editor = JSpinner.NumberEditor(this, "#")
    }
    val proxyUserField = JTextField(cfg.proxyUsername, 11)
    val proxyPassField = JPasswordField(cfg.proxyPassword, 11)
    val proxyBypassLocalCheck = JCheckBox(
      tr(
        lang,
        "Напрямую для локальных/внутр. IP (10.x, 192.168.x, 127.0.0.1)",
        "Bypass proxy for local/internal IP (10.x, 192.168.x, 127.0.0.1)",
        "Ýerli/içerki IP üçin göni birikme (10.x, 192.168.x, 127.0.0.1)",
      ),
      cfg.proxyBypassLocalIp,
    ).apply {
      isOpaque = false
    }
    val proxyBypassWdrCheck = JCheckBox(
      tr(
        lang,
        "Напрямую к ведомственному серверу WDR (в обход прокси)",
        "Bypass proxy for departmental WDR server (connect direct)",
        "WDR wedomstwo serwerine proksisiz göni birikme",
      ),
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
      add(JLabel(tr(lang, "Хост прокси:", "Proxy Host:", "Proksi hosty:")), pgbc)
      pgbc.gridx = 1; pgbc.weightx = 1.0
      add(proxyHostField, pgbc)
      pgbc.gridx = 2; pgbc.weightx = 0.0
      add(JLabel(tr(lang, "Порт:", "Port:", "Port:")), pgbc)
      pgbc.gridx = 3; pgbc.weightx = 0.3
      add(proxyPortSpinner, pgbc)

      pgbc.gridx = 0; pgbc.gridy = 1; pgbc.weightx = 0.0
      add(JLabel(tr(lang, "Логин (опц.):", "Proxy User (opt.):", "Ulanyjy (hökmany däl):")), pgbc)
      pgbc.gridx = 1; pgbc.weightx = 1.0
      add(proxyUserField, pgbc)
      pgbc.gridx = 2; pgbc.weightx = 0.0
      add(JLabel(tr(lang, "Пароль:", "Password:", "Parol:")), pgbc)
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
      text = tr(
        lang,
        "Определённый маршрут ОС: ${osSnap.primaryDisplaySummary()}\nПоддерживается прокси Windows (реестр/PAC/WinHTTP) + обход для WDR и всех 7 аэропортов.",
        "Detected OS route: ${osSnap.primaryDisplaySummary()}\nSupports Windows Registry/PAC/WinHTTP proxy and direct bypass for WDR + all 7 airports.",
        "Tapylan OS ugry: ${osSnap.primaryDisplaySummary()}\nWindows proksi (reýestr/PAC/WinHTTP) + WDR we 7 aeroport üçin göni aýlanyp geçmek goldanýar.",
      )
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
    serverPanel.add(JLabel(tr(lang, "Режим источника:", "Source Mode:", "Çeşme tertibi:")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(modeCombo, gbc)

    gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0
    serverPanel.add(JLabel(tr(lang, "Авторизация:", "Authentication:", "Awtorizasiýa:")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(autoAuthStatusLabel, gbc)

    gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0
    serverPanel.add(JLabel(tr(lang, "Автообновление:", "Auto-Refresh:", "Awtotäzeleme:")), gbc)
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
    serverPanel.add(JLabel(tr(lang, "Интернет-сайты:", "Internet Feeds:", "Internet çeşmeleri:")), gbc)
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
    serverPanel.add(JLabel(tr(lang, "Прокси-сервер:", "Corporate Proxy:", "Korporatiw proksi:")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    serverPanel.add(
      JPanel(BorderLayout(6, 0)).apply {
        isOpaque = false
        add(proxyModeCombo, BorderLayout.CENTER)
        val detectProxyBtn = JButton(
          tr(lang, "Определить прокси ОС", "Detect Windows Proxy", "Windows proksini tap"),
        ).apply {
          font = Font("Segoe UI", Font.PLAIN, 11)
          addActionListener {
            val snap = WindowsSystemProxyResolver.detectSnapshot(forceRefresh = true)
            val detectedHost = snap.httpsProxyHost ?: snap.httpProxyHost ?: snap.socksProxyHost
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
              diagnosticArea.text = tr(
                lang,
                "Обнаружен прокси: ${snap.primaryDisplaySummary()}\nВыбран «Системный прокси (ОС)» + прямой доступ к WDR.",
                "Detected: ${snap.primaryDisplaySummary()}\nSwitched to System Proxy (OS) with direct WDR bypass.",
                "Proksi tapyldy: ${snap.primaryDisplaySummary()}\n«Ulgam proksisi (OS)» we WDR-a göni giriş saýlandy.",
              )
            } else {
              proxyModeCombo.selectedIndex = ProxyMode.SYSTEM.ordinal
              updateProxyFieldVisibility()
              diagnosticArea.foreground = palette.metarAmber
              diagnosticArea.text = tr(
                lang,
                "Статус Windows: ${snap.primaryDisplaySummary()}",
                "Windows status: ${snap.primaryDisplaySummary()}",
                "Windows ýagdaýy: ${snap.primaryDisplaySummary()}",
              )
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
      val testAllBtnLabel = tr(
        lang,
        "Тест: Интернет + Сервер (${state.station.icao})",
        "Test Internet + Server (${state.station.icao})",
        "Synag: Internet + Serwer (${state.station.icao})",
      )
      val testAllBtn = JButton(testAllBtnLabel)
      testAllBtn.addActionListener {
        testAllBtn.isEnabled = false
        testAllBtn.text = tr(
          lang,
          "Проверка (${state.station.icao})…",
          "Testing (${state.station.icao})…",
          "Barlanýar (${state.station.icao})…",
        )
        diagnosticArea.foreground = palette.textSecondary
        diagnosticArea.text = tr(
          lang,
          "Проверка прокси Windows, интернет-сайтов и ведомственного сервера WDR…",
          "Checking Windows proxy, public Internet feeds and departmental WDR server…",
          "Windows proksisi, Internet çeşmeleri we WDR wedomstwo serweri barlanýar…",
        )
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
          testAllBtn.text = testAllBtnLabel
        }
      }
      val resetBtn = JButton(tr(lang, "Авто по умолч.", "Auto Default", "Awto başlangyç")).apply {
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
      val saveBtn = JButton(tr(lang, "Сохранить и обновить", "Save & Refresh", "Ýatda sakla we täzele")).apply {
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

    tabs.addTab(
      tr(lang, "Сервер и Прокси", "Server & Proxy", "Serwer we Proksi"),
      JScrollPane(serverPanel).apply { border = null },
    )

    // Tab 4: About / Author Attribution
    val aboutPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(14, 14, 14, 14)
    }
    val aboutInfo = JTextArea(
      buildString {
        appendLine("${AuthorBrand.APP_TITLE} v${AuthorBrand.APP_VERSION} (${AuthorBrand.SUBTITLE})")
        appendLine()
        appendLine(
          tr(
            lang,
            "Автор / Разработчик: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})",
            "Author / Developer: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})",
            "Awtor / Işläp düzüji: ${AuthorBrand.AUTHOR_NAME} (${AuthorBrand.AUTHOR_HANDLE})",
          ),
        )
        appendLine("Email: ${AuthorBrand.AUTHOR_EMAIL}")
        appendLine("GitHub: ${AuthorBrand.AUTHOR_URL}")
        appendLine(
          tr(
            lang,
            "Копирайт: ${AuthorBrand.COPYRIGHT_LINE}",
            "Copyright: ${AuthorBrand.COPYRIGHT_LINE}",
            "Awtorlyk hukugy: ${AuthorBrand.COPYRIGHT_LINE}",
          ),
        )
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
    tabs.addTab(tr(lang, "Автор", "About", "Awtor barada"), aboutPanel)

    tabs.selectedIndex = initialTab.coerceIn(0, 3)

    dialog.contentPane.layout = BorderLayout()
    dialog.contentPane.add(tabs, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val initLang = controller.state.appLanguage
    val dialog = JDialog(
      owner,
      tr(
        initLang,
        "Таблица METAR, пороги тревоги и Роза ветров",
        "METAR Table, Alert Thresholds & Wind Rose",
        "METAR tablisasy, howp çäkleri we Şemal güli",
      ),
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
    val addFavBtn = JButton(tr(initLang, "+ Добавить", "+ Add", "+ Goş")).apply {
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
    val decoderBtn = JButton(tr(initLang, "Декодер", "Decoder", "Dekoder")).apply {
      addActionListener { showDecoderDialog(owner, controller) }
    }
    val thresholdsBtn = JButton(tr(initLang, "Пороги", "Thresholds", "Çäkler")).apply {
      addActionListener { showAlertsDialog(owner, controller) }
    }
    val copyBtn = JButton(tr(initLang, "Копировать", "Copy", "Göçür")).apply {
      addActionListener {
        val sel = StringSelection(controller.state.weather.rawMetar)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
      }
    }
    val editBtn = JButton(tr(initLang, "Изменить METAR", "Edit METAR", "METAR üýtget")).apply {
      addActionListener {
        showStationAndServerDialog(owner, controller, initialTab = 1)
      }
    }
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap")).apply {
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
      border = BorderFactory.createTitledBorder(tr(initLang, "Мои аэропорты", "My Airports", "Aerodromlarym"))
    }
    val topStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      add(headerBar)
      add(favScroll)
    }

    val windRosePanel = WindRoseDetailPanel(onToggleUnit = { controller.toggleWindUnit() })
    fun tableColumnsFor(lang: AppLanguage): Array<String> = when (lang) {
      AppLanguage.RU -> arrayOf("Параметр", "Значение", "Детали", "Код")
      AppLanguage.EN -> arrayOf("Parameter", "Value", "Details", "Code")
      AppLanguage.TK -> arrayOf("Görkeziji", "Bahasy", "Jikme-jik", "Kod")
    }
    val tableModel = object : DefaultTableModel(tableColumnsFor(initLang), 0) {
      override fun isCellEditable(row: Int, column: Int): Boolean = false
    }
    var lastTableLang: AppLanguage? = initLang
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
            val isRowAlert = (row == 1 && windBreached) || (row == 2 && visBreached)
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
      val lang = st.appLanguage
      dialog.title = tr(
        lang,
        "Таблица METAR, пороги тревоги и Роза ветров",
        "METAR Table, Alert Thresholds & Wind Rose",
        "METAR tablisasy, howp çäkleri we Şemal güli",
      )
      root.background = pal.bezelSurface
      titleLabel.text = "${tr(lang, "Таблица METAR", "METAR Table", "METAR tablisasy")} · ${st.station.icao} (${st.station.name})"
      windToggleBtn.text = "${tr(lang, "Ветер", "Wind", "Şemal")}: ${windLabel(st.windUnit, lang)}"
      pressureToggleBtn.text = "${tr(lang, "Давление", "Pressure", "Basyş")}: ${pressureLabel(st.pressureUnit, lang)}"
      cloudToggleBtn.text = "${tr(lang, "Облака", "Clouds", "Bulutlar")}: ${cloudLabel(st.cloudAltitudeUnit, lang)}"
      visToggleBtn.text = "${tr(lang, "Вид.", "Vis.", "Gör.")}: ${visUnitLabel(st.visibilityUnit, lang)}"
      decoderBtn.text = tr(lang, "Декодер", "Decoder", "Dekoder")
      thresholdsBtn.text = tr(lang, "Пороги", "Thresholds", "Çäkler")
      copyBtn.text = tr(lang, "Копировать", "Copy", "Göçür")
      editBtn.text = tr(lang, "Изменить METAR", "Edit METAR", "METAR üýtget")
      addFavBtn.text = tr(lang, "+ Добавить", "+ Add", "+ Goş")
      closeBtn.text = tr(lang, "Закрыть", "Close", "Ýap")
      favScroll.border = BorderFactory.createTitledBorder(tr(lang, "Мои аэропорты", "My Airports", "Aerodromlarym"))

      if (lastTableLang != lang) {
        lastTableLang = lang
        tableModel.setColumnIdentifiers(tableColumnsFor(lang))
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
          toolTipText = tr(
            lang,
            "Удалить $icao из избранного",
            "Remove $icao from favorites",
            "$icao saýlananlardan aýyr",
          )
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

      windRosePanel.updateData(st.weather.wind, st.windUnit, pal, st.metarFetchSeq, isEnglish = lang == AppLanguage.EN, language = lang)
      tableModel.rowCount = 0
      buildTableRows(
        st.station,
        st.weather,
        st.windUnit,
        st.pressureUnit,
        st.cloudAltitudeUnit,
        st.visibilityUnit,
        language = lang,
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
    val lang = st.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(lang, "Открытый декодер METAR / TAF", "METAR / TAF Decoder", "Açyk METAR / TAF dekoderi")} · ${st.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(820, 600)
    dialog.setLocationRelativeTo(owner)

    val metarRes = MetarTafDecoder.decodeMetar(st.weather.rawMetar, st.station, lang)
    val tafRes = MetarTafDecoder.decodeTaf(st.weather.rawTaf, st.station, lang)

    val tabs = JTabbedPane()

    fun buildDecodedPanel(res: com.example.domain.DecodedMessageResult): JPanel {
      val p = JPanel(BorderLayout(8, 8)).apply {
        border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
        background = pal.panelSurface
      }
      val summaryPrefix = tr(lang, "Сводка", "Summary", "Gysgaça")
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
      val cols = when (lang) {
        AppLanguage.RU -> arrayOf("Код", "Категория", "Значение", "Подробная расшифровка")
        AppLanguage.EN -> arrayOf("Code", "Category", "Value", "Detailed Explanation")
        AppLanguage.TK -> arrayOf("Kod", "Kategoriýa", "Bahasy", "Jikme-jik düşündiriş")
      }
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

    val grpUnit = tr(lang, "групп", "groups", "topar")
    tabs.addTab("METAR (${metarRes.items.size} $grpUnit)", buildDecodedPanel(metarRes))
    tabs.addTab("TAF (${tafRes.items.size} $grpUnit)", buildDecodedPanel(tafRes))

    val copyFullBtn = JButton(tr(lang, "Копировать расшифровку", "Copy Full Decoding", "Doly dekoderi göçür")).apply {
      addActionListener {
        val text = MetarTafDecoder.formatPlainTextReport(st.weather.rawMetar, st.weather.rawTaf, st.station, lang)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
      }
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(tabs, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(copyFullBtn)
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val lang = st.appLanguage
    val dialog = JDialog(
      owner,
      tr(
        lang,
        "Конвертер давления QNH / QFE (hPa ↔ inHg ↔ mmHg)",
        "QNH / QFE Pressure Converter (hPa ↔ inHg ↔ mmHg)",
        "QNH / QFE basyş öwrüjisi (hPa ↔ inHg ↔ mmHg)",
      ),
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

    fun updateDerived(qnhHpa: Double, curLang: AppLanguage = controller.state.appLanguage) {
      val elevM = elevField.text.trim().toIntOrNull() ?: controller.state.station.elevationMeters
      val qfeHpa = UnitConverter.computeQfeFromQnhHpa(qnhHpa, elevM)
      val qfeInHg = UnitConverter.convertHpaToInHg(qfeHpa)
      val qfeMm = UnitConverter.convertHpaToMmHg(qfeHpa.roundToInt())
      val qnhMm = UnitConverter.convertHpaToMmHg(qnhHpa.roundToInt())
      qfeResultLabel.text = when (curLang) {
        AppLanguage.RU -> String.format(Locale.US, "QFE (%d м): %.1f hPa · %.2f inHg · %d мм рт.ст.", elevM, qfeHpa, qfeInHg, qfeMm)
        AppLanguage.EN -> String.format(Locale.US, "QFE (%d m): %.1f hPa · %.2f inHg · %d mmHg", elevM, qfeHpa, qfeInHg, qfeMm)
        AppLanguage.TK -> String.format(Locale.US, "QFE (%d m): %.1f hPa · %.2f inHg · %d mm.s.s.", elevM, qfeHpa, qfeInHg, qfeMm)
      }
      val deltaIsa = qnhHpa - 1013.25
      val sign = if (deltaIsa >= 0) "+" else ""
      isaDiffLabel.text = when (curLang) {
        AppLanguage.RU -> String.format(Locale.US, "QNH: %d мм рт.ст. · Отклонение от ISA (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
        AppLanguage.EN -> String.format(Locale.US, "QNH: %d mmHg · ISA Deviation (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
        AppLanguage.TK -> String.format(Locale.US, "QNH: %d mm.s.s. · ISA gyşarmasy (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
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
    panel.add(JLabel(tr(lang, "QNH (hPa / гПа):", "QNH (hPa):", "QNH (hPa):")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(qnhHpaField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(JButton(tr(lang, "Из METAR", "From METAR", "METAR-dan")).apply {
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
    panel.add(JLabel(tr(lang, "Превышение (м):", "Elevation (m):", "Belentlik (m):")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(elevField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(JButton(tr(lang, "Пересчёт QFE", "Recalc QFE", "QFE hasapla")).apply {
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
        add(JLabel(tr(lang, "Единицы на табло:", "Board units:", "Tablo birlikleri:")))
        add(JButton(tr(lang, "hPa (гПа)", "hPa", "hPa")).apply {
          addActionListener { controller.setPressureUnit(PressureUnit.HPA) }
        })
        add(JButton(tr(lang, "inHg (дюймы)", "inHg", "inHg")).apply {
          addActionListener { controller.setPressureUnit(PressureUnit.INHG) }
        })
      },
      gbc,
    )

    updateDerived(initialQnh, lang)

    val listener: (DesktopUiState) -> Unit = { nextState ->
      if (autoSyncMetar) {
        val nextQnh = nextState.weather.qnhHpa?.toDouble()
        if (nextQnh != null) {
          updating = true
          qnhHpaField.text = String.format(Locale.US, "%.2f", nextQnh)
          qnhInHgField.text = String.format(Locale.US, "%.2f", UnitConverter.convertHpaToInHg(nextQnh))
          updateDerived(nextQnh, nextState.appLanguage)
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
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val lang = st.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(lang, "Калькулятор бокового ветра", "Crosswind Calculator", "Gapdal şemal kalkulýatory")} · ${st.station.icao}",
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
    val unitBtn = JButton(windLabel(st.windUnit, lang))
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
      val curLang = curState.appLanguage
      val wLabel = windLabel(curState.windUnit, curLang)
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
        windData.isCalm -> tr(curLang, "Штиль", "Calm", "Asuda")
        windData.isVariable -> tr(curLang, "VRB (поперечный)", "VRB (variable)", "VRB (üýtgeýän)")
        isTailwind -> tr(curLang, "Попутный (Tailwind): -", "Tailwind: -", "Arka şemal: -")
        else -> tr(curLang, "Встречный (Headwind): +", "Headwind: +", "Garşy şemal: +")
      }
      headwindResultLabel.text = if (windData.isCalm || windData.isVariable) {
        headPrefix
      } else {
        val rwyLbl = tr(curLang, "ВПП", "RWY", "UGZ")
        val windWord = tr(curLang, "ветер", "wind", "şemal")
        String.format(Locale.US, "%s%.1f %s (%s %03d° / %s %03d°)", headPrefix, headVal, wLabel, rwyLbl, rwyHdg, windWord, windDir)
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
        windData.isVariable -> tr(curLang, " (перем.)", " (var.)", " (üýtg.)")
        sinVal > 0.02 -> tr(curLang, " справа", " from right", " sagdan")
        sinVal < -0.02 -> tr(curLang, " слева", " from left", " çepden")
        else -> tr(curLang, " по оси", " on centerline", " ok boýunça")
      }
      val exceeded = curState.alertConfig.isCrosswindExceeded(calc.crosswindKt, null)
      crosswindResultLabel.text = String.format(
        Locale.US,
        "%s%s: %.1f %s",
        tr(curLang, "Боковой (Crosswind)", "Crosswind", "Gapdal şemal"),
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
      val acName = curState.alertConfig.resolvedAircraftName(curLang)
      if (exceeded) {
        limitBannerLabel.text = when (curLang) {
          AppLanguage.RU -> String.format(Locale.US, "⚠ ПРЕВЫШЕНИЕ для %s: лимит %.0f %s", acName, limitDisp, wLabel)
          AppLanguage.EN -> String.format(Locale.US, "⚠ LIMIT EXCEEDED for %s: max %.0f %s", acName, limitDisp, wLabel)
          AppLanguage.TK -> String.format(Locale.US, "⚠ ÇÄK GEÇILDI (%s): iň köp %.0f %s", acName, limitDisp, wLabel)
        }
        limitBannerLabel.foreground = activePal.tailwindNegative
      } else {
        limitBannerLabel.text = when (curLang) {
          AppLanguage.RU -> String.format(Locale.US, "Ограничение %s: %.0f %s — в допуске", acName, limitDisp, wLabel)
          AppLanguage.EN -> String.format(Locale.US, "Limit %s: %.0f %s — within limits", acName, limitDisp, wLabel)
          AppLanguage.TK -> String.format(Locale.US, "%s çägi: %.0f %s — kadaly", acName, limitDisp, wLabel)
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
    panel.add(JLabel(tr(lang, "Курс ВПП (°):", "Runway Heading (°):", "UGZ ugry (°):")), gbc)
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
    panel.add(JLabel(tr(lang, "Направление ветра (°):", "Wind Direction (°):", "Şemal ugry (°):")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    panel.add(windDirField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    panel.add(
      JButton(tr(lang, "Из METAR", "From METAR", "METAR-dan")).apply {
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
    panel.add(JLabel(tr(lang, "Скорость ветра:", "Wind Speed:", "Şemal tizligi:")), gbc)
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
      unitBtn.text = windLabel(nextState.windUnit, nextState.appLanguage)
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
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val initLang = st.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(initLang, "Двойная Роза Ветров ВПП", "Dual Runway Wind Rose", "Iki taraply UGZ Şemal güli")} · ${st.station.icao}",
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
    val runwayLbl = JLabel(tr(initLang, "Полоса ВПП:", "Runway Pair:", "UGZ jübüti:"))
    val toggleWindBtn = JButton(tr(initLang, "Сменить ед. ветра", "Switch Wind Unit", "Şemal birligi")).apply {
      addActionListener { controller.toggleWindUnit() }
    }
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap")).apply {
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
      val lang = stateSnap.appLanguage
      val wLabel = windLabel(stateSnap.windUnit, lang)
      dialog.title = "${tr(lang, "Двойная Роза Ветров ВПП", "Dual Runway Wind Rose", "Iki taraply UGZ Şemal güli")} · ${stateSnap.station.icao}"
      runwayLbl.text = tr(lang, "Полоса ВПП:", "Runway Pair:", "UGZ jübüti:")
      toggleWindBtn.text = "${tr(lang, "Сменить ед. ветра", "Switch Wind Unit", "Şemal birligi")} ($wLabel)"
      closeBtn.text = tr(lang, "Закрыть", "Close", "Ýap")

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
      leftRose.updateData(primary, stateSnap.weather.wind, stateSnap.windUnit, curPal, stateSnap.metarFetchSeq, isEnglish = lang == AppLanguage.EN, language = lang)
      rightRose.updateData(reciprocal, stateSnap.weather.wind, stateSnap.windUnit, curPal, stateSnap.metarFetchSeq, isEnglish = lang == AppLanguage.EN, language = lang)

      val h1 = UnitConverter.convertWindFromKnots(primary.headwindKt, stateSnap.windUnit)
      val c1 = UnitConverter.convertWindFromKnots(primary.crosswindKt, stateSnap.windUnit)
      val h2 = UnitConverter.convertWindFromKnots(reciprocal.headwindKt, stateSnap.windUnit)
      val c2 = UnitConverter.convertWindFromKnots(reciprocal.crosswindKt, stateSnap.windUnit)
      summaryLabel.text = when (lang) {
        AppLanguage.RU -> String.format(
          Locale.US,
          "ВПП %s: Встр %.1f / Бок %.1f %s   |   ВПП %s: Встр %.1f / Бок %.1f %s",
          primary.designator, h1, c1, wLabel,
          reciprocal.designator, h2, c2, wLabel,
        )
        AppLanguage.EN -> String.format(
          Locale.US,
          "RWY %s: HW %.1f / XW %.1f %s   |   RWY %s: HW %.1f / XW %.1f %s",
          primary.designator, h1, c1, wLabel,
          reciprocal.designator, h2, c2, wLabel,
        )
        AppLanguage.TK -> String.format(
          Locale.US,
          "UGZ %s: Gar %.1f / Gap %.1f %s   |   UGZ %s: Gar %.1f / Gap %.1f %s",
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
    val lang = st.appLanguage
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
    val summaryText = WeatherReportFormatter.buildTextSummary(payload, language = lang)
    val baseName = WeatherReportFormatter.suggestedFileBaseName(st.station, st.weather)

    val dialog = JDialog(
      owner,
      "${tr(lang, "Экспорт метеосводки и трендов", "Export Weather Report & Trends", "Meteo hasabaty we trend eksporty")} · ${st.station.icao}",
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

    val saveTxtBtn = JButton(tr(lang, "Сохранить .TXT", "Save .TXT", ".TXT ýatda sakla")).apply {
      addActionListener {
        val chooser = JFileChooser().apply {
          selectedFile = File("$baseName.txt")
          fileFilter = FileNameExtensionFilter(
            tr(lang, "Текстовый файл (*.txt)", "Text file (*.txt)", "Tekst faýly (*.txt)"),
            "txt",
          )
        }
        if (chooser.showSaveDialog(dialog) == JFileChooser.APPROVE_OPTION) {
          val file = chooser.selectedFile.let {
            if (it.name.endsWith(".txt", ignoreCase = true)) it else File("${it.absolutePath}.txt")
          }
          file.writeText(summaryText, StandardCharsets.UTF_8)
          JOptionPane.showMessageDialog(
            dialog,
            tr(
              lang,
              "Сводка сохранена:\n${file.absolutePath}",
              "Summary saved:\n${file.absolutePath}",
              "Hasabat ýatda saklandy:\n${file.absolutePath}",
            ),
          )
        }
      }
    }

    val saveHtmlBtn = JButton(tr(lang, "Сохранить отчёт .HTML", "Save .HTML Report", ".HTML hasabat ýatda sakla")).apply {
      addActionListener {
        val chooser = JFileChooser().apply {
          selectedFile = File("$baseName.html")
          fileFilter = FileNameExtensionFilter(
            tr(lang, "HTML отчёт для печати / PDF (*.html)", "HTML print / PDF report (*.html)", "Çap / PDF üçin HTML hasabat (*.html)"),
            "html",
          )
        }
        if (chooser.showSaveDialog(dialog) == JFileChooser.APPROVE_OPTION) {
          val file = chooser.selectedFile.let {
            if (it.name.endsWith(".html", ignoreCase = true)) it else File("${it.absolutePath}.html")
          }
          val html = WeatherReportFormatter.buildPrintableHtml(payload, language = lang)
          file.writeText(html, StandardCharsets.UTF_8)
          JOptionPane.showMessageDialog(
            dialog,
            tr(
              lang,
              "HTML-отчёт сохранён:\n${file.absolutePath}",
              "HTML report saved:\n${file.absolutePath}",
              "HTML hasabat ýatda saklandy:\n${file.absolutePath}",
            ),
          )
        }
      }
    }

    val copyBtn = JButton(tr(lang, "Копировать текст", "Copy Text", "Teksti göçür")).apply {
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
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val lang = controller.state.appLanguage
    val dialog = JDialog(owner, tr(lang, "Журнал событий (Лог)", "Event Log", "Wakalar žurnaly (Log)"), true)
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
        add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val lang = state.appLanguage
    val dialog = JDialog(
      owner,
      tr(
        lang,
        "Оповещения, ВС (боковой ветер), таблица и минимумы VFR",
        "Weather Alerts, Aircraft Crosswind Limits, Table & VFR Minimums",
        "Howa duýduryşlary, Uçar (gapdal şemal), tablisa we VFR minimumlary",
      ),
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(780, 620)
    dialog.setLocationRelativeTo(owner)

    val cfg = state.alertConfig
    val enabledCheck = JCheckBox(
      "${tr(lang, "Включить оповещения", "Enable alerts", "Duýduryşlary aç")} (${state.favoriteIcaos.joinToString(", ")})",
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
      if (lang == AppLanguage.RU) arrayOf("< 1500 м / 500 ft", "< 3000 м / 1000 ft", "< 5000 м / 1500 ft")
      else arrayOf("< 1500 m / 500 ft", "< 3000 m / 1000 ft", "< 5000 m / 1500 ft"),
    ).apply {
      selectedIndex = when (cfg.visibilityThresholdMeters) {
        1500 -> 0
        5000 -> 2
        else -> 1
      }
    }

    val crosswindWarnCheck = JCheckBox(
      tr(
        lang,
        "Предупреждать о превышении бок. ветра",
        "Warn on crosswind limit exceeded",
        "Gapdal şemal çäginden geçilende duýdur",
      ),
      cfg.crosswindWarningEnabled,
    )
    val aircraftPresets = AircraftTypePreset.entries
    val aircraftCombo = JComboBox(
      aircraftPresets.map { "${it.localizedDisplayName(lang)} (${it.defaultMaxCrosswindKt} kt)" }.toTypedArray(),
    ).apply {
      selectedIndex = aircraftPresets.indexOfFirst { it.id == cfg.aircraftTypeId }.coerceAtLeast(0)
    }
    val maxCrosswindSpinner = JSpinner(SpinnerNumberModel(cfg.maxCrosswindKt.coerceIn(5, 60), 5, 60, 1))
    val customAircraftField = JTextField(cfg.customAircraftName, 14)

    val tableAlertCheck = JCheckBox(
      tr(lang, "Подсветка в таблице METAR", "Highlight in METAR Table", "METAR tablisasynda reňkli duýduryş"),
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
      if (lang == AppLanguage.RU) arrayOf("≤ 1500 м", "≤ 3000 м", "≤ 5000 м")
      else arrayOf("≤ 1500 m", "≤ 3000 m", "≤ 5000 m"),
    ).apply {
      selectedIndex = when (cfg.tableVisibilityAlertMeters) {
        1500 -> 0
        5000 -> 2
        else -> 1
      }
    }

    val vfrCheck = JCheckBox(
      tr(lang, "Оповещения VFR (ПВП минимумы)", "VFR Alerts (Minimums)", "VFR duýduryşlary (Minimumlar)"),
      cfg.vfrAlertsEnabled,
    )
    val vfrVisCombo = JComboBox(
      if (lang == AppLanguage.RU) arrayOf("3000 м", "5000 м", "8000 м")
      else arrayOf("3000 m", "5000 m", "8000 m"),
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
      tr(lang, "Все избранные аэропорты VFR", "All Favorite Airports VFR", "Ähli saýlanan aeroportlar VFR"),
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
          customAircraftName = customAircraftField.text.trim().ifBlank {
            tr(lang, "Мой самолёт", "My Aircraft", "Meniň uçarym")
          },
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
          add(JLabel(tr(lang, "Сдвиг ветра:", "Wind Shift:", "Şemal üýtgemegi:")))
          add(windCombo)
          add(JLabel(tr(lang, "Порог видимости:", "Visibility Threshold:", "Görüş çägi:")))
          add(visCombo)
        },
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(crosswindWarnCheck)
          add(JLabel(tr(lang, "Тип ВС:", "Aircraft:", "Uçar görnüşi:")))
          add(aircraftCombo)
          add(JLabel(tr(lang, "Лимит (kt):", "Limit (kt):", "Çäk (kt):")))
          add(maxCrosswindSpinner)
          add(customAircraftField)
        },
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          add(tableAlertCheck)
          add(JLabel(tr(lang, "Ветер:", "Wind:", "Şemal:")))
          add(tableWindCombo)
          add(JLabel(tr(lang, "Вид.:", "Vis.:", "Gör.:")))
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
          tr(
            lang,
            "Пока нет зафиксированных изменений погоды или нарушений VFR.",
            "No weather change alerts or VFR breaches recorded yet.",
            "Häzirlikçe howa üýtgemegi ýa-da VFR bozulmasy hasaba alynmady.",
          ),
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
        val titleLbl = JLabel("${alert.icao} (${alert.airportName}) · ${alert.severity.localizedLabel(lang)} · ${alert.observationTimeUtc}").apply {
          font = Font("Segoe UI", Font.BOLD, 12)
        }
        val bodyLbl = JLabel().apply {
          font = Font("Segoe UI", Font.PLAIN, 11)
          putClientProperty("htmlBody", "<b>${alert.summary}</b><br/><code>${alert.rawMetar}</code>")
        }
        val openBtn = JButton(tr(lang, "Открыть", "Open", "Aç")).apply {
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
        JButton(tr(lang, "Проверить VFR / Избранные", "Check VFR / Favorites", "VFR / Saýlananlary barla")).apply {
          addActionListener {
            controller.checkVfrMinimumsNow()
            dialog.dispose()
          }
        },
      )
      if (state.weatherAlerts.isNotEmpty()) {
        add(
          JButton(tr(lang, "Очистить", "Clear", "Arassala")).apply {
            addActionListener {
              controller.clearWeatherAlerts()
              dialog.dispose()
            }
          },
        )
        add(
          JButton(tr(lang, "Прочитано", "Mark Read", "Okaldy")).apply {
            addActionListener {
              controller.markAllAlertsRead()
              dialog.dispose()
            }
          },
        )
      }
      add(JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply { addActionListener { dialog.dispose() } })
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
    val initLang = controller.state.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(initLang, "Управление ВПП аэропорта", "Runway Manager", "Aeroport UGZ dolandyryşy")} · ${controller.state.station.icao}",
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
      val curLang = controller.state.appLanguage
      val hdg = hdgField.text.trim().toIntOrNull()
      if (hdg == null || hdg !in 1..360) {
        previewLbl.text = tr(
          curLang,
          "Введите магнитный курс 1–360°",
          "Enter magnetic heading 1–360°",
          "Magnit ugruny giriziň 1–360°",
        )
      } else {
        val pair = AirportRunwaysSerializer.buildRunwayPair(
          primaryDesignatorInput = desigField.text,
          primaryMagneticHeadingDeg = hdg,
          reciprocalDesignatorInput = recipField.text.takeIf { it.isNotBlank() },
        )
        val prefix = tr(curLang, "Будет добавлена пара:", "Will add pair:", "Goşuljak jübüt:")
        previewLbl.text = "$prefix ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)}) / " +
          "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})"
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

    val addBtn = JButton(tr(initLang, "+ Добавить ВПП", "+ Add RWY", "+ UGZ goş")).apply {
      addActionListener {
        val curLang = controller.state.appLanguage
        val hdg = hdgField.text.trim().toIntOrNull()
        if (hdg == null || hdg !in 1..360) {
          JOptionPane.showMessageDialog(
            dialog,
            tr(
              curLang,
              "Укажите магнитный курс ВПП (число от 1 до 360)",
              "Enter magnetic heading (1 to 360)",
              "UGZ magnit ugruny görkeziň (1-den 360 çenli)",
            ),
            tr(curLang, "Некорректный курс", "Invalid Heading", "Nädogry ugur"),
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

    val resetBtn = JButton(tr(initLang, "Сбросить к справочнику", "Reset to Default", "Başlangyça gaýtar")).apply {
      addActionListener { controller.resetRunwaysToDefault() }
    }
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap")).apply {
      addActionListener { dialog.dispose() }
    }

    val desigLbl = JLabel(tr(initLang, "Обозначение (напр. 12L):", "Designator (e.g. 12L):", "Belgisi (mysal: 12L):"))
    val hdgLbl = JLabel(tr(initLang, "Магн. курс (°):", "Mag. Hdg (°):", "Magn. ugur (°):"))
    val recipLbl = JLabel(tr(initLang, "Обратный (опц.):", "Recip. (opt.):", "Ters (hökmany däl):"))

    val addFormPanel = JPanel(BorderLayout(6, 4)).apply {
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createTitledBorder(
          tr(initLang, "Добавить новую полосу (ВПП)", "Add New Runway (RWY)", "Täze zolak (UGZ) goş"),
        ),
        BorderFactory.createEmptyBorder(6, 8, 6, 8),
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 6, 3)).apply {
          add(desigLbl)
          add(desigField)
          add(hdgLbl)
          add(hdgField)
          add(recipLbl)
          add(recipField)
          add(addBtn)
        },
        BorderLayout.NORTH,
      )
      add(previewLbl, BorderLayout.SOUTH)
    }

    val listener: (DesktopUiState) -> Unit = { st ->
      val pal = st.palette
      val lang = st.appLanguage
      dialog.title = "${tr(lang, "Управление ВПП аэропорта", "Runway Manager", "Aeroport UGZ dolandyryşy")} · ${st.station.icao} (${st.station.localizedCity(lang)})"
      desigLbl.text = tr(lang, "Обозначение (напр. 12L):", "Designator (e.g. 12L):", "Belgisi (mysal: 12L):")
      hdgLbl.text = tr(lang, "Магн. курс (°):", "Mag. Hdg (°):", "Magn. ugur (°):")
      recipLbl.text = tr(lang, "Обратный (опц.):", "Recip. (opt.):", "Ters (hökmany däl):")
      addBtn.text = tr(lang, "+ Добавить ВПП", "+ Add RWY", "+ UGZ goş")
      resetBtn.text = tr(lang, "Сбросить к справочнику", "Reset to Default", "Başlangyça gaýtar")
      closeBtn.text = tr(lang, "Закрыть", "Close", "Ýap")
      updatePreview()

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
        val rwyPrefix = tr(lang, "ВПП", "RWY", "UGZ")
        val lbl = JLabel(
          "${if (isSel) "● " else ""}$rwyPrefix ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)})  ↔  " +
            "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})",
        ).apply {
          font = Font("Segoe UI", if (isSel) Font.BOLD else Font.PLAIN, 13)
        }
        val btns = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
          isOpaque = false
          add(
            JButton(
              if (isSel) tr(lang, "Активна", "Active", "Işjeň")
              else tr(lang, "Выбрать", "Select", "Saýla"),
            ).apply {
              isEnabled = !isSel
              addActionListener { controller.selectRunwayPair(idx) }
            },
          )
          if (st.station.runways.size > 1) {
            add(
              JButton(tr(lang, "Удалить", "Delete", "Poz")).apply {
                addActionListener { controller.removeRunwayPair(idx) }
              },
            )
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
    val initLang = controller.state.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(initLang, "Диспетчерский брифинг и SIGMET", "Dispatcher Briefing & SIGMET", "Dispetçer brifingi we SIGMET")} · ${controller.state.station.icao}",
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
      tr(initLang, "Активные SIGMET / AIRSIGMET", "Active SIGMET / AIRSIGMET", "Işjeň SIGMET / AIRSIGMET"),
    ).apply {
      font = Font("Segoe UI", Font.BOLD, 13)
    }
    val refreshSigmetBtn = JButton(
      tr(initLang, "↻ Обновить SIGMET", "↻ Refresh SIGMET", "↻ SIGMET täzele"),
    ).apply {
      addActionListener { controller.refreshSigmets(targetStation = controller.state.station, force = true) }
    }
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap")).apply {
      addActionListener { dialog.dispose() }
    }
    val sigmetListPanel = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    }
    val briefingScroll = JScrollPane(briefingArea).apply {
      preferredSize = Dimension(740, 148)
      border = BorderFactory.createTitledBorder(
        tr(initLang, "Оперативный брифинг диспетчера", "Dispatcher Operational Briefing", "Dispetçeriň operatiw brifingi"),
      )
    }

    val listener: (DesktopUiState) -> Unit = { st ->
      val pal = st.palette
      val lang = st.appLanguage
      val wLabel = windLabel(st.windUnit, lang)
      dialog.title = "${tr(lang, "Диспетчерский брифинг и SIGMET", "Dispatcher Briefing & SIGMET", "Dispetçer brifingi we SIGMET")} · ${st.station.icao}"
      closeBtn.text = tr(lang, "Закрыть", "Close", "Ýap")
      briefingScroll.border = BorderFactory.createTitledBorder(
        tr(lang, "Оперативный брифинг диспетчера", "Dispatcher Operational Briefing", "Dispetçeriň operatiw brifingi"),
      )

      val summary = DispatcherBriefingHelper.evaluate(st.station, st.weather, st.alertConfig, language = lang)
      val bestText = summary.recommendedRunway?.let { rwy ->
        val h = UnitConverter.convertWindFromKnots(rwy.headwindKt, st.windUnit)
        val c = UnitConverter.convertWindFromKnots(rwy.crosswindKt, st.windUnit)
        val within = !st.alertConfig.isCrosswindExceeded(rwy.crosswindKt, null)
        val status = if (within) {
          tr(lang, "В ДОПУСКЕ", "WITHIN LIMIT", "KADALY")
        } else {
          tr(lang, "⚠ ПРЕВЫШЕНИЕ", "⚠ EXCEEDED", "⚠ ÇÄK GEÇILDI")
        }
        when (lang) {
          AppLanguage.RU -> String.format(Locale.US, "ВПП %s (%03d°): Встр %.1f / Бок %.1f %s [%s]", rwy.designator, rwy.headingDeg, h, c, wLabel, status)
          AppLanguage.EN -> String.format(Locale.US, "RWY %s (%03d°): HW %.1f / XW %.1f %s [%s]", rwy.designator, rwy.headingDeg, h, c, wLabel, status)
          AppLanguage.TK -> String.format(Locale.US, "UGZ %s (%03d°): Gar %.1f / Gap %.1f %s [%s]", rwy.designator, rwy.headingDeg, h, c, wLabel, status)
        }
      } ?: "--"
      val ageText = summary.metarAgeMinutes?.let { min ->
        when (lang) {
          AppLanguage.RU -> "$min мин назад${if (summary.isMetarStale) " (УСТАРЕЛ)" else ""}"
          AppLanguage.EN -> "$min min ago${if (summary.isMetarStale) " (STALE)" else ""}"
          AppLanguage.TK -> "$min min öň${if (summary.isMetarStale) " (KÖNE)" else ""}"
        }
      } ?: tr(lang, "нет данных", "no data", "maglumat ýok")
      val spreadText = summary.tempDewSpreadC?.let { "$it°C" } ?: "--"
      val gustText = summary.gustSpreadKt?.let { "+$it kt" } ?: tr(lang, "нет", "none", "ýok")
      val limitDisp = UnitConverter.convertWindFromKnots(st.alertConfig.maxCrosswindKt.toDouble(), st.windUnit)
      val elevDisp = UnitConverter.formatElevation(st.station.elevationMeters, st.cloudAltitudeUnit).let {
        if (lang != AppLanguage.RU) it.replace(" м", " m") else it
      }
      val acName = st.alertConfig.resolvedAircraftName(lang)
      briefingArea.text = when (lang) {
        AppLanguage.RU -> buildString {
          appendLine("Станция: ${st.station.icao} (${st.station.name}) · Превышение: $elevDisp")
          appendLine("Категория полётов: ${summary.flightCategory.code} · Возраст METAR: $ageText")
          appendLine("Рекомендуемая ВПП: $bestText")
          appendLine(String.format(Locale.US, "ВС / Лимит бок. ветра: %s (≤ %.0f %s)", acName, limitDisp, wLabel))
          appendLine("T−Td спред: $spreadText · Порывистость: $gustText")
          if (summary.hazards.isEmpty()) {
            append("Опасные факторы по METAR: не выявлено")
          } else {
            append("Опасные факторы: ${summary.hazards.joinToString("; ")}")
          }
        }
        AppLanguage.EN -> buildString {
          appendLine("Station: ${st.station.icao} (${st.station.name}) · Elevation: $elevDisp")
          appendLine("Flight Category: ${summary.flightCategory.code} · METAR Age: $ageText")
          appendLine("Recommended RWY: $bestText")
          appendLine(String.format(Locale.US, "Aircraft / Crosswind Limit: %s (≤ %.0f %s)", acName, limitDisp, wLabel))
          appendLine("T−Td Spread: $spreadText · Gust Factor: $gustText")
          if (summary.hazards.isEmpty()) {
            append("METAR Hazards: none identified")
          } else {
            append("Hazards: ${summary.hazards.joinToString("; ")}")
          }
        }
        AppLanguage.TK -> buildString {
          appendLine("Stansiýa: ${st.station.icao} (${st.station.name}) · Belentlik: $elevDisp")
          appendLine("Uçuş kategoriýasy: ${summary.flightCategory.code} · METAR ýaşy: $ageText")
          appendLine("Maslahat berilýän UGZ: $bestText")
          appendLine(String.format(Locale.US, "Uçar / Gapdal şemal çägi: %s (≤ %.0f %s)", acName, limitDisp, wLabel))
          appendLine("T−Td tapawudy: $spreadText · Güýçlenmeler: $gustText")
          if (summary.hazards.isEmpty()) {
            append("METAR howplary: tapylmady")
          } else {
            append("Howplar: ${summary.hazards.joinToString("; ")}")
          }
        }
      }

      refreshSigmetBtn.isEnabled = !st.isLoadingSigmets
      refreshSigmetBtn.text = if (st.isLoadingSigmets) {
        tr(lang, "Загрузка…", "Loading…", "Ýüklenýär…")
      } else {
        tr(lang, "↻ Обновить SIGMET", "↻ Refresh SIGMET", "↻ SIGMET täzele")
      }
      sigmetHeaderLbl.text = "${tr(lang, "Активные SIGMET / AIRSIGMET", "Active SIGMET / AIRSIGMET", "Işjeň SIGMET / AIRSIGMET")} (${st.activeSigmets.size})"

      sigmetListPanel.removeAll()
      if (st.activeSigmets.isEmpty()) {
        sigmetListPanel.add(
          JLabel(
            if (st.isLoadingSigmets) {
              tr(
                lang,
                "Запрос активных SIGMET с aviationweather.gov…",
                "Fetching active SIGMETs from aviationweather.gov…",
                "aviationweather.gov sahypasyndan işjeň SIGMET-ler soralýar…",
              )
            } else {
              tr(
                lang,
                "Активных SIGMET рядом с ${st.station.icao} не обнаружено.",
                "No active SIGMETs detected near ${st.station.icao}.",
                "${st.station.icao} golaýynda işjeň SIGMET tapylmady.",
              )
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
          val kmU = if (lang == AppLanguage.RU) "км" else "km"
          val distPart = s.distanceKm?.let { " · ~$it $kmU" }.orEmpty()
          val typeTag = if (s.isAirmet) "AIRSIGMET" else "SIGMET"
          val hazardLbl = s.hazard.localizedLabel(lang)
          val hdr = JLabel("[$typeTag · $hazardLbl] ${s.icaoId} ${s.firName}$distPart · ${s.altitudeRangeLabel(st.pressureUnit, lang)}").apply {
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
      add(briefingScroll, BorderLayout.CENTER)
      add(sigmetTopRow, BorderLayout.SOUTH)
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(topContainer, BorderLayout.NORTH)
    dialog.contentPane.add(JScrollPane(sigmetListPanel), BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
        add(closeBtn)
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
    val initLang = st.appLanguage
    val dialog = JDialog(
      owner,
      tr(
        initLang,
        "Справочник сокращений METAR / TAF · Авиационная метеорология",
        "METAR / TAF Abbreviations Glossary · Aviation Meteorology",
        "METAR / TAF gysgaltmalarynyň sözlügi · Awiasiýa meteorologiýasy",
      ),
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    dialog.setSize(900, 620)
    dialog.setLocationRelativeTo(owner)

    val searchField = JTextField(24)
    val categoryCombo = JComboBox(GlossaryCategory.entries.map { it.localizedTitle(initLang) }.toTypedArray())
    val countLabel = JLabel().apply { font = Font("Consolas", Font.BOLD, 12) }
    val searchLbl = JLabel(tr(initLang, "Поиск (код / явление):", "Search (code / term):", "Gözleg (kod / hadysa):"))
    val sectionLbl = JLabel(tr(initLang, "Раздел:", "Section:", "Bölüm:"))
    val resetFilterBtn = JButton(tr(initLang, "Сбросить фильтр", "Reset Filter", "Süzgüji arassala"))
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap"))

    fun glossaryColumnsFor(lang: AppLanguage): Array<String> = when (lang) {
      AppLanguage.RU -> arrayOf("Код", "Категория", "Термин", "Пояснение и пример")
      AppLanguage.EN -> arrayOf("Code", "Category", "Term", "Explanation & Example")
      AppLanguage.TK -> arrayOf("Kod", "Kategoriýa", "Adalga", "Düşündiriş we mysal")
    }
    var lastGlossaryLang = initLang
    var syncingCategories = false

    val tableModel = object : DefaultTableModel(glossaryColumnsFor(initLang), 0) {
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
      val curLang = controller.state.appLanguage
      val cat = GlossaryCategory.entries.getOrElse(categoryCombo.selectedIndex) { GlossaryCategory.ALL }
      currentRows = AviationWeatherGlossary.filter(searchField.text, cat)
      countLabel.text = "${tr(curLang, "Найдено", "Found", "Tapyldy")}: ${currentRows.size}"
      tableModel.rowCount = 0
      currentRows.forEach { item ->
        val hazardTag = if (item.isHazardous) {
          tr(curLang, " [ОПАСНО]", " [HAZARD]", " [HOWPLY]")
        } else {
          ""
        }
        val details = buildString {
          append(item.localizedDescription(curLang))
          if (item.example.isNotBlank()) {
            append(" | ${tr(curLang, "Пример", "Ex.", "Mysal")}: ${item.example}")
          }
        }
        tableModel.addRow(
          arrayOf(
            item.code,
            item.category.localizedTitle(curLang) + hazardTag,
            item.localizedTitle(curLang),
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
    categoryCombo.addActionListener {
      if (!syncingCategories) reloadGlossary()
    }

    val topFilterBar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 6)).apply {
      add(searchLbl)
      add(searchField)
      add(sectionLbl)
      add(categoryCombo)
      add(countLabel)
    }

    reloadGlossary()

    val listener: (DesktopUiState) -> Unit = { nextState ->
      val nextLang = nextState.appLanguage
      if (lastGlossaryLang != nextLang) {
        lastGlossaryLang = nextLang
        dialog.title = tr(
          nextLang,
          "Справочник сокращений METAR / TAF · Авиационная метеорология",
          "METAR / TAF Abbreviations Glossary · Aviation Meteorology",
          "METAR / TAF gysgaltmalarynyň sözlügi · Awiasiýa meteorologiýasy",
        )
        searchLbl.text = tr(nextLang, "Поиск (код / явление):", "Search (code / term):", "Gözleg (kod / hadysa):")
        sectionLbl.text = tr(nextLang, "Раздел:", "Section:", "Bölüm:")
        resetFilterBtn.text = tr(nextLang, "Сбросить фильтр", "Reset Filter", "Süzgüji arassala")
        closeBtn.text = tr(nextLang, "Закрыть", "Close", "Ýap")

        syncingCategories = true
        try {
          val prevIdx = categoryCombo.selectedIndex.coerceAtLeast(0)
          categoryCombo.removeAllItems()
          GlossaryCategory.entries.forEach { categoryCombo.addItem(it.localizedTitle(nextLang)) }
          categoryCombo.selectedIndex = prevIdx.coerceIn(0, categoryCombo.itemCount - 1)
        } finally {
          syncingCategories = false
        }

        tableModel.setColumnIdentifiers(glossaryColumnsFor(nextLang))
        table.columnModel.getColumn(0).preferredWidth = 85
        table.columnModel.getColumn(1).preferredWidth = 135
        table.columnModel.getColumn(2).preferredWidth = 175
        table.columnModel.getColumn(3).preferredWidth = 460
        reloadGlossary()
      }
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
        add(resetFilterBtn.apply {
          addActionListener {
            searchField.text = ""
            categoryCombo.selectedIndex = 0
            reloadGlossary()
          }
        })
        add(closeBtn.apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }

  internal fun buildTableRows(
    station: AirportStation,
    weather: DecodedWeather,
    windUnit: WindSpeedUnit,
    pressureUnit: PressureUnit,
    cloudAltitudeUnit: CloudAltitudeUnit = CloudAltitudeUnit.METERS,
    visibilityUnit: VisibilityUnit = VisibilityUnit.METERS,
    isEnglish: Boolean = false,
    language: AppLanguage = if (isEnglish) AppLanguage.EN else AppLanguage.RU,
  ): List<Array<String>> {
    val w = weather.wind
    val wLabel = windLabel(windUnit, language)
    val dirStr = when {
      w.isCalm -> tr(language, "Штиль", "Calm", "Asuda")
      w.isVariable -> tr(language, "Переменный (VRB)", "Variable (VRB)", "Üýtgeýän (VRB)")
      w.directionDeg != null -> String.format(Locale.US, "%03d°", w.directionDeg)
      else -> "--"
    }
    val spd = UnitConverter.formatWindSpeedValue(w.speedKt, windUnit)
    val gustWord = tr(language, "порывы", "gusts", "güýçl.")
    val gust = w.gustKt?.let {
      " $gustWord ${UnitConverter.formatWindSpeedValue(it, windUnit)} $wLabel"
    }.orEmpty()
    val (visVal, visUnit) = UnitConverter.formatVisibility(weather.visibilityMeters, weather.isCavok, visibilityUnit)
    val visUnitDisp = if (language != AppLanguage.RU && visUnit == "м") "m" else visUnit
    val visText = if (weather.isCavok) {
      if (visibilityUnit == VisibilityUnit.METERS) {
        tr(language, "CAVOK (> 10 км)", "CAVOK (> 10 km)", "CAVOK (> 10 km)")
      } else {
        "CAVOK (≥ 6 SM)"
      }
    } else if (visVal == "----") {
      "--"
    } else {
      "$visVal $visUnitDisp"
    }
    val mWord = if (language == AppLanguage.RU) "м" else "m"
    val cloudText = if (weather.clouds.isEmpty()) {
      if (weather.isCavok) tr(language, "Нет значимой", "None sig.", "Ähmiýetli ýok") else "--"
    } else {
      weather.clouds.joinToString(", ") { c ->
        if (cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
          "${c.cover} ${UnitConverter.feetToMeters(c.baseFeet)} $mWord"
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
    val ceilUnitDisp = if (language != AppLanguage.RU && ceilUnit == "м") "m" else ceilUnit
    val elevText = UnitConverter.formatElevation(station.elevationMeters, cloudAltitudeUnit).let {
      if (language != AppLanguage.RU) it.replace(" м", " m") else it
    }
    val qnhPrimary = when (pressureUnit) {
      PressureUnit.HPA -> weather.qnhHpa?.let { "$it ${if (language == AppLanguage.RU) "гПа" else "hPa"}" } ?: "--"
      PressureUnit.INHG -> weather.qnhInHg?.let {
        when (language) {
          AppLanguage.RU -> String.format(Locale.forLanguageTag("ru-RU"), "%.2f дм", it)
          AppLanguage.EN -> String.format(Locale.US, "%.2f inHg", it)
          AppLanguage.TK -> String.format(Locale.US, "%.2f inHg", it)
        }
      } ?: "--"
    }
    val qfeText = weather.qfeMmHg?.let {
      when (language) {
        AppLanguage.RU -> "$it мм рт.ст. (${weather.qfeHpa ?: "--"} гПа)"
        AppLanguage.EN -> "$it mmHg (${weather.qfeHpa ?: "--"} hPa)"
        AppLanguage.TK -> "$it mm.s.s. (${weather.qfeHpa ?: "--"} hPa)"
      }
    } ?: "--"
    val tempText = weather.temperatureC?.let { "$it°C" } ?: "--"
    val dewText = weather.dewPointC?.let { "$it°C" } ?: "--"

    return when (language) {
      AppLanguage.RU -> listOf(
        arrayOf("Время (UTC / Мест.)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Ветер", "$dirStr, $spd $wLabel$gust", if (w.variableFromDeg != null) "${w.variableFromDeg}°..${w.variableToDeg}°" else "", ""),
        arrayOf("Видимость", visText, weather.weatherPhenomena, ""),
        arrayOf("Облачность / ВНГО", cloudText, "ВНГО: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Температура / Роса", "$tempText / $dewText", "Превышение: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Солнце (Восх. / Зак.)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
      )
      AppLanguage.EN -> listOf(
        arrayOf("Time (UTC / Local)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Wind", "$dirStr, $spd $wLabel$gust", if (w.variableFromDeg != null) "${w.variableFromDeg}°..${w.variableToDeg}°" else "", ""),
        arrayOf("Visibility", visText, weather.weatherPhenomena, ""),
        arrayOf("Clouds / Ceiling", cloudText, "Ceiling: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Temp / Dew Point", "$tempText / $dewText", "Elevation: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Sun (Rise / Set)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
      )
      AppLanguage.TK -> listOf(
        arrayOf("Wagt (UTC / Ýerli)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Şemal", "$dirStr, $spd $wLabel$gust", if (w.variableFromDeg != null) "${w.variableFromDeg}°..${w.variableToDeg}°" else "", ""),
        arrayOf("Görüş", visText, weather.weatherPhenomena, ""),
        arrayOf("Bulut / Aşaky araçäk", cloudText, "Araçäk: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Temp. / Çyglylyk", "$tempText / $dewText", "Belentlik: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Gün (Dog. / Ýaş.)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
      )
    }
  }
}
