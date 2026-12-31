package nl.jordy.iptv.data.repo

import nl.jordy.iptv.data.db.FollowedShowEntity
import nl.jordy.iptv.data.db.SeriesNameRow
import nl.jordy.iptv.data.db.ShowAiringEntity
import nl.jordy.iptv.data.db.ShowAiringRow
import nl.jordy.iptv.data.db.ShowProgrammeRow
import nl.jordy.iptv.player.Catchup
import java.text.Normalizer

/** A followed programme with what there is to see of it. */
data class Show(
    val key: String,
    val title: String,
    val onAir: ShowAiringRow?,
    val next: ShowAiringRow?,
    /** Over, and still in the channel's archive; newest first. */
    val episodes: List<ShowAiringRow>,
    /** The newest episode hasn't been watched from here yet. */
    val isNew: Boolean,
) {
    /** The airing a card takes its picture and channel from. */
    val face: ShowAiringRow? get() = onAir ?: episodes.firstOrNull() ?: next
    val imageUrl: String? get() = (listOfNotNull(onAir) + episodes + listOfNotNull(next)).firstNotNullOfOrNull { it.airing.imageUrl }
}

/** The rules behind Favorieten › Programma's, testable without a database. */
object Shows {
    /** Past airings are kept this long at most; what a channel really keeps is checked when showing them. */
    private const val KEEP_SEC = 31 * 86_400L
    /** Two airings with the same words within this time are one episode and its rerun; the next evening's is another. */
    private const val RERUN_SEC = 20 * 3600L

    /** Guides differ in signs and article: "De Bondgenoten" is "Bondgenoten", "Wie is de Mol?" is "Wie is de mol". */
    fun key(title: String): String = Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        .replace(Regex("^(de|het|een|the) (?=.)"), "")

    /** One airing per programme and time: on the channel that keeps it longest, else the provider's first. */
    fun fresh(rows: List<ShowProgrammeRow>): List<ShowAiringEntity> =
        rows.groupBy { key(it.programme.title) to it.programme.start }.map { (k, same) ->
            val best = same.maxBy { if (it.archiveDays > 0) it.archiveDays else if (it.catchup) 1 else 0 }
            val p = best.programme
            ShowAiringEntity(k.first, p.start, p.stop, best.streamId, p.title, p.subtitle, p.episode, p.description, p.imageUrl)
        }

    /**
     * What's stored after a new guide. It replaces what was still to come and what it lists itself (a start that
     * moved), but not what is over, nor the plans of a channel the new guide has nothing about ([covered]).
     */
    fun merge(stored: List<ShowAiringEntity>, fresh: List<ShowAiringEntity>, keys: Set<String>, covered: Set<Int>, nowSec: Long): List<ShowAiringEntity> {
        val byKey = fresh.groupBy { it.showKey }
        return fresh + stored.filter { s ->
            s.showKey in keys && s.stop > nowSec - KEEP_SEC &&
                (s.stop <= nowSec || s.streamId !in covered) &&
                byKey[s.showKey].orEmpty().none { it.start < s.stop && s.start < it.stop }
        }
    }

    /** The cards: something new to watch first (newest on top), then by when it's on, then the rest by name. */
    fun cards(shows: List<FollowedShowEntity>, airings: List<ShowAiringRow>, nowSec: Long): List<Show> {
        val byKey = airings.groupBy { it.airing.showKey }
        return shows.map { s ->
            val all = byKey[s.showKey].orEmpty().sortedBy { it.airing.start }
            val episodes = dropReruns(all.filter { it.airing.stop <= nowSec && Catchup.kept(it.hasArchive, it.archiveDays, it.airing.start, nowSec) }).reversed()
            val (coming, begun) = all.partition { it.airing.start > nowSec }
            Show(
                s.showKey, s.title,
                onAir = begun.firstOrNull { nowSec < it.airing.stop },
                // Tonight's new episode, not this afternoon's rerun of yesterday's.
                next = coming.firstOrNull { c -> begun.none { sameEpisode(it.airing, c.airing) } } ?: coming.firstOrNull(),
                episodes = episodes,
                // By when it was first on: a rerun that outlives it in the archive doesn't make it new again.
                isNew = episodes.firstOrNull()?.let { e -> begun.first { it === e || sameEpisode(it.airing, e.airing) }.airing.start > s.seenUntil } == true,
            )
        }.sortedWith(
            compareByDescending<Show> { it.isNew }
                .thenByDescending { if (it.isNew) it.episodes.first().airing.start else 0 }
                .thenBy { (it.onAir ?: it.next)?.airing?.start ?: Long.MAX_VALUE }
                .thenBy { it.key },
        )
    }

    private val YEAR = Regex(" ((?:19|20)\\d\\d)$")

    /**
     * The followed programme among the provider's [series] (name and country): Dutch ones first, and where every
     * year is a series of its own ("Goede Tijden, Slechte Tijden (2026)") the latest.
     */
    fun series(key: String, series: List<SeriesNameRow>): Int? = series
        .mapNotNull { s ->
            val k = key(s.name)
            val year = YEAR.find(k)?.groupValues?.get(1)?.toInt()
            if (k == key || k.replace(YEAR, "") == key) Triple(s.seriesId, s.country == "NL", year ?: 0) else null
        }
        .maxWithOrNull(compareBy({ it.second }, { it.third }))?.first

    /** Oldest first in and out; an episode repeated later (the night after) shows once, at its first time. */
    private fun dropReruns(airings: List<ShowAiringRow>): List<ShowAiringRow> {
        val out = mutableListOf<ShowAiringRow>()
        for (a in airings) if (out.none { sameEpisode(it.airing, a.airing) }) out += a
        return out
    }

    private fun sameEpisode(a: ShowAiringEntity, b: ShowAiringEntity): Boolean {
        // "S16" is a whole season, only "S16 E13" is one episode.
        if (a.episode != null && b.episode != null && 'E' in a.episode && 'E' in b.episode) return a.episode == b.episode
        // Without a number only by the episode's own title: every news bulletin of a day has the same description.
        return b.start - a.start < RERUN_SEC && !a.subtitle.isNullOrBlank() && a.subtitle == b.subtitle && a.description == b.description
    }
}
