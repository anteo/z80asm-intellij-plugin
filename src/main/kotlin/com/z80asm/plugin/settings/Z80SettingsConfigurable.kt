package com.z80asm.plugin.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

class Z80SettingsConfigurable(private val project: Project) : SearchableConfigurable {

    private var mainFileField: TextFieldWithBrowseButton? = null

    override fun getId(): String = "com.z80asm.plugin.settings"

    override fun getDisplayName(): String = "Z80 Assembly"

    override fun createComponent(): JComponent {
        val field = TextFieldWithBrowseButton()
        field.addBrowseFolderListener(
            "Select Main / Top Z80 Assembly File",
            "Choose the root assembly file that imports all other modules and serves as the project entry point.",
            project,
            FileChooserDescriptorFactory.createSingleFileDescriptor().withFileFilter { file ->
                val ext = file.extension?.lowercase()
                ext == "z80" || ext == "asm" || ext == "asm80" || ext == "inc" || ext == "mac" || ext == "s"
            }
        )
        mainFileField = field

        val panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Main / Top Assembly File:"), field, 1, false)
            .addComponent(
                JBLabel("<html><small style='color:gray;'>The entry file used to establish project-wide include hierarchy and resolve definitions across imported modules.</small></html>")
            )
            .addComponentFillVertically(JPanel(), 0)
            .panel

        val wrapper = JPanel(BorderLayout())
        wrapper.border = JBUI.Borders.empty(10)
        wrapper.add(panel, BorderLayout.NORTH)
        return wrapper
    }

    override fun isModified(): Boolean {
        val current = Z80ProjectSettings.getInstance(project).mainFilePath
        val entered = mainFileField?.text?.trim() ?: ""
        return current != entered
    }

    override fun apply() {
        val entered = mainFileField?.text?.trim() ?: ""
        Z80ProjectSettings.getInstance(project).mainFilePath = entered
    }

    override fun reset() {
        val current = Z80ProjectSettings.getInstance(project).mainFilePath
        mainFileField?.text = current
    }

    override fun disposeUIResources() {
        mainFileField = null
    }
}
