package nl.jordy.iptv.ui.vod

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.VodCatalog
import nl.jordy.iptv.data.repo.VodRef
import nl.jordy.iptv.data.repo.VodRow
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.ui.components.PosterTile
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.spot
import nl.jordy.iptv.ui.components.LocalWatchedFilms
import nl.jordy.iptv.ui.components.PosterTexts
import javax.inject.Inject

@HiltViewModel
class MoviesViewModel @Inject constructor(db: AppDatabase, profiles: ProfileRepository, private val library: LibraryRepository, private val texts: PosterTexts) :
    VodViewModel<MovieEntity>(db.catalog().movieCategories(), db.invalidationTracker.createFlow("movie", "movie_info"), profiles, series = false) {
    private val dao = db.catalog()
    override val hasLength = true
    override suspend fun rows(categoryIds: List<String>) = dao.movieRows(categoryIds)
    override suspend fun byIds(ids: List<Int>) = dao.moviesByIds(ids)
    override fun idOf(item: MovieEntity) = item.streamId

    val favorites = library.favoriteIds(ContentType.MOVIE).map { it.toSet() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    /** streamId → fraction watched, for the progress bar on posters. */
    val progress = library.positions(ContentType.MOVIE)
        .map { list -> list.filter { it.durationMs > 0 }.associate { it.itemId to it.positionMs.toFloat() / it.durationMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    suspend fun poster(m: MovieEntity) = library.poster(m.streamId)

    suspend fun spotlight(m: MovieEntity, ref: VodRef) = texts.movie(m, ref.labels())

    /** The heart is on one version; taking it off must hit that one. */
    fun toggleFavorite(m: MovieEntity, ref: VodRef) = viewModelScope.launch {
        library.toggleFavorite(ContentType.MOVIE, ref.versionIds.firstOrNull { it in favorites.value } ?: m.streamId, m.name, m.posterUrl)
    }
}

@HiltViewModel
class SeriesViewModel @Inject constructor(db: AppDatabase, profiles: ProfileRepository, private val library: LibraryRepository, private val texts: PosterTexts) :
    VodViewModel<SeriesEntity>(db.catalog().seriesCategories(), db.invalidationTracker.createFlow("series"), profiles, series = true) {
    private val dao = db.catalog()
    override val hasLength = false
    // The provider gives no date for series, but numbers them as they come in: a higher id is newer.
    override suspend fun rows(categoryIds: List<String>) = dao.seriesRows(categoryIds)
        .map { VodRow(VodCatalog.seriesKey(it.name, it.year), it.seriesId, it.categoryId, it.sortIndex, it.seriesId.toLong(), it.genre, null) }
    override suspend fun byIds(ids: List<Int>) = dao.seriesByIds(ids)
    override fun idOf(item: SeriesEntity) = item.seriesId

    val favorites = library.favoriteIds(ContentType.SERIES).map { it.toSet() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    suspend fun spotlight(s: SeriesEntity, ref: VodRef) = texts.series(s, ref.labels())

    /** The heart is on one version; taking it off must hit that one. */
    fun toggleFavorite(s: SeriesEntity, ref: VodRef) = viewModelScope.launch {
        library.toggleFavorite(ContentType.SERIES, ref.versionIds.firstOrNull { it in favorites.value } ?: s.seriesId, s.name, s.coverUrl)
    }
}

/** The large text names both: "Videoland · 2 versies". */
private fun VodRef.labels() = listOfNotNull(service, "${versionIds.size} versies".takeIf { versionIds.size > 1 }).joinToString(" · ")

@Composable
fun MoviesScreen(onOpenMovie: (Int) -> Unit, vm: MoviesViewModel = hiltViewModel()) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    VodBrowser(vm, "films", large = { ref, m -> vm.spotlight(m, ref) }) { ref, movie, label, modifier ->
        val poster by produceState(movie?.posterUrl, movie?.streamId, movie?.posterUrl) {
            value = movie?.posterUrl
            if (movie != null && value == null) {
                delay(300) // not for what only scrolls by
                value = vm.poster(movie)
            }
        }
        PosterTile(
            title = movie?.name.orEmpty(),
            imageUrl = poster,
            width = GridPosterWidth,
            label = label,
            favorite = ref.versionIds.any { it in favorites },
            progress = ref.versionIds.firstNotNullOfOrNull { progress[it] },
            watched = movie != null && LocalWatchedFilms.current.has(movie),
            onClick = {
                vm.focusMemory.opened("${ref.id}")
                onOpenMovie(ref.id)
            },
            onLongClick = { movie?.let { vm.toggleFavorite(it, ref) } },
            modifier = modifier.spot("${ref.id}", poster) { (movie ?: vm.cached(ref.id))?.let { vm.spotlight(it, ref) } ?: Spotlight("${ref.id}", "") },
        )
    }
}

@Composable
fun SeriesScreen(onOpenSeries: (Int) -> Unit, vm: SeriesViewModel = hiltViewModel()) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    VodBrowser(vm, "series", large = { ref, s -> vm.spotlight(s, ref) }) { ref, series, label, modifier ->
        val watched = LocalWatchedFilms.current
        PosterTile(
            title = series?.name.orEmpty(),
            imageUrl = series?.coverUrl,
            width = GridPosterWidth,
            label = label,
            favorite = ref.versionIds.any { it in favorites },
            watched = ref.versionIds.any { watched.hasSeries(it) },
            onClick = {
                vm.focusMemory.opened("${ref.id}")
                onOpenSeries(ref.id)
            },
            onLongClick = { series?.let { vm.toggleFavorite(it, ref) } },
            modifier = modifier.spot("${ref.id}", series?.coverUrl) { (series ?: vm.cached(ref.id))?.let { vm.spotlight(it, ref) } ?: Spotlight("${ref.id}", "") },
        )
    }
}
