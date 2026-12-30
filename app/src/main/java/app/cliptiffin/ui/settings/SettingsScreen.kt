package app.cliptiffin.ui.settings

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Platform
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Settings
import app.cliptiffin.jobs.qualityFor
import app.cliptiffin.transcript.TranscriptLanguages
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.ui.clip.fileSize
import app.cliptiffin.ui.clip.qualityName
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.GroupSwitch
import app.cliptiffin.ui.components.ListGroup
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.SmallTonalButton
import app.cliptiffin.ui.components.RadioRow
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle

/** What S-09 does. The root gives each its function; the defaults do nothing, for pictures and tests. */
@Immutable
class SettingsActions(
    val onQuality: (Platform, VideoQuality) -> Unit = { _, _ -> },
    val onWifiOnly: (Boolean) -> Unit = {},
    val onGallery: (Boolean) -> Unit = {},
    /** Null: "Same as the video". */
    val onLanguage: (String?) -> Unit = {},
    /** Opens the explanation of Groq: a new code, or the first one. */
    val onGroq: () -> Unit = {},
    val onGroqOff: () -> Unit = {},
    val onStorage: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onCloseBadFile: () -> Unit = {},
    val onTheme: (ThemeChoice) -> Unit = {},
    val onCheckNow: () -> Unit = {},
    val onAutoUpdate: (Boolean) -> Unit = {},
    val onHowTo: () -> Unit = {},
    val onSource: () -> Unit = {},
    val onLicences: () -> Unit = {},
    val onWipe: () -> Unit = {},
)

/** The choices of S-09 that open a sheet. */
enum class SettingsSheet { QUALITY, LANGUAGE, GROQ, THEME }

/**
 * S-09. [state] is null until the settings are read: then only the title is there. [languages] are the codes offered
 * for the text of a video; [version] is the version of the app.
 */
