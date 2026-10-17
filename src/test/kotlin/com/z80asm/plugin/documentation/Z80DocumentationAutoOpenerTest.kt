package com.z80asm.plugin.documentation

import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class Z80DocumentationAutoOpenerTest : BasePlatformTestCase() {

    private val autoOpener = Z80DocumentationAutoOpener()

    fun testDocumentationToolWindowId() {
        assertEquals("Z80 Documentation", Z80DocumentationAutoOpener.DOCUMENTATION_TOOL_WINDOW_ID)
    }

    fun testIsZ80FileRecognition() {
        val z80File = myFixture.configureByText("test.z80", "LD A, B").virtualFile
        val asmFile = myFixture.configureByText("test.asm", "LD A, B").virtualFile
        val asm80File = myFixture.configureByText("test.asm80", "LD A, B").virtualFile
        val txtFile = myFixture.configureByText("test.txt", "Some text").virtualFile

        assertTrue(autoOpener.isZ80File(z80File))
        assertTrue(autoOpener.isZ80File(asmFile))
        assertTrue(autoOpener.isZ80File(asm80File))
        assertFalse(autoOpener.isZ80File(txtFile))
    }

    fun testFileOpenedTriggersWithoutException() {
        val psiFile = myFixture.configureByText("main.z80", "NOP")
        val virtualFile = psiFile.virtualFile
        val editorManager = FileEditorManager.getInstance(project)

        // Should execute smoothly without throwing exceptions
        autoOpener.fileOpened(editorManager, virtualFile)
        autoOpener.checkAndShowDocWindow(project, virtualFile)
    }
}
