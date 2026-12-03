package com.z80asm.plugin.exx

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType

internal class ExxTryUse private constructor(
    private val required: Set<String>, private val explicit: Boolean, private val capture: List<String?>?
) {
    fun error(callee: String, signature: ExxSymbols.Signature): String? {
        val missing = required - signature.guaranteedOutputs
        if (explicit && missing.isNotEmpty()) {
            return "$callee does not guarantee try results: ${missing.sorted().joinToString()}"
        }
        if (capture == null) return null
        val outputs = signature.outputs
        val expected = if (missing.isEmpty() && capture.size < outputs.size) outputs.filterNot { it == "CF" } else outputs
        if (capture.size == expected.size && capture.zip(expected).all { (actual, register) ->
                actual == null || actual == register
            }) return null
        return "$callee returns (${outputs.joinToString()}); capture the declared locations"
    }

    companion object {
        fun at(file: PsiFile, symbols: ExxSymbols, offset: Int): ExxTryUse? {
            val call = file.findElementAt(offset)?.node?.treeParent?.takeIf {
                it.elementType == ExxTokens.POSTFIX_EXPRESSION && it.startOffset == offset
            } ?: return null
            val expression = generateSequence(call) { child ->
                child.treeParent?.takeIf { it.tupleItems()?.singleOrNull() === child }
            }.last()
            val direct = expression.treeParent?.takeIf { it.elementType == ExxTokens.TRY_CALL }
            val value = direct ?: expression
            val destination = value.treeParent?.takeIf { it.elementType == ExxTokens.ASSIGNMENT }?.syntaxChildren()
                ?.takeIf { it.size == 3 && it[1].text == "=" && it[2] === value }?.first()
            val owner = direct ?: if (destination != null) enclosingTry(expression.treeParent) else null
            val contract = owner?.findChildByType(ExxTokens.TRY_CONTRACT) ?: return null
            val parts = contract.syntaxChildren()
            if (parts.any { it.elementType == TokenType.ERROR_ELEMENT }) return null
            val required = parts.filter { it.elementType == ExxTokens.FLAG || it.elementType == ExxTokens.REGISTER }
                .mapTo(linkedSetOf()) { it.text }
            if (required.firstOrNull() != "CF") return null
            val capture = destination?.let { captureRegisters(it, symbols) }
            return ExxTryUse(required, direct != null, capture)
        }

        private fun enclosingTry(statement: ASTNode): ASTNode? {
            var scope = statement.treeParent
            while (scope != null) {
                scope = when (scope.elementType) {
                    ExxTokens.TRY_BODY -> return scope.treeParent
                    ExxTokens.IF_STATEMENT, ExxTokens.LOOP_STATEMENT, ExxTokens.UNROLL_STATEMENT -> scope.treeParent
                    ExxTokens.ELSE_CLAUSE -> {
                        // A handler runs in the enclosing scope after the checked body's scope has ended.
                        val owner = scope.treeParent ?: return null
                        val parent = owner.treeParent
                        if (owner.elementType == ExxTokens.TRY_CALL && parent?.elementType == ExxTokens.ASSIGNMENT) {
                            parent.treeParent
                        } else parent
                    }
                    else -> return null
                }
            }
            return null
        }

        private fun captureRegisters(destination: ASTNode, symbols: ExxSymbols): List<String?> {
            var node = destination
            while (true) {
                val items = node.tupleItems() ?: return listOf(symbols.resultRegister(node.textRange))
                if (items.size != 1) return items.map { symbols.resultRegister(it.textRange) }
                node = items.single()
            }
        }

        private fun ASTNode.tupleItems(): List<ASTNode>? {
            if (elementType != ExxTokens.GROUPED_EXPRESSION) return null
            val parts = syntaxChildren()
            if (parts.firstOrNull()?.text != "(" || parts.lastOrNull()?.text != ")") return null
            return parts.subList(1, parts.lastIndex).filterNot { it.text == "," }
        }

        private fun ASTNode.syntaxChildren(): List<ASTNode> = getChildren(null).filterNot {
            ExxTokens.COMMENTS.contains(it.elementType) || ExxTokens.WHITESPACE.contains(it.elementType)
        }
    }
}
