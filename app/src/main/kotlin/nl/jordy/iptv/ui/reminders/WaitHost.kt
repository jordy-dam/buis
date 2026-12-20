package nl.jordy.iptv.ui.reminders

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.WaitEntity
import nl.jordy.iptv.data.repo.WaitRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.ui.components.CornerCard
import nl.jordy.iptv.ui.components.CornerFade
import nl.jordy.iptv.ui.components.IconButton
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.theme.SafeArea
import javax.inject.Inject

/** A card left alone goes after this long; it comes back the next time BUIS starts. */
private const val HIDE_AFTER_MS = 15_000L

@HiltViewModel
class WaitViewModel @Inject constructor(private val waits: WaitRepository) : ViewModel() {
    /** Put away without an answer this app run: comes back next start. */
    private val later = MutableStateFlow(emptySet<String>())

    /** The first wait of this profile whose film or series arrived. */
    val found = combine(waits.waits, later) { list, l -> list.firstOrNull { it.foundId != null && it.term !in l } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Seen and answered: the wait is over. */
    fun done(w: WaitEntity) = viewModelScope.launch { waits.remove(w.term) }

    fun later(w: WaitEntity) {
        later.value += w.term
    }
}

/**
 * "Laat weten als hij er is": the film or series someone waited for has arrived. Same corner card as a
 * reminder, but never over the player (it can wait until the film is over). OK opens its page.
 */
@Composable
fun WaitHost(active: Boolean, onOpen: (type: ContentType, id: Int) -> Unit, vm: WaitViewModel = hiltViewModel()) {
    val w = vm.found.collectAsStateWithLifecycle().value ?: return
    if (!active) return
    val open = remember { FocusRequester() }
    var touched by remember(w.term) { mutableIntStateOf(0) }
    LaunchedEffect(w.term, touched) {
        delay(HIDE_AFTER_MS)
        vm.later(w)
    }
    Dialog(onDismissRequest = { vm.later(w) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            CornerFade()
            val series = w.foundType == ContentType.SERIES.name
            CornerCard(
                label = if (series) "Nieuwe serie · waar je op wachtte" else "Nieuwe film · waar je op wachtte",
                title = w.foundTitle ?: w.term,
                subtitle = "Gezocht: \"${w.term}\"",
                modifier = Modifier.padding(SafeArea).ignoreHeldKey().onPreviewKeyEvent { touched++; false },
            ) {
                PrimaryButton("Bekijken", {
                    vm.done(w)
                    onOpen(if (series) ContentType.SERIES else ContentType.MOVIE, w.foundId ?: return@PrimaryButton)
                }, Modifier.focusRequester(open), large = true)
                IconButton(Icons.Filled.Close, "Weg ermee", { vm.done(w) }, large = true)
            }
        }
    }
    LaunchedEffect(w.term) { runCatching { open.requestFocus() } }
}
