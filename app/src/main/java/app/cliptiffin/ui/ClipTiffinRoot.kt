package app.cliptiffin.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.net.toUri
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import app.cliptiffin.AppContainer
import app.cliptiffin.BuildConfig
import app.cliptiffin.Opening
import app.cliptiffin.R
import app.cliptiffin.core.JobState
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.Ready
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.startSafely
import app.cliptiffin.ui.clip.ClipActions
import app.cliptiffin.ui.clip.ClipScreen
import app.cliptiffin.ui.clip.fileSize
import app.cliptiffin.ui.settings.DeleteEverythingDialog
import app.cliptiffin.ui.settings.LicenceScreen
import app.cliptiffin.ui.settings.LicencesScreen
import app.cliptiffin.ui.settings.LicencesViewModel
import app.cliptiffin.ui.settings.SettingsActions
import app.cliptiffin.ui.settings.WipeUiState
import app.cliptiffin.ui.storage.CleanupQuestionDialog
import app.cliptiffin.ui.storage.StorageActions
import app.cliptiffin.ui.storage.StorageScreen
import app.cliptiffin.ui.storage.StorageViewModel
import app.cliptiffin.transcript.TranscriptLanguages
import androidx.compose.ui.platform.LocalConfiguration
import app.cliptiffin.ui.clip.ClipUiState
import app.cliptiffin.ui.clip.ClipViewModel
import app.cliptiffin.ui.clip.DeleteDialog
import app.cliptiffin.ui.clip.pictureTap
import app.cliptiffin.ui.clip.QualitySheet
import app.cliptiffin.ui.clip.RenameSheet
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.playable
import app.cliptiffin.ui.components.UndoHost
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.downloads.DownloadsActions
import app.cliptiffin.ui.downloads.DownloadsScreen
import app.cliptiffin.ui.downloads.DownloadsViewModel
import app.cliptiffin.ui.downloads.askForNotifications
import app.cliptiffin.ui.firstrun.FirstRunScreen
import app.cliptiffin.ui.library.LibraryActions
import app.cliptiffin.ui.library.LibraryScreen
import app.cliptiffin.ui.library.LibraryUiState
import app.cliptiffin.ui.library.LibraryViewModel
import app.cliptiffin.ui.library.SelectionActions
import app.cliptiffin.ui.library.SelectionBar
import app.cliptiffin.ui.library.ShowAndSortSheet
import app.cliptiffin.ui.library.rememberNow
import app.cliptiffin.ui.nav.AppNav
import app.cliptiffin.ui.nav.AppNavState
import app.cliptiffin.ui.nav.Route
import app.cliptiffin.ui.nav.Sheet
import app.cliptiffin.ui.nav.Tab
import app.cliptiffin.ui.nav.rememberAppNavState
import app.cliptiffin.ui.save.AddLinkSheet
import app.cliptiffin.ui.save.pastedText
import app.cliptiffin.ui.save.SaveActions
import app.cliptiffin.ui.save.SaveViewModel
import app.cliptiffin.ui.settings.SettingsScreen
import app.cliptiffin.ui.settings.SettingsViewModel
import app.cliptiffin.ui.shareout.ShareActions
import app.cliptiffin.ui.shareout.ShareSheet
import app.cliptiffin.ui.shareout.ShareViewModel
import app.cliptiffin.ui.shareout.shareKindOf
import app.cliptiffin.ui.search.SearchScreen
import app.cliptiffin.ui.search.SearchViewModel
import app.cliptiffin.ui.transcript.AddTextSheet
import app.cliptiffin.ui.transcript.TranscriptActions
import app.cliptiffin.ui.transcript.TranscriptScreen
import app.cliptiffin.ui.transcript.TranscriptUiState
import app.cliptiffin.ui.transcript.TranscriptViewModel
import app.cliptiffin.ui.transcript.AddTextViewModel
import app.cliptiffin.ui.transcript.ServiceUiState
import app.cliptiffin.ui.transcript.ServiceViewModel
import app.cliptiffin.ui.transcript.TextHelpActions
import app.cliptiffin.ui.transcript.TextHelpSheet
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Puts the screens together: gives each its ViewModel, and does what needs an Activity (starting other apps, the
 * clipboard, the file picker). [toOpen] is what the save sheet or a notification asked for; [onOpened] forgets it.
 */
