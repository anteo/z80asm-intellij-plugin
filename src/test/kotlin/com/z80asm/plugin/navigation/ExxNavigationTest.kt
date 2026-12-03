package com.z80asm.plugin.navigation

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.search.LocalSearchScope
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.Z80SyntaxHighlighter
import com.z80asm.plugin.exx.ExxSymbols
import com.z80asm.plugin.exx.ExxSyntaxHighlighter
import com.z80asm.plugin.exx.ExxTokens
import com.z80asm.plugin.psi.Z80SymbolPsi
import com.z80asm.plugin.psi.Z80Tokens

class ExxNavigationTest : BasePlatformTestCase() {
    fun testViaResolvesAssemblerMacrosAndOperandsAndKeepsCallersOnExterns() {
        val macros = myFixture.addFileToProject("calls.asm", """
                macro ROM_FAR_CALL target?
                    call target?
                endm
                macro RST8_CALL selector, byte
                    db selector, byte
                endm
                macro EMPTY_CALL
                    nop
                endm
                module rtc
            READ_SELECTOR equ 7
                endmodule
            rst8_rtc_read:
                ret
        """.trimIndent())
        myFixture.addFileToProject("not_a_macro.asm", "rom_far_call: nop")
        val abi = myFixture.addFileToProject("far.abi", """
            extern (CF, A, E) rst8_rtc_read(index → D)
                clobbers(BC, F, AF', BC', DE', HL')
                via rom_far_call
            extern rtc_read() via rst8_call(rtc.read_selector, 0x07, 3,)
            extern empty() via EMPTY_CALL()
        """.trimIndent())
        val caller = myFixture.addFileToProject("caller.exx", """
            use "far.abi"
            A read() {
                (CF, A, E) = rst8_rtc_read((D = 1))
                rtc_read()
                empty()
                return A
            }
        """.trimIndent())

        val rom = target(macros, "ROM_FAR_CALL target?")
        val rst = target(macros, "RST8_CALL selector")
        val selector = target(macros, "READ_SELECTOR equ 7")
        val external = target(abi, "rst8_rtc_read(index")
        assertEquals(listOf(rom), targets(abi, "via rom_far_call", "rom_far_call"))
        assertEquals(listOf(rst), targets(abi, "via rst8_call", "rst8_call"))
        assertEquals(listOf(selector), targets(abi, "rtc.read_selector", "read_selector"))
        assertEquals(listOf(external), targets(caller, "rst8_rtc_read((D"))
        assertEquals(listOf(target(abi, "rtc_read() via rst8_call")), targets(caller, "rtc_read()"))
        assertNull(target(abi, "0x07").reference)
        val via = target(abi, "via rom_far_call")
        assertEquals(ExxTokens.KEYWORD, via.node.elementType)
        assertEquals(ExxTokens.VIA_CLAUSE, via.node.treeParent.elementType)

        val symbols = ExxSymbols(abi.text)
        assertEquals(listOf("rst8_rtc_read"), symbols.viaClause(external.textOffset)?.operands)
        assertEquals(listOf("rtc.read_selector", "0x07", "3"),
            symbols.viaClause(offset(abi, "extern rtc_read()", "rtc_read"))?.operands)
        assertEquals(emptyList<String>(), symbols.viaClause(offset(abi, "extern empty()", "empty"))?.operands)
        for ((target, reference) in listOf(rom to "rom_far_call", rst to "rst8_call", selector to "read_selector")) {
            assertTrue(ReferencesSearch.search(target).findAll().any {
                it.element.containingFile == abi && it.element.text == reference
            })
        }
        assertTrue(ReferencesSearch.search(external).findAll().any { it.element.containingFile == caller })
    }

    fun testViaRejectsNonExternClausesAndNonLiteralOperands() {
        val file = myFixture.addFileToProject("invalid_via.exx", """
            provider() via INVALID {}
            type HANDLER() via INVALID
            extern malformed() via MACRO(1 + 2)
            extern correct()
                via MACRO()
        """.trimIndent())

        val symbols = ExxSymbols(file.text)
        for (snippet in listOf("provider() via", "HANDLER() via")) {
            assertEquals("The 'via' clause belongs on an extern procedure declaration",
                symbols.viaError(offset(file, snippet, "via")))
        }
        assertNotNull(symbols.viaError(offset(file, "malformed() via", "via")))
        assertNull(symbols.viaError(offset(file, "via MACRO()", "via")))
    }

    fun testImportedProcedureTypesResolveThroughLocalCallBindings() {
        val layouts = myFixture.addFileToProject("abi/layouts.abi", "struct VID_CTX { gfx_pixel: u16 }")
        val types = myFixture.addFileToProject("abi/types.abi", """
            use "layouts.abi"
            type (CF, A, BC?, HL?) GFX_ADDR_HANDLER(x → HL, y → DE, context: VID_CTX → IY)
                clobbers(DE, F)
            type UNSUPPORTED(slot: u8)
        """.trimIndent())
        myFixture.addFileToProject("abi/interface.abi", "use \"types.abi\"")
        val file = myFixture.addFileToProject("address.exx", """
            use "abi/interface.abi"
            type A LOCAL_FILTER(pixel → A)
            (CF, A, BC?, HL?) by_descriptor(x → HL, y → DE, context: VID_CTX → IY) {
                handler: GFX_ADDR_HANDLER → BC
                handler = context->gfx_pixel
                (CF, A, BC, HL) = handler(x, y, context)
                return handler(x, y, context)
            }
            (CF, A, BC?, HL?) by_parameter(callback: GFX_ADDR_HANDLER → BC, x → HL, y → DE, context: VID_CTX → IY) {
                return callback(x, y, context)
            }
            use_filter(filter: LOCAL_FILTER → HL) { A = filter(A) }
        """.trimIndent())

        val type = target(types, "GFX_ADDR_HANDLER(")
        val handler = target(file, "handler: GFX_ADDR_HANDLER")
        assertEquals(ExxTokens.KEYWORD, target(types, "type (CF").node.elementType)
        assertEquals(Z80SymbolType.PROCEDURE_TYPE, (type as Z80SymbolPsi).declaration()?.type)
        assertTrue(Z80SymbolResolver.isExxTypeName(types, type.textOffset))
        for (marker in types.text.indices.filter { types.text[it] == '?' }) {
            assertTrue(Z80SymbolResolver.isExxOptionalResultMarker(types, marker))
        }
        assertEquals(listOf(type), targets(file, "handler: GFX_ADDR_HANDLER", "GFX_ADDR_HANDLER"))
        assertEquals(listOf(type), targets(file, "callback: GFX_ADDR_HANDLER", "GFX_ADDR_HANDLER"))
        assertEquals(listOf(handler), targets(file, "= handler(x, y, context)", "handler"))
        assertEquals(listOf(handler), targets(file, "return handler(x, y, context)", "handler"))
        assertEquals(listOf(target(file, "callback: GFX_ADDR_HANDLER")), targets(file, "return callback(x", "callback"))
        assertEquals(listOf(target(layouts, "gfx_pixel: u16")), targets(file, "context->gfx_pixel", "gfx_pixel"))
        assertEquals(listOf(target(layouts, "VID_CTX {")), targets(types, "VID_CTX → IY", "VID_CTX"))
        assertEquals(listOf(target(file, "LOCAL_FILTER(pixel")), targets(file, "filter: LOCAL_FILTER", "LOCAL_FILTER"))
        assertNull(Z80SymbolResolver.exxBindingError(file, offset(file, "handler: GFX_ADDR_HANDLER → BC", "BC")))
        assertNotNull(Z80SymbolResolver.exxBindingError(types, offset(types, "slot: u8", "slot")))

        val references = ReferencesSearch.search(handler, LocalSearchScope(file)).findAll()
        assertTrue(references.any { it.element.textOffset == offset(file, "return handler(x", "handler") })
        val asm = myFixture.addFileToProject("import.asm", "    EXTERN LOCAL_FILTER\n    call LOCAL_FILTER")
        assertNull(targets(asm, "call LOCAL_FILTER", "LOCAL_FILTER"))
    }

    fun testFieldByteSelectorsResolveWordsAndPreserveRealLoAndHiFields() {
        val file = myFixture.addFileToProject("field_bytes.exx", """
            struct PARTS { lo: u8, hi: u8 }
            struct DRAW { mode: u16, pixel: u8, pair: PARTS }
            struct VID_CTX { draw: DRAW }
            read(context: VID_CTX → IY) {
                A = context->draw.mode.lo
                B = context->draw.mode.hi
                C = context->draw.pair.lo
                D = context->draw.pair.hi
                A = context->draw.pixel.hi
            }
            A read_stack(value: DRAW) frame(IX) { return value.mode.hi }
        """.trimIndent())

        val word = target(file, "mode: u16")
        assertEquals(listOf(word), targets(file, "context->draw.mode.lo", "lo"))
        assertEquals(listOf(word), targets(file, "context->draw.mode.hi", "hi"))
        assertEquals(listOf(word), targets(file, "value.mode.hi", "hi"))
        assertEquals(listOf(target(file, "lo: u8")), targets(file, "context->draw.pair.lo", "lo"))
        assertEquals(listOf(target(file, "hi: u8")), targets(file, "context->draw.pair.hi", "hi"))
        assertNull(targets(file, "context->draw.pixel.hi", "hi"))
    }

