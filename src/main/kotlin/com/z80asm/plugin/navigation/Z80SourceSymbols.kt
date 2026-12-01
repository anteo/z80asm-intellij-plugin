package com.z80asm.plugin.navigation

import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.Z80SimpleLexer
import com.z80asm.plugin.psi.Z80Tokens

internal data class Z80SourceSymbol(
    val name: String,
    val type: Z80SymbolType,
    val offset: Int,
    val module: String
) {
    fun qualifiedName(inheritedModule: String): String =
        when {
            name.startsWith('@') -> name.removePrefix("@").removePrefix("!")
            type == Z80SymbolType.MACRO -> name
            else -> qualify(qualify(inheritedModule, module), name.removePrefix("!"))
        }
}

internal data class Z80MacroExport(val parameter: Int, val suffix: String, val type: Z80SymbolType)

internal data class Z80MacroCall(
    val name: String,
    val offset: Int,
    val arguments: List<Z80SourceSymbol?>
) {
    fun definitions(exports: List<Z80MacroExport>): List<Z80SourceSymbol> = exports.mapNotNull { export ->
        arguments.getOrNull(export.parameter)?.let { argument ->
            argument.copy(name = argument.name + export.suffix, type = export.type)
        }
    }
}

internal fun qualify(module: String, name: String): String = when {
    module.isEmpty() -> name
    name.isEmpty() -> module
    else -> "$module.$name"
}

internal class Z80SourceSymbols(text: CharSequence) {
    private val symbols = mutableListOf<Z80SourceSymbol>()
    private val moduleChanges = mutableListOf<Pair<Int, String>>()
    private val macros = mutableMapOf<String, List<Z80MacroExport>>()
    private val calls = mutableListOf<Z80MacroCall>()
    private val macroArguments = mutableMapOf<Int, Z80MacroCall>()
    private val publicNames = mutableSetOf<String>()
    private val externalNames = mutableSetOf<String>()
    private val globalNames = mutableSetOf<String>()
    private var hasSection = false

    val definitions: List<Z80SourceSymbol> get() = symbols
    val macroExports: Map<String, List<Z80MacroExport>> get() = macros
    val hasModules: Boolean get() = moduleChanges.isNotEmpty()
    val isLinkerSource: Boolean get() =
        hasSection || publicNames.isNotEmpty() || externalNames.isNotEmpty() || globalNames.isNotEmpty()

    init {
        val modules = mutableListOf<String>()
        var module = ""
        var structure: String? = null
        var defvars = false
        var macro: Macro? = null
        forEachLine(text) { line ->
            val first = line.first()
            val second = line.getOrNull(1)
            val directive = first.text.lowercase().removePrefix(".")
            val currentMacro = macro

            when {
                currentMacro != null -> {
                    if (directive == "endm" && first.type == Z80Tokens.DIRECTIVE) {
                        macros[currentMacro.name] = currentMacro.exports
                        macro = null
                    } else {
                        currentMacro.readExport(line)
                    }
                }
                defvars -> {
                    if (first.isName() && second?.text?.lowercase() in DEFVARS_FIELDS) {
                        symbols.add(Z80SourceSymbol(first.name, Z80SymbolType.FIELD, first.offset, module))
                    }
                    if (line.any { it.text == "}" }) defvars = false
                }
                structure != null -> {
                    if (directive == "ends" && first.type == Z80Tokens.DIRECTIVE) {
                        structure = null
                    } else if (second != null && first.isName() &&
                        (first.type == Z80Tokens.LABEL || first.offset == 0 ||
                            text[first.offset - 1] in "\r\n")) {
                        symbols.add(Z80SourceSymbol(
                            qualify(structure!!, first.name), Z80SymbolType.FIELD, first.offset, module
                        ))
                    }
                }
                directive == "module" && first.type == Z80Tokens.DIRECTIVE && second?.isName() == true -> {
                    symbols.add(Z80SourceSymbol(second.name, Z80SymbolType.MODULE, second.offset, module))
                    modules.add(second.name)
                    module = modules.joinToString(".")
                    moduleChanges.add(first.offset to module)
                }
                (directive == "endmod" || directive == "endmodule") && first.type == Z80Tokens.DIRECTIVE -> {
                    modules.removeLastOrNull()
                    module = modules.joinToString(".")
                    moduleChanges.add(first.offset to module)
                }
                directive == "struct" && first.type == Z80Tokens.DIRECTIVE && second?.isName() == true -> {
                    structure = second.name
                    symbols.add(Z80SourceSymbol(second.name, Z80SymbolType.STRUCT, second.offset, module))
                }
                directive == "defvars" && first.type == Z80Tokens.DIRECTIVE -> {
                    defvars = line.any { it.text == "{" } && line.none { it.text == "}" }
                }
                directive == "macro" && first.type == Z80Tokens.DIRECTIVE && second?.isName() == true -> {
                    symbols.add(Z80SourceSymbol(second.name, Z80SymbolType.MACRO, second.offset, ""))
                    macro = Macro(second.name.lowercase(), arguments(line.drop(2)))
                }
                second?.text?.removePrefix(".").equals("macro", ignoreCase = true) && first.isName() -> {
                    symbols.add(Z80SourceSymbol(first.name, Z80SymbolType.MACRO, first.offset, ""))
                    macro = Macro(first.name.lowercase(), arguments(line.drop(2)))
                }
                directive in LINKAGE_DIRECTIVES && first.type == Z80Tokens.DIRECTIVE -> {
                    val names = arguments(line.drop(1)).filterNotNull().map { it.name }
                    when (directive) {
                        "public" -> publicNames.addAll(names)
                        "extern" -> externalNames.addAll(names)
                        "global" -> globalNames.addAll(names)
                    }
                }
                directive == "section" && first.type == Z80Tokens.DIRECTIVE -> hasSection = true
                directive == "defc" && first.type == Z80Tokens.DIRECTIVE &&
                    second?.isName() == true && line.getOrNull(2)?.text == "=" -> {
                    symbols.add(Z80SourceSymbol(second.name, Z80SymbolType.EQUATE, second.offset, module))
                }
                else -> {
                    val type = ordinarySymbol(first, second)
                        ?: Z80SymbolType.LABEL.takeIf {
                            second == null && first.type == Z80Tokens.IDENTIFIER &&
                                (first.offset == 0 || text[first.offset - 1] in "\r\n")
                        }
                    if (type != null) {
                        symbols.add(Z80SourceSymbol(first.name, type, first.offset, module))
                    } else if (first.type == Z80Tokens.IDENTIFIER && second != null) {
                        val args = arguments(line.drop(1)).map { argument ->
                            argument?.let { Z80SourceSymbol(it.name, Z80SymbolType.LABEL, it.offset, module) }
                        }
                        if (args.any { it != null }) {
                            val call = Z80MacroCall(first.name.lowercase(), first.offset, args)
                            calls.add(call)
                            args.filterNotNull().forEach { macroArguments[it.offset] = call }
                        }
                    }
                }
            }
        }
    }

