package nl.jordy.iptv.ui.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.FavoriteEntity
import nl.jordy.iptv.data.db.GuideChannelEntity
import nl.jordy.iptv.data.db.ShowAiringRow
import nl.jordy.iptv.data.repo.EpgRepository
import nl.jordy.iptv.data.repo.FilmSeriesOrder
import nl.jordy.iptv.data.repo.Guide
import nl.jordy.iptv.data.repo.GuideRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.Show
import nl.jordy.iptv.data.repo.ShowRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.NameParser
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.ChannelCard
import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.components.ChannelTexts
import nl.jordy.iptv.ui.components.Chip
import nl.jordy.iptv.ui.components.GridGap
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.LocalWatchedFilms
import nl.jordy.iptv.ui.components.OverPicture
import nl.jordy.iptv.ui.components.PosterTexts
import nl.jordy.iptv.ui.components.PosterTile
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.SpotlightText
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.components.rememberNowAndNext
import nl.jordy.iptv.ui.components.rowsUnderText
import nl.jordy.iptv.ui.components.spot
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.TextSecondary
import nl.jordy.iptv.ui.vod.FocusMemory
import nl.jordy.iptv.ui.vod.GridPosterWidth
import nl.jordy.iptv.ui.vod.returnsFrom
import nl.jordy.iptv.ui.vod.titleCount

private const val COLUMNS = 5

/** The lists of Favorieten, as filters above the cards. */
sealed interface FavoritesEntry {
    data class OfGuide(val id: Long) : FavoritesEntry
    data class OfType(val type: ContentType) : FavoritesEntry
    data object OfShows : FavoritesEntry
}

data class FavoritesState(val guides: List<Guide>, val movies: List<FavoriteEntity>, val series: List<FavoriteEntity>, val shows: List<Show> = emptyList()) {
    val entries: List<FavoritesEntry> = guides.map { FavoritesEntry.OfGuide(it.id) } +
        listOfNotNull(
            // Always there, also empty: it says how to fill it.
            FavoritesEntry.OfShows,
            FavoritesEntry.OfType(ContentType.MOVIE).takeIf { movies.isNotEmpty() },
            FavoritesEntry.OfType(ContentType.SERIES).takeIf { series.isNotEmpty() },
        )

