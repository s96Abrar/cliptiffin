package app.cliptiffin.files

/** The name a saved file gets, such as "Title [id].mp4". Pure Kotlin. TRD section 5. */
object FileNames {
    private const val MAX_TITLE_BYTES = 160
    private const val FALLBACK = "Clip"
    private val UNSAFE = "\\/:*?\"<>|".map { it.code }.toSet()

    /** Without a [siteId], as for a text: "Title.txt". */
    fun forMedia(title: String?, siteId: String, extension: String): String {
        val site = siteId.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
        return cleanTitle(title) + (if (site.isEmpty()) "" else " [$site]") + ".$extension"
    }

    private fun cleanTitle(title: String?): String {
        val replaced = StringBuilder()
        title.orEmpty().codePoints().forEach { cp ->
            replaced.appendCodePoint(if (cp in UNSAFE || Character.isISOControl(cp)) ' '.code else cp)
        }
        val collapsed = replaced.toString().replace(Regex(" +"), " ").trim { it == ' ' || it == '.' }
        val cut = StringBuilder()
        var bytes = 0
        for (cp in collapsed.codePoints().toArray()) {
            val size = utf8Size(cp)
            if (bytes + size > MAX_TITLE_BYTES) break              // never skip a letter and go on
            bytes += size
            cut.appendCodePoint(cp)
        }
        return cut.toString().trim { it == ' ' || it == '.' }.ifEmpty { FALLBACK }
    }

    private fun utf8Size(codePoint: Int): Int = when {
        codePoint < 0x80 -> 1
        codePoint < 0x800 -> 2
        codePoint < 0x10000 -> 3
        else -> 4
    }
}
