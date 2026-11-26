package com.z80asm.plugin.documentation

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.ui.ColorUtil
import com.intellij.ui.jcef.JBCefApp
import com.intellij.ui.jcef.JBCefBrowser
import com.intellij.ui.jcef.JBCefBrowserBase
import com.intellij.ui.jcef.JBCefJSQuery
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import javax.swing.JComponent

internal class Z80DocumentationBrowser(parent: Disposable, onLink: (String) -> Unit) {
    private val browser = JBCefBrowser.createBuilder()
        .setOffScreenRendering(JBCefApp.isOffScreenRenderingModeEnabled())
        .build()
    private val linkQuery = JBCefJSQuery.create(browser as JBCefBrowserBase)

    val component: JComponent get() = browser.component

    init {
        Disposer.register(parent, browser)
        Disposer.register(browser, linkQuery)
        linkQuery.addHandler { href ->
            ApplicationManager.getApplication().invokeLater {
                if (!browser.isDisposed) onLink(href)
            }
            null
        }
    }

    fun showPage(content: String) {
        val background = UIUtil.getPanelBackground()
        val foreground = UIUtil.getLabelForeground()
        val colorScheme = if (ColorUtil.isDark(background)) "dark" else "light"
        val text = ColorUtil.toHtmlColor(foreground)
        val link = ColorUtil.toHtmlColor(JBUI.CurrentTheme.Link.Foreground.ENABLED)
        val code = ColorUtil.toHtmlColor(ColorUtil.mix(background, foreground, 0.07))
        val border = ColorUtil.toHtmlColor(ColorUtil.mix(background, foreground, 0.24))
        val tableHeader = ColorUtil.toHtmlColor(ColorUtil.mix(background, foreground, 0.11))
        val muted = ColorUtil.toHtmlColor(ColorUtil.mix(background, foreground, 0.75))
        browser.loadHTML(
            """
            <!doctype html>
            <html lang="en">
            <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <meta http-equiv="Content-Security-Policy"
                      content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'">
                <style>
                    :root {
                        color-scheme: $colorScheme;
                        --background: ${ColorUtil.toHtmlColor(background)};
                        --text: $text;
                        --link: $link;
                        --code: $code;
                        --border: $border;
                        --table-header: $tableHeader;
                        --muted: $muted;
                    }
                    $stylesheet
                </style>
            </head>
            <body>
                $content
                <script>
                    function openDocumentationLink(href) {
                        ${linkQuery.inject("href")}
                    }
                    $script
                </script>
            </body>
            </html>
            """.trimIndent()
        )
    }

    private companion object {
        val stylesheet by lazy { loadResource("tool-window.css") }
        val script by lazy { loadResource("tool-window.js") }

        fun loadResource(name: String): String =
            requireNotNull(Z80DocumentationBrowser::class.java.getResource("/documentation/$name")).readText()
    }
}
