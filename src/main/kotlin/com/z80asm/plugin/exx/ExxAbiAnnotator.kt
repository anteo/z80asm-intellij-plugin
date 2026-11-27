package com.z80asm.plugin.exx

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import com.z80asm.plugin.navigation.Z80SymbolResolver

class ExxAbiAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element.node.elementType != ExxTokens.STRING) return
        val file = element.containingFile
        val path = Z80SymbolResolver.abiUsePath(file, element.textOffset) ?: return
        if (Z80SymbolResolver.isCyclicAbiUse(file, path)) {
            holder.newAnnotation(HighlightSeverity.ERROR, "Cyclic ABI import").range(element).create()
        }
    }
}
