package com.z80asm.plugin.documentation

import com.intellij.lang.documentation.AbstractDocumentationProvider
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.light.LightElement
import com.z80asm.plugin.Z80Language

class Z80DocumentationElement(
    manager: PsiManager,
    private val elementName: String,
    private val file: PsiFile?
) : LightElement(manager, Z80Language) {
    override fun getText(): String = elementName
    override fun getContainingFile(): PsiFile? = file
    override fun toString(): String = "Z80DocumentationElement($elementName)"
}

class Z80DocumentationProvider : AbstractDocumentationProvider() {

    override fun generateDoc(element: PsiElement?, originalElement: PsiElement?): String? {
        val target = originalElement ?: element ?: return null
        val text = extractSymbolName(target) ?: return null

        // 1. Check Instructions
        Z80InstructionDocs.getHtmlDocumentation(text)?.let { return it }

        // 2. Check Directives
        Z80DirectiveDocs.getHtmlDocumentation(text)?.let { return it }

        // 3. Check Registers
        Z80RegisterDocs.getHtmlDocumentation(text)?.let { return it }

        // 4. Check Condition Codes
        Z80ConditionCodeDocs.getHtmlDocumentation(text)?.let { return it }

        return null
    }

    override fun getQuickNavigateInfo(element: PsiElement?, originalElement: PsiElement?): String? {
        val target = originalElement ?: element ?: return null
        val text = extractSymbolName(target) ?: return null

        // 1. Check Instructions
        Z80InstructionDocs.getOneLineSummary(text)?.let { return it }

        // 2. Check Directives
        Z80DirectiveDocs.getOneLineSummary(text)?.let { return it }

        // 3. Check Registers
        Z80RegisterDocs.getOneLineSummary(text)?.let { return it }

        // 4. Check Condition Codes
        Z80ConditionCodeDocs.getOneLineSummary(text)?.let { return it }

        return null
    }

    override fun getUrlFor(element: PsiElement?, originalElement: PsiElement?): List<String>? {
        val target = originalElement ?: element ?: return null
        val text = extractSymbolName(target) ?: return null

        if (Z80InstructionDocs.hasInstruction(text)) {
            val url = Z80InstructionDocs.getExternalUrl(text)
            if (url != null) return listOf(url)
        }
        return null
    }

    override fun getDocumentationElementForLookupItem(
        psiManager: PsiManager?,
        `object`: Any?,
        element: PsiElement?
    ): PsiElement? {
        if (`object` is String && psiManager != null) {
            return Z80DocumentationElement(psiManager, `object`, element?.containingFile)
        }
        return super.getDocumentationElementForLookupItem(psiManager, `object`, element)
    }

    override fun getCustomDocumentationElement(
        editor: Editor,
        file: PsiFile,
        contextElement: PsiElement?,
        targetOffset: Int
    ): PsiElement? {
        if (file.language != Z80Language) return null
        if (contextElement == null) return null
        val text = extractSymbolName(contextElement) ?: return null
        if (isRecognizedSymbol(text)) {
            return contextElement
        }
        return null
    }

    private fun extractSymbolName(element: PsiElement): String? {
        var text = element.text?.trim() ?: return null
        if (text.isEmpty()) return null

        if (text.endsWith(":") && text.length > 1) {
            text = text.substring(0, text.length - 1).trim()
        }

        return text
    }

    private fun isRecognizedSymbol(text: String): Boolean {
        return Z80InstructionDocs.hasInstruction(text) ||
               Z80DirectiveDocs.hasDirective(text) ||
               Z80RegisterDocs.hasRegister(text) ||
               Z80ConditionCodeDocs.hasConditionCode(text)
    }
}
