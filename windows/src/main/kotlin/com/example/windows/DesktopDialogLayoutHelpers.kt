package com.example.windows

import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Insets
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.Scrollable
import javax.swing.SwingUtilities
import javax.swing.table.TableCellRenderer
import kotlin.math.max
import kotlin.math.min

/**
 * FlowLayout subclass that wraps components cleanly across multiple rows
 * within the container width instead of clipping off the right edge.
 */
class WrapFlowLayout(
  align: Int = LEFT,
  hgap: Int = 6,
  vgap: Int = 4,
) : FlowLayout(align, hgap, vgap) {

  override fun preferredLayoutSize(target: Container): Dimension = layoutSize(target, preferred = true)

  override fun minimumLayoutSize(target: Container): Dimension {
    val dim = layoutSize(target, preferred = false)
    dim.width -= (hgap + 1)
    return dim
  }

  private fun layoutSize(target: Container, preferred: Boolean): Dimension {
    synchronized(target.treeLock) {
      var targetWidth = target.width
      var container: Container? = target
      while (targetWidth <= 0 && container != null) {
        container = container.parent
        if (container != null && container.width > 0) {
          targetWidth = container.width
          break
        }
      }
      if (targetWidth <= 0) {
        targetWidth = 680
      }

      val hgap = hgap
      val vgap = vgap
      val insets: Insets = target.insets
      val horizontalInsetsAndGap = insets.left + insets.right + (hgap * 2)
      val maxWidth = (targetWidth - horizontalInsetsAndGap).coerceAtLeast(180)

      val dim = Dimension(0, 0)
      var rowWidth = 0
      var rowHeight = 0

      val nmembers = target.componentCount
      for (i in 0 until nmembers) {
        val m = target.getComponent(i)
        if (m.isVisible) {
          val d = if (preferred) m.preferredSize else m.minimumSize
          if (rowWidth + d.width > maxWidth && rowWidth > 0) {
            addRow(dim, rowWidth, rowHeight)
            rowWidth = 0
            rowHeight = 0
          }
          if (rowWidth != 0) {
            rowWidth += hgap
          }
          rowWidth += d.width
          rowHeight = max(rowHeight, d.height)
        }
      }
      addRow(dim, rowWidth, rowHeight)

      dim.width = min(maxWidth + horizontalInsetsAndGap, max(dim.width + horizontalInsetsAndGap, insets.left + insets.right + 40))
      dim.height += insets.top + insets.bottom + vgap * 2

      val scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane::class.java, target)
      if (scrollPane != null && target.isValid) {
        dim.width -= (hgap + 1)
      }
      return dim
    }
  }

  private fun addRow(dim: Dimension, rowWidth: Int, rowHeight: Int) {
    dim.width = max(dim.width, rowWidth)
    if (dim.height > 0) {
      dim.height += vgap
    }
    dim.height += rowHeight
  }
}

/**
 * Vertical BoxLayout panel implementing Scrollable so its width tracks the JScrollPane
 * viewport cleanly — preventing accidental horizontal scrollbars and enabling full word-wrap.
 */
class ScrollableCardColumn(
  private val unitIncrementPx: Int = 28,
) : JPanel(), Scrollable {

  init {
    layout = BoxLayout(this, BoxLayout.Y_AXIS)
  }

  override fun getPreferredScrollableViewportSize(): Dimension = preferredSize

  override fun getScrollableUnitIncrement(visibleRect: Rectangle?, orientation: Int, direction: Int): Int =
    unitIncrementPx

  override fun getScrollableBlockIncrement(visibleRect: Rectangle?, orientation: Int, direction: Int): Int =
    ((visibleRect?.height ?: 240) * 0.85).toInt().coerceAtLeast(unitIncrementPx * 2)

  override fun getScrollableTracksViewportWidth(): Boolean = true

  override fun getScrollableTracksViewportHeight(): Boolean = false
}

/**
 * Multi-line word-wrapping JTable cell renderer so long meteorological descriptions
 * never get cut off with single-line ellipsis (...).
 */
