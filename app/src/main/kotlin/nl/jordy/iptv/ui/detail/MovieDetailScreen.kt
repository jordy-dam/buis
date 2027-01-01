package nl.jordy.iptv.ui.detail

import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.components.IconButton
import nl.jordy.iptv.ui.components.FavoriteButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import nl.jordy.iptv.data.db.MovieVersionRow
import nl.jordy.iptv.data.repo.MovieVersions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.theme.TextSecondary
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import nl.jordy.iptv.data.repo.filmKey
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.MovieInfo
import nl.jordy.iptv.player.ResumePolicy
import nl.jordy.iptv.ui.MovieDetailRoute
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.bestQuality
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.player.formatTime
import javax.inject.Inject

/** A version the detail screen offers: the stream and how it reads in the version list. */
data class Version(val streamId: Int, val label: MovieVersions.Label, val containerExtension: String = "")

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val taste: nl.jordy.iptv.data.repo.TasteRepository,
) : ViewModel() {
    private val opened = savedState.toRoute<MovieDetailRoute>().streamId

    /** This profile's thumb on the film, whichever version it was given on. */
    val vote = taste.voteFor(opened).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A thumb afterwards, for "Voor jou"; null takes it back. */
    fun rate(v: Int?) = viewModelScope.launch {
        val m = movie.value ?: return@launch
        if (v == null) taste.clearVote(selected.value) else taste.vote(selected.value, m.name, v)
    }

    val movie = MutableStateFlow<MovieEntity?>(null)
    val info = MutableStateFlow<MovieInfo?>(null)

    /** "Netflix", "Videoland"; empty when the provider only lists it under a genre. */
    val services = MutableStateFlow<List<String>>(emptyList())
    /** All language versions of this film; one entry when there's only one. */
    val versions = MutableStateFlow<List<Version>>(emptyList())
    /** The version Play, the resume position and the favourite heart refer to. */
    val selected = MutableStateFlow(opened)

    /** Of the version chosen: what the provider measured, else what the name says. */
    val quality = selected.mapLatest { id ->
        library.movieInfo(id)?.quality ?: db.catalog().movie(id)?.let { bestQuality(it.badges.split(",")) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val position = selected.flatMapLatest { library.position(ContentType.MOVIE, it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val isFavorite = selected.flatMapLatest { library.isFavorite(ContentType.MOVIE, it) }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            val m = db.catalog().movie(opened) ?: return@launch
            movie.value = m
            val tmdb = m.tmdbId ?: db.movieInfo().get(opened)?.tmdbId ?: library.movieInfo(opened)?.tmdbId
            val rows = db.catalog().movieVersions(m.name, m.year, tmdb).ifEmpty { listOf(MovieVersionRow(m, null)) }
            services.value = library.services(ContentType.MOVIE, m.categoryId, rows.map { it.movie.categoryId })
            versions.value = rows.zip(MovieVersions.labels(rows)) { r, label -> Version(r.movie.streamId, label, r.movie.containerExtension) }
            // Start on the version watched last, else the one that was opened.
            val watched = library.positions(ContentType.MOVIE).first().filter { p -> rows.any { it.movie.streamId == p.itemId } }
                .associate { it.itemId to it.updatedAt }
            selected.value = MovieVersions.pickDefault(rows.map { it.movie.streamId }, watched, opened)
        }
        viewModelScope.launch { info.value = library.movieInfo(opened) }
    }

    fun select(streamId: Int) { selected.value = streamId }

    fun toggleFavorite() = viewModelScope.launch {
        val m = movie.value ?: return@launch
        library.toggleFavorite(ContentType.MOVIE, selected.value, m.name, m.posterUrl)
    }

    /** The check button: seen or not, for all versions; marking starts from the version shown. */
    fun setWatched(watched: Boolean) = viewModelScope.launch {
        val ids = listOf(selected.value) + versions.value.map { it.streamId }.filter { it != selected.value }
        library.setFilmWatched(ids.ifEmpty { listOf(opened) }, watched)
    }
}

@Composable
fun MovieDetailScreen(onPlay: (PlayerRoute) -> Unit, vm: MovieDetailViewModel = hiltViewModel()) {
    val movie by vm.movie.collectAsStateWithLifecycle()
    val info by vm.info.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val favorite by vm.isFavorite.collectAsStateWithLifecycle()
    val versions by vm.versions.collectAsStateWithLifecycle()
    val services by vm.services.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val vote by vm.vote.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val m = movie ?: return
    val primary = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { primary.requestFocus() } }
    var pickVersion by remember { mutableStateOf(false) }

    val resumeAt = position?.let { ResumePolicy.startPosition(it.positionMs, it.durationMs) } ?: 0
    val version = versions.firstOrNull { it.streamId == selected }
    val ext = version?.containerExtension ?: info?.containerExtension ?: m.containerExtension
    // Any version counts: the check is for the film, not the language.
    val watched = nl.jordy.iptv.ui.components.LocalWatchedFilms.current.let { w -> w.has(selected, m.filmKey()) || versions.any { w.has(it.streamId) } }
    fun play(fromStart: Boolean) = onPlay(PlayerRoute(PlayerRoute.Kind.MOVIE, selected, m.name, ext, fromStart = fromStart))

    DetailScaffold(
        title = m.name,
        posterUrl = info?.posterUrl ?: m.posterUrl,
        backdropUrl = info?.backdropUrl,
        facts = facts(info?.year ?: m.year, info?.rating ?: m.rating, info?.genre, info?.durationSecs),
        services = services,
        quality = quality,
        plot = info?.plot,
        actions = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (resumeAt > 0) {
                        PrimaryButton("Hervatten vanaf ${formatTime(resumeAt)}", { play(false) }, Modifier.focusRequester(primary))
                        IconButton(Icons.Filled.RestartAlt, "Vanaf begin", { play(true) })
                    } else {
                        PrimaryButton("Afspelen", { play(true) }, Modifier.focusRequester(primary))
                    }
                    // Language versions of the same film: one button next to Play, the choices in a list.
                    if (versions.size > 1 && version != null) {
                        SecondaryButton("${version.label.language} · ${versions.size} versies", { pickVersion = true })
                    }
                    FavoriteButton(favorite, vm::toggleFavorite)
                    // Next to the heart: seen by itself at 70%, or set here by hand.
                    nl.jordy.iptv.ui.components.WatchedButton(watched, { vm.setWatched(!watched) })
                    // Afterwards too, not only on the card at the credits: what someone thought of it counts most for "Voor jou".
                    nl.jordy.iptv.ui.components.RatingButton(vote, vm::rate)
                }
            }
        },
    )
    if (pickVersion) {
        VersionDialog(versions, selected, onPick = { vm.select(it); pickVersion = false }, onDismiss = { pickVersion = false })
    }
}

/** The versions of a film or series, two lines each: the language or service, then title and quality. Focus starts on the current one. */
@Composable
internal fun VersionDialog(versions: List<Version>, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val current = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.popupPanel().padding(24.dp).width(520.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Versie kiezen", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 12.dp, bottom = 10.dp))
            versions.forEach { v ->
                val isCurrent = v.streamId == selected
                Surface(
                    onClick = { onPick(v.streamId) },
                    modifier = Modifier.fillMaxWidth().then(if (isCurrent) Modifier.focusRequester(current) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    colors = Focus.choice(isCurrent),
                    border = Focus.outline(10.dp),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(v.label.language, style = MaterialTheme.typography.titleMedium)
                        if (v.label.detail.isNotEmpty()) {
                            Text(v.label.detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { current.requestFocus() } }
}