@Composable
fun ClipTiffinRoot(container: AppContainer, toOpen: Opening?, onOpened: () -> Unit) {
    val nav = rememberAppNavState()
    // Null until the settings are read: a few hundredths of a second with nothing but the background.
    val firstRunDone by remember { container.settingsRepository.settings.map { it.firstRunDone } }.collectAsStateWithLifecycle(null)
    // "Open" in the save sheet wants the clip now. The three steps can wait for the next start.
    var firstRunLater by rememberSaveable { mutableStateOf(false) }
    if (toOpen != null && toOpen != Opening.Downloads) firstRunLater = true
    val outside = rememberOutside(container)
    AppInFront(container)
    UndoHost(container.messages, nav.snackbars)

    LaunchedEffect(toOpen, firstRunDone) {
        if (toOpen == null || firstRunDone == null) return@LaunchedEffect
        // The start screen has to exist before anything can be pushed on it.
        nav.controller.currentBackStackEntryFlow.first()
        nav.openTab(if (toOpen == Opening.Downloads) Tab.DOWNLOADS else Tab.LIBRARY)
        nav.closeSheet()
        // The clip's page is always under the player and the share sheet, so the way back leads to it.
        when (toOpen) {
            Opening.Downloads -> Unit
            is Opening.Clip -> nav.open(Route.Clip(toOpen.clipId))
            is Opening.Play -> {
                container.queueNotifier.opened(toOpen.clipId)
                nav.open(Route.Clip(toOpen.clipId))
                outside.play(toOpen.clipId, toOpen.soundOnly)
            }
            is Opening.Read -> {
                container.queueNotifier.opened(toOpen.clipId)
                nav.open(Route.Clip(toOpen.clipId))
                if (Ready.TEXT) nav.open(Route.Transcript(toOpen.clipId))
            }
            is Opening.Share -> {
                container.queueNotifier.opened(toOpen.clipId)
                nav.open(Route.Clip(toOpen.clipId))
                nav.open(Sheet.Share(toOpen.clipId, shareKindOf(toOpen.type)))
            }
        }
        onOpened()
    }
    // "Share" in the message after a download: over the screen that is open.
    LaunchedEffect(container, nav) {
        container.shareNow.filterNotNull().collect { wish ->
            container.shareNow.value = null
            nav.open(Sheet.Share(wish.clipId, shareKindOf(wish.type)))
        }
    }

    when {
        firstRunDone == null -> Unit
        firstRunDone == false && !firstRunLater -> FirstRun(outside) { pasting ->
            container.appScope.launch { container.settingsRepository.update { it.copy(firstRunDone = true) } }
            if (pasting) nav.open(Sheet.AddLink)
        }
        else -> Screens(container, nav, outside)
    }
}

