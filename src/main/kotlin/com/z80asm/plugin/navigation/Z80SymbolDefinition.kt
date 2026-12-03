package com.z80asm.plugin.navigation

import com.intellij.psi.PsiElement

enum class Z80SymbolType {
    LABEL,
    MACRO,
    EQUATE,
    DATA,
    FIELD,
    MODULE,
    STRUCT,
    PROCEDURE_TYPE,
    PARAMETER,
    FLAG_ALIAS,
    GUARD,
    FILE
}

data class Z80SymbolDefinition(
    val name: String,
    val type: Z80SymbolType,
    val element: PsiElement,
    val offset: Int,
    val description: String? = null
)
