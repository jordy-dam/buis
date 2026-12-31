package nl.jordy.iptv.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import nl.jordy.iptv.data.xtream.ContentType

/*
 * Catalog rows carry a `generation`: a sync writes the new generation with REPLACE, then deletes
 * everything older. The UI never sees an empty catalog mid-sync, and removed items disappear.
 *
 * Live/movie/series rows are keyed by (categoryId, id): providers list the same item in several
 * categories, and it should show up in each of them.
 */

@Entity(tableName = "category", primaryKeys = ["type", "id"])
data class CategoryEntity(
    val type: ContentType,
    val id: String,
    val name: String,
    val sortIndex: Int,
    val generation: Long,
    /** ISO-ish country tag from the provider's prefix (`┃NL┃ …` → "NL"); null for PPV, sports packs etc. */
    val country: String? = null,
    /** Adult content by the provider's name (`ADULT`, `XXX`, `18+`); hidden on kids profiles. */
    @ColumnInfo(defaultValue = "0") val adult: Boolean = false,
    /** Labels split off the raw name ("PPV", "FHD"), comma-separated; drawn next to the name. */
    @ColumnInfo(defaultValue = "") val badges: String = "",
)

@Entity(tableName = "live_channel", primaryKeys = ["categoryId", "streamId"], indices = [Index("streamId")])
data class LiveChannelEntity(
    val categoryId: String,
    val streamId: Int,
    val name: String,
    val logoUrl: String?,
    val epgChannelId: String?,
    val sortIndex: Int,
    val generation: Long,
    /** Display labels split off the raw name ("4K", "Multi"), comma-separated. */
    @ColumnInfo(defaultValue = "") val badges: String = "",
    /** Provider marks the channel as having catch-up (`⏺` in the name). */
    @ColumnInfo(defaultValue = "0") val catchup: Boolean = false,
    /** Days the panel keeps for "vanaf begin" (`tv_archive_duration`); 0 = none, see [hasArchive]. */
    @ColumnInfo(defaultValue = "0") val archiveDays: Int = 0,
    /** Fingerprint of the provider's entry; the next sync skips the row when it is unchanged. */
    @ColumnInfo(defaultValue = "0") val hash: Long = 0,
) {
    /** The `⏺` mark alone also counts: some panels mark catch-up in the name and leave `tv_archive` at 0. */
    val hasArchive get() = archiveDays > 0 || catchup
}

@Entity(tableName = "movie", primaryKeys = ["categoryId", "streamId"], indices = [Index("streamId")])
data class MovieEntity(
    val categoryId: String,
    val streamId: Int,
    val name: String,
    val posterUrl: String?,
    val rating: Double?,
    val year: Int?,
    val containerExtension: String,
    val addedAt: Long?,
    val sortIndex: Int,
    val generation: Long,
    @ColumnInfo(defaultValue = "") val badges: String = "",
    /** TMDB id from the film list, when the panel sends it. Language versions share it. */
    val tmdbId: Int? = null,
    /** Fingerprint of the provider's entry; the next sync skips the row when it is unchanged. */
    @ColumnInfo(defaultValue = "0") val hash: Long = 0,
)

@Entity(tableName = "series", primaryKeys = ["categoryId", "seriesId"], indices = [Index("seriesId")])
data class SeriesEntity(
    val categoryId: String,
    val seriesId: Int,
    val name: String,
    val coverUrl: String?,
    val backdropUrl: String?,
    val plot: String?,
    val genre: String?,
    val rating: Double?,
    val year: Int?,
    val sortIndex: Int,
    val generation: Long,
    @ColumnInfo(defaultValue = "") val badges: String = "",
    /** Fingerprint of the provider's entry; the next sync skips the row when it is unchanged. */
    @ColumnInfo(defaultValue = "0") val hash: Long = 0,
)

/** Fetched on demand when a series is opened, not during the catalog sync. */
@Entity(tableName = "episode", indices = [Index("seriesId")])
data class EpisodeEntity(
    @PrimaryKey val episodeId: Int,
    val seriesId: Int,
    val season: Int,
    val number: Int,
    val title: String,
    val containerExtension: String,
    val plot: String?,
    val imageUrl: String?,
    val durationSecs: Int?,
)