@Composable
private fun Screens(container: AppContainer, nav: AppNavState, outside: Outside) {
    // Kept by the Activity, so the tab, the bar under it and the filter sheet share one.
    val library = viewModel<LibraryViewModel>(factory = viewModelFactory { app, saved -> app.libraryViewModel(saved) })
    val state by library.state.collectAsStateWithLifecycle()
    val selected = (state as? LibraryUiState.Ready)?.selected.orEmpty()
    // What the list showed when a clip was tapped, for the first frame of its page.
    val tapped = remember { mutableMapOf<Long, ClipRow>() }
    val scope = rememberCoroutineScope()
    // One for the downloads tab and the clip page: "Check now" is off in both while it runs.
    val downloads = viewModel<DownloadsViewModel>(factory = viewModelFactory { app, _ -> app.downloadsViewModel() })

    NotificationAsk(container)
    AppNav(
        state = nav,
        tabContent = { tab, padding ->
            when (tab) {
                Tab.LIBRARY -> Library(container, library, state, nav, outside, padding) { tapped.clear(); tapped[it.id] = it; nav.open(Route.Clip(it.id)) }
                Tab.DOWNLOADS -> Downloads(container, downloads, nav, outside, padding)
                Tab.SETTINGS -> Settings(container, nav, padding)
            }
        },
        sheetContent = { sheet -> Sheets(container, nav, library, state, outside, sheet) },
        barInstead = if (selected.isEmpty() || nav.tab != Tab.LIBRARY) null else { {
            SelectionBar(
                one = selected.size == 1,
                actions = SelectionActions(
                    onGet = { type -> library.get(type, selected) { nav.openTab(Tab.DOWNLOADS) } },
                    onWatched = { library.setWatched(selected) },
                    onDelete = { library.delete(selected) },
                    onCopyLink = { scope.launch { library.clip(selected.first())?.let(outside::copyLink); library.stopSelecting() } },
                    onRename = { nav.open(Sheet.Rename(selected.first())); library.stopSelecting() },
                    onShare = { nav.open(Sheet.Share(selected.first())); library.stopSelecting() },
                ),
            )
        } },
    ) {
        screen<Route.Clip> { entry ->
            val id = entry.toRoute<Route.Clip>().clipId
            Clip(container, id, tapped[id], nav, outside, downloads)
        }
        screen<Route.FirstRun> { FirstRun(outside) { pasting -> nav.back(); if (pasting) nav.open(Sheet.AddLink) } }
        screen<Route.Transcript> { entry -> Transcript(container, entry.toRoute<Route.Transcript>(), nav, outside) }
        screen<Route.Storage> { Storage(container, nav) }
        screen<Route.Licences> { Licences(container, nav) }
        screen<Route.Licence> { entry -> Licence(container, entry.toRoute<Route.Licence>(), nav) }
        screen<Route.Search> {
            val model = viewModel<SearchViewModel>(factory = viewModelFactory { app, saved -> app.searchViewModel(saved) })
            val found by model.state.collectAsStateWithLifecycle()
            // A clip may have been deleted, or lost its text, while the screen was away.
            LifecycleStartEffect(model) {
                model.refresh()
                onStopOrDispose { }
            }
            SearchScreen(
                found,
                onType = model::type,
                onOpen = { hit -> nav.open(model.open(hit)) },
                onClearRecent = model::clearRecent,
                onBack = nav::back,
            )
        }
    }
}

/** S-10a: the licences of everything in the app. */
@Composable
private fun Licences(container: AppContainer, nav: AppNavState) {
    val model = viewModel<LicencesViewModel>(factory = viewModelFactory { app, _ -> app.licencesViewModel() })
    val parts by model.parts.collectAsStateWithLifecycle()
    LicencesScreen(parts, onOpen = { name -> nav.open(Route.Licence(name)) }, onBack = nav::back, modifier = Modifier.fillMaxSize())
}

/** S-10b: the licence of one part. Its text is read when the page opens, and shown once it is the one asked for. */
@Composable
private fun Licence(container: AppContainer, route: Route.Licence, nav: AppNavState) {
    val model = viewModel<LicencesViewModel>(factory = viewModelFactory { app, _ -> app.licencesViewModel() })
    LaunchedEffect(route.name) { model.open(route.name) }
    val parts by model.parts.collectAsStateWithLifecycle()
    val text by model.text.collectAsStateWithLifecycle()
    val part = parts?.firstOrNull { it.name == route.name }
    val context = LocalContext.current
    LicenceScreen(
        part = part,
        lines = text?.takeIf { it.first == route.name }?.second,
        onProject = { part?.let { context.startSafely(Intent(Intent.ACTION_VIEW, it.url.toUri())) } },
        onBack = nav::back,
        modifier = Modifier.fillMaxSize(),
    )
}

/** S-14: what the phone keeps, and how it is cleaned up. */
@Composable
private fun Storage(container: AppContainer, nav: AppNavState) {
    val model = viewModel<StorageViewModel>(factory = viewModelFactory { app, _ -> app.storageViewModel() })
    val state by model.state.collectAsStateWithLifecycle()
    val question by model.automatic.question.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val actions = remember(model, nav, context) {
        StorageActions(
            onBack = nav::back,
            onOpen = { clipId -> nav.open(Route.Clip(clipId)) },
            onRemove = { file -> model.remove(file) { bytes -> Formatter.formatShortFileSize(context, bytes) } },
            onProtect = model::protect,
            onRemoveWatched = { model.removeWatched { bytes -> Formatter.formatShortFileSize(context, bytes) } },
            onTryAgain = model::tryAgain,
            onAutomatic = { on -> if (on) model.automatic.turnOn() else model.automatic.turnOff() },
        )
    }
    StorageScreen(state, actions, Modifier.fillMaxSize())
    question?.let { CleanupQuestionDialog(it, model.automatic::answer) }
}

