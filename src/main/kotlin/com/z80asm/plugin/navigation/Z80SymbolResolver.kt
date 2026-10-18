package com.z80asm.plugin.navigation

import com.intellij.lang.ASTNode
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.util.Key
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileVisitor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.psi.Z80Tokens
import com.z80asm.plugin.settings.Z80ProjectSettings
import java.io.File
import java.util.regex.Pattern

data class Z80IncludeEntry(
    val pathString: String,
    val directive: String,
    val offset: Int,
    val length: Int,
    val element: PsiElement?
)

object Z80SymbolResolver {

    fun <T> runReadActionSafely(block: () -> T): T {
        val app = ApplicationManager.getApplication()
        return if (app == null || app.isReadAccessAllowed) {
            block()
        } else {
            app.runReadAction<T>(block)
        }
    }

    private val DATA_DIRECTIVES = setOf(
        "db", "dw", "ds", "defb", "defw", "defm", "defc",
        ".db", ".dw", ".ds", ".defb", ".defw", ".defm", ".defc"
    )

    private val EQUATE_DIRECTIVES = setOf(
        "equ", "equs", "defc", ".equ", ".equs", ".defc", "set", ".set"
    )

    private val MACRO_DIRECTIVES = setOf(
        "macro", ".macro", "equs", ".equs"
    )

    private val INCLUDE_DIRECTIVES = setOf(
        "include", ".include", "incbin", ".incbin", "read", ".read", "binary", ".binary", "insert", ".insert"
    )

    private val INCLUDE_PATTERN = Pattern.compile(
        """^[ \t]*(?:\.include|include|\.incbin|incbin|\.read|read|\.binary|binary|\.insert|insert)\s+["'<]?([^"'>\r\n\s]+)["'>]?""",
        Pattern.CASE_INSENSITIVE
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
        return runReadActionSafely {
            val cleanName = normalizeSymbolName(symbolName)
            if (cleanName.isEmpty()) return@runReadActionSafely emptyList()

            // 0. Check if symbol is a file reference directly
            if (cleanName.contains(".") || cleanName.endsWith(".asm") || cleanName.endsWith(".z80") || cleanName.endsWith(".inc")) {
                val fileRef = findFileReference(project, currentFile, cleanName)
                if (fileRef != null) {
                    return@runReadActionSafely listOf(
                        Z80SymbolDefinition(
                            name = fileRef.name,
                            type = Z80SymbolType.FILE,
                            element = fileRef,
                            offset = 0,
                            description = "File '${fileRef.name}'"
                        )
                    )
                }
            }

            // 1. Search in current file first
            if (currentFile != null) {
                val fileDefs = findDefinitionsInFile(currentFile, cleanName)
                if (fileDefs.isNotEmpty()) {
                    return@runReadActionSafely fileDefs
                }
            }

            // 2. Search across include hierarchy / top file ordered sequence
            // This ensures if file A is included before file B in top file, file B finds file A's definitions!
            val orderedFiles = getIncludeOrderedFiles(project, currentFile)
            val visitedFiles = mutableSetOf<VirtualFile>()
            currentFile?.virtualFile?.let { visitedFiles.add(it) }

            val includeDefs = mutableListOf<Z80SymbolDefinition>()
            for (file in orderedFiles) {
                val vf = file.virtualFile ?: continue
                if (!visitedFiles.add(vf)) continue

                val defs = findDefinitionsInFile(file, cleanName)
                if (defs.isNotEmpty()) {
                    includeDefs.addAll(defs)
                }
            }

            if (includeDefs.isNotEmpty()) {
                return@runReadActionSafely includeDefs.sortedByDescending { it.name == cleanName }
            }

            // 3. Search across all other project assembly files as fallback
            val projectDefs = mutableListOf<Z80SymbolDefinition>()
            val allFiles = getAllProjectZ80Files(project)
            for (file in allFiles) {
                val vf = file.virtualFile ?: continue
                if (!visitedFiles.add(vf)) continue

                projectDefs.addAll(findDefinitionsInFile(file, cleanName))
            }

            // Sort exact case matches first
            projectDefs.sortedByDescending { it.name == cleanName }
        }
    }

    fun findDefinitionsInFile(file: PsiFile, symbolName: String): List<Z80SymbolDefinition> {
        val cleanName = normalizeSymbolName(symbolName)
        if (cleanName.isEmpty()) return emptyList()

        val allDefs = getAllDefinitionsInFile(file)
        val matching = allDefs.filter { it.name.equals(cleanName, ignoreCase = true) }
        if (matching.isNotEmpty()) {
            return matching.sortedByDescending { it.name == cleanName }
        }
        val stripped = cleanName.removePrefix(".")
        val fallback = allDefs.filter { it.name.removePrefix(".").equals(stripped, ignoreCase = true) }
        return fallback.sortedByDescending { it.name.removePrefix(".") == stripped }
    }

