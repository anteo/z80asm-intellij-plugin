package com.z80asm.plugin

import com.intellij.codeInsight.editorActions.enter.EnterHandlerDelegate
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.editor.actionSystem.EditorActionHandler
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiFile
import com.intellij.util.text.CharArrayUtil
import com.z80asm.plugin.psi.Z80Tokens

internal class Z80CommentEnterHandler : EnterHandlerDelegate {
    override fun preprocessEnter(
        file: PsiFile,
        editor: Editor,
        caretOffset: Ref<Int>,
        caretAdvance: Ref<Int>,
        dataContext: DataContext,
        originalHandler: EditorActionHandler?
    ): EnterHandlerDelegate.Result {
        val offset = caretOffset.get()
        if (file.language != Z80Language || !editor.isInsertMode || offset == 0) {
            return EnterHandlerDelegate.Result.Continue
        }

        val token = editor.highlighter.createIterator(offset - 1)
        if (token.atEnd() || token.tokenType != Z80Tokens.COMMENT) {
            return EnterHandlerDelegate.Result.Continue
        }

        val document = editor.document
        val text = document.charsSequence
        val commentStart = token.start
        if (text[commentStart] != ';') return EnterHandlerDelegate.Result.Continue

        val markerEnd = commentStart + if (text.getOrNull(commentStart + 1) == '!') 2 else 1
        if (offset < markerEnd) return EnterHandlerDelegate.Result.Continue

        val line = document.getLineNumber(offset)
        val lineStart = document.getLineStartOffset(line)
        val indentEnd = CharArrayUtil.shiftForward(text, lineStart, " \t")
        val suffixStart = CharArrayUtil.shiftForward(text, offset, " \t")
        // At the end of an instruction with a trailing comment, Enter starts another instruction.
        if (indentEnd != commentStart && suffixStart >= document.getLineEndOffset(line)) {
            return EnterHandlerDelegate.Result.Continue
        }

        val bodyStart = CharArrayUtil.shiftForward(text, markerEnd, " \t")
        val spacing = text.subSequence(markerEnd, minOf(bodyStart, offset)).ifEmpty { " " }
        val indent = text.subSequence(lineStart, indentEnd)
        val continuation = "\n$indent;$spacing"
        document.replaceString(offset, suffixStart, continuation)
        editor.caretModel.moveToOffset(offset + continuation.length)
        if (editor.caretModel.currentCaret == editor.caretModel.primaryCaret) {
            editor.scrollingModel.scrollToCaret(ScrollType.RELATIVE)
        }
        return EnterHandlerDelegate.Result.Stop
    }
}
