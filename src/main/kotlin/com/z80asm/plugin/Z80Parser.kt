package com.z80asm.plugin

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.psi.tree.IElementType
import com.intellij.psi.TokenType

class Z80Parser : PsiParser {

    override fun parse(tokenType: IElementType, builder: PsiBuilder): ASTNode {
        parseFile(builder, tokenType)
        return builder.treeBuilt
    }

    private fun parseFile(builder: PsiBuilder, rootType: IElementType) {
        val mark = builder.mark()
        while (!builder.eof()) {
            if (builder.tokenType == TokenType.WHITE_SPACE) {
                builder.advanceLexer()
            } else {
                builder.advanceLexer()
            }
        }
        mark.done(rootType)
    }
}
