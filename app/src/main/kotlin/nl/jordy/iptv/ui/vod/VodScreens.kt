package nl.jordy.iptv.ui.vod

import nl.jordy.iptv.ui.components.PosterTexts
import nl.jordy.iptv.ui.components.GridPosterTile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import nl.jordy.iptv.data.repo.FilmFilters
import nl.jordy.iptv.data.repo.Genres
import nl.jordy.iptv.data.settings.CategoryGroups
import nl.jordy.iptv.data.settings.FilteredCategories
import nl.jordy.iptv.ui.components.GenreChips
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.MovieTile
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.filteredBy
import nl.jordy.iptv.data.xtream.ContentType
import javax.inject.Inject

private val pagingConfig = PagingConfig(pageSize = 40, prefetchDistance = 20, enablePlaceholders = false)

/** Category list with "Vastgezet", "Diensten", "Genres" and "Overig" headers, after the country filter. */
private fun Flow<FilteredCategories?>.sections(pinned: Flow<Set<String>>) = combine(this, pinned) { f, pins ->
    f?.shown?.let { shown ->
        val groups = CategoryGroups.group(shown, pins)
        // One kind only: no header needed.
        if (groups.size == 1) listOf(null to groups[0].categories) else groups.map { it.kind.title to it.categories }
    }
}

/**
 * The category shown in the grid: the one last focused while it's still listed, else the first
 * in the list as shown (so the first service, not the provider's first category).
 */