    fun testU16IndexedFieldAssignmentHighlightsAndResolvesBothOperands() {
        val abi = myFixture.addFileToProject("device.abi", "layout DRV_DEVICE: 1 { status: u8 }")
        val file = myFixture.addFileToProject("diagnostic.exx", """
            use "device.abi"
            struct BS_DIAG_ROW { status: u16 }
            bs_diag_device(record → HL, row: BS_DIAG_ROW → IX) {
                keep(IY) {
                    push(record)
                    pop(IY)
                    device: DRV_DEVICE → IY
                    row->status = u16(A = device->status)
                    byte_value → A
                    row->status = u16(byte_value)
                }
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val conversion = target(file, "u16(A = device->status)", "u16").node
        val register = target(file, "A = device->status", "A").node
        assertEquals(ExxTokens.TYPE, conversion.elementType)
        assertEquals(ExxTokens.REGISTER, register.elementType)
        assertEquals(listOf(DefaultLanguageHighlighterColors.CLASS_NAME),
            ExxSyntaxHighlighter.getTokenHighlights(conversion.elementType).toList())
        assertEquals(listOf(Z80SyntaxHighlighter.REGISTER),
            ExxSyntaxHighlighter.getTokenHighlights(register.elementType).toList())
        assertEquals(ExxTokens.POSTFIX_EXPRESSION, conversion.treeParent.elementType)
        assertEquals(ExxTokens.ASSIGNMENT, register.treeParent.elementType)
        assertSame(conversion.treeParent, register.treeParent.treeParent)

        val assignments = listOf("row->status = u16(A", "row->status = u16(byte_value)")
        for (assignment in assignments) {
            assertEquals(listOf(target(file, "row: BS_DIAG_ROW")), targets(file, assignment, "row"))
            assertEquals(listOf(target(file, "status: u16")), targets(file, assignment, "status"))
        }
        assertEquals(listOf(target(file, "device: DRV_DEVICE")), targets(file, "device->status", "device"))
        assertEquals(listOf(target(abi, "status: u8")), targets(file, "device->status", "status"))
        assertEquals(listOf(target(file, "byte_value → A")), targets(file, "u16(byte_value)", "byte_value"))
    }

    fun testPackedBitFieldsNavigateToTheirAbiLayout() {
        val abi = myFixture.addFileToProject("csd.abi", """
            layout HEADER: 1 { revision: u8 }
            layout {
                CSD_V1: 16 { read_bl_len: bits[83:80], header: HEADER, c_size: bits[0x49:0x3e] }
                CSD_V2: 16 { c_size: bits[69:48], capacity: u16 }
            }
        """.trimIndent())
        val reader = myFixture.addFileToProject("read.exx", """
            use "csd.abi"
            read(v1: CSD_V1 → IX, v2: CSD_V2 → IY) {
                A = v1->read_bl_len
                BC = v1->c_size
                (E, B, C) = v2->c_size
                A = v1->header.revision
                HL = v2->capacity
            }
            bits() {}
        """.trimIndent())

        val v1Size = target(abi, "c_size: bits[0x49:0x3e]")
        val v2Size = target(abi, "c_size: bits[69:48]")
        assertEquals(listOf(target(abi, "read_bl_len: bits")), targets(reader, "v1->read_bl_len", "read_bl_len"))
        assertEquals(listOf(v1Size), targets(reader, "v1->c_size", "c_size"))
        assertEquals(listOf(v2Size), targets(reader, "v2->c_size", "c_size"))
        assertEquals(listOf(target(abi, "revision: u8")), targets(reader, "header.revision", "revision"))
        assertEquals(listOf(target(abi, "capacity: u16")), targets(reader, "v2->capacity", "capacity"))

        val range = target(abi, "bits[0x49:0x3e]")
        assertEquals(ExxTokens.TYPE, range.node.elementType)
        assertEquals(ExxTokens.BIT_RANGE, range.node.treeParent.elementType)
        assertEquals("bits[0x49:0x3e]", range.parent.text)
        assertNull(range.reference)
        assertEquals(ExxTokens.NAME, target(reader, "bits()").node.elementType)

        assertEquals(listOf(target(reader, "v1->c_size", "c_size")),
            ReferencesSearch.search(v1Size, LocalSearchScope(reader)).findAll().map { it.element })
        assertEquals(listOf(target(reader, "v2->c_size", "c_size")),
            ReferencesSearch.search(v2Size, LocalSearchScope(reader)).findAll().map { it.element })

        val asm = myFixture.addFileToProject("generated.asm", """
            ; Generated by EXX.
                DEFC CSD_V2_c_size = 0
                DEFC CSD_V2_capacity = 2
                ld hl,CSD_V2_c_size
                ld hl,CSD_V2_capacity
        """.trimIndent())
        assertEquals(listOf(target(asm, "CSD_V2_c_size = 0")), targets(asm, "ld hl,CSD_V2_c_size", "CSD_V2_c_size"))
        assertEquals(listOf(target(abi, "capacity: u16")), targets(asm, "ld hl,CSD_V2_capacity", "CSD_V2_capacity"))
    }

    fun testCountedAccumulatorRotationsAndWordShiftsUseExistingExpressionSyntax() {
        val file = myFixture.addFileToProject("word_shift.exx", """
            const STEPS = 3
            example(x → BC, column → DE) {
                rrca(STEPS)
                rlca(1 + 1)
                rra(0)
                rla()
                HL >>= STEPS
                column = x >> STEPS
            }
        """.trimIndent())

        val steps = target(file, "STEPS = 3")
        for (snippet in listOf("rrca(STEPS)", "HL >>= STEPS", "x >> STEPS")) {
            assertEquals(listOf(steps), targets(file, snippet, "STEPS"))
        }
        assertEquals(ExxTokens.POSTFIX_EXPRESSION, target(file, "rrca(STEPS)").node.treeParent.elementType)
        assertEquals(ExxTokens.ASSIGNMENT, target(file, "HL >>= STEPS", ">>=").node.treeParent.elementType)
        assertEquals(ExxTokens.BINARY_EXPRESSION, target(file, "x >> STEPS", ">>").node.treeParent.elementType)
    }

    fun testMultiplicationGroupsExpressionsAndKeepsSymbolsNavigable() {
        val file = myFixture.addFileToProject("multiply.exx", """
            const FACTOR = 4
            example(ptr → IX, mode_byte → B) {
                A *= FACTOR
                A = B * FACTOR
                A = FACTOR * B
                A = *ptr * 2
                HL = (DE = u16(mode_byte)) * 4
                return 1 + 3 * 5 * 7
            }
        """.trimIndent())

        val update = target(file, "A *= FACTOR", "*=").node
        assertEquals(ExxTokens.MULTIPLY_ASSIGN, update.elementType)
        assertEquals("*=", update.text)
        assertEquals(ExxTokens.ASSIGNMENT, update.treeParent.elementType)

        val dereference = target(file, "*ptr", "*").node
        assertEquals(ExxTokens.ASTERISK, dereference.elementType)
        assertEquals(ExxTokens.PREFIX_EXPRESSION, dereference.treeParent.elementType)
        assertEquals(ExxTokens.BINARY_EXPRESSION, dereference.treeParent.treeParent.elementType)
        assertEquals("*ptr * 2", dereference.treeParent.treeParent.text.trim())
        val product = target(file, ")) * 4", "*").node.treeParent
        assertEquals(ExxTokens.GROUPED_EXPRESSION, product.firstChildNode.elementType)
        assertEquals("(DE = u16(mode_byte)) * 4", product.text.trim())

        val leftProduct = target(file, "3 * 5", "*").node.treeParent
        assertEquals("3 * 5", leftProduct.text.trim())
        assertEquals("3 * 5 * 7", leftProduct.treeParent.text.trim())
        assertEquals("1 + 3 * 5 * 7", leftProduct.treeParent.treeParent.text.trim())

        val factor = target(file, "FACTOR = 4")
        for (expression in listOf("A *= FACTOR", "B * FACTOR", "FACTOR * B")) {
            assertEquals(listOf(factor), targets(file, expression, "FACTOR"))
        }
        assertEquals(listOf(target(file, "ptr → IX")), targets(file, "*ptr", "ptr"))
        assertEquals(listOf(target(file, "mode_byte → B")), targets(file, "u16(mode_byte)", "mode_byte"))
    }

    fun testForLoopResolvesAliasesFieldsAndCallsInItsHeader() {
        val file = myFixture.addFileToProject("for_loop.exx", """
            struct DIAG_ROW { id: u16 }
            const LIMIT = 4
            extern reset(row: DIAG_ROW → IX)
            run(row: DIAG_ROW → IX, device_id → A) {
                for (row->id = 1; (device_id = row->id.lo) < LIMIT; ++row->id.lo) {
                    *HL = A
                    ++HL
                }
                for (reset(row); (A = B) < 4; B--) ++HL
                for (; Z; reset(row)) break
                for (;;) break
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val field = target(file, "id: u16")
        val row = target(file, "run(row: DIAG_ROW", "row")
        val condition = "(device_id = row->id.lo)"
        val step = "++row->id.lo"
        assertEquals(listOf(target(file, "device_id → A")), targets(file, condition, "device_id"))
        for (reference in listOf(condition, step)) {
            assertEquals(listOf(row), targets(file, reference, "row"))
            assertEquals(listOf(field), targets(file, reference, "lo"))
        }
        assertEquals(listOf(target(file, "LIMIT = 4")), targets(file, "< LIMIT", "LIMIT"))
        assertEquals(listOf(target(file, "reset(row: DIAG_ROW")), targets(file, "for (reset(row)", "reset"))
        assertEquals(listOf(row), targets(file, "Z; reset(row)", "row"))

        val keyword = target(file, "for (;;) break")
        assertEquals(ExxTokens.KEYWORD, keyword.node.elementType)
        assertEquals(ExxTokens.LOOP_STATEMENT, keyword.node.treeParent.elementType)
        assertEquals("for (;;) break", keyword.node.treeParent.text)
    }

    fun testForLoopReportsMissingSeparatorsAndInvalidOperations() {
        val file = myFixture.addFileToProject("invalid_for.exx", """
            run() {
                for (setup() Z; ++B) break
                for (B = 0; Z step()) break
                for (B; Z; A + 1) break
            }
        """.trimIndent())
        val errors = PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java).map { it.errorDescription }
        assertEquals(2, errors.count { it == "Expected ';' in the for header" })
        assertEquals(2, errors.count { it == "Expected an assignment, update, or call in the for header" })
    }

    fun testUnrollGroupsItsBlockAndPreservesSymbolNavigation() {
        val file = myFixture.addFileToProject("unroll.exx", """
            const STEPS = 3
            visit() {
                unroll (2 * (STEPS + 1))
                {
                    cursor → HL
                    unroll (STEPS - 1) {
                        if (Z) break
                        ++cursor
                    }
                    ++cursor
                }
                ++cursor
            }
        """.trimIndent())
        val keyword = target(file, "unroll (2")
        val outer = keyword.node.treeParent
        val inner = target(file, "unroll (STEPS").node.treeParent
        assertEquals(ExxTokens.KEYWORD, keyword.node.elementType)
        assertEquals(ExxTokens.UNROLL_STATEMENT, outer.elementType)
        assertEquals(ExxTokens.UNROLL_STATEMENT, inner.elementType)
        assertSame(outer, inner.treeParent)
        assertTrue(outer.text.endsWith("}"))
        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))

