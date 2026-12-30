package nl.jordy.iptv.ui.components

import nl.jordy.iptv.data.repo.EpgRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** What a channel shows large under focus: what's on, how far it is and what follows. The same on Home, Live TV and Favorieten. */
class ChannelTexts @Inject constructor(private val epg: EpgRepository) {
    /** [nextFirst] in a list to zap from, where what's on next comes before the description. [extra]: "FHD · 2 versies". */
    suspend fun channel(streamId: Int, name: String, logoUrl: String?, nextFirst: Boolean = false, extra: String = ""): Spotlight {
        val (now, next) = epg.nowAndNext(streamId)
        val key = "channel/$streamId"
        val then = next?.let { "Straks om ${clock(it.start)}: ${it.title}" }
        if (now == null) return Spotlight(
            key, name, then ?: "Geen gids voor deze zender",
            text = next?.description?.trim().orEmpty(), ambientUrl = next?.imageUrl ?: ChannelLogos.of(name, logoUrl), logo = next?.imageUrl == null,
        )
        val left = ((now.stop - System.currentTimeMillis() / 1000) / 60).coerceAtLeast(0)
        val about = now.description?.trim()?.ifEmpty { null }
        val facts = listOfNotNull(name, "${clock(now.start)} – ${clock(now.stop)}", now.extra?.episode, now.extra?.genres?.substringBefore(","), extra.ifEmpty { null })
        return Spotlight(
            key, now.title, facts.joinToString(" · "), note = "Nog $left min",
            text = if (nextFirst) listOfNotNull(then, about).joinToString("\n") else (about ?: then).orEmpty(),
            // The guide's pictures are upright, like a poster, so they stand on the right as one.
            progress = now.progress(), ambientUrl = now.imageUrl ?: ChannelLogos.of(name, logoUrl), logo = now.imageUrl == null,
        )
    }

    private fun clock(sec: Long) = CLOCK.format(Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault()))

    private companion object {
        val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
