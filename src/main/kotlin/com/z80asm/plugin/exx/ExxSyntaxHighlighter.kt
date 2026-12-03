package com.z80asm.plugin.exx

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors as Colors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.Z80SyntaxHighlighter

class ExxSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter = ExxSyntaxHighlighter
}

internal object ExxSyntaxHighlighter : SyntaxHighlighterBase() {
    override fun getHighlightingLexer() = ExxLexer()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> = when (tokenType) {
        ExxTokens.KEYWORD, ExxTokens.CONTEXTUAL_KEYWORD -> arrayOf(Colors.KEYWORD)
        ExxTokens.STRING -> arrayOf(Colors.STRING)
        ExxTokens.TYPE -> arrayOf(Colors.CLASS_NAME)
        ExxTokens.REGISTER, ExxTokens.FLAG -> arrayOf(Z80SyntaxHighlighter.REGISTER)
        ExxTokens.ARROW, ExxTokens.RELOCATE_OPERATOR, ExxTokens.UPDATE_OPERATOR,
        ExxTokens.ASTERISK, ExxTokens.MULTIPLY_ASSIGN, ExxTokens.EQUALS -> arrayOf(Colors.OPERATION_SIGN)
        ExxTokens.NUMBER -> arrayOf(Colors.NUMBER)
        ExxTokens.LINE_COMMENT -> arrayOf(Colors.LINE_COMMENT)
        ExxTokens.BLOCK_COMMENT -> arrayOf(Colors.BLOCK_COMMENT)
        ExxTokens.ASM_OPEN, ExxTokens.ASM_CLOSE -> arrayOf(Colors.BRACES)
        else -> Z80SyntaxHighlighter.getTokenHighlights(tokenType)
    }
}
