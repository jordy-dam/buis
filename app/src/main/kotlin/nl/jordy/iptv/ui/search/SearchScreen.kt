package nl.jordy.iptv.ui.search

import java.time.LocalDate
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.focusGroup
import nl.jordy.iptv.ui.vod.returnsFrom
import nl.jordy.iptv.ui.vod.FocusMemory
import nl.jordy.iptv.ui.components.Chip
import nl.jordy.iptv.data.settings.SearchHistory
import nl.jordy.iptv.data.repo.TasteRepository
import nl.jordy.iptv.data.repo.SearchIdeas
import nl.jordy.iptv.data.repo.SearchIdea
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.runtime.withFrameNanos
import androidx.activity.compose.BackHandler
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import nl.jordy.iptv.ui.components.ChannelTexts
import nl.jordy.iptv.ui.components.ClearSpotlightOn
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.SpotlightText
import nl.jordy.iptv.ui.components.bleed
import nl.jordy.iptv.ui.components.bleedPadding
import nl.jordy.iptv.ui.components.spot
import nl.jordy.iptv.ui.components.PosterTexts
import nl.jordy.iptv.ui.components.PosterTile
import nl.jordy.iptv.ui.components.TvTextField
import nl.jordy.iptv.ui.components.lastInRow
import nl.jordy.iptv.ui.theme.Rows
import nl.jordy.iptv.ui.theme.TextSecondary
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(repo: SearchRepository, profiles: ProfileRepository, private val waitRepo: WaitRepository, private val texts: PosterTexts, private val channelTexts: ChannelTexts, private val series: FilmSeriesOrder, private val history: SearchHistory, ideasRepo: SearchIdeas, taste: TasteRepository) : ViewModel() {
    suspend fun spotlight(id: Int, series: Boolean, title: String, image: String?) = texts.byId(id, series, title, image)
    suspend fun spotlight(c: nl.jordy.iptv.data.db.LiveChannelEntity) = channelTexts.channel(c.streamId, c.name, c.logoUrl)

/** Before you pick anything, and with a year: the film of the day behind the screen, only its picture. */
    fun spotlight(i: SearchIdea? = null): Spotlight {
        val film = i?.film ?: ideas.value?.background(LocalDate.now().toEpochDay())
        return Spotlight(
            "idea/${i?.query}", i?.title ?: "Zoeken", i?.facts ?: "Zenders, films, series en mensen", text = i?.text.orEmpty(), ambientUrl = film?.posterUrl,
            more = film?.let { f -> { s -> texts.more(f.streamId)(s).copy(text = s.text) } },
        )
    }

    val query = MutableStateFlow("")

    /** Made once and kept while the app runs; other countries, another profile or a new thumb make them again. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val ideas = combine(profiles.currentId, profiles.prefs, taste.votes) { _, _, _ -> }.mapLatest { ideasRepo.load() }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val profile = profiles.currentId.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val recent = profiles.currentId.flatMapLatest { history.recent(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The card or chip the search came from; null for a typed one. Back goes there again. */
    var picked: String? = null
        private set
    val focusMemory = FocusMemory()

    fun type(text: String) { picked = null; query.value = text }
    fun pick(key: String, text: String) { picked = key; query.value = text }
    fun back() { picked?.let(focusMemory::opened); type("") }

    /** Something was opened from the results: a search worth keeping. The cards are there anyway. */
    fun found() {
        val id = profile.value ?: return
        if (picked?.startsWith("idea/") != true) viewModelScope.launch { history.add(id, query.value) }
    }
    fun forget(text: String) { profile.value?.let { viewModelScope.launch { history.remove(it, text) } } }

    /** The terms this profile waits for, to show "je hoort het" instead of the button again. */
    val waiting = waitRepo.waits.map { list -> list.filter { it.foundId == null }.map { it.term.lowercase() }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun wait(term: String) = viewModelScope.launch { waitRepo.add(term) }

    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val results = combine(query.debounce(300), profiles.prefs) { q, p -> q to p }
        .transformLatest { (q, p) ->
            if (q.isBlank()) { emit(null); return@transformLatest }
            // Titles and channels don't wait for the people, which take longer. Nothing yet isn't "niets gevonden".
            coroutineScope {
                val people = async { repo.people(q, p.preferredCountries, p.hideAdult) }
                val titles = repo.titles(q, p.preferredCountries, p.hideAdult)
                if (!titles.isEmpty) emit(inOrder(titles, fetch = false))
                titles.copy(people = people.await())
            }.let { found ->
                // At once with the release dates on the device, then again when missing ones have come in.
                emit(inOrder(found, fetch = false))
                emit(inOrder(found, fetch = true))
            }
        }
        // Never on the main thread: on a tv this takes seconds, and Android closes an app that doesn't answer its keys.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Film series in order of release. */
    private suspend fun inOrder(r: SearchResults, fetch: Boolean) = r.copy(
        movies = series.movies(r.movies, fetch),
        people = r.people.map { it.copy(movies = series.movies(it.movies, fetch)) },
        periodMovies = series.movies(r.periodMovies, fetch),
    )
}

/** Type, or press a suggestion: earlier searches, people and years, each with its results in one press. */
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

    val movie: suspend (Int, String, String?) -> Spotlight = { id, title, image -> vm.spotlight(id, false, title, image) }
    val show: suspend (Int, String, String?) -> Spotlight = { id, title, image -> vm.spotlight(id, true, title, image) }
    val recent by vm.recent.collectAsStateWithLifecycle()
    val ideas by vm.ideas.collectAsStateWithLifecycle()
    val field = remember { FocusRequester() }
    val firstResult = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var toResults by remember { mutableStateOf(false) }
    fun pick(key: String, text: String) {
        // Focus first: the card goes, and would take the focus with it.
        field.requestFocus()
        toResults = true
        vm.pick(key, text)
    }
    fun open(go: () -> Unit) { if (query != initialQuery) vm.found(); go() }
    // After a card straight on to what it found; after typing the focus stays in the field.
    LaunchedEffect(toResults, results) {
        if (!toResults || results == null) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        if (runCatching { firstResult.requestFocus() }.isFailure) focus.moveFocus(FocusDirection.Down)
        toResults = false
    }
    BackHandler(enabled = query.isNotEmpty() && vm.picked != null) { field.requestFocus(); toResults = false; vm.back() }
    ClearSpotlightOn(query)
    val spotlight = LocalSpotlight.current
    // Its own key once the ideas are there: under the same one the picture that comes with them would not load.
    fun showFront() = spotlight.show("search/${ideas != null}") { vm.spotlight() }
    // After the clearing above; a suggestion that takes focus comes later still, and wins.
    LaunchedEffect(query.isBlank(), ideas) { if (query.isBlank()) showFront() }
    // From the rail into the field; back from a title on its poster.
    Column(Modifier.focusRestorer(if (vm.focusMemory.waiting) FocusRequester.Default else field).focusGroup()) {
    SpotlightText(spotlight.current ?: Spotlight("search", "Zoeken", "Zenders, films, series en mensen"))
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            val keyboard = LocalSoftwareKeyboardController.current
            val scope = rememberCoroutineScope()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                TvTextField(
                    "Zender, film, serie, acteur, regisseur of jaar",
                    query,
                    vm::type,
                    Modifier.width(560.dp).focusRequester(field).onFocusChanged { if (it.hasFocus && query.isBlank()) showFront() },
                    imeAction = ImeAction.Search,
                )
                // One OK: empty, and the keyboard open for the next search.
                if (query.isNotEmpty()) IconButton(Icons.Filled.Close, "Zoekveld leegmaken", {
                    // Focus first: the button goes with the text, and would take the focus with it.
                    field.requestFocus()
                    vm.type("")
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
            query.isBlank() -> {
                if (recent.isNotEmpty()) item(key = "recent") {
                    IdeaGroup("Eerder gezocht", hint = "OK vasthouden: weghalen") {
                        recent.forEach { q ->
                            key(q) { Chip(q, false, Modifier.returnsFrom(vm.focusMemory, "recent/$q"), onLongClick = { field.requestFocus(); vm.forget(q) }, large = true) { pick("recent/$q", q) } }
                        }
                    }
                }
                listOf("Regisseurs en acteurs" to ideas?.people, "Jaren" to ideas?.periods).forEach { (title, list) ->
                    if (!list.isNullOrEmpty()) item(key = title) {
                        IdeaGroup(title) {
                            list.forEach { i ->
                                key(i.query) {
                                    Chip(
                                        i.title, false, large = true,
                                        modifier = Modifier.returnsFrom(vm.focusMemory, "idea/${i.query}").spot("idea/${i.query}", null, lit = false) { vm.spotlight(i) },
                                    ) { pick("idea/${i.query}", i.query) }
                                }
                            }
                        }
                    }
                }
            }
            r == null -> Unit
            r.isEmpty -> item {
                // Not there yet (a film that comes out later): wait for it, a card says when it arrives.
                WaitLine("Niets gevonden voor \"$query\".", "Laat weten als hij er is", query, query.trim().lowercase() in waiting) { vm.wait(query) }
            }
            else -> {
                // The first row there is takes the focus after a card.
                val top = when {
                    r.channels.isNotEmpty() -> "channels"
                    r.movies.isNotEmpty() -> "movies"
                    r.people.isNotEmpty() -> r.people.first().name
                    r.periodMovies.isNotEmpty() -> "period/movies"
                    r.periodSeries.isNotEmpty() -> "period/series"
                    else -> "series"
                }
                fun first(row: String) = firstResult.takeIf { row == top }
                if (r.channels.isNotEmpty()) {
                    item { Text("Zenders", style = MaterialTheme.typography.titleLarge) }
                    items(r.channels.take(MAX_CHANNELS), key = { "live/${it.streamId}" }) { c ->
                        ChannelTile(
                            name = c.name,
                            logoUrl = c.logoUrl,
                            quality = bestQuality(c.badges.split(",")),
                            catchup = c.hasArchive,
                            onClick = { vm.focusMemory.opened("live/${c.streamId}"); open { onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = c.categoryId)) } },
                            onLongClick = {},
                            modifier = Modifier.width(720.dp).returnsFrom(vm.focusMemory, "live/${c.streamId}").then(if (top == "channels" && c == r.channels.first()) Modifier.focusRequester(firstResult) else Modifier).spot("live/${c.streamId}", c.logoUrl, lit = false) { vm.spotlight(c) },
                        )
                    }
                }
                if (r.movies.isNotEmpty()) item(key = "movies") {
                    PosterRow("Films", vm.focusMemory, first("movies"), r.movies.map { Triple(it.streamId, it.name, it.posterUrl) }, { id -> open { onOpenMovie(id) } }, movie, films = true) { i -> watched.has(r.movies[i]) }
                }
                r.people.forEach { p ->
                    item(key = "person/${p.name}") {
                        PosterRow(p.title, vm.focusMemory, first(p.name), p.movies.map { Triple(it.streamId, it.name, it.posterUrl) }, { id -> open { onOpenMovie(id) } }, movie, films = true) { i -> watched.has(p.movies[i]) }
                    }
                }
                r.period?.let { period ->
                    if (r.periodMovies.isNotEmpty()) item(key = "period/movies") {
                        PosterRow("Films uit ${period.label}", vm.focusMemory, first("period/movies"), r.periodMovies.map { Triple(it.streamId, it.name, it.posterUrl) }, { id -> open { onOpenMovie(id) } }, movie, films = true) { i -> watched.has(r.periodMovies[i]) }
                    }
                    if (r.periodSeries.isNotEmpty()) item(key = "period/series") {
                        PosterRow("Series uit ${period.label}", vm.focusMemory, first("period/series"), r.periodSeries.map { Triple(it.seriesId, it.name, it.coverUrl) }, { id -> open { onOpenSeries(id) } }, show) { i -> watched.hasSeries(r.periodSeries[i].seriesId) }
                    }
                }
                if (r.series.isNotEmpty()) item(key = "series") {
                    PosterRow("Series", vm.focusMemory, first("series"), r.series.map { Triple(it.seriesId, it.name, it.coverUrl) }, { id -> open { onOpenSeries(id) } }, show) { i -> watched.hasSeries(r.series[i].seriesId) }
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
}

/** Searches to press, as many lines as they need; [hint] for what holding OK does. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeaGroup(title: String, hint: String? = null, content: @Composable () -> Unit) {
    var hasFocus by remember { mutableStateOf(false) }
    Column(Modifier.width(560.dp).onFocusChanged { hasFocus = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (hint != null && hasFocus) Text(hint, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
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
private fun PosterRow(title: String, memory: FocusMemory, first: FocusRequester?, items: List<Triple<Int, String, String?>>, onOpen: (Int) -> Unit, load: suspend (Int, String, String?) -> Spotlight, films: Boolean = false, watched: (Int) -> Boolean = { false }) {
    val row = rememberLazyListState()
    var hasFocus by remember { mutableStateOf(false) }
    // The row holds on to its first tile; when an earlier part lands before it, go back to the start.
    LaunchedEffect(items.map { it.first }) { if (!hasFocus) row.scrollToItem(0) }
    Column(Modifier.onFocusChanged { hasFocus = it.hasFocus }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        LazyRow(
            state = row,
            contentPadding = bleedPadding,
            horizontalArrangement = Arrangement.spacedBy(Rows.tileGap),
            modifier = Modifier.bleed().focusRestorer(),
        ) {
            itemsIndexed(items, key = { _, it -> it.first }) { i, (id, name, listed) ->
                val image = nl.jordy.iptv.ui.components.rememberPoster(id.takeIf { films }, listed)
                PosterTile(name, image, onClick = { memory.opened("$title/$id"); onOpen(id) }, onLongClick = {}, modifier = Modifier.lastInRow(i == items.lastIndex).returnsFrom(memory, "$title/$id").then(if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier).spot("$title/$id", image) { load(id, name, image) }, watched = watched(i))
            }
        }
    }
}

private const val MAX_CHANNELS = 8
