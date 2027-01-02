package nl.jordy.iptv.data.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import nl.jordy.iptv.data.repo.VodRow
import nl.jordy.iptv.data.xtream.ContentType

/** A channel with what its category says about it, for [nl.jordy.iptv.data.repo.ChannelMerge]. */
data class LineupRow(@Embedded val channel: LiveChannelEntity, val categoryName: String, val country: String?)

@Dao
interface CatalogDao {
    @Upsert suspend fun upsertCategories(items: List<CategoryEntity>)
    // REPLACE, not @Upsert: on a filled table @Upsert throws and catches a constraint error per row (50 s of a
    // 109 s daily sync on the tv). Nothing references these rows by foreign key, so delete-and-insert is safe.
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLive(items: List<LiveChannelEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertMovies(items: List<MovieEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSeries(items: List<SeriesEntity>)

    @Query("DELETE FROM category WHERE type = :type AND generation < :generation")
    suspend fun deleteOldCategories(type: ContentType, generation: Long)
    // What the catalog holds per row, for the sync's diff: unchanged rows are skipped or only moved.
    @Query("SELECT categoryId, streamId AS id, hash, sortIndex FROM live_channel") suspend fun liveKeys(): List<CatalogKey>
    @Query("SELECT categoryId, streamId AS id, hash, sortIndex FROM movie") suspend fun movieKeys(): List<CatalogKey>
    @Query("SELECT categoryId, seriesId AS id, hash, sortIndex FROM series") suspend fun seriesKeys(): List<CatalogKey>
    @Query("UPDATE live_channel SET sortIndex = :sortIndex WHERE categoryId = :categoryId AND streamId = :id")
    suspend fun moveLive(categoryId: String, id: Int, sortIndex: Int)
    @Query("UPDATE movie SET sortIndex = :sortIndex WHERE categoryId = :categoryId AND streamId = :id")
    suspend fun moveMovie(categoryId: String, id: Int, sortIndex: Int)
    @Query("UPDATE series SET sortIndex = :sortIndex WHERE categoryId = :categoryId AND seriesId = :id")
    suspend fun moveSeries(categoryId: String, id: Int, sortIndex: Int)
    @Query("DELETE FROM live_channel WHERE categoryId = :categoryId AND streamId = :id") suspend fun deleteLive(categoryId: String, id: Int)
    @Query("DELETE FROM movie WHERE categoryId = :categoryId AND streamId = :id") suspend fun deleteMovie(categoryId: String, id: Int)
    @Query("DELETE FROM series WHERE categoryId = :categoryId AND seriesId = :id") suspend fun deleteSeries(categoryId: String, id: Int)

    // Only categories that actually contain something: providers ship many empty ones.
    @Query("SELECT * FROM category c WHERE c.type = 'LIVE' AND EXISTS (SELECT 1 FROM live_channel x WHERE x.categoryId = c.id) ORDER BY c.sortIndex")
    fun liveCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM category c WHERE c.type = 'MOVIE' AND EXISTS (SELECT 1 FROM movie x WHERE x.categoryId = c.id) ORDER BY c.sortIndex")
    fun movieCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM category c WHERE c.type = 'SERIES' AND EXISTS (SELECT 1 FROM series x WHERE x.categoryId = c.id) ORDER BY c.sortIndex")
    fun seriesCategories(): Flow<List<CategoryEntity>>

    /** Each live category's country, for the player's subtitle rule. */
    @Query("SELECT id, country FROM category WHERE type = 'LIVE'")
    suspend fun liveCategoryCountries(): List<CategoryCountry>

    @Query("SELECT * FROM live_channel WHERE categoryId = :categoryId ORDER BY sortIndex")
    fun livePaged(categoryId: String): PagingSource<Int, LiveChannelEntity>
    /** Full ordered list of a category, for zapping up/down in the player. */
    @Query("SELECT * FROM live_channel WHERE categoryId = :categoryId ORDER BY sortIndex")
    suspend fun liveInCategory(categoryId: String): List<LiveChannelEntity>
    /** Every channel of these countries in the provider's order, for "Alle zenders". */
    @Query(
        "SELECT l.*, c.name AS categoryName, c.country AS country FROM live_channel l JOIN category c ON c.type = 'LIVE' AND c.id = l.categoryId " +
            "WHERE c.country IN (:countries) AND (:hideAdult = 0 OR c.adult = 0) ORDER BY c.sortIndex, l.sortIndex",
    )
    fun lineupRows(countries: List<String>, hideAdult: Boolean): Flow<List<LineupRow>>

    @Query("SELECT * FROM live_channel WHERE streamId IN (:ids) GROUP BY streamId")
    suspend fun liveByIds(ids: List<Int>): List<LiveChannelEntity>

    /** The latest films, for the speed test: the ones most likely to still be there. */
    @Query("SELECT * FROM movie GROUP BY streamId ORDER BY addedAt DESC LIMIT :limit") suspend fun newestMovies(limit: Int): List<MovieEntity>
    /** For a film the catalog came without a poster for; stays until the provider changes the film. */
    @Query("UPDATE movie SET posterUrl = :url WHERE streamId = :streamId AND posterUrl IS NULL") suspend fun fillPoster(streamId: Int, url: String)
    @Query("SELECT streamId, MAX(posterUrl) AS posterUrl FROM movie WHERE streamId IN (:ids) AND posterUrl IS NOT NULL GROUP BY streamId")
    suspend fun posters(ids: List<Int>): List<FilmPoster>
    @Query("SELECT * FROM movie WHERE streamId IN (:ids) GROUP BY streamId")
    suspend fun moviesByIds(ids: List<Int>): List<MovieEntity>

    @Query("SELECT * FROM series WHERE seriesId IN (:ids) GROUP BY seriesId")
    suspend fun seriesByIds(ids: List<Int>): List<SeriesEntity>

    /** Zoeken op mensen: films whose director or cast (from movie_info) holds [pattern]; preferred countries first, best rated first. */
    @Query(
        "SELECT m.*, i.`cast` AS people, i.director AS director, c.adult AS adult FROM movie m JOIN movie_info i ON i.streamId = m.streamId " +
            "LEFT JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "WHERE i.director LIKE :pattern OR i.`cast` LIKE :pattern " +
            "ORDER BY IFNULL(c.country IN (:countries), 0) DESC, m.rating IS NULL, m.rating DESC LIMIT 2000",
    )
    suspend fun moviesByPerson(pattern: String, countries: List<String>): List<MoviePeopleRow>

    /** Only who is in which film, for the films whose director or cast holds [pattern]: a common name is in thousands. */
    @Query("SELECT streamId, `cast` AS people, director FROM movie_info WHERE director LIKE :pattern OR `cast` LIKE :pattern")
    suspend fun credits(pattern: String): List<CreditsRow>

    /** The films [credits] led to, in the order of [moviesByPerson]. */
    @Query(
        "SELECT m.*, i.`cast` AS people, i.director AS director, c.adult AS adult FROM movie m JOIN movie_info i ON i.streamId = m.streamId " +
            "LEFT JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId WHERE m.streamId IN (:ids) " +
            "ORDER BY IFNULL(c.country IN (:countries), 0) DESC, m.rating IS NULL, m.rating DESC",
    )
    suspend fun moviesWithPeople(ids: List<Int>, countries: List<String>): List<MoviePeopleRow>

    /** Zoeken op periode: films from [from] to [to]; preferred countries first, best rated first. */
    @Query(
        "SELECT m.* FROM movie m LEFT JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "WHERE m.year BETWEEN :from AND :to AND (:hideAdult = 0 OR IFNULL(c.adult, 0) = 0) " +
            "ORDER BY IFNULL(c.country IN (:countries), 0) DESC, m.rating IS NULL, m.rating DESC LIMIT 300",
    )
    suspend fun moviesInYears(from: Int, to: Int, countries: List<String>, hideAdult: Boolean): List<MovieEntity>

    @Query(
        "SELECT s.* FROM series s LEFT JOIN category c ON c.type = 'SERIES' AND c.id = s.categoryId " +
            "WHERE s.year BETWEEN :from AND :to AND (:hideAdult = 0 OR IFNULL(c.adult, 0) = 0) " +
            "ORDER BY IFNULL(c.country IN (:countries), 0) DESC, s.rating IS NULL, s.rating DESC LIMIT 300",
    )
    suspend fun seriesInYears(from: Int, to: Int, countries: List<String>, hideAdult: Boolean): List<SeriesEntity>

    /** Films of these categories, light enough to hold all of them; versions share their titleKey. See [VodRow]. */
    @Query(
        "SELECT $FILM_KEY AS titleKey, m.streamId AS id, m.categoryId, m.sortIndex, IFNULL(m.addedAt, 0) AS added, i.genre, i.durationSecs " +
            "FROM movie m LEFT JOIN movie_info i ON i.streamId = m.streamId WHERE m.categoryId IN (:categoryIds)",
    )
    suspend fun movieRows(categoryIds: List<String>): List<VodRow>
    /** The same for series, whose versions [nl.jordy.iptv.data.repo.VodCatalog.seriesKey] finds. */
    @Query("SELECT seriesId, name, year, categoryId, sortIndex, genre FROM series WHERE categoryId IN (:categoryIds)")
    suspend fun seriesRows(categoryIds: List<String>): List<SeriesRow>
    /** Every series of a year, to find the versions of one of them. */
    @Query("SELECT * FROM series WHERE year IS :year")
    suspend fun seriesOfYear(year: Int?): List<SeriesEntity>
    /** Which of these versions of a series was watched last; null when none was. */
    @Query(
        "SELECT seriesId FROM (" +
            "SELECT e.seriesId AS seriesId, p.updatedAt AS at FROM episode e JOIN playback_position p ON p.type = 'SERIES' AND p.itemId = e.episodeId " +
            "WHERE p.profileId = :profileId AND e.seriesId IN (:seriesIds) " +
            "UNION ALL SELECT w.seriesId, w.at FROM watched_episode w WHERE w.profileId = :profileId AND w.seriesId IN (:seriesIds)" +
            ") ORDER BY at DESC LIMIT 1",
    )
    suspend fun lastWatchedSeries(profileId: Long, seriesIds: List<Int>): Int?


    /**
     * Every version of a film in the whole catalog: the same TMDB id (from the list or the film's
     * details), or, without one, the same title and year.
     */
    @Query(
        "SELECT m.*, c.country AS country FROM movie m LEFT JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "LEFT JOIN movie_info i ON i.streamId = m.streamId " +
            "WHERE (:tmdbId IS NOT NULL AND (m.tmdbId = :tmdbId OR i.tmdbId = :tmdbId)) OR (lower(m.name) = lower(:name) AND m.year IS :year) " +
            "GROUP BY m.streamId ORDER BY m.streamId",
    )
    suspend fun movieVersions(name: String, year: Int?, tmdbId: Int?): List<MovieVersionRow>
    @Query("SELECT * FROM movie WHERE streamId = :streamId LIMIT 1")
    suspend fun movie(streamId: Int): MovieEntity?

    @Query("SELECT * FROM series WHERE seriesId = :seriesId LIMIT 1")
    suspend fun series(seriesId: Int): SeriesEntity?

    @Query("SELECT * FROM category") suspend fun allCategories(): List<CategoryEntity>

    /** EPG ids of the channels in the given countries' categories (null where the provider has none). */
    @Query(
        "SELECT l.epgChannelId FROM live_channel l JOIN category c ON c.type = 'LIVE' AND c.id = l.categoryId " +
            "WHERE c.country IN (:countries) GROUP BY l.streamId",
    )
    suspend fun liveEpgIds(countries: List<String>): List<String?>

    /** "Recent toegevoegd" on Home: newest films in the given countries, each film once. */
    @Query(
        "SELECT m.* FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "WHERE c.country IN (:countries) AND (:hideAdult = 0 OR c.adult = 0) AND m.addedAt IS NOT NULL " +
            "GROUP BY COALESCE(CAST(m.tmdbId AS TEXT), lower(m.name) || '|' || IFNULL(m.year, '')) ORDER BY m.addedAt DESC LIMIT :limit",
    )
    fun recentMovies(countries: List<String>, hideAdult: Boolean, limit: Int): Flow<List<MovieEntity>>

    @Query("SELECT id FROM category WHERE type = :type AND adult = 1")
    suspend fun adultCategoryIds(type: ContentType): List<String>

    /**
     * Live streams the guide covers, with what it needs (cleaned name, EPG id): those in the given
     * countries, plus pinned categories and favourite channels, whatever their country ("Ziggo Kabel",
     * "Canal+" and sports packs often carry no country tag).
     */
    @Query(
        "SELECT l.streamId, l.name, l.epgChannelId, c.country FROM live_channel l " +
            "JOIN category c ON c.type = 'LIVE' AND c.id = l.categoryId " +
            "WHERE c.country IN (:countries) OR l.categoryId IN (:categoryIds) OR l.streamId IN (:streamIds) GROUP BY l.streamId",
    )
    suspend fun liveForGuide(countries: List<String>, categoryIds: List<String> = emptyList(), streamIds: List<Int> = emptyList()): List<LiveGuideRow>

    @Query("SELECT COUNT(*) FROM live_channel") suspend fun liveCount(): Int
    @Query("SELECT COUNT(*) FROM movie") suspend fun movieCount(): Int
    @Query("SELECT COUNT(*) FROM series") suspend fun seriesCount(): Int
}

@Dao
interface EpisodeDao {
    @Upsert suspend fun upsert(items: List<EpisodeEntity>)
    @Query("DELETE FROM episode WHERE seriesId = :seriesId") suspend fun deleteForSeries(seriesId: Int)
    @Query("SELECT * FROM episode WHERE seriesId = :seriesId ORDER BY season, number")
    fun forSeries(seriesId: Int): Flow<List<EpisodeEntity>>
    @Query("SELECT * FROM episode WHERE seriesId = :seriesId") suspend fun ofSeries(seriesId: Int): List<EpisodeEntity>
    @Query("SELECT DISTINCT season FROM episode WHERE seriesId = :seriesId") suspend fun seasons(seriesId: Int): List<Int>
    @Query("SELECT * FROM episode WHERE episodeId = :episodeId") suspend fun episode(episodeId: Int): EpisodeEntity?
}

@Dao
interface ProfileDao {
    @Insert suspend fun insert(item: ProfileEntity): Long
    @Update suspend fun update(item: ProfileEntity)
    @Query("DELETE FROM profile WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM profile ORDER BY createdAt, id") fun observeAll(): Flow<List<ProfileEntity>>
    @Query("SELECT * FROM profile ORDER BY createdAt, id") suspend fun all(): List<ProfileEntity>
    @Query("SELECT * FROM profile WHERE id = :id") suspend fun get(id: Long): ProfileEntity?
    /** Makes [id] the most recently used; strictly newest even when two picks share a millisecond. */
    @Query("UPDATE profile SET lastUsedAt = MAX(:at, (SELECT MAX(lastUsedAt) FROM profile) + 1) WHERE id = :id")
    suspend fun touch(id: Long, at: Long)
}

/** Everything here is per profile: every query takes the profile it belongs to. */
@Dao
interface FavoriteDao {
    @Upsert suspend fun upsert(item: FavoriteEntity)
    @Query("DELETE FROM favorite WHERE profileId = :profileId AND type = :type AND itemId = :itemId")
    suspend fun delete(profileId: Long, type: ContentType, itemId: Int)
    @Query("SELECT EXISTS (SELECT 1 FROM favorite WHERE profileId = :profileId AND type = :type AND itemId = :itemId)")
    suspend fun isFavorite(profileId: Long, type: ContentType, itemId: Int): Boolean
    @Query("SELECT EXISTS (SELECT 1 FROM favorite WHERE profileId = :profileId AND type = :type AND itemId = :itemId)")
    fun observeIsFavorite(profileId: Long, type: ContentType, itemId: Int): Flow<Boolean>
    @Query("SELECT * FROM favorite WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun all(profileId: Long): Flow<List<FavoriteEntity>>
    @Query("SELECT itemId FROM favorite WHERE profileId = :profileId AND type = :type")
    fun ids(profileId: Long, type: ContentType): Flow<List<Int>>
}

/** A profile's guides and their channels, see [GuideEntity]. */
@Dao
interface GuideDao {
    @Insert suspend fun insert(guide: GuideEntity): Long
    @Query("UPDATE guide SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM guide WHERE id = :id")
    suspend fun delete(id: Long)
    @Query("SELECT * FROM guide WHERE profileId = :profileId ORDER BY position, id")
    fun guides(profileId: Long): Flow<List<GuideEntity>>
    @Query("SELECT * FROM guide WHERE profileId = :profileId ORDER BY position, id")
    suspend fun guidesNow(profileId: Long): List<GuideEntity>

    @Upsert suspend fun upsertChannels(channels: List<GuideChannelEntity>)
    @Query("DELETE FROM guide_channel WHERE guideId = :guideId AND streamId = :streamId")
    suspend fun removeChannel(guideId: Long, streamId: Int)
    @Query("DELETE FROM guide_channel WHERE guideId = :guideId")
    suspend fun clear(guideId: Long)
    @Query("SELECT * FROM guide_channel WHERE guideId = :guideId ORDER BY position, name")
    suspend fun channels(guideId: Long): List<GuideChannelEntity>
    /** Every channel in the profile's guides, each guide in its own order. */
    @Query(
        "SELECT c.* FROM guide_channel c JOIN guide g ON g.id = c.guideId WHERE g.profileId = :profileId " +
            "ORDER BY g.position, g.id, c.position, c.name",
    )
    fun channelsOf(profileId: Long): Flow<List<GuideChannelEntity>>
    /** Channels in any profile's guide: the programme guide covers them for the whole household. */
    @Query("SELECT DISTINCT streamId FROM guide_channel")
    suspend fun allChannelIds(): List<Int>
}

@Dao
interface PlaybackDao {
    @Upsert suspend fun upsert(item: PlaybackPositionEntity)
    @Query("DELETE FROM playback_position WHERE profileId = :profileId AND type = :type AND itemId = :itemId")
    suspend fun delete(profileId: Long, type: ContentType, itemId: Int)
    @Query("SELECT * FROM playback_position WHERE profileId = :profileId AND type = :type AND itemId = :itemId")
    suspend fun get(profileId: Long, type: ContentType, itemId: Int): PlaybackPositionEntity?
    @Query("SELECT * FROM playback_position WHERE profileId = :profileId AND type = :type AND itemId = :itemId")
    fun observe(profileId: Long, type: ContentType, itemId: Int): Flow<PlaybackPositionEntity?>
    @Query("SELECT * FROM playback_position WHERE profileId = :profileId AND type = :type")
    fun observeAll(profileId: Long, type: ContentType): Flow<List<PlaybackPositionEntity>>
    /** A film watched to the end; its [FILM_KEY] lets other versions of it match. */
    @Query(
        "INSERT OR IGNORE INTO watched_film (profileId, streamId, filmKey, at) " +
            "SELECT :profileId, m.streamId, $FILM_KEY, :at FROM movie m LEFT JOIN movie_info i ON i.streamId = m.streamId WHERE m.streamId = :streamId LIMIT 1",
    )
    suspend fun markWatched(profileId: Long, streamId: Int, at: Long)
    @Query("SELECT * FROM watched_film WHERE profileId = :profileId")
    fun watched(profileId: Long): Flow<List<WatchedFilmEntity>>
    /** An episode watched (70%); its series comes from the episode list, which the player had to load to play it. */
    @Query("INSERT OR IGNORE INTO watched_episode (profileId, episodeId, seriesId, at) SELECT :profileId, e.episodeId, e.seriesId, :at FROM episode e WHERE e.episodeId = :episodeId")
    suspend fun markEpisodeWatched(profileId: Long, episodeId: Int, at: Long)
    @Query("SELECT episodeId FROM watched_episode WHERE profileId = :profileId")
    fun watchedEpisodes(profileId: Long): Flow<List<Int>>
    @Query("SELECT * FROM watched_episode WHERE profileId = :profileId")
    fun watchedEpisodeRows(profileId: Long): Flow<List<WatchedEpisodeEntity>>
    /**
     * Series whose every known episode is watched, and their other language versions (same title
     * and year, [SERIES_KEY]): the poster's check.
     */
    @Query(
        "SELECT DISTINCT s.seriesId FROM series s WHERE $SERIES_KEY IN (SELECT $SERIES_KEY FROM series s WHERE s.seriesId IN (" +
            "SELECT e.seriesId FROM episode e LEFT JOIN watched_episode w ON w.episodeId = e.episodeId AND w.profileId = :profileId " +
            "GROUP BY e.seriesId HAVING COUNT(w.episodeId) = COUNT(*)))",
    )
    fun completeSeries(profileId: Long): Flow<List<Int>>

    /** "Niet gezien": the film in every version, by stream and by its film key. */
    @Query(
        "DELETE FROM watched_film WHERE profileId = :profileId AND (streamId IN (:streamIds) OR filmKey IN " +
            "(SELECT $FILM_KEY FROM movie m LEFT JOIN movie_info i ON i.streamId = m.streamId WHERE m.streamId IN (:streamIds)))",
    )
    suspend fun unmarkWatched(profileId: Long, streamIds: List<Int>)
    @Query("DELETE FROM watched_episode WHERE profileId = :profileId AND episodeId = :episodeId")
    suspend fun unmarkEpisodeWatched(profileId: Long, episodeId: Int)
    /** A whole series seen by hand: every episode BUIS knows of. */
    @Query("INSERT OR IGNORE INTO watched_episode (profileId, episodeId, seriesId, at) SELECT :profileId, e.episodeId, e.seriesId, :at FROM episode e WHERE e.seriesId = :seriesId")
    suspend fun markSeriesWatched(profileId: Long, seriesId: Int, at: Long)
    @Query("DELETE FROM watched_episode WHERE profileId = :profileId AND seriesId = :seriesId")
    suspend fun unmarkSeriesWatched(profileId: Long, seriesId: Int)

    /** For the log line at start: what's marked, with the film's name, newest first. */
    @Query("SELECT w.filmKey AS filmKey, w.at AS at, (SELECT name FROM movie WHERE streamId = w.streamId LIMIT 1) AS name FROM watched_film w WHERE w.profileId = :profileId ORDER BY w.at DESC")
    suspend fun watchedNames(profileId: Long): List<WatchedName>

    /** "Verder kijken": finished items are already deleted by the resume policy. */
    @Query("SELECT * FROM playback_position WHERE profileId = :profileId AND $NOT_ADULT ORDER BY updatedAt DESC LIMIT :limit")
    fun recent(profileId: Long, limit: Int): Flow<List<PlaybackPositionEntity>>
}

@Dao
interface SearchDao {
    @Insert suspend fun insert(items: List<SearchEntity>)
    @Query("DELETE FROM search WHERE type = :type") suspend fun deleteType(type: String)
    /** Where [ids] sit in the index: one scan of the type, then [deleteRows] by rowid. */
    @Query("SELECT rowid, itemId, categoryId FROM search WHERE type = :type AND itemId IN (:ids)")
    suspend fun refs(type: String, ids: List<Int>): List<SearchRef>
    @Query("DELETE FROM search WHERE rowid IN (:rowids)") suspend fun deleteRows(rowids: List<Long>)

    /**
     * [match] is an FTS4 MATCH expression, built by the search repository from the user's words.
     * Preferred countries are pulled forward before the limit, so a short query on a 100k-item
     * catalog doesn't cut off the Dutch results.
     */
    @Query("SELECT * FROM search WHERE search MATCH :match ORDER BY (country IN (:preferred)) DESC LIMIT :limit")
    suspend fun match(match: String, preferred: List<String>, limit: Int): List<SearchEntity>
}

data class CatalogKey(val categoryId: String, val id: Int, val hash: Long, val sortIndex: Int)
data class SearchRef(val rowid: Long, val itemId: Int, val categoryId: String)

@Dao
interface SyncInfoDao {
    @Upsert suspend fun upsert(item: SyncInfoEntity)
    @Query("SELECT * FROM sync_info WHERE id = 0") suspend fun get(): SyncInfoEntity?
}

data class StreamProgramme(
    val streamId: Int, val start: Long, val stop: Long, val title: String, val description: String?,
    val subtitle: String? = null, val episode: String? = null, val year: String? = null, val genres: String? = null,
    val country: String? = null, val director: String? = null, val cast: String? = null,
)

data class LiveGuideRow(val streamId: Int, val name: String, val epgChannelId: String?, val country: String?)

data class CategoryCountry(val id: String, val country: String?)

@Dao
interface EpgDao {
    @Insert suspend fun insertProgrammes(items: List<EpgProgrammeEntity>)
    @Insert suspend fun insertChannels(items: List<EpgChannelEntity>)
    @Upsert suspend fun upsertInfo(info: EpgInfoEntity)
    @Query("DELETE FROM epg_programme") suspend fun clearProgrammes()
    @Query("DELETE FROM epg_channel") suspend fun clearChannels()
    @Query("SELECT * FROM epg_info WHERE id = 0") suspend fun info(): EpgInfoEntity?
    @Query("SELECT * FROM epg_info WHERE id = 0") fun observeInfo(): Flow<EpgInfoEntity?>

    /** The programme on now (if any) and the ones after it, for one stream. */
    @Query(
        "SELECT p.* FROM epg_programme p JOIN epg_channel c ON c.channelId = p.channelId " +
            "WHERE c.streamId = :streamId AND p.stop > :now ORDER BY p.start LIMIT :limit",
    )
    suspend fun upcoming(streamId: Int, now: Long, limit: Int = 2): List<EpgProgrammeEntity>

    /** Programmes of several streams that overlap [from, to), for the guide grid. */
    @Query(
        "SELECT c.streamId AS streamId, p.start AS start, p.stop AS stop, p.title AS title, p.description AS description, " +
            "p.subtitle AS subtitle, p.episode AS episode, p.year AS year, p.genres AS genres, p.country AS country, p.director AS director, p.`cast` AS `cast` " +
            "FROM epg_programme p JOIN epg_channel c ON c.channelId = p.channelId " +
            "WHERE c.streamId IN (:streamIds) AND p.stop > :from AND p.start < :to ORDER BY p.start",
    )
    suspend fun between(streamIds: List<Int>, from: Long, to: Long): List<StreamProgramme>

}

@Dao
interface MovieInfoDao {
    @Upsert suspend fun upsert(item: MovieInfoEntity)
    @Upsert suspend fun upsertAll(items: List<MovieInfoEntity>)
    @Query("SELECT * FROM movie_info WHERE streamId = :streamId") suspend fun get(streamId: Int): MovieInfoEntity?
    @Query("SELECT * FROM movie_info WHERE streamId IN (:ids)") suspend fun getAll(ids: List<Int>): List<MovieInfoEntity>

    /**
     * Films in the given countries without details yet (or whose last attempt failed before
     * [retryBefore]), in a stable order so a restart continues where it stopped.
     */
    @Query(
        "SELECT DISTINCT m.streamId FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "LEFT JOIN movie_info i ON i.streamId = m.streamId " +
            "WHERE c.country IN (:countries) AND (i.streamId IS NULL OR (i.failed = 1 AND i.fetchedAt < :retryBefore)) " +
            "ORDER BY m.streamId LIMIT :limit",
    )
    suspend fun pending(countries: List<String>, retryBefore: Long, limit: Int): List<Int>

    @Query("SELECT COUNT(DISTINCT m.streamId) FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId WHERE c.country IN (:countries)")
    fun total(countries: List<String>): Flow<Int>

    @Query(
        "SELECT COUNT(DISTINCT m.streamId) FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "JOIN movie_info i ON i.streamId = m.streamId AND i.failed = 0 WHERE c.country IN (:countries)",
    )
    fun done(countries: List<String>): Flow<Int>
}

/** One series across its language versions and categories: title and year (table `s`); "series:" keeps it apart from film keys. */
const val SERIES_KEY = "('series:' || lower(s.name) || '|' || IFNULL(s.year, ''))"

/** One film across its language versions: the TMDB id when known, else title and year (tables `m` and `i`). */
/**
 * For a row with `type` and `itemId`: not a channel or film from an adult category. Kept out of the
 * watch log and Verder kijken, so "what was watched" never shows them (Jordy, 2026-11-25).
 */
const val NOT_ADULT = "NOT ((type = 'LIVE' AND itemId IN (SELECT l.streamId FROM live_channel l JOIN category c ON c.type = 'LIVE' AND c.id = l.categoryId WHERE c.adult = 1)) " +
    "OR (type = 'MOVIE' AND itemId IN (SELECT m.streamId FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId WHERE c.adult = 1)))"

const val FILM_KEY = "COALESCE(CAST(m.tmdbId AS TEXT), CAST(i.tmdbId AS TEXT), lower(m.name) || '|' || IFNULL(m.year, ''))"

data class FilmPoster(val streamId: Int, val posterUrl: String)

data class WatchedName(val filmKey: String, val at: Long, val name: String?)

data class CreditsRow(val streamId: Int, val people: String?, val director: String?)

/** A film with the people from its details, for Zoeken op regisseur of acteur. */
data class MoviePeopleRow(@Embedded val movie: MovieEntity, val people: String?, val director: String?, val adult: Boolean?)

/** What the Series grid needs of a series, see [CatalogDao.seriesRows]. */
data class SeriesRow(val seriesId: Int, val name: String, val year: Int?, val categoryId: String, val sortIndex: Int, val genre: String?)

data class MovieVersionRow(@Embedded val movie: MovieEntity, val country: String?)

/** A guide programme that matches a followed term, with the channel it's on. */
data class FollowMatchRow(
    val term: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val streamId: Int,
    val channelName: String,
    val categoryId: String,
    val archiveDays: Int,
    val catchup: Boolean,
    val logoUrl: String?,
)

@Dao
interface WaitDao {
    @Upsert suspend fun upsert(wait: WaitEntity)
    @Query("SELECT * FROM wait WHERE profileId = :profileId ORDER BY addedAt") fun observe(profileId: Long): Flow<List<WaitEntity>>
    @Query("SELECT * FROM wait WHERE foundId IS NULL") suspend fun open(): List<WaitEntity>
    @Query("DELETE FROM wait WHERE profileId = :profileId AND term = :term") suspend fun delete(profileId: Long, term: String)
}

/** Per profile, like favourites. */
@Dao
interface FollowDao {
    @Upsert suspend fun upsert(item: FollowEntity)
    @Query("DELETE FROM follow WHERE profileId = :profileId AND term = :term") suspend fun delete(profileId: Long, term: String)
    @Query("SELECT * FROM follow WHERE profileId = :profileId ORDER BY addedAt") fun observe(profileId: Long): Flow<List<FollowEntity>>

    /**
     * Programmes between [from] and [until] whose title or description contains one of the profile's
     * terms (SQLite's LIKE ignores case; a cup match is often "KNVB Beker" with the clubs only in the
     * description), on every live channel that uses that guide channel. Duplicates (the same
     * programme on an HD and an FHD channel) are folded by [nl.jordy.iptv.data.repo.FollowMatches].
     */
    @Query(
        "SELECT f.term AS term, p.start AS start, p.stop AS stop, p.title AS title, l.streamId AS streamId, " +
            "l.name AS channelName, l.categoryId AS categoryId, l.archiveDays AS archiveDays, l.catchup AS catchup, l.logoUrl AS logoUrl " +
            "FROM follow f JOIN epg_programme p ON (p.title LIKE '%' || f.term || '%' OR IFNULL(p.description, '') LIKE '%' || f.term || '%') " +
            "JOIN epg_channel c ON c.channelId = p.channelId JOIN live_channel l ON l.streamId = c.streamId " +
            "LEFT JOIN category k ON k.type = 'LIVE' AND k.id = l.categoryId " +
            "WHERE f.profileId = :profileId AND p.stop > :from AND p.start < :until AND (:hideAdult = 0 OR IFNULL(k.adult, 0) = 0) " +
            "ORDER BY p.start, l.sortIndex",
    )
    suspend fun matches(profileId: Long, from: Long, until: Long, hideAdult: Boolean): List<FollowMatchRow>
}

/** A guide programme on one of the channels that show it. */
data class ShowProgrammeRow(@Embedded val programme: EpgProgrammeEntity, val streamId: Int, val archiveDays: Int, val catchup: Boolean)

data class SeriesNameRow(val seriesId: Int, val name: String, val country: String?)

/** An airing with its channel as the catalog has it now. */
data class ShowAiringRow(
    @Embedded val airing: ShowAiringEntity,
    val channelName: String,
    val categoryId: String,
    val archiveDays: Int,
    val catchup: Boolean,
    val logoUrl: String?,
) {
    val hasArchive get() = archiveDays > 0 || catchup
}

/** Followed programmes per profile, and their airings (shared). */
@Dao
interface ShowDao {
    @Upsert suspend fun upsert(item: FollowedShowEntity)
    @Query("DELETE FROM followed_show WHERE profileId = :profileId AND showKey = :key") suspend fun delete(profileId: Long, key: String)
    @Query("SELECT * FROM followed_show WHERE profileId = :profileId ORDER BY addedAt") fun observe(profileId: Long): Flow<List<FollowedShowEntity>>
    @Query("SELECT DISTINCT showKey FROM followed_show") suspend fun keys(): List<String>
    @Query("UPDATE followed_show SET seenUntil = MAX(seenUntil, :start) WHERE profileId = :profileId AND showKey = :key")
    suspend fun seen(profileId: Long, key: String, start: Long)

    @Query("SELECT DISTINCT title FROM epg_programme") suspend fun guideTitles(): List<String>
    @Query("SELECT DISTINCT streamId FROM epg_channel") suspend fun guideStreams(): List<Int>
    @Query(
        "SELECT p.*, l.streamId AS streamId, l.archiveDays AS archiveDays, l.catchup AS catchup FROM epg_programme p " +
            "JOIN epg_channel c ON c.channelId = p.channelId JOIN live_channel l ON l.streamId = c.streamId " +
            "WHERE p.title IN (:titles) ORDER BY p.start, l.sortIndex",
    )
    suspend fun programmes(titles: List<String>): List<ShowProgrammeRow>

    @Query("SELECT * FROM show_airing") suspend fun airings(): List<ShowAiringEntity>
    @Query("DELETE FROM show_airing") suspend fun clearAirings()
    @Upsert suspend fun upsertAirings(items: List<ShowAiringEntity>)

    /** The profile's airings; one whose channel left the catalog is left out. */
    @Query(
        "SELECT a.*, l.name AS channelName, l.categoryId AS categoryId, l.archiveDays AS archiveDays, l.catchup AS catchup, l.logoUrl AS logoUrl " +
            "FROM show_airing a JOIN followed_show f ON f.showKey = a.showKey AND f.profileId = :profileId " +
            "JOIN live_channel l ON l.streamId = a.streamId GROUP BY a.showKey, a.start ORDER BY a.start",
    )
    fun observeAirings(profileId: Long): Flow<List<ShowAiringRow>>

    /** Series whose name contains [word], to find a followed programme among them. */
    @Query(
        "SELECT s.seriesId AS seriesId, s.name AS name, c.country AS country FROM series s LEFT JOIN category c ON c.type = 'SERIES' AND c.id = s.categoryId " +
            "WHERE s.name LIKE '%' || :word || '%' AND IFNULL(c.adult, 0) = 0 ORDER BY s.sortIndex",
    )
    suspend fun seriesLike(word: String): List<SeriesNameRow>
}

/** One-off reminders, per profile. */
@Dao
interface ReminderDao {
    @Upsert suspend fun upsert(item: ReminderEntity)
    @Query("DELETE FROM reminder WHERE profileId = :profileId AND streamId = :streamId AND start = :start")
    suspend fun delete(profileId: Long, streamId: Int, start: Long)
    @Query("SELECT * FROM reminder WHERE profileId = :profileId AND stop > :now ORDER BY start")
    fun observe(profileId: Long, now: Long): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminder WHERE profileId = :profileId AND stop > :now ORDER BY start")
    suspend fun upcoming(profileId: Long, now: Long): List<ReminderEntity>
    /** Programmes that are over: their reminders have done their job. */
    @Query("DELETE FROM reminder WHERE stop <= :now") suspend fun deleteOver(now: Long)
}

/** A calendar appointment on the channel its calendar is tied to. */
data class CalendarMatchRow(
    val name: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val streamId: Int,
    val channelName: String,
    val categoryId: String,
    val hasArchive: Boolean,
    val logoUrl: String?,
)

/** A live channel to tie a calendar to, with the category that tells copies apart. */
data class ChannelPick(
    val streamId: Int,
    val name: String,
    val categoryId: String,
    val categoryName: String,
    val logoUrl: String?,
    val archiveDays: Int,
    val catchup: Boolean,
)

/** Followed calendars per profile, and their appointments (shared per link). */
@Dao
interface CalendarDao {
    @Upsert suspend fun upsert(item: CalendarEntity)
    @Query("DELETE FROM calendar WHERE profileId = :profileId AND url = :url") suspend fun delete(profileId: Long, url: String)
    @Query("SELECT * FROM calendar WHERE profileId = :profileId ORDER BY addedAt") fun observe(profileId: Long): Flow<List<CalendarEntity>>

    /** Every followed link with its oldest fetch, for refreshing; links nobody follows any more are dropped by [dropOrphanEvents]. */
    @Query("SELECT url, MIN(fetchedAt) AS fetchedAt FROM calendar GROUP BY url") suspend fun links(): List<CalendarLink>
    @Query("UPDATE calendar SET fetchedAt = :at WHERE url = :url") suspend fun setFetched(url: String, at: Long)

    @Query("DELETE FROM calendar_event WHERE url = :url") suspend fun clearEvents(url: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertEvents(items: List<CalendarEventEntity>)
    @Query("DELETE FROM calendar_event WHERE url NOT IN (SELECT url FROM calendar)") suspend fun dropOrphanEvents()

    /** Appointments between [from] and [until] of the profile's calendars, on each calendar's channel. */
    @Query(
        "SELECT c.name AS name, e.start AS start, e.stop AS stop, e.title AS title, c.streamId AS streamId, c.channelName AS channelName, " +
            "c.categoryId AS categoryId, c.hasArchive AS hasArchive, c.logoUrl AS logoUrl " +
            "FROM calendar c JOIN calendar_event e ON e.url = c.url " +
            "WHERE c.profileId = :profileId AND e.stop > :from AND e.start < :until ORDER BY e.start",
    )
    suspend fun matches(profileId: Long, from: Long, until: Long): List<CalendarMatchRow>

    /** The first appointment still to come per link, for the list in Volgen. */
    @Query("SELECT url, MIN(start) AS start, title FROM calendar_event WHERE stop > :now GROUP BY url")
    fun next(now: Long): Flow<List<CalendarNext>>

    /** Live channels whose name contains [query], by the provider's order; one row per category it's in. */
    @Query(
        "SELECT l.streamId, l.name, l.categoryId, k.name AS categoryName, l.logoUrl, l.archiveDays, l.catchup FROM live_channel l " +
            "JOIN category k ON k.type = 'LIVE' AND k.id = l.categoryId " +
            "WHERE l.name LIKE '%' || :query || '%' AND (:hideAdult = 0 OR k.adult = 0) ORDER BY k.sortIndex, l.sortIndex LIMIT 60",
    )
    suspend fun channels(query: String, hideAdult: Boolean): List<ChannelPick>
}

data class CalendarLink(val url: String, val fetchedAt: Long)
data class CalendarNext(val url: String, val start: Long, val title: String)


/** Kijkgeschiedenis, per profile. */
@Dao
interface WatchLogDao {
    @Insert suspend fun insert(item: WatchLogEntity)
    @Query("SELECT * FROM watch_log WHERE profileId = :profileId AND startedAt >= :since AND $NOT_ADULT ORDER BY startedAt DESC")
    fun since(profileId: Long, since: Long): Flow<List<WatchLogEntity>>
    @Query("DELETE FROM watch_log WHERE startedAt < :before")
    suspend fun prune(before: Long)
    /** Adult channels and films never belong in the history: written before this rule, or before their category was known as adult. */
    @Query("DELETE FROM watch_log WHERE NOT $NOT_ADULT")
    suspend fun pruneAdult()
    @Query("SELECT NOT $NOT_ADULT FROM (SELECT :type AS type, :itemId AS itemId)")
    suspend fun isAdult(type: ContentType, itemId: Int): Boolean
}

/** Zenderstatus: live sessions and chosen replacements. */
@Dao
interface ChannelHealthDao {
    @Insert suspend fun insert(item: ChannelCheckEntity)
    @Query("DELETE FROM channel_check WHERE at < :before") suspend fun prune(before: Long)
    @Query("SELECT * FROM channel_check") suspend fun checks(): List<ChannelCheckEntity>
    /** Other versions of a channel: the same cleaned name, any quality or category. */
    @Query("SELECT * FROM live_channel WHERE name = :name COLLATE NOCASE GROUP BY streamId")
    suspend fun liveNamed(name: String): List<LiveChannelEntity>
    @Upsert suspend fun upsertSwap(item: ChannelSwapEntity)
    @Query("DELETE FROM channel_swap WHERE fromStreamId = :from") suspend fun deleteSwap(from: Int)
    @Query("SELECT * FROM channel_swap") suspend fun swaps(): List<ChannelSwapEntity>
    @Query("SELECT * FROM channel_swap ORDER BY at DESC") fun observeSwaps(): Flow<List<ChannelSwapEntity>>
}

/** A film as "Voor jou" weighs it: one row per [FILM_KEY], with its details from movie_info. */
data class TasteFilmRow(
    val filmKey: String,
    val streamId: Int,
    val name: String,
    val posterUrl: String?,
    val year: Int?,
    val rating: Double?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val durationSecs: Int?,
    /** "2003-05-15"; null when unknown, and for series. */
    val releaseDate: String?,
    /** Rows across categories and languages: how widely the provider carries it, a rough "known film". */
    val versions: Int,
)

@Dao
interface TasteDao {
    @Upsert suspend fun upsert(item: TasteVoteEntity)

    @Query("SELECT * FROM taste_vote WHERE profileId = :profileId ORDER BY at DESC")
    fun observe(profileId: Long): Flow<List<TasteVoteEntity>>

    @Query("SELECT * FROM taste_vote WHERE profileId = :profileId")
    suspend fun all(profileId: Long): List<TasteVoteEntity>

    @Query("DELETE FROM taste_vote WHERE profileId = :profileId")
    suspend fun clear(profileId: Long)

    @Query("SELECT COUNT(*) FROM taste_vote WHERE profileId = :profileId AND filmKey = :filmKey")
    suspend fun count(profileId: Long, filmKey: String): Int

    @Query("DELETE FROM taste_vote WHERE profileId = :profileId AND filmKey = :filmKey")
    suspend fun delete(profileId: Long, filmKey: String)

    /** The key one version of a film shares with its other versions. */
    @Query("SELECT $FILM_KEY FROM movie m LEFT JOIN movie_info i ON i.streamId = m.streamId WHERE m.streamId = :streamId LIMIT 1")
    suspend fun filmKey(streamId: Int): String?

    /** Films in the given countries whose details have arrived: what can be suggested or swiped. */
    @Query(
        "SELECT $FILM_KEY AS filmKey, m.streamId, m.name, m.posterUrl, m.year, COALESCE(i.rating, m.rating) AS rating, " +
            "i.genre, i.cast, i.director, i.durationSecs, i.releaseDate, COUNT(*) AS versions " +
            "FROM movie m JOIN category c ON c.type = 'MOVIE' AND c.id = m.categoryId " +
            "JOIN movie_info i ON i.streamId = m.streamId AND i.failed = 0 " +
            "WHERE c.country IN (:countries) AND (:hideAdult = 0 OR c.adult = 0) GROUP BY filmKey",
    )
    suspend fun films(countries: List<String>, hideAdult: Boolean): List<TasteFilmRow>

    /** Details of the voted versions, whatever their country. */
    @Query(
        "SELECT $FILM_KEY AS filmKey, m.streamId, m.name, m.posterUrl, m.year, COALESCE(i.rating, m.rating) AS rating, " +
            "i.genre, i.cast, i.director, i.durationSecs, i.releaseDate, 1 AS versions " +
            "FROM movie m JOIN movie_info i ON i.streamId = m.streamId WHERE m.streamId IN (:streamIds) GROUP BY m.streamId",
    )
    suspend fun filmsById(streamIds: List<Int>): List<TasteFilmRow>

    /** Series in the given countries, one row per title and year (language versions merged), as "Voor jou" weighs them. */
    @Query(
        "SELECT $SERIES_KEY AS filmKey, s.seriesId AS streamId, s.name, s.coverUrl AS posterUrl, s.year, s.rating, " +
            "s.genre, NULL AS `cast`, NULL AS director, NULL AS durationSecs, NULL AS releaseDate, COUNT(*) AS versions " +
            "FROM series s JOIN category c ON c.type = 'SERIES' AND c.id = s.categoryId " +
            "WHERE c.country IN (:countries) AND (:hideAdult = 0 OR c.adult = 0) GROUP BY filmKey",
    )
    suspend fun series(countries: List<String>, hideAdult: Boolean): List<TasteFilmRow>

    @Query(
        "SELECT $SERIES_KEY AS filmKey, s.seriesId AS streamId, s.name, s.coverUrl AS posterUrl, s.year, s.rating, " +
            "s.genre, NULL AS `cast`, NULL AS director, NULL AS durationSecs, NULL AS releaseDate, 1 AS versions " +
            "FROM series s WHERE s.seriesId IN (:seriesIds) GROUP BY s.seriesId",
    )
    suspend fun seriesById(seriesIds: List<Int>): List<TasteFilmRow>

    @Query("SELECT $SERIES_KEY FROM series s WHERE s.seriesId = :seriesId LIMIT 1")
    suspend fun seriesKey(seriesId: Int): String?

    /** Series the profile watched an episode of: not suggested again. */
    @Query(
        "SELECT DISTINCT $SERIES_KEY FROM series s WHERE s.seriesId IN (SELECT e.seriesId FROM episode e WHERE e.episodeId IN " +
            "(SELECT itemId FROM watch_log WHERE profileId = :profileId AND type = 'SERIES' " +
            "UNION SELECT itemId FROM playback_position WHERE profileId = :profileId AND type = 'SERIES') " +
            "UNION SELECT seriesId FROM watched_episode WHERE profileId = :profileId)",
    )
    suspend fun watchedSeriesKeys(profileId: Long): List<String>

    /** Films the profile watched (the check, kept for good) or started: not suggested again. */
    @Query(
        "SELECT DISTINCT $FILM_KEY FROM movie m LEFT JOIN movie_info i ON i.streamId = m.streamId " +
            "WHERE m.streamId IN (SELECT itemId FROM watch_log WHERE profileId = :profileId AND type = 'MOVIE' " +
            "UNION SELECT itemId FROM playback_position WHERE profileId = :profileId AND type = 'MOVIE' " +
            "UNION SELECT streamId FROM watched_film WHERE profileId = :profileId) " +
            "UNION SELECT filmKey FROM watched_film WHERE profileId = :profileId",
    )
    suspend fun watchedKeys(profileId: Long): List<String>
}
