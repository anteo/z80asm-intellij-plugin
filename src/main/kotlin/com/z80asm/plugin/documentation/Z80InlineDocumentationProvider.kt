package com.z80asm.plugin.documentation

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.InlineDocumentation
import com.intellij.platform.backend.documentation.InlineDocumentationProvider
import com.intellij.psi.PsiFile
import com.intellij.psi.SyntaxTraverser
import com.intellij.psi.tree.TokenSet
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.exx.ExxLanguage
import com.z80asm.plugin.exx.ExxTokens
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.psi.Z80Tokens

internal class Z80InlineDocumentationProvider : InlineDocumentationProvider, DumbAware {
    override fun inlineDocumentationItems(file: PsiFile): Collection<InlineDocumentation> =
        Z80CommentDocumentation.inFile(file).blocks

    override fun findInlineDocumentation(file: PsiFile, textRange: TextRange): InlineDocumentation? =
        inlineDocumentationItems(file).firstOrNull { it.documentationRange == textRange }
}

internal object Z80CommentDocumentation {
    data class InlineComment(val range: TextRange, val markdownOffset: Int, val markup: MarkdownRenderer.ParagraphMarkup)
    data class Comments(val blocks: List<InlineDocumentation>, val lines: List<InlineComment>)

    fun inFile(file: PsiFile): Comments {
        if (file.language != Z80Language && file.language != ExxLanguage) return Comments(emptyList(), emptyList())
        return CachedValuesManager.getCachedValue(file) {
            CachedValueProvider.Result.create(collectComments(file), file)
        }
    }

    private fun collectComments(file: PsiFile): Comments {
        val source = file.viewProvider.contents
        val exx = file.language == ExxLanguage
        val asmEntries by lazy { Z80SymbolResolver.asmProcedureEntryOffsets(file) }

        val blocks = mutableListOf<InlineDocumentation>()
        val lines = mutableListOf<InlineComment>()
        val markdown = StringBuilder()
        var blockStart = -1
        var blockEnd = 0
        var markdownStart = 0
        var lineCount = 0

        fun addComment(start: Int, end: Int, text: String, contentStart: Int?) {
            if (text.isBlank()) return
            val range = TextRange(start, end)
            val inProcedure = contentStart != null && if (exx) Z80SymbolResolver.isInsideExxProcedure(file, start)
            else isInsideAsmProcedure(source, asmEntries, start, end)
            if (inProcedure) {
                val markup = MarkdownRenderer.singleLineMarkup(text)
                if (markup != null) {
                    if (markup.markers.isNotEmpty()) lines.add(InlineComment(range, contentStart - start, markup))
                    return
                }
            }
            blocks.add(Z80InlineComment(file.project, range, text))
        }

        fun finishBlock() {
            if (blockStart >= 0) {
                addComment(blockStart, blockEnd, markdown.toString(), markdownStart.takeIf { lineCount == 1 })
            }
            markdown.clear()
            blockStart = -1
            lineCount = 0
        }

        val commentTokens = if (exx) ExxTokens.COMMENTS else ASM_LINE_COMMENTS
        for (comment in SyntaxTraverser.astTraverser(file.node).filterTypes(commentTokens::contains)) {
            ProgressManager.checkCanceled()
            val start = comment.startOffset
            val content = comment.chars
            if (!startsCommentLine(source, start)) continue

            if (content.startsWith("/*")) {
                finishBlock()
                val end = start + content.length
                if (!content.endsWith("*/") || !endsCommentLine(source, end)) continue
                val body = content.subSequence(2, content.length - 2).toString()
                if (body.any { it == '\n' || it == '\r' }) {
                    addComment(start, end, blockMarkdown(body), null)
                } else {
                    val text = body.trimStart()
                    addComment(start, end, text, end - 2 - text.length)
                }
                continue
            }
            val prefixLength = when {
                content.startsWith(";!") -> 2
                content.startsWith(';') -> 1
                exx && content.startsWith("//") -> 2
                else -> continue
            }

            if (blockStart >= 0 && !LINE_GAP.matches(source.subSequence(blockEnd, start))) {
                finishBlock()
            }
            blockEnd = start + content.length
            val line = content.subSequence(prefixLength, content.length)
            // The first space separates the marker from Markdown. Further indentation is content.
            val text = line.removePrefix(" ")
            if (blockStart < 0) {
                blockStart = start
                markdownStart = blockEnd - text.length
            }
            markdown.appendLine(text)
            lineCount++
        }
        finishBlock()
        return Comments(blocks, lines)
    }

    private fun isInsideAsmProcedure(source: CharSequence, entries: List<Int>, start: Int, end: Int): Boolean {
        val nextEntry = -entries.binarySearch(start) - 1
        if (nextEntry <= 0) return false
        val next = entries.getOrNull(nextEntry) ?: return true
        // Comments immediately before the next entry describe that entry.
        return source.subSequence(end, next).any { !it.isWhitespace() }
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

    private val ASM_LINE_COMMENTS = TokenSet.create(Z80Tokens.COMMENT)
    private val LINE_GAP = Regex("""(?:\r\n|\n|\r)[ \t]*""")
}