/** S-04: the text of a clip. Its picture does what the clip page's picture does; a tapped line opens YouTube at its second. */
@Composable
private fun Transcript(container: AppContainer, route: Route.Transcript, nav: AppNavState, outside: Outside) {
    val model = viewModel<TranscriptViewModel>(factory = viewModelFactory { app, saved -> app.transcriptViewModel(route.clipId, route.line, saved) })
    val state by model.state.collectAsStateWithLifecycle()
    val current by rememberUpdatedState(state)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = container.movedClips.current(route.clipId)
    // Deleted meanwhile: back to the list, as the clip page does.
    LaunchedEffect(model) {
        snapshotFlow { current }.first { it == TranscriptUiState.Gone }
        nav.openTab(Tab.LIBRARY)
    }
    val saveTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let { model.saveAs(it, false) } }
    val saveSrt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri -> uri?.let { model.saveAs(it, true) } }
    val actions = remember(model, nav, outside, container, scope, context) {
        TranscriptActions(
            onBack = nav::back,
            onLine = { line ->
                scope.launch {
                    val intent = model.openOutside(line.startMs)
                    if (intent == null || !context.startSafely(intent)) {
                        model.notOpened()
                        container.messages.show(Words.text(R.string.clip_no_app))
                    }
                }
            },
            onPicture = {
                (current as? TranscriptUiState.Ready)?.row?.let { row ->
                    pictureTap(row, { outside.play(container.movedClips.current(route.clipId), false) }, { outside.watch(container.movedClips.current(route.clipId)) })()
                }
            },
            onFind = model::find,
            onMove = model::move,
            onTimes = model::toggleTimes,
            onSave = { srt -> (if (srt) saveSrt else saveTxt).launch(model.suggestedName(srt)) },
            onReplace = { nav.open(Sheet.AddText(id)) },
            onRemove = model::remove,
            onCopy = {
                scope.launch {
                    model.copyAll()?.let { text ->
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
                        // From Android 13 the phone says it itself.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) container.messages.show(Words.text(R.string.snack_text_copied))
                    }
                }
            },
            onShare = { nav.open(Sheet.Share(id, ShareKind.TEXT)) },
            onGetText = { model.getAgain(); nav.back() },
        )
    }
    TranscriptScreen(state, actions, Modifier.fillMaxSize())
}

@Composable
private fun Library(
    container: AppContainer, model: LibraryViewModel, state: LibraryUiState, nav: AppNavState, outside: Outside, padding: PaddingValues, onOpen: (ClipRow) -> Unit,
) {
    val offline by model.offline.collectAsStateWithLifecycle()
    val question by model.question.collectAsStateWithLifecycle()
    val cleanup by model.automatic.question.collectAsStateWithLifecycle()
    val now = rememberNow(container.clock, (state as? LibraryUiState.Ready)?.rows?.firstOrNull()?.savedAt)
    val actions = remember(model, nav, outside) {
        LibraryActions(
            onTab = model::show,
            onFilter = model::show,
            onClearFilters = model::clearFilters,
            onFilterSheet = { nav.open(Sheet.Filter) },
            onSearch = { nav.open(Route.Search) },
            onAdd = { nav.open(Sheet.AddLink) },
            onRefresh = model::refresh,
            // A stored video or audio plays; otherwise the site opens. Also the Continue card and TalkBack.
            onWatch = { row -> if (Ready.WATCH_AND_SHARE && row.playable) outside.play(row.id, soundOnly = false) else outside.watch(row.id) },
            onOpen = onOpen,
            onSelect = model::toggle,
            onSelectAll = model::selectAll,
            onStopSelecting = model::stopSelecting,
            onStatus = { id, status -> model.setWatched(listOf(id), status) },
            onDelete = { id -> model.delete(listOf(id)) },
            onFinished = model::answerFinished,
            onOpenYouTube = if (outside.has(Platform.YOUTUBE)) ({ outside.openApp(Platform.YOUTUBE) }) else null,
            onShare = { id -> nav.open(Sheet.Share(id)) },
            onOffer = model::answerOffer,
        )
    }
    LibraryScreen(state, now, offline, actions, padding, percent = { id -> container.jobRunner.progress.value[id]?.percent })
    question?.let { DeleteDialog(it, fileSize(it.bytes), model::answerDelete) }
    cleanup?.let { CleanupQuestionDialog(it, model.automatic::answer) }
}

