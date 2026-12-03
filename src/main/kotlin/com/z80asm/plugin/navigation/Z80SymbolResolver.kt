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
import com.z80asm.plugin.exx.ExxTryUse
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
    private val EXX_SCOPE_KEY = Key.create<CachedValue<List<PsiFile>>>("z80asm.exx.visible.files")
    private val EXX_CALL_ARGUMENT_ERRORS_KEY = Key.create<CachedValue<Map<Int, String>>>("z80asm.exx.call.argument.errors")

    private fun sourceSymbols(file: PsiFile): Z80SourceSymbols =
        CachedValuesManager.getManager(file.project).getCachedValue(file, SOURCE_SYMBOLS_KEY, {
            CachedValueProvider.Result.create(Z80SourceSymbols(file.viewProvider.contents), file)
        }, false)

    private fun exxSymbols(file: PsiFile): ExxSymbols =
        CachedValuesManager.getManager(file.project).getCachedValue(file, EXX_SYMBOLS_KEY, {
            val symbols = ExxSymbols(file.viewProvider.contents) { name ->
                // Look up imported guard contracts only when an alias's register is needed.
                visibleExxGuards(file, name).singleOrNull()?.second?.bufferRegister
            }
            CachedValueProvider.Result.create(symbols, file)
        }, false)

    internal fun isInsideExxProcedure(file: PsiFile, offset: Int): Boolean = exxSymbols(file).isInsideProcedure(offset)

    internal fun asmProcedureEntryOffsets(file: PsiFile): List<Int> = sourceSymbols(file).procedureEntryOffsets()

    internal fun abiUsePath(file: PsiFile, offset: Int): String? = exxSymbols(file).abiPaths()[offset]

    internal fun isExxOptionalResultMarker(file: PsiFile, offset: Int): Boolean =
        exxSymbols(file).isOptionalResultMarker(offset)

    internal fun isExxTypeName(file: PsiFile, offset: Int): Boolean {
        val source = exxSymbols(file)
        return source.isTypeReference(offset) || source.declarationAt(offset)?.type == Z80SymbolType.PROCEDURE_TYPE
    }

    internal fun isExxContextualKeyword(file: PsiFile, offset: Int): Boolean = exxSymbols(file).isContextualKeyword(offset)

    internal fun exxViaError(file: PsiFile, offset: Int): String? = exxSymbols(file).viaError(offset)

    internal fun exxBindingError(file: PsiFile, offset: Int): String? {
        val source = exxSymbols(file)
        source.bindingError(offset)?.let { return it }
        val binding = source.typedRegister(offset) ?: return null
        if (binding.register == "IX" || binding.register == "IY") return null
        val procedure = exxVisibleFiles(file).any { exxSymbols(it).procedureTypes(binding.type).isNotEmpty() }
        return if (!procedure) "A typed register alias requires IX or IY"
        else if (binding.register in setOf("BC", "DE", "HL")) null
        else "A procedure pointer requires BC, DE, HL, IX or IY"
    }

    internal fun exxCallArgumentError(file: PsiFile, offset: Int): String? =
        CachedValuesManager.getManager(file.project).getCachedValue(file, EXX_CALL_ARGUMENT_ERRORS_KEY, {
            val source = exxSymbols(file)
            val calls = source.calls()
            val visible = exxVisibleFiles(file).map(::exxSymbols)
            val errors = buildMap {
                for (call in calls) {
                    ProgressManager.checkCanceled()
                    val declarations = if (call.target == null) {
                        visible.flatMap { it.signatures(call.name) }
                    } else {
                        val type = call.target.layout.takeIf { call.target.register != null } ?: continue
                        visible.flatMap { owner -> owner.procedureTypes(type).map { it.signature } }
                    }
                    if (declarations.isEmpty()) continue
                    val tryUse = ExxTryUse.at(file, source, call.offset)
                    val signatures = declarations.groupBy { signature ->
                        signature.parameters.map { it.location } to
                            (signature.outputs to signature.guaranteedOutputs).takeIf { tryUse != null }
                    }.values.map { group ->
                        val first = group.first()
                        first.copy(parameters = first.parameters.mapIndexed { index, parameter ->
                            parameter.copy(hasDefault = group.any { it.parameters[index].hasDefault })
                        })
                    }
                    val checks = signatures.map { signature ->
                        val check = checkExxArguments(call, signature.parameters)
                        val resultError = tryUse?.error(call.name, signature)
                        if (resultError == null || call.offset in check.errors) check else {
                            check.copy(errors = check.errors + (call.offset to resultError))
                        }
                    }
                    val check = checks.singleOrNull() ?: checks.filter { it.aligned }.singleOrNull() ?: continue
                    putAll(check.errors)
                }
            }
            CachedValueProvider.Result.create(errors, *resolutionDependencies(file.project))
        }, false)[offset]

    private data class ExxArgumentCheck(val aligned: Boolean, val errors: Map<Int, String>)

    private fun checkExxArguments(call: ExxSymbols.Call, parameters: List<ExxSymbols.Parameter>): ExxArgumentCheck {
        val errors = mutableMapOf<Int, String>()
        var argumentIndex = 0
        var parameterIndex = 0
        while (argumentIndex < call.arguments.size && parameterIndex < parameters.size) {
            val argument = call.arguments[argumentIndex++]
            val parameter = parameters[parameterIndex++]
            var expected = parameter.location.register ?: continue
            val actual = argument.groupRegister
            val expectedBytes = ExxSymbols.pairBytes(expected)
            if (argument.assignment && actual != null && expectedBytes != null &&
                (actual == expectedBytes.first || actual == expectedBytes.second)) {
                val other = if (actual == expectedBytes.first) expectedBytes.second else expectedBytes.first
                val next = call.arguments.getOrNull(argumentIndex)
                if (next?.assignment != true || next.groupRegister != other) {
                    errors[argument.offset] = "Assignment to $actual requires an adjacent assignment to $other for $expected"
                    return ExxArgumentCheck(false, errors)
                }
                checkExxArgument(argument, actual, parameter.location.layout, errors)
                checkExxArgument(next, other, parameter.location.layout, errors)
                argumentIndex++
                continue
            }

            val actualBytes = ExxSymbols.pairBytes(actual)
            val nextRegister = parameters.getOrNull(parameterIndex)?.location?.register
            if (actual != null && actualBytes != null &&
                ((expected == actualBytes.first && nextRegister == actualBytes.second) ||
                    (expected == actualBytes.second && nextRegister == actualBytes.first))) {
                expected = actual
                parameterIndex++
            }
            checkExxArgument(argument, expected, parameter.location.layout, errors)
        }
        val missing = parameters.drop(parameterIndex).firstOrNull { !it.hasDefault }
        val aligned = argumentIndex == call.arguments.size && missing == null
        if (!aligned) {
            errors[call.offset] = when {
                parameters.lastOrNull()?.hasDefault != true -> "${call.name} expects ${parameters.size} arguments"
                argumentIndex < call.arguments.size -> "${call.name} expects at most ${parameters.size} arguments"
                missing != null -> "${call.name}: missing required argument ${missing.name}"
                else -> "${call.name} expects ${parameters.size} arguments"
            }
        }
        return ExxArgumentCheck(aligned, errors)
    }

    private fun checkExxArgument(
        argument: ExxSymbols.CallArgument, expected: String, layout: String?, errors: MutableMap<Int, String>
    ) {
        val actual = argument.location ?: return
        if (expected != actual.register) {
            errors[argument.offset] = "Argument expects $expected, got ${actual.register}"
        } else if (argument.alias && layout != null && layout != actual.layout) {
            errors[argument.offset] = "Argument requires layout $layout, got ${actual.layout ?: "an untyped register"}"
        }
    }

    internal fun findAbiFile(file: PsiFile, path: String): PsiFile? {
        val target = if (path.startsWith('/')) LocalFileSystem.getInstance().findFileByPath(path)
        else file.virtualFile?.parent?.findFileByRelativePath(path)
        val resolved = target?.canonicalFile ?: target ?: return null
        if (resolved.fileType != ExxFileType) return null
        return PsiManager.getInstance(file.project).findFile(resolved)
    }

    private fun exxVisibleFiles(file: PsiFile): List<PsiFile> =
        CachedValuesManager.getManager(file.project).getCachedValue(file, EXX_SCOPE_KEY, {
            val visited = linkedMapOf(abiIdentity(file) to file)
            val pending = ArrayDeque<PsiFile>().apply { add(file) }
            while (pending.isNotEmpty()) {
                ProgressManager.checkCanceled()
                val source = pending.removeFirst()
                for (path in exxSymbols(source).abiPaths().values) {
                    val target = findAbiFile(source, path) ?: continue
                    if (visited.putIfAbsent(abiIdentity(target), target) == null) pending.addLast(target)
                }
            }
            CachedValueProvider.Result.create(visited.values.toList(), *resolutionDependencies(file.project))
        }, false)

    private fun abiIdentity(file: PsiFile) = file.virtualFile?.let { it.canonicalFile ?: it }

    private fun visibleExxGuards(file: PsiFile, name: String): List<Pair<PsiFile, ExxSymbols.GuardDefinition>> =
        exxVisibleFiles(file).flatMap { owner -> exxSymbols(owner).guardDefinitions(name).map { owner to it } }

    internal fun isCyclicAbiUse(file: PsiFile, path: String): Boolean =
        findAbiFile(file, path)?.let { target ->
            val source = abiIdentity(file)
            exxVisibleFiles(target).any { abiIdentity(it) == source }
        } == true

    internal fun isExxExternal(file: PsiFile, offset: Int): Boolean =
        file.language == ExxLanguage && exxSymbols(file).isExternalDeclaration(offset)

    internal fun isExxBitField(file: PsiFile, offset: Int): Boolean = exxSymbols(file).isBitField(offset)

    internal fun isExxContextualReference(file: PsiFile, offset: Int): Boolean = exxSymbols(file).isContextualReference(offset)

    internal fun refersToExxExternal(source: PsiElement, name: String, target: PsiElement): Boolean {
        val file = source.containingFile ?: return false
        val targetFile = target.containingFile ?: return false
        if (source == target || file.language != ExxLanguage || !isExxExternal(targetFile, target.textOffset)) return false
        val symbols = exxSymbols(file)
        if (symbols.viaReference(source.textOffset) != null || symbols.guardCall(source.textOffset) != null) return false
        if (symbols.isTypeReference(source.textOffset) || symbols.localDefinitions(name, source.textOffset).isNotEmpty()) return false
        val lookup = symbols.referenceName(name, source.textOffset) ?: return false
        return exxSymbols(targetFile).declarationAt(target.textOffset)?.name == lookup && targetFile in exxVisibleFiles(file)
    }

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
        findNestedGeneratedFields(context, currentFile, names).takeIf { it.isNotEmpty() }?.let { return@runReadActionSafely it }
        if (DumbService.isDumb(project)) return@runReadActionSafely emptyList()

        val fallback = projectResolutionContext(project)
        val fallbackNames = lookupNames(fallback, currentFile, cleanName, offset)
        val allNames = (names + fallbackNames).distinct()
        findMatches(fallback, currentFile, allNames).ifEmpty {
            if (currentFile != null && offset != null && sourceSymbols(currentFile).isLocalLabel(cleanName)) {
                emptyList()
            } else {
                findNestedGeneratedFields(fallback, currentFile, allNames)
                    .ifEmpty { findExxDefinitions(project, allNames) }
            }
        }
    }

    private fun findFromExx(project: Project, file: PsiFile, name: String, offset: Int?): List<Z80SymbolDefinition> {
        val source = exxSymbols(file)
        val lookup = if (offset == null) name else {
            source.viaReference(offset)?.let { return findViaDefinitions(project, it) }
            source.guardCall(offset)?.let { guard ->
                return visibleExxGuards(file, guard).map { (owner, definition) -> toDefinition(owner, definition.symbol, guard) }
            }
            if (source.isContextualKeyword(offset)) return emptyList()
            source.localDefinitions(name, offset).takeIf { it.isNotEmpty() }?.let { locals ->
                return locals.map { toDefinition(file, it, it.name) }
            }
            if (source.isLocalReference(name, offset)) return emptyList()
            source.referenceName(name, offset) ?: return emptyList()
        }
        val visible = exxVisibleFiles(file)
        if (offset != null && source.isTypeReference(offset)) {
            val types = visible.flatMap { owner ->
                exxSymbols(owner).procedureTypes(lookup).map { toDefinition(owner, it.symbol, lookup) }
            }
            if (types.isNotEmpty()) return types
            val layouts = visibleExxDefinitions(visible, lookup).filter { it.second.type == Z80SymbolType.STRUCT }
            if (layouts.isNotEmpty()) return layouts.map { (owner, layout) -> toDefinition(owner, layout, lookup) }
            return findSymbolDefinitions(project, null, lookup).filter { it.type == Z80SymbolType.STRUCT }
        }
        val externals = visible.flatMap { candidate ->
            exxSymbols(candidate).externalDeclarations(lookup).map { toDefinition(candidate, it, it.name) }
        }
        val via = externals.filter { exxSymbols(it.element.containingFile).viaClause(it.offset) != null }
        if (via.isNotEmpty()) return via.filterNot { it.element.containingFile == file && it.offset == offset }
        val external = externals.isNotEmpty()
        val globals = visibleExxDefinitions(visible, lookup)
            .filterNot { external && it.second.type == Z80SymbolType.MODULE }
        if (globals.isNotEmpty()) return globals.map { (owner, symbol) -> toDefinition(owner, symbol, symbol.name) }
        if (external) {
            findPublicDefinitions(project, lookup).takeIf { it.isNotEmpty() }?.let { return it }
        }
        val definitions = findSymbolDefinitions(project, null, lookup)
        if (!external) {
            if (definitions.isNotEmpty() || '.' !in lookup) return definitions
            return findSymbolDefinitions(project, null, lookup.replace('.', '_'))
        }
        return definitions.filterNot { it.type == Z80SymbolType.MODULE }
            .ifEmpty { if (definitions.isEmpty()) emptyList() else findImportedExxDefinitions(project, lookup) }
            .ifEmpty { externals.filterNot { it.element.containingFile == file && it.offset == offset } }
    }

    private fun findViaDefinitions(project: Project, reference: ExxSymbols.ViaReference): List<Z80SymbolDefinition> {
        val names = listOf(reference.name)
        val accepts: (Z80SymbolType) -> Boolean = if (reference.macro) {
            { it == Z80SymbolType.MACRO }
        } else {
            { it in VIA_OPERAND_TYPES }
        }
        val scoped = findMatches(resolutionContext(project, null), null, names, accepts)
        if (scoped.isNotEmpty() || DumbService.isDumb(project)) return scoped
        return findMatches(projectResolutionContext(project), null, names, accepts)
    }

    private val VIA_OPERAND_TYPES = setOf(
        Z80SymbolType.LABEL, Z80SymbolType.EQUATE, Z80SymbolType.DATA, Z80SymbolType.FIELD, Z80SymbolType.STRUCT
    )

    private fun visibleExxDefinitions(files: List<PsiFile>, name: String): List<Pair<PsiFile, Z80SourceSymbol>> {
        fun exact(qualified: String) = files.flatMap { file ->
            exxSymbols(file).globalDefinitions(qualified).map { file to it }
        }
        exact(name).takeIf { it.isNotEmpty() }?.let { return it }
        val parts = name.split('.')
        // Nested fields are declared on their own type, not repeated on every owner.
        for (length in parts.lastIndex downTo 2) {
            var matches = exact(parts.take(length).joinToString(".")).filter { it.second.type == Z80SymbolType.FIELD }
            for (index in length until parts.size) {
                if (matches.isEmpty()) break
                val member = parts[index]
                matches = matches.flatMap { (owner, field) ->
                    when (val type = exxSymbols(owner).memberType(field.offset)) {
                        "u16" -> if (index == parts.lastIndex && member in setOf("lo", "hi")) {
                            listOf(owner to field)
                        } else emptyList()
                        "u8", null -> emptyList()
                        else -> exact("$type.$member")
                    }
                }
            }
            if (matches.isNotEmpty()) return matches.distinct()
        }
        return emptyList()
    }

    private fun findPublicDefinitions(project: Project, name: String): List<Z80SymbolDefinition> {
        return findCandidates(project, name, ::isZ80VirtualFile).flatMap { file ->
            sourceSymbols(file).exportedDefinitions(name).map { toDefinition(file, it, name) }
        }.distinctBy { it.element.containingFile to it.offset }
    }

    private fun findImportedExxDefinitions(project: Project, name: String): List<Z80SymbolDefinition> =
        findExxDefinitions(project, listOf(name)).filterNot { it.type == Z80SymbolType.MODULE }

    private fun findExxDefinitions(project: Project, names: List<String>, includeAbi: Boolean = false): List<Z80SymbolDefinition> {
        for (name in names) {
            val matches = findCandidates(project, name.substringAfterLast('.')) {
                it.fileType == ExxFileType && (includeAbi || it.extension.equals("exx", true))
            }
                .flatMap { file ->
                    val symbols = exxSymbols(file)
                    symbols.globalDefinitions(name).filterNot { symbols.isBitField(it.offset) }
                        .map { toDefinition(file, it, name) }
                }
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
        context: ResolutionContext, file: PsiFile?, names: List<String>, accepts: ((Z80SymbolType) -> Boolean)? = null
    ): List<Z80SymbolDefinition> {
        val unindexed = file?.takeUnless { context.symbols.containsKey(it) }?.let {
            val resolved = sourceSymbols(it).resolve(context.macros)
            resolved.definitions.map { symbol -> ScopedSymbol(it, symbol, resolved.qualifiedName(symbol, "")) }
        }.orEmpty()

        for (name in names) {
            val named = unindexed.filter { it.name.equals(name, true) } + context.names[name.lowercase()].orEmpty()
            val matches = if (accepts == null) named else named.filter { accepts(it.symbol.type) }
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

    private fun findNestedGeneratedFields(
        context: ResolutionContext, file: PsiFile?, names: List<String>
    ): List<Z80SymbolDefinition> {
        for (name in names) {
            val parts = name.split('.')
            for (length in parts.lastIndex downTo 2) {
                val prefix = parts.take(length).joinToString(".")
                val suffix = parts.drop(length).joinToString(".")
                val matches = findMatches(context, file, listOf(prefix)).flatMap { definition ->
                    val owner = definition.element.containingFile
                    val memberType = if (owner.language == ExxLanguage) exxSymbols(owner).memberType(definition.offset)
                        else null
                    if (memberType == null) emptyList() else {
                        visibleExxDefinitions(exxVisibleFiles(owner), "$memberType.$suffix")
                            .filterNot { (source, field) -> isExxBitField(source, field.offset) }
                            .map { (source, field) -> toDefinition(source, field, field.name) }
                    }
                }
                if (matches.isNotEmpty()) return matches.distinctBy { it.element }
            }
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
        if (file.language != ExxLanguage) sourceForGenerated(file, symbol.name, symbol.offset)?.let { return it }
        val element = if (file.language == Z80Language || file.language == ExxLanguage) file.findElementAt(symbol.offset) else null
        val target = element ?: SourceDefinitionTarget(file, symbol.offset, symbol.name)
        val kind = symbol.type.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        val description = "$kind '$name'"
        return Z80SymbolDefinition(name, symbol.type, target, symbol.offset, description)
    }

    internal fun sourceForGenerated(file: PsiFile, name: String, offset: Int): Z80SymbolDefinition? {
        if (!file.viewProvider.contents.startsWith("; Generated by EXX.")) return null
        val local = GENERATED_LOCAL_LABEL.matchEntire(name)
        val global = GENERATED_LABEL.matchEntire(name)
        val procedure = global?.groupValues?.get(1) ?: local?.let {
            val source = sourceSymbols(file)
            source.resolve(source.macroExports).localParent(offset)?.name
        }
        val spelling = procedure ?: name.removePrefix("@")
        var candidates = findExxDefinitions(file.project, listOf(spelling), includeAbi = procedure == null)
        if (procedure != null) {
            candidates = candidates.filter { exxSymbols(it.element.containingFile).isProcedure(procedure) }
        } else if (candidates.isEmpty()) {
            candidates = generatedExxFields(file.project, spelling)
        }
        val selected = generatedSource(file, candidates) ?: return null
        val ordinal = (local ?: global)?.groupValues?.last()?.toIntOrNull()
        if (procedure != null && ordinal != null) {
            val sourceFile = selected.element.containingFile
            val label = exxSymbols(sourceFile).procedureLabel(procedure, ordinal)
            if (label != null) return toDefinition(sourceFile, label, label.name)
        }
        return selected
    }

    private fun generatedSource(file: PsiFile, candidates: List<Z80SymbolDefinition>): Z80SymbolDefinition? {
        val stem = file.name.substringBeforeLast('.')
        return candidates.filter { it.element.containingFile.name.substringBeforeLast('.') == stem }
            .singleOrNull() ?: candidates.singleOrNull()
    }

    private fun generatedExxFields(project: Project, spelling: String): List<Z80SymbolDefinition> {
        val separator = if ('.' in spelling) '.' else '_'
        val owners = spelling.indices.filter { spelling[it] == separator && it > 0 && it < spelling.lastIndex }
            .flatMap { index ->
                val word = spelling.substring(0, index).substringAfterLast('.')
                findCandidates(project, word) { it.fileType == ExxFileType }
            }.distinct()
        fun assemblerName(name: String): String = if (separator == '_') name.replace('.', '_') else name

        fun fields(files: List<PsiFile>, remaining: String, layout: String? = null): List<Pair<PsiFile, Z80SourceSymbol>> =
            files.flatMap { owner ->
                val source = exxSymbols(owner)
                source.globals().filter { it.type == Z80SymbolType.FIELD && !source.isBitField(it.offset) }.flatMap field@{ field ->
                    val fieldName = if (layout == null) field.name else {
                        field.name.removePrefix("$layout.").takeIf { it != field.name } ?: return@field emptyList()
                    }
                    val emitted = assemblerName(fieldName)
                    when {
                        emitted == remaining -> listOf(owner to field)
                        remaining.startsWith("$emitted$separator") -> {
                            val type = source.memberType(field.offset) ?: return@field emptyList()
                            fields(files, remaining.substring(emitted.length + 1), type)
                        }
                        else -> emptyList()
                    }
                }
            }
        return owners.flatMap { owner -> fields(exxVisibleFiles(owner), spelling) }
            .distinct().map { (owner, field) -> toDefinition(owner, field, field.name) }
    }

    internal fun flattenedFieldNames(project: Project, name: String): Set<String> {
        val result = linkedSetOf<String>()
        fun add(type: String, members: String, visited: Set<String>) {
            result.add("$type.$members".replace('.', '_'))
            if (type in visited) return
            for (file in findCandidates(project, type.substringAfterLast('.')) { it.fileType == ExxFileType }) {
                val symbols = exxSymbols(file)
                for (field in symbols.globals()) {
                    if (symbols.memberType(field.offset) == type) {
                        val parent = field.name.substringBeforeLast('.')
                        add(parent, "${field.name.substringAfterLast('.')}.$members", visited + type)
                    }
                }
            }
        }
        add(name.substringBeforeLast('.'), name.substringAfterLast('.'), emptySet())
        return result
    }

    private val GENERATED_LABEL = Regex("""exx__(.+)_(\d+)""")
    private val GENERATED_LOCAL_LABEL = Regex("""[.@]exx__(\d+)""")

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
            if (file.language == ExxLanguage && elem.node.elementType.language == ExxLanguage) {
                return abiUsePath(file, elem.textOffset)?.let { findAbiFile(file, it) }
            }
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
