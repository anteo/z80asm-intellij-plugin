package com.z80asm.plugin.navigation

import com.intellij.ide.projectView.PresentationData
import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile

internal fun sourceSymbolPresentation(file: PsiFile, offset: Int, name: String): ItemPresentation {
    val document = PsiDocumentManager.getInstance(file.project).getLastCommittedDocument(file)
    val position = document?.takeIf { offset in 0..it.textLength }?.let {
        val line = it.getLineNumber(offset)
        val column = offset - it.getLineStartOffset(line)
        "${line + 1}:${column + 1}"
    }
    val virtualFile = file.virtualFile
    val directory = virtualFile?.parent?.let { parent ->
        val root = file.project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }
        root?.let { VfsUtilCore.getRelativePath(parent, it) } ?: parent.presentableUrl
    }
    val location = buildString {
        append(file.name)
        position?.let { append(':').append(it) }
        if (!directory.isNullOrEmpty()) append(" · ").append(directory)
    }
    return PresentationData(name, location, virtualFile?.fileType?.icon, null)
}
