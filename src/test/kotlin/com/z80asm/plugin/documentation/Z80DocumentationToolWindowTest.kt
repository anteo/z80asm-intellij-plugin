package com.z80asm.plugin.documentation

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class Z80DocumentationToolWindowTest : BasePlatformTestCase() {

    fun testDocumentationLookupInstructions() {
        val ldDoc = Z80DocumentationLookup.getHtmlDocumentation("LD")
        assertNotNull(ldDoc)
        assertTrue(ldDoc!!.contains("Load"))
        assertTrue(ldDoc.contains("Flags Affected"))

        val cpDoc = Z80DocumentationLookup.getHtmlDocumentation("cp")
        assertNotNull(cpDoc)
        assertTrue(cpDoc!!.contains("Compare"))

        val exDoc = Z80DocumentationLookup.getHtmlDocumentation("EX")
        assertNotNull(exDoc)
        assertTrue(exDoc!!.contains("Exchange"))
    }

    fun testDocumentationLookupRegisters() {
        val aDoc = Z80DocumentationLookup.getHtmlDocumentation("A")
        assertNotNull(aDoc)
        assertTrue(aDoc!!.contains("Accumulator"))

        val afPrimeDoc = Z80DocumentationLookup.getHtmlDocumentation("AF'")
        assertNotNull(afPrimeDoc)
        assertTrue(afPrimeDoc!!.contains("Alternate AF'"))

        val hlDoc = Z80DocumentationLookup.getHtmlDocumentation("hl")
        assertNotNull(hlDoc)
        assertTrue(hlDoc!!.contains("16-bit"))
    }

    fun testDocumentationLookupDirectives() {
        val orgDoc = Z80DocumentationLookup.getHtmlDocumentation(".org")
        assertNotNull(orgDoc)
        assertTrue(orgDoc!!.contains("Origin Address"))

        val dbDoc = Z80DocumentationLookup.getHtmlDocumentation("db")
        assertNotNull(dbDoc)
        assertTrue(dbDoc!!.contains("Define Byte"))
    }

    fun testDocumentationLookupConditionCodes() {
        val nzDoc = Z80DocumentationLookup.getHtmlDocumentation("NZ")
        assertNotNull(nzDoc)
        assertTrue(nzDoc!!.contains("Non-Zero"))

        val zDoc = Z80DocumentationLookup.getHtmlDocumentation("z")
        assertNotNull(zDoc)
        assertTrue(zDoc!!.contains("Zero"))
    }

    fun testGetAllSymbols() {
        val symbols = Z80DocumentationLookup.getAllSymbols()
        assertTrue(symbols.contains("LD"))
        assertTrue(symbols.contains("CP"))
        assertTrue(symbols.contains(".org"))
        assertTrue(symbols.contains("A"))
        assertTrue(symbols.contains("AF'"))
        assertTrue(symbols.contains("NZ"))
    }

    fun testWelcomeHtml() {
        val welcome = Z80DocumentationLookup.getWelcomeHtml()
        assertTrue(welcome.contains("Z80 Documentation"))
        assertTrue(welcome.contains("Popular Instructions"))
        assertTrue(welcome.contains("Registers"))
    }

    fun testToolWindowPanelCreationAndSymbolDisplay() {
        val panel = Z80DocumentationToolWindowPanel(project, testRootDisposable)
        assertNotNull(panel)

        panel.showDocumentation("LD", fromUserAction = true)
        panel.showDocumentation("AF'", fromUserAction = true)
        panel.showDocumentation(".org", fromUserAction = true)
        panel.showWelcome()
    }
}
