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

    private var bufferSequence: CharSequence = ""
    private var pos = 0
    private var buffer = StringBuilder()
    private var tokenType: IElementType? = null
    private var state = 0
    private var bufferStart = 0
    private var bufferEnd = 0
    private var tokenStart = 0

    override fun start(sequence: CharSequence, start: Int, end: Int, initialState: Int) {
        this.bufferSequence = sequence
        this.pos = start
        this.state = initialState
        this.bufferStart = start
        this.bufferEnd = Math.min(end, sequence.length)
        this.buffer.clear()
        this.tokenType = null
        this.tokenStart = start
        advance()
    }

    override fun getState(): Int = state

    override fun getCurrentPosition(): LexerPosition = Z80LexerPosition(tokenStart, state)

    override fun restore(position: LexerPosition) {
        start(bufferSequence, position.offset, bufferEnd, position.state)
    }

    override fun getBufferSequence(): CharSequence = bufferSequence

    override fun getBufferEnd(): Int = bufferEnd

    override fun getTokenType(): IElementType? = tokenType

    override fun getTokenStart(): Int = tokenStart

    override fun getTokenEnd(): Int = if (pos > bufferEnd) bufferEnd else pos

    override fun getTokenText(): String = buffer.toString()

    override fun advance() {
        buffer.clear()
        if (pos >= bufferEnd) {
            tokenType = null
            return
        }

        tokenStart = pos

        // Whitespace (must produce tokens, not skip - IntelliJ lexers must cover entire range)
        if (bufferSequence[pos].isWhitespace() && bufferSequence[pos] != '\n' && bufferSequence[pos] != '\r') {
            while (pos < bufferEnd && bufferSequence[pos].isWhitespace() && bufferSequence[pos] != '\n' && bufferSequence[pos] != '\r') {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.WHITESPACE
            return
        }

        // Newlines
        if (bufferSequence[pos] == '\n' || bufferSequence[pos] == '\r') {
            if (bufferSequence[pos] == '\r' && pos + 1 < bufferEnd && bufferSequence[pos + 1] == '\n') {
                buffer.append(bufferSequence[pos++])
                buffer.append(bufferSequence[pos++])
            } else {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NEWLINE
            return
        }

        // Line comment
        if (bufferSequence[pos] == ';' ||
            (bufferSequence[pos] == '/' && pos + 1 < bufferEnd && bufferSequence[pos + 1] == '/')) {
            while (pos < bufferEnd && bufferSequence[pos] != '\n' && bufferSequence[pos] != '\r') {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.COMMENT
            return
        }

        // Block comment
        if (pos + 1 < bufferEnd && bufferSequence[pos] == '/' && bufferSequence[pos + 1] == '*') {
            buffer.append(bufferSequence[pos++])
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd) {
                if (pos + 1 < bufferEnd && bufferSequence[pos] == '*' && bufferSequence[pos + 1] == '/') {
                    buffer.append(bufferSequence[pos++])
                    buffer.append(bufferSequence[pos++])
                    break
                }
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.BLOCK_COMMENT
            return
        }

        // String
        if (bufferSequence[pos] == '"') {
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && bufferSequence[pos] != '"') {
                if (bufferSequence[pos] == '\\' && pos + 1 < bufferEnd) {
                    buffer.append(bufferSequence[pos++])
                    buffer.append(bufferSequence[pos++])
                } else {
                    buffer.append(bufferSequence[pos++])
                }
            }
            if (pos < bufferEnd) buffer.append(bufferSequence[pos++])
            tokenType = Z80Tokens.STRING
            return
        }

        // Character
        if (bufferSequence[pos] == '\'') {
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && bufferSequence[pos] != '\'') {
                if (bufferSequence[pos] == '\\' && pos + 1 < bufferEnd) {
                    buffer.append(bufferSequence[pos++])
                    buffer.append(bufferSequence[pos++])
                } else {
                    buffer.append(bufferSequence[pos++])
                }
            }
            if (pos < bufferEnd) buffer.append(bufferSequence[pos++])
            tokenType = Z80Tokens.CHARACTER
            return
        }

        // Hex number: $1234
        if (bufferSequence[pos] == '$' && pos + 1 < bufferEnd && isHexDigit(bufferSequence[pos + 1])) {
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && isHexDigit(bufferSequence[pos])) {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Hex number: 0x1234
        if (bufferSequence[pos] == '0' && pos + 1 < bufferEnd && (bufferSequence[pos + 1] == 'x' || bufferSequence[pos + 1] == 'X')) {
            buffer.append(bufferSequence[pos++])
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && isHexDigit(bufferSequence[pos])) {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Binary number: %1010 or 0b1010
        if (bufferSequence[pos] == '%' && pos + 1 < bufferEnd && (bufferSequence[pos + 1] == '0' || bufferSequence[pos + 1] == '1')) {
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && (bufferSequence[pos] == '0' || bufferSequence[pos] == '1')) {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }
        if (bufferSequence[pos] == '0' && pos + 1 < bufferEnd && (bufferSequence[pos + 1] == 'b' || bufferSequence[pos + 1] == 'B')) {
            buffer.append(bufferSequence[pos++])
            buffer.append(bufferSequence[pos++])
            while (pos < bufferEnd && (bufferSequence[pos] == '0' || bufferSequence[pos] == '1')) {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // Decimal number or hex number ending with h (e.g. 0FFh, 100h)
        if (bufferSequence[pos].isDigit()) {
            while (pos < bufferEnd && isHexDigit(bufferSequence[pos])) {
                buffer.append(bufferSequence[pos++])
            }
            if (pos < bufferEnd && (bufferSequence[pos] == 'h' || bufferSequence[pos] == 'H')) {
                buffer.append(bufferSequence[pos++])
            }
            tokenType = Z80Tokens.NUMBER
            return
        }

        // A qualified SjASMPlus symbol must remain one token for editor navigation.
        val prefix = bufferSequence[pos]
        val labelOverride = prefix == '!' && (pos == 0 || bufferSequence[pos - 1] in "\r\n")
        val prefixedIdentifier = (prefix in ".@" || labelOverride) && pos + 1 < bufferEnd &&
            isIdentifierCharacter(bufferSequence[pos + 1])
        if (prefix.isLetter() || prefix == '_' || prefixedIdentifier) {
            if (prefixedIdentifier) {
                buffer.append(bufferSequence[pos++])
            }
            while (pos < bufferEnd && (isIdentifierCharacter(bufferSequence[pos]) ||
                    (bufferSequence[pos] == '.' && pos + 1 < bufferEnd &&
                        isIdentifierCharacter(bufferSequence[pos + 1])))) {
                buffer.append(bufferSequence[pos++])
            }
            if (pos < bufferEnd && bufferSequence[pos] == '\'') {
                val candidate = (buffer.toString() + "'").uppercase()
                if (Z80_REGISTERS.contains(candidate)) {
                    buffer.append(bufferSequence[pos++])
                }
            }
            val word = buffer.toString()
            // Check for label (followed by colon, e.g. `start:`, `.local:`, `_loop:`)
            if (pos < bufferEnd && bufferSequence[pos] == ':') {
                buffer.append(bufferSequence[pos++])
                tokenType = Z80Tokens.LABEL
                return
            }

            val withoutDot = word.removePrefix(".")
            val lowerWithoutDot = withoutDot.lowercase()

            // Check for Z80 directive (with or without leading dot, e.g. `org`, `.org`, `db`, `.db`)
            if (Z80_DIRECTIVES.contains(lowerWithoutDot)) {
                tokenType = Z80Tokens.DIRECTIVE
                return
            }

            // If it started with a dot but is not a directive, it is a local label reference / identifier (e.g. `jp .local`)
            if (word.startsWith(".")) {
                tokenType = Z80Tokens.IDENTIFIER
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

            tokenType = Z80Tokens.IDENTIFIER
            return
        }

        // Operators and delimiters
        when (bufferSequence[pos]) {
            '+', '-', '*', '/', '=', '<', '>', '!', '~', '^', '&', '|', '#', '.' -> {
                buffer.append(bufferSequence[pos++])
                tokenType = Z80Tokens.OPERATOR
            }
            ',', '(', ')', '[', ']', '{', '}', ':' -> {
                buffer.append(bufferSequence[pos++])
                tokenType = Z80Tokens.DELIMITER
            }
            else -> {
                buffer.append(bufferSequence[pos++])
                tokenType = Z80Tokens.ERROR
            }
        }
    }

    private fun isHexDigit(c: Char): Boolean = c.isDigit() || c in 'a'..'f' || c in 'A'..'F'

    private fun isIdentifierCharacter(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '?'

    companion object {
        private val Z80_INSTRUCTIONS = setOf(
            "LD", "ADD", "ADC", "SUB", "SBC", "AND", "XOR", "OR", "CP",
            "INC", "DEC", "DAA", "CPL", "SCF", "CCF",
            "RLCA", "RRCA", "RLA", "RRA", "RL", "RR", "RLC", "RRC", "SLA", "SRA", "SRL",
            "JP", "JR", "CALL", "RET", "RST",
            "PUSH", "POP", "EX", "EXX", "NOP", "HALT", "STOP", "DI", "EI", "IM",
            "IN", "OUT", "CB", "DJNZ", "NEG", "RETI", "RETN", "RLD", "RRD",
            "LDI", "LDIR", "LDD", "LDDR", "CPI", "CPIR", "CPD", "CPDR",
            "INI", "INIR", "IND", "INDR", "OUTI", "OTIR", "OUTD", "OTDR",
            "SLL", "SL1", "BIT", "SET", "RES"
        )

        private val Z80_REGISTERS = setOf(
            "A", "B", "C", "D", "E", "H", "L", "F",
            "AF", "BC", "DE", "HL", "SP", "PC", "I", "R", "IX", "IY",
            "IXH", "IXL", "IYH", "IYL", "XH", "XL", "YH", "YL",
            "AF'", "BC'", "DE'", "HL'", "A'", "F'", "B'", "C'", "D'", "E'", "H'", "L'"
        )

        private val Z80_DIRECTIVES = setOf(
            "org", "db", "dw", "ds", "defb", "defw", "defm", "defc", "defs", "defvars",
            "ds.b", "ds.w", "ds.p", "ds.q", "ds.l",
            "equ", "equs", "if", "ifdef", "ifndef", "elif", "elifdef", "elifndef", "else", "endif", "end",
            "macro", "endm", "include", "incbin", "assert", "fail",
            "module", "endmod", "endmodule", "struct", "ends",
            "block", "endblock", "repeat", "endrep", "while", "endwhile",
            "section", "endsect", "public", "global", "export", "import", "extern",
            "align", "space", "times", "readonly", "readwrite", "binary", "insert", "read", "set"
        )
    }
}
