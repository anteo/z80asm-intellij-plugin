package com.z80asm.plugin.assembler

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Z80AssemblerServiceTest {

    @Test
    fun testParseLabelOutput() {
        val sampleOutput = """
            Loop_1:	equ $4003
            Message:	equ $4006
            Start:	equ $4000
            data_arr: equ $8010
            _helper.sub: equ $0020
        """.trimIndent()

        val parsed = Z80AssemblerService.parseLabelOutput(sampleOutput)
        assertEquals(5, parsed.size)
        assertEquals(0x4003, parsed["Loop_1"])
        assertEquals(0x4006, parsed["Message"])
        assertEquals(0x4000, parsed["Start"])
        assertEquals(0x8010, parsed["data_arr"])
        assertEquals(0x0020, parsed["_helper.sub"])
    }

    @Test
    fun testAssembleSingleFile() {
        val tempFile = File.createTempFile("test_main", ".asm")
        try {
            tempFile.writeText(
                """
                org $8000
                start:
                    ld a, 10
                loop:
                    dec a
                    jp nz, loop
                data:
                    defb $12, $34
                """.trimIndent()
            )

            val result = Z80AssemblerService.assembleFile(tempFile)
            assertTrue("Assembly should succeed", result.isSuccessful)
            assertEquals(0x8000, result.labelAddresses["start"])
            assertEquals(0x8002, result.labelAddresses["loop"])
            assertEquals(0x8006, result.labelAddresses["data"])
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testAssembleWithIncludes() {
        val tempDir = File.createTempFile("z80_inc_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            val incFile = File(tempDir, "inc.asm")
            incFile.writeText(
                """
                helper_routine:
                    nop
                    ret
                """.trimIndent()
            )

            val mainFile = File(tempDir, "main.asm")
            mainFile.writeText(
                """
                org $4000
                include "inc.asm"
                main_entry:
                    call helper_routine
                    ret
                """.trimIndent()
            )

            val result = Z80AssemblerService.assembleFile(
                mainFile = mainFile,
                includeDirs = listOf(tempDir)
            )

            assertTrue("Assembly with includes should succeed", result.isSuccessful)
            assertEquals(0x4000, result.labelAddresses["helper_routine"])
            assertEquals(0x4002, result.labelAddresses["main_entry"])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testAssembleNonExistentFile() {
        val nonExistent = File("/tmp/does_not_exist_123456.asm")
        val result = Z80AssemblerService.assembleFile(nonExistent)
        assertFalse(result.isSuccessful)
        assertTrue(result.errors.isNotEmpty())
    }
}