        val count = target(file, "STEPS = 3")
        assertEquals(listOf(count), targets(file, "STEPS + 1"))
        assertEquals(listOf(count), targets(file, "STEPS - 1"))
        val cursor = target(file, "cursor → HL")
        val reads = Regex("\\+\\+cursor").findAll(file.text).map { it.range.first + 2 }.toList()
        for (read in reads.dropLast(1)) assertEquals(listOf(cursor), targetsAt(file, read))
        assertNull(targetsAt(file, reads.last()))
        assertEquals(reads.dropLast(1).toSet(), ReferencesSearch.search(cursor, LocalSearchScope(file))
            .findAll().map { it.element.textOffset }.toSet())
    }

    fun testUnrollRequiresABraceDelimitedBody() {
        val file = myFixture.addFileToProject("missing_body.exx", "visit() { unroll (7) ++HL }")
        assertEquals("Expected an unroll block",
            PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)?.errorDescription)
    }

    fun testArithmeticFlagResultsPreserveTupleAndResolveNamedFlags() {
        val file = myFixture.addFileToProject("flags.exx", """
            A delta(value → A, choose → Z) clobbers(F) {
                (A, CF) = A - 7
                if (CF) return 0
                if (choose) {
                    (A, borrow → CF, zero → Z) = value - 7
                    if (borrow) goto unsupported
                    if (zero) return 1
                    unsupported: return 0
                }
                A -= 7
                if (CF) return 0
                (A, borrow → CF) = A - 1; if (borrow) return 2
            }
        """.trimIndent())

        val borrow = target(file, "borrow → CF, zero")
        val zero = target(file, "zero → Z)")
        val laterBorrow = target(file, "borrow → CF) = A - 1")
        val arrow = target(file, "borrow → CF, zero", "→")
        val flag = target(file, "borrow → CF, zero", "CF")
        val tuple = borrow.node.treeParent.treeParent
        assertEquals(ExxTokens.FLAG_RESULT_BINDING, borrow.node.treeParent.elementType)
        assertEquals(ExxTokens.GROUPED_EXPRESSION, tuple.elementType)
        assertEquals(ExxTokens.ASSIGNMENT, tuple.treeParent.elementType)
        assertEquals(ExxTokens.ASSIGNMENT, target(file, "(A, CF) = A - 7", "=").node.treeParent.elementType)
        assertEquals(ExxTokens.ARROW, arrow.node.elementType)
        assertEquals(ExxTokens.FLAG, flag.node.elementType)
        assertEquals(Z80SymbolType.FLAG_ALIAS, (borrow as Z80SymbolPsi).declaration()?.type)
        assertEquals(listOf(borrow), targets(file, "if (borrow) goto", "borrow"))
        assertEquals(listOf(zero), targets(file, "if (zero) return 1", "zero"))
        assertEquals(listOf(laterBorrow), targets(file, "if (borrow) return 2", "borrow"))
        assertEquals(listOf(target(file, "value → A")), targets(file, "= value - 7", "value"))
        assertEquals(listOf(target(file, "if (borrow) goto", "borrow")),
            ReferencesSearch.search(borrow, LocalSearchScope(file)).findAll().map { it.element })
    }

    fun testNamedArithmeticFlagIsInvisibleInItsAssignmentAndOutsideItsBlock() {
        val file = myFixture.addFileToProject("flag_scopes.exx", """
            A delta() clobbers(F) {
                if (CF) {
                    (A, borrow → CF) = A - borrow
                    if (borrow) return 1
                }
                if (borrow) return 2
                if (Z) (A, temporary → CF) = A - 1
                if (temporary) return 3
            }
        """.trimIndent())

        val borrow = target(file, "borrow → CF")
        assertNull(targets(file, "A - borrow", "borrow"))
        assertEquals(listOf(borrow), targets(file, "if (borrow) return 1", "borrow"))
        assertNull(targets(file, "if (borrow) return 2", "borrow"))
        assertEquals(Z80SymbolType.FLAG_ALIAS,
            (target(file, "temporary → CF") as Z80SymbolPsi).declaration()?.type)
        assertNull(targets(file, "if (temporary)", "temporary"))
    }

    fun testRelocatedAliasesKeepTheirDeclarationAndUpdateOnlyTheCurrentBlock() {
        val file = myFixture.addFileToProject("relocation.exx", """
            example(writing → C, count → B) {
                observe(writing, count)
                D ← writing
                E ← count
                if (writing${'$'}0) {
                    B ← count
                    observe(writing, count)
                }
                --count
                observe(writing, count)
                if (Z)
                    C ← writing
                observe(writing, count)
                do {} while (Z)
                C ← writing
                observe(writing, count)
            }
        """.trimIndent())

        val writing = target(file, "writing → C")
        val count = target(file, "count → B")
        val arrow = target(file, "D ← writing", "←")
        assertEquals(ExxTokens.RELOCATE_OPERATOR, arrow.node.elementType)
        assertNull(arrow.reference)
        assertEquals(listOf(writing), targets(file, "D ← writing", "writing"))
        assertEquals(listOf(writing), targets(file, "writing${'$'}0", "writing"))
        assertEquals(listOf(count), targets(file, "E ← count", "count"))
        assertEquals(listOf(count), targets(file, "--count", "count"))

        val uses = ReferencesSearch.search(count, LocalSearchScope(file)).findAll().map { it.element.textOffset }.toSet()
        val calls = Regex("observe\\(writing, count\\)").findAll(file.text).map { it.range.last - "count".length }.toSet()
        assertEquals(calls + listOf("E ← count", "B ← count", "--count").map { offset(file, it, "count") }, uses)
        assertEquals(listOf(listOf("C", "B"), listOf("D", "B"), listOf("D", "E"), listOf("D", "E"), listOf("C", "E")),
            ExxSymbols(file.text).calls().filter { it.name == "observe" }.map { call ->
                call.arguments.map { it.location?.register }
            })
    }

    fun testRelocationKeepsTheAliasTypeAndRequiresARegisterAliasOnTheRight() {
        val file = myFixture.addFileToProject("typed_relocation.exx", """
            const DEFAULT_COUNT = 1
            struct STATE { config: u8 }
            example(context: STATE → IX, slot: u8) frame(IX) {
                IY ← context
                A = context->config
                B ← DEFAULT_COUNT
                C ← slot
            }
        """.trimIndent())

        assertEquals(listOf(target(file, "context: STATE")), targets(file, "IY ← context", "context"))
        assertEquals(listOf(target(file, "config: u8")), targets(file, "context->config", "config"))
        assertNull(targets(file, "B ← DEFAULT_COUNT", "DEFAULT_COUNT"))
        assertNull(targets(file, "C ← slot", "slot"))
    }

    fun testStackBuffersResolveWithinTheirOwnBlocks() {
        val file = myFixture.addFileToProject("stack_buffers.exx", """
            const SAMPLE_BYTES = 4
            extern collect(buffer → IX, scratch → HL)
            extern A stack(encoded → A)
            extern fetch(value: u8 → stack[6])

            read() {
                stack(
                    (SAMPLE_BYTES + 1) << 1,
                    sample → IX
                ) {
                    stack(1, scratch → HL) {
                        collect(sample, scratch)
                    }
                    sample[0] = 2
                    A = *scratch
                }
                A = sample[1]
                if (Z) stack(2, sample → IY) { sample[0] = 3 }
                A = stack(A)
            }
        """.trimIndent())

        val sample = target(file, "sample → IX")
        val scratch = target(file, "scratch → HL) {", "scratch")
        val sibling = target(file, "sample → IY")
        val callSample = offset(file, "collect(sample, scratch)", "sample")
        val storeSample = offset(file, "sample[0] = 2", "sample")
        assertEquals(listOf(sample), targetsAt(file, callSample))
        assertEquals(listOf(scratch), targets(file, "collect(sample, scratch)", "scratch"))
        assertEquals(listOf(sibling), targets(file, "sample[0] = 3", "sample"))
        assertNull(targets(file, "A = sample[1]", "sample"))
        assertNull(targets(file, "A = *scratch", "scratch"))
        assertEquals(setOf(callSample, storeSample), ReferencesSearch.search(sample, LocalSearchScope(file))
            .findAll().map { it.element.textOffset }.toSet())

        assertEquals(listOf(target(file, "SAMPLE_BYTES = 4")), targets(file, "SAMPLE_BYTES + 1"))
        val block = target(file, "stack(\n", "stack")
        assertTrue(Z80SymbolResolver.isExxContextualKeyword(file, block.textOffset))
        assertNull(block.reference)
        assertNull(targetsAt(file, block.textOffset))
        assertEquals(listOf(target(file, "stack(encoded")), targets(file, "stack(A)"))
        assertEquals(ExxTokens.CONTEXTUAL_KEYWORD, target(file, "stack[6]").node.elementType)
    }

    fun testInvalidStackBufferBindingsDoNotHideAnExistingAlias() {
        val file = myFixture.addFileToProject("invalid_stack.exx", """
            example(parameter → IY) {
                stack(7, sample → IX) {
                    stack(1, sample → HL) { A = sample[0] }
                    stack(1, parameter → HL) { A = parameter[0] }
                }
                stack(7, invalid → BC) {}
            }
        """.trimIndent())

        assertNotNull(Z80SymbolResolver.exxBindingError(file, offset(file, "sample → HL", "sample")))
        assertNotNull(Z80SymbolResolver.exxBindingError(file, offset(file, "parameter → HL", "parameter")))
        assertEquals("A stack buffer requires HL, IX or IY",
            Z80SymbolResolver.exxBindingError(file, offset(file, "invalid → BC", "BC")))
        assertEquals(listOf(target(file, "sample → IX")), targets(file, "A = sample[0]", "sample"))
        assertEquals(listOf(target(file, "parameter → IY")), targets(file, "A = parameter[0]", "parameter"))
    }

    fun testInlineRegisterArgumentsAreGroupedByTheCalleeAbi() {
        val abi = myFixture.addFileToProject("display.abi", """
            struct SURFACE { page: u8 }
            struct OTHER { mode: u8 }
            extern set_display(mode → HL, pages → DE, windows → BC)
            extern write_pair(high → D, low → E)
            extern reversed(low → E, high → D)
            extern nonadjacent(high → D, mode → A, low → E)
            extern paint(pages → DE, surface: SURFACE → IY)
            type PAINTER(pages → DE, surface: SURFACE → IY)
        """.trimIndent())
        val file = myFixture.addFileToProject("display.exx", """
            use "display.abi"
            const PAGE = 5
            show(surface: OTHER → IY, pair → DE, painter: PAINTER → HL) {
                set_display(HL = 0, pair.lo = 0, pair.hi = PAGE + 1, B = 1, C = 0xff)
                set_display((HL = 0), DE, BC)
                write_pair(pair)
                write_pair(DE = 0x1234)
                reversed(DE)
                paint(E = 0, D = PAGE, surface)
                painter(D = 2, E = 1, surface)
                set_display(HL = 1, D = 9, D = 8, B = 2, C = 0)
                write_pair(D)
                nonadjacent(DE, A)
            }
        """.trimIndent())

        val firstCall = "set_display(HL = 0, pair.lo = 0, pair.hi = PAGE + 1, B = 1, C = 0xff)"
        val equals = target(file, "pair.hi = PAGE + 1", "=")
        assertEquals(ExxTokens.EQUALS, equals.node.elementType)
        val assignment = equals.node.treeParent
        assertEquals(ExxTokens.ASSIGNMENT, assignment.elementType)
        assertEquals(firstCall, assignment.treeParent.text)
        assertEquals(listOf(target(abi, "set_display(mode")), targets(file, firstCall, "set_display"))
        val pair = target(file, "pair → DE")
        assertEquals(listOf(pair), targets(file, "pair.hi = PAGE", "pair"))
        assertEquals(listOf(pair), targets(file, "write_pair(pair)", "pair"))
        assertEquals(listOf(target(file, "PAGE = 5")), targets(file, "PAGE + 1", "PAGE"))
        assertEquals(listOf(target(file, "painter: PAINTER")), targets(file, "painter(D = 2", "painter"))

        fun error(text: String, token: String = text) = Z80SymbolResolver.exxCallArgumentError(file, offset(file, text, token))
        for ((snippet, token) in listOf(firstCall to "set_display", "pair.hi = PAGE" to "pair",
            "B = 1, C =" to "B", "set_display((HL = 0), DE, BC)" to "set_display", "write_pair(pair)" to "pair",
            "write_pair(DE = 0x1234)" to "DE", "reversed(DE)" to "DE")) {
            assertNull(error(snippet, token))
        }
        for (snippet in listOf("paint(E = 0, D = PAGE, surface)", "painter(D = 2, E = 1, surface)")) {
            assertEquals("Argument requires layout SURFACE, got OTHER", error(snippet, "surface"))
        }
        assertEquals("Assignment to D requires an adjacent assignment to E for DE", error("D = 9", "D"))
        assertEquals("write_pair expects 2 arguments", error("write_pair(D)", "write_pair"))
        assertEquals("Argument expects D, got DE", error("nonadjacent(DE, A)", "DE"))
    }

    fun testKeepResolvesImportedGuardsAndKeepsHookAliasesSeparate() {
        val abi = myFixture.addFileToProject("map.abi", """
            extern (D, E) read_window(window → A)
            extern write_window(window → B, entry → DE)
            guard bs_window(const window) {
                save {
                    saved → DE
                    (D, E) = read_window(A = window)
                    push(saved)
                }
                restore {
                    saved → DE
                    pop(saved)
                    keep(AF) { write_window(B = window, DE) }
                }
            }
        """.trimIndent())
        myFixture.addFileToProject("display.abi", "use \"map.abi\"")
        val source = myFixture.addFileToProject("display.exx", """
            use "display.abi"
            const SCREEN_WINDOW = 3
            save() {}
            restore() {}
            demo(window → A, pair → HL) {
                keep(AF, pair, bs_window(1), (bs_window(SCREEN_WINDOW))) { save(); restore() }
                bs_window(8)
            }
        """.trimIndent())

        val guard = target(abi, "guard bs_window", "bs_window")
        assertEquals(ExxTokens.GUARD_DECLARATION, guard.node.treeParent.elementType)
        assertNull(PsiTreeUtil.findChildOfType(abi, PsiErrorElement::class.java))
        val calls = listOf("bs_window(1)", "bs_window(SCREEN_WINDOW)")
        for (call in calls) assertEquals(listOf(guard), targets(source, call, "bs_window"))
        assertNull(targets(source, "bs_window(8)", "bs_window"))
        assertEquals(calls.map { offset(source, it, "bs_window") }.toSet(),
            ReferencesSearch.search(guard, LocalSearchScope(source)).findAll().map { it.element.textOffset }.toSet())
        assertEquals(listOf(target(source, "SCREEN_WINDOW = 3")), targets(source, "bs_window(SCREEN_WINDOW)", "SCREEN_WINDOW"))
        assertEquals(listOf(target(source, "pair → HL")), targets(source, "AF, pair", "pair"))

        val parameter = target(abi, "const window", "window")
        for (argument in listOf("A = window", "B = window")) {
            assertEquals(listOf(parameter), targets(abi, argument, "window"))
        }
        val saveAlias = target(abi, "saved → DE")
        val restoreAlias = abi.findElementAt(abi.text.lastIndexOf("saved → DE"))!!
        assertEquals(listOf(saveAlias), targets(abi, "push(saved)", "saved"))
        assertEquals(listOf(restoreAlias), targets(abi, "pop(saved)", "saved"))
        assertNull(Z80SymbolResolver.exxBindingError(abi, restoreAlias.textOffset))

        for (keyword in listOf("guard", "save", "restore")) {
            assertTrue(Z80SymbolResolver.isExxContextualKeyword(abi, offset(abi, keyword, keyword)))
        }
        for (name in listOf("save", "restore")) {
            assertFalse(Z80SymbolResolver.isExxContextualKeyword(source, offset(source, "$name() {}", name)))
        }
    }

    fun testGuardStackBufferIsVisibleInBothHooksOnly() {
        val abi = myFixture.addFileToProject("map.abi", """
            const MAP_CTX_SIZE = 8
            extern map_save(window → B, buffer → IX)
            extern map_restore(buffer → IX)
            guard map_window(const window)
                stack(MAP_CTX_SIZE + window, snapshot → IX) {
                save { map_save(B = window, snapshot) }
                restore { keep(AF) { map_restore(snapshot) } }
            }
        """.trimIndent())
        val source = myFixture.addFileToProject("demo.exx", """
            use "map.abi"
            demo() {
                keep(map_window(1)) { A = snapshot[0] }
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(abi, PsiErrorElement::class.java))
        val keyword = target(abi, "stack(MAP_CTX_SIZE", "stack")
        assertTrue(Z80SymbolResolver.isExxContextualKeyword(abi, keyword.textOffset))
        assertNull(keyword.reference)
        assertEquals(listOf(target(abi, "MAP_CTX_SIZE = 8")), targets(abi, "MAP_CTX_SIZE + window", "MAP_CTX_SIZE"))
        assertEquals(listOf(target(abi, "const window", "window")), targets(abi, "MAP_CTX_SIZE + window", "window"))

        val snapshot = target(abi, "snapshot → IX")
        val hooks = listOf("map_save(B = window, snapshot)", "map_restore(snapshot)")
        for (hook in hooks) assertEquals(listOf(snapshot), targets(abi, hook, "snapshot"))
        assertEquals(hooks.map { offset(abi, it, "snapshot") }.toSet(),
            ReferencesSearch.search(snapshot, LocalSearchScope(abi)).findAll().map { it.element.textOffset }.toSet())
        assertEquals(listOf(target(abi, "guard map_window", "map_window")), targets(source, "map_window(1)", "map_window"))
        assertNull(targets(source, "snapshot[0]", "snapshot"))
    }

    fun testKeepGuardBufferAliasesUseScopedRegistersAndNavigateToDeclarations() {
        val abi = myFixture.addFileToProject("buffers.abi", """
            extern put(buffer → HL)
            extern read(buffer → IX)
            guard rom_bytes(const address, const size) stack(size, bytes → HL) {
                save {}
                restore {}
            }
        """.trimIndent())
        myFixture.addFileToProject("api.abi", "use \"buffers.abi\"")
        val file = myFixture.addFileToProject("demo.exx", """
            use "api.abi"
            const MESSAGE_LEN = 4
            extern data message
            guard map_window(const window) stack(4, snapshot → IX) {
                save {}
                restore {}
            }
            demo() {
                keep(AF, rom_bytes(&message, MESSAGE_LEN) → text,
                    map_window(1) → window_buffer) {
                    put(text)
                    read(window_buffer)
                    keep(rom_bytes(&message, 2) → inner) {
                        put(inner)
                        read(window_buffer) // nested
                    }
                    put(text) // after nested keep
                    put(inner) // outside nested keep
                    read(text) // wrong register
                }
                put(text) // outside outer keep
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val text = target(file, "→ text,", "text")
        val inner = target(file, "→ inner)", "inner")
        val window = target(file, "→ window_buffer)", "window_buffer")
        assertEquals(ExxTokens.GUARD_BUFFER_BINDING, text.node.treeParent.elementType)
        assertEquals(ExxTokens.ARROW, target(file, "→ text,", "→").node.elementType)
        assertEquals(Z80SymbolType.PARAMETER, Z80SymbolResolver.declarationAt(file, text.textOffset)?.type)
        assertNull(text.reference)

        val rom = target(abi, "guard rom_bytes", "rom_bytes")
        val romCalls = listOf("rom_bytes(&message, MESSAGE_LEN)", "rom_bytes(&message, 2)")
        for (call in romCalls) assertEquals(listOf(rom), targets(file, call, "rom_bytes"))
        assertEquals(romCalls.map { offset(file, it, "rom_bytes") }.toSet(),
            ReferencesSearch.search(rom, LocalSearchScope(file)).findAll().map { it.element.textOffset }.toSet())
        assertEquals(listOf(target(file, "guard map_window", "map_window")),
            targets(file, "map_window(1)", "map_window"))
        assertEquals(listOf(target(file, "MESSAGE_LEN = 4", "MESSAGE_LEN")),
            targets(file, "rom_bytes(&message, MESSAGE_LEN)", "MESSAGE_LEN"))

        val textUses = listOf("put(text)\n", "put(text) // after nested keep", "read(text) // wrong register")
        for (use in textUses) assertEquals(listOf(text), targets(file, use, "text"))
        assertEquals(textUses.map { offset(file, it, "text") }.toSet(),
            ReferencesSearch.search(text, LocalSearchScope(file)).findAll().map { it.element.textOffset }.toSet())
        assertEquals(listOf(inner), targets(file, "put(inner)\n", "inner"))
        assertEquals(listOf(window), targets(file, "read(window_buffer) // nested", "window_buffer"))
        assertNull(targets(file, "put(inner) // outside nested keep", "inner"))
        assertNull(targets(file, "put(text) // outside outer keep", "text"))
        assertNull(Z80SymbolResolver.exxCallArgumentError(file, offset(file, "put(text)\n", "text")))
        assertNull(Z80SymbolResolver.exxCallArgumentError(file, offset(file, "read(window_buffer)", "window_buffer")))
        assertEquals("Argument expects IX, got HL",
            Z80SymbolResolver.exxCallArgumentError(file, offset(file, "read(text) // wrong register", "text")))
    }

    fun testKeepGuardBufferBindingRequiresACall() {
        val file = myFixture.addFileToProject("invalid.exx", "demo() { keep(HL → text) { put(text) } }")
        assertEquals("A keep buffer binding requires a guard call",
            PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)?.errorDescription)
        assertNull(Z80SymbolResolver.declarationAt(file, offset(file, "→ text", "text")))
    }

    fun testTryChecksGuaranteedOutputsAndAllowsOnlyCarryToBeOmitted() {
        val abi = myFixture.addFileToProject("calls.abi", """
            extern (A, CF, DE) write(limit → DE = 0)
            extern (CF, A) clear()
            extern (CF, A?) maybe_value()
            extern (CF?, A) maybe_carry()
            type (CF, A) CALLBACK()
        """.trimIndent())
        val file = myFixture.addFileToProject("try.exx", """
            use "calls.abi"
            run(limit → DE, callback: CALLBACK → HL) {
                try(CF, A) write()
                (A, DE) = try(CF, A) write(limit)
                (A, CF, DE) = try(CF) write(limit)
                A = try(CF) callback()
                try(CF, A) maybe_value()
                try(CF, A) maybe_carry()
                A = try(CF, A) write() // missing DE
                try(CF, DE) {
                    A = clear() // outer contract
                    try(CF) {
                        A = clear() // inner contract
                        A = maybe_carry()
                    }
                    A = clear() // after inner block
                    (CF, A) = clear()
                }
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val keyword = target(file, "try(CF, A) write()", "try")
        assertEquals(ExxTokens.KEYWORD, keyword.node.elementType)
        assertEquals(ExxTokens.TRY_CONTRACT, keyword.node.treeParent.elementType)
        assertEquals(ExxTokens.TRY_CALL, keyword.node.treeParent.treeParent.elementType)
        assertEquals(listOf(target(abi, "write(limit")), targets(file, "try(CF, A) write()", "write"))
        assertEquals(listOf(target(file, "limit → DE")), targets(file, "write(limit)", "limit"))
        assertEquals(listOf(target(file, "callback: CALLBACK")), targets(file, "try(CF) callback()", "callback"))

        fun error(text: String, name: String) = Z80SymbolResolver.exxCallArgumentError(file, offset(file, text, name))
        assertNull(error("try(CF, A) write()", "write"))
        assertNull(error("(A, DE) = try(CF, A) write(limit)", "write"))
        assertNull(error("(A, CF, DE) = try(CF) write(limit)", "write"))
        assertNull(error("A = try(CF) callback()", "callback"))
        assertEquals("maybe_value does not guarantee try results: A", error("try(CF, A) maybe_value()", "maybe_value"))
        assertEquals("maybe_carry does not guarantee try results: CF", error("try(CF, A) maybe_carry()", "maybe_carry"))
        assertEquals("write returns (A, CF, DE); capture the declared locations",
            error("write() // missing DE", "write"))
        for (snippet in listOf("clear() // outer contract", "clear() // after inner block")) {
            assertEquals("clear returns (CF, A); capture the declared locations", error(snippet, "clear"))
        }
        assertEquals("maybe_carry returns (CF, A); capture the declared locations",
            error("A = maybe_carry()", "maybe_carry"))
        assertNull(error("clear() // inner contract", "clear"))
        assertNull(error("(CF, A) = clear()", "clear"))
    }

    fun testTryElseHandlersUseTheEnclosingContract() {
        myFixture.addFileToProject("calls.abi", "extern (CF, A) clear()")
        val file = myFixture.addFileToProject("checked_calls.exx", """
            use "calls.abi"
            run() {
                try(CF, A) clear() else return u16(A)
                A = try(CF) clear() else { return u16(A) }
                try(CF, DE) {
                    try(CF, A) {
                        if (Z) A = clear() // within inner try
                    } else {
                        A = clear() // block handler
                    }
                    try(CF, A) clear() else A = clear() // call handler
                    A = try(CF) clear() else A = clear() // capture handler
                } else {}
                return 0
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val single = target(file, "else return u16(A)").node.treeParent
        val captured = target(file, "else { return u16(A)").node.treeParent
        assertEquals(ExxTokens.ELSE_CLAUSE, single.elementType)
        assertEquals(ExxTokens.TRY_CALL, single.treeParent.elementType)
        assertEquals(ExxTokens.ELSE_CLAUSE, captured.elementType)
        assertEquals(ExxTokens.ASSIGNMENT, captured.treeParent.treeParent.elementType)
        val handler = target(file, "} else {}", "else").node.treeParent
        assertEquals(ExxTokens.TRY_BLOCK, handler.treeParent.elementType)

        fun error(text: String) = Z80SymbolResolver.exxCallArgumentError(file, offset(file, text, "clear"))
        assertNull(error("clear() // within inner try"))
        for (comment in listOf("block handler", "call handler", "capture handler")) {
            assertEquals("clear returns (CF, A); capture the declared locations", error("clear() // $comment"))
        }
    }

    fun testElseBindsToTheNearestTryOrIf() {
        val file = myFixture.addFileToProject("nested_handlers.exx", """
            run() {
                if (Z)
                    try(CF) clear()
                    else if (CF) clear()
                    else clear() // inner if
                else clear() // outer if
            }
        """.trimIndent())

        assertNull(PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java))
        val tryHandler = target(file, "else if (CF)", "else").node.treeParent
        val innerIf = target(file, "else clear() // inner if", "else").node.treeParent.treeParent
        val outerIf = target(file, "else clear() // outer if", "else").node.treeParent.treeParent
        assertEquals(ExxTokens.TRY_CALL, tryHandler.treeParent.elementType)
        assertEquals(ExxTokens.IF_STATEMENT, innerIf.elementType)
        assertEquals(ExxTokens.IF_STATEMENT, outerIf.elementType)
        assertSame(tryHandler, innerIf.treeParent)
        assertSame(outerIf, tryHandler.treeParent.treeParent)
    }

    fun testTryRequiresCarryAsTheFirstResult() {
        val file = myFixture.addFileToProject("try_missing_carry.exx", "run() { try(A, CF) clear() }")
        assertEquals("Try requires CF as its first contract result",
            PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)?.errorDescription)
    }

    fun testClobbersAnyIsContextualToProcedureContracts() {
        val abi = myFixture.addFileToProject("effects.abi", """
            extern BC read() clobbers(any)
            type BC READER() clobbers(any)
            extern mixed() clobbers(any, AF)
        """.trimIndent())
        val file = myFixture.addFileToProject("effects.exx", """
            use "effects.abi"
            BC demo_main() clobbers(any) { return read() }
            framed(value: u8) frame(IX) clobbers(any) {}
            inline_call(any → IX) clobbers(IX) {
                asm() clobbers(any) { ld ix,1 }
            }
        """.trimIndent())

        for ((source, contract) in listOf(abi to "read() clobbers(any)", abi to "READER() clobbers(any)",
            file to "demo_main() clobbers(any)")) {
            val keyword = target(source, contract, "any")
            assertTrue(Z80SymbolResolver.isExxContextualKeyword(source, keyword.textOffset))
            assertNull(keyword.reference)
            assertNull(Z80SymbolResolver.exxBindingError(source, keyword.textOffset))
        }
        assertEquals(listOf(target(abi, "read() clobbers(any)")), targets(file, "return read()", "read"))
        assertEquals("'any' must stand alone in clobbers(any)",
            Z80SymbolResolver.exxBindingError(abi, offset(abi, "mixed() clobbers(any, AF)", "any")))
        assertEquals("Frame register IX must be preserved by the procedure ABI",
            Z80SymbolResolver.exxBindingError(file, offset(file, "frame(IX) clobbers(any)", "any")))
        assertFalse(Z80SymbolResolver.isExxContextualKeyword(file, offset(file, "asm() clobbers(any)", "any")))
        assertEquals(listOf(target(file, "any → IX")), targets(file, "asm() clobbers(any)", "any"))
    }

    fun testRegisterDefaultsAreInheritedAndAppliedAfterPairGrouping() {
        val abi = myFixture.addFileToProject("write.abi", """
            const LIMIT_BASE = 78
            extern write(port → BC, limit → DE = LIMIT_BASE + 2)
            extern draw(high → D, low → E, mode → A = 0)
        """.trimIndent())
        val file = myFixture.addFileToProject("write.exx", """
            use "write.abi"
            write(port → BC, limit → DE) {}
            demo() {
                write(BC)
                write(B = 3, C = 4)
                write(BC, DE = 80)
                draw(DE)
                write()
                write(BC, DE, A)
                write(B = 9)
            }
        """.trimIndent())

        val equals = target(abi, "limit → DE = LIMIT_BASE + 2", "=")
        assertEquals(ExxTokens.ASSIGNMENT, equals.node.treeParent.elementType)
        assertEquals(listOf(target(abi, "LIMIT_BASE = 78")), targets(abi, "LIMIT_BASE + 2", "LIMIT_BASE"))
        assertEquals(listOf(target(file, "write(port")), targets(file, "write(BC)", "write"))

        fun error(text: String, token: String) = Z80SymbolResolver.exxCallArgumentError(file, offset(file, text, token))
        for (call in listOf("write(BC)", "write(B = 3, C = 4)", "write(BC, DE = 80)", "draw(DE)")) {
            assertNull(error(call, call.substringBefore('(')))
        }
        assertEquals("write: missing required argument port", error("write()", "write"))
        assertEquals("write expects at most 2 arguments", error("write(BC, DE, A)", "write"))
        assertEquals("Assignment to B requires an adjacent assignment to C for BC", error("write(B = 9)", "B"))
    }

    fun testRegisterDefaultsRequireTrailingUntypedRegisters() {
        val file = myFixture.addFileToProject("limits.exx", """
            const BASE = 40
            struct HEADER { byte: u8 }
            same(BASE → E = 3, limit -> HL = (BASE << 1)) {}
            extern bad_order(limit → DE = 1, buffer → HL)
            extern bad_stack(value: u16 → stack[2] = 0)
            extern bad_type(pointer: HEADER → IX = 0)
            extern bad_flag(carry → CF = 0)
            type HANDLER(limit → BC = 0)
            demo() { same() }
        """.trimIndent())

        assertEquals(ExxTokens.ASSIGNMENT, target(file, "limit -> HL =", "=").node.treeParent.elementType)
        assertEquals(listOf(target(file, "BASE = 40")), targets(file, "BASE << 1", "BASE"))
        assertNull(Z80SymbolResolver.exxCallArgumentError(file, offset(file, "same()", "same")))
        assertEquals("Required parameter buffer follows a default parameter",
            Z80SymbolResolver.exxBindingError(file, offset(file, "buffer → HL", "buffer")))
        for ((snippet, name) in listOf("value: u16" to "value", "pointer: HEADER" to "pointer", "carry → CF" to "carry")) {
            assertEquals("Parameter defaults require an untyped data register",
                Z80SymbolResolver.exxBindingError(file, offset(file, snippet, name)))
        }
        assertEquals("Procedure types cannot declare parameter defaults",
            Z80SymbolResolver.exxBindingError(file, offset(file, "HANDLER(limit → BC", "limit")))
    }

    fun testTypedRegisterAliasesUseTheirOwnLayoutAndScope() {
        val abi = myFixture.addFileToProject("video.abi", """
            layout VIDEO.SURFACE: 1 { map_id: u8 }
            struct VID_CTX { config: u8 }
            extern inspect(value: VIDEO.SURFACE → IY)
        """.trimIndent())
        val source = myFixture.addFileToProject("video.exx", """
            use "video.abi"
            read_video(context: VID_CTX → IY) {
                keep(IY) {
                    A = surface->map_id
                    surface: VIDEO.SURFACE → IY
                    if (Z) {
                        B = surface->map_id
                    }
                    inspect(surface)
                    inspect(context)
                    inspect((context = IY))
                    context: VIDEO.SURFACE → IY
                }
                A = context->config
                B = surface->map_id
                other: VIDEO.SURFACE → IY
                B = other->map_id
                invalid: VIDEO.SURFACE → HL
            }
        """.trimIndent())

        val declaration = "surface: VIDEO.SURFACE → IY"
        val type = target(abi, "layout VIDEO.SURFACE", "SURFACE")
        val field = target(abi, "map_id: u8")
        assertTrue(Z80SymbolResolver.isExxTypeName(source, offset(source, declaration, "VIDEO")))
        assertEquals(listOf(type), targets(source, declaration, "SURFACE"))
        assertEquals(listOf(target(source, declaration, "surface")), targets(source, "inspect(surface)", "surface"))
        assertEquals(listOf(field), targets(source, "B = surface->map_id", "map_id"))
        assertEquals(listOf(field), targets(source, "other->map_id", "map_id"))
        assertEquals(listOf(target(abi, "config: u8")), targets(source, "context->config", "config"))
        assertNull(targets(source, "A = surface->map_id", "map_id"))
        assertNull(targetsAt(source, source.text.lastIndexOf("surface->map_id") + "surface->".length))

        assertNull(Z80SymbolResolver.exxCallArgumentError(source, offset(source, "inspect(surface)", "surface")))
        for (call in listOf("inspect(context)", "inspect((context = IY))")) {
            assertEquals("Argument requires layout VIDEO.SURFACE, got VID_CTX",
                Z80SymbolResolver.exxCallArgumentError(source, offset(source, call, "context")))
        }
        assertNotNull(Z80SymbolResolver.exxBindingError(source, offset(source, "context: VIDEO.SURFACE → IY", "context")))
        assertNotNull(Z80SymbolResolver.exxBindingError(source, offset(source, "invalid: VIDEO.SURFACE → HL", "HL")))
    }

    fun testLabelsBeforeUntypedAliasesRemainSeparateStatements() {
        val source = myFixture.addFileToProject("labels.exx", """
            demo() {
                entry:
                first → IX
                same_line:; second → IY
                IX = first
                IY = second
                if (Z) goto entry
                goto same_line
            }
        """.trimIndent())

        assertEquals(listOf(target(source, "entry:")), targets(source, "goto entry", "entry"))
        assertEquals(listOf(target(source, "same_line:")), targets(source, "goto same_line", "same_line"))
        assertEquals(listOf(target(source, "first →")), targets(source, "IX = first", "first"))
        assertEquals(listOf(target(source, "second →")), targets(source, "IY = second", "second"))
    }

    fun testOptionalProcedureResultsPreserveNavigation() {
        val abi = myFixture.addFileToProject("video.abi", """
            extern (CF, Z?, A?) video_window_matches(window → B, page → E)
            extern HL'? read_saved()
        """.trimIndent())
        val source = myFixture.addFileToProject("main.exx", """
            use "video.abi"
            A? read_status() { return }
            (CF, Z?, A?) matches(window → B, page → E) {
                (CF, Z, A) = video_window_matches(window, page)
                return
            }
            caller() {
                read_status()
            }
        """.trimIndent())

        for (file in listOf(abi, source)) {
            for (offset in file.text.indices.filter { file.text[it] == '?' }) {
                val marker = file.findElementAt(offset)!!
                assertEquals(ExxTokens.QUESTION_MARK, marker.node.elementType)
                assertEquals("?", marker.text)
                assertNull(marker.reference)
                assertTrue(Z80SymbolResolver.isExxOptionalResultMarker(file, offset))
                assertTrue(file.findElementAt(offset - 1)?.node?.elementType in
                    setOf(ExxTokens.REGISTER, ExxTokens.FLAG))
            }
        }
        assertEquals(listOf(target(abi, "video_window_matches(window")), targets(source, "video_window_matches(window"))
        assertEquals(listOf(target(source, "read_status() {")), targetsAt(source, source.text.lastIndexOf("read_status()")))
    }

    fun testQuestionMarksOutsideProcedureResultsAreInvalid() {
        val file = myFixture.addFileToProject("invalid.exx", """
            extern probe(value → A?) clobbers(B?)
            caller() {
                alias → A?
                asm() → A? { nop }
                (CF, Z?, A) = probe()
            }
        """.trimIndent())
        for (offset in file.text.indices.filter { file.text[it] == '?' }) {
            assertEquals(ExxTokens.QUESTION_MARK, file.findElementAt(offset)?.node?.elementType)
            assertFalse(Z80SymbolResolver.isExxOptionalResultMarker(file, offset))
        }
    }

    fun testShadowPairsAreRegisterTokensInAbiAndExpressions() {
        val file = myFixture.addFileToProject("shadow.exx", """
            extern HL' read_single(bank → AF') clobbers(BC')
            extern (DE', HL') read(bank → AF') clobbers(BC')
            const HL_ALT = 1

            (DE', HL') probe(bank → AF') clobbers(BC') {
                shadow → AF'
                return read(AF')
            }

            AF' save(value → AF) clobbers(AF) {
                asm(value) → AF' clobbers(AF) { ex af,af' }
            }

            AF restore(value → AF') clobbers(AF') {
                asm(AF') → AF clobbers(AF') { ex af,af' }
            }

            A mask() { return HL_ALT }
        """.trimIndent())

        for (pair in Regex("""(?:AF|BC|DE|HL)'""").findAll(file.text)) {
            val token = file.findElementAt(pair.range.last)!!
            assertEquals(pair.value, token.text)
            assertEquals(ExxTokens.REGISTER, token.node.elementType)
            assertNull(token.reference)
        }
        assertEquals(Z80Tokens.REGISTER, target(file, "ex af,af'", "af'").node.elementType)
        assertTrue(Z80SymbolResolver.isExxExternal(file, file.text.indexOf("read_single(")))
        for (name in listOf("probe", "save", "restore")) {
            assertNotNull((target(file, "$name(") as Z80SymbolPsi).declaration())
        }
        assertNotNull((target(file, "shadow →") as Z80SymbolPsi).declaration())
        assertEquals(ExxTokens.NAME, target(file, "HL_ALT =").node.elementType)
        assertEquals(listOf(target(file, "HL_ALT =")), targets(file, "return HL_ALT", "HL_ALT"))
    }

    fun testApostropheIsInvalidOutsideShadowPairTokens() {
        val file = myFixture.addFileToProject("invalid.exx", "label' IX' HL'foo af' AF '")
        for (offset in file.text.indices.filter { file.text[it] == '\'' }) {
            assertEquals(TokenType.BAD_CHARACTER, file.findElementAt(offset)?.node?.elementType)
        }
    }

    fun testAbiImportsStackFieldsAndOutgoingLiterals() {
        val layouts = myFixture.addFileToProject("abi/types/layouts.abi", """
            struct POINT { lo: u8 }
            struct SURFACE { position: POINT, page0: u8 }
            const { MASK = 0x80, BIT = 7 }
            layout { RAW: 2 { lo: u8 }, OTHER: 4 }
            field { OTHER { byte0: u8 }; OTHER.word: u16 }
        """.trimIndent())
        val abi = myFixture.addFileToProject("abi/video.abi", """
            use "types/layouts.abi"
            extern A draw(surface: SURFACE, offset: u16 → stack[6])
            extern missing()
        """.trimIndent())
        myFixture.addFileToProject("unrelated/layouts.abi", "struct SURFACE { page0: u16 }")
        val implementation = myFixture.addFileToProject("draw.asm", """
            PUBLIC draw
            draw:
                ret
        """.trimIndent())
        val source = myFixture.addFileToProject("app/main.exx", """
            use { "../abi/video.abi"; "../abi/types/layouts.abi" }
            origin 0x8000

            A read(surface: SURFACE, offset: u16 → stack[6]) frame(IX) clobbers(F) {
                A = surface.position.lo
                return
            }

            A read_ptr(ptr: SURFACE → IX) {
                A = ptr->position.lo
            }

            A call_draw() clobbers(HL, F) {
                head → HL
                head = *(&draw)
                asm(head.hi) → head.lo { ld l,h }
                do {
                    if (CF) break
                    A = MASK
                } while (CF)
                missing()
                return draw(SURFACE {
                    position: POINT { lo: head.lo },
                    page0: (A = BIT)
                }, HL)
            }

            use() {
                return
            }
        """.trimIndent())

        val lo = target(layouts, "lo: u8")
        val head = target(source, "head →")
        val draw = target(implementation, "draw:")
        assertEquals(listOf(abi), targets(source, "../abi/video.abi"))
        assertEquals(listOf(layouts), targets(abi, "types/layouts.abi"))
        assertEquals(listOf(target(layouts, "SURFACE {")), targets(source, "SURFACE, offset"))
        assertEquals(listOf(target(source, "surface: SURFACE")), targets(source, "surface.position.lo", "surface"))
        assertEquals(listOf(lo), targets(source, "surface.position.lo", "lo"))
        assertEquals(listOf(lo), targets(source, "ptr->position.lo", "lo"))
        assertEquals(listOf(lo), targets(source, "lo: head.lo"))
        assertEquals(listOf(head), targets(source, "head.hi", "hi"))
        assertEquals(listOf(head), targets(source, "head.lo {", "lo"))
        assertEquals(listOf(draw), targets(source, "draw(SURFACE"))
        assertEquals(listOf(draw), targets(source, "&draw", "draw"))
        assertEquals(listOf(draw), targets(abi, "draw(surface"))
        assertEquals(listOf(target(abi, "missing()")), targets(source, "missing()"))
        assertEquals(listOf(target(layouts, "MASK =")), targets(source, "MASK"))
        assertNotNull((target(source, "use()") as? Z80SymbolPsi)?.declaration())
        assertTrue(ReferencesSearch.search(abi).findAll().any { it.element.containingFile == source })
        assertTrue(ReferencesSearch.search(target(abi, "draw(surface")).findAll().any {
            it.element == target(source, "draw(SURFACE")
        })
        assertTrue(ReferencesSearch.search(lo).findAll().any { it.element == target(source, "lo: head.lo") })
        val symbols = ExxSymbols(layouts.text)
        assertEquals("u8", symbols.memberType(layouts.text.indexOf("lo: u8", layouts.text.indexOf("RAW:"))))
        assertEquals("u16", symbols.memberType(layouts.text.indexOf("word: u16")))
    }

    fun testAbiCyclesAreDetectedWithoutHidingDeclarations() {
        val first = myFixture.addFileToProject("first.abi", "use \"nested/second.abi\"")
        val second = myFixture.addFileToProject("nested/second.abi", """
            use "../first.abi"
            const MASK = 1
        """.trimIndent())
        val source = myFixture.addFileToProject("read.exx", """
            use "first.abi"
            A read() { return MASK }
        """.trimIndent())

        assertTrue(Z80SymbolResolver.isCyclicAbiUse(first, "nested/second.abi"))
        assertTrue(Z80SymbolResolver.isCyclicAbiUse(second, "../first.abi"))
        assertFalse(Z80SymbolResolver.isCyclicAbiUse(source, "first.abi"))
        assertEquals(listOf(target(second, "MASK =")), targets(source, "MASK"))
    }

    fun testGeneratedAsmResolvesProcedureLocalLabelsAndLayoutFields() {
        val exx = myFixture.addFileToProject("flow.exx", """
            flow_one() {
                first:
                goto first
            }
            flow_two() {
                second:
                goto second
            }
        """.trimIndent())
        val abi = myFixture.addFileToProject("layout.abi", "struct CELL { ch: u8 }\nstruct PACK { cell: CELL }")
        val sjasmplus = myFixture.addFileToProject("flow.asm", """
            ; Generated by EXX.
                STRUCT @CELL
            ch BYTE
                ENDS
                STRUCT @PACK
            cell @CELL
                ENDS
            flow_one:
            .exx__1:
                jr .exx__1
            flow_two:
            .exx__1:
                jr .exx__1
                ld a,CELL.ch
                ld a,PACK.cell.ch
        """.trimIndent())
        val z80asm = myFixture.addFileToProject("flow_z80asm.asm", """
            ; Generated by EXX.
                SECTION code_clib
                DEFVARS 0 {
                    CELL_ch DS.B 1
                }
                DEFC PACK_cell_ch = 0
            flow_one:
            @exx__1:
                jr @exx__1
            flow_two:
            @exx__1:
                jr @exx__1
                ld a,CELL_ch
                ld a,PACK_cell_ch
            exx__flow_one_1:
                jr exx__flow_one_1
        """.trimIndent())
        val ch = target(abi, "ch: u8")
        for ((file, label) in listOf(sjasmplus to ".exx__1", z80asm to "@exx__1")) {
            assertEquals(listOf(target(exx, "first:")), targets(file, "jr $label", label))
            val last = file.text.lastIndexOf("jr $label") + 3
            assertEquals(listOf(target(exx, "second:")), targetsAt(file, last))
        }
        assertEquals(listOf(target(exx, "first:")), targets(z80asm, "jr exx__flow_one_1", "exx__flow_one_1"))
        assertEquals(listOf(ch), targets(sjasmplus, "CELL.ch"))
        assertEquals(listOf(ch), targets(sjasmplus, "PACK.cell.ch"))
        assertEquals(listOf(ch), targets(z80asm, "ld a,CELL_ch", "CELL_ch"))
        assertEquals(listOf(ch), targets(z80asm, "ld a,PACK_cell_ch", "PACK_cell_ch"))
        assertTrue(ReferencesSearch.search(ch).findAll().any {
            it.element == target(z80asm, "ld a,PACK_cell_ch", "PACK_cell_ch")
        })
    }

    fun testPrefixedSignaturesNavigateAcrossLanguages() {
        val exx = myFixture.addFileToProject("read_byte.exx", """
            extern (CF, BC) next_row(cursor → BC) clobbers(A, F)

            A read_byte(page → E) clobbers(F) {
                return page
            }

            (CF, BC) advance(cursor → BC) clobbers(A, F) {
                return next_row(cursor)
            }
        """.trimIndent())
        val asm = myFixture.addFileToProject("video.asm", """
            public next_row
            extern read_byte
            next_row:
                call read_byte
                ret
        """.trimIndent())
        val handler = Z80GotoDeclarationHandler()
        val readByte = exx.findElementAt(exx.text.indexOf("read_byte("))!!
        val nextRow = asm.findElementAt(asm.text.indexOf("next_row:"))!!
        val page = exx.findElementAt(exx.text.indexOf("page →"))!!
        val cursor = exx.findElementAt(exx.text.lastIndexOf("cursor →"))!!
        val asmCall = asm.text.lastIndexOf("read_byte")
        val exxCall = exx.text.lastIndexOf("next_row")
        val parameterUse = exx.text.lastIndexOf("page")

        fun targets(file: PsiFile, offset: Int) =
            handler.getGotoDeclarationTargets(file.findElementAt(offset), offset, null)?.toList()

        assertEquals(listOf(readByte), targets(asm, asmCall))
        assertEquals(listOf(nextRow), targets(exx, exxCall))
        assertEquals(listOf(page), targets(exx, parameterUse))
        assertEquals(listOf(cursor), targets(exx, exx.text.lastIndexOf("cursor")))
        assertTrue(ReferencesSearch.search(readByte).findAll().any {
            it.element.containingFile == asm && it.element.textOffset == asmCall
        })
        assertTrue(ReferencesSearch.search(nextRow).findAll().any {
            it.element.containingFile == exx && it.element.textOffset == exxCall
        })
    }

    fun testRemovedSuffixDoesNotAffectOtherArrows() {
        val text = """
            extern previous() → (CF, BC)
            previous_local() → A { return 0 }
            extern A current()
            extern data buffer: u8

            copy(value → E) {
                alias → E
                asm(alias) → A { ld a, e }
                return
            }
        """.trimIndent()
        val symbols = ExxSymbols(text)

        assertFalse(symbols.imports("previous"))
        assertFalse(symbols.isProcedure("previous_local"))
        assertTrue(symbols.imports("current"))
        assertTrue(symbols.imports("buffer"))
        assertTrue(symbols.isProcedure("copy"))
        assertNotNull(symbols.declarationAt(text.indexOf("value →")))
        assertNotNull(symbols.declarationAt(text.indexOf("alias →")))
    }

    fun testUpdateOperatorsPreserveOperandReferences() {
        val file = myFixture.addFileToProject("advance.exx", """
            (CF, BC) advance(cursor → BC, columns → E) clobbers(A, F) {
                (column, row) → (C, B)
                if ((A = ++column) < columns) return (CF, cursor)
                if ((A = column++) < columns) return (CF, cursor)
                --row
                A--
                return (CF, cursor)
            }
        """.trimIndent())
        val text = file.text
        val column = file.findElementAt(text.indexOf("(column,") + 1)!!
        val row = file.findElementAt(text.indexOf(", row)") + 2)!!
        val prefix = text.indexOf("++column")
        val postfix = text.indexOf("column++")
        val prefixDecrement = text.indexOf("--row")
        val register = text.indexOf("A--")

        for (offset in listOf(prefix, postfix + "column".length, prefixDecrement, register + 1)) {
            val operator = file.findElementAt(offset)!!
            assertEquals(ExxTokens.UPDATE_OPERATOR, operator.node.elementType)
            assertEquals(2, operator.textLength)
        }
        assertEquals(column, file.findReferenceAt(prefix + 2)?.resolve())
        assertEquals(column, file.findReferenceAt(postfix)?.resolve())
        assertEquals(row, file.findReferenceAt(prefixDecrement + 2)?.resolve())
        assertEquals(ExxTokens.REGISTER, file.findElementAt(register)?.node?.elementType)
        assertEquals(setOf(prefix + 2, postfix),
            ReferencesSearch.search(column, LocalSearchScope(file)).findAll().map { it.element.textOffset }.toSet())
    }

    private fun offset(file: PsiFile, text: String, name: String): Int {
        val start = file.text.indexOf(text)
        check(start >= 0) { "No '$text' in ${file.name}" }
        return start + text.lastIndexOf(name)
    }

    private fun target(file: PsiFile, text: String, name: String = text) =
        file.findElementAt(offset(file, text, name))!!

    private fun targets(file: PsiFile, text: String, name: String = text) =
        targetsAt(file, offset(file, text, name))

    private fun targetsAt(file: PsiFile, offset: Int) =
        Z80GotoDeclarationHandler().getGotoDeclarationTargets(file.findElementAt(offset), offset, null)?.toList()
}
