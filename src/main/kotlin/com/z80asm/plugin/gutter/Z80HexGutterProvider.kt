package com.z80asm.plugin.gutter

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.TextAnnotationGutterProvider
import com.intellij.openapi.editor.colors.ColorKey
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.vfs.VirtualFile
import com.z80asm.plugin.assembler.Z80AssemblerService
import java.awt.Color

class Z80HexGutterProvider(
    private val virtualFile: VirtualFile,
    private val assemblerService: Z80AssemblerService
) : TextAnnotationGutterProvider {

    override fun getLineText(line: Int, editor: Editor): String? {
        val lineHex = assemblerService.getLineHex(virtualFile, line) ?: return null
        return if (lineHex.hexBytes.isNotBlank()) lineHex.hexBytes else null
    }

    override fun getToolTip(line: Int, editor: Editor): String? {
        val lineHex = assemblerService.getLineHex(virtualFile, line) ?: return null
        if (lineHex.hexBytes.isBlank()) return null
        return if (lineHex.address != null) {
            String.format("Address: $%04X  Hex: %s", lineHex.address, lineHex.hexBytes)
        } else {
            "Hex: ${lineHex.hexBytes}"
        }
    }

    override fun getStyle(line: Int, editor: Editor): EditorFontType {
        return EditorFontType.PLAIN
    }

    override fun getColor(line: Int, editor: Editor): ColorKey? {
        return EditorColors.ANNOTATIONS_COLOR
    }

    override fun getBgColor(line: Int, editor: Editor): Color? {
        return null
    }

    override fun getPopupActions(line: Int, editor: Editor): List<AnAction> {
        return emptyList()
    }

    override fun gutterClosed() {
        // Callback when gutter annotation column is closed by editor
    }
}
