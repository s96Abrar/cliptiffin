package app.cliptiffin.engine

/**
 * Follows what yt-dlp prints while it downloads: which files it wrote, and how far it is with all of them together.
 * Pure Kotlin. Called from one thread at a time.
 */
internal class DownloadOutput(private val twoFiles: Boolean) {

    private val started = linkedSetOf<String>()
    private var shown = -1

    /** Full paths, in the order of the download. Also files that were complete before. */
    val files: List<String> get() = started.toList()

    /** yt-dlp ends normally when `--match-filters` leaves out a live video. */
    var skippedLive = false
        private set

    /** Reads one line. Returns the percentage of the whole job when it has grown, else null. */
    fun read(line: String): Int? {
        val file = destination.matchEntire(line) ?: already.matchEntire(line)
        when {
            file != null -> started += file.groupValues[1]
            line.startsWith("[download]") && "does not pass filter" in line -> skippedLive = true
        }
        val percent = percentage.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        // A picture and its sound: the picture is nearly all of it. TRD §7.7.
        val whole = when {
            !twoFiles -> percent
            started.size <= 1 -> percent * 9 / 10
            else -> 90 + percent / 10
        }.coerceIn(0, 100)
        if (whole <= shown) return null
        shown = whole
        return whole
    }

    private companion object {
        val destination = Regex("\\[download\\] Destination: (.+)")
        val already = Regex("\\[download\\] (.+) has already been downloaded")
        val percentage = Regex("^\\[download\\] +([0-9]{1,3})(?:\\.[0-9]+)?% ")
    }
}
