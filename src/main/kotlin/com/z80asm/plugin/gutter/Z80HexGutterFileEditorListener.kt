package com.z80asm.plugin.gutter

import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.vfs.VirtualFile

class Z80HexGutterFileEditorListener : FileEditorManagerListener {

    override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
        val project = source.project
        if (project.isDisposed) return
        val manager = Z80HexGutterManager.getInstance(project)
        for (editor in source.getEditors(file)) {
            if (editor is TextEditor) {
                manager.attachToEditor(editor.editor)
            }
        }
        val selected = source.getSelectedEditor(file)
        if (selected is TextEditor) {
            manager.attachToEditor(selected.editor)
        }
    }

    override fun selectionChanged(event: FileEditorManagerEvent) {
        val project = event.manager.project
        if (project.isDisposed) return
        val manager = Z80HexGutterManager.getInstance(project)
        val newEditor = event.newEditor
        if (newEditor is TextEditor) {
            manager.attachToEditor(newEditor.editor)
        }
        val file = event.newFile ?: return
        for (editor in event.manager.getEditors(file)) {
            if (editor is TextEditor) {
                manager.attachToEditor(editor.editor)
            }
        }
    }
}
