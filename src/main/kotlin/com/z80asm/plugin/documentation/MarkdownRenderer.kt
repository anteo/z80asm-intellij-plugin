package com.z80asm.plugin.documentation

import com.intellij.lang.documentation.DocumentationSettings
import com.intellij.lang.documentation.QuickDocHighlightingHelper
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.text.StringUtil
import com.vladsch.flexmark.ast.FencedCodeBlock
import com.vladsch.flexmark.ast.Image
import com.vladsch.flexmark.ext.tables.TableBlock
import com.vladsch.flexmark.ext.tables.TablesExtension
import com.vladsch.flexmark.html.AttributeProvider
import com.vladsch.flexmark.html.HtmlRenderer
import com.vladsch.flexmark.html.HtmlWriter
import com.vladsch.flexmark.html.IndependentAttributeProviderFactory
import com.vladsch.flexmark.html.renderer.AttributablePart
import com.vladsch.flexmark.html.renderer.LinkResolverContext
import com.vladsch.flexmark.html.renderer.NodeRenderer
import com.vladsch.flexmark.html.renderer.NodeRendererContext
import com.vladsch.flexmark.html.renderer.NodeRenderingHandler
import com.vladsch.flexmark.parser.Parser
import com.vladsch.flexmark.util.data.MutableDataSet
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.exx.ExxLanguage

/**
 * Converts the markdown body of a documentation topic to the HTML fragment that
 * the IntelliJ quick documentation provider and the documentation tool window render.
 *
 * Raw HTML in the source is passed through untouched, so topics can keep using
 * `<table>` blocks and the `<div class='definition'>` banner that the tool window
 * stylesheet targets.
 */
internal object MarkdownRenderer {

    private val options: MutableDataSet = MutableDataSet()
        .set(Parser.EXTENSIONS, listOf(TablesExtension.create()))
        .set(HtmlRenderer.SOFT_BREAK, "\n")

    private val parser: Parser = Parser.builder(options).build()

    private val renderer: HtmlRenderer = HtmlRenderer.builder(options).build()
    private val inlineOptions = MutableDataSet(options).set(HtmlRenderer.ESCAPE_HTML, true)

    fun toHtml(markdown: String): String = renderer.render(parser.parse(markdown))

    fun toInlineCommentHtml(markdown: String, project: Project): String {
        val inlineRenderer = HtmlRenderer.builder(inlineOptions)
            .nodeRendererFactory { InlineCommentRenderer(project) }
            .attributeProviderFactory(InlineTableAttributes())
            .build()
        return "<div class='content'>${inlineRenderer.render(parser.parse(markdown))}</div>"
    }

    private class InlineTableAttributes : IndependentAttributeProviderFactory() {
        override fun apply(context: LinkResolverContext): AttributeProvider =
            AttributeProvider { node, part, attributes ->
                if (node is TableBlock && part == AttributablePart.NODE) {
                    attributes.replaceValue("border", "1")
                    attributes.replaceValue("cellspacing", "0")
                    attributes.replaceValue("cellpadding", "4")
                }
            }
    }

    private class InlineCommentRenderer(private val project: Project) : NodeRenderer {
        override fun getNodeRenderingHandlers(): Set<NodeRenderingHandler<*>> = setOf(
            NodeRenderingHandler(FencedCodeBlock::class.java, ::renderCode),
            NodeRenderingHandler(Image::class.java) { node, _, html -> html.text(node.text) }
        )

        private fun renderCode(node: FencedCodeBlock, context: NodeRendererContext, html: HtmlWriter) {
            val info = node.info.toString().trim().takeWhile { !it.isWhitespace() }.lowercase()
            val code = node.contentChars.toString()
            val block = when (info) {
                "pseudo", "pseudocode" -> renderPseudocode(code)
                "asm", "z80" -> QuickDocHighlightingHelper.getStyledCodeBlock(project, Z80Language, code)
                "exx" -> QuickDocHighlightingHelper.getStyledCodeBlock(project, ExxLanguage, code)
                else -> QuickDocHighlightingHelper.getStyledCodeBlock(
                    project, QuickDocHighlightingHelper.guessLanguage(info.ifEmpty { null }), code
                )
            }
            html.line().raw(block).line()
        }

        private fun renderPseudocode(code: String): String {
            if (!DocumentationSettings.isHighlightingOfCodeBlocksEnabled()) {
                return QuickDocHighlightingHelper.getStyledCodeBlock(project, null, code)
            }
            return buildString {
                append(QuickDocHighlightingHelper.CODE_BLOCK_PREFIX)
                var offset = 0
                for (match in PSEUDOCODE_TOKENS.findAll(code)) {
                    append(StringUtil.escapeXmlEntities(code.substring(offset, match.range.first)))
                    val token = match.value
                    val attributes = when {
                        token.startsWith("//") -> DefaultLanguageHighlighterColors.LINE_COMMENT
                        token.startsWith("/*") -> DefaultLanguageHighlighterColors.BLOCK_COMMENT
                        token.first() == '"' || token.first() == '\'' -> DefaultLanguageHighlighterColors.STRING
                        token.first().isDigit() -> DefaultLanguageHighlighterColors.NUMBER
                        token in PSEUDOCODE_KEYWORDS -> DefaultLanguageHighlighterColors.KEYWORD
                        else -> null
                    }
                    val escaped = StringUtil.escapeXmlEntities(token)
                    append(if (attributes == null) escaped else QuickDocHighlightingHelper.getStyledFragment(escaped, attributes))
                    offset = match.range.last + 1
                }
                append(StringUtil.escapeXmlEntities(code.substring(offset)))
                append(QuickDocHighlightingHelper.CODE_BLOCK_SUFFIX)
            }
        }
    }

    private val PSEUDOCODE_TOKENS = Regex(
        """//[^\r\n]*|/\*[\s\S]*?(?:\*/|\z)|"(?:\\.|[^"\\\r\n])*"|'(?:\\.|[^'\\\r\n])*'|\b(?:0[xX][0-9a-fA-F]+|0[bB][01]+|\d+(?:\.\d+)?)\b|\b[A-Za-z_]\w*\b"""
    )
    private val PSEUDOCODE_KEYWORDS = setOf(
        "if", "else", "switch", "case", "default", "while", "do", "for", "return", "break", "continue",
        "goto", "true", "false", "null", "sizeof", "let", "const", "int", "void", "bool"
    )
}
