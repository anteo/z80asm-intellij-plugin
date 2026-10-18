package com.z80asm.plugin.gutter

import com.intellij.codeInsight.daemon.GutterIconNavigationHandler
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.psi.PsiElement
import com.intellij.util.Function
import com.z80asm.plugin.assembler.Z80AddressCacheService
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.psi.Z80Tokens
import com.z80asm.plugin.settings.Z80ProjectSettings

class Z80AddressLineMarkerProvider : LineMarkerProvider {

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        val project = element.project
        val settings = Z80ProjectSettings.getInstance(project)
        if (!settings.showGutterAddresses) return null

        val node = element.node ?: return null
        val elementType = node.elementType

        val labelName: String = when (elementType) {
            Z80Tokens.LABEL -> {
                element.text.trimEnd(':').trim()
            }
            Z80Tokens.IDENTIFIER -> {
                val file = element.containingFile ?: return null
                val defs = Z80SymbolResolver.getAllDefinitionsInFile(file)
                val def = defs.firstOrNull { it.offset == element.textOffset } ?: return null
                def.name
            }
            else -> return null
        }

        if (labelName.isEmpty()) return null

        val cacheService = Z80AddressCacheService.getInstance(project)
        val address = cacheService.getAddress(labelName)
        if (address == null) {
            if (cacheService.getAllAddresses().isEmpty()) {
                val vf = element.containingFile?.virtualFile
                if (vf != null) {
                    cacheService.scheduleRefresh(vf, 100)
                }
            }
            return null
        }

        val hexString = String.format("$%04X", address)
        val isStale = !cacheService.isLastAssemblySuccessful()
        val icon = HexAddressIcon(hexString, isStale = isStale)

        val tooltipProvider = Function<PsiElement, String> {
            val topFile = cacheService.getLastCompiledFileName() ?: "top file"
            val statusNote = if (isStale) "<br><small style='color:#e06c75;'><i>(stale - assembly had errors)</i></small>" else ""
            "<html><b>Memory Address:</b> <code>$hexString</code> (${address}d)<br>" +
                    "<small style='color:gray;'>Assembled from $topFile</small>$statusNote</html>"
        }

        return LineMarkerInfo(
            element,
            element.textRange,
            icon,
            tooltipProvider,
            null as GutterIconNavigationHandler<PsiElement>?,
            GutterIconRenderer.Alignment.RIGHT,
            { hexString }
        )
    }
}
