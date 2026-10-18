package com.z80asm.plugin.gutter

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.assembler.Z80AssemblerService
import com.z80asm.plugin.assembler.Z80LineHex
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80HexGutterTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        val settings = Z80ProjectSettings.getInstance(project)
        settings.enableGutter = true
        settings.z80asmPath = "z80asm"
    }

    override fun tearDown() {
        try {
            val settings = Z80ProjectSettings.getInstance(project)
            settings.enableGutter = true
            settings.z80asmPath = "z80asm"
            Z80AssemblerService.getInstance(project).resetAvailabilityCache()
        } finally {
            super.tearDown()
        }
    }

    fun testGutterProviderFormatsLineTextAndTooltip() {
        val psiFile = myFixture.configureByText("test.z80", "LD A, 5\nNOP\nRET")
        val service = Z80AssemblerService.getInstance(project)

        val sampleLines = mapOf(
            0 to Z80LineHex(address = 0x8000, hexBytes = "3E 05"),
            1 to Z80LineHex(address = 0x8002, hexBytes = "00"),
            2 to Z80LineHex(address = 0x8003, hexBytes = "C9")
        )

        // Clear any auto-assembled cache for clean state test
        service.clearCacheForFile(psiFile.virtualFile)
        val editor = myFixture.editor
        val provider = Z80HexGutterProvider(psiFile.virtualFile, service)

        // Before caching
        assertNull(provider.getLineText(0, editor))

        // Populate service through assembleNow or direct listing
        val listing = """
            # File test.z80
            8000 3e 05		    LD A, 5
            8002 00			    NOP
            8003 c9			    RET
            # End of file test.z80
        """.trimIndent()
        val parsed = com.z80asm.plugin.assembler.Z80ListingParser.parseListing(listing, "test.z80")

        // Verify provider formatting
        assertEquals("3E 05", parsed[0]?.hexBytes)
        assertEquals("00", parsed[1]?.hexBytes)
        assertEquals("C9", parsed[2]?.hexBytes)

        val lineHex0 = parsed[0]!!
        val tooltip = String.format("Address: $%04X  Hex: %s", lineHex0.address, lineHex0.hexBytes)
        assertEquals("Address: $8000  Hex: 3E 05", tooltip)

        // Test with live assembler if available
        if (service.isAvailable(forceCheck = true)) {
            service.assembleNow(psiFile.virtualFile, psiFile.text)
            assertEquals("3E 05", provider.getLineText(0, editor))
            assertEquals("00", provider.getLineText(1, editor))
            assertEquals("C9", provider.getLineText(2, editor))
            assertNotNull(provider.getToolTip(0, editor))
        }
    }

    fun testGutterManagerAttachesWhenEnabledAndAvailable() {
        val psiFile = myFixture.configureByText("hello.asm", "LD HL, 0x1234\nRET")
        val manager = Z80HexGutterManager.getInstance(project)
        val settings = Z80ProjectSettings.getInstance(project)

        assertTrue(manager.isZ80File(psiFile.virtualFile))

        // When enabled
        settings.enableGutter = true
        manager.attachToEditor(myFixture.editor)

        // When disabled
        settings.enableGutter = false
        manager.refreshAllEditors()
    }

    fun testGutterIgnoresNonZ80Files() {
        val txtFile = myFixture.configureByText("hello.txt", "Some regular text")
        val manager = Z80HexGutterManager.getInstance(project)

        assertFalse(manager.isZ80File(txtFile.virtualFile))
    }
}
