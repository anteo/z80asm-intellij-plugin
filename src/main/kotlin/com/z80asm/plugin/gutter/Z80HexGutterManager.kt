package com.z80asm.plugin.gutter

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.assembler.Z80AssemblerService
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.util.Collections
import java.util.WeakHashMap

@Service(Service.Level.PROJECT)
class Z80HexGutterManager(private val project: Project) : Disposable {

    private val registeredEditors = Collections.synchronizedMap(WeakHashMap<Editor, Z80HexGutterProvider>())
    private val registeredListeners = Collections.synchronizedMap(WeakHashMap<Document, DocumentListener>())

    init {
        val assemblerService = Z80AssemblerService.getInstance(project)
        assemblerService.addAssemblyListener {
            updateAllGutterVisuals()
        }
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed) {
                refreshAllEditors()
            }
        }
    }

    fun isZ80File(file: VirtualFile?): Boolean {
        if (file == null) return false
        if (file.fileType == Z80FileType) return true
        val ext = file.extension?.lowercase()
        return ext == "z80" || ext == "asm" || ext == "asm80" || ext == "inc" || ext == "s" || ext == "a80"
    }

    fun attachToEditor(editor: Editor) {
        if (editor.isDisposed || project.isDisposed) return

        val file = getVirtualFile(editor) ?: return
        if (!isZ80File(file)) return

        val settings = Z80ProjectSettings.getInstance(project)
        val assemblerService = Z80AssemblerService.getInstance(project)

        if (!settings.enableGutter || !assemblerService.isAvailable()) {
            detachFromEditor(editor)
            return
        }

        if (registeredEditors.containsKey(editor)) {
            if (assemblerService.getFileLines(file) == null) {
                assemblerService.requestAssembly(file, editor.document.text, delayMs = 0)
            }
            return
        }

        val provider = Z80HexGutterProvider(file, assemblerService)
        registeredEditors[editor] = provider
        editor.gutter.registerTextAnnotation(provider)

        val doc = editor.document
        if (!registeredListeners.containsKey(doc)) {
            val listener = object : DocumentListener {
                override fun documentChanged(event: DocumentEvent) {
                    val currentSettings = Z80ProjectSettings.getInstance(project)
                    val currentAssembler = Z80AssemblerService.getInstance(project)
                    if (currentSettings.enableGutter && currentAssembler.isAvailable()) {
                        FileDocumentManager.getInstance().saveDocument(doc)
                        currentAssembler.requestAssembly(file, doc.text)
                    }
                }
            }
            doc.addDocumentListener(listener, this)
            registeredListeners[doc] = listener
        }

        assemblerService.requestAssembly(file, editor.document.text, delayMs = 0)
    }

    fun detachFromEditor(editor: Editor) {
        val provider = registeredEditors.remove(editor) ?: return
        try {
            editor.gutter.closeTextAnnotations(listOf(provider))
        } catch (e: Exception) {
            // In case editor or gutter was already disposed
        }
        repaintEditorGutter(editor)
    }

    fun refreshAllEditors() {
        if (project.isDisposed) return

        val settings = Z80ProjectSettings.getInstance(project)
        val assemblerService = Z80AssemblerService.getInstance(project)
        assemblerService.resetAvailabilityCache()

        val shouldEnable = settings.enableGutter && assemblerService.isAvailable()

        val allEditors = EditorFactory.getInstance().allEditors
        for (editor in allEditors) {
            if (editor.project == project) {
                val file = getVirtualFile(editor)
                if (isZ80File(file)) {
                    if (shouldEnable) {
                        if (!registeredEditors.containsKey(editor)) {
                            attachToEditor(editor)
                        } else {
                            file?.let { assemblerService.requestAssembly(it, editor.document.text, delayMs = 0) }
                        }
                    } else {
                        detachFromEditor(editor)
                    }
                }
            }
        }
    }

    fun updateAllGutterVisuals() {
        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed) return@invokeLater
            val editorsCopy = synchronized(registeredEditors) { registeredEditors.keys.toList() }
            for (editor in editorsCopy) {
                if (!editor.isDisposed) {
                    repaintEditorGutter(editor)
                }
            }
        }
    }

    private fun repaintEditorGutter(editor: Editor) {
        val gutterEx = (editor as? EditorEx)?.gutterComponentEx
        gutterEx?.revalidateMarkup()
        gutterEx?.revalidate()
        gutterEx?.repaint()
    }

    private fun getVirtualFile(editor: Editor): VirtualFile? {
        return (editor as? EditorEx)?.virtualFile
            ?: FileDocumentManager.getInstance().getFile(editor.document)
    }

    override fun dispose() {
        val copy = synchronized(registeredEditors) { registeredEditors.keys.toList() }
        for (editor in copy) {
            detachFromEditor(editor)
        }
        registeredEditors.clear()
        registeredListeners.clear()
    }

    companion object {
        fun getInstance(project: Project): Z80HexGutterManager {
            return project.getService(Z80HexGutterManager::class.java)
        }
    }
}
