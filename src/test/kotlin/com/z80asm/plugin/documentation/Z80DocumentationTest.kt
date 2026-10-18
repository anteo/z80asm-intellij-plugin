package com.z80asm.plugin.documentation

import com.intellij.codeInsight.documentation.DocumentationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class Z80DocumentationTest : BasePlatformTestCase() {

    private val provider = Z80DocumentationProvider()

    fun testInstructionDocGeneration() {
        myFixture.configureByText("test.z80", "L<caret>D A, B")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Load (Transfer Data)"))
        assertTrue(doc.contains("4 T-states"))
        assertTrue(doc.contains("Flags Affected"))
        assertTrue(doc.contains("Example:"))
    }

    fun testInstructionDocCaseInsensitive() {
        myFixture.configureByText("test.z80", "djn<caret>z loop")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Decrement B and Jump if Not Zero"))
        assertTrue(doc.contains("13 T-states"))
    }

    fun testDirectiveDocGeneration() {
        myFixture.configureByText("test.z80", ".or<caret>g 8000h")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Set Origin Address"))
        assertTrue(doc.contains("Parameters:"))
    }

    fun testDirectiveWithoutDotDocGeneration() {
        myFixture.configureByText("test.z80", "d<caret>b 1, 2, 3")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Define Byte(s)"))
    }

    fun testRegisterDocGeneration() {
        myFixture.configureByText("test.z80", "LD <caret>AF, 0")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Accumulator and Flags Pair"))
        assertTrue(doc.contains("16-bit Register"))
    }

    fun testAlternateRegisterDocGeneration() {
        myFixture.configureByText("test.z80", "EX AF, AF<caret>'")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Alternate AF' Register Pair"))
    }

    fun testConditionCodeDocGeneration() {
        myFixture.configureByText("test.z80", "JR N<caret>Z, label")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Non-Zero"))
        assertTrue(doc.contains("Z = 0"))
    }

    fun testBitManipulationDocGeneration() {
        myFixture.configureByText("test.z80", "BI<caret>T 0, A")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Test Bit"))
    }

    fun testQuickNavigateInfo() {
        myFixture.configureByText("test.z80", "L<caret>D A, B")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val info = provider.getQuickNavigateInfo(element, element)
        assertNotNull(info)
        assertEquals("LD dst, src - Load (Transfer Data)", info)
    }

    fun testExternalUrl() {
        myFixture.configureByText("test.z80", "L<caret>D A, B")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)

        val urls = provider.getUrlFor(element, element)
        assertNotNull(urls)
        assertTrue(urls!!.isNotEmpty())
        assertTrue(urls[0].contains("Z80_Instruction_Set"))
    }

    fun testLookupElementDocumentation() {
        val docElement = provider.getDocumentationElementForLookupItem(myFixture.psiManager, "LDIR", null)
        assertNotNull(docElement)

        val doc = provider.generateDoc(docElement, docElement)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Block Load and Repeat"))
        assertTrue(doc.contains("21 T-states"))
    }

    fun testPlatformDocumentationManagerIntegration() {
        myFixture.configureByText("test.z80", "N<caret>OP")
        val docManager = DocumentationManager.getInstance(project)
        val targetElement = docManager.findTargetElement(myFixture.editor, myFixture.file)
        assertNotNull(targetElement)

        val docProvider = DocumentationManager.getProviderFromElement(targetElement)
        val doc = docProvider.generateDoc(targetElement, targetElement)
        assertNotNull(doc)
        assertTrue(doc!!.contains("No Operation"))
    }

    fun testArithmeticInstructionDocs() {
        myFixture.configureByText("test.z80", "AD<caret>D A, B")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)
        val doc = provider.generateDoc(element, element)
        assertNotNull(doc)
        assertTrue(doc!!.contains("Add"))
        assertTrue(doc.contains("T-States"))

        val xorDoc = Z80InstructionDocs.getHtmlDocumentation("XOR")
        assertNotNull(xorDoc)
        assertTrue(xorDoc!!.contains("Logical Exclusive OR"))

        val cpiDoc = Z80InstructionDocs.getHtmlDocumentation("CPI")
        assertNotNull(cpiDoc)
        assertTrue(cpiDoc!!.contains("Block Compare with Increment"))
    }

    fun testDirectivesDocs() {
        val equDoc = Z80DirectiveDocs.getHtmlDocumentation("equ")
        assertNotNull(equDoc)
        assertTrue(equDoc!!.contains("Equate Constant Symbol"))

        val macroDoc = Z80DirectiveDocs.getHtmlDocumentation("macro")
        assertNotNull(macroDoc)
        assertTrue(macroDoc!!.contains("Macro Definition"))

        val alignDoc = Z80DirectiveDocs.getHtmlDocumentation("align")
        assertNotNull(alignDoc)
        assertTrue(alignDoc!!.contains("Align Memory Boundary"))
    }

    fun testRegistersDocs() {
        val ixhDoc = Z80RegisterDocs.getHtmlDocumentation("IXH")
        assertNotNull(ixhDoc)
        assertTrue(ixhDoc!!.contains("High Byte of Index Register IX"))

        val fDoc = Z80RegisterDocs.getHtmlDocumentation("F")
        assertNotNull(fDoc)
        assertTrue(fDoc!!.contains("Flag Bit Mapping"))
    }

    fun testConditionCodesDocs() {
        val poDoc = Z80ConditionCodeDocs.getHtmlDocumentation("PO")
        assertNotNull(poDoc)
        assertTrue(poDoc!!.contains("Parity Odd"))

        val mDoc = Z80ConditionCodeDocs.getHtmlDocumentation("M")
        assertNotNull(mDoc)
        assertTrue(mDoc!!.contains("Minus / Sign Negative"))
    }

    fun testInstructionEncodingIsDocumented() {
        val ldDoc = Z80InstructionDocs.getHtmlDocumentation("LD")
        assertNotNull(ldDoc)
        assertTrue(ldDoc!!.contains("Encoding"))
        assertTrue(ldDoc.contains("36 n"))
        assertTrue(ldDoc.contains("DD 36 d n"))

        val bitDoc = Z80InstructionDocs.getHtmlDocumentation("BIT")
        assertNotNull(bitDoc)
        assertTrue(bitDoc!!.contains("DD CB d 46+8*b"))
    }

    fun testEncodingByteCountMatchesEncoding() {
        for (mnemonic in Z80InstructionDocs.getAllMnemonics()) {
            val variants = Z80InstructionDocs.getVariants(mnemonic)
            assertFalse(mnemonic, variants.isEmpty())
            for (variant in variants) {
                val shownBytes = variant.encoding.split(' ').filter { it.isNotBlank() }
                assertEquals(
                    "$mnemonic ${variant.syntax}: ${variant.encoding}",
                    shownBytes.size,
                    variant.bytes
                )
                assertTrue(variant.encoding, variant.bytes in 1..4)
                assertTrue(mnemonic, Z80InstructionDocs.getHtmlDocumentation(mnemonic)!!.contains(variant.encoding))
            }
        }
    }

    fun testUnknownSymbolReturnsNull() {
        myFixture.configureByText("test.z80", "my_custom_lab<caret>el:")
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        assertNotNull(element)
        val doc = provider.generateDoc(element, element)
        assertNull(doc)
    }
}
