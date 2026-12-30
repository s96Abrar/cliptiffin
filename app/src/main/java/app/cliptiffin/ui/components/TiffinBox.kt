package app.cliptiffin.ui.components

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.errorShort
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class WaitingFor { TURN, WIFI, INTERNET }

/** One compartment: the stored [slot] and the facts around it that change its words. */
@Immutable
data class SlotUi(
    val slot: Slot,
    val platform: Platform,
    /** Video only: what a tap gets. Null until a quality was chosen for this site. */
    val quality: VideoQuality? = null,
    val waitingFor: WaitingFor = WaitingFor.TURN,
    val stage: JobStage? = null,
    /** A clock time, for errors that say when to try again. */
    val retryAt: String = "",
    /** Text only: the owner left the Groq set-up half way. */
    val finishSetup: Boolean = false,
    /** The site doesn't give this clip out. Video and audio only. */
    val unavailable: Boolean = false,
    /** A stored box says "Play" and opens the player. False until that exists: it says its size and its tap opens the menu. */
    val playable: Boolean = true,
)

private enum class Look { EMPTY, WAITING, WORKING, STORED, FAILED, SETUP, BLOCKED }

private val SlotUi.look: Look
    get() {
        val idle = slot.status == SlotStatus.EMPTY || slot.status == SlotStatus.FAILED
        return when {
            idle && unavailable && slot.type != JobType.TRANSCRIPT -> Look.BLOCKED
            idle && finishSetup && slot.type == JobType.TRANSCRIPT -> Look.SETUP
            slot.status == SlotStatus.FAILED && slot.error == ErrorCode.CANCELLED -> Look.EMPTY
            else -> when (slot.status) {
                SlotStatus.EMPTY -> Look.EMPTY
                SlotStatus.QUEUED -> Look.WAITING
                SlotStatus.WORKING -> Look.WORKING
                SlotStatus.STORED -> Look.STORED
                SlotStatus.FAILED -> Look.FAILED
            }
        }
    }

/**
 * Video, audio and text as three compartments of one box (design brief section 3.1).
 *
 * [progress] gives the percentage of a working slot, or null while it isn't known. It is read only while
 * drawing, so a download never recomposes the screen. [menu] is shown inside the compartment it belongs to,
 * so a dropdown opens in the right place.
 */
@Composable
fun TiffinBox(
    slots: List<SlotUi>,
    progress: (JobType) -> Int?,
    onTap: (JobType) -> Unit,
    onHold: (JobType) -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable (JobType) -> Unit = {},
) {
    val stacked = LargeText.stacks
    val sources = remember(slots.size) { List(slots.size) { MutableInteractionSource() } }
    val weights = remember(slots.size) { List(slots.size) { Animatable(1f) } }
    val pressSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    if (!LocalReducedMotion.current) {
        sources.forEachIndexed { index, source ->
            LaunchedEffect(source, pressSpec) {
                source.interactions.collectLatest {
                    if (it is PressInteraction) weights[index].animateTo(if (it is PressInteraction.Press) PRESSED_WEIGHT else 1f, pressSpec)
                }
            }
        }
    }
    val boxText = stringResource(R.string.a11y_box)
    Layout(
        content = {
            slots.forEachIndexed { index, slot ->
                Compartment(
                    ui = slot,
                    first = index == 0,
                    last = index == slots.lastIndex,
                    stacked = stacked,
                    progress = progress,
                    source = sources[index],
                    onTap = onTap,
                    onHold = onHold,
                    menu = menu,
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                contentDescription = boxText
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge)
            .padding(Sizes.tiffinTray),
    ) { measurables, constraints ->
        val gap = Sizes.tiffinGap.roundToPx()
        val width = constraints.maxWidth
        if (stacked) {
            val cells = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = Sizes.tiffinCellStacked.roundToPx())) }
            layout(width, cells.sumOf { it.height } + gap * (cells.size - 1).coerceAtLeast(0)) {
                var y = 0
                cells.forEach { it.placeRelative(0, y); y += it.height + gap }
            }
        } else {
            // The pressed weight is read here, in the layout phase. Nothing is composed again.
            val room = width - gap * (measurables.size - 1).coerceAtLeast(0)
            val restWidth = room / measurables.size.coerceAtLeast(1)
            val total = weights.sumOf { it.value.toDouble() }
            val height = measurables.maxOfOrNull { it.minIntrinsicHeight(restWidth) } ?: 0
            val tall = height.coerceAtLeast(Sizes.tiffinCell.roundToPx())
            var used = 0
            val cells = measurables.mapIndexed { index, cell ->
                val w = if (index == measurables.lastIndex) room - used else (room * weights[index].value / total).roundToInt()
                used += w
                cell.measure(Constraints.fixed(w, tall))
            }
            layout(width, tall) {
                var x = 0
                cells.forEach { it.placeRelative(x, 0); x += it.width + gap }
            }
        }
    }
}

