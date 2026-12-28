package nl.jordy.iptv.ui.home

import nl.jordy.iptv.ui.vod.returnsFrom
import nl.jordy.iptv.ui.vod.FocusMemory
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.unit.Dp
import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.components.posterFacts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.MovieEntity
import nl.jordy.iptv.data.db.PlaybackPositionEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.EpgRepository
import nl.jordy.iptv.data.repo.Guide
import nl.jordy.iptv.data.repo.GuideRepository
import nl.jordy.iptv.data.repo.ContinueEntry
import nl.jordy.iptv.data.repo.ContinueWatchingRepository
import nl.jordy.iptv.ui.components.rememberNowAndNext
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.NameParser
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.ChannelCard
import nl.jordy.iptv.ui.components.PosterTile
import nl.jordy.iptv.ui.components.lastInRow
import nl.jordy.iptv.ui.theme.Rows
import nl.jordy.iptv.ui.theme.TextSecondary
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.ignoreHeldKey
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import nl.jordy.iptv.data.repo.FollowMatch
import nl.jordy.iptv.data.repo.FollowMatches
import nl.jordy.iptv.data.repo.FollowRepository
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.PosterDetails
import nl.jordy.iptv.ui.theme.Live
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.theme.SurfaceColor
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.tv.material3.Icon
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.data.repo.TasteRepository
import javax.inject.Inject

/** A "Verder kijken" tile: a film or an episode, ready to resume. */
data class ContinueItem(
    val key: String,
    val title: String,
    val imageUrl: String?,
    val progress: Float,
    val remainingMs: Long,
    val play: PlayerRoute,
    /** What it stands for, so it can be removed from the row. */
    val entry: ContinueEntry,
    /** The next episode of a series, not started yet. */
    val isNext: Boolean = false,
)

