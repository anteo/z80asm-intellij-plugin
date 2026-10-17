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
    fun testDotDirective() {
        val text = ".org $8000"
        val tokens = lex(text).filter { it.first != Z80Tokens.WHITESPACE.toString() }
        assertEquals(Z80Tokens.DIRECTIVE.toString(), tokens[0].first)
        assertEquals(".org", tokens[0].second)
        assertEquals(Z80Tokens.NUMBER.toString(), tokens[1].first)
        assertEquals("$8000", tokens[1].second)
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