    fun definitionAt(offset: Int): Z80SourceSymbol? =
        symbols.binarySearchBy(offset) { it.offset }.takeIf { it >= 0 }?.let(symbols::get)

    fun macroCallAt(offset: Int): Z80MacroCall? = macroArguments[offset]

    fun procedureEntryOffsets(): List<Int> {
        val globalLabels = symbols.asSequence()
            .filter { it.type == Z80SymbolType.LABEL && !isLocalLabel(it.name) }.map { it.offset }
        val romEntries = calls.asSequence()
            .filter { it.name == "rom_entry" && it.arguments.firstOrNull()?.let { name -> !isLocalLabel(name.name) } == true }
            .map { it.offset }
        return (globalLabels + romEntries).sorted().toList()
    }

    fun imports(name: String): Boolean =
        name in externalNames || (name in globalNames && symbols.none { it.name == name && it.type != Z80SymbolType.MODULE })

    fun exportedDefinitions(name: String): List<Z80SourceSymbol> =
        if (name in publicNames || name in globalNames) {
            symbols.filter { it.name == name && it.type != Z80SymbolType.MODULE }
        } else emptyList()

    fun isLocalLabel(name: String): Boolean =
        name.startsWith('.') || (isLinkerSource && name.startsWith('@'))

    fun resolve(macros: Map<String, List<Z80MacroExport>>): Z80ResolvedSymbols {
        val generated = calls.flatMap { call -> call.definitions(macros[call.name].orEmpty()) }
        return Z80ResolvedSymbols(
            this,
            (symbols + generated).sortedWith(compareBy<Z80SourceSymbol> { it.offset }
                .thenBy { it.type == Z80SymbolType.LABEL })
        )
    }

    fun moduleAt(offset: Int): String {
        return moduleChangeAt(offset)?.second.orEmpty()
    }

    fun moduleStartAt(offset: Int): Int = moduleChangeAt(offset)?.first ?: 0

    private fun moduleChangeAt(offset: Int): Pair<Int, String>? {
        val index = moduleChanges.binarySearchBy(offset) { it.first }
        return moduleChanges.getOrNull(if (index >= 0) index else -index - 2)
    }

    private data class Token(val text: String, val offset: Int, val type: IElementType) {
        val name: String get() = text.removeSuffix(":")
        fun isName(): Boolean = SYMBOL_NAME.matches(name)
    }

    private class Macro(val name: String, val parameters: List<Token?>) {
        val exports = mutableListOf<Z80MacroExport>()

        fun readExport(line: List<Token>) {
            val first = line.first()
            val type = ordinarySymbol(first, line.getOrNull(1)) ?: return
            if (type != Z80SymbolType.LABEL && type != Z80SymbolType.EQUATE) return
            val index = parameters.indexOfFirst { parameter ->
                parameter != null && (first.name == parameter.name ||
                    (parameter.name.endsWith('?') && first.name.startsWith(parameter.name)))
            }
            if (index >= 0) {
                exports.add(Z80MacroExport(index, first.name.removePrefix(parameters[index]!!.name), type))
            }
        }
    }

