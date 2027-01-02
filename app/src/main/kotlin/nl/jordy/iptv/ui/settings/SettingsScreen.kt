package nl.jordy.iptv.ui.settings

import nl.jordy.iptv.ui.components.popupPanel
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Timer
import nl.jordy.iptv.data.settings.LiveDelay
import nl.jordy.iptv.data.settings.LiveDelayStore
import nl.jordy.iptv.data.settings.FrameRateStore
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import nl.jordy.iptv.BuildConfig
import nl.jordy.iptv.data.epg.EpgGuide
import nl.jordy.iptv.data.handover.Handover
import nl.jordy.iptv.data.epg.XmltvProbe
import nl.jordy.iptv.data.settings.CountryFilter
import nl.jordy.iptv.data.profile.Pin
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.profile.prefs
import nl.jordy.iptv.player.BreakTimer
import nl.jordy.iptv.player.SleepTimer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.DirectionsCar
import nl.jordy.iptv.ui.theme.GarageCar
import nl.jordy.iptv.ui.theme.Look
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.SwitchVideo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.ui.window.DialogProperties
import nl.jordy.iptv.ui.dream.DreamOverlay
import nl.jordy.iptv.ui.dream.DreamStills
import nl.jordy.iptv.player.TrackLabels
import nl.jordy.iptv.data.subs.OpenSubtitles
import nl.jordy.iptv.data.subs.OpenSubtitlesLogin
import nl.jordy.iptv.data.profile.Bedtime
import nl.jordy.iptv.ui.profiles.PinDialog
import androidx.compose.runtime.rememberCoroutineScope
import nl.jordy.iptv.data.settings.UserPrefs
import nl.jordy.iptv.data.xtream.NameParser
import nl.jordy.iptv.ui.components.Focus
import nl.jordy.iptv.ui.components.ListItemSurface
import nl.jordy.iptv.ui.components.TvTextField
import nl.jordy.iptv.data.repo.FollowRepository
import nl.jordy.iptv.data.repo.FollowMatch
import nl.jordy.iptv.ui.reminders.FollowDialog
import nl.jordy.iptv.ui.reminders.WaitListDialog
import nl.jordy.iptv.ui.reminders.CalendarDialog
import nl.jordy.iptv.data.repo.CalendarRepository
import nl.jordy.iptv.data.db.CalendarEntity
import nl.jordy.iptv.data.db.ChannelPick
import androidx.compose.material.icons.filled.CalendarMonth
import nl.jordy.iptv.data.auth.SubscriptionData
import kotlinx.coroutines.flow.mapLatest
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.repo.EpgRepository
import nl.jordy.iptv.data.repo.LibraryRepository
import nl.jordy.iptv.data.repo.MovieEnricher
import nl.jordy.iptv.ui.components.PrimaryButton
import nl.jordy.iptv.ui.components.SecondaryButton
import nl.jordy.iptv.ui.theme.onLight
import nl.jordy.iptv.ui.theme.Brand
import nl.jordy.iptv.ui.theme.OnBrand
import nl.jordy.iptv.ui.theme.BrandText
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.components.AvatarCircle
import nl.jordy.iptv.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import nl.jordy.iptv.data.settings.PlaybackQuality
import nl.jordy.iptv.data.xtream.SpeedResult
import nl.jordy.iptv.data.xtream.SpeedTest
import nl.jordy.iptv.data.settings.PlaybackQualityStore
import nl.jordy.iptv.player.PlaybackSession
import nl.jordy.iptv.ui.components.ignoreHeldKey
import nl.jordy.iptv.ui.theme.TextSecondary
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class SettingsState(
    val server: String = "",
    val username: String = "",
    val lastSync: String? = null,
    val counts: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val xmltvProbe: XmltvProbe,
    private val credentials: CredentialStore,
    private val subscription: SubscriptionData,
    private val db: AppDatabase,
    private val handover: Handover,
    private val library: LibraryRepository,
    private val epg: EpgRepository,
    private val guide: EpgGuide,
    enricher: MovieEnricher,
    private val follows: FollowRepository,
    private val dream: DreamStills,
    private val calendarRepo: CalendarRepository,
    private val openSubtitles: OpenSubtitles,
    private val liveDelayStore: LiveDelayStore,
    private val frameRateStore: FrameRateStore,
    private val idleStore: nl.jordy.iptv.data.settings.IdleTestbeeldStore,
    private val waitRepo: nl.jordy.iptv.data.repo.WaitRepository,
    private val playbackQualityStore: PlaybackQualityStore,
    private val speedTest: SpeedTest,
) : ViewModel() {
    /** "Laat weten als hij er is": searches this profile waits for, set from Zoeken. */
    val waits = waitRepo.waits.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun stopWaiting(term: String) = viewModelScope.launch { waitRepo.remove(term) }

    /** The screensaver's pictures, to start it by hand. */
    fun dreamStills() = dream.load()

    val followTerms = follows.terms.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Per term what the guide has next, so a term that finds nothing shows it right away. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val followNext = follows.terms.mapLatest { terms ->
        val found = runCatching { follows.upcoming() }.getOrDefault(emptyList())
        terms.associateWith { t -> found.firstOrNull { it.term == t } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    fun follow(term: String) = viewModelScope.launch { follows.add(term) }
    fun unfollow(term: String) = viewModelScope.launch { follows.remove(term) }

    val calendars = calendarRepo.calendars.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val calendarNext = calendarRepo.next().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    suspend fun searchChannels(query: String) = calendarRepo.channels(query)
    suspend fun addCalendar(url: String, name: String?, channel: ChannelPick) = calendarRepo.add(url, name, channel)
    fun setCalendarChannel(calendar: CalendarEntity, channel: ChannelPick) = viewModelScope.launch { calendarRepo.setChannel(calendar, channel) }
    fun removeCalendar(url: String) = viewModelScope.launch { calendarRepo.remove(url) }

    val liveDelay = liveDelayStore.delay.stateIn(viewModelScope, SharingStarted.Eagerly, LiveDelay.DEFAULT)
    val liveDelaySummary = liveDelayStore.summary.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val liveDelayChannels = liveDelayStore.channelsBehind.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    fun cycleLiveDelay() = viewModelScope.launch { liveDelayStore.cycle() }

    val playbackSessions = playbackQualityStore.sessions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Mbit/s so far while the speed test runs (0 = just started), null when it doesn't. */
    val speedRunning = MutableStateFlow<Int?>(null)
    val speedResult = MutableStateFlow<SpeedResult?>(null)
    private var speedJob: kotlinx.coroutines.Job? = null
    fun testSpeed() {
        if (speedJob?.isActive == true) return
        speedRunning.value = 0
        speedJob = viewModelScope.launch {
            try {
                val c = credentials.current()
                val films = db.catalog().newestMovies(3).map { it.streamId to it.containerExtension }
                val r = if (c == null) SpeedResult.Failed else speedTest.run(c, films) { speedRunning.value = it }
                speedResult.value = if (r is SpeedResult.Measured) r.copy(wired = playbackQualityStore.wired()) else r
            } finally {
                speedRunning.value = null
            }
        }
    }
    /** Leaving the screen frees the connection for whatever is opened next. */
    fun stopSpeedTest() { speedJob?.cancel() }

    val matchFrameRate = frameRateStore.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    fun toggleFrameRate() = viewModelScope.launch { frameRateStore.toggle() }

    val idleMinutes = idleStore.minutes.stateIn(viewModelScope, SharingStarted.Eagerly, nl.jordy.iptv.data.settings.IdleTestbeeldStore.DEFAULT)
    fun cycleIdleMinutes() = viewModelScope.launch { idleStore.cycle() }

    val openSubtitlesLogin = openSubtitles.login.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** Null when it signed in and is saved; else what went wrong. */
    suspend fun saveOpenSubtitles(login: OpenSubtitlesLogin): String? = runCatching { openSubtitles.save(login) }.exceptionOrNull()?.let { it.message ?: "Inloggen lukte niet." }
    fun removeOpenSubtitles() = viewModelScope.launch { openSubtitles.clear() }

    /** "1.234 van 19.826 films": how far the background fetch of film details is. */
    val filmInfo = enricher.progress.map { (done, total) ->
        val n = NumberFormat.getIntegerInstance(Locale.forLanguageTag("nl-NL"))
        if (total == 0) "Geen films in je voorkeurslanden." else "${n.format(done)} van ${n.format(total)} films" + if (done >= total) "" else " · wordt op de achtergrond aangevuld"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private val _state = MutableStateFlow(SettingsState())
    val state = _state.asStateFlow()

    val prefs = profiles.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, UserPrefs())
    val profileName = profiles.current.map { it?.name.orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val profile = profiles.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The watching profile's id and the PIN checks before it may be edited (see [ProfileRepository.editGates]). */
    suspend fun editGates(): Pair<Long, List<List<String>>> {
        val all = profiles.all()
        val me = all.first { it.id == profiles.currentId() }
        return me.id to ProfileRepository.editGates(me, all)
    }

    /** "Bijgewerkt 21:04 · 528 zenders", or what's going on with the guide right now. */
    val guideStatus = combine(guide.status, guide.info) { status, info ->
        when (status) {
            EpgGuide.Status.Running -> "Gids ophalen…"
            is EpgGuide.Status.Failed -> "Ophalen mislukt (${status.reason}). Probeer het later opnieuw."
            EpgGuide.Status.Idle -> info?.let {
                val nl = Locale.forLanguageTag("nl-NL")
                val at = DateTimeFormatter.ofPattern("d MMMM HH:mm", nl).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it.refreshedAt))
                "Bijgewerkt $at · ${NumberFormat.getIntegerInstance(nl).format(it.streams)} zenders met gids"
            } ?: "Nog niet opgehaald."
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun refreshGuide() = guide.refresh()

    /** Countries this provider actually has, for the picker. */
    val countries = MutableStateFlow<List<String>>(emptyList())

    // Every row that steps or flips works from the stored profile (profiles.update), not from the
    // value on screen: pressed fast, that value is one press behind and a press got lost.
    fun toggleCountry(code: String) = viewModelScope.launch {
        profiles.update {
            val now = it.prefs.preferredCountries
            // Never empty: with no preferred country the filter would show nothing useful.
            val next = if (code in now) (now - code).ifEmpty { now } else now + code
            it.copy(preferredCountries = next.sorted().joinToString(","))
        }
    }

    /** Debug builds only: how much of the provider's full guide covers the preferred channels. */
    val epgCheck = MutableStateFlow<String?>(null)

    fun checkEpg() = viewModelScope.launch {
        epgCheck.value = "Gids ophalen…"
        epgCheck.value = xmltvProbe.run(prefs.value.preferredCountries).also { android.util.Log.i("EpgCheck", it) }
    }

    fun toggleOnlyPreferred() = viewModelScope.launch { profiles.update { it.copy(onlyPreferred = !it.onlyPreferred) } }
    fun toggleAutoSwitch() = viewModelScope.launch { profiles.update { it.copy(autoSwitch = !it.autoSwitch) } }
    fun cycleLook() = viewModelScope.launch { profiles.update { it.copy(look = Look.of(it.look).next().ordinal) } }
    fun cycleCar() = viewModelScope.launch { profiles.update { it.copy(car = (it.car + 1) % GarageCar.entries.size) } }
    fun cycleSleepTimer() = viewModelScope.launch {
        // Debug builds add 2 minutes, to see the warning without waiting half an hour.
        val choices = if (BuildConfig.DEBUG) SleepTimer.DEBUG_CHOICES else SleepTimer.CHOICES
        profiles.update { it.copy(sleepMinutes = SleepTimer.nextChoice(it.sleepMinutes, choices)) }
    }
    fun cycleBreak() = viewModelScope.launch {
        // Debug builds add a 1-minute choice, to see the break without watching for an hour.
        val choices = if (BuildConfig.DEBUG) BreakTimer.DEBUG_CHOICES else BreakTimer.CHOICES
        profiles.update { it.copy(breakMinutes = BreakTimer.nextChoice(it.breakMinutes, choices)) }
    }
    fun cycleAudioLang() = viewModelScope.launch { profiles.update { it.copy(audioLang = TrackLabels.next(it.audioLang, TrackLabels.AUDIO_CHOICES)) } }
    fun cycleSubtitleLang() = viewModelScope.launch { profiles.update { it.copy(subtitleLang = TrackLabels.next(it.subtitleLang, TrackLabels.SUBTITLE_CHOICES)) } }
    fun cycleBedtime() = viewModelScope.launch { profiles.update { it.copy(bedtime = Bedtime.nextTime(it.bedtime)) } }
    fun cycleBedtimeDays() = viewModelScope.launch { profiles.update { it.copy(bedtimeDays = Bedtime.nextDays(it.bedtimeDays)) } }
    fun cycleBreakLength() = viewModelScope.launch { profiles.update { it.copy(breakLength = BreakTimer.nextChoice(it.breakLength, BreakTimer.LENGTHS)) } }

    // Above init, which already fills them.
    val takeOverOffered = MutableStateFlow(false)
    /** What the take-over is doing or why it failed; when it works the app restarts. */
    val takeOverStatus = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            launch { takeOverOffered.value = handover.offered() }
            val c = credentials.current()
            val dao = db.catalog()
            val nl = Locale.forLanguageTag("nl-NL")
            val n = NumberFormat.getIntegerInstance(nl)
            _state.value = SettingsState(
                // Host and port only: the password never shows on screen.
                server = c?.baseUrl?.let { "${it.host}:${it.port}" } ?: "–",
                username = c?.username ?: "–",
                lastSync = db.syncInfo().get()?.lastSyncAt?.let {
                    DateTimeFormatter.ofPattern("d MMMM HH:mm", nl).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
                },
                counts = "${n.format(dao.liveCount())} zenders · ${n.format(dao.movieCount())} films · ${n.format(dao.seriesCount())} series",
            )
            countries.value = CountryFilter.countries(dao.allCategories(), profiles.currentPrefs().preferredCountries)
        }
    }

    /**
     * Wipes everything tied to this provider: catalog, profiles, favourites and resume positions
     * only make sense for its ids, and viewing history shouldn't outlive the login it belongs to.
     * The next sync creates a fresh first profile.
     */
    /** Grown-up PINs that guard "Alles wissen" once a kids profile exists (same rule as managing profiles). */
    suspend fun wipeLock(): List<String> = ProfileRepository.managementLock(profiles.all())

    fun takeOver() = viewModelScope.launch {
        takeOverStatus.value = "Bezig met overnemen…"
        if (handover.fetch()) handover.restart() else takeOverStatus.value = "Niet gelukt. Er is niets veranderd."
    }

    fun wipeAll(then: () -> Unit) = viewModelScope.launch {
        subscription.wipeAll()
        library.clearCache()
        epg.clearCache()
        credentials.clear()
        then()
    }

    /** Forgets the subscription and the provider's catalog; profiles, history and film details stay (see [SubscriptionData]). */
    fun logout(then: () -> Unit) = viewModelScope.launch {
        subscription.onLogout(credentials.current())
        library.clearCache()
        epg.clearCache()
        credentials.clear()
        then()
    }
}

/**
 * Settings in sections, split by whom they affect: the watching profile's (Profiel, Kijken, Volgen,
 * Pauze en bedtijd) and the household's (Catalogus en gids, Abonnement). Profiles themselves are
 * managed from "Wie kijkt er?".
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(onRefreshCatalog: () -> Unit, onLoggedOut: () -> Unit, onEditProfile: (Long) -> Unit, onOpenHistory: () -> Unit, onOpenChannelHealth: () -> Unit, onOpenTasteProfile: () -> Unit, vm: SettingsViewModel = hiltViewModel(), bioscoopVm: BioscoopViewModel = hiltViewModel()) {
    val haLogin by bioscoopVm.login.collectAsStateWithLifecycle()
    val bioscoop by bioscoopVm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // PIN checks still to pass before "Profiel bewerken" opens, as in "Wie kijkt er?".
    var gates by remember { mutableStateOf<Pair<Long, List<List<String>>>?>(null) }
    var dreamPreview by remember { mutableStateOf(false) }
    fun openEdit() = scope.launch {
        val (id, g) = vm.editGates()
        if (g.isEmpty()) onEditProfile(id) else gates = id to g
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val profileName by vm.profileName.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val countries by vm.countries.collectAsStateWithLifecycle()
    val takeOverOffered by vm.takeOverOffered.collectAsStateWithLifecycle()
    val takeOverStatus by vm.takeOverStatus.collectAsStateWithLifecycle()
    var confirmTakeOver by remember { mutableStateOf(false) }
    val epgCheck by vm.epgCheck.collectAsStateWithLifecycle()
    val guideStatus by vm.guideStatus.collectAsStateWithLifecycle()
    val filmInfo by vm.filmInfo.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var wipePin by remember { mutableStateOf<List<String>?>(null) }
    /** What the grown-up's PIN opens: wiping, or taking over (which replaces the profiles too). */
    var pinOpens by remember { mutableStateOf<() -> Unit>({}) }
    var pickCountries by remember { mutableStateOf(false) }
    var editFollows by remember { mutableStateOf(false) }
    val followTerms by vm.followTerms.collectAsStateWithLifecycle()
    val followNext by vm.followNext.collectAsStateWithLifecycle()
    var editCalendars by remember { mutableStateOf(false) }
    var showWaits by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    val playbackSessions by vm.playbackSessions.collectAsStateWithLifecycle()
    val calendars by vm.calendars.collectAsStateWithLifecycle()
    val calendarNext by vm.calendarNext.collectAsStateWithLifecycle()
    var editOpenSubtitles by remember { mutableStateOf(false) }
    val openSubtitlesLogin by vm.openSubtitlesLogin.collectAsStateWithLifecycle()
    val liveDelay by vm.liveDelay.collectAsStateWithLifecycle()
    val liveDelaySummary by vm.liveDelaySummary.collectAsStateWithLifecycle()
    val liveDelayChannels by vm.liveDelayChannels.collectAsStateWithLifecycle()

    val matchFrameRate by vm.matchFrameRate.collectAsStateWithLifecycle()

    val waits by vm.waits.collectAsStateWithLifecycle()
    val idleMinutes by vm.idleMinutes.collectAsStateWithLifecycle()

    // Two panes, like the tv's own settings: the sections on the left, each with a line saying how
    // it's set, and the focused section's settings on the right. Entering from the rail lands on
    // the section last used (the first one at the start), never on whatever row is nearest.
    var section by rememberSaveable { mutableStateOf(Section.PROFILE) }
    // Back into the list (from the rail or from a section's settings) lands on the section shown.
    val sectionFocus = remember { Section.entries.associateWith { FocusRequester() } }
    // Into a section always lands on its first setting, not on the row that happens to be level.
    val firstRow = remember { FocusRequester() }
    val top = Modifier.focusRequester(firstRow)
    val summary = mapOf(
        Section.PROFILE to "Profiel, kijkgeschiedenis en smaak",
        Section.WATCHING to "Geluid ${TrackLabels.name(prefs.audioLang, TrackLabels.AUDIO_CHOICES)} · ondertitels ${TrackLabels.name(prefs.subtitleLang, TrackLabels.SUBTITLE_CHOICES)}",
        Section.FOLLOWING to (followTerms + calendars.map { it.name }).distinctBy { it.lowercase() }.joinToString(", ").ifEmpty { "Niets" } + if (prefs.autoSwitch) " · overschakelen aan" else "",
        Section.REST to listOfNotNull(
            prefs.sleepMinutes.takeIf { it > 0 }?.let { "Slaaptimer $it min" },
            prefs.bedtime.takeIf { it >= 0 }?.let { "Bedtijd ${Bedtime.timeName(it)}" },
            prefs.breakMinutes.takeIf { it > 0 }?.let { "Pauze na $it min" },
        ).joinToString(" · ").ifEmpty { "Alles uit" },
        Section.CATALOG to (state.lastSync?.let { "Bijgewerkt $it" } ?: "Nog nooit opgehaald"),
        Section.HOME to bioscoopSummary(haLogin, bioscoop),
        Section.ACCOUNT to "Versie ${BuildConfig.VERSION_NAME} · uitloggen",
        Section.DEV to "EPG",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(
            Modifier.width(280.dp)
                .focusProperties { onEnter = { sectionFocus.getValue(section).requestFocus() } }
                .focusGroup().verticalScroll(rememberScrollState()).padding(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Instellingen", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
            Section.entries.filter { it != Section.DEV || BuildConfig.DEBUG }.forEach { s ->
                when (s) {
                    Section.PROFILE -> Header("Voor $profileName") { profile?.let { AvatarCircle(it.name, it.avatar, 24.dp, face = it.face) } }
                    Section.CATALOG -> Header("Voor iedereen") {
                        Image(painterResource(R.drawable.ic_buis), contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                    else -> Unit
                }
                SectionItem(
                    s, summary.getValue(s), selected = section == s,
                    onFocus = { section = s },
                    modifier = Modifier.focusRequester(sectionFocus.getValue(s)),
                )
            }
        }
        Column(
            Modifier.width(520.dp)
                .focusProperties { onEnter = { firstRow.requestFocus() } }
                .focusGroup().verticalScroll(rememberScrollState()).padding(top = 52.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (section) {
                Section.PROFILE -> {
                    SettingRow("Profiel bewerken", "Naam, avatar, pincode en kinderprofiel.", leading = Icons.Filled.Person, onClick = { openEdit() }, modifier = top)
                    SettingRow("Kijkgeschiedenis", "Wat er op dit profiel is gekeken, en het weekoverzicht.", leading = Icons.Filled.History, onClick = onOpenHistory)
                    SettingRow("Mijn smaak", "Wat BUIS uit je duimen haalt voor Voor jou; hier wis je het ook.", leading = Icons.Filled.ThumbUp, onClick = onOpenTasteProfile)
                    SettingRow("Uiterlijk", leading = Icons.Filled.Palette, value = Look.of(profile?.look ?: 0).label, onClick = vm::cycleLook)
                    // Only Garage has a car behind its screens; each OK shows the next one at once.
                    if (Look.of(profile?.look ?: 0) == Look.GARAGE) {
                        SettingRow("Auto", leading = Icons.Filled.DirectionsCar, value = GarageCar.of(profile?.car ?: 0).label, onClick = vm::cycleCar)
                    }
                }
                Section.WATCHING -> {
                    SettingRow("Geluid", leading = Icons.Filled.Audiotrack, value = TrackLabels.name(prefs.audioLang, TrackLabels.AUDIO_CHOICES), onClick = vm::cycleAudioLang, modifier = top)
                    SettingRow("Ondertitels", leading = Icons.Filled.Subtitles, value = TrackLabels.name(prefs.subtitleLang, TrackLabels.SUBTITLE_CHOICES), onClick = vm::cycleSubtitleLang)
                    SettingRow(
                        "Live-vertraging",
                        // The week line says how each one held up; before that, what it does. Channels that
                        // needed more margin start further back by themselves; the row says how many.
                        listOfNotNull(
                            liveDelaySummary?.let { "Afgelopen week: $it" }
                                ?: "Hoe ver achter de provider live begint. Korter is eerder bij, maar hapert sneller. Voor iedereen in huis.",
                            liveDelayChannels.takeIf { it > 0 }?.let {
                                if (it == 1) "1 zender hapert hierop en begint verder terug." else "$it zenders haperen hierop en beginnen verder terug."
                            },
                        ).joinToString(" "),
                        leading = Icons.Filled.Timer,
                        value = "${liveDelay.label} · ca. ${liveDelay.offsetMs / 1000} s",
                        onClick = vm::cycleLiveDelay,
                    )
                    SettingRow("Afspeelkwaliteit", PlaybackQuality.summary(playbackSessions), leading = Icons.Filled.Speed, onClick = { showQuality = true })
                    SpeedTestRow(vm)
                    SettingRow(
                        "Beeldfrequentie volgen",
                        "De tv schakelt naar 24 Hz voor films en 50 Hz voor tv: vloeiender beweging, maar 1 à 2 s zwart bij het wisselen. Voor iedereen in huis.",
                        leading = Icons.Filled.Tv,
                        toggle = matchFrameRate,
                        onClick = vm::toggleFrameRate,
                    )
                    SettingRow(
                        "OpenSubtitles",
                        "Meer ondertitels bij films en series, voor iedereen in huis.",
                        leading = Icons.Filled.ClosedCaption,
                        value = openSubtitlesLogin?.username ?: "Niet ingesteld",
                        onClick = { editOpenSubtitles = true },
                    )
                    SettingRow(
                        "Voorkeurslanden",
                        leading = Icons.Filled.Public,
                        value = prefs.preferredCountries.sorted().joinToString(", ") { NameParser.countryName(it) },
                        onClick = { pickCountries = true },
                    )
                    SettingRow("Alleen voorkeurslanden", leading = Icons.Filled.FilterAlt, toggle = prefs.onlyPreferred, onClick = vm::toggleOnlyPreferred)
                    SettingRow(
                        "Screensaver",
                        "Beelden uit je films en series als niemand de afstandsbediening aanraakt, behalve tijdens het kijken. Voor iedereen in huis.",
                        leading = Icons.Filled.Tv,
                        value = nl.jordy.iptv.data.settings.IdleTestbeeldStore.label(idleMinutes),
                        onClick = vm::cycleIdleMinutes,
                    )
                    SettingRow("Screensaver bekijken", onClick = { dreamPreview = true }, leading = Icons.Filled.Wallpaper)
                }
                Section.FOLLOWING -> {
                    SettingRow("Volgen", "Zoektermen voor de gids; BUIS meldt het als iets bijna begint.", leading = Icons.Filled.Visibility, value = followTerms.joinToString(", ").ifEmpty { "Niets" }, onClick = { editFollows = true }, modifier = top)
                    SettingRow(
                        "Agenda's",
                        "Een agenda op een vaste zender, voor sport zonder gids.",
                        leading = Icons.Filled.CalendarMonth,
                        value = calendars.map { it.name }.distinct().joinToString(", ").ifEmpty { "Geen" },
                        onClick = { editCalendars = true },
                    )
                    SettingRow(
                        "Automatisch overschakelen",
                        "Begint iets dat je volgt, dan schakelt BUIS na 10 seconden over.",
                        leading = Icons.Filled.SwitchVideo,
                        toggle = prefs.autoSwitch,
                        onClick = vm::toggleAutoSwitch,
                    )
                    // Set from Zoeken ("Laat weten als hij er is"); one row, as the list can get long.
                    SettingRow(
                        "Waar je op wacht",
                        "Films en series die er nog niet zijn; BUIS meldt het als ze binnenkomen.",
                        leading = Icons.Filled.HourglassEmpty,
                        value = when (waits.size) { 0 -> "Niets"; 1 -> "1 titel"; else -> "${waits.size} titels" },
                        onClick = { showWaits = true },
                    )
                }
                Section.REST -> {
                    SettingRow("Slaaptimer", leading = Icons.Filled.Snooze, value = if (prefs.sleepMinutes == 0) "Uit" else "${prefs.sleepMinutes} min", onClick = vm::cycleSleepTimer, modifier = top)
                    SettingRow("Bedtijd", leading = Icons.Filled.Bedtime, value = Bedtime.timeName(prefs.bedtime), onClick = vm::cycleBedtime)
                    if (prefs.bedtime >= 0) {
                        SettingRow("Bedtijd op", leading = Icons.Filled.EventRepeat, value = Bedtime.daysName(prefs.bedtimeDays), onClick = vm::cycleBedtimeDays)
                    }
                    SettingRow("Pauzemoment", leading = Icons.Filled.LocalCafe, value = if (prefs.breakMinutes == 0) "Uit" else "${prefs.breakMinutes} min", onClick = vm::cycleBreak)
                    if (prefs.breakMinutes > 0) {
                        SettingRow("Pauzeduur", leading = Icons.Filled.HourglassEmpty, value = "${prefs.breakLength} min", onClick = vm::cycleBreakLength)
                    }
                }
                Section.CATALOG -> {
                    SettingRow(
                        "Catalogus vernieuwen",
                        state.lastSync?.let { "Bijgewerkt $it · ${state.counts}" } ?: "Nog nooit opgehaald.",
                        leading = Icons.Filled.Refresh,
                        onClick = onRefreshCatalog,
                        modifier = top,
                    )
                    SettingRow("Gids vernieuwen", guideStatus, onClick = vm::refreshGuide, leading = Icons.Filled.EventNote)
                    SettingRow("Zenderstatus", onClick = onOpenChannelHealth, leading = Icons.Filled.NetworkCheck)
                    SettingRow("Filmgegevens", filmInfo, leading = Icons.Filled.Movie)
                }
                Section.HOME -> BioscoopRows(top, bioscoopVm)
                Section.ACCOUNT -> {
                    SettingRow("Versie", "${BuildConfig.VERSION_NAME} · ${BuildConfig.GIT_SHA} · ${BuildConfig.BUILD_DATE}", leading = Icons.Filled.Info)
                    SettingRow("Profielfiguren", "Van game-icons.net, door Lorc, Delapouite en DarkZaitzev. Licentie: CC BY 3.0, zonder achtergrond gebruikt.", leading = Icons.Filled.Person)
                    SettingRow("Server", value = state.server, leading = Icons.Filled.Dns)
                    SettingRow("Gebruiker", value = state.username, leading = Icons.Filled.AccountCircle)
                    if (takeOverOffered) {
                        SettingRow(
                            "Overnemen van BUIS",
                            takeOverStatus ?: "Login, profielen en instellingen van de gewone BUIS op deze tv",
                            leading = Icons.Filled.Download,
                            onClick = {
                                scope.launch {
                                    val lock = vm.wipeLock()
                                    if (lock.isEmpty()) confirmTakeOver = true else { pinOpens = { confirmTakeOver = true }; wipePin = lock }
                                }
                            },
                        )
                    }
                    SettingRow("Uitloggen", leading = Icons.Filled.Logout, onClick = { confirmLogout = true }, destructive = true, modifier = top)
                    SettingRow(
                        "Alles wissen",
                        leading = Icons.Filled.DeleteForever,
                        onClick = {
                            scope.launch {
                                val lock = vm.wipeLock()
                                if (lock.isEmpty()) confirmWipe = true else { pinOpens = { confirmWipe = true }; wipePin = lock }
                            }
                        },
                        destructive = true,
                    )
                }
                Section.DEV -> {
                    SettingRow("EPG controleren", epgCheck, onClick = vm::checkEpg, leading = Icons.Filled.BugReport, modifier = top)
                }
            }
        }
    }

    if (dreamPreview) {
        Dialog(onDismissRequest = { dreamPreview = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            DreamOverlay(remember { vm.dreamStills() }, onNothing = { dreamPreview = false }, onDone = { dreamPreview = false })
        }
    }

    gates?.let { (id, remaining) ->
        val hashes = remaining.first()
        PinDialog(
            title = if (remaining.size > 1 || hashes.size > 1) "Pincode van een volwassene" else "Pincode van $profileName",
            onPin = { pin ->
                if (hashes.any { Pin.verify(pin, it) }) {
                    val rest = remaining.drop(1)
                    if (rest.isEmpty()) { gates = null; onEditProfile(id) } else gates = id to rest
                    null
                } else "Onjuiste pincode"
            },
            onDismiss = { gates = null },
        )
    }
    if (editFollows) {
        FollowDialog(followTerms, followNext, vm::follow, vm::unfollow, onDismiss = { editFollows = false })
    }
    if (showWaits) WaitListDialog(waits, onRemove = { vm.stopWaiting(it) }, onDismiss = { showWaits = false })
    if (editCalendars) {
        CalendarDialog(
            calendars, calendarNext, CalendarRepository.presets, vm::searchChannels, vm::addCalendar, vm::setCalendarChannel, vm::removeCalendar,
            onDismiss = { editCalendars = false },
        )
    }
    if (pickCountries) {
        CountryDialog(countries, prefs.preferredCountries, vm::toggleCountry, onDismiss = { pickCountries = false })
    }
    if (showQuality) PlaybackQualityDialog(playbackSessions, onDismiss = { showQuality = false })
    if (editOpenSubtitles) OpenSubtitlesDialog(
        current = openSubtitlesLogin,
        onSave = vm::saveOpenSubtitles,
        onRemove = { vm.removeOpenSubtitles(); editOpenSubtitles = false },
        onDismiss = { editOpenSubtitles = false },
    )
    if (confirmLogout) {
        ConsequenceDialog(
            title = "Uitloggen?",
            keeps = listOf("Profielen en pincodes", "Favorieten en Verder kijken", "Zoektermen en herinneringen", "Filmgegevens en genres"),
            loses = listOf("Inloggegevens van dit abonnement", "Catalogus en gids (komen terug bij het inloggen)"),
            note = "Log je daarna in bij een andere provider, dan beginnen favorieten en Verder kijken opnieuw.",
            confirm = "Uitloggen",
            onConfirm = { vm.logout(onLoggedOut) },
            onDismiss = { confirmLogout = false },
        )
    }
    wipePin?.let { hashes ->
        PinDialog(
            title = "Pincode van een volwassene",
            onPin = { pin ->
                if (hashes.any { Pin.verify(pin, it) }) { wipePin = null; pinOpens(); null } else "Onjuiste pincode"
            },
            onDismiss = { wipePin = null },
        )
    }
    if (confirmTakeOver) {
        ConsequenceDialog(
            title = "Overnemen van BUIS?",
            keeps = listOf("BUIS zelf: daar verandert niets"),
            loses = listOf("Profielen, favorieten en kijkgeschiedenis die je in deze app hebt gemaakt"),
            note = "Daarvoor in de plaats komt alles uit BUIS. Daarna lopen de twee apps los van elkaar.",
            confirm = "Overnemen",
            onConfirm = { confirmTakeOver = false; vm.takeOver() },
            onDismiss = { confirmTakeOver = false },
        )
    }
    if (confirmWipe) {
        ConsequenceDialog(
            title = "Alles wissen?",
            keeps = emptyList(),
            loses = listOf(
                "Alle profielen en pincodes",
                "Favorieten en Verder kijken",
                "Zoektermen en herinneringen",
                "Filmgegevens en genres (uren om opnieuw op te halen)",
                "Inloggegevens, catalogus en gids",
            ),
            note = "Dit kan niet ongedaan worden gemaakt.",
            confirm = "Alles wissen",
            onConfirm = { vm.wipeAll(onLoggedOut) },
            onDismiss = { confirmWipe = false },
        )
    }
}

/** The settings' sections, in the left pane: the profile's four, then the household's. */
private enum class Section(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    PROFILE("Profiel", Icons.Filled.Person),
    WATCHING("Kijken", Icons.Filled.Tv),
    FOLLOWING("Volgen", Icons.Filled.Visibility),
    REST("Pauze en bedtijd", Icons.Filled.Bedtime),
    CATALOG("Catalogus en gids", Icons.Filled.EventNote),
    HOME("Kijkmodus", Icons.Filled.Theaters),
    ACCOUNT("Abonnement", Icons.Filled.AccountCircle),
    DEV("Ontwikkeling", Icons.Filled.BugReport),
}

/**
 * A section in the left pane: its name and, under it, how it's set now, so most questions are
 * answered without opening it. Focus picks the section; the one shown stays marked while focus is
 * in its settings.
 */
@Composable
private fun SectionItem(section: Section, summary: String, selected: Boolean, onFocus: () -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Surface(
        // OK goes into the section, the same as Right.
        onClick = { focus.moveFocus(FocusDirection.Right) },
        modifier = modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.choice(selected),
        border = Focus.outline(10.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.tv.material3.Icon(section.icon, contentDescription = null, tint = androidx.tv.material3.LocalContentColor.current, modifier = Modifier.padding(end = 14.dp).size(22.dp))
            Column {
                Text(section.title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A section: whose settings these are, with their avatar (or the BUIS logo for the household), so
 * "Voor Bas" and "Voor iedereen" read as two different places, not as two captions.
 */
@Composable
internal fun Header(title: String, description: String? = null, icon: (@Composable () -> Unit)? = null) {
    Row(Modifier.padding(start = 14.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let {
            it()
            Spacer(Modifier.width(12.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        }
    }
}

/** Tests how fast films come in from the provider; the number runs along while it measures. */
@Composable
private fun SpeedTestRow(vm: SettingsViewModel) {
    val running by vm.speedRunning.collectAsStateWithLifecycle()
    val result by vm.speedResult.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.stopSpeedTest() } }
    SettingRow(
        "Snelheid testen",
        when {
            running != null -> "Bezig, dit duurt 10 seconden."
            else -> result?.let(SpeedTest::explain) ?: "Haalt 10 seconden lang een film op bij de provider en meet hoe snel dat gaat."
        },
        leading = Icons.Filled.NetworkCheck,
        value = running?.let { if (it == 0) "Meten…" else SpeedTest.mbit(it) }
            ?: (result as? SpeedResult.Measured)?.let { SpeedTest.mbit(it.kbps) } ?: "Start",
        onClick = vm::testSpeed,
    )
}

/**
 * One setting, Google TV style: name and explanation on the left, current value on the right.
 * Rows without [onClick] only inform, so they aren't focusable and the d-pad skips them.
 */
@Composable
internal fun SettingRow(
    title: String,
    description: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
    /** On/off settings show a switch instead of a value. */
    toggle: Boolean? = null,
    modifier: Modifier = Modifier,
    /** An icon in front: in the player an icon says more than a word ("Geluid"), so [title] may be empty. */
    leading: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    // Icon, title and value share one line and one centre; an explanation goes underneath, under the
    // title, so it never pulls the icon down between its two lines.
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The row's own content colour (light at rest and on focus), never the theme default.
                leading?.let { androidx.tv.material3.Icon(it, contentDescription = null, tint = androidx.tv.material3.LocalContentColor.current, modifier = Modifier.padding(end = 14.dp).size(24.dp)) }
                // The title never wraps or shrinks; a long value gives way instead, cut off at the end.
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (destructive) danger() else androidx.compose.ui.graphics.Color.Unspecified, maxLines = 1, softWrap = false)
                // Values you can change are blue; plain information stays grey.
                Text(
                    value.orEmpty(), style = MaterialTheme.typography.titleMedium, color = if (onClick != null) BrandText else TextSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 24.dp),
                )
                toggle?.let { Switch(it, Modifier.padding(start = 24.dp)) }
            }
            description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(start = if (leading != null) 38.dp else 0.dp)) }
        }
    }
    if (onClick == null) {
        // Not on a Surface, so nothing sets a content colour: give it the light one explicitly.
        androidx.compose.runtime.CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides TextPrimary) { content() }
        return
    }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = Focus.bar(),
        border = Focus.outline(10.dp),
    ) { content() }
}

@Composable
private fun Switch(on: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(width = 44.dp, height = 24.dp).background(if (on) Brand else SwitchOff, RoundedCornerShape(50)).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(18.dp).background(if (on) OnBrand else TextPrimary, CircleShape))
    }
}