@Composable
private fun Clip(container: AppContainer, id: Long, known: ClipRow?, nav: AppNavState, outside: Outside, downloads: DownloadsViewModel) {
    val model = viewModel<ClipViewModel>(factory = viewModelFactory { app, _ -> app.clipViewModel(id) })
    val state by model.state.collectAsStateWithLifecycle()
    val question by model.question.collectAsStateWithLifecycle()
    val details by model.details.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val current by rememberUpdatedState(state)
    // Deleted here or by the end of an import: back to the list, but only once.
    LaunchedEffect(model) {
        snapshotFlow { current }.first { it == ClipUiState.Gone }
        nav.openTab(Tab.LIBRARY)
    }
    val actions = remember(model, nav, outside, downloads) {
        ClipActions(
            onBack = nav::back,
            onWatch = { outside.watch(container.movedClips.current(id)) },
            onStatus = model::setStatus,
            onFinished = model::answerFinished,
            onRename = { nav.open(Sheet.Rename(container.movedClips.current(id))) },
            onCopyLink = { (current as? ClipUiState.Ready)?.clip?.let(outside::copyLink) },
            onCheckAgain = model::tryDetailsAgain,
            onDelete = { model.delete(nav::back) },
            onGet = { type -> model.get(type) { nav.open(Sheet.Quality(container.movedClips.current(id))) } },
            onChooseQuality = { nav.open(Sheet.Quality(container.movedClips.current(id))) },
            onCancelJob = model::cancel,
            onMobileData = model::useMobileData,
            onTryJob = model::tryAgain,
            onCheckUpdate = downloads::checkNow,
            onCopyDetails = { jobId -> model.details.value[jobId]?.let(outside::copyDetails) },
            onProtect = model::protect,
            onRemove = { kind -> model.removeFile(kind) { bytes -> Formatter.formatShortFileSize(context, bytes) } },
            onPlay = { soundOnly -> outside.play(container.movedClips.current(id), soundOnly) },
            onShare = { first -> nav.open(Sheet.Share(container.movedClips.current(id), first)) },
            onRead = { nav.open(Route.Transcript(container.movedClips.current(id))) },
            onTextHelp = { nav.open(Sheet.TextHelp(container.movedClips.current(id))) },
            onAddText = { nav.open(Sheet.AddText(container.movedClips.current(id))) },
            onRemoveText = model::removeText,
            onFreeSpace = { nav.open(Route.Storage) },
        )
    }
    ClipScreen(
        state, known,
        // Read again when a job fails, so the wait for "Try again" counts from now.
        rememberNow(container.clock, (state as? ClipUiState.Ready)?.jobs?.values?.map { it.error?.retryAtMs }), actions,
        percent = { jobId -> model.progress.value[jobId]?.percent },
        hasDetails = { jobId -> details.containsKey(jobId) },
    )
    question?.let { asked -> DeleteDialog(asked, fileSize(asked.bytes)) { yes -> model.answerDelete(yes, nav::back) } }
}

@Composable
private fun Downloads(container: AppContainer, model: DownloadsViewModel, nav: AppNavState, outside: Outside, padding: PaddingValues) {
    val state by model.state.collectAsStateWithLifecycle()
    val checking by model.checking.collectAsStateWithLifecycle()
    val details by model.details.collectAsStateWithLifecycle()
    val mayNotify = rememberNotificationsAllowed()
    val context = LocalContext.current
    val actions = remember(model, nav, outside, context) {
        DownloadsActions(
            onOpen = { clipId -> nav.open(Route.Clip(clipId)) },
            onQuality = { clipId -> nav.open(Sheet.Quality(clipId)) },
            onCancel = model::cancel,
            onDismiss = model::dismiss,
            onMobileData = model::useMobileData,
            onTry = model::tryAgain,
            onCheckNow = model::checkNow,
            onCopyDetails = { jobId -> model.details.value[jobId]?.let(outside::copyDetails) },
            onNotificationSettings = {
                context.startSafely(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
            },
            onCloseHint = model::closeHint,
            onTextHelp = { clipId -> nav.open(Sheet.TextHelp(clipId)) },
            onAddText = { clipId -> nav.open(Sheet.AddText(clipId)) },
            onFreeSpace = { nav.open(Route.Storage) },
        )
    }
    DownloadsScreen(
        state, progress = { id -> container.jobRunner.progress.value[id]?.percent }, details = details, checking = checking,
        mayNotify = mayNotify, actions = actions, padding = padding,
    )
}

/** Android's own question about notifications, asked once: at the first download that is queued or running. */
@Composable
private fun NotificationAsk(container: AppContainer) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(container) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        container.jobRepository.observe().first { items -> items.any { it.state == JobState.QUEUED || it.state == JobState.RUNNING } }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        // The download starts whatever the answer is: nothing waits for the dialog.
        askForNotifications(container.settingsRepository, granted) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}

