package app.cliptiffin.data

import app.cliptiffin.transcript.Segment

/** The column in which a search word was found first. TRD section 5. */
enum class FoundIn { TITLE, AUTHOR, TEXT }

/** One search result: up to 3 lines around the hit in the text. TRD section 5. */
data class SearchHit(val row: ClipRow, val foundIn: FoundIn, val segmentIndex: Int?, val lines: List<Segment>)
