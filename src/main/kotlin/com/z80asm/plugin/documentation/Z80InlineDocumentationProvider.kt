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
import com.z80asm.plugin.exx.ExxLanguage
import com.z80asm.plugin.exx.ExxTokens
import com.z80asm.plugin.psi.Z80Tokens

internal class Z80InlineDocumentationProvider : InlineDocumentationProvider, DumbAware {
    override fun inlineDocumentationItems(file: PsiFile): Collection<InlineDocumentation> {
        if (file.language != Z80Language && file.language != ExxLanguage) return emptyList()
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

        val commentTokens = if (file.language == ExxLanguage) ExxTokens.COMMENTS else ASM_LINE_COMMENTS
        for (comment in file.node.getChildren(commentTokens)) {
            ProgressManager.checkCanceled()
            val start = comment.startOffset
            val content = comment.chars
            if (!startsCommentLine(source, start)) continue

            if (content.startsWith("/*")) {
                finishBlock()
                val end = start + content.length
                if (!content.endsWith("*/") || !endsCommentLine(source, end)) continue
                val text = blockMarkdown(content.subSequence(2, content.length - 2).toString())
                if (text.isNotBlank()) result.add(Z80InlineComment(file.project, TextRange(start, end), text))
                continue
            }
            val prefixLength = when {
                content.startsWith(";!") -> 2
                content.startsWith(';') -> 1
                file.language == ExxLanguage && content.startsWith("//") -> 2
                else -> continue
            }

            if (blockStart >= 0 && !LINE_GAP.matches(source.subSequence(blockEnd, start))) {
                finishBlock()
            }
            if (blockStart < 0) blockStart = start

            blockEnd = start + content.length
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

    private fun endsCommentLine(source: CharSequence, offset: Int): Boolean {
        var end = offset
        while (end < source.length && (source[end] == ' ' || source[end] == '\t')) end++
        return end == source.length || source[end] == '\n' || source[end] == '\r'
    }

    private fun blockMarkdown(content: String): String {
        val lines = content.lines()
        val decorated = lines.drop(1).any { it.isNotBlank() } &&
            lines.drop(1).filter(String::isNotBlank).all { it.trimStart().startsWith('*') }
        return if (decorated) {
            (listOf(lines.first().trimStart()) + lines.drop(1).map {
                it.trimStart().removePrefix("*").removePrefix(" ")
            }).joinToString("\n").trim('\n')
        } else content.trimIndent()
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
        val ASM_LINE_COMMENTS = TokenSet.create(Z80Tokens.COMMENT)
        val LINE_GAP = Regex("""(?:\r\n|\n|\r)[ \t]*""")
    }
}
