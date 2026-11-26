package com.z80asm.plugin.navigation

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.exx.ExxLanguage
import com.z80asm.plugin.psi.Z80SymbolPsi
import com.z80asm.plugin.psi.Z80Tokens

class Z80GotoDeclarationHandler : GotoDeclarationHandler {

    override fun getGotoDeclarationTargets(
        sourceElement: PsiElement?,
        offset: Int,
        editor: Editor?
    ): Array<PsiElement>? {
        if (sourceElement == null) return null
        val project = sourceElement.project
        val file = sourceElement.containingFile ?: return null
        if (file.language != Z80Language && file.language != ExxLanguage) return null

        val node = sourceElement.node ?: return null
        val type = node.elementType

        // 1. Strings / characters (e.g. include "defs.asm")
        if (type == Z80Tokens.STRING || type == Z80Tokens.CHARACTER) {
            val targetFile = Z80SymbolResolver.findFileReference(project, file, sourceElement.text)
            if (targetFile != null) {
                return arrayOf(targetFile)
            }
        }

        // 2. Ignore non-symbol elements
        if (type == Z80Tokens.COMMENT || type == Z80Tokens.BLOCK_COMMENT ||
            type == Z80Tokens.WHITESPACE || type == Z80Tokens.NEWLINE ||
            (file.language == ExxLanguage && sourceElement !is Z80SymbolPsi)
        ) {
            return null
        }

        // 3. Resolve symbol names
        val rawText = sourceElement.text.trim()
        val symbolName = rawText.removeSuffix(":").trim()
        if (symbolName.isEmpty()) return null

        // Let the IDE's Declaration or Usages action take over on a declaration.
        val declaration = (sourceElement as? Z80SymbolPsi)?.declaration()
        if (declaration != null) {
            return Z80SymbolResolver.sourceForGenerated(file, declaration.name)?.let { arrayOf(it.element) }
        }
        val targets = Z80SymbolResolver.findDefinitions(project, file, symbolName, sourceElement.textOffset)
        if (targets.isNotEmpty()) {
            return targets.toTypedArray()
        }

        return null
    }
}
