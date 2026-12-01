package com.z80asm.plugin.documentation

import com.intellij.codeHighlighting.Pass
import com.intellij.codeHighlighting.TextEditorHighlightingPass
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactory
import com.intellij.codeHighlighting.TextEditorHighlightingPassFactoryRegistrar
import com.intellij.codeHighlighting.TextEditorHighlightingPassRegistrar
import com.intellij.codeInsight.documentation.render.DocRenderManager
import com.intellij.codeInsight.folding.impl.CodeFoldingManagerImpl
import com.intellij.execution.filters.BrowserHyperlinkInfo
import com.intellij.execution.impl.EditorHyperlinkSupport
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.FoldRegion
import com.intellij.openapi.editor.RangeMarker
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.documentation.Z80CommentDocumentation.InlineComment
import com.z80asm.plugin.exx.ExxLanguage

internal class Z80InlineMarkdownPassFactory : TextEditorHighlightingPassFactoryRegistrar,
    TextEditorHighlightingPassFactory, DumbAware {

    override fun registerHighlightingPassFactory(registrar: TextEditorHighlightingPassRegistrar, project: Project) {
        registrar.registerTextEditorHighlightingPass(
            this, intArrayOf(Pass.UPDATE_FOLDING), null, false, -1
        )
    }

    override fun createHighlightingPass(file: PsiFile, editor: Editor): TextEditorHighlightingPass? {
        if (editor.editorKind != EditorKind.MAIN_EDITOR ||
            (file.language != Z80Language && file.language != ExxLanguage)) return null

        return object : TextEditorHighlightingPass(file.project, editor.document, false) {
            private var comments: List<InlineComment> = emptyList()
            private var stamp = -1L

            override fun doCollectInformation(progress: ProgressIndicator) {
                stamp = editor.document.modificationStamp
                comments = Z80CommentDocumentation.inFile(file).lines
            }

            override fun doApplyInformationToEditor() {
                if (editor.isDisposed || stamp != editor.document.modificationStamp) return
                val visible = if (DocRenderManager.isDocRenderingEnabled(editor)) comments else emptyList()
                val presentation = editor.getUserData(PRESENTATION)
                    ?: if (visible.isNotEmpty()) {
                        InlineMarkdownPresentation(editor).also { editor.putUserData(PRESENTATION, it) }
                    } else return
                presentation.update(visible, stamp)
            }
        }
    }

    private companion object {
        val PRESENTATION = Key.create<InlineMarkdownPresentation>("z80asm.inline.markdown")
    }
}

private class InlineMarkdownPresentation(private val editor: Editor) : Disposable, CaretListener {
    private class CommentView(val range: RangeMarker, val comment: InlineComment) {
        var folds: List<FoldRegion> = emptyList()
        var highlights: List<RangeHighlighter> = emptyList()

        fun inDocument(range: TextRange): TextRange = range.shiftRight(this.range.startOffset + comment.markdownOffset)

        fun matches(other: InlineComment): Boolean =
            range.isValid && other.range.equalsToRange(range.startOffset, range.endOffset) &&
                comment.markdownOffset == other.markdownOffset && comment.markup == other.markup &&
                folds.zip(comment.markup.markers).all { (fold, marker) ->
                    fold.isValid && inDocument(marker).equalsToRange(fold.startOffset, fold.endOffset)
                } && highlights.zip(comment.markup.text).all { (highlight, text) ->
                    highlight.isValid && inDocument(text.range).equalsToRange(highlight.startOffset, highlight.endOffset)
                }
    }

    private var views = emptyList<CommentView>()
    private var stamp = -1L
    private var caretUpdateQueued = false
    private var disposed = false

    init {
        EditorUtil.disposeWithEditor(editor, this)
        editor.caretModel.addCaretListener(this, this)
    }

    fun update(comments: List<InlineComment>, stamp: Long) {
        this.stamp = stamp
        val prior = views.filter { it.range.isValid }.associateBy { it.range.startOffset }
        val next = comments.map { comment ->
            prior[comment.range.startOffset]?.takeIf { it.matches(comment) }
                ?: CommentView(editor.document.createRangeMarker(comment.range), comment)
        }
        val removed = views.toSet() - next.toSet()
        views = next
        refresh(removed)
    }

