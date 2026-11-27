package com.z80asm.plugin.navigation

import com.intellij.codeInsight.TargetElementEvaluatorEx2
import com.intellij.lang.cacheBuilder.DefaultWordsScanner
import com.intellij.lang.findUsages.FindUsagesProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.TokenSet
import com.z80asm.plugin.Z80SimpleLexer
import com.z80asm.plugin.exx.ExxLexer
import com.z80asm.plugin.exx.ExxTokens
import com.z80asm.plugin.psi.Z80SymbolPsi
import com.z80asm.plugin.psi.Z80Tokens

open class Z80FindUsagesProvider : FindUsagesProvider {
    override fun getWordsScanner(): DefaultWordsScanner = object : DefaultWordsScanner(
        Z80SimpleLexer(),
        TokenSet.create(Z80Tokens.IDENTIFIER, Z80Tokens.LABEL, Z80Tokens.REGISTER,
            Z80Tokens.INSTRUCTION, Z80Tokens.DIRECTIVE),
        TokenSet.create(Z80Tokens.COMMENT, Z80Tokens.BLOCK_COMMENT),
        TokenSet.create(Z80Tokens.STRING, Z80Tokens.CHARACTER)
    ) {
        override fun getVersion(): Int = 1
    }

    override fun canFindUsagesFor(psiElement: PsiElement): Boolean =
        (psiElement as? Z80SymbolPsi)?.declaration() != null

    override fun getHelpId(psiElement: PsiElement): String? = null

    override fun getType(element: PsiElement): String =
        (element as? Z80SymbolPsi)?.declaration()?.type?.name?.lowercase() ?: "symbol"

    override fun getDescriptiveName(element: PsiElement): String =
        (element as? Z80SymbolPsi)?.declaration()?.name ?: element.text

    override fun getNodeText(element: PsiElement, useFullName: Boolean): String =
        if (useFullName) getDescriptiveName(element) else (element as? Z80SymbolPsi)?.name ?: element.text
}

class ExxFindUsagesProvider : Z80FindUsagesProvider() {
    override fun getWordsScanner() = object : DefaultWordsScanner(
        ExxLexer(),
        TokenSet.create(ExxTokens.NAME, ExxTokens.CONTEXTUAL_KEYWORD, ExxTokens.REGISTER, ExxTokens.FLAG,
            ExxTokens.TYPE, Z80Tokens.IDENTIFIER, Z80Tokens.LABEL,
            Z80Tokens.REGISTER, Z80Tokens.INSTRUCTION, Z80Tokens.DIRECTIVE),
        ExxTokens.COMMENTS,
        ExxTokens.STRINGS
    ) {
        override fun getVersion(): Int = 2
    }
}

class Z80TargetElementEvaluator : TargetElementEvaluatorEx2() {
    override fun isAcceptableNamedParent(element: PsiElement): Boolean =
        (element as? Z80SymbolPsi)?.declaration() != null
}