@Composable
fun SettingsScreen(
    padding: PaddingValues,
    version: String,
    state: SettingsUiState?,
    libraryFile: LibraryFileUiState,
    languages: List<String>,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    var ask by rememberSaveable { mutableStateOf<Asked?>(null) }
    var sheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    var askGroqOff by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = Sizes.maxContent)
            .padding(horizontal = Spacing.screenEdge),
    ) {
        ScreenTitle(stringResource(R.string.nav_settings), Modifier.padding(start = Spacing.inset, top = Spacing.item))
        if (state != null) {
            val settings = state.settings
            GroupHeading(stringResource(R.string.set_group_downloads))
            ListGroup {
                GroupItem(
                    stringResource(R.string.set_quality), 0, 3,
                    support = stringResource(
                        R.string.set_quality_value,
                        qualityName(Platform.YOUTUBE, settings.qualityFor(Platform.YOUTUBE)),
                        qualityName(Platform.FACEBOOK, settings.qualityFor(Platform.FACEBOOK)),
                    ),
                    onClick = { sheet = SettingsSheet.QUALITY }, leading = { RowIcon(R.drawable.ic_high_quality) },
                )
                GroupSwitch(
                    stringResource(R.string.set_wifi), settings.wifiOnly, actions.onWifiOnly, 1, 3,
                    support = stringResource(R.string.set_wifi_body), leading = { RowIcon(R.drawable.ic_wifi) },
                )
                GroupSwitch(
                    stringResource(R.string.set_gallery), settings.showInGallery, actions.onGallery, 2, 3,
                    support = stringResource(R.string.set_gallery_body), leading = { RowIcon(R.drawable.ic_photo_library) },
                )
            }
            GroupHeading(stringResource(R.string.set_group_text))
            ListGroup {
                GroupItem(
                    stringResource(R.string.set_language), 0, 2,
                    support = settings.transcriptLanguage?.let { TranscriptLanguages.nameOf(it, LocalLocale.current.platformLocale) }
                        ?: stringResource(R.string.set_language_auto),
                    onClick = { sheet = SettingsSheet.LANGUAGE }, leading = { RowIcon(R.drawable.ic_language) },
                )
                GroupItem(
                    stringResource(R.string.set_groq), 1, 2,
                    support = stringResource(if (state.groqOn) R.string.set_groq_on else R.string.set_groq_off),
                    onClick = { if (state.groqOn) sheet = SettingsSheet.GROQ else actions.onGroq() },
                    leading = { RowIcon(R.drawable.ic_graphic_eq) },
                )
            }
            GroupHeading(stringResource(R.string.set_group_library))
            ListGroup {
                GroupItem(
                    stringResource(R.string.store_title), 0, 3,
                    support = stringResource(R.string.set_storage_value, fileSize(state.usage.videoBytes + state.usage.audioBytes)),
                    onClick = actions.onStorage, leading = { RowIcon(R.drawable.ic_hard_drive) },
                )
                GroupItem(
                    stringResource(R.string.set_export), 1, 3,
                    support = stringResource(R.string.set_export_body), onClick = { ask = Asked.EXPORT }, leading = { RowIcon(R.drawable.ic_upload_file) },
                )
                GroupItem(
                    stringResource(R.string.set_import), 2, 3,
                    support = stringResource(if (libraryFile.reading) R.string.import_reading else R.string.set_import_body),
                    onClick = { if (!libraryFile.reading) ask = Asked.IMPORT }, leading = { RowIcon(R.drawable.ic_file_open) },
                )
            }
            GroupHeading(stringResource(R.string.set_group_look))
            ListGroup {
                GroupItem(
                    stringResource(R.string.set_theme), 0, 1,
                    support = stringResource(themeLabel(settings.theme)), onClick = { sheet = SettingsSheet.THEME },
                    leading = { RowIcon(R.drawable.ic_dark_mode) },
                )
            }
            GroupHeading(stringResource(R.string.set_group_engine))
            ListGroup {
                EngineRow(state.engine, actions.onCheckNow, index = 0, count = 2)
                GroupSwitch(
                    stringResource(R.string.set_engine_auto), settings.engineAutoUpdate, actions.onAutoUpdate, 1, 2,
                    support = stringResource(R.string.set_engine_auto_body), leading = { RowIcon(R.drawable.ic_system_update_alt) },
                )
            }
            GroupHeading(stringResource(R.string.set_group_about))
            ListGroup {
                GroupItem(stringResource(R.string.set_howto), 0, 5, onClick = actions.onHowTo, leading = { RowIcon(R.drawable.ic_share) })
                GroupItem(stringResource(R.string.set_personal), 1, 5, support = stringResource(R.string.first_notice), leading = { RowIcon(R.drawable.ic_info) })
                GroupItem(stringResource(R.string.set_source), 2, 5, onClick = actions.onSource, leading = { RowIcon(R.drawable.ic_open_in_new) })
                GroupItem(stringResource(R.string.set_licences), 3, 5, onClick = actions.onLicences, leading = { RowIcon(R.drawable.ic_notes) })
                GroupItem(
                    stringResource(R.string.app_name), 4, 5,
                    support = stringResource(R.string.set_app_version, version), leading = { RowIcon(R.drawable.ic_info) },
                )
            }
            ListGroup(Modifier.padding(top = Spacing.betweenGroups, bottom = Spacing.listEnd)) {
                GroupItem(
                    stringResource(R.string.set_wipe), 0, 1, onClick = actions.onWipe, danger = true,
                    leading = { RowIcon(R.drawable.ic_delete, MaterialTheme.colorScheme.error) },
                )
            }
        }
    }

    if (state != null) {
        when (sheet) {
            SettingsSheet.QUALITY -> QualityPicker(
                state.settings,
                onPick = { platform, quality -> sheet = null; actions.onQuality(platform, quality) },
                onClose = { sheet = null },
            )
            SettingsSheet.LANGUAGE -> LanguagePicker(
                state.settings.transcriptLanguage, languages,
                onPick = { code -> sheet = null; actions.onLanguage(code) },
                onClose = { sheet = null },
            )
            SettingsSheet.GROQ -> GroqSheet(
                onReplace = { sheet = null; actions.onGroq() },
                onTurnOff = { sheet = null; askGroqOff = true },
                onClose = { sheet = null },
            )
            SettingsSheet.THEME -> ThemePicker(
                state.settings.theme,
                onPick = { choice -> sheet = null; actions.onTheme(choice) },
                onClose = { sheet = null },
            )
            null -> Unit
        }
    }
    if (askGroqOff) {
        ConfirmDialog(
            stringResource(R.string.dlg_groq_off_title), stringResource(R.string.dlg_groq_off_body), stringResource(R.string.dlg_groq_off_button),
            onConfirm = { askGroqOff = false; actions.onGroqOff() }, onCancel = { askGroqOff = false }, danger = true,
        )
    }
    when (ask) {
        Asked.EXPORT -> ConfirmDialog(
            stringResource(R.string.dlg_export_title), stringResource(R.string.dlg_export_body), stringResource(R.string.dlg_export_button),
            onConfirm = { ask = null; actions.onExport() }, onCancel = { ask = null },
        )
        Asked.IMPORT -> ConfirmDialog(
            stringResource(R.string.dlg_import_title), stringResource(R.string.dlg_import_body), stringResource(R.string.dlg_import_button),
            onConfirm = { ask = null; actions.onImport() }, onCancel = { ask = null },
        )
        null -> Unit
    }
    if (libraryFile.badFile) {
        val site = stringResource(R.string.app_name)
        ConfirmDialog(
            errorTitle(ErrorCode.BAD_LIBRARY_FILE, site), errorBody(ErrorCode.BAD_LIBRARY_FILE, site), stringResource(R.string.action_choose_another),
            onConfirm = { actions.onCloseBadFile(); actions.onImport() }, onCancel = actions.onCloseBadFile,
        )
    }
}

