package nl.jordy.iptv.ui.player

import nl.jordy.iptv.ui.PlayerRoute
import nl.jordy.iptv.ui.components.ChannelLogos
import nl.jordy.iptv.ui.components.CornerTurn
import androidx.compose.runtime.SideEffect
import androidx.media3.ui.CaptionStyleCompat
import android.view.accessibility.CaptioningManager
import android.graphics.Typeface
import nl.jordy.iptv.data.settings.SubtitleStyle
import nl.jordy.iptv.ui.theme.PopupSurface
import nl.jordy.iptv.ui.components.popupPanel
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import nl.jordy.iptv.data.xtream.EpgEntry
import nl.jordy.iptv.player.NextUpCard
import nl.jordy.iptv.player.PlayerUiState
import nl.jordy.iptv.player.PlayerViewModel
import nl.jordy.iptv.player.TrackOption
import nl.jordy.iptv.ui.components.creditsLine
import nl.jordy.iptv.ui.components.episodeLine
import nl.jordy.iptv.ui.components.factsLine
import nl.jordy.iptv.ui.components.CornerCard
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.ui.components.CornerFade
import nl.jordy.iptv.ui.components.BottomFade
import nl.jordy.iptv.ui.components.TopFade
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.SecondaryButton
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.filled.SwapHoriz
import nl.jordy.iptv.ui.components.IconButton
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.components.onHoldOk
import nl.jordy.iptv.ui.components.ProgressBar
import nl.jordy.iptv.ui.components.progress
import nl.jordy.iptv.ui.theme.SurfaceRaised
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.height
import coil3.compose.AsyncImage
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.SafeArea
import nl.jordy.iptv.ui.theme.FocusBar
import nl.jordy.iptv.ui.theme.TextOnLight
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.theme.TextSecondary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
private val clockSeconds = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

/** How long the bar stays after the last key while something plays. Paused, it stays. */
private const val BAR_MS = 5_000L

/** How long the bar takes to fade out, so it goes softly instead of all at once. */
private const val BAR_FADE_OUT_MS = 350

/** How long the progress line waits after the last Left/Right before it seeks there. */
private const val SCRUB_SETTLE_MS = 800L

/** How long the "Volgende aflevering" or "Volgend deel" hint shows. */
private const val HINT_MS = 10_000L

/** How long after a pop-up went an OK still counts as meant for it (and is dropped). */
private const val CARD_GRACE_MS = 700L

/** The track list that is open above its button in the bar. */
private enum class Choice { AUDIO, SUBTITLES, VERSIONS }

