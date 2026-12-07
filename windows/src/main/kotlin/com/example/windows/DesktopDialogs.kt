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
import com.example.domain.UnitConverter.AngleUnit
import com.example.domain.UnitConverter.LengthUnit
import com.example.domain.UnitConverter.PressureCalcUnit
import com.example.domain.UnitConverter.SpeedCalcUnit
import com.example.domain.UnitConverter.TemperatureUnit
import com.example.domain.VoiceWeatherDictationParser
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
import com.example.model.WeatherAlertConfig
import com.example.model.WindData
import com.example.model.WindSpeedUnit
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Frame
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.awt.RenderingHints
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
import javax.swing.SwingUtilities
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

  internal fun tr(lang: AppLanguage, ru: String, en: String, tk: String): String =
    LocalizationManager.pick(lang, ru, en, tk)

  fun computeClampedDialogSize(
    desiredWidth: Int,
    desiredHeight: Int,
    workArea: java.awt.Rectangle,
  ): Dimension {
    val rect = computeDialogBoundsWithinWorkArea(desiredWidth, desiredHeight, workArea, null)
    return Dimension(rect.width, rect.height)
  }

  fun fitDialogToScreen(
    dialog: java.awt.Window,
    anchor: Component?,
    desiredWidth: Int,
    desiredHeight: Int,
  ) {
    fitWindowToWorkArea(dialog, anchor, desiredWidth, desiredHeight)
  }

  internal fun createWrappedCardText(
    text: String,
    fontSpec: Font,
    fg: Color,
    themeRole: String? = null,
  ): JTextArea = JTextArea(text).apply {
    isEditable = false
    isFocusable = false
    isOpaque = false
    lineWrap = true
    wrapStyleWord = true
    font = fontSpec
    border = null
    putClientProperty("preserveBackground", true)
    if (themeRole != null) {
      putClientProperty("themeRole", themeRole)
    } else {
      putClientProperty("preserveForeground", true)
    }
    foreground = fg
  }

  private fun createVoiceDictationPanel(
    lang: AppLanguage,
    stationIcaoProvider: () -> String,
    baseMetarProvider: () -> String,
    windUnitProvider: () -> WindSpeedUnit,
    onApplyMetar: (String) -> Unit,
  ): Pair<JPanel, (DesktopPalette, AppLanguage) -> Unit> {
    val container = JPanel(BorderLayout(6, 6)).apply {
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(Color(0x02, 0x84, 0xC7), 1),
        BorderFactory.createEmptyBorder(6, 8, 6, 8),
      )
    }
    val titleLbl = JLabel().apply { font = Font("Segoe UI", Font.BOLD, 12) }
    val statusLbl = JLabel(" ").apply {
      font = Font("Consolas", Font.PLAIN, 11)
      putClientProperty("preserveForeground", true)
    }
    val phraseField = JTextField().apply {
      font = Font("Consolas", Font.PLAIN, 12)
      toolTipText = tr(
        lang,
        "Напр.: ветер 350 18 порывы 25 видимость 8000 давление 1016",
        "E.g.: wind 350 18 gust 25 visibility 8000 BKN 020 QNH 1016",
        "Mysal: şemal 350 18 öwüsgin 25 görüş 8000 basyş 1016",
      )
    }
    val micBtn = JButton("🎤")
    val applyBtn = JButton()
    var activeLang = lang
    var activePal: DesktopPalette = DayDesktopPalette

    fun refreshPreview() {
      val txt = phraseField.text
      val res = VoiceWeatherDictationParser.parse(
        transcript = txt,
        baseMetar = baseMetarProvider(),
        stationIcao = stationIcaoProvider(),
        preferredWindUnit = windUnitProvider(),
      )
      applyBtn.isEnabled = res.hasAnyUpdate
      if (res.hasAnyUpdate) {
        statusLbl.foreground = activePal.headwindPositive
        statusLbl.text = "${res.changes.joinToString(" · ") { it.localizedSummary(activeLang) }}  →  ${res.updatedMetar}"
      } else if (txt.isBlank()) {
        statusLbl.foreground = activePal.textSecondary
        statusLbl.text = tr(
          activeLang,
          "Скажите или введите параметры (напр. «ветер 350 18 видимость 8000 QNH 1016»)",
          "Speak or type parameters (e.g. \"wind 350 18 visibility 8000 QNH 1016\")",
          "Sözlemi aýdyň ýa-da ýazyň (mysal: \"şemal 350 18 görüş 8000 basyş 1016\")",
        )
      } else {
        statusLbl.foreground = activePal.metarAmber
        statusLbl.text = tr(activeLang, "Ключевые параметры пока не распознаны", "No METAR tokens detected yet", "METAR parametrleri entek tapylmady")
      }
    }

    phraseField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = refreshPreview()
      override fun removeUpdate(e: DocumentEvent?) = refreshPreview()
      override fun changedUpdate(e: DocumentEvent?) = refreshPreview()
    })

    applyBtn.addActionListener {
      val res = VoiceWeatherDictationParser.parse(
        transcript = phraseField.text,
        baseMetar = baseMetarProvider(),
        stationIcao = stationIcaoProvider(),
        preferredWindUnit = windUnitProvider(),
      )
      if (res.hasAnyUpdate) {
        onApplyMetar(res.updatedMetar)
      }
    }

    micBtn.addActionListener {
      val isWindows = System.getProperty("os.name").lowercase(Locale.US).contains("win")
      if (!isWindows) {
        statusLbl.foreground = activePal.metarAmber
        statusLbl.text = tr(
          activeLang,
          "Микрофон Windows Speech активен на ПК с Windows; введите фразу вручную.",
          "Windows Speech Recognition runs on Windows; enter phrase manually here.",
          "Windows mikrofon tanamagy diňe Windows-da işleýär; aşakda el bilen ýazyň.",
        )
        return@addActionListener
      }
      micBtn.isEnabled = false
      statusLbl.foreground = activePal.accentCyan
      statusLbl.text = tr(activeLang, "Слушаю микрофон (до 6 сек)…", "Listening on microphone (up to 6s)…", "Mikrofon diňlenýär…")
      Thread {
        try {
          val ps = "Add-Type -AssemblyName System.Speech; \$r = New-Object System.Speech.Recognition.SpeechRecognitionEngine; \$r.SetInputToDefaultAudioDevice(); \$r.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar)); \$res = \$r.Recognize([TimeSpan]::FromSeconds(6)); if (\$res) { Write-Output \$res.Text }"
          val proc = ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", ps)
            .redirectErrorStream(true)
            .start()
          val out = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText().trim()
          proc.waitFor()
          SwingUtilities.invokeLater {
            micBtn.isEnabled = true
            if (out.isNotBlank() && !out.startsWith("Exception", ignoreCase = true)) {
              phraseField.text = out
              refreshPreview()
            } else {
              statusLbl.foreground = activePal.metarAmber
              statusLbl.text = tr(activeLang, "Речь не распознана — уточните текст вручную.", "No speech detected — type phrase below.", "Ses tanalmady.")
            }
          }
        } catch (_: Exception) {
          SwingUtilities.invokeLater {
            micBtn.isEnabled = true
            statusLbl.foreground = activePal.metarAmber
            statusLbl.text = tr(activeLang, "Микрофон недоступен — используйте ввод текста.", "Microphone unavailable — use text input.", "Mikrofon elýeterli däl.")
          }
        }
      }.apply {
        isDaemon = true
        name = "WindowsSpeechDictation"
        start()
      }
    }

    val topRow = JPanel(BorderLayout(6, 4)).apply {
      isOpaque = false
      add(titleLbl, BorderLayout.CENTER)
      add(
        JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
          isOpaque = false
          add(micBtn)
          add(applyBtn)
        },
        BorderLayout.EAST,
      )
    }
    container.add(topRow, BorderLayout.NORTH)
    container.add(phraseField, BorderLayout.CENTER)
    container.add(statusLbl, BorderLayout.SOUTH)

    val updater: (DesktopPalette, AppLanguage) -> Unit = { pal, newLang ->
      activePal = pal
      activeLang = newLang
      container.background = pal.panelSurface
      titleLbl.text = tr(newLang, "Голосовая диктовка METAR (быстрое обновление)", "Voice Weather Dictation (Rapid Entry)", "Ses bilen METAR täzeleme")
      micBtn.text = tr(newLang, "🎤 Диктовать", "🎤 Dictate", "🎤 Aýt")
      applyBtn.text = tr(newLang, "Применить", "Apply", "Ulan")
      refreshPreview()
    }
    updater(DayDesktopPalette, lang)
    return container to updater
  }

  private fun windLabel(unit: WindSpeedUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun pressureLabel(unit: PressureUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun cloudLabel(unit: CloudAltitudeUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun visUnitLabel(unit: VisibilityUnit, lang: AppLanguage): String = unit.localizedLabel(lang)

  private fun autoRefreshLabel(interval: AutoRefreshInterval, lang: AppLanguage): String = when (lang) {
    AppLanguage.RU -> interval.label
    AppLanguage.EN -> when (interval) {
      AutoRefreshInterval.TEN_SEC -> "Every 10 sec"
      AutoRefreshInterval.TWENTY_SEC -> "Every 20 sec"
      AutoRefreshInterval.THIRTY_SEC -> "Every 30 sec"
      AutoRefreshInterval.ONE_MIN -> "Every 60 sec (1 min)"
      AutoRefreshInterval.FIVE_MIN -> "Every 5 min"
      AutoRefreshInterval.FIFTEEN_MIN -> "Every 15 min"
      AutoRefreshInterval.THIRTY_MIN -> "Every 30 min"
    }
    AppLanguage.TK -> when (interval) {
      AutoRefreshInterval.TEN_SEC -> "Her 10 sek"
      AutoRefreshInterval.TWENTY_SEC -> "Her 20 sek"
      AutoRefreshInterval.THIRTY_SEC -> "Her 30 sek"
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
    fitDialogToScreen(dialog, owner, 760, 620)

    val tabs = JTabbedPane()

    // Tab 1: Stations + Favorites + Coordinates
    val stationPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = palette.panelSurface
    }
    val customIcaoRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4)).apply {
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

    val coordRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4)).apply {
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
    val presetsListPanel = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 4)).apply {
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

    val savePresetRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4)).apply {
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
    stationPanel.add(
      JScrollPane(presetsPanel).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    tabs.addTab(tr(lang, "Станции / Коорд.", "Stations / Coords", "Stansiýalar / Koord."), stationPanel)

    // Tab 2: Manual METAR / TAF
    val metarPanel = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    }
    val metarArea = JTextArea(state.weather.rawMetar, 4, 42).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 13)
    }
    val tafArea = JTextArea(state.weather.rawTaf, 5, 42).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.PLAIN, 13)
    }
    val (voiceBarPanel, voiceBarUpdater) = createVoiceDictationPanel(
      lang = lang,
      stationIcaoProvider = { state.station.icao },
      baseMetarProvider = { metarArea.text },
      windUnitProvider = { state.windUnit },
      onApplyMetar = { updated ->
        metarArea.text = updated
      },
    )
    voiceBarUpdater(palette, lang)
    val metarFields = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      add(voiceBarPanel)
      add(Box.createVerticalStrut(8))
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
    val serverWrapper = ScrollableCardColumn(unitIncrementPx = 28).apply {
      layout = BorderLayout()
      background = palette.panelSurface
      add(serverPanel, BorderLayout.NORTH)
    }

    val cfg = state.serverConfig
    var resetToDefaultInternal = false
    val modeCombo = JComboBox(DataSourceMode.entries.map { it.localizedDisplayName(lang) }.toTypedArray()).apply {
      selectedIndex = cfg.resolvedMode().ordinal
    }
    val autoAuthStatusLabel = JLabel().apply {
      font = Font("Segoe UI", Font.BOLD, 12)
      putClientProperty("preserveForeground", true)
    }
    val awcCheck = JCheckBox("aviationweather.gov", cfg.useAviationWeatherGov).apply {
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
        state.resolvedAutoRefreshInterval(),
      ).coerceAtLeast(0)
    }

    // Corporate / Workplace Proxy settings
    val proxyModeCombo = JComboBox(ProxyMode.entries.map { it.localizedLabel(lang) }.toTypedArray()).apply {
      selectedIndex = cfg.proxyMode.ordinal
    }
    val proxyHostField = JTextField(cfg.proxyHost, 14).apply {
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
    val proxyUserField = JTextField(cfg.proxyUsername, 10)
    val proxyPassField = JPasswordField(cfg.proxyPassword, 10)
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

    val testAllBtn = JButton()

    fun currentTestButtonLabel(): String {
      val selectedMode = DataSourceMode.entries.getOrElse(modeCombo.selectedIndex) { DataSourceMode.AUTO_IP_FIRST }
      return if (selectedMode == DataSourceMode.INTERNET_ONLY) {
        tr(
          lang,
          "Тест: Интернет + Прокси (${state.station.icao})",
          "Test Internet + Proxy (${state.station.icao})",
          "Synag: Internet + Proksi (${state.station.icao})",
        )
      } else {
        tr(
          lang,
          "Тест: Интернет + Сервер (${state.station.icao})",
          "Test Internet + Server (${state.station.icao})",
          "Synag: Internet + Serwer (${state.station.icao})",
        )
      }
    }

    fun updateSourceModeStatus() {
      val selectedMode = DataSourceMode.entries.getOrElse(modeCombo.selectedIndex) { DataSourceMode.AUTO_IP_FIRST }
      if (selectedMode == DataSourceMode.INTERNET_ONLY) {
        autoAuthStatusLabel.text = tr(
          lang,
          "Ведомственный сервер WDR отключён (режим «Только Интернет»)",
          "Departmental WDR server skipped (Internet-only mode)",
          "WDR wedomstwo serweri öçürilen («Diňe Internet» tertibi)",
        )
        autoAuthStatusLabel.foreground = palette.accentCyan
      } else {
        autoAuthStatusLabel.text = tr(
          lang,
          "Ведомственный метеосервер · Авто-вход: активен (реквизиты скрыты)",
          "Departmental Meteo Server · Auto-Login: Active (credentials protected)",
          "Wedomstwo meteo serweri · Awto-giriş: işjeň (maglumatlar goralan)",
        )
        autoAuthStatusLabel.foreground = palette.headwindPositive
      }
      if (testAllBtn.isEnabled) {
        testAllBtn.text = currentTestButtonLabel()
      }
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
    modeCombo.addActionListener { updateSourceModeStatus() }
    proxyModeCombo.addActionListener { updateProxyFieldVisibility() }
    updateSourceModeStatus()
    updateProxyFieldVisibility()

    val diagnosticArea = JTextArea(4, 24).apply {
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
      preferredSize = Dimension(200, 96)
      minimumSize = Dimension(120, 84)
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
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
      JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 0)).apply {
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
      JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 2)).apply {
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
      JPanel(BorderLayout(6, 4)).apply {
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

    gbc.gridx = 0; gbc.gridy = 7; gbc.gridwidth = 2; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.BOTH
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

    val serverButtons = JPanel(WrapFlowLayout(FlowLayout.RIGHT, 6, 4)).apply {
      isOpaque = false
      testAllBtn.text = currentTestButtonLabel()
      testAllBtn.addActionListener {
        val selectedMode = DataSourceMode.entries.getOrElse(modeCombo.selectedIndex) { DataSourceMode.AUTO_IP_FIRST }
        testAllBtn.isEnabled = false
        testAllBtn.text = tr(
          lang,
          "Проверка (${state.station.icao})…",
          "Testing (${state.station.icao})…",
          "Barlanýar (${state.station.icao})…",
        )
        diagnosticArea.foreground = palette.textSecondary
        diagnosticArea.text = if (selectedMode == DataSourceMode.INTERNET_ONLY) {
          tr(
            lang,
            "Проверка прокси Windows и интернет-сайтов (режим «Только Интернет»)…",
            "Checking Windows proxy and Internet feeds (Internet-only mode)…",
            "Windows proksisi we Internet çeşmeleri barlanýar («Diňe Internet» tertibi)…",
          )
        } else {
          tr(
            lang,
            "Проверка прокси Windows, интернет-сайтов и ведомственного сервера WDR…",
            "Checking Windows proxy, public Internet feeds and departmental WDR server…",
            "Windows proksisi, Internet çeşmeleri we WDR wedomstwo serweri barlanýar…",
          )
        }
        val activeUrl = if (resetToDefaultInternal) ServerConfig.DEFAULT_SERVER_URL else cfg.url
        val activeUser = if (resetToDefaultInternal) ServerConfig.DEFAULT_USERNAME else cfg.username
        val activePass = if (resetToDefaultInternal) ServerConfig.DEFAULT_PASSWORD else cfg.password
        val proxySnap = buildEditedProxyConfig()
        val probeCfg = proxySnap.copy(
          url = activeUrl,
          username = activeUser,
          password = activePass,
          sourceMode = selectedMode,
          useCustomServer = selectedMode != DataSourceMode.INTERNET_ONLY,
          fallbackToNoaa = selectedMode != DataSourceMode.IP_ONLY,
          useAviationWeatherGov = awcCheck.isSelected,
          useNoaaTgftp = tgftpCheck.isSelected,
          useVatsimMetar = vatsimCheck.isSelected,
        )
        controller.testFullNetworkConnectivity(state.station.icao, probeCfg) { report ->
          val ok = if (selectedMode == DataSourceMode.INTERNET_ONLY) report.internetOk else (report.internetOk || report.serverOk)
          diagnosticArea.foreground = if (ok) {
            palette.headwindPositive
          } else {
            palette.tailwindNegative
          }
          diagnosticArea.text = (report.summaryLines + report.logs.takeLast(4)).joinToString("\n")
          testAllBtn.isEnabled = true
          testAllBtn.text = currentTestButtonLabel()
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
          updateSourceModeStatus()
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
          controller.setAutoRefreshInterval(interval)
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
    gbc.gridx = 0; gbc.gridy = 8; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.anchor = GridBagConstraints.EAST
    serverPanel.add(serverButtons, gbc)

    tabs.addTab(
      tr(lang, "Сервер и Прокси", "Server & Proxy", "Serwer we Proksi"),
      JScrollPane(serverWrapper).apply {
        border = null
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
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
    fitDialogToScreen(dialog, owner, 940, 620)

    val root = JPanel(BorderLayout(8, 8)).apply {
      border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    }

    val favoritesBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 4))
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

    val actionsWrap = JPanel(WrapFlowLayout(FlowLayout.RIGHT, 4, 3)).apply {
      isOpaque = false
      add(windToggleBtn)
      add(pressureToggleBtn)
      add(cloudToggleBtn)
      add(visToggleBtn)
      add(decoderBtn)
      add(thresholdsBtn)
      add(copyBtn)
      add(editBtn)
    }

    val headerBar = JPanel(BorderLayout(6, 4))
    headerBar.add(titleLabel, BorderLayout.WEST)
    headerBar.add(actionsWrap, BorderLayout.CENTER)

    val favWrapper = ScrollableCardColumn(unitIncrementPx = 20).apply {
      layout = BorderLayout()
      add(favoritesBar, BorderLayout.NORTH)
    }
    val favScroll = JScrollPane(favWrapper).apply {
      preferredSize = Dimension(120, 62)
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      border = BorderFactory.createTitledBorder(tr(initLang, "Мои аэропорты", "My Airports", "Aerodromlarym"))
    }
    val favoriteRunwaysBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 4))
    val toggleActiveRunwayFavBtn = JButton().apply {
      font = Font("Segoe UI", Font.BOLD, 11)
      margin = Insets(2, 8, 2, 8)
      addActionListener { controller.toggleActiveRunwayFavorite() }
    }
    val rwyIcaoField = JTextField(controller.state.station.icao, 5)
    val rwyDesField = JTextField(controller.state.activeRunwayPair.primaryDesignator, 4)
    val rwyHdgField = JTextField(controller.state.activeRunwayPair.primaryHeadingDeg.toString(), 4)
    val rwyNoteField = JTextField(8)
    val addFavRwyBtn = JButton(tr(initLang, "+ ВПП", "+ RWY", "+ UGZ")).apply {
      font = Font("Segoe UI", Font.BOLD, 11)
      margin = Insets(2, 8, 2, 8)
      addActionListener {
        val icaoVal = rwyIcaoField.text.trim().uppercase().ifBlank { controller.state.station.icao }
        val hdgVal = rwyHdgField.text.trim().toIntOrNull()
        val desVal = rwyDesField.text.trim().uppercase()
        if (icaoVal.length == 4 && desVal.isNotBlank() && hdgVal != null && hdgVal in 1..360) {
          controller.addFavoriteRunway(
            icao = icaoVal,
            designator = desVal,
            headingDeg = hdgVal,
            note = rwyNoteField.text.trim(),
            selectAfterAdd = true,
          )
          rwyNoteField.text = ""
        }
      }
    }
    val favRunwaysWrapper = ScrollableCardColumn(unitIncrementPx = 20).apply {
      layout = BorderLayout()
      add(favoriteRunwaysBar, BorderLayout.NORTH)
    }
    val favRunwaysScroll = JScrollPane(favRunwaysWrapper).apply {
      preferredSize = Dimension(120, 66)
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      border = BorderFactory.createTitledBorder(tr(initLang, "Избранные ВПП", "Favorite Runways", "Saýlanan UGZ-lar"))
    }
    val (tableVoiceBar, updateTableVoiceBar) = createVoiceDictationPanel(
      lang = initLang,
      stationIcaoProvider = { controller.state.station.icao },
      baseMetarProvider = { controller.state.weather.rawMetar },
      windUnitProvider = { controller.state.windUnit },
      onApplyMetar = { updated ->
        controller.applyCustomMetar(updated, controller.state.weather.rawTaf)
      },
    )

    // Auto-Refresh interval bar (60s / 5m / 15m / 30m) + live countdown right above table
    val autoRefreshCheck = JCheckBox(
      tr(initLang, "Автообновление METAR/TAF", "METAR/TAF Auto-Refresh", "METAR/TAF awtotäzeleme"),
      controller.state.autoRefreshEnabled,
    ).apply {
      isOpaque = false
      font = Font("Segoe UI", Font.BOLD, 11.5f.toInt())
      addActionListener { controller.setAutoRefreshEnabled(isSelected) }
    }
    val intervalButtons = AutoRefreshInterval.entries.map { interval ->
      interval to JButton(interval.localizedLabel(initLang)).apply {
        font = Font("Consolas", Font.BOLD, 11)
        margin = Insets(3, 8, 3, 8)
        addActionListener {
          controller.setAutoRefreshInterval(interval)
          if (!controller.state.autoRefreshEnabled) {
            controller.setAutoRefreshEnabled(true)
          }
        }
      }
    }
    val tableCountdownLabel = JLabel().apply {
      font = Font("Consolas", Font.BOLD, 11.5f.toInt())
    }
    val tableRefreshNowBtn = JButton(tr(initLang, "↻ Обновить", "↻ Refresh", "↻ Täzele")).apply {
      font = Font("Segoe UI", Font.BOLD, 11)
      margin = Insets(3, 8, 3, 8)
      addActionListener { controller.refresh() }
    }
    val tableAutoRefreshBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 3)).apply {
      add(autoRefreshCheck)
      intervalButtons.forEach { (_, btn) -> add(btn) }
      add(tableCountdownLabel)
      add(tableRefreshNowBtn)
    }

    val topStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      add(headerBar)
      add(favScroll)
      add(Box.createVerticalStrut(4))
      add(favRunwaysScroll)
      add(Box.createVerticalStrut(4))
      add(tableAutoRefreshBar)
      add(Box.createVerticalStrut(4))
      add(tableVoiceBar)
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
    var snowtamBreached = false

    val tableAlertBanner = JPanel(BorderLayout(8, 4)).apply {
      isVisible = false
      isOpaque = true
      putClientProperty("preserveBackground", true)
      border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
    }
    val tableAlertLabel = JLabel().apply {
      font = Font("Segoe UI", Font.BOLD, 12)
      putClientProperty("preserveForeground", true)
    }
    tableAlertBanner.add(tableAlertLabel, BorderLayout.CENTER)
    topStack.add(Box.createVerticalStrut(4))
    topStack.add(tableAlertBanner)

    val table = JTable(tableModel).apply {
      rowHeight = 32
      font = Font("Segoe UI", Font.PLAIN, 12)
      tableHeader.font = Font("Segoe UI", Font.BOLD, 12)
      autoResizeMode = JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS
      columnModel.getColumn(0).preferredWidth = 135
      columnModel.getColumn(1).preferredWidth = 175
      columnModel.getColumn(2).preferredWidth = 220
      columnModel.getColumn(3).preferredWidth = 90
      val wrappedRenderer = MultiLineTableCellRenderer { t, row, column, isSelected ->
        val pal = controller.state.palette
        val isRowAlert = (row == 1 && windBreached) || (row == 2 && visBreached) || (row == 7 && snowtamBreached)
        val bg = when {
          isSelected -> t.selectionBackground
          isRowAlert -> Color(217, 119, 6, 48)
          else -> pal.fieldBackground
        }
        val fg = when {
          isSelected -> t.selectionForeground
          isRowAlert -> pal.tailwindNegative
          column == 0 -> pal.textSecondary
          column == 3 -> pal.metarAmber
          else -> pal.textPrimary
        }
        val f = if (column == 3) Font("Consolas", Font.BOLD, 12) else Font("Segoe UI", if (column == 1) Font.BOLD else Font.PLAIN, 12)
        Triple(bg, fg, f)
      }
      setDefaultRenderer(Any::class.java, wrappedRenderer)
      addComponentListener(object : java.awt.event.ComponentAdapter() {
        override fun componentResized(e: java.awt.event.ComponentEvent?) {
          adjustWrappedTableRowHeights(this@apply, minRowHeight = 30)
        }
      })
    }

    val tafTimelinePanel = TafTimelineDesktopPanel()

    val rawArea = JTextArea(3, 40).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.BOLD, 12.5f.toInt())
      border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
    }
    val rawScroll = JScrollPane(rawArea).apply {
      preferredSize = Dimension(120, 74)
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    }

    val southTafStack = JPanel(BorderLayout(6, 6)).apply {
      isOpaque = false
      add(tafTimelinePanel, BorderLayout.NORTH)
      add(rawScroll, BorderLayout.CENTER)
    }

    val centerSplit = JPanel(BorderLayout(10, 8)).apply {
      add(windRosePanel, BorderLayout.WEST)
      add(
        JScrollPane(table).apply {
          horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        },
        BorderLayout.CENTER,
      )
      add(southTafStack, BorderLayout.SOUTH)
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
      favRunwaysScroll.border = BorderFactory.createTitledBorder(tr(lang, "Избранные ВПП", "Favorite Runways", "Saýlanan UGZ-lar"))
      addFavRwyBtn.text = tr(lang, "+ ВПП", "+ RWY", "+ UGZ")

      if (lastTableLang != lang) {
        lastTableLang = lang
        tableModel.setColumnIdentifiers(tableColumnsFor(lang))
        table.columnModel.getColumn(0).preferredWidth = 135
        table.columnModel.getColumn(1).preferredWidth = 175
        table.columnModel.getColumn(2).preferredWidth = 220
        table.columnModel.getColumn(3).preferredWidth = 90
      }

      val w = st.weather
      val windPeakKt = maxOf(w.wind.speedKt, w.wind.gustKt ?: w.wind.speedKt)
      val visMeters = when {
        w.isCavok -> 10000
        else -> w.visibilityMeters
      }
      val xwPrimaryExceeded = st.alertConfig.isCrosswindExceeded(
        st.primaryRunwayCalc.crosswindKt,
        w.wind.gustKt?.let { g ->
          if (w.wind.speedKt > 0) st.primaryRunwayCalc.crosswindKt * (g.toDouble() / w.wind.speedKt.toDouble()) else null
        },
      )
      val xwRecipExceeded = st.alertConfig.isCrosswindExceeded(
        st.reciprocalRunwayCalc.crosswindKt,
        w.wind.gustKt?.let { g ->
          if (w.wind.speedKt > 0) st.reciprocalRunwayCalc.crosswindKt * (g.toDouble() / w.wind.speedKt.toDouble()) else null
        },
      )
      val dispatcherAlert = com.example.domain.RunwayBrakingAnalyzer.evaluateDispatcherAlert(
        weather = w,
        primaryRunwayDesignator = st.primaryRunwayCalc.designator,
        alertConfig = st.alertConfig,
        language = lang,
      )
      windBreached = (st.alertConfig.tableAlertsEnabled && windPeakKt >= st.alertConfig.tableWindAlertKt) ||
        xwPrimaryExceeded || xwRecipExceeded
      visBreached = (st.alertConfig.tableAlertsEnabled &&
        visMeters != null && visMeters <= st.alertConfig.tableVisibilityAlertMeters) ||
        dispatcherAlert.rvrMinimumAlert
      snowtamBreached = dispatcherAlert.snowtamBrakingAlert

      val alertReasons = buildList {
        if (st.alertConfig.tableAlertsEnabled && windPeakKt >= st.alertConfig.tableWindAlertKt) {
          add("${tr(lang, "Ветер", "Wind", "Şemal")} ≥ ${st.alertConfig.tableWindAlertKt} kt")
        }
        if (xwPrimaryExceeded || xwRecipExceeded) {
          val maxXwKt = maxOf(st.primaryRunwayCalc.crosswindKt, st.reciprocalRunwayCalc.crosswindKt)
          add("${tr(lang, "Бок. ветер", "Crosswind", "Gapdal şemal")} ${String.format(Locale.US, "%.1f", maxXwKt)} > ${st.alertConfig.maxCrosswindKt} kt")
        }
        if (st.alertConfig.tableAlertsEnabled && visMeters != null && visMeters <= st.alertConfig.tableVisibilityAlertMeters) {
          add("${tr(lang, "Видимость", "Vis", "Görüş")} ≤ ${st.alertConfig.tableVisibilityAlertMeters}m")
        }
        addAll(dispatcherAlert.reasons)
      }
      tableAlertBanner.isVisible = alertReasons.isNotEmpty()
      if (alertReasons.isNotEmpty()) {
        tableAlertBanner.background = Color(pal.tailwindNegative.red, pal.tailwindNegative.green, pal.tailwindNegative.blue, 34)
        tableAlertBanner.border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.tailwindNegative, 1),
          BorderFactory.createEmptyBorder(4, 10, 4, 10),
        )
        tableAlertLabel.foreground = pal.tailwindNegative
        tableAlertLabel.text = "⚠ ${tr(lang, "ПРЕВЫШЕНИЕ ПОРОГОВ", "THRESHOLD ALERT", "HOWP ÇÄKDEN GEÇDI")}: ${alertReasons.joinToString(" · ")}"
      }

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

      val curPair = st.activeRunwayPair
      val isCurRwyFav = st.favoriteRunways.any { fav ->
        fav.icao.equals(st.station.icao, ignoreCase = true) && (
          (fav.designator.equals(curPair.primaryDesignator, ignoreCase = true) && fav.normalizedHeading() == curPair.primaryHeadingDeg) ||
            (fav.designator.equals(curPair.reciprocalDesignator, ignoreCase = true) && fav.normalizedHeading() == curPair.reciprocalHeadingDeg)
          )
      }
      toggleActiveRunwayFavBtn.text = if (isCurRwyFav) {
        "★ ${tr(lang, "ВПП", "RWY", "UGZ")} ${curPair.primaryDesignator}"
      } else {
        "☆ ${tr(lang, "ВПП", "RWY", "UGZ")} ${curPair.primaryDesignator}"
      }
      toggleActiveRunwayFavBtn.putClientProperty("preserveForeground", true)
      toggleActiveRunwayFavBtn.foreground = if (isCurRwyFav) pal.metarAmber else pal.textPrimary
      favoriteRunwaysBar.removeAll()
      favoriteRunwaysBar.add(toggleActiveRunwayFavBtn)
      st.favoriteRunways.forEach { favRwy ->
        val isSelRwy = favRwy.icao.equals(st.station.icao, ignoreCase = true) && (
          (favRwy.designator.equals(curPair.primaryDesignator, ignoreCase = true) && favRwy.normalizedHeading() == curPair.primaryHeadingDeg) ||
            (favRwy.designator.equals(curPair.reciprocalDesignator, ignoreCase = true) && favRwy.normalizedHeading() == curPair.reciprocalHeadingDeg)
          )
        val noteText = if (favRwy.note.isNotBlank()) " · ${favRwy.note}" else ""
        val rwyChip = JButton("${if (isSelRwy) "★ " else ""}${favRwy.localizedChipLabel(lang)}$noteText").apply {
          font = Font("Consolas", if (isSelRwy) Font.BOLD else Font.PLAIN, 11)
          margin = Insets(2, 6, 2, 6)
          putClientProperty("preserveForeground", true)
          foreground = if (isSelRwy) pal.metarAmber else pal.textPrimary
          addActionListener { controller.selectFavoriteRunway(favRwy.id) }
        }
        val rmRwyBtn = JButton("×").apply {
          font = Font("Segoe UI", Font.BOLD, 11)
          margin = Insets(2, 4, 2, 4)
          toolTipText = tr(
            lang,
            "Удалить ВПП ${favRwy.designator} из избранного",
            "Remove RWY ${favRwy.designator} from favorites",
            "UGZ ${favRwy.designator} saýlananlardan aýyr",
          )
          addActionListener { controller.removeFavoriteRunway(favRwy.id) }
        }
        favoriteRunwaysBar.add(rwyChip)
        favoriteRunwaysBar.add(rmRwyBtn)
      }
      favoriteRunwaysBar.add(JLabel(" ICAO:"))
      favoriteRunwaysBar.add(rwyIcaoField)
      favoriteRunwaysBar.add(JLabel(tr(lang, " ВПП:", " RWY:", " UGZ:")))
      favoriteRunwaysBar.add(rwyDesField)
      favoriteRunwaysBar.add(JLabel(" °:"))
      favoriteRunwaysBar.add(rwyHdgField)
      favoriteRunwaysBar.add(JLabel(tr(lang, " Заметка:", " Note:", " Bellik:")))
      favoriteRunwaysBar.add(rwyNoteField)
      favoriteRunwaysBar.add(addFavRwyBtn)
      favoriteRunwaysBar.revalidate()
      favoriteRunwaysBar.repaint()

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
        selectedRunwayIndex = st.selectedRunwayPairIndex,
        alertConfig = st.alertConfig,
      ).forEach { row ->
        tableModel.addRow(row)
      }
      adjustWrappedTableRowHeights(table, minRowHeight = 30)
      val parsedTafForTimeline = com.example.domain.TafParser.parse(
        rawTafInput = st.weather.rawTaf,
        windUnit = st.windUnit,
        alertConfig = st.alertConfig,
        pressureUnit = st.pressureUnit,
        cloudAltitudeUnit = st.cloudAltitudeUnit,
        visibilityUnit = st.visibilityUnit,
        language = lang,
      )
      tafTimelinePanel.updateData(
        timeline = com.example.domain.TafParser.buildVisualTimeline(parsedTafForTimeline, st.alertConfig),
        pal = pal,
        lang = lang,
      )
      rawArea.background = pal.fieldBackground
      rawArea.foreground = pal.textPrimary
      rawArea.text = "${st.weather.rawMetar}\n${st.weather.rawTaf}"

      autoRefreshCheck.isSelected = st.autoRefreshEnabled
      autoRefreshCheck.text = tr(lang, "Автообновление METAR/TAF", "METAR/TAF Auto-Refresh", "METAR/TAF awtotäzeleme")
      tableRefreshNowBtn.text = if (st.isLoading) {
        tr(lang, "⟳ Загрузка…", "⟳ Loading…", "⟳ Ýüklenýär…")
      } else {
        tr(lang, "↻ Обновить", "↻ Refresh", "↻ Täzele")
      }
      tableRefreshNowBtn.isEnabled = true
      tableAutoRefreshBar.border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(if (st.autoRefreshEnabled) pal.borderStrong else pal.border, 1),
        BorderFactory.createEmptyBorder(3, 6, 3, 6),
      )

      val cdStr = AutoRefreshInterval.formatCountdown(
        nextRefreshEpochMs = st.nextAutoRefreshEpochMs,
        enabled = st.autoRefreshEnabled,
        language = lang,
      )
      val syncSuffix = st.lastAutoRefreshUtc?.let { " ($it)" }.orEmpty()
      tableCountdownLabel.text = if (st.autoRefreshEnabled && st.nextAutoRefreshEpochMs != null) {
        "${tr(lang, "След:", "Next:", "Indiki:")} $cdStr$syncSuffix"
      } else {
        "$cdStr$syncSuffix"
      }
      tableCountdownLabel.putClientProperty("preserveForeground", true)
      tableCountdownLabel.foreground = if (st.autoRefreshEnabled) pal.headwindPositive else pal.textMuted

      DesktopThemeHelper.applyThemeTree(root, pal)
      tableAutoRefreshBar.background = pal.panelSurface
      val resolvedTableInterval = st.resolvedAutoRefreshInterval()
      intervalButtons.forEach { (interval, btn) ->
        btn.text = interval.localizedLabel(lang)
        val isSel = interval == resolvedTableInterval
        btn.putClientProperty("preserveBackground", true)
        btn.putClientProperty("preserveForeground", true)
        btn.background = if (isSel && st.autoRefreshEnabled) pal.buttonActiveBackground else pal.buttonBackground
        btn.foreground = if (isSel && st.autoRefreshEnabled) pal.metarAmber else pal.textPrimary
        btn.border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(if (isSel) pal.metarAmber else pal.border, if (isSel) 2 else 1),
          BorderFactory.createEmptyBorder(3, 8, 3, 8),
        )
      }
      updateTableVoiceBar(pal, lang)
      table.repaint()
    }

    val countdownTimer = javax.swing.Timer(1000) {
      val st = controller.state
      val lang = st.appLanguage
      val pal = st.palette
      val cdStr = AutoRefreshInterval.formatCountdown(
        nextRefreshEpochMs = st.nextAutoRefreshEpochMs,
        enabled = st.autoRefreshEnabled,
        language = lang,
      )
      val syncSuffix = st.lastAutoRefreshUtc?.let { " ($it)" }.orEmpty()
      tableCountdownLabel.text = if (st.autoRefreshEnabled && st.nextAutoRefreshEpochMs != null) {
        "${tr(lang, "След:", "Next:", "Indiki:")} $cdStr$syncSuffix"
      } else {
        "$cdStr$syncSuffix"
      }
      tableCountdownLabel.foreground = if (st.autoRefreshEnabled) pal.headwindPositive else pal.textMuted
    }.apply { start() }

    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        countdownTimer.stop()
        controller.removeListener(listener)
      }
    })

    dialog.contentPane = root
    dialog.isVisible = true
  }

  internal fun buildDecodedTokenCard(
    item: com.example.domain.DecodedCodeItem,
    pal: DesktopPalette,
  ): JPanel {
    val accentColor = when (item.severity) {
      DecodedTokenSeverity.HAZARD -> pal.tailwindNegative
      DecodedTokenSeverity.CAUTION -> pal.metarAmber
      DecodedTokenSeverity.NORMAL -> pal.headwindPositive
    }
    val cardBg = when (item.severity) {
      DecodedTokenSeverity.HAZARD -> pal.secondaryFieldBackground
      DecodedTokenSeverity.CAUTION -> pal.secondaryFieldBackground
      DecodedTokenSeverity.NORMAL -> pal.panelSurface
    }
    val borderColor = if (item.severity == DecodedTokenSeverity.NORMAL) pal.border else accentColor

    val outer = JPanel(BorderLayout(8, 0)).apply {
      isOpaque = true
      putClientProperty("preserveBackground", true)
      background = cardBg
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(borderColor, 1),
        BorderFactory.createMatteBorder(0, 4, 0, 0, accentColor),
      )
    }

    val body = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      border = BorderFactory.createEmptyBorder(7, 10, 7, 10)
    }

    val topRow = JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      alignmentX = Component.LEFT_ALIGNMENT
    }
    val codePill = JPanel(BorderLayout()).apply {
      isOpaque = true
      putClientProperty("preserveBackground", true)
      background = pal.fieldBackground
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.borderStrong, 1),
        BorderFactory.createEmptyBorder(2, 7, 2, 7),
      )
      add(
        JLabel(item.rawCode).apply {
          font = Font("Consolas", Font.BOLD, 12.5f.toInt())
          putClientProperty("preserveForeground", true)
          foreground = pal.metarAmber
        },
        BorderLayout.CENTER,
      )
    }
    val categoryLbl = JLabel(item.category.uppercase()).apply {
      font = Font("Segoe UI", Font.BOLD, 10.5f.toInt())
      putClientProperty("preserveForeground", true)
      foreground = if (item.severity == DecodedTokenSeverity.NORMAL) pal.textSecondary else accentColor
    }
    topRow.add(codePill)
    topRow.add(categoryLbl)

    val shortValueArea = createWrappedCardText(
      text = item.shortValue,
      fontSpec = Font("Segoe UI", Font.BOLD, 13),
      fg = pal.textPrimary,
    ).apply {
      alignmentX = Component.LEFT_ALIGNMENT
    }

    val detailArea = createWrappedCardText(
      text = item.fullExplanation,
      fontSpec = Font("Segoe UI", Font.PLAIN, 12),
      fg = pal.textSecondary,
      themeRole = "secondary",
    ).apply {
      alignmentX = Component.LEFT_ALIGNMENT
    }

    body.add(topRow)
    body.add(Box.createVerticalStrut(3))
    body.add(shortValueArea)
    body.add(Box.createVerticalStrut(2))
    body.add(detailArea)
    outer.add(body, BorderLayout.CENTER)
    return outer
  }

  private fun buildDecodedSectionBlock(
    sectionHeader: String,
    result: com.example.domain.DecodedMessageResult,
    pal: DesktopPalette,
    lang: AppLanguage,
  ): JPanel {
    val block = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      alignmentX = Component.LEFT_ALIGNMENT
    }
    val hdr = JLabel(sectionHeader).apply {
      font = Font("Segoe UI", Font.BOLD, 13)
      putClientProperty("themeRole", "amber")
      foreground = pal.metarAmber
      alignmentX = Component.LEFT_ALIGNMENT
    }
    block.add(hdr)
    block.add(Box.createVerticalStrut(5))

    // Plain-language open summary box (matches Android)
    val summaryCard = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = true
      putClientProperty("preserveBackground", true)
      background = pal.fieldBackground
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(pal.metarAmber, 1),
        BorderFactory.createEmptyBorder(8, 10, 8, 10),
      )
      alignmentX = Component.LEFT_ALIGNMENT
    }
    val summaryTitle = JLabel(
      tr(lang, "ТЕКСТОВАЯ РАСШИФРОВКА (ОТКРЫТЫЙ ВИД):", "PLAIN-LANGUAGE DECODING:", "AÇYK TEKST DEKODERI:"),
    ).apply {
      font = Font("Segoe UI", Font.BOLD, 10.5f.toInt())
      putClientProperty("themeRole", "amber")
      foreground = pal.metarAmber
      alignmentX = Component.LEFT_ALIGNMENT
    }
    val summaryBody = createWrappedCardText(
      text = result.plainSummaryParagraph,
      fontSpec = Font("Segoe UI", Font.PLAIN, 13),
      fg = pal.textPrimary,
    ).apply {
      alignmentX = Component.LEFT_ALIGNMENT
    }
    summaryCard.add(summaryTitle)
    summaryCard.add(Box.createVerticalStrut(4))
    summaryCard.add(summaryBody)
    block.add(summaryCard)
    block.add(Box.createVerticalStrut(8))

    result.items.forEach { item ->
      val card = buildDecodedTokenCard(item, pal).apply {
        alignmentX = Component.LEFT_ALIGNMENT
      }
      block.add(card)
      block.add(Box.createVerticalStrut(6))
    }
    return block
  }

  fun showDecoderDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val initPal = st.palette
    val initLang = st.appLanguage
    val dialog = JDialog(
      owner,
      "${tr(initLang, "Открытый декодер METAR / TAF", "METAR / TAF Decoder", "Açyk METAR / TAF dekoderi")} · ${st.station.icao}",
      false,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    fitDialogToScreen(dialog, owner, 860, 640)

    var selectedScope = 0 // 0 = ALL, 1 = METAR, 2 = TAF
    var syncingRaw = false
    val rawMetarField = JTextArea(st.weather.rawMetar, 2, 40).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.BOLD, 12)
      border = BorderFactory.createEmptyBorder(5, 7, 5, 7)
    }
    val rawTafField = JTextArea(st.weather.rawTaf, 2, 40).apply {
      lineWrap = true
      wrapStyleWord = true
      font = Font("Consolas", Font.BOLD, 12)
      border = BorderFactory.createEmptyBorder(5, 7, 5, 7)
    }

    val allScopeBtn = JButton("METAR + TAF")
    val metarScopeBtn = JButton("METAR")
    val tafScopeBtn = JButton("TAF")
    val reportBtn = JButton()
    val imcSampleBtn = JButton()
    val copyFullBtn = JButton()
    val closeBtn = JButton()

    val rawMetarLbl = JLabel()
    val rawTafLbl = JLabel()
    val cardsColumn = ScrollableCardColumn(unitIncrementPx = 30).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 10, 10)
    }
    val cardsScroll = JScrollPane(cardsColumn).apply {
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    }

    val rawMetarPanel = JPanel(BorderLayout(4, 2)).apply {
      isOpaque = false
      add(rawMetarLbl, BorderLayout.NORTH)
      add(
        JScrollPane(rawMetarField).apply {
          preferredSize = Dimension(120, 52)
          horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        },
        BorderLayout.CENTER,
      )
    }
    val rawTafPanel = JPanel(BorderLayout(4, 2)).apply {
      isOpaque = false
      add(rawTafLbl, BorderLayout.NORTH)
      add(
        JScrollPane(rawTafField).apply {
          preferredSize = Dimension(120, 56)
          horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        },
        BorderLayout.CENTER,
      )
    }

    val controlsBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4))
    val inputsStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      border = BorderFactory.createEmptyBorder(4, 10, 6, 10)
      add(rawMetarPanel)
      add(Box.createVerticalStrut(4))
      add(rawTafPanel)
    }

    controlsBar.add(allScopeBtn)
    controlsBar.add(metarScopeBtn)
    controlsBar.add(tafScopeBtn)
    controlsBar.add(reportBtn)
    controlsBar.add(imcSampleBtn)

    val headerContainer = JPanel(BorderLayout(4, 4)).apply {
      add(controlsBar, BorderLayout.NORTH)
      add(inputsStack, BorderLayout.CENTER)
    }

    fun rebuildDecodedCards() {
      val curState = controller.state
      val pal = curState.palette
      val lang = curState.appLanguage
      val curSt = curState.station
      val metarRes = MetarTafDecoder.decodeMetar(rawMetarField.text, curSt, lang)
      val tafRes = MetarTafDecoder.decodeTaf(rawTafField.text, curSt, lang)

      dialog.title = "${tr(lang, "Открытый декодер METAR / TAF", "METAR / TAF Decoder", "Açyk METAR / TAF dekoderi")} · ${curSt.icao}"
      reportBtn.text = tr(lang, "Сводка ${curSt.icao}", "${curSt.icao} Report", "${curSt.icao} hasabaty")
      imcSampleBtn.text = tr(lang, "Пример со СМУ", "IMC Sample", "Çylş. mysal")
      copyFullBtn.text = tr(lang, "Копировать расшифровку", "Copy Full Decoding", "Doly dekoderi göçür")
      closeBtn.text = tr(lang, "Закрыть", "Close", "Ýap")
      rawMetarLbl.text = tr(lang, "Код METAR (вставьте любой):", "Raw METAR (paste any):", "METAR kody (islendik goýuň):")
      rawTafLbl.text = tr(lang, "Код TAF (вставьте любой):", "Raw TAF (paste any):", "TAF kody (islendik goýuň):")

      rawMetarPanel.isVisible = selectedScope != 2
      rawTafPanel.isVisible = selectedScope != 1

      cardsColumn.background = pal.bezelSurface
      cardsColumn.removeAll()
      val grpUnit = tr(lang, "групп", "groups", "topar")
      if (selectedScope != 2) {
        cardsColumn.add(
          buildDecodedSectionBlock(
            sectionHeader = "METAR · ${metarRes.items.size} $grpUnit",
            result = metarRes,
            pal = pal,
            lang = lang,
          ),
        )
      }
      if (selectedScope != 1) {
        if (selectedScope == 0) {
          cardsColumn.add(Box.createVerticalStrut(10))
        }
        cardsColumn.add(
          buildDecodedSectionBlock(
            sectionHeader = "TAF · ${tafRes.items.size} $grpUnit",
            result = tafRes,
            pal = pal,
            lang = lang,
          ),
        )
      }
      cardsColumn.revalidate()
      cardsColumn.repaint()
      SwingUtilities.invokeLater {
        cardsScroll.verticalScrollBar.value = 0
      }

      DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
      listOf(allScopeBtn to (selectedScope == 0), metarScopeBtn to (selectedScope == 1), tafScopeBtn to (selectedScope == 2)).forEach { (btn, active) ->
        btn.putClientProperty("preserveForeground", active)
        if (active) btn.foreground = pal.metarAmber
        DesktopThemeHelper.styleButton(btn, pal, isActive = active, accentBorder = if (active) pal.metarAmber else null)
      }
    }

    allScopeBtn.addActionListener { selectedScope = 0; rebuildDecodedCards() }
    metarScopeBtn.addActionListener { selectedScope = 1; rebuildDecodedCards() }
    tafScopeBtn.addActionListener { selectedScope = 2; rebuildDecodedCards() }

    reportBtn.addActionListener {
      val cur = controller.state.weather
      syncingRaw = true
      rawMetarField.text = cur.rawMetar
      rawTafField.text = cur.rawTaf
      syncingRaw = false
      rebuildDecodedCards()
    }
    imcSampleBtn.addActionListener {
      val icao = controller.state.station.icao
      syncingRaw = true
      rawMetarField.text = "METAR $icao 301130Z 25022G34KT 220V290 0600 R35L/0450U +TSRA BKN008CB OVC020 14/13 Q0998 WS R35L WIND 250/22KT"
      rawTafField.text = "TAF $icao 301100Z 3012/3112 24018G28KT 2000 -TSRA BKN010CB TEMPO 3012/3018 0500 +TSGR SQ BKN005CB TX16/3012Z TN08/3103Z"
      syncingRaw = false
      rebuildDecodedCards()
    }
    copyFullBtn.addActionListener {
      val cur = controller.state
      val text = MetarTafDecoder.formatPlainTextReport(rawMetarField.text, rawTafField.text, cur.station, cur.appLanguage)
      Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
    closeBtn.addActionListener { dialog.dispose() }

    val docListener = object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) { if (!syncingRaw) rebuildDecodedCards() }
      override fun removeUpdate(e: DocumentEvent?) { if (!syncingRaw) rebuildDecodedCards() }
      override fun changedUpdate(e: DocumentEvent?) { if (!syncingRaw) rebuildDecodedCards() }
    }
    rawMetarField.document.addDocumentListener(docListener)
    rawTafField.document.addDocumentListener(docListener)

    var lastStationKey = "${st.station.icao}|${st.weather.rawMetar}|${st.weather.rawTaf}"
    val stateListener: (DesktopUiState) -> Unit = { nextState ->
      val key = "${nextState.station.icao}|${nextState.weather.rawMetar}|${nextState.weather.rawTaf}"
      if (key != lastStationKey) {
        lastStationKey = key
        syncingRaw = true
        rawMetarField.text = nextState.weather.rawMetar
        rawTafField.text = nextState.weather.rawTaf
        syncingRaw = false
      }
      rebuildDecodedCards()
    }
    controller.addListener(stateListener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(stateListener)
      }
    })

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(headerContainer, BorderLayout.NORTH)
    dialog.contentPane.add(cardsScroll, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
        add(copyFullBtn)
        add(closeBtn)
      },
      BorderLayout.SOUTH,
    )
    rebuildDecodedCards()
    dialog.isVisible = true
  }

  private fun formatCleanCalcNumber(value: Double, decimals: Int = 2): String {
    val raw = String.format(Locale.US, "%.${decimals}f", value)
    return if ('.' in raw) raw.trimEnd('0').trimEnd('.') else raw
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
        "Калькулятор-конвертер (Давление · Скорость · Дистанция · Угол · Температура)",
        "Unit Calculator (Pressure · Speed · Distance · Angle · Temperature)",
        "Kalkulýator-öwüriji (Basyş · Tizlik · Uzaklyk · Gradus · Temperatura)",
      ),
      true,
    )
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    fitDialogToScreen(dialog, owner, 760, 680)

    val initialQnh = st.weather.qnhHpa?.toDouble() ?: 1013.25
    val initialKt = UnitConverter.extractFirstWindSpeedKt(st.weather.rawMetar) ?: st.weather.wind.speedKt.toDouble()
    val initialDistM = (st.weather.visibilityMeters ?: st.station.elevationMeters).toDouble()
    val initialDeg = (st.station.runways.firstOrNull()?.primaryHeadingDeg ?: st.weather.wind.directionDeg ?: 0).toDouble()
    val initialTempC = (st.weather.temperatureC ?: 15).toDouble()

    // Pressure fields
    val qnhHpaField = JTextField(formatCleanCalcNumber(initialQnh, 2), 10)
    val qnhInHgField = JTextField(formatCleanCalcNumber(UnitConverter.convertHpaToInHg(initialQnh), 2), 10)
    val elevField = JTextField(st.station.elevationMeters.toString(), 8)

    // Speed fields (kt, m/s, km/h, mph)
    val speedKtField = JTextField(formatCleanCalcNumber(initialKt, 1), 8)
    val speedMpsField = JTextField(formatCleanCalcNumber(UnitConverter.convertSpeedAdvanced(initialKt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.MPS), 1), 8)
    val speedKphField = JTextField(formatCleanCalcNumber(UnitConverter.convertSpeedAdvanced(initialKt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.KPH), 1), 8)
    val speedMphField = JTextField(formatCleanCalcNumber(UnitConverter.convertSpeedAdvanced(initialKt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.MPH), 1), 8)

    // Distance fields (m, ft, km, NM, SM)
    val distMetersField = JTextField(formatCleanCalcNumber(initialDistM, 1), 10)
    val distFeetField = JTextField(formatCleanCalcNumber(UnitConverter.convertLength(initialDistM, LengthUnit.METERS, LengthUnit.FEET), 1), 10)
    val distKmField = JTextField(formatCleanCalcNumber(UnitConverter.convertLength(initialDistM, LengthUnit.METERS, LengthUnit.KILOMETERS), 3), 10)
    val distNmField = JTextField(formatCleanCalcNumber(UnitConverter.convertLength(initialDistM, LengthUnit.METERS, LengthUnit.NAUTICAL_MILES), 3), 10)
    val distSmField = JTextField(formatCleanCalcNumber(UnitConverter.convertLength(initialDistM, LengthUnit.METERS, LengthUnit.STATUTE_MILES), 3), 10)

    // Angle fields (degrees, radians)
    val angleDegField = JTextField(formatCleanCalcNumber(initialDeg, 1), 10)
    val angleRadField = JTextField(formatCleanCalcNumber(UnitConverter.convertAngle(initialDeg, AngleUnit.DEGREES, AngleUnit.RADIANS), 4), 10)

    // Temperature fields (°C, °F, K)
    val tempCField = JTextField(formatCleanCalcNumber(initialTempC, 1), 10)
    val tempFField = JTextField(formatCleanCalcNumber(UnitConverter.convertTemperature(initialTempC, TemperatureUnit.CELSIUS, TemperatureUnit.FAHRENHEIT), 1), 10)
    val tempKField = JTextField(formatCleanCalcNumber(UnitConverter.convertTemperature(initialTempC, TemperatureUnit.CELSIUS, TemperatureUnit.KELVIN), 2), 10)

    val qfeResultLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 14),
      fg = pal.accentCyan,
      themeRole = "cyan",
    )
    val isaDiffLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.PLAIN, 12),
      fg = pal.textSecondary,
      themeRole = "secondary",
    )
    val speedSummaryLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 13),
      fg = pal.accentCyan,
      themeRole = "cyan",
    )
    val distSummaryLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 13),
      fg = pal.accentCyan,
      themeRole = "cyan",
    )
    val angleSummaryLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 13),
      fg = pal.accentCyan,
      themeRole = "cyan",
    )
    val tempSummaryLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 13),
      fg = pal.accentCyan,
      themeRole = "cyan",
    )

    var updating = false
    var autoSyncMetar = true
    var activeField: JTextField = qnhHpaField

    fun updateDerived(qnhHpa: Double, curLang: AppLanguage = controller.state.appLanguage) {
      val elevM = elevField.text.trim().toIntOrNull() ?: controller.state.station.elevationMeters
      val qfeHpa = UnitConverter.computeQfeFromQnhHpa(qnhHpa, elevM)
      val qfeInHg = UnitConverter.convertHpaToInHg(qfeHpa)
      val qfeMm = UnitConverter.convertHpaToMmHg(qfeHpa.roundToInt())
      val qnhMm = UnitConverter.convertHpaToMmHg(qnhHpa.roundToInt())
      qfeResultLabel.text = when (curLang) {
        AppLanguage.RU -> String.format(Locale.US, "QFE (%d м): %.1f гПа · %.2f inHg · %d мм рт.ст.", elevM, qfeHpa, qfeInHg, qfeMm)
        AppLanguage.EN -> String.format(Locale.US, "QFE (%d m): %.1f hPa · %.2f inHg · %d mmHg", elevM, qfeHpa, qfeInHg, qfeMm)
        AppLanguage.TK -> String.format(Locale.US, "QFE (%d m): %.1f gPa · %.2f inHg · %d mm.s.s.", elevM, qfeHpa, qfeInHg, qfeMm)
      }
      val deltaIsa = qnhHpa - 1013.25
      val sign = if (deltaIsa >= 0) "+" else ""
      isaDiffLabel.text = when (curLang) {
        AppLanguage.RU -> String.format(Locale.US, "QNH: %d мм рт.ст. · Отклонение от ISA (1013.25): %s%.2f гПа", qnhMm, sign, deltaIsa)
        AppLanguage.EN -> String.format(Locale.US, "QNH: %d mmHg · ISA Deviation (1013.25): %s%.2f hPa", qnhMm, sign, deltaIsa)
        AppLanguage.TK -> String.format(Locale.US, "QNH: %d mm.s.s. · ISA gyşarmasy (1013.25): %s%.2f gPa", qnhMm, sign, deltaIsa)
      }
    }

    fun updateSpeedFromKt(kt: Double, exclude: JTextField? = null, curLang: AppLanguage = controller.state.appLanguage) {
      val mps = UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.MPS)
      val kph = UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.KPH)
      val mph = UnitConverter.convertSpeedAdvanced(kt, SpeedCalcUnit.KNOTS, SpeedCalcUnit.MPH)
      updating = true
      if (exclude !== speedKtField) speedKtField.text = formatCleanCalcNumber(kt, 1)
      if (exclude !== speedMpsField) speedMpsField.text = formatCleanCalcNumber(mps, 1)
      if (exclude !== speedKphField) speedKphField.text = formatCleanCalcNumber(kph, 1)
      if (exclude !== speedMphField) speedMphField.text = formatCleanCalcNumber(mph, 1)
      speedSummaryLabel.text = String.format(
        Locale.US,
        "%.1f %s  =  %.1f %s  =  %.1f %s  =  %.1f %s",
        kt,
        WindSpeedUnit.KT.localizedLabel(curLang),
        mps,
        WindSpeedUnit.MPS.localizedLabel(curLang),
        kph,
        WindSpeedUnit.KPH.localizedLabel(curLang),
        mph,
        SpeedCalcUnit.MPH.label,
      )
      updating = false
    }

    fun updateDistanceFromMeters(meters: Double, exclude: JTextField? = null) {
      val ft = UnitConverter.convertLength(meters, LengthUnit.METERS, LengthUnit.FEET)
      val km = UnitConverter.convertLength(meters, LengthUnit.METERS, LengthUnit.KILOMETERS)
      val nm = UnitConverter.convertLength(meters, LengthUnit.METERS, LengthUnit.NAUTICAL_MILES)
      val sm = UnitConverter.convertLength(meters, LengthUnit.METERS, LengthUnit.STATUTE_MILES)
      updating = true
      if (exclude !== distMetersField) distMetersField.text = formatCleanCalcNumber(meters, 1)
      if (exclude !== distFeetField) distFeetField.text = formatCleanCalcNumber(ft, 1)
      if (exclude !== distKmField) distKmField.text = formatCleanCalcNumber(km, 3)
      if (exclude !== distNmField) distNmField.text = formatCleanCalcNumber(nm, 3)
      if (exclude !== distSmField) distSmField.text = formatCleanCalcNumber(sm, 3)
      distSummaryLabel.text = "${formatCleanCalcNumber(meters, 1)} м = ${formatCleanCalcNumber(ft, 1)} ft = ${formatCleanCalcNumber(km, 3)} km = ${formatCleanCalcNumber(nm, 3)} NM = ${formatCleanCalcNumber(sm, 3)} SM"
      updating = false
    }

    fun updateAngleFromDeg(deg: Double, exclude: JTextField? = null, curLang: AppLanguage = controller.state.appLanguage) {
      val rad = UnitConverter.convertAngle(deg, AngleUnit.DEGREES, AngleUnit.RADIANS)
      val recip = UnitConverter.reciprocalCourse(deg)
      updating = true
      if (exclude !== angleDegField) angleDegField.text = formatCleanCalcNumber(deg, 1)
      if (exclude !== angleRadField) angleRadField.text = formatCleanCalcNumber(rad, 4)
      val recipWord = tr(curLang, "Обратный ±180°", "Reciprocal ±180°", "Ters ugur ±180°")
      angleSummaryLabel.text = "${formatCleanCalcNumber(deg, 2)}° = ${formatCleanCalcNumber(rad, 4)} rad · $recipWord: ${String.format(Locale.US, "%03.0f°", recip)}"
      updating = false
    }

    fun updateTempFromCelsius(c: Double, exclude: JTextField? = null) {
      val f = UnitConverter.convertTemperature(c, TemperatureUnit.CELSIUS, TemperatureUnit.FAHRENHEIT)
      val k = UnitConverter.convertTemperature(c, TemperatureUnit.CELSIUS, TemperatureUnit.KELVIN)
      updating = true
      if (exclude !== tempCField) tempCField.text = formatCleanCalcNumber(c, 1)
      if (exclude !== tempFField) tempFField.text = formatCleanCalcNumber(f, 1)
      if (exclude !== tempKField) tempKField.text = formatCleanCalcNumber(k, 2)
      tempSummaryLabel.text = "${formatCleanCalcNumber(c, 1)} °C  =  ${formatCleanCalcNumber(f, 1)} °F  =  ${formatCleanCalcNumber(k, 2)} K"
      updating = false
    }

    fun syncFromHpaInput(markManual: Boolean = false) {
      if (updating) return
      val hpa = qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
      if (markManual) autoSyncMetar = false
      updating = true
      qnhInHgField.text = formatCleanCalcNumber(UnitConverter.convertHpaToInHg(hpa), 2)
      updateDerived(hpa)
      updating = false
    }

    fun syncFromInHgInput(markManual: Boolean = false) {
      if (updating) return
      val inhg = qnhInHgField.text.trim().replace(',', '.').toDoubleOrNull() ?: return
      if (markManual) autoSyncMetar = false
      val hpa = UnitConverter.convertInHgToHpa(inhg)
      updating = true
      qnhHpaField.text = formatCleanCalcNumber(hpa, 2)
      updateDerived(hpa)
      updating = false
    }

    listOf(
      qnhHpaField, qnhInHgField, elevField,
      speedKtField, speedMpsField, speedKphField, speedMphField,
      distMetersField, distFeetField, distKmField, distNmField, distSmField,
      angleDegField, angleRadField,
      tempCField, tempFField, tempKField,
    ).forEach { tf ->
      tf.font = Font("Consolas", Font.BOLD, 13)
      tf.addFocusListener(object : java.awt.event.FocusAdapter() {
        override fun focusGained(e: java.awt.event.FocusEvent?) {
          activeField = tf
        }
      })
    }

    fun JTextField.onNumericChange(action: (Double) -> Unit) {
      document.addDocumentListener(object : DocumentListener {
        private fun handle() {
          if (updating) return
          val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return
          autoSyncMetar = false
          action(v)
        }
        override fun insertUpdate(e: DocumentEvent?) = handle()
        override fun removeUpdate(e: DocumentEvent?) = handle()
        override fun changedUpdate(e: DocumentEvent?) = Unit
      })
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
        qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull()?.let { updateDerived(it) }
      }
      override fun removeUpdate(e: DocumentEvent?) {
        qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull()?.let { updateDerived(it) }
      }
      override fun changedUpdate(e: DocumentEvent?) {
        qnhHpaField.text.trim().replace(',', '.').toDoubleOrNull()?.let { updateDerived(it) }
      }
    })

    speedKtField.onNumericChange { updateSpeedFromKt(it, exclude = speedKtField) }
    speedMpsField.onNumericChange { updateSpeedFromKt(UnitConverter.convertSpeedAdvanced(it, SpeedCalcUnit.MPS, SpeedCalcUnit.KNOTS), exclude = speedMpsField) }
    speedKphField.onNumericChange { updateSpeedFromKt(UnitConverter.convertSpeedAdvanced(it, SpeedCalcUnit.KPH, SpeedCalcUnit.KNOTS), exclude = speedKphField) }
    speedMphField.onNumericChange { updateSpeedFromKt(UnitConverter.convertSpeedAdvanced(it, SpeedCalcUnit.MPH, SpeedCalcUnit.KNOTS), exclude = speedMphField) }

    distMetersField.onNumericChange { updateDistanceFromMeters(it, exclude = distMetersField) }
    distFeetField.onNumericChange { updateDistanceFromMeters(UnitConverter.convertLength(it, LengthUnit.FEET, LengthUnit.METERS), exclude = distFeetField) }
    distKmField.onNumericChange { updateDistanceFromMeters(UnitConverter.convertLength(it, LengthUnit.KILOMETERS, LengthUnit.METERS), exclude = distKmField) }
    distNmField.onNumericChange { updateDistanceFromMeters(UnitConverter.convertLength(it, LengthUnit.NAUTICAL_MILES, LengthUnit.METERS), exclude = distNmField) }
    distSmField.onNumericChange { updateDistanceFromMeters(UnitConverter.convertLength(it, LengthUnit.STATUTE_MILES, LengthUnit.METERS), exclude = distSmField) }

    angleDegField.onNumericChange { updateAngleFromDeg(it, exclude = angleDegField) }
    angleRadField.onNumericChange { updateAngleFromDeg(UnitConverter.convertAngle(it, AngleUnit.RADIANS, AngleUnit.DEGREES), exclude = angleRadField) }

    tempCField.onNumericChange { updateTempFromCelsius(it, exclude = tempCField) }
    tempFField.onNumericChange { updateTempFromCelsius(UnitConverter.convertTemperature(it, TemperatureUnit.FAHRENHEIT, TemperatureUnit.CELSIUS), exclude = tempFField) }
    tempKField.onNumericChange { updateTempFromCelsius(UnitConverter.convertTemperature(it, TemperatureUnit.KELVIN, TemperatureUnit.CELSIUS), exclude = tempKField) }

    // Tab 1: Pressure
    val pressPanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = pal.panelSurface
    }
    val gbc = GridBagConstraints().apply {
      insets = Insets(5, 5, 5, 5)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0
    pressPanel.add(JLabel(tr(lang, "QNH (гПа / hPa):", "QNH (hPa):", "QNH (gPa):")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    pressPanel.add(qnhHpaField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    pressPanel.add(JButton(tr(lang, "Из METAR", "From METAR", "METAR-dan")).apply {
      addActionListener {
        autoSyncMetar = true
        val curQnh = controller.state.weather.qnhHpa?.toDouble() ?: 1013.25
        updating = true
        qnhHpaField.text = formatCleanCalcNumber(curQnh, 2)
        qnhInHgField.text = formatCleanCalcNumber(UnitConverter.convertHpaToInHg(curQnh), 2)
        elevField.text = controller.state.station.elevationMeters.toString()
        updateDerived(curQnh)
        updating = false
      }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.0
    pressPanel.add(JLabel("Altimeter (inHg):"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    pressPanel.add(qnhInHgField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    pressPanel.add(JButton("STD 1013").apply {
      addActionListener {
        autoSyncMetar = false
        qnhHpaField.text = "1013.25"
        syncFromHpaInput(markManual = true)
      }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.0
    pressPanel.add(JLabel(tr(lang, "Превышение (м):", "Elevation (m):", "Belentlik (m):")), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0
    pressPanel.add(elevField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0
    pressPanel.add(JButton(tr(lang, "Пересчёт QFE", "Recalc QFE", "QFE hasapla")).apply {
      addActionListener { syncFromHpaInput(markManual = false) }
    }, gbc)

    gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 3
    pressPanel.add(qfeResultLabel, gbc)
    gbc.gridy = 4
    pressPanel.add(isaDiffLabel, gbc)
    gbc.gridy = 5
    pressPanel.add(
      JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 4)).apply {
        isOpaque = false
        add(JLabel(tr(lang, "Единицы давления:", "Board pressure:", "Tablo basyşy:")))
        add(JButton(tr(lang, "hPa (гПа)", "hPa", "gPa")).apply {
          addActionListener { controller.setPressureUnit(PressureUnit.HPA) }
        })
        add(JButton(tr(lang, "inHg (дюймы)", "inHg", "inHg")).apply {
          addActionListener { controller.setPressureUnit(PressureUnit.INHG) }
        })
      },
      gbc,
    )

    // Tab 2: Speed (kt, m/s, km/h, mph)
    val speedPanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = pal.panelSurface
    }
    val sgbc = GridBagConstraints().apply {
      insets = Insets(5, 5, 5, 5)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    sgbc.gridx = 0; sgbc.gridy = 0; sgbc.weightx = 0.0
    speedPanel.add(JLabel(tr(lang, "Узлы (kt):", "Knots (kt):", "Uzel (kt):")), sgbc)
    sgbc.gridx = 1; sgbc.weightx = 1.0
    speedPanel.add(speedKtField, sgbc)
    sgbc.gridx = 2; sgbc.weightx = 0.0
    speedPanel.add(JButton("METAR").apply {
      addActionListener {
        val kt = UnitConverter.extractFirstWindSpeedKt(controller.state.weather.rawMetar)
          ?: controller.state.weather.wind.speedKt.toDouble()
        updateSpeedFromKt(kt)
      }
    }, sgbc)

    sgbc.gridx = 0; sgbc.gridy = 1; sgbc.weightx = 0.0
    speedPanel.add(JLabel(tr(lang, "М/с (m/s):", "m/s:", "m/s:")), sgbc)
    sgbc.gridx = 1; sgbc.weightx = 1.0
    speedPanel.add(speedMpsField, sgbc)
    sgbc.gridx = 2; sgbc.weightx = 0.0
    speedPanel.add(JButton("TAF").apply {
      val tafKt = UnitConverter.extractFirstWindSpeedKt(controller.state.weather.rawTaf)
      isEnabled = tafKt != null
      addActionListener {
        val k = UnitConverter.extractFirstWindSpeedKt(controller.state.weather.rawTaf) ?: return@addActionListener
        updateSpeedFromKt(k)
      }
    }, sgbc)

    sgbc.gridx = 0; sgbc.gridy = 2; sgbc.weightx = 0.0
    speedPanel.add(JLabel(tr(lang, "Км/ч (km/h):", "km/h:", "km/sag:")), sgbc)
    sgbc.gridx = 1; sgbc.weightx = 1.0
    speedPanel.add(speedKphField, sgbc)
    sgbc.gridx = 2; sgbc.weightx = 0.0
    speedPanel.add(JButton(tr(lang, "Сброс 0", "Zero", "Nol")).apply {
      addActionListener { updateSpeedFromKt(0.0) }
    }, sgbc)

    sgbc.gridx = 0; sgbc.gridy = 3; sgbc.weightx = 0.0
    speedPanel.add(JLabel("mph:"), sgbc)
    sgbc.gridx = 1; sgbc.weightx = 1.0
    speedPanel.add(speedMphField, sgbc)

    sgbc.gridx = 0; sgbc.gridy = 4; sgbc.gridwidth = 3
    speedPanel.add(speedSummaryLabel, sgbc)
    sgbc.gridy = 5
    speedPanel.add(
      JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 4)).apply {
        isOpaque = false
        add(JLabel(tr(lang, "Единицы ветра:", "Board wind:", "Tablo şemaly:")))
        WindSpeedUnit.entries.forEach { wUnit ->
          add(JButton(wUnit.localizedLabel(lang)).apply {
            addActionListener { controller.setWindUnit(wUnit) }
          })
        }
      },
      sgbc,
    )

    // Tab 3: Distance (m, ft, km, NM, SM)
    val distPanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = pal.panelSurface
    }
    val dgbc = GridBagConstraints().apply {
      insets = Insets(4, 5, 4, 5)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    dgbc.gridx = 0; dgbc.gridy = 0; dgbc.weightx = 0.0
    distPanel.add(JLabel(tr(lang, "Метры (m):", "Meters (m):", "Metr (m):")), dgbc)
    dgbc.gridx = 1; dgbc.weightx = 1.0
    distPanel.add(distMetersField, dgbc)
    dgbc.gridx = 2; dgbc.weightx = 0.0
    distPanel.add(JButton("MOR METAR").apply {
      addActionListener {
        val m = (controller.state.weather.visibilityMeters ?: 9999).toDouble()
        updateDistanceFromMeters(m)
      }
    }, dgbc)

    dgbc.gridx = 0; dgbc.gridy = 1; dgbc.weightx = 0.0
    distPanel.add(JLabel(tr(lang, "Футы (ft):", "Feet (ft):", "Fut (ft):")), dgbc)
    dgbc.gridx = 1; dgbc.weightx = 1.0
    distPanel.add(distFeetField, dgbc)
    dgbc.gridx = 2; dgbc.weightx = 0.0
    distPanel.add(JButton(tr(lang, "Превыш.", "Elev.", "Beýik.")).apply {
      addActionListener {
        updateDistanceFromMeters(controller.state.station.elevationMeters.toDouble())
      }
    }, dgbc)

    dgbc.gridx = 0; dgbc.gridy = 2; dgbc.weightx = 0.0
    distPanel.add(JLabel(tr(lang, "Километры (km):", "Kilometers (km):", "Kilometr (km):")), dgbc)
    dgbc.gridx = 1; dgbc.weightx = 1.0
    distPanel.add(distKmField, dgbc)

    dgbc.gridx = 0; dgbc.gridy = 3; dgbc.weightx = 0.0
    distPanel.add(JLabel(tr(lang, "Морские мили (NM):", "Nautical Miles (NM):", "Deňiz mili (NM):")), dgbc)
    dgbc.gridx = 1; dgbc.weightx = 1.0
    distPanel.add(distNmField, dgbc)

    dgbc.gridx = 0; dgbc.gridy = 4; dgbc.weightx = 0.0
    distPanel.add(JLabel(tr(lang, "Сух. мили (SM):", "Statute Miles (SM):", "Gury ýer mili (SM):")), dgbc)
    dgbc.gridx = 1; dgbc.weightx = 1.0
    distPanel.add(distSmField, dgbc)

    dgbc.gridx = 0; dgbc.gridy = 5; dgbc.gridwidth = 3
    distPanel.add(distSummaryLabel, dgbc)

    // Tab 4: Angle / Degrees
    val anglePanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = pal.panelSurface
    }
    val agbc = GridBagConstraints().apply {
      insets = Insets(5, 5, 5, 5)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    agbc.gridx = 0; agbc.gridy = 0; agbc.weightx = 0.0
    anglePanel.add(JLabel(tr(lang, "Градусы (°):", "Degrees (°):", "Gradus (°):")), agbc)
    agbc.gridx = 1; agbc.weightx = 1.0
    anglePanel.add(angleDegField, agbc)
    agbc.gridx = 2; agbc.weightx = 0.0
    anglePanel.add(JButton("+180°").apply {
      addActionListener {
        val deg = angleDegField.text.trim().replace(',', '.').toDoubleOrNull() ?: return@addActionListener
        updateAngleFromDeg(UnitConverter.reciprocalCourse(deg))
      }
    }, agbc)

    agbc.gridx = 0; agbc.gridy = 1; agbc.weightx = 0.0
    anglePanel.add(JLabel(tr(lang, "Радианы (rad):", "Radians (rad):", "Radian (rad):")), agbc)
    agbc.gridx = 1; agbc.weightx = 1.0
    anglePanel.add(angleRadField, agbc)
    agbc.gridx = 2; agbc.weightx = 0.0
    anglePanel.add(JButton(tr(lang, "Курс ВПП", "RWY Hdg", "UGZ ugry")).apply {
      addActionListener {
        val hdg = controller.state.primaryRunwayCalc.headingDeg.toDouble()
        updateAngleFromDeg(hdg)
      }
    }, agbc)

    agbc.gridx = 0; agbc.gridy = 2; agbc.gridwidth = 3
    anglePanel.add(angleSummaryLabel, agbc)

    // Tab 5: Temperature
    val tempPanel = JPanel(GridBagLayout()).apply {
      border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
      background = pal.panelSurface
    }
    val tgbc = GridBagConstraints().apply {
      insets = Insets(5, 5, 5, 5)
      anchor = GridBagConstraints.WEST
      fill = GridBagConstraints.HORIZONTAL
    }
    tgbc.gridx = 0; tgbc.gridy = 0; tgbc.weightx = 0.0
    tempPanel.add(JLabel(tr(lang, "Цельсий (°C):", "Celsius (°C):", "Selsiý (°C):")), tgbc)
    tgbc.gridx = 1; tgbc.weightx = 1.0
    tempPanel.add(tempCField, tgbc)
    tgbc.gridx = 2; tgbc.weightx = 0.0
    tempPanel.add(JButton("METAR T°C").apply {
      addActionListener {
        val t = (controller.state.weather.temperatureC ?: 15).toDouble()
        updateTempFromCelsius(t)
      }
    }, tgbc)

    tgbc.gridx = 0; tgbc.gridy = 1; tgbc.weightx = 0.0
    tempPanel.add(JLabel(tr(lang, "Фаренгейт (°F):", "Fahrenheit (°F):", "Farengeýt (°F):")), tgbc)
    tgbc.gridx = 1; tgbc.weightx = 1.0
    tempPanel.add(tempFField, tgbc)
    tgbc.gridx = 2; tgbc.weightx = 0.0
    tempPanel.add(JButton("METAR DP").apply {
      addActionListener {
        val dp = (controller.state.weather.dewPointC ?: 0).toDouble()
        updateTempFromCelsius(dp)
      }
    }, tgbc)

    tgbc.gridx = 0; tgbc.gridy = 2; tgbc.weightx = 0.0
    tempPanel.add(JLabel(tr(lang, "Кельвин (K):", "Kelvin (K):", "Kelwin (K):")), tgbc)
    tgbc.gridx = 1; tgbc.weightx = 1.0
    tempPanel.add(tempKField, tgbc)
    tgbc.gridx = 2; tgbc.weightx = 0.0
    tempPanel.add(JButton("ISA +15°C").apply {
      addActionListener { updateTempFromCelsius(15.0) }
    }, tgbc)

    tgbc.gridx = 0; tgbc.gridy = 3; tgbc.gridwidth = 3
    tempPanel.add(tempSummaryLabel, tgbc)

    val tabs = javax.swing.JTabbedPane().apply {
      addTab(tr(lang, "Давление", "Pressure", "Basyş"), pressPanel)
      addTab(tr(lang, "Скорость", "Speed", "Tizlik"), speedPanel)
      addTab(tr(lang, "Дистанция", "Distance", "Uzaklyk"), distPanel)
      addTab(tr(lang, "Угол / °", "Angle / °", "Gradus / °"), anglePanel)
      addTab(tr(lang, "Темп. °C", "Temp. °C", "Temp. °C"), tempPanel)
      addChangeListener {
        activeField = when (selectedIndex) {
          0 -> qnhHpaField
          1 -> speedKtField
          2 -> distMetersField
          3 -> angleDegField
          else -> tempCField
        }
      }
    }

    val keypadGrid = JPanel(GridLayout(4, 4, 6, 6)).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
      isOpaque = false
      listOf("7", "8", "9", "⌫", "4", "5", "6", "C", "1", "2", "3", "±", "0", "00", ".", "METAR").forEach { key ->
        add(JButton(key).apply {
          font = Font("Consolas", Font.BOLD, 14)
          preferredSize = Dimension(64, 38)
          addActionListener {
            if (key == "METAR") {
              autoSyncMetar = true
              val cur = controller.state
              val curQnh = cur.weather.qnhHpa?.toDouble() ?: 1013.25
              updating = true
              qnhHpaField.text = formatCleanCalcNumber(curQnh, 2)
              qnhInHgField.text = formatCleanCalcNumber(UnitConverter.convertHpaToInHg(curQnh), 2)
              elevField.text = cur.station.elevationMeters.toString()
              updateDerived(curQnh, cur.appLanguage)
              updating = false
              val mKt = UnitConverter.extractFirstWindSpeedKt(cur.weather.rawMetar) ?: cur.weather.wind.speedKt.toDouble()
              updateSpeedFromKt(mKt, curLang = cur.appLanguage)
              updateDistanceFromMeters((cur.weather.visibilityMeters ?: cur.station.elevationMeters).toDouble())
              updateAngleFromDeg((cur.weather.wind.directionDeg ?: cur.primaryRunwayCalc.headingDeg).toDouble(), curLang = cur.appLanguage)
              updateTempFromCelsius((cur.weather.temperatureC ?: 15).toDouble())
              return@addActionListener
            }
            val allowNeg = activeField === elevField || activeField === angleDegField || activeField === angleRadField || activeField === tempCField || activeField === tempFField
            val mapped = if (key == "±") "-" else key
            val curText = activeField.text
            activeField.text = if (mapped == "00") {
              (curText + "00").take(10)
            } else {
              UnitConverter.applyCalculatorKey(curText, mapped, allowNegative = allowNeg, maxLength = 10)
            }
            activeField.requestFocusInWindow()
          }
        })
      }
    }

    updateDerived(initialQnh, lang)
    updateSpeedFromKt(initialKt, curLang = lang)
    updateDistanceFromMeters(initialDistM)
    updateAngleFromDeg(initialDeg, curLang = lang)
    updateTempFromCelsius(initialTempC)

    val listener: (DesktopUiState) -> Unit = { nextState ->
      if (autoSyncMetar) {
        val nextQnh = nextState.weather.qnhHpa?.toDouble()
        if (nextQnh != null) {
          updating = true
          qnhHpaField.text = formatCleanCalcNumber(nextQnh, 2)
          qnhInHgField.text = formatCleanCalcNumber(UnitConverter.convertHpaToInHg(nextQnh), 2)
          updateDerived(nextQnh, nextState.appLanguage)
          updating = false
        }
        val nextKt = UnitConverter.extractFirstWindSpeedKt(nextState.weather.rawMetar) ?: nextState.weather.wind.speedKt.toDouble()
        updateSpeedFromKt(nextKt, curLang = nextState.appLanguage)
      }
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, nextState.palette)
    }
    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    val bodySplit = JPanel(BorderLayout(6, 6)).apply {
      isOpaque = false
      add(tabs, BorderLayout.CENTER)
      add(keypadGrid, BorderLayout.SOUTH)
    }
    dialog.contentPane.layout = BorderLayout()
    dialog.contentPane.add(
      JScrollPane(bodySplit).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        border = BorderFactory.createEmptyBorder()
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 620, 440)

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

    val headwindResultLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 14),
      fg = pal.textPrimary,
    )
    val crosswindResultLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 14),
      fg = pal.accentCyan,
    )
    val limitBannerLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Segoe UI", Font.BOLD, 12),
      fg = pal.headwindPositive,
    )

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
      JPanel(WrapFlowLayout(FlowLayout.LEFT, 4, 2)).apply {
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
    dialog.contentPane.add(
      JScrollPane(panel).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        border = BorderFactory.createEmptyBorder()
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 860, 560)

    val pairSelector = JComboBox(st.station.runways.map { "${it.primaryDesignator} / ${it.reciprocalDesignator}" }.toTypedArray()).apply {
      selectedIndex = st.selectedRunwayPairIndex.coerceIn(0, st.station.runways.lastIndex)
    }
    val leftRose = RunwayWindRosePanel { controller.toggleWindUnit() }
    val rightRose = RunwayWindRosePanel { controller.toggleWindUnit() }
    val summaryLabel = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.BOLD, 12.5f.toInt()),
      fg = st.palette.textPrimary,
    )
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

    val topBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 10, 6)).apply {
      add(runwayLbl)
      add(pairSelector)
      add(toggleWindBtn)
    }

    dialog.contentPane.layout = BorderLayout(6, 6)
    dialog.contentPane.add(topBar, BorderLayout.NORTH)
    dialog.contentPane.add(centerGrid, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(BorderLayout(8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 720, 520)

    val previewArea = JTextArea(summaryText).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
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
    dialog.contentPane.add(
      JScrollPane(previewArea).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 680, 440)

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
    dialog.contentPane.add(
      JScrollPane(area).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 820, 640)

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

    val snowtamAlertCheck = JCheckBox(
      tr(lang, "SNOWTAM / Сцепление ВПП и RVR", "SNOWTAM / Braking & RVR Alerts", "SNOWTAM / UGZ we RVR duýduryşy"),
      cfg.snowtamAlertsEnabled,
    )
    val rvrMinSpinner = JSpinner(SpinnerNumberModel(cfg.rvrAlertMeters.coerceIn(150, 2000), 150, 2000, 50))
    val minRwyccCombo = JComboBox(arrayOf("RWYCC ≤ 1", "RWYCC ≤ 2", "RWYCC ≤ 3", "RWYCC ≤ 4")).apply {
      selectedIndex = (cfg.minRwyccAlert - 1).coerceIn(0, 3)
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
      val rvrLimitM = (rvrMinSpinner.value as? Int ?: cfg.rvrAlertMeters).coerceIn(150, 2000)
      val minRwyccVal = (minRwyccCombo.selectedIndex + 1).coerceIn(1, 4)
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
          snowtamAlertsEnabled = snowtamAlertCheck.isSelected,
          rvrAlertMeters = rvrLimitM,
          minRwyccAlert = minRwyccVal,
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
    snowtamAlertCheck.addActionListener { applyAlertPrefs() }
    rvrMinSpinner.addChangeListener { applyAlertPrefs() }
    minRwyccCombo.addActionListener { applyAlertPrefs() }
    vfrCheck.addActionListener { applyAlertPrefs() }
    vfrVisCombo.addActionListener { applyAlertPrefs() }
    vfrCeilCombo.addActionListener { applyAlertPrefs() }
    vfrWindCombo.addActionListener { applyAlertPrefs() }
    vfrAllCheck.addActionListener { applyAlertPrefs() }

    val contentColumn = ScrollableCardColumn(unitIncrementPx = 28).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 10, 10)
    }

    val settingsCard = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = true
      putClientProperty("preserveBackground", true)
      background = state.palette.panelSurface
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(state.palette.border, 1),
        BorderFactory.createEmptyBorder(8, 10, 8, 10),
      )
      alignmentX = Component.LEFT_ALIGNMENT
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(enabledCheck)
        },
      )
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(JLabel(tr(lang, "Сдвиг ветра:", "Wind Shift:", "Şemal üýtgemegi:")))
          add(windCombo)
          add(JLabel(tr(lang, "Порог видимости:", "Visibility Threshold:", "Görüş çägi:")))
          add(visCombo)
        },
      )
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(crosswindWarnCheck)
          add(JLabel(tr(lang, "Тип ВС:", "Aircraft:", "Uçar görnüşi:")))
          add(aircraftCombo)
          add(JLabel(tr(lang, "Лимит (kt):", "Limit (kt):", "Çäk (kt):")))
          add(maxCrosswindSpinner)
          add(customAircraftField)
        },
      )
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(tableAlertCheck)
          add(JLabel(tr(lang, "Ветер:", "Wind:", "Şemal:")))
          add(tableWindCombo)
          add(JLabel(tr(lang, "Вид.:", "Vis.:", "Gör.:")))
          add(tableVisCombo)
        },
      )
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(snowtamAlertCheck)
          add(JLabel(tr(lang, "RVR ≤ (м):", "RVR ≤ (m):", "RVR ≤ (m):")))
          add(rvrMinSpinner)
          add(minRwyccCombo)
        },
      )
      add(
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 3)).apply {
          isOpaque = false
          alignmentX = Component.LEFT_ALIGNMENT
          add(vfrCheck)
          add(vfrVisCombo)
          add(vfrCeilCombo)
          add(vfrWindCombo)
          add(vfrAllCheck)
        },
      )
    }
    contentColumn.add(settingsCard)
    contentColumn.add(Box.createVerticalStrut(10))

    if (state.weatherAlerts.isEmpty()) {
      contentColumn.add(
        createWrappedCardText(
          text = tr(
            lang,
            "Пока нет зафиксированных изменений погоды или нарушений VFR.",
            "No weather change alerts or VFR breaches recorded yet.",
            "Häzirlikçe howa üýtgemegi ýa-da VFR bozulmasy hasaba alynmady.",
          ),
          fontSpec = Font("Segoe UI", Font.PLAIN, 12.5f.toInt()),
          fg = state.palette.textSecondary,
          themeRole = "secondary",
        ).apply { alignmentX = Component.LEFT_ALIGNMENT },
      )
    } else {
      state.weatherAlerts.forEach { alert ->
        val accent = if (alert.severity == com.example.model.WeatherAlertSeverity.CRITICAL) {
          state.palette.tailwindNegative
        } else {
          state.palette.metarAmber
        }
        val card = JPanel(BorderLayout(8, 4)).apply {
          putClientProperty("preserveBackground", true)
          background = state.palette.secondaryFieldBackground
          border = BorderFactory.createCompoundBorder(
            BorderFactory.createCompoundBorder(
              BorderFactory.createLineBorder(accent, 1),
              BorderFactory.createMatteBorder(0, 4, 0, 0, accent),
            ),
            BorderFactory.createEmptyBorder(7, 10, 7, 10),
          )
          alignmentX = Component.LEFT_ALIGNMENT
        }
        val titleLbl = createWrappedCardText(
          text = "${alert.icao} (${alert.airportName}) · ${alert.severity.localizedLabel(lang)} · ${alert.observationTimeUtc}",
          fontSpec = Font("Segoe UI", Font.BOLD, 12.5f.toInt()),
          fg = state.palette.textPrimary,
        )
        val bodyStack = JPanel().apply {
          layout = BoxLayout(this, BoxLayout.Y_AXIS)
          isOpaque = false
          add(titleLbl)
          add(Box.createVerticalStrut(3))
          add(
            createWrappedCardText(
              text = alert.summary,
              fontSpec = Font("Segoe UI", Font.BOLD, 12),
              fg = state.palette.textPrimary,
            ),
          )
          add(Box.createVerticalStrut(2))
          add(
            createWrappedCardText(
              text = alert.rawMetar,
              fontSpec = Font("Consolas", Font.PLAIN, 11.5f.toInt()),
              fg = state.palette.textSecondary,
              themeRole = "secondary",
            ),
          )
        }
        val openBtn = JButton(tr(lang, "Открыть", "Open", "Aç")).apply {
          addActionListener {
            controller.openAlertStation(alert.icao)
            dialog.dispose()
          }
        }
        card.add(bodyStack, BorderLayout.CENTER)
        card.add(
          JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(openBtn)
          },
          BorderLayout.EAST,
        )
        contentColumn.add(card)
        contentColumn.add(Box.createVerticalStrut(6))
      }
    }

    val footerRow = JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    dialog.contentPane.add(
      JScrollPane(contentColumn).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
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
    fitDialogToScreen(dialog, owner, 700, 500)

    val listPanel = ScrollableCardColumn(unitIncrementPx = 28).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    }
    val desigField = JTextField(6)
    val hdgField = JTextField("120", 5)
    val recipField = JTextField(6)
    val previewLbl = createWrappedCardText(
      text = "",
      fontSpec = Font("Consolas", Font.PLAIN, 12),
      fg = controller.state.palette.textSecondary,
      themeRole = "secondary",
    )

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
        JPanel(WrapFlowLayout(FlowLayout.LEFT, 6, 4)).apply {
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
            BorderFactory.createEmptyBorder(7, 10, 7, 10),
          )
          alignmentX = Component.LEFT_ALIGNMENT
        }
        val rwyPrefix = tr(lang, "ВПП", "RWY", "UGZ")
        val lbl = createWrappedCardText(
          text = "${if (isSel) "● " else ""}$rwyPrefix ${pair.primaryDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.primaryHeadingDeg)})  ↔  " +
            "${pair.reciprocalDesignator} (${AirportRunwaysSerializer.formatMagneticHeading(pair.reciprocalHeadingDeg)})",
          fontSpec = Font("Segoe UI", if (isSel) Font.BOLD else Font.PLAIN, 13),
          fg = pal.textPrimary,
        )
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
    dialog.contentPane.add(
      JScrollPane(listPanel).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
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
    fitDialogToScreen(dialog, owner, 800, 620)

    val briefingArea = JTextArea(6, 56).apply {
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
    val sigmetListPanel = ScrollableCardColumn(unitIncrementPx = 28).apply {
      border = BorderFactory.createEmptyBorder(6, 10, 8, 10)
    }
    val briefingScroll = JScrollPane(briefingArea).apply {
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      preferredSize = Dimension(680, 144)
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
          createWrappedCardText(
            text = if (st.isLoadingSigmets) {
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
            fontSpec = Font("Segoe UI", Font.PLAIN, 12.5f.toInt()),
            fg = pal.textSecondary,
            themeRole = "secondary",
          ).apply { alignmentX = Component.LEFT_ALIGNMENT },
        )
      } else {
        st.activeSigmets.forEach { s ->
          val accent = if (s.hazard.isSevere) pal.tailwindNegative else pal.metarAmber
          val card = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            putClientProperty("preserveBackground", true)
            background = pal.secondaryFieldBackground
            border = BorderFactory.createCompoundBorder(
              BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(accent, 1),
                BorderFactory.createMatteBorder(0, 4, 0, 0, accent),
              ),
              BorderFactory.createEmptyBorder(7, 10, 7, 10),
            )
            alignmentX = Component.LEFT_ALIGNMENT
          }
          val kmU = if (lang == AppLanguage.RU) "км" else "km"
          val distPart = s.distanceKm?.let { " · ~$it $kmU" }.orEmpty()
          val typeTag = if (s.isAirmet) "AIRSIGMET" else "SIGMET"
          val hazardLbl = s.hazard.localizedLabel(lang)
          val hdr = createWrappedCardText(
            text = "[$typeTag · $hazardLbl] ${s.icaoId} ${s.firName}$distPart · ${s.altitudeRangeLabel(st.pressureUnit, lang)}",
            fontSpec = Font("Segoe UI", Font.BOLD, 12.5f.toInt()),
            fg = accent,
          ).apply {
            putClientProperty("preserveForeground", true)
            alignmentX = Component.LEFT_ALIGNMENT
          }
          val windowLbl = createWrappedCardText(
            text = "${s.validFromUtc}–${s.validToUtc} (${s.qualifier})",
            fontSpec = Font("Segoe UI", Font.PLAIN, 11.5f.toInt()),
            fg = pal.textSecondary,
            themeRole = "secondary",
          ).apply { alignmentX = Component.LEFT_ALIGNMENT }
          val rawBody = createWrappedCardText(
            text = s.rawText,
            fontSpec = Font("Consolas", Font.PLAIN, 11.5f.toInt()),
            fg = pal.textPrimary,
          ).apply { alignmentX = Component.LEFT_ALIGNMENT }
          card.add(hdr)
          card.add(Box.createVerticalStrut(3))
          card.add(windowLbl)
          card.add(Box.createVerticalStrut(3))
          card.add(rawBody)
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
    dialog.contentPane.add(
      JScrollPane(sigmetListPanel).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
        add(closeBtn)
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, controller.state.palette)
    dialog.isVisible = true
  }

  internal fun buildAbbreviationCard(
    entry: com.example.domain.WeatherAbbreviationEntry,
    pal: DesktopPalette,
    lang: AppLanguage,
  ): JPanel {
    val accent = if (entry.isHazardous) pal.tailwindNegative else pal.metarAmber
    val borderColor = if (entry.isHazardous) pal.tailwindNegative else pal.border
    val card = JPanel(BorderLayout(8, 0)).apply {
      isOpaque = true
      putClientProperty("preserveBackground", true)
      background = if (entry.isHazardous) pal.secondaryFieldBackground else pal.panelSurface
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(borderColor, 1),
        BorderFactory.createMatteBorder(0, 4, 0, 0, accent),
      )
      alignmentX = Component.LEFT_ALIGNMENT
    }

    val body = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    }

    val headerRow = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      alignmentX = Component.LEFT_ALIGNMENT
    }
    val leftHeader = JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      val codeBadge = JPanel(BorderLayout()).apply {
        isOpaque = true
        putClientProperty("preserveBackground", true)
        background = pal.fieldBackground
        border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(if (entry.isHazardous) pal.tailwindNegative else pal.borderStrong, 1),
          BorderFactory.createEmptyBorder(2, 8, 2, 8),
        )
        add(
          JLabel(entry.code).apply {
            font = Font("Consolas", Font.BOLD, 13)
            putClientProperty("preserveForeground", true)
            foreground = accent
          },
          BorderLayout.CENTER,
        )
      }
      add(codeBadge)
      add(
        JLabel(entry.localizedTitle(lang)).apply {
          font = Font("Segoe UI", Font.BOLD, 13)
          foreground = pal.textPrimary
        },
      )
      add(
        JLabel("· ${entry.category.localizedTitle(lang)}").apply {
          font = Font("Segoe UI", Font.PLAIN, 11.5f.toInt())
          putClientProperty("themeRole", "secondary")
          foreground = pal.textSecondary
        },
      )
    }
    headerRow.add(leftHeader, BorderLayout.CENTER)

    if (entry.isHazardous) {
      val hazardTag = JPanel(BorderLayout()).apply {
        isOpaque = true
        putClientProperty("preserveBackground", true)
        background = pal.fieldBackground
        border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.tailwindNegative, 1),
          BorderFactory.createEmptyBorder(2, 7, 2, 7),
        )
        add(
          JLabel(tr(lang, "ОПАСНО / СМУ", "HAZARD / IMC", "HOWPLY / ÇYLŞ.")).apply {
            font = Font("Segoe UI", Font.BOLD, 10.5f.toInt())
            putClientProperty("preserveForeground", true)
            foreground = pal.tailwindNegative
          },
          BorderLayout.CENTER,
        )
      }
      headerRow.add(
        JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
          isOpaque = false
          add(hazardTag)
        },
        BorderLayout.EAST,
      )
    }

    val descArea = createWrappedCardText(
      text = entry.localizedDescription(lang),
      fontSpec = Font("Segoe UI", Font.PLAIN, 12.5f.toInt()),
      fg = pal.textPrimary,
    ).apply {
      alignmentX = Component.LEFT_ALIGNMENT
    }

    body.add(headerRow)
    body.add(Box.createVerticalStrut(5))
    body.add(descArea)

    if (entry.example.isNotBlank()) {
      body.add(Box.createVerticalStrut(6))
      val exBox = JPanel(BorderLayout()).apply {
        isOpaque = true
        putClientProperty("preserveBackground", true)
        background = pal.fieldBackground
        border = BorderFactory.createCompoundBorder(
          BorderFactory.createLineBorder(pal.border, 1),
          BorderFactory.createEmptyBorder(4, 8, 4, 8),
        )
        alignmentX = Component.LEFT_ALIGNMENT
      }
      val exLabel = tr(lang, "Пример", "Example", "Mysal")
      exBox.add(
        createWrappedCardText(
          text = "$exLabel: ${entry.example}",
          fontSpec = Font("Consolas", Font.PLAIN, 11.5f.toInt()),
          fg = pal.accentCyan,
          themeRole = "cyan",
        ),
        BorderLayout.CENTER,
      )
      body.add(exBox)
    }

    card.add(body, BorderLayout.CENTER)
    return card
  }

  fun showAbbreviationsDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val initPal = st.palette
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
    fitDialogToScreen(dialog, owner, 880, 640)

    val searchField = JTextField(22)
    val categoryCombo = JComboBox(GlossaryCategory.entries.map { it.localizedTitle(initLang) }.toTypedArray())
    val countLabel = JLabel().apply {
      font = Font("Consolas", Font.BOLD, 12)
      putClientProperty("themeRole", "amber")
      foreground = initPal.metarAmber
    }
    val searchLbl = JLabel(tr(initLang, "Поиск (код / явление):", "Search (code / term):", "Gözleg (kod / hadysa):"))
    val sectionLbl = JLabel(tr(initLang, "Раздел:", "Section:", "Bölüm:"))
    val resetFilterBtn = JButton(tr(initLang, "Сбросить фильтр", "Reset Filter", "Süzgüji arassala"))
    val closeBtn = JButton(tr(initLang, "Закрыть", "Close", "Ýap"))

    var lastGlossaryLang = initLang
    var syncingCategories = false

    val cardsColumn = ScrollableCardColumn(unitIncrementPx = 30).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 10, 10)
    }
    val cardsScroll = JScrollPane(cardsColumn).apply {
      horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    }

    fun reloadGlossary(scrollToTop: Boolean = true) {
      val curState = controller.state
      val curLang = curState.appLanguage
      val curPal = curState.palette
      val cat = GlossaryCategory.entries.getOrElse(categoryCombo.selectedIndex) { GlossaryCategory.ALL }
      val entries = AviationWeatherGlossary.filter(searchField.text, cat)
      countLabel.text = "${tr(curLang, "Найдено", "Found", "Tapyldy")}: ${entries.size}"
      countLabel.foreground = curPal.metarAmber

      cardsColumn.background = curPal.bezelSurface
      cardsColumn.removeAll()
      if (entries.isEmpty()) {
        cardsColumn.add(
          createWrappedCardText(
            text = tr(
              curLang,
              "По вашему запросу сокращения не найдены. Нажмите «Сбросить фильтр».",
              "No abbreviations match your filter. Click Reset Filter.",
              "Gözleg boýunça hiç zat tapylmady. «Süzgüji arassala» düwmesine basyň.",
            ),
            fontSpec = Font("Segoe UI", Font.PLAIN, 13),
            fg = curPal.textSecondary,
            themeRole = "secondary",
          ).apply { alignmentX = Component.LEFT_ALIGNMENT },
        )
      } else {
        entries.forEach { item ->
          cardsColumn.add(buildAbbreviationCard(item, curPal, curLang))
          cardsColumn.add(Box.createVerticalStrut(6))
        }
      }
      cardsColumn.revalidate()
      cardsColumn.repaint()
      if (scrollToTop) {
        SwingUtilities.invokeLater {
          cardsScroll.verticalScrollBar.value = 0
        }
      }
      DesktopThemeHelper.applyThemeTree(dialog.contentPane, curPal)
    }

    searchField.document.addDocumentListener(object : DocumentListener {
      override fun insertUpdate(e: DocumentEvent?) = reloadGlossary(scrollToTop = true)
      override fun removeUpdate(e: DocumentEvent?) = reloadGlossary(scrollToTop = true)
      override fun changedUpdate(e: DocumentEvent?) = reloadGlossary(scrollToTop = true)
    })
    categoryCombo.addActionListener {
      if (!syncingCategories) reloadGlossary(scrollToTop = true)
    }

    val topFilterBar = JPanel(WrapFlowLayout(FlowLayout.LEFT, 8, 6)).apply {
      add(searchLbl)
      add(searchField)
      add(sectionLbl)
      add(categoryCombo)
      add(countLabel)
    }

    reloadGlossary(scrollToTop = true)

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
      }
      reloadGlossary(scrollToTop = false)
    }
    controller.addListener(listener)
    dialog.addWindowListener(object : WindowAdapter() {
      override fun windowClosed(e: WindowEvent?) {
        controller.removeListener(listener)
      }
    })

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(topFilterBar, BorderLayout.NORTH)
    dialog.contentPane.add(cardsScroll, BorderLayout.CENTER)
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
        add(resetFilterBtn.apply {
          addActionListener {
            searchField.text = ""
            categoryCombo.selectedIndex = 0
            reloadGlossary(scrollToTop = true)
          }
        })
        add(closeBtn.apply { addActionListener { dialog.dispose() } })
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, initPal)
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
    selectedRunwayIndex: Int = 0,
    alertConfig: WeatherAlertConfig = WeatherAlertConfig(),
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
    val windPeakKt = maxOf(w.speedKt, w.gustKt ?: w.speedKt)
    val windLimitBreached = alertConfig.tableAlertsEnabled && windPeakKt >= alertConfig.tableWindAlertKt
    val rwyPair = station.runways.getOrNull(selectedRunwayIndex) ?: station.runways.firstOrNull()
    val xwNote = rwyPair?.let { pair ->
      val calc = AviationWeatherParser.calculateRunwayComponents(
        designator = pair.primaryDesignator,
        runwayHeadingDeg = pair.primaryHeadingDeg,
        wind = w,
        frictionCoeff = weather.frictionCoeff,
        rvrMeters = weather.rvrPrimaryMeters,
      )
      val gustXwKt = w.gustKt?.let { g ->
        AviationWeatherParser.calculateRunwayComponents(
          designator = pair.primaryDesignator,
          runwayHeadingDeg = pair.primaryHeadingDeg,
          wind = w.copy(speedKt = g),
          frictionCoeff = weather.frictionCoeff,
          rvrMeters = weather.rvrPrimaryMeters,
        ).crosswindKt
      }
      val xwVal = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(calc.crosswindKt, windUnit))
      val hwVal = String.format(Locale.US, "%.1f", UnitConverter.convertWindFromKnots(calc.headwindKt, windUnit))
      val xwExceeded = alertConfig.isCrosswindExceeded(calc.crosswindKt, gustXwKt)
      val xwAlert = if (xwExceeded || windLimitBreached) " ⚠" else ""
      " · ${pair.primaryDesignator}: HW $hwVal / XW $xwVal $wLabel$xwAlert"
    }.orEmpty()
    val windDetails = buildString {
      if (w.variableFromDeg != null) append("${w.variableFromDeg}°..${w.variableToDeg}°")
      append(xwNote)
      if (xwNote.isEmpty() && windLimitBreached) append("⚠ ≥ ${alertConfig.tableWindAlertKt} kt")
    }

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
    val visBreached = alertConfig.tableAlertsEnabled && !weather.isCavok &&
      (weather.visibilityMeters ?: Int.MAX_VALUE) <= alertConfig.tableVisibilityAlertMeters
    val rvrBreached = alertConfig.snowtamAlertsEnabled &&
      (weather.rvrPrimaryMeters ?: Int.MAX_VALUE) < alertConfig.rvrAlertMeters
    val rvrPart = buildString {
      weather.rvrPrimaryMeters?.let { append(" · RVR ${it}m") }
      if (visBreached || rvrBreached) append(" ⚠")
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
    val brakingAlert = com.example.domain.RunwayBrakingAnalyzer.evaluateDispatcherAlert(
      weather = weather,
      primaryRunwayDesignator = rwyPair?.primaryDesignator ?: "--",
      alertConfig = alertConfig,
      language = language,
    )
    val brakingPrimary = brakingAlert.brakingReport.primaryState.let { st ->
      val rwyccStr = st.rwycc?.let { "RWYCC $it" } ?: "--"
      val muStr = st.frictionCoeff?.let { String.format(Locale.US, "μ %.2f", it) } ?: "μ --"
      "$rwyccStr · $muStr"
    }
    val brakingDetails = buildString {
      append(brakingAlert.brakingReport.primaryState.localizedDeposit(language))
      if (brakingAlert.isAlert) {
        append(" · ⚠ ")
        append(brakingAlert.reasons.joinToString("; "))
      }
    }

    return when (language) {
      AppLanguage.RU -> listOf(
        arrayOf("Время (UTC / Мест.)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Ветер", "$dirStr, $spd $wLabel$gust", windDetails, ""),
        arrayOf("Видимость", visText, "${weather.weatherPhenomena}$rvrPart", ""),
        arrayOf("Облачность / ВНГО", cloudText, "ВНГО: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Температура / Роса", "$tempText / $dewText", "Превышение: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Солнце (Восх. / Зак.)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
        arrayOf("SNOWTAM / Сцепление", brakingPrimary, brakingDetails, brakingAlert.brakingReport.primaryState.rawToken),
      )
      AppLanguage.EN -> listOf(
        arrayOf("Time (UTC / Local)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Wind", "$dirStr, $spd $wLabel$gust", windDetails, ""),
        arrayOf("Visibility", visText, "${weather.weatherPhenomena}$rvrPart", ""),
        arrayOf("Clouds / Ceiling", cloudText, "Ceiling: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Temp / Dew Point", "$tempText / $dewText", "Elevation: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Sun (Rise / Set)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
        arrayOf("SNOWTAM / Braking", brakingPrimary, brakingDetails, brakingAlert.brakingReport.primaryState.rawToken),
      )
      AppLanguage.TK -> listOf(
        arrayOf("Wagt (UTC / Ýerli)", "${weather.observationTimeUtc} / ${weather.localObsTime}", station.timezoneLabel, station.icao),
        arrayOf("Şemal", "$dirStr, $spd $wLabel$gust", windDetails, ""),
        arrayOf("Görüş", visText, "${weather.weatherPhenomena}$rvrPart", ""),
        arrayOf("Bulut / Aşaky araçäk", cloudText, "Araçäk: $ceilVal $ceilUnitDisp", weather.ceilingCode ?: ""),
        arrayOf("Temp. / Çyglylyk", "$tempText / $dewText", "Belentlik: $elevText", ""),
        arrayOf("QNH / QFE", qnhPrimary, "QFE: $qfeText", weather.qnhHpa?.let { "Q$it" } ?: ""),
        arrayOf("Gün (Dog. / Ýaş.)", "${weather.sunriseLocal} / ${weather.sunsetLocal}", weather.specialConditions, weather.sourceLabel),
        arrayOf("SNOWTAM / Tormoz", brakingPrimary, brakingDetails, brakingAlert.brakingReport.primaryState.rawToken),
      )
    }
  }

  fun showShiftLogbookDialog(
    owner: Frame,
    controller: DesktopController,
  ) {
    val st = controller.state
    val pal = st.palette
    val lang = st.appLanguage
    val dialog = JDialog(owner, tr(lang, "Журнал смены (Shift Logbook)", "Shift Logbook · Weather & METAR Log", "Smena žurnaly"), true)
    dialog.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
    fitDialogToScreen(dialog, owner, 780, 520)

    val contentColumn = ScrollableCardColumn(unitIncrementPx = 28).apply {
      border = BorderFactory.createEmptyBorder(8, 10, 10, 10)
    }

    fun reloadLogs() {
      contentColumn.removeAll()
      val logs = controller.state.shiftLogs
      if (logs.isEmpty()) {
        contentColumn.add(
          createWrappedCardText(
            text = tr(lang, "Журнал смены пуст.", "Shift logbook is empty.", "Smena žurnaly boş."),
            fontSpec = Font("Segoe UI", Font.PLAIN, 12.5f.toInt()),
            fg = pal.textSecondary,
            themeRole = "secondary",
          ).apply { alignmentX = Component.LEFT_ALIGNMENT },
        )
      } else {
        logs.reversed().forEach { entry ->
          val accent = when (entry.severity) {
            com.example.model.WeatherAlertSeverity.CRITICAL -> pal.tailwindNegative
            com.example.model.WeatherAlertSeverity.WARNING -> pal.metarAmber
            com.example.model.WeatherAlertSeverity.INFO -> pal.metarAmber
          }
          val card = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            putClientProperty("preserveBackground", true)
            background = pal.secondaryFieldBackground
            border = BorderFactory.createCompoundBorder(
              BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(accent, 1),
                BorderFactory.createMatteBorder(0, 4, 0, 0, accent),
              ),
              BorderFactory.createEmptyBorder(7, 10, 7, 10),
            )
            alignmentX = Component.LEFT_ALIGNMENT
          }
          card.add(
            createWrappedCardText(
              text = "[${entry.timestampLocal}] ${entry.icao} · ${entry.eventType}",
              fontSpec = Font("Consolas", Font.BOLD, 12),
              fg = accent,
            ).apply { alignmentX = Component.LEFT_ALIGNMENT },
          )
          card.add(Box.createVerticalStrut(3))
          card.add(
            createWrappedCardText(
              text = entry.summary,
              fontSpec = Font("Segoe UI", Font.BOLD, 12.5f.toInt()),
              fg = pal.textPrimary,
            ).apply { alignmentX = Component.LEFT_ALIGNMENT },
          )
          if (entry.rawPayload.isNotBlank()) {
            card.add(Box.createVerticalStrut(2))
            card.add(
              createWrappedCardText(
                text = entry.rawPayload,
                fontSpec = Font("Consolas", Font.PLAIN, 11.5f.toInt()),
                fg = pal.textSecondary,
                themeRole = "secondary",
              ).apply { alignmentX = Component.LEFT_ALIGNMENT },
            )
          }
          contentColumn.add(card)
          contentColumn.add(Box.createVerticalStrut(6))
        }
      }
      contentColumn.revalidate()
      contentColumn.repaint()
    }

    reloadLogs()

    val copyBtn = JButton(tr(lang, "Копировать", "Copy", "Göçür")).apply {
      addActionListener {
        val text = st.shiftLogs.joinToString("\n\n") { "[${it.timestampLocal}] [${it.icao}] ${it.eventType}: ${it.summary}\n${it.rawPayload}" }
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null)
      }
    }
    val clearBtn = JButton(tr(lang, "Очистить", "Clear", "Arassala")).apply {
      addActionListener {
        controller.clearShiftLogs()
        reloadLogs()
      }
    }
    val closeBtn = JButton(tr(lang, "Закрыть", "Close", "Ýap")).apply {
      addActionListener { dialog.dispose() }
    }

    dialog.contentPane.layout = BorderLayout(8, 8)
    dialog.contentPane.add(
      JScrollPane(contentColumn).apply {
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
      },
      BorderLayout.CENTER,
    )
    dialog.contentPane.add(
      JPanel(WrapFlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
        add(copyBtn)
        add(clearBtn)
        add(closeBtn)
      },
      BorderLayout.SOUTH,
    )
    DesktopThemeHelper.applyThemeTree(dialog.contentPane, pal)
    dialog.isVisible = true
  }
}

