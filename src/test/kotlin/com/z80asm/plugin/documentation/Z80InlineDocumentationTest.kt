package com.z80asm.plugin.documentation

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Font

class Z80InlineDocumentationTest : BasePlatformTestCase() {
    fun testExxRendersSingleLineMarkdownInsideProcedures() {
        val source = """
            // Describe the procedure.
            example() {
                if (Z) {
                    // A short plain remark.
                    A = 1
                    /* Set **the register**. */
                    A += 1
                    // Use `A` for the argument.
                    return
                }
                /*
                 * | Flag | Meaning |
                 * | ---- | ------- |
                 * | Z    | Ready   |
                 */
                return
            }
        """.trimIndent()
        val lines = inlineComments("comments.exx", source, "// Describe the procedure.", "/*\n")
        assertEquals(listOf("/* Set", "// Use").map { source.indexOf(it) }, lines.map { it.range.startOffset })
        assertEquals(listOf("**", "**"), markers(source, lines[0]))
        assertEquals(listOf("`", "`"), markers(source, lines[1]))
        assertTrue(lines[1].markup.text.single().style.code)
    }

    fun testAsmKeepsDescriptionsBeforeEntriesAndMarkdownInTheBody() {
        val source = """
            ; Describe the first procedure.
            first:
                ; A short plain remark before a local label.
            .retry:
                nop
                ; ```pseudo
                ; wait_until_ready();
                ; ```
                ret

            ; Describe the second procedure.
                ROM_ENTRY second
                ; A *formatted* remark after ROM_ENTRY.
                ret

            ; Describe the third procedure.
            third:
                ret
        """.trimIndent()
        val lines = inlineComments("comments.asm", source,
            "; Describe the first", "; ```pseudo", "; Describe the second", "; Describe the third")
        assertEquals(source.indexOf("; A *formatted*"), lines.single().range.startOffset)
        assertEquals(listOf("*", "*"), markers(source, lines.single()))
        assertEquals(Font.ITALIC, lines.single().markup.text.single().style.font)
    }

    fun testInlineMarkdownPreservesCombinedStylesAndFoldsOnlySyntax() {
        val source = "***both*** with [` A `](https://example.com) and \\*"
        val markup = checkNotNull(MarkdownRenderer.singleLineMarkup(source))
        assertEquals(listOf("***", "***", "[` ", " `](https://example.com)", "\\"),
            markup.markers.map { it.substring(source) })
        assertEquals(listOf("both", "A"), markup.text.map { it.range.substring(source) })
        assertEquals(Font.BOLD or Font.ITALIC, markup.text[0].style.font)
        assertTrue(markup.text[1].style.code)
        assertEquals("https://example.com", markup.text[1].style.link)
    }

    private fun inlineComments(fileName: String, source: String, vararg comments: String):
        List<Z80CommentDocumentation.InlineComment> {
        val file = myFixture.configureByText(fileName, source)
        val rendered = Z80InlineDocumentationProvider().inlineDocumentationItems(file)
        assertEquals(comments.map { source.indexOf(it) }, rendered.map { it.documentationRange.startOffset })
        return Z80CommentDocumentation.inFile(file).lines
    }

    private fun markers(source: String, comment: Z80CommentDocumentation.InlineComment): List<String> =
        comment.markup.markers.map { it.shiftRight(comment.range.startOffset + comment.markdownOffset).substring(source) }
}
