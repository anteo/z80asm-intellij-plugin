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
internal class ExxSymbols(source: CharSequence, private val resolveGuardBuffer: (String) -> String? = { null }) {
    data class RegisterLocation(val register: String?, val layout: String?)
    data class CallArgument(
        val offset: Int, val location: RegisterLocation? = null, val alias: Boolean = false,
        val assignment: Boolean = false, val prefixUpdate: Boolean = false
    ) {
        val groupRegister: String?
            get() = if (prefixUpdate) null else location?.register
    }
    data class Call(val name: String, val offset: Int, val arguments: List<CallArgument>, val target: RegisterLocation?)
    data class Parameter(val name: String, val offset: Int, val location: RegisterLocation, val hasDefault: Boolean)
    data class Signature(val parameters: List<Parameter>, val outputs: List<String>, val guaranteedOutputs: Set<String>)
    data class ProcedureType(val symbol: Z80SourceSymbol, val signature: Signature)
    data class GuardDefinition(val symbol: Z80SourceSymbol, val bufferRegister: String?)
    data class TypedRegister(val type: String, val register: String)
    data class ViaClause(val macro: String, val operands: List<String>)
    data class ViaReference(val name: String, val macro: Boolean = false)

    private data class Token(val text: String, val type: IElementType, val offset: Int, val newLine: Boolean)
    private data class Scope(
        val start: Int, var end: Int, val depth: Int, val literalType: String? = null, val guardBody: Boolean = false
    )
    private data class Local(
        val symbol: Z80SourceSymbol, val scope: Scope, val layout: String? = null, val register: String? = null,
        val visibleFrom: Int = symbol.offset, val guardBuffer: String? = null
    )
    private data class Name(val text: String, val start: Int, val end: Int)
    private data class StackBlock(val keyword: Int, val body: Int, val alias: Token, val register: Token)
    private data class Guard(val name: Token, val body: Int, val parameters: List<Token>, val stack: StackBlock?)
    private data class Assembly(val range: TextRange, val source: Z80SourceSymbols, val symbols: Z80ResolvedSymbols)

    private val tokens = tokenize(source)
    private val declarations = mutableMapOf<Int, Z80SourceSymbol>()
    private val globals = mutableListOf<Z80SourceSymbol>()
    private val locals = mutableListOf<Local>()
    private val assembly = mutableListOf<Assembly>()
    private val imports = mutableListOf<Z80SourceSymbol>()
    private val paths = linkedMapOf<Int, String>()
    private val memberTypes = mutableMapOf<Int, String>()
    private val bitFields = mutableSetOf<Int>()
    private val literalFields = mutableMapOf<Int, String>()
    private val procedureNames = mutableSetOf<String>()
    private val optionalResultMarkers = mutableSetOf<Int>()
    private val procedureLabels = mutableMapOf<String, MutableList<Z80SourceSymbol>>()
    private val procedureBodies = mutableListOf<Pair<Int, Scope>>()
    private val procedureSignatures = mutableMapOf<String, MutableList<Signature>>()
    private val procedureTypes = mutableMapOf<String, MutableList<ProcedureType>>()
    private val typeReferences = mutableMapOf<Int, String>()
    private val typedRegisters = mutableMapOf<Int, TypedRegister>()
    private val bindingErrors = mutableMapOf<Int, String>()
    private val contextualKeywords = mutableSetOf<Int>()
    private val relocationOperands = mutableSetOf<Int>()
    private val viaClauses = mutableMapOf<Int, ViaClause>()
    private val viaReferences = mutableMapOf<Int, ViaReference>()
    private val viaKeywords = mutableSetOf<Int>()
    private val guards = mutableListOf<GuardDefinition>()
    private val guardCalls = mutableMapOf<Int, String>()

