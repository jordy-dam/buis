package nl.jordy.iptv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.home.BioscoopModus
import nl.jordy.iptv.data.home.BioscoopSettings
import nl.jordy.iptv.data.home.BioscoopStore
import nl.jordy.iptv.data.home.HomeAssistant
import nl.jordy.iptv.data.home.HomeAssistantLogin
import nl.jordy.iptv.data.home.HomeDevice
import nl.jordy.iptv.data.home.PickList
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.components.TvTextField
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.theme.SurfaceColor
import nl.jordy.iptv.ui.theme.TextSecondary
import javax.inject.Inject

@HiltViewModel
class BioscoopViewModel @Inject constructor(
    private val ha: HomeAssistant,
    private val store: BioscoopStore,
    private val modus: BioscoopModus,
) : ViewModel() {
    val login = ha.login.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, BioscoopSettings())

    private val _test = MutableStateFlow<String?>(null)
    /** What the last Test did, or that it is busy. */
    val test = _test.asStateFlow()

    /** Null when it connected and is saved; else what went wrong. */
    suspend fun save(login: HomeAssistantLogin): String? =
        runCatching { ha.save(login) }.exceptionOrNull()?.let { it.message ?: "Verbinden lukte niet." }
            // Connected: we're in BUIS, so the Kijkmodus starts now rather than at the next visit.
            ?: null.also { modus.start() }
    fun remove() = viewModelScope.launch { ha.clear() }

    /** The pick list for lights or speakers, straight from HA; an error says why it's empty. */
    suspend fun devices(list: PickList): Result<List<HomeDevice>> = runCatching { if (list == PickList.SPEAKERS) ha.speakers() else ha.lights() }

    fun toggleDevice(list: PickList, id: String) = viewModelScope.launch { store.toggle(list, id) }
    /** A whole room's lamps on or off with one OK. */
    fun setRoom(list: PickList, ids: Collection<String>, on: Boolean) = viewModelScope.launch { store.setMany(list, ids, on) }

    /** On: the room goes into the Kijkmodus now (we're in BUIS); off: everything back now. */
    fun toggleOn() = viewModelScope.launch {
        val on = !settings.value.on
        store.update { it.copy(on = on) }
        if (on) modus.start() else modus.end()
    }
    fun cycleStart() = viewModelScope.launch { store.update { it.copy(start = BioscoopSettings.next(BioscoopSettings.START_CHOICES, it.start)) } }
    fun cyclePause() = viewModelScope.launch { store.update { it.copy(pause = BioscoopSettings.next(BioscoopSettings.PAUSE_CHOICES, it.pause)) } }
    fun cycleNight() = viewModelScope.launch { store.update { it.copy(nightFrom = BioscoopSettings.next(BioscoopSettings.NIGHT_CHOICES, it.nightFrom)) } }
    fun cycleAmbientLevel() = viewModelScope.launch { store.update { it.copy(ambientLevel = BioscoopSettings.next(BioscoopSettings.AMBIENT_CHOICES, it.ambientLevel)) } }
    fun toggleMusic() = viewModelScope.launch { store.update { it.copy(music = !it.music) } }

    fun runTest() = viewModelScope.launch {
        if (_test.value == BUSY) return@launch
        _test.value = BUSY
        _test.value = runCatching { modus.test() }.getOrElse { it.message ?: "Testen lukte niet." }
    }

    companion object {
        const val BUSY = "Bezig met de lampen…"
    }
}

/** The left pane's line for Kijkmodus. */
fun bioscoopSummary(login: HomeAssistantLogin?, s: BioscoopSettings): String = when {
    login == null -> "Niet ingesteld"
    s.lights.isEmpty() && s.speakers.isEmpty() -> "Kies lampen"
    !s.on -> "Uit"
    s.nightFrom == BioscoopSettings.NIGHT_OFF -> "Aan"
    else -> "Aan · nachtrust vanaf %02d:00".format(s.nightFrom)
}

/**
 * Instellingen → Kijkmodus: the Home Assistant link, this tv's lamps and speakers, and what happens while
 * BUIS is on screen, at a pause and at night. [top] goes on the first row, as in every section.
 */