private fun selectedOf(picked: Flow<String?>, sections: Flow<List<Pair<String?, List<CategoryEntity>>>?>) =
    combine(picked, sections) { id, s ->
        val shown = s.orEmpty().flatMap { it.second }
        id?.takeIf { p -> shown.any { it.id == p } } ?: shown.firstOrNull()?.id
    }.distinctUntilChanged()

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoviesViewModel @Inject constructor(db: AppDatabase, private val profiles: ProfileRepository, private val library: LibraryRepository, private val texts: PosterTexts) : ViewModel() {
    private val dao = db.catalog()
    val focusMemory = FocusMemory()

    private val showAll = MutableStateFlow(false)
    val filtered = dao.movieCategories().filteredBy(profiles.prefs, showAll).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /**
     * "Uitgelicht" on top: the provider's Top 100 and Nieuwe films, then Net toegevoegd. Net toegevoegd
     * is on no provider list, so it can't be pinned.
     */
    val sections = filtered.sections(profiles.pinned).map { s ->
        s?.let {
            val first = it.firstOrNull()
            if (first != null && first.first == CategoryGroups.Kind.FEATURED.title) {
                // Top 100, Nieuwe films (the provider's), then Net toegevoegd (ours), each name once.
                val picks = first.second.map { c -> CategoryGroups.featured(c) }.sortedBy { p -> p.first }
                listOf(first.first to picks.filter { p -> p.first < 2 }.map { p -> p.second } + NEW + picks.filter { p -> p.first == 2 }.map { p -> p.second }) + it.drop(1)
            }
            else listOf(null to listOf(NEW)) + it
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun toggleShowAll() { showAll.value = !showAll.value }
    /** Long-press or Menu on a category: pin it to the top for this profile, or unpin it. */
    fun togglePin(id: String) = viewModelScope.launch {
        filtered.value?.shown?.firstOrNull { it.id == id }?.let { profiles.togglePinned(CategoryGroups.pinKey(it)) }
    }

    private val picked = MutableStateFlow<String?>(null)
    val selected = selectedOf(picked, sections).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val prefs = profiles.prefs
    fun select(id: String) {
        if (picked.value != id) genre.value = null // a genre belongs to the category it was picked in
        picked.value = id
    }

    /** Film genres come from [nl.jordy.iptv.data.repo.MovieEnricher], so chips appear as details arrive. */
    val genre = MutableStateFlow<String?>(null)
    /** Moods ("Licht", "Spannend") lead the genre chips once a category has film details to judge them on. */
    val genres = selected.filterNotNull().flatMapLatest { id ->
        if (id == NEW_ID) prefs.flatMapLatest { p -> dao.newMovieGenres(p.preferredCountries.toList(), p.hideAdult) } else dao.movieGenres(id)
    }.map { Genres.top(it) }
        .map { if (it.isEmpty()) it else FilmFilters.MOODS.keys.toList() + it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Maximum running time in seconds, 0 = any; it stays as you browse other categories. */
    val maxSecs = MutableStateFlow(0)
    fun nextLength() { maxSecs.value = FilmFilters.nextLength(maxSecs.value) }

    /** One tile per film; its language versions are picked on the detail screen. */
    val items: Flow<PagingData<MovieTile>> = combine(selected.filterNotNull(), genre, maxSecs, prefs) { id, g, max, p -> Filter(id, g, max, p.preferredCountries.toList(), p.hideAdult) }
        .distinctUntilChanged().flatMapLatest { f ->
            Pager(pagingConfig) {
                val p = FilmFilters.slots(f.genre)
                when {
                    f.category == NEW_ID -> dao.newMovieTiles(f.countries, f.hideAdult, f.genre != null, p[0], p[1], p[2], p[3], p[4], p[5], f.maxSecs)
                    f.genre == null && f.maxSecs == 0 -> dao.movieTilesPaged(f.category)
                    else -> dao.movieTilesFiltered(f.category, f.genre != null, p[0], p[1], p[2], p[3], p[4], p[5], f.maxSecs)
                }
            }.flow
        }.cachedIn(viewModelScope)

    private data class Filter(val category: String, val genre: String?, val maxSecs: Int, val countries: List<String>, val hideAdult: Boolean)

    companion object {
        /** Films › Net toegevoegd: not a provider category, so an id no provider uses. */
        const val NEW_ID = "\u0000new"
        /** Films › Net toegevoegd: newly added to the catalog, old films too (the provider's "New releases" are new titles). */
        val NEW = CategoryEntity(ContentType.MOVIE, NEW_ID, "Net toegevoegd", sortIndex = -1, generation = 0)
    }

    val favorites = library.favoriteIds(ContentType.MOVIE).map { it.toSet() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    /** streamId → fraction watched, for the progress bar on posters. */
    val progress = library.positions(ContentType.MOVIE)
        .map { list -> list.filter { it.durationMs > 0 }.associate { it.itemId to it.positionMs.toFloat() / it.durationMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    suspend fun details(m: MovieEntity) = texts.movie(m)

    fun toggleFavorite(m: MovieEntity) = viewModelScope.launch { library.toggleFavorite(ContentType.MOVIE, m.streamId, m.name, m.posterUrl) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SeriesViewModel @Inject constructor(db: AppDatabase, private val profiles: ProfileRepository, private val library: LibraryRepository, private val texts: PosterTexts) : ViewModel() {
    private val dao = db.catalog()
    val focusMemory = FocusMemory()

    private val showAll = MutableStateFlow(false)
    val filtered = dao.seriesCategories().filteredBy(profiles.prefs, showAll).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val sections = filtered.sections(profiles.pinned).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun toggleShowAll() { showAll.value = !showAll.value }
    /** Long-press or Menu on a category: pin it to the top for this profile, or unpin it. */
    fun togglePin(id: String) = viewModelScope.launch {
        filtered.value?.shown?.firstOrNull { it.id == id }?.let { profiles.togglePinned(CategoryGroups.pinKey(it)) }
    }

    private val picked = MutableStateFlow<String?>(null)
    val selected = selectedOf(picked, sections).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun select(id: String) {
        if (picked.value != id) genre.value = null // a genre belongs to the category it was picked in
        picked.value = id
    }

    /** Series genres come with the catalog (`get_series`), so a category can be filtered right away. */
    val genre = MutableStateFlow<String?>(null)
    val genres = selected.filterNotNull().mapLatest { Genres.top(dao.seriesGenres(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: Flow<PagingData<SeriesEntity>> = combine(selected.filterNotNull(), genre) { id, g -> id to g }.flatMapLatest { (id, g) ->
        Pager(pagingConfig) {
            if (g == null) dao.seriesPaged(id) else Genres.patterns(g).let { (a, b) -> dao.seriesPagedByGenre(id, a, b) }
        }.flow
    }.cachedIn(viewModelScope)

    val favorites = library.favoriteIds(ContentType.SERIES).map { it.toSet() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun details(s: SeriesEntity) = texts.series(s)

    fun toggleFavorite(s: SeriesEntity) = viewModelScope.launch { library.toggleFavorite(ContentType.SERIES, s.seriesId, s.name, s.coverUrl) }
}

@Composable
fun MoviesScreen(onOpenMovie: (Int) -> Unit, vm: MoviesViewModel = hiltViewModel()) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    val filtered by vm.filtered.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val genre by vm.genre.collectAsStateWithLifecycle()
    val maxSecs by vm.maxSecs.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    CategoryBrowser(sections, filtered, vm::toggleShowAll, selected, vm::select, items, { it.movie.streamId }, vm.focusMemory, onPin = vm::togglePin, above = {
        GenreChips(genres, genre, { vm.genre.value = it }, lengthLabel = FilmFilters.lengthLabel(maxSecs), lengthActive = maxSecs > 0, onLength = vm::nextLength)
    }, emptyText = if (genre != null || maxSecs > 0) {
        "Geen films die hier passen. Stemming en lengte werken met filmgegevens; BUIS haalt die op de achtergrond op voor je voorkeurslanden."
    } else null, tile = { tile, modifier, panelLeft ->
        val movie = tile.movie
        GridPosterTile(
            title = movie.name,
            imageUrl = movie.posterUrl,
            width = GridPosterWidth,
            panelLeft = panelLeft,
            details = { vm.details(movie) },
            label = if (tile.versions > 1) "${tile.versions} versies" else null,
            favorite = movie.streamId in favorites,
            progress = progress[movie.streamId],
            watched = nl.jordy.iptv.ui.components.LocalWatchedFilms.current.has(movie),
            onClick = {
                vm.focusMemory.opened("$selected/${movie.streamId}")
                onOpenMovie(movie.streamId)
            },
            onLongClick = { vm.toggleFavorite(movie) },
            modifier = modifier,
        )
    })
}

@Composable
fun SeriesScreen(onOpenSeries: (Int) -> Unit, vm: SeriesViewModel = hiltViewModel()) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    val filtered by vm.filtered.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val genre by vm.genre.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    CategoryBrowser(
        sections, filtered, vm::toggleShowAll, selected, vm::select, items, { it.seriesId }, vm.focusMemory, onPin = vm::togglePin,
        tile = { series, modifier, panelLeft ->
            GridPosterTile(
                title = series.name,
                imageUrl = series.coverUrl,
                width = GridPosterWidth,
                panelLeft = panelLeft,
                details = { vm.details(series) },
                favorite = series.seriesId in favorites,
                watched = nl.jordy.iptv.ui.components.LocalWatchedFilms.current.hasSeries(series.seriesId),
                onClick = {
                    vm.focusMemory.opened("$selected/${series.seriesId}")
                    onOpenSeries(series.seriesId)
                },
                onLongClick = { vm.toggleFavorite(series) },
                modifier = modifier,
            )
        },
        above = { GenreChips(genres, genre, { vm.genre.value = it }) },
    )
}
