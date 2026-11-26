package com.z80asm.plugin.navigation

import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.reference.Z80SymbolReference
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80NavigationTest : BasePlatformTestCase() {

    fun testSjasmPlusDefinitionsThroughModuleIncludes() {
        val main = myFixture.addFileToProject("src/rom.asm", """
                    include "abi/banks.inc"
                    include "abi/structures.inc"
                    include "code/caller.asm"
                    module storage_rom
                    include "abi/mapper.inc"
                    endmodule
                    module video_rom
                    include "abi/mapper.inc"
                    include "code/video_mapped.asm"
                    endmodule
        """.trimIndent())
        Z80ProjectSettings.getInstance(project).setMainFile(main.virtualFile)
        myFixture.addFileToProject("include/abi/banks.inc", """
                    macro ROM_ENTRY name?
            name?_far equ 0
            name?:
                    endm
        """.trimIndent())
        myFixture.addFileToProject("include/abi/mapper.inc", "        include \"code/map.asm\"")
        val structures = myFixture.addFileToProject("include/abi/structures.inc", """
                    struct VID_SESSION
            buffer  word
                    ends
        """.trimIndent())
        val mapper = myFixture.addFileToProject("src/code/map.asm", "        ROM_ENTRY map_system_enter")
        myFixture.addFileToProject("src/other/map.asm", "map_system_enter:")
        val mapped = myFixture.addFileToProject("src/code/video_mapped.asm", """
                    ROM_ENTRY rst8_video_mapped
                    call map_system_enter
                    ld ix, -VID_SESSION
                    ld (ix + VID_SESSION.buffer), a
        """.trimIndent())
        val caller = myFixture.addFileToProject("src/code/caller.asm", """
                    ROM_FAR_CALL video_rom.rst8_video_mapped
        """.trimIndent())
        val handler = Z80GotoDeclarationHandler()

        fun assertTarget(
            file: PsiFile, reference: String, expected: PsiFile, declaration: String
        ) {
            val offset = file.text.lastIndexOf(reference) + reference.length - 2
            val targets = handler.getGotoDeclarationTargets(file.findElementAt(offset), offset, null)
            assertNotNull(targets)
            assertEquals(1, targets!!.size)
            assertEquals(expected, targets[0].containingFile)
            assertEquals(expected.text.indexOf(declaration), targets[0].textOffset)
        }

        assertTarget(caller, "video_rom.rst8_video_mapped", mapped, "rst8_video_mapped")
        assertTarget(mapped, "map_system_enter", mapper, "map_system_enter")
        assertTarget(mapped, "-VID_SESSION", structures, "VID_SESSION")
        assertTarget(mapped, "VID_SESSION.buffer", structures, "buffer")
    }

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

    fun testLocalLabelNavigation() {
        val file = myFixture.configureByText(
            "local_labels.z80",
            """
            main:
                ld b, 10
            .local:
                djnz .local
                jp .local
            """.trimIndent()
        )

        val handler = Z80GotoDeclarationHandler()

        val usageOffset = file.text.indexOf("jp .local") + "jp ".length
        val elementAtUsage = file.findElementAt(usageOffset)
        assertNotNull(elementAtUsage)

        val targets = handler.getGotoDeclarationTargets(elementAtUsage, usageOffset, myFixture.editor)
        assertNotNull(targets)
        assertEquals(1, targets!!.size)
        assertEquals(".local:", targets[0].text)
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

    fun testSiblingImportResolutionAcrossTopFile() {
        // File A (constants.z80) imported before File B (player.z80) in main.z80
        val constFile = myFixture.addFileToProject(
            "constants.z80",
            """
            PLAYER_SPEED equ 4
            MAX_LIVES = 3

            init_constants:
                ret
            """.trimIndent()
        )

        val playerFile = myFixture.addFileToProject(
            "player.z80",
            """
            update_player:
                ld a, PLAYER_SPEED
                call init_constants
                ret
            """.trimIndent()
        )

        val mainFile = myFixture.addFileToProject(
            "main.z80",
            """
            include "constants.z80"
            include "player.z80"

            start:
                call update_player
                ret
            """.trimIndent()
        )

        myFixture.openFileInEditor(playerFile.virtualFile)

        val handler = Z80GotoDeclarationHandler()

        // Test navigation on "PLAYER_SPEED" inside player.z80 (File B) -> resolves in constants.z80 (File A)
        val speedOffset = playerFile.text.indexOf("ld a, PLAYER_SPEED") + "ld a, ".length
        val speedElem = playerFile.findElementAt(speedOffset)
        assertNotNull(speedElem)

        val speedTargets = handler.getGotoDeclarationTargets(speedElem, speedOffset, myFixture.editor)
        assertNotNull("Expected PLAYER_SPEED to be resolved in imported file A", speedTargets)
        assertEquals(1, speedTargets!!.size)
        assertEquals("PLAYER_SPEED", speedTargets[0].text)
        assertEquals("constants.z80", speedTargets[0].containingFile.name)

        // Test navigation on "init_constants" inside player.z80 (File B) -> resolves in constants.z80 (File A)
        val initOffset = playerFile.text.indexOf("call init_constants") + "call ".length
        val initElem = playerFile.findElementAt(initOffset)
        assertNotNull(initElem)

        val initTargets = handler.getGotoDeclarationTargets(initElem, initOffset, myFixture.editor)
        assertNotNull("Expected init_constants to be resolved in imported file A", initTargets)
        assertEquals(1, initTargets!!.size)
        assertEquals("init_constants:", initTargets[0].text)
        assertEquals("constants.z80", initTargets[0].containingFile.name)
    }

    fun testTopFileExplicitConfiguration() {
        val constFile = myFixture.addFileToProject(
            "lib_math.asm",
            """
            MATH_PI_APPROX equ 314
            add_hl_de:
                add hl, de
                ret
            """.trimIndent()
        )

        val entryFile = myFixture.addFileToProject(
            "app_entry.asm",
            """
            include "lib_math.asm"
            include "app_core.asm"
            """.trimIndent()
        )

        val coreFile = myFixture.addFileToProject(
            "app_core.asm",
            """
            calc:
                ld a, MATH_PI_APPROX
                call add_hl_de
                ret
            """.trimIndent()
        )

        // Set Top File explicitly in project settings
        com.z80asm.plugin.settings.Z80ProjectSettings.getInstance(project).setMainFile(entryFile.virtualFile)

        val ordered = Z80SymbolResolver.getIncludeOrderedFiles(project, coreFile)
        assertTrue(ordered.any { it.name == "app_entry.asm" })
        assertTrue(ordered.any { it.name == "lib_math.asm" })
        assertTrue(ordered.any { it.name == "app_core.asm" })

        // Check symbol resolution in app_core.asm
        val defs = Z80SymbolResolver.findSymbolDefinitions(project, coreFile, "MATH_PI_APPROX")
        assertTrue("Expected MATH_PI_APPROX to be found from lib_math.asm", defs.isNotEmpty())
        assertEquals("MATH_PI_APPROX", defs[0].name)
        assertEquals("lib_math.asm", defs[0].element.containingFile?.name)
    }

    fun testBackgroundThreadFileResolutionWithoutReadAction() {
        myFixture.addFileToProject(
            "bg_test.z80",
            """
            bg_label:
                nop
            """.trimIndent()
        )

        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val future = executor.submit(java.util.concurrent.Callable {
                val files = Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)
                val psiFiles = Z80SymbolResolver.getAllProjectZ80Files(project)
                val defs = Z80SymbolResolver.findSymbolDefinitions(project, null, "bg_label")
                Triple(files, psiFiles, defs)
            })

            val result = future.get(5, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue(result.first.any { it.name == "bg_test.z80" })
            assertTrue(result.second.any { it.name == "bg_test.z80" })
            assertTrue(result.third.any { it.name == "bg_label" })
        } finally {
            executor.shutdownNow()
        }
    }

    fun testFindIncludeAtOffsetLeadingNewlineAndBoundaries() {
        val incFile = myFixture.addFileToProject("header.inc", "CONST equ 1\n")

        // File starting with a newline
        val fileWithLeadingNewline = myFixture.addFileToProject(
            "leading_newline.z80",
            "\n\ninclude \"header.inc\"\nstart:\n    nop\n"
        )

        // Offset 0 on file starting with newline (previously threw StringIndexOutOfBoundsException)
        val resultAtZero = Z80SymbolResolver.findIncludeAtOffset(fileWithLeadingNewline, 0)
        assertNull(resultAtZero)

        // Offset at include directive line
        val includeOffset = fileWithLeadingNewline.text.indexOf("include \"header.inc\"")
        val resultAtInclude = Z80SymbolResolver.findIncludeAtOffset(fileWithLeadingNewline, includeOffset)
        assertNotNull(resultAtInclude)
        assertEquals("header.inc", resultAtInclude?.name)

        // Offset at various boundary positions
        val textLength = fileWithLeadingNewline.text.length
        for (offset in 0..textLength) {
            // Must not throw StringIndexOutOfBoundsException for any offset
            Z80SymbolResolver.findIncludeAtOffset(fileWithLeadingNewline, offset)
        }
    }
}