    fun getAllDefinitionsInFile(file: PsiFile): List<Z80SymbolDefinition> {
        val rootNode = file.node ?: return emptyList()
        val definitions = mutableListOf<Z80SymbolDefinition>()

        // Flatten non-whitespace/non-comment tokens while preserving line structure
        val tokens = mutableListOf<ASTNode>()
        collectTokens(rootNode, tokens)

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

    private fun collectTokens(node: ASTNode, tokens: MutableList<ASTNode>) {
        if (node.firstChildNode == null) {
            tokens.add(node)
        } else {
            var child: ASTNode? = node.firstChildNode
            while (child != null) {
                collectTokens(child, tokens)
                child = child.treeNext
            }
        }
    }

    fun getIncludeDirectivesInFile(file: PsiFile): List<Z80IncludeEntry> {
        val text = file.text ?: return emptyList()
        val entries = mutableListOf<Z80IncludeEntry>()
        val lines = text.lines()
        var currentOffset = 0

        for (line in lines) {
            val matcher = INCLUDE_PATTERN.matcher(line)
            if (matcher.find()) {
                val pathString = matcher.group(1).trim('\"', '\'', '<', '>', ' ', '\t')
                val matchStart = currentOffset + matcher.start()
                val matchLen = matcher.end() - matcher.start()
                val element = file.findElementAt(matchStart)

                entries.add(
                    Z80IncludeEntry(
                        pathString = pathString,
                        directive = line.trim().substringBefore(' ').trim(),
                        offset = matchStart,
                        length = matchLen,
                        element = element
                    )
                )
            }
            currentOffset += line.length + 1
        }

        return entries
    }

    fun findIncludeAtOffset(file: PsiFile, offset: Int): PsiFile? {
        val text = file.text ?: return null
        if (text.isEmpty() || offset < 0 || offset > text.length) return null

        // 1. Check if the element at offset is a string or identifier referencing a file
        val elem = file.findElementAt(offset.coerceIn(0, (text.length - 1).coerceAtLeast(0)))
        if (elem != null) {
            val clean = elem.text.trim('\"', '\'', '<', '>', ' ', '\t')
            if (clean.isNotEmpty() && (clean.contains(".") || clean.endsWith(".asm") || clean.endsWith(".z80") || clean.endsWith(".inc"))) {
                val resolved = findFileReference(file.project, file, clean)
                if (resolved != null) return resolved
            }
        }

        // 2. Check the line containing the offset for an include directive
        val lineStart = if (offset > 0) text.lastIndexOf('\n', offset - 1) + 1 else 0
        val lineEnd = text.indexOf('\n', offset).let { if (it == -1) text.length else it }
        if (lineStart in 0..lineEnd && lineEnd <= text.length) {
            val lineText = text.substring(lineStart, lineEnd)

            val matcher = INCLUDE_PATTERN.matcher(lineText)
            if (matcher.find()) {
                val path = matcher.group(1).trim('\"', '\'', '<', '>', ' ', '\t')
                return findFileReference(file.project, file, path)
            }
        }

        return null
    }

    fun getIncludedFiles(file: PsiFile, recursive: Boolean = true, visited: MutableSet<VirtualFile> = mutableSetOf()): List<PsiFile> {
        val vf = file.virtualFile
        if (vf != null && !visited.add(vf)) {
            return emptyList()
        }

        val project = file.project
        val directIncludes = mutableListOf<PsiFile>()
        val entries = getIncludeDirectivesInFile(file)

        for (entry in entries) {
            val target = findFileReference(project, file, entry.pathString) ?: continue
            val targetVf = target.virtualFile ?: continue
            if (visited.contains(targetVf)) continue

            directIncludes.add(target)
            if (recursive) {
                directIncludes.addAll(getIncludedFiles(target, true, visited))
            }
        }

        return directIncludes
    }

    fun findParentFiles(file: PsiFile): List<PsiFile> {
        val project = file.project
        val targetVf = file.virtualFile ?: return emptyList()
        val allFiles = getAllProjectZ80Files(project)
        val parents = mutableListOf<PsiFile>()

        for (candidate in allFiles) {
            if (candidate.virtualFile == targetVf) continue
            val included = getIncludedFiles(candidate, recursive = false)
            if (included.any { it.virtualFile == targetVf }) {
                parents.add(candidate)
            }
        }

        return parents
    }

    fun findTopFile(project: Project, currentFile: PsiFile? = null): PsiFile? {
        // 1. Configured main file from settings
        val settings = Z80ProjectSettings.getInstance(project)
        val configuredMain = settings.getMainPsiFile()
        if (configuredMain != null && configuredMain.isValid) {
            return configuredMain
        }

        val allFiles = getAllProjectZ80Files(project)
        if (allFiles.isEmpty()) return null

        // 2. If currentFile is given, trace its root parent file
        if (currentFile != null) {
            val root = traceRootParent(currentFile, mutableSetOf())
            if (root != currentFile) {
                return root
            }
        }

        // 3. Auto-detect candidate root files: files that include others but are not included by any file
        val includedByAny = mutableSetOf<VirtualFile>()
        val includesOthers = mutableListOf<PsiFile>()

        for (file in allFiles) {
            val direct = getIncludedFiles(file, recursive = false)
            if (direct.isNotEmpty()) {
                includesOthers.add(file)
                for (inc in direct) {
                    inc.virtualFile?.let { includedByAny.add(it) }
                }
            }
        }

        val rootCandidates = includesOthers.filter { file ->
            val vf = file.virtualFile
            vf != null && !includedByAny.contains(vf)
        }

        if (rootCandidates.isNotEmpty()) {
            // Prefer files named main.*, top.*, entry.*, app.*, index.*
            val preferredNames = listOf("main", "top", "entry", "app", "index", "root")
            val best = rootCandidates.find { candidate ->
                val nameWithoutExt = candidate.virtualFile?.nameWithoutExtension?.lowercase() ?: ""
                preferredNames.contains(nameWithoutExt)
            }
            return best ?: rootCandidates.first()
        }

        // 4. Fallback: check file with preferred names
        val preferred = allFiles.find { file ->
            val name = file.virtualFile?.nameWithoutExtension?.lowercase() ?: ""
            name == "main" || name == "top" || name == "entry" || name == "app"
        }
        if (preferred != null) return preferred

        return allFiles.firstOrNull()
    }

    private fun traceRootParent(file: PsiFile, visited: MutableSet<VirtualFile>): PsiFile {
        val vf = file.virtualFile
        if (vf != null && !visited.add(vf)) {
            return file
        }

        val parents = findParentFiles(file)
        if (parents.isEmpty()) return file

        // If multiple parents, prefer configured or main-named parent
        val preferred = parents.find { p ->
            val name = p.virtualFile?.nameWithoutExtension?.lowercase() ?: ""
            name == "main" || name == "top" || name == "entry"
        } ?: parents.first()

        return traceRootParent(preferred, visited)
    }

    fun getIncludeOrderedFiles(project: Project, currentFile: PsiFile?): List<PsiFile> {
        val topFile = findTopFile(project, currentFile) ?: currentFile ?: return emptyList()
        val orderedList = mutableListOf<PsiFile>()
        val visited = mutableSetOf<VirtualFile>()

        fun walkIncludes(file: PsiFile) {
            val vf = file.virtualFile ?: return
            if (!visited.add(vf)) return
            orderedList.add(file)

            val direct = getIncludeDirectivesInFile(file)
            for (entry in direct) {
                val target = findFileReference(project, file, entry.pathString)
                if (target != null) {
                    walkIncludes(target)
                }
            }
        }

        walkIncludes(topFile)

        // If currentFile is in the ordered list, rearrange so:
        // [currentFile, files imported BEFORE currentFile in topFile, files imported AFTER currentFile]
        if (currentFile != null && currentFile.virtualFile != null) {
            val curVf = currentFile.virtualFile
            val curIndex = orderedList.indexOfFirst { it.virtualFile == curVf }
            if (curIndex != -1) {
                val reordered = mutableListOf<PsiFile>()
                reordered.add(currentFile)
                // Add all files that appeared before currentFile (which were imported first)
                for (i in 0 until curIndex) {
                    reordered.add(orderedList[i])
                }
                // Add files that appeared after currentFile
                for (i in (curIndex + 1) until orderedList.size) {
                    reordered.add(orderedList[i])
                }
                return reordered
            }
        }

        return orderedList
    }

    private val PROJECT_Z80_FILES_KEY = Key.create<CachedValue<List<VirtualFile>>>("z80asm.project.z80.files")

    fun getAllProjectZ80VirtualFiles(project: Project): List<VirtualFile> {
        return runReadActionSafely {
            CachedValuesManager.getManager(project).getCachedValue(
                project,
                PROJECT_Z80_FILES_KEY,
                {
                    CachedValueProvider.Result.create(
                        computeAllProjectZ80VirtualFiles(project),
                        PsiModificationTracker.MODIFICATION_COUNT
                    )
                },
                false
            )
        }
    }

    private fun computeAllProjectZ80VirtualFiles(project: Project): List<VirtualFile> {
        return runReadActionSafely {
            val result = mutableListOf<VirtualFile>()
            val seen = mutableSetOf<String>()

            // 1. FileTypeIndex
            try {
                val indexed = FileTypeIndex.getFiles(Z80FileType, GlobalSearchScope.projectScope(project))
                for (vf in indexed) {
                    if (vf.isValid && seen.add(vf.path)) {
                        result.add(vf)
                    }
                }
            } catch (_: Exception) {}

            // 2. ProjectRootManager content roots traversal
            try {
                val roots = ProjectRootManager.getInstance(project).contentRoots
                for (root in roots) {
                    VfsUtilCore.visitChildrenRecursively(root, object : VirtualFileVisitor<Void>() {
                        override fun visitFile(file: VirtualFile): Boolean {
                            if (file.isDirectory) return true
                            if (isZ80VirtualFile(file) && seen.add(file.path)) {
                                result.add(file)
                            }
                            return true
                        }
                    })
                }
            } catch (_: Exception) {}

            // 3. Base path traversal
            val basePath = project.basePath
            if (basePath != null) {
                val baseDir = LocalFileSystem.getInstance().findFileByPath(basePath)
                if (baseDir != null && !rootsContain(ProjectRootManager.getInstance(project).contentRoots, baseDir)) {
                    VfsUtilCore.visitChildrenRecursively(baseDir, object : VirtualFileVisitor<Void>() {
                        override fun visitFile(file: VirtualFile): Boolean {
                            if (file.isDirectory) return true
                            if (isZ80VirtualFile(file) && seen.add(file.path)) {
                                result.add(file)
                            }
                            return true
                        }
                    })
                }
            }

            result
        }
    }

    private fun rootsContain(roots: Array<VirtualFile>?, target: VirtualFile): Boolean {
        if (roots == null) return false
        return roots.any { it.path == target.path }
    }

    fun getAllProjectZ80Files(project: Project): List<PsiFile> {
        return runReadActionSafely {
            val psiManager = PsiManager.getInstance(project)
            getAllProjectZ80VirtualFiles(project).mapNotNull { psiManager.findFile(it) }
        }
    }

    fun isZ80VirtualFile(file: VirtualFile): Boolean {
        if (file.fileType == Z80FileType) return true
        val ext = file.extension?.lowercase() ?: return false
        return ext == "z80" || ext == "asm" || ext == "asm80" || ext == "inc" || ext == "mac" || ext == "s"
    }

    fun findFileReference(project: Project, currentFile: PsiFile?, pathString: String): PsiFile? {
        return runReadActionSafely {
            val cleanPath = pathString.trim('\"', '\'', '<', '>', ' ', '\t')
            if (cleanPath.isEmpty()) return@runReadActionSafely null

            val fileName = File(cleanPath).name

            // 1. Check relative to current file's parent directory
            val currentVirtualFile = currentFile?.virtualFile
            if (currentVirtualFile != null) {
                val parentDir = currentVirtualFile.parent
                if (parentDir != null) {
                    val targetVirtualFile = parentDir.findFileByRelativePath(cleanPath)
                    if (targetVirtualFile != null && targetVirtualFile.isValid) {
                        val psiFile = PsiManager.getInstance(project).findFile(targetVirtualFile)
                        if (psiFile != null) return@runReadActionSafely psiFile
                    }
                }
            }

            // 2. Search project content roots and base path for relative path
            val basePath = project.basePath
            if (basePath != null) {
                val baseDir = LocalFileSystem.getInstance().findFileByPath(basePath)
                if (baseDir != null) {
                    val direct = baseDir.findFileByRelativePath(cleanPath)
                    if (direct != null && direct.isValid) {
                        val psiFile = PsiManager.getInstance(project).findFile(direct)
                        if (psiFile != null) return@runReadActionSafely psiFile
                    }
                }
            }

            // 3. Search project scope for matching file name using FilenameIndex
            try {
                val matchingFiles = FilenameIndex.getVirtualFilesByName(fileName, GlobalSearchScope.projectScope(project))
                val psiManager = PsiManager.getInstance(project)
                for (vf in matchingFiles) {
                    if (vf.isValid && (vf.path.endsWith(cleanPath) || vf.name.equals(fileName, ignoreCase = true))) {
                        val psiFile = psiManager.findFile(vf)
                        if (psiFile != null) return@runReadActionSafely psiFile
                    }
                }
            } catch (_: Exception) {}

            // 4. Search all scanned project virtual files
            val allVfs = getAllProjectZ80VirtualFiles(project)
            val psiManager = PsiManager.getInstance(project)
            for (vf in allVfs) {
                if (vf.name.equals(fileName, ignoreCase = true) || vf.path.endsWith(cleanPath)) {
                    val psiFile = psiManager.findFile(vf)
                    if (psiFile != null) return@runReadActionSafely psiFile
                }
            }

            null
        }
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
        return MACRO_DIRECTIVES.contains(lower)
    }

    private fun normalizeSymbolName(symbol: String): String {
        return symbol.trim().removeSuffix(":").trim()
    }
}
