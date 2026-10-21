package com.z80asm.plugin.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextBrowseFolderListener
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBCheckBox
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
    private var z80asmPathField: TextFieldWithBrowseButton? = null
    private var showGutterAddressesCheckBox: JBCheckBox? = null

    data class PlatformOption(val id: String, val displayName: String) {
        override fun toString(): String = displayName
    }

    override fun getId(): String = "com.z80asm.plugin.settings"

    override fun getDisplayName(): String = "Z80 Assembly"

    override fun createComponent(): JComponent {
        val field = TextFieldWithBrowseButton()
        field.addBrowseFolderListener(
            TextBrowseFolderListener(
                FileChooserDescriptorFactory.createSingleFileDescriptor()
                    .withTitle("Select Main / Top Z80 Assembly File")
                    .withDescription("Choose the root assembly file that imports all other modules and serves as the project entry point.")
                    .withFileFilter { file ->
                        val ext = file.extension?.lowercase()
                        ext == "z80" || ext == "asm" || ext == "asm80" || ext == "inc" || ext == "mac" || ext == "s"
                    },
                project
            )
        )
        mainFileField = field

        val z80asmField = TextFieldWithBrowseButton()
        z80asmField.addBrowseFolderListener(
            TextBrowseFolderListener(
                FileChooserDescriptorFactory.createSingleFileDescriptor()
                    .withTitle("Select z80asm Executable")
                    .withDescription("Choose the path to the z80asm executable on your system (defaults to 'z80asm' from PATH)."),
                project
            )
        )
        z80asmPathField = z80asmField

        val gutterCheck = JBCheckBox("Show assembled memory addresses next to labels in editor gutter")
        gutterCheck.isSelected = Z80ProjectSettings.getInstance(project).showGutterAddresses
        showGutterAddressesCheckBox = gutterCheck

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
            .addVerticalGap(10)
            .addLabeledComponent(JBLabel("z80asm Executable Path:"), z80asmField, 1, false)
            .addComponent(
                JBLabel("<html><small style='color:gray;'>Path to 'z80asm' executable. If left as 'z80asm', the plugin searches system PATH and common binary directories.</small></html>")
            )
            .addVerticalGap(10)
            .addComponent(gutterCheck)
            .addComponent(
                JBLabel("<html><small style='color:gray;'>Displays hex memory addresses (e.g. $8000) in the left gutter next to label declarations as assembled by z80asm.</small></html>")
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
        if (currentPlatform != selectedPlatform) return true

        val currentZ80asm = settings.z80asmPath
        val enteredZ80asm = z80asmPathField?.text?.trim() ?: "z80asm"
        if (currentZ80asm != enteredZ80asm) return true

        val currentGutter = settings.showGutterAddresses
        val enteredGutter = showGutterAddressesCheckBox?.isSelected ?: true
        return currentGutter != enteredGutter
    }

    override fun apply() {
        val settings = Z80ProjectSettings.getInstance(project)
        val enteredFile = mainFileField?.text?.trim() ?: ""
        settings.mainFilePath = enteredFile

        val selectedPlatform = (platformComboBox?.selectedItem as? PlatformOption)?.id ?: "core"
        settings.targetPlatform = selectedPlatform

        val enteredZ80asm = z80asmPathField?.text?.trim() ?: "z80asm"
        settings.z80asmPath = if (enteredZ80asm.isEmpty()) "z80asm" else enteredZ80asm

        val gutterChanged = (settings.showGutterAddresses != (showGutterAddressesCheckBox?.isSelected ?: true))
        settings.showGutterAddresses = showGutterAddressesCheckBox?.isSelected ?: true

        val cacheService = com.z80asm.plugin.assembler.Z80AddressCacheService.getInstance(project)
        cacheService.scheduleRefresh(0, forceRestartDaemon = true)

        if (gutterChanged) {
            com.intellij.codeInsight.daemon.DaemonCodeAnalyzer.getInstance(project).restart()
        }
    }

    override fun reset() {
        val settings = Z80ProjectSettings.getInstance(project)
        mainFileField?.text = settings.mainFilePath
        z80asmPathField?.text = settings.z80asmPath
        showGutterAddressesCheckBox?.isSelected = settings.showGutterAddresses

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

    fun getShowGutterAddressesCheckBox(): JBCheckBox? = showGutterAddressesCheckBox

    override fun disposeUIResources() {
        mainFileField = null
        platformComboBox = null
        z80asmPathField = null
        showGutterAddressesCheckBox = null
    }
}
