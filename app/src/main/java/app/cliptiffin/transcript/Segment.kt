package app.cliptiffin.transcript

/** One line of a transcript. [startMs] is -1 when the time is unknown. TRD section 5. */
data class Segment(val startMs: Long, val endMs: Long, val text: String)