/** Notifications may show: switched on for the app, and allowed by Android from Android 13. Checked again on resume. */
@Composable
private fun rememberNotificationsAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
    LifecycleResumeEffect(context) {
        allowed = notificationsAllowed(context)
        onPauseOrDispose { }
    }
    return allowed
}

private fun notificationsAllowed(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

@Composable
private fun Settings(container: AppContainer, nav: AppNavState, padding: PaddingValues) {
    val model = viewModel<SettingsViewModel>(factory = viewModelFactory { app, _ -> app.settingsViewModel() })
    val state by model.state.collectAsStateWithLifecycle()
    val libraryFile by model.libraryFile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The engine is asked for its version only here: the first answer unpacks Python, so never at the start of the app.
    LifecycleResumeEffect(model) {
        model.askVersion()
        onPauseOrDispose { }
    }
    val locales = LocalConfiguration.current.locales
    val languages = remember(locales) { TranscriptLanguages.offered(List(locales.size()) { locales.get(it).language }, locales.get(0)) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(JSON)) { it?.let(model::export) }
    // Some file apps don't know what a .json file is. The content is checked, not the name.
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::import) }
    // "Delete everything" asks for the word first; the question is over once the work has begun.
    var askWipe by rememberSaveable { mutableStateOf(false) }
    val wipe by model.wipe.collectAsStateWithLifecycle()
    LaunchedEffect(wipe) { if (wipe == WipeUiState.Working) askWipe = false }
    val actions = remember(model, nav, context) {
        SettingsActions(
            onQuality = model::setQuality,
            onWifiOnly = model::setWifiOnly,
            onGallery = model::setShowInGallery,
            onLanguage = model::setLanguage,
            // The explanation starts again: that is right for a new code too.
            onGroq = { nav.open(Sheet.TextHelp(null)) },
            onGroqOff = model::turnOffGroq,
            onStorage = { nav.open(Route.Storage) },
            onExport = { export.launch(model.suggestedName()) },
            onImport = { import.launch(arrayOf(JSON, "text/*", "application/octet-stream")) },
            onCloseBadFile = model::closeBadFile,
            onTheme = model::setTheme,
            onCheckNow = model::checkNow,
            onAutoUpdate = model::setEngineAutoUpdate,
            onHowTo = { nav.open(Route.FirstRun) },
            onLicences = { nav.open(Route.Licences) },
            // The commit this build was made from, when there is one.
            onSource = {
                val address = if (BuildConfig.COMMIT.isEmpty()) SOURCE else "$SOURCE/tree/${BuildConfig.COMMIT}"
                context.startSafely(Intent(Intent.ACTION_VIEW, address.toUri()))
            },
            onWipe = { askWipe = true },
        )
    }
    SettingsScreen(
        padding = padding,
        version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        state = state,
        libraryFile = libraryFile,
        languages = languages,
        actions = actions,
    )
    DeleteEverythingDialog(
        asking = askWipe,
        wipe = wipe,
        onExport = { export.launch(model.suggestedName()) },
        onDelete = model::deleteEverything,
        onClose = { askWipe = false; model.closeWipe() },
    )
}

