package com.z80asm.plugin.reference

import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReferenceBase
import com.z80asm.plugin.navigation.Z80SymbolResolver

class Z80SymbolReference(
    element: PsiElement,
    textRange: TextRange,
    val symbolName: String
) : PsiReferenceBase<PsiElement>(element, textRange) {

    private fun definitions(): List<PsiElement> =
        Z80SymbolResolver.findDefinitions(element.project, element.containingFile, symbolName, element.textOffset)

    override fun resolve(): PsiElement? = definitions().firstOrNull()

    override fun isReferenceTo(target: PsiElement): Boolean =
        Z80SymbolResolver.refersToExxExternal(element, symbolName, target) ||
            definitions().any {
                it.isEquivalentTo(target) || it.containingFile == target.containingFile && it.textOffset == target.textOffset
            }

    override fun getVariants(): Array<Any> {
        val file = element.containingFile ?: return emptyArray()
        val defs = Z80SymbolResolver.getAllDefinitionsInFile(file)
        return defs.map { it.name }.distinct().toTypedArray()
    }
}

internal class ExxAbiReference(element: PsiElement, range: TextRange, private val path: String) :
    PsiReferenceBase<PsiElement>(element, range) {
    override fun resolve(): PsiElement? = Z80SymbolResolver.findAbiFile(element.containingFile, path)
}

class Z80FileReference(
    element: PsiElement,
    textRange: TextRange,
    val pathString: String
) : PsiReferenceBase<PsiElement>(element, textRange) {

    override fun resolve(): PsiElement? {
        return Z80SymbolResolver.findFileReference(element.project, element.containingFile, pathString)
    }
}
