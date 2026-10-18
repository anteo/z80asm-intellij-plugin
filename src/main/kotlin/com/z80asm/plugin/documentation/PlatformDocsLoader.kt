package com.z80asm.plugin.documentation

import com.intellij.openapi.diagnostic.Logger
import com.z80asm.plugin.documentation.FrontMatter.Node

/**
 * Loads the platform reference manuals from the markdown files packaged under
 * `documentation/platforms` in the plugin jar.
 *
 * Layout:
 * ```
 * documentation/platforms/index.md          lists the platform files, in display order
 * documentation/platforms/<platform>.md     platform front matter + its category tree
 * documentation/platforms/<dir>/<topic>.md  one file per documentation topic
 * ```
 *
 * Topic paths are resolved relative to `documentation/platforms`. The result is
 * read once and cached by `Z80PlatformDocsRegistry`.
 */
internal object PlatformDocsLoader {

    private val LOG = Logger.getInstance(PlatformDocsLoader::class.java)

    private const val ROOT = "documentation/platforms"

    fun loadAll(): List<PlatformDefinition> {
        val index = readResource("$ROOT/index.md")
        if (index == null) {
            LOG.warn("Platform documentation index not found on the classpath at $ROOT/index.md")
            return emptyList()
        }

        return index.frontMatter.sequence("platforms")
            .mapNotNull { scalarOrNull(it) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { loadPlatform(it) }
    }

    private fun loadPlatform(relativePath: String): PlatformDefinition? {
        val document = readResource("$ROOT/$relativePath")
        if (document == null) {
            LOG.warn("Platform documentation file not found: $ROOT/$relativePath")
            return null
        }

        val meta = document.frontMatter
        val id = meta.string("id")
        val name = meta.string("name")
        if (id.isEmpty() || name.isEmpty()) {
            LOG.warn("Platform documentation file is missing 'id' or 'name': $ROOT/$relativePath")
            return null
        }

        val categories = meta.sequence("categories").mapNotNull { categoryNode ->
            val category = categoryNode as? Node.Mapping ?: return@mapNotNull null
            val categoryName = category.string("name")
            if (categoryName.isEmpty()) {
                LOG.warn("Skipping unnamed category in $ROOT/$relativePath")
                return@mapNotNull null
            }

            val topics = category.sequence("topics")
                .mapNotNull { scalarOrNull(it) }
                .mapNotNull { loadTopic(it) }

            PlatformDocCategory(categoryName, topics)
        }

        return PlatformDefinition(
            id = id,
            name = name,
            description = meta.string("description"),
            categories = categories,
            blurb = meta.string("blurb").ifEmpty { meta.string("description") }
        )
    }

    private fun loadTopic(relativePath: String): PlatformDocTopic? {
        val path = relativePath.trim()
        val document = readResource("$ROOT/$path")
        if (document == null) {
            LOG.warn("Platform documentation topic not found: $ROOT/$path")
            return null
        }

        val meta = document.frontMatter
        val title = meta.string("title")
        if (title.isEmpty()) {
            LOG.warn("Platform documentation topic is missing 'title': $ROOT/$path")
            return null
        }

        val banner = meta.string("banner")
        val header = if (banner.isEmpty()) "" else "<div class='definition'><pre>$banner</pre></div>"

        return PlatformDocTopic(
            id = meta.string("id").ifEmpty { path.substringAfterLast('/').removeSuffix(".md") },
            title = title,
            htmlContent = header + "<div class='content'>" + MarkdownRenderer.toHtml(document.body) + "</div>",
            summary = meta.string("summary"),
            aliases = meta.stringList("aliases")
        )
    }

    private fun scalarOrNull(node: Node): String? = (node as? Node.Scalar)?.value

    private fun readResource(path: String): FrontMatter.Document? {
        val stream = PlatformDocsLoader::class.java.classLoader?.getResourceAsStream(path)
            ?: PlatformDocsLoader::class.java.getResourceAsStream("/$path")
            ?: return null

        return stream.use { FrontMatter.parse(it.readBytes().decodeToString()) }
    }
}