class MultiLineTableCellRenderer(
  private val styleProvider: (table: JTable, row: Int, column: Int, isSelected: Boolean) -> Triple<Color, Color, java.awt.Font?>,
) : JTextArea(), TableCellRenderer {

  init {
    lineWrap = true
    wrapStyleWord = true
    isOpaque = true
    isEditable = false
  }

  override fun getTableCellRendererComponent(
    table: JTable,
    value: Any?,
    isSelected: Boolean,
    hasFocus: Boolean,
    row: Int,
    column: Int,
  ): Component {
    text = value?.toString().orEmpty()
    val (bg, fg, customFont) = styleProvider(table, row, column, isSelected)
    background = bg
    foreground = fg
    font = customFont ?: table.font
    border = BorderFactory.createEmptyBorder(5, 7, 5, 7)

    val colWidth = table.columnModel.getColumn(column).width.coerceAtLeast(60)
    setSize(colWidth, Short.MAX_VALUE.toInt())
    return this
  }
}

fun adjustWrappedTableRowHeights(table: JTable, minRowHeight: Int = 28) {
  if (table.rowCount == 0 || table.columnCount == 0) return
  for (row in 0 until table.rowCount) {
    var maxH = minRowHeight
    for (col in 0 until table.columnCount) {
      val renderer = table.getCellRenderer(row, col)
      val comp = table.prepareRenderer(renderer, row, col)
      val colW = table.columnModel.getColumn(col).width.coerceAtLeast(table.columnModel.getColumn(col).preferredWidth)
      if (colW > 0) {
        comp.setSize(colW, Short.MAX_VALUE.toInt())
      }
      val prefH = comp.preferredSize.height
      if (prefH > maxH) {
        maxH = prefH
      }
    }
    if (table.getRowHeight(row) != maxH) {
      table.setRowHeight(row, maxH)
    }
  }
}

fun computeDialogBoundsWithinWorkArea(
  desiredWidth: Int,
  desiredHeight: Int,
  workArea: Rectangle,
  ownerBounds: Rectangle? = null,
): Rectangle {
  val safeW = max(360, min(desiredWidth, (workArea.width * 0.92).toInt().coerceAtLeast(min(360, workArea.width))))
  val safeH = max(280, min(desiredHeight, (workArea.height * 0.88).toInt().coerceAtLeast(min(280, workArea.height))))
  val minX = workArea.x + 8
  val minY = workArea.y + 8
  val maxX = max(minX, workArea.x + workArea.width - safeW - 8)
  val maxY = max(minY, workArea.y + workArea.height - safeH - 8)
  val rawX = if (ownerBounds != null && ownerBounds.width > 0) {
    ownerBounds.x + (ownerBounds.width - safeW) / 2
  } else {
    workArea.x + (workArea.width - safeW) / 2
  }
  val rawY = if (ownerBounds != null && ownerBounds.height > 0) {
    ownerBounds.y + (ownerBounds.height - safeH) / 2
  } else {
    workArea.y + (workArea.height - safeH) / 2
  }
  return Rectangle(
    rawX.coerceIn(minX, maxX),
    rawY.coerceIn(minY, maxY),
    min(safeW, workArea.width - 16).coerceAtLeast(240),
    min(safeH, workArea.height - 16).coerceAtLeast(200),
  )
}

fun resolveScreenWorkArea(anchor: Component?): Rectangle {
  val gc = anchor?.graphicsConfiguration
  if (gc != null) {
    val sb = gc.bounds
    val ins = Toolkit.getDefaultToolkit().getScreenInsets(gc)
    val w = (sb.width - ins.left - ins.right).coerceAtLeast(480)
    val h = (sb.height - ins.top - ins.bottom).coerceAtLeast(360)
    return Rectangle(sb.x + ins.left, sb.y + ins.top, w, h)
  }
  return runCatching {
    java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
  }.getOrElse {
    Rectangle(0, 0, 1280, 720)
  }
}

fun fitWindowToWorkArea(window: Window, anchor: Component?, desiredWidth: Int, desiredHeight: Int) {
  val workArea = resolveScreenWorkArea(anchor ?: window.owner)
  val ownerBounds = window.owner?.takeIf { it.isShowing }?.bounds
  val rect = computeDialogBoundsWithinWorkArea(desiredWidth, desiredHeight, workArea, ownerBounds)
  if (window is javax.swing.JDialog) {
    window.isResizable = true
  }
  window.minimumSize = Dimension(min(440, rect.width), min(320, rect.height))
  window.bounds = rect
}
