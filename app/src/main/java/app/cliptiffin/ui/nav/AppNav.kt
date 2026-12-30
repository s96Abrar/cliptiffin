package app.cliptiffin.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemColors
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.cliptiffin.ui.components.ClipSnackbarHost
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.strong
import kotlinx.serialization.json.Json

/** Where the owner is: the pushed screens, the tab and the open sheet. All three survive process death. */
@Stable
class AppNavState internal constructor(val controller: NavHostController, tab: MutableState<Tab>, sheet: MutableState<Sheet?>) {
    var tab by tab
        private set
    var sheet by sheet
        private set
    val snackbars = SnackbarHostState()

    fun open(route: Route) = controller.navigate(route) { launchSingleTop = true }

    fun back() {
        controller.popBackStack()
    }

    /** Also from a notification, wherever the owner was. */
    fun openTab(tab: Tab) {
        this.tab = tab
        // Before the first frame there is nothing to go back from, and asking would throw.
        if (controller.currentBackStackEntry != null) controller.popBackStack(Route.Home, inclusive = false)
    }

    fun open(sheet: Sheet) {
        this.sheet = sheet
    }

    fun closeSheet() {
        sheet = null
    }
}

private val SheetSaver = Saver<Sheet?, String>(
    save = { sheet -> sheet?.let { Json.encodeToString(Sheet.serializer(), it) } },
    restore = { Json.decodeFromString(Sheet.serializer(), it) },
)

@Composable
fun rememberAppNavState(controller: NavHostController = rememberNavController()): AppNavState {
    val tab = rememberSaveable { mutableStateOf(Tab.LIBRARY) }
    val sheet = rememberSaveable(stateSaver = SheetSaver) { mutableStateOf<Sheet?>(null) }
    return remember(controller, tab, sheet) { AppNavState(controller, tab, sheet) }
}

/**
 * The whole app. [tabContent] draws a tab; its padding is the room taken by the bars, for `contentPadding`, so
 * lists run behind them. [screens] adds the pushed screens. [sheetContent] draws the open sheet.
 * [barInstead] takes the place of the navigation bar while clips are selected.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNav(
    state: AppNavState,
    tabContent: @Composable (Tab, PaddingValues) -> Unit,
    sheetContent: @Composable (Sheet) -> Unit,
    modifier: Modifier = Modifier,
    barInstead: @Composable (() -> Unit)? = null,
    screens: ScreenBuilder.() -> Unit,
) {
    val bar by rememberUpdatedState(barInstead)
    val reduced = LocalReducedMotion.current
    // One screen is gone before the other comes, so they never lie over each other, wherever the owner holds the back
    // gesture. NavHost's own defaults are a slow 700 ms fade, and for the gesture a page that shrinks and stays solid.
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
        { if (reduced) EnterTransition.None else fadeIn(tween(Durations.FADE_IN, delayMillis = Durations.FADE_OUT)) }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
        { if (reduced) ExitTransition.None else fadeOut(tween(Durations.FADE_OUT)) }
    SharedTransitionLayout(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val shared = this
        NavHost(
            navController = state.controller,
            startDestination = Route.Home,
            enterTransition = enter,
            exitTransition = exit,
            popEnterTransition = enter,
            popExitTransition = exit,
            predictivePopEnterTransition = { enter() },
            predictivePopExitTransition = { exit() },
        ) {
            composable<Route.Home> { Shared(shared) { Home(state, bar, tabContent) } }
            ScreenBuilder(this, shared, state.snackbars).screens()
        }
    }
    // A sheet that takes another one's place starts afresh: kept, it would still be about the clip before (a second notification's Share).
    state.sheet?.let { key(it) { sheetContent(it) } }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AnimatedVisibilityScope.Shared(scope: SharedTransitionScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSharedScreens provides (scope to this), content = content)
}

/** Adds pushed screens that can share a clip's picture with the screen below them. */
@OptIn(ExperimentalSharedTransitionApi::class)
class ScreenBuilder internal constructor(@PublishedApi internal val graph: NavGraphBuilder, @PublishedApi internal val shared: SharedTransitionScope, @PublishedApi internal val snackbars: SnackbarHostState) {
    inline fun <reified T : Route> screen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
        graph.composable<T> { entry -> InShared(shared, snackbars) { content(entry) } }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@PublishedApi
@Composable
internal fun AnimatedVisibilityScope.InShared(scope: SharedTransitionScope, snackbars: SnackbarHostState, content: @Composable () -> Unit) = Shared(scope) {
    // A pushed screen has no Scaffold, but the same messages.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        content()
        ClipSnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)))
    }
}

