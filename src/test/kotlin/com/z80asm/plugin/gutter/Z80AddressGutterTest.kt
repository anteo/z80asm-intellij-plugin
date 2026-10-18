package com.z80asm.plugin.gutter

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.assembler.Z80AddressCacheService
import com.z80asm.plugin.psi.Z80Tokens
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.awt.image.BufferedImage

class Z80AddressGutterTest : BasePlatformTestCase() {

    fun testHexAddressIconPropertiesAndRendering() {
        val icon1 = HexAddressIcon("$8000")
        val icon2 = HexAddressIcon("$8000")
        val iconStale = HexAddressIcon("$8000", isStale = true)
        val iconDiff = HexAddressIcon("$4000")

        assertEquals(icon1, icon2)
        assertEquals(icon1.hashCode(), icon2.hashCode())
        assertFalse(icon1 == iconStale)
        assertFalse(icon1 == iconDiff)

        assertTrue("Icon width should be positive", icon1.iconWidth > 0)
        assertTrue("Icon height should be at least 16 for readability", icon1.iconHeight >= 16)

        // Verify painting executes without exception in Graphics2D
        val image = BufferedImage(60, 24, BufferedImage.TYPE_INT_ARGB)
        val g2 = image.createGraphics()
        try {
            icon1.paintIcon(null, g2, 0, 0)
            iconStale.paintIcon(null, g2, 0, 0)
            iconDiff.paintIcon(null, g2, 0, 0)
        } finally {
            g2.dispose()
        }
    }

