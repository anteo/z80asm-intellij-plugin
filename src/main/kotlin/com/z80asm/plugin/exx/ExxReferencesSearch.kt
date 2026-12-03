package com.z80asm.plugin.exx

import com.intellij.openapi.application.QueryExecutorBase
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiReference
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.util.Processor
import com.z80asm.plugin.Z80FileType
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.navigation.Z80SymbolResolver
import com.z80asm.plugin.navigation.Z80SymbolType
import com.z80asm.plugin.psi.Z80SymbolPsi

class ExxReferencesSearch : QueryExecutorBase<PsiReference, ReferencesSearch.SearchParameters>(true) {
    override fun processQuery(parameters: ReferencesSearch.SearchParameters, consumer: Processor<in PsiReference>) {
        val target = parameters.elementToSearch
        if (target.language != ExxLanguage && target.language != Z80Language) return
        val scope = parameters.effectiveSearchScope
        if (target.language == Z80Language) {
            val symbol = target as? Z80SymbolPsi ?: return
            val name = symbol.name ?: return
            parameters.optimizer.searchWord(name, scope.intersectWith(exxScope(target)), UsageSearchContext.IN_CODE, false, target)
            return
        }
        if (target is PsiFile) {
            val basename = target.name.substringBeforeLast('.')
            val word = FILE_WORD.findAll(basename).maxByOrNull { it.value.length }?.value ?: return
            parameters.optimizer.searchWord(word, scope.intersectWith(exxScope(target)), UsageSearchContext.IN_STRINGS, true, target)
            return
        }
        val field = (target as? Z80SymbolPsi)?.declaration()?.takeIf { it.type == Z80SymbolType.FIELD } ?: return
        if (Z80SymbolResolver.isExxBitField(target.containingFile, field.offset)) return
        val asmFiles = GlobalSearchScope.getScopeRestrictedByFileTypes(
            GlobalSearchScope.allScope(target.project), Z80FileType
        )
        for (name in Z80SymbolResolver.flattenedFieldNames(target.project, field.name)) {
            parameters.optimizer.searchWord(name, scope.intersectWith(asmFiles), UsageSearchContext.IN_CODE, false, target)
        }
    }

    private fun exxScope(target: PsiElement): GlobalSearchScope =
        GlobalSearchScope.getScopeRestrictedByFileTypes(GlobalSearchScope.allScope(target.project), ExxFileType)

    private companion object {
        val FILE_WORD = Regex("""[\p{L}\p{N}_]+""")
    }
}
