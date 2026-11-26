package com.z80asm.plugin.exx

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.util.TextRange
import com.intellij.psi.tree.IElementType
import com.z80asm.plugin.navigation.Z80ResolvedSymbols
import com.z80asm.plugin.navigation.Z80SourceSymbol
import com.z80asm.plugin.navigation.Z80SourceSymbols
import com.z80asm.plugin.navigation.Z80SymbolType
import com.z80asm.plugin.psi.Z80Tokens

/** A tolerant declaration scan for the editor, including incomplete procedure bodies. */
internal class ExxSymbols(source: CharSequence) {
    private data class Token(val text: String, val type: IElementType, val offset: Int, val newLine: Boolean)
    private data class Scope(val start: Int, var end: Int, val depth: Int)
    private data class Local(val symbol: Z80SourceSymbol, val scope: Scope, val layout: String? = null)
    private data class Assembly(val range: TextRange, val source: Z80SourceSymbols, val symbols: Z80ResolvedSymbols)

    private val tokens = tokenize(source)
    private val declarations = mutableMapOf<Int, Z80SourceSymbol>()
    private val globals = mutableListOf<Z80SourceSymbol>()
    private val locals = mutableListOf<Local>()
    private val assembly = mutableListOf<Assembly>()
    private val imports = mutableSetOf<String>()
    private val procedureNames = mutableSetOf<String>()

    init {
        val scopes = mutableListOf<Scope>()
        var index = 0
        while (index < tokens.size) {
            ProgressManager.checkCanceled()
            val token = tokens[index]
            if (token.type == ExxTokens.ASM_OPEN) {
                val close = (index + 1 until tokens.size).firstOrNull { tokens[it].type == ExxTokens.ASM_CLOSE }
                val start = token.offset + 1
                val end = close?.let { tokens[it].offset } ?: source.length
                val raw = Z80SourceSymbols(source.subSequence(start, end))
                val symbols = raw.resolve(raw.macroExports)
                assembly.add(Assembly(TextRange(start, end), raw, symbols))
                for (symbol in symbols.definitions) {
                    val shifted = symbol.copy(offset = start + symbol.offset, name = symbols.qualifiedName(symbol, ""))
                    declarations.putIfAbsent(shifted.offset, shifted)
                    if (scopes.isEmpty() && !raw.isLocalLabel(symbol.name)) globals.add(shifted)
                }
                index = close?.plus(1) ?: tokens.size
                continue
            }
            if (scopes.isEmpty()) {
                val declarationIndex = index + if (token.text == "extern") 1 else 0
                val head = tokens.getOrNull(declarationIndex) ?: break
                val next = tokens.getOrNull(declarationIndex + 1)
                val external = declarationIndex != index
                val nameIndex = afterResultPrefix(declarationIndex)
                val name = tokens.getOrNull(nameIndex)
                when {
                    head.text == "data" && next?.type == ExxTokens.NAME -> {
                        if (external) imports.add(next.text) else global(next, Z80SymbolType.DATA)
                        index = declarationIndex + 2
                        continue
                    }
                    !external && head.text == "field" && next?.type == ExxTokens.NAME && '.' in next.text -> {
                        global(next, Z80SymbolType.FIELD)
                        index += 2
                        continue
                    }
                    name?.type == ExxTokens.NAME && tokens.getOrNull(nameIndex + 1)?.text == "(" -> {
                        val close = matchingParen(nameIndex + 1)
                        if (close != null) {
                            val body = afterClobbers(close + 1)
                            if (external && tokens.getOrNull(body)?.type != ExxTokens.ARROW) {
                                imports.add(name.text)
                            }
                            if (!external && tokens.getOrNull(body)?.text == "{") {
                                global(name, Z80SymbolType.LABEL)
                                procedureNames.add(name.text)
                                val scope = Scope(name.offset, source.length, 1)
                                scopes.add(scope)
                                for (parameter in nameIndex + 2 until close) {
                                    val parameterName = tokens[parameter]
                                    if (parameterName.type != ExxTokens.NAME ||
                                        tokens[parameter - 1].text !in setOf("(", ",")) continue
                                    val layout = tokens.getOrNull(parameter + 2)?.text
                                        ?.takeIf { tokens[parameter + 1].text == ":" }
                                    locals.add(Local(declare(parameterName, Z80SymbolType.PARAMETER), scope, layout))
                                }
                                index = body + 1
                                continue
                            }
                            index = body
                            continue
                        }
                    }
                }
            } else {
                when (token.text) {
                    "{" -> scopes.add(Scope(token.offset, source.length, scopes.size + 1))
                    "}" -> scopes.removeLast().end = token.offset
                    else -> if (isStatementStart(index)) {
                        val scope = scopes.last()
                        if (token.type == ExxTokens.NAME && tokens.getOrNull(index + 1)?.text == ":") {
                            locals.add(Local(declare(token, Z80SymbolType.LABEL), scope))
                        } else {
                            val last = if (token.text == "(") matchingParen(index) else index
                            if (last != null && tokens.getOrNull(last + 1)?.text == "→") {
                                val names = if (last == index) listOf(token) else tokens.subList(index + 1, last)
                                for (name in names.filter { it.type == ExxTokens.NAME }) {
                                    locals.add(Local(declare(name, Z80SymbolType.PARAMETER), scope))
                                }
                            }
                        }
                    }
                }
            }
            index++
        }
    }

