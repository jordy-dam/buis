package nl.jordy.iptv.ui.home

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.theme.TextPrimary
import androidx.tv.material3.Border
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import nl.jordy.iptv.ui.vod.returnsFrom
import nl.jordy.iptv.ui.vod.FocusMemory
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.unit.Dp
import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.components.bleed
import nl.jordy.iptv.ui.components.bleedPadding
import nl.jordy.iptv.ui.components.spot
import nl.jordy.iptv.ui.components.rowsUnderText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.SpotlightText
import nl.jordy.iptv.ui.components.progress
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
import nl.jordy.iptv.data.db.GuideChannelEntity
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
import nl.jordy.iptv.data.repo.ChannelMerge
import nl.jordy.iptv.data.repo.FollowMatch
import nl.jordy.iptv.data.repo.FollowMatches
import nl.jordy.iptv.data.repo.FollowRepository
import nl.jordy.iptv.data.repo.ShowRepository
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.PosterDetails
import nl.jordy.iptv.ui.theme.Live
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import nl.jordy.iptv.ui.components.SecondaryButton
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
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
    shows: ShowRepository,
    taste: TasteRepository,
    private val texts: nl.jordy.iptv.ui.components.PosterTexts,
    private val channelTexts: nl.jordy.iptv.ui.components.ChannelTexts,
) : ViewModel() {
    /** The tile that was opened, over all rows: Back from a film or the player lands on it again. */
    val focusMemory = FocusMemory()

    /** "Films voor jou": films that share genre, director or actors with what the profile liked. */
    val forYou = taste.suggestions(ContentType.MOVIE).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** "Series voor jou": the same taste, over the series. */
    val seriesForYou = taste.suggestions(ContentType.SERIES).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** What the profile follows, on now and still to come: refreshed every minute and whenever a term or programme changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val upcoming = combine(follows.terms, shows.keys) { t, k -> t to k }.flatMapLatest {
        flow {
            while (true) {
                emit(FollowMatches.onAirAndLater(FollowMatches.nextPerTerm(FollowMatches.merge(shows.upcoming(), follows.upcoming())).take(ROW_SIZE), System.currentTimeMillis() / 1000))
                delay(60_000)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<FollowMatch>() to emptyList())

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

    suspend fun spotlight(streamId: Int, name: String, logoUrl: String?) = channelTexts.channel(streamId, name, logoUrl)

    suspend fun spotlight(m: FollowMatch): Spotlight {
        val started = m.start <= System.currentTimeMillis() / 1000
        return Spotlight("follow/${m.key}", m.title, "${m.channelName} · ${clock(m.start)} – ${clock(m.stop)}", note = if (started) "Nu bezig" else whenLabel(m.start), text = "Je volgt “${m.term}”", ambientUrl = m.logoUrl, logo = true)
    }

    suspend fun spotlight(c: ContinueItem): Spotlight {
        val d = details(c)
        val wide = (c.entry as? ContinueEntry.Series)?.let { it.series ?: db.catalog().series(it.seriesId) }?.backdropUrl
        val film = (c.entry as? ContinueEntry.Film)?.movie?.streamId
        return Spotlight(c.key, d.title, d.facts, d.note, d.plot, c.progress.takeIf { !c.isNext }, wide, c.imageUrl, film?.let(texts::more))
    }

    suspend fun spotlight(s: Taste.Suggestion, series: Boolean): Spotlight {
        val d = details(s, series)
        val wide = if (series) db.catalog().series(s.film.streamId)?.backdropUrl else null
        val spotlight = Spotlight("$series/${s.film.key}", d.title, d.facts, d.note, d.plot, backdropUrl = wide, ambientUrl = s.film.posterUrl)
        return if (series) texts.withSeasons(s.film.streamId, spotlight) else spotlight.copy(more = texts.more(s.film.streamId))
    }

    private fun clock(sec: Long) = CLOCK.format(Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault()))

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
        val CLOCK: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    }
}

/** One from each in turn, the rest of the longer one behind it: neither films nor series end up out of sight. */
internal fun <T> alternate(a: List<T>, b: List<T>): List<T> =
    (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }

