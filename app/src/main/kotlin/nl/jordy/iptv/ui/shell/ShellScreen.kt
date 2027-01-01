package nl.jordy.iptv.ui.shell

import nl.jordy.iptv.ui.components.popupPanel
import androidx.compose.foundation.layout.size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import nl.jordy.iptv.data.epg.EpgGuide
import nl.jordy.iptv.data.sync.CatalogSync
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.MovieEnricher
import nl.jordy.iptv.ui.components.AvatarCircle
import nl.jordy.iptv.ui.home.HomeScreen
import javax.inject.Inject
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.Focus
import androidx.compose.runtime.key
import nl.jordy.iptv.ui.components.LocalSpotlight
import nl.jordy.iptv.ui.components.SpotlightBackdrop
import nl.jordy.iptv.ui.components.SpotlightState
import androidx.compose.runtime.CompositionLocalProvider
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.favorites.FavoritesScreen
import nl.jordy.iptv.data.repo.StarterGuide
import nl.jordy.iptv.ui.live.LiveScreen
import nl.jordy.iptv.ui.live.LiveViewModel
import nl.jordy.iptv.ui.search.SearchScreen
import nl.jordy.iptv.ui.settings.SettingsScreen
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.Backdrop
import nl.jordy.iptv.ui.theme.SafeArea
import nl.jordy.iptv.ui.theme.SurfaceColor
import nl.jordy.iptv.ui.theme.TextSecondary
import nl.jordy.iptv.ui.vod.MoviesScreen
import nl.jordy.iptv.ui.vod.SeriesScreen