/**
 * The player. What you steer sits along the edges, so the middle of the picture stays free: at the top
 * the title with info, sound and subtitles, at the bottom the progress line and the playing controls.
 * Two modes, never mixed: without the buttons Up/Down zap (live), Left/Right open the controls on the
 * progress line with the first step taken (a film) or on −10/+10 (live), and OK opens them on
 * play/pause, pausing a film at once; a long OK, with the buttons too, opens the channels as cards ([ChannelCarousel]), a series' episodes
 * ([EpisodeCarousel]) or films like this one ([FilmCarousel]). From then on every arrow
 * moves within the controls: Up from the buttons to the line, Up again to the top. Sound and subtitles
 * open their choices in place, under their button. Only Back leaves, the innermost layer first.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(onExit: () -> Unit, /** Another film takes this one's place. */ onPlayFilm: (PlayerRoute) -> Unit = {}, vm: PlayerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    // Bumping this shows the bar; it hides itself a few seconds after the last key.
    var overlayTick by remember { mutableIntStateOf(1) }
    var overlayVisible by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    // Focus is in the bar's controls (not on the picture), and maybe in a track list above them.
    var controls by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<Choice?>(null) }
    // Live: the programme info or the channel list, opened from the bar.
    var panel by remember { mutableStateOf<Panel?>(null) }
    var focusTarget by remember { mutableStateOf<FocusRequester?>(null) }
    val buttons = remember { ControlFocus() }
    // Where OK can also be held (not in a programme from its start) it acts on release: held, it opens the cards instead ([onHoldOk]). Only a press seen going down counts.
    var okDown by remember { mutableStateOf(false) }
    // A position picked on the progress line, not yet sought to: the bar shows it instead.
    var scrub by remember { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf(vm.player.isPlaying) }
    var playWhenReady by remember { mutableStateOf(vm.player.playWhenReady) }
    // The bar's height, so subtitles and corner cards sit above it instead of under it.
    var barHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    // Paused by the viewer, not by the Pauzemoment or the sleep timer: the bar stays then.
    val paused = !playWhenReady && state.breakSecondsLeft == null && state.sleepSecondsLeft == null && state.error == null

    fun openControls(target: FocusRequester) {
        controls = true
        overlayTick++
        focusTarget = target
    }
    fun closeControls() {
        choice = null
        panel = null
        controls = false
        runCatching { focus.requestFocus() }
    }
    // Back with the bar up: buttons and bar go in one press, the next Back leaves.
    fun hideBar() {
        closeControls()
        overlayVisible = false
    }
    // A Back seen going down while the bar was up: its release hides the bar.
    var backFor by remember { mutableStateOf<BackFor?>(null) }

    // Fast forward keeps the bar up too: the button that stops it stays under the thumb.
    LaunchedEffect(overlayTick, paused, choice, panel, state.speed) {
        overlayVisible = true
        if (paused || choice != null || panel != null || state.speed != null) return@LaunchedEffect
        delay(BAR_MS)
        overlayVisible = false
        if (controls) closeControls()
    }
    // The controls only exist once the bar is composed: try for a few frames.
    LaunchedEffect(focusTarget) {
        val target = focusTarget ?: return@LaunchedEffect
        // One frame first: the buttons only become focusable when `controls` has been composed, and
        // a request before that lands on the row's fallback (play) instead.
        withFrameNanos { }
        for (attempt in 0 until 10) {
            if (runCatching { target.requestFocus() }.getOrDefault(false)) break
            delay(16)
        }
        focusTarget = null
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(scrub) {
        val to = scrub ?: return@LaunchedEffect
        delay(SCRUB_SETTLE_MS)
        vm.seekBy(to - vm.player.currentPosition)
        position = to
        scrub = null
    }
    // A pop-up asks with buttons: while it shows its main choice has focus (one OK = that choice,
    // Back = no), and when it goes, focus goes back to the picture. The sleep timer wins: it stops playback.
    val ownCard = when {
        state.error != null -> null
        state.sleepSecondsLeft != null -> Card.SLEEP
        state.breakSecondsLeft != null -> Card.BREAK
        state.nextUp != null -> Card.NEXT
        state.thumbsSecondsLeft != null -> Card.THUMBS
        else -> null
    }
    // A reminder or bedtime takes the corner from a card that can wait; that one comes back after it.
    val first = ownCard?.goesFirst(nextCounts = state.nextUp?.secondsLeft != null) == true
    val card = ownCard.takeIf { first || !CornerTurn.appCardUp }
    val cardFocus = remember { FocusRequester() }
    var hadCard by remember { mutableStateOf(false) }
    // When a pop-up goes by itself (the countdown ran out) just as OK is pressed, that OK was meant
    // for the pop-up: it must not also pause what comes next.
    var cardGoneAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(card) {
        if (card != null) {
            choice = null
            panel = null
            controls = false
            hadCard = true
            focusTarget = cardFocus
        } else if (hadCard) {
            hadCard = false
            cardGoneAt = android.os.SystemClock.uptimeMillis()
            runCatching { focus.requestFocus() }
        }
    }
    LaunchedEffect(state.error != null) { if (state.error != null && controls) closeControls() }

    val matchFrameRate by vm.matchFrameRate.collectAsStateWithLifecycle()
    MatchFrameRate(vm.player, matchFrameRate, state.fallbackFps)

    // Keep the screen on while something actually plays: without it the Google TV screensaver
    // takes over after its timeout (10 min on the TCL) in the middle of a film. Paused, it may come.
    val view = LocalView.current
    DisposableEffect(vm.player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                view.keepScreenOn = isPlaying
                playing = isPlaying
            }
            override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) { playWhenReady = ready }
        }
        vm.player.addListener(listener)
        view.keepScreenOn = vm.player.isPlaying
        onDispose {
            vm.player.removeListener(listener)
            view.keepScreenOn = false
        }
    }
    // Films, episodes and live programmes watched from the start all show a position. Only while
    // the bar shows: nothing else reads it, and it saves a recomposition every half second.
    LaunchedEffect(overlayVisible) {
        while (overlayVisible) {
            position = vm.player.currentPosition
            duration = vm.player.duration.coerceAtLeast(0)
            delay(500)
        }
    }

    // Home button / screen off: pause and remember the position. Live resumes on return.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> { vm.cancelBreak(); vm.saveNow(); vm.qualityEnd(); vm.player.pause() }
                Lifecycle.Event.ON_START -> if (vm.isLive) vm.resumeLive()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    BackHandler { vm.saveNow(); onExit() }
    // Watching from the start: Back returns to the channel live, a second Back leaves; an episode from Programma's leaves at once.
    BackHandler(enabled = state.catchup != null && !vm.playsEpisode) { vm.backToLive(); overlayTick++ }
    // Declared later, so it wins while the card shows: Back stops the countdown, not the episode.
    BackHandler(enabled = state.nextUp != null) { vm.dismissNextUp() }
    // Back on the break card: no break this time, play on.
    BackHandler(enabled = state.breakSecondsLeft != null) { vm.endBreak() }
    BackHandler(enabled = state.thumbsSecondsLeft != null) { vm.dismissThumbs() }
    // The innermost layer first: the bar with its controls, then the track list above them. Back
    // never leaves while the bar shows. A pop-up keeps its own Back.
    val barUp = overlayVisible && state.error == null && card == null
    val backHidesBar = (controls || barUp) && choice == null && panel == null
    // A list or panel closes back onto the button that opened it.
    fun closeChoice() {
        val from = choice
        choice = null
        focusTarget = when (from) {
            Choice.AUDIO -> buttons.audio
            Choice.VERSIONS -> buttons.versions
            else -> buttons.subtitles
        }
    }
    fun closePanel() {
        val from = panel
        panel = null
        focusTarget = if (from.isCards) buttons.cards else buttons.info
    }
    BackHandler(enabled = controls || barUp) { hideBar() }
    BackHandler(enabled = choice != null) { closeChoice() }
    BackHandler(enabled = panel != null) { closePanel() }
    // Fast forward first: one Back and it plays on from here.
    BackHandler(enabled = state.speed != null) { vm.normalSpeed() }
    LaunchedEffect(state.finished) { if (state.finished) onExit() }

    val live = vm.isLive && state.catchup == null
    val vodCards = when {
        vm.isFilm -> Panel.FILMS
        state.series != null -> Panel.EPISODES
        else -> null
    }
    // What a long OK opens; without a list to zap through there is nothing to choose from.
    val heldCards = if (live) Panel.CHANNELS.takeIf { vm.zapChannels.isNotEmpty() } else vodCards
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            // The same with or without the buttons: else a long OK on play paused. An open list or pop-up keeps its own OK.
            .onHoldOk(
                enabled = {
                    heldCards != null && card == null && state.error == null && choice == null && !panel.isCards &&
                        android.os.SystemClock.uptimeMillis() - cardGoneAt >= CARD_GRACE_MS
                },
            ) {
                vm.userActive()
                panel = heldCards
                openControls(buttons.firstCard)
            }
            // In the controls every key keeps the bar up; the buttons handle the keys themselves.
            .onPreviewKeyEvent { e ->
                // Where Back comes as a key (Android 14 on the tv), focus would spend the first press
                // stepping out of the buttons. Taken here, before focus sees it, it hides the bar at once.
                // The same for an open panel or list: unhandled, Back cleared the focus and left the buttons
                // with none lit. What Back closes is decided on the press and done on the release, once:
                // newer Android also calls the BackHandlers on the press, and then there's nothing left to do.
                if (e.key.nativeKeyCode == KeyEvent.KEYCODE_BACK) {
                    if (e.type == KeyEventType.KeyDown && backFor == null) backFor = when {
                        state.speed != null -> BackFor.SPEED
                        panel != null -> BackFor.PANEL
                        choice != null -> BackFor.CHOICE
                        backHidesBar -> BackFor.BAR
                        else -> null
                    }
                    val target = backFor ?: return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyUp) {
                        backFor = null
                        when (target) {
                            BackFor.SPEED -> vm.normalSpeed()
                            BackFor.PANEL -> if (panel != null) closePanel()
                            BackFor.CHOICE -> if (choice != null) closeChoice()
                            BackFor.BAR -> if (controls || overlayVisible) hideBar()
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (controls && e.type == KeyEventType.KeyDown) {
                    vm.userActive()
                    overlayTick++
                }
                false
            }
            .onKeyEvent { e ->
                val code = e.key.nativeKeyCode
                // The sleep timer's "still watching?": any key answers it and does nothing else.
                if (state.sleepSecondsLeft != null) {
                    vm.userActive()
                    return@onKeyEvent true
                }
                if (controls || card != null) {
                    // Media keys still work; d-pad and OK belong to the focused control. The arrows
                    // never leave the bar (an edge just stops, see [stayIn]): only Back does.
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    return@onKeyEvent when (code) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { vm.togglePause(); true }
                        KeyEvent.KEYCODE_MEDIA_PLAY -> { vm.player.play(); true }
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> { vm.player.pause(); true }
                        // The repeats of the arrow that opened the bar, before its target has focus.
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> focusTarget != null
                        else -> false
                    }
                }
                val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                // On release, as it may be held ([onHoldOk]). Live: opens the controls. Films and episodes: pause.
                if (ok && (live || vodCards != null)) {
                    vm.userActive()
                    if (e.type == KeyEventType.KeyDown) {
                        if (e.nativeKeyEvent.repeatCount == 0) {
                            okDown = android.os.SystemClock.uptimeMillis() - cardGoneAt >= CARD_GRACE_MS
                        }
                    } else if (e.type == KeyEventType.KeyUp) {
                        if (okDown) {
                            // Pausing hands the keys to the controls, on play: OK again plays on.
                            val pausing = !live && vm.player.playWhenReady
                            if (!live) vm.togglePause()
                            if (live || pausing) openControls(buttons.play) else overlayTick++
                        }
                        okDown = false
                    }
                    return@onKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                vm.userActive()
                if (ok && android.os.SystemClock.uptimeMillis() - cardGoneAt < CARD_GRACE_MS) return@onKeyEvent true
                val first = e.nativeKeyEvent.repeatCount == 0
                // Live from the start behaves like a film: pause and scrub.
                val handled = if (live) when (code) {
                    // One zap per press: held, the repeats would flash past half-loaded channels.
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { if (first) vm.zap(+1); true }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { if (first) vm.zap(-1); true }
                    KeyEvent.KEYCODE_LAST_CHANNEL -> { vm.previousChannel(); true }
                    // Sideways lands next to play: on −10, or on +10 when behind live (else there's no forward).
                    KeyEvent.KEYCODE_DPAD_LEFT -> { openControls(buttons.back); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { openControls(if (state.replaying) buttons.forward else buttons.play); true }
                    // The remote's info key: the programme info, in the controls so Back steps out as usual.
                    KeyEvent.KEYCODE_INFO -> { panel = Panel.INFO; openControls(buttons.info); true }
                    else -> false
                } else when (code) {
                    // Pausing hands the keys to the controls, on play: OK again plays on.
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        val pausing = vm.player.playWhenReady
                        vm.togglePause()
                        if (pausing) openControls(buttons.play)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { vm.player.play(); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { vm.player.pause(); openControls(buttons.play); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { vm.seekBy(-10_000); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { vm.seekBy(30_000); true }
                    // The bar opens on the progress line with the first step already taken; held, the
                    // line takes the repeats and steps faster.
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val length = vm.player.duration
                        if (length > 0) {
                            val step = if (code == KeyEvent.KEYCODE_DPAD_RIGHT) 10_000L else -10_000L
                            scrub = (vm.player.currentPosition + step).coerceIn(0, length)
                            openControls(buttons.scrub)
                        } else openControls(buttons.play)
                        true
                    }
                    // In the credits Down is already on the next episode: Down, OK.
                    KeyEvent.KEYCODE_DPAD_DOWN -> { openControls(if (state.nearEnd) buttons.next else buttons.play); true }
                    KeyEvent.KEYCODE_DPAD_UP -> { openControls(buttons.play); true }
                    // Films and episodes: their details, like the programme info on live.
                    KeyEvent.KEYCODE_INFO -> { if (state.vodInfo != null) { panel = Panel.INFO; openControls(buttons.info) }; true }
                    else -> false
                }
                if (handled) overlayTick++
                handled
            }
            .focusable(),
    ) {
        val presentation = rememberPresentationState(vm.player)
        PlayerSurface(
            player = vm.player,
            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
            modifier = Modifier.fillMaxSize().resizeWithContentScale(ContentScale.Fit, presentation.videoSizeDp),
        )
        // The cards stand on their own, over the whole picture.
        val barShows = overlayVisible && state.error == null && !panel.isCards
        val lift = with(density) { if (barShows) barHeight.toDp() else 0.dp }
        SideEffect { CornerTurn.player(vm, first, lift) }
        DisposableEffect(vm) { onDispose { CornerTurn.playerGone(vm) } }
        val subtitleStyle by vm.subtitleStyle.collectAsStateWithLifecycle()
        Subtitles(vm.player, subtitleStyle, lift, Modifier.fillMaxSize())

        if (state.buffering && state.error == null) {
            if (state.reconnecting) {
                // This can stand still over a bright picture for a while, so it gets a box.
                Text(
                    if (vm.isLive) "Zender weggevallen, opnieuw verbinden…" else "Verbinding weggevallen, opnieuw verbinden…",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.align(Alignment.Center).popupPanel().padding(horizontal = 24.dp, vertical = 16.dp),
                )
            } else Text("Laden…", style = MaterialTheme.typography.titleLarge, color = TextSecondary, modifier = Modifier.align(Alignment.Center))
        }

        state.error?.let { error ->
            Column(Modifier.align(Alignment.Center).popupPanel().padding(32.dp).width(640.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(state.title, style = MaterialTheme.typography.headlineMedium)
                Text(error, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                val retry = remember { FocusRequester() }
                PrimaryButton("Opnieuw proberen", vm::retry, Modifier.focusRequester(retry))
                // A channel that won't play here may play in another category: the best bet, one press away.
                state.versions.withIndex().firstOrNull { it.index != state.versionPlaying }?.let { (_, v) ->
                    SecondaryButton("Probeer ${v.label}", { vm.playVersion(v.streamId) })
                }
                LaunchedEffect(error) { retry.requestFocus() }
            }
        }

        AnimatedVisibility(
            visible = barShows,
            enter = fadeIn(),
            exit = fadeOut(tween(BAR_FADE_OUT_MS)),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Fading out, the bar keeps its row of buttons: dropping it at once made the bar collapse
            // before the fade could be seen.
            val leaving = transition.targetState == EnterExitState.PostExit
            val rowShown = remember { booleanArrayOf(controls) }
            if (!leaving) rowShown[0] = controls
            PlayerBar(
                state = state,
                live = live,
                vodCards = vodCards,
                onBottomHeight = { barHeight = it },
                catchup = state.catchup,
                position = position,
                duration = duration,
                playing = playWhenReady,
                controls = if (leaving) rowShown[0] else controls,
                choice = choice,
                scrub = scrub,
                onScrub = { scrub = it },
                buttons = buttons,
                onChoice = { c ->
                    // One thing open under the top row at a time.
                    panel = null
                    choice = c
                    focusTarget = buttons.firstChoice
                },
                panel = panel,
                // The info toggles in place; the channel list takes focus, on the channel playing.
                onPanel = onPanel@{ p ->
                    if (p == Panel.CHANNELS && vm.zapChannels.isEmpty()) return@onPanel
                    panel = if (panel == p) null else p
                    if (p.isCards) focusTarget = buttons.firstCard
                },
                actions = BarActions(
                    back = { if (live) vm.replay() else vm.seekBy(-10_000) },
                    playPause = vm::togglePause,
                    play = { vm.player.play() },
                    forward = { vm.seekBy(10_000) },
                    restart = { if (live) vm.watchFromStart() else { vm.seekBy(-vm.player.currentPosition); position = 0 } },
                    toLive = { if (state.catchup != null) vm.backToLive() else vm.goLive() },
                    seekTo = { to -> vm.seekBy(to - vm.player.currentPosition); position = to },
                    speed = vm::cycleSpeed,
                    next = { if (vm.isFilm) { closeControls(); vm.playNextPart(onPlayFilm) } else vm.playNextNow() },
                    audio = { i -> vm.selectAudio(i); choice = null; focusTarget = buttons.audio },
                    subtitle = { i -> vm.selectSubtitle(i); choice = null; focusTarget = buttons.subtitles },
                    // The list stays open on the version now playing, so "Voortaan deze versie" is right there.
                    version = { i -> state.versions.getOrNull(i)?.let { vm.playVersion(it.streamId) }; focusTarget = buttons.firstChoice },
                    // The list stays open, so the change shows on the line being said.
                    subtitleLook = listOf("Grootte: ${subtitleStyle.size.label}" to vm::nextSubtitleSize, "Lettertype: ${subtitleStyle.font.label}" to vm::nextSubtitleFont),
                    keepVersion = { vm.keepVersion(); choice = null; focusTarget = buttons.versions },
                ),
            )
        }

        AnimatedVisibility(visible = panel == Panel.CHANNELS, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            val favorites by vm.favoriteChannels.collectAsStateWithLifecycle()
            ChannelCarousel(
                channels = vm.zapChannels,
                current = vm.currentChannelIndex,
                favorites = favorites,
                focus = buttons.firstCard,
                load = vm::nowAndNext,
                onPick = { i -> vm.tune(i); closeControls(); overlayTick++ },
            )
        }

        AnimatedVisibility(visible = panel == Panel.EPISODES, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            val positions by vm.episodePositions.collectAsStateWithLifecycle(emptyMap())
            EpisodeCarousel(
                series = state.series.orEmpty(),
                episodes = vm.seriesEpisodes,
                current = vm.currentEpisodeIndex,
                positions = positions,
                focus = buttons.firstCard,
                onPick = { i -> vm.playEpisode(i); closeControls(); overlayTick++ },
            )
        }

        AnimatedVisibility(visible = panel == Panel.FILMS, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            val films by vm.moreLike.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.loadMoreLike() }
            FilmCarousel(films, buttons.firstCard, vm::filmDetails, onPick = { f -> closeControls(); overlayTick++; vm.playFilm(f, onPlayFilm) })
        }

        // The credits probably run: say once, without taking the keys, that the next episode or part is a press away.
        var hint by remember { mutableStateOf(false) }
        LaunchedEffect(state.nearEnd) {
            hint = state.nearEnd
            delay(HINT_MS)
            hint = false
        }
        if (hint && card == null && !CornerTurn.appCardUp && !barShows && state.error == null) Row(
            Modifier.align(Alignment.BottomEnd).padding(SafeArea).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp)).padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Omlaag", tint = TextPrimary, modifier = Modifier.size(24.dp))
            Text(state.nextPart?.let { "Volgend deel: $it" } ?: "Volgende aflevering", style = MaterialTheme.typography.bodyLarge)
        }

        // One card at a time, in the corner every card uses, above the bar when that shows. The key
        // that was down when it came (a seek, a pause) must not also press its button.
        val corner = Modifier.align(Alignment.BottomEnd)
            .padding(start = SafeArea, end = SafeArea, top = SafeArea, bottom = maxOf(SafeArea, lift + 16.dp))
            .ignoreHeldKey()
            .stayIn()
        // The thumbs end the film: nothing left to watch behind them, so they get the middle and a dimmed picture.
        val middle = Modifier.align(Alignment.Center).ignoreHeldKey().stayIn()
        if (card == Card.THUMBS) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)))
        // The bar's fade behind a card when the bar is hidden; with the bar, its own fade is there already.
        else if (card != null && !barShows) CornerFade()
        when (card) {
            Card.SLEEP -> SleepCard(state.sleepSecondsLeft ?: 0, cardFocus, vm::userActive, corner)
            Card.BREAK -> BreakCard(state.breakSecondsLeft ?: 0, cardFocus, vm::endBreak, corner)
            Card.NEXT -> state.nextUp?.let { NextEpisodeCard(it, cardFocus, vm::playNextNow, vm::dismissNextUp, corner) }
            Card.THUMBS -> state.thumbsSecondsLeft?.let { ThumbsCard(cardFocus, vm::rateFilm, middle) }
            null -> Unit
        }
    }
}

