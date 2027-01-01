package nl.jordy.iptv.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import nl.jordy.iptv.data.db.AppDatabase
import nl.jordy.iptv.data.db.GuideChannelEntity
import nl.jordy.iptv.data.db.GuideEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import javax.inject.Inject
import javax.inject.Singleton

/** A guide with its channels in the profile's order. */
data class Guide(val id: Long, val name: String, val channels: List<GuideChannelEntity>)

/** A channel ticked for a guide that isn't saved yet. */
data class PickedChannel(val streamId: Int, val name: String, val logoUrl: String?)

/**
 * "Maak gids": the channels ticked so far, for a new guide ([guideId] null) or an existing one. Nothing is
 * stored until it's saved, so stopping halfway leaves a guide as it was.
 */
data class GuideDraft(val guideId: Long?, val channels: List<PickedChannel>, private val before: List<PickedChannel> = channels) {
    val changed get() = channels != before

    /** In when it or another of its [versions] is ticked. */
    fun has(streamId: Int, versions: List<Int>): Boolean = channels.any { it.streamId == streamId || it.streamId in versions }

    /** Ticks [c] at the end, or takes it out, whichever of its [versions] was in. */
    fun toggle(c: PickedChannel, versions: List<Int>): GuideDraft =
        copy(channels = if (has(c.streamId, versions)) channels.filterNot { it.streamId == c.streamId || it.streamId in versions } else channels + c)

    companion object {
        fun of(guide: Guide?) = GuideDraft(guide?.id, guide?.channels.orEmpty().map { PickedChannel(it.streamId, it.name, it.logoUrl) })
    }
}

/**
 * The watching profile's own guides ("Mijn gids", "Sport"): channels from any category, in an order
 * the profile chooses. They replace favourite channels; the flows follow a profile switch.
 */
@Singleton
class GuideRepository @Inject constructor(private val db: AppDatabase, private val profiles: ProfileRepository) {
    private val dao = db.guides()

    @OptIn(ExperimentalCoroutinesApi::class)
    val guides: Flow<List<Guide>> = profiles.currentId.flatMapLatest { profile ->
        combine(dao.guides(profile), dao.channelsOf(profile)) { guides, channels ->
            val byGuide = channels.groupBy { it.guideId }
            guides.map { Guide(it.id, it.name, byGuide[it.id].orEmpty()) }
        }
    }

    /** Channels in any of the profile's guides: the heart in Live TV. */
    val channelIds: Flow<Set<Int>> = guides.map { g -> g.flatMap { it.channels }.map { it.streamId }.toSet() }

    /** A blank name becomes "Mijn gids", or "Mijn gids 2" when there is one. Returns the new guide's id. */
    suspend fun create(name: String): Long = create(profiles.currentId(), name)

    private suspend fun create(profile: Long, name: String): Long {
        val now = dao.guidesNow(profile)
        return dao.insert(GuideEntity(profileId = profile, name = name.trim().ifEmpty { freeName(now.map { it.name }) }, position = now.size))
    }

    /** A new guide with its channels, in the order they were ticked. */
    suspend fun create(name: String, channels: List<PickedChannel>): Long {
        // Outside the transaction: it can wait for a query, which may need the connection the transaction holds.
        val profile = profiles.currentId()
        return db.withTransaction { create(profile, name).also { setChannels(it, channels) } }
    }

    /** "Mijn gids" for a profile that has no guide at all; nothing when it has one. */
    suspend fun createFirst(profileId: Long, channels: List<PickedChannel>) = db.withTransaction {
        if (dao.guidesNow(profileId).isEmpty()) setChannels(dao.insert(GuideEntity(profileId = profileId, name = DEFAULT_NAME, position = 0)), channels)
    }

    /** Exactly these channels, in this order. */
    suspend fun setChannels(guideId: Long, channels: List<PickedChannel>) = db.withTransaction {
        dao.clear(guideId)
        dao.upsertChannels(channels.mapIndexed { i, c -> GuideChannelEntity(guideId, c.streamId, c.name, c.logoUrl, i) })
    }

    suspend fun rename(id: Long, name: String) = dao.rename(id, nameOrDefault(name))

    suspend fun delete(id: Long) = dao.delete(id)

    /** Adds the channel to the end of the guide, or takes it out. Returns true when it's now in. */
    suspend fun toggle(guideId: Long, streamId: Int, name: String, logoUrl: String?): Boolean = db.withTransaction {
        val channels = dao.channels(guideId)
        if (channels.any { it.streamId == streamId }) {
            dao.removeChannel(guideId, streamId)
            false
        } else {
            dao.upsertChannels(listOf(GuideChannelEntity(guideId, streamId, name, logoUrl, (channels.maxOfOrNull { it.position } ?: -1) + 1)))
            true
        }
    }

    /** Long-press with one guide or none: toggle in that guide, creating "Mijn gids" first when there's none. */
    suspend fun toggleInOnlyGuide(streamId: Int, name: String, logoUrl: String?): Boolean {
        val guide = dao.guidesNow(profiles.currentId()).firstOrNull()?.id ?: create("")
        return toggle(guide, streamId, name, logoUrl)
    }

    suspend fun remove(guideId: Long, streamId: Int) = dao.removeChannel(guideId, streamId)

    /** Moves a channel one place up ([delta] -1) or down (+1); positions are renumbered 0..n on the way. */
    suspend fun move(guideId: Long, streamId: Int, delta: Int) = db.withTransaction {
        val moved = moved(dao.channels(guideId), streamId, delta)
        dao.upsertChannels(moved.mapIndexed { i, c -> c.copy(position = i) })
    }

    /** Channels of one guide in order, for zapping through it in the player. */
    suspend fun channels(guideId: Long): List<GuideChannelEntity> = dao.channels(guideId)

    companion object {
        const val DEFAULT_NAME = AppDatabase.FIRST_GUIDE_NAME

        /** What a new guide without a name is called, next to guides called [taken]. */
        fun freeName(taken: List<String>): String =
            (sequenceOf(DEFAULT_NAME) + generateSequence(2) { it + 1 }.map { "$DEFAULT_NAME $it" }).first { it !in taken }

        fun nameOrDefault(name: String): String = name.trim().ifEmpty { DEFAULT_NAME }

        /** [channels] with the one for [streamId] swapped with its neighbour; unchanged at either end. */
        fun moved(channels: List<GuideChannelEntity>, streamId: Int, delta: Int): List<GuideChannelEntity> {
            val from = channels.indexOfFirst { it.streamId == streamId }
            val to = from + delta
            if (from < 0 || to !in channels.indices) return channels
            return channels.toMutableList().apply { add(to, removeAt(from)) }
        }
    }
}