/** Tabs of the rail. Home is the start tab: the watching profile's own rows. */
enum class Tab(val label: String, val icon: RailIcon) {
    // First, like Google TV: the fastest way into 100k items is one step from the top.
    SEARCH("Zoeken", RailIcon.Search),
    HOME("Home", RailIcon.Home),
    FAVORITES("Favorieten", RailIcon.Heart),
    LIVE("Live TV", RailIcon.Live),
    MOVIES("Films", RailIcon.Film),
    SERIES("Series", RailIcon.Series),
    // Pinned to the bottom of the rail, away from the content tabs.
    SETTINGS("Instellingen", RailIcon.Settings),
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShellScreen(
    onSwitchProfile: () -> Unit,
    onPlay: (PlayerRoute) -> Unit,
    onOpenMovie: (Int) -> Unit,
    onOpenSeries: (Int) -> Unit,
    onRefreshCatalog: () -> Unit,
    onEditProfile: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenGuide: (Long) -> Unit,
    onOpenChannelHealth: () -> Unit,
    onOpenTaste: (series: Boolean) -> Unit,
    onOpenTasteProfile: () -> Unit,
    onLoggedOut: () -> Unit,
    vm: ShellViewModel = hiltViewModel(),
) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    val updating by vm.updating.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var confirmExit by remember { mutableStateOf(false) }
    val railFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val activity = LocalActivity.current
    // Saveable, so returning from the player doesn't yank focus back to the rail.
    var initialFocusDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!initialFocusDone) {
            initialFocusDone = true
            runCatching { railFocus.getValue(tab).requestFocus() }
        }
    }

    // Someone else picked up the remote: start them on their own Home, not on the last one's tab.
    var shownProfile by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(profile?.id) {
        val id = profile?.id ?: return@LaunchedEffect
        if (shownProfile != null && shownProfile != id) {
            tab = Tab.HOME
            runCatching { railFocus.getValue(Tab.HOME).requestFocus() }
        }
        shownProfile = id
    }


    // The rail steps back to icons while you browse, and opens again when focus comes back to it.
    var railOpen by remember { mutableStateOf(true) }
    val railWidth by animateDpAsState(if (railOpen) 176.dp else 64.dp, tween(150, easing = FastOutSlowInEasing), label = "rail")

    // Walking down the rail doesn't build every screen on the way: a tab opens once focus rests on
    // it for a moment, or at once on OK or Right.
    var pendingTab by remember { mutableStateOf<Tab?>(null) }
    LaunchedEffect(pendingTab) {
        val t = pendingTab ?: return@LaunchedEffect
        delay(TAB_SETTLE_MS)
        tab = t
    }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    fun openNow(t: Tab) {
        pendingTab = null
        tab = t
    }

    // From Favorieten to Live TV, to tick channels for a guide. The same view model Live TV gets.
    val live: LiveViewModel = hiltViewModel()
    var arrivedToPick by remember { mutableStateOf(false) }
    fun pickChannels(guideId: Long?) {
        live.startPicking(guideId)
        arrivedToPick = true
        // Before Favorieten goes: its focused button would hand focus to its own tab, which opens it again.
        railFocus.getValue(Tab.LIVE).requestFocus()
        openNow(Tab.LIVE)
    }

    // Back: any tab → Home → "Afsluiten?". Screens handle their own inner Back first.
    BackHandler {
        if (tab != Tab.HOME) {
            pendingTab = null
            tab = Tab.HOME
            // After the frame that removes the old screen: otherwise its focused item disappears
            // afterwards and the rail's focus restorer puts focus back on the old tab.
            scope.launch {
                withFrameNanos { }
                runCatching { railFocus.getValue(Tab.HOME).requestFocus() }
            }
        } else confirmExit = true
    }

    // The look's photo, if it has one: dim, a little of it behind the see-through rail, darkest behind
    // the lists (category names have no surface of their own), fading out towards the right.
    val photo = Backdrop?.let { painterResource(it) }
    val backdrop = if (photo == null) Modifier else Modifier
        .paint(photo, contentScale = ContentScale.Crop, alpha = 0.30f)
        .background(
            Brush.horizontalGradient(
                0f to Background.copy(alpha = 0.55f),
                0.2f to Background.copy(alpha = 0.9f),
                0.55f to Background.copy(alpha = 0.75f),
                1f to Color.Transparent,
            ),
        )
    // Without a photo the picture of what's under focus lies behind the whole screen, rail included.
    val spotlight = remember(tab) { SpotlightState() }
    key(spotlight) { spotlight.Follow() }
    val railColor = if (photo == null) Color.Transparent else SurfaceColor.copy(alpha = 0.55f)
    if (photo == null) SpotlightBackdrop(
        spotlight.current?.backdropUrl, spotlight.current?.ambientUrl, poster = spotlight.current?.poster,
    )
    CompositionLocalProvider(LocalSpotlight provides spotlight) { Row(Modifier.fillMaxSize().then(backdrop)) {
        Column(
            Modifier
                .fillMaxHeight()
                .width(railWidth)
                .background(railColor)
                .padding(start = 12.dp, end = 8.dp, top = TOP, bottom = SafeArea)
                .onFocusChanged { railOpen = it.hasFocus }
                .focusRestorer(railFocus.getValue(tab))
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Who's watching, top left: the switch point. The BUIS logo lives on "Wie kijkt er?".
            profile?.let { ProfileItem(it.name, it.avatar, it.face, railOpen, onSwitchProfile) }
            Spacer(Modifier.height(12.dp))
            Tab.entries.forEach { t ->
                if (t == Tab.SETTINGS) Spacer(Modifier.weight(1f))
                RailItem(
                    t,
                    selected = t == tab,
                    open = railOpen,
                    updating = updating && t == Tab.SETTINGS,
                    onFocus = { pendingTab = t },
                    onClick = { openNow(t) },
                    modifier = Modifier.focusRequester(railFocus.getValue(t)).onPreviewKeyEvent { e ->
                        // Right before the tab has opened: open it, then move into the new content.
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight && tab != t) {
                            openNow(t)
                            scope.launch {
                                withFrameNanos { }
                                focusManager.moveFocus(FocusDirection.Right)
                            }
                            true
                        } else false
                    },
                )
            }
        }
        Box(Modifier.fillMaxSize().padding(top = TOP, end = SafeArea, start = 24.dp)) {
            when (tab) {
                Tab.HOME -> HomeScreen(onPlay = onPlay, onOpenMovie = onOpenMovie, onOpenSeries = onOpenSeries, onOpenTaste = onOpenTaste)
                Tab.LIVE -> LiveScreen(onPlay = onPlay, onOpenGuide = onOpenGuide, arrivedToPick = arrivedToPick, onArrived = { arrivedToPick = false }, vm = live)
                Tab.MOVIES -> MoviesScreen(onOpenMovie = onOpenMovie)
                Tab.SERIES -> SeriesScreen(onOpenSeries = onOpenSeries)
                Tab.FAVORITES -> FavoritesScreen(onPlay = onPlay, onOpenMovie = onOpenMovie, onOpenSeries = onOpenSeries, onOpenGuide = onOpenGuide, onPickChannels = { pickChannels(it?.id) })
                Tab.SEARCH -> SearchScreen(onPlay = onPlay, onOpenMovie = onOpenMovie, onOpenSeries = onOpenSeries)
                Tab.SETTINGS -> SettingsScreen(onRefreshCatalog = onRefreshCatalog, onLoggedOut = onLoggedOut, onEditProfile = onEditProfile, onOpenHistory = onOpenHistory, onOpenChannelHealth = onOpenChannelHealth, onOpenTasteProfile = onOpenTasteProfile)
            }
        }
    } }

    if (confirmExit) {
        ExitDialog(onExit = { confirmExit = false; activity?.finish() }, onDismiss = { confirmExit = false })
    }
}

