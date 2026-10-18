package com.z80asm.plugin.gutter

import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import javax.swing.Icon

class HexAddressIcon(
    val text: String,
    val isStale: Boolean = false
) : Icon {

    override fun getIconWidth(): Int {
        val font = getFont()
        val metrics = getFontMetrics(font)
        return metrics.stringWidth(text) + JBUI.scale(6)
    }

    override fun getIconHeight(): Int {
        return JBUI.scale(13)
    }

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as? Graphics2D ?: return
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val width = iconWidth
            val height = iconHeight
            val font = getFont()
            g2.font = font
            val metrics = g2.fontMetrics

            val isDark = UIUtil.isUnderDarcula()

            // Subtle badge background & border
            val badgeBg = if (isDark) {
                JBColor(Color(42, 45, 48), Color(42, 45, 48))
            } else {
                JBColor(Color(238, 240, 244), Color(238, 240, 244))
            }

            val borderCol = if (isDark) {
                JBColor(Color(68, 72, 80), Color(68, 72, 80))
            } else {
                JBColor(Color(200, 205, 215), Color(200, 205, 215))
            }

            val round = JBUI.scale(3).toFloat()
            val rect = RoundRectangle2D.Float(
                x.toFloat(),
                y.toFloat(),
                (width - 1).toFloat(),
                (height - 1).toFloat(),
                round,
                round
            )
            g2.color = badgeBg
            g2.fill(rect)
            g2.color = borderCol
            g2.draw(rect)

            // Text rendering
            val scheme = EditorColorsManager.getInstance().globalScheme
            val textCol = if (isStale) {
                JBColor.GRAY
            } else {
                scheme.getColor(EditorColors.LINE_NUMBERS_COLOR)
                    ?: if (isDark) JBColor(Color(0x9E, 0xA8, 0xB6), Color(0x9E, 0xA8, 0xB6))
                    else JBColor(Color(0x4E, 0x55, 0x62), Color(0x4E, 0x55, 0x62))
            }
            g2.color = textCol

            val textX = x + JBUI.scale(3)
            val textY = y + ((height - metrics.height) / 2) + metrics.ascent
            g2.drawString(text, textX, textY)
        } finally {
            g2.dispose()
        }
    }

    private fun getFont(): Font {
        val baseSize = JBUI.scale(9f)
        return Font(Font.MONOSPACED, Font.BOLD, baseSize.toInt().coerceAtLeast(8))
    }

    private fun getFontMetrics(font: Font): FontMetrics {
        return Toolkit.getDefaultToolkit().getFontMetrics(font)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HexAddressIcon) return false
        return text == other.text && isStale == other.isStale
    }

    override fun hashCode(): Int {
        var result = text.hashCode()
        result = 31 * result + isStale.hashCode()
        return result
    }
}
