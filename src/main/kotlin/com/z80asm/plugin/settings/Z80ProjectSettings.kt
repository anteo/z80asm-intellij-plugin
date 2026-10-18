package com.z80asm.plugin.settings

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.z80asm.plugin.navigation.Z80SymbolResolver
import java.io.File

@Service(Service.Level.PROJECT)
@State(name = "Z80ProjectSettings", storages = [Storage("z80asm.xml")])
class Z80ProjectSettings(private val project: Project) : PersistentStateComponent<Z80ProjectSettings.State> {

    class State {
        var mainFilePath: String = ""
        var targetPlatform: String = "core"
        var enableGutter: Boolean = true
        var z80asmPath: String = "z80asm"
    }

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    var mainFilePath: String
        get() = myState.mainFilePath
        set(value) {
            myState.mainFilePath = value
        }

    var targetPlatform: String
        get() = myState.targetPlatform
        set(value) {
            myState.targetPlatform = value
        }

    var enableGutter: Boolean
        get() = myState.enableGutter
        set(value) {
            myState.enableGutter = value
        }

    var z80asmPath: String
        get() = myState.z80asmPath
        set(value) {
            myState.z80asmPath = value
        }

    fun getMainVirtualFile(): VirtualFile? {
        val path = myState.mainFilePath.trim()
        if (path.isEmpty()) return null

        if (path.contains("://")) {
            val vfmFile = VirtualFileManager.getInstance().findFileByUrl(path)
            if (vfmFile != null && vfmFile.isValid) return vfmFile
        }

        // Try relative to project base directory
        val basePath = project.basePath
        if (basePath != null && File(basePath).exists()) {
            val baseDir = LocalFileSystem.getInstance().findFileByPath(basePath)
            if (baseDir != null) {
                val relativeFile = baseDir.findFileByRelativePath(path)
                if (relativeFile != null && relativeFile.isValid) return relativeFile
            }
        }

        // Try absolute path in LocalFileSystem if file exists on disk
        if (File(path).exists()) {
            val directFile = LocalFileSystem.getInstance().findFileByPath(path)
            if (directFile != null && directFile.isValid) return directFile
        }

        // Try by file name from index and project roots
        val fileName = File(path).name
        try {
            val indexedFiles = FilenameIndex.getVirtualFilesByName(fileName, GlobalSearchScope.allScope(project))
            if (indexedFiles.isNotEmpty()) {
                val found = indexedFiles.find { it.isValid && (it.path.endsWith(path) || it.name.equals(fileName, ignoreCase = true)) }
                if (found != null) return found
            }
        } catch (_: Exception) {}

        for (vf in Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)) {
            if (vf.name.equals(fileName, ignoreCase = true) || vf.path.endsWith(path)) {
                return vf
            }
        }

        return null
    }

    fun getMainPsiFile(): PsiFile? {
        val vf = getMainVirtualFile() ?: return null
        return PsiManager.getInstance(project).findFile(vf)
    }

    fun setMainFile(file: VirtualFile?) {
        if (file == null) {
            myState.mainFilePath = ""
            return
        }

        if (!file.isInLocalFileSystem) {
            myState.mainFilePath = file.url
            return
        }

        val basePath = project.basePath
        if (basePath != null && File(basePath).exists()) {
            val baseDir = LocalFileSystem.getInstance().findFileByPath(basePath)
            if (baseDir != null) {
                val relPath = VfsUtilCore.getRelativePath(file, baseDir)
                if (relPath != null) {
                    myState.mainFilePath = relPath
                    return
                }
            }
        }

        myState.mainFilePath = file.path
    }

    companion object {
        fun getInstance(project: Project): Z80ProjectSettings {
            return project.getService(Z80ProjectSettings::class.java)
        }
    }
}
