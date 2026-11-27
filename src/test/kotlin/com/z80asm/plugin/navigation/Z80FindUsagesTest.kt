package com.z80asm.plugin.navigation

import com.intellij.codeInsight.TargetElementUtil
import com.intellij.psi.PsiFile
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80FindUsagesTest : BasePlatformTestCase() {
    fun testExternResolvesExportedSymbolsInsteadOfSameNamedModules() {
        val asm = myFixture.addFileToProject("caller.asm", """
            EXTERN console_backend, namespace_only
                call console_backend
                call namespace_only
        """.trimIndent())
        val exx = myFixture.addFileToProject("caller.exx", """
            extern console_backend()
            extern namespace_only()
            asm {
                MODULE namespace_only
                ENDMODULE
            }
            caller() {
                console_backend()
                namespace_only()
            }
        """.trimIndent())
        val baseconf = myFixture.addFileToProject("baseconf/backend.asm", """
                MODULE console_backend
            PUBLIC console_backend
            IFDEF HARDWARE
            console_backend:
                ret
            ELSE
            defc console_backend = software_backend
            ENDIF
                ENDMODULE
                MODULE namespace_only
                ENDMODULE
        """.trimIndent())
        val tsconf = myFixture.addFileToProject("tsconf/backend.asm", """
                MODULE console_backend
            PUBLIC console_backend
            defc console_backend = software_backend
                ENDMODULE
        """.trimIndent())
        val expected = setOf(
            baseconf to baseconf.text.indexOf("console_backend:"),
            baseconf to baseconf.text.indexOf("console_backend ="),
            tsconf to tsconf.text.indexOf("console_backend =")
        )

        for (caller in listOf(asm, exx)) {
            val targets = Z80SymbolResolver.findSymbolDefinitions(
                project, caller, "console_backend", caller.text.lastIndexOf("console_backend")
            )
            assertEquals(expected, targets.map { it.element.containingFile to it.offset }.toSet())
            val unresolved = Z80SymbolResolver.findDefinitions(
                project, caller, "namespace_only", caller.text.lastIndexOf("namespace_only")
            )
            if (caller == exx) {
                assertEquals(listOf(exx.findElementAt(exx.text.indexOf("namespace_only"))), unresolved)
            } else assertTrue(unresolved.isEmpty())
        }
    }

    fun testExternalLinkageResolvesPublicDefinitionWithoutMainFile() {
        val caller = myFixture.addFileToProject("basic48/wait.asm", """
            |        module caller
            |section code_clib
            |extern _zx_wait_frames
            |        call _zx_wait_frames
        """.trimMargin())
        val implementation = myFixture.addFileToProject("interrupt/wait.asm", """
            |        module wait_frames
            |section code_clib
            |public _zx_wait_frames
            |_zx_wait_frames:
            |@loop:
            |        jr @loop
        """.trimMargin())
        myFixture.addFileToProject("private/wait.asm", "_zx_wait_frames: ret")

        val use = caller.text.lastIndexOf("_zx_wait_frames")
        val declaration = implementation.findElementAt(implementation.text.indexOf("_zx_wait_frames:"))!!
        assertEquals(caller, Z80SymbolResolver.findTopFile(project, caller))
        assertEquals(
            listOf(declaration),
            Z80SymbolResolver.findDefinitions(project, caller, "_zx_wait_frames", use)
        )
        assertTrue(ReferencesSearch.search(declaration).findAll().any {
            it.element.containingFile == caller && it.element.textOffset == use
        })
        val localUse = implementation.text.lastIndexOf("@loop")
        val localDeclaration = implementation.findElementAt(implementation.text.indexOf("@loop:"))
        assertEquals(listOf(localDeclaration),
            Z80SymbolResolver.findDefinitions(project, implementation, "@loop", localUse))
    }

    fun testDefinitionsAndUsagesRespectModulesAndLocalParents() {
        val entry = myFixture.addFileToProject("rom.asm", """
            |        macro ROM_ENTRY label?
            |label?_far equ 0
            |label?:
            |        endm
            |
            |        struct VID_SESSION
            |af      word
            |        ends
            |
            |        module video_rom
            |        include "src/video.asm"
            |        endmodule
            |        module storage_rom
            |        include "src/storage.asm"
            |        endmodule
            |
            |        call video_rom.handler
            |        call storage_rom.handler
            |        jp video_rom.handler.loop
            |        dw video_rom.LIMIT
        """.trimMargin())
        val video = myFixture.addFileToProject("src/video.asm", """
            |LIMIT   equ 42
            |        ROM_ENTRY handler
            |.loop:
            |        call helper
            |        jr .loop
            |        ld hl, LIMIT
            |        ld a, (ix + VID_SESSION.af)
            |        ; jr .loop
            |helper
            |.loop:
            |        djnz .loop
        """.trimMargin())
        val storage = myFixture.addFileToProject("src/storage.asm", """
            |LIMIT   equ 7
            |        ROM_ENTRY handler
            |.loop:
            |        jr .loop
            |        ld hl, LIMIT
        """.trimMargin())
        Z80ProjectSettings.getInstance(project).setMainFile(entry.virtualFile)

        fun usages(file: PsiFile, offset: Int): Set<Pair<String, Int>> {
            val declaration = file.findElementAt(offset)!!
            assertEquals(declaration, TargetElementUtil.getNamedElement(declaration))
            assertTrue(Z80FindUsagesProvider().canFindUsagesFor(declaration))
            assertNull(Z80GotoDeclarationHandler().getGotoDeclarationTargets(declaration, offset, null))
            return ReferencesSearch.search(declaration).findAll().map {
                it.element.containingFile.name to it.element.textOffset
            }.toSet()
        }

        assertEquals(
            setOf("rom.asm" to entry.text.indexOf("video_rom.handler\n")),
            usages(video, video.text.indexOf("handler"))
        )
        assertEquals(
            setOf("rom.asm" to entry.text.indexOf("storage_rom.handler")),
            usages(storage, storage.text.indexOf("handler"))
        )
        assertEquals(
            setOf(
                "rom.asm" to entry.text.indexOf("video_rom.handler.loop"),
                "video.asm" to video.text.indexOf("jr .loop") + "jr ".length
            ),
            usages(video, video.text.indexOf(".loop:"))
        )
        assertEquals(
            setOf("video.asm" to video.text.indexOf("djnz .loop") + "djnz ".length),
            usages(video, video.text.lastIndexOf(".loop:"))
        )
        assertEquals(
            setOf("video.asm" to video.text.indexOf("helper")),
            usages(video, video.text.lastIndexOf("helper"))
        )
        assertEquals(
            setOf("video.asm" to video.text.lastIndexOf("LIMIT"), "rom.asm" to entry.text.indexOf("video_rom.LIMIT")),
            usages(video, video.text.indexOf("LIMIT"))
        )
        assertEquals(
            setOf("video.asm" to video.text.indexOf("VID_SESSION.af")),
            usages(entry, entry.text.indexOf("af      word"))
        )
    }
}