/**
 * The watching profile's start screen, only what's personal, in three rows that fit one screen: where
 * they left off, on tv (what they follow and comes later, then a few of what's on now), films and series for them.
 * Browsing (Nieuw too) is at Films.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(onPlay: (PlayerRoute) -> Unit, onOpenMovie: (Int) -> Unit, onOpenSeries: (Int) -> Unit, onOpenTaste: (series: Boolean) -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    val s = loaded ?: return
    val followed by vm.upcoming.collectAsStateWithLifecycle()
    val later = followed.second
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
    // A channel in two guides shows once; zapping goes through the first.
    val guideChannels = s.guides.flatMap { g -> g.channels.map { g to it } }.distinctBy { it.second.streamId }
        // A followed programme on one of them: that channel first, instead of the programme twice.
        .sortedBy { (_, c) -> followed.first.none { it.isOn(c) } }
    // Only a few of what's on now, what they follow first: the whole list is at Live TV and Favorieten.
    val onAir = followed.first.filter { m -> guideChannels.none { m.isOn(it.second) } }.take(ON_NOW)
    val channels = guideChannels.take(ON_NOW - onAir.size)
    var hasFocus by remember { mutableStateOf(false) }
    val onTv = onAir.isNotEmpty() || channels.isNotEmpty() || later.isNotEmpty()
    val firstRow = if (onTv) "tv" else if (s.continueWatching.isNotEmpty()) "continue" else "foryou"
    // The tile under focus shows large above the rows; before anything has focus, the first one there is.
    val spotlight = LocalSpotlight.current
    val start: Pair<String, suspend () -> Spotlight>? = s.continueWatching.firstOrNull()?.let { c -> c.key to suspend { vm.spotlight(c) } }
        ?: (later.firstOrNull() ?: onAir.firstOrNull())?.let { m -> "follow/${m.key}" to suspend { vm.spotlight(m) } }
        ?: channels.firstOrNull()?.second?.let { c -> "channel/${c.streamId}" to suspend { vm.spotlight(c.streamId, NameParser.parse(c.name).title, c.logoUrl) } }
    LaunchedEffect(start?.first) { if (!hasFocus) start?.let { (key, load) -> spotlight.show(key, load) } }
    // The row under focus always sits right below the text, its header included; sideways rows keep the tv's own way.
    val sideways = LocalBringIntoViewSpec.current
    val followedCard: @Composable (FollowMatch, Boolean) -> Unit = { m, last ->
        UpcomingCard(m, onClick = {
            vm.focusMemory.opened("follow/${m.key}")
            onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, m.streamId, m.channelName, categoryId = m.categoryId))
        }, modifier = Modifier.lastInRow(last).returnsFrom(vm.focusMemory, "follow/${m.key}").spot("follow/${m.key}", m.logoUrl, 10.dp) { vm.spotlight(m) })
    }
    val underText = rowsUnderText(ROW_HEADER)
    Column {
    SpotlightText(spotlight.current)
    CompositionLocalProvider(LocalBringIntoViewSpec provides underText) { LazyColumn(state = startingState(firstRow) { hasFocus }, modifier = Modifier.onFocusChanged { hasFocus = it.hasFocus; if (it.hasFocus) vm.focusMemory.clear() }, contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (s.isEmpty) {
            item {
                Text(
                    "Hier komt te staan waar je gebleven was en de zenders uit je gids. Begin bij Live TV of Films; nieuwe films staan bij Films onder Uitgelicht.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
            }
        }
        if (onTv) {
            item(key = "tv") { CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) {
                val nowGap = if (later.isEmpty()) 0.dp else 20.dp
                // One row for all of tv; each part's header stands above its first card and moves along with it.
                StartingRow(later.firstOrNull()?.key ?: onAir.firstOrNull()?.key ?: channels.first().second.streamId, gap = 16.dp, align = Alignment.Bottom) {
                    items(later, key = { "follow/${it.key}" }) { m ->
                        Headed("Binnenkort".takeIf { m == later.first() }) { followedCard(m, onAir.isEmpty() && channels.isEmpty() && m == later.last()) }
                    }
                    items(onAir, key = { "follow/${it.key}" }) { m ->
                        val first = m == onAir.first()
                        Headed("Nu op tv".takeIf { first }, Modifier.padding(start = if (first) nowGap else 0.dp)) { followedCard(m, channels.isEmpty() && m == onAir.last()) }
                    }
                    items(channels, key = { "channel/${it.second.streamId}" }) { (guide, c) ->
                        val now = rememberNowAndNext(c.streamId, vm::nowAndNext).first
                        val first = onAir.isEmpty() && c == channels.first().second
                        Headed("Nu op tv".takeIf { first }, Modifier.padding(start = if (first) nowGap else 0.dp)) { ChannelCard(
                            name = NameParser.parse(c.name).title,
                            providerLogo = c.logoUrl,
                            line = now?.title,
                            progress = now?.progress(),
                            imageUrl = now?.imageUrl,
                            // Zapping from here goes through this guide, as on Favorieten.
                            onClick = {
                                vm.focusMemory.opened("channel/${c.streamId}")
                                onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = PlayerRoute.guideCategory(guide.id)))
                            },
                            modifier = Modifier.lastInRow(c == channels.last().second).returnsFrom(vm.focusMemory, "channel/${c.streamId}")
                                .spot("channel/${c.streamId}", now?.imageUrl ?: ChannelLogos.of(NameParser.parse(c.name).title, c.logoUrl), 10.dp) { vm.spotlight(c.streamId, NameParser.parse(c.name).title, c.logoUrl) },
                        ) }
                    }
                }
            } }
        }
        if (s.continueWatching.isNotEmpty()) {
            item(key = "continue") { CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) {
                Text("Verder kijken", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
                LazyRow(
                    contentPadding = bleedPadding,
                    horizontalArrangement = Arrangement.spacedBy(Rows.tileGap),
                    modifier = Modifier.bleed().focusRestorer(),
                ) {
                    items(s.continueWatching, key = { it.key }) { c ->
                        val poster = nl.jordy.iptv.ui.components.rememberPoster((c.entry as? ContinueEntry.Film)?.movie?.streamId, c.imageUrl)
                        PosterTile(
                            title = c.title,
                            imageUrl = poster,
                            progress = c.progress.takeIf { !c.isNext },
                            label = if (c.isNext) "Volgende" else null,
                            onClick = { vm.focusMemory.opened(c.key); onPlay(c.play) },
                            onLongClick = { confirmRemove = c },
                            modifier = Modifier.lastInRow(c == s.continueWatching.last()).returnsFrom(vm.focusMemory, c.key).spot(c.key, poster) { vm.spotlight(c) }
                                .focusRequester(remember(c.key) { tileFocus.getOrPut(c.key) { FocusRequester() } }),
                        )
                    }
                }
            } }
        }
        item(key = "foryou") { CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) {
            val picks = remember(forYou, seriesForYou) { alternate(forYou.map { false to it }, seriesForYou.map { true to it }) }
            Text("Voor jou", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
            StartingRow(picks.firstOrNull()?.second?.film?.key, gap = Rows.tileGap) {
                items(picks, key = { (series, f) -> "$series/${f.film.key}" }) { (series, f) ->
                    val poster = nl.jordy.iptv.ui.components.rememberPoster(f.film.streamId.takeIf { !series }, f.film.posterUrl)
                    PosterTile(
                        title = f.film.title,
                        imageUrl = poster,
                        watched = !series && nl.jordy.iptv.ui.components.LocalWatchedFilms.current.has(f.film.streamId, f.film.key),
                        onClick = {
                            vm.focusMemory.opened("$series/${f.film.key}")
                            if (series) onOpenSeries(f.film.streamId) else onOpenMovie(f.film.streamId)
                        },
                        modifier = Modifier.returnsFrom(vm.focusMemory, "$series/${f.film.key}").spot("$series/${f.film.key}", poster) { vm.spotlight(f, series) },
                        onLongClick = {},
                    )
                }
                item(key = "learn") { LearnTasteTile(first = forYou.isEmpty(), series = false, onClick = { onOpenTaste(false) }, modifier = Modifier.spot("learn", null) { LEARN_FILMS }) }
                item(key = "learnseries") {
                    LearnTasteTile(first = seriesForYou.isEmpty(), series = true, onClick = { onOpenTaste(true) }, modifier = Modifier.lastInRow(true).spot("learnseries", null) { LEARN_SERIES })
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
        } }
    } }
    }
}

private val LEARN_FILMS = Spotlight("learn", "Leer mijn smaak", "Tien films, duim omhoog of omlaag", text = "Hoe meer je beoordeelt, hoe beter Voor jou bij je past.")
private val LEARN_SERIES = LEARN_FILMS.copy(key = "learnseries", facts = "Tien series, duim omhoog of omlaag")
/** So many cards at most under "Nu op tv". */
private const val ON_NOW = 3
/** A row's header plus the space above its tiles, and the list's own space on top. */
private val ROW_HEADER = 42.dp