@Composable
fun BioscoopRows(top: Modifier, vm: BioscoopViewModel) {
    val login by vm.login.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    val test by vm.test.collectAsStateWithLifecycle()
    var editLogin by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<PickList?>(null) }

    SettingRow(
        "Home Assistant",
        "Lampen en muziek zolang BUIS in beeld is, voor deze tv. Er gaat niets naar HA over wat er speelt.",
        leading = Icons.Filled.Home,
        value = login?.url?.substringAfter("://") ?: "Niet ingesteld",
        onClick = { editLogin = true },
        modifier = top,
    )
    if (login != null) {
        SettingRow(
            "Lampen",
            "BUIS dimt alleen lampen die aan staan, en zet ze daarna terug zoals ze waren.",
            leading = Icons.Filled.Lightbulb,
            value = count(s.lights.size, "lamp", "lampen"),
            onClick = { pick = PickList.LIGHTS },
        )
        SettingRow("Speakers", leading = Icons.Filled.Speaker, value = count(s.speakers.size, "speaker", "speakers"), onClick = { pick = PickList.SPEAKERS })
        Header("Kijkmodus", "Zodra BUIS in beeld komt. Ga je naar Home, een andere app of zet je de tv uit, dan gaat alles terug.")
        SettingRow("Kijkmodus", leading = Icons.Filled.Movie, toggle = s.on, onClick = vm::toggleOn)
        if (s.on) {
            SettingRow("Lampen-stand", leading = Icons.Filled.PlayArrow, value = BioscoopSettings.startLabel(s.start), onClick = vm::cycleStart)
            SettingRow("Lampen bij pauze", leading = Icons.Filled.Pause, value = BioscoopSettings.pauseLabel(s.pause), onClick = vm::cyclePause)
            SettingRow(
                "Sfeerlicht",
                "Gaat aan, ook als hij uit stond, zoals een ledstrip achter de tv. Daarna weer zoals het was.",
                leading = Icons.Filled.Lightbulb,
                value = if (s.ambient.isEmpty()) "Geen" else count(s.ambient.size, "lamp", "lampen"),
                onClick = { pick = PickList.AMBIENT },
            )
            if (s.ambient.isNotEmpty()) SettingRow(
                "Sfeerlicht-stand",
                leading = Icons.Filled.Tune,
                value = "${s.ambientLevel} %",
                onClick = vm::cycleAmbientLevel,
            )
            SettingRow("Muziek pauzeren", "Speelt daarna weer verder.", leading = Icons.Filled.MusicNote, toggle = s.music, onClick = vm::toggleMusic)
            SettingRow(
                "Nachtrust",
                "Verlaat je BUIS 's avonds laat, dan blijft alles zo: de lampen gaan niet terug en de muziek gaat niet weer aan. Tot 06:00.",
                leading = Icons.Filled.Bedtime,
                value = BioscoopSettings.nightLabel(s.nightFrom),
                onClick = vm::cycleNight,
            )
        }
        Header("Proberen")
        SettingRow(
            "Testen",
            test ?: "Zet de lampen opnieuw volgens deze instellingen.",
            leading = Icons.Filled.Tune,
            onClick = vm::runTest,
        )
    }

    if (editLogin) HomeAssistantDialog(
        current = login,
        onSave = vm::save,
        onRemove = { vm.remove(); editLogin = false },
        onDismiss = { editLogin = false },
    )
    pick?.let { list ->
        DevicePickDialog(
            title = when (list) {
                PickList.LIGHTS -> "Lampen"
                PickList.AMBIENT -> "Sfeerlicht"
                PickList.SPEAKERS -> "Speakers"
            },
            load = { vm.devices(list) },
            selected = when (list) {
                PickList.LIGHTS -> s.lights
                PickList.AMBIENT -> s.ambient
                PickList.SPEAKERS -> s.speakers
            },
            onToggle = { vm.toggleDevice(list, it) },
            // Lamps go room first, then the room's lamps.
            onRoom = if (list == PickList.SPEAKERS) null else { ids, on -> vm.setRoom(list, ids, on) },
            onDismiss = { pick = null },
        )
    }
}

private fun count(n: Int, one: String, many: String) = when (n) {
    0 -> "Kies"
    1 -> "1 $one"
    else -> "$n $many"
}

/**
 * Home Assistant's address and a long-lived token (HA → your profile → Beveiliging → Langdurige
 * toegangstokens). Saving connects first, so a typo shows here. [onSave] returns what went wrong, or null.
 */
