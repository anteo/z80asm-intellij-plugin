package com.z80asm.plugin

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import javax.swing.Icon

object Z80FileType : LanguageFileType(Z80Language) {

    override fun getName(): @NlsContexts.Label String = "Z80 Assembly File"

    override fun getDescription(): @NlsContexts.Label String = "Z80 Assembly source file"

    override fun getDefaultExtension(): @NlsSafe String = "z80"

    override fun getIcon(): Icon = IconLoader.getIcon("/icons/z80.svg", Z80FileType::class.java)
}