    override fun caretPositionChanged(event: CaretEvent) = queueCaretUpdate()
    override fun caretAdded(event: CaretEvent) = queueCaretUpdate()
    override fun caretRemoved(event: CaretEvent) = queueCaretUpdate()

    private fun queueCaretUpdate() {
        if (caretUpdateQueued || views.isEmpty()) return
        caretUpdateQueued = true
        ApplicationManager.getApplication().invokeLater {
            caretUpdateQueued = false
            if (!disposed && !editor.isDisposed) refresh()
        }
    }

    private fun refresh(removed: Set<CommentView> = emptySet()) {
        val editingLines = editor.caretModel.allCarets.mapTo(mutableSetOf()) { it.logicalPosition.line }
        val enabled = DocRenderManager.isDocRenderingEnabled(editor)
        val current = stamp == editor.document.modificationStamp
        val reveal = mutableListOf<CommentView>()
        val render = mutableListOf<CommentView>()
        for (view in views) {
            val editing = !view.range.isValid || editor.document.getLineNumber(view.range.startOffset) in editingLines
            if (!enabled || editing) {
                if (view.folds.isNotEmpty()) reveal.add(view)
            } else if (current && (view.folds.isEmpty() || view.folds.any { !it.isValid || it.isExpanded })) {
                render.add(view)
            }
        }
        if (reveal.isEmpty() && render.isEmpty() && removed.isEmpty()) return

        editor.foldingModel.runBatchFoldingOperationDoNotCollapseCaret {
            for (view in removed) {
                revealSource(view)
                view.range.dispose()
            }
            reveal.forEach(::revealSource)
            render.forEach(::renderMarkdown)
        }
    }

    private fun renderMarkdown(view: CommentView) {
        revealSource(view)
        val folds = mutableListOf<FoldRegion>()
        for (marker in view.comment.markup.markers) {
            val range = view.inDocument(marker)
            // A zero-width placeholder hides the Markdown marker while leaving ordinary editor text in place.
            val fold = editor.foldingModel.addFoldRegion(range.startOffset, range.endOffset, "")
            if (fold == null) {
                folds.forEach(editor.foldingModel::removeFoldRegion)
                return
            }
            CodeFoldingManagerImpl.markTransient(fold)
            folds.add(fold)
        }
        folds.forEach { it.isExpanded = false }
        if (folds.any { it.isExpanded }) {
            folds.forEach(editor.foldingModel::removeFoldRegion)
            return
        }
        view.folds = folds
        view.highlights = view.comment.markup.text.map { text ->
            val range = view.inDocument(text.range)
            val style = text.style
            val scheme = editor.colorsScheme
            val attributes = style.link?.let { scheme.getAttributes(EditorColors.REFERENCE_HYPERLINK_COLOR)?.clone() }
                ?: TextAttributes()
            attributes.fontType = style.font
            if (style.code) {
                attributes.backgroundColor = scheme.getAttributes(DefaultLanguageHighlighterColors.INLINE_PARAMETER_HINT)
                    ?.backgroundColor
            }
            val highlighter = editor.markupModel.addRangeHighlighter(
                range.startOffset, range.endOffset, HighlighterLayer.SYNTAX + 1, attributes, HighlighterTargetArea.EXACT_RANGE
            )
            val target = style.link
            if (target != null && target.substringBefore(':').lowercase() in WEB_LINK_SCHEMES) {
                EditorHyperlinkSupport.get(editor).createHyperlink(highlighter, BrowserHyperlinkInfo(target))
            }
            highlighter
        }
    }

    private fun revealSource(view: CommentView) {
        view.folds.filter { it.isValid }.forEach(editor.foldingModel::removeFoldRegion)
        view.highlights.filter { it.isValid }.forEach(editor.markupModel::removeHighlighter)
        view.folds = emptyList()
        view.highlights = emptyList()
    }

    override fun dispose() {
        disposed = true
        if (!editor.isDisposed) {
            editor.foldingModel.runBatchFoldingOperation {
                views.forEach(::revealSource)
            }
        }
        views.forEach { it.range.dispose() }
        views = emptyList()
    }

    private companion object {
        val WEB_LINK_SCHEMES = setOf("http", "https", "mailto")
    }
}
