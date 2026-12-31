package nl.jordy.iptv.ui.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import nl.jordy.iptv.data.settings.IdleClock
import nl.jordy.iptv.data.settings.IdleTestbeeldStore
import nl.jordy.iptv.ui.dream.DreamOverlay
import nl.jordy.iptv.ui.dream.DreamStills
import javax.inject.Inject

@HiltViewModel
class IdleTestbeeldViewModel @Inject constructor(
    store: IdleTestbeeldStore,
    private val catalog: nl.jordy.iptv.data.sync.CatalogRefresh,
    private val dream: DreamStills,
) : ViewModel() {
    val minutes = store.minutes.stateIn(viewModelScope, SharingStarted.Eagerly, IdleTestbeeldStore.DEFAULT)

    /** Nobody is touching the remote: a good moment for the catalog. */
    fun quiet() = catalog.refreshIfStale()

    fun stills() = dream.load()
}

/**
 * Shows the screensaver (the testbeeld for a profile without any pictures yet) once the remote has been left alone for the household's minutes, wherever
 * [allowed] (never over the player: someone may be watching without touching anything). In its own
 * window, so whatever had focus underneath still has it afterwards, and so it
 * also covers a dialog left open.
 */
@Composable
fun IdleTestbeeldHost(allowed: Boolean, vm: IdleTestbeeldViewModel = hiltViewModel()) {
    val minutes by vm.minutes.collectAsStateWithLifecycle()
    var up by remember { mutableStateOf(false) }
    // Restarts when it goes away, so the next quiet stretch counts again.
    LaunchedEffect(allowed, minutes, up) {
        if (up || !allowed || minutes == 0) return@LaunchedEffect
        while (true) {
            val left = minutes * 60_000L - IdleClock.idleMs()
            if (left <= 0) {
                vm.quiet()
                up = true
                return@LaunchedEffect
            }
            delay(left.coerceAtMost(5_000))
        }
    }
    if (up) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
        ) {
            var nothing by remember { mutableStateOf(false) }
            val stills = remember { vm.stills() }
            val done = {
                IdleClock.touch()
                up = false
            }
            if (nothing) TestbeeldOverlay(idle = true, onDone = done) else DreamOverlay(stills, onNothing = { nothing = true }, onDone = done)
        }
    }
}
