package com.z80asm.plugin.util

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project

object Z80PlatformCompat {

    fun singleFileDescriptor(): FileChooserDescriptor {
        val factory = FileChooserDescriptorFactory::class.java
        val method = factory.methods.firstOrNull { it.name == "singleFile" && it.parameterCount == 0 }
            ?: factory.methods.firstOrNull { it.name == "createSingleFileDescriptor" && it.parameterCount == 0 }
            ?: error("No single-file chooser descriptor factory available")
        return method.invoke(null) as FileChooserDescriptor
    }

    fun restartDaemon(project: Project, reason: String) {
        val analyzer = DaemonCodeAnalyzer.getInstance(project)
        val type = DaemonCodeAnalyzer::class.java
        val reasonMethod = type.methods.firstOrNull {
            it.name == "restart" && it.parameterCount == 1 && it.parameterTypes[0] == Any::class.java
        }
        if (reasonMethod != null) {
            reasonMethod.invoke(analyzer, reason)
        } else {
            type.methods.firstOrNull { it.name == "restart" && it.parameterCount == 0 }?.invoke(analyzer)
        }
    }
}
