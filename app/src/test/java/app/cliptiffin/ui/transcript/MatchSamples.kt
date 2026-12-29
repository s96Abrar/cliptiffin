package app.cliptiffin.ui.transcript

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.ui.components.Mark
import app.cliptiffin.ui.components.MarkedText
import app.cliptiffin.ui.theme.Spacing

/** Every kind of mark on every kind of script. */
@Composable
internal fun MatchSamples() = Column(Modifier.padding(Spacing.screenEdge), verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
    val samples = listOf(
        "Then soak it for half an hour before you light the stove, and soak again." to "soak",
        "আগে চাল ধুয়ে নিন, তারপর ক্ষীর বসান। চাল কি ভালো?" to "চা",
        "ক্ষমা, ক্ষীর আর ক্ষতি" to "ক্ষ",
        "هذا كِتَابٌ جديد والكتاب عن الكتب" to "كت",
        "Read the كتاب first, then the cache in the بيت" to "كتاب",
        "Un CAFÉ, un café" to "cafe",
    )
    for ((index, sample) in samples.withIndex()) {
        val (text, typed) = sample
        MarkedText(text, Highlights.ofPart(text, typed), Mark.entries[index % 3], MaterialTheme.typography.bodyLarge, Modifier.fillMaxWidth())
    }
}
