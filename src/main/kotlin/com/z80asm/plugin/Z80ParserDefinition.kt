package com.z80asm.plugin

import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet
import com.z80asm.plugin.psi.Z80Tokens
import com.z80asm.plugin.psi.Z80FileImpl

object Z80ParserDefinition : ParserDefinition {

    private val FILE = IFileElementType(Z80Language)

    override fun createParser(project: Project): PsiParser = Z80Parser()

    override fun createLexer(project: Project?): Lexer = Z80SimpleLexer()

    override fun getFileNodeType(): IFileElementType = FILE

    override fun getCommentTokens(): TokenSet = TokenSet.create(Z80Tokens.COMMENT, Z80Tokens.BLOCK_COMMENT)

    override fun getStringLiteralElements(): TokenSet = TokenSet.create(Z80Tokens.STRING)

    override fun spaceExistenceTypeBetweenTokens(left: ASTNode, right: ASTNode): ParserDefinition.SpaceRequirements {
        return ParserDefinition.SpaceRequirements.MAY
    }

    override fun createFile(viewProvider: FileViewProvider): PsiFile = Z80FileImpl(viewProvider)

    override fun createElement(node: ASTNode): PsiElement {
        return com.z80asm.plugin.psi.Z80ElementImpl(node)
    }
}
