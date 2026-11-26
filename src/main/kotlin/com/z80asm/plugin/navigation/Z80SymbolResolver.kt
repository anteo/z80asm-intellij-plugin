package com.z80asm.plugin.navigation

import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootModificationTracker
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.TextRange
import com.intellij.psi.util.CachedValue
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.FakePsiElement
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.FilenameIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.UsageSearchContext
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.exx.ExxFileType
import com.z80asm.plugin.exx.ExxLanguage
import com.z80asm.plugin.exx.ExxSymbols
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

    private val INCLUDE_PATTERN = Pattern.compile(
        """^[ \t]*(?:\.include|include|\.incbin|incbin|\.read|read|\.binary|binary|\.insert|insert)\s+["'<]?([^"'>\r\n\s]+)["'>]?""",
        Pattern.CASE_INSENSITIVE
    )

    private val SOURCE_EXTENSIONS = setOf("z80", "asm", "asm80", "inc", "mac", "s")

    private val SOURCE_SYMBOLS_KEY = Key.create<CachedValue<Z80SourceSymbols>>("z80asm.source.symbols")
    private val EXX_SYMBOLS_KEY = Key.create<CachedValue<ExxSymbols>>("z80asm.exx.symbols")

    private fun sourceSymbols(file: PsiFile): Z80SourceSymbols =
        CachedValuesManager.getManager(file.project).getCachedValue(file, SOURCE_SYMBOLS_KEY, {
            CachedValueProvider.Result.create(Z80SourceSymbols(file.viewProvider.contents), file)
        }, false)

    private fun exxSymbols(file: PsiFile): ExxSymbols =
        CachedValuesManager.getManager(file.project).getCachedValue(file, EXX_SYMBOLS_KEY, {
            CachedValueProvider.Result.create(ExxSymbols(file.viewProvider.contents), file)
        }, false)

    fun findDefinitions(
        project: Project,
        currentFile: PsiFile?,
        symbolName: String,
        offset: Int? = null
    ): List<PsiElement> =
        findSymbolDefinitions(project, currentFile, symbolName, offset).map { it.element }

    fun findSymbolDefinitions(
        project: Project,
        currentFile: PsiFile?,
        symbolName: String,
        offset: Int? = null
    ): List<Z80SymbolDefinition> = runReadActionSafely {
        val cleanName = normalizeSymbolName(symbolName)
        if (cleanName.isEmpty()) return@runReadActionSafely emptyList()

        if (currentFile?.language == ExxLanguage) {
            return@runReadActionSafely findFromExx(project, currentFile, cleanName, offset)
        }

        if (currentFile != null && sourceSymbols(currentFile).imports(cleanName)) {
            return@runReadActionSafely findPublicDefinitions(project, cleanName)
                .ifEmpty { findImportedExxDefinitions(project, cleanName) }
        }

        if ('/' in cleanName || cleanName.substringAfterLast('.', "").lowercase() in SOURCE_EXTENSIONS) {
            findFileReference(project, currentFile, cleanName)?.let { file ->
                return@runReadActionSafely listOf(
                    Z80SymbolDefinition(file.name, Z80SymbolType.FILE, file, 0, "File '${file.name}'")
                )
            }
        }

        if (currentFile != null && offset == null) {
            findDefinitionsInFile(currentFile, cleanName).takeIf { it.isNotEmpty() }?.let { return@runReadActionSafely it }
        }

        val context = resolutionContext(project, currentFile)
        val names = lookupNames(context, currentFile, cleanName, offset)
        findMatches(context, currentFile, names).takeIf { it.isNotEmpty() }?.let { return@runReadActionSafely it }
        if (DumbService.isDumb(project)) return@runReadActionSafely emptyList()

        val fallback = projectResolutionContext(project)
        val fallbackNames = lookupNames(fallback, currentFile, cleanName, offset)
        val allNames = (names + fallbackNames).distinct()
        findMatches(fallback, currentFile, allNames).ifEmpty {
            if (currentFile != null && offset != null && sourceSymbols(currentFile).isLocalLabel(cleanName)) {
                emptyList()
            } else {
                findExxDefinitions(project, allNames)
            }
        }
    }

    private fun findFromExx(project: Project, file: PsiFile, name: String, offset: Int?): List<Z80SymbolDefinition> {
        val source = exxSymbols(file)
        val lookup = if (offset == null) name else {
            source.localDefinitions(name, offset).takeIf { it.isNotEmpty() }?.let { locals ->
                return locals.map { toDefinition(file, it, it.name) }
            }
            if (source.isLocalReference(name, offset)) return emptyList()
            source.referenceName(name, offset) ?: return emptyList()
        }
        val external = source.imports(lookup)
        source.globalDefinitions(lookup)
            .filterNot { external && it.type == Z80SymbolType.MODULE }
            .takeIf { it.isNotEmpty() }?.let { globals ->
                return globals.map { toDefinition(file, it, it.name) }
            }
        if (external) {
            findPublicDefinitions(project, lookup).takeIf { it.isNotEmpty() }?.let { return it }
        } else if (offset != null && lookup != name) {
            findExxDefinitions(project, listOf(lookup)).takeIf { it.isNotEmpty() }?.let { return it }
        }
        val definitions = findSymbolDefinitions(project, null, lookup)
        if (!external || definitions.none { it.type == Z80SymbolType.MODULE }) return definitions
        return definitions.filterNot { it.type == Z80SymbolType.MODULE }
            .ifEmpty { findImportedExxDefinitions(project, lookup) }
    }

    private fun findPublicDefinitions(project: Project, name: String): List<Z80SymbolDefinition> {
        return findCandidates(project, name, ::isZ80VirtualFile).flatMap { file ->
            sourceSymbols(file).exportedDefinitions(name).map { toDefinition(file, it, name) }
        }.distinctBy { it.element.containingFile to it.offset }
    }

    private fun findImportedExxDefinitions(project: Project, name: String): List<Z80SymbolDefinition> =
        findExxDefinitions(project, listOf(name)).filterNot { it.type == Z80SymbolType.MODULE }

    private fun findExxDefinitions(project: Project, names: List<String>): List<Z80SymbolDefinition> {
        for (name in names) {
            val matches = findCandidates(project, name.substringAfterLast('.')) { it.fileType == ExxFileType }
                .flatMap { file -> exxSymbols(file).globalDefinitions(name).map { toDefinition(file, it, name) } }
            if (matches.isNotEmpty()) return matches
        }
        return emptyList()
    }

    private fun findCandidates(project: Project, name: String, accepts: (VirtualFile) -> Boolean): List<PsiFile> {
        if (name.isEmpty()) return emptyList()
        if (DumbService.isDumb(project)) return emptyList()
        val candidates = mutableSetOf<VirtualFile>()
        try {
            PsiSearchHelper.getInstance(project).processCandidateFilesForText(
                GlobalSearchScope.projectScope(project), UsageSearchContext.IN_CODE, true, name
            ) { file ->
                if (accepts(file)) candidates.add(file)
                true
            }
        } catch (_: IndexNotReadyException) {
            return emptyList()
        }

        val manager = PsiManager.getInstance(project)
        return candidates.sortedBy { it.path }.mapNotNull { virtualFile ->
            ProgressManager.checkCanceled()
            manager.findFile(virtualFile)
        }
    }

    internal fun declarationAt(file: PsiFile, offset: Int): Z80SourceSymbol? {
        if (file.language == ExxLanguage) return exxSymbols(file).declarationAt(offset)
        val source = sourceSymbols(file)
        source.definitionAt(offset)?.let { return it }
        val call = source.macroCallAt(offset) ?: return null
        val visibleExports = resolutionContext(file.project, file).macros[call.name]
        val exports = visibleExports ?: if (DumbService.isDumb(file.project)) {
            null
        } else {
            projectResolutionContext(file.project).macros[call.name]
        }
        val generated = call.definitions(exports.orEmpty()).filter { it.offset == offset }
        return generated.firstOrNull { it.type == Z80SymbolType.LABEL } ?: generated.firstOrNull()
    }

    private data class ScopedFile(val file: PsiFile, val module: String)
    private data class ScopedSymbol(val file: PsiFile, val symbol: Z80SourceSymbol, val name: String)

    private class ResolutionContext(files: List<ScopedFile>) {
        val modules = files.groupBy({ it.file }, { it.module })
        val macros = macroExports(files)
        val symbols = modules.keys.associateWith { sourceSymbols(it).resolve(macros) }
        val names: Map<String, List<ScopedSymbol>> = buildMap<String, MutableList<ScopedSymbol>> {
            for ((file, module) in files) {
                ProgressManager.checkCanceled()
                val resolved = symbols.getValue(file)
                for (symbol in resolved.definitions) {
                    val name = resolved.qualifiedName(symbol, module)
                    getOrPut(name.lowercase()) { mutableListOf() }.add(ScopedSymbol(file, symbol, name))
                }
            }
        }
    }

    private val AUTO_TOP_FILE_KEY = Key.create<CachedValue<PsiFile>>("z80asm.auto.top.file")
    private val TOP_SYMBOL_CONTEXT_KEY = Key.create<CachedValue<ResolutionContext>>("z80asm.top.symbols")
    private val PROJECT_SYMBOL_CONTEXT_KEY = Key.create<CachedValue<ResolutionContext>>("z80asm.project.symbols")

    private fun resolutionContext(project: Project, file: PsiFile?): ResolutionContext {
        if (DumbService.isDumb(project)) {
            return ResolutionContext(listOfNotNull(file?.let { ScopedFile(it, "") }))
        }
        val manager = CachedValuesManager.getManager(project)
        val root = Z80ProjectSettings.getInstance(project).getMainPsiFile() ?: file?.let {
            manager.getCachedValue(it, AUTO_TOP_FILE_KEY, {
                CachedValueProvider.Result.create(findTopFile(project, it) ?: it, *resolutionDependencies(project))
            }, false)
        }
        val included = root?.let {
            manager.getCachedValue(it, TOP_SYMBOL_CONTEXT_KEY, {
                CachedValueProvider.Result.create(
                    ResolutionContext(scopedSourceFiles(it)), *resolutionDependencies(project)
                )
            }, false)
        }
        return included ?: ResolutionContext(listOfNotNull(file?.let { ScopedFile(it, "") }))
    }

    private fun projectResolutionContext(project: Project): ResolutionContext =
        CachedValuesManager.getManager(project).getCachedValue(project, PROJECT_SYMBOL_CONTEXT_KEY, {
            val files = getAllProjectZ80Files(project)
            val scoped = files.asSequence().filter { sourceSymbols(it).hasModules }
                .flatMap { scopedSourceFiles(it).asSequence() }
            val contexts = (scoped + files.asSequence().map { ScopedFile(it, "") }).distinct().toList()
            CachedValueProvider.Result.create(ResolutionContext(contexts), *resolutionDependencies(project))
        }, false)

    private fun resolutionDependencies(project: Project): Array<Any> = arrayOf(
        PsiModificationTracker.MODIFICATION_COUNT,
        VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS,
        ProjectRootModificationTracker.getInstance(project),
        DumbService.getInstance(project).modificationTracker
    )

    private fun lookupNames(
        context: ResolutionContext, file: PsiFile?, name: String, offset: Int?
    ): List<String> {
        if (file == null || offset == null) return listOf(name.removePrefix("@"))

        val source = sourceSymbols(file)
        val modules = context.modules[file].orEmpty().ifEmpty { listOf("") }
        if (source.isLocalLabel(name)) {
            val resolved = context.symbols[file] ?: source.resolve(context.macros)
            return modules.map { resolved.qualifyLocal(name, it, offset) }.distinct()
        }
        if (name.startsWith('@')) return listOf(name.drop(1))
        return (modules.map { qualify(qualify(it, source.moduleAt(offset)), name) } + name).distinct()
    }

    private fun findMatches(
        context: ResolutionContext, file: PsiFile?, names: List<String>
    ): List<Z80SymbolDefinition> {
        val unindexed = file?.takeUnless { context.symbols.containsKey(it) }?.let {
            val resolved = sourceSymbols(it).resolve(context.macros)
            resolved.definitions.map { symbol -> ScopedSymbol(it, symbol, resolved.qualifiedName(symbol, "")) }
        }.orEmpty()

        for (name in names) {
            val matches = unindexed.filter { it.name.equals(name, true) } + context.names[name.lowercase()].orEmpty()
            if (matches.isEmpty()) continue
            val exact = matches.filter { it.name == name }
            val candidates = exact.ifEmpty { matches }
            val local = candidates.filter { it.file == file }
            return local.ifEmpty { candidates }
                .map { toDefinition(it.file, it.symbol, it.name) }
                .distinctBy { it.element.containingFile to it.offset }
        }
        return emptyList()
    }

    private fun scopedSourceFiles(root: PsiFile): List<ScopedFile> {
        val scopes = linkedSetOf<ScopedFile>()
        val active = mutableSetOf<VirtualFile>()

        fun visit(file: PsiFile, inheritedModule: String) {
            ProgressManager.checkCanceled()
            val virtualFile = file.virtualFile ?: return
            if (!active.add(virtualFile)) return
            try {
                if (!scopes.add(ScopedFile(file, inheritedModule))) return
                val source = sourceSymbols(file)
                for (include in getIncludeDirectivesInFile(file)) {
                    if (!include.directive.equals("include", true) &&
                        !include.directive.equals(".include", true)) continue
                    val included = findFileReference(file.project, file, include.pathString) ?: continue
                    if (included.virtualFile?.let(::isZ80VirtualFile) != true) continue
                    visit(included, qualify(inheritedModule, source.moduleAt(include.offset)))
                }
            } finally {
                active.remove(virtualFile)
            }
        }

        visit(root, "")
        return scopes.toList()
    }

    private fun macroExports(files: List<ScopedFile>): Map<String, List<Z80MacroExport>> {
        val macros = mutableMapOf<String, List<Z80MacroExport>>()
        for (file in files) {
            ProgressManager.checkCanceled()
            sourceSymbols(file.file).macroExports.forEach { (name, exports) ->
                macros.putIfAbsent(name, exports)
            }
        }
        return macros
    }

    fun findDefinitionsInFile(file: PsiFile, symbolName: String): List<Z80SymbolDefinition> {
        val name = normalizeSymbolName(symbolName).removePrefix("@")
        if (name.isEmpty()) return emptyList()
        val definitions = getAllDefinitionsInFile(file)
        val exact = definitions.filter { it.name.equals(name, true) }
        if (exact.isNotEmpty() || !name.startsWith('.')) return exact
        return definitions.filter { it.name.endsWith(name, true) }.singleOrNull()?.let(::listOf).orEmpty()
    }

    fun getAllDefinitionsInFile(file: PsiFile): List<Z80SymbolDefinition> {
        if (file.language == ExxLanguage) {
            return exxSymbols(file).globals().map { toDefinition(file, it, it.name) }
        }
        if (file.language != Z80Language && file.virtualFile?.let(::isZ80VirtualFile) != true) {
            return emptyList()
        }
        val source = sourceSymbols(file)
        val resolved = source.resolve(source.macroExports)
        return resolved.definitions.map { toDefinition(file, it, resolved.qualifiedName(it, "")) }
    }

    private fun toDefinition(file: PsiFile, symbol: Z80SourceSymbol, name: String): Z80SymbolDefinition {
        if (file.language != ExxLanguage) sourceForGenerated(file, symbol.name)?.let { return it }
        val element = if (file.language == Z80Language || file.language == ExxLanguage) file.findElementAt(symbol.offset) else null
        val target = element ?: SourceDefinitionTarget(file, symbol.offset, symbol.name)
        val description = "${symbol.type.name.lowercase().replaceFirstChar { it.uppercase() }} '$name'"
        return Z80SymbolDefinition(name, symbol.type, target, symbol.offset, description)
    }

    internal fun sourceForGenerated(file: PsiFile, name: String): Z80SymbolDefinition? {
        if (!file.viewProvider.contents.startsWith("; Generated by EXX.")) return null
        val procedure = GENERATED_LABEL.matchEntire(name)?.groupValues?.get(1)
        val candidates = findExxDefinitions(file.project, listOf(procedure ?: name)).filter {
            procedure == null || exxSymbols(it.element.containingFile).isProcedure(procedure)
        }
        val stem = file.name.substringBeforeLast('.')
        return candidates.filter { it.element.containingFile.name.substringBeforeLast('.') == stem }
            .singleOrNull() ?: candidates.singleOrNull()
    }

    private val GENERATED_LABEL = Regex("""exx__(.+)_\d+""")

    // Include files can belong to another language in CLion. Keep the original file
    // association and still navigate to the symbol's offset in that file.
    private class SourceDefinitionTarget(
        private val file: PsiFile,
        private val offset: Int,
        private val symbolName: String
    ) : FakePsiElement() {
        override fun getParent(): PsiElement = file
        override fun getContainingFile(): PsiFile = file
        override fun getName(): String = symbolName
        override fun getPresentation(): ItemPresentation = sourceSymbolPresentation(file, offset, symbolName)
        override fun getTextOffset(): Int = offset
        override fun getTextRange(): TextRange = TextRange.from(offset, 0)
        override fun isValid(): Boolean = file.isValid
        override fun canNavigate(): Boolean = file.virtualFile?.isValid == true
        override fun canNavigateToSource(): Boolean = canNavigate()
        override fun navigate(requestFocus: Boolean) {
            file.virtualFile?.let { OpenFileDescriptor(file.project, it, offset).navigate(requestFocus) }
        }
    }

    private val SOURCE_INCLUDES_KEY = Key.create<CachedValue<List<Z80IncludeEntry>>>("z80asm.source.includes")

    fun getIncludeDirectivesInFile(file: PsiFile): List<Z80IncludeEntry> =
        CachedValuesManager.getManager(file.project).getCachedValue(file, SOURCE_INCLUDES_KEY, {
            CachedValueProvider.Result.create(readIncludeDirectives(file), file)
        }, false)

    private fun readIncludeDirectives(file: PsiFile): List<Z80IncludeEntry> {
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
                        directive = matcher.group().trimStart().takeWhile { !it.isWhitespace() },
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
            ProgressManager.checkCanceled()
            if (candidate.virtualFile == targetVf) continue
            val matchingIncludes = getIncludeDirectivesInFile(candidate).filter {
                it.pathString.substringAfterLast('/').equals(targetVf.name, ignoreCase = true)
            }
            if (matchingIncludes.any { findFileReference(project, candidate, it.pathString)?.virtualFile == targetVf }) {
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

        // 2. Use only the current file's actual include ancestors.
        if (currentFile != null) {
            if (sourceSymbols(currentFile).isLinkerSource) return currentFile
            return traceRootParent(currentFile, mutableSetOf())
        }

        val allFiles = getAllProjectZ80Files(project)
        if (allFiles.isEmpty()) return null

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

    fun getAllProjectZ80VirtualFiles(project: Project): List<VirtualFile> = runReadActionSafely {
        val dumbService = DumbService.getInstance(project)
        if (dumbService.isDumb) return@runReadActionSafely emptyList()
        try {
            CachedValuesManager.getManager(project).getCachedValue(project, PROJECT_Z80_FILES_KEY, {
                CachedValueProvider.Result.create(
                    indexedZ80Files(project),
                    VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS,
                    ProjectRootModificationTracker.getInstance(project),
                    dumbService.modificationTracker
                )
            }, false)
        } catch (_: IndexNotReadyException) {
            emptyList()
        }
    }

    private fun indexedZ80Files(project: Project): List<VirtualFile> {
        val scope = GlobalSearchScope.projectScope(project)
        val files = FileTypeIndex.getFiles(Z80FileType, scope).toMutableSet()
        val sourceNames = mutableSetOf<String>()
        FilenameIndex.processAllFileNames({ name ->
            ProgressManager.checkCanceled()
            if (name.substringAfterLast('.', "").lowercase() in SOURCE_EXTENSIONS) {
                sourceNames.add(name)
            }
            true
        }, scope, null)
        for (name in sourceNames) {
            ProgressManager.checkCanceled()
            files.addAll(FilenameIndex.getVirtualFilesByName(name, scope))
        }
        return files.filter(::isZ80VirtualFile).sortedBy { it.path }
    }

    fun getAllProjectZ80Files(project: Project): List<PsiFile> {
        return runReadActionSafely {
            val psiManager = PsiManager.getInstance(project)
            getAllProjectZ80VirtualFiles(project).mapNotNull { psiManager.findFile(it) }
        }
    }

    fun isZ80VirtualFile(file: VirtualFile): Boolean {
        if (!file.isValid || file.isDirectory) return false
        val type = file.fileType
        return !type.isBinary && (type == Z80FileType || file.extension?.lowercase() in SOURCE_EXTENSIONS)
    }

    fun findFileReference(project: Project, currentFile: PsiFile?, pathString: String): PsiFile? {
        return runReadActionSafely {
            val cleanPath = pathString.trim('\"', '\'', '<', '>', ' ', '\t')
            if (cleanPath.isEmpty()) return@runReadActionSafely null

            val requestedFile = File(cleanPath)
            val fileName = requestedFile.name
            if (requestedFile.isAbsolute) {
                val target = LocalFileSystem.getInstance().findFileByPath(cleanPath)
                return@runReadActionSafely target?.let { PsiManager.getInstance(project).findFile(it) }
            }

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

            // An assembler include directory can supply the missing prefix. Keep
            // the entire requested path so duplicate basenames do not cross banks.
            val suffix = "/" + cleanPath.removePrefix("./")
            if (DumbService.isDumb(project)) return@runReadActionSafely null
            val candidates = try {
                FilenameIndex.getVirtualFilesByName(fileName, GlobalSearchScope.projectScope(project))
                    .filterTo(mutableSetOf()) { it.isValid && it.path.endsWith(suffix) }
            } catch (_: IndexNotReadyException) {
                return@runReadActionSafely null
            }
            val target = closestInclude(currentVirtualFile, candidates) ?: return@runReadActionSafely null
            PsiManager.getInstance(project).findFile(target)
        }
    }

    private fun closestInclude(from: VirtualFile?, candidates: Set<VirtualFile>): VirtualFile? {
        if (candidates.size <= 1 || from == null) return candidates.singleOrNull()
        val parentPath = from.parent?.path.orEmpty().split('/')
        val byDistance = candidates.groupBy { target ->
            val targetPath = target.parent?.path.orEmpty().split('/')
            val shared = parentPath.asSequence().zip(targetPath.asSequence())
                .takeWhile { (left, right) -> left == right }.count()
            parentPath.size + targetPath.size - 2 * shared
        }
        return byDistance[byDistance.keys.min()]?.singleOrNull()
    }

    private fun normalizeSymbolName(symbol: String): String {
        return symbol.trim().removeSuffix(":").trim()
    }
}