/**
 * A household member. Their country settings live on the row, so switching profile switches them.
 * [pinHash] is a household lock against children, not security (see [nl.jordy.iptv.data.profile.Pin]).
 */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Index into the built-in avatar colours. */
    val avatar: Int,
    /** Drawn avatar 1..5 (cat, fox, robot, owl, monster), or 0 for the initial letter. */
    @ColumnInfo(defaultValue = "0") val face: Int = 0,
    /** A small gadget on the avatar's lower right (wrench, football…), see [nl.jordy.iptv.ui.components.AvatarGadgets]; 0 = none. */
    @ColumnInfo(defaultValue = "0") val gadget: Int = 0,
    val pinHash: String? = null,
    /** Comma-separated group codes ("NL,BE"). */
    val preferredCountries: String = "NL",
    val onlyPreferred: Boolean = true,
    /** Hides adult categories everywhere. */
    val kids: Boolean = false,
    /** Sleep timer in minutes without a key press, 0 = off (2g). */
    @ColumnInfo(defaultValue = "0") val sleepMinutes: Int = 0,
    /** Pauzemoment: a one-minute break after this many minutes of films/episodes, 0 = off. */
    @ColumnInfo(defaultValue = "0") val breakMinutes: Int = 0,
    /** How long that break lasts, in minutes. */
    @ColumnInfo(defaultValue = "1") val breakLength: Int = 1,
    /** Audio language the player picks when the stream has it ("nl", "en"); empty = the stream's default. */
    @ColumnInfo(defaultValue = "") val audioLang: String = "",
    /** Subtitle language the player switches on when the stream has it; empty = subtitles off. */
    @ColumnInfo(defaultValue = "") val subtitleLang: String = "",
    /** A small clock in the player bar. */
    @ColumnInfo(defaultValue = "1") val showClock: Boolean = true,
    /** Bedtijd in minutes after midnight, -1 = off; see [nl.jordy.iptv.data.profile.Bedtime]. */
    @ColumnInfo(defaultValue = "-1") val bedtime: Int = -1,
    /** The evenings Bedtijd is on, Monday = bit 0; Sunday to Thursday at first. */
    @ColumnInfo(defaultValue = "79") val bedtimeDays: Int = 79,
    /** When something the profile follows starts, the reminder counts down and tunes in by itself. */
    @ColumnInfo(defaultValue = "0") val autoSwitch: Boolean = false,
    /** Pinned categories ("LIVE:3038"), from when that existed; only the guide still reads the live ones ([nl.jordy.iptv.data.epg.EpgGuide]). */
    @ColumnInfo(defaultValue = "") val pinnedCategories: String = "",
    /** The colours the app wears for this profile, an index into [nl.jordy.iptv.ui.theme.Look]; 0 = Standaard. */
    @ColumnInfo(defaultValue = "0") val look: Int = 0,
    /** The car behind Garage's menu screens, an index into [nl.jordy.iptv.ui.theme.GarageCar]; 0 = the 911. */
    @ColumnInfo(defaultValue = "0") val car: Int = 0,
    /** The profile with the highest value is the active one; picking a profile bumps it. */
    val lastUsedAt: Long = 0,
    val createdAt: Long = 0,
)

/** A profile's own channel list ("Mijn gids", "Sport"), mixing channels from any category of the subscription. */
@Entity(
    tableName = "guide",
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")],
)
data class GuideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val position: Int,
)

/** A channel in a guide, in the order the profile put it. Name and logo are a snapshot, as with favourites. */
@Entity(
    tableName = "guide_channel",
    primaryKeys = ["guideId", "streamId"],
    foreignKeys = [ForeignKey(GuideEntity::class, ["id"], ["guideId"], onDelete = ForeignKey.CASCADE)],
)
data class GuideChannelEntity(
    val guideId: Long,
    val streamId: Int,
    val name: String,
    val logoUrl: String?,
    val position: Int,
)

