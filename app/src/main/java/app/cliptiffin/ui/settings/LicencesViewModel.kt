package app.cliptiffin.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.data.LicencePart
import app.cliptiffin.data.Licences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The licences page. [parts] is null until the list is read; [lines] is the text of the part [open] names, null until it is read. */
class LicencesViewModel(private val licences: Licences) : ViewModel() {
    private val listed = MutableStateFlow<List<LicencePart>?>(null)
    val parts: StateFlow<List<LicencePart>?> = listed.asStateFlow()

    private val opened = MutableStateFlow<Pair<String, List<String>>?>(null)
    val text: StateFlow<Pair<String, List<String>>?> = opened.asStateFlow()

    init {
        viewModelScope.launch { listed.value = licences.parts() }
    }

    /** Reads the licence of the part with this [name]. The screen shows [text] when its first value is that name. */
    fun open(name: String) {
        viewModelScope.launch {
            val part = licences.parts().firstOrNull { it.name == name } ?: return@launch
            opened.value = name to licences.lines(part)
        }
    }
}
