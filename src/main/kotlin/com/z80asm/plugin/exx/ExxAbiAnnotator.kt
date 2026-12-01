package com.z80asm.plugin.exx

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.psi.PsiElement
import com.z80asm.plugin.navigation.Z80SymbolResolver

class ExxAbiAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        when (element.node.elementType) {
            ExxTokens.STRING -> annotateUse(element, holder)
            ExxTokens.QUESTION_MARK -> annotateOptionalResult(element, holder)
        }
    }

    private fun annotateUse(element: PsiElement, holder: AnnotationHolder) {
        val file = element.containingFile
        val path = Z80SymbolResolver.abiUsePath(file, element.textOffset) ?: return
        if (Z80SymbolResolver.isCyclicAbiUse(file, path)) {
            holder.newAnnotation(HighlightSeverity.ERROR, "Cyclic ABI import").range(element).create()
        }
    }

    private fun annotateOptionalResult(element: PsiElement, holder: AnnotationHolder) {
        if (Z80SymbolResolver.isExxOptionalResultMarker(element.containingFile, element.textOffset)) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element)
                .textAttributes(DefaultLanguageHighlighterColors.OPERATION_SIGN).create()
        } else {
            holder.newAnnotation(HighlightSeverity.ERROR, "'?' is only allowed after a procedure result register or flag")
                .range(element).create()
        }
    }
}
