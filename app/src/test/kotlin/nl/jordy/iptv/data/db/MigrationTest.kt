package nl.jordy.iptv.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Updating the app on the tv must never cost the household its favourites or where they left off. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun `1 to 2 keeps favourites and positions, empties the catalog so it re-syncs`() {
        helper.createDatabase(DB, 1).use { it.insertPhase1Data() }

        helper.runMigrationsAndValidate(DB, 2, true).use { db ->
            assertEquals("favourites survive", 1, db.count("favorite"))
            assertEquals("resume positions survive", 1, db.count("playback_position"))
            db.query("SELECT positionMs FROM playback_position WHERE itemId = 5001").use { it.moveToFirst(); assertEquals(62000L, it.getLong(0)) }
            assertEquals("catalog emptied for a fresh sync", 0, db.count("live_channel"))
            assertEquals(0, db.count("category"))
            assertEquals("no sync info, so the next launch syncs", 0, db.count("sync_info"))
        }
    }

    @Test
    fun `2 to 3 moves favourites and positions onto a first profile with the old defaults`() {
        helper.createDatabase(DB, 2).use { db ->
            db.insertPhase1Data()
            db.execSQL("INSERT INTO favorite (type, itemId, name, imageUrl, addedAt) VALUES ('MOVIE', 5001, 'Kill Bill', NULL, 4)")
        }

        helper.runMigrationsAndValidate(DB, 3, true, AppDatabase.MIGRATION_2_3).use { db ->
            db.query("SELECT id, name, preferredCountries, onlyPreferred, kids, pinHash FROM profile").use {
                assertEquals("exactly one profile", 1, it.count)
                it.moveToFirst()
                assertEquals(1L, it.getLong(0))
                assertEquals(AppDatabase.FIRST_PROFILE_NAME, it.getString(1))
                assertEquals("NL", it.getString(2))
                assertEquals("country filter stays on", 1, it.getInt(3))
                assertEquals("not a kids profile", 0, it.getInt(4))
                assertEquals("no PIN", true, it.isNull(5))
            }
            assertEquals("all favourites on profile 1", 2, db.count("favorite WHERE profileId = 1"))
            db.query("SELECT positionMs, durationMs FROM playback_position WHERE profileId = 1 AND type = 'MOVIE' AND itemId = 5001").use {
                it.moveToFirst()
                assertEquals(62000L, it.getLong(0))
                assertEquals(180000L, it.getLong(1))
            }
            assertEquals("catalog emptied so the sync fills category.adult", 0, db.count("category"))
            assertEquals(0, db.count("sync_info"))
        }
    }

    @Test
    fun `1 to 3 in one update keeps a phase 1 household's data`() {
        helper.createDatabase(DB, 1).use { it.insertPhase1Data() }

        helper.runMigrationsAndValidate(DB, 3, true, AppDatabase.MIGRATION_2_3).use { db ->
            assertEquals(1, db.count("favorite WHERE profileId = 1 AND itemId = 101"))
            assertEquals(1, db.count("playback_position WHERE profileId = 1 AND itemId = 5001"))
        }
    }

    @Test
    fun `3 to 4 adds the guide tables and keeps every profile's data`() {
        helper.createDatabase(DB, 3).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (1, 'Anna', 0, NULL, 'NL', 1, 0, 5, 1)")
            db.execSQL("INSERT INTO profile (id, name, avatar, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (2, 'Bas', 1, NULL, 'BE', 1, 1, 4, 2)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (2, 'LIVE', 101, 'NPO 1', NULL, 1)")
            db.execSQL("INSERT INTO playback_position (profileId, type, itemId, positionMs, durationMs, updatedAt) VALUES (1, 'MOVIE', 5001, 62000, 180000, 2)")
        }

        helper.runMigrationsAndValidate(DB, 4, true).use { db ->
            assertEquals(2, db.count("profile"))
            assertEquals(1, db.count("favorite WHERE profileId = 2"))
            assertEquals(1, db.count("playback_position WHERE profileId = 1"))
            assertEquals("guide starts empty", 0, db.count("epg_programme"))
        }
    }

    @Test
    fun `4 to 5 adds film details and keeps profiles, positions and the guide`() {
        helper.createDatabase(DB, 4).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (1, 'Anna', 0, NULL, 'NL', 1, 0, 5, 1)")
            db.execSQL("INSERT INTO playback_position (profileId, type, itemId, positionMs, durationMs, updatedAt) VALUES (1, 'MOVIE', 5001, 62000, 180000, 2)")
            db.execSQL("INSERT INTO epg_programme (channelId, start, stop, title, description) VALUES ('npo1.nl', 1, 2, 'Journaal', NULL)")
        }
        helper.runMigrationsAndValidate(DB, 5, true).use { db ->
            assertEquals(1, db.count("profile"))
            assertEquals(1, db.count("playback_position"))
            assertEquals("the guide isn't thrown away", 1, db.count("epg_programme"))
            assertEquals(0, db.count("movie_info"))
        }
    }

    @Test
    fun `5 to 6 adds drawn avatars, existing profiles keep their letter`() {
        helper.createDatabase(DB, 5).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (1, 'Anna', 3, NULL, 'NL', 1, 0, 5, 1)")
            db.execSQL("INSERT INTO movie_info (streamId, genre, `cast`, director, plot, rating, fetchedAt, failed) VALUES (7, 'Drama', NULL, NULL, NULL, NULL, 1, 0)")
        }
        helper.runMigrationsAndValidate(DB, 6, true).use { db ->
            db.query("SELECT avatar, face FROM profile WHERE id = 1").use { it.moveToFirst(); assertEquals(3, it.getInt(0)); assertEquals(0, it.getInt(1)) }
            assertEquals("film details stay", 1, db.count("movie_info"))
        }
    }

    @Test
    fun `6 to 7 adds TMDB ids, re-syncs the catalog and re-fetches film details without losing them`() {
        helper.createDatabase(DB, 6).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1)")
            db.execSQL("INSERT INTO movie_info (streamId, genre, `cast`, director, plot, rating, fetchedAt, failed) VALUES (7, 'Drama', NULL, NULL, NULL, NULL, 99, 0)")
            db.execSQL("INSERT INTO sync_info (id, lastSyncAt, generation) VALUES (0, 3, 1)")
        }
        helper.runMigrationsAndValidate(DB, 7, true).use { db ->
            db.query("SELECT face FROM profile").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
            db.query("SELECT genre, failed, fetchedAt FROM movie_info").use {
                it.moveToFirst()
                assertEquals("genres stay usable meanwhile", "Drama", it.getString(0))
                assertEquals("queued for a re-fetch", 1, it.getInt(1))
                assertEquals(0L, it.getLong(2))
            }
            assertEquals("next launch syncs the catalog", 0, db.count("sync_info"))
        }
    }

    @Test
    fun `7 to 8 adds a sleep timer that starts off and keeps the profile`() {
        helper.createDatabase(DB, 7).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt) VALUES (1, 'Anna', 3, 2, NULL, 'NL,BE', 1, 0, 5, 1)")
        }
        helper.runMigrationsAndValidate(DB, 8, true).use { db ->
            db.query("SELECT sleepMinutes, preferredCountries FROM profile").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
                assertEquals("NL,BE", it.getString(1))
            }
        }
    }

    @Test
    fun `8 to 9 adds pinned categories, empty, and keeps the sleep timer`() {
        helper.createDatabase(DB, 8).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 60)")
        }
        helper.runMigrationsAndValidate(DB, 9, true).use { db ->
            db.query("SELECT pinnedCategories, sleepMinutes FROM profile").use {
                it.moveToFirst()
                assertEquals("", it.getString(0))
                assertEquals(60, it.getInt(1))
            }
        }
    }

    @Test
    fun `9 to 10 adds catch-up days and re-syncs the catalog, profiles stay`() {
        helper.createDatabase(DB, 9).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 30, 'MOVIE:12')")
            db.execSQL("INSERT INTO sync_info (id, lastSyncAt, generation) VALUES (0, 3, 1)")
        }
        helper.runMigrationsAndValidate(DB, 10, true).use { db ->
            db.query("SELECT pinnedCategories, sleepMinutes FROM profile").use {
                it.moveToFirst()
                assertEquals("MOVIE:12", it.getString(0))
                assertEquals(30, it.getInt(1))
            }
            assertEquals("next launch syncs the catalog", 0, db.count("sync_info"))
        }
    }

    @Test
    fun `10 to 11 adds an empty follow list and keeps the catalog`() {
        helper.createDatabase(DB, 10).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, '')")
            db.execSQL("INSERT INTO sync_info (id, lastSyncAt, generation) VALUES (0, 3, 1)")
        }
        helper.runMigrationsAndValidate(DB, 11, true).use { db ->
            assertEquals(0, db.count("follow"))
            assertEquals("no catalog re-sync for this one", 1, db.count("sync_info"))
        }
    }

    @Test
    fun `11 to 12 adds an empty reminder list`() {
        helper.createDatabase(DB, 11).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, '')")
            db.execSQL("INSERT INTO follow (profileId, term, addedAt) VALUES (1, 'Formule 1', 1)")
        }
        helper.runMigrationsAndValidate(DB, 12, true).use { db ->
            assertEquals(0, db.count("reminder"))
            assertEquals("follow terms stay", 1, db.count("follow"))
        }
    }

    @Test
    fun `12 to 13 adds a Pauzemoment that starts off and keeps the sleep timer`() {
        helper.createDatabase(DB, 12).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 90, '')")
        }
        helper.runMigrationsAndValidate(DB, 13, true).use { db ->
            db.query("SELECT breakMinutes, sleepMinutes FROM profile").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
                assertEquals(90, it.getInt(1))
            }
        }
    }

    @Test
    fun `13 to 14 adds a Pauzeduur of one minute and keeps the Pauzemoment`() {
        helper.createDatabase(DB, 13).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, breakMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, 60, '')")
        }
        helper.runMigrationsAndValidate(DB, 14, true).use { db ->
            db.query("SELECT breakLength, breakMinutes FROM profile").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
                assertEquals(60, it.getInt(1))
            }
        }
    }

    @Test
    fun `14 to 15 adds track languages and the clock with today's behaviour`() {
        helper.createDatabase(DB, 14).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, breakMinutes, breakLength, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, 60, 5, '')")
        }
        helper.runMigrationsAndValidate(DB, 15, true).use { db ->
            db.query("SELECT audioLang, subtitleLang, showClock, breakLength FROM profile").use {
                it.moveToFirst()
                assertEquals("stream default audio", "", it.getString(0))
                assertEquals("subtitles off", "", it.getString(1))
                assertEquals(1, it.getInt(2))
                assertEquals(5, it.getInt(3))
            }
        }
    }

    @Test
    fun `15 to 16 adds Bedtijd, off, on school nights once switched on`() {
        helper.createDatabase(DB, 15).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, breakMinutes, breakLength, audioLang, subtitleLang, showClock, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, 0, 1, 'nl', '', 0, '')")
        }
        helper.runMigrationsAndValidate(DB, 16, true).use { db ->
            db.query("SELECT bedtime, bedtimeDays, audioLang, showClock FROM profile").use {
                it.moveToFirst()
                assertEquals(-1, it.getInt(0))
                assertEquals(nl.jordy.iptv.data.profile.Bedtime.DEFAULT_DAYS, it.getInt(1))
                assertEquals("nl", it.getString(2))
                assertEquals(0, it.getInt(3))
            }
        }
    }

    @Test
    fun `16 to 17 adds an empty watch log and keeps resume positions`() {
        helper.createDatabase(DB, 16).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, '')")
            db.execSQL("INSERT INTO playback_position (profileId, type, itemId, positionMs, durationMs, updatedAt) VALUES (1, 'MOVIE', 5001, 62000, 180000, 2)")
        }
        helper.runMigrationsAndValidate(DB, 17, true).use { db ->
            assertEquals(0, db.count("watch_log"))
            assertEquals(1, db.count("playback_position"))
        }
    }

    @Test
    fun `17 to 18 adds empty Zenderstatus tables and keeps the watch log`() {
        helper.createDatabase(DB, 17).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, '')")
            db.execSQL("INSERT INTO watch_log (profileId, type, itemId, title, detail, containerExtension, categoryId, startedAt, seconds) VALUES (1, 'LIVE', 101, 'NPO 1', NULL, '', '1', 5, 600)")
        }
        helper.runMigrationsAndValidate(DB, 18, true).use { db ->
            assertEquals(0, db.count("channel_check"))
            assertEquals(0, db.count("channel_swap"))
            assertEquals(1, db.count("watch_log"))
        }
    }

    @Test
    fun `18 to 19 adds an empty intro table`() {
        helper.createDatabase(DB, 18).close()
        helper.runMigrationsAndValidate(DB, 19, true).use { db ->
            assertEquals(0, db.count("series_intro"))
        }
    }

    @Test
    fun `19 to 20 adds film running time and re-fetches details without losing their genres`() {
        helper.createDatabase(DB, 19).use { db ->
            db.execSQL("INSERT INTO movie_info (streamId, genre, cast, director, plot, rating, fetchedAt, failed, tmdbId) VALUES (5001, 'Comedy', NULL, NULL, NULL, NULL, 99, 0, NULL)")
        }
        helper.runMigrationsAndValidate(DB, 20, true).use { db ->
            db.query("SELECT genre, failed, fetchedAt, durationSecs FROM movie_info").use {
                it.moveToFirst()
                assertEquals("Comedy", it.getString(0))
                assertEquals("marked for a quiet re-fetch", 1, it.getInt(1))
                assertEquals(0L, it.getLong(2))
                assertTrue(it.isNull(3))
            }
        }
    }

    @Test
    fun `20 to 21 re-syncs the catalog for channel badges and keeps the household`() {
        helper.createDatabase(DB, 20).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, '')")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (1, 'LIVE', 101, 'NPO 1', NULL, 1)")
            db.execSQL("INSERT INTO sync_info (id, lastSyncAt, generation) VALUES (0, 3, 1)")
        }
        helper.runMigrationsAndValidate(DB, 21, true, AppDatabase.MIGRATION_20_21).use { db ->
            assertEquals("next launch syncs the catalog", 0, db.count("sync_info"))
            assertEquals("favourites stay", 1, db.count("favorite"))
        }
    }

    @Test
    fun `22 to 23 adds Automatisch overschakelen, off, and keeps the profile's settings`() {
        helper.createDatabase(DB, 22).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, bedtime, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 1290, '')")
        }
        helper.runMigrationsAndValidate(DB, 23, true).use { db ->
            db.query("SELECT autoSwitch, bedtime FROM profile").use {
                it.moveToFirst()
                assertEquals("nobody is switched over by surprise", 0, it.getInt(0))
                assertEquals(1290, it.getInt(1))
            }
        }
    }

    @Test
    fun `23 to 24 adds a gadget, none, and keeps the profile's face`() {
        helper.createDatabase(DB, 23).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (1, 'Anna', 3, 4, NULL, 'NL', 1, 0, 5, 1, '')")
        }
        helper.runMigrationsAndValidate(DB, 24, true).use { db ->
            db.query("SELECT gadget, face FROM profile").use {
                it.moveToFirst()
                assertEquals("no gadget until someone picks one", 0, it.getInt(0))
                assertEquals(4, it.getInt(1))
            }
        }
    }

    @Test
    fun `24 to 25 turns each profile's favourite channels into Mijn gids, in the order Favorieten showed`() {
        helper.createDatabase(DB, 24).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (1, 'Anna', 3, 4, NULL, 'NL', 1, 0, 5, 1, '')")
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (2, 'Bas', 1, 0, NULL, 'NL', 1, 0, 4, 2, '')")
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, pinnedCategories) VALUES (3, 'Cas', 1, 0, NULL, 'NL', 1, 0, 3, 3, '')")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (1, 'LIVE', 101, 'NPO 1', 'npo1.png', 10)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (1, 'LIVE', 202, 'Ziggo Sport', NULL, 30)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (1, 'LIVE', 303, 'RTL 4', NULL, 20)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (1, 'MOVIE', 5001, 'Kill Bill', NULL, 40)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (2, 'LIVE', 101, 'NPO 1', NULL, 5)")
            db.execSQL("INSERT INTO favorite (profileId, type, itemId, name, imageUrl, addedAt) VALUES (3, 'SERIES', 77, 'Baantjer', NULL, 5)")
        }
        helper.runMigrationsAndValidate(DB, 25, true, AppDatabase.MIGRATION_24_25).use { db ->
            assertEquals("one guide per profile with channels, none for a profile without", 2, db.count("guide"))
            assertEquals(1, db.count("guide WHERE profileId = 1 AND name = '${AppDatabase.FIRST_GUIDE_NAME}'"))
            db.query("SELECT c.streamId, c.logoUrl FROM guide_channel c JOIN guide g ON g.id = c.guideId WHERE g.profileId = 1 ORDER BY c.position").use {
                val order = generateSequence { if (it.moveToNext()) it.getInt(0) else null }.toList()
                assertEquals("newest first, as Favorieten listed them", listOf(202, 303, 101), order)
            }
            assertEquals("the logo comes along", 1, db.count("guide_channel WHERE streamId = 101 AND logoUrl = 'npo1.png'"))
            assertEquals("Bas keeps his own channel", 1, db.count("guide_channel c JOIN guide g ON g.id = c.guideId WHERE g.profileId = 2"))
            assertEquals("channels aren't favourites twice", 0, db.count("favorite WHERE type = 'LIVE'"))
            assertEquals("films and series stay favourites", 2, db.count("favorite"))
        }
    }

    @Test
    fun `25 to 26 adds empty calendar tables and keeps follow terms`() {
        helper.createDatabase(DB, 25).use { db ->
            db.execSQL("INSERT INTO profile (id, name, avatar, face, pinHash, preferredCountries, onlyPreferred, kids, lastUsedAt, createdAt, sleepMinutes, pinnedCategories) VALUES (1, 'Anna', 3, 2, NULL, 'NL', 1, 0, 5, 1, 0, '')")
            db.execSQL("INSERT INTO follow (profileId, term, addedAt) VALUES (1, 'Formule 1', 1)")
        }
        helper.runMigrationsAndValidate(DB, 26, true).use { db ->
            assertEquals(0, db.count("calendar"))
            assertEquals(0, db.count("calendar_event"))
            assertEquals("follow terms stay", 1, db.count("follow"))
        }
    }

    @Test
    fun `35 to 36 adds the release date and keeps film details without fetching them all again`() {
        helper.createDatabase(DB, 35).use { db ->
            db.execSQL("INSERT INTO movie_info (streamId, genre, plot, fetchedAt, failed) VALUES (7, 'Drama', 'Een plot', 99, 0)")
        }
        helper.runMigrationsAndValidate(DB, 36, true).use { db ->
            db.query("SELECT plot, failed, releaseDate FROM movie_info").use {
                it.moveToFirst()
                assertEquals("Een plot", it.getString(0))
                assertEquals("not queued for a re-fetch", 0, it.getInt(1))
                assertEquals(true, it.isNull(2))
            }
        }
    }

    private fun SupportSQLiteDatabase.insertPhase1Data() {
        execSQL("INSERT INTO favorite (type, itemId, name, imageUrl, addedAt) VALUES ('LIVE', 101, '┃NL┃ NPO 1 HD', NULL, 1)")
        execSQL("INSERT INTO playback_position (type, itemId, positionMs, durationMs, updatedAt) VALUES ('MOVIE', 5001, 62000, 180000, 2)")
        execSQL("INSERT INTO category (type, id, name, sortIndex, generation) VALUES ('LIVE', '1', '┃NL┃ ALGEMEEN', 0, 1)")
        execSQL("INSERT INTO live_channel (categoryId, streamId, name, logoUrl, epgChannelId, sortIndex, generation) VALUES ('1', 101, '┃NL┃ NPO 1 HD', NULL, NULL, 0, 1)")
        execSQL("INSERT INTO sync_info (id, lastSyncAt, generation) VALUES (0, 3, 1)")
    }

    private fun SupportSQLiteDatabase.count(tableAndWhere: String) =
        query("SELECT COUNT(*) FROM $tableAndWhere").use { it.moveToFirst(); it.getInt(0) }

    private companion object {
        const val DB = "migration-test.db"
    }

    @Test
    fun `36 to 37 has the guide fetched again, since the stored one has no pictures`() {
        helper.createDatabase(DB, 36).use { db -> db.execSQL("INSERT INTO epg_info (id, refreshedAt, streams) VALUES (0, 1798625977474, 601)") }
        helper.runMigrationsAndValidate(DB, 37, true).use { db ->
            db.query("SELECT refreshedAt, streams FROM epg_info").use { c ->
                c.moveToFirst()
                assertEquals(0L, c.getLong(0))
                assertEquals(601, c.getInt(1))
            }
        }
    }

    @Test
    fun `37 to 38 adds followed programmes and leaves terms alone`() {
        helper.createDatabase(DB, 37).use { db ->
            db.execSQL("INSERT INTO follow (profileId, term, addedAt) VALUES (1, 'Formule 1', 5)")
        }
        helper.runMigrationsAndValidate(DB, 38, true).use { db ->
            assertEquals(1, db.count("follow"))
            assertEquals(0, db.count("followed_show"))
            assertEquals(0, db.count("show_airing"))
        }
    }
}
