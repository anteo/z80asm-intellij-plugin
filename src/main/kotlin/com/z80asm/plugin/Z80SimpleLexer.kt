package com.z80asm.plugin

import com.intellij.lexer.Lexer
import com.intellij.lexer.LexerPosition
import com.intellij.openapi.diagnostic.Logger
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.psi.Z80Tokens

data class Z80LexerPosition(private val _offset: Int, private val _state: Int) : LexerPosition {
    override fun getOffset(): Int = _offset
    override fun getState(): Int = _state
}

class Z80SimpleLexer : Lexer() {

    private var text = ""
    private var pos = 0
    private var buffer = StringBuilder()
    private var tokenType: IElementType? = null
    private var state = 0
    private var bufferEnd = 0

    override fun start(sequence: CharSequence, start: Int, end: Int, initialState: Int) {
        this.text = sequence.toString()
        this.pos = start
        this.state = initialState
        this.bufferEnd = end
        this.buffer.clear()
        this.tokenType = null
    }

    override fun getState(): Int = state

    override fun getCurrentPosition(): LexerPosition = Z80LexerPosition(pos, state)

    override fun restore(position: LexerPosition) {
        this.pos = position.getOffset()
        this.state = position.getState()
    }

    override fun getBufferSequence(): CharSequence = text

    override fun getBufferEnd(): Int = bufferEnd

    override fun getTokenType(): IElementType? = tokenType

    override fun getTokenStart(): Int = if (buffer.length > 0) pos - buffer.length else pos

    override fun getTokenEnd(): Int = pos

    override fun getTokenText(): String = buffer.toString()

    override fun advance() {
        buffer.clear()
        if (pos >= text.length) {
            tokenType = null
            return
        }

        // Skip whitespace
        while (pos < text.length && text[pos].isWhitespace()) {
            pos++
        }
        if (pos >= text.length) {
            tokenType = null
            return
        }

        // Line comment
        if (text[pos] == ';') {
            while (pos < text.length && text[pos] != '\n' && text[pos] != '\r') {
                buffer.append(text[pos++])
            }
            tokenType = Z80Tokens.COMMENT
            return
        }

        // Block comment
        if (pos + 1 < text.length && text[pos] == '/' && text[pos + 1] == '*') {
            buffer.append(text[pos++])
            buffer.append(text[pos++])
            while (pos < text.length) {
                buffer.append(text[pos])
                if (pos + 1 < text.length && text[pos] == '*' && text[pos + 1] == '/') {
                    buffer.append(text[++pos])
                    break
                }
                pos++
            }
            tokenType = Z80Tokens.BLOCK_COMMENT
            return
        }

        // String
        if (text[pos] == '"') {
            buffer.append(text[pos++])
            while (pos < text.length && text[pos] != '"') {
                if (text[pos] == '\\' && pos + 1 < text.length) {
                    buffer.append(text[pos++])
                }
                buffer.append(text[pos++])
            }
            if (pos < text.length) buffer.append(text[pos++])
            tokenType = Z80Tokens.STRING
            return
        }

        // Character
        if (text[pos] == '\'') {
            buffer.append(text[pos++])
            while (pos < text.length && text[pos] != '\'') {
                if (text[pos] == '\\' && pos + 1 < text.length) {
                    buffer.append(text[pos++])
                }
                buffer.append(text[pos++])
            }
            if (pos < text.length) buffer.append(text[pos++])
            tokenType = Z80Tokens.CHARACTER
            return
        }

        // Hex number
        if (text[pos] == '$' && pos + 1 < text.length && isHexDigit(text[pos + 1])) {
            buffer.append(text[pos++])
            while (pos < text.length && isHexDigit(text[pos])) {
                buffer.append(text[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Binary number
        if (text[pos] == '%' && pos + 1 < text.length && (text[pos + 1] == '0' || text[pos + 1] == '1')) {
            buffer.append(text[pos++])
            while (pos < text.length && (text[pos] == '0' || text[pos] == '1')) {
                buffer.append(text[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Decimal number
        if (text[pos].isDigit()) {
            while (pos < text.length && text[pos].isDigit()) {
                buffer.append(text[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Identifier/keyword
        if (text[pos].isLetter() || text[pos] == '_') {
            while (pos < text.length && (text[pos].isLetterOrDigit() || text[pos] == '_')) {
                buffer.append(text[pos++])
            }
            val word = buffer.toString()
            // Check for label (followed by colon)
            if (pos < text.length && text[pos] == ':') {
                buffer.append(text[pos++])
                tokenType = Z80Tokens.LABEL
                return
            }
            // Check for directive (starts with .)
            if (word.startsWith(".")) {
                tokenType = Z80Tokens.DIRECTIVE
                return
            }
            // Check for Z80 instruction
            val upper = word.uppercase()
            if (Z80_INSTRUCTIONS.contains(upper)) {
                tokenType = Z80Tokens.INSTRUCTION
                return
            }
            // Check for Z80 register
            if (Z80_REGISTERS.contains(upper)) {
                tokenType = Z80Tokens.REGISTER
                return
            }
            // Check for Z80 directive
            if (Z80_DIRECTIVES.contains(word.lowercase())) {
                tokenType = Z80Tokens.DIRECTIVE
                return
            }
            tokenType = Z80Tokens.IDENTIFIER
            return
        }

        // Operators and delimiters
        when (text[pos]) {
            '+', '-', '*', '/', '=', '<', '>', '!', '~', '^', '&', '|', '#' -> {
                buffer.append(text[pos++])
                tokenType = Z80Tokens.OPERATOR
            }
            ',', '(', ')', '[', ']', '{', '}' -> {
                buffer.append(text[pos++])
                tokenType = Z80Tokens.DELIMITER
            }
            else -> {
                buffer.append(text[pos++])
                tokenType = Z80Tokens.ERROR
            }
        }
    }

    private fun isHexDigit(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

    companion object {
        private val Z80_INSTRUCTIONS = setOf(
            "LD", "ADD", "ADC", "SUB", "SBC", "AND", "XOR", "OR", "CP",
            "INC", "DEC", "DAA", "CPL", "SCF", "CCF",
            "RLCA", "RRCA", "RLA", "RRA", "RL", "RR", "RLC", "RRC", "SLA", "SRA", "SRL",
            "JP", "JR", "CALL", "RET", "RST",
            "PUSH", "POP", "EX", "NOP", "HALT", "STOP", "DI", "EI", "IM",
            "IN", "OUT", "CB"
        )

        private val Z80_REGISTERS = setOf(
            "A", "B", "C", "D", "E", "H", "L",
            "AF", "BC", "DE", "HL", "SP", "PC", "I", "R", "IX", "IY"
        )

        private val Z80_DIRECTIVES = setOf(
            "org", "db", "dw", "ds", "defb", "defw", "defm", "defc",
            "equ", "equs", "if", "else", "endif", "end",
            "macro", "endm", "include", "assert"
        )
    }
}
