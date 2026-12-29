package app.cliptiffin.ui.library

import androidx.lifecycle.SavedStateHandle
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibrarySort
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.testing.ready
import app.cliptiffin.testing.rigTest
import app.cliptiffin.ui.components.Words
import app.cliptiffin.watch.WatchEvent
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryViewModelTest {

    @Test
    fun `TC-LIB-1 tabs, filters and sorts together`() = rigTest { rig ->
        val one = rig.clip(1)
        val two = rig.clip(2, Platform.FACEBOOK)
        val three = rig.clip(3)
        rig.clip(4, state = WatchState.WATCHED)
        rig.file(three)
        val model = rig.library()
        assertThat(model.ready { it.rows.isNotEmpty() }.rows.map { it.id }).containsExactly(one, two, three).inOrder()
        assertThat(model.ready().counts[LibraryTab.ALL]).isEqualTo(4)

        model.show(LibraryFilter(sort = LibrarySort.OLDEST))
        assertThat(model.ready { it.filter.sort == LibrarySort.OLDEST }.rows.map { it.id }).containsExactly(three, two, one).inOrder()
        model.show(LibraryFilter(platform = Platform.YOUTUBE, stored = setOf(JobType.VIDEO)))
        assertThat(model.ready { it.filter.platform != null }.rows.map { it.id }).containsExactly(three)
        assertThat(model.amount(LibraryFilter(LibraryTab.ALL, underThreeMinutes = true)).first()).isEqualTo(2)
        model.show(LibraryTab.ALL)
        assertThat(model.ready { it.filter.tab == LibraryTab.ALL }.filter.platform).isEqualTo(Platform.YOUTUBE)
        model.clearFilters()
        assertThat(model.ready { it.filter.platform == null }.rows).hasSize(4)
    }

    @Test
    fun `TC-LIB-2 mark watched and undo`() = rigTest { rig ->
        val ids = listOf(rig.clip(1), rig.clip(2), rig.clip(3))
        val model = rig.library()
        model.ready { it.rows.size == 3 }
        model.setWatched(listOf(ids[1]))
        model.ready { it.rows.size == 2 }
        val message = rig.messages.current.first { it != null }!!
        assertThat(message.words).containsExactly(Words.text(R.string.snack_marked_watched))
        rig.messages.tapped(message)
        assertThat(model.ready { it.rows.size == 3 }.rows.map { it.id }).isEqualTo(ids)
    }

    @Test
    fun `TC-LIB-3 one message for each kind of emptiness`() = rigTest { rig ->
        val model = rig.library()
        assertThat(model.ready().empty).isEqualTo(LibraryEmpty.FIRST_USE)
        rig.clip(1, state = WatchState.WATCHED)
        assertThat(model.ready { it.empty != LibraryEmpty.FIRST_USE }.empty).isEqualTo(LibraryEmpty.ALL_WATCHED)
        model.show(LibraryTab.WATCHING)
        assertThat(model.ready { it.filter.tab == LibraryTab.WATCHING }.empty).isEqualTo(LibraryEmpty.NO_WATCHING)
        model.show(LibraryFilter(LibraryTab.WATCHED, Platform.FACEBOOK))
        assertThat(model.ready { it.filter.platform != null }.empty).isEqualTo(LibraryEmpty.NO_MATCH)
        rig.clips.watch(listOf(1L), WatchEvent.SET_NOT_WATCHED)
        model.show(LibraryFilter(LibraryTab.WATCHED))
        assertThat(model.ready { it.rows.isEmpty() && it.filter.platform == null && it.empty != null }.empty).isEqualTo(LibraryEmpty.NO_WATCHED)
    }

    @Test
    fun `TC-LIB-4 filter, sort and selection survive process death`() = rigTest { rig ->
        val id = rig.clip(1)
        val kept = SavedStateHandle()
        val wanted = LibraryFilter(LibraryTab.ALL, Platform.YOUTUBE, emptySet(), nothingStored = true, underThreeMinutes = true, sort = LibrarySort.SHORTEST)
        rig.library(kept).apply { show(wanted); toggle(id) }
        val back = rig.library(kept).ready { it.selected.isNotEmpty() }
        assertThat(back.filter).isEqualTo(wanted)
        assertThat(back.selected).containsExactly(id)
        assertThat(readFilter("ALL SOMETHING_NEW")).isEqualTo(LibraryFilter(LibraryTab.ALL))
    }

    @Test
    fun `TC-WCH-6 the Continue row`() = rigTest { rig ->
        val opened = (1..7).map { rig.clip(it, state = WatchState.WATCHING, openedAt = rig.clock.now() - it) }
        val model = rig.library()
        assertThat(model.ready { it.continueRow.isNotEmpty() }.continueRow.map { it.id }).isEqualTo(opened.take(5))
        model.show(LibraryTab.ALL)
        assertThat(model.ready { it.filter.tab == LibraryTab.ALL }.continueRow).isEmpty()
    }

    @Test
    fun `TC-SEL-1 get video, get audio, Watched and Delete for five of eight`() = rigTest { rig ->
        val ids = (1..8).map { rig.clip(it) }
        rig.file(ids[0])
        rig.file(ids[1])
        val five = ids.take(5)
        val model = rig.library()
        model.ready { it.rows.size == 8 }
        five.forEach(model::toggle)
        assertThat(model.ready { it.selected.size == 5 }.selected).containsExactlyElementsIn(five)

        var seen = 0
        model.get(JobType.VIDEO, five) { seen++ }
        var message = rig.messages.current.first { it != null }!!
        assertThat(message.words).containsExactly(Words.counted(R.plurals.snack_videos_added, 3), Words.counted(R.plurals.snack_already_here, 2)).inOrder()
        rig.messages.tapped(message)
        assertThat(seen).isEqualTo(1)
        assertThat(rig.db.jobs().observe().first().map { it.job.clipId }).containsExactlyElementsIn(ids.subList(2, 5))
        assertThat(model.ready { it.selected.isEmpty() }.selected).isEmpty()

        model.get(JobType.AUDIO, five) {}
        assertThat(rig.messages.current.first { it != null }!!.words).containsExactly(Words.counted(R.plurals.snack_audio_added, 5))
        model.get(JobType.VIDEO, ids.take(2)) {}
        assertThat(rig.messages.current.first { it?.words?.size == 1 && it.action == null }!!.words).containsExactly(Words.text(R.string.snack_nothing_to_get))

        model.setWatched(five)
        model.ready { it.rows.size == 3 }
        message = rig.messages.current.first { it?.action == R.string.action_undo }!!
        assertThat(message.words).containsExactly(Words.counted(R.plurals.snack_n_watched, 5))
        rig.messages.tapped(message)
        model.ready { it.rows.size == 8 }

        five.forEach(model::toggle)
        model.ready { it.selected.size == 5 }
        model.delete(five)
        val question = model.question.first { it != null }!!
        assertThat(question).isEqualTo(DeleteQuestion(five, 2_000, anyProtected = false))
        model.answerDelete(true)
        model.ready { it.rows.size == 3 }
        message = rig.messages.current.first { it?.action == R.string.action_undo }!!
        assertThat(message.words).containsExactly(Words.counted(R.plurals.snack_n_deleted, 5))
        rig.messages.tapped(message)
        // Deleting ended the selection: what comes back with Undo isn't selected again.
        assertThat(model.ready { it.rows.size == 8 }.selected).isEmpty()
    }

    @Test
    fun `TC-SEL-2 only clips in the list can be selected`() = rigTest { rig ->
        val first = rig.clip(1)
        val second = rig.clip(2)
        val model = rig.library()
        model.ready { it.rows.size == 2 }
        model.selectAll()
        model.ready { it.selected.size == 2 }
        rig.clips.delete(listOf(second))
        assertThat(model.ready { it.rows.size == 1 }.selected).containsExactly(first)
        // Waits for each tab: right after a tap the state before it is still there, with one row too.
        model.show(LibraryTab.WATCHED)
        model.ready { it.filter.tab == LibraryTab.WATCHED }
        model.show(LibraryTab.NOT_WATCHED)
        assertThat(model.ready { it.filter.tab == LibraryTab.NOT_WATCHED && it.rows.size == 1 }.selected).isEmpty()
    }

    @Test
    fun `TC-DEL-5 only clips with files are asked about`() = rigTest { rig ->
        val plain = rig.clip(1)
        val stored = rig.clip(2)
        rig.file(stored, MediaKind.VIDEO, 700, protected = true)
        rig.file(stored, MediaKind.AUDIO, 300)
        val model = rig.library()
        model.ready { it.rows.size == 2 }
        model.delete(listOf(plain))
        model.ready { it.rows.size == 1 }
        assertThat(model.question.value).isNull()

        model.delete(listOf(stored))
        assertThat(model.question.first { it != null }).isEqualTo(DeleteQuestion(listOf(stored), 1_000, anyProtected = true))
        model.answerDelete(false)
        assertThat(model.ready().rows).hasSize(1)
        assertThat(model.question.value).isNull()
    }

    @Test
    fun `pulling down looks for missing details, not without a network`() = rigTest { rig ->
        val model = rig.library()
        model.refresh()
        model.ready { !it.refreshing }
        assertThat(rig.details.calls.get()).isEqualTo(1)
        rig.network.state.value = NetworkState.OFFLINE
        model.refresh()
        assertThat(rig.messages.current.value!!.words).containsExactly(Words.text(R.string.lib_refreshed_failed))
        assertThat(rig.details.calls.get()).isEqualTo(1)
    }
}
