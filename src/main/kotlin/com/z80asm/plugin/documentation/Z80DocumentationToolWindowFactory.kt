package com.z80asm.plugin.documentation

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import javax.swing.Icon
import kotlin.jvm.JvmDefaultWithoutCompatibility

@JvmDefaultWithoutCompatibility
class Z80DocumentationToolWindowFactory : ToolWindowFactory, DumbAware {

    override val icon: Icon =
        IconLoader.getIcon("/icons/toolwindow-documentation.svg", Z80DocumentationToolWindowFactory::class.java)

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = Z80DocumentationToolWindowPanel(project, toolWindow.disposable)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
    }
}
