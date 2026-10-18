package com.z80asm.plugin.documentation

internal fun escapeHtml(text: String): String {
    return text.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}

data class PlatformDocTopic(
    val id: String,
    val title: String,
    val htmlContent: String,
    val summary: String = "",
    val aliases: List<String> = emptyList()
)

data class PlatformDocCategory(
    val name: String,
    val topics: List<PlatformDocTopic>
)

data class PlatformDefinition(
    val id: String,
    val name: String,
    val description: String,
    val categories: List<PlatformDocCategory>,
    /** Short marketing summary shown on the documentation overview page. */
    val blurb: String = description
) {
    fun getAllTopics(): List<PlatformDocTopic> = categories.flatMap { it.topics }

    fun findTopic(idOrAlias: String): PlatformDocTopic? {
        val trimmed = idOrAlias.trim()
        val directMatch = getAllTopics().firstOrNull { it.id.equals(trimmed, ignoreCase = true) || it.title.equals(trimmed, ignoreCase = true) }
        if (directMatch != null) return directMatch

        return getAllTopics().firstOrNull { topic ->
            topic.aliases.any { it.equals(trimmed, ignoreCase = true) }
        }
    }
}
