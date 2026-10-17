package com.z80asm.plugin.documentation

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.HTMLEditorKitBuilder
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.ui.WrapLayout
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.event.ItemEvent
import javax.swing.BorderFactory
import javax.swing.DefaultComboBoxModel
import javax.swing.JEditorPane
import javax.swing.JPanel
import javax.swing.event.HyperlinkEvent

class Z80DocumentationToolWindowPanel(
    private val project: Project,
    parentDisposable: Disposable? = null
) : JPanel(BorderLayout()), Disposable {

    private val editorPane: JEditorPane = JEditorPane()
    private val symbolComboBox: ComboBox<String>
    private val autoSyncCheckBox: JBCheckBox = JBCheckBox("Auto-sync with Caret", true)
    private var currentSymbol: String? = null
    private var isUpdatingCombo = false

    init {
        if (parentDisposable != null) {
            Disposer.register(parentDisposable, this)
        }

        // Configure EditorPane for HTML rendering
        editorPane.contentType = "text/html"
        editorPane.isEditable = false
        editorPane.editorKit = HTMLEditorKitBuilder().withWordWrapViewFactory().build()
        editorPane.background = UIUtil.getPanelBackground()
        editorPane.margin = JBUI.insets(10)

        editorPane.addHyperlinkListener { e ->
            if (e.eventType == HyperlinkEvent.EventType.ACTIVATED) {
                val desc = e.description ?: return@addHyperlinkListener
                when {
                    desc.startsWith("http://") || desc.startsWith("https://") -> {
                        BrowserUtil.browse(desc)
                    }
                    desc.startsWith("sym:") -> {
                        val sym = desc.substring(4)
                        showDocumentation(sym, fromUserAction = true)
                    }
                    desc.startsWith("#") -> {
                        val sym = desc.substring(1)
                        showDocumentation(sym, fromUserAction = true)
                    }
                    Z80DocumentationLookup.isRecognizedSymbol(desc) -> {
                        showDocumentation(desc, fromUserAction = true)
                    }
                }
            }
        }

        // Top toolbar with automatic line-wrapping and alignment
        val topPanel = JPanel(WrapLayout(FlowLayout.LEFT, 6, 4))
        topPanel.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, JBColor.border()),
            JBUI.Borders.empty(4, 6)
        )
        topPanel.background = UIUtil.getPanelBackground()

        topPanel.add(JBLabel("Symbol:"))

        val allSymbols = listOf("-- Select Symbol --") + Z80DocumentationLookup.getAllSymbols()
        symbolComboBox = ComboBox(DefaultComboBoxModel(allSymbols.toTypedArray()))
        symbolComboBox.isEditable = true
        symbolComboBox.prototypeDisplayValue = "XXXXXXXXXX"

        symbolComboBox.addItemListener { e ->
            if (e.stateChange == ItemEvent.SELECTED && !isUpdatingCombo) {
                val selected = symbolComboBox.selectedItem?.toString()?.trim()
                if (!selected.isNullOrEmpty() && selected != "-- Select Symbol --") {
                    showDocumentation(selected, fromUserAction = true)
                }
            }
        }

        topPanel.add(symbolComboBox)
        topPanel.add(autoSyncCheckBox)

        add(topPanel, BorderLayout.NORTH)

        // Center scroll pane
        val scrollPane = JBScrollPane(editorPane)
        scrollPane.border = JBUI.Borders.empty()
        add(scrollPane, BorderLayout.CENTER)

        // Set initial content
        showWelcome()

        // Register listeners for real-time editor tracking
        setupEditorListeners()
    }

    fun showWelcome() {
        currentSymbol = null
        val styledHtml = wrapWithThemeStyling(Z80DocumentationLookup.getWelcomeHtml())
        editorPane.text = styledHtml
        editorPane.caretPosition = 0
    }

    fun showDocumentation(symbolName: String, fromUserAction: Boolean = false) {
        val trimmed = symbolName.trim()
        val docHtml = Z80DocumentationLookup.getHtmlDocumentation(trimmed)

        if (docHtml != null) {
            currentSymbol = trimmed
            val styledHtml = wrapWithThemeStyling(docHtml)
            editorPane.text = styledHtml
            editorPane.caretPosition = 0

            if (fromUserAction || symbolComboBox.selectedItem?.toString() != trimmed) {
                isUpdatingCombo = true
                try {
                    symbolComboBox.selectedItem = trimmed
                } finally {
                    isUpdatingCombo = false
                }
            }
        } else if (fromUserAction) {
            currentSymbol = null
            editorPane.text = wrapWithThemeStyling(
                "<html><body style='padding: 10px; font-family: sans-serif;'>" +
                "<h3>Symbol Not Found</h3>" +
                "<p>No documentation found for <code>${escapeHtml(trimmed)}</code>.</p>" +
                "</body></html>"
            )
            editorPane.caretPosition = 0
        }
    }

    private fun setupEditorListeners() {
        val connection = project.messageBus.connect(this)

        // Listen for active editor changes
        connection.subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, object : FileEditorManagerListener {
            override fun selectionChanged(event: FileEditorManagerEvent) {
                val file = event.newFile ?: return
                if (autoSyncCheckBox.isSelected && isZ80File(file)) {
                    val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return
                    checkCaretAndShowDoc(editor, editor.caretModel.offset)
                }
            }
        })

        // Listen for caret movements across all editors in this project
        EditorFactory.getInstance().eventMulticaster.addCaretListener(object : CaretListener {
            override fun caretPositionChanged(event: CaretEvent) {
                if (!autoSyncCheckBox.isSelected) return
                val editor = event.editor
                if (editor.project != project) return

                val virtualFile = FileDocumentManager.getInstance().getFile(editor.document) ?: return
                if (isZ80File(virtualFile)) {
                    checkCaretAndShowDoc(editor, event.caret?.offset ?: editor.caretModel.offset)
                }
            }
        }, this)

        // Check current selected editor on startup
        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed) return@invokeLater
            val selectedEditor = FileEditorManager.getInstance(project).selectedTextEditor
            if (selectedEditor != null) {
                val virtualFile = FileDocumentManager.getInstance().getFile(selectedEditor.document)
                if (virtualFile != null && isZ80File(virtualFile)) {
                    checkCaretAndShowDoc(selectedEditor, selectedEditor.caretModel.offset)
                }
            }
        }
    }

    private fun checkCaretAndShowDoc(editor: Editor, offset: Int) {
        val document = editor.document
        val text = document.text
        if (text.isEmpty() || offset < 0 || offset > text.length) return

        val symbol = extractSymbolAtOffset(text, offset) ?: return
        if (symbol == currentSymbol) return

        if (Z80DocumentationLookup.isRecognizedSymbol(symbol)) {
            showDocumentation(symbol, fromUserAction = false)
        }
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

        var word = text.substring(start, end + 1).trim()
        if (word.endsWith(":") && word.length > 1) {
            word = word.substring(0, word.length - 1).trim()
        }

        return if (word.isNotEmpty()) word else null
    }

    private fun isSymbolChar(c: Char): Boolean {
        return c.isLetterOrDigit() || c == '_' || c == '.' || c == '\''
    }

    private fun isZ80File(file: VirtualFile): Boolean {
        if (file.fileType == Z80FileType) return true
        val ext = file.extension?.lowercase()
        return ext == "z80" || ext == "asm" || ext == "asm80"
    }

    private fun wrapWithThemeStyling(htmlContent: String): String {
        val isDark = !JBColor.isBright()
        val textColor = if (isDark) "#DFE1E5" else "#1F2328"
        val headerColor = if (isDark) "#FFFFFF" else "#000000"
        val linkColor = if (isDark) "#58A6FF" else "#0969DA"
        val codeBg = if (isDark) "#2B2D30" else "#F6F8FA"
        val borderColor = if (isDark) "#4E5157" else "#D0D7DE"
        val tableHeaderBg = if (isDark) "#393B40" else "#EAECEF"

        val css = """
            <style>
                body {
                    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                    color: $textColor;
                    font-size: 12px;
                    line-height: 1.5;
                    margin: 8px;
                }
                h2, h3, h4 {
                    color: $headerColor;
                    margin-top: 8px;
                    margin-bottom: 6px;
                }
                a {
                    color: $linkColor;
                    text-decoration: none;
                }
                a:hover {
                    text-decoration: underline;
                }
                pre, code {
                    font-family: "JetBrains Mono", Menlo, Monaco, Consolas, "Courier New", monospace;
                    background-color: $codeBg;
                    border-radius: 4px;
                    font-size: 11px;
                }
                pre {
                    padding: 8px;
                    border: 1px solid $borderColor;
                    overflow-x: auto;
                }
                code {
                    padding: 2px 4px;
                }
                table {
                    border-collapse: collapse;
                    width: 100%;
                    margin-top: 6px;
                    margin-bottom: 8px;
                    border: 1px solid $borderColor;
                }
                th {
                    background-color: $tableHeaderBg;
                    border: 1px solid $borderColor;
                    padding: 4px 6px;
                    font-weight: bold;
                    text-align: left;
                }
                td {
                    border: 1px solid $borderColor;
                    padding: 4px 6px;
                }
                .definition {
                    margin-bottom: 8px;
                }
                .content {
                    margin-top: 4px;
                }
            </style>
        """.trimIndent()

        return if (htmlContent.contains("<html>", ignoreCase = true)) {
            htmlContent.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>$css")
                .let { if (!it.contains(css)) it.replaceFirst(Regex("<html>", RegexOption.IGNORE_CASE), "<html><head>$css</head>") else it }
        } else {
            "<html><head>$css</head><body>$htmlContent</body></html>"
        }
    }

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    override fun dispose() {
        // Cleaned up via Disposer
    }
}