@HiltViewModel
class ShellViewModel @Inject constructor(profiles: ProfileRepository, enricher: MovieEnricher, catalog: CatalogSync, guide: EpgGuide, starter: StarterGuide) : ViewModel() {
    val profile = profiles.current

    /** The catalog or the guide is being refreshed in the background. */
    val updating = combine(catalog.running, guide.status) { sync, g -> sync || g == EpgGuide.Status.Running }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        // The guide refreshes from MainActivity.onStart; until then channel rows use the short EPG.
        // Film details for the genre filter: resumes where it stopped, then only new films.
        enricher.start()
        viewModelScope.launch { starter.run() }
    }
}

/**
 * Who's watching, at the top of the rail. Unlike the tabs, focusing it does nothing: OK opens
 * "Wie kijkt er?", so switching is Up, OK, (Left/Right), OK.
 */
@Composable
private fun ProfileItem(name: String, avatar: Int, face: Int, open: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.bar(container = androidx.compose.ui.graphics.Color.Transparent),
        border = Focus.outline(50.dp),
    ) {
        Row(Modifier.padding(end = if (open) 16.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            // The full width of the closed rail.
            AvatarCircle(name, avatar, 44.dp, face = face)
            if (open) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

/** Focusing a rail item switches the tab, like the Google TV home screen; OK moves into the content. */
@Composable
private fun RailItem(tab: Tab, selected: Boolean, open: Boolean, updating: Boolean, onFocus: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.choice(selected),
        border = Focus.outline(50.dp),
    ) {
        // Icon and label on one centre line. The selected icon takes the row's light content colour
        // (Unspecified drew the vector's own black).
        Row(Modifier.padding(start = 9.dp, end = if (open) 16.dp else 9.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                androidx.tv.material3.Icon(if (selected) tab.icon.on else tab.icon.off, contentDescription = null, tint = if (selected) androidx.tv.material3.LocalContentColor.current else TextSecondary, modifier = Modifier.padding(horizontal = 1.dp).size(22.dp))
                // Drawn over the corner, so nothing moves when it comes or goes.
                androidx.compose.animation.AnimatedVisibility(updating, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-5).dp), enter = fadeIn(), exit = fadeOut()) { UpdatingMark() }
            }
            if (open) {
                Text(
                    tab.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Medium else null,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/** Something is being refreshed: a small arc going round. Where it is explained, Instellingen, is one press away. */
@Composable
private fun UpdatingMark() {
    val turn = rememberInfiniteTransition(label = "updating").animateFloat(0f, 360f, infiniteRepeatable(tween(1_200, easing = LinearEasing)), label = "turn")
    val color = MaterialTheme.colorScheme.primary
    val behind = Background
    Canvas(Modifier.size(13.dp)) {
        drawCircle(behind)
        val line = 2.dp.toPx()
        val inset = 1.5.dp.toPx() + line / 2
        // Read while drawing: turning composes nothing again.
        drawArc(color, turn.value, 270f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(line, cap = StrokeCap.Round))
    }
}

private const val TAB_SETTLE_MS = 150L

/** 5% of the height, all a tv may cut off; SafeArea (5% of the width) left Home too little room between its rows. */
private val TOP = 28.dp

@Composable
private fun ExitDialog(onExit: () -> Unit, onDismiss: () -> Unit) {
    val stay = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.popupPanel().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text("BUIS afsluiten?", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // Default focus on staying: a stray double Back shouldn't close the app.
                SecondaryButton("Blijven", onDismiss, Modifier.focusRequester(stay))
                PrimaryButton("Afsluiten", onExit)
            }
        }
    }
    LaunchedEffect(Unit) { stay.requestFocus() }
}
