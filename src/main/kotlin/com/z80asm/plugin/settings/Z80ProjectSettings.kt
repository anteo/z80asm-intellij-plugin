package com.z80asm.plugin.settings

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.z80asm.plugin.navigation.Z80SymbolResolver
import java.io.File

@Service(Service.Level.PROJECT)
@State(name = "Z80ProjectSettings", storages = [Storage("z80asm.xml")])
class Z80ProjectSettings(private val project: Project) : PersistentStateComponent<Z80ProjectSettings.State> {

    class State {
        var mainFilePath: String = ""
        var targetPlatform: String = "core"
        var z80asmPath: String = "z80asm"
        var showGutterAddresses: Boolean = false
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

    var z80asmPath: String
        get() = myState.z80asmPath
        set(value) {
            myState.z80asmPath = value
        }

    var showGutterAddresses: Boolean
        get() = myState.showGutterAddresses
        set(value) {
            myState.showGutterAddresses = value
        }

    fun getMainVirtualFile(): VirtualFile? {
        return Z80SymbolResolver.runReadActionSafely {
            val path = myState.mainFilePath.trim()
            if (path.isEmpty()) return@runReadActionSafely null

            // Try relative to project base directory
            val baseDir = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }
            if (baseDir != null) {
                val relativeFile = baseDir.findFileByRelativePath(path)
                if (relativeFile != null && relativeFile.isValid) return@runReadActionSafely relativeFile
            }

            // Try absolute path
            val directFile = LocalFileSystem.getInstance().findFileByPath(path)
            if (directFile != null && directFile.isValid) return@runReadActionSafely directFile

            // Try by file name from project roots
            val fileName = File(path).name
            for (vf in Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)) {
                if (vf.name.equals(fileName, ignoreCase = true) || vf.path.endsWith(path)) {
                    return@runReadActionSafely vf
                }
            }

            null
        }
    }

    fun getMainPsiFile(): PsiFile? {
        return Z80SymbolResolver.runReadActionSafely {
            val vf = getMainVirtualFile() ?: return@runReadActionSafely null
            PsiManager.getInstance(project).findFile(vf)
        }
    }

    fun setMainFile(file: VirtualFile?) {
        if (file == null) {
            myState.mainFilePath = ""
            return
        }

        val basePath = project.basePath
        if (basePath != null) {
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
