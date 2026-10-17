package com.z80asm.plugin.reference

import com.intellij.openapi.util.TextRange
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.*
import com.intellij.util.ProcessingContext
import com.z80asm.plugin.psi.Z80Tokens

class Z80ReferenceContributor : PsiReferenceContributor() {

    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        registrar.registerReferenceProvider(
            PlatformPatterns.psiElement(PsiElement::class.java),
            object : PsiReferenceProvider() {
                override fun getReferencesByElement(
                    element: PsiElement,
                    context: ProcessingContext
                ): Array<PsiReference> {
                    val node = element.node ?: return PsiReference.EMPTY_ARRAY
                    val type = node.elementType

                    if (type == Z80Tokens.IDENTIFIER) {
                        val text = element.text
                        if (text.isNotEmpty()) {
                            return arrayOf(
                                Z80SymbolReference(element, TextRange(0, text.length), text)
                            )
                        }
                    }

                    if (type == Z80Tokens.STRING) {
                        val text = element.text
                        val clean = text.trim('\"', '\'')
                        if (clean.isNotEmpty()) {
                            return arrayOf(
                                Z80FileReference(element, TextRange(0, text.length), text)
                            )
                        }
                    }

                    return PsiReference.EMPTY_ARRAY
                }
            }
        )
    }
}