@Composable
private fun HomeAssistantDialog(
    current: HomeAssistantLogin?,
    onSave: suspend (HomeAssistantLogin) -> String?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var url by remember { mutableStateOf(current?.url ?: "http://homeassistant.local:8123") }
    var token by remember { mutableStateOf(current?.token.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val saveButton = remember { FocusRequester() }
    fun complete() = url.isNotBlank() && token.isNotBlank()
    fun save() {
        if (busy || !complete()) return
        busy = true
        error = null
        scope.launch {
            error = onSave(HomeAssistantLogin(url, token))
            busy = false
            if (error == null) onDismiss()
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.ignoreHeldKey().background(SurfaceColor, RoundedCornerShape(16.dp)).padding(32.dp).width(560.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Home Assistant", style = MaterialTheme.typography.headlineMedium)
            Text(
                "De token maak je in Home Assistant: je profiel, Beveiliging, Langdurige toegangstokens. " +
                    "Plakken gaat het makkelijkst met het toetsenbord van de Google TV-app op je telefoon.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            TvTextField("Adres", url, { url = it }, Modifier.focusRequester(first), keyboardType = KeyboardType.Uri)
            // Down from the token goes to Opslaan: the wide field sits closer to Annuleren's middle.
            TvTextField("Token", token, { token = it }, Modifier.focusProperties { down = saveButton }, password = true, imeAction = ImeAction.Done, onImeAction = ::save)
            Text(error ?: if (busy) "Verbinden…" else "", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryButton("Opslaan", ::save, Modifier.focusRequester(saveButton), enabled = !busy && complete())
                if (current != null) SecondaryButton("Verwijderen", onRemove)
                SecondaryButton("Annuleren", onDismiss)
            }
        }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}

/** Lamps without a room in HA end up here. */
private const val NO_ROOM = "Zonder kamer"

/**
 * Lights or speakers from Home Assistant; OK ticks one on or off. With [onRoom] (lights) it opens on the
 * rooms, each saying how many of its lamps are picked; OK on a room shows that room's lamps, with a row
 * that ticks them all. Back goes from a room to the rooms, and from the rooms out.
 */
@Composable
private fun DevicePickDialog(
    title: String,
    load: suspend () -> Result<List<HomeDevice>>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onRoom: ((Collection<String>, Boolean) -> Unit)?,
    onDismiss: () -> Unit,
) {
    var devices by remember { mutableStateOf<List<HomeDevice>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    /** The room whose lamps are shown; null = the list of rooms (or the flat list without [onRoom]). */
    var room by remember { mutableStateOf<String?>(null) }
    /** The room just left, to land back on it. */
    var cameFrom by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val back = remember { FocusRequester() }
    val done = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        load().onSuccess { devices = it }.onFailure { error = it.message ?: "Ophalen lukte niet."; devices = emptyList() }
    }
    val rooms = devices.orEmpty().groupBy { it.area.ifBlank { NO_ROOM } }
        .toList().sortedWith(compareBy({ it.first == NO_ROOM }, { it.first.lowercase() }))
    fun close() = if (room != null) { cameFrom = room; room = null } else onDismiss()
    Dialog(onDismissRequest = ::close) {
        Column(
            Modifier.background(SurfaceColor, RoundedCornerShape(16.dp)).padding(32.dp).width(480.dp).heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(room ?: title, style = MaterialTheme.typography.headlineMedium)
            when {
                devices == null -> Text("Ophalen uit Home Assistant…", color = TextSecondary)
                error != null -> Text(error!!, color = TextSecondary)
                devices!!.isEmpty() -> Text("Home Assistant heeft er geen.", color = TextSecondary)
            }
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val open = room
                when {
                    onRoom == null -> itemsIndexed(devices.orEmpty()) { i, d ->
                        DeviceRow(d.label, d.id in selected, { onToggle(d.id) }, if (i == 0) Modifier.focusRequester(first) else Modifier)
                    }
                    open == null -> itemsIndexed(rooms) { i, (name, lamps) ->
                        val picked = lamps.count { it.id in selected }
                        val focus = when {
                            name == cameFrom -> Modifier.focusRequester(back)
                            i == 0 && cameFrom == null -> Modifier.focusRequester(first)
                            else -> Modifier
                        }
                        ListItemSurface(
                            text = "$name · " + when (picked) {
                                0 -> lampCount(lamps.size)
                                lamps.size -> if (picked == 1) "gekozen" else "alle ${lamps.size}"
                                else -> "$picked van ${lamps.size}"
                            },
                            selected = picked > 0,
                            checked = picked > 0,
                            onClick = { cameFrom = null; room = name },
                            modifier = focus,
                        )
                    }
                    else -> {
                        val lamps = rooms.firstOrNull { it.first == open }?.second.orEmpty()
                        if (lamps.size > 1) item {
                            val all = lamps.all { it.id in selected }
                            DeviceRow("Alle ${lamps.size} lampen", all, { onRoom(lamps.map { it.id }, !all) }, Modifier.focusRequester(first))
                        }
                        itemsIndexed(lamps) { i, d ->
                            DeviceRow(d.name, d.id in selected, { onToggle(d.id) }, if (i == 0 && lamps.size == 1) Modifier.focusRequester(first) else Modifier)
                        }
                    }
                }
            }
            PrimaryButton(if (room != null) "Terug naar kamers" else "Klaar", ::close, modifier = Modifier.focusRequester(done))
        }
    }
    LaunchedEffect(devices, room) {
        val list = devices ?: return@LaunchedEffect
        // One frame first: the list's rows only exist once the LazyColumn laid them out.
        withFrameNanos { }
        runCatching {
            when {
                list.isEmpty() -> done.requestFocus()
                room == null && cameFrom != null -> back.requestFocus()
                else -> first.requestFocus()
            }
        }
    }
}

private fun lampCount(n: Int) = if (n == 1) "1 lamp" else "$n lampen"

@Composable
private fun DeviceRow(text: String, picked: Boolean, onClick: () -> Unit, modifier: Modifier) =
    ListItemSurface(text = text, selected = picked, checked = picked, onClick = onClick, modifier = modifier)
