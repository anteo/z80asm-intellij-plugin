package com.z80asm.plugin.psi

import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.PsiReference
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.SearchScope
import com.intellij.psi.tree.IElementType
import com.intellij.util.IncorrectOperationException
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.exx.ExxFileType
import com.z80asm.plugin.exx.ExxTokens
import com.z80asm.plugin.navigation.Z80SourceSymbol
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.navigation.sourceSymbolPresentation
import com.z80asm.plugin.reference.ExxAbiReference
import com.z80asm.plugin.reference.Z80SymbolReference

internal class Z80SymbolPsi(type: IElementType, text: CharSequence) :
    LeafPsiElement(type, text), PsiNameIdentifierOwner {

    fun declaration(): Z80SourceSymbol? {
        if (treeParent == null) return null
        return Z80SymbolResolver.declarationAt(containingFile, textOffset)
    }

    override fun getName(): String? = declaration()?.name?.substringAfterLast('.')?.trimStart('@', '!')

    override fun getPresentation(): ItemPresentation? =
        name?.let { sourceSymbolPresentation(containingFile, textOffset, it) }

    override fun getNameIdentifier(): PsiElement? = takeIf { declaration() != null }

    override fun setName(name: String): PsiElement =
        throw IncorrectOperationException("Renaming Z80 symbols is not supported")

    override fun getUseScope(): SearchScope =
        GlobalSearchScope.getScopeRestrictedByFileTypes(GlobalSearchScope.projectScope(project), Z80FileType, ExxFileType)

    override fun getReference(): PsiReference? {
        if (elementType == ExxTokens.STRING) {
            val path = Z80SymbolResolver.abiUsePath(containingFile, textOffset) ?: return null
            return ExxAbiReference(this, TextRange.from(1, textLength - 2), path)
        }
        if (elementType == ExxTokens.REGISTER || elementType == ExxTokens.FLAG || elementType == ExxTokens.TYPE) {
            if (!Z80SymbolResolver.isExxContextualReference(containingFile, textOffset)) return null
        } else if (elementType != Z80Tokens.IDENTIFIER && elementType != ExxTokens.NAME &&
            elementType != ExxTokens.CONTEXTUAL_KEYWORD) return null
        if (elementType == ExxTokens.NAME && textMatches("stack") &&
            Z80SymbolResolver.isExxStackBlockKeyword(containingFile, textOffset)) return null
        if (declaration() != null && !Z80SymbolResolver.isExxExternal(containingFile, textOffset)) return null
        return Z80SymbolReference(this, TextRange.from(0, textLength), text)
    }

    override fun getReferences(): Array<PsiReference> =
        reference?.let { arrayOf(it) } ?: PsiReference.EMPTY_ARRAY
}
