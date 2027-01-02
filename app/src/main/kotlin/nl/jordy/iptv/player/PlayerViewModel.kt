package nl.jordy.iptv.player

import nl.jordy.iptv.data.repo.ChannelLineup
import nl.jordy.iptv.data.repo.ChannelLineup.Companion.of
import nl.jordy.iptv.data.settings.SubtitleStyleStore
import nl.jordy.iptv.data.settings.SubtitleStyle
import nl.jordy.iptv.data.home.BioscoopModus
import nl.jordy.iptv.data.home.NowOnTv
import nl.jordy.iptv.data.home.NowOnTvReporter
import nl.jordy.iptv.data.repo.WatchKind
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import nl.jordy.iptv.data.settings.UserPrefs
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import android.app.ActivityManager
import java.util.concurrent.atomic.AtomicLong
import nl.jordy.iptv.data.settings.PlaybackQualityStore
import nl.jordy.iptv.data.settings.LiveDelay
import nl.jordy.iptv.data.settings.LiveDelayStepper
import nl.jordy.iptv.data.settings.ChannelDelays
import nl.jordy.iptv.data.settings.LiveDelayStore
import nl.jordy.iptv.data.settings.FrameRateStore
import nl.jordy.iptv.data.settings.FrameRateMatch
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.jordy.iptv.BuildConfig
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.EpisodeEntity
import nl.jordy.iptv.data.db.LiveChannelEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.subs.OpenSubtitles
import nl.jordy.iptv.data.subs.SubtitleHit
import nl.jordy.iptv.data.subs.SubtitleQuery
import nl.jordy.iptv.data.repo.EpgRepository
import nl.jordy.iptv.data.repo.GuideRepository
import nl.jordy.iptv.data.repo.MovieEnricher
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.ChannelAdvice
import nl.jordy.iptv.data.repo.ChannelHealthRepository
import nl.jordy.iptv.data.repo.StallDetector
import nl.jordy.iptv.data.repo.WatchCounter
import nl.jordy.iptv.data.repo.WatchItem
import nl.jordy.iptv.data.repo.WatchLog
import nl.jordy.iptv.data.repo.MoreLikeThis
import nl.jordy.iptv.data.repo.Taste
import nl.jordy.iptv.data.repo.MovieVersions
import nl.jordy.iptv.data.repo.TasteRepository
import nl.jordy.iptv.data.xtream.ContentType
import nl.jordy.iptv.data.xtream.EpgEntry
import nl.jordy.iptv.data.xtream.StreamUrls
import nl.jordy.iptv.data.xtream.XtreamClient
import nl.jordy.iptv.data.xtream.XtreamCredentials
import nl.jordy.iptv.data.xtream.XtreamParser
import java.time.LocalDate
import java.time.ZoneId
import nl.jordy.iptv.ui.PlayerRoute
import java.io.IOException
import javax.inject.Inject

data class PlayerUiState(
    val title: String = "",
    val channelNumber: Int? = null,
    /** Live: the channel's logo, the bar's button to the channel list. */
    val logoUrl: String? = null,
    val now: EpgEntry? = null,
    val next: EpgEntry? = null,
    /** Live: the channel Left goes back to. */
    val previous: String? = null,
    /** Live: the Live-vertraging this channel plays at, "Veilig · ca. 30 s", with "deze zender" when it needed more than the setting. */
    val liveDelay: String? = null,

    /** Beeldfrequentie volgen: what to assume while a live stream doesn't say its frame rate. */
    val fallbackFps: Float? = null,
    val error: String? = null,
    val buffering: Boolean = true,
    /** Episodes: the card for the next one, while it shows. */
    val nextUp: NextUpCard? = null,
    /** Sleep timer: seconds until playback stops, during the last minute. */
    val sleepSecondsLeft: Int? = null,
    /** Pauzemoment: seconds until playback goes on, while the break card shows. */
    val breakSecondsLeft: Int? = null,
    /** The sleep timer ran out: the screen closes the player. */
    val finished: Boolean = false,
    /** Live: the running programme can be watched from its start (the channel keeps an archive). */
    val canRestart: Boolean = false,
    /** Live: watching this programme from its start instead of live. */
    val catchup: EpgEntry? = null,
    /** Audio tracks the stream offers; [audioSelected] indexes into it. */
    val audio: List<TrackOption> = emptyList(),
    val audioSelected: Int? = null,
    /** Subtitle tracks the stream offers; [subtitleSelected] null = off. */
    val subtitles: List<TrackOption> = emptyList(),
    val subtitleSelected: Int? = null,
    /** Live: watching a little behind live after −10; "Terug naar live" goes back. */
    val replaying: Boolean = false,
    /** Live: why −10 did nothing, for the info bar. */
    val replayHint: String? = null,
    /** Why an OpenSubtitles file didn't come ("De downloads van vandaag zijn op."), for a few seconds. */
    val subtitleNote: String? = null,
    /** Films and episodes: fast forward with the picture on, 2, 3 or 5 times; null = normal. */
    val speed: Int? = null,
    /** Episodes: the series' name, the bar's title; [title] has the episode in it too. */
    val series: String? = null,
    /** Episodes: there is a next one ("S1 · A4"), for the bar's button. */
    val nextCode: String? = null,
    /** Films: the title of the next part of the series. */
    val nextPart: String? = null,
    /** The credits probably run and there is a next episode or part, so Down goes straight to it. */
    val nearEnd: Boolean = false,
    /** Live: the stream dropped and the player is getting it back. */
    val reconnecting: Boolean = false,
    /** Live: the channel's versions (same name, other category or quality), best bet first; empty when there's only one. */
    val versions: List<LiveVersion> = emptyList(),
    /** Live: the version playing, an index into [versions]. */
    val versionPlaying: Int? = null,
    /** Live: the version playing is the one this channel always plays. */
    val versionKept: Boolean = true,
    /** Films, and a series' last episode: seconds the thumbs at the end credits still show. */
    val thumbsSecondsLeft: Int? = null,
    /** The film or series the thumbs are for. */
    val thumbsTitle: String = "",
    /** Films and episodes: what the "i" shows; null when the catalog knows nothing about it. */
    val vodInfo: VodInfo? = null,
)

/** A film's or episode's details for the "i": [heading] is "S2 E5 · <episode>", null for a film. */
data class VodInfo(
    val heading: String?,
    val year: Int?,
    val rating: Double?,
    val genre: String?,
    val plot: String?,
    val cast: String?,
    val director: String?,
)

/** One version of a live channel: "ESPN 1 · FHD · Odido", and how it ran here ("liep goed"). */
data class LiveVersion(val streamId: Int, val label: String, val note: String?)

/** One audio or subtitle track: its name and where it sits in the player's track groups. */
data class TrackOption(val label: String, val group: Int, val track: Int, val online: Boolean = false)

/** Long enough for the guide (it waits 400 ms itself), short enough that the dashboard feels live. */
private const val NOW_ON_TV_DELAY_MS = 1_500L

/** After a film starts, before "Meer zoals deze" is worked out: it goes through the whole catalog. */
private const val MORE_LIKE_DELAY_MS = 5_000L
private const val MAX_DATES = 10

/** [TrackOption.group] of an OpenSubtitles file not fetched yet. */
private const val ONLINE = -1

/** Instant replay: how far one hold of Left goes back in live. */
const val REPLAY_MS = 10_000L

/** [secondsLeft] counts down to the next episode; null means it waits for OK ("Kijk je nog?"). */
data class NextUpCard(val code: String, val title: String, val secondsLeft: Int?)

