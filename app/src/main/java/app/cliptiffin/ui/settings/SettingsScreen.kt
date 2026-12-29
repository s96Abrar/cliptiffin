package app.cliptiffin.ui.settings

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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.ListGroup
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle

/** S-09. The library file, the steps for saving and the version; the other groups come in phase 9. */
@Composable
fun SettingsScreen(
    padding: PaddingValues,
    version: String,
    libraryFile: LibraryFileUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onCloseBadFile: () -> Unit,
    onHowTo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ask by rememberSaveable { mutableStateOf<Asked?>(null) }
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
        GroupHeading(stringResource(R.string.set_group_library))
        ListGroup {
            GroupItem(
                stringResource(R.string.set_export), 0, 2,
                support = stringResource(R.string.set_export_body), onClick = { ask = Asked.EXPORT }, leading = { RowIcon(R.drawable.ic_upload_file) },
            )
            GroupItem(
                stringResource(R.string.set_import), 1, 2,
                support = stringResource(if (libraryFile.reading) R.string.import_reading else R.string.set_import_body),
                onClick = { if (!libraryFile.reading) ask = Asked.IMPORT }, leading = { RowIcon(R.drawable.ic_file_open) },
            )
        }
        GroupHeading(stringResource(R.string.set_group_about))
        ListGroup(Modifier.padding(bottom = Spacing.listEnd)) {
            GroupItem(stringResource(R.string.set_howto), 0, 2, onClick = onHowTo, leading = { RowIcon(R.drawable.ic_share) })
            GroupItem(stringResource(R.string.app_name), 1, 2, support = stringResource(R.string.set_app_version, version), leading = { RowIcon(R.drawable.ic_info) })
        }
    }
    when (ask) {
        Asked.EXPORT -> ConfirmDialog(
            stringResource(R.string.dlg_export_title), stringResource(R.string.dlg_export_body), stringResource(R.string.dlg_export_button),
            onConfirm = { ask = null; onExport() }, onCancel = { ask = null },
        )
        Asked.IMPORT -> ConfirmDialog(
            stringResource(R.string.dlg_import_title), stringResource(R.string.dlg_import_body), stringResource(R.string.dlg_import_button),
            onConfirm = { ask = null; onImport() }, onCancel = { ask = null },
        )
        null -> Unit
    }
    if (libraryFile.badFile) {
        val site = stringResource(R.string.app_name)
        ConfirmDialog(
            errorTitle(ErrorCode.BAD_LIBRARY_FILE, site), errorBody(ErrorCode.BAD_LIBRARY_FILE, site), stringResource(R.string.action_choose_another),
            onConfirm = { onCloseBadFile(); onImport() }, onCancel = onCloseBadFile,
        )
    }
}

private enum class Asked { EXPORT, IMPORT }

@Composable
private fun RowIcon(icon: Int) = Icon(painterResource(icon), null, Modifier.size(Sizes.icon))