data class HomeState(
    val continueWatching: List<ContinueItem> = emptyList(),
    /** The profile's guides that have channels. */
    val guides: List<Guide> = emptyList(),
) {
    val isEmpty get() = continueWatching.isEmpty() && guides.isEmpty()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val db: AppDatabase,
    private val continueRepo: ContinueWatchingRepository,
    guides: GuideRepository,
    private val epg: EpgRepository,
    follows: FollowRepository,
    taste: TasteRepository,
) : ViewModel() {
    /** The tile that was opened, over all rows: Back from a film or the player lands on it again. */
    val focusMemory = FocusMemory()

    /** "Films voor jou": films that share genre, director or actors with what the profile liked. */
    val forYou = taste.suggestions(ContentType.MOVIE).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** "Series voor jou": the same taste, over the series. */
    val seriesForYou = taste.suggestions(ContentType.SERIES).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** "Wat je volgt": what the profile follows, refreshed every minute and whenever a term changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val upcoming = follows.terms.flatMapLatest {
        flow {
            while (true) {
                emit(FollowMatches.nextPerTerm(follows.upcoming()).take(ROW_SIZE))
                delay(60_000)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun nowAndNext(streamId: Int) = epg.nowAndNext(streamId)

    fun removeFromContinue(c: ContinueItem) = viewModelScope.launch { continueRepo.remove(c.entry) }

    private val continueWatching = continueRepo.row.map { entries -> entries.map(::tile) }

    init {
        // Not while Home is still filling: the provider can wait.
        viewModelScope.launch {
            delay(5_000)
            runCatching { continueRepo.lookForNewEpisodes() }
        }
    }

    val state = combine(continueWatching, guides.guides) { cw, g ->
        HomeState(cw, g.filter { it.channels.isNotEmpty() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The text panel of a widened tile, only from what is on the device. Without a plot it still opens: it's the only place with the reason. */
    suspend fun details(s: Taste.Suggestion, series: Boolean): PosterDetails {
        val film = s.film
        val row = if (series) db.catalog().series(film.streamId) else null
        val info = if (series) null else db.movieInfo().get(film.streamId)
        val facts = posterFacts(film.year, film.rating ?: info?.rating, row?.genre ?: info?.genre ?: film.genres.firstOrNull())
        val why = when {
            s.sequelOf != null -> "Vervolg op ${Taste.displayTitle(s.sequelOf)}"
            s.wanted -> "Je wilde deze zien"
            else -> s.because?.let { "Omdat je ${Taste.displayTitle(it)} leuk vond" }
        }
        // Films and series share the row, so a series says so.
        return PosterDetails(
            Taste.displayTitle(film.title, film.year),
            if (series) listOf("Serie", facts).filter { it.isNotEmpty() }.joinToString(" · ") else facts,
            (row?.plot ?: info?.plot).orEmpty().trim(), why,
        )
    }

    suspend fun details(item: ContinueItem): PosterDetails {
        val note = if (item.isNext) "Volgende aflevering" else "Nog ${remaining(item.remainingMs)}"
        return when (val c = item.entry) {
            is ContinueEntry.Film -> {
                val m = c.movie
                val info = db.movieInfo().get(m.streamId)
                PosterDetails(Taste.displayTitle(m.name, m.year), posterFacts(m.year, m.rating ?: info?.rating, info?.genre), info?.plot.orEmpty().trim(), note)
            }
            is ContinueEntry.Series -> {
                val e = c.entry.episode
                val s = c.series ?: db.catalog().series(c.seriesId)
                PosterDetails(
                    Taste.displayTitle(s?.name ?: e.title, s?.year),
                    "S${e.season} A${e.number} · ${e.title}",
                    (e.plot?.takeIf { it.isNotBlank() } ?: s?.plot).orEmpty().trim(), note,
                )
            }
        }
    }

    private fun tile(c: ContinueEntry): ContinueItem {
        fun progress(p: PlaybackPositionEntity?) = if (p != null && p.durationMs > 0) p.positionMs.toFloat() / p.durationMs else 0f
        fun left(p: PlaybackPositionEntity?) = p?.let { (it.durationMs - it.positionMs).coerceAtLeast(0) } ?: 0
        return when (c) {
            is ContinueEntry.Film -> c.movie.let { m ->
                ContinueItem("m${m.streamId}", m.name, m.posterUrl, progress(c.position), left(c.position), PlayerRoute(PlayerRoute.Kind.MOVIE, m.streamId, m.name, m.containerExtension), c)
            }
            is ContinueEntry.Series -> {
                val e = c.entry.episode
                val title = "${c.series?.name ?: e.title} · S${e.season} A${e.number}"
                // One tile per series, so its key stays the same when the episode moves on.
                ContinueItem(
                    "s${c.seriesId}", title, c.series?.coverUrl ?: e.imageUrl, progress(c.entry.position), left(c.entry.position),
                    PlayerRoute(PlayerRoute.Kind.EPISODE, e.episodeId, title, e.containerExtension), c, isNext = c.entry.position == null,
                )
            }
        }
    }

    private companion object {
        const val ROW_SIZE = 20
    }
}

/** One from each in turn, the rest of the longer one behind it: neither films nor series end up out of sight. */
internal fun <T> alternate(a: List<T>, b: List<T>): List<T> =
    (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }

/**
 * The watching profile's start screen, only what's personal, in three rows that fit one screen: where
 * they left off, on tv (what they follow, then their guides' channels), films and series for them.
 * Browsing (Nieuw too) is at Films.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(onPlay: (PlayerRoute) -> Unit, onOpenMovie: (Int) -> Unit, onOpenSeries: (Int) -> Unit, onOpenTaste: (series: Boolean) -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    val s = loaded ?: return
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val forYou by vm.forYou.collectAsStateWithLifecycle()
    val seriesForYou by vm.seriesForYou.collectAsStateWithLifecycle()
    var confirmRemove by remember { mutableStateOf<ContinueItem?>(null) }
    // After a removal the tile is gone: focus moves to its neighbour, or it would be lost.
    val tileFocus = remember { mutableMapOf<String, FocusRequester>() }
    var refocus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(s.continueWatching) {
        val key = refocus ?: return@LaunchedEffect
        refocus = null
        withFrameNanos { }
        runCatching { tileFocus[key]?.requestFocus() }
    }
    confirmRemove?.let { c ->
        RemoveDialog(
            title = c.title,
            series = c.entry is ContinueEntry.Series,
            onConfirm = {
                val list = s.continueWatching
                val i = list.indexOf(c)
                refocus = (list.getOrNull(i + 1) ?: list.getOrNull(i - 1))?.key
                vm.removeFromContinue(c)
                confirmRemove = null
            },
            onDismiss = { confirmRemove = null },
        )
    }
    LazyColumn(modifier = Modifier.onFocusChanged { if (it.hasFocus) vm.focusMemory.clear() }, contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (s.isEmpty) {
            item {
                Text(
                    "Hier komt te staan waar je gebleven was en de zenders uit je gids. Begin bij Live TV of Films; nieuwe films staan bij Films onder Uitgelicht.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
            }
        }
        if (s.continueWatching.isNotEmpty()) {
            item(key = "continue") {
                Text("Verder kijken", style = MaterialTheme.typography.titleLarge)
                LazyRow(
                    contentPadding = Rows.tilePadding,
                    horizontalArrangement = Arrangement.spacedBy(Rows.tileGap),
                    modifier = Modifier.focusRestorer(),
                ) {
                    items(s.continueWatching, key = { it.key }) { c ->
                        PosterTile(
                            title = c.title,
                            imageUrl = c.imageUrl,
                            progress = c.progress.takeIf { !c.isNext },
                            label = if (c.isNext) "Volgende" else null,
                            details = { vm.details(c) },
                            onClick = { vm.focusMemory.opened(c.key); onPlay(c.play) },
                            onLongClick = { confirmRemove = c },
                            modifier = Modifier.lastInRow(c == s.continueWatching.last()).returnsFrom(vm.focusMemory, c.key)
                                .focusRequester(tileFocus.getOrPut(c.key) { FocusRequester() }),
                        )
                    }
                }
            }
        }
        // A channel in two guides shows once; zapping goes through the first.
        val channels = s.guides.flatMap { g -> g.channels.map { g to it } }.distinctBy { it.second.streamId }
        if (upcoming.isNotEmpty() || channels.isNotEmpty()) {
            item(key = "tv") {
                Text("Nu op tv", style = MaterialTheme.typography.titleLarge)
                StartingRow(upcoming.firstOrNull()?.key ?: channels.first().second.streamId, gap = 16.dp) {
                    items(upcoming, key = { "follow/${it.key}" }) { m ->
                        UpcomingCard(m, onClick = {
                            vm.focusMemory.opened("follow/${m.key}")
                            onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, m.streamId, m.channelName, categoryId = m.categoryId))
                        }, modifier = Modifier.lastInRow(channels.isEmpty() && m == upcoming.last()).returnsFrom(vm.focusMemory, "follow/${m.key}"))
                    }
                    items(channels, key = { "channel/${it.second.streamId}" }) { (guide, c) ->
                        ChannelCard(
                            name = NameParser.parse(c.name).title,
                            logoUrl = c.logoUrl,
                            now = rememberNowAndNext(c.streamId, vm::nowAndNext).first,
                            // Zapping from here goes through this guide, as on Favorieten.
                            onClick = {
                                vm.focusMemory.opened("channel/${c.streamId}")
                                onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = PlayerRoute.guideCategory(guide.id)))
                            },
                            modifier = Modifier.lastInRow(c == channels.last().second).returnsFrom(vm.focusMemory, "channel/${c.streamId}"),
                        )
                    }
                }
            }
        }
        item(key = "foryou") {
            val picks = remember(forYou, seriesForYou) { alternate(forYou.map { false to it }, seriesForYou.map { true to it }) }
            Text("Voor jou", style = MaterialTheme.typography.titleLarge)
            StartingRow(picks.firstOrNull()?.second?.film?.key, gap = Rows.tileGap) {
                items(picks, key = { (series, f) -> "$series/${f.film.key}" }) { (series, f) ->
                    PosterTile(
                        title = f.film.title,
                        imageUrl = f.film.posterUrl,
                        watched = !series && nl.jordy.iptv.ui.components.LocalWatchedFilms.current.has(f.film.streamId, f.film.key),
                        onClick = {
                            vm.focusMemory.opened("$series/${f.film.key}")
                            if (series) onOpenSeries(f.film.streamId) else onOpenMovie(f.film.streamId)
                        },
                        modifier = Modifier.returnsFrom(vm.focusMemory, "$series/${f.film.key}"),
                        details = { vm.details(f, series) },
                        onLongClick = {},
                    )
                }
                item(key = "learn") { LearnTasteTile(first = forYou.isEmpty(), series = false, onClick = { onOpenTaste(false) }) }
                item(key = "learnseries") {
                    LearnTasteTile(first = seriesForYou.isEmpty(), series = true, onClick = { onOpenTaste(true) }, modifier = Modifier.lastInRow(true))
                }
            }
            if (picks.isEmpty()) {
                Text(
                    "Zeg van tien films of series of je ze leuk vindt, dan zoekt BUIS er meer bij.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp),
                )
            }
        }
    }
}

/**
 * A row filled from sources that arrive one after the other. A lazy row holds on to the tile it shows,
 * so what is put in front of it later would start out of sight: go back to the start, unless the
 * viewer is in the row. [first] is the first tile's key; coming back from a film changes nothing.
 */
@Composable
private fun StartingRow(first: Any?, gap: Dp, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    var hasFocus by remember { mutableStateOf(false) }
    var seen by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(first) {
        val key = first?.toString()
        if (key != seen && !hasFocus) state.scrollToItem(0)
        seen = key
    }
    LazyRow(
        state = state,
        contentPadding = Rows.tilePadding,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.onFocusChanged { hasFocus = it.hasFocus }.focusRestorer(),
        content = content,
    )
}

/** A followed programme: when and where on top, the title below. OK tunes in. */
@Composable
private fun UpcomingCard(m: FollowMatch, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(260.dp).height(64.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors = Focus.bar(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            val live = Live
            Text(
                buildAnnotatedString {
                    val started = m.start <= System.currentTimeMillis() / 1000
                    if (started) withStyle(SpanStyle(color = live, fontWeight = FontWeight.Medium)) { append("NU") } else append(whenLabel(m.start))
                    append(" · ${m.channelName}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(m.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "15:00" today, "Morgen 15:00", else "Za 15:00". */
internal fun whenLabel(startSec: Long): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochSecond(startSec).atZone(zone)
    val today = LocalDate.now(zone)
    val time = "%02d:%02d".format(at.hour, at.minute)
    return when (at.toLocalDate()) {
        today -> time
        today.plusDays(1) -> "Morgen $time"
        else -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("nl-NL")).replaceFirstChar { it.uppercase() } + " $time"
    }
}

/** Long-press on a "Verder kijken" tile. Focus starts on Verwijderen: it's what the long-press was for. */
@Composable
private fun RemoveDialog(title: String, series: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val remove = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.ignoreHeldKey().popupPanel().padding(32.dp).width(520.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Uit Verder kijken halen?", style = MaterialTheme.typography.headlineMedium)
            Text(
                if (series) "$title verdwijnt uit deze rij. Kijk je de serie later weer, dan komt hij terug."
                else "$title verdwijnt uit deze rij. Kijk je hem later toch, dan begint hij vooraan.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PrimaryButton("Verwijderen", onConfirm, Modifier.focusRequester(remove))
                SecondaryButton("Annuleren", onDismiss)
            }
        }
    }
    LaunchedEffect(Unit) { remove.requestFocus() }
}

/** "1 u 56 min", "12 min", "1 min". */
private fun remaining(ms: Long): String {
    val min = ((ms + 59_999) / 60_000).coerceAtLeast(1)
    return if (min >= 60) "${min / 60} u ${min % 60} min" else "$min min"
}

/** Last in "Voor jou", one for films and one for series: opens "Leer mijn smaak". The size of a poster, so the row stays one height. */
@Composable
private fun LearnTasteTile(first: Boolean, series: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.tv.material3.Card(
        onClick = onClick,
        modifier = modifier.width(92.dp).aspectRatio(2f / 3f),
        shape = androidx.tv.material3.CardDefaults.shape(RoundedCornerShape(10.dp)),
        scale = androidx.tv.material3.CardDefaults.scale(focusedScale = Focus.SCALE),
        border = androidx.tv.material3.CardDefaults.border(focusedBorder = Focus.border),
        colors = androidx.tv.material3.CardDefaults.colors(containerColor = SurfaceColor),
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = Live, modifier = Modifier.size(26.dp))
            Text(
                if (first) "Leer mijn smaak: ${if (series) "series" else "films"}" else if (series) "Meer series beoordelen" else "Meer films beoordelen",
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
