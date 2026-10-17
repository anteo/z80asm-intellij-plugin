package com.z80asm.plugin.navigation

import com.intellij.lang.ASTNode
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.psi.Z80Tokens
import java.io.File

object Z80SymbolResolver {

    private val DATA_DIRECTIVES = setOf(
        "db", "dw", "ds", "defb", "defw", "defm", "defc"
    )

    private val EQUATE_DIRECTIVES = setOf(
        "equ", "equs", "defc"
    )

    fun findDefinitions(
        project: Project,
        currentFile: PsiFile?,
        symbolName: String
    ): List<PsiElement> {
        return findSymbolDefinitions(project, currentFile, symbolName).map { it.element }
    }

    fun findSymbolDefinitions(
        project: Project,
        currentFile: PsiFile?,
        symbolName: String
    ): List<Z80SymbolDefinition> {
        val cleanName = normalizeSymbolName(symbolName)
        if (cleanName.isEmpty()) return emptyList()

        // 1. Search in current file first
        if (currentFile != null) {
            val fileDefs = findDefinitionsInFile(currentFile, cleanName)
            if (fileDefs.isNotEmpty()) {
                return fileDefs
            }
        }

        // 2. Search across other Z80 files in project
        val projectDefs = mutableListOf<Z80SymbolDefinition>()
        try {
            val virtualFiles = FileTypeIndex.getFiles(Z80FileType, GlobalSearchScope.projectScope(project))
            val psiManager = PsiManager.getInstance(project)
            for (vf in virtualFiles) {
                if (currentFile?.virtualFile == vf) continue
                val psiFile = psiManager.findFile(vf) ?: continue
                projectDefs.addAll(findDefinitionsInFile(psiFile, cleanName))
            }
        } catch (_: Exception) {
            // Fallback gracefully if indexing is unavailable during startup
        }

        // Sort exact case matches first
        return projectDefs.sortedByDescending { it.name == cleanName }
    }

    fun findDefinitionsInFile(file: PsiFile, symbolName: String): List<Z80SymbolDefinition> {
        val cleanName = normalizeSymbolName(symbolName)
        if (cleanName.isEmpty()) return emptyList()

        val allDefs = getAllDefinitionsInFile(file)
        val matching = allDefs.filter { it.name.equals(cleanName, ignoreCase = true) }
        return matching.sortedByDescending { it.name == cleanName }
    }

