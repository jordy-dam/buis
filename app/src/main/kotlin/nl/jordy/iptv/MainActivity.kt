package nl.jordy.iptv

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.epg.EpgGuide
import nl.jordy.iptv.data.repo.CalendarRepository
import nl.jordy.iptv.ui.AppNavHost
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.ui.LoginRoute
import nl.jordy.iptv.ui.intro.BuisIntro
import nl.jordy.iptv.ui.intro.BuisOutro
import nl.jordy.iptv.ui.intro.IntroSound
import nl.jordy.iptv.ui.intro.OutroTimeline
import nl.jordy.iptv.ui.ProfilesRoute
import nl.jordy.iptv.ui.ShellRoute
import nl.jordy.iptv.ui.SyncRoute
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.GarageCar
import nl.jordy.iptv.ui.theme.IptvTheme
import nl.jordy.iptv.ui.theme.Look
import nl.jordy.iptv.ui.theme.TextPrimary
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val vm: StartViewModel by viewModels()
    @Inject lateinit var guide: EpgGuide
    @Inject lateinit var calendars: CalendarRepository
    @Inject lateinit var catalog: nl.jordy.iptv.data.sync.CatalogRefresh
    @Inject lateinit var kijkmodus: nl.jordy.iptv.data.home.BioscoopModus
    @Inject lateinit var nowOnTv: nl.jordy.iptv.data.home.NowOnTv

    /** The logo opens the app; not when Android brings back a screen that was already there, or with animations off. */
    private var intro by mutableStateOf(false)
    private var sound: IntroSound? = null
    /** The key that skipped the intro, until it is let go: it must not press anything underneath. */
    private var skipKey = 0

    /** The picture tube going out, on every way to close BUIS. Once on it stays on: the screen is black until Android takes it away. */
    private var outro by mutableStateOf(false)
    private var outroTime by mutableFloatStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intro = savedInstanceState == null && ValueAnimator.areAnimatorsEnabled()
        if (intro) {
            sound = IntroSound(this, lifecycleScope)
            skipOnBack()
        }
        setContent {
            val look by vm.look.collectAsStateWithLifecycle()
            val car by vm.car.collectAsStateWithLifecycle()
            IptvTheme(look, car) {
                // tv Surface provides the content colour; without it Text falls back to black.
                Surface(Modifier.fillMaxSize(), colors = SurfaceDefaults.colors(containerColor = Background, contentColor = TextPrimary)) {
                    val start by vm.start.collectAsStateWithLifecycle()
                    // The first screen is built while the logo stands still, so the work doesn't show.
                    var build by remember { mutableStateOf(!intro) }
                    // The picture falls flat when BUIS closes.
                    val falling = if (outro) Modifier.graphicsLayer { scaleY = OutroTimeline.picture(outroTime) } else Modifier
                    Box(Modifier.fillMaxSize().then(falling)) {
                        if (build || !intro) start?.let { AppNavHost(it) }
                    }
                    if (intro) BuisIntro(ready = { start != null }, onLight = { sound?.play() }, onStill = { build = true }, onDone = { intro = false })
                    if (outro) BuisOutro(time = { outroTime }, onTime = { outroTime = it }, onDone = { super.finish() })
                }
            }
        }
    }

    /** Every way out of BUIS comes past here; it closes once the picture is out. */
    override fun finish() {
        if (outro) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !ValueAnimator.areAnimatorsEnabled()) return super.finish()
        skipIntro()
        outro = true
        // As with the intro: Back would otherwise still reach the screen underneath.
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY) {}
    }

    private fun skipIntro() {
        intro = false
        sound?.stop()
    }

    /**
     * Newer Androids send Back a second time, past [dispatchKeyEvent], straight to the screen underneath: it would ask
     * "BUIS afsluiten?". This goes before any screen, until just after the intro.
     */
    private fun skipOnBack() {
        if (Build.VERSION.SDK_INT < 33) return
        val skip = OnBackInvokedCallback { skipIntro() }
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, skip)
        lifecycleScope.launch {
            snapshotFlow { intro }.first { !it }
            delay(500)
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(skip)
        }
    }

    // Every key counts as someone being there, for the idle testbeeld.
    // Activity's own public method; lint takes it for the androidx.core one of the same name.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        nl.jordy.iptv.data.settings.IdleClock.touch()
        if (outro && event.keyCode !in VOLUME_KEYS) return true
        if (intro && event.action == KeyEvent.ACTION_DOWN && event.keyCode !in VOLUME_KEYS) {
            skipKey = event.keyCode
            skipIntro()
        }
        if (skipKey != 0 && event.keyCode == skipKey) {
            if (event.action == KeyEvent.ACTION_UP) skipKey = 0
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    // Every return to the app is a chance to pick up a newer guide and calendars, in the background.
    // The catalog too, as a safety net: normally the screensaver already did it.
    override fun onStart() {
        super.onStart()
        nl.jordy.iptv.data.settings.IdleClock.touch()
        guide.refreshIfStale()
        calendars.refreshIfStale()
        catalog.refreshIfStale()
        // BUIS on screen is the Kijkmodus: lamps down, music off, until BUIS leaves the screen.
        kijkmodus.enter()
        nowOnTv.appShown()
    }

    override fun onDestroy() {
        super.onDestroy()
        sound?.release()
    }

    override fun onStop() {
        super.onStop()
        skipIntro()
        // Left halfway (Home key): no more frames come, so close now.
        if (outro && !isFinishing) super.finish()
        kijkmodus.leave(recreating = isChangingConfigurations)
    }

    private companion object {
        val VOLUME_KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)
    }
}

/**
 * Picks the first screen: login when there are no credentials, then "Wie kijkt er?" when there is
 * more than one profile, then sync only when there is no catalog yet. A day-old catalog is
 * refreshed in the background ([nl.jordy.iptv.data.sync.CatalogRefresh]).
 */
@HiltViewModel
class StartViewModel @Inject constructor(
    credentials: CredentialStore,
    db: AppDatabase,
    profiles: ProfileRepository,
) : ViewModel() {
    private val _start = MutableStateFlow<Any?>(null)
    val start = _start.asStateFlow()
    /** The watching profile's colours; switching profile switches them. */
    val look = profiles.current.map { Look.of(it?.look ?: 0) }.stateIn(viewModelScope, SharingStarted.Eagerly, Look.STANDARD)
    /** The car behind Garage's menu screens. */
    val car = profiles.current.map { GarageCar.of(it?.car ?: 0) }.stateIn(viewModelScope, SharingStarted.Eagerly, GarageCar.PORSCHE)

    init {
        viewModelScope.launch {
            val creds = runCatching { credentials.current() }.getOrNull()
            profiles.ensureOne()
            val noCatalog = db.syncInfo().get() == null
            _start.value = when {
                creds == null -> LoginRoute
                profiles.all().size > 1 -> ProfilesRoute(atLaunch = true, syncAfter = noCatalog)
                noCatalog -> SyncRoute
                else -> ShellRoute
            }
        }
    }

}