    fun declarationAt(offset: Int): Z80SourceSymbol? = declarations[offset]
    fun globalDefinitions(name: String): List<Z80SourceSymbol> = globals.filter { it.name == name }
    fun globals(): List<Z80SourceSymbol> = globals.toList()
    fun imports(name: String): Boolean = name in imports
    fun isProcedure(name: String): Boolean = name in procedureNames

    fun localDefinitions(name: String, offset: Int): List<Z80SourceSymbol> {
        val raw = assembly.firstOrNull { it.range.containsOffset(offset) }
        if (raw != null) {
            val relative = offset - raw.range.startOffset
            val qualified = if (raw.source.isLocalLabel(name)) raw.symbols.qualifyLocal(name, "", relative)
            else qualifyRaw(raw, name, relative)
            val matching = raw.symbols.definitions.filter { raw.symbols.qualifiedName(it, "").equals(qualified, true) }
            return matching.map { it.copy(offset = it.offset + raw.range.startOffset) }
        }
        val index = tokens.binarySearchBy(offset) { it.offset }
        val label = tokens.getOrNull(index - 1)?.text == "goto"
        return listOfNotNull(visibleLocal(name, offset, label)?.symbol)
    }

    fun isLocalReference(name: String, offset: Int): Boolean {
        val raw = assembly.firstOrNull { it.range.containsOffset(offset) }
        val index = tokens.binarySearchBy(offset) { it.offset }
        return raw?.source?.isLocalLabel(name) == true || tokens.getOrNull(index - 1)?.text == "goto"
    }

    fun referenceName(name: String, offset: Int): String? {
        val index = tokens.binarySearchBy(offset) { it.offset }
        if (tokens.getOrNull(index - 1)?.text != "->") return name
        val base = tokens.getOrNull(index - 2)?.text ?: return null
        val layout = visibleLocal(base, offset, false)?.layout ?: return null
        return "$layout.$name"
    }

    private fun visibleLocal(name: String, offset: Int, label: Boolean): Local? =
        locals.filter {
            it.symbol.name == name && offset in it.scope.start until it.scope.end &&
                (it.symbol.type == Z80SymbolType.LABEL) == label &&
                (label || it.symbol.offset <= offset)
        }.maxByOrNull { it.scope.depth }

    private fun qualifyRaw(raw: Assembly, name: String, offset: Int): String =
        if (name.startsWith('@') || raw.source.moduleAt(offset).isEmpty()) name.removePrefix("@")
        else "${raw.source.moduleAt(offset)}.$name"

    private fun global(token: Token, type: Z80SymbolType) {
        globals.add(declare(token, type))
    }

    private fun declare(token: Token, type: Z80SymbolType): Z80SourceSymbol =
        Z80SourceSymbol(token.text, type, token.offset, "").also { declarations[token.offset] = it }

    private fun matchingParen(open: Int): Int? {
        var depth = 0
        for (index in open until tokens.size) {
            when (tokens[index].text) {
                "(" -> depth++
                ")" -> if (--depth == 0) return index
                "{", "}" -> return null
            }
        }
        return null
    }

    private fun afterResultPrefix(start: Int): Int {
        val first = tokens[start]
        if (first.isResultSlot()) return start + 1
        if (first.text != "(") return start

        var slot = start + 1
        while (tokens.getOrNull(slot)?.isResultSlot() == true) {
            when (tokens.getOrNull(slot + 1)?.text) {
                ")" -> return slot + 2
                "," -> slot += 2
                else -> break
            }
        }
        return start
    }

    private fun Token.isResultSlot(): Boolean = type == ExxTokens.REGISTER || type == ExxTokens.FLAG

    private fun afterClobbers(start: Int): Int =
        if (tokens.getOrNull(start)?.text == "clobbers" && tokens.getOrNull(start + 1)?.text == "(") {
            matchingParen(start + 1)?.plus(1) ?: start
        } else start

    private fun isStatementStart(index: Int): Boolean =
        tokens[index].newLine || tokens.getOrNull(index - 1)?.text in setOf("{", "}", ";")

    private companion object {
        fun tokenize(source: CharSequence): List<Token> = buildList {
            val lexer = ExxLexer().apply { start(source) }
            var newLine = true
            while (true) {
                ProgressManager.checkCanceled()
                val type = lexer.tokenType ?: break
                val token = lexer.tokenSequence
                if (ExxTokens.WHITESPACE.contains(type) || ExxTokens.COMMENTS.contains(type)) {
                    newLine = newLine || token.any { it == '\n' || it == '\r' }
                } else {
                    add(Token(token.toString(), type, lexer.tokenStart, newLine))
                    newLine = false
                }
                lexer.advance()
            }
        }
    }
}
