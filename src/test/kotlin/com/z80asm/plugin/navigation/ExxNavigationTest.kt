package com.z80asm.plugin.navigation

import com.intellij.psi.PsiFile
import com.intellij.psi.search.LocalSearchScope
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.z80asm.plugin.exx.ExxSymbols
import com.z80asm.plugin.exx.ExxTokens

class ExxNavigationTest : BasePlatformTestCase() {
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
}
