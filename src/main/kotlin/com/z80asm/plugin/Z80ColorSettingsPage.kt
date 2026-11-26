package com.z80asm.plugin

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import org.jetbrains.annotations.Nls
import org.jetbrains.annotations.NotNull
import org.jetbrains.annotations.Nullable
import javax.swing.Icon

object Z80ColorSettingsPage : ColorSettingsPage {

    private val DESCRIPTORS: Array<AttributesDescriptor> = arrayOf(
        AttributesDescriptor("Instruction", Z80SyntaxHighlighter.INSTRUCTION),
        AttributesDescriptor("Registers and Flags", Z80SyntaxHighlighter.REGISTER),
        AttributesDescriptor("Directive", Z80SyntaxHighlighter.DIRECTIVE),
        AttributesDescriptor("Label", Z80SyntaxHighlighter.LABEL),
        AttributesDescriptor("Number", Z80SyntaxHighlighter.NUMBER),
        AttributesDescriptor("String", Z80SyntaxHighlighter.STRING),
        AttributesDescriptor("Character", Z80SyntaxHighlighter.CHARACTER),
        AttributesDescriptor("Line Comment", Z80SyntaxHighlighter.COMMENT),
        AttributesDescriptor("Block Comment", Z80SyntaxHighlighter.BLOCK_COMMENT),
        AttributesDescriptor("Identifier", Z80SyntaxHighlighter.IDENTIFIER),
        AttributesDescriptor("Operator", Z80SyntaxHighlighter.OPERATOR),
        AttributesDescriptor("Delimiter", Z80SyntaxHighlighter.DELIMITER),
        AttributesDescriptor("Error", Z80SyntaxHighlighter.ERROR)
    )

    @Nls
    override fun getDisplayName(): String = "Z80 Assembly"

    override fun getIcon(): Icon = IconLoader.getIcon("/icons/z80.svg", Z80ColorSettingsPage::class.java)

    @NotNull
    override fun getHighlighter(): SyntaxHighlighter = Z80SyntaxHighlighter

    @Nullable
    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey>? = null

    @NotNull
    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    @NotNull
    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    @NotNull
    override fun getDemoText(): String {
        return """
            ; Z80 Assembly Demo
            org $8000

            start:
                ld  a, b
                ld  hl, $1234
                add a, (hl)
                ld  (bc), a
                jp  start

            /* Block comment example */
            value:   db  "Hello, World!"
            count:   dw  0xFF
            flag:    db  %10101010
        """.trimIndent()
    }
}
