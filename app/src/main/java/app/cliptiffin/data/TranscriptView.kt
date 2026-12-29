package app.cliptiffin.data

import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.transcript.Segment

data class TranscriptView(val language: String?, val source: TranscriptSource, val segments: List<Segment>)
