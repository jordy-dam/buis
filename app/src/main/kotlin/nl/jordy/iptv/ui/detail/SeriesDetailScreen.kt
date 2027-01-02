package nl.jordy.iptv.ui.detail

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import nl.jordy.iptv.data.repo.MovieVersions
import nl.jordy.iptv.ui.components.FavoriteButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.db.SeriesEntity
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.SeriesInfo
import nl.jordy.iptv.player.ResumePolicy
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.SeriesDetailRoute
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.ProgressBar
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.components.glowOnFocus
import nl.jordy.iptv.ui.components.lastInRow
import nl.jordy.iptv.ui.player.formatTime
import nl.jordy.iptv.ui.theme.SurfaceColor
import nl.jordy.iptv.ui.theme.TextSecondary
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val db: AppDatabase,
    private val library: LibraryRepository,
) : ViewModel() {
    private val opened = savedState.toRoute<SeriesDetailRoute>().seriesId

    /** The same series at other services or in another quality; one entry when there's only one. */
    val versions = MutableStateFlow<List<Version>>(emptyList())
    /** "Netflix", "Videoland"; empty when the provider only lists it under a genre. */
    val services = MutableStateFlow<List<String>>(emptyList())
    /** The version the episodes, the heart and the check refer to. */
    val selected = MutableStateFlow(opened)
    val series = MutableStateFlow<SeriesEntity?>(null)
    val info = MutableStateFlow<SeriesInfo?>(null)
    val loading = MutableStateFlow(true)
    val episodes = selected.flatMapLatest { library.episodes(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val positions = library.positions(ContentType.SERIES).map { list -> list.associateBy { it.itemId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val isFavorite = selected.flatMapLatest { library.isFavorite(ContentType.SERIES, it) }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            val s = db.catalog().series(opened)
            series.value = s
            val rows = s?.let { library.seriesVersions(it) }.orEmpty()
            if (s != null) services.value = library.services(ContentType.SERIES, s.categoryId, rows.map { it.categoryId })
            val categories = db.catalog().seriesCategories().first().associateBy { it.id }
            versions.value = rows.zip(MovieVersions.seriesLabels(rows, categories)) { r, label -> Version(r.seriesId, label) }
            // Start on the version watched last, else the one that was opened.
            if (rows.size > 1) library.lastWatchedSeries(rows.map { it.seriesId })?.let { selected.value = it }
            selected.collectLatest { id ->
                loading.value = true
                info.value = null
                series.value = db.catalog().series(id) ?: s
                info.value = library.refreshSeries(id)
                loading.value = false
                library.borrowStills(id, rows.map { it.seriesId } - id)
            }
        }
    }

    fun select(seriesId: Int) { selected.value = seriesId }

    fun toggleFavorite() = viewModelScope.launch {
        val s = series.value ?: return@launch
        library.toggleFavorite(ContentType.SERIES, s.seriesId, s.name, s.coverUrl)
    }

    /** The check button: every episode seen, or none. */
    fun setWatched(watched: Boolean) = viewModelScope.launch { library.setSeriesWatched(selected.value, watched) }

    /** Long OK on an episode tile. */
    fun setEpisodeWatched(episodeId: Int, watched: Boolean) = viewModelScope.launch { library.setEpisodeWatched(episodeId, watched) }
}

/**
 * The episode to put behind the main button: the one you're halfway through (most recent first),
 * else the first one not seen after the last one seen, else the first. [episodes] is in order.
 */
internal fun nextUp(episodes: List<EpisodeEntity>, positions: Map<Int, PlaybackPositionEntity>, watched: Set<Int> = emptySet()): EpisodeEntity? =
    episodes.filter { positions[it.episodeId] != null }.maxByOrNull { positions.getValue(it.episodeId).updatedAt }
        ?: episodes.indexOfLast { it.episodeId in watched }.takeIf { it >= 0 }
            ?.let { last -> episodes.drop(last + 1).firstOrNull { it.episodeId !in watched } }
        ?: episodes.firstOrNull()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SeriesDetailScreen(onPlay: (PlayerRoute) -> Unit, vm: SeriesDetailViewModel = hiltViewModel()) {
    val series by vm.series.collectAsStateWithLifecycle()
    val info by vm.info.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val positions by vm.positions.collectAsStateWithLifecycle()
    val favorite by vm.isFavorite.collectAsStateWithLifecycle()
    val versions by vm.versions.collectAsStateWithLifecycle()
    val services by vm.services.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    var pickVersion by remember { mutableStateOf(false) }
    val s = series ?: return

    val seasons = episodes.map { it.season }.distinct().sorted()
    val watched = nl.jordy.iptv.ui.components.LocalWatchedFilms.current
    val next = nextUp(episodes, positions, watched.episodes)
    var season by rememberSaveable(selected) { mutableStateOf<Int?>(null) }
    val shownSeason = season ?: next?.season ?: seasons.firstOrNull()
    val primary = remember { FocusRequester() }
    LaunchedEffect(next != null) { if (next != null) runCatching { primary.requestFocus() } }

    fun play(e: EpisodeEntity) = onPlay(PlayerRoute(PlayerRoute.Kind.EPISODE, e.episodeId, "${s.name} – ${e.title}", e.containerExtension))

    DetailScaffold(
        title = s.name,
        posterUrl = s.coverUrl,
        backdropUrl = info?.backdropUrl ?: s.backdropUrl,
        facts = facts(s.year, s.rating, info?.genre ?: s.genre, null) +
            listOfNotNull(nl.jordy.iptv.ui.components.seasonsLabel(seasons)),
        services = services,
        // What the provider measured, else what the name says.
        quality = info?.quality ?: nl.jordy.iptv.ui.components.bestQuality(s.badges.split(",")),
        plot = info?.plot ?: s.plot,
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (next != null) {
                    val resumeAt = positions[next.episodeId]?.let { ResumePolicy.startPosition(it.positionMs, it.durationMs) } ?: 0
                    val label = "S${next.season} A${next.number}"
                    PrimaryButton(
                        if (resumeAt > 0) "Verder kijken $label (${formatTime(resumeAt)})" else "Afspelen $label",
                        { play(next) },
                        Modifier.focusRequester(primary),
                    )
                } else if (loading) {
                    Text("Afleveringen laden…", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                } else {
                    Text("Geen afleveringen beschikbaar.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                }
                // The same series somewhere else: one button next to Play, the choices in a list, like films.
                versions.firstOrNull { it.streamId == selected }?.takeIf { versions.size > 1 }?.let {
                    SecondaryButton("${it.label.language} · ${versions.size} versies", { pickVersion = true })
                }
                FavoriteButton(favorite, vm::toggleFavorite)
                // Every episode seen, or none; only once BUIS knows the episodes.
                if (episodes.isNotEmpty()) {
                    val all = watched.hasSeries(s.seriesId)
                    nl.jordy.iptv.ui.components.WatchedButton(all, { vm.setWatched(!all) })
                }
            }
        },
        below = {
            if (seasons.size > 1) {
                // Coming down from the buttons lands on the season being shown, not the nearest tab.
                val seasonFocus = remember(seasons) { seasons.associateWith { FocusRequester() } }
                val shownFocus = seasonFocus[shownSeason] ?: FocusRequester.Default
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.focusRestorer(shownFocus)) {
                    items(seasons) { n ->
                        val last = n == seasons.last()
                        // Focusing a season shows it, so the d-pad never needs an extra OK.
                        ListItemSurface(
                            "Seizoen $n",
                            selected = n == shownSeason,
                            onClick = { season = n },
                            modifier = Modifier.width(160.dp).focusRequester(seasonFocus.getValue(n)).lastInRow(last)
                                .onFocusChanged { if (it.isFocused) season = n },
                        )
                    }
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.focusRestorer(),
            ) {
                val shown = episodes.filter { it.season == shownSeason }
                items(shown, key = { it.episodeId }) { e ->
                    val seen = watched.hasEpisode(e.episodeId)
                    EpisodeCard(e, positions[e.episodeId], seen, onClick = { play(e) }, onLongClick = { vm.setEpisodeWatched(e.episodeId, !seen) }, isLast = e == shown.last())
                }
            }
        },
    )
    if (pickVersion) {
        VersionDialog(versions, selected, onPick = { vm.select(it); pickVersion = false }, onDismiss = { pickVersion = false })
    }
}

/** Long OK marks the episode seen, or not seen again. */
@Composable
private fun EpisodeCard(e: EpisodeEntity, position: PlaybackPositionEntity?, watched: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, isLast: Boolean) {
    Column(Modifier.width(200.dp)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.glowOnFocus(e.imageUrl).width(200.dp).lastInRow(isLast).aspectRatio(16f / 9f),
            shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
            scale = CardDefaults.scale(focusedScale = 1f),
            border = CardDefaults.border(focusedBorder = Focus.none),
            colors = CardDefaults.colors(containerColor = SurfaceColor),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("${e.number}", style = MaterialTheme.typography.displaySmall, color = TextSecondary)
                e.imageUrl?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                if (watched) nl.jordy.iptv.ui.components.WatchedBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
                if (position != null && position.durationMs > 0) {
                    ProgressBar(position.positionMs.toFloat() / position.durationMs, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        Text(
            "${e.number}. ${e.title}",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