/** A rail at the side of a wide window or a phone on its side, a bar at the bottom otherwise. */
@Composable
internal fun usesRail(): Boolean {
    val window = LocalWindowInfo.current.containerDpSize
    return window.height < Sizes.railBelowHeight || window.width >= Sizes.railFromWidth
}

@Composable
private fun Home(state: AppNavState, barInstead: @Composable (() -> Unit)?, tabContent: @Composable (Tab, PaddingValues) -> Unit) {
    // Back leaves the app from the library, and goes to the library from the other two.
    BackHandler(enabled = state.tab != Tab.LIBRARY) { state.openTab(Tab.LIBRARY) }
    val rail = usesRail()
    val behind = rememberBehindBar()
    Row(Modifier.fillMaxSize()) {
        if (rail) AppRail(state.tab, state::openTab)
        Scaffold(
            modifier = Modifier.weight(1f),
            bottomBar = {
                if (barInstead != null) FloatingBar(behind) { barInstead() } else if (!rail) FloatingBar(behind) { AppBar(state.tab, state::openTab) }
            },
            snackbarHost = { ClipSnackbarHost(state.snackbars) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (rail) WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End) else WindowInsets.safeDrawing,
        ) { padding -> Tabs(state.tab, Modifier.behindBar(behind)) { tabContent(it, padding) } }
    }
}

/** Keeps the scroll position and typed text of the tabs that aren't on screen. */
@Composable
private fun Tabs(tab: Tab, modifier: Modifier, content: @Composable (Tab) -> Unit) {
    val saved = rememberSaveableStateHolder()
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = tab,
        modifier = modifier,
        transitionSpec = {
            if (reduced) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(Durations.TAB)) togetherWith fadeOut(tween(Durations.TAB))
        },
        label = "tab",
    ) { shown ->
        saved.SaveableStateProvider(shown) {
            Box(Modifier.fillMaxSize()) {
                content(shown)
                // A list scrolls up behind the clock. Its words must not be read through it.
                Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
            }
        }
    }
}

/** See-through: [FloatingBar] gives it its colour, its shape and its place. */
@Composable
internal fun AppBar(tab: Tab, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) {
    ShortNavigationBar(modifier, containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface, windowInsets = WindowInsets(0)) {
        Tab.entries.forEach { item ->
            HoldToReadLabel(item) {
                ShortNavigationBarItem(
                    selected = item == tab,
                    onClick = { onTab(item) },
                    icon = { TabIcon(item, item == tab) },
                    label = { TabLabel(item, item == tab) },
                    // The tooltip box passes no width on, and the bar shares its width out evenly.
                    modifier = Modifier.fillMaxWidth(),
                    colors = ShortNavigationBarItemDefaults.colors().quiet(),
                )
            }
        }
    }
}

@Composable
internal fun AppRail(tab: Tab, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    NavigationRail(
        modifier,
        containerColor = MaterialTheme.clipColors.raised,
        contentColor = colors.onSurface,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        Tab.entries.forEach { item ->
            HoldToReadLabel(item) {
                NavigationRailItem(
                    selected = item == tab,
                    onClick = { onTab(item) },
                    icon = { TabIcon(item, item == tab) },
                    label = { TabLabel(item, item == tab) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = colors.onSurface,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = colors.secondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

@Composable
private fun NavigationItemColors.quiet(): NavigationItemColors {
    val colors = MaterialTheme.colorScheme
    return copy(
        selectedIconColor = colors.onSurface,
        selectedTextColorTopIconPosition = colors.onSurface,
        selectedTextColorStartIconPosition = colors.onSurface,
        selectedIndicatorColor = colors.secondaryContainer,
        // Not the quiet grey: over a dark picture that shines through, it would be hard to read.
        unselectedIconColor = colors.onSurface,
        unselectedTextColor = colors.onSurface,
    )
}

@Composable
private fun TabIcon(tab: Tab, selected: Boolean) {
    Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null, Modifier.size(Sizes.icon))
}

/** Stops growing at 130 %, so three labels always fit. [HoldToReadLabel] shows the full size. */
@Composable
private fun TabLabel(tab: Tab, selected: Boolean) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(LargeText.NAV_LABELS_STOP))) {
        val style = MaterialTheme.typography.labelSmall
        Text(stringResource(tab.label), style = if (selected) style.strong() else style, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HoldToReadLabel(tab: Tab, content: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale <= LargeText.NAV_LABELS_STOP) {
        content()
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(stringResource(tab.label), style = MaterialTheme.typography.titleMedium) } },
            state = rememberTooltipState(),
            content = content,
        )
    }
}
