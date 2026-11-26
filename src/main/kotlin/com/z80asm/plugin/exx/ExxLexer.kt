package com.z80asm.plugin.exx

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.Z80SimpleLexer
import com.z80asm.plugin.psi.Z80Tokens
import java.util.regex.Pattern

class ExxLexer : LexerBase() {
    private lateinit var source: CharSequence
    private var limit = 0
    private var start = 0
    private var end = 0
    private var state = NORMAL
    private var nextState = NORMAL
    private var type: IElementType? = null
    private var matcher = TOKEN.matcher("")
    private val assembly = Z80SimpleLexer()
    private var assemblyStarted = false

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        source = buffer
        matcher.reset(buffer)
        limit = endOffset
        end = startOffset
        nextState = initialState
        assemblyStarted = false
        advance()
    }

    override fun getState() = state
    override fun getTokenType() = type
    override fun getTokenStart() = start
    override fun getTokenEnd() = end
    override fun getBufferSequence() = source
    override fun getBufferEnd() = limit

    override fun advance() {
        start = end
        state = nextState
        type = when {
            start >= limit -> null
            state >= ASM_BODY -> assemblyToken()
            else -> exxToken()
        }
    }

    private fun assemblyToken(): IElementType {
        if (!assemblyStarted) {
            assembly.start(source, start, limit, 0)
            assemblyStarted = true
        }
        val token = assembly.tokenType ?: TokenType.BAD_CHARACTER
        end = assembly.tokenEnd
        if (token == Z80Tokens.DELIMITER && end == start + 1) {
            when (source[start]) {
                '{' -> nextState++
                '}' -> if (state == ASM_BODY) {
                    nextState = NORMAL
                    assemblyStarted = false
                    return ExxTokens.ASM_CLOSE
                } else nextState--
            }
        }
        assembly.advance()
        return token
    }

    private fun exxToken(): IElementType {
        if (!matcher.region(start, limit).lookingAt()) {
            end = start + 1
            return TokenType.BAD_CHARACTER
        }
        end = matcher.end()
        return when {
            matcher.start("space") >= 0 -> TokenType.WHITE_SPACE
            matcher.start("line") >= 0 -> ExxTokens.LINE_COMMENT
            matcher.start("block") >= 0 -> ExxTokens.BLOCK_COMMENT
            matcher.start("number") >= 0 -> ExxTokens.NUMBER
            matcher.start("name") >= 0 -> nameType(matcher.group())
            else -> when (matcher.group()) {
                "{", "}", ";" -> when {
                    state == ASM_HEADER && source[start] == '{' -> {
                        nextState = ASM_BODY
                        ExxTokens.ASM_OPEN
                    }
                    else -> {
                        nextState = NORMAL
                        ExxTokens.PUNCTUATION
                    }
                }
                "→", "->" -> ExxTokens.ARROW
                "++", "--" -> ExxTokens.UPDATE_OPERATOR
                else -> ExxTokens.PUNCTUATION
            }
        }
    }

    private fun nameType(name: String): IElementType = when (name) {
        "asm" -> {
            nextState = ASM_HEADER
            ExxTokens.KEYWORD
        }
        in KEYWORDS -> ExxTokens.KEYWORD
        in FLAGS -> ExxTokens.FLAG
        in REGISTERS -> ExxTokens.REGISTER
        "u8", "u16" -> ExxTokens.TYPE
        else -> ExxTokens.NAME
    }

    private companion object {
        const val NORMAL = 0
        const val ASM_HEADER = 1
        const val ASM_BODY = 2
        val KEYWORDS = setOf("extern", "data", "field", "clobbers", "keep", "if", "else",
            "while", "repeat", "break", "goto", "return", "true", "false")
        val FLAGS = withAlternates("CF", "Z", "S", "PV", "HF", "N")
        val REGISTERS = withAlternates("A", "F", "B", "C", "D", "E", "H", "L", "AF", "BC", "DE", "HL") +
            setOf("IX", "IY", "SP")

        fun withAlternates(vararg names: String) = names.flatMap { listOf(it, "${it}_ALT") }.toSet()

        val TOKEN: Pattern = Pattern.compile(
            """(?<space>[ \t\u000b\f\r\n]+)|(?<line>//[^\r\n]*)|(?<block>/\*[\s\S]*?(?:\*/|\z))""" +
                """|(?<name>[A-Za-z_][A-Za-z_0-9]*(?:\.[A-Za-z_][A-Za-z_0-9]*)*)""" +
                """|(?<number>0[xX][0-9a-fA-F]+|0[bB][01]+|[0-9]+)""" +
                """|<<=|>>=|<<|>>|->|→|\+\+|--|\|\||&&|==|!=|<=|>=|[&|^+\-]=|[(){}\[\]*:;,!+\-.^<>=&|~$]"""
        )
    }
}
