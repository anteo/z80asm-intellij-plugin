package com.z80asm.plugin.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.psi.FileViewProvider

class Z80ElementImpl(node: ASTNode) :
    ASTWrapperPsiElement(node), Z80Element

class Z80FileImpl(fileViewProvider: FileViewProvider) :
    com.intellij.extapi.psi.PsiFileBase(fileViewProvider, com.z80asm.plugin.Z80Language) {

    override fun getFileType() = com.z80asm.plugin.Z80FileType
}