    fun testLineMarkerForLabelDefinition() {
        val file = myFixture.configureByText(
            "main.z80",
            """
            org $8000
            start:
                ld a, 1
            loop:
                inc a
                jp loop
            """.trimIndent()
        )

        val settings = Z80ProjectSettings.getInstance(project)
        settings.showGutterAddresses = true

        val cacheService = Z80AddressCacheService.getInstance(project)
        // Manually trigger assembly to populate cache
        val result = cacheService.runAssembly(file.virtualFile)

        val provider = Z80AddressLineMarkerProvider()
        val elements = mutableListOf<com.intellij.psi.PsiElement>()

        file.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    elements.add(element)
                }
            }
        })

        assertEquals(2, elements.size)

        val startMarker = provider.getLineMarkerInfo(elements[0])
        assertNotNull("Line marker should be present for start:", startMarker)
        val startIcon = startMarker?.icon as? HexAddressIcon
        assertNotNull(startIcon)
        assertEquals("$8000", startIcon?.text)

        val loopMarker = provider.getLineMarkerInfo(elements[1])
        assertNotNull("Line marker should be present for loop:", loopMarker)
        val loopIcon = loopMarker?.icon as? HexAddressIcon
        assertNotNull(loopIcon)
        assertEquals("$8002", loopIcon?.text)

        // Test tooltip
        val tooltip = startMarker?.lineMarkerTooltip
        assertNotNull(tooltip)
        assertTrue(tooltip!!.contains("$8000"))
        assertTrue(tooltip.contains("32768"))
    }

    fun testSettingsToggleDisablesGutterMarkers() {
        val file = myFixture.configureByText(
            "main.z80",
            """
            start:
                nop
            """.trimIndent()
        )

        val cacheService = Z80AddressCacheService.getInstance(project)
        cacheService.runAssembly(file.virtualFile)

        val settings = Z80ProjectSettings.getInstance(project)
        settings.showGutterAddresses = false

        val provider = Z80AddressLineMarkerProvider()
        var labelElement: com.intellij.psi.PsiElement? = null

        file.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    labelElement = element
                }
            }
        })

        assertNotNull(labelElement)
        val marker = provider.getLineMarkerInfo(labelElement!!)
        assertNull("Line marker should be null when showGutterAddresses is disabled", marker)
    }

    fun testMultiFileTopLevelAssemblyLineMarkers() {
        val helperFile = myFixture.addFileToProject(
            "sub.z80",
            """
            sub_calc:
                inc a
                ret
            """.trimIndent()
        )

        val mainFile = myFixture.addFileToProject(
            "main.z80",
            """
            org $4000
            include "sub.z80"
            entry_point:
                call sub_calc
                ret
            """.trimIndent()
        )

        val settings = Z80ProjectSettings.getInstance(project)
        settings.showGutterAddresses = true
        settings.mainFilePath = mainFile.virtualFile.path

        val cacheService = Z80AddressCacheService.getInstance(project)
        val result = cacheService.runAssembly(mainFile.virtualFile)

        assertTrue(result.isSuccessful)
        assertEquals(0x4000, cacheService.getAddress("sub_calc"))
        assertEquals(0x4002, cacheService.getAddress("entry_point"))

        // Check line marker in helper file
        val provider = Z80AddressLineMarkerProvider()
        var subLabelElement: com.intellij.psi.PsiElement? = null

        helperFile.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    subLabelElement = element
                }
            }
        })

        assertNotNull(subLabelElement)
        val subMarker = provider.getLineMarkerInfo(subLabelElement!!)
        assertNotNull("Line marker in included file should resolve address from top-level compile", subMarker)
        val subIcon = subMarker?.icon as? HexAddressIcon
        assertNotNull(subIcon)
        assertEquals("$4000", subIcon?.text)
    }

    fun testCachePreservesStaleAddressesOnAssemblyError() {
        val file = myFixture.configureByText(
            "main.z80",
            """
            org $8000
            start:
                ld a, 1
            <caret>""".trimIndent()
        )

        val cacheService = Z80AddressCacheService.getInstance(project)
        val result1 = cacheService.runAssembly(file.virtualFile)
        assertTrue(result1.isSuccessful)
        assertEquals(0x8000, cacheService.getAddress("start"))

        // Append broken syntax at the end of file so z80asm fails with syntax error after start
        myFixture.type("\n    undefined_command_xyz !!!")

        val result2 = cacheService.runAssembly(file.virtualFile)
        assertFalse(result2.isSuccessful)

        // Address for start should still be available at 0x8000
        assertEquals(0x8000, cacheService.getAddress("start"))
        assertFalse(cacheService.isLastAssemblySuccessful())

        val provider = Z80AddressLineMarkerProvider()
        var startElement: com.intellij.psi.PsiElement? = null
        file.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    startElement = element
                }
            }
        })

        assertNotNull(startElement)
        val marker = provider.getLineMarkerInfo(startElement!!)
        assertNotNull("Marker should still be rendered as stale", marker)
        val icon = marker?.icon as? HexAddressIcon
        assertNotNull(icon)
        assertTrue(icon!!.isStale)
    }

    fun testEnablingOptionInConfigurableTriggersRefreshAndLineMarkers() {
        val file = myFixture.configureByText(
            "test_config.z80",
            """
            org $9000
            init_label:
                xor a
            """.trimIndent()
        )

        val settings = Z80ProjectSettings.getInstance(project)
        settings.showGutterAddresses = false

        val provider = Z80AddressLineMarkerProvider()
        var labelElement: com.intellij.psi.PsiElement? = null
        file.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    labelElement = element
                }
            }
        })
        assertNotNull(labelElement)
        assertNull(provider.getLineMarkerInfo(labelElement!!))

        val configurable = com.z80asm.plugin.settings.Z80SettingsConfigurable(project)
        configurable.createComponent()
        configurable.reset()

        // Simulate user toggling checkbox to true in UI and applying
        configurable.getShowGutterAddressesCheckBox()?.isSelected = true
        configurable.apply()

        assertTrue(settings.showGutterAddresses)

        val cacheService = Z80AddressCacheService.getInstance(project)
        // Ensure background task completes or run assembly
        val result = cacheService.assembleFileDirectlyForTest(file.virtualFile)
        assertTrue(result.isSuccessful)
        assertEquals(0x9000, cacheService.getAddress("init_label"))

        val marker = provider.getLineMarkerInfo(labelElement!!)
        assertNotNull("Marker should be rendered after enabling setting and compiling", marker)
        val icon = marker?.icon as? HexAddressIcon
        assertEquals("$9000", icon?.text)
    }

    fun testFallbackToActiveEditorFileWhenMainFileUnset() {
        val file = myFixture.configureByText(
            "active.z80",
            """
            org $2000
            active_label:
                ret
            """.trimIndent()
        )

        val settings = Z80ProjectSettings.getInstance(project)
        settings.mainFilePath = ""
        settings.showGutterAddresses = true

        val cacheService = Z80AddressCacheService.getInstance(project)
        val result = cacheService.runAssembly(null)
        assertTrue(result.isSuccessful)
        assertEquals(0x2000, cacheService.getAddress("active_label"))

        val provider = Z80AddressLineMarkerProvider()
        var labelElement: com.intellij.psi.PsiElement? = null
        file.accept(object : com.intellij.psi.PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: com.intellij.psi.PsiElement) {
                super.visitElement(element)
                if (element.node?.elementType == Z80Tokens.LABEL) {
                    labelElement = element
                }
            }
        })
        assertNotNull(labelElement)
        val marker = provider.getLineMarkerInfo(labelElement!!)
        assertNotNull(marker)
        val icon = marker?.icon as? HexAddressIcon
        assertEquals("$2000", icon?.text)
    }
}
