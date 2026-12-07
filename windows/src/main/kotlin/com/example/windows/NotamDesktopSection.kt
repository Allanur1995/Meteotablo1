package com.example.windows

import com.example.domain.LocalizationManager
import com.example.model.AppLanguage
import com.example.model.NotamCategory
import com.example.model.NotamNotice
import com.example.model.NotamSeverity
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.SwingUtilities

enum class DesktopNotamFilter {
  ALL,
  IMPORTANT,
  RUNWAY,
}

class NotamDesktopSection(
  private val onRefresh: () -> Unit,
  private val onApplyRawFeed: (String) -> Unit,
) : JPanel(BorderLayout(6, 6)) {

  private val titleLabel = JLabel("NOTAM · UTAM (0)")
  private val statusLabel = JLabel("")
  private val criticalPill = JLabel("")
  private val highPill = JLabel("")

  private val filterAllBtn = JButton("Все")
  private val filterImportantBtn = JButton("Важные")
  private val filterRunwayBtn = JButton("ВПП")
  private val pasteBtn = JButton("Вставить NOTAM")
  private val refreshBtn = JButton("↻")

  private val cardsRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4))
  private val cardsScroll = JScrollPane(
    cardsRow,
    JScrollPane.VERTICAL_SCROLLBAR_NEVER,
    JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED,
  )

  private var activeFilter: DesktopNotamFilter = DesktopNotamFilter.ALL
  private var lastState: DesktopUiState? = null

  init {
    border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    titleLabel.font = Font("Segoe UI", Font.BOLD, 13)
    statusLabel.font = Font("Segoe UI", Font.PLAIN, 11)
    criticalPill.font = Font("Segoe UI", Font.BOLD, 10)
    criticalPill.isOpaque = true
    criticalPill.border = BorderFactory.createEmptyBorder(2, 6, 2, 6)
    highPill.font = Font("Segoe UI", Font.BOLD, 10)
    highPill.isOpaque = true
    highPill.border = BorderFactory.createEmptyBorder(2, 6, 2, 6)

    val titleStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(titleLabel)
      add(statusLabel)
    }

    val controlsRight = JPanel(FlowLayout(FlowLayout.RIGHT, 5, 0)).apply {
      isOpaque = false
      add(criticalPill)
      add(highPill)
      add(filterAllBtn)
      add(filterImportantBtn)
      add(filterRunwayBtn)
      add(pasteBtn)
      add(refreshBtn)
    }

    val headerBar = JPanel(BorderLayout(8, 2)).apply {
      isOpaque = false
      add(titleStack, BorderLayout.WEST)
      add(controlsRight, BorderLayout.EAST)
    }

    cardsRow.isOpaque = true
    cardsScroll.border = null
    cardsScroll.preferredSize = Dimension(600, 152)
    cardsScroll.horizontalScrollBar.unitIncrement = 18

    add(headerBar, BorderLayout.NORTH)
    add(cardsScroll, BorderLayout.CENTER)

    filterAllBtn.addActionListener {
      activeFilter = DesktopNotamFilter.ALL
      lastState?.let { applyState(it) }
    }
    filterImportantBtn.addActionListener {
      activeFilter = DesktopNotamFilter.IMPORTANT
      lastState?.let { applyState(it) }
    }
    filterRunwayBtn.addActionListener {
      activeFilter = DesktopNotamFilter.RUNWAY
      lastState?.let { applyState(it) }
    }
    refreshBtn.addActionListener { onRefresh() }
    pasteBtn.addActionListener {
      lastState?.let { openImportDialog(it) }
    }
  }

  fun applyState(state: DesktopUiState) {
    lastState = state
    val pal = state.palette
    val lang = state.appLanguage
    val notices = state.notamNotices

    val criticalCount = notices.count { it.severity == NotamSeverity.CRITICAL }
    val highCount = notices.count { it.severity == NotamSeverity.HIGH }

    background = pal.panelSurface
    border = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(if (criticalCount > 0) pal.tailwindNegative else pal.border, 1),
      BorderFactory.createEmptyBorder(8, 10, 8, 10),
    )

    titleLabel.text = "NOTAM · ${state.station.icao} (${notices.size})"
    titleLabel.foreground = pal.textPrimary
    statusLabel.text = state.notamStatusMessage
      ?: if (state.isLoadingNotams) {
        LocalizationManager.pick(lang, "Загрузка ленты NOTAM…", "Fetching NOTAM feed…", "NOTAM ýüklenýär…")
      } else {
        LocalizationManager.pick(
          lang,
          "Нажмите на карточку NOTAM для полной информации",
          "Click any NOTAM card for full details",
          "Doly maglumat üçin NOTAM kartasyna basyň",
        )
      }
    statusLabel.foreground = pal.textSecondary

    criticalPill.isVisible = criticalCount > 0
    criticalPill.text = "$criticalCount ${NotamSeverity.CRITICAL.localizedLabel(lang)}"
    criticalPill.background = pal.tailwindNegative
    criticalPill.foreground = Color.WHITE

    highPill.isVisible = highCount > 0
    highPill.text = "$highCount ${NotamSeverity.HIGH.localizedLabel(lang)}"
    highPill.background = pal.metarAmber
    highPill.foreground = Color.WHITE

    filterAllBtn.text = "${LocalizationManager.pick(lang, "Все", "All", "Hemmesi")} (${notices.size})"
    filterImportantBtn.text =
      "${LocalizationManager.pick(lang, "Важные", "Important", "Möhüm")} (${notices.count { it.severity != NotamSeverity.INFO || it.isImportantHighlight }})"
    filterRunwayBtn.text =
      "${LocalizationManager.pick(lang, "ВПП", "RWY", "UGZ")} (${notices.count { it.affectedRunways.isNotEmpty() || it.category == NotamCategory.RUNWAY }})"
    pasteBtn.text = LocalizationManager.pick(lang, "Вставить NOTAM", "Paste NOTAM", "NOTAM goý")
    refreshBtn.text = if (state.isLoadingNotams) "…" else "↻"
    refreshBtn.isEnabled = !state.isLoadingNotams

    DesktopThemeHelper.styleButton(filterAllBtn, pal, isActive = activeFilter == DesktopNotamFilter.ALL, accentBorder = pal.metarAmber)
    DesktopThemeHelper.styleButton(filterImportantBtn, pal, isActive = activeFilter == DesktopNotamFilter.IMPORTANT, accentBorder = pal.metarAmber)
    DesktopThemeHelper.styleButton(filterRunwayBtn, pal, isActive = activeFilter == DesktopNotamFilter.RUNWAY, accentBorder = pal.metarAmber)
    DesktopThemeHelper.styleButton(pasteBtn, pal, isActive = false, accentBorder = pal.accentCyan)
    DesktopThemeHelper.styleButton(refreshBtn, pal, isActive = false)

    cardsRow.removeAll()
    cardsRow.background = pal.secondaryFieldBackground
    cardsScroll.background = pal.secondaryFieldBackground
    cardsScroll.viewport.background = pal.secondaryFieldBackground

    val filtered = when (activeFilter) {
      DesktopNotamFilter.ALL -> notices
      DesktopNotamFilter.IMPORTANT -> notices.filter { it.severity != NotamSeverity.INFO || it.isImportantHighlight }
      DesktopNotamFilter.RUNWAY -> notices.filter { it.affectedRunways.isNotEmpty() || it.category == NotamCategory.RUNWAY }
    }

    if (filtered.isEmpty()) {
      val emptyMsg = JLabel(
        LocalizationManager.pick(
          lang,
          "Активных NOTAM для ${state.station.icao} не получено. Нажмите ↻ или «Вставить NOTAM».",
          "No active NOTAMs for ${state.station.icao}. Click ↻ or Paste NOTAM.",
          "${state.station.icao} üçin işjeň NOTAM ýok. ↻ ýa-da «NOTAM goý» basyň.",
        ),
      ).apply {
        foreground = pal.textSecondary
        font = Font("Segoe UI", Font.PLAIN, 12)
        border = BorderFactory.createEmptyBorder(26, 12, 26, 12)
      }
      cardsRow.add(emptyMsg)
    } else {
      filtered.forEach { notice ->
        cardsRow.add(buildCard(notice, state))
      }
    }

    cardsRow.revalidate()
    cardsRow.repaint()
  }

  private fun buildCard(
    notice: NotamNotice,
    state: DesktopUiState,
  ): JPanel {
    val pal = state.palette
    val lang = state.appLanguage
    val accent = when (notice.severity) {
      NotamSeverity.CRITICAL -> pal.tailwindNegative
      NotamSeverity.HIGH -> pal.metarAmber
      NotamSeverity.INFO -> pal.accentCyan
    }

    val card = JPanel(BorderLayout(4, 4)).apply {
      preferredSize = Dimension(288, 128)
      background = pal.fieldBackground
      cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
      border = BorderFactory.createCompoundBorder(
        BorderFactory.createMatteBorder(3, 1, 1, 1, accent),
        BorderFactory.createEmptyBorder(7, 9, 7, 9),
      )
    }

    val badgeStrip = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
      isOpaque = false
      add(
        JLabel(notice.severity.localizedLabel(lang)).apply {
          isOpaque = true
          background = accent
          foreground = Color.WHITE
          font = Font("Segoe UI", Font.BOLD, 10)
          border = BorderFactory.createEmptyBorder(1, 5, 1, 5)
        },
      )
      add(
        JLabel(notice.id).apply {
          foreground = pal.textPrimary
          font = Font("Consolas", Font.BOLD, 11)
        },
      )
      if (notice.affectedRunways.isNotEmpty()) {
        add(
          JLabel("RWY ${notice.affectedRunways.joinToString("/")}").apply {
            foreground = pal.metarAmber
            font = Font("Consolas", Font.BOLD, 10)
          },
        )
      }
    }

    val headlineLabel = JLabel(notice.headline).apply {
      foreground = accent
      font = Font("Segoe UI", Font.BOLD, 12)
    }

    val summaryArea = JTextArea(notice.summary).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      background = pal.fieldBackground
      foreground = pal.textPrimary
      font = Font("Segoe UI", Font.PLAIN, 11)
      border = null
      cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    }

    val validityLabel = JLabel("${notice.validFromUtc} → ${notice.validToUtc}  ·  ${notice.sourceLabel}").apply {
      foreground = pal.textSecondary
      font = Font("Consolas", Font.PLAIN, 10)
    }

    val bodyStack = JPanel().apply {
      layout = BoxLayout(this, BoxLayout.Y_AXIS)
      isOpaque = false
      add(headlineLabel)
      add(Box.createVerticalStrut(3))
      add(summaryArea)
    }

    card.add(badgeStrip, BorderLayout.NORTH)
    card.add(bodyStack, BorderLayout.CENTER)
    card.add(validityLabel, BorderLayout.SOUTH)

    val clickAdapter = object : MouseAdapter() {
      override fun mouseClicked(e: MouseEvent?) {
        openDetailDialog(notice, state)
      }
    }
    card.addMouseListener(clickAdapter)
    summaryArea.addMouseListener(clickAdapter)
    return card
  }

  private fun openDetailDialog(
    notice: NotamNotice,
    state: DesktopUiState,
  ) {
    val owner = SwingUtilities.getWindowAncestor(this)
    val pal = state.palette
    val lang = state.appLanguage
    val dialog = JDialog(
      owner,
      "NOTAM ${notice.id} · ${notice.locationIcao}",
      java.awt.Dialog.ModalityType.APPLICATION_MODAL,
    )
    val root = JPanel(BorderLayout(10, 10)).apply {
      background = pal.panelSurface
      border = BorderFactory.createEmptyBorder(14, 14, 14, 14)
    }

    val meta = buildString {
      appendLine("${notice.severity.localizedLabel(lang)} · ${notice.headline}")
      appendLine("${LocalizationManager.pick(lang, "Действует:", "Valid:", "Güýji:")} ${notice.validFromUtc} → ${notice.validToUtc}")
      if (!notice.scheduleText.isNullOrBlank()) {
        appendLine("D) ${notice.scheduleText}")
      }
      if (!notice.lowerLimit.isNullOrBlank() || !notice.upperLimit.isNullOrBlank()) {
        appendLine("F)–G): ${notice.lowerLimit ?: "SFC"} — ${notice.upperLimit ?: "UNL"}")
      }
      if (notice.affectedRunways.isNotEmpty()) {
        appendLine("RWY: ${notice.affectedRunways.joinToString(", ")}")
      }
      if (notice.qCode.isNotBlank()) {
        appendLine("Q-Code: ${notice.qCode}")
      }
      append("${LocalizationManager.pick(lang, "Источник:", "Source:", "Çeşme:")} ${notice.sourceLabel}")
    }

    val metaArea = JTextArea(meta).apply {
      isEditable = false
      background = pal.panelSurface
      foreground = pal.textPrimary
      font = Font("Segoe UI", Font.BOLD, 12)
      border = null
    }
    val rawArea = JTextArea(notice.rawText).apply {
      isEditable = false
      lineWrap = true
      wrapStyleWord = true
      background = pal.fieldBackground
      foreground = pal.textPrimary
      font = Font("Consolas", Font.PLAIN, 12)
      border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    }

    val copyBtn = JButton(LocalizationManager.pick(lang, "Копировать", "Copy", "Göçür")).apply {
      addActionListener {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(notice.rawText), null)
        text = LocalizationManager.pick(lang, "Скопировано", "Copied", "Göçürildi")
      }
    }
    val closeBtn = JButton(LocalizationManager.pick(lang, "Закрыть", "Close", "Ýap")).apply {
      addActionListener { dialog.dispose() }
    }
    DesktopThemeHelper.styleButton(copyBtn, pal, isActive = false, accentBorder = pal.accentCyan)
    DesktopThemeHelper.styleButton(closeBtn, pal, isActive = true, accentBorder = pal.metarAmber)

    val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0)).apply {
      isOpaque = false
      add(copyBtn)
      add(closeBtn)
    }

    root.add(metaArea, BorderLayout.NORTH)
    root.add(JScrollPane(rawArea), BorderLayout.CENTER)
    root.add(buttons, BorderLayout.SOUTH)

    dialog.contentPane = root
    dialog.size = Dimension(560, 400)
    dialog.setLocationRelativeTo(owner)
    dialog.isVisible = true
  }

  private fun openImportDialog(state: DesktopUiState) {
    val owner = SwingUtilities.getWindowAncestor(this)
    val pal = state.palette
    val lang = state.appLanguage
    val dialog = JDialog(
      owner,
      LocalizationManager.pick(
        lang,
        "Вставить бюллетень NOTAM (${state.station.icao})",
        "Paste NOTAM Bulletin (${state.station.icao})",
        "NOTAM Býulletenini Goý (${state.station.icao})",
      ),
      java.awt.Dialog.ModalityType.APPLICATION_MODAL,
    )
    val root = JPanel(BorderLayout(8, 8)).apply {
      background = pal.panelSurface
      border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
    }
    val prompt = JLabel(
      LocalizationManager.pick(
        lang,
        "Вставьте текст ICAO/AFTN NOTAM или JSON — будут отфильтрованы и выделены сообщения для ${state.station.icao}:",
        "Paste raw ICAO/AFTN NOTAM or JSON — notices matching ${state.station.icao} will be filtered and highlighted:",
        "ICAO/AFTN NOTAM ýa-da JSON goýuň — ${state.station.icao} üçin habarlar süzüler:",
      ),
    ).apply {
      foreground = pal.textPrimary
      font = Font("Segoe UI", Font.PLAIN, 12)
    }
    val inputArea = JTextArea().apply {
      lineWrap = true
      wrapStyleWord = true
      background = pal.fieldBackground
      foreground = pal.textPrimary
      font = Font("Consolas", Font.PLAIN, 12)
      border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
    }
    val parseBtn = JButton(LocalizationManager.pick(lang, "Разобрать NOTAM", "Parse NOTAMs", "NOTAM Derňe")).apply {
      addActionListener {
        val text = inputArea.text.trim()
        if (text.isNotBlank()) {
          onApplyRawFeed(text)
          dialog.dispose()
        }
      }
    }
    val cancelBtn = JButton(LocalizationManager.pick(lang, "Отмена", "Cancel", "Ýatyr")).apply {
      addActionListener { dialog.dispose() }
    }
    DesktopThemeHelper.styleAccentButton(parseBtn, pal.metarAmber, Color.WHITE)
    DesktopThemeHelper.styleButton(cancelBtn, pal, isActive = false)

    val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0)).apply {
      isOpaque = false
      add(cancelBtn)
      add(parseBtn)
    }
    root.add(prompt, BorderLayout.NORTH)
    root.add(JScrollPane(inputArea), BorderLayout.CENTER)
    root.add(actions, BorderLayout.SOUTH)
    dialog.contentPane = root
    dialog.size = Dimension(560, 360)
    dialog.setLocationRelativeTo(owner)
    dialog.isVisible = true
  }
}