internal enum class Card { SLEEP, BREAK, NEXT, THUMBS }

/** Acts by itself within a minute, so it can't wait behind a reminder. A break lasts minutes and "Kijk je nog?" has no clock. */
internal fun Card.goesFirst(nextCounts: Boolean) = when (this) {
    Card.SLEEP, Card.THUMBS -> true
    Card.NEXT -> nextCounts
    Card.BREAK -> false
}

private enum class Panel { INFO, CHANNELS, EPISODES, FILMS }

private val Panel.label get() = if (this == Panel.FILMS) "Meer zoals deze" else "Afleveringen"

/** The cards that take the whole screen, without the bar. */
private val Panel?.isCards get() = this != null && this != Panel.INFO

/** Focus can move inside this group but not out of it: a row of choices has edges, not exits. */
private fun Modifier.stayIn() = focusProperties { onExit = { cancelFocusChange() } }.focusGroup()

/** Like [stayIn], but only the row's ends stop; Up and Down go to [up] and [down], not to whatever is nearest. */
private fun Modifier.controlRow(up: FocusRequester? = null, down: FocusRequester? = null) = focusProperties {
    onExit = {
        when (requestedFocusDirection) {
            FocusDirection.Left, FocusDirection.Right -> cancelFocusChange()
            FocusDirection.Up -> if (up != null) up.requestFocus() else cancelFocusChange()
            FocusDirection.Down -> if (down != null) down.requestFocus() else cancelFocusChange()
            else -> Unit
        }
    }
}.focusGroup()

