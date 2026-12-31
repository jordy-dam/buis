package nl.jordy.iptv.ui.dream

import android.service.dreams.DreamService
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dagger.hilt.android.AndroidEntryPoint
import nl.jordy.iptv.data.epg.EpgGuide
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.ui.theme.IptvTheme
import nl.jordy.iptv.ui.theme.Look
import javax.inject.Inject

/**
 * [DreamScreen] as the tv's own screensaver, also outside BUIS. Picked in the tv's
 * settings (or `adb shell settings put secure screensaver_components nl.jordy.iptv/.ui.dream.BuisDream`
 * where Google TV only offers Ambient mode). Nothing to press: any key wakes the tv as usual.
 */
@AndroidEntryPoint
class BuisDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    @Inject lateinit var stills: DreamStills
    @Inject lateinit var profiles: ProfileRepository
    @Inject lateinit var guide: EpgGuide
    @Inject lateinit var catalog: nl.jordy.iptv.data.sync.CatalogRefresh

    // A DreamService is no LifecycleOwner, but Compose needs one (and a saved-state owner) on its view.
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BuisDream)
            setViewTreeSavedStateRegistryOwner(this@BuisDream)
            setContent {
                val look by profiles.current.collectAsState()
                IptvTheme(Look.of(look?.look ?: 0)) { DreamScreen(remember { stills.load() }) }
            }
        }
        setContentView(view)
        registry.currentState = Lifecycle.State.STARTED
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        registry.currentState = Lifecycle.State.RESUMED
        // Nobody is watching: a good moment for the guide and the catalog.
        guide.refreshIfStale()
        catalog.refreshIfStale()
    }

    override fun onDreamingStopped() {
        registry.currentState = Lifecycle.State.STARTED
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDetachedFromWindow()
    }
}
