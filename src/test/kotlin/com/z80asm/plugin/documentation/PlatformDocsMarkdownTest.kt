package com.z80asm.plugin.documentation

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Guards the markdown documentation pipeline: the front matter parser, the
 * markdown to HTML conversion, and the completeness of the bundled platform
 * manuals under `src/main/resources/documentation/platforms`.
 */
class PlatformDocsMarkdownTest : BasePlatformTestCase() {

    fun testAllPlatformsLoad() {
        val platforms = Z80PlatformDocsRegistry.getAllPlatforms()
        assertEquals("expected five platform manuals", 5, platforms.size)
        assertEquals(listOf("msx1", "msx2", "zx-spectrum", "amstrad-cpc", "colecovision"), platforms.map { it.id })

        for (platform in platforms) {
            assertTrue("${platform.id} has no name", platform.name.isNotEmpty())
            assertTrue("${platform.id} has no description", platform.description.isNotEmpty())
            assertTrue("${platform.id} has no blurb", platform.blurb.isNotEmpty())
            assertTrue("${platform.id} has no categories", platform.categories.isNotEmpty())
        }
    }

    fun testEveryTopicHasRenderedHtml() {
        var topicCount = 0
        for (platform in Z80PlatformDocsRegistry.getAllPlatforms()) {
            for (category in platform.categories) {
                assertTrue("${platform.id}/${category.name} has no topics", category.topics.isNotEmpty())
                for (topic in category.topics) {
                    topicCount++
                    val where = "${platform.id}/${category.name}/${topic.id}"
                    assertTrue("$where has no id", topic.id.isNotEmpty())
                    assertTrue("$where has no title", topic.title.isNotEmpty())
                    assertTrue("$where has no summary", topic.summary.isNotEmpty())
                    assertTrue("$where has no aliases", topic.aliases.isNotEmpty())
                    assertTrue("$where produced no html", topic.htmlContent.length > 200)

                    assertTrue("$where is missing the definition banner", topic.htmlContent.contains("<div class='definition'><pre>"))
                    assertTrue("$where is missing the content wrapper", topic.htmlContent.contains("<div class='content'>"))

                    // Nothing should leak through from the Kotlin string literals this replaced.
                    assertFalse("$where still contains a Kotlin string escape", topic.htmlContent.contains("\${"))
                }
            }
        }
        //assertEquals("unexpected number of documentation topics", 31, topicCount)
    }

    fun testTopicIdsAreUniqueAcrossPlatforms() {
        val allIds = Z80PlatformDocsRegistry.getAllPlatforms().flatMap { it.getAllTopics() }.map { it.id }
        assertEquals(allIds.size, allIds.distinct().size)
    }

    fun testMarkdownConstructsAreRendered() {
        val overview = Z80PlatformDocsRegistry.getTopic("msx1", "msx1-vdp-overview")
        assertNotNull(overview)
        val html = overview!!.htmlContent

        // Paragraph from markdown prose.
        assertTrue(html.contains("<p>The <strong>Texas Instruments TMS9918A</strong>"))
        // Heading from an ATX heading.
        assertTrue(html.contains("<h3>I/O Ports</h3>"))
        // Unordered list from markdown list syntax.
        assertTrue(html.contains("<ul>") && html.contains("<li><strong>For Reading:</strong>"))
        // Inline code span.
        assertTrue(html.contains("<code>address &amp; \$3F</code>"))
        // Raw HTML table passed through untouched, including attributes.
        assertTrue(html.contains("<table>") && html.contains("<th>Port</th>"))
        // Raw HTML pre block passed through untouched.
        assertTrue(html.contains("out (\$99), a"))
    }

    fun testNestedListAndBreakInsideListItemSurvive() {
        val gateArray = Z80PlatformDocsRegistry.getTopic("amstrad-cpc", "cpc-gate-array")
        assertNotNull(gateArray)
        val html = gateArray!!.htmlContent
        assertTrue(html.contains("<code>\$C000-\$FFFF</code>"))
        // The nested markdown sub-list under "Select Mode & ROMs".
        assertTrue(html.contains("<li><strong>Select Mode &amp; ROMs"))
        assertTrue(html.contains("Video Mode (00: Mode 0 160x200 16-color"))
    }

    fun testTopicLookupByIdAndAlias() {
        val byId = Z80PlatformDocsRegistry.findTopic("msx1-bios-chput", "msx1")
        assertNotNull(byId)
        assertEquals("msx1", byId!!.first.id)

        val byAlias = Z80PlatformDocsRegistry.findTopic("CHPUT", "msx1")
        assertNotNull(byAlias)
        assertEquals("msx1-bios-chput", byAlias!!.second.id)

        val byTitle = Z80PlatformDocsRegistry.findTopic("CHGET (\$009F) - Character Input", "msx1")
        assertNotNull(byTitle)
        assertEquals("msx1-bios-chget", byTitle!!.second.id)
    }

    fun testFrontMatterParsesScalarsListsAndNesting() {
        val document = FrontMatter.parse(
            """
            ---
            id: demo
            name: "Demo Platform"
            description: Has a colon: in it.
            aliases: ONE, TWO, "THREE"
            categories:
              - name: First Category
                topics:
                  - dir/one.md
                  - dir/two.md
              - name: Second Category
                topics:
                  - dir/three.md
            ---
            # Heading

            Body text.
            """.trimIndent()
        )

        val meta = document.frontMatter
        assertEquals("demo", meta.string("id"))
        assertEquals("Demo Platform", meta.string("name"))
        assertEquals("Has a colon: in it.", meta.string("description"))
        assertEquals(listOf("ONE", "TWO", "THREE"), meta.stringList("aliases"))
        assertEquals("", meta.string("missing"))
        assertEquals("fallback", meta.string("missing", "fallback"))
        assertTrue(meta.sequence("missing").isEmpty())

        val categories = meta.sequence("categories")
        assertEquals(2, categories.size)

        val first = categories[0] as FrontMatter.Node.Mapping
        assertEquals("First Category", first.string("name"))
        assertEquals(listOf("dir/one.md", "dir/two.md"), first.sequence("topics").map { (it as FrontMatter.Node.Scalar).value })

        val second = categories[1] as FrontMatter.Node.Mapping
        assertEquals("Second Category", second.string("name"))
        assertEquals(listOf("dir/three.md"), second.sequence("topics").map { (it as FrontMatter.Node.Scalar).value })

        assertEquals("# Heading\n\nBody text.", document.body)
    }

    fun testFrontMatterWithoutBlockIsTreatedAsBody() {
        val document = FrontMatter.parse("Just a body, no front matter.\n")
        assertTrue(document.frontMatter.entries.isEmpty())
        assertEquals("Just a body, no front matter.\n", document.body)
    }

    fun testPlatformLandingHtmlLinksEveryTopic() {
        val html = Z80PlatformDocsRegistry.getPlatformLandingHtml(Z80PlatformDocsRegistry.getPlatform("zx-spectrum")!!)
        assertTrue(html.contains("href='plat:zx-spectrum:zx-screen-memory'"))
        assertTrue(html.contains("href='plat:zx-spectrum:zx-128-paging'"))
        assertTrue(html.contains("<h3>ULA &amp; Hardware Display</h3>"))
    }

    fun testWelcomePageListsEveryPlatform() {
        val welcome = Z80DocumentationLookup.getWelcomeHtml()
        for (platform in Z80PlatformDocsRegistry.getAllPlatforms()) {
            assertTrue("welcome page missing ${platform.id}", welcome.contains("href='plat:${platform.id}'"))
        }
    }
}
