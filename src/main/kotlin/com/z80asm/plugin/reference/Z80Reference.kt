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

    override fun resolve(): PsiElement? {
        val project = element.project
        val file = element.containingFile
        val defs = Z80SymbolResolver.findDefinitions(project, file, symbolName, element.textOffset)
        return defs.firstOrNull()
    }

    override fun getVariants(): Array<Any> {
        val file = element.containingFile ?: return emptyArray()
        val defs = Z80SymbolResolver.getAllDefinitionsInFile(file)
        return defs.map { it.name }.distinct().toTypedArray()
    }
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
