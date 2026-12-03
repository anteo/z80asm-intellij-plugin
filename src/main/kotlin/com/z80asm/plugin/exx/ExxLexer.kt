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
    private val trivia = TRIVIA.matcher("")
    private val assembly = Z80SimpleLexer()
    private var assemblyStarted = false

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        source = buffer
        matcher.reset(buffer)
        trivia.reset(buffer)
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
            matcher.start("string") >= 0 -> ExxTokens.STRING
            matcher.start("number") >= 0 -> ExxTokens.NUMBER
            matcher.start("shadowPair") >= 0 -> ExxTokens.REGISTER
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
                "←" -> ExxTokens.RELOCATE_OPERATOR
                "++", "--" -> ExxTokens.UPDATE_OPERATOR
                "*" -> ExxTokens.ASTERISK
                "*=" -> ExxTokens.MULTIPLY_ASSIGN
                "=" -> ExxTokens.EQUALS
                "?" -> ExxTokens.QUESTION_MARK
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
        in DECLARATION_WORDS, "use" -> {
            val next = followingCharacter()
            val declaration = when (name) {
                "use" -> next == '"' || next == '{'
                else -> next == '{' || next == '_' || next?.isLetter() == true
            }
            if (declaration) ExxTokens.CONTEXTUAL_KEYWORD else ExxTokens.NAME
        }
        "frame" -> if (previousCharacter() == ')' && followingCharacter() == '(') {
            ExxTokens.CONTEXTUAL_KEYWORD
        } else ExxTokens.NAME
        "stack" -> if (previousCharacter() in listOf('→', '>') && followingCharacter() == '[') {
            ExxTokens.CONTEXTUAL_KEYWORD
        } else ExxTokens.NAME
        in FLAGS -> ExxTokens.FLAG
        in REGISTERS -> ExxTokens.REGISTER
        "u8", "u16" -> ExxTokens.TYPE
        "bits" -> if (followingCharacter() == '[') ExxTokens.TYPE else ExxTokens.NAME
        else -> ExxTokens.NAME
    }

    private fun followingCharacter(): Char? {
        val offset = if (trivia.region(end, limit).lookingAt()) trivia.end() else end
        return if (offset < limit) source[offset] else null
    }

    private fun previousCharacter(): Char? {
        var offset = start - 1
        while (offset >= 0 && source[offset].isWhitespace()) offset--
        return source.getOrNull(offset)
    }

    private companion object {
        const val NORMAL = 0
        const val ASM_HEADER = 1
        const val ASM_BODY = 2
        val KEYWORDS = setOf("extern", "type", "clobbers", "via", "keep", "if", "else", "do",
            "while", "for", "repeat", "unroll", "break", "goto", "return", "try", "true", "false", "origin")
        val DECLARATION_WORDS = setOf("data", "field", "struct", "layout", "const")
        val FLAGS = setOf("CF", "Z", "S", "PV", "HF", "N")
        val REGISTERS = setOf("A", "F", "B", "C", "D", "E", "H", "L", "AF", "BC", "DE", "HL", "IX", "IY", "SP")

        val TRIVIA: Pattern = Pattern.compile("""(?:\s+|//[^\r\n]*|/\*[\s\S]*?\*/)*""")
        val TOKEN: Pattern = Pattern.compile(
            """(?<space>[ \t\u000b\f\r\n]+)|(?<line>//[^\r\n]*)|(?<block>/\*[\s\S]*?(?:\*/|\z))""" +
                """|(?<string>"(?:[^"\\\r\n]|\\["\\])*"?)""" +
                """|(?<shadowPair>(?:AF|BC|DE|HL)'(?![A-Za-z_0-9]))""" +
                """|(?<name>[A-Za-z_][A-Za-z_0-9]*)""" +
                """|(?<number>0[xX][0-9a-fA-F]+|0[bB][01]+|[0-9]+)""" +
                """|<<=|>>=|<<|>>|->|→|←|\+\+|--|\|\||&&|==|!=|<=|>=|[&|^+*\-]=|[(){}\[\]*:;,!?+\-.^<>=&|~$]"""
        )
    }
}
