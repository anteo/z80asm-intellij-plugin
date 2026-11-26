package com.z80asm.plugin.psi

import com.intellij.lang.ASTNode
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.ILeafElementType
import org.jetbrains.annotations.NonNls
import com.z80asm.plugin.Z80Language

object Z80TokenFactory {

    fun createToken(@NonNls debugName: String): IElementType {
        return object : IElementType(debugName, Z80Language) {}
    }

    fun createSymbolToken(@NonNls debugName: String): IElementType =
        object : IElementType(debugName, Z80Language), ILeafElementType {
            override fun createLeafNode(leafText: CharSequence): ASTNode = Z80SymbolPsi(this, leafText)
        }
}