    /** What opens first: a guide, else what has something in it. */
    fun first(): FavoritesEntry? = entries.firstOrNull { it != FavoritesEntry.OfShows || shows.isNotEmpty() } ?: entries.firstOrNull()
}

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val guides: GuideRepository,
    private val epg: EpgRepository,
    private val texts: PosterTexts,
    private val channelTexts: ChannelTexts,
    private val series: FilmSeriesOrder,
    private val programmes: ShowRepository,
) : ViewModel() {
    suspend fun spotlight(f: FavoriteEntity) = texts.byId(f.itemId, f.type == ContentType.SERIES, NameParser.parse(f.name).title, f.imageUrl)
    suspend fun spotlight(c: GuideChannelEntity) = channelTexts.channel(c.streamId, NameParser.parse(c.name).title, c.logoUrl, nextFirst = true)
    suspend fun nowAndNext(streamId: Int) = epg.nowAndNext(streamId)

    /** Terugkijken works for the channel and BUIS knows where the programme started. */
    suspend fun fromStart(streamId: Int) =
        db.catalog().liveByIds(listOf(streamId)).firstOrNull()?.hasArchive == true && epg.nowAndNext(streamId).first != null

    /** Back from the player or a title: on its card again. */
    val focusMemory = FocusMemory()

    /** Newest first, but the parts of a film series together, in order of release. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val favorites = library.favorites().transformLatest { favs ->
        val (movies, shows) = favs.filter { it.type == ContentType.MOVIE } to favs.filter { it.type == ContentType.SERIES }
        for (fetch in listOf(false, true)) emit(series.order(movies, fetch, { it.itemId }, { it.name }, { null }) to shows)
    }

    val state = combine(guides.guides, favorites, programmes.shows) { g, (movies, shows), p ->
        FavoritesState(g, movies, shows, p)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val picked = MutableStateFlow<FavoritesEntry?>(null)

    /** The guide on the button, also while Films or Series is shown. */
    val lastGuide = MutableStateFlow<Long?>(null)

    /** The list that's shown: the one last picked while it still exists, else the first. */
    val selected = combine(picked, state) { p, s -> p?.takeIf { s?.entries?.contains(it) == true } ?: s?.first() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun select(e: FavoritesEntry) {
        picked.value = e
        if (e is FavoritesEntry.OfGuide) lastGuide.value = e.id
    }

    suspend fun seriesOf(s: Show) = programmes.series(s)
    fun seen(s: Show, start: Long) = viewModelScope.launch { programmes.seen(s.key, start) }
    fun unfollow(s: Show) = viewModelScope.launch { programmes.remove(s.key) }

    fun rename(g: Guide, name: String) = viewModelScope.launch { guides.rename(g.id, name) }
    fun delete(g: Guide) = viewModelScope.launch { guides.delete(g.id) }
    fun move(c: GuideChannelEntity, delta: Int) = viewModelScope.launch { guides.move(c.guideId, c.streamId, delta) }
    fun removeChannel(c: GuideChannelEntity) = viewModelScope.launch { guides.remove(c.guideId, c.streamId) }
    fun remove(f: FavoriteEntity) = viewModelScope.launch { library.toggleFavorite(f.type, f.itemId, f.name, f.imageUrl) }
}

/** An arrow while a channel is being moved, as places in the guide; null for any other key. */
internal fun moveBy(key: Key): Int? = when (key) {
    Key.DirectionLeft -> -1
    Key.DirectionRight -> 1
    Key.DirectionUp -> -COLUMNS
    Key.DirectionDown -> COLUMNS
    else -> null
}

/**
 * Live TV, but with what's yours: the profile's guides, the programmes it follows, then its favourite films and series, as filters above the cards.
 * OK on the guide once more folds out the
 * others and "+ Nieuwe gids", which goes to Live TV to tick channels.
 * Holding OK on a guide changes its channels or name or deletes it, on a channel
 * gives its options; moving one goes with the arrows, OK or Back when it's in place.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    onPlay: (PlayerRoute) -> Unit,
    onOpenMovie: (Int) -> Unit,
    onOpenSeries: (Int) -> Unit,
    onOpenGuide: (Long) -> Unit,
    /** To Live TV to tick channels, for this guide or (null) a new one. */
    onPickChannels: (Guide?) -> Unit,
    vm: FavoritesViewModel = hiltViewModel(),
) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val s = loaded ?: return
    val chips = remember { FocusRequester() }
    var gridHasFocus by remember { mutableStateOf(false) }
    val button = rememberGuideButtonState()
    // Back from the timeline: on the filters again, not on the rail.
    var backFromGuide by rememberSaveable { mutableStateOf(false) }
    val openGuide = { id: Long -> backFromGuide = true; onOpenGuide(id) }
    LaunchedEffect(Unit) {
        if (!backFromGuide) return@LaunchedEffect
        backFromGuide = false
        repeat(2) { withFrameNanos { } }
        runCatching { chips.requestFocus() }
    }
    var optionsFor by remember { mutableStateOf<GuideChannelEntity?>(null) }
    // The channel that goes along with the arrows, by stream id.
    var moving by remember { mutableStateOf<Int?>(null) }
    val cardFocus = remember { mutableMapOf<Int, FocusRequester>() }

    BackHandler(enabled = gridHasFocus) { chips.requestFocus() }
    // Declared later, so it goes first: Back only puts the channel down.
    BackHandler(enabled = moving != null) { moving = null }

    val guide = (selected as? FavoritesEntry.OfGuide)?.let { e -> s.guides.firstOrNull { it.id == e.id } }
    val lastGuide by vm.lastGuide.collectAsStateWithLifecycle()
    val shownGuide = guide ?: s.guides.firstOrNull { it.id == lastGuide } ?: s.guides.firstOrNull()
    val type = (selected as? FavoritesEntry.OfType)?.type
    val shows = if (selected == FavoritesEntry.OfShows) s.shows else emptyList()
    // By key: the card's episodes change while its window is open.
    var openShow by remember { mutableStateOf<String?>(null) }
    val titles = when (type) { ContentType.MOVIE -> s.movies; ContentType.SERIES -> s.series; else -> emptyList() }
    fun play(c: GuideChannelEntity, fromStart: Boolean = false) {
        vm.focusMemory.opened("channel/${c.streamId}")
        onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = PlayerRoute.guideCategory(c.guideId), fromStart = fromStart))
    }

    fun play(show: Show, a: ShowAiringRow, fromStart: Boolean) {
        vm.focusMemory.opened("show/${show.key}")
        if (fromStart) vm.seen(show, a.airing.start)
        val over = a.airing.stop <= System.currentTimeMillis() / 1000
        onPlay(
            PlayerRoute(
                PlayerRoute.Kind.LIVE, a.airing.streamId, a.channelName, categoryId = a.categoryId, fromStart = fromStart,
                catchupStart = if (over) a.airing.start else 0, catchupStop = if (over) a.airing.stop else 0, catchupTitle = if (over) a.airing.title else "", episodeOnly = over,
            ),
        )
    }

    // Another list starts at the top; coming back from the player keeps the place.
    val state = rememberSaveable(selected, saver = LazyGridState.Saver) { LazyGridState() }
    val entry = if (vm.focusMemory.waiting) FocusRequester.Default else chips
    Column(Modifier.fillMaxSize().focusRestorer(entry).focusGroup()) {
        // Never an empty space on top: until a card has focus it shows the first one.
        val spotlight = LocalSpotlight.current
        val channel = guide?.channels?.firstOrNull()
        val title = titles.firstOrNull()
        val show = shows.firstOrNull()
        LaunchedEffect(selected, channel?.streamId, title?.itemId, show?.key) {
            when {
                gridHasFocus || vm.focusMemory.waiting -> Unit
                channel != null -> spotlight.show("channel/${channel.streamId}") { vm.spotlight(channel) }
                title != null -> spotlight.show("${title.type}/${title.itemId}") { vm.spotlight(title) }
                show != null -> spotlight.show("show/${show.key}") { show.spotlight() }
                else -> spotlight.clear()
            }
        }
        SpotlightText(spotlight.current ?: Spotlight("list", guide?.name ?: if (selected == FavoritesEntry.OfShows) "Programma's" else "Favorieten"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ListChips(s, shownGuide, button, selected, vm::select, openGuide, onNew = { onPickChannels(null) }, Modifier.weight(1f).focusRequester(chips))
            Text(
                when {
                    moving != null -> "Pijltjes: verplaatsen · OK: klaar"
                    gridHasFocus -> if (guide != null) "OK vasthouden: opties" else if (shows.isNotEmpty()) "OK: afleveringen" else "OK vasthouden: weghalen"
                    guide != null -> if (guide.channels.size == 1) "1 zender" else "${guide.channels.size} zenders"
                    type != null -> titleCount(titles.size)
                    shows.isNotEmpty() -> if (shows.size == 1) "1 programma" else "${shows.size} programma's"
                    else -> ""
                },
                style = MaterialTheme.typography.labelLarge.copy(shadow = OverPicture), color = if (moving != null) BrandText else TextSecondary, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        when {
            selected == null -> Hint("Nog geen favorieten. Maak een gids met je eigen zenders, of houd OK ingedrukt op een film of serie.")
            selected == FavoritesEntry.OfShows && shows.isEmpty() -> Hint("Nog geen programma's. Open de Tijdlijn van je gids, houd OK ingedrukt op een programma en kies Programma volgen. Hier zie je dan wanneer het komt en wat je kunt terugkijken.")
            guide != null && guide.channels.isEmpty() -> Hint("${guide.name} is nog leeg. Houd OK ingedrukt op ${guide.name} hierboven en kies Zenders kiezen.")
        }
        // The channel being moved stays in view, with the row above it.
        val at = guide?.channels?.indexOfFirst { it.streamId == moving } ?: -1
        LaunchedEffect(at) {
            if (at < 0) return@LaunchedEffect
            val above = (at / COLUMNS - 1).coerceAtLeast(0) * COLUMNS
            val card = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }
            if (card == null || state.firstVisibleItemIndex > above || card.offset.y + card.size.height > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(above)
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowsUnderText(16.dp)) { LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = state,
            modifier = Modifier.fillMaxSize().onFocusChanged { gridHasFocus = it.hasFocus }.focusRestorer(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(GridGap),
            verticalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            items(guide?.channels.orEmpty(), key = { "${it.guideId}/${it.streamId}" }) { c ->
                // Channels that came from favourites before 2a hold raw provider names.
                val name = NameParser.parse(c.name).title
                val now = rememberNowAndNext(c.streamId, vm::nowAndNext).first
                ChannelCard(
                    name = name,
                    providerLogo = c.logoUrl,
                    line = now?.title,
                    progress = now?.progress(),
                    imageUrl = now?.imageUrl,
                    onClick = { if (moving != null) moving = null else play(c) },
                    onLongClick = { if (moving == null) optionsFor = c },
                    modifier = Modifier.fillMaxWidth().focusRequester(remember(c.streamId) { cardFocus.getOrPut(c.streamId) { FocusRequester() } })
                        .onPreviewKeyEvent { e ->
                            val by = moveBy(e.key)
                            if (moving != c.streamId || by == null) return@onPreviewKeyEvent false
                            if (e.type == KeyEventType.KeyDown) vm.move(c, by)
                            true
                        }
                        .returnsFrom(vm.focusMemory, "channel/${c.streamId}")
                        .spot("channel/${c.streamId}", now?.imageUrl ?: ChannelLogos.of(name, c.logoUrl)) { vm.spotlight(c) },
                )
            }
            items(shows, key = { "show/${it.key}" }) { p ->
                ChannelCard(
                    name = p.face?.let { NameParser.parse(it.channelName).title }.orEmpty(),
                    providerLogo = p.face?.logoUrl,
                    line = p.title,
                    progress = null,
                    imageUrl = p.imageUrl,
                    note = p.note(),
                    onClick = { openShow = p.key },
                    onLongClick = { openShow = p.key },
                    modifier = Modifier.fillMaxWidth().returnsFrom(vm.focusMemory, "show/${p.key}")
                        .spot("show/${p.key}", p.imageUrl ?: p.face?.let { ChannelLogos.of(NameParser.parse(it.channelName).title, it.logoUrl) }) { p.spotlight() },
                )
            }
            items(titles, key = { "${it.type}/${it.itemId}" }) { f ->
                val poster = nl.jordy.iptv.ui.components.rememberPoster(f.itemId.takeIf { f.type == ContentType.MOVIE }, f.imageUrl)
                PosterTile(
                    title = NameParser.parse(f.name).title,
                    imageUrl = poster,
                    width = GridPosterWidth,
                    modifier = Modifier.returnsFrom(vm.focusMemory, "${f.type}/${f.itemId}").spot("${f.type}/${f.itemId}", poster) { vm.spotlight(f) },
                    favorite = true,
                    watched = LocalWatchedFilms.current.let { w -> if (f.type == ContentType.MOVIE) w.has(f.itemId) else w.hasSeries(f.itemId) },
                    onClick = {
                        vm.focusMemory.opened("${f.type}/${f.itemId}")
                        if (f.type == ContentType.MOVIE) onOpenMovie(f.itemId) else onOpenSeries(f.itemId)
                    },
                    onLongClick = { vm.remove(f) },
                )
            }
        } }
    }

    optionsFor?.let { c ->
        val fromStart by produceState<Boolean?>(null, c.streamId) { value = vm.fromStart(c.streamId) }
        // Complete at once: a row that slips in later moves the one you were about to press.
        val archive = fromStart ?: return@let
        ChannelMenuDialog(
            NameParser.parse(c.name).title,
            buildList {
                add("Kijken" to { play(c) })
                if (archive) add("Vanaf het begin" to { play(c, fromStart = true) })
                if ((guide?.channels?.size ?: 0) > 1) add("Verplaatsen" to { moving = c.streamId })
                add("Uit ${guide?.name ?: "gids"} halen" to {
                    // Focus first goes to the card that takes its place, so it isn't lost with it.
                    val all = guide?.channels.orEmpty()
                    val i = all.indexOfFirst { it.streamId == c.streamId }
                    val next = all.getOrNull(i + 1) ?: all.getOrNull(i - 1)
                    runCatching { next?.let { cardFocus[it.streamId]?.requestFocus() } ?: chips.requestFocus() }
                    vm.removeChannel(c)
                })
            },
            onDismiss = { optionsFor = null },
        )
    }
    openShow?.let { key ->
        val show = s.shows.firstOrNull { it.key == key } ?: return@let
        val series by produceState<Int?>(null, key) { value = vm.seriesOf(show) }
        ShowDialog(
            show, hasSeries = series != null,
            onPlay = { a, fromStart -> openShow = null; play(show, a, fromStart) },
            onSeries = { series?.let { openShow = null; vm.focusMemory.opened("show/$key"); onOpenSeries(it) } },
            onUnfollow = { openShow = null; runCatching { chips.requestFocus() }; vm.unfollow(show) },
            onDismiss = { openShow = null },
        )
    }
    GuideButtonDialogs(
        button, s.guides, guide?.id,
        onPick = { vm.select(FavoritesEntry.OfGuide(it.id)) },
        onOpenGuide = openGuide,
        onPickChannels = onPickChannels,
        onRename = vm::rename,
        onDelete = { chips.requestFocus(); vm.delete(it) },
    )
}

/** "Mijn gids ▾ · Tijdlijn · Programma's · Films · Series", see [guideButton]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ListChips(s: FavoritesState, guide: Guide?, button: GuideButtonState, selected: FavoritesEntry?, onPick: (FavoritesEntry) -> Unit, onOpenGuide: (Long) -> Unit, onNew: () -> Unit, modifier: Modifier) {
    val on = remember { FocusRequester() }
    LazyRow(
        modifier = modifier.focusRestorer(on),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fun on(e: FavoritesEntry) = if (e == selected) Modifier.focusRequester(on) else Modifier
        val picked = selected is FavoritesEntry.OfGuide
        guideButton(button, guide, picked, if (picked || selected == null) Modifier.focusRequester(on) else Modifier, { onPick(FavoritesEntry.OfGuide(it.id)) }, onOpenGuide, onNew, timeline = picked)
        item(key = "shows") { Chip("Programma's", selected == FavoritesEntry.OfShows, on(FavoritesEntry.OfShows)) { onPick(FavoritesEntry.OfShows) } }
        items(s.entries.filterIsInstance<FavoritesEntry.OfType>(), key = { "$it" }) { e ->
            Chip(if (e.type == ContentType.MOVIE) "Films" else "Series", e == selected, on(e)) { onPick(e) }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    color = TextSecondary,
    modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
)