    private companion object {
        val SYMBOL_NAME = Regex("""[@.!]?[a-zA-Z_][\w?.]*""")
        val EQUATES = setOf("equ", "equs", "defc", "set")
        val DATA = setOf("db", "dw", "ds", "defb", "defw", "defm", "defc")
        val LINKAGE_DIRECTIVES = setOf("public", "extern", "global")
        val DEFVARS_FIELDS = setOf("ds.b", "ds.w", "ds.p", "ds.q", "ds.l")

        fun ordinarySymbol(first: Token, second: Token?): Z80SymbolType? {
            if (first.type != Z80Tokens.LABEL && first.type != Z80Tokens.IDENTIFIER) return null
            val directive = second?.text?.lowercase()?.removePrefix(".")
            return when {
                second?.text == "=" || (second?.type == Z80Tokens.DIRECTIVE && directive in EQUATES) ->
                    Z80SymbolType.EQUATE
                second?.type == Z80Tokens.DIRECTIVE && directive in DATA -> Z80SymbolType.DATA
                first.type == Z80Tokens.LABEL || second?.type == Z80Tokens.INSTRUCTION -> Z80SymbolType.LABEL
                else -> null
            }
        }

        // Only bare-symbol arguments can be used as definitions. Preserve their positions
        // even when another argument contains a string, expression, or nested comma.
        fun arguments(tokens: List<Token>): List<Token?> {
            val result = mutableListOf<Token?>()
            var start = 0
            var depth = 0
            for ((index, token) in tokens.withIndex()) {
                when (token.text) {
                    "(", "[", "{" -> depth++
                    ")", "]", "}" -> depth--
                    "," -> if (depth == 0) {
                        result.add(tokens[start].takeIf { index == start + 1 && it.isName() })
                        start = index + 1
                    }
                }
            }
            result.add(tokens.getOrNull(start)?.takeIf { tokens.size == start + 1 && it.isName() })
            return result
        }

        fun forEachLine(text: CharSequence, action: (List<Token>) -> Unit) {
            val lexer = Z80SimpleLexer().apply { start(text) }
            val line = mutableListOf<Token>()
            fun finishLine() {
                if (line.isNotEmpty()) {
                    ProgressManager.checkCanceled()
                    action(line)
                    line.clear()
                }
            }
            while (true) {
                val type = lexer.getTokenType() ?: break
                when (type) {
                    Z80Tokens.NEWLINE -> finishLine()
                    Z80Tokens.BLOCK_COMMENT -> if (lexer.getTokenText().contains('\n')) finishLine()
                    Z80Tokens.WHITESPACE, Z80Tokens.COMMENT -> Unit
                    else -> line.add(Token(lexer.getTokenText(), lexer.getTokenStart(), type))
                }
                lexer.advance()
            }
            finishLine()
        }
    }
}

internal class Z80ResolvedSymbols(
    private val source: Z80SourceSymbols,
    val definitions: List<Z80SourceSymbol>
) {
    private val anchors = definitions.filter {
        it.type in ANCHOR_TYPES && !source.isLocalLabel(it.name) && !it.name.removePrefix("@").startsWith('!')
    }.groupBy { it.module }

    fun localParent(offset: Int): Z80SourceSymbol? {
        val candidates = anchors[source.moduleAt(offset)] ?: return null
        // Find the final anchor at or before the cursor. Several macro exports can share
        // an offset, so keep the final one (the label, after any equates).
        val next = candidates.binarySearchFirstAfter(offset)
        return candidates.getOrNull(next - 1)?.takeIf { it.offset >= source.moduleStartAt(offset) }
    }

    fun qualifyLocal(name: String, inheritedModule: String, offset: Int): String {
        val parent = localParent(offset)?.qualifiedName(inheritedModule)
            ?: qualify(qualify(inheritedModule, source.moduleAt(offset)), "_")
        return parent + "." + name.drop(1)
    }

    fun qualifiedName(symbol: Z80SourceSymbol, inheritedModule: String): String {
        if (!source.isLocalLabel(symbol.name)) return symbol.qualifiedName(inheritedModule)
        return qualifyLocal(symbol.name, inheritedModule, symbol.offset)
    }

    private fun List<Z80SourceSymbol>.binarySearchFirstAfter(offset: Int): Int {
        var start = 0
        var end = size
        while (start < end) {
            val mid = (start + end) ushr 1
            if (this[mid].offset <= offset) start = mid + 1 else end = mid
        }
        return start
    }

    private companion object {
        val ANCHOR_TYPES = setOf(Z80SymbolType.LABEL, Z80SymbolType.EQUATE, Z80SymbolType.DATA)
    }
}
