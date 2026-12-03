package com.z80asm.plugin.exx

import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.Commenter
import com.intellij.lang.Language
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.ILeafElementType
import com.intellij.psi.tree.TokenSet
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.psi.Z80ElementImpl
import com.z80asm.plugin.psi.Z80SymbolPsi
import com.z80asm.plugin.psi.Z80Tokens

object ExxLanguage : Language("EXX")

object ExxFileType : LanguageFileType(ExxLanguage) {
    override fun getName() = "EXX File"
    override fun getDescription() = "EXX source or ABI declarations"
    override fun getDefaultExtension() = "exx"
    override fun getIcon() = Z80FileType.icon
}

internal object ExxTokens {
    private fun token(name: String) = IElementType(name, ExxLanguage)
    private fun referenceToken(name: String): IElementType = object : IElementType(name, ExxLanguage), ILeafElementType {
        override fun createLeafNode(leafText: CharSequence): ASTNode = Z80SymbolPsi(this, leafText)
    }
    val NAME = referenceToken("EXX_NAME")
    val CONTEXTUAL_KEYWORD = referenceToken("EXX_CONTEXTUAL_KEYWORD")
    val STRING = referenceToken("EXX_STRING")
    val KEYWORD = token("EXX_KEYWORD")
    val REGISTER = referenceToken("EXX_REGISTER")
    val FLAG = referenceToken("EXX_FLAG")
    val TYPE = referenceToken("EXX_TYPE")
    val NUMBER = token("EXX_NUMBER")
    val ARROW = token("EXX_ARROW")
    val RELOCATE_OPERATOR = token("EXX_RELOCATE_OPERATOR")
    val UPDATE_OPERATOR = token("EXX_UPDATE_OPERATOR")
    val ASTERISK = token("EXX_ASTERISK")
    val MULTIPLY_ASSIGN = token("EXX_MULTIPLY_ASSIGN")
    val EQUALS = token("EXX_EQUALS")
    val QUESTION_MARK = token("EXX_QUESTION_MARK")
    val PUNCTUATION = token("EXX_PUNCTUATION")
    val ASM_OPEN = token("EXX_ASM_OPEN")
    val ASM_CLOSE = token("EXX_ASM_CLOSE")
    val LINE_COMMENT = token("EXX_LINE_COMMENT")
    val BLOCK_COMMENT = token("EXX_BLOCK_COMMENT")
    val COMMENTS = TokenSet.create(LINE_COMMENT, BLOCK_COMMENT, Z80Tokens.COMMENT, Z80Tokens.BLOCK_COMMENT)
    val STRINGS = TokenSet.create(STRING, Z80Tokens.STRING, Z80Tokens.CHARACTER)
    val WHITESPACE = TokenSet.create(TokenType.WHITE_SPACE, Z80Tokens.WHITESPACE, Z80Tokens.NEWLINE)

    val BINARY_EXPRESSION = token("EXX_BINARY_EXPRESSION")
    val ASSIGNMENT = token("EXX_ASSIGNMENT")
    val PREFIX_EXPRESSION = token("EXX_PREFIX_EXPRESSION")
    val GROUPED_EXPRESSION = token("EXX_GROUPED_EXPRESSION")
    val FLAG_RESULT_BINDING = token("EXX_FLAG_RESULT_BINDING")
    val POSTFIX_EXPRESSION = token("EXX_POSTFIX_EXPRESSION")
    val VIA_CLAUSE = token("EXX_VIA_CLAUSE")
    val BIT_RANGE = token("EXX_BIT_RANGE")
    val UNROLL_STATEMENT = token("EXX_UNROLL_STATEMENT")
    val GUARD_DECLARATION = token("EXX_GUARD_DECLARATION")
    val GUARD_BUFFER_BINDING = token("EXX_GUARD_BUFFER_BINDING")
    val TRY_CONTRACT = token("EXX_TRY_CONTRACT")
    val TRY_CALL = token("EXX_TRY_CALL")
    val TRY_BLOCK = token("EXX_TRY_BLOCK")
    val TRY_BODY = token("EXX_TRY_BODY")
    val ELSE_CLAUSE = token("EXX_ELSE_CLAUSE")
    val IF_STATEMENT = token("EXX_IF_STATEMENT")
    val LOOP_STATEMENT = token("EXX_LOOP_STATEMENT")
}

class ExxParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?) = ExxLexer()
    override fun createParser(project: Project?): PsiParser = ExxParser()
    override fun getFileNodeType() = FILE
    override fun getCommentTokens() = ExxTokens.COMMENTS
    override fun getWhitespaceTokens() = ExxTokens.WHITESPACE
    override fun getStringLiteralElements() = ExxTokens.STRINGS
    override fun createFile(viewProvider: FileViewProvider) = object : PsiFileBase(viewProvider, ExxLanguage) {
        override fun getFileType() = ExxFileType
    }
    override fun createElement(node: ASTNode) = Z80ElementImpl(node)

    private companion object {
        val FILE = IFileElementType(ExxLanguage)
    }
}

class ExxCommenter : Commenter {
    override fun getLineCommentPrefix() = "//"
    override fun getBlockCommentPrefix() = "/*"
    override fun getBlockCommentSuffix() = "*/"
    override fun getCommentedBlockCommentPrefix(): String? = null
    override fun getCommentedBlockCommentSuffix(): String? = null
}
