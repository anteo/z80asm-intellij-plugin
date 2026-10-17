package com.z80asm.plugin.psi

import com.intellij.psi.tree.IElementType
import org.jetbrains.annotations.NonNls
import com.z80asm.plugin.Z80Language

object Z80TokenFactory {

    fun createToken(@NonNls debugName: String): IElementType {
        return object : IElementType(debugName, Z80Language) {}
    }
}