/**
 * One ExoPlayer for the whole player screen. Zapping swaps the media item on the same instance:
 * no new decoder pipeline, no new surface, which is most of what keeps a zap under the 2s budget.
 */
@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext context: Context,
    savedState: SavedStateHandle,
    private val credentialStore: CredentialStore,
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val guides: GuideRepository,
    private val epg: EpgRepository,
    private val enricher: MovieEnricher,
    private val history: ChannelHistory,
    private val profiles: ProfileRepository,
    private val xtream: XtreamClient,
    private val watchLog: WatchLog,
    private val channelHealth: ChannelHealthRepository,
    private val lineup: ChannelLineup,
    private val openSubtitles: OpenSubtitles,
    private val liveDelayStore: LiveDelayStore,
    frameRateStore: FrameRateStore,
    private val taste: TasteRepository,
    private val bioscoop: BioscoopModus,
    private val nowOnTv: NowOnTv,
    private val quality: PlaybackQualityStore,
    private val subtitleStyleStore: SubtitleStyleStore,
) : ViewModel() {

    val route = savedState.toRoute<PlayerRoute>()
    val isLive = route.kind == PlayerRoute.Kind.LIVE

    val subtitleStyle = subtitleStyleStore.style.stateIn(viewModelScope, SharingStarted.Eagerly, SubtitleStyle())
    fun nextSubtitleSize() { viewModelScope.launch { subtitleStyleStore.update(SubtitleStyle::nextSize) } }
    fun nextSubtitleFont() { viewModelScope.launch { subtitleStyleStore.update(SubtitleStyle::nextFont) } }

    /** Instellingen → Kijken → Beeldfrequentie volgen, for the whole tv. */
    val matchFrameRate = frameRateStore.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _state = MutableStateFlow(PlayerUiState(title = route.title))
    val state = _state.asStateFlow()

    /** Every byte the player got from the network, for [PlaybackMeter]. Counted on the loading threads. */
    private val receivedBytes = AtomicLong()
    private val received = object : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            if (isNetwork) receivedBytes.addAndGet(bytesTransferred.toLong())
        }
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    }

    val player: ExoPlayer = ExoPlayer.Builder(
        context,
        DefaultRenderersFactory(context)
            // Platform decoders first; FFmpeg steps in for AC3/EAC3/DTS the device can't decode.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true),
    )
        .setLoadControl(PlayerBuffers.of(isLive, context.getSystemService(ActivityManager::class.java).memoryClass).loadControl())
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setConnectTimeoutMs(8_000)
                    .setReadTimeoutMs(15_000)
                    .setTransferListener(received)
                    .setAllowCrossProtocolRedirects(true),
            ).setLoadErrorHandlingPolicy(FailFastLoadErrorPolicy()),
        )
        .build()

    private var meter = PlaybackMeter()

    private var credentials: XtreamCredentials? = null
    private var liveSources: LiveSources? = null
    private var currentSource: LiveSources.Source? = null
    private var channels: List<LiveChannelEntity> = emptyList()
    private var channelIndex = -1
    /** Live category id → country, for [TrackLabels.liveSubtitleLang]. */
    private var categoryCountries: Map<String, String?> = emptyMap()
    /** The category Up/Down zap through; changes when Left goes back to a channel from another one. */
    private var zapCategory = route.categoryId
    private var epgJob: Job? = null
    private var zapStartedAt = 0L
    /** Positions are only saved once playback really started at the intended position. */
    private var playbackStarted = false

    init {
        // Film details are fetched in the background; not while someone is watching.
        enricher.playing.update { it + 1 }
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) = readTracks(tracks)

            override fun onPlaybackStateChanged(state: Int) {
                _state.update { it.copy(buffering = state == Player.STATE_BUFFERING) }
                // Also while paused, when "playing" never comes.
                if (!isLive && state == Player.STATE_READY && _state.value.reconnecting) _state.update { it.copy(reconnecting = false) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) playbackStarted = true
                if (isPlaying) bioscoopStarted = true
                if (isPlaying) playing.value = true
                if (isPlaying && isLive && _state.value.catchup == null) {
                    liveStarted = true
                    if (_state.value.reconnecting) _state.update { it.copy(reconnecting = false) }
                }
            }

            // Paused in live: from here it's behind on purpose, and the bar offers "Terug naar live".
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Any pause counts, the pauzemoment's too; buffering doesn't change playWhenReady.
                if (bioscoopStarted) if (playWhenReady) bioscoop.resume() else bioscoop.pause()
                if (playing.value != null) playing.value = playWhenReady
                if (isLive && !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST && _state.value.catchup == null) {
                    _state.update { it.copy(replaying = true) }
                }
            }

            override fun onRenderedFirstFrame() {
                if (zapStartedAt > 0 && BuildConfig.DEBUG) {
                    Log.d("Zap", "first frame after ${SystemClock.elapsedRealtime() - zapStartedAt} ms (hls=${currentSource?.isHls}, from edge ${fromEdgeMs()} ms)")
                }
                zapStartedAt = 0
            }

            override fun onPlayerError(error: PlaybackException) = handleError(error)
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            // At 5x frames are dropped on purpose.
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                if (_state.value.speed == null) meter.dropped(droppedFrames)
            }

            override fun onPositionDiscontinuity(eventTime: AnalyticsListener.EventTime, oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) meter.seeked()
            }
        })
        viewModelScope.launch { start() }
        if (!isLive) viewModelScope.launch { saveLoop() }
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                tick()
            }
        }
    }

    private suspend fun start() {
        val c = credentialStore.current() ?: return showError("Niet ingelogd.")
        val base = c.baseUrl ?: return showError("Ongeldige server.")
        credentials = c
        val prefs = profiles.currentPrefs()
        sleepTimer = SleepTimer(prefs.sleepMinutes, SystemClock.elapsedRealtime())
        if (!isLive) breakTimer = BreakTimer(prefs.breakMinutes, prefs.breakLength)
        profilePrefs = prefs
        if (isLive) {
            delaySetting = liveDelayStore.delay.first()
            channelDelays = liveDelayStore.channels()
        }
        applyProfileTracks()
        when (route.kind) {
            PlayerRoute.Kind.LIVE -> {
                liveSources = LiveSources(base, c)
                swaps = runCatching { channelHealth.swapMap() }.getOrDefault(emptyMap())
                categoryCountries = db.catalog().liveCategoryCountries().associate { it.id to it.country }
                channels = loadZapList()
                channelIndex = channels.indexOfFirst { it.streamId == route.id }
                val channel = channels.getOrNull(channelIndex)
                playLive(route.id, channel?.name ?: route.title)
            }
            PlayerRoute.Kind.MOVIE -> {
                watching(WatchItem(ContentType.MOVIE, route.id, route.title, containerExtension = route.containerExtension))
                playVod(StreamUrls.movie(base, c, route.id, route.containerExtension), ContentType.MOVIE)
                _state.update { it.copy(vodInfo = movieInfo(route.id)) }
                filmVoted = runCatching { taste.hasVoted(route.id) }.getOrDefault(true)
                // Ready before someone asks, but not while the film is still starting.
                viewModelScope.launch { delay(MORE_LIKE_DELAY_MS); loadMoreLike() }
                db.catalog().movie(route.id)?.let { searchOnline(SubtitleQuery.Film(it.name, it.year, it.tmdbId)) }
                    ?: Log.i("OpenSubtitles", "film ${route.id} not in the catalog")
            }
            PlayerRoute.Kind.EPISODE -> {
                loadSeries()
                // The series gets a thumb after the last episode there is, unless it already has one.
                filmVoted = seriesId?.let { id -> runCatching { taste.hasVoted(id, ContentType.SERIES) }.getOrDefault(true) } ?: true
                val episode = episodes.firstOrNull { it.episodeId == route.id }
                val title = episode?.let { "$seriesName – ${it.title}" } ?: route.title
                watching(WatchItem(ContentType.SERIES, route.id, title, containerExtension = route.containerExtension))
                playVod(StreamUrls.episode(base, c, route.id, route.containerExtension), ContentType.SERIES)
                _state.update { it.copy(series = episode?.let { seriesName }, nextCode = nextEpisode?.let(Autoplay::code)) }
                episode?.let { e -> episodeInfo(e).let { info -> _state.update { it.copy(vodInfo = info) } } }
                episode?.let { searchOnline(SubtitleQuery.Episode(seriesName, it.season, it.number)) }
            }
        }
    }

    private suspend fun loadZapList(): List<LiveChannelEntity> {
        val dao = db.catalog()
        val cat = zapCategory
        val guide = PlayerRoute.guideId(cat)
        val theme = PlayerRoute.lineupTheme(cat)
        steadier = emptyMap()
        return when {
            theme != null -> {
                val list = lineup.channels.first().of(theme)
                val stats = runCatching { channelHealth.stats() }.getOrDefault(emptyMap())
                steadier = list.associate { it.channel.streamId to ChannelAdvice.start(it, stats) }
                list.map { it.channel }
            }
            guide != null -> {
                val ids = guides.channels(guide).map { it.streamId }
                val byId = dao.liveByIds(ids).associateBy { it.streamId }
                ids.mapNotNull { byId[it] }
            }
            cat == null -> emptyList()
            else -> dao.liveInCategory(cat)
        }
    }

    // Live

    private var lastZapAt: Long? = null
    private var zapJob: Job? = null

    /**
     * Up = next channel, down = previous, wrapping around the category. In a quick run of presses only
     * the channel the run stops on is opened (see [ZapTune]); the bar shows each step meanwhile.
     */
    fun zap(delta: Int) {
        if (channels.size < 2) return
        val now = SystemClock.uptimeMillis()
        val wait = ZapTune.delayMs(lastZapAt, now)
        lastZapAt = now
        channelIndex = (channelIndex + delta).mod(channels.size)
        val ch = channels[channelIndex]
        if (wait == 0L) return playLive(ch.streamId, ch.name)
        zapJob?.cancel()
        _state.update { it.copy(title = ch.name, channelNumber = channelIndex + 1, logoUrl = ch.logoUrl, now = null, next = null) }
        zapJob = viewModelScope.launch {
            delay(wait)
            zapJob = null
            playLive(ch.streamId, ch.name)
        }
    }

    /** In one of the guides: the heart on the channel cards. */
    val favoriteChannels = guides.channelIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** The channels Up/Down zap through, for the player's channel cards. */
    val zapChannels: List<LiveChannelEntity> get() = channels
    val currentChannelIndex: Int get() = channelIndex

    /** A channel picked from the player's channel cards. */
    fun tune(index: Int) {
        val ch = channels.getOrNull(index) ?: return
        if (index == channelIndex) return
        channelIndex = index
        playLive(ch.streamId, ch.name)
    }

    suspend fun nowAndNext(streamId: Int) = epg.nowAndNext(streamId)

    /** Left: back to the channel watched before this one, with its own zap list. Left again flips back. */
    fun previousChannel() {
        val prev = history.previous ?: return
        viewModelScope.launch {
            if (prev.categoryId != zapCategory) {
                zapCategory = prev.categoryId
                channels = loadZapList()
            }
            channelIndex = channels.indexOfFirst { it.streamId == prev.streamId }
            playLive(prev.streamId, prev.name)
        }
    }

    private fun playLive(streamId: Int, name: String, version: Int? = null) {
        // Zenderstatus: a channel the household replaced plays its steadier version; guide and catch-up stay the channel's own.
        val played = version ?: swaps[streamId] ?: steadier[streamId] ?: streamId
        val source = liveSources?.first(played) ?: return
        zapJob?.cancel()
        zapJob = null
        reconnectJob?.cancel()
        reconnect = LiveReconnect()
        liveStarted = false
        liveStreamId = streamId
        playedStreamId = played
        healthStart(played)
        history.watched(ChannelHistory.Entry(streamId, name, zapCategory))
        watching(WatchItem(ContentType.LIVE, streamId, name, categoryId = zapCategory))
        _state.update {
            PlayerUiState(
                title = name, channelNumber = channelIndex.takeIf { it >= 0 }?.plus(1),
                logoUrl = channels.firstOrNull { c -> c.streamId == streamId }?.logoUrl,
                previous = history.previous?.name,
                liveDelay = delayLabel(),

                fallbackFps = FrameRateMatch.fallback(live = true, channels.firstOrNull { c -> c.streamId == streamId }?.let { c -> categoryCountries[c.categoryId] }),
            )
        }
        zapStartedAt = SystemClock.elapsedRealtime()
        // Subtitles per channel: a track picked on the previous channel was for that one only.
        channels.firstOrNull { it.streamId == streamId }?.let { ch ->
            applyTracks(TrackLabels.liveSubtitleLang(categoryCountries[ch.categoryId], profilePrefs.subtitleLang))
        }
        setSource(source)
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            // Let the stream start first; the EPG request must not compete with it during a zap.
            delay(400)
            val (now, next) = epg.nowAndNext(streamId)
            val channel = channels.firstOrNull { it.streamId == streamId } ?: db.catalog().liveByIds(listOf(streamId)).firstOrNull()
            _state.update { it.copy(now = now, next = next, canRestart = Catchup.canRestart(channel, now, System.currentTimeMillis() / 1000)) }
            if (watchItem?.itemId == streamId) watchItem = watchItem?.copy(detail = now?.title)
            channel?.let { loadVersions(it) }
            // "Vanaf begin" from a reminder: once, for the channel the player opened on.
            if (startFromBeginning && streamId == route.id) {
                startFromBeginning = false
                if (route.catchupStart > 0) watchFromStart(EpgEntry(route.catchupTitle, null, route.catchupStart, route.catchupStop))
                else watchFromStart()
            }
        }
    }

    private var startFromBeginning = isLive && route.fromStart

    // Kijkmodus: BUIS on screen dims the room (MainActivity); a player only adds its pauses.

    /** Set at the first frame playing, so a pause before that (loading) doesn't count. */
    private var bioscoopStarted = false

    /** For Home Assistant: null until something played, then whether it plays or is paused. */
    private val playing = MutableStateFlow<Boolean?>(null)

    init {
        viewModelScope.launch { reportNowOnTv() }
    }

    private suspend fun isAdult(item: WatchItem): Boolean {
        if (item.type != ContentType.SERIES) return db.watchLog().isAdult(item.type, item.itemId)
        // An episode has no category of its own, its series does.
        val series = seriesId?.let { db.catalog().series(it) } ?: return true
        return series.categoryId in db.catalog().adultCategoryIds(ContentType.SERIES)
    }

    /** Keeps [NowOnTv] at what's on screen; waits a moment, so zapping past channels isn't reported. */
    private suspend fun reportNowOnTv() =
        combine(_state, playing) { s, p -> listOf(s.title, s.now?.title, s.catchup?.title, p) }
            .distinctUntilChanged()
            .collectLatest {
                val plays = playing.value ?: return@collectLatest
                delay(NOW_ON_TV_DELAY_MS)
                val item = watchItem ?: return@collectLatest
                val adult = runCatching { isAdult(item) }.getOrDefault(true) // Not sure = not told.
                val programme = _state.value.let { it.catchup ?: it.now }?.title.takeIf { item.type == ContentType.LIVE }
                nowOnTv.show(this, if (adult) null else NowOnTvReporter.title(item.title, programme), plays)
            }

    // Vanaf begin

    /** The live channel playing (or last played before going back in time). */
    private var liveStreamId = route.id
    /** The stream that actually plays: [liveStreamId], or its replacement from Zenderstatus. */
    private var playedStreamId = route.id
    private var swaps: Map<Int, Int> = emptyMap()

    /** "Alle zenders": the version each channel starts with when its own keeps hiccuping; the household's [swaps] go first. */
    private var steadier: Map<Int, Int> = emptyMap()
    /** The panel's time zone, asked once: timeshift URLs need the start time in it. */
    private var panelZone: ZoneId? = null

    /**
     * OK on a programme with an archive: play it from its start, with normal seek controls. Without
     * [given] it's the one on now; the guide grid passes one that already ended.
     */
    fun watchFromStart(given: EpgEntry? = null) {
        val programme = given ?: _state.value.now?.takeIf { _state.value.canRestart } ?: return
        val c = credentials ?: return
        val base = c.baseUrl ?: return
        val streamId = liveStreamId
        viewModelScope.launch {
            val zone = panelZone
                ?: runCatching { XtreamParser.account(xtream.get(c)).timezone?.let(ZoneId::of) }.getOrNull()?.also { panelZone = it }
                ?: ZoneId.systemDefault()
            currentSource = null
            epgJob?.cancel()
            zapJob?.cancel()
            reconnectJob?.cancel()
            healthEnd()
            _state.update { it.copy(catchup = programme, buffering = true, error = null) }
            val url = StreamUrls.timeshift(base, c, streamId, programme.start, Catchup.minutes(programme), zone)
            player.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.VIDEO_MP2T).build())
            player.prepare()
            player.playWhenReady = true
        }
    }

    /** An episode picked from Programma's is playing: there's no live channel to go back to. */
    val playsEpisode get() = route.episodeOnly && _state.value.catchup?.start == route.catchupStart

    /** Back while watching from the start: the channel live again. */
    fun backToLive() {
        val name = _state.value.title
        playLive(liveStreamId, name)
    }

    private fun setSource(source: LiveSources.Source) {
        currentSource = source
        liveEdge.reset()
        val item = MediaItem.Builder()
            .setUri(source.url)
            // A MIME hint skips content sniffing, which saves a round trip on every zap.
            .setMimeType(if (source.isHls) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP2T)
            // Where live HLS starts behind the newest segment: Instellingen → Kijken → Live-vertraging.
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(liveDelay.targetMs).build())
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
    }

    private fun handleError(error: PlaybackException) {
        if (isLive && _state.value.catchup != null) {
            return showError("Terugkijken lukt niet voor dit programma. Druk op Terug" + if (playsEpisode) "." else " voor live.")
        }
        if (isLive) {
            val failed = currentSource
            // It played and the line dropped: the same stream again, a few times, before anything else.
            if (failed != null && liveStarted && droppedLine(error)) {
                reconnect.next()?.let { wait -> return reconnectAfter(wait, failed) }
            }
            val next = failed?.let { liveSources?.fallback(playedStreamId, it) }
            if (next != null) return setSource(next)
            healthFailed = true
        } else if (playbackStarted && (droppedLine(error) || (_state.value.reconnecting && refused(error)))) {
            reconnect.next()?.let { return resumeAfter(it) }
            return showError("De verbinding viel weg en kwam niet terug. Probeer het opnieuw, dan ga je verder waar je was.")
        }
        showError(
            when {
                isLive && liveStarted && droppedLine(error) -> "De zender viel weg en kwam niet terug."
                else -> errorText(error)
            },
        )
    }

    // Opnieuw verbinden

    private var reconnect = newReconnect()
    private var reconnectJob: Job? = null
    /** This live stream showed a picture: a later error is a drop, not a stream that never opened. */
    private var liveStarted = false

    /** The connection broke or the stream fell behind; a 4xx is the provider refusing, which another try won't change. */
    private fun droppedLine(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
            (error.errorCode in 2000..2999 && !FailFastLoadErrorPolicy.isClientError(error.cause ?: error))

    private fun newReconnect() = if (isLive) LiveReconnect() else LiveReconnect(LiveReconnect.VOD_DELAYS_MS)

    /** After a drop the provider can still count the broken connection as in use and refuse the new one for a while. */
    private fun refused(error: PlaybackException) = FailFastLoadErrorPolicy.isClientError(error.cause ?: error)

    /** A film or episode: the player still knows the place, and whether it was paused. */
    private fun resumeAfter(wait: Long) {
        Log.i("Reconnect", "vod: try ${reconnect.attempt} in $wait ms")
        _state.update { it.copy(reconnecting = true, buffering = true) }
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            delay(wait)
            player.prepare()
        }
    }

    private fun reconnectAfter(wait: Long, source: LiveSources.Source) {
        Log.i("Reconnect", "live ${playedStreamId}: try ${reconnect.attempt} in $wait ms")
        _state.update { it.copy(reconnecting = true, buffering = true) }
        reconnectJob = viewModelScope.launch {
            delay(wait)
            setSource(source)
        }
    }

    private fun errorText(error: PlaybackException) = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "De server weigert deze stream. Mogelijk zijn al je verbindingen in gebruik."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Geen verbinding met de server."
        else -> "Kan dit niet afspelen (${error.errorCodeName})."
    }

    private fun showError(message: String) = _state.update { it.copy(error = message, buffering = false, reconnecting = false) }

    // Andere versie (live)

    private suspend fun loadVersions(channel: LiveChannelEntity) {
        val found = runCatching { channelHealth.versions(channel) }.getOrDefault(emptyList())
        val versions = found.map { (c, stats, category) ->
            val note = when {
                stats == null -> null
                ChannelAdvice.steady(stats) -> "liep goed"
                ChannelAdvice.troubled(stats) -> "haperde vaak"
                else -> null
            }
            LiveVersion(c.streamId, (listOf(ChannelAdvice.label(c)) + listOfNotNull(category)).joinToString(" · "), note)
        }
        _state.update { it.copy(versions = versions) }
        markVersion()
    }

    private fun markVersion() = _state.update { s ->
        s.copy(
            versionPlaying = s.versions.indexOfFirst { it.streamId == playedStreamId }.takeIf { it >= 0 },
            versionKept = playedStreamId == (swaps[liveStreamId] ?: liveStreamId),
        )
    }

    /** A version picked in the player: this channel plays it now; guide, history and zapping stay the channel's own. */
    fun playVersion(streamId: Int) {
        if (streamId == playedStreamId && _state.value.error == null) return
        val versions = _state.value.versions
        playLive(liveStreamId, _state.value.title, version = streamId)
        _state.update { it.copy(versions = versions) }
        markVersion()
    }

    /** "Voortaan deze": the version playing becomes the one this channel always plays, as Zenderstatus would. */
    fun keepVersion() {
        val from = liveStreamId
        val to = playedStreamId
        swaps = if (to == from) swaps - from else swaps + (from to to)
        markVersion()
        viewModelScope.launch { if (to == from) channelHealth.undo(from) else channelHealth.swap(from, to) }
    }

    fun retry() {
        _state.update { it.copy(error = null) }
        if (isLive) {
            val ch = channels.getOrNull(channelIndex)
            // The version that was playing again, not the channel's usual one.
            if (ch == null || ch.streamId == liveStreamId) return playLive(liveStreamId, _state.value.title, version = playedStreamId)
            playLive(ch.streamId, ch.name)
        } else {
            reconnectJob?.cancel()
            reconnect = newReconnect()
            player.prepare()
            player.play()
        }
    }

    // VOD

    /** Whose position this is: the profile that started playing, even if saving happens later. */
    private var profileId: Long? = null

    /** What's playing now: the route's film or episode, then each next episode in turn. */
    private var vodId = route.id

    private suspend fun playVod(url: String, type: ContentType, fromStart: Boolean = route.fromStart) {
        profileId = library.currentProfileId()
        val saved = if (fromStart) null else library.savedPosition(type, vodId)
        val startAt = ResumePolicy.startPosition(saved?.positionMs, saved?.durationMs ?: 0)
        player.setMediaItem(MediaItem.fromUri(url), startAt)
        player.prepare()
        player.playWhenReady = true
    }

    private val vodType get() = if (route.kind == PlayerRoute.Kind.MOVIE) ContentType.MOVIE else ContentType.SERIES

    private suspend fun saveLoop() {
        while (viewModelScope.isActive) {
            delay(10_000)
            val profile = profileId ?: continue
            if (playbackStarted && player.isPlaying) library.reportProgress(profile, vodType, vodId, player.currentPosition, player.duration.coerceAtLeast(0))
        }
    }

    fun saveNow() {
        logWatched()
        val profile = profileId ?: return
        if (!isLive && playbackStarted) {
            library.reportProgressDetached(profile, vodType, vodId, player.currentPosition, player.duration.coerceAtLeast(0))
        }
    }

    // Next episode, sleep timer and Pauzemoment

    private var episodes: List<EpisodeEntity> = emptyList()
    private var seriesName = ""
    private var nextEpisode: EpisodeEntity? = null
    /** Episodes that ended and moved on without a key press in between. */
    private var unattended = 0
    private var cardShownAt: Long? = null
    private var asking = false
    /** Back on the card: this episode just ends. */
    private var dismissedFor: Int? = null
    private var sleepTimer: SleepTimer? = null
    private var breakTimer: BreakTimer? = null
    private var breakStartedAt: Long? = null
    /** The break took the place of the next-episode card: when it ends, the next episode starts. */
    private var breakThenNext = false

    private suspend fun movieInfo(id: Int): VodInfo? {
        val m = runCatching { db.catalog().movie(id) }.getOrNull()
        val stored = runCatching { db.movieInfo().get(id) }.getOrNull()
        // Not fetched yet for this version (another language, started from Home): ask the provider, like the film's page does.
        val fetched = if (stored?.plot.isNullOrBlank()) runCatching { library.movieInfo(id) }.getOrNull() else null
        if (m == null && stored == null && fetched == null) return null
        return VodInfo(
            heading = null,
            year = m?.year ?: fetched?.year,
            rating = (stored?.rating ?: fetched?.rating ?: m?.rating)?.takeIf { it > 0 },
            genre = (stored?.genre ?: fetched?.genre)?.ifBlank { null },
            plot = (stored?.plot?.ifBlank { null } ?: fetched?.plot)?.ifBlank { null },
            // The provider lists the whole crew; the first few say enough.
            cast = (stored?.cast?.ifBlank { null } ?: fetched?.cast)?.firstNames(4),
            director = (stored?.director?.ifBlank { null } ?: fetched?.director)?.firstNames(2),
        )
    }

    private fun String.firstNames(n: Int) = split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(n).joinToString(", ").ifEmpty { null }

    /** The episode's own plot, else the series'; year, rating and genre are the series'. */
    private suspend fun episodeInfo(e: EpisodeEntity): VodInfo {
        val series = runCatching { db.catalog().series(e.seriesId) }.getOrNull()
        return VodInfo(
            heading = "S${e.season} E${e.number} · ${e.title}",
            year = series?.year,
            rating = series?.rating?.takeIf { it > 0 },
            genre = series?.genre?.ifBlank { null },
            plot = e.plot?.ifBlank { null } ?: series?.plot?.ifBlank { null },
            cast = null,
            director = null,
        )
    }

    private suspend fun loadSeries() {
        val ep = db.episodes().episode(route.id) ?: return
        episodes = db.episodes().forSeries(ep.seriesId).first()
        // Next episodes get the "<series> – <episode>" title the detail screen gives the first one. The name
        // comes from the catalog: the route's title differs per entry point ("<series> · S1 A3" from Home).
        seriesName = db.catalog().series(ep.seriesId)?.name ?: route.title.substringBefore(" – ").substringBefore(" · ")
        nextEpisode = Autoplay.next(episodes, route.id)
        seriesId = ep.seriesId
    }

    /** Any key on the remote: someone is watching. */
    fun userActive() {
        sleepTimer?.activity(SystemClock.elapsedRealtime())
        unattended = 0
        if (_state.value.sleepSecondsLeft != null) _state.update { it.copy(sleepSecondsLeft = null) }
    }

    /** The series' episodes in order, for the player's episode cards; empty for a film or live. */
    val seriesEpisodes: List<EpisodeEntity> get() = episodes
    val currentEpisodeIndex: Int get() = episodes.indexOfFirst { it.episodeId == vodId }
    /** How far each episode was watched. */
    val episodePositions = library.positions(ContentType.SERIES).map { list -> list.associateBy { it.itemId } }

    /** An episode picked from the cards; the one already on just plays on. */
    fun playEpisode(index: Int) {
        val e = episodes.getOrNull(index) ?: return
        if (e.episodeId == vodId) player.play() else startEpisode(e)
    }

    val isFilm = route.kind == PlayerRoute.Kind.MOVIE

    /** Films: "Meer zoals deze" for the player's film cards, the film playing first; the rest follows once it's worked out. */
    val moreLike = MutableStateFlow(listOf(MoreLikeThis.Match(Taste.Film("", route.id, route.title, null, null, null, emptyList(), emptyList(), emptyList()), part = false)))
    private var moreLikeJob: Job? = null

    /** Once per film; the cards ask too, for when they open before it was started. */
    fun loadMoreLike() {
        if (!isFilm || moreLikeJob != null) return
        moreLikeJob = viewModelScope.launch {
            runCatching {
                val row = taste.moreLike(route.id, route.title)
                moreLike.value = row
                // Films looked up long ago have no date yet; only asked when the order depends on it.
                val dates = MoreLikeThis.undated(row).take(MAX_DATES).mapNotNull { f -> library.movieInfo(f.streamId)?.releaseDate?.let { f.streamId to it } }.toMap()
                if (dates.isNotEmpty()) moreLike.value = MoreLikeThis.dated(row, dates)
                nextFilm = MoreLikeThis.next(moreLike.value)
                _state.update { it.copy(nextPart = nextFilm?.let { f -> Taste.displayTitle(f.title, f.year) }) }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else Log.w("MoreLikeThis", "film ${route.id}", it) }
        }
    }

    /** Films: the next part of the series; null for the last one, or none. */
    private var nextFilm: Taste.Film? = null

    fun playNextPart(open: (PlayerRoute) -> Unit) {
        nextFilm?.let { playFilm(it, open) }
    }

    /** A film's wide picture and story, from the provider; kept while the app runs. */
    suspend fun filmDetails(streamId: Int) = library.movieInfo(streamId)

    /**
     * Another film from the cards: [open] gets where it plays, in the version watched last, as on its own page.
     * This film's place is saved and its stream let go first: a subscription may allow only one at a time.
     */
    fun playFilm(film: Taste.Film, open: (PlayerRoute) -> Unit) {
        if (film.streamId == route.id) return player.play()
        viewModelScope.launch {
            val m = db.catalog().movie(film.streamId) ?: return@launch
            val versions = db.catalog().movieVersions(m.name, m.year, m.tmdbId ?: db.movieInfo().get(m.streamId)?.tmdbId).map { it.movie }.ifEmpty { listOf(m) }
            val watched = library.positions(ContentType.MOVIE).first().associate { it.itemId to it.updatedAt }
            val id = MovieVersions.pickDefault(versions.map { it.streamId }, watched, m.streamId)
            val version = versions.first { it.streamId == id }
            saveNow()
            player.stop()
            open(PlayerRoute(PlayerRoute.Kind.MOVIE, id, version.name, version.containerExtension))
        }
    }

    fun playNextNow() {
        nextEpisode?.let(::startEpisode)
    }

    fun dismissNextUp() {
        dismissedFor = vodId
        _state.update { it.copy(nextUp = null) }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        when (val s = sleepTimer?.state(now)) {
            is SleepTimer.State.Warning -> _state.update { it.copy(sleepSecondsLeft = s.secondsLeft) }
            SleepTimer.State.Expired -> {
                sleepTimer = null
                saveNow()
                player.pause()
                _state.update { it.copy(sleepSecondsLeft = null, finished = true) }
                return
            }
            else -> Unit
        }
        breakTimer?.tick(now, player.isPlaying)
        watchCounter.tick(now, player.isPlaying)
        // Fast forward asks for up to five times the speed: a wait then is no hiccup.
        if (_state.value.speed != null) meter.seeked()
        meter.tick(now, player.isPlaying, player.playbackState == Player.STATE_BUFFERING || _state.value.reconnecting, player.isLoading, receivedBytes.get(), player.bufferedPosition)
        if (!isLive) reconnect.tick(now, player.isPlaying)
        if (isLive && _state.value.catchup == null) {
            healthCounter.tick(now, player.isPlaying)
            reconnect.tick(now, player.isPlaying)
            // Slid behind by itself (stalls): back to live. Behind on purpose (pause, −10) is left alone.
            if (!_state.value.replaying && liveEdge.tick(now, player.isPlaying, player.playbackState == Player.STATE_BUFFERING, fromEdgeMs())) {
                Log.i("LiveEdge", "live ${playedStreamId} slid behind, back to live")
                goLive()
            }
            stall.tick(now, player.isPlaying, player.playbackState == Player.STATE_BUFFERING)
            delayTick(now)
        }
        if (breakTick(now)) return
        if (route.kind == PlayerRoute.Kind.EPISODE) {
            nextUpTick(now)
            val nearEnd = nextEpisode != null && playbackStarted && Autoplay.nearEnd(player.currentPosition, player.duration.coerceAtLeast(0))
            if (_state.value.nearEnd != nearEnd) _state.update { it.copy(nearEnd = nearEnd) }
            if (nextEpisode == null) thumbsTick(now)
        }
        if (route.kind == PlayerRoute.Kind.MOVIE) {
            thumbsTick(now)
            // Later than an episode, whose credits start sooner: at 90% a film is still at its climax. After the thumbs.
            val length = player.duration.coerceAtLeast(0)
            val nearEnd = nextFilm != null && playbackStarted && thumbsShownAt == null && length > 0 && player.currentPosition >= length * ResumePolicy.FINISHED_FRACTION
            if (_state.value.nearEnd != nearEnd) _state.update { it.copy(nearEnd = nearEnd) }
        }
    }

    /** True while the break card shows, so the next-episode card waits. */
    private fun breakTick(now: Long): Boolean {
        breakStartedAt?.let { startedAt ->
            val left = (breakTimer?.lengthSecs ?: 60) - ((now - startedAt) / 1000).toInt()
            if (left > 0) _state.update { it.copy(breakSecondsLeft = left) } else endBreak()
            return true
        }
        val timer = breakTimer ?: return false
        if (!playbackStarted) return false
        val remaining = player.duration.takeIf { it > 0 }?.let { it - player.currentPosition }
        val hasNext = route.kind == PlayerRoute.Kind.EPISODE && nextEpisode != null && dismissedFor != vodId
        when (timer.placement(remaining, hasNext)) {
            BreakTimer.Placement.NOW -> startBreak(now, thenNext = false)
            BreakTimer.Placement.SKIP -> timer.taken()
            // The next-episode card takes it, see nextUpTick.
            BreakTimer.Placement.AT_END, BreakTimer.Placement.NONE -> return false
        }
        return breakStartedAt != null
    }

    private fun startBreak(now: Long, thenNext: Boolean) {
        breakTimer?.taken()
        breakStartedAt = now
        breakThenNext = thenNext
        player.pause()
        _state.update { it.copy(nextUp = null, breakSecondsLeft = breakTimer?.lengthSecs ?: 60) }
    }

    /** OK or Back on the break card, or the minute is over. */
    fun endBreak() {
        if (breakStartedAt == null) return
        breakStartedAt = null
        _state.update { it.copy(breakSecondsLeft = null) }
        if (breakThenNext) nextEpisode?.let(::startEpisode) else player.play()
    }

    /** The app went to the background during the break: stop it there, nothing resumes by itself. */
    fun cancelBreak() {
        breakStartedAt = null
        _state.update { it.copy(breakSecondsLeft = null) }
    }

    private fun nextUpTick(now: Long) {
        val next = nextEpisode ?: return
        if (dismissedFor == vodId || !playbackStarted) return
        val shownAt = cardShownAt ?: run {
            val ended = player.playbackState == Player.STATE_ENDED
            if (!Autoplay.cardDue(player.currentPosition, player.duration.coerceAtLeast(0), ended)) return
            asking = Autoplay.asksFirst(unattended + 1)
            // "Kijk je nog?" waits for a key, so it is a break of its own.
            if (asking) breakTimer?.taken()
            normalSpeed()
            cardShownAt = now
            now
        }
        if (!asking && breakTimer?.due == true) {
            unattended++
            startBreak(now, thenNext = true)
            return
        }
        if (asking) {
            _state.update { it.copy(nextUp = NextUpCard(Autoplay.code(next), next.title, null)) }
            return
        }
        val left = Autoplay.COUNTDOWN_SECS - ((now - shownAt) / 1000).toInt()
        if (left > 0) {
            _state.update { it.copy(nextUp = NextUpCard(Autoplay.code(next), next.title, left)) }
        } else {
            unattended++
            startEpisode(next)
        }
    }

    /** Same player, new media item: the next episode starts without leaving the screen. */
    private fun startEpisode(e: EpisodeEntity) {
        val c = credentials ?: return
        val base = c.baseUrl ?: return
        normalSpeed()
        // On to the next one from the credits: this one is done, not "nog 3 min" in Verder kijken.
        val length = player.duration.coerceAtLeast(0)
        val done = playbackStarted && Autoplay.nearEnd(player.currentPosition, length)
        if (done) {
            logWatched()
            profileId?.let { library.reportProgressDetached(it, vodType, vodId, length, length) }
        } else saveNow()
        qualityEnd()
        watching(WatchItem(ContentType.SERIES, e.episodeId, "$seriesName – ${e.title}", containerExtension = e.containerExtension))
        vodId = e.episodeId
        reconnectJob?.cancel()
        reconnect = newReconnect()
        playbackStarted = false
        cardShownAt = null
        asking = false
        nextEpisode = Autoplay.next(episodes, e.episodeId)
        _state.update { PlayerUiState(title = "$seriesName – ${e.title}", series = seriesName, nextCode = nextEpisode?.let(Autoplay::code)) }
        // A track picked in the player was for that episode; the next one starts from the profile's languages.
        applyProfileTracks()
        viewModelScope.launch {
            playVod(StreamUrls.episode(base, c, e.episodeId, e.containerExtension), ContentType.SERIES, fromStart = false)
            episodeInfo(e).let { info -> _state.update { it.copy(vodInfo = info) } }
            searchOnline(SubtitleQuery.Episode(seriesName, e.season, e.number))
        }
    }

    fun seekBy(ms: Long) {
        normalSpeed()
        val target = (player.currentPosition + ms).coerceAtLeast(0)
        player.seekTo(if (player.duration > 0) target.coerceAtMost(player.duration) else target)
    }

    // Vooruitspoelen met beeld

    /** The bar's fast forward: 2x, 3x, 5x, normal. */
    fun cycleSpeed() = setSpeed(FastForward.next(_state.value.speed))

    fun normalSpeed() {
        if (_state.value.speed != null) setSpeed(null)
    }

    private fun setSpeed(speed: Int?) {
        // Without sound: it's noise at this speed, and sound the tv decodes itself (AC3) can't go faster at all.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, speed != null).build()
        player.setPlaybackSpeed(speed?.toFloat() ?: 1f)
        if (speed != null) player.play()
        _state.update { it.copy(speed = speed) }
    }

    // Instant replay (live)

    /** −10 in live: 10 seconds back, as far as the stream lets you seek. */
    fun replay() {
        if (!player.isCurrentMediaItemSeekable) {
            _state.update { it.copy(replayHint = "Terugspoelen kan niet op deze zender") }
            return
        }
        player.seekTo((player.currentPosition - REPLAY_MS).coerceAtLeast(0))
        _state.update { it.copy(replaying = true, replayHint = null) }
    }

    fun goLive() {
        val source = currentSource
        // TS can't seek: opening it again is what brings it to now.
        if (source != null && !source.isHls) setSource(source) else player.seekToDefaultPosition()
        liveEdge.reset()
        _state.update { it.copy(replaying = false) }
    }

    /** Back from Home or the screensaver: live is now, not where it was left. Watching from the start goes on. */
    fun resumeLive() {
        if (_state.value.catchup == null && _state.value.error == null) {
            Log.i("LiveEdge", "live ${playedStreamId} resumed, back to live")
            goLive()
        }
        player.play()
    }

    private val liveEdge = LiveEdge()

    /** HLS: how far playback is from the end of the playlist's window; null when that can't be known (TS, not loaded). */
    private fun fromEdgeMs(): Long? {
        if (currentSource?.isHls != true || player.currentTimeline.isEmpty) return null
        val window = player.currentTimeline.getWindow(player.currentMediaItemIndex, androidx.media3.common.Timeline.Window())
        if (!window.isDynamic || window.durationMs == C.TIME_UNSET) return null
        return window.durationMs - player.currentPosition
    }

    private var seriesId: Int? = null

    // Thumbs at the end credits

    /** Already voted on (swiped or rated before): not asked again. True until known. */
    private var filmVoted = true
    private var thumbsAsked = false
    private var thumbsShownAt: Long? = null

    private fun thumbsTick(now: Long) {
        val shownAt = thumbsShownAt ?: run {
            if (thumbsAsked || filmVoted || !playbackStarted) return
            if (!FilmThumbs.due(player.currentPosition, player.duration.coerceAtLeast(0), player.playbackState == Player.STATE_ENDED)) return
            thumbsAsked = true
            thumbsShownAt = now
            now
        }
        val left = FilmThumbs.SECONDS - ((now - shownAt) / 1000).toInt()
        if (left > 0) {
            if (_state.value.thumbsSecondsLeft != left) _state.update { it.copy(thumbsSecondsLeft = left, thumbsTitle = thumbsTitle()) }
        } else dismissThumbs()
    }

    /** A thumb on the card: saved for the watching profile, the card goes. */
    fun rateFilm(vote: Int) {
        filmVoted = true
        dismissThumbs()
        viewModelScope.launch {
            runCatching {
                val series = seriesId
                if (route.kind == PlayerRoute.Kind.EPISODE && series != null) taste.vote(series, seriesName, vote, type = ContentType.SERIES)
                else taste.vote(route.id, route.title, vote)
            }
        }
    }

    /** What the thumb is for: the film, or the series rather than its last episode. */
    private fun thumbsTitle() = if (route.kind == PlayerRoute.Kind.EPISODE) seriesName else route.title

    fun dismissThumbs() {
        thumbsShownAt = null
        _state.update { it.copy(thumbsSecondsLeft = null) }
    }

    // Kijkgeschiedenis

    private val watchCounter = WatchCounter()
    private var watchItem: WatchItem? = null
    private var watchStartedAt = System.currentTimeMillis()

    /** Something else is on screen now: what was on before goes into the history first. */
    private fun watching(item: WatchItem) {
        logWatched()
        watchItem = item
        watchLog.onAir.value = item.itemId.takeIf { item.type == ContentType.LIVE }
    }

    /** Writes what played since the last write (a minute or more), and keeps counting from now. */
    private fun logWatched() {
        val played = watchCounter.take()
        watchItem?.let { watchLog.record(it, watchStartedAt, played) }
        watchStartedAt = System.currentTimeMillis()
    }

    // Live-vertraging

    /**
     * Per channel: each channel starts where it last held (see [ChannelDelays]), never closer than the
     * setting, then steps safer on stalls. The stream already playing keeps its place: a stall has put it
     * further back already; "terug naar live" and the next visit start at the new delay.
     */
    private var delaySetting = LiveDelay.DEFAULT
    private var channelDelays = ""
    private var delayStepper = LiveDelayStepper(LiveDelay.DEFAULT)
    private val liveDelay get() = delayStepper.delay
    private var delayCounter = WatchCounter()

    private fun delayLabel() = "${liveDelay.label} · ca. ${liveDelay.offsetMs / 1000} s" + if (liveDelay != delaySetting) " · deze zender" else ""

    private fun delayStart(streamId: Int) {
        val start = ChannelDelays.start(delaySetting, ChannelDelays.parse(channelDelays)[streamId], LocalDate.now().toEpochDay())
        if (start != delaySetting) Log.i("LiveDelay", "channel $streamId starts at ${start.label}")
        delayStepper = LiveDelayStepper(start)
    }

    private fun delayTick(now: Long) {
        delayCounter.tick(now, player.isPlaying)
        val left = delayStepper.tick(now, player.isPlaying, player.playbackState == Player.STATE_BUFFERING) ?: return
        Log.i("LiveDelay", "${left.label} stalled ${LiveDelayStepper.STEP_STALLS}×, now ${liveDelay.label}")
        _state.update { it.copy(liveDelay = delayLabel()) }
        liveDelayStore.record(left, delayCounter.take(), LiveDelayStepper.STEP_STALLS)
        healthId?.let { channelDelayEnded(it, LiveDelayStepper.STEP_STALLS) }
    }

    /** What played at [liveDelay] so far goes into the setting's week line and the channel's memory. */
    private fun delayEnd() {
        healthId?.let { channelDelayEnded(it, delayStepper.stalls) }
        liveDelayStore.record(liveDelay, delayCounter.take(), delayStepper.stalls)
        delayStepper.restartCount()
    }

    private fun channelDelayEnded(streamId: Int, stalls: Int) {
        if (stalls == 0) return
        channelDelays = ChannelDelays.after(channelDelays, streamId, delaySetting, liveDelay, stalls, LocalDate.now().toEpochDay())
        liveDelayStore.channelEnded(streamId, delaySetting, liveDelay, stalls)
    }

    // Zenderstatus

    private var healthId: Int? = null
    private var healthCounter = WatchCounter()
    private var stall = StallDetector()
    private var healthFailed = false

    private fun healthStart(streamId: Int) {
        healthEnd()
        healthId = streamId
        delayStart(streamId)
    }

    /** One live session ends (zap, catch-up, leaving): how it went goes into the channel's record. */
    private fun healthEnd() {
        healthId?.let { channelHealth.record(it, healthCounter.take(), stall.stalls, healthFailed) }
        delayEnd()
        qualityEnd()
        healthId = null
        healthCounter = WatchCounter()
        stall = StallDetector()
        healthFailed = false
    }

    // Afspeelkwaliteit

    /** What played until now goes into Instellingen → Kijken → Afspeelkwaliteit, and a new measurement starts.
     *  Also on Home: Android may close BUIS after that, and the evening that stalled would be missing. */
    fun qualityEnd() {
        val format = player.videoFormat
        meter.session(System.currentTimeMillis(), isLive, format?.height?.coerceAtLeast(0) ?: 0, format?.frameRate ?: 0f, quality.wired())?.let(quality::record)
        meter = PlaybackMeter()
    }

    // Audio, subtitles and the clock

    private var profilePrefs = UserPrefs()

    /** The profile's languages: the player picks them when the stream has them; otherwise its default. */
    private fun applyProfileTracks() = applyTracks(profilePrefs.subtitleLang)

    /**
     * [subtitleLang] empty = off. Only a track in that language shows: a stream's "default" or
     * "forced" flag must not switch on Polish subtitles when Dutch was asked for.
     */
    private fun applyTracks(subtitleLang: String) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setPreferredAudioLanguage(profilePrefs.audioLang.ifEmpty { null })
            .setPreferredTextLanguage(subtitleLang.ifEmpty { null })
            .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
            .setSelectUndeterminedTextLanguage(false)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitleLang.isEmpty())
            .build()
    }

    private fun readTracks(tracks: Tracks) {
        val audio = mutableListOf<TrackOption>()
        val subs = mutableListOf<TrackOption>()
        var audioSelected: Int? = null
        var subSelected: Int? = null
        tracks.groups.forEachIndexed { g, group ->
            for (t in 0 until group.length) {
                if (!group.isTrackSupported(t)) continue
                val f = group.getTrackFormat(t)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        if (group.isTrackSelected(t)) audioSelected = audio.size
                        audio += TrackOption(TrackLabels.audio(f.language, f.label, f.channelCount, audio.size), g, t)
                    }
                    C.TRACK_TYPE_TEXT -> {
                        if (group.isTrackSelected(t)) subSelected = subs.size
                        val forced = f.selectionFlags and C.SELECTION_FLAG_FORCED != 0
                        val online = f.label?.startsWith(TrackLabels.ONLINE) == true
                        subs += TrackOption(TrackLabels.subtitle(f.language, f.label, forced, subs.size), g, t, online)
                    }
                }
            }
        }
        streamSubs = subs
        _state.update { it.copy(audio = audio, audioSelected = audioSelected, subtitles = subs + onlineOptions(), subtitleSelected = subSelected) }
        // A file just fetched from OpenSubtitles is in the tracks now: switch it on.
        pendingOnline?.let { label ->
            val i = subs.indexOfFirst { it.label == label }
            if (i >= 0) {
                pendingOnline = null
                selectSubtitle(i)
            }
        }
    }

    // OpenSubtitles: files for the film or episode, offered after the stream's own subtitles

    private var streamSubs: List<TrackOption> = emptyList()
    private var online: List<SubtitleHit> = emptyList()
    /** Files already added to the media item; their track is among the stream's now. */
    private val onlineLoaded = mutableSetOf<Int>()
    /** The label of a file being added, picked once its track shows up. */
    private var pendingOnline: String? = null
    private var onlineJob: Job? = null

    /** OpenSubtitles' entries in the list: [TrackOption.group] [ONLINE], [TrackOption.track] the index in [online]. */
    private fun onlineOptions() = online.mapIndexedNotNull { i, hit ->
        if (hit.fileId in onlineLoaded) null else TrackOption(onlineLabel(i), ONLINE, i, online = true)
    }

    private fun onlineLabel(i: Int): String {
        val hit = online[i]
        val source = TrackLabels.source(hit.release)
        return TrackLabels.online(hit.language, source, online.take(i).count { it.language == hit.language && TrackLabels.source(it.release) == source })
    }

    /** Searching costs nothing; only a file picked in the list is downloaded. Without an account it finds nothing. */
    private fun searchOnline(query: SubtitleQuery) {
        online = emptyList()
        onlineLoaded.clear()
        pendingOnline = null
        onlineJob?.cancel()
        onlineJob = viewModelScope.launch {
            val languages = listOf(profilePrefs.subtitleLang, "nl", "en").filter { it.isNotEmpty() }.distinct()
            online = runCatching { openSubtitles.search(query, languages) }
                .onFailure { Log.w("OpenSubtitles", "search: ${it.message}") }
                .getOrDefault(emptyList())
            _state.update { it.copy(subtitles = streamSubs + onlineOptions()) }
        }
    }

    /** Downloads the file and adds it to what's playing, at the same position; [readTracks] then switches it on. */
    private fun loadOnline(index: Int) {
        val hit = online.getOrNull(index) ?: return
        val label = onlineLabel(index)
        viewModelScope.launch {
            val file = try {
                openSubtitles.download(hit)
            } catch (e: IOException) {
                note(e.message ?: "Ondertitels ophalen lukte niet.")
                return@launch
            }
            val item = player.currentMediaItem ?: return@launch
            val subtitle = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage(hit.language)
                .setLabel(TrackLabels.ONLINE + label)
                .build()
            val configs = item.localConfiguration?.subtitleConfigurations.orEmpty() + subtitle
            onlineLoaded += hit.fileId
            pendingOnline = label
            player.setMediaItem(item.buildUpon().setSubtitleConfigurations(configs).build(), player.currentPosition)
            player.prepare()
        }
    }

    private fun note(message: String) {
        _state.update { it.copy(subtitleNote = message) }
        viewModelScope.launch {
            delay(6_000)
            _state.update { if (it.subtitleNote == message) it.copy(subtitleNote = null) else it }
        }
    }

    private fun override(option: TrackOption): TrackSelectionOverride? =
        player.currentTracks.groups.getOrNull(option.group)?.let { TrackSelectionOverride(it.mediaTrackGroup, option.track) }

    /** An audio track picked in the player bar, for this title only. */
    fun selectAudio(index: Int) {
        val o = _state.value.audio.getOrNull(index)?.let(::override) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(o).build()
    }

    /** A subtitle track picked in the player bar, or null for off; for this title only. */
    fun selectSubtitle(index: Int?) {
        val builder = player.trackSelectionParameters.buildUpon()
        val option = index?.let { _state.value.subtitles.getOrNull(it) }
        if (option?.group == ONLINE) return loadOnline(option.track)
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val o = override(option) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(o)
        }
        player.trackSelectionParameters = builder.build()
    }

    fun togglePause() {
        if (_state.value.speed != null) return normalSpeed()
        if (player.isPlaying) player.pause() else player.play()
    }

    override fun onCleared() {
        // Closed while paused: still in BUIS, so back to the Kijkmodus.
        bioscoop.resume()
        nowOnTv.clear(this)
        // Only if no newer player took over already (a reminder swaps one player for the next).
        watchItem?.takeIf { it.type == ContentType.LIVE }?.let { watchLog.onAir.compareAndSet(it.itemId, null) }
        healthEnd()
        saveNow()
        player.release()
        enricher.playing.update { it - 1 }
    }
}