/** Focus handles of the bar's buttons, so a key can land on the right one. */
private class ControlFocus {
    val play = FocusRequester()
    val back = FocusRequester()
    val forward = FocusRequester()
    /** The next episode. */
    val next = FocusRequester()
    /** The progress line, where Left/Right in a film land. */
    val scrub = FocusRequester()
    val audio = FocusRequester()
    val subtitles = FocusRequester()
    val versions = FocusRequester()
    /** The selected entry of the open track list. */
    val firstChoice = FocusRequester()
    val info = FocusRequester()
    /** The button that opens the cards: the channel's logo, a series' episodes or "Meer zoals deze". */
    val cards = FocusRequester()
    /** The cards, as a whole. */
    val firstCard = FocusRequester()
}

private class BarActions(
    val back: () -> Unit,
    val playPause: () -> Unit,
    /** Play, whatever it was doing: OK on the progress line. */
    val play: () -> Unit,
    val forward: () -> Unit,
    val restart: () -> Unit,
    /** Fast forward with the picture on, a step faster each press. */
    val speed: () -> Unit,
    val next: () -> Unit,
    val toLive: () -> Unit,
    /** To a position picked on the progress line. */
    val seekTo: (Long) -> Unit,
    val audio: (Int) -> Unit,
    val subtitle: (Int?) -> Unit,
    /** Live: play another version of the channel, by its index in [PlayerUiState.versions]. */
    val version: (Int) -> Unit,
    val keepVersion: () -> Unit,
    /** Under the subtitles: how they look, each with the step to the next. */
    val subtitleLook: List<Pair<String, () -> Unit>>,
)

