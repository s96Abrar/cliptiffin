package app.cliptiffin.link

import app.cliptiffin.core.Platform

/** Turns the title a site shows into the title of a clip. TRD section 6.3. */
object TitleCleaner {
    private const val COUNT = "[0-9][0-9.,]*[KMB]? (?:views?|reactions?|comments?|shares?)"
    private val COUNTS = Regex("$COUNT(?: \u00B7 $COUNT)*", RegexOption.IGNORE_CASE)
    private val PLACEHOLDER = Regex("Facebook video #[0-9]+")

    fun clean(platform: Platform, title: String?, author: String?, description: String?): String? {
        if (platform == Platform.YOUTUBE) return title?.trim()?.takeIf { it.isNotEmpty() }
        val parts = title.orEmpty().split(" | ").map { it.trim() }.toMutableList()
        if (parts.isNotEmpty() && COUNTS.matches(parts.first())) parts.removeAt(0)
        if (parts.isNotEmpty() && author != null && parts.last() == author.trim()) parts.removeAt(parts.lastIndex)
        val joined = parts.filter { it.isNotEmpty() }.joinToString(" | ")
        if (joined.isNotEmpty() && !PLACEHOLDER.matches(joined)) return joined
        return description.orEmpty().lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }
}