private val SwitchOff = androidx.compose.ui.graphics.Color(0xFF4A4D55)

/** Red for "Uitloggen"; darker on the focus bar so it stays readable there. */
@Composable
private fun danger() = androidx.compose.ui.graphics.Color(if (onLight()) 0xFFB42318 else 0xFFFF8A80)

/**
 * What a step costs, before taking it: a check for what stays, a cross for what goes. Focus starts on Annuleren, since
 * both uses throw something away.
 */
/** How the last few sessions on this tv went, and the likely cause when they didn't. */
@Composable
private fun PlaybackQualityDialog(sessions: List<PlaybackSession>, onDismiss: () -> Unit) {
    val close = remember { FocusRequester() }
    val time = remember { DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.forLanguageTag("nl-NL")).withZone(ZoneId.systemDefault()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.ignoreHeldKey().popupPanel().padding(32.dp).width(720.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Afspeelkwaliteit", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
            if (sessions.isEmpty()) Text(PlaybackQuality.summary(sessions), style = MaterialTheme.typography.bodyLarge)
            sessions.take(6).forEach {
                Column {
                    Text("${time.format(Instant.ofEpochMilli(it.at))} · ${PlaybackQuality.explain(it.verdict, it.wired)}", style = MaterialTheme.typography.bodyMedium)
                    Text(PlaybackQuality.line(it), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            PrimaryButton("Sluiten", onDismiss, Modifier.padding(top = 8.dp).focusRequester(close))
        }
    }
    LaunchedEffect(Unit) { close.requestFocus() }
}

@Composable
private fun ConsequenceDialog(
    title: String,
    keeps: List<String>,
    loses: List<String>,
    note: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancel = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.popupPanel().padding(32.dp).width(520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
            keeps.forEach { ConsequenceLine(Icons.Filled.Check, BrandText, it) }
            loses.forEach { ConsequenceLine(Icons.Filled.Close, danger(), it) }
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(top = 8.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 12.dp)) {
                SecondaryButton("Annuleren", onDismiss, Modifier.focusRequester(cancel))
                PrimaryButton(confirm, onConfirm)
            }
        }
    }
    LaunchedEffect(Unit) { cancel.requestFocus() }
}

@Composable
private fun ConsequenceLine(mark: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.tv.material3.Icon(mark, contentDescription = null, tint = color, modifier = Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun CountryDialog(countries: List<String>, selected: Set<String>, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.popupPanel().padding(32.dp).width(420.dp).heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Voorkeurslanden", style = MaterialTheme.typography.headlineMedium)
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(countries) { i, code ->
                    ListItemSurface(
                        text = NameParser.countryName(code),
                        selected = code in selected,
                        checked = code in selected,
                        onClick = { onToggle(code) },
                        modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
            PrimaryButton("Klaar", onDismiss)
        }
    }
    LaunchedEffect(countries.isNotEmpty()) { if (countries.isNotEmpty()) runCatching { first.requestFocus() } }
}