/**
 * The control surface, along the edges of the picture over two fades. At the top what's on, with info,
 * other versions, sound and subtitles at the right; their lists open right under them. At the bottom the
 * progress line between its times, under it the playing controls at the left and where to go next at the
 * right (the next episode, or the channel list). Places never change: what can't be used now dims and is
 * skipped by focus.
 */
@Composable
private fun PlayerBar(
    state: PlayerUiState,
    live: Boolean,
    /** The cards a film or episode opens; null in live. */
    vodCards: Panel?,
    onBottomHeight: (Int) -> Unit,
    catchup: EpgEntry?,
    position: Long,
    duration: Long,
    playing: Boolean,
    controls: Boolean,
    choice: Choice?,
    scrub: Long?,
    onScrub: (Long?) -> Unit,
    buttons: ControlFocus,
    onChoice: (Choice) -> Unit,
    panel: Panel?,
    onPanel: (Panel) -> Unit,
    actions: BarActions,
) {
    // Where the open list's button sits, to put the list right under it.
    var audioX by remember { mutableFloatStateOf(0f) }
    var subtitlesX by remember { mutableFloatStateOf(0f) }
    var versionsX by remember { mutableFloatStateOf(0f) }
    var barX by remember { mutableFloatStateOf(0f) }
    var barWidth by remember { mutableIntStateOf(0) }
    val shown = scrub ?: position
    val programme = catchup ?: state.now?.takeIf { live }
    // A film or a programme from the start can be scrubbed.
    val scrubs = !live && duration > 0
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.TopStart).fillMaxWidth()
                .background(TopFade)
                .padding(start = SafeArea, end = SafeArea, top = EdgePadding, bottom = SafeArea)
                .onGloballyPositioned { barX = it.positionInRoot().x; barWidth = it.size.width },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(programme?.title ?: state.series ?: state.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row {
                        if (live || catchup != null) state.channelNumber?.let { Text("$it  ", style = MaterialTheme.typography.bodyLarge, color = Live) }
                        val line = if (live || catchup != null) listOfNotNull(
                            state.title.takeIf { programme != null },
                            if (catchup != null) "Vanaf begin" else null,
                            // How far behind the provider this channel plays (Instellingen → Kijken → Live-vertraging).
                            state.liveDelay?.takeIf { catchup == null }?.let { "Live-vertraging $it" },
                        ).joinToString("  ·  ") else state.vodInfo?.heading.orEmpty()
                        if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (controls) Row(
                    Modifier.controlRow(down = if (scrubs) buttons.scrub else buttons.play).ignoreHeldKey(),
                    horizontalArrangement = Arrangement.spacedBy(GroupGap), verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(
                        Icons.Filled.Info, "Programma-info", { onPanel(Panel.INFO) },
                        Modifier.focusRequester(buttons.info), active = panel == Panel.INFO, available = live || state.vodInfo != null,
                    )
                    // The same channel from another category or in another quality, for when this one hiccups.
                    if (live) ControlButton(
                        Icons.Filled.SwapHoriz, "Andere versie", { onChoice(Choice.VERSIONS) },
                        Modifier.focusRequester(buttons.versions).onGloballyPositioned { versionsX = it.positionInRoot().x + it.size.width / 2f },
                        active = choice == Choice.VERSIONS || !state.versionKept, available = state.versions.size > 1,
                    )
                    ControlButton(
                        Icons.Filled.Audiotrack, "Geluid", { onChoice(Choice.AUDIO) },
                        Modifier.focusRequester(buttons.audio).onGloballyPositioned { audioX = it.positionInRoot().x + it.size.width / 2f },
                        active = choice == Choice.AUDIO,
                    )
                    ControlButton(
                        Icons.Filled.Subtitles, "Ondertitels", { onChoice(Choice.SUBTITLES) },
                        Modifier.focusRequester(buttons.subtitles).onGloballyPositioned { subtitlesX = it.positionInRoot().x + it.size.width / 2f },
                        active = choice == Choice.SUBTITLES || state.subtitleSelected != null,
                    )
                }
            }
            // On the same fade, which grows with it, instead of a box over the picture.
            if (panel == Panel.INFO) ProgrammeInfo(state, Modifier)
            if (choice == Choice.VERSIONS) TrackList(
                options = state.versions.mapIndexed { i, v -> TrackOption(listOfNotNull(v.label, v.note).joinToString(" · "), 0, i) },
                selected = state.versionPlaying,
                offLabel = null,
                emptyLabel = "Geen andere versies",
                anchorPx = versionsX - barX,
                barWidthPx = barWidth,
                first = buttons.firstChoice,
                onPick = { i -> i?.let(actions.version) },
                width = 520.dp,
                // Room for a channel's usual handful of versions and the row under them, without scrolling.
                maxHeight = 340.dp,
                extra = if (state.versionKept) emptyList() else listOf("Voortaan deze versie" to actions.keepVersion),
            ) else choice?.let { c ->
                TrackList(
                    options = if (c == Choice.AUDIO) state.audio else state.subtitles,
                    selected = if (c == Choice.AUDIO) state.audioSelected else state.subtitleSelected,
                    // Subtitles start with "Uit"; audio has nothing to switch off.
                    offLabel = if (c == Choice.SUBTITLES) "Uit" else null,
                    emptyLabel = if (c == Choice.AUDIO) "Standaard" else "Geen ondertitels",
                    anchorPx = (if (c == Choice.AUDIO) audioX else subtitlesX) - barX,
                    barWidthPx = barWidth,
                    first = buttons.firstChoice,
                    onPick = { i -> if (c == Choice.AUDIO) i?.let(actions.audio) else actions.subtitle(i) },
                    extra = if (c == Choice.SUBTITLES && state.subtitles.isNotEmpty()) actions.subtitleLook else emptyList(),
                    languages = true,
                )
            }
        }

        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .onSizeChanged { onBottomHeight(it.height) }
                .background(BottomFade)
                .padding(start = SafeArea, end = SafeArea, top = SafeArea, bottom = EdgePadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.replayHint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Live) }
            state.subtitleNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            // Start and end at the ends of the line: guide times, or zero and length. Where you are stands above the knob.
            val times = when {
                programme != null -> clock.format(Instant.ofEpochSecond(programme.start)) to clock.format(Instant.ofEpochSecond(programme.stop))
                scrubs -> formatTime(0) to formatTime(duration)
                else -> null
            }
            val fraction = when {
                live -> state.now?.let { (System.currentTimeMillis() / 1000 - it.start).toFloat() / (it.stop - it.start).coerceAtLeast(1) }
                duration > 0 -> shown.toFloat() / duration
                else -> null
            }
            // With seconds: a step is ten of them.
            val at = if (programme != null) clockSeconds.format(Instant.ofEpochSecond(programme.start + shown / 1000)) else formatTime(shown)
            if (fraction != null) Row(if (scrubs) Modifier.padding(top = 14.dp) else Modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                times?.let { Text(it.first, style = MaterialTheme.typography.bodyLarge) }
                Box(Modifier.weight(1f)) {
                    if (scrubs) ScrubLine(
                        fraction = fraction,
                        time = at,
                        enabled = controls,
                        onStep = { forward, held ->
                            val step = when { held < 8 -> 10_000L; held < 24 -> 30_000L; else -> 120_000L }
                            onScrub(((scrub ?: position) + if (forward) step else -step).coerceIn(0, duration))
                        },
                        // OK on the line: go there and play, also when it was paused (no detour to the play button).
                        onPick = { scrub?.let(actions.seekTo); onScrub(null); actions.play() },
                        modifier = Modifier.focusRequester(buttons.scrub).focusProperties { up = buttons.subtitles; down = buttons.play },
                    ) else ProgressBar(fraction, thickness = 3.dp)
                }
                times?.let { Text(it.second, style = MaterialTheme.typography.bodyLarge, color = TextSecondary) }
            }

            // Without the controls the arrows steer the picture, so no buttons show.
            if (controls) Row(
                Modifier.fillMaxWidth().controlRow(up = if (scrubs) buttons.scrub else buttons.subtitles).ignoreHeldKey(),
                horizontalArrangement = Arrangement.spacedBy(GroupGap), verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlButton(Icons.Filled.Replay10, "10 seconden terug", actions.back, Modifier.focusRequester(buttons.back))
                ControlButton(
                    if (playing && state.speed == null) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pauze" else "Afspelen", actions.playPause,
                    Modifier.focusRequester(buttons.play).size(PlaySize),
                )
                // Live, forward only exists behind live.
                ControlButton(Icons.Filled.Forward10, "10 seconden vooruit", actions.forward, Modifier.focusRequester(buttons.forward), available = !live || state.replaying)
                if (!live) ControlButton(Icons.Filled.FastForward, "Versneld vooruit", actions.speed, active = state.speed != null)
                // Back to live when behind it, else from the start (a film always can).
                if (state.replaying || catchup != null) ControlButton(Icons.Filled.LiveTv, "Terug naar live", actions.toLive)
                else ControlButton(Icons.Filled.RestartAlt, "Vanaf begin", actions.restart, available = !live || state.canRestart)
                state.speed?.let { Text("$it× · Terug: gewoon verder", style = MaterialTheme.typography.bodyLarge, color = Live) }
                Spacer(Modifier.weight(1f))
                // The channel's logo opens the channel list, like NLZiet's.
                if (live) ChannelButton(ChannelLogos.of(state.title, state.logoUrl), state.title, { onPanel(Panel.CHANNELS) }, Modifier.focusRequester(buttons.cards))
                else if (vodCards != null) ControlButton(Icons.Filled.VideoLibrary, vodCards.label, { onPanel(vodCards) }, Modifier.focusRequester(buttons.cards))
                if (state.nextCode != null || state.nextPart != null) SecondaryButton(if (state.nextPart != null) "Volgend deel" else "Volgende aflevering", actions.next, Modifier.focusRequester(buttons.next))
            }
            // Only the long OK can't be seen, so live says it.
            else if (live) Hints(Hint(text = "Lang OK  Zenders"))
            else if (vodCards != null) Hints(Hint(text = "Lang OK  ${vodCards.label}"))
        }
    }
}

