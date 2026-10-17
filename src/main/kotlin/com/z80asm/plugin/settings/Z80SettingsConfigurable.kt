package com.z80asm.plugin.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import com.z80asm.plugin.documentation.Z80PlatformDocsRegistry
import java.awt.BorderLayout
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent
import javax.swing.JPanel

class Z80SettingsConfigurable(private val project: Project) : SearchableConfigurable {

    private var mainFileField: TextFieldWithBrowseButton? = null
    private var platformComboBox: ComboBox<PlatformOption>? = null

    data class PlatformOption(val id: String, val displayName: String) {
        override fun toString(): String = displayName
    }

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

        val platformOptions = mutableListOf(
            PlatformOption("core", "Core Z80 (Generic)")
        )
        for (platform in Z80PlatformDocsRegistry.getAllPlatforms()) {
            platformOptions.add(PlatformOption(platform.id, platform.name))
        }
        val platformCombo = ComboBox(DefaultComboBoxModel(platformOptions.toTypedArray()))
        platformComboBox = platformCombo

        val panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Main / Top Assembly File:"), field, 1, false)
            .addComponent(
                JBLabel("<html><small style='color:gray;'>The entry file used to establish project-wide include hierarchy and resolve definitions across imported modules.</small></html>")
            )
            .addVerticalGap(10)
            .addLabeledComponent(JBLabel("Target Platform:"), platformCombo, 1, false)
            .addComponent(
                JBLabel("<html><small style='color:gray;'>Target hardware architecture for documentation lookups, symbol navigation, and code completion.</small></html>")
            )
            .addComponentFillVertically(JPanel(), 0)
            .panel

        val wrapper = JPanel(BorderLayout())
        wrapper.border = JBUI.Borders.empty(10)
        wrapper.add(panel, BorderLayout.NORTH)
        return wrapper
    }

    override fun isModified(): Boolean {
        val settings = Z80ProjectSettings.getInstance(project)
        val currentFile = settings.mainFilePath
        val enteredFile = mainFileField?.text?.trim() ?: ""
        if (currentFile != enteredFile) return true

        val currentPlatform = settings.targetPlatform
        val selectedPlatform = (platformComboBox?.selectedItem as? PlatformOption)?.id ?: "core"
        return currentPlatform != selectedPlatform
    }

    override fun apply() {
        val settings = Z80ProjectSettings.getInstance(project)
        val enteredFile = mainFileField?.text?.trim() ?: ""
        settings.mainFilePath = enteredFile

        val selectedPlatform = (platformComboBox?.selectedItem as? PlatformOption)?.id ?: "core"
        settings.targetPlatform = selectedPlatform
    }

    override fun reset() {
        val settings = Z80ProjectSettings.getInstance(project)
        mainFileField?.text = settings.mainFilePath

        val targetPlat = settings.targetPlatform
        val model = platformComboBox?.model
        if (model != null) {
            for (i in 0 until model.size) {
                val item = model.getElementAt(i)
                if (item.id.equals(targetPlat, ignoreCase = true)) {
                    platformComboBox?.selectedIndex = i
                    break
                }
            }
        }
    }

    override fun disposeUIResources() {
        mainFileField = null
        platformComboBox = null
    }
}
