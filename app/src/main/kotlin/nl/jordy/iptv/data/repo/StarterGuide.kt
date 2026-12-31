package nl.jordy.iptv.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.ChannelLineup.Companion.of
import javax.inject.Inject
import javax.inject.Singleton

// Its own file: "settings" has to stay empty, see SettingsStore.
private val Context.starterGuides by preferencesDataStore("starter_guides")

/**
 * Every profile starts with a "Mijn gids" of ten channels, so there's something to look at and change.
 * Once per profile: whoever deletes it doesn't get it back, and a profile with a guide of its own keeps just that.
 */
@Singleton
class StarterGuide @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profiles: ProfileRepository,
    private val guides: GuideRepository,
    private val lineup: ChannelLineup,
) {
    /** Follows the watching profile; waits for its channels when the catalog is still loading. */
    @OptIn(FlowPreview::class)
    suspend fun run() = profiles.current.filterNotNull().distinctUntilChangedBy { it.id }.collectLatest { p ->
        if (given(p.id)) return@collectLatest
        // Quiet for a moment: during a sync, or right after a switch, the list isn't this profile's yet.
        val channels = lineup.channels.debounce(SETTLE_MS).first { it.isNotEmpty() }
        give(p.id, p.kids, channels)
    }

    private suspend fun given(profileId: Long) = "$profileId" in context.starterGuides.data.first()[GIVEN].orEmpty()

    internal suspend fun give(profileId: Long, kids: Boolean, channels: List<LineupChannel>) {
        if (given(profileId)) return
        val picked = pick(channels, kids).map { PickedChannel(it.channel.streamId, it.channel.name, it.channel.logoUrl) }
        guides.createFirst(profileId, picked)
        context.starterGuides.edit { it[GIVEN] = it[GIVEN].orEmpty() + "$profileId" }
    }

    companion object {
        const val SIZE = 10
        private const val SETTLE_MS = 2_000L
        private val GIVEN = stringSetPreferencesKey("given")

        /** What most people in the Netherlands have under 1 to 10. */
        private val usual = listOf("NPO 1", "NPO 2", "NPO 3", "RTL 4", "RTL 5", "SBS 6", "RTL 7", "Veronica", "NET 5", "RTL 8")

        /** The usual channels, filled up from the top of the list where some are missing; for kids their own. */
        fun pick(all: List<LineupChannel>, kids: Boolean): List<LineupChannel> {
            if (kids) all.of("Kids").take(SIZE).ifEmpty { null }?.let { return it }
            // "VERONICA / DISNEYXD": a channel that shares its number goes by the first name.
            val known = usual.mapNotNull { name ->
                all.firstOrNull { c -> c.versions.any { ChannelMerge.key(it.name.substringBefore(" / ")) == ChannelMerge.key(name) } }
            }
            return (known + all).distinctBy { it.channel.streamId }.take(SIZE)
        }
    }
}