/** From the screen's top and bottom edge to the first line there. */
private val EdgePadding = 28.dp

/** What a Back press ends: fast forward, the open panel, the open list, or the bar. */
private enum class BackFor { SPEED, PANEL, CHOICE, BAR }

/** Space between the round buttons. */
private val GroupGap = 12.dp

/** Play/pause, bigger than the rest: where the eye and the focus start. */
private val PlaySize = 52.dp

/**
 * The progress line, focusable in the controls: Left/Right move a picked position (bigger steps the
 * longer the key is held), which is sought to on OK or once the keys rest. Focused, it thickens and
 * shows a knob, so it's clear the arrows now move the position. [time] is that position, above it: "41:20", or "20:17:20"
 * in a programme watched back.
 */
@Composable
private fun ScrubLine(fraction: Float, time: String, enabled: Boolean, onStep: (forward: Boolean, held: Int) -> Unit, onPick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(18.dp)
            .focusProperties { canFocus = enabled }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                val code = e.key.nativeKeyCode
                // On release, like the buttons: held, OK opens the cards.
                if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                    if (e.type == KeyEventType.KeyUp) onPick()
                    return@onKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { onStep(false, e.nativeKeyEvent.repeatCount); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { onStep(true, e.nativeKeyEvent.repeatCount); true }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val f = fraction.coerceIn(0f, 1f)
        ProgressBar(f, thickness = if (focused) 6.dp else 3.dp)
        if (focused) Box(Modifier.offset(x = maxWidth * f - 9.dp).size(18.dp).background(TextPrimary, CircleShape))
        Text(
            time,
            style = MaterialTheme.typography.bodyLarge, fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal, color = TextPrimary, maxLines = 1,
            // Centred on the knob, but never past the ends of the line; it takes no room, so the line stays put.
            modifier = Modifier.layout { m, c ->
                val text = m.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
                layout(0, 0) { text.place((c.maxWidth * f - text.width / 2f).roundToInt().coerceIn(0, (c.maxWidth - text.width).coerceAtLeast(0)), -text.height - 8.dp.roundToPx()) }
            },
        )
    }
}