/**
 * For a list filled from sources that arrive one after the other. A lazy list holds on to the item it
 * shows, so what is put in front of it later would start out of sight: go back to the start, unless the
 * viewer is in the list. [first] is the first item's key; coming back from a film changes nothing.
 */
@Composable
private fun startingState(first: Any?, hasFocus: () -> Boolean): LazyListState {
    val state = rememberLazyListState()
    var seen by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(first) {
        val key = first?.toString()
        if (key != seen && !hasFocus()) state.scrollToItem(0)
        seen = key
    }
    return state
}

/** [card] with a part's [title] above it, where the other rows have theirs; the title doesn't make the card's place wider.
 * The shift undoes [bleedPadding], so it lines up with the other headers. */
@Composable
private fun Headed(title: String?, modifier: Modifier = Modifier, card: @Composable () -> Unit) = Column(modifier) {
    if (title != null) Text(
        title, style = MaterialTheme.typography.titleLarge, maxLines = 1,
        modifier = Modifier.padding(bottom = 4.dp).layout { m, _ ->
            val p = m.measure(Constraints())
            layout(0, p.height) { p.place(-12.dp.roundToPx(), -8.dp.roundToPx()) }
        },
    )
    card()
}

@Composable
private fun StartingRow(first: Any?, gap: Dp, align: Alignment.Vertical = Alignment.CenterVertically, content: LazyListScope.() -> Unit) {
    var hasFocus by remember { mutableStateOf(false) }
    val state = startingState(first) { hasFocus }
    LazyRow(
        state = state,
        contentPadding = bleedPadding,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = align,
        modifier = Modifier.bleed().onFocusChanged { hasFocus = it.hasFocus }.focusRestorer(),
        content = content,
    )
}

