package com.z80asm.plugin.documentation

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowManager
import com.z80asm.plugin.Z80FileType

class Z80DocumentationAutoOpener : FileEditorManagerListener {

    companion object {
        const val DOCUMENTATION_TOOL_WINDOW_ID = "Z80 Documentation"
    }

    override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
        checkAndShowDocWindow(source.project, file)
    }

    override fun selectionChanged(event: FileEditorManagerEvent) {
        val newFile = event.newFile ?: return
        checkAndShowDocWindow(event.manager.project, newFile)
    }

    fun checkAndShowDocWindow(project: Project, file: VirtualFile) {
        if (isZ80File(file)) {
            ApplicationManager.getApplication().invokeLater {
                if (project.isDisposed) return@invokeLater
                val toolWindowManager = ToolWindowManager.getInstance(project)
                val toolWindow = toolWindowManager.getToolWindow(DOCUMENTATION_TOOL_WINDOW_ID)
                if (toolWindow != null && !toolWindow.isVisible) {
                    toolWindow.isAvailable = true
                    toolWindow.show(null)
                }
            }
        }
    }

    fun isZ80File(file: VirtualFile): Boolean {
        if (file.fileType == Z80FileType) return true
        val ext = file.extension?.lowercase()
        return ext == "z80" || ext == "asm" || ext == "asm80"
    }
}
