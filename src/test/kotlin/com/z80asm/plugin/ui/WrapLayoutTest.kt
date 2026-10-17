package com.z80asm.plugin.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Dimension
import java.awt.FlowLayout
import javax.swing.JLabel
import javax.swing.JPanel

class WrapLayoutTest {

    @Test
    fun testWrapLayoutSingleRow() {
        val panel = JPanel(WrapLayout(FlowLayout.LEFT, 5, 5))
        val l1 = JLabel("Label 1").apply { preferredSize = Dimension(100, 20) }
        val l2 = JLabel("Label 2").apply { preferredSize = Dimension(100, 20) }

        panel.add(l1)
        panel.add(l2)
        panel.size = Dimension(300, 100)

        val prefSize = panel.preferredSize
        // Both labels fit on a single row (100 + 5 + 100 + insets)
        assertTrue("Height should accommodate a single row", prefSize.height <= 35)
    }

    @Test
    fun testWrapLayoutMultiRowWrapping() {
        val panel = JPanel(WrapLayout(FlowLayout.LEFT, 5, 5))
        val l1 = JLabel("Label 1").apply { preferredSize = Dimension(100, 20) }
        val l2 = JLabel("Label 2").apply { preferredSize = Dimension(100, 20) }
        val l3 = JLabel("Label 3").apply { preferredSize = Dimension(100, 20) }

        panel.add(l1)
        panel.add(l2)
        panel.add(l3)

        // Constrain width to only fit 1 label per row
        panel.size = Dimension(120, 100)

        val prefSize = panel.preferredSize
        // 3 rows should yield height around 3 * 20 + gaps
        assertTrue("Height should expand for 3 wrapped rows (${prefSize.height})", prefSize.height >= 70)
    }
}
