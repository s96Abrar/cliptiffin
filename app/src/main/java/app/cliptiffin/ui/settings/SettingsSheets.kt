package app.cliptiffin.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.Platform
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Settings
import app.cliptiffin.jobs.qualityFor
import app.cliptiffin.transcript.TranscriptLanguages
import app.cliptiffin.ui.clip.qualityName
import app.cliptiffin.ui.clip.qualityRows
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.RadioRow
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Sizes

/** S-09, "Video quality": one group for each site, and a tap applies the choice at once. */
@Composable
internal fun QualityPicker(settings: Settings, onPick: (Platform, VideoQuality) -> Unit, onClose: () -> Unit) {
    ClipSheet(onClose) {
        SheetBody(stringResource(R.string.set_quality)) {
            Platform.entries.forEach { site ->
                val chosen = settings.qualityFor(site)
                GroupHeading(siteName(site), inset = 0.dp)
                // Every quality of the site: nothing is known about the sizes here.
                qualityRows(site, emptyMap()).forEach { quality ->
                    RadioRow(
                        text = qualityName(site, quality),
                        selected = quality == chosen,
                        onSelect = { onPick(site, quality) },
                    )
                }
            }
        }
    }
}

/** S-09, "Preferred language": "Same as the video" first, then the codes that Groq knows. */
@Composable
internal fun LanguagePicker(current: String?, languages: List<String>, onPick: (String?) -> Unit, onClose: () -> Unit) {
    val locale = LocalLocale.current.platformLocale
    ClipSheet(onClose) {
        SheetBody(stringResource(R.string.set_language)) {
            RadioRow(stringResource(R.string.set_language_auto), selected = current == null, onSelect = { onPick(null) })
            languages.forEach { code ->
                RadioRow(TranscriptLanguages.nameOf(code, locale), selected = current == code, onSelect = { onPick(code) })
            }
        }
    }
}

/** S-09, "Groq" while it is on: a new code, or turning it off (which asks first, in the screen). */
@Composable
internal fun GroqSheet(onReplace: () -> Unit, onTurnOff: () -> Unit, onClose: () -> Unit) {
    ClipSheet(onClose) {
        SheetBody(stringResource(R.string.set_groq)) {
            SheetLine(stringResource(R.string.set_groq_replace), R.drawable.ic_key, onReplace)
            SheetLine(stringResource(R.string.set_groq_turn_off), R.drawable.ic_close, onTurnOff)
        }
    }
}

/** S-09, "Theme": three choices, applied at once. */
@Composable
internal fun ThemePicker(current: ThemeChoice, onPick: (ThemeChoice) -> Unit, onClose: () -> Unit) {
    ClipSheet(onClose) {
        SheetBody(stringResource(R.string.set_theme)) {
            ThemeChoice.entries.forEach { choice ->
                RadioRow(stringResource(themeLabel(choice)), selected = current == choice, onSelect = { onPick(choice) })
            }
        }
    }
}

/** One plain action in a sheet: an icon and its words. The whole line is the button. */
@Composable
private fun SheetLine(text: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.choiceRow)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.icon))
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