    init {
        val scopes = mutableListOf<Scope>()
        var procedure = ""
        var parameterLayouts: Map<String, String> = emptyMap()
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
                if (token.text == "guard") {
                    val guard = readGuard(index)
                    if (guard != null) {
                        contextualKeywords.add(token.offset)
                        val register = guard.stack?.register?.text?.takeIf { it in STACK_POINTER_REGISTERS }
                        guards.add(GuardDefinition(declare(guard.name, Z80SymbolType.GUARD), register))
                        val scope = Scope(guard.name.offset, source.length, 1, guardBody = true)
                        scopes.add(scope)
                        for (parameter in guard.parameters) locals.add(Local(declare(parameter, Z80SymbolType.PARAMETER), scope))
                        guard.stack?.let { addStackBinding(it, scope) }
                        procedure = ""
                        parameterLayouts = emptyMap()
                        index = guard.body + 1
                        continue
                    }
                }
                val typeDeclaration = token.text == "type"
                val external = token.text == "extern"
                val signatureOnly = typeDeclaration || external
                val declarationIndex = if (signatureOnly) index + 1 else index
                val head = tokens.getOrNull(declarationIndex) ?: break
                val next = tokens.getOrNull(declarationIndex + 1)
                val nameIndex = afterResultPrefix(declarationIndex)
                val name = tokens.getOrNull(nameIndex)
                when {
                    !typeDeclaration && head.text == "data" && next?.isName() == true -> {
                        if (external) imports.add(declare(next, Z80SymbolType.DATA)) else global(next, Z80SymbolType.DATA)
                        index = declarationIndex + 2
                        if (tokens.getOrNull(index)?.text == ":") {
                            index = qualifiedAt(index + 1)?.end ?: index + 1
                        }
                        if (tokens.getOrNull(index)?.text == "=") index = entryEnd(index + 1)
                        continue
                    }
                    !signatureOnly && head.text == "use" && (next?.type == ExxTokens.STRING || next?.text == "{") -> {
                        index = group(index + 1, ::abiPath)
                        continue
                    }
                    !signatureOnly && head.text in setOf("struct", "layout", "field", "const") &&
                        (next?.isName() == true || next?.text == "{") -> {
                        index = group(index + 1) { declarationEntry(head.text, it) }
                        continue
                    }
                    !signatureOnly && head.text == "origin" -> {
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
                            val frame = if (signatureOnly) close + 1 else afterClause(close + 1, "frame")
                            val body = afterClause(frame, "clobbers")
                            val definition = !signatureOnly && tokens.getOrNull(body)?.text == "{"
                            val declaration = signatureOnly && tokens.getOrNull(body)?.type != ExxTokens.ARROW
                            val parameters = if (definition || declaration) {
                                if (body > frame) {
                                    val frameRegister = if (frame > close + 1) tokens[close + 3].text else null
                                    checkClobbers(frame, body, frameRegister)
                                }
                                readParameters(nameIndex + 1, typeDeclaration)
                            } else emptyList()
                            val signature = if (definition || declaration) {
                                val results = (declarationIndex until nameIndex).filter { tokens[it].isResultSlot() }
                                Signature(parameters, results.map { tokens[it].text }, results.filterNot {
                                    tokens[it + 1].type == ExxTokens.QUESTION_MARK
                                }.mapTo(linkedSetOf()) { tokens[it].text })
                            } else null
                            if (typeDeclaration && signature != null) {
                                val symbol = declare(name, Z80SymbolType.PROCEDURE_TYPE)
                                procedureTypes.getOrPut(name.text) { mutableListOf() }
                                    .add(ProcedureType(symbol, signature))
                                for (parameter in parameters) {
                                    if (parameter.location.register == null) {
                                        bindingErrors[parameter.offset] = "A procedure type requires register parameters"
                                    }
                                }
                            } else if (signature != null) {
                                procedureSignatures.getOrPut(name.text) { mutableListOf() }.add(signature)
                            }
                            if (external && declaration) {
                                imports.add(declare(name, Z80SymbolType.LABEL))
                                if (tokens.getOrNull(body)?.text == "via") {
                                    index = readViaClause(body, name)
                                    continue
                                }
                            }
                            if (definition) {
                                global(name, Z80SymbolType.LABEL)
                                procedureNames.add(name.text)
                                procedure = name.text
                                val scope = Scope(tokens[body].offset, source.length, 1)
                                scopes.add(scope)
                                procedureBodies.add(tokens[body].offset to scope)
                                for (param in parameters) {
                                    val symbol = declare(param.offset, Z80SymbolType.PARAMETER, param.name)
                                    locals.add(Local(symbol, scope, param.location.layout, param.location.register))
                                }
                                parameterLayouts = parameters.mapNotNull { param ->
                                    val (register, layout) = param.location
                                    if (register != null && layout != null) register to layout else null
                                }.toMap()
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
                if (scope.guardBody && (token.text == "save" || token.text == "restore") &&
                    tokens.getOrNull(index + 1)?.text == "{") {
                    contextualKeywords.add(token.offset)
                }
                if (scope.literalType == null && token.type == ExxTokens.KEYWORD && token.text == "keep") {
                    val bodyStart = readKeep(index + 1, source.length, scopes)
                    if (bodyStart != null) {
                        index = bodyStart
                        continue
                    }
                }
                if (scope.literalType == null && token.text == "stack") {
                    val stack = readStackBlock(index)
                    if (stack != null) {
                        val bodyScope = Scope(tokens[stack.body].offset, source.length, scopes.size + 1)
                        addStackBinding(stack, bodyScope)
                        scopes.add(bodyScope)
                        index = stack.body + 1
                        continue
                    }
                }
                if (scope.literalType == null && token.text == "(") {
                    val right = addFlagResultBindings(index, scope, source.length)
                    if (right != null) {
                        index = right
                        continue
                    }
                }
                when (token.text) {
                    "{" -> scopes.add(Scope(token.offset, source.length, scopes.size + 1, literalType(index)))
                    "}" -> scopes.removeLast().end = token.offset
                    else -> {
                        val hasColon = tokens.getOrNull(index + 1)?.text == ":"
                        if (scope.literalType != null) {
                            if (hasColon && token.isMemberName()) {
                                literalFields[token.offset] = "${scope.literalType}.${token.text}"
                            }
                        } else if (token.type == ExxTokens.RELOCATE_OPERATOR) {
                            addRelocation(index, scope)
                        } else if (hasColon && token.isName()) {
                            val end = addTypedBinding(index, scope)
                            if (end != null) {
                                index = end
                                continue
                            }
                            val label = declare(token, Z80SymbolType.LABEL)
                            locals.add(Local(label, scope))
                            procedureLabels.getOrPut(procedure) { mutableListOf() }.add(label)
                        } else if (isStatementStart(index)) {
                            addBindings(index, scope, parameterLayouts)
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
    fun isContextualReference(offset: Int): Boolean {
        if (literalFields.containsKey(offset) || isTypeReference(offset) || viaReference(offset) != null) return true
        val index = tokens.binarySearchBy(offset) { it.offset }
        return tokens.getOrNull(index)?.isMemberName() == true &&
            tokens.getOrNull(index - 1)?.text in setOf(".", "->")
    }
    fun abiPaths(): Map<Int, String> = paths
    fun memberType(offset: Int): String? = memberTypes[offset]
    fun isBitField(offset: Int): Boolean = offset in bitFields
    fun isProcedure(name: String): Boolean = name in procedureNames
    fun isInsideProcedure(offset: Int): Boolean {
        val index = procedureBodies.binarySearchBy(offset) { it.first }
        val (start, scope) = procedureBodies.getOrNull(if (index >= 0) index else -index - 2) ?: return false
        return offset > start && offset < scope.end
    }

    fun isOptionalResultMarker(offset: Int): Boolean = offset in optionalResultMarkers
    fun isTypeReference(offset: Int): Boolean = offset in typeReferences
    fun isContextualKeyword(offset: Int): Boolean = offset in contextualKeywords
    fun guardDefinitions(name: String): List<GuardDefinition> = guards.filter { it.symbol.name == name }
    fun guardCall(offset: Int): String? = guardCalls[offset]
    fun bindingError(offset: Int): String? = bindingErrors[offset]
    fun typedRegister(offset: Int): TypedRegister? = typedRegisters[offset]
    fun procedureTypes(name: String): List<ProcedureType> = procedureTypes[name].orEmpty()
    fun signatures(name: String): List<Signature> = procedureSignatures[name].orEmpty()
    fun viaClause(externalOffset: Int): ViaClause? = viaClauses[externalOffset]
    fun viaReference(offset: Int): ViaReference? = viaReferences[offset]
    fun viaError(offset: Int): String? = if (offset in viaKeywords) bindingErrors[offset]
        else "The 'via' clause belongs on an extern procedure declaration"
    fun procedureLabel(name: String, ordinal: Int): Z80SourceSymbol? =
        procedureLabels[name]?.getOrNull(ordinal - 1)

    fun calls(): List<Call> = buildList {
        for (index in tokens.indices) {
            ProgressManager.checkCanceled()
            val callee = tokens[index]
            if (!callee.isName() || tokens.getOrNull(index + 1)?.text != "(" ||
                callee.offset in declarations || isContextualKeyword(callee.offset) || callee.offset in guardCalls ||
                tokens.getOrNull(index - 1)?.text in setOf(".", "->") ||
                !isInsideProcedure(callee.offset)) continue
            val arguments = callArguments(index + 1, allowTrailingComma = true) ?: continue
            val target = visibleLocal(callee.text, callee.offset, false)?.let { RegisterLocation(it.register, it.layout) }
            add(Call(callee.text, callee.offset, arguments.map(::callArgument), target))
        }
    }

    fun resultRegister(range: TextRange): String? {
        val index = tokens.binarySearchBy(range.startOffset) { it.offset }
        val name = qualifiedAt(index) ?: return null
        val last = tokens[name.end - 1]
        if (range.endOffset != last.offset + last.text.length) return null
        return callArgument(index until name.end).location?.register
    }

    fun localDefinitions(name: String, offset: Int): List<Z80SourceSymbol> {
        if (isTypeReference(offset)) return emptyList()
        if (offset in relocationOperands) {
            return listOfNotNull(visibleLocal(name, offset, false)?.takeIf { it.register != null || it.guardBuffer != null }?.symbol)
        }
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
            if (pairBytes(registerOf(base)) != null) return listOfNotNull(base?.symbol)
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
        if (offset in relocationOperands) return null
        typeReferences[offset]?.let { return it }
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
                    group(afterSize) { field(it, name.text, allowBits = true) }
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

    private fun field(start: Int, owner: String, allowBits: Boolean = false): Int {
        val name = qualifiedAt(start) ?: return start + 1
        if (tokens.getOrNull(name.end)?.text != ":") return name.end
        val token = tokens[name.end - 1]
        val qualifiedName = if (owner.isEmpty()) name.text else "$owner.${name.text}"
        val type = qualifiedAt(name.end + 1)
        if (type?.text == "bits" && tokens.getOrNull(type.end)?.text == "[") {
            val high = type.end + 1
            val validRange = tokens.getOrNull(high)?.type == ExxTokens.NUMBER &&
                tokens.getOrNull(high + 1)?.text == ":" &&
                tokens.getOrNull(high + 2)?.type == ExxTokens.NUMBER &&
                tokens.getOrNull(high + 3)?.text == "]"
            when {
                !allowBits -> bindingErrors[tokens[type.start].offset] = "Bit fields belong inside a sized layout"
                !validRange -> bindingErrors[tokens[type.start].offset] = "Expected integer bounds in bits[high:low]"
                else -> {
                    global(token, Z80SymbolType.FIELD, qualifiedName)
                    bitFields.add(token.offset)
                }
            }
            return if (validRange) high + 4 else high
        }
        global(token, Z80SymbolType.FIELD, qualifiedName)
        if (type == null) return name.end + 1
        memberTypes[token.offset] = type.text
        recordTypeReference(type)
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

    private fun readParameters(open: Int, typeDeclaration: Boolean): List<Parameter> = buildList {
        var afterDefault = false
        for (range in callArguments(open, allowTrailingComma = true).orEmpty()) {
            val index = range.first
            val name = tokens[index]
            if (!name.isName() && !name.isResultSlot()) continue
            val type = if (index + 1 in range && tokens[index + 1].text == ":") qualifiedAt(index + 2) else null
            val location = type?.end ?: index + 1
            val binding = tokens.getOrNull(location + 1)?.takeIf {
                location + 1 in range && tokens[location].type == ExxTokens.ARROW
            }
            val register = binding?.takeUnless { it.text == "stack" }
            if (type != null) {
                recordTypeReference(type)
                if (register != null) typedRegisters[register.offset] = TypedRegister(type.text, register.text)
            }
            val equalIndex = when {
                binding == null -> location
                binding.text == "stack" -> location + 5
                else -> location + 2
            }
            val equals = tokens.getOrNull(equalIndex)?.takeIf { equalIndex in range && it.type == ExxTokens.EQUALS }
            val hasDefault = if (equals != null) {
                afterDefault = true
                val error = when {
                    typeDeclaration -> "Procedure types cannot declare parameter defaults"
                    type != null || register?.type != ExxTokens.REGISTER ->
                        "Parameter defaults require an untyped data register"
                    equalIndex == range.last -> "Expected a parameter default expression"
                    else -> null
                }
                if (error != null) bindingErrors[name.offset] = error
                error == null
            } else {
                if (afterDefault) bindingErrors[name.offset] = "Required parameter ${name.text} follows a default parameter"
                false
            }
            add(Parameter(name.text, name.offset, RegisterLocation(register?.text, type?.text), hasDefault))
        }
    }

    private fun readViaClause(start: Int, procedure: Token): Int {
        val keyword = tokens[start].offset
        viaKeywords.add(keyword)
        val macro = tokens.getOrNull(start + 1)?.takeIf { !it.newLine && it.isMemberName() }
        if (macro == null) {
            bindingErrors[keyword] = "Expected an assembler macro after 'via'"
            return start + 1
        }
        viaReferences[macro.offset] = ViaReference(macro.text, macro = true)
        val open = tokens.getOrNull(start + 2)
        if (open?.text != "(" || open.newLine) {
            viaClauses[procedure.offset] = ViaClause(macro.text, listOf(procedure.text))
            return viaEnd(start + 2, keyword)
        }

        val ranges = callArguments(start + 2, allowTrailingComma = true)
        if (ranges == null) {
            bindingErrors[keyword] = "Expected a parenthesized list of assembler symbols or integer literals"
            return start + 2
        }
        val operands = mutableListOf<String>()
        for (range in ranges) {
            val first = tokens[range.first]
            if (first.type == ExxTokens.NUMBER && range.first == range.last) {
                operands.add(first.text)
            } else {
                val symbol = qualifiedAt(range.first)
                if (symbol == null || symbol.end != range.last + 1) {
                    bindingErrors[keyword] = "Macro operands must be assembler symbols or integer literals"
                    continue
                }
                operands.add(symbol.text)
                for (segment in symbol.start until symbol.end step 2) {
                    viaReferences[tokens[segment].offset] = ViaReference(symbol.text)
                }
            }
        }
        if (keyword !in bindingErrors) viaClauses[procedure.offset] = ViaClause(macro.text, operands)
        val afterLastOperand = (ranges.lastOrNull()?.last ?: start + 2) + 1
        val close = afterLastOperand + if (tokens[afterLastOperand].text == ",") 1 else 0
        return viaEnd(close + 1, keyword)
    }

    private fun viaEnd(index: Int, keyword: Int): Int {
        val next = tokens.getOrNull(index)
        if (next != null && !next.newLine && next.text != ";") {
            bindingErrors.putIfAbsent(keyword, "The 'via' clause must end the extern declaration")
        }
        return index
    }

    private fun addTypedBinding(index: Int, scope: Scope): Int? {
        val type = qualifiedAt(index + 2) ?: return null
        if (tokens.getOrNull(type.end)?.text != "→") return null
        val registerIndex = type.end + 1
        val register = tokens.getOrNull(registerIndex) ?: return null
        if ((!register.isName() && !register.isResultSlot()) ||
            (index + 1..registerIndex).any { tokens[it].newLine }) return null

        recordTypeReference(type)
        typedRegisters[register.offset] = TypedRegister(type.text, register.text)
        addBinding(tokens[index], scope, type.text, register.text)
        return registerIndex + 1
    }

    private fun recordTypeReference(type: Name) {
        for (segment in type.start until type.end step 2) typeReferences[tokens[segment].offset] = type.text
    }

    private fun readStackBlock(index: Int): StackBlock? {
        val open = tokens.getOrNull(index + 1) ?: return null
        if (open.text != "(" || open.newLine) return null
        val arguments = callArguments(index + 1) ?: return null
        if (arguments.size != 2) return null
        val binding = arguments[1]
        if (binding.last != binding.first + 2) return null
        val alias = tokens[binding.first]
        val arrow = tokens[binding.first + 1]
        val register = tokens[binding.last]
        val body = binding.last + 2
        if (!alias.isName() || arrow.text != "→" || (!register.isName() && !register.isResultSlot()) ||
            tokens.getOrNull(body)?.text != "{") return null
        return StackBlock(tokens[index].offset, body, alias, register)
    }

    private fun addStackBinding(stack: StackBlock, scope: Scope) {
        contextualKeywords.add(stack.keyword)
        if (stack.register.text in STACK_POINTER_REGISTERS) {
            addBinding(stack.alias, scope, null, stack.register.text, visibleFrom = tokens[stack.body].offset)
        } else {
            bindingErrors[stack.register.offset] = "A stack buffer requires HL, IX or IY"
        }
    }

    private fun readGuard(index: Int): Guard? {
        val name = tokens.getOrNull(index + 1)?.takeIf { it.isName() && !it.newLine } ?: return null
        val open = index + 2
        if (tokens.getOrNull(open)?.text != "(") return null
        val close = matchingParen(open) ?: return null
        val stack = if (tokens.getOrNull(close + 1)?.text == "stack") readStackBlock(close + 1) ?: return null else null
        val body = stack?.body ?: close + 1
        if (tokens.getOrNull(body)?.text != "{") return null
        val parameters = callArguments(open, allowTrailingComma = true).orEmpty().mapNotNull { range ->
            tokens[range.last].takeIf { range.last == range.first + 1 && tokens[range.first].text == "const" && it.isName() }
        }
        return Guard(name, body, parameters, stack)
    }

    private fun readKeep(open: Int, sourceEnd: Int, scopes: MutableList<Scope>): Int? {
        if (tokens.getOrNull(open)?.text != "(") return null
        val close = matchingParen(open) ?: return null
        val body = close + 1
        val bodyToken = tokens.getOrNull(body)?.takeIf { it.text == "{" } ?: return null
        val entries = callArguments(open, allowTrailingComma = true) ?: return null
        val scope = Scope(bodyToken.offset, sourceEnd, scopes.size + 1)
        for (range in entries) {
            val alias = tokens[range.last].takeIf {
                range.last > range.first && tokens[range.last - 1].text == "→" && it.isName()
            }
            val call = if (alias == null) range else range.first..(range.last - 2)
            if (call.isEmpty()) continue
            val item = unwrapParentheses(call)
            val name = qualifiedAt(item.first) ?: continue
            if (name.end > item.last || tokens[name.end].text != "(" || matchingParen(name.end) != item.last) continue
            for (segment in name.start until name.end step 2) guardCalls[tokens[segment].offset] = name.text
            if (alias != null) {
                addBinding(alias, scope, null, null, visibleFrom = scope.start, guardBuffer = name.text)
            }
        }
        scopes.add(scope)
        return body + 1
    }

    private fun addBindings(index: Int, scope: Scope, parameterLayouts: Map<String, String>) {
        val last = if (tokens[index].text == "(") matchingParen(index) ?: return else index
        if (tokens.getOrNull(last + 1)?.text != "→") return
        val names = if (last == index) listOf(tokens[index]) else tokens.subList(index + 1, last)
        val location = last + 2
        val registers = if (tokens.getOrNull(location)?.text == "(") {
            val close = matchingParen(location) ?: return
            tokens.subList(location + 1, close).filter { it.text != "," }
        } else listOfNotNull(tokens.getOrNull(location))
        for ((alias, register) in names.filter { it.isName() }.zip(registers)) {
            addBinding(alias, scope, parameterLayouts[register.text], register.text)
        }
    }

    private fun addFlagResultBindings(open: Int, scope: Scope, sourceEnd: Int): Int? {
        val implicitBody = isUnbracedControlBody(open)
        if (!isStatementStart(open) && !implicitBody && !isAfterLabel(open)) return null
        val close = matchingParen(open) ?: return null
        if (tokens.getOrNull(close + 1)?.let { it.text == "=" && !it.newLine } != true) return null
        if ((open + 1 until close).none { tokens[it].text == "→" }) return null
        val items = callArguments(open, allowTrailingComma = true) ?: return null
        val right = close + 2
        if (tokens.getOrNull(right)?.let { it.newLine || it.text in setOf("}", ";") } != false) return right
        val visibleFrom = tokens.getOrNull(entryEnd(right))?.offset ?: sourceEnd
        val bindingScope = if (implicitBody) Scope(tokens[open].offset, visibleFrom, scope.depth + 1) else scope
        val names = mutableSetOf<String>()
        for (item in items.drop(1)) {
            if (item.last != item.first + 2 || tokens[item.first + 1].text != "→") continue
            val alias = tokens[item.first]
            val flag = tokens[item.last]
            if (!alias.isName() || flag.type != ExxTokens.FLAG) continue
            if (!names.add(alias.text)) {
                bindingErrors[alias.offset] = "Flag result alias '${alias.text}' is already declared in this tuple"
                continue
            }
            addBinding(alias, bindingScope, null, flag.text, Z80SymbolType.FLAG_ALIAS, visibleFrom)
        }
        return right
    }

    private fun addBinding(
        alias: Token, scope: Scope, layout: String?, register: String?,
        type: Z80SymbolType = Z80SymbolType.PARAMETER, visibleFrom: Int = alias.offset, guardBuffer: String? = null
    ) {
        val checkOffset = if (guardBuffer == null) alias.offset else scope.start
        if (visibleLocal(alias.text, checkOffset, false) != null) {
            val kind = if (type == Z80SymbolType.FLAG_ALIAS) "Flag result alias" else "Register alias"
            bindingErrors[alias.offset] = "$kind '${alias.text}' is already visible in this block"
            return
        }
        locals.add(Local(declare(alias, type), scope, layout, register, visibleFrom, guardBuffer))
    }

    private fun addRelocation(operator: Int, scope: Scope) {
        val destination = tokens.getOrNull(operator - 1) ?: return
        val alias = tokens.getOrNull(operator + 1) ?: return
        val next = tokens.getOrNull(operator + 2)
        if (destination.type != ExxTokens.REGISTER || !alias.isName() || tokens[operator].newLine || alias.newLine ||
            (next != null && !next.newLine && next.text != ";" && next.text != "}")) return

        val start = operator - 1
        val implicitBody = isUnbracedControlBody(start)
        if (!isStatementStart(start) && !implicitBody && !isAfterLabel(start)) return

        relocationOperands.add(alias.offset)
        // A braceless branch ends with this statement. Its binding cannot affect the enclosing block.
        if (implicitBody) return
        val original = visibleLocal(alias.text, alias.offset, false) ?: return
        if ((original.register == null && original.guardBuffer == null) || original.register == destination.text ||
            original.symbol.type == Z80SymbolType.FLAG_ALIAS) return
        locals.add(original.copy(scope = scope, register = destination.text, visibleFrom = alias.offset + alias.text.length))
    }

    private fun isAfterLabel(start: Int): Boolean = tokens.getOrNull(start - 1)?.text == ":" &&
        tokens.getOrNull(start - 2)?.let { declarations[it.offset]?.type } == Z80SymbolType.LABEL

    private fun isUnbracedControlBody(start: Int): Boolean {
        val previous = tokens.getOrNull(start - 1)?.text
        if (previous == "else") return true
        if (previous != ")") return false
        val keyword = openingDelimiter(start - 1, "(", ")") - 1
        return when (tokens.getOrNull(keyword)?.text) {
            "if", "for", "repeat" -> true
            "while" -> {
                val before = keyword - 1
                tokens.getOrNull(before)?.text != "}" ||
                    tokens.getOrNull(openingDelimiter(before, "{", "}") - 1)?.text != "do"
            }
            else -> false
        }
    }

    private fun openingDelimiter(end: Int, opening: String, closing: String): Int {
        var depth = 0
        for (index in end downTo 0) {
            when (tokens[index].text) {
                closing -> depth++
                opening -> if (--depth == 0) return index
            }
        }
        return -1
    }

    private fun callArguments(open: Int, allowTrailingComma: Boolean = false): List<IntRange>? {
        val arguments = mutableListOf<IntRange>()
        val brackets = ArrayDeque<String>()
        var start = open + 1
        for (index in start until tokens.size) {
            ProgressManager.checkCanceled()
            when (val token = tokens[index].text) {
                "(" -> brackets.addLast(")")
                "[" -> brackets.addLast("]")
                "{" -> brackets.addLast("}")
                ")", "]", "}" -> {
                    if (brackets.isEmpty() && token == ")") {
                        if (start < index) arguments.add(start until index)
                        else if (arguments.isNotEmpty() && !allowTrailingComma) return null
                        return arguments
                    }
                    if (brackets.removeLastOrNull() != token) return null
                }
                "," -> if (brackets.isEmpty()) {
                    if (start == index) return null
                    arguments.add(start until index)
                    start = index + 1
                }
            }
        }
        return null
    }

    private fun unwrapParentheses(range: IntRange): IntRange {
        var start = range.first
        var end = range.last
        while (start < end && tokens[start].text == "(" && matchingParen(start) == end) {
            start++
            end--
        }
        return start..end
    }

    private fun callArgument(range: IntRange): CallArgument {
        val unknown = CallArgument(tokens[range.first].offset)
        val item = unwrapParentheses(range)
        var start = item.first
        val end = item.last
        val prefixUpdate = tokens[start].type == ExxTokens.UPDATE_OPERATOR
        if (prefixUpdate) start++
        if (start > end) return unknown
        val name = qualifiedAt(start) ?: return unknown
        val assignment = !prefixUpdate && name.end < end && tokens[name.end].text == "="
        if (name.end != end + 1 && !assignment) return unknown

        val token = tokens[start]
        val local = visibleLocal(token.text, token.offset, false)
        val localRegister = registerOf(local)
        val register = when (name.end - start) {
            1 -> if (local != null) localRegister else token.text.takeIf { token.isResultSlot() }
            3 -> pairBytes(localRegister)?.let { (high, low) ->
                when (tokens[start + 2].text) {
                    "hi" -> high
                    "lo" -> low
                    else -> null
                }
            }
            else -> null
        } ?: return unknown
        return CallArgument(token.offset, RegisterLocation(register, local?.layout), local != null, assignment, prefixUpdate)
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
                (label || it.visibleFrom <= offset)
        }.maxWithOrNull(compareBy<Local> { it.scope.depth }.thenBy { if (label) 0 else it.visibleFrom })

    private fun registerOf(local: Local?): String? = local?.register ?: local?.guardBuffer?.let(resolveGuardBuffer)

    private fun qualifyRaw(raw: Assembly, name: String, offset: Int): String =
        if (name.startsWith('@') || raw.source.moduleAt(offset).isEmpty()) name.removePrefix("@")
        else "${raw.source.moduleAt(offset)}.$name"

    private fun global(token: Token, type: Z80SymbolType, name: String = token.text) {
        globals.add(declare(token, type, name))
    }

    private fun declare(token: Token, type: Z80SymbolType, name: String = token.text): Z80SourceSymbol =
        declare(token.offset, type, name)

    private fun declare(offset: Int, type: Z80SymbolType, name: String): Z80SourceSymbol =
        Z80SourceSymbol(name, type, offset, "").also { declarations[offset] = it }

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

    private fun checkClobbers(start: Int, end: Int, frameRegister: String?) {
        val operands = tokens.subList(start + 2, end - 1)
        val error = when {
            operands.size != 1 -> "'any' must stand alone in clobbers(any)"
            frameRegister == "IX" || frameRegister == "IY" ->
                "Frame register $frameRegister must be preserved by the procedure ABI"
            else -> null
        }
        for (operand in operands) {
            if (operand.text != "any") continue
            contextualKeywords.add(operand.offset)
            if (error != null) bindingErrors[operand.offset] = error
        }
    }

    private fun isStatementStart(index: Int): Boolean =
        tokens[index].newLine || tokens.getOrNull(index - 1)?.text in setOf("{", "}", ";")

    companion object {
        private val ABI_ESCAPE = Regex("""\\(["\\])""")
        private val STACK_POINTER_REGISTERS = setOf("HL", "IX", "IY")

        fun pairBytes(register: String?): Pair<String, String>? = when (register) {
            "BC" -> "B" to "C"
            "DE" -> "D" to "E"
            "HL" -> "H" to "L"
            else -> null
        }


        private fun tokenize(source: CharSequence): List<Token> = buildList {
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
