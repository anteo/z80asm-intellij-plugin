package com.z80asm.plugin.documentation

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80PlatformDocumentationTest : BasePlatformTestCase() {

    fun testPlatformDocsRegistryPlatforms() {
        val platforms = Z80PlatformDocsRegistry.getAllPlatforms()
        assertTrue(platforms.isNotEmpty())
        val ids = platforms.map { it.id }
        assertTrue(ids.contains("msx1"))
        assertTrue(ids.contains("msx2"))
        assertTrue(ids.contains("zx-spectrum"))
        assertTrue(ids.contains("amstrad-cpc"))
        assertTrue(ids.contains("colecovision"))
    }

    fun testMSX1DocumentationLookup() {
        // VDP Overview
        val vdpDoc = Z80DocumentationLookup.getHtmlDocumentation("TMS9918A")
        assertNotNull(vdpDoc)
        assertTrue(vdpDoc!!.contains("TMS9918A"))
        assertTrue(vdpDoc.contains("VRAM Data Port"))

        // BIOS Call CHPUT
        val chputDoc = Z80DocumentationLookup.getHtmlDocumentation("CHPUT")
        assertNotNull(chputDoc)
        assertTrue(chputDoc!!.contains("CHPUT"))
        assertTrue(chputDoc.contains("$00A2"))

        // PSG Mixer
        val psgDoc = Z80DocumentationLookup.getHtmlDocumentation("PSG_MIXER")
        assertNotNull(psgDoc)
        assertTrue(psgDoc!!.contains("PSG Register 7"))
    }

    fun testZXSpectrumDocumentationLookup() {
        val screenDoc = Z80DocumentationLookup.getHtmlDocumentation("ZX_SCREEN")
        assertNotNull(screenDoc)
        assertTrue(screenDoc!!.contains("Screen Memory Architecture"))
        assertTrue(screenDoc.contains("FLASH"))

        val portFeDoc = Z80DocumentationLookup.getHtmlDocumentation("PORT_FE")
        assertNotNull(portFeDoc)
        assertTrue(portFeDoc!!.contains("ULA Primary I/O Port"))

        val printADoc = Z80DocumentationLookup.getHtmlDocumentation("PRINT-A")
        assertNotNull(printADoc)
        assertTrue(printADoc!!.contains("PRINT-A"))
    }

    fun testAmstradCPCDocumentationLookup() {
        val crtcDoc = Z80DocumentationLookup.getHtmlDocumentation("CRTC")
        assertNotNull(crtcDoc)
        assertTrue(crtcDoc!!.contains("HD6845"))

        val gaDoc = Z80DocumentationLookup.getHtmlDocumentation("GATE_ARRAY")
        assertNotNull(gaDoc)
        assertTrue(gaDoc!!.contains("Gate Array"))
    }

    fun testColecoVisionDocumentationLookup() {
        val colecoDoc = Z80DocumentationLookup.getHtmlDocumentation("COLECO")
        assertNotNull(colecoDoc)
        assertTrue(colecoDoc!!.contains("ColecoVision Architecture"))
    }

    fun testOneLineSummaryWithPlatform() {
        val chputSummary = Z80DocumentationLookup.getOneLineSummary("CHPUT")
        assertNotNull(chputSummary)
        assertTrue(chputSummary!!.contains("[MSX 1]"))
        assertTrue(chputSummary.contains("CHPUT"))

        val ldSummary = Z80DocumentationLookup.getOneLineSummary("LD")
        assertNotNull(ldSummary)
        assertTrue(ldSummary!!.contains("Load"))
    }

    fun testCombinedToolWindowPlatformSwitching() {
        val panel = Z80DocumentationToolWindowPanel(project, testRootDisposable)
        assertEquals("core", panel.getSelectedPlatformId())

        panel.setSelectedPlatformId("msx1")
        assertEquals("msx1", panel.getSelectedPlatformId())

        // Show platform documentation
        panel.showDocumentation("CHPUT", fromUserAction = true)
        panel.showDocumentation("TMS9918A", fromUserAction = true)
        panel.showDocumentation("LD", fromUserAction = true)

        // Show welcome
        panel.showWelcome("msx1")
        panel.showWelcome("zx-spectrum")
        panel.showWelcome()
    }

    fun testProjectSettingsTargetPlatform() {
        val settings = Z80ProjectSettings.getInstance(project)
        assertEquals("core", settings.targetPlatform)

        settings.targetPlatform = "msx1"
        assertEquals("msx1", settings.targetPlatform)

        val provider = Z80DocumentationProvider()
        myFixture.configureByText("test.z80", "call CH<caret>PUT")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("CHPUT"))
    }
}
