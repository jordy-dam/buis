package nl.jordy.iptv.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay
import nl.jordy.iptv.ui.components.IconButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.stateIn
import nl.jordy.iptv.data.repo.SearchRepository
import nl.jordy.iptv.data.repo.WaitRepository
import nl.jordy.iptv.ui.components.SecondaryButton
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.repo.SearchResults
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.FilmSeriesOrder
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.ChannelTile
import nl.jordy.iptv.ui.components.bestQuality
import nl.jordy.iptv.ui.components.PosterDetails
import nl.jordy.iptv.ui.components.PosterTexts
import nl.jordy.iptv.ui.components.PosterTile
import nl.jordy.iptv.ui.components.TvTextField
import nl.jordy.iptv.ui.components.lastInRow
import nl.jordy.iptv.ui.theme.Rows
import nl.jordy.iptv.ui.theme.TextSecondary
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(repo: SearchRepository, profiles: ProfileRepository, private val waitRepo: WaitRepository, private val texts: PosterTexts, private val series: FilmSeriesOrder) : ViewModel() {
    suspend fun movieDetails(id: Int) = texts.movie(id)
    suspend fun seriesDetails(id: Int) = texts.series(id)

    val query = MutableStateFlow("")

    /** The terms this profile waits for, to show "je hoort het" instead of the button again. */
    val waiting = waitRepo.waits.map { list -> list.filter { it.foundId == null }.map { it.term.lowercase() }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun wait(term: String) = viewModelScope.launch { waitRepo.add(term) }

    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val results = combine(query.debounce(300), profiles.prefs) { q, p -> q to p }
        .transformLatest { (q, p) ->
            if (q.isBlank()) { emit(null); return@transformLatest }
            val found = repo.search(q, p.preferredCountries, hideAdult = p.hideAdult)
            // At once with the release dates on the device, then again when missing ones have come in.
            emit(inOrder(found, fetch = false))
            emit(inOrder(found, fetch = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Film series in order of release. */
    private suspend fun inOrder(r: SearchResults, fetch: Boolean) = r.copy(
        movies = series.movies(r.movies, fetch),
        people = r.people.map { it.copy(movies = series.movies(it.movies, fetch)) },
        periodMovies = series.movies(r.periodMovies, fetch),
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    onPlay: (PlayerRoute) -> Unit,
    onOpenMovie: (Int) -> Unit,
    onOpenSeries: (Int) -> Unit,
    /** From Mijn smaak: a director, actor or period to search for straight away. */
    initialQuery: String? = null,
    vm: SearchViewModel = hiltViewModel(),
) {
    androidx.compose.runtime.LaunchedEffect(initialQuery) { if (initialQuery != null && vm.query.value.isBlank()) vm.query.value = initialQuery }
    val watched = nl.jordy.iptv.ui.components.LocalWatchedFilms.current
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val waiting by vm.waiting.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item { Text("Zoeken", style = MaterialTheme.typography.headlineMedium) }
        item {
            val field = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            val scope = rememberCoroutineScope()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                TvTextField(
                    "Zender, film, serie, acteur, regisseur of jaar",
                    query,
                    { vm.query.value = it },
                    Modifier.width(560.dp).focusRequester(field),
                    imeAction = ImeAction.Search,
                )
                // One OK: empty, and the keyboard open for the next search.
                if (query.isNotEmpty()) IconButton(Icons.Filled.Close, "Zoekveld leegmaken", {
                    // Focus first: the button goes with the text, and would take the focus with it.
                    field.requestFocus()
                    vm.query.value = ""
                    scope.launch {
                        // The field hides the keyboard when it gets focus; open it after that.
                        delay(100)
                        keyboard?.show()
                    }
                })
            }
        }
        val r: SearchResults? = results
        when {
            query.isBlank() -> item {
                Text("Typ een paar letters van een zender, film of serie. Of zoek een acteur of regisseur (\"Tom Hanks\", \"Nolan\"), een jaar (\"1994\") of een periode (\"jaren 90\").", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            }
            r == null -> Unit
            r.isEmpty -> item {
                // Not there yet (a film that comes out later): wait for it, a card says when it arrives.
                WaitLine("Niets gevonden voor \"$query\".", "Laat weten als hij er is", query, query.trim().lowercase() in waiting) { vm.wait(query) }
            }
            else -> {
                if (r.channels.isNotEmpty()) {
                    item { Text("Zenders", style = MaterialTheme.typography.titleLarge) }
                    items(r.channels.take(MAX_CHANNELS), key = { "live/${it.streamId}" }) { c ->
                        ChannelTile(
                            name = c.name,
                            logoUrl = c.logoUrl,
                            quality = bestQuality(c.badges.split(",")),
                            catchup = c.hasArchive,
                            onClick = { onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = c.categoryId)) },
                            onLongClick = {},
                            modifier = Modifier.width(720.dp),
                        )
                    }
                }
                if (r.movies.isNotEmpty()) item(key = "movies") {
                    PosterRow("Films", r.movies.map { Triple(it.streamId, it.name, it.posterUrl) }, onOpenMovie, vm::movieDetails) { i -> watched.has(r.movies[i]) }
                }
                r.people.forEach { p ->
                    item(key = "person/${p.name}") {
                        PosterRow(p.title, p.movies.map { Triple(it.streamId, it.name, it.posterUrl) }, onOpenMovie, vm::movieDetails) { i -> watched.has(p.movies[i]) }
                    }
                }
                r.period?.let { period ->
                    if (r.periodMovies.isNotEmpty()) item(key = "period/movies") {
                        PosterRow("Films uit ${period.label}", r.periodMovies.map { Triple(it.streamId, it.name, it.posterUrl) }, onOpenMovie, vm::movieDetails) { i -> watched.has(r.periodMovies[i]) }
                    }
                    if (r.periodSeries.isNotEmpty()) item(key = "period/series") {
                        PosterRow("Series uit ${period.label}", r.periodSeries.map { Triple(it.seriesId, it.name, it.coverUrl) }, onOpenSeries, vm::seriesDetails) { i -> watched.hasSeries(r.periodSeries[i].seriesId) }
                    }
                }
                if (r.series.isNotEmpty()) item(key = "series") {
                    PosterRow("Series", r.series.map { Triple(it.seriesId, it.name, it.coverUrl) }, onOpenSeries, vm::seriesDetails) { i -> watched.hasSeries(r.series[i].seriesId) }
                }
                // Found, but maybe the older one with the same name ("The Painter" from 2024 while 2027 is
                // coming): what's here now is remembered, only a film or series that arrives later counts.
                if (r.period == null) item(key = "wait") {
                    WaitLine("Niet de goede?", "Laat weten als er een nieuwe bij komt", query, query.trim().lowercase() in waiting) { vm.wait(query) }
                }
            }
        }
    }
}

@Composable
private fun WaitLine(intro: String, button: String, query: String, waiting: Boolean, onWait: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(intro, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        // The button stays (only its text changes), so focus isn't thrown back to the rail.
        SecondaryButton(if (waiting) "✓ Je hoort het als er iets nieuws bij komt" else button, { if (!waiting) onWait() })
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PosterRow(title: String, items: List<Triple<Int, String, String?>>, onOpen: (Int) -> Unit, details: suspend (Int) -> PosterDetails?, watched: (Int) -> Boolean = { false }) {
    val row = rememberLazyListState()
    var hasFocus by remember { mutableStateOf(false) }
    // The row holds on to its first tile; when an earlier part lands before it, go back to the start.
    LaunchedEffect(items.map { it.first }) { if (!hasFocus) row.scrollToItem(0) }
    Column(Modifier.onFocusChanged { hasFocus = it.hasFocus }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        LazyRow(
            state = row,
            contentPadding = Rows.tilePadding,
            horizontalArrangement = Arrangement.spacedBy(Rows.tileGap),
            modifier = Modifier.focusRestorer(),
        ) {
            itemsIndexed(items, key = { _, it -> it.first }) { i, (id, name, image) ->
                PosterTile(name, image, onClick = { onOpen(id) }, onLongClick = {}, modifier = Modifier.lastInRow(i == items.lastIndex), watched = watched(i), details = { details(id) })
            }
        }
    }
}

private const val MAX_CHANNELS = 8
