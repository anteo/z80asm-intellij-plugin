package com.z80asm.plugin.assembler

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80AssemblerServiceTest : BasePlatformTestCase() {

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

    fun testAssemblerAvailabilityAndExecution() {
        val service = Z80AssemblerService.getInstance(project)
        val settings = Z80ProjectSettings.getInstance(project)

        val isAvailable = service.isAvailable(forceCheck = true)
        // If z80asm is installed on this test machine (/usr/bin/z80asm)
        if (isAvailable) {
            val version = service.getAssemblerVersion()
            assertNotNull(version)
            assertTrue(version!!.contains("z80", ignoreCase = true))

            val psiFile = myFixture.configureByText("test.z80", "    org $8000\n    ld a, 5\n    ret\n")
            val result = service.assembleNow(psiFile.virtualFile, psiFile.text)

            assertFalse(result.isEmpty())
            assertEquals("3E 05", result[1]?.hexBytes)
            assertEquals("C9", result[2]?.hexBytes)
            assertEquals(0x8000, result[1]?.address)

            // Test cached line retrieval
            val line1 = service.getLineHex(psiFile.virtualFile, 1)
            assertEquals("3E 05", line1?.hexBytes)
        }
    }

    fun testInvalidAssemblerPathFailsGracefully() {
        val service = Z80AssemblerService.getInstance(project)
        val settings = Z80ProjectSettings.getInstance(project)

        settings.z80asmPath = "/non/existent/path/to/z80asm_binary_does_not_exist"
        service.resetAvailabilityCache()

        assertFalse(service.isAvailable(forceCheck = true))
        assertNull(service.getAssemblerVersion(forceCheck = true))

        val psiFile = myFixture.configureByText("test2.z80", "NOP\nRET\n")
        val result = service.assembleNow(psiFile.virtualFile, psiFile.text)
        assertTrue(result.isEmpty())

        // Reset path
        settings.z80asmPath = "z80asm"
        service.resetAvailabilityCache()
    }

    fun testGetTopVirtualFileConfiguredAndAutoDetected() {
        val service = Z80AssemblerService.getInstance(project)
        val settings = Z80ProjectSettings.getInstance(project)

        val mainFile = myFixture.addFileToProject("src/main.z80", "include \"sub.z80\"\n")
        val subFile = myFixture.addFileToProject("src/sub.z80", "NOP\n")

        // 1. Auto-detected top file from include hierarchy
        settings.mainFilePath = ""
        val autoTop = service.getTopVirtualFile(subFile.virtualFile)
        assertEquals(mainFile.virtualFile, autoTop)

        // 2. Explicitly configured main file
        val customMain = myFixture.addFileToProject("src/custom_entry.z80", "RET\n")
        settings.setMainFile(customMain.virtualFile)
        val configuredTop = service.getTopVirtualFile(subFile.virtualFile)
        assertEquals(customMain.virtualFile, configuredTop)
    }

    fun testMultiFileAssemblyViaTopFile() {
        val service = Z80AssemblerService.getInstance(project)
        val settings = Z80ProjectSettings.getInstance(project)
        settings.enableGutter = true

        val defs = myFixture.addFileToProject("defs.inc", "CONST_VAL: equ $42\n")
        val sub = myFixture.addFileToProject("sub.asm", "my_sub:\n    ld a, CONST_VAL\n    ret\n")
        val main = myFixture.addFileToProject("main.asm", "    org $8000\n    include \"defs.inc\"\n    call my_sub\n    ret\n    include \"sub.asm\"\n")

        settings.setMainFile(main.virtualFile)

        if (service.isAvailable(forceCheck = true)) {
            val result = service.assembleNow(sub.virtualFile, sub.text)
            // Even though sub.asm cannot compile on its own due to CONST_VAL,
            // compiling via top file main.asm succeeds and populates sub.asm bytecode!
            assertNotNull(service.getFileLines(sub.virtualFile))
            val subLines = service.getFileLines(sub.virtualFile)!!
            assertEquals("3E 42", subLines[1]?.hexBytes)
            assertEquals("C9", subLines[2]?.hexBytes)
        }
    }
}