/** By name too: a guide may hold another copy of the channel than the one with the archive. */
private fun FollowMatch.isOn(c: GuideChannelEntity) = c.streamId == streamId || ChannelMerge.key(c.name) == ChannelMerge.key(channelName)

/** A followed programme, as a channel's card with the time in front. OK tunes in. */
@Composable
private fun UpcomingCard(m: FollowMatch, onClick: () -> Unit, modifier: Modifier = Modifier) =
    ChannelCard(m.channelName, m.logoUrl, m.title, progress = null, onClick, modifier, time = if (m.start <= System.currentTimeMillis() / 1000) "NU" else whenLabel(m.start))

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
        modifier = modifier.width(Rows.posterWidth).aspectRatio(2f / 3f),
        shape = androidx.tv.material3.CardDefaults.shape(RoundedCornerShape(10.dp)),
        scale = androidx.tv.material3.CardDefaults.scale(focusedScale = 1f),
        border = androidx.tv.material3.CardDefaults.border(border = Border(BorderStroke(1.dp, TextSecondary.copy(alpha = 0.35f)), shape = RoundedCornerShape(10.dp)), focusedBorder = Focus.none),
        colors = androidx.tv.material3.CardDefaults.colors(containerColor = Color.Transparent),
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            // The same thin thumb in a circle as on a detail page.
            Box(Modifier.size(40.dp).border(1.dp, TextSecondary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
            }
            Text(if (first) "Leer mijn smaak" else "Meer beoordelen", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Text(if (series) "Series" else "Films", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
    }
}
