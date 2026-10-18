package com.z80asm.plugin.gutter

import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorFontType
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
        return metrics.stringWidth(text) + JBUI.scale(8)
    }

    override fun getIconHeight(): Int {
        val font = getFont()
        val metrics = getFontMetrics(font)
        return maxOf(JBUI.scale(16), metrics.height + JBUI.scale(2))
    }

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as? Graphics2D ?: return
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            val width = iconWidth
            val height = iconHeight
            val font = getFont()
            g2.font = font
            val metrics = g2.fontMetrics

            // Subtle badge background & border with strong readability in both light and dark themes
            val badgeBg = JBColor(Color(0xEE, 0xF1, 0xF6), Color(0x2B, 0x30, 0x3A))
            val borderCol = JBColor(Color(0xC8, 0xD0, 0xDC), Color(0x48, 0x50, 0x5E))

            val round = JBUI.scale(4).toFloat()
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

            // High-contrast, clear text rendering
            val textCol = if (isStale) {
                JBColor(Color(0x8C, 0x68, 0x10), Color(0xDE, 0xA8, 0x52))
            } else {
                JBColor(Color(0x18, 0x1E, 0x28), Color(0xEB, 0xF0, 0xF8))
            }
            g2.color = textCol

            val textWidth = metrics.stringWidth(text)
            val textX = x + (width - textWidth) / 2
            val textY = y + ((height - metrics.height) / 2) + metrics.ascent
            g2.drawString(text, textX, textY)
        } finally {
            g2.dispose()
        }
    }

    private fun getFont(): Font {
        val scheme = EditorColorsManager.getInstance().globalScheme
        val editorFontSize = scheme.editorFontSize
        val targetSize = maxOf(11f, editorFontSize - 1f)
        val baseFont = scheme.getFont(EditorFontType.BOLD) ?: Font(Font.MONOSPACED, Font.BOLD, targetSize.toInt())
        return baseFont.deriveFont(Font.BOLD, targetSize)
    }

    private fun getFontMetrics(font: Font): FontMetrics {
        val dummyImg = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val g = dummyImg.createGraphics()
        try {
            return g.getFontMetrics(font)
        } finally {
            g.dispose()
        }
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
