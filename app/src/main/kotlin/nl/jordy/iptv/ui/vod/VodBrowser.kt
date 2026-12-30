package nl.jordy.iptv.ui.vod

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.jordy.iptv.data.repo.FilmFilters
import nl.jordy.iptv.data.repo.VodGroup
import nl.jordy.iptv.data.repo.VodRef
import nl.jordy.iptv.data.settings.FilteredCategories
import nl.jordy.iptv.ui.components.Chip
import nl.jordy.iptv.ui.components.GridGap
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.filterToggle
import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.SpotlightText
import nl.jordy.iptv.ui.components.rowsUnderText
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import nl.jordy.iptv.ui.theme.TextSecondary

/** Remembers which tile was opened, so Back from the detail screen lands on it again. */
class FocusMemory {
    private var pending: String? = null
    val waiting: Boolean get() = pending != null
    fun opened(key: String) { pending = key }
    /** True exactly once for the remembered tile. */
    fun consume(key: String): Boolean = (pending == key).also { if (it) pending = null }
    /** The viewer is somewhere else by now: a tile that shows up later must not take focus. */
    fun clear() { pending = null }
}

/** Focuses this tile when it is the one [memory] remembers. */
@Composable
fun Modifier.returnsFrom(memory: FocusMemory, key: String): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (memory.consume(key)) runCatching { focus.requestFocus() } }
    return focusRequester(focus)
}

val GridPosterWidth: Dp = 84.dp
/** Five big posters; seven fit too, but were too small from the couch (Jordy, 2026-12-29). */
private const val COLUMNS = 5

/**
 * Films and Series: every title once in one grid, with the filters in a row on top. Which service has
 * a title is a label on its poster and a choice in the "Dienst" list, not a place to go looking.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun <T : Any> VodBrowser(
    vm: VodViewModel<T>,
    /** "films", in the text of an empty grid. */
    noun: String,
    /** A title as the large text on top. */
    large: suspend (ref: VodRef, item: T) -> Spotlight,
    /** [item] is null for the moment it takes to read it */
    tile: @Composable (ref: VodRef, item: T?, label: String?, modifier: Modifier) -> Unit,
) {
    val refs by vm.refs.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val filtered by vm.filtered.collectAsStateWithLifecycle()
    var pickGroup by remember { mutableStateOf(false) }
    val chips = remember { FocusRequester() }
    var gridHasFocus by remember { mutableStateOf(false) }
    // Inside the grid, Back first returns to the filters; the shell handles the next Back.
    BackHandler(enabled = gridHasFocus) { chips.requestFocus() }

    // From the rail you land on the filters; back from a title on its poster, which this rule would overrule.
    val entry = if (vm.focusMemory.waiting) FocusRequester.Default else chips
    Column(Modifier.fillMaxSize().focusRestorer(entry).focusGroup()) {
        // Never an empty space on top: until a poster has focus it shows the first one of the list, as Home does.
        val spotlight = LocalSpotlight.current
        val first = refs?.firstOrNull()
        LaunchedEffect(filters, first?.id, refs == null) {
            val list = refs ?: return@LaunchedEffect
            when {
                // Back from a title: its poster takes focus in a moment and shows itself.
                gridHasFocus || vm.focusMemory.waiting -> Unit
                first == null -> spotlight.clear()
                else -> spotlight.show("${first.id}") { vm.load(list, 0)?.let { large(first, it) } ?: Spotlight("${first.id}", "") }
            }
        }
        SpotlightText(spotlight.current ?: Spotlight("list", noun.replaceFirstChar(Char::uppercase)).takeIf { refs?.isEmpty() == true })
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChips(vm, filters, groups.orEmpty(), genres, onPickGroup = { pickGroup = true }, Modifier.weight(1f).focusRequester(chips))
            refs?.let { Text(titleCount(it.size), style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp)) }
        }
        val shown = refs ?: return@Column
        if (shown.isEmpty()) {
            Text(
                if (filters.maxSecs > 0 || filters.genre != null) "Geen $noun die hier passen. BUIS haalt filmgegevens op de achtergrond op; stemming en lengte werken daarna beter."
                else "Geen $noun gevonden bij deze provider.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 16.dp),
            )
        }
        // Other filters start at the top; coming back from a title keeps the place.
        val state = rememberSaveable(filters, saver = LazyGridState.Saver) { LazyGridState() }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowsUnderText(16.dp)) { LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = state,
            modifier = Modifier.fillMaxSize().onFocusChanged { gridHasFocus = it.hasFocus }.focusRestorer(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(GridGap),
            verticalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            itemsIndexed(shown, key = { _, r -> r.id }) { index, ref ->
                val item by produceState(vm.cached(ref.id), ref.id) { if (value == null) value = vm.load(shown, index) }
                val versions = if (ref.versionIds.size > 1) "${ref.versionIds.size} versies" else null
                // With a service picked every poster would say the same.
                val label = if (filters.group == null) ref.service ?: versions else versions
                tile(ref, item, label, Modifier.returnsFrom(vm.focusMemory, "${ref.id}"))
            }
        } }
    }
    if (pickGroup) GroupDialog(groups.orEmpty(), filters.group, filtered, vm::toggleShowAll, onPick = { vm.pick(it); pickGroup = false }, onDismiss = { pickGroup = false })
}

