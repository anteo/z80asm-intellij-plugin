package com.z80asm.plugin.documentation

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.InlineDocumentation
import com.intellij.platform.backend.documentation.InlineDocumentationProvider
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.TokenSet
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.psi.Z80Tokens

internal class Z80InlineDocumentationProvider : InlineDocumentationProvider, DumbAware {
    override fun inlineDocumentationItems(file: PsiFile): Collection<InlineDocumentation> {
        if (file.language != Z80Language) return emptyList()
        return CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(collectComments(file), file)
        }
    }

    override fun findInlineDocumentation(file: PsiFile, textRange: TextRange): InlineDocumentation? =
        inlineDocumentationItems(file).firstOrNull { it.documentationRange == textRange }

    private fun collectComments(file: PsiFile): List<InlineDocumentation> {
        val source = file.viewProvider.contents

        val result = mutableListOf<InlineDocumentation>()
        val markdown = StringBuilder()
        var blockStart = -1
        var blockEnd = 0

        fun finishBlock() {
            if (markdown.isNotBlank()) {
                result.add(Z80InlineComment(file.project, TextRange(blockStart, blockEnd), markdown.toString()))
            }
            markdown.clear()
            blockStart = -1
        }

        for (comment in file.node.getChildren(LINE_COMMENTS)) {
            ProgressManager.checkCanceled()
            val start = comment.startOffset
            val content = comment.chars
            if (!content.startsWith(';') || !startsCommentLine(source, start)) continue

            if (blockStart >= 0 && !LINE_GAP.matches(source.subSequence(blockEnd, start))) {
                finishBlock()
            }
            if (blockStart < 0) blockStart = start

            blockEnd = start + content.length
            val prefixLength = if (content.startsWith(DOC_PREFIX)) DOC_PREFIX.length else 1
            val line = content.subSequence(prefixLength, content.length)
            // The first space separates the marker from Markdown. Further indentation is content.
            markdown.appendLine(line.removePrefix(" "))
        }
        finishBlock()
        return result
    }

    private fun startsCommentLine(source: CharSequence, offset: Int): Boolean {
        var start = offset
        while (start > 0 && (source[start - 1] == ' ' || source[start - 1] == '\t')) start--
        return start == 0 || source[start - 1] == '\n' || source[start - 1] == '\r'
    }

    private class Z80InlineComment(
        private val project: Project,
        private val range: TextRange,
        private val markdown: String
    ) : InlineDocumentation {
        override fun getDocumentationRange(): TextRange = range
        override fun getDocumentationOwnerRange(): TextRange? = null
        override fun getOwnerTarget(): DocumentationTarget? = null
        override fun renderText(): String = MarkdownRenderer.toInlineCommentHtml(markdown, project)
    }

    private companion object {
        const val DOC_PREFIX = ";!"
        val LINE_COMMENTS = TokenSet.create(Z80Tokens.COMMENT)
        val LINE_GAP = Regex("""(?:\r\n|\n|\r)[ \t]*""")
    }
}
