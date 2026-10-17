package com.z80asm.plugin.ui

import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Insets
import javax.swing.JScrollPane
import javax.swing.SwingUtilities

/**
 * A FlowLayout subclass that supports automatic line wrapping for responsive toolbars and panels.
 */
class WrapLayout(
    align: Int = LEFT,
    hgap: Int = 5,
    vgap: Int = 5
) : FlowLayout(align, hgap, vgap) {

    override fun preferredLayoutSize(target: Container): Dimension {
        return layoutSize(target, true)
    }

    override fun minimumLayoutSize(target: Container): Dimension {
        val min = layoutSize(target, false)
        min.width -= (hgap + 1)
        return min
    }

    private fun layoutSize(target: Container, preferred: Boolean): Dimension {
        synchronized(target.treeLock) {
            var targetWidth = target.width
            if (targetWidth == 0) {
                val parent = target.parent
                if (parent != null) {
                    targetWidth = parent.width
                }
            }
            if (targetWidth == 0) {
                targetWidth = Integer.MAX_VALUE
            }

            val insets: Insets = target.insets
            val horizontalInsets = insets.left + insets.right + hgap * 2
            val maxLineWidth = (targetWidth - horizontalInsets).coerceAtLeast(0)

            val dim = Dimension(0, 0)
            var rowWidth = 0
            var rowHeight = 0

            val count = target.componentCount
            for (i in 0 until count) {
                val m: Component = target.getComponent(i)
                if (m.isVisible) {
                    val d = if (preferred) m.preferredSize else m.minimumSize
                    if (rowWidth + d.width > maxLineWidth && rowWidth > 0) {
                        dim.width = maxOf(dim.width, rowWidth)
                        dim.height += rowHeight + vgap
                        rowWidth = 0
                        rowHeight = 0
                    }
                    if (rowWidth != 0) {
                        rowWidth += hgap
                    }
                    rowWidth += d.width
                    rowHeight = maxOf(rowHeight, d.height)
                }
            }
            dim.width = maxOf(dim.width, rowWidth)
            dim.height += rowHeight
            dim.width += insets.left + insets.right + hgap * 2
            dim.height += insets.top + insets.bottom + vgap * 2

            val scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane::class.java, target) as? JScrollPane
            if (scrollPane != null && target.isValid) {
                dim.width -= (hgap + 1)
            }

            return dim
        }
    }
}
