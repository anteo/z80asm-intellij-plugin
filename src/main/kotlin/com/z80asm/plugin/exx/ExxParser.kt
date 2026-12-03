package com.z80asm.plugin.exx

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet

/** Groups expressions for the editor. Declaration and register semantics are handled separately. */
internal class ExxParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val file = builder.mark()
        Expressions(builder).parseItems()
        file.done(root)
        return builder.treeBuilt
    }

    private class Expressions(private val builder: PsiBuilder) {
        private val token: String?
            get() = builder.tokenText.takeIf { builder.tokenType?.language == ExxLanguage }

        fun parseItems(depth: Int = 0) {
            var braces = if (depth == 0) 0 else 1
            while (!builder.eof()) {
                ProgressManager.checkCanceled()
                when (token) {
                    "{" -> braces++
                    "}" -> {
                        builder.advanceLexer()
                        if (braces > 0) braces--
                        if (depth != 0 && braces == 0) return
                        continue
                    }
                }
                if (depth < MAX_DEPTH && parseControlStatement(depth)) continue
                if (depth == 0 && braces == 0 && parseGuard()) continue
                if (!parseViaClause() && !parseBitRange() && !parse()) builder.advanceLexer()
            }
            if (depth != 0) builder.error("Expected '}' to close the block")
        }

        private fun parseGuard(): Boolean {
            if (token != "guard" || !ALIAS_NAMES.contains(builder.lookAhead(1))) return false
            val guard = builder.mark()
            builder.advanceLexer()
            if (lineBreak()) {
                guard.rollbackTo()
                return false
            }
            builder.advanceLexer()
            if (token != "(") {
                guard.rollbackTo()
                return false
            }
            delimited(")") {
                if (!take("const") || !ALIAS_NAMES.contains(builder.tokenType)) return@delimited false
                builder.advanceLexer()
                true
            }
            if (token == "stack") parse()
            if (take("{")) {
                for (section in listOf("save", "restore")) {
                    while (token == ";") builder.advanceLexer()
                    if (take(section) && take("{")) parseItems(1)
                    else builder.error("Expected '$section' block")
                }
                while (token == ";") builder.advanceLexer()
                if (!take("}")) builder.error("Expected '}' after guard sections")
            } else {
                builder.error("Expected a guard body")
            }
            guard.done(ExxTokens.GUARD_DECLARATION)
            return true
        }

        private fun parseUnroll(depth: Int): Boolean {
            if (builder.tokenType != ExxTokens.KEYWORD || token != "unroll") return false
            val statement = builder.mark()
            builder.advanceLexer()
            if (!lineBreak() && take("(")) {
                if (!parse(grouped = true)) builder.error("Expected an unroll count")
                if (!take(")")) builder.error("Expected ')' after the unroll count")
                if (take("{")) parseItems(depth + 1) else builder.error("Expected an unroll block")
            } else {
                builder.error("Expected '(' after 'unroll'")
            }
            statement.done(ExxTokens.UNROLL_STATEMENT)
            return true
        }

        private fun parseTry(depth: Int, allowBlock: Boolean): Boolean {
            if (token != "try" || depth >= MAX_DEPTH) return false
            val statement = builder.mark()
            val contract = builder.mark()
            builder.advanceLexer()
            if (take("(")) {
                if (token != "CF") builder.error("Try requires CF as its first contract result")
                while (NAMES.contains(builder.tokenType)) {
                    if (builder.tokenType != ExxTokens.FLAG && builder.tokenType != ExxTokens.REGISTER) {
                        builder.error("Expected a result register or flag")
                    }
                    builder.advanceLexer()
                    if (!take(",")) break
                    if (token == ")") builder.error("Expected a result after ','")
                }
                if (!take(")")) builder.error("Expected ')' after the try contract")
            } else {
                builder.error("Expected a try contract")
            }
            contract.done(ExxTokens.TRY_CONTRACT)
            val type = if (allowBlock && token == "{") {
                val body = builder.mark()
                builder.advanceLexer()
                parseItems(depth + 1)
                body.done(ExxTokens.TRY_BODY)
                ExxTokens.TRY_BLOCK
            } else {
                if (!parse(minimum = 1, depth = depth + 1)) builder.error("Expected a procedure call after try")
                ExxTokens.TRY_CALL
            }
            if (!parseElse(depth + 1) && type == ExxTokens.TRY_CALL) take(";")
            statement.done(type)
            return true
        }

        private fun parseControlStatement(depth: Int): Boolean =
            parseTry(depth, allowBlock = true) || parseUnroll(depth) || parseKeep(depth) || parseConditionalOrLoop(depth)

        private fun parseKeep(depth: Int): Boolean {
            if (!take("keep")) return false
            if (token == "(") delimited(")") { parseKeepArgument(depth + 1) }
            else builder.error("Expected '(' after keep")
            if (take("{")) parseItems(depth + 1) else builder.error("Expected a keep block")
            return true
        }

        private fun parseKeepArgument(depth: Int): Boolean {
            val binding = builder.mark()
            val kind = expression(minimum = 0, grouped = true, depth = depth)
            if (kind == null || !take("→")) {
                binding.drop()
                return kind != null
            }
            if (kind != ExpressionKind.CALL) builder.error("A keep buffer binding requires a guard call")
            if (ALIAS_NAMES.contains(builder.tokenType)) builder.advanceLexer()
            else builder.error("Expected a buffer alias after '→'")
            binding.done(ExxTokens.GUARD_BUFFER_BINDING)
            return true
        }

        private fun parseConditionalOrLoop(depth: Int): Boolean {
            val keyword = token
            if (keyword !in CONTROLS) return false
            val statement = builder.mark()
            builder.advanceLexer()
            if (keyword == "do") {
                if (take("{")) parseItems(depth + 1) else builder.error("Expected a do block")
                if (!take("while")) {
                    builder.error("Expected 'while' after do block")
                    statement.done(ExxTokens.LOOP_STATEMENT)
                    return true
                }
            }
            if (take("(")) {
                if (keyword == "for") {
                    parseForClause(";", depth + 1, operation = true)
                    parseForClause(";", depth + 1, operation = false)
                    parseForClause(")", depth + 1, operation = true)
                } else {
                    if (!parse(grouped = true, depth = depth + 1)) builder.error("Expected a condition")
                    if (!take(")")) builder.error("Expected ')' after the condition")
                }
            } else {
                builder.error(if (keyword == "for") "Expected '(' after for" else "Expected a parenthesized condition")
            }
            if (keyword == "do") take(";")
            else if (!parseBody(depth + 1)) builder.error("Expected a statement or block")
            if (keyword == "if") parseElse(depth + 1)
            statement.done(if (keyword == "if") ExxTokens.IF_STATEMENT else ExxTokens.LOOP_STATEMENT)
            return true
        }

        private fun parseForClause(separator: String, depth: Int, operation: Boolean) {
            if (take(separator)) return
            val clause = builder.mark()
            val kind = expression(minimum = 1, grouped = true, depth = depth)
            if (operation && kind != null && token in ASSIGNMENTS) {
                builder.advanceLexer()
                if (!parse(minimum = 1, grouped = true, depth = depth)) builder.error("Expected an assignment value")
                clause.done(ExxTokens.ASSIGNMENT)
            } else {
                clause.drop()
                if (operation && (kind == null || kind == ExpressionKind.VALUE)) {
                    builder.error("Expected an assignment, update, or call in the for header")
                } else if (kind == null) builder.error("Expected a for condition")
            }
            if (!take(separator)) builder.error("Expected '$separator' in the for header")
        }

        private fun parseElse(depth: Int): Boolean {
            if (token != "else") return false
            val handler = builder.mark()
            builder.advanceLexer()
            if (!parseBody(depth)) builder.error("Expected a statement or block after else")
            handler.done(ExxTokens.ELSE_CLAUSE)
            return true
        }

        private fun parseBody(depth: Int): Boolean {
            if (depth >= MAX_DEPTH) return false
            if (take("{")) {
                parseItems(depth + 1)
                return true
            }
            if (parseControlStatement(depth)) return true
            when (token) {
                "break" -> builder.advanceLexer()
                "return", "goto" -> {
                    builder.advanceLexer()
                    if (!lineBreak()) parse(depth = depth)
                }
                "stack", "asm" -> {
                    if (token != "stack") builder.advanceLexer()
                    parse(depth = depth)
                    if (take("→") || take("->")) parse(depth = depth)
                    if (take("clobbers")) parse(depth = depth)
                    if (take("{")) parseItems(depth + 1)
                    return true
                }
                else -> {
                    if (!parse(depth = depth)) return false
                    if (!lineBreak()) {
                        if (take(":")) {
                            val type = builder.mark()
                            if (!lineBreak() && parse(minimum = 1, depth = depth) && take("→")) {
                                type.drop()
                                parse(depth = depth)
                            } else type.rollbackTo()
                        } else if (take("→") || take("←")) parse(depth = depth)
                    }
                }
            }
            take(";")
            return true
        }

        private fun parseViaClause(): Boolean {
            if (builder.tokenType != ExxTokens.KEYWORD || token != "via") return false
            val clause = builder.mark()
            builder.advanceLexer()
            if (!lineBreak() && NAMES.contains(builder.tokenType)) {
                builder.advanceLexer()
                if (token == "(" && !lineBreak()) delimited(")") { parse(grouped = true, depth = 1) }
            }
            clause.done(ExxTokens.VIA_CLAUSE)
            return true
        }

        private fun parseBitRange(): Boolean {
            if (builder.tokenType != ExxTokens.TYPE || token != "bits") return false
            val range = builder.mark()
            builder.advanceLexer()
            if (take("[")) {
                if (builder.tokenType == ExxTokens.NUMBER) builder.advanceLexer()
                if (take(":") && builder.tokenType == ExxTokens.NUMBER) builder.advanceLexer()
                take("]")
            }
            range.done(ExxTokens.BIT_RANGE)
            return true
        }

        private fun parse(minimum: Int = 0, grouped: Boolean = false, depth: Int = 0): Boolean =
            expression(minimum, grouped, depth) != null

        private fun expression(minimum: Int, grouped: Boolean, depth: Int): ExpressionKind? {
            var left = builder.mark()
            var kind = term(grouped, depth)
            if (kind == null) {
                left.drop()
                return null
            }
            while (grouped || !lineBreak()) {
                val op = token ?: break
                val assignment = op in ASSIGNMENTS
                val precedence = if (assignment) 0 else PRECEDENCE[op] ?: break
                if (precedence < minimum) break
                builder.advanceLexer()
                val right = (!assignment || grouped || !lineBreak()) &&
                    ((op == "=" && parseTry(depth + 1, allowBlock = false)) || parse(precedence + 1, grouped, depth + 1))
                left.done(if (assignment) ExxTokens.ASSIGNMENT else ExxTokens.BINARY_EXPRESSION)
                kind = ExpressionKind.VALUE
                if (!right) return kind
                left = left.precede()
            }
            left.drop()
            return kind
        }

        private fun term(grouped: Boolean, depth: Int): ExpressionKind? {
            if (depth >= MAX_DEPTH) return null
            val term = builder.mark()
            if (token in PREFIXES) {
                val update = builder.tokenType == ExxTokens.UPDATE_OPERATOR
                builder.advanceLexer()
                if (grouped || !lineBreak()) term(grouped, depth + 1)
                term.done(ExxTokens.PREFIX_EXPRESSION)
                return if (update) ExpressionKind.OPERATION else ExpressionKind.VALUE
            }
            var kind = atom(depth)
            if (kind == null) {
                term.drop()
                return null
            }

            var postfix = false
            while (grouped || !lineBreak()) {
                val suffix = token
                when (suffix) {
                    "(" -> delimited(")") { parseCallArgument(depth + 1) }
                    "[" -> delimited("]") { parse(grouped = true, depth = depth + 1) }
                    ".", "->" -> {
                        builder.advanceLexer()
                        if ((grouped || !lineBreak()) && NAMES.contains(builder.tokenType)) builder.advanceLexer()
                    }
                    "$" -> {
                        builder.advanceLexer()
                        atom(depth + 1)
                    }
                    "++", "--" -> builder.advanceLexer()
                    else -> break
                }
                postfix = true
                kind = when (suffix) {
                    "(" -> ExpressionKind.CALL
                    "++", "--" -> ExpressionKind.OPERATION
                    else -> ExpressionKind.VALUE
                }
            }
            if (postfix) term.done(ExxTokens.POSTFIX_EXPRESSION) else term.drop()
            return kind
        }

        private fun atom(depth: Int): ExpressionKind? {
            if (token == "(") {
                val atom = builder.mark()
                var kind = ExpressionKind.VALUE
                var first = true
                delimited(")") {
                    val item = if (flagResultBinding()) ExpressionKind.VALUE
                    else expression(minimum = 0, grouped = true, depth = depth + 1) ?: return@delimited false
                    if (first && token == ")") kind = item
                    first = false
                    true
                }
                atom.done(ExxTokens.GROUPED_EXPRESSION)
                return kind
            } else if (ATOMS.contains(builder.tokenType) || token == "true" || token == "false") {
                builder.advanceLexer()
                return ExpressionKind.VALUE
            }
            return null
        }

        private fun parseCallArgument(depth: Int): Boolean {
            val argument = builder.mark()
            if (!parse(minimum = 1, grouped = true, depth = depth)) {
                argument.drop()
                return false
            }
            if (take(":")) parse(minimum = 1, grouped = true, depth = depth)
            if (take("→")) parse(minimum = 1, grouped = true, depth = depth)
            if (take("=")) {
                parse(minimum = 1, grouped = true, depth = depth)
                argument.done(ExxTokens.ASSIGNMENT)
            } else {
                argument.drop()
            }
            return true
        }

        private inline fun delimited(close: String, parseItem: () -> Boolean) {
            builder.advanceLexer()
            while (token != close && parseItem()) {
                if (!take(",")) break
            }
            take(close)
        }

        private fun flagResultBinding(): Boolean {
            if (!ALIAS_NAMES.contains(builder.tokenType) ||
                builder.lookAhead(1) != ExxTokens.ARROW || builder.lookAhead(2) != ExxTokens.FLAG) return false
            val binding = builder.mark()
            builder.advanceLexer()
            if (!take("→")) {
                binding.rollbackTo()
                return false
            }
            builder.advanceLexer()
            binding.done(ExxTokens.FLAG_RESULT_BINDING)
            return true
        }

        private fun take(text: String): Boolean {
            if (token != text) return false
            builder.advanceLexer()
            return true
        }

        private fun lineBreak(): Boolean {
            var index = -1
            while (true) {
                val type = builder.rawLookup(index) ?: return false
                if (!ExxTokens.WHITESPACE.contains(type) && !ExxTokens.COMMENTS.contains(type)) return false
                val end = builder.rawTokenTypeStart(index + 1)
                for (offset in builder.rawTokenTypeStart(index) until end) {
                    if (builder.originalText[offset] in "\r\n") return true
                }
                index--
            }
        }
    }

    private enum class ExpressionKind { VALUE, CALL, OPERATION }

    private companion object {
        const val MAX_DEPTH = 128
        val ALIAS_NAMES = TokenSet.create(ExxTokens.NAME, ExxTokens.CONTEXTUAL_KEYWORD)
        val NAMES = TokenSet.create(ExxTokens.NAME, ExxTokens.CONTEXTUAL_KEYWORD, ExxTokens.REGISTER,
            ExxTokens.FLAG, ExxTokens.TYPE)
        val ATOMS = TokenSet.orSet(NAMES, TokenSet.create(ExxTokens.NUMBER, ExxTokens.STRING))
        val PREFIXES = setOf("!", "~", "+", "-", "*", "&", "++", "--")
        val ASSIGNMENTS = setOf("=", "^=", "+=", "-=", "*=", "&=", "|=", "<<=", ">>=")
        val CONTROLS = setOf("if", "while", "for", "repeat", "do")
        // Increasing the minimum precedence for the right operand makes these operators left-associative.
        val PRECEDENCE = mapOf(
            "||" to 1, "&&" to 2, "|" to 3, "^" to 4, "&" to 5,
            "==" to 6, "!=" to 6, "<" to 7, "<=" to 7, ">" to 7, ">=" to 7,
            "<<" to 8, ">>" to 8, "+" to 9, "-" to 9, "*" to 10
        )
    }
}