/** "15.267 titels" */
internal fun titleCount(n: Int): String = if (n == 1) "1 titel" else String.format(java.util.Locale.forLanguageTag("nl-NL"), "%,d titels", n)

/** "Dienst: alle · Elke lengte · Alles · Top 100 · Licht · Drama …": one row, whatever is on is filled. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FilterChips(vm: VodViewModel<*>, filters: VodFilters, groups: List<VodGroup>, genres: List<String>, onPickGroup: () -> Unit, modifier: Modifier) {
    val all = remember { FocusRequester() }
    val group = groups.firstOrNull { it.id == filters.group }
    val picks = groups.filter { it.kind == VodGroup.Kind.PICK }
    LazyRow(
        modifier = modifier.focusRestorer(all),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "group") {
            val other = group?.takeIf { it.kind != VodGroup.Kind.PICK }
            Chip(other?.name ?: "Dienst: alle", other != null, onClick = onPickGroup)
        }
        if (vm.hasLength) item(key = "length") { Chip(FilmFilters.lengthLabel(filters.maxSecs), filters.maxSecs > 0, onClick = vm::nextLength) }
        item(key = "all") { Chip("Alles", filters == VodFilters(), Modifier.focusRequester(all), onClick = vm::clear) }
        items(picks, key = { it.id }) { p -> Chip(p.name, p == group) { vm.pick(if (p == group) null else p.id) } }
        items(genres, key = { "genre/$it" }) { g -> Chip(g, filters.genre == g) { vm.genre(if (filters.genre == g) null else g) } }
    }
}

/** The services and the provider's other lists. Focus starts on the one that's on. */
@Composable
private fun GroupDialog(groups: List<VodGroup>, selected: String?, filter: FilteredCategories?, onToggleFilter: () -> Unit, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val current = remember { FocusRequester() }
    val sections = groups.filter { it.kind != VodGroup.Kind.PICK }.groupBy { it.kind }
    val on = selected?.takeIf { id -> sections.values.any { list -> list.any { it.id == id } } }
    // Its row in the list below, headers included, so it is on screen to take the focus.
    val start = remember {
        var i = 0
        sections.values.forEach { list -> i++; list.forEach { i++; if (it.id == on) return@remember i } }
        0
    }
    Dialog(onDismissRequest = onDismiss) {
        LazyColumn(
            Modifier.popupPanel().padding(24.dp).width(420.dp).heightIn(max = 440.dp),
            state = rememberLazyListState(start),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "all") { ListItemSurface("Alle diensten", selected = on == null, onClick = { onPick(null) }, modifier = if (on == null) Modifier.focusRequester(current) else Modifier) }
            sections.forEach { (kind, list) ->
                item(key = "header/$kind") {
                    Text(kind.title.uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                }
                items(list, key = { it.id }) { g ->
                    ListItemSurface(g.name, selected = g.id == on, onClick = { onPick(g.id) }, modifier = if (g.id == on) Modifier.focusRequester(current) else Modifier)
                }
            }
            filterToggle(filter, onToggleFilter)
        }
    }
    LaunchedEffect(Unit) { runCatching { current.requestFocus() } }
}
