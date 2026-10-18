package com.z80asm.plugin.documentation

import com.vladsch.flexmark.ext.tables.TablesExtension
import com.vladsch.flexmark.html.HtmlRenderer
import com.vladsch.flexmark.parser.Parser
import com.vladsch.flexmark.util.data.MutableDataSet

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

    fun toHtml(markdown: String): String = renderer.render(parser.parse(markdown))
}