/** Films and series; channels live in guides ([GuideChannelEntity]) since schema 25. */
@Entity(
    tableName = "favorite",
    primaryKeys = ["profileId", "type", "itemId"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class FavoriteEntity(
    val profileId: Long,
    val type: ContentType,
    val itemId: Int,
    val name: String,
    val imageUrl: String?,
    val addedAt: Long,
)

/** Movies use type MOVIE + streamId; episodes use type SERIES + episodeId. */
@Entity(
    tableName = "playback_position",
    primaryKeys = ["profileId", "type", "itemId"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class PlaybackPositionEntity(
    val profileId: Long,
    val type: ContentType,
    val itemId: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

/**
 * A film this profile watched (70% or more played), so its poster gets a check. [filmKey] is [FILM_KEY] at the time: other language versions of the film match too.
 */
@Entity(tableName = "watched_film", primaryKeys = ["profileId", "streamId"])
data class WatchedFilmEntity(
    val profileId: Long,
    val streamId: Int,
    val filmKey: String,
    val at: Long,
)

/** An episode this profile watched (70% or more played): its tile gets a check, and a series whose every episode has one too. */
@Entity(tableName = "watched_episode", primaryKeys = ["profileId", "episodeId"], indices = [Index("seriesId")])
data class WatchedEpisodeEntity(
    val profileId: Long,
    val episodeId: Int,
    val seriesId: Int,
    val at: Long,
)

@Entity(tableName = "sync_info")
data class SyncInfoEntity(
    @PrimaryKey val id: Int = 0,
    val lastSyncAt: Long,
    val generation: Long,
    /** The app install that wrote the catalog; a new install cleans every name again. */
    @ColumnInfo(defaultValue = "0") val salt: Long = 0,
)

/**
 * Full-text index over cleaned titles of the whole catalog, filled during sync. Keyed by
 * (type, itemId) so a hit opens the item; country is kept to rank preferred countries first.
 */
@Fts4(notIndexed = ["type", "itemId", "country", "categoryId"])
@Entity(tableName = "search")
data class SearchEntity(
    val title: String,
    val type: String,
    val itemId: Int,
    val categoryId: String,
    val country: String?,
)

/**
 * The provider's full guide (XMLTV), only for channels in the household's countries and only
 * from two hours ago to a day and a half ahead. Replaced as a whole on every refresh.
 */
@Entity(tableName = "epg_programme", primaryKeys = ["channelId", "start"], indices = [Index("stop")])
data class EpgProgrammeEntity(
    val channelId: String,
    /** Epoch seconds; [stop] is exclusive. */
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String?,
    /** The episode's own title ("Holy Macau!"). The rest below is for the "i" in the player; open guides fill it, the provider's rarely. */
    val subtitle: String? = null,
    /** "S16 E13", or "S1" for a whole season. */
    val episode: String? = null,
    val year: String? = null,
    /** Up to two genres, comma-separated: "Culinair, Reality-competitie". */
    val genres: String? = null,
    /** ISO country code of the production: "US". */
    val country: String? = null,
    val director: String? = null,
    /** Up to four actors or presenters, comma-separated. */
    val cast: String? = null,
    /** A picture of the programme, where the guide has one: the channel's card and the background. */
    val imageUrl: String? = null,
)

/**
 * Which guide channel a live stream uses: its own EPG id, or that of a sibling with the same
 * cleaned name in the same country ("NPO 1 HD" without an id uses the id of "NPO 1").
 */
@Entity(tableName = "epg_channel")
data class EpgChannelEntity(
    @PrimaryKey val streamId: Int,
    val channelId: String,
)

@Entity(tableName = "epg_info")
data class EpgInfoEntity(
    @PrimaryKey val id: Int = 0,
    val refreshedAt: Long,
    /** Live streams that have a guide after this refresh. */
    val streams: Int,
)

/**
 * Per-film details from the provider's `get_vod_info`, fetched in the background (see
 * [nl.jordy.iptv.data.repo.MovieEnricher]) or when a film is opened. Kept across catalog syncs:
 * it's keyed by stream id only, and it took hours to collect.
 */
@Entity(tableName = "movie_info")
data class MovieInfoEntity(
    @PrimaryKey val streamId: Int,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val plot: String?,
    val rating: Double?,
    val fetchedAt: Long,
    /** The request failed; retried after a day. */
    @ColumnInfo(defaultValue = "0") val failed: Boolean = false,
    /** TMDB id from `get_vod_info`: groups language versions whose titles differ. */
    val tmdbId: Int? = null,
    /** Running time from `get_vod_info`, for the length filter at Films; null when the provider has none. */
    val durationSecs: Int? = null,
    /** "2003-05-15" from `get_vod_info`; null when the provider has none or the film was looked up before schema 36. */
    val releaseDate: String? = null,
)

/**
 * A programme on tv a profile follows ("Goede Tijden, Slechte Tijden"): a card under Favorieten › Programma's.
 * Unlike a [FollowEntity] it matches the whole title and gives no reminder.
 */
@Entity(
    tableName = "followed_show",
    primaryKeys = ["profileId", "showKey"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class FollowedShowEntity(
    val profileId: Long,
    /** The title without capitals, accents, signs and article, see [nl.jordy.iptv.data.repo.Shows.key]. */
    val showKey: String,
    val title: String,
    val addedAt: Long,
    /** Start of the newest episode watched from the card; what aired after it is new. */
    @ColumnInfo(defaultValue = "0") val seenUntil: Long = 0,
)

/**
 * When a followed programme was or will be on. Kept apart from the guide, which only reaches two hours back,
 * so an episode can still be watched for as long as the channel's archive has it. Shared by all profiles.
 */
@Entity(tableName = "show_airing", primaryKeys = ["showKey", "start"])
data class ShowAiringEntity(
    val showKey: String,
    val start: Long,
    val stop: Long,
    val streamId: Int,
    val title: String,
    val subtitle: String?,
    val episode: String?,
    val description: String?,
    val imageUrl: String?,
)

/** A search term a profile follows ("Formule 1", "FC Utrecht"): matching programmes get a reminder. */
@Entity(
    tableName = "follow",
    primaryKeys = ["profileId", "term"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class FollowEntity(
    val profileId: Long,
    val term: String,
    val addedAt: Long,
)

/**
 * "Laat weten als hij er is": a search that found no film or series yet ("The Painter"). After every catalog
 * sync the term is searched again; a film or series that wasn't there when the wait started ([known] holds
 * what was, as "MOVIE:123,SERIES:45") is [found]. The wait goes once the profile has seen the card.
 */
@Entity(
    tableName = "wait",
    primaryKeys = ["profileId", "term"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class WaitEntity(
    val profileId: Long,
    val term: String,
    val addedAt: Long,
    val known: String,
    /** "MOVIE" or "SERIES", null while still waiting. */
    val foundType: String? = null,
    val foundId: Int? = null,
    val foundTitle: String? = null,
    val foundImage: String? = null,
)

/**
 * A reminder for one programme on one channel ("this match, tonight"), set from the channel's guide.
 * Unlike a [FollowEntity] term it never matches anything else; it's removed once the programme is over.
 */
@Entity(
    tableName = "reminder",
    primaryKeys = ["profileId", "streamId", "start"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class ReminderEntity(
    val profileId: Long,
    val streamId: Int,
    val start: Long,
    val stop: Long,
    val title: String,
    val channelName: String,
    val categoryId: String,
    val logoUrl: String?,
    val hasArchive: Boolean,
)

/**
 * A calendar a profile follows (the F1 season), on the one channel that shows it: every appointment
 * gets a reminder there, whether or not the guide knows about it. Per profile, like follow terms.
 */
@Entity(
    tableName = "calendar",
    primaryKeys = ["profileId", "url"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class CalendarEntity(
    val profileId: Long,
    val url: String,
    val name: String,
    val streamId: Int,
    val channelName: String,
    val categoryId: String,
    val logoUrl: String?,
    val hasArchive: Boolean,
    val addedAt: Long,
    /** When [url] was last fetched; the same for every profile that follows it. */
    val fetchedAt: Long,
)

/** A calendar's appointments as last fetched, shared by every profile that follows [url]. */
@Entity(tableName = "calendar_event", primaryKeys = ["url", "start", "title"])
data class CalendarEventEntity(
    val url: String,
    val start: Long,
    val stop: Long,
    val title: String,
)


/**
 * What a profile watched: one row per film, episode or channel watched for at least a minute
 * ([nl.jordy.iptv.data.repo.WatchLog.MIN_SECONDS]), so zapping past channels isn't history.
 * Feeds "Kijkgeschiedenis" and the weekoverzicht. Kept 90 days.
 */
@Entity(
    tableName = "watch_log",
    indices = [Index("profileId", "startedAt")],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class WatchLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val type: ContentType,
    /** Stream id for live and films, episode id for series: what "play again" opens. */
    val itemId: Int,
    /** Channel name, film title, or "<series> – <episode>". */
    val title: String,
    /** Live: the programme that was on. */
    val detail: String?,
    val containerExtension: String,
    /** Live: the category to zap through when played again. */
    val categoryId: String?,
    /** Wall clock, epoch ms. */
    val startedAt: Long,
    val seconds: Int,
)

/** One live session for Zenderstatus: how long it played, how often it stalled, whether it failed. Household-wide. */
@Entity(tableName = "channel_check", indices = [Index("streamId")])
data class ChannelCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val streamId: Int,
    val at: Long,
    val playedSeconds: Int,
    val stalls: Int,
    val failed: Boolean,
)

/** A channel the household chose to replace with a steadier version of it; the player plays [toStreamId]. */
@Entity(tableName = "channel_swap")
data class ChannelSwapEntity(
    @PrimaryKey val fromStreamId: Int,
    val toStreamId: Int,
    val at: Long,
)

/** Not used since 2026-12-28 (fast forward replaced the learned intro jump); kept so the household's database needs no migration. */
@Entity(tableName = "series_intro")
data class SeriesIntroEntity(
    @PrimaryKey val seriesId: Int,
    val endMs: Long,
    val learnedAt: Long,
)

/**
 * What a profile thought of a film, for "Voor jou": a swipe in "Leer mijn smaak" or a thumb at the
 * end credits. Keyed by [filmKey] ([FILM_KEY]), so one vote covers every language version.
 * [vote] is 1 (leuk), -1 (niks) or 0 (ken ik niet: not a taste, only kept out of the next round).
 */
@Entity(
    tableName = "taste_vote",
    primaryKeys = ["profileId", "filmKey"],
    foreignKeys = [ForeignKey(ProfileEntity::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class TasteVoteEntity(
    val profileId: Long,
    val filmKey: String,
    /** The version that was voted on: a film's stream id (details in movie_info) or a series id. */
    val streamId: Int,
    val title: String,
    val vote: Int,
    val at: Long,
    /** A film or a series; one taste covers both. */
    @ColumnInfo(defaultValue = "MOVIE") val type: ContentType = ContentType.MOVIE,
)
