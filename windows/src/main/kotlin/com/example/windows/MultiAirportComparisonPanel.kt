package com.example.windows

import com.example.data.AirportCatalog
import com.example.domain.AirportMapProjection
import com.example.domain.AviationPerformanceCalculator
import com.example.domain.AviationWeatherParser
import com.example.domain.FlightCategory
import com.example.domain.LocalizationManager
import com.example.domain.RunwayBrakingAnalyzer
import com.example.domain.UnitConverter
import com.example.model.AppLanguage
import com.example.model.CloudAltitudeUnit
import com.example.model.PressureUnit
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Insets
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.JTextField
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.DefaultTableModel

class MultiAirportComparisonPanel(
  private val onBackToBoard: () -> Unit,
  private val onOpenStationOnBoard: (String) -> Unit,
  private val onRefreshAirports: (List<String>) -> Unit,
  private val onFetchSingleAirport: (String) -> Unit,
) : JPanel(BorderLayout(8, 8)) {

  private var lastState: DesktopUiState? = null
  private val comparedIcaos = mutableListOf("UTAM", "UTAA", "UTAK", "UTAV")
  private var seededFromFavs = false

  private val backBtn = JButton("← На табло")
  private val titleLabel = JLabel("Сравнение аэродромов (Основной / Запасные)")
  private val subtitleLabel = JLabel("")
  private val addField = JTextField(6)
  private val addBtn = JButton("+ ICAO")
  private val refreshAllBtn = JButton("Обновить все")
  private val openSelectedBtn = JButton("На табло")
  private val quickChipsPanel = JPanel(WrapFlowLayout(FlowLayout.LEFT, 5, 3))

  private val tableModel = object : DefaultTableModel() {
    override fun isCellEditable(row: Int, column: Int): Boolean = false
  }
  private val table = JTable(tableModel)
  private val scrollPane = JScrollPane(table)

  init {
    border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    titleLabel.font = Font("Segoe UI", Font.BOLD, 16)
    subtitleLabel.font = Font("Consolas", Font.BOLD, 11)
    subtitleLabel.putClientProperty("themeRole", "secondary")
    addField.font = Font("Consolas", Font.BOLD, 12)
    quickChipsPanel.isOpaque = false

    val headLeft = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
      isOpaque = false
      add(backBtn)
      val titles = JPanel(java.awt.GridLayout(2, 1, 0, 1)).apply {
        isOpaque = false
        add(titleLabel)
        add(subtitleLabel)
      }
      add(titles)
    }
    val headRight = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 2)).apply {
      isOpaque = false
      add(JLabel("ICAO:"))
      add(addField)
      add(addBtn)
      add(refreshAllBtn)
      add(openSelectedBtn)
    }
    val topBar = JPanel(BorderLayout(8, 4)).apply {
      isOpaque = false
      add(headLeft, BorderLayout.WEST)
      add(headRight, BorderLayout.EAST)
    }
    val northWrap = JPanel(BorderLayout(6, 6)).apply {
      isOpaque = false
      add(topBar, BorderLayout.NORTH)
      add(quickChipsPanel, BorderLayout.SOUTH)
    }

    table.font = Font("Consolas", Font.PLAIN, 12)
    table.rowHeight = 28
    table.autoResizeMode = JTable.AUTO_RESIZE_OFF
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)

    add(northWrap, BorderLayout.NORTH)
    add(scrollPane, BorderLayout.CENTER)

    backBtn.addActionListener { onBackToBoard() }
    addBtn.addActionListener { addAlternateFromField() }
    addField.addActionListener { addAlternateFromField() }
    refreshAllBtn.addActionListener { onRefreshAirports(comparedIcaos.toList()) }
    openSelectedBtn.addActionListener {
      val col = table.selectedColumn
      if (col >= 1 && col - 1 in comparedIcaos.indices) {
        onOpenStationOnBoard(comparedIcaos[col - 1])
      } else if (comparedIcaos.size >= 2) {
        onOpenStationOnBoard(comparedIcaos[1])
      }
    }
  }

  private fun addAlternateFromField() {
    val clean = addField.text.trim().uppercase().filter { it.isLetter() }.take(4)
    if (clean.length == 4) {
      if (clean !in comparedIcaos) {
        comparedIcaos.add(clean)
      }
      addField.text = ""
      onFetchSingleAirport(clean)
      lastState?.let { applyState(it) }
    }
  }

  fun customPaintedComponents(): Set<Component> = setOf(table)

  fun currentComparedIcaos(): List<String> = comparedIcaos.toList()

  fun tableRowCount(): Int = tableModel.rowCount

  fun applyState(state: DesktopUiState) {
    lastState = state
    val pal = state.palette
    val lang = state.appLanguage

    if (!seededFromFavs) {
      seededFromFavs = true
      comparedIcaos.clear()
      comparedIcaos.add(state.station.icao)
      state.favoriteIcaos.forEach { fav ->
        val up = fav.trim().uppercase()
        if (up.length == 4 && up !in comparedIcaos) comparedIcaos.add(up)
      }
      listOf("UTAA", "UTAK", "UTAV", "UTAT", "UTAM").forEach { fb ->
        if (comparedIcaos.size < 4 && fb !in comparedIcaos) comparedIcaos.add(fb)
      }
    } else if (state.station.icao !in comparedIcaos) {
      comparedIcaos.add(0, state.station.icao)
    } else {
      // keep active station first for clear side-by-side comparison
      comparedIcaos.remove(state.station.icao)
      comparedIcaos.add(0, state.station.icao)
    }

    DesktopThemeHelper.styleCard(this, pal, topAccent = pal.accentCyan, padding = Insets(8, 10, 8, 10))
    backBtn.text = LocalizationManager.pick(lang, "← На табло", "← Board", "← Tablo")
    titleLabel.text = LocalizationManager.pick(
      lang,
      "Сравнение аэродромов (Основной / Запасные)",
      "Multi-Airport Side-by-Side Comparison",
      "Aerodromlary deňeşdirme tablosy (Esasy / Ätiýaçlyk)",
    )
    subtitleLabel.text = LocalizationManager.pick(
      lang,
      "Аэродромов: ${comparedIcaos.size} · Основной: ${state.station.icao} · Лимит бок. ветра ${state.alertConfig.maxCrosswindKt} kt",
      "Aerodromes: ${comparedIcaos.size} · Primary: ${state.station.icao} · Crosswind limit ${state.alertConfig.maxCrosswindKt} kt",
      "Aerodrom: ${comparedIcaos.size} · Esasy: ${state.station.icao} · Gapdal çäk ${state.alertConfig.maxCrosswindKt} kt",
    )
    addBtn.text = "+ ICAO"
    refreshAllBtn.text = if (state.isRefreshingMap) {
      LocalizationManager.pick(lang, "⟳ Загрузка...", "⟳ Refreshing...", "⟳ Ýüklenýär...")
    } else {
      LocalizationManager.pick(lang, "Обновить все", "Refresh All", "Ählisini täzele")
    }
    openSelectedBtn.text = LocalizationManager.pick(lang, "Открыть на табло", "Open on Board", "Tabloda aç")
    addField.background = pal.fieldBackground
    addField.foreground = pal.textPrimary
    addField.caretColor = pal.textPrimary
    DesktopThemeHelper.styleButton(backBtn, pal, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleButton(addBtn, pal, padding = Insets(4, 8, 4, 8))
    DesktopThemeHelper.styleAccentButton(refreshAllBtn, bg = pal.accentCyan, fg = Color.WHITE, padding = Insets(5, 10, 5, 10))
    DesktopThemeHelper.styleButton(openSelectedBtn, pal, isActive = true, accentBorder = pal.metarAmber, padding = Insets(4, 10, 4, 10))

    quickChipsPanel.removeAll()
    listOf("UTAM", "UTAA", "UTAK", "UTAV", "UTAT", "UTAN", "OMDB", "UUDD").forEach { code ->
      val active = code in comparedIcaos
      quickChipsPanel.add(
        JButton(if (active && code != state.station.icao) "✓ $code" else code).apply {
          font = Font("Consolas", Font.BOLD, 11)
          DesktopThemeHelper.styleButton(
            btn = this,
            pal = pal,
            isActive = active,
            accentBorder = if (code == state.station.icao) pal.metarAmber else if (active) pal.accentCyan else null,
            padding = Insets(3, 8, 3, 8),
          )
          addActionListener {
            if (active && code != state.station.icao && comparedIcaos.size > 1) {
              comparedIcaos.remove(code)
            } else if (!active) {
              comparedIcaos.add(code)
              onFetchSingleAirport(code)
            }
            lastState?.let { applyState(it) }
          }
        },
      )
    }

    // Build side-by-side matrix rows
    val columns = arrayOfNulls<String>(1 + comparedIcaos.size)
    columns[0] = LocalizationManager.pick(lang, "Параметр", "Parameter", "Görkeziji")
    comparedIcaos.forEachIndexed { i, code ->
      val st = if (code == state.station.icao) state.station else AirportCatalog.findOrDefault(code)
      val tag = if (code == state.station.icao) LocalizationManager.pick(lang, "[ОСН]", "[MAIN]", "[ESASY]") else "[ALTN]"
      columns[1 + i] = "$code $tag (${st.localizedCity(lang)})"
    }

    val rowDefs = listOf(
      "cat" to LocalizationManager.pick(lang, "Категория", "Flight Cat", "Kategoriýa"),
      "obs" to "METAR UTC",
      "wind" to LocalizationManager.pick(lang, "Ветер / Порыв", "Wind / Gust", "Şemal / Güýçl."),
      "rwy" to LocalizationManager.pick(lang, "ВПП / Бок. ветер", "Active RWY / XW", "UGZ / Gapdal"),
      "vis" to LocalizationManager.pick(lang, "Видимость / RVR", "Vis / RVR", "Görüş / RVR"),
      "ceil" to LocalizationManager.pick(lang, "ВНГО / База LCL", "Ceiling / LCL Base", "Araçäk / LCL"),
      "da" to LocalizationManager.pick(lang, "Выс. плотн. (DA)", "Density Alt (DA)", "Dykyzlyk (DA)"),
      "temp" to LocalizationManager.pick(lang, "T / Роса (ΔT)", "Temp / Dew Pt", "T / Çyglylyk"),
      "press" to "QNH / QFE",
      "braking" to LocalizationManager.pick(lang, "SNOWTAM / Сцепл.", "SNOWTAM / RWYCC", "SNOWTAM / RWYCC"),
      "taf" to LocalizationManager.pick(lang, "Прогноз TAF", "TAF Summary", "TAF Çaklama"),
    )

    val rowAlerts = HashMap<Pair<Int, Int>, Color>()
    val data = Array(rowDefs.size) { arrayOfNulls<String>(1 + comparedIcaos.size) }

    rowDefs.forEachIndexed { rIdx, (key, title) ->
      data[rIdx][0] = title
      comparedIcaos.forEachIndexed { cIdx, code ->
        val isPrimary = code == state.station.icao
        val st = if (isPrimary) state.station else AirportCatalog.findOrDefault(code)
        val wx = if (isPrimary) state.weather else state.mapWeatherByIcao[code]
        val colIndex = 1 + cIdx
        if (wx == null) {
          data[rIdx][colIndex] = LocalizationManager.pick(lang, "Нет данных", "No data", "Maglumat ýok")
          rowAlerts[rIdx to colIndex] = pal.textMuted
        } else {
          when (key) {
            "cat" -> {
              val cat = AirportMapProjection.evaluateFlightCategory(wx)
              data[rIdx][colIndex] = cat.localizedCode(lang)
              rowAlerts[rIdx to colIndex] = when (cat) {
                FlightCategory.VFR -> pal.headwindPositive
                FlightCategory.MVFR -> pal.metarAmber
                FlightCategory.IFR -> pal.tailwindNegative
                FlightCategory.UNKNOWN -> pal.textMuted
              }
            }
            "obs" -> {
              data[rIdx][colIndex] = "${wx.observationTimeUtc} · ${wx.sourceLabel.take(20)}"
            }
            "wind" -> {
              val spd = UnitConverter.formatWindSpeedValue(wx.wind.speedKt, state.windUnit)
              val gust = wx.wind.gustKt?.let { " G${UnitConverter.formatWindSpeedValue(it, state.windUnit)}" }.orEmpty()
              val uLbl = state.windUnit.localizedLabel(lang)
              data[rIdx][colIndex] = when {
                wx.wind.isCalm -> LocalizationManager.pick(lang, "Штиль", "Calm", "Ýelsiz")
                wx.wind.isVariable -> "VRB $spd$gust $uLbl"
                else -> "${String.format(Locale.US, "%03d°", wx.wind.directionDeg ?: 0)} $spd$gust $uLbl"
              }
              val windBreach = state.alertConfig.tableAlertsEnabled &&
                maxOf(wx.wind.speedKt, wx.wind.gustKt ?: wx.wind.speedKt) >= state.alertConfig.tableWindAlertKt
              if (windBreach) rowAlerts[rIdx to colIndex] = pal.tailwindNegative
            }
            "rwy" -> {
              val pair = st.runways.first()
              val c1 = AviationWeatherParser.calculateRunwayComponents(pair.primaryDesignator, pair.primaryHeadingDeg, wx.wind, wx.frictionCoeff, wx.rvrPrimaryMeters)
              val c2 = AviationWeatherParser.calculateRunwayComponents(pair.reciprocalDesignator, pair.reciprocalHeadingDeg, wx.wind, wx.frictionCoeff, wx.rvrReciprocalMeters)
              val best = if (c1.headwindKt >= c2.headwindKt) c1 else c2
              val xwDisp = UnitConverter.convertWindFromKnots(best.crosswindKt, state.windUnit)
              val uLbl = state.windUnit.localizedLabel(lang)
              val breach = state.alertConfig.isCrosswindExceeded(best.crosswindKt, null)
              data[rIdx][colIndex] = "${best.designator}: XW ${String.format(Locale.US, "%.1f", xwDisp)} $uLbl${if (breach) " ⚠" else ""}"
              rowAlerts[rIdx to colIndex] = if (breach) pal.tailwindNegative else pal.headwindPositive
            }
            "vis" -> {
              val (vStr, vUnit) = UnitConverter.formatVisibility(wx.visibilityMeters, wx.isCavok, state.visibilityUnit)
              val minRvr = listOfNotNull(wx.rvrPrimaryMeters, wx.rvrReciprocalMeters).minOrNull()
              val rvrLow = state.alertConfig.snowtamAlertsEnabled && minRvr != null && minRvr <= state.alertConfig.rvrAlertMeters
              val visLow = state.alertConfig.tableAlertsEnabled && wx.visibilityMeters != null && wx.visibilityMeters <= state.alertConfig.tableVisibilityAlertMeters
              data[rIdx][colIndex] = "$vStr $vUnit${minRvr?.let { " · RVR ${it}m" }.orEmpty()}"
              if (rvrLow || visLow) rowAlerts[rIdx to colIndex] = pal.tailwindNegative
            }
            "ceil" -> {
              val perf = AviationPerformanceCalculator.calculate(st, wx)
              val (cVal, cUnit) = UnitConverter.formatCeilingValueAndUnit(wx.ceilingMeters, wx.ceilingFeet, wx.isCavok, state.cloudAltitudeUnit)
              val lclStr = perf.calculatedCloudBaseMeters?.let { m ->
                if (state.cloudAltitudeUnit == CloudAltitudeUnit.METERS) "${m}m" else "${perf.calculatedCloudBaseFeet}ft"
              } ?: "--"
              data[rIdx][colIndex] = "$cVal $cUnit (LCL $lclStr)"
            }
            "da" -> {
              val perf = AviationPerformanceCalculator.calculate(st, wx)
              data[rIdx][colIndex] = perf.densityAltitudeFeet?.let { ft ->
                if (state.cloudAltitudeUnit == CloudAltitudeUnit.METERS) {
                  "${UnitConverter.feetToMeters(ft)}m ($ft ft)"
                } else {
                  "$ft ft (${UnitConverter.feetToMeters(ft)}m)"
                }
              } ?: "--"
              if (perf.highDensityAltitudeWarning) rowAlerts[rIdx to colIndex] = pal.metarAmber
            }
            "temp" -> {
              val tStr = wx.temperatureC?.let { "$it°" } ?: "--"
              val dpStr = wx.dewPointC?.let { "$it°" } ?: "--"
              val sp = if (wx.temperatureC != null && wx.dewPointC != null) wx.temperatureC - wx.dewPointC else null
              data[rIdx][colIndex] = "$tStr / $dpStr${sp?.let { " (Δ$it°)" }.orEmpty()}"
              if (sp != null && sp <= 2) rowAlerts[rIdx to colIndex] = pal.metarAmber
            }
            "press" -> {
              val qnhText = when (state.pressureUnit) {
                PressureUnit.HPA -> wx.qnhHpa?.let { "$it hPa" } ?: "--"
                PressureUnit.INHG -> wx.qnhInHg?.let { String.format(Locale.US, "%.2f\"", it) } ?: "--"
              }
              val qfeText = wx.qfeMmHg?.let { "$it мм" } ?: "--"
              data[rIdx][colIndex] = "$qnhText · $qfeText"
            }
            "braking" -> {
              val dispAlert = RunwayBrakingAnalyzer.evaluateDispatcherAlert(
                weather = wx,
                primaryRunwayDesignator = st.runways.first().primaryDesignator,
                alertConfig = state.alertConfig,
                language = lang,
              )
              data[rIdx][colIndex] = dispAlert.brakingReport.primaryState.summaryLine(lang)
              rowAlerts[rIdx to colIndex] = when {
                dispAlert.isCritical -> pal.tailwindNegative
                dispAlert.isAlert -> pal.metarAmber
                else -> pal.headwindPositive
              }
            }
            "taf" -> {
              data[rIdx][colIndex] = wx.rawTaf.ifBlank { "--" }
            }
          }
        }
      }
    }

    tableModel.setDataVector(data, columns)
    table.background = pal.fieldBackground
    table.foreground = pal.textPrimary
    table.gridColor = pal.border
    table.tableHeader.background = pal.secondaryFieldBackground
    table.tableHeader.foreground = pal.textPrimary
    table.tableHeader.font = Font("Segoe UI", Font.BOLD, 12)
    scrollPane.viewport.background = pal.fieldBackground
    scrollPane.border = BorderFactory.createLineBorder(pal.borderStrong, 1)

    for (c in 0 until table.columnCount) {
      table.columnModel.getColumn(c).preferredWidth = if (c == 0) 155 else 210
    }

    table.setDefaultRenderer(Object::class.java, object : DefaultTableCellRenderer() {
      override fun getTableCellRendererComponent(
        tbl: JTable?,
        value: Any?,
        isSelected: Boolean,
        hasFocus: Boolean,
        row: Int,
        column: Int,
      ): Component {
        val c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, column) as JLabel
        c.font = if (column == 0) Font("Segoe UI", Font.BOLD, 12) else Font("Consolas", Font.BOLD, 12)
        c.horizontalAlignment = SwingConstants.LEFT
        if (!isSelected) {
          c.background = if (row % 2 == 0) pal.panelSurface else pal.fieldBackground
          c.foreground = when {
            column == 0 -> pal.textSecondary
            rowAlerts.containsKey(row to column) -> rowAlerts[row to column]
            else -> pal.textPrimary
          }
        }
        c.border = BorderFactory.createEmptyBorder(2, 8, 2, 8)
        return c
      }
    })

    revalidate()
    repaint()
  }
}
