package nl.jordy.iptv.ui.live

import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.components.ignoreHeldKey
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import nl.jordy.iptv.ui.components.categoryTags
import nl.jordy.iptv.ui.components.rowsUnderText
import nl.jordy.iptv.ui.components.popupPanel
import nl.jordy.iptv.ui.components.OverPicture
import nl.jordy.iptv.ui.components.GridGap
import nl.jordy.iptv.ui.components.Chip
import nl.jordy.iptv.ui.components.ChannelCard
import nl.jordy.iptv.data.repo.ChannelLineup
import nl.jordy.iptv.data.repo.ChannelLineup.Companion.of
import nl.jordy.iptv.data.repo.ChannelMerge
import nl.jordy.iptv.data.xtream.ContentType
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextOverflow
import nl.jordy.iptv.data.xtream.EpgEntry
import nl.jordy.iptv.ui.components.creditsLine
import nl.jordy.iptv.ui.components.episodeLine
import nl.jordy.iptv.ui.components.factsLine
import nl.jordy.iptv.ui.components.bestQuality
import nl.jordy.iptv.ui.components.rememberNowAndNext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.data.repo.EpgRepository
import nl.jordy.iptv.data.repo.Guide
import nl.jordy.iptv.data.repo.GuideDraft
import nl.jordy.iptv.data.repo.GuideRepository
import nl.jordy.iptv.data.repo.PickedChannel
import nl.jordy.iptv.ui.favorites.GuideButtonDialogs
import nl.jordy.iptv.ui.favorites.GuideButtonState
import nl.jordy.iptv.ui.favorites.GuideNameDialog
import nl.jordy.iptv.ui.favorites.guideButton
import nl.jordy.iptv.ui.favorites.rememberGuideButtonState
import kotlinx.coroutines.flow.StateFlow
import nl.jordy.iptv.ui.favorites.StopPickingDialog
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import nl.jordy.iptv.ui.favorites.GuidePickDialog
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.settings.filteredBy
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.ChannelTexts
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.Spotlight
import nl.jordy.iptv.ui.components.SpotlightText
import nl.jordy.iptv.ui.components.spot
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.filterToggle
import nl.jordy.iptv.data.settings.FilteredCategories
import nl.jordy.iptv.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.tv.material3.LocalContentColor
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.FocusFill
import nl.jordy.iptv.ui.theme.SurfaceRaised
import javax.inject.Inject
import nl.jordy.iptv.data.db.ReminderEntity
import android.view.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.SafeArea
import nl.jordy.iptv.ui.theme.SurfaceColor
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.produceState
import nl.jordy.iptv.ui.home.whenLabel
import nl.jordy.iptv.data.repo.FollowRepository
import nl.jordy.iptv.data.repo.ShowRepository
import nl.jordy.iptv.data.repo.Shows
import androidx.compose.ui.Alignment

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val db: AppDatabase,
    private val profiles: ProfileRepository,
    private val epg: EpgRepository,
    private val guides: GuideRepository,
    private val follows: FollowRepository,
    private val shows: ShowRepository,
    channelLineup: ChannelLineup,
    private val channelTexts: ChannelTexts,
) : ViewModel() {
    private val dao = db.catalog()
    private val showAll = MutableStateFlow(false)

    val filtered = dao.liveCategories().filteredBy(profiles.prefs, showAll)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val categories = filtered.map { it?.shown }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val lineup = channelLineup.channels.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Per channel in "Alle zenders", all its versions: for the count, and so a heart on any of them counts. */
    val versions = lineup.map { l -> l.orEmpty().associate { c -> c.channel.streamId to c.versions.map { it.streamId } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * "Alle zenders", the profile's own guides and the themes first: every channel once. Below them the
     * provider's own categories, under "Per aanbieder".
     */
    val sections: StateFlow<List<Pair<String?, List<CategoryEntity>>>?> = combine(categories, lineup, guides.guides) { cats, all, own ->
        if (all == null || cats == null) return@combine null
        fun entry(id: String, name: String) = CategoryEntity(ContentType.LIVE, id, name, 0, 0)
        val mine = own.map { entry(PlayerRoute.guideCategory(it.id), it.name) }
        if (all.isEmpty()) return@combine listOf(null to mine, PROVIDERS to cats)
        // Always there, also next to an own guide called "Sport": that one hid ESPN and Ziggo Sport.
        val themes = ChannelMerge.themes.filter { t -> all.of(t).size >= 3 }
        val merged = listOf(entry(PlayerRoute.lineupCategory(), "Alle zenders")) +
            mine +
            themes.map { entry(PlayerRoute.lineupCategory(it), it) }
        listOf(null to merged, PROVIDERS to cats)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What's on a channel from now on, for the guide panel. */
    suspend fun guide(streamId: Int): List<EpgEntry> = epg.schedule(streamId)

    val showKeys = shows.keys.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val followTerms = follows.terms.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminderKeys = follows.reminderKeys.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** OK on a coming programme in the guide: a reminder for just that one, or off again. */
    fun toggleReminder(channel: LiveChannelEntity, p: EpgEntry) = viewModelScope.launch {
        follows.toggleReminder(
            ReminderEntity(0, channel.streamId, p.start, p.stop, p.title, channel.name, channel.categoryId, channel.logoUrl, channel.hasArchive),
        )
    }

    /** Long-press in the guide: follow the programme with this title (a card under Favorieten › Programma's), or stop. */
    fun toggleShow(title: String) = viewModelScope.launch { shows.toggle(title) }

    fun toggleShowAll() { showAll.value = !showAll.value }

    private val explicitCategory = MutableStateFlow<String?>(null)

    /** The category whose channels are shown: the one last focused, else the first. Survives navigating to the player. */
    val selected = combine(explicitCategory, sections) { picked, s ->
        val cats = s?.flatMap { it.second }
        // A profile switch can hide the picked category; fall back to the first one then.
        picked?.takeIf { id -> cats?.any { it.id == id } == true } ?: cats?.firstOrNull { PlayerRoute.guideId(it.id) == null }?.id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val channels: Flow<PagingData<LiveChannelEntity>> = selected.filterNotNull().flatMapLatest { id ->
        val theme = PlayerRoute.lineupTheme(id)
        val guide = PlayerRoute.guideId(id)
        when {
            theme != null -> lineup.filterNotNull().map { l -> PagingData.from(l.of(theme).map { it.channel }) }
            guide != null -> guides.guides.map { g ->
                val ids = g.firstOrNull { it.id == guide }?.channels.orEmpty().map { it.streamId }
                val byId = dao.liveByIds(ids).associateBy { it.streamId }
                PagingData.from(ids.mapNotNull { byId[it] })
            }
            else -> Pager(PagingConfig(pageSize = 40, prefetchDistance = 20)) { dao.livePaged(id) }.flow
        }
    }.cachedIn(viewModelScope)

    /** Channels in any of the profile's guides: they get the heart. */
    val favorites = guides.channelIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val guideList = guides.guides.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Last focused channel, so coming back from the player lands on it. */
    var lastChannel: Int? = null

    /** The guide on the button, also while another list is shown. */
    val lastGuide = MutableStateFlow<Long?>(null)

    fun select(categoryId: String) {
        explicitCategory.value = categoryId
        PlayerRoute.guideId(categoryId)?.let { lastGuide.value = it }
    }

    fun rename(g: Guide, name: String) = viewModelScope.launch { guides.rename(g.id, name) }
    fun delete(g: Guide) = viewModelScope.launch { guides.delete(g.id) }

    /** What Up/Down zap through: the list the channel was picked from. */
    fun zapCategory(c: LiveChannelEntity): String =
        selected.value?.takeIf { PlayerRoute.lineupTheme(it) != null || PlayerRoute.guideId(it) != null } ?: c.categoryId

    suspend fun nowAndNext(streamId: Int) = epg.nowAndNext(streamId)
    suspend fun spotlight(c: LiveChannelEntity): Spotlight {
        // Only "Alle zenders" and its themes stand for more versions of a channel than the one shown.
        val count = if (PlayerRoute.lineupTheme(selected.value) != null) versions.value[c.streamId]?.size ?: 1 else 1
        val extra = listOfNotNull(bestQuality(c.badges.split(",")), "$count versies".takeIf { count > 1 }).joinToString(" · ")
        return channelTexts.channel(c.streamId, c.name, c.logoUrl, nextFirst = true, extra = extra)
    }

    /** Favourite with one guide (or none yet): straight in or out of it. With more, the screen asks which. */
    fun toggleInOnlyGuide(c: LiveChannelEntity) = viewModelScope.launch {
        // Another version may be the one in the guide: then that one goes out, instead of the channel in twice.
        val id = versions.value[c.streamId]?.firstOrNull { it in favorites.value } ?: c.streamId
        guides.toggleInOnlyGuide(id, c.name, c.logoUrl)
    }

    private val _draft = MutableStateFlow<GuideDraft?>(null)

    /** Set while channels are being ticked for a guide ("Maak gids"); stays while you switch lists. */
    val draft = _draft.asStateFlow()

    init {
        // The guide belongs to a profile: someone else's turn ends the picking.
        viewModelScope.launch { profiles.currentId.distinctUntilChanged().drop(1).collect { _draft.value = null } }
    }

    /** Starts ticking for this guide, or for a new one (null), from all channels. */
    fun startPicking(guideId: Long?) = viewModelScope.launch {
        _draft.value = GuideDraft.of(guideId?.let { id -> guides.guides.first().firstOrNull { it.id == id } })
        explicitCategory.value = null
    }

    fun tick(c: LiveChannelEntity) = _draft.update { it?.toggle(PickedChannel(c.streamId, c.name, c.logoUrl), versions.value[c.streamId].orEmpty()) }

    fun stopPicking() { _draft.value = null }

    /** Stores the ticks, shows that guide here and hands over its id. */
    fun savePicked(name: String, onSaved: (Long) -> Unit) {
        // Taken out first: a second OK finds nothing to save.
        val d = _draft.value ?: return
        _draft.value = null
        viewModelScope.launch {
            val id = d.guideId?.also { guides.setChannels(it, d.channels) } ?: guides.create(name, d.channels)
            onSaved(id)
        }
    }

    fun toggleIn(g: Guide, c: LiveChannelEntity) = viewModelScope.launch { guides.toggle(g.id, c.streamId, c.name, c.logoUrl) }
}

/** What holding OK on a channel offers; only what works for that channel. */
internal enum class ChannelOption { WATCH, FROM_START, GUIDE, FAVORITE }

internal fun channelOptions(archive: Boolean, guide: Boolean, onNow: Boolean): List<ChannelOption> = buildList {
    add(ChannelOption.WATCH)
    // Without a guide BUIS doesn't know where the programme started.
    if (archive && onNow) add(ChannelOption.FROM_START)
    if (guide) add(ChannelOption.GUIDE)
    add(ChannelOption.FAVORITE)
}

/**
 * Films and Series, but with channels: what's on on top, the lists as filters, a card per channel. OK plays,
 * holding OK gives the rest. After "Maak gids" OK ticks a channel instead, until Klaar or Annuleren.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun LiveScreen(
    onPlay: (PlayerRoute) -> Unit,
    onOpenGuide: (Long) -> Unit,
    /** Came from Favorieten to tick channels: the filters take focus once they're there. */
    arrivedToPick: Boolean,
    onArrived: () -> Unit,
    vm: LiveViewModel = hiltViewModel(),
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val sections by vm.sections.collectAsStateWithLifecycle()
    val guides by vm.guideList.collectAsStateWithLifecycle()
    val filtered by vm.filtered.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val versions by vm.versions.collectAsStateWithLifecycle()
    val channels = vm.channels.collectAsLazyPagingItems()
    var optionsFor by remember { mutableStateOf<LiveChannelEntity?>(null) }
    var guideFor by remember { mutableStateOf<LiveChannelEntity?>(null) }
    var pickGuideFor by remember { mutableStateOf<LiveChannelEntity?>(null) }
    var pickProvider by remember { mutableStateOf(false) }
    val chips = remember { FocusRequester() }
    var gridHasFocus by remember { mutableStateOf(false) }

    val draft by vm.draft.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    val done = remember { FocusRequester() }
    fun stop() {
        // Its button goes away: focus moves first, or it would fall back to the rail.
        chips.requestFocus()
        vm.stopPicking()
    }
    fun askToStop() { if (draft?.changed == true) stopping = true else stop() }
    // Nothing ticked for a new guide: nothing to save yet.
    val canSave = draft?.let { it.guideId != null || it.channels.isNotEmpty() } == true

    BackHandler(enabled = draft != null) { askToStop() }
    // Inside the grid, Back first returns to the filters, or to Klaar while picking; the shell handles the next Back.
    BackHandler(enabled = gridHasFocus) { (if (canSave) done else chips).requestFocus() }

    val cats = categories
    val lists = sections
    if (cats == null || lists == null) return
    if (cats.isEmpty()) {
        Text("Geen zenders gevonden bij deze provider.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        return
    }
    fun isFavorite(c: LiveChannelEntity) = c.streamId in favorites || versions[c.streamId].orEmpty().any { it in favorites }
    fun play(c: LiveChannelEntity, fromStart: Boolean = false) {
        vm.lastChannel = c.streamId
        onPlay(PlayerRoute(PlayerRoute.Kind.LIVE, c.streamId, c.name, categoryId = vm.zapCategory(c), fromStart = fromStart))
    }

    // Back from the timeline of a guide just saved: on that guide in the filters, not on the rail.
    var backFromGuide by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(arrivedToPick) {
        if (!arrivedToPick && !backFromGuide) return@LaunchedEffect
        backFromGuide = false
        repeat(2) { withFrameNanos { } }
        runCatching { chips.requestFocus() }
        onArrived()
    }
    // Shown here too, so Back from its timeline lands on it.
    fun openGuide(id: Long) { backFromGuide = true; vm.select(PlayerRoute.guideCategory(id)); onOpenGuide(id) }
    fun save(name: String) {
        chips.requestFocus()
        vm.savePicked(name, ::openGuide)
    }
    fun pickChannels(g: Guide?) { chips.requestFocus(); vm.startPicking(g?.id) }
    val button = rememberGuideButtonState()
    val lastGuide by vm.lastGuide.collectAsStateWithLifecycle()
    val guide = guides.firstOrNull { it.id == PlayerRoute.guideId(selected) }
    val shownGuide = guide ?: guides.firstOrNull { it.id == lastGuide } ?: guides.firstOrNull()

    // Another list starts at the top; coming back from the player keeps the place.
    val state = rememberSaveable(selected, saver = LazyGridState.Saver) { LazyGridState() }
    var picked by remember { mutableStateOf(false) }
    // From the rail you land on the filters; back from the player on the channel, which this rule would overrule.
    val entry = if (vm.lastChannel != null) FocusRequester.Default else chips
    Column(Modifier.fillMaxSize().focusRestorer(entry).focusGroup()) {
        // Never an empty space on top: until a card has focus it shows the first channel of the list.
        val spotlight = LocalSpotlight.current
        val first = if (channels.itemCount > 0) channels.peek(0) else null
        LaunchedEffect(selected, first?.streamId) {
            // The old list is still there for a moment, and the grid would follow its first channel down the new one.
            if (picked) state.scrollToItem(0)
            // Back from the player: its card takes focus in a moment and shows itself.
            if (vm.lastChannel != null) delay(600)
            if (!gridHasFocus && first != null) spotlight.show("channel/${first.streamId}") { vm.spotlight(first) }
        }
        SpotlightText(spotlight.current)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ListChips(lists, shownGuide.takeIf { draft == null }, button, selected, ::openGuide, onNew = { pickChannels(null) }.takeIf { draft == null }, { picked = true; vm.select(it) }, onPickProvider = { pickProvider = true }, Modifier.weight(1f).focusRequester(chips))
            if (draft != null) {
                if (canSave) Chip("Klaar", true, Modifier.padding(start = 8.dp).focusRequester(done)) { if (draft?.guideId == null) naming = true else save("") }
                Chip("Annuleren", false, Modifier.padding(start = 8.dp)) { askToStop() }
            }
            Text(
                if (draft != null) "${draft?.channels?.size} gekozen" else if (gridHasFocus || button.focused) "OK vasthouden: opties" else if (channels.itemCount == 1) "1 zender" else "${channels.itemCount} zenders",
                style = MaterialTheme.typography.labelLarge.copy(shadow = OverPicture), color = TextSecondary, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowsUnderText(16.dp)) { LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            state = state,
            modifier = Modifier.fillMaxSize().onFocusChanged { gridHasFocus = it.hasFocus; if (it.hasFocus) picked = false }.focusRestorer(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(GridGap),
            verticalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            items(channels.itemCount, key = channels.itemKey { "${it.categoryId}/${it.streamId}" }) { index ->
                val channel = channels[index] ?: return@items
                val (now, _) = rememberNowAndNext(channel.streamId, vm::nowAndNext)
                val itemFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    // One-shot: only right after returning from the player, never when switching tabs.
                    if (vm.lastChannel == channel.streamId) {
                        vm.lastChannel = null
                        // "Alle zenders" is there on the first frame, before the screen gives focus to the filters: go after it.
                        repeat(2) { withFrameNanos { } }
                        runCatching { itemFocus.requestFocus() }
                    }
                }
                ChannelCard(
                    name = channel.name,
                    providerLogo = channel.logoUrl,
                    line = now?.title,
                    progress = now?.progress(),
                    imageUrl = now?.imageUrl,
                    onClick = { if (draft != null) vm.tick(channel) else play(channel) },
                    favorite = draft == null && isFavorite(channel),
                    checked = draft?.has(channel.streamId, versions[channel.streamId].orEmpty()) == true,
                    onLongClick = if (draft != null) null else ({ optionsFor = channel }),
                    modifier = Modifier.fillMaxWidth().focusRequester(itemFocus).spot("channel/${channel.streamId}", now?.imageUrl ?: ChannelLogos.of(channel.name, channel.logoUrl)) { vm.spotlight(channel) },
                )
            }
        } }
    }
    if (pickProvider) ProviderDialog(lists.last().second, selected, filtered, vm::toggleShowAll, onPick = { picked = true; vm.select(it); pickProvider = false }, onDismiss = { pickProvider = false })
    GuideButtonDialogs(
        button, guides, guide?.id,
        onPick = { picked = true; vm.select(PlayerRoute.guideCategory(it.id)) },
        onOpenGuide = ::openGuide,
        onPickChannels = ::pickChannels,
        onRename = vm::rename,
        onDelete = { chips.requestFocus(); vm.delete(it) },
    )
    if (naming) GuideNameDialog("Nieuwe gids", "", onSave = { naming = false; save(it) }, onDismiss = { naming = false }, unnamed = GuideRepository.freeName(guides.map { it.name }))
    if (stopping) StopPickingDialog(onStop = { stopping = false; stop() }, onDismiss = { stopping = false })
    optionsFor?.let { ch ->
        OptionsDialog(ch, isFavorite(ch), vm::guide, onDismiss = { optionsFor = null }) { option ->
            optionsFor = null
            when (option) {
                ChannelOption.WATCH -> play(ch)
                ChannelOption.FROM_START -> play(ch, fromStart = true)
                ChannelOption.GUIDE -> guideFor = ch
                ChannelOption.FAVORITE -> if (guides.size > 1) pickGuideFor = ch else vm.toggleInOnlyGuide(ch)
            }
        }
    }
    pickGuideFor?.let { ch ->
        GuidePickDialog(ch.name, guides, ch.streamId, onToggle = { vm.toggleIn(it, ch) }, onDismiss = { pickGuideFor = null })
    }
    guideFor?.let { ch ->
        val terms by vm.followTerms.collectAsStateWithLifecycle()
        val showKeys by vm.showKeys.collectAsStateWithLifecycle()
        val reminders by vm.reminderKeys.collectAsStateWithLifecycle()
        GuidePanel(
            channel = ch,
            load = vm::guide,
            followed = { title -> terms.any { title.contains(it, ignoreCase = true) } || Shows.key(title) in showKeys },
            reminders = reminders,
            onWatch = { guideFor = null; play(ch) },
            onToggleReminder = { vm.toggleReminder(ch, it) },
            onToggleFollow = { vm.toggleShow(it) },
            onDismiss = { guideFor = null },
        )
    }
}

/** "Alle zenders · Mijn gids ▾ · Tijdlijn · Kids … · Per aanbieder"; the last opens the provider's own long list and carries the name of what was picked there. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ListChips(sections: List<Pair<String?, List<CategoryEntity>>>, guide: Guide?, button: GuideButtonState, selected: String?, onOpenGuide: (Long) -> Unit, onNew: (() -> Unit)?, onPick: (String) -> Unit, onPickProvider: () -> Unit, modifier: Modifier) {
    val on = remember { FocusRequester() }
    // Without "Alle zenders" there is one section: the provider's.
    val own = if (sections.size > 1) sections.first().second.filter { PlayerRoute.guideId(it.id) == null } else emptyList()
    val picked = sections.last().second.firstOrNull { it.id == selected }
    LazyRow(
        modifier = modifier.focusRestorer(on),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fun lists(l: List<CategoryEntity>) = items(l, key = { it.id }) { c -> Chip(c.name, c.id == selected, if (c.id == selected) Modifier.focusRequester(on) else Modifier) { onPick(c.id) } }
        lists(own.take(1))
        // Not while channels are being ticked: then it's about the guide being made.
        if (onNew != null) {
            val picked = PlayerRoute.guideId(selected) != null
            guideButton(button, guide, picked, if (picked) Modifier.focusRequester(on) else Modifier, { onPick(PlayerRoute.guideCategory(it.id)) }, onOpenGuide, onNew)
        }
        lists(own.drop(1))
        item(key = "provider") { Chip(picked?.name ?: PROVIDERS, picked != null, if (picked != null) Modifier.focusRequester(on) else Modifier, onClick = onPickProvider) }
    }
}

/** The provider's own lists. Focus starts on the one that's on. */
@Composable
private fun ProviderDialog(categories: List<CategoryEntity>, selected: String?, filter: FilteredCategories?, onToggleFilter: () -> Unit, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val current = remember { FocusRequester() }
    val start = remember { categories.indexOfFirst { it.id == selected }.coerceAtLeast(0) }
    Dialog(onDismissRequest = onDismiss) {
        LazyColumn(
            Modifier.popupPanel().padding(24.dp).width(420.dp).heightIn(max = 440.dp),
            state = rememberLazyListState(start),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(categories, key = { _, c -> c.id }) { i, c ->
                ListItemSurface(c.name, selected = c.id == selected, onClick = { onPick(c.id) }, tags = categoryTags(c.badges), modifier = if (i == start) Modifier.focusRequester(current) else Modifier)
            }
            filterToggle(filter, onToggleFilter)
        }
    }
    LaunchedEffect(Unit) { runCatching { current.requestFocus() } }
}

@Composable
private fun OptionsDialog(channel: LiveChannelEntity, favorite: Boolean, load: suspend (Int) -> List<EpgEntry>, onDismiss: () -> Unit, onPick: (ChannelOption) -> Unit) {
    val guide by produceState<List<EpgEntry>?>(null, channel.streamId) { value = load(channel.streamId) }
    // Complete at once: a row that slips in later moves the one you were about to press.
    val programmes = guide ?: return
    val first = remember { FocusRequester() }
    val now = System.currentTimeMillis() / 1000
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.ignoreHeldKey().popupPanel().padding(20.dp).width(320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
            channelOptions(channel.hasArchive, programmes.isNotEmpty(), programmes.any { now in it.start until it.stop }).forEach { o ->
                ListItemSurface(
                    when (o) {
                        ChannelOption.WATCH -> "Kijken"
                        ChannelOption.FROM_START -> "Vanaf het begin"
                        ChannelOption.GUIDE -> "Gids van deze zender"
                        ChannelOption.FAVORITE -> if (favorite) "Favoriet aanpassen" else "Favoriet maken"
                    },
                    selected = false, onClick = { onPick(o) }, modifier = if (o == ChannelOption.WATCH) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

/** The provider's own lists, behind one filter. */
private const val PROVIDERS = "Per aanbieder"

/**
 * One channel's guide on the right, from now on. The focused programme shows its description, so you
 * can see how the guide names things. OK on what's on now tunes in; OK on something later sets a
 * reminder for just that programme (OK again removes it). Long-press follows the programme (Favorieten ›
 * Programma's). Back or Left closes.
 */
@Composable
private fun GuidePanel(
    channel: LiveChannelEntity,
    load: suspend (Int) -> List<EpgEntry>,
    followed: (String) -> Boolean,
    reminders: Set<String>,
    onWatch: () -> Unit,
    onToggleReminder: (EpgEntry) -> Unit,
    onToggleFollow: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val programmes by produceState<List<EpgEntry>?>(null, channel.streamId) { value = load(channel.streamId) }
    val first = remember { FocusRequester() }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0.4f)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                Modifier.width(560.dp).fillMaxHeight().background(SurfaceColor).padding(start = 24.dp, end = 24.dp, top = SafeArea, bottom = 16.dp)
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key.nativeKeyCode == KeyEvent.KEYCODE_DPAD_LEFT) { onDismiss(); true } else false
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(channel.name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("OK: kijken, of een herinnering voor dit programma · lang indrukken: programma volgen", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                val list = programmes
                when {
                    list == null -> Unit
                    list.isEmpty() -> Text("Geen gids voor deze zender.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                        val zone = ZoneId.systemDefault()
                        // A header where the day changes, so the time column only ever holds a time.
                        list.withIndex().groupBy { Instant.ofEpochSecond(it.value.start).atZone(zone).toLocalDate() }.forEach { (day, rows) ->
                            if (rows.first().index > 0) item(key = "day/$day") { GuideDay(day) }
                            items(rows, key = { it.value.start }) { (i, p) ->
                                GuideRow(
                                    p = p,
                                    time = fmt,
                                    reminded = "${channel.streamId}:${p.start}" in reminders,
                                    follows = followed(p.title),
                                    onClick = { if (p.start <= System.currentTimeMillis() / 1000) onWatch() else onToggleReminder(p) },
                                    onLongClick = { onToggleFollow(p.title) },
                                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(programmes) { if (!programmes.isNullOrEmpty()) runCatching { first.requestFocus() } }
}

private val guideDate = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("nl"))

/** Where the guide crosses midnight: "Morgen · vrijdag 30 oktober" over a line, so the next day reads as a new block. */
@Composable
private fun GuideDay(day: LocalDate) {
    val label = guideDate.format(day).let { if (day == LocalDate.now().plusDays(1)) "Morgen · $it" else it.replaceFirstChar(Char::uppercase) }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(FocusFill))
        Text(label, style = MaterialTheme.typography.titleSmall, color = BrandText, modifier = Modifier.padding(start = 12.dp, top = 10.dp))
    }
}

/**
 * One programme: the start time in its own column ("NU" while it runs, with how far it is), the
 * title, and a bell or eye at the end. The focused row adds its times, length and description.
 */
@Composable
private fun GuideRow(
    p: EpgEntry,
    time: DateTimeFormatter,
    reminded: Boolean,
    follows: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
) {
    val nowSec = System.currentTimeMillis() / 1000
    val running = p.start <= nowSec
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.bar(container = if (running) SurfaceRaised else Color.Transparent),
        border = Focus.outline(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Times in the amber of "NU", a step lighter, so the column reads at a glance.
                Text(
                    if (running) "NU" else time.format(Instant.ofEpochSecond(p.start)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (running) FontWeight.Bold else FontWeight.SemiBold,
                    color = Live,
                    modifier = Modifier.width(64.dp),
                )
                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                // The focused row says when it runs, in the time column's amber, at the end of the title line.
                if (focused) {
                    Text(
                        "${time.format(Instant.ofEpochSecond(p.start))}–${time.format(Instant.ofEpochSecond(p.stop))} · ${(p.stop - p.start) / 60} min",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Live,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                // A bell for a reminder on this programme, an eye when its title is followed.
                when {
                    reminded -> androidx.tv.material3.Icon(Icons.Filled.NotificationsActive, contentDescription = "Herinnering", tint = Live, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                    follows -> androidx.tv.material3.Icon(Icons.Filled.Visibility, contentDescription = "Je volgt dit", tint = Live, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
            }
            if (running) {
                // Quiet, like the channel rows: a hint of how far it is.
                Box(Modifier.padding(start = 64.dp, top = 6.dp).fillMaxWidth().height(1.dp).background(FocusFill)) {
                    Box(Modifier.fillMaxWidth(p.progress(nowSec)).fillMaxHeight().background(Live.copy(alpha = 0.45f)))
                }
            }
            if (focused) {
                // What the player's "i" says too: episode, kind of programme, description, who's in it.
                val quiet = LocalContentColor.current.copy(alpha = 0.7f)
                val indent = Modifier.padding(start = 64.dp, top = 6.dp)
                p.extra?.episodeLine()?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = indent)
                }
                p.extra?.factsLine()?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = indent)
                }
                p.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = indent)
                }
                p.extra?.creditsLine()?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = indent)
                }
            }
        }
    }
}