    fun getAllDefinitionsInFile(file: PsiFile): List<Z80SymbolDefinition> {
        val rootNode = file.node ?: return emptyList()
        val definitions = mutableListOf<Z80SymbolDefinition>()

        // Flatten non-whitespace/non-comment tokens while preserving line structure
        val tokens = mutableListOf<ASTNode>()
        var curr: ASTNode? = rootNode.firstChildNode
        while (curr != null) {
            tokens.add(curr)
            curr = curr.treeNext
        }

        var index = 0
        var isStartOfLine = true

        while (index < tokens.size) {
            val token = tokens[index]
            val type = token.elementType

            if (type == Z80Tokens.NEWLINE) {
                isStartOfLine = true
                index++
                continue
            }

            if (type == Z80Tokens.WHITESPACE || type == Z80Tokens.COMMENT || type == Z80Tokens.BLOCK_COMMENT) {
                index++
                continue
            }

            // Case 1: Explicit Label (e.g. `start:`, `_loop:`)
            if (type == Z80Tokens.LABEL) {
                val labelName = token.text.trimEnd(':').trim()
                if (labelName.isNotEmpty()) {
                    definitions.add(
                        Z80SymbolDefinition(
                            name = labelName,
                            type = Z80SymbolType.LABEL,
                            element = token.psi ?: file,
                            offset = token.startOffset,
                            description = "Label '$labelName'"
                        )
                    )
                }
                isStartOfLine = false
                index++
                continue
            }

            // Look ahead for the next significant token on the same line
            val nextSignificantIndex = findNextSignificantTokenOnSameLine(tokens, index + 1)
            val nextToken = if (nextSignificantIndex in tokens.indices) tokens[nextSignificantIndex] else null

            // Case 2: Macro Definition (`MY_MACRO macro` or `macro MY_MACRO`)
            if (type == Z80Tokens.DIRECTIVE && isMacroDirective(token.text)) {
                if (nextToken != null && (nextToken.elementType == Z80Tokens.IDENTIFIER || nextToken.elementType == Z80Tokens.LABEL)) {
                    val macroName = nextToken.text.trimEnd(':').trim()
                    if (macroName.isNotEmpty()) {
                        definitions.add(
                            Z80SymbolDefinition(
                                name = macroName,
                                type = Z80SymbolType.MACRO,
                                element = nextToken.psi ?: file,
                                offset = nextToken.startOffset,
                                description = "Macro '$macroName'"
                            )
                        )
                    }
                }
                isStartOfLine = false
                index++
                continue
            }

            // Case 3: Identifier followed by directive or operator
            if (type == Z80Tokens.IDENTIFIER) {
                val identText = token.text.trim()

                if (nextToken != null) {
                    val nextType = nextToken.elementType
                    val nextText = nextToken.text.lowercase().trim()

                    when {
                        // `MY_MACRO macro`
                        nextType == Z80Tokens.DIRECTIVE && isMacroDirective(nextText) -> {
                            definitions.add(
                                Z80SymbolDefinition(
                                    name = identText,
                                    type = Z80SymbolType.MACRO,
                                    element = token.psi ?: file,
                                    offset = token.startOffset,
                                    description = "Macro '$identText'"
                                )
                            )
                        }
                        // `CONST equ 100` / `MSG equs "Hello"` / `CONST defc 5`
                        nextType == Z80Tokens.DIRECTIVE && EQUATE_DIRECTIVES.contains(nextText) -> {
                            definitions.add(
                                Z80SymbolDefinition(
                                    name = identText,
                                    type = Z80SymbolType.EQUATE,
                                    element = token.psi ?: file,
                                    offset = token.startOffset,
                                    description = "Equate constant '$identText'"
                                )
                            )
                        }
                        // `CONST = 100`
                        nextType == Z80Tokens.OPERATOR && nextToken.text.trim() == "=" -> {
                            definitions.add(
                                Z80SymbolDefinition(
                                    name = identText,
                                    type = Z80SymbolType.EQUATE,
                                    element = token.psi ?: file,
                                    offset = token.startOffset,
                                    description = "Equate constant '$identText'"
                                )
                            )
                        }
                        // `DATA_ARR db 1, 2, 3` / `TABLE dw 0x1000`
                        nextType == Z80Tokens.DIRECTIVE && DATA_DIRECTIVES.contains(nextText) -> {
                            definitions.add(
                                Z80SymbolDefinition(
                                    name = identText,
                                    type = Z80SymbolType.DATA,
                                    element = token.psi ?: file,
                                    offset = token.startOffset,
                                    description = "Data '$identText'"
                                )
                            )
                        }
                        // Column-0 label without colon followed by instruction: `start  ld a, 0`
                        isStartOfLine && nextType == Z80Tokens.INSTRUCTION -> {
                            definitions.add(
                                Z80SymbolDefinition(
                                    name = identText,
                                    type = Z80SymbolType.LABEL,
                                    element = token.psi ?: file,
                                    offset = token.startOffset,
                                    description = "Label '$identText'"
                                )
                            )
                        }
                    }
                }
            }

            isStartOfLine = false
            index++
        }

        return definitions
    }

    fun findFileReference(project: Project, currentFile: PsiFile?, pathString: String): PsiFile? {
        val cleanPath = pathString.trim('\"', '\'', ' ', '\t')
        if (cleanPath.isEmpty()) return null

        val fileName = File(cleanPath).name

        // 1. Check relative to current file's parent directory
        val currentVirtualFile = currentFile?.virtualFile
        if (currentVirtualFile != null) {
            val parentDir = currentVirtualFile.parent
            if (parentDir != null) {
                val targetVirtualFile = parentDir.findFileByRelativePath(cleanPath)
                if (targetVirtualFile != null && targetVirtualFile.isValid) {
                    val psiFile = PsiManager.getInstance(project).findFile(targetVirtualFile)
                    if (psiFile != null) return psiFile
                }
            }
        }

        // 2. Search project scope for matching file name
        try {
            val matchingFiles = FilenameIndex.getVirtualFilesByName(fileName, GlobalSearchScope.projectScope(project))
            val psiManager = PsiManager.getInstance(project)
            for (vf in matchingFiles) {
                if (vf.isValid) {
                    val psiFile = psiManager.findFile(vf)
                    if (psiFile != null) return psiFile
                }
            }
        } catch (_: Exception) {
            // Ignore index search issues
        }

        return null
    }

    private fun findNextSignificantTokenOnSameLine(tokens: List<ASTNode>, startIndex: Int): Int {
        for (i in startIndex until tokens.size) {
            val type = tokens[i].elementType
            if (type == Z80Tokens.NEWLINE) return -1
            if (type != Z80Tokens.WHITESPACE && type != Z80Tokens.COMMENT && type != Z80Tokens.BLOCK_COMMENT) {
                return i
            }
        }
        return -1
    }

    private fun isMacroDirective(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower == "macro" || lower == ".macro"
    }

    private fun normalizeSymbolName(symbol: String): String {
        return symbol.trim().removeSuffix(":").trim()
    }
}
