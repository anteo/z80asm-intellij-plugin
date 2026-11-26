package com.z80asm.plugin.assembler

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Computable
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.psi.PsiFile
import com.intellij.util.concurrency.AppExecutorUtil
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.settings.Z80ProjectSettings
import com.z80asm.plugin.util.Z80PlatformCompat
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Service(Service.Level.PROJECT)
class Z80AddressCacheService(private val project: Project) : Disposable {

    private val LOG = Logger.getInstance(Z80AddressCacheService::class.java)

    @Volatile
    private var cachedAddresses: Map<String, Int> = emptyMap()

    @Volatile
    private var lastCompiledFileName: String? = null

    @Volatile
    private var lastAssemblySuccessful: Boolean = false

    private val isAssembling = AtomicBoolean(false)

    private var scheduledTask: ScheduledFuture<*>? = null
    private val scheduleLock = Any()

    init {
        val bus = project.messageBus.connect(this)
        bus.subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
            override fun after(events: List<VFileEvent>) {
                val hasZ80Changes = events.any { event ->
                    val name = event.file?.name?.lowercase() ?: event.path.lowercase()
                    isZ80FileName(name)
                }
                if (hasZ80Changes) {
                    scheduleRefresh(500)
                }
            }
        })

        bus.subscribe(FileDocumentManagerListener.TOPIC, object : FileDocumentManagerListener {
            override fun beforeDocumentSaving(document: Document) {
                val vf = FileDocumentManager.getInstance().getFile(document)
                if (vf != null && isZ80FileName(vf.name)) {
                    scheduleRefresh(vf, 100)
                }
            }
        })

        EditorFactory.getInstance().eventMulticaster.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                val doc = event.document
                val vf = FileDocumentManager.getInstance().getFile(doc)
                if (vf != null && isZ80FileName(vf.name)) {
                    scheduleRefresh(vf, 500)
                }
            }
        }, this)

        bus.subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, object : FileEditorManagerListener {
            override fun selectionChanged(event: FileEditorManagerEvent) {
                val newFile = event.newFile
                if (newFile != null && isZ80FileName(newFile.name)) {
                    val settings = Z80ProjectSettings.getInstance(project)
                    if (settings.getMainVirtualFile() == null || cachedAddresses.isEmpty()) {
                        scheduleRefresh(newFile, 200)
                    }
                }
            }

            override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
                if (isZ80FileName(file.name)) {
                    val settings = Z80ProjectSettings.getInstance(project)
                    if (settings.getMainVirtualFile() == null || cachedAddresses.isEmpty()) {
                        scheduleRefresh(file, 200)
                    }
                }
            }
        })

        // Initial debounced load on startup
        scheduleRefresh(300)
    }

    private fun isZ80FileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".z80") || lower.endsWith(".asm") || lower.endsWith(".asm80") ||
                lower.endsWith(".inc") || lower.endsWith(".mac") || lower.endsWith(".s")
    }

    fun getAddress(labelName: String): Int? {
        val map = cachedAddresses
        val clean = labelName.trim().removeSuffix(":")
        return map[clean]
            ?: map[clean.lowercase()]
            ?: map[clean.uppercase()]
    }

    fun assembleFileDirectlyForTest(virtualFile: VirtualFile): Z80AssemblyResult {
        synchronized(scheduleLock) {
            scheduledTask?.cancel(true)
            scheduledTask = null
        }
        var attempts = 0
        while (isAssembling.get() && attempts++ < 100) {
            Thread.sleep(10)
        }
        return runAssembly(virtualFile, forceRestartDaemon = true)
    }

    fun getAllAddresses(): Map<String, Int> = cachedAddresses

    fun getLastCompiledFileName(): String? = lastCompiledFileName

    fun isLastAssemblySuccessful(): Boolean = lastAssemblySuccessful

    fun scheduleRefresh(delayMs: Long = 300, forceRestartDaemon: Boolean = false) {
        scheduleRefresh(null as VirtualFile?, delayMs, forceRestartDaemon)
    }

    fun scheduleRefresh(preferredPsiFile: PsiFile?, delayMs: Long = 300, forceRestartDaemon: Boolean = false) {
        val vf = preferredPsiFile?.virtualFile
        scheduleRefresh(vf, delayMs, forceRestartDaemon)
    }

    fun scheduleRefresh(preferredVirtualFile: VirtualFile?, delayMs: Long = 300, forceRestartDaemon: Boolean = false) {
        synchronized(scheduleLock) {
            scheduledTask?.cancel(false)
            scheduledTask = if (Z80ProjectSettings.getInstance(project).showGutterAddresses) {
                AppExecutorUtil.getAppScheduledExecutorService().schedule({
                    if (!project.isDisposed && Z80ProjectSettings.getInstance(project).showGutterAddresses) {
                        runAssembly(preferredVirtualFile, forceRestartDaemon)
                    }
                }, delayMs, TimeUnit.MILLISECONDS)
            } else {
                null
            }
        }
    }

    fun runAssembly(preferredVirtualFile: VirtualFile? = null, forceRestartDaemon: Boolean = false): Z80AssemblyResult {
        if (!isAssembling.compareAndSet(false, true)) {
            return Z80AssemblyResult(cachedAddresses, emptyList(), lastAssemblySuccessful, lastCompiledFileName)
        }

        try {
            val settings = Z80ProjectSettings.getInstance(project)
            val mainVf = Z80SymbolResolver.runReadActionSafely {
                settings.getMainVirtualFile()
                    ?: preferredVirtualFile
                    ?: getActiveOrOpenEditorVirtualFile()
                    ?: Z80SymbolResolver.getAllProjectZ80VirtualFiles(project).firstOrNull()
            }

            if (mainVf == null || !mainVf.isValid) {
                return Z80AssemblyResult(emptyMap(), listOf("No Z80 source file found"), false, null)
            }

            val result = assembleWithWorkspace(mainVf, settings.z80asmPath)

            val oldAddresses = cachedAddresses
            val oldSuccessful = lastAssemblySuccessful
            val oldFileName = lastCompiledFileName

            val addressesToStore = if (result.labelAddresses.isNotEmpty()) {
                result.labelAddresses
            } else if (!result.isSuccessful) {
                // If assembly failed, preserve existing addresses as stale rather than clearing them
                oldAddresses
            } else {
                emptyMap()
            }

            val hasChanged = (oldAddresses != addressesToStore) ||
                    (oldSuccessful != result.isSuccessful) ||
                    (oldFileName != mainVf.name)

            cachedAddresses = addressesToStore
            lastCompiledFileName = mainVf.name
            lastAssemblySuccessful = result.isSuccessful

            if (hasChanged || forceRestartDaemon) {
                restartDaemon()
            }

            return result
        } catch (e: Exception) {
            LOG.warn("Error running Z80 background assembly: ${e.message}", e)
            return Z80AssemblyResult(emptyMap(), listOf("Assembly error: ${e.message}"), false, preferredVirtualFile?.name)
        } finally {
            isAssembling.set(false)
        }
    }

    private fun getActiveOrOpenEditorVirtualFile(): VirtualFile? {
        return Z80SymbolResolver.runReadActionSafely {
            try {
                val fileEditorManager = FileEditorManager.getInstance(project)
                val selected = fileEditorManager.selectedFiles.firstOrNull { it.isValid && isZ80FileName(it.name) }
                if (selected != null) return@runReadActionSafely selected

                fileEditorManager.openFiles.firstOrNull { it.isValid && isZ80FileName(it.name) }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun assembleWithWorkspace(mainVf: VirtualFile, configuredExec: String): Z80AssemblyResult {
        var tempDir: File? = null
        try {
            val docManager = FileDocumentManager.getInstance()
            val tempPath = Files.createTempDirectory("z80asm_workspace")
            tempDir = tempPath.toFile()

            val projectFiles = DumbService.getInstance(project).runReadActionInSmartMode(Computable {
                Z80SymbolResolver.getAllProjectZ80VirtualFiles(project)
            })
            val allFiles = if (projectFiles.contains(mainVf)) projectFiles else (projectFiles + mainVf)

            var tempMainFile: File? = null
            val basePath = project.basePath
            val baseVf = if (basePath != null) LocalFileSystem.getInstance().findFileByPath(basePath) else null

            for (vf in allFiles) {
                if (!vf.isValid) continue
                val relPath = if (baseVf != null) {
                    VfsUtilCore.getRelativePath(vf, baseVf) ?: vf.name
                } else {
                    vf.name
                }
                val targetFile = File(tempDir, relPath)
                targetFile.parentFile?.mkdirs()

                val text = Z80SymbolResolver.runReadActionSafely {
                    val doc = docManager.getCachedDocument(vf) ?: docManager.getDocument(vf)
                    doc?.text ?: try { VfsUtilCore.loadText(vf) } catch (e: Exception) { "" }
                }
                targetFile.writeText(text)

                if (vf == mainVf || vf.name == mainVf.name) {
                    tempMainFile = targetFile
                }
            }

            if (tempMainFile == null || !tempMainFile.exists()) {
                tempMainFile = File(tempDir, mainVf.name)
                val text = Z80SymbolResolver.runReadActionSafely {
                    val doc = docManager.getCachedDocument(mainVf) ?: docManager.getDocument(mainVf)
                    doc?.text ?: try { VfsUtilCore.loadText(mainVf) } catch (e: Exception) { "" }
                }
                tempMainFile.writeText(text)
            }

            val includeDirs = listOfNotNull(tempDir, tempMainFile.parentFile)
            return Z80AssemblerService.assembleFile(
                mainFile = tempMainFile,
                includeDirs = includeDirs,
                executablePath = configuredExec
            )
        } catch (e: Exception) {
            LOG.warn("Workspace preparation error: ${e.message}", e)
            return Z80AssemblyResult(emptyMap(), listOf("Workspace error: ${e.message}"), false, mainVf.name)
        } finally {
            tempDir?.deleteRecursively()
        }
    }

    private fun restartDaemon() {
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) {
                Z80PlatformCompat.restartDaemon(project, "Z80 assembly results refreshed")
            }
        }
    }

    override fun dispose() {
        synchronized(scheduleLock) {
            scheduledTask?.cancel(true)
            scheduledTask = null
        }
        cachedAddresses = emptyMap()
    }

    companion object {
        fun getInstance(project: Project): Z80AddressCacheService {
            return project.getService(Z80AddressCacheService::class.java)
        }
    }
}
