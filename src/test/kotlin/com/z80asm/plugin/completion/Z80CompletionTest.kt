package com.z80asm.plugin.completion

import com.intellij.codeInsight.lookup.LookupElementPresentation
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class Z80CompletionTest : BasePlatformTestCase() {

    fun testMnemonicCompletion() {
        // Lowercase typing suggests lowercase mnemonics
        myFixture.configureByText("test.z80", "l<caret>")
        val lowerElements = myFixture.completeBasic()
        assertNotNull(lowerElements)
        val lowerStrings = lowerElements.map { it.lookupString }
        assertTrue(lowerStrings.contains("ld"))
        assertTrue(lowerStrings.contains("ldir"))

        // Uppercase typing suggests uppercase mnemonics
        myFixture.configureByText("test.z80", "L<caret>")
        val upperElements = myFixture.completeBasic()
        assertNotNull(upperElements)
        val upperStrings = upperElements.map { it.lookupString }
        assertTrue(upperStrings.contains("LD"))
        assertTrue(upperStrings.contains("LDIR"))
    }

    fun testDirectiveCompletion() {
        // Lowercase typing
        myFixture.configureByText("test.z80", "or<caret>")
        val lowerElements = myFixture.completeBasic()
        assertNotNull(lowerElements)
        val lowerStrings = lowerElements.map { it.lookupString }
        assertTrue(lowerStrings.contains("org"))

        // Uppercase typing
        myFixture.configureByText("test.z80", "OR<caret>")
        val upperElements = myFixture.completeBasic()
        assertNotNull(upperElements)
        val upperStrings = upperElements.map { it.lookupString }
        assertTrue(upperStrings.contains("ORG"))
    }

    fun testDotDirectiveCompletion() {
        myFixture.configureByText("test.z80", ".o<caret>")
        val elements = myFixture.completeBasic()
        assertNotNull(elements)
        val strings = elements.map { it.lookupString }
        assertTrue(strings.contains(".org"))
    }

    fun testRegisterCompletion() {
        // Lowercase typing
        myFixture.configureByText("test.z80", "af<caret>")
        val lowerElements = myFixture.completeBasic()
        assertNotNull(lowerElements)
        val lowerStrings = lowerElements.map { it.lookupString }
        assertTrue(lowerStrings.contains("af"))
        assertTrue(lowerStrings.contains("af'"))

        // Uppercase typing
        myFixture.configureByText("test.z80", "AF<caret>")
        val upperElements = myFixture.completeBasic()
        assertNotNull(upperElements)
        val upperStrings = upperElements.map { it.lookupString }
        assertTrue(upperStrings.contains("AF"))
        assertTrue(upperStrings.contains("AF'"))
    }

    fun testNoCompletionInComment() {
        myFixture.configureByText("test.z80", "; comment with l<caret>")
        val elements = myFixture.completeBasic()
        assertTrue(elements == null || elements.isEmpty())
    }

    fun testTailTextAndTypeText() {
        // Uppercase
        myFixture.configureByText("test.z80", "D<caret>")
        val upperElements = myFixture.completeBasic()
        assertNotNull(upperElements)
        val djnzUpper = upperElements.firstOrNull { it.lookupString == "DJNZ" }
        assertNotNull(djnzUpper)
        val presentationUpper = LookupElementPresentation()
        djnzUpper!!.renderElement(presentationUpper)
        assertEquals(" offset", presentationUpper.tailText)
        assertEquals("Decrement B and Jump if Not Zero", presentationUpper.typeText)

        // Lowercase
        myFixture.configureByText("test.z80", "d<caret>")
        val lowerElements = myFixture.completeBasic()
        assertNotNull(lowerElements)
        val djnzLower = lowerElements.firstOrNull { it.lookupString == "djnz" }
        assertNotNull(djnzLower)
        val presentationLower = LookupElementPresentation()
        djnzLower!!.renderElement(presentationLower)
        assertEquals(" offset", presentationLower.tailText)
        assertEquals("Decrement B and Jump if Not Zero", presentationLower.typeText)
    }

    fun testAutoInsertionOnSingleMatch() {
        myFixture.configureByText("test.z80", "DJN<caret>")
        myFixture.completeBasic()
        assertEquals("DJNZ", myFixture.editor.document.text)
    }

    fun testBitManipulationMnemonics() {
        myFixture.configureByText("test.z80", "bi<caret>")
        val lowerElements = myFixture.completeBasic()
        assertNotNull(lowerElements)
        val lowerStrings = lowerElements.map { it.lookupString }
        assertTrue(lowerStrings.contains("bit"))

        myFixture.configureByText("test.z80", "BI<caret>")
        val upperElements = myFixture.completeBasic()
        assertNotNull(upperElements)
        val upperStrings = upperElements.map { it.lookupString }
        assertTrue(upperStrings.contains("BIT"))
    }
}
