package app.cliptiffin.ui.storage

import app.cliptiffin.files.Cleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** `dlg_auto_*`: these files would go at once if older ones counted too. */
data class CleanupQuestion(val files: Int, val bytes: Long)

/** The switch "Remove files 7 days after watching", for S-14 and for the offer in the library. */
class CleanupSwitch(private val cleanup: Cleanup, private val appScope: CoroutineScope) {
    private val asking = MutableStateFlow<CleanupQuestion?>(null)
    val question: StateFlow<CleanupQuestion?> = asking.asStateFlow()

    /** Asks first when files already qualify; until the answer the rule stays off. */
    fun turnOn() {
        appScope.launch {
            val now = cleanup.alreadyQualify()
            if (now.isEmpty()) cleanup.switchOn(alsoOlder = false) else asking.value = CleanupQuestion(now.size, now.sumOf { it.sizeBytes })
        }
    }

    fun turnOff() {
        appScope.launch { cleanup.switchOff() }
    }

    /** True: "Remove them too". False: "Only from now on". Null: the dialog was closed, and nothing changes. */
    fun answer(alsoOlder: Boolean?) {
        if (asking.value == null) return
        asking.value = null
        if (alsoOlder != null) appScope.launch { cleanup.switchOn(alsoOlder) }
    }
}
