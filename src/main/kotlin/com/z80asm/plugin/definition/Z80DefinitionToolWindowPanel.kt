package com.z80asm.plugin.definition

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.HTMLEditorKitBuilder
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.navigation.Z80SymbolDefinition
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.navigation.Z80SymbolType
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.awt.BorderLayout
import java.awt.Color
import java.awt.FlowLayout
import java.awt.Font
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JEditorPane
import javax.swing.JPanel

class Z80DefinitionToolWindowPanel(
    private val project: Project,
    parentDisposable: Disposable? = null
) : JPanel(BorderLayout()), Disposable {

    private val headerPanel = JPanel(BorderLayout())
    private val symbolInfoLabel = JBLabel("No definition selected")
    private val locationLabel = JBLabel("")
    private val topFileButton = JButton("Top: Auto")
    private val openInEditorButton = JButton("Open in Editor")
    private val autoSyncCheckBox = JBCheckBox("Auto-sync with Caret", true)

    private val centerContainer = JPanel(BorderLayout())
    private val placeholderPane = JEditorPane()

    private var currentEditor: Editor? = null
    private var currentDocument: Document? = null
    private var currentVirtualFile: VirtualFile? = null
    private var currentTargetElement: PsiElement? = null
    private var currentSymbolName: String? = null
    private var currentDefinition: Z80SymbolDefinition? = null
    private var isDisposed: Boolean = false

    init {
        if (parentDisposable != null) {
            Disposer.register(parentDisposable, this)
        }

        setupUI()
        setupEditorListeners()
        updateTopFileDisplay()
        showPlaceholder()
    }

    private fun setupUI() {
        // --- Header Panel (Special Definition View Banner) ---
        headerPanel.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, JBColor.border()),
            JBUI.Borders.empty(6, 10)
        )
        headerPanel.background = UIUtil.getPanelBackground()

        val leftInfoPanel = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2))
        leftInfoPanel.isOpaque = false

        val badgeLabel = JBLabel(" DEFINITION VIEW ")
        badgeLabel.font = badgeLabel.font.deriveFont(Font.BOLD, 10.5f)
        badgeLabel.foreground = JBColor(Color(0x1D, 0x4E, 0xD8), Color(0x93, 0xC5, 0xFD))
        badgeLabel.background = JBColor(Color(0xDB, 0xEA, 0xFE), Color(0x1E, 0x29, 0x3B))
        badgeLabel.isOpaque = true
        badgeLabel.border = JBUI.Borders.empty(2, 4)

        val liveBadge = JBLabel(" LIVE EDIT ")
        liveBadge.font = liveBadge.font.deriveFont(Font.BOLD, 10.5f)
        liveBadge.foreground = JBColor(Color(0x04, 0x78, 0x57), Color(0x6E, 0xEE, 0xBB))
        liveBadge.background = JBColor(Color(0xD1, 0xFA, 0xE5), Color(0x06, 0x4E, 0x3B))
        liveBadge.isOpaque = true
        liveBadge.border = JBUI.Borders.empty(2, 4)

        symbolInfoLabel.font = symbolInfoLabel.font.deriveFont(Font.BOLD)
        locationLabel.foreground = JBColor.GRAY

        leftInfoPanel.add(badgeLabel)
        leftInfoPanel.add(liveBadge)
        leftInfoPanel.add(symbolInfoLabel)
        leftInfoPanel.add(locationLabel)

        val rightControlsPanel = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 2))
        rightControlsPanel.isOpaque = false

        topFileButton.isFocusable = false
        topFileButton.toolTipText = "Click to select or change the Top / Main assembly file for project-wide include resolution."
        topFileButton.addActionListener {
            chooseTopFile()
        }

        openInEditorButton.isFocusable = false
        openInEditorButton.isEnabled = false
        openInEditorButton.addActionListener {
            navigateToCurrentDefinition()
        }

        rightControlsPanel.add(topFileButton)
        rightControlsPanel.add(autoSyncCheckBox)
        rightControlsPanel.add(openInEditorButton)

        headerPanel.add(leftInfoPanel, BorderLayout.WEST)
        headerPanel.add(rightControlsPanel, BorderLayout.EAST)
        add(headerPanel, BorderLayout.NORTH)

        // --- Center Container ---
        placeholderPane.contentType = "text/html"
        placeholderPane.isEditable = false
        placeholderPane.editorKit = HTMLEditorKitBuilder().withWordWrapViewFactory().build()
        placeholderPane.background = UIUtil.getPanelBackground()
        placeholderPane.margin = JBUI.insets(12)

        val scrollPlaceholder = JBScrollPane(placeholderPane)
        scrollPlaceholder.border = JBUI.Borders.empty()
        centerContainer.add(scrollPlaceholder, BorderLayout.CENTER)

        add(centerContainer, BorderLayout.CENTER)
    }

    fun updateTopFileDisplay() {
        val settings = Z80ProjectSettings.getInstance(project)
        val configured = settings.getMainVirtualFile()
        if (configured != null) {
            topFileButton.text = "Top: ${configured.name}"
        } else {
            val autoTop = Z80SymbolResolver.findTopFile(project, getActivePsiFile())
            val name = autoTop?.name ?: "None"
            topFileButton.text = "Top: Auto ($name)"
        }
    }

    private fun chooseTopFile() {
        val descriptor = FileChooserDescriptorFactory.createSingleFileDescriptor().withFileFilter { file ->
            Z80SymbolResolver.isZ80VirtualFile(file)
        }
        descriptor.title = "Select Main / Top Z80 Assembly File"
        descriptor.description = "Choose the root assembly file that imports all other modules."

        val currentVf = Z80ProjectSettings.getInstance(project).getMainVirtualFile()
        val chosen = FileChooser.chooseFile(descriptor, project, currentVf)
        if (chosen != null) {
            Z80ProjectSettings.getInstance(project).setMainFile(chosen)
            updateTopFileDisplay()
            // Refresh definition for current caret
            val editor = FileEditorManager.getInstance(project).selectedTextEditor
            if (editor != null && editor != currentEditor) {
                checkCaretAndShowDefinition(editor, editor.caretModel.offset)
            }
        }
    }

    fun showPlaceholder(message: String? = null) {
        val bgHex = colorToHex(UIUtil.getPanelBackground())
        val fgHex = colorToHex(UIUtil.getLabelForeground())
        val commentHex = colorToHex(JBColor.GRAY)
        val linkHex = colorToHex(JBColor(Color(0x02, 0x84, 0xC7), Color(0x38, 0xBD, 0xF8)))

        val infoText = message ?: "Place the caret on a label, macro, equate, data definition, or include line in any Z80 file to view and edit its source in real-time."

        placeholderPane.text = """
            <html>
            <body style='background-color: $bgHex; color: $fgHex; font-family: sans-serif; padding: 14px;'>
                <div style='margin-bottom: 12px;'>
                    <h3 style='margin: 0 0 6px 0; color: $linkHex;'>Z80 Definition View</h3>
                    <p style='color: $commentHex; margin: 0 0 10px 0;'>Interactive, live-synchronized definition viewer and editor.</p>
                </div>
                <div style='background-color: ${colorToHex(JBColor(0xF1F5F9, 0x1E293B))}; padding: 10px; border-radius: 4px; border-left: 3px solid $linkHex;'>
                    <p style='margin: 0;'>$infoText</p>
                </div>
                <ul style='color: $commentHex; margin-top: 14px; padding-left: 18px;'>
                    <li><b>Labels:</b> Jump & call targets (e.g. <code>loop:</code>, <code>start:</code>)</li>
                    <li><b>Macros:</b> Macro definitions (e.g. <code>macro MY_MACRO</code>)</li>
                    <li><b>Equates:</b> Constants & expressions (e.g. <code>SCREEN equ 0x4000</code>)</li>
                    <li><b>Data:</b> Byte and word tables (e.g. <code>db</code>, <code>dw</code>, <code>ds</code>)</li>
                    <li><b>Imports:</b> Opening include directives (e.g. <code>include "defs.asm"</code>)</li>
                    <li><b>Cross-Module:</b> Full resolution across Top File and imported sibling files.</li>
                    <li><b>Live Editing:</b> Any modifications made directly update the source file in real-time.</li>
                </ul>
            </body>
            </html>
        """.trimIndent()
        placeholderPane.caretPosition = 0

        symbolInfoLabel.text = "No definition selected"
        locationLabel.text = ""
        openInEditorButton.isEnabled = false

        if (currentEditor != null) {
            releaseCurrentEditor()
            centerContainer.removeAll()
            val scrollPlaceholder = JBScrollPane(placeholderPane)
            scrollPlaceholder.border = JBUI.Borders.empty()
            centerContainer.add(scrollPlaceholder, BorderLayout.CENTER)
            centerContainer.revalidate()
            centerContainer.repaint()
        }
    }

    fun showDefinition(symbolName: String, file: PsiFile? = null) {
        val activeFile = file ?: getActivePsiFile()

        // 1. Direct file reference check
        val fileRef = Z80SymbolResolver.findFileReference(project, activeFile, symbolName)
        if (fileRef != null) {
            showDefinition(fileRef, fileRef.name, Z80SymbolType.FILE)
            return
        }

        // 2. Symbol definitions search (including cross-module include hierarchy)
        val defs = Z80SymbolResolver.findSymbolDefinitions(project, activeFile, symbolName)
        if (defs.isNotEmpty()) {
            val def = defs.first()
            showDefinition(def.element, def.name, def.type, def)
        } else {
            showPlaceholder("No definition found for symbol <b>${escapeHtml(symbolName)}</b>.")
        }
    }

    fun showDefinition(
        element: PsiElement,
        symbolName: String,
        symbolType: Z80SymbolType? = null,
        definition: Z80SymbolDefinition? = null
    ) {
        if (project.isDisposed) return

        val targetPsiFile = element.containingFile ?: if (element is PsiFile) element else null
        val virtualFile = targetPsiFile?.virtualFile ?: return
        val document = FileDocumentManager.getInstance().getDocument(virtualFile)
            ?: PsiDocumentManager.getInstance(project).getDocument(targetPsiFile)
            ?: return

        currentTargetElement = element
        currentSymbolName = symbolName
        currentDefinition = definition
        currentVirtualFile = virtualFile

        val targetOffset = element.textOffset.coerceIn(0, document.textLength)
        val lineNumber = document.getLineNumber(targetOffset) + 1

        val typeName = symbolType?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Symbol"
        symbolInfoLabel.text = "$typeName: $symbolName"
        locationLabel.text = "(${virtualFile.name}:$lineNumber)"
        openInEditorButton.isEnabled = true

        if (ApplicationManager.getApplication().isDispatchThread) {
            ensureEditorForDocument(document, virtualFile, targetOffset)
        } else {
            ApplicationManager.getApplication().invokeLater {
                if (isDisposed || project.isDisposed) return@invokeLater
                ensureEditorForDocument(document, virtualFile, targetOffset)
            }
        }
    }

    private fun ensureEditorForDocument(document: Document, virtualFile: VirtualFile, targetOffset: Int) {
        if (isDisposed || project.isDisposed) return

        if (currentDocument != document || currentEditor == null) {
            releaseCurrentEditor()

            val editor = EditorFactory.getInstance().createEditor(document, project, Z80FileType, false)
            editor.settings.isLineNumbersShown = true
            editor.settings.isFoldingOutlineShown = true
            editor.settings.isLineMarkerAreaShown = true
            editor.settings.isIndentGuidesShown = true
            editor.settings.isVirtualSpace = false
            editor.settings.isWheelFontChangeEnabled = false
            editor.settings.additionalLinesCount = 3

            currentEditor = editor
            currentDocument = document
            currentVirtualFile = virtualFile

            val editorContainer = JPanel(BorderLayout())
            editorContainer.border = BorderFactory.createMatteBorder(1, 0, 0, 0, JBColor.border())
            editorContainer.add(editor.component, BorderLayout.CENTER)

            centerContainer.removeAll()
            centerContainer.add(editorContainer, BorderLayout.CENTER)
            centerContainer.revalidate()
            centerContainer.repaint()
        }

        val editor = currentEditor ?: return
        val safeOffset = targetOffset.coerceIn(0, document.textLength)
        editor.caretModel.moveToOffset(safeOffset)
        editor.scrollingModel.scrollToCaret(ScrollType.CENTER)
    }

    private fun navigateToCurrentDefinition() {
        val elem = currentTargetElement
        if (elem is Navigatable && elem.canNavigate()) {
            elem.navigate(true)
            return
        }

        val vf = currentVirtualFile ?: return
        val doc = currentDocument ?: return
        val offset = currentTargetElement?.textOffset ?: 0
        val line = doc.getLineNumber(offset.coerceIn(0, doc.textLength))
        val col = offset - doc.getLineStartOffset(line)

        val descriptor = OpenFileDescriptor(project, vf, line, col)
        if (descriptor.canNavigate()) {
            descriptor.navigate(true)
        }
    }

    private fun setupEditorListeners() {
        val connection = project.messageBus.connect(this)

        connection.subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, object : FileEditorManagerListener {
            override fun selectionChanged(event: FileEditorManagerEvent) {
                val file = event.newFile ?: return
                if (autoSyncCheckBox.isSelected && isZ80File(file)) {
                    updateTopFileDisplay()
                    val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
                    if (editor != currentEditor) {
                        checkCaretAndShowDefinition(editor, editor.caretModel.offset)
                    }
                }
            }
        })

        EditorFactory.getInstance().eventMulticaster.addCaretListener(object : CaretListener {
            override fun caretPositionChanged(event: CaretEvent) {
                if (!autoSyncCheckBox.isSelected) return
                val editor = event.editor
                if (editor == currentEditor || editor.project != project) return

                val virtualFile = FileDocumentManager.getInstance().getFile(editor.document) ?: return
                if (isZ80File(virtualFile)) {
                    checkCaretAndShowDefinition(editor, event.caret?.offset ?: editor.caretModel.offset)
                }
            }
        }, this)

        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed) return@invokeLater
            val selectedEditor = FileEditorManager.getInstance(project).selectedTextEditor
            if (selectedEditor != null && selectedEditor != currentEditor) {
                val virtualFile = FileDocumentManager.getInstance().getFile(selectedEditor.document)
                if (virtualFile != null && isZ80File(virtualFile)) {
                    checkCaretAndShowDefinition(selectedEditor, selectedEditor.caretModel.offset)
                }
            }
        }
    }

    private fun checkCaretAndShowDefinition(editor: Editor, offset: Int) {
        val document = editor.document
        val text = document.text
        if (text.isEmpty() || offset < 0 || offset > text.length) return

        val psiFile = getPsiFile(editor) ?: return

        // 1. Check if caret is on an include directive line or file reference
        val includeTarget = Z80SymbolResolver.findIncludeAtOffset(psiFile, offset)
        if (includeTarget != null) {
            val fileName = includeTarget.name
            if (!fileName.equals(currentSymbolName, ignoreCase = true) || currentEditor == null) {
                showDefinition(includeTarget, fileName, Z80SymbolType.FILE)
            }
            return
        }

        val elementAtOffset = psiFile.findElementAt(offset.coerceIn(0, (text.length - 1).coerceAtLeast(0)))
        if (elementAtOffset != null) {
            val elementText = elementAtOffset.text
            val cleanPath = elementText.trim('\"', '\'', '<', '>', ' ', '\t')
            if (cleanPath.isNotEmpty() && (cleanPath.endsWith(".z80") || cleanPath.endsWith(".asm") || cleanPath.endsWith(".asm80") || cleanPath.endsWith(".inc") || cleanPath.contains("."))) {
                val targetFile = Z80SymbolResolver.findFileReference(project, psiFile, cleanPath)
                if (targetFile != null) {
                    val fileName = targetFile.name
                    if (!fileName.equals(currentSymbolName, ignoreCase = true) || currentEditor == null) {
                        showDefinition(targetFile, fileName, Z80SymbolType.FILE)
                    }
                    return
                }
            }
        }

        // 2. Extract symbol at caret
        val symbolName = extractSymbolAtOffset(text, offset) ?: return
        if (symbolName.equals(currentSymbolName, ignoreCase = true) && currentEditor != null) {
            return
        }

        val definitions = Z80SymbolResolver.findSymbolDefinitions(project, psiFile, symbolName)
        if (definitions.isNotEmpty()) {
            val def = definitions.first()
            showDefinition(def.element, def.name, def.type, def)
        }
    }

    private fun getPsiFile(editor: Editor): PsiFile? {
        val virtualFile = FileDocumentManager.getInstance().getFile(editor.document) ?: return null
        return PsiManager.getInstance(project).findFile(virtualFile)
    }

    private fun getActivePsiFile(): PsiFile? {
        val selectedEditor = FileEditorManager.getInstance(project).selectedTextEditor ?: return null
        return getPsiFile(selectedEditor)
    }

    private fun extractSymbolAtOffset(text: String, offset: Int): String? {
        val len = text.length
        if (len == 0) return null

        var pos = offset.coerceIn(0, len - 1)

        // If sitting on whitespace or delimiter, look 1 char to the left
        if (pos > 0 && !isSymbolChar(text[pos]) && isSymbolChar(text[pos - 1])) {
            pos--
        }

        if (!isSymbolChar(text[pos])) return null

        var start = pos
        while (start > 0 && isSymbolChar(text[start - 1])) {
            start--
        }

        var end = pos
        while (end < len - 1 && isSymbolChar(text[end + 1])) {
            end++
        }

        val raw = text.substring(start, end + 1).trim()
        val symbol = raw.removeSuffix(":").trim()
        return if (symbol.isNotEmpty()) symbol else null
    }

    private fun isSymbolChar(c: Char): Boolean {
        return c.isLetterOrDigit() || c == '_' || c == '.' || c == '@' || c == '?' || c == '#' || c == '$' || c == '\''
    }

    private fun isZ80File(file: VirtualFile): Boolean {
        return Z80SymbolResolver.isZ80VirtualFile(file)
    }

    private fun releaseCurrentEditor() {
        if (currentEditor != null) {
            EditorFactory.getInstance().releaseEditor(currentEditor!!)
            currentEditor = null
            currentDocument = null
            currentVirtualFile = null
            currentTargetElement = null
            currentSymbolName = null
            currentDefinition = null
        }
    }

    override fun dispose() {
        isDisposed = true
        releaseCurrentEditor()
    }

    private fun colorToHex(color: Color): String {
        return String.format("#%02x%02x%02x", color.red, color.green, color.blue)
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}
