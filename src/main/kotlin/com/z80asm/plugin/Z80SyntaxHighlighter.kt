package com.z80asm.plugin

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.psi.Z80Tokens
import org.jetbrains.annotations.NotNull

object Z80SyntaxHighlighter : SyntaxHighlighterBase() {

    // Token type to text attribute key mappings
    val INSTRUCTION: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_INSTRUCTION", DefaultLanguageHighlighterColors.KEYWORD
    )
    val REGISTER: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_REGISTER", DefaultLanguageHighlighterColors.INSTANCE_FIELD
    )
    val DIRECTIVE: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_DIRECTIVE", DefaultLanguageHighlighterColors.KEYWORD
    )
    val LABEL: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_LABEL", DefaultLanguageHighlighterColors.CONSTANT
    )
    val NUMBER: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_NUMBER", DefaultLanguageHighlighterColors.NUMBER
    )
    val STRING: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_STRING", DefaultLanguageHighlighterColors.STRING
    )
    val CHARACTER: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_CHARACTER", DefaultLanguageHighlighterColors.STRING
    )
    val COMMENT: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT
    )
    val BLOCK_COMMENT: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_BLOCK_COMMENT", DefaultLanguageHighlighterColors.BLOCK_COMMENT
    )
    val IDENTIFIER: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_IDENTIFIER", DefaultLanguageHighlighterColors.IDENTIFIER
    )
    val OPERATOR: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN
    )
    val DELIMITER: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_DELIMITER", DefaultLanguageHighlighterColors.IDENTIFIER
    )
    val ERROR: TextAttributesKey = TextAttributesKey.createTextAttributesKey(
        "Z80_ERROR", HighlighterColors.BAD_CHARACTER
    )

    private val EMPTY_KEYS = arrayOf<TextAttributesKey>()

    @NotNull
    override fun getHighlightingLexer(): Lexer = Z80SimpleLexer()

    @NotNull
    override fun getTokenHighlights(@NotNull tokenType: IElementType): Array<TextAttributesKey> {
        return when (tokenType) {
            Z80Tokens.INSTRUCTION -> arrayOf(INSTRUCTION)
            Z80Tokens.REGISTER -> arrayOf(REGISTER)
            Z80Tokens.DIRECTIVE -> arrayOf(DIRECTIVE)
            Z80Tokens.LABEL -> arrayOf(LABEL)
            Z80Tokens.NUMBER -> arrayOf(NUMBER)
            Z80Tokens.STRING -> arrayOf(STRING)
            Z80Tokens.CHARACTER -> arrayOf(CHARACTER)
            Z80Tokens.COMMENT -> arrayOf(COMMENT)
            Z80Tokens.BLOCK_COMMENT -> arrayOf(BLOCK_COMMENT)
            Z80Tokens.IDENTIFIER -> arrayOf(IDENTIFIER)
            Z80Tokens.OPERATOR -> arrayOf(OPERATOR)
            Z80Tokens.DELIMITER -> arrayOf(DELIMITER)
            Z80Tokens.ERROR, TokenType.BAD_CHARACTER -> arrayOf(ERROR)
            else -> EMPTY_KEYS
        }
    }
}