@Composable
private fun Sheets(container: AppContainer, nav: AppNavState, library: LibraryViewModel, state: LibraryUiState, outside: Outside, sheet: Sheet) {
    when (sheet) {
        Sheet.AddLink -> {
            // A ViewModel per sheet: the next link starts with an empty field.
            val owner = rememberViewModelStoreOwner()
            val model = viewModel<SaveViewModel>(owner, factory = viewModelFactory { app, saved -> app.saveViewModel(saved) })
            val saving by model.state.collectAsStateWithLifecycle()
            AddLinkSheet(
                saving,
                onSave = { model.save(it) },
                onEdit = model::again,
                actions = SaveActions(
                    onRename = model::rename,
                    onOpen = { nav.closeSheet(); nav.open(Route.Clip(it)) },
                    onWatchAgain = { nav.closeSheet(); outside.watch(it) },
                    onClose = nav::closeSheet,
                ),
            )
        }
        Sheet.Filter -> if (state is LibraryUiState.Ready) {
            ShowAndSortSheet(
                state.filter,
                amount = { choice -> produceState<Int?>(null, choice) { library.amount(choice).collect { value = it } }.value },
                onShow = library::show,
                onClose = nav::closeSheet,
            )
        }
        is Sheet.Rename -> {
            val clip by remember(sheet.clipId) { container.clipRepository.clip(sheet.clipId) }.collectAsStateWithLifecycle(null)
            clip?.let { found ->
                RenameSheet(found.row.title.orEmpty(), { name -> container.appScope.launch { container.clipRepository.rename(sheet.clipId, name) } }, nav::closeSheet)
            }
        }
        is Sheet.Quality -> {
            // A ViewModel of its own, for the clip the sheet was opened for. Its work goes on in the app's scope.
            val owner = rememberViewModelStoreOwner()
            val model = viewModel<ClipViewModel>(owner, factory = viewModelFactory { app, _ -> app.clipViewModel(container.movedClips.current(sheet.clipId)) })
            val state by model.state.collectAsStateWithLifecycle()
            (state as? ClipUiState.Ready)?.let { ready ->
                QualitySheet(
                    ready.clip.row.platform,
                    ready.clip.sizes,
                    ready.quality,
                    onGet = { quality, remember -> nav.closeSheet(); model.getVideo(quality, remember) },
                    onClose = nav::closeSheet,
                )
            }
        }
        is Sheet.Share -> {
            val owner = rememberViewModelStoreOwner()
            val model = viewModel<ShareViewModel>(owner, factory = viewModelFactory { app, _ -> app.shareViewModel(sheet.clipId, sheet.first) })
            val sharing by model.state.collectAsStateWithLifecycle()
            val context = LocalContext.current
            sharing?.let { now ->
                ShareSheet(
                    now,
                    ShareActions(
                        onKind = model::choose,
                        onSend = { target -> model.send(target, context::startSafely, nav::closeSheet) },
                        onCopy = { outside.copyLink(now.clip); nav.closeSheet() },
                        onGet = { nav.closeSheet(); model.getThenShare() },
                    ),
                    container.shareOut::icon,
                    onClose = nav::closeSheet,
                )
            }
        }
        is Sheet.TextHelp -> TextHelp(container, nav, sheet.clipId)
        is Sheet.AddText -> AddText(container, nav, sheet.clipId)
    }
}

/** S-12, steps A and B. Opened from a clip ([clipId]) or from Settings (null). It closes once the text is asked for. */
@Composable
private fun TextHelp(container: AppContainer, nav: AppNavState, clipId: Long?) {
    val owner = rememberViewModelStoreOwner()
    val model = viewModel<ServiceViewModel>(owner, factory = viewModelFactory { app, saved -> app.serviceViewModel(clipId, saved) })
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val focused = LocalWindowInfo.current.isWindowFocused
    // Whether there is a text on the clipboard, read from its description only: the text itself is read by Paste alone.
    LifecycleResumeEffect(Unit) {
        model.clipboard(clipboard.primaryClipDescription?.hasMimeType("text/*") == true)
        onPauseOrDispose { }
    }
    LaunchedEffect(focused) {
        if (focused) model.clipboard(clipboard.primaryClipDescription?.hasMimeType("text/*") == true)
    }
    LaunchedEffect(state) { if (state == ServiceUiState.Done) nav.closeSheet() }
    state?.let { now ->
        TextHelpSheet(
            now,
            fromSettings = clipId == null,
            TextHelpActions(
                onSetUp = model::setUp,
                onPasteText = clipId?.let { id -> { nav.open(Sheet.AddText(id)) } },
                onOpenGroq = { model.opened(); context.startSafely(Intent(Intent.ACTION_VIEW, GROQ_KEYS.toUri())) },
                onTerms = { context.startSafely(Intent(Intent.ACTION_VIEW, GROQ_TERMS.toUri())) },
                onPasteCode = { pastedText(context)?.let(model::paste) },
                onAgree = model::agree,
                onClose = nav::closeSheet,
            ),
        )
    }
}