private const val PRESSED_WEIGHT = 1.12f

/** What shows before the first percentage: enough to see that something started. */
private const val STARTING_FILL = 0.06f

/** Everything that moves in a compartment. Read only while drawing. */
@Stable
private class CompartmentMotion(look: Look, fill: Float) {
    val fill = Animatable(fill)

    /** 0 = as it was, 1 = solid yellow. */
    val stored = Animatable(if (look == Look.STORED) 1f else 0f)

    /** 0 = inner corners at rest, 1 = at their roundest. */
    val corners = Animatable(0f)
    val icon = Animatable(1f)

    /** The look that is on screen. It stays WORKING until the fill has reached the top. */
    var shown by mutableStateOf(look)
        private set

    suspend fun follow(look: Look, target: () -> Float, spatial: FiniteAnimationSpec<Float>, fast: FiniteAnimationSpec<Float>, reduced: Boolean) {
        val justStored = shown == Look.WORKING && look == Look.STORED
        corners.snapTo(0f)
        icon.snapTo(1f)
        when {
            look == Look.STORED && justStored && !reduced -> {
                fill.animateTo(1f, tween(Durations.STORED_COLOUR))
                shown = look
                coroutineScope {
                    launch { stored.animateTo(1f, tween(Durations.STORED_COLOUR)) }
                    launch { corners.animateTo(1f, fast); corners.animateTo(0f, fast) }
                    launch { icon.animateTo(STORED_ICON_SCALE, fast); icon.animateTo(1f, fast) }
                }
            }
            look == Look.STORED -> {
                shown = look
                stored.snapTo(1f)
            }
            look == Look.WORKING -> {
                shown = look
                stored.snapTo(0f)
                snapshotFlow(target).collectLatest { fill.animateTo(it, spatial) }
            }
            else -> {
                shown = look
                stored.snapTo(0f)
                fill.snapTo(0f)
            }
        }
    }
}

private const val STORED_ICON_SCALE = 1.15f