/** A control in the bar: the round icon button of every pop-up. Not available now, it stays in its place, dimmed, and focus skips it. */
@Composable
private fun ControlButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** On (subtitles) or open: the icon turns the "selected" blue. */
    active: Boolean = false,
    available: Boolean = true,
) = IconButton(
    icon, label, onClick,
    modifier.focusProperties { canFocus = available }.alpha(if (available) 1f else 0.35f),
    tint = if (active) ({ BrandText }) else null,
)

/**
 * Audio or subtitle tracks, right under the button that opened it: the pop-up surface
 * with rows that focus like Instellingen, a check at the current one. OK picks and closes it; Back closes it.
 */
@Composable
private fun TrackList(
    options: List<TrackOption>,
    selected: Int?,
    offLabel: String?,
    emptyLabel: String,
    anchorPx: Float,
    barWidthPx: Int,
    first: FocusRequester,
    onPick: (Int?) -> Unit,
    width: Dp = 320.dp,
    maxHeight: Dp = 280.dp,
    /** More rows, each with its own action: under the options, or above them for [languages]. */
    extra: List<Pair<String, () -> Unit>> = emptyList(),
    /** A list of languages can be long: Dutch and English come first, so they and [extra] stay close. */
    languages: Boolean = false,
) {
    val density = LocalDensity.current
    val widthPx = with(density) { width.toPx() }
    // Centred on the button, kept inside the bar.
    val x = (anchorPx - widthPx / 2).coerceIn(0f, (barWidthPx - widthPx).coerceAtLeast(0f))
    // (label, index, online): index null is "off"; an empty list still gets one row, so focus has a place.
    val extras = extra.mapIndexed { i, e -> Triple(e.first, EXTRA - i, false) }
    val rows = buildList<Triple<String, Int?, Boolean>> {
        if (languages) addAll(extras)
        offLabel?.let { add(Triple(it, null, false)) }
        val order = if (languages) languageOrder(options.map { it.label }) else options.indices.toList()
        order.forEach { i -> add(Triple(options[i].label, i, options[i].online)) }
        if (offLabel == null && options.isEmpty()) add(Triple(emptyLabel, null, false))
        if (!languages) addAll(extras)
    }
    val current = rows.indexOfFirst { it.second == selected }.coerceAtLeast(0)
    Column(
        Modifier
            .offset { IntOffset(x.roundToInt(), 0) }
            .width(width)
            .heightIn(max = maxHeight)
            // The pop-up surface, outlined so it stands apart from the bar it opens in.
            .popupPanel(PopupSurface)
            .padding(8.dp)
            .verticalScroll(rememberScrollState())
            .stayIn(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        rows.forEachIndexed { i, (label, index, online) ->
            Surface(
                onClick = { if (index != null && index <= EXTRA) extra[EXTRA - index].second() else onPick(index) },
                modifier = Modifier.fillMaxWidth().then(if (i == current) Modifier.focusRequester(first) else Modifier),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = TextPrimary,
                    focusedContainerColor = FocusBar,
                    focusedContentColor = TextOnLight,
                    pressedContainerColor = FocusBar,
                    pressedContentColor = TextOnLight,
                ),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // From OpenSubtitles, not from the stream.
                    if (online) Icon(Icons.Filled.Language, contentDescription = "Online", tint = LocalContentColor.current, modifier = Modifier.padding(end = 10.dp).size(20.dp))
                    Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (i == current) Icon(Icons.Filled.Check, contentDescription = "Gekozen", tint = LocalContentColor.current, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** Positions of [labels] with Dutch first, then English, the rest as the stream has them. */
internal fun languageOrder(labels: List<String>): List<Int> = labels.indices.sortedBy {
    when {
        labels[it].startsWith("Nederlands") -> 0
        labels[it].startsWith("Engels") -> 1
        else -> 2
    }
}

/** [TrackList]'s row index for its first extra row; the next ones count down. */
private const val EXTRA = -2

/** A key hint that isn't a control: icons, sometimes a word (a channel name). */
private class Hint(vararg val icons: ImageVector, val text: String? = null)

@Composable
private fun Hints(vararg hints: Hint) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { h ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                h.icons.forEach { Icon(it, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(26.dp)) }
                h.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** Over the end credits: what's next. One OK plays it; the stop button (or Back) stays here. */
@Composable
private fun NextEpisodeCard(card: NextUpCard, main: FocusRequester, onPlay: () -> Unit, onStop: () -> Unit, modifier: Modifier) {
    CornerCard(
        label = card.secondsLeft?.let { "Volgende aflevering over $it s" } ?: "Kijk je nog?",
        title = card.title,
        modifier = modifier,
        // The same amber countdown as every other card that goes on by itself.
    ) {
        PrimaryButton(if (card.secondsLeft == null) "Volgende aflevering" else "Nu kijken", onPlay, Modifier.focusRequester(main), large = true)
        IconButton(Icons.Filled.Stop, "Stoppen", onStop, large = true)
    }
}

/** Pauzemoment, over the paused picture: toilet, drink, snack, and when it goes on. */
@Composable
private fun BreakCard(secondsLeft: Int, main: FocusRequester, onEnd: () -> Unit, modifier: Modifier) {
    CornerCard(
        label = "Pauze · verder over ${formatTime(secondsLeft * 1000L)}",
        title = "Even plassen, drinken of iets pakken",
        modifier = modifier,
    ) {
        PrimaryButton("Verder", onEnd, Modifier.focusRequester(main), large = true)
        IconButton(Icons.Filled.SkipNext, "Overslaan", onEnd, large = true)
    }
}

/**
 * Compose has no subtitle renderer yet: Media3's own view, fed with the player's cues. [lift]
 * raises the text above the bar while it shows, so the two never overlap. The view itself gets
 * shorter: many subtitle formats place cues at a fixed fraction of the height, which ignores padding.
 */
@OptIn(UnstableApi::class)
@Composable
private fun Subtitles(player: Player, style: SubtitleStyle, lift: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember { SubtitleView(context).apply {
            // A file can bring its own text sizes, making one film's lines bigger than the next one's.
            setApplyEmbeddedFontSizes(false)
        }
    }
    LaunchedEffect(style) {
        // The tv's own caption settings give the text colour and size. Never a box behind the text:
        // a black outline keeps it readable on a light picture.
        val tv = context.getSystemService(CaptioningManager::class.java)?.takeIf { it.isEnabled }
        val base = tv?.let { CaptionStyleCompat.createFromCaptionStyle(it.userStyle) } ?: CaptionStyleCompat.DEFAULT
        val font = style.font.family?.let { Typeface.create(it, if (style.font.bold) Typeface.BOLD else Typeface.NORMAL) } ?: base.typeface
        view.setStyle(CaptionStyleCompat(base.foregroundColor, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, font))
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * (tv?.fontScale ?: 1f) * style.size.factor)
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) = view.setCues(cueGroup.cues)
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    AndroidView({ view }, modifier.padding(bottom = lift))
}

/** The channel's logo as the bar's last button: a wide rounded plate, so a logo fits, focusable like the round ones. */
@Composable
private fun ChannelButton(
    logoUrl: String?,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp).width(40.dp * 16 / 9),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = Focus.SCALE),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SurfaceRaised,
            contentColor = TextSecondary,
            focusedContainerColor = FocusBar,
            focusedContentColor = TextOnLight,
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Not behind the logo: that one is see-through.
            var noLogo by remember(logoUrl) { mutableStateOf(logoUrl == null) }
            if (noLogo) Text(name.take(2).uppercase(), style = MaterialTheme.typography.labelLarge)
            else {
                AsyncImage(model = logoUrl, contentDescription = "Zenders", contentScale = ContentScale.Fit, onError = { noLogo = true }, modifier = Modifier.fillMaxSize().padding(6.dp))
            }
        }
    }
}

/**
 * NLZiet's "i", at the top of the bar: what the rest of the bar doesn't say. The bar already has the programme, its times and
 * the progress, so this is the time left, the episode, what kind of programme it is, the description, who's in it and
 * what's next. Lines the guide has nothing for are left out. Only to read; Back or the button again closes it.
 */
@Composable
private fun ProgrammeInfo(state: PlayerUiState, modifier: Modifier) {
    Column(
        modifier.width(760.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.vodInfo?.let { info ->
            VodInfoLines(info)
            return@Column
        }
        val now = state.now
        if (now == null) {
            Text("Geen gids voor deze zender.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@Column
        }
        val extra = now.extra
        val left = ((now.stop - System.currentTimeMillis() / 1000) / 60).coerceAtLeast(0)
        Text("Nog $left min · ${(now.stop - now.start) / 60} min in totaal", style = MaterialTheme.typography.bodyLarge, color = Live)
        extra?.episodeLine()?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        extra?.factsLine()?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        val description = now.description?.takeIf { it.isNotBlank() }
        when {
            description != null -> Text(description, style = MaterialTheme.typography.bodyLarge, maxLines = 7, overflow = TextOverflow.Ellipsis)
            extra?.subtitle == null -> Text("Geen beschrijving in de gids.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        extra?.creditsLine()?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        state.next?.let { Text("Straks ${clock.format(Instant.ofEpochSecond(it.start))}  ${it.title}", style = MaterialTheme.typography.bodyLarge, color = TextSecondary) }
    }
}

/** A film's or episode's "i": the episode, year · rating · genre, the plot, who's in it. */
@Composable
private fun VodInfoLines(info: nl.jordy.iptv.player.VodInfo) {
    info.heading?.let { Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    nl.jordy.iptv.ui.detail.facts(info.year, info.rating, info.genre, null).joinToString(" · ")
        .replace(nl.jordy.iptv.ui.detail.RATING_MARK, "★ ").ifEmpty { null }
        ?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Live) }
    Text(
        info.plot ?: "Geen beschrijving bekend.",
        style = MaterialTheme.typography.bodyLarge, color = if (info.plot == null) TextSecondary else Color.Unspecified,
        maxLines = 7, overflow = TextOverflow.Ellipsis,
    )
    listOfNotNull(info.cast?.let { "Met $it" }, info.director?.let { "Regie $it" }).joinToString(" · ").ifEmpty { null }?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The sleep timer's question: any key carries on, so does its one button. */
@Composable
private fun SleepCard(secondsLeft: Int, main: FocusRequester, onStay: () -> Unit, modifier: Modifier) {
    CornerCard(
        label = "Slaaptimer · stopt over $secondsLeft s",
        title = "Kijk je nog?",
        modifier = modifier,
    ) {
        PrimaryButton("Doorkijken", onStay, Modifier.focusRequester(main), large = true)
    }
}

internal fun formatTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/**
 * Over the end credits of a film or a series' last episode: one thumb for "Voor jou", in the
 * middle of the dimmed picture with the question underneath. No corner card and no bar: the film
 * is over, so this is the only thing on screen. It goes by itself; Back says nothing.
 */
@Composable
private fun ThumbsCard(main: FocusRequester, onVote: (Int) -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // Leuk keeps the first focus; Right goes on to superleuk, Left to niks.
            IconButton(Icons.Filled.ThumbDown, "Niks", { onVote(Taste.DISLIKE) }, large = true)
            IconButton(Icons.Filled.ThumbUp, "Leuk", { onVote(Taste.LIKE) }, Modifier.focusRequester(main), large = true)
            IconButton(Icons.Filled.Whatshot, "Superleuk", { onVote(Taste.SUPER) }, large = true)
        }
        Text("Wat vond jij?", style = MaterialTheme.typography.headlineMedium)
    }
}