/** "Add text" in S-12, or over a clip's page. Its own model: the next text starts with an empty field. */
@Composable
private fun AddText(container: AppContainer, nav: AppNavState, clipId: Long) {
    val owner = rememberViewModelStoreOwner()
    val model = viewModel<AddTextViewModel>(owner, factory = viewModelFactory { app, _ -> app.addTextViewModel(clipId) })
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(container.dispatchers.io) { fileName(context, uri) }
            model.pick(uri, name, nav::closeSheet)
        }
    }
    AddTextSheet(
        field = model.field,
        state = state,
        onPaste = { pastedText(context, AddTextViewModel.MOST_TYPED + 1)?.let(model::paste) },
        onPick = { picker.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream")) },
        onSave = { model.save(nav::closeSheet) },
        onEdited = model::edited,
        onReplace = { model.answerReplace(it, nav::closeSheet) },
        onClose = nav::closeSheet,
    )
}

/** The name the other app gives its file, or null. Read off the main thread by the caller. */
private fun fileName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()

@Composable
private fun FirstRun(outside: Outside, onDone: (pasting: Boolean) -> Unit) {
    val installed = remember(outside) { Platform.entries.filter(outside::has) }
    FirstRunScreen(installed, { onDone(false); outside.openApp(it) }, { onDone(true) }, { onDone(false) })
}

/** What has to happen every time the app is looked at again. */
@Composable
private fun AppInFront(container: AppContainer) {
    LifecycleStartEffect(container) {
        container.finishedPrompt.appIsInFront()
        container.deletedClips.atStart(container.messages.undoMs)
        val work = container.appScope.launch {
            if (container.network.state.value != NetworkState.OFFLINE) container.clipRepository.retryDetails()
            // Also for clips that wait since their work was lost, for example after "Force stop".
            container.workDetails.schedule()
        }
        container.isInFront.value = true
        val queue = container.appScope.launch { container.downloadQueue.appInFront() }
        onStopOrDispose {
            container.isInFront.value = false
            work.cancel()
            queue.cancel()
        }
    }
}

/** Everything that leaves the app. */
private class Outside(private val context: Context, private val container: AppContainer) {

    fun has(site: Platform): Boolean = container.openOutside.app(site) != null

    fun openApp(site: Platform) {
        container.openOutside.app(site)?.let(context::startSafely)
    }

    /** Opens the clip on its site. When nothing can, says so and offers the link. */
    fun watch(clipId: Long) {
        // The app's scope: the marks for "Finished watching?" are written before the other app covers this one.
        container.appScope.launch(container.dispatchers.main) {
            val intent = container.finishedPrompt.open(clipId)
            if (intent != null && context.startSafely(intent)) return@launch
            container.finishedPrompt.notOpened(clipId)
            val clip = container.clipRepository.clip(clipId).first() ?: return@launch
            container.messages.show(listOf(Words.text(R.string.clip_no_app)), R.string.action_copy_link) { copyLink(clip) }
        }
    }

    /** Opens the stored file in the phone's player. */
    fun play(clipId: Long, soundOnly: Boolean) {
        container.appScope.launch(container.dispatchers.main) { container.playFile.play(clipId, soundOnly, context::startSafely) }
    }

    fun copyDetails(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
        container.messages.show(Words.text(R.string.snack_details_copied))
    }

    fun copyLink(clip: ClipView) {
        // The tidied address: without the marks the site's app adds to follow who shared it.
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, clip.canonicalUrl))
        // From Android 13 the phone says it itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) container.messages.show(Words.text(R.string.snack_link_copied))
    }
}

@Composable
private fun rememberOutside(container: AppContainer): Outside {
    val context = LocalContext.current
    return remember(context, container) { Outside(context, container) }
}

private const val JSON = "application/json"

/** The source of this app, public. */
private const val SOURCE = "https://github.com/s96Abrar/cliptiffin"

/** Groq's pages for the code and for the data terms. Both are opened only by a tap of the owner. */
private const val GROQ_KEYS = "https://console.groq.com/keys"
private const val GROQ_TERMS = "https://console.groq.com/docs/your-data"
