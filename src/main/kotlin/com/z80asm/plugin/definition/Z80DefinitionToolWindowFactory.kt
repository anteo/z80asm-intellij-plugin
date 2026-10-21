package com.z80asm.plugin.definition

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import javax.swing.Icon
import kotlin.jvm.JvmDefaultWithoutCompatibility

@JvmDefaultWithoutCompatibility
class Z80DefinitionToolWindowFactory : ToolWindowFactory, DumbAware {

    override val icon: Icon =
        IconLoader.getIcon("/icons/toolwindow-definition.svg", Z80DefinitionToolWindowFactory::class.java)

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = Z80DefinitionToolWindowPanel(project, toolWindow.disposable)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}