@Composable
private fun Compartment(
    ui: SlotUi,
    first: Boolean,
    last: Boolean,
    stacked: Boolean,
    progress: (JobType) -> Int?,
    source: MutableInteractionSource,
    onTap: (JobType) -> Unit,
    onHold: (JobType) -> Unit,
    menu: @Composable (JobType) -> Unit,
) {
    val type = ui.slot.type
    val look = ui.look
    val currentProgress by rememberUpdatedState(progress)
    val currentStage by rememberUpdatedState(ui.stage)
    val target = remember(type) {
        { if (currentStage == JobStage.FINISHING) 1f else currentProgress(type)?.let { it / 100f } ?: STARTING_FILL }
    }
    val motion = remember(type) { CompartmentMotion(look, if (look == Look.WORKING) Snapshot.withoutReadObservation(target) else 0f) }
    val reduced = LocalReducedMotion.current
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fast = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(motion, look, reduced) {
        if (motion.shown == Look.WORKING && look == Look.STORED) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        motion.follow(look, target, spatial, fast, reduced)
    }

    val shown = motion.shown
    val colors = MaterialTheme.colorScheme
    val clip = MaterialTheme.clipColors
    val showsPercent by remember(type) { derivedStateOf { currentStage == JobStage.DOWNLOADING && currentProgress(type) != null } }
    val percentShown = shown == Look.WORKING && showsPercent
    val content by animateColorAsState(if (shown == Look.STORED) clip.onStored else if (shown == Look.BLOCKED) colors.onSurfaceVariant else colors.onSurface, tween(if (reduced) 0 else Durations.STORED_COLOUR))
    val supportColor = when (shown) {
        Look.STORED -> clip.storedSupport
        Look.WORKING -> clip.workingSupport
        Look.FAILED -> colors.error
        else -> colors.onSurfaceVariant
    }
    val kind = kindName(type)
    val support = if (percentShown) kind else supportText(ui, shown)
    val blocked = look == Look.BLOCKED

    Box(
        Modifier
            .compartmentBackground(motion, first, last, stacked, clip.raised, clip.workingFill, clip.workingEdge, clip.stored)
            .then(if (shown == Look.FAILED) Modifier.border(Sizes.tiffinEdge, colors.error, Corners.connected(first, last, stacked)) else Modifier)
            .compartmentSemantics(ui, look, kind, target)
            .then(
                if (blocked) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = source,
                        indication = ripple(),
                        role = Role.Button,
                        onClickLabel = tapLabel(ui, look),
                        onLongClick = if (look == Look.STORED || (look == Look.EMPTY && type == JobType.VIDEO)) ({ onHold(type) }) else null,
                        onLongClickLabel = if (look == Look.STORED) stringResource(R.string.a11y_slot_menu) else stringResource(R.string.action_choose_quality),
                        onClick = { onTap(type) },
                    )
                },
            ),
    ) {
        val stateIcon = @Composable {
            Icon(
                painterResource(stateIcon(shown)),
                contentDescription = null,
                modifier = Modifier
                    .size(Sizes.iconMedium)
                    .graphicsLayer { scaleX = motion.icon.value; scaleY = motion.icon.value },
                tint = when (shown) {
                    Look.STORED -> clip.storedSupport
                    Look.WORKING -> colors.onSurface
                    Look.FAILED -> colors.error
                    else -> colors.onSurfaceVariant
                },
            )
        }
        val words = @Composable { modifier: Modifier ->
            Column(modifier) {
                if (percentShown) {
                    val percent = rememberPercentText()
                    LiveText(
                        text = { percent(currentProgress(type) ?: 0) },
                        widest = percent(100),
                        style = MaterialTheme.typography.titleLarge,
                        color = content,
                    )
                } else {
                    Text(kind, color = content, style = MaterialTheme.typography.titleMedium)
                }
                Text(support, color = supportColor, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (stacked) {
            Row(
                Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(horizontal = 16.dp, vertical = 12.dp).clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(kindIcon(type)), null, Modifier.size(Sizes.icon), tint = content)
                Spacer(Modifier.width(16.dp))
                words(Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                stateIcon()
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(start = 14.dp, top = 14.dp, end = 12.dp, bottom = 12.dp).clearAndSetSemantics {},
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Icon(painterResource(kindIcon(type)), null, Modifier.size(Sizes.icon), tint = content)
                    stateIcon()
                }
                words(Modifier.padding(top = 8.dp))
            }
        }
        menu(type)
    }
}

@DrawableRes
private fun stateIcon(look: Look): Int = when (look) {
    Look.EMPTY -> R.drawable.ic_download
    Look.WAITING -> R.drawable.ic_schedule
    Look.WORKING -> R.drawable.ic_close
    Look.STORED -> R.drawable.ic_check_circle_filled
    Look.FAILED -> R.drawable.ic_error
    Look.SETUP -> R.drawable.ic_key
    Look.BLOCKED -> R.drawable.ic_block
}

@Composable
private fun getLabel(ui: SlotUi): String = when (ui.slot.type) {
    JobType.VIDEO -> when (ui.quality.takeIf { ui.platform == Platform.YOUTUBE }) {
        VideoQuality.BEST -> stringResource(R.string.slot_get_quality, stringResource(R.string.quality_short_1080))
        VideoQuality.P720 -> stringResource(R.string.slot_get_quality, stringResource(R.string.quality_720))
        VideoQuality.P480 -> stringResource(R.string.slot_get_quality, stringResource(R.string.quality_480))
        VideoQuality.DATA_SAVER -> stringResource(R.string.slot_get_quality, stringResource(R.string.quality_short_360))
        null -> stringResource(R.string.slot_get_video)
    }
    JobType.AUDIO -> stringResource(R.string.action_get_audio)
    JobType.TRANSCRIPT -> stringResource(R.string.action_get_text)
}

@Composable
private fun supportText(ui: SlotUi, look: Look): String {
    val type = ui.slot.type
    return when (look) {
        Look.EMPTY -> if (ui.slot.error == ErrorCode.CANCELLED) stringResource(R.string.err_cancelled_short) else getLabel(ui)
        Look.WAITING -> stringResource(
            when (ui.waitingFor) {
                WaitingFor.TURN -> R.string.slot_waiting
                WaitingFor.WIFI -> R.string.slot_waiting_wifi
                WaitingFor.INTERNET -> R.string.slot_waiting_internet
            },
        )
        Look.WORKING -> stringResource(
            when {
                ui.stage == JobStage.FINISHING -> R.string.slot_finishing
                ui.stage == JobStage.TRANSCRIBING -> R.string.slot_writing
                type == JobType.TRANSCRIPT -> R.string.slot_finding_text
                else -> R.string.slot_starting
            },
        )
        Look.STORED -> if (!ui.playable) {
            ui.slot.sizeBytes?.let { Formatter.formatShortFileSize(LocalContext.current, it) }.orEmpty()
        } else {
            stringResource(if (type == JobType.TRANSCRIPT) R.string.slot_read else R.string.slot_play)
        }
        Look.FAILED -> errorShort(ui.slot.error ?: ErrorCode.UNKNOWN, siteName(ui.platform), ui.retryAt)
        Look.SETUP -> stringResource(R.string.slot_finish_setup)
        Look.BLOCKED -> stringResource(R.string.slot_not_available)
    }
}

@Composable
private fun tapLabel(ui: SlotUi, look: Look): String? = when (look) {
    Look.EMPTY -> getLabel(ui)
    Look.WAITING, Look.WORKING -> stringResource(R.string.a11y_slot_menu)
    Look.STORED -> if (!ui.playable) stringResource(R.string.a11y_slot_menu) else stringResource(if (ui.slot.type == JobType.TRANSCRIPT) R.string.action_read else R.string.action_play)
    Look.SETUP -> stringResource(R.string.slot_finish_setup)
    Look.FAILED, Look.BLOCKED -> null
}

/** TalkBack hears the compartment as one thing, and progress only at 0, 25, 50, 75 and 100 percent. */
@Composable
private fun Modifier.compartmentSemantics(ui: SlotUi, look: Look, kind: String, target: () -> Float): Modifier {
    val step by remember(target) { derivedStateOf { val p = target(); if (p <= STARTING_FILL) 0 else (p * 4).toInt() * 25 } }
    val text = when (look) {
        Look.EMPTY, Look.SETUP -> stringResource(R.string.a11y_slot_empty, kind)
        Look.WAITING -> stringResource(R.string.a11y_slot_waiting, kind)
        Look.WORKING -> stringResource(R.string.a11y_working, kind, step)
        Look.STORED -> stringResource(R.string.a11y_stored, kind)
        Look.FAILED -> stringResource(R.string.a11y_failed, kind, errorShort(ui.slot.error ?: ErrorCode.UNKNOWN, siteName(ui.platform), ui.retryAt))
        Look.BLOCKED -> stringResource(R.string.a11y_slot_blocked, kind)
    }
    return semantics(mergeDescendants = true) {
        contentDescription = text
        liveRegion = LiveRegionMode.Polite
    }
}

/** Round corners, rising fill and border. The moving values are read only while drawing. */
private fun Modifier.compartmentBackground(
    motion: CompartmentMotion,
    first: Boolean,
    last: Boolean,
    stacked: Boolean,
    raised: Color,
    workingFill: Color,
    workingEdge: Color,
    stored: Color,
): Modifier = this
    .graphicsLayer {
        clip = true
        shape = Corners.connected(first, last, stacked, inner = lerp(Corners.groupInner, Corners.groupInnerPeak, motion.corners.value))
    }
    .drawBehind {
        drawRect(raised)
        val part = motion.fill.value.coerceIn(0f, 1f)
        if (part > 0f && motion.stored.value < 1f) {
            val edge = Sizes.tiffinEdge.toPx()
            if (stacked) {
                // Fills from the side a line of text starts on.
                val filled = size.width * part
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - filled else 0f
                drawRect(workingFill, Offset(left, 0f), Size(filled, size.height))
                val line = if (layoutDirection == LayoutDirection.Rtl) left else filled - edge
                // Before the first percentage the pale fill alone says "started": no line yet.
                if (part > STARTING_FILL && part < 1f) drawRect(workingEdge, Offset(line, 0f), Size(edge, size.height))
            } else {
                val top = size.height * (1f - part)
                drawRect(workingFill, Offset(0f, top), Size(size.width, size.height - top))
                if (part < 1f) drawRect(workingEdge, Offset(0f, top), Size(size.width, edge))
            }
        }
        val yellow = motion.stored.value
        if (yellow > 0f) drawRect(stored, alpha = yellow)
    }
