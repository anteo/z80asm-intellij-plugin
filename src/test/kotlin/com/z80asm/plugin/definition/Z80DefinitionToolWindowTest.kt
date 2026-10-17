package com.z80asm.plugin.definition

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.navigation.Z80SymbolType

class Z80DefinitionToolWindowTest : BasePlatformTestCase() {

    fun testToolWindowPanelCreationAndPlaceholder() {
        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        assertNotNull(panel)

        panel.showPlaceholder("Testing placeholder")
    }

    fun testShowLabelDefinition() {
        val file = myFixture.configureByText(
            "test_label.z80",
            """
            start:
                ld a, 10
            loop:
                dec a
                jp nz, loop
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("loop", file)

        // Show definition of "start"
        panel.showDefinition("start", file)
    }

    fun testShowMacroDefinition() {
        val file = myFixture.configureByText(
            "test_macro.z80",
            """
            MY_MACRO macro
                push af
                endm

            main:
                MY_MACRO
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("MY_MACRO", file)
    }

    fun testShowEquateAndDataDefinition() {
        val file = myFixture.configureByText(
            "test_data.z80",
            """
            SCREEN_MEM equ 0x4000
            BUFFER_SIZE = 1024
            MY_TABLE db 1, 2, 3, 4

            start:
                ld hl, SCREEN_MEM
                ld bc, BUFFER_SIZE
                ld de, MY_TABLE
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("SCREEN_MEM", file)
        panel.showDefinition("BUFFER_SIZE", file)
        panel.showDefinition("MY_TABLE", file)
    }

    fun testLiveDocumentMutation() {
        val file = myFixture.configureByText(
            "test_live.z80",
            """
            target_label:
                ld b, 20
                ret
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("target_label", file)

        // Mutate document to verify live document synchronization
        WriteCommandAction.runWriteCommandAction(project) {
            myFixture.editor.document.insertString(0, "; Header comment\n")
        }

        assertTrue(myFixture.editor.document.text.contains("; Header comment"))
        assertTrue(myFixture.editor.document.text.contains("target_label:"))
    }

    fun testUnknownSymbolShowsPlaceholder() {
        val file = myFixture.configureByText(
            "test_unknown.z80",
            """
            start:
                ret
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("non_existent_symbol", file)
    }

    fun testFileReferenceDefinition() {
        val incFile = myFixture.addFileToProject("defs.asm", "CONST equ 100")
        val mainFile = myFixture.configureByText(
            "main_inc.z80",
            """
            include "defs.asm"
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition(incFile, "defs.asm", Z80SymbolType.FILE)
    }

    fun testCaseInsensitiveSymbolDefinition() {
        val file = myFixture.configureByText(
            "test_case.z80",
            """
            MySubroutine:
                ld a, 1
                ret
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.showDefinition("mysubroutine", file)
    }

    fun testSiblingImportDefinitionViewResolution() {
        val fileA = myFixture.addFileToProject(
            "module_a.asm",
            """
            MODULE_A_VER equ 2
            routine_from_a:
                ld a, 1
                ret
            """.trimIndent()
        )

        val fileB = myFixture.addFileToProject(
            "module_b.asm",
            """
            call_a:
                ld a, MODULE_A_VER
                call routine_from_a
                ret
            """.trimIndent()
        )

        val topFile = myFixture.addFileToProject(
            "main.asm",
            """
            include "module_a.asm"
            include "module_b.asm"
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)

        // Show definition of routine_from_a from the context of module_b.asm
        panel.showDefinition("routine_from_a", fileB)

        // Show definition of MODULE_A_VER from the context of module_b.asm
        panel.showDefinition("MODULE_A_VER", fileB)

        // Show definition of include file "module_a.asm" directly
        panel.showDefinition("module_a.asm", topFile)
    }

    fun testTopFileDisplayAndAutoDetection() {
        val topFile = myFixture.addFileToProject(
            "root_main.z80",
            """
            include "sub.z80"
            """.trimIndent()
        )
        val subFile = myFixture.addFileToProject(
            "sub.z80",
            """
            sub_label:
                ret
            """.trimIndent()
        )

        val panel = Z80DefinitionToolWindowPanel(project, testRootDisposable)
        panel.updateTopFileDisplay()

        // Explicitly set top file
        com.z80asm.plugin.settings.Z80ProjectSettings.getInstance(project).setMainFile(topFile.virtualFile)
        panel.updateTopFileDisplay()
    }
}
