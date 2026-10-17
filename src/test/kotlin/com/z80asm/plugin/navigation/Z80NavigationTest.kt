package com.z80asm.plugin.navigation

import com.intellij.openapi.util.TextRange
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.reference.Z80SymbolReference

class Z80NavigationTest : BasePlatformTestCase() {

    fun testLabelNavigation() {
        val file = myFixture.configureByText(
            "main.z80",
            """
            start:
                ld a, 10
            loop:
                dec a
                jp nz, loop
                jp start
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        // Test navigation on "loop" in "jp nz, loop"
        val loopOffset = file.text.indexOf("jp nz, loop") + "jp nz, ".length
        val elementAtLoop = file.findElementAt(loopOffset)
        assertNotNull(elementAtLoop)

        val loopTargets = handler.getGotoDeclarationTargets(elementAtLoop, loopOffset, myFixture.editor)
        assertNotNull(loopTargets)
        assertEquals(1, loopTargets!!.size)
        assertEquals("loop:", loopTargets[0].text)

        // Test navigation on "start" in "jp start"
        val startOffset = file.text.indexOf("jp start") + "jp ".length
        val elementAtStart = file.findElementAt(startOffset)
        assertNotNull(elementAtStart)

        val startTargets = handler.getGotoDeclarationTargets(elementAtStart, startOffset, myFixture.editor)
        assertNotNull(startTargets)
        assertEquals(1, startTargets!!.size)
        assertEquals("start:", startTargets[0].text)
    }

    fun testMacroNavigation() {
        val file = myFixture.configureByText(
            "macro_test.z80",
            """
            MY_MACRO macro val
                ld a, val
                endm

            START:
                MY_MACRO 5
                ret
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        // Test navigation on "MY_MACRO" invocation
        val macroOffset = file.text.indexOf("MY_MACRO 5")
        val elementAtMacro = file.findElementAt(macroOffset)
        assertNotNull(elementAtMacro)

        val macroTargets = handler.getGotoDeclarationTargets(elementAtMacro, macroOffset, myFixture.editor)
        assertNotNull(macroTargets)
        assertEquals(1, macroTargets!!.size)
        assertEquals("MY_MACRO", macroTargets[0].text)
    }

    fun testDirectiveMacroNavigation() {
        val file = myFixture.configureByText(
            "macro_dir_test.z80",
            """
            macro PUSH_ALL
                push af
                push bc
                endm

                PUSH_ALL
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        val usageOffset = file.text.indexOf("    PUSH_ALL") + 4
        val elementAtUsage = file.findElementAt(usageOffset)
        assertNotNull(elementAtUsage)

        val targets = handler.getGotoDeclarationTargets(elementAtUsage, usageOffset, myFixture.editor)
        assertNotNull(targets)
        assertEquals(1, targets!!.size)
        assertEquals("PUSH_ALL", targets[0].text)
    }

    fun testEquateAndDataNavigation() {
        val file = myFixture.configureByText(
            "equ_test.z80",
            """
            SCREEN_MEM equ $4000
            BUFFER_SIZE = 1024
            MY_DATA db 1, 2, 3

            init:
                ld hl, SCREEN_MEM
                ld bc, BUFFER_SIZE
                ld de, MY_DATA
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        // SCREEN_MEM
        val screenOffset = file.text.indexOf("ld hl, SCREEN_MEM") + "ld hl, ".length
        val screenElem = file.findElementAt(screenOffset)
        assertNotNull(screenElem)
        val screenTargets = handler.getGotoDeclarationTargets(screenElem, screenOffset, myFixture.editor)
        assertNotNull(screenTargets)
        assertEquals(1, screenTargets!!.size)
        assertEquals("SCREEN_MEM", screenTargets[0].text)

        // BUFFER_SIZE
        val bufferOffset = file.text.indexOf("ld bc, BUFFER_SIZE") + "ld bc, ".length
        val bufferElem = file.findElementAt(bufferOffset)
        assertNotNull(bufferElem)
        val bufferTargets = handler.getGotoDeclarationTargets(bufferElem, bufferOffset, myFixture.editor)
        assertNotNull(bufferTargets)
        assertEquals(1, bufferTargets!!.size)
        assertEquals("BUFFER_SIZE", bufferTargets[0].text)

        // MY_DATA
        val dataOffset = file.text.indexOf("ld de, MY_DATA") + "ld de, ".length
        val dataElem = file.findElementAt(dataOffset)
        assertNotNull(dataElem)
        val dataTargets = handler.getGotoDeclarationTargets(dataElem, dataOffset, myFixture.editor)
        assertNotNull(dataTargets)
        assertEquals(1, dataTargets!!.size)
        assertEquals("MY_DATA", dataTargets[0].text)
    }

    fun testCaseInsensitiveNavigation() {
        val file = myFixture.configureByText(
            "case_test.z80",
            """
            MyRoutine:
                nop
                ret

                call MYROUTINE
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        val callOffset = file.text.indexOf("call MYROUTINE") + "call ".length
        val callElem = file.findElementAt(callOffset)
        assertNotNull(callElem)

        val targets = handler.getGotoDeclarationTargets(callElem, callOffset, myFixture.editor)
        assertNotNull(targets)
        assertEquals(1, targets!!.size)
        assertEquals("MyRoutine:", targets[0].text)
    }

    fun testMultiFileCrossReferenceNavigation() {
        myFixture.addFileToProject(
            "utils.z80",
            """
            print_char:
                out ($01), a
                ret
            """.trimIndent()
        )

        val mainFile = myFixture.configureByText(
            "main.z80",
            """
            include "utils.z80"

            main:
                ld a, 'A'
                call print_char
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        // Test navigation on "print_char" in main.z80 -> should find "print_char:" in utils.z80
        val callOffset = mainFile.text.indexOf("call print_char") + "call ".length
        val callElem = mainFile.findElementAt(callOffset)
        assertNotNull(callElem)

        val targets = handler.getGotoDeclarationTargets(callElem, callOffset, myFixture.editor)
        assertNotNull(targets)
        assertEquals(1, targets!!.size)
        assertEquals("print_char:", targets[0].text)
        assertEquals("utils.z80", targets[0].containingFile.name)

        // Test navigation on include string "utils.z80"
        val incOffset = mainFile.text.indexOf("\"utils.z80\"") + 1
        val incElem = mainFile.findElementAt(incOffset)
        assertNotNull(incElem)

        val incTargets = handler.getGotoDeclarationTargets(incElem, incOffset, myFixture.editor)
        assertNotNull(incTargets)
        assertEquals(1, incTargets!!.size)
        assertEquals("utils.z80", (incTargets[0] as com.intellij.psi.PsiFile).name)
    }

    fun testPsiReferenceResolution() {
        val file = myFixture.configureByText(
            "ref_test.z80",
            """
            target_label:
                nop
                jp target_label
            """.trimIndent()
        )

        val offset = file.text.indexOf("jp target_label") + "jp ".length
        val element = file.findElementAt(offset)
        assertNotNull(element)

        val ref = Z80SymbolReference(element!!, TextRange(0, element.textLength), element.text)
        val resolved = ref.resolve()
        assertNotNull(resolved)
        assertEquals("target_label:", resolved!!.text)

        val variants = ref.variants
        assertTrue(variants.contains("target_label"))
    }

    fun testUserDefinedLabelInCompletion() {
        // Multi-match scenario
        myFixture.configureByText(
            "comp_label.z80",
            """
            custom_handler:
                nop
            custom_data:
                db 0

            main:
                jp cus<caret>
            """.trimIndent()
        )

        val elements = myFixture.completeBasic()
        assertNotNull(elements)
        val strings = elements!!.map { it.lookupString }
        assertTrue(strings.contains("custom_handler"))
        assertTrue(strings.contains("custom_data"))
    }

    fun testUserDefinedLabelAutoInsertion() {
        // Single match scenario auto-inserts
        myFixture.configureByText(
            "comp_single.z80",
            """
            unique_routine_label:
                nop

            main:
                call unique_<caret>
            """.trimIndent()
        )

        myFixture.completeBasic()
        assertTrue(myFixture.editor.document.text.contains("call unique_routine_label"))
    }
}
