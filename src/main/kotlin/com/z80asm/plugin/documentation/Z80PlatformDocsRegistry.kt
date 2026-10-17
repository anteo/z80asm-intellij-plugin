package com.z80asm.plugin.documentation

object Z80PlatformDocsRegistry {

    private val platforms: List<PlatformDefinition> by lazy {
        listOf(
            MSX1PlatformDocs.PLATFORM,
            MSX2PlatformDocs.PLATFORM,
            ZXSpectrumPlatformDocs.PLATFORM,
            AmstradCPCPlatformDocs.PLATFORM,
            ColecoVisionPlatformDocs.PLATFORM
        )
    }

    fun getAllPlatforms(): List<PlatformDefinition> = platforms

    fun getPlatform(id: String?): PlatformDefinition? {
        if (id.isNullOrBlank()) return null
        return platforms.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
    }

    fun findTopic(idOrAlias: String, preferredPlatformId: String? = null): Pair<PlatformDefinition, PlatformDocTopic>? {
        val trimmed = idOrAlias.trim()
        if (trimmed.isEmpty()) return null

        // 1. If preferred platform is specified, check it first
        if (!preferredPlatformId.isNullOrBlank() && preferredPlatformId != "all" && preferredPlatformId != "core") {
            val pref = getPlatform(preferredPlatformId)
            if (pref != null) {
                val topic = pref.findTopic(trimmed)
                if (topic != null) {
                    return Pair(pref, topic)
                }
            }
        }

        // 2. Check all platforms
        for (platform in platforms) {
            val topic = platform.findTopic(trimmed)
            if (topic != null) {
                return Pair(platform, topic)
            }
        }

        return null
    }

    fun getTopic(platformId: String, topicId: String): PlatformDocTopic? {
        val platform = getPlatform(platformId) ?: return null
        return platform.findTopic(topicId)
    }

    fun getAllPlatformSymbols(platformId: String? = null): List<String> {
        val list = mutableListOf<String>()
        val targetPlatforms = if (!platformId.isNullOrBlank() && platformId != "all" && platformId != "core") {
            listOfNotNull(getPlatform(platformId))
        } else {
            platforms
        }

        for (p in targetPlatforms) {
            for (topic in p.getAllTopics()) {
                list.add(topic.title)
                list.addAll(topic.aliases)
            }
        }
        return list.distinct()
    }

    fun getPlatformLandingHtml(platform: PlatformDefinition): String {
        val sb = StringBuilder()
        sb.append("<div class='definition'><pre><b>").append(escapeHtml(platform.name)).append(" Reference</b></pre></div>")
        sb.append("<div class='content'>")
        sb.append("<p>").append(escapeHtml(platform.description)).append("</p>")

        for (category in platform.categories) {
            sb.append("<h3>").append(escapeHtml(category.name)).append("</h3>")
            sb.append("<ul>")
            for (topic in category.topics) {
                sb.append("<li><a href='plat:").append(platform.id).append(":").append(topic.id).append("'>")
                sb.append("<b>").append(escapeHtml(topic.title)).append("</b></a>")
                if (topic.summary.isNotEmpty()) {
                    sb.append(" &mdash; <small>").append(escapeHtml(topic.summary)).append("</small>")
                }
                sb.append("</li>")
            }
            sb.append("</ul>")
        }
        sb.append("</div>")
        return sb.toString()
    }
}