private enum class Asked { EXPORT, IMPORT }

/** The row of the engine. Its words say what the last check gave; "Check now" is there when it is useful. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EngineRow(engine: EngineUiState, onCheckNow: () -> Unit, index: Int, count: Int) {
    val context = LocalContext.current
    val (line, button, busy) = when {
        engine.check == EngineCheck.CHECKING -> Triple(stringResource(R.string.set_engine_checking), false, true)
        engine.check == EngineCheck.UPDATED -> Triple(stringResource(R.string.set_engine_updated, engine.version.orEmpty()), true, false)
        engine.check == EngineCheck.LATEST -> Triple(stringResource(R.string.set_engine_latest), true, false)
        engine.check == EngineCheck.FAILED -> Triple(stringResource(R.string.set_engine_failed), true, false)
        engine.cannotStart -> Triple(stringResource(R.string.err_engine_not_ready_title), true, false)
        engine.version == null -> Triple(stringResource(R.string.set_engine_checking), false, true)
        engine.checkedAt == null -> Triple(stringResource(R.string.set_engine_never), true, false)
        else -> Triple(
            stringResource(
                R.string.set_engine_checked,
                DateUtils.formatDateTime(context, engine.checkedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH),
            ),
            true,
            false,
        )
    }
    GroupItem(
        title = if (engine.version == null) stringResource(R.string.set_group_engine) else stringResource(R.string.set_app_version, engine.version),
        index = index,
        count = count,
        leading = { RowIcon(R.drawable.ic_download) },
        // Stands where the switches of the rows around it stand, and level with the middle of the words.
        trailing = if (busy) ({
            Box(Modifier.size(Sizes.switchWidth, Sizes.rowContent), Alignment.Center) {
                LoadingIndicator(Modifier.size(Sizes.busyIndicator), color = MaterialTheme.colorScheme.primary)
            }
        }) else null,
        below = {
            Text(
                line,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (button) SmallTonalButton(stringResource(R.string.action_check_now), onCheckNow, Modifier.padding(top = Spacing.small))
        },
    )
}

@Composable
private fun RowIcon(@DrawableRes icon: Int, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = tint)

/** The words of a theme choice. Same order as [ThemeChoice]. */
internal fun themeLabel(choice: ThemeChoice): Int = when (choice) {
    ThemeChoice.SYSTEM -> R.string.theme_system
    ThemeChoice.LIGHT -> R.string.theme_light
    ThemeChoice.DARK -> R.string.theme_dark
}
