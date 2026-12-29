package app.cliptiffin.engine

/** Takes out of an engine message what says who watched what: links, ids, addresses and file paths. Pure Kotlin. */
object Redactor {

    private const val GONE = "<…>"

    /** Each pattern starts at a place that can't be in the middle of a match, so a long text takes no longer than it must. */
    private val patterns = listOf(
        Regex("(?<![A-Za-z0-9+.-])[A-Za-z][A-Za-z0-9+.-]*://[^\\s'\"<>]+"),                         // any address
        // Without a group that repeats: on a long text that would use up the stack.
        Regex("(?<![A-Za-z0-9.-])[A-Za-z0-9-]+\\.[A-Za-z0-9.-]*(?:com|net|be|watch)(?![A-Za-z0-9])[^\\s'\"<>,)]*"),
        Regex("(?<=\\[youtube\\] )[A-Za-z0-9_-]{11}(?![A-Za-z0-9_-])"),                               // a video's id
        Regex("(?<![A-Za-z0-9_/.-])/[^\\s/:'\"<>]+/[^\\s:'\"<>]*"),                                 // a file path
        Regex("(?<![0-9.])[0-9]{1,3}(?:\\.[0-9]{1,3}){3}(?![0-9.])"),                               // an IP address
        Regex("(?<![0-9])[0-9]{8,}"),                                                               // Facebook's ids
    )

    fun redact(text: String): String = patterns.fold(text) { left, pattern -> pattern.replace(left, GONE) }
}
