package com.z80asm.plugin

import com.z80asm.plugin.psi.Z80Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Z80SimpleLexerTest {

    private fun lex(text: String): List<Pair<String, String>> {
        val lexer = Z80SimpleLexer()
        lexer.start(text, 0, text.length, 0)
        val tokens = mutableListOf<Pair<String, String>>()
        var lastEnd = 0
        while (lexer.tokenType != null) {
            val tokenStart = lexer.tokenStart
            val tokenEnd = lexer.tokenEnd
            val tokenType = lexer.tokenType!!
            val tokenText = text.substring(tokenStart, tokenEnd)

            assertEquals("Tokens must be contiguous: gap or overlap at $tokenStart", lastEnd, tokenStart)
            assertEquals("Token text matching slice", tokenText, lexer.tokenText)
            tokens.add(Pair(tokenType.toString(), tokenText))
            lastEnd = tokenEnd
            lexer.advance()
        }
        assertEquals("Lexer must consume full input length", text.length, lastEnd)
        return tokens
    }

    @Test
    fun testLexerStartPositionsOnFirstToken() {
        val lexer = Z80SimpleLexer()
        lexer.start("ld a, b", 0, 7, 0)
        assertNotNull(lexer.tokenType)
        assertEquals(Z80Tokens.INSTRUCTION, lexer.tokenType)
        assertEquals(0, lexer.tokenStart)
        assertEquals(2, lexer.tokenEnd)
        assertEquals("ld", lexer.tokenText)
    }

    @Test
    fun testLexerEmptyString() {
        val lexer = Z80SimpleLexer()
        lexer.start("", 0, 0, 0)
        assertNull(lexer.tokenType)
    }

    @Test
    fun testDemoTextLexing() {
        val demoText = Z80ColorSettingsPage.getDemoText()
        val tokens = lex(demoText)
        assert(tokens.isNotEmpty())
    }

    @Test
    fun testBlockCommentSpansCorrectly() {
        val text = "/* hello */ ld a, 1"
        val tokens = lex(text)
        assertEquals(Z80Tokens.BLOCK_COMMENT.toString(), tokens[0].first)
        assertEquals("/* hello */", tokens[0].second)
        assertEquals(Z80Tokens.WHITESPACE.toString(), tokens[1].first)
        assertEquals(" ", tokens[1].second)
        assertEquals(Z80Tokens.INSTRUCTION.toString(), tokens[2].first)
        assertEquals("ld", tokens[2].second)
    }

    @Test
    fun testNumberFormats() {
        val text = "$1234 0xFF %1010 0b1010 42 0FFh"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(6, tokens.size)
        tokens.forEach { (type, _) ->
            assertEquals(Z80Tokens.NUMBER.toString(), type)
        }
    }

    @Test
    fun testZeroXHexFormats() {
        val text = "0x1234 0X1234 0xff 0x0 0xABCDEF"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(5, tokens.size)
        tokens.forEach { (type, text) ->
            assertEquals(Z80Tokens.NUMBER.toString(), type)
            assertTrue(text.startsWith("0x") || text.startsWith("0X"))
        }
    }

    @Test
    fun testZeroXHexAtEndOfInput() {
        val text = "ld a, 0x1234"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "ld"), tokens[0])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "a"), tokens[1])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[2])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "0x1234"), tokens[3])
    }

    private fun assertTrue(condition: Boolean) {
        if (!condition) throw AssertionError("Expected true")
    }

    @Test
    fun testDotDirective() {
        val text = ".org $8000"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(Z80Tokens.DIRECTIVE.toString(), tokens[0].first)
        assertEquals(".org", tokens[0].second)
        assertEquals(Z80Tokens.NUMBER.toString(), tokens[1].first)
        assertEquals("$8000", tokens[1].second)
    }

    @Test
    fun testExAfAfPrime() {
        val text = "EX AF, AF'"
        val tokens = lex(text)
        assertEquals(6, tokens.size)
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "EX"), tokens[0])
        assertEquals(Pair(Z80Tokens.WHITESPACE.toString(), " "), tokens[1])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "AF"), tokens[2])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[3])
        assertEquals(Pair(Z80Tokens.WHITESPACE.toString(), " "), tokens[4])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "AF'"), tokens[5])
    }

    @Test
    fun testExAfAfPrimeVariations() {
        val tokens1 = lex("ex af, af'")
        assertEquals(6, tokens1.size)
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "ex"), tokens1[0])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "af'"), tokens1[5])

        val tokens2 = lex("EX AF,AF'")
        assertEquals(5, tokens2.size)
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "EX"), tokens2[0])
        assertEquals(Pair(Z80Tokens.WHITESPACE.toString(), " "), tokens2[1])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "AF"), tokens2[2])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens2[3])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "AF'"), tokens2[4])

        val tokens3 = lex("exx")
        assertEquals(1, tokens3.size)
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "exx"), tokens3[0])
    }

    @Test
    fun testCharacterAndStringLiteralsPreserved() {
        val text = "ld a, 'c'"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(4, tokens.size)
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "ld"), tokens[0])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "a"), tokens[1])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[2])
        assertEquals(Pair(Z80Tokens.CHARACTER.toString(), "'c'"), tokens[3])

        val stringText = "db 'hello'"
        val strTokens = lex(stringText).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(2, strTokens.size)
        assertEquals(Pair(Z80Tokens.DIRECTIVE.toString(), "db"), strTokens[0])
        assertEquals(Pair(Z80Tokens.CHARACTER.toString(), "'hello'"), strTokens[1])
    }

    @Test
    fun testLocalLabels() {
        val text = ".local: ld a, 1\n.loop:\n dec a\n jr nz, .loop\n jp .local"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() && it.first != Z80Tokens.NEWLINE.toString() }

        assertEquals(Pair(Z80Tokens.LABEL.toString(), ".local:"), tokens[0])
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "ld"), tokens[1])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "a"), tokens[2])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[3])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "1"), tokens[4])

        assertEquals(Pair(Z80Tokens.LABEL.toString(), ".loop:"), tokens[5])
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "dec"), tokens[6])
        assertEquals(Pair(Z80Tokens.REGISTER.toString(), "a"), tokens[7])

        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "jr"), tokens[8])
        assertEquals(Pair(Z80Tokens.IDENTIFIER.toString(), "nz"), tokens[9])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[10])
        assertEquals(Pair(Z80Tokens.IDENTIFIER.toString(), ".loop"), tokens[11])

        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "jp"), tokens[12])
        assertEquals(Pair(Z80Tokens.IDENTIFIER.toString(), ".local"), tokens[13])
    }

    @Test
    fun testNumericAndUnderscoreLocalLabels() {
        val text = ".1: ._sub:"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(Pair(Z80Tokens.LABEL.toString(), ".1:"), tokens[0])
        assertEquals(Pair(Z80Tokens.LABEL.toString(), "._sub:"), tokens[1])
    }

    @Test
    fun testStandardAndDotDirectives() {
        val text = "org $8000\n.org $8000\n.db 1, 2\ndb 1, 2"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() && it.first != Z80Tokens.NEWLINE.toString() }
        assertEquals(Pair(Z80Tokens.DIRECTIVE.toString(), "org"), tokens[0])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "$8000"), tokens[1])
        assertEquals(Pair(Z80Tokens.DIRECTIVE.toString(), ".org"), tokens[2])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "$8000"), tokens[3])
        assertEquals(Pair(Z80Tokens.DIRECTIVE.toString(), ".db"), tokens[4])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "1"), tokens[5])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ","), tokens[6])
        assertEquals(Pair(Z80Tokens.NUMBER.toString(), "2"), tokens[7])
        assertEquals(Pair(Z80Tokens.DIRECTIVE.toString(), "db"), tokens[8])
    }

    @Test
    fun testNoBadCharacterOnColonOrDot() {
        val text = ".local: nop : nop"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(Pair(Z80Tokens.LABEL.toString(), ".local:"), tokens[0])
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "nop"), tokens[1])
        assertEquals(Pair(Z80Tokens.DELIMITER.toString(), ":"), tokens[2])
        assertEquals(Pair(Z80Tokens.INSTRUCTION.toString(), "nop"), tokens[3])
    }

    @Test
    fun testRestorePosition() {
        val text = "ld a, b"
        val lexer = Z80SimpleLexer()
        lexer.start(text, 0, text.length, 0)
        val pos = lexer.currentPosition
        lexer.advance()
        lexer.advance()
        lexer.restore(pos)
        assertEquals(Z80Tokens.INSTRUCTION, lexer.tokenType)
        assertEquals(0, lexer.tokenStart)
        assertEquals(2, lexer.tokenEnd)
        assertEquals("ld", lexer.tokenText)
    }
}
