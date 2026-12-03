package com.z80asm.plugin.exx

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.psi.PsiElement
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.navigation.Z80SymbolType

class ExxAbiAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        when (element.node.elementType) {
            ExxTokens.STRING -> annotateUse(element, holder)
            ExxTokens.QUESTION_MARK -> annotateOptionalResult(element, holder)
            ExxTokens.KEYWORD -> if (element.textMatches("via")) {
                val error = Z80SymbolResolver.exxViaError(element.containingFile, element.textOffset)
                if (error != null) holder.newAnnotation(HighlightSeverity.ERROR, error).range(element).create()
            }
            ExxTokens.NAME, ExxTokens.CONTEXTUAL_KEYWORD, ExxTokens.REGISTER, ExxTokens.FLAG, ExxTokens.TYPE ->
                annotateBinding(element, holder)
        }
    }

    private fun annotateBinding(element: PsiElement, holder: AnnotationHolder) {
        val file = element.containingFile
        val offset = element.textOffset
        if (Z80SymbolResolver.isExxContextualKeyword(file, offset)) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element)
                .textAttributes(DefaultLanguageHighlighterColors.KEYWORD).create()
        } else if (Z80SymbolResolver.isExxTypeName(file, offset)) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element)
                .textAttributes(DefaultLanguageHighlighterColors.CLASS_NAME).create()
        } else if (when (element.node.treeParent?.elementType) {
                ExxTokens.FLAG_RESULT_BINDING ->
                    Z80SymbolResolver.declarationAt(file, offset)?.type == Z80SymbolType.FLAG_ALIAS
                ExxTokens.GUARD_BUFFER_BINDING ->
                    Z80SymbolResolver.declarationAt(file, offset)?.type == Z80SymbolType.PARAMETER
                else -> false
            }) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(element)
                .textAttributes(DefaultLanguageHighlighterColors.LOCAL_VARIABLE).create()
        }
        val error = Z80SymbolResolver.exxBindingError(file, offset)
            ?: Z80SymbolResolver.exxCallArgumentError(file, offset)
        if (error != null) holder.newAnnotation(HighlightSeverity.ERROR, error).range(element).create()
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
