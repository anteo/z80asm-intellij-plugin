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
import com.intellij.ui.jcef.JBCefApp
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.event.ItemEvent
import javax.swing.BorderFactory
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JPanel

class Z80DocumentationToolWindowPanel(
    private val project: Project,
    parentDisposable: Disposable? = null
) : JPanel(BorderLayout()), Disposable {

    data class PlatformOption(val id: String, val displayName: String) {
        override fun toString(): String = displayName
    }

    private val platformComboBox: ComboBox<PlatformOption>
    private val categoryComboBox: ComboBox<String>
    private val symbolComboBox: ComboBox<String>
    private val autoSyncCheckBox: JBCheckBox = JBCheckBox("Auto-sync with Caret", true)
    private val homeButton: JButton = JButton("Overview")
    private var currentSymbol: String? = null
    private var isUpdatingCombos = false
    private val documentationBrowser: Z80DocumentationBrowser?

    init {
        if (parentDisposable != null) {
            Disposer.register(parentDisposable, this)
        }

        documentationBrowser = if (JBCefApp.isSupported()) Z80DocumentationBrowser(this, ::handleHyperlink) else null

        // 1. Platform selector - core Z80, every bundled platform manual, then "all"
        val platformOptions = mutableListOf(PlatformOption("core", "Core Z80"))
        Z80PlatformDocsRegistry.getAllPlatforms().forEach { platform ->
            platformOptions.add(PlatformOption(platform.id, platform.name))
        }
        platformOptions.add(PlatformOption("all", "All Platforms"))
        platformComboBox = ComboBox(DefaultComboBoxModel(platformOptions.toTypedArray()))
        platformComboBox.isFocusable = false

        // 2. Category selector
        categoryComboBox = ComboBox(DefaultComboBoxModel(arrayOf("All Categories")))
        categoryComboBox.isFocusable = false

        // 3. Topic / Symbol search combo
        symbolComboBox = ComboBox(DefaultComboBoxModel(arrayOf("-- Select Topic --")))
        symbolComboBox.isEditable = true
        symbolComboBox.prototypeDisplayValue = "XXXXXXXXXXXXXXXXXXXX"

        // Initialize platform from project settings if set
        val targetPlat = Z80ProjectSettings.getInstance(project).targetPlatform
        for (i in 0 until platformComboBox.itemCount) {
            if (platformComboBox.getItemAt(i).id.equals(targetPlat, ignoreCase = true)) {
                platformComboBox.selectedIndex = i
                break
            }
        }

        updateCategoryModel()
        updateSymbolModel()

        // Listeners
        platformComboBox.addItemListener { e ->
            if (e.stateChange == ItemEvent.SELECTED && !isUpdatingCombos) {
                isUpdatingCombos = true
                try {
                    updateCategoryModel()
                    updateSymbolModel()
                } finally {
                    isUpdatingCombos = false
                }
                showWelcome(getSelectedPlatformId())
            }
        }

        categoryComboBox.addItemListener { e ->
            if (e.stateChange == ItemEvent.SELECTED && !isUpdatingCombos) {
                isUpdatingCombos = true
                try {
                    updateSymbolModel()
                } finally {
                    isUpdatingCombos = false
                }
            }
        }

        symbolComboBox.addItemListener { e ->
            if (e.stateChange == ItemEvent.SELECTED && !isUpdatingCombos) {
                val selected = symbolComboBox.selectedItem?.toString()?.trim()
                if (!selected.isNullOrEmpty() && selected != "-- Select Topic --" && selected != "-- Select Symbol --") {
                    showDocumentation(selected, fromUserAction = true)
                }
            }
        }

        homeButton.isFocusable = false
        homeButton.addActionListener {
            showWelcome(getSelectedPlatformId())
        }

        add(createToolbar(), BorderLayout.NORTH)

        if (documentationBrowser != null) {
            add(documentationBrowser.component, BorderLayout.CENTER)
            showWelcome(getSelectedPlatformId())
            setupEditorListeners()
        } else {
            add(JBLabel("Z80 Documentation requires a JetBrains Runtime with JCEF.").apply {
                border = JBUI.Borders.empty(10)
                verticalAlignment = JBLabel.TOP
            }, BorderLayout.CENTER)
        }
    }

    private fun createToolbar(): JPanel {
        val toolbar = JPanel(GridBagLayout())
        toolbar.border = BorderFactory.createCompoundBorder(
            JBUI.Borders.customLine(JBColor.border(), 0, 0, 1, 0),
            JBUI.Borders.empty(8, 10)
        )
        toolbar.background = UIUtil.getPanelBackground()

        val selectors = listOf(
            "Platform:" to platformComboBox,
            "Category:" to categoryComboBox,
            "Topic / Symbol:" to symbolComboBox
        )
        for ((row, field) in selectors.withIndex()) {
            val (name, selector) = field
            val label = JBLabel(name).apply { labelFor = selector }
            toolbar.add(label, GridBagConstraints().apply {
                gridx = 0
                gridy = row
                anchor = GridBagConstraints.LINE_START
                insets = JBUI.insets(0, 0, 4, 8)
            })
            toolbar.add(selector, GridBagConstraints().apply {
                gridx = 1
                gridy = row
                weightx = 1.0
                fill = GridBagConstraints.HORIZONTAL
                insets = JBUI.insetsBottom(4)
            })
        }

        val actions = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
            isOpaque = false
            add(homeButton, BorderLayout.LINE_START)
            add(autoSyncCheckBox, BorderLayout.CENTER)
        }
        toolbar.add(actions, GridBagConstraints().apply {
            gridx = 0
            gridy = selectors.size
            gridwidth = GridBagConstraints.REMAINDER
            fill = GridBagConstraints.HORIZONTAL
        })
        return toolbar
    }

    fun getSelectedPlatformId(): String {
        return (platformComboBox.selectedItem as? PlatformOption)?.id ?: "core"
    }

    fun setSelectedPlatformId(platformId: String) {
        for (i in 0 until platformComboBox.itemCount) {
            val item = platformComboBox.getItemAt(i)
            if (item.id.equals(platformId, ignoreCase = true)) {
                if (platformComboBox.selectedIndex != i) {
                    platformComboBox.selectedIndex = i
                }
                break
            }
        }
    }

    private fun updateCategoryModel() {
        val platformId = getSelectedPlatformId()
        val categories = mutableListOf("All Categories")

        if (platformId == "core") {
            categories.addAll(listOf("Instructions", "Registers", "Directives", "Condition Codes"))
        } else if (platformId == "all") {
            categories.addAll(listOf("Core Z80") + Z80PlatformDocsRegistry.getAllPlatforms().map { it.name })
        } else {
            val platform = Z80PlatformDocsRegistry.getPlatform(platformId)
            if (platform != null) {
                categories.addAll(platform.categories.map { it.name })
            }
        }

        categoryComboBox.model = DefaultComboBoxModel(categories.toTypedArray())
    }

    private fun updateSymbolModel() {
        val platformId = getSelectedPlatformId()
        val selectedCategory = categoryComboBox.selectedItem?.toString() ?: "All Categories"
        val symbols = mutableListOf("-- Select Topic --")

        if (platformId == "core") {
            when (selectedCategory) {
                "Instructions" -> symbols.addAll(Z80InstructionDocs.getAllMnemonics())
                "Registers" -> symbols.addAll(Z80RegisterDocs.getAllRegisters())
                "Directives" -> symbols.addAll(Z80DirectiveDocs.getAllDirectives().map { if (it.startsWith(".")) it else ".$it" })
                "Condition Codes" -> symbols.addAll(Z80ConditionCodeDocs.getAllConditionCodes())
                else -> symbols.addAll(Z80DocumentationLookup.getAllSymbols("core"))
            }
        } else if (platformId == "all") {
            if (selectedCategory == "Core Z80") {
                symbols.addAll(Z80DocumentationLookup.getAllSymbols("core"))
            } else if (selectedCategory != "All Categories") {
                val plat = Z80PlatformDocsRegistry.getAllPlatforms().firstOrNull { it.name.equals(selectedCategory, ignoreCase = true) }
                if (plat != null) {
                    symbols.addAll(plat.getAllTopics().map { it.title })
                }
            } else {
                symbols.addAll(Z80DocumentationLookup.getAllSymbols("all"))
            }
        } else {
            val platform = Z80PlatformDocsRegistry.getPlatform(platformId)
            if (platform != null) {
                if (selectedCategory != "All Categories") {
                    val cat = platform.categories.firstOrNull { it.name.equals(selectedCategory, ignoreCase = true) }
                    if (cat != null) {
                        symbols.addAll(cat.topics.map { it.title })
                    }
                } else {
                    symbols.addAll(platform.getAllTopics().map { it.title })
                }
            }
        }

        symbolComboBox.model = DefaultComboBoxModel(symbols.toTypedArray())
    }

    fun showWelcome(platformId: String? = null) {
        currentSymbol = null
        documentationBrowser?.showPage(Z80DocumentationLookup.getWelcomeHtml(platformId ?: getSelectedPlatformId()))
    }

    fun showDocumentation(symbolName: String, fromUserAction: Boolean = false) {
        val browser = documentationBrowser ?: return
        val trimmed = symbolName.trim()
        if (trimmed.isEmpty()) return

        val preferredPlat = getSelectedPlatformId()

        // 1. Check Platform Topic
        val platformMatch = Z80PlatformDocsRegistry.findTopic(trimmed, preferredPlat)
        if (platformMatch != null) {
            val (platform, topic) = platformMatch
            currentSymbol = topic.title
            browser.showPage(topic.htmlContent)

            syncCombosForTopic(platform.id, topic.title)
            return
        }

        // 2. Check Core Z80 Documentation
        val docHtml = Z80DocumentationLookup.getHtmlDocumentation(trimmed, preferredPlat)
        if (docHtml != null) {
            currentSymbol = trimmed
            browser.showPage(docHtml)

            syncCombosForSymbol(trimmed)
            return
        }

        // 3. Fallback when user triggered explicit search
        if (fromUserAction) {
            currentSymbol = null
            browser.showPage(
                "<h3>Topic / Symbol Not Found</h3>" +
                "<p>No documentation found for <code>${escapeHtml(trimmed)}</code>.</p>" +
                "<p>You can browse topics using the Platform and Category dropdowns above, or return to <a href='plat:welcome'><b>Documentation Overview</b></a>.</p>"
            )
        }
    }

    private fun syncCombosForTopic(platformId: String, topicTitle: String) {
        isUpdatingCombos = true
        try {
            setSelectedPlatformId(platformId)
            updateCategoryModel()
            updateSymbolModel()

            for (i in 0 until symbolComboBox.itemCount) {
                val item = symbolComboBox.getItemAt(i)
                if (item.equals(topicTitle, ignoreCase = true)) {
                    symbolComboBox.selectedIndex = i
                    break
                }
            }
        } finally {
            isUpdatingCombos = false
        }
    }

    private fun syncCombosForSymbol(symbol: String) {
        val platId = getSelectedPlatformId()
        if (platId != "core" && platId != "all") {
            isUpdatingCombos = true
            try {
                setSelectedPlatformId("core")
                updateCategoryModel()
                updateSymbolModel()
            } finally {
                isUpdatingCombos = false
            }
        }

        isUpdatingCombos = true
        try {
            for (i in 0 until symbolComboBox.itemCount) {
                val item = symbolComboBox.getItemAt(i)
                if (item.equals(symbol, ignoreCase = true)) {
                    symbolComboBox.selectedIndex = i
                    break
                }
            }
        } finally {
            isUpdatingCombos = false
        }
    }

    private fun handleHyperlink(desc: String) {
        when {
            desc.startsWith("http://") || desc.startsWith("https://") -> {
                BrowserUtil.browse(desc)
            }
            desc.startsWith("plat:") -> {
                val parts = desc.substring(5).split(":")
                if (parts.size >= 2) {
                    val platformId = parts[0]
                    val topicId = parts[1]
                    val topic = Z80PlatformDocsRegistry.getTopic(platformId, topicId)
                    if (topic != null) {
                        currentSymbol = topic.title
                        documentationBrowser?.showPage(topic.htmlContent)
                        syncCombosForTopic(platformId, topic.title)
                    } else {
                        showDocumentation(topicId, fromUserAction = true)
                    }
                } else if (parts.size == 1) {
                    val platformId = parts[0]
                    if (platformId == "welcome") {
                        showWelcome("core")
                    } else {
                        setSelectedPlatformId(platformId)
                        showWelcome(platformId)
                    }
                }
            }
            desc.startsWith("topic:") -> {
                val topicId = desc.substring(6)
                showDocumentation(topicId, fromUserAction = true)
            }
            desc.startsWith("sym:") -> {
                val sym = desc.substring(4)
                showDocumentation(sym, fromUserAction = true)
            }
            desc.startsWith("#") -> {
                val sym = desc.substring(1)
                showDocumentation(sym, fromUserAction = true)
            }
            Z80DocumentationLookup.isRecognizedSymbol(desc, getSelectedPlatformId()) -> {
                showDocumentation(desc, fromUserAction = true)
            }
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

        if (Z80DocumentationLookup.isRecognizedSymbol(symbol, getSelectedPlatformId())) {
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
        return c.isLetterOrDigit() || c == '_' || c == '.' || c == '\'' || c == '-' || c == '$'
    }

    private fun isZ80File(file: VirtualFile): Boolean {
        if (file.fileType == Z80FileType) return true
        val ext = file.extension?.lowercase()
        return ext == "z80" || ext == "asm" || ext == "asm80" || ext == "inc" || ext == "mac" || ext == "s"
    }

    override fun dispose() {
        // Disposed through Disposer registration
    }
}