private class TafTimelineDesktopPanel : JPanel() {
  private var timeline: com.example.domain.TafVisualTimeline =
    com.example.domain.TafVisualTimeline(totalHours = 24, startHourUtc = 0, slots = emptyList())
  private var palette: DesktopPalette = DayDesktopPalette
  private var language: AppLanguage = AppLanguage.RU

  init {
    preferredSize = Dimension(420, 118)
    minimumSize = Dimension(280, 96)
  }

  fun updateData(
    timeline: com.example.domain.TafVisualTimeline,
    pal: DesktopPalette,
    lang: AppLanguage,
  ) {
    this.timeline = timeline
    this.palette = pal
    this.language = lang
    isVisible = timeline.slots.isNotEmpty()
    val rows = timeline.slots.size.coerceIn(1, 5)
    val h = 36 + rows * 20
    preferredSize = Dimension(420, h.coerceIn(84, 150))
    background = pal.fieldBackground
    border = BorderFactory.createLineBorder(pal.border, 1)
    revalidate()
    repaint()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    val pal = palette
    val g2 = g.create() as Graphics2D
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

    g2.color = pal.fieldBackground
    g2.fillRect(0, 0, width, height)

    val padL = 10
    val padR = 10
    val barLeft = 112
    val barW = (width - barLeft - padR).coerceAtLeast(80)

    g2.font = Font("Segoe UI", Font.BOLD, 11)
    g2.color = pal.textSecondary
    val title = com.example.domain.LocalizationManager.pick(
      language,
      "ПОЧАСОВАЯ ШКАЛА TAF (TEMPO / BECMG / FM)",
      "TAF VISUAL TIMELINE (TEMPO / BECMG / FM)",
      "TAF DÖWÜRLER ZOLAGY (TEMPO / BECMG / FM)",
    )
    g2.drawString(title, padL, 15)

    // Hour axis ticks
    g2.font = Font("Consolas", Font.BOLD, 10)
    g2.color = pal.textMuted
    val steps = 4
    val totalH = timeline.totalHours.coerceAtLeast(1)
    for (i in 0..steps) {
      val off = (totalH * i) / steps
      val lbl = "%02dZ".format((timeline.startHourUtc + off) % 24)
      val x = barLeft + (barW * i / steps) - if (i == steps) 22 else 8
      g2.drawString(lbl, x.coerceAtLeast(barLeft), 28)
    }

    var y = 34
    timeline.slots.take(5).forEach { slot ->
      val c = when (slot.severity) {
        com.example.domain.TafTimelineSeverity.CRITICAL -> pal.tailwindNegative
        com.example.domain.TafTimelineSeverity.HAZARD -> pal.metarAmber
        com.example.domain.TafTimelineSeverity.CHANGE -> Color(2, 132, 199)
        com.example.domain.TafTimelineSeverity.NORMAL -> pal.headwindPositive
      }
      g2.font = Font("Consolas", Font.BOLD, 10)
      g2.color = c
      g2.drawString("${slot.badgeLabel.take(10)} ${slot.startLabelUtc}", padL, y + 12)

      // Track background
      g2.color = pal.panelSurface
      g2.fillRoundRect(barLeft, y + 2, barW, 13, 4, 4)

      val sx = barLeft + ((slot.startHourOffset.toDouble() / totalH.toDouble()) * barW).toInt()
      val sw = (((slot.endHourOffset - slot.startHourOffset).toDouble() / totalH.toDouble()) * barW).toInt().coerceAtLeast(14)
      g2.color = c
      g2.fillRoundRect(sx, y + 2, sw.coerceAtMost(barLeft + barW - sx), 13, 4, 4)

      if (slot.hazardTags.isNotEmpty()) {
        g2.color = Color.WHITE
        g2.font = Font("Consolas", Font.BOLD, 9)
        g2.drawString(slot.hazardTags.joinToString("/"), sx + 4, y + 12)
      }
      y += 20
    }
    g2.dispose()
  }
}

