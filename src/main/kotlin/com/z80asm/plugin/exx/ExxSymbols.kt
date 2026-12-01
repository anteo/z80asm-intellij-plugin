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
    private data class Scope(val start: Int, var end: Int, val depth: Int, val literalType: String? = null)
    private data class Local(
        val symbol: Z80SourceSymbol, val scope: Scope, val layout: String? = null, val register: String? = null
    )
    private data class Name(val text: String, val start: Int, val end: Int)
    private data class Assembly(val range: TextRange, val source: Z80SourceSymbols, val symbols: Z80ResolvedSymbols)

    private val tokens = tokenize(source)
    private val declarations = mutableMapOf<Int, Z80SourceSymbol>()
    private val globals = mutableListOf<Z80SourceSymbol>()
    private val locals = mutableListOf<Local>()
    private val assembly = mutableListOf<Assembly>()
    private val imports = mutableListOf<Z80SourceSymbol>()
    private val paths = linkedMapOf<Int, String>()
    private val memberTypes = mutableMapOf<Int, String>()
    private val literalFields = mutableMapOf<Int, String>()
    private val procedureNames = mutableSetOf<String>()
    private val optionalResultMarkers = mutableSetOf<Int>()
    private val procedureLabels = mutableMapOf<String, MutableList<Z80SourceSymbol>>()

    init {
        val scopes = mutableListOf<Scope>()
        var procedure = ""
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
                    head.text == "data" && next?.isName() == true -> {
                        if (external) imports.add(declare(next, Z80SymbolType.DATA)) else global(next, Z80SymbolType.DATA)
                        index = declarationIndex + 2
                        if (tokens.getOrNull(index)?.text == ":") {
                            index = qualifiedAt(index + 1)?.end ?: index + 1
                        }
                        if (tokens.getOrNull(index)?.text == "=") index = entryEnd(index + 1)
                        continue
                    }
                    !external && head.text == "use" && (next?.type == ExxTokens.STRING || next?.text == "{") -> {
                        index = group(index + 1, ::abiPath)
                        continue
                    }
                    !external && head.text in setOf("struct", "layout", "field", "const") &&
                        (next?.isName() == true || next?.text == "{") -> {
                        index = group(index + 1) { declarationEntry(head.text, it) }
                        continue
                    }
                    !external && head.text == "origin" -> {
                        index = entryEnd(index + 1)
                        continue
                    }
                    name?.isName() == true && tokens.getOrNull(nameIndex + 1)?.text == "(" -> {
                        if (!name.newLine && !tokens[nameIndex + 1].newLine) {
                            for (result in declarationIndex until nameIndex) {
                                val marker = tokens[result]
                                if (marker.type == ExxTokens.QUESTION_MARK) optionalResultMarkers.add(marker.offset)
                            }
                        }
                        val close = matchingParen(nameIndex + 1)
                        if (close != null) {
                            val frame = if (external) close + 1 else afterClause(close + 1, "frame")
                            val body = afterClause(frame, "clobbers")
                            if (external && tokens.getOrNull(body)?.type != ExxTokens.ARROW) {
                                imports.add(declare(name, Z80SymbolType.LABEL))
                            }
                            if (!external && tokens.getOrNull(body)?.text == "{") {
                                global(name, Z80SymbolType.LABEL)
                                procedureNames.add(name.text)
                                procedure = name.text
                                val scope = Scope(name.offset, source.length, 1)
                                scopes.add(scope)
                                addParameters(nameIndex + 2, close, scope)
                                index = body + 1
                                continue
                            }
                            index = body
                            continue
                        }
                    }
                }
            } else {
                val scope = scopes.last()
                when (token.text) {
                    "{" -> scopes.add(Scope(token.offset, source.length, scopes.size + 1, literalType(index)))
                    "}" -> scopes.removeLast().end = token.offset
                    else -> {
                        val hasColon = tokens.getOrNull(index + 1)?.text == ":"
                        if (scope.literalType != null) {
                            if (hasColon && token.isMemberName()) {
                                literalFields[token.offset] = "${scope.literalType}.${token.text}"
                            }
                        } else if (hasColon && token.isName()) {
                            val label = declare(token, Z80SymbolType.LABEL)
                            locals.add(Local(label, scope))
                            procedureLabels.getOrPut(procedure) { mutableListOf() }.add(label)
                        } else if (isStatementStart(index)) {
                            addBindings(index, scope)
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
    fun externalDeclarations(name: String): List<Z80SourceSymbol> = imports.filter { it.name == name }
    fun imports(name: String): Boolean = imports.any { it.name == name }
    fun isExternalDeclaration(offset: Int): Boolean = imports.any { it.offset == offset }
    fun isMemberReference(offset: Int): Boolean {
        if (literalFields.containsKey(offset)) return true
        val index = tokens.binarySearchBy(offset) { it.offset }
        return tokens.getOrNull(index)?.isMemberName() == true &&
            tokens.getOrNull(index - 1)?.text in setOf(".", "->")
    }
    fun abiPaths(): Map<Int, String> = paths
    fun memberType(offset: Int): String? = memberTypes[offset]
    fun isProcedure(name: String): Boolean = name in procedureNames
    fun isOptionalResultMarker(offset: Int): Boolean = offset in optionalResultMarkers
    fun procedureLabel(name: String, ordinal: Int): Z80SourceSymbol? =
        procedureLabels[name]?.getOrNull(ordinal - 1)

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
        val access = qualifiedEndingAt(index)
        if (access != null && access.end == access.start + 3 && name in setOf("lo", "hi") &&
            tokens.getOrNull(access.start - 1)?.text != "->") {
            val base = visibleLocal(tokens[access.start].text, offset, false)
            if (base?.register in setOf("BC", "DE", "HL")) return listOfNotNull(base?.symbol)
        }
        if (literalFields.containsKey(offset) || (access != null && access.end > access.start + 1) ||
            tokens.getOrNull(index - 1)?.text == "->") return emptyList()
        val label = tokens.getOrNull(index - 1)?.text == "goto"
        return listOfNotNull(visibleLocal(name, offset, label)?.symbol)
    }

    fun isLocalReference(name: String, offset: Int): Boolean {
        val raw = assembly.firstOrNull { it.range.containsOffset(offset) }
        val index = tokens.binarySearchBy(offset) { it.offset }
        return raw?.source?.isLocalLabel(name) == true || tokens.getOrNull(index - 1)?.text == "goto"
    }

    fun referenceName(name: String, offset: Int): String? {
        literalFields[offset]?.let { return it }
        if (assembly.any { it.range.containsOffset(offset) }) return name
        if (name.endsWith('\'')) return null
        val index = tokens.binarySearchBy(offset) { it.offset }
        val access = qualifiedEndingAt(index) ?: return name
        if (tokens.getOrNull(access.start - 1)?.text == "->") {
            val base = tokens.getOrNull(access.start - 2)?.text ?: return null
            val layout = visibleLocal(base, offset, false)?.layout ?: return null
            return "$layout.${access.text}"
        }
        if (access.start == index) return name
        val base = visibleLocal(tokens[access.start].text, offset, false) ?: return access.text
        val layout = base.layout?.takeIf { base.register == null } ?: return null
        return "$layout.${access.text.substringAfter('.')}"
    }

    private fun declarationEntry(kind: String, start: Int): Int {
        val name = qualifiedAt(start) ?: return start + 1
        val token = tokens[name.end - 1]
        val separator = tokens.getOrNull(name.end)?.text
        when (kind) {
            "const" -> {
                if (separator != "=") return name.end
                global(token, Z80SymbolType.EQUATE, name.text)
                return entryEnd(name.end + 1)
            }
            "struct" -> if (separator == "{") {
                global(token, Z80SymbolType.STRUCT, name.text)
                return group(name.end) { field(it, name.text) }
            }
            "layout" -> if (separator == ":") {
                global(token, Z80SymbolType.STRUCT, name.text)
                val afterSize = name.end + 2
                return if (tokens.getOrNull(afterSize)?.text == "{") {
                    group(afterSize) { field(it, name.text) }
                } else afterSize
            }
            "field" -> if (separator == "{") {
                return group(name.end) { field(it, name.text) }
            } else if ('.' in name.text) {
                return field(start, "")
            }
        }
        return name.end
    }

    private fun field(start: Int, owner: String): Int {
        val name = qualifiedAt(start) ?: return start + 1
        if (tokens.getOrNull(name.end)?.text != ":") return name.end
        val token = tokens[name.end - 1]
        global(token, Z80SymbolType.FIELD, if (owner.isEmpty()) name.text else "$owner.${name.text}")
        val type = qualifiedAt(name.end + 1) ?: return name.end + 1
        memberTypes[token.offset] = type.text
        return type.end
    }

    private fun abiPath(start: Int): Int {
        val token = tokens[start]
        if (token.type == ExxTokens.STRING && token.text.length > 2 && token.text.endsWith('"')) {
            paths[token.offset] = ABI_ESCAPE.replace(token.text.substring(1, token.text.lastIndex)) { it.groupValues[1] }
        }
        return start + 1
    }

    private fun group(start: Int, entry: (Int) -> Int): Int {
        if (tokens.getOrNull(start)?.text != "{") return entry(start)
        var index = start + 1
        while (index < tokens.size && tokens[index].text != "}") {
            ProgressManager.checkCanceled()
            index = if (tokens[index].text in setOf(",", ";")) index + 1 else entry(index)
        }
        return (index + 1).coerceAtMost(tokens.size)
    }

    private fun entryEnd(start: Int): Int {
        var depth = 0
        for (index in start until tokens.size) {
            val token = tokens[index]
            if (depth == 0 && ((index > start && token.newLine) || token.text in setOf("}", ",", ";"))) return index
            when (token.text) {
                "(", "[" -> depth++
                ")", "]" -> depth--
            }
        }
        return tokens.size
    }

    private fun addParameters(start: Int, end: Int, scope: Scope) {
        for (index in start until end) {
            val name = tokens[index]
            if (!name.isName() || tokens[index - 1].text !in setOf("(", ",")) continue
            val type = if (tokens.getOrNull(index + 1)?.text == ":") qualifiedAt(index + 2) else null
            val location = type?.end ?: index + 1
            val register = tokens.getOrNull(location + 1)?.text?.takeIf {
                tokens.getOrNull(location)?.type == ExxTokens.ARROW && it != "stack"
            }
            locals.add(Local(declare(name, Z80SymbolType.PARAMETER), scope, type?.text, register))
        }
    }

    private fun addBindings(index: Int, scope: Scope) {
        val last = if (tokens[index].text == "(") matchingParen(index) ?: return else index
        if (tokens.getOrNull(last + 1)?.text != "→") return
        val names = if (last == index) listOf(tokens[index]) else tokens.subList(index + 1, last)
        val location = last + 2
        val registers = if (tokens.getOrNull(location)?.text == "(") {
            val close = matchingParen(location) ?: return
            tokens.subList(location + 1, close).filter { it.text != "," }
        } else listOfNotNull(tokens.getOrNull(location))
        for ((alias, register) in names.filter { it.isName() }.zip(registers)) {
            locals.add(Local(declare(alias, Z80SymbolType.PARAMETER), scope, register = register.text))
        }
    }

    private fun literalType(open: Int): String? {
        val type = qualifiedEndingAt(open - 1) ?: return null
        return type.text.takeIf { tokens.getOrNull(type.start - 1)?.text in setOf("(", ",", ":") }
    }

    private fun Token.isName(): Boolean = type == ExxTokens.NAME || type == ExxTokens.CONTEXTUAL_KEYWORD

    private fun Token.isMemberName(): Boolean =
        isName() || (type == ExxTokens.REGISTER && !text.endsWith('\'')) ||
            type == ExxTokens.FLAG || type == ExxTokens.TYPE

    private fun qualifiedAt(start: Int): Name? {
        val first = tokens.getOrNull(start)?.takeIf { it.isMemberName() } ?: return null
        val name = StringBuilder(first.text)
        var end = start + 1
        while (tokens.getOrNull(end)?.text == "." && tokens.getOrNull(end + 1)?.isMemberName() == true) {
            name.append('.').append(tokens[end + 1].text)
            end += 2
        }
        return Name(name.toString(), start, end)
    }

    private fun qualifiedEndingAt(end: Int): Name? {
        if (tokens.getOrNull(end)?.isMemberName() != true) return null
        var start = end
        while (tokens.getOrNull(start - 1)?.text == "." && tokens.getOrNull(start - 2)?.isMemberName() == true) start -= 2
        return Name(tokens.subList(start, end + 1).joinToString("") { it.text }, start, end + 1)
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

    private fun global(token: Token, type: Z80SymbolType, name: String = token.text) {
        globals.add(declare(token, type, name))
    }

    private fun declare(token: Token, type: Z80SymbolType, name: String = token.text): Z80SourceSymbol =
        Z80SourceSymbol(name, type, token.offset, "").also { declarations[token.offset] = it }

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
        if (first.isResultSlot()) {
            val suffix = tokens.getOrNull(start + 1)
            return if (suffix?.type == ExxTokens.QUESTION_MARK && !suffix.newLine) start + 2 else start + 1
        }
        if (first.text != "(") return start

        var slot = start + 1
        while (tokens.getOrNull(slot)?.isResultSlot() == true) {
            val end = if (tokens.getOrNull(slot + 1)?.type == ExxTokens.QUESTION_MARK) slot + 2 else slot + 1
            when (tokens.getOrNull(end)?.text) {
                ")" -> return if (slot > start + 1) end + 1 else start
                "," -> slot = end + 1
                else -> break
            }
        }
        return start
    }

    private fun Token.isResultSlot(): Boolean = type == ExxTokens.REGISTER || type == ExxTokens.FLAG

    private fun afterClause(start: Int, name: String): Int =
        if (tokens.getOrNull(start)?.text == name && tokens.getOrNull(start + 1)?.text == "(") {
            matchingParen(start + 1)?.plus(1) ?: start
        } else start

    private fun isStatementStart(index: Int): Boolean =
        tokens[index].newLine || tokens.getOrNull(index - 1)?.text in setOf("{", "}", ";")

    private companion object {
        val ABI_ESCAPE = Regex("""\\(["\\])""")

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
