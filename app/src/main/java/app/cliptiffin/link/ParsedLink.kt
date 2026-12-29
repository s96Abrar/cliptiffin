package app.cliptiffin.link

import app.cliptiffin.core.Platform

/** One link the owner shared, as LinkParser understands it (TRD section 5). */
data class ParsedLink(
    val platform: Platform, val mediaKey: String, val canonicalUrl: String,
    val originalUrl: String, val needsResolve: Boolean,
)
