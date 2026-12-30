package nl.jordy.iptv.data.handover

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.dataStoreFile
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Taking over replaces a whole household. A half-finished one must never cost the household that is
 * there, and a finished one must not be mixed with what the app had before.
 */
@RunWith(RobolectricTestRunner::class)
class HandoverInstallTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    /** As in attachBaseContext: there is no application yet. */
    private val early = object : ContextWrapper(context) {
        override fun getApplicationContext(): Context? = null
    }
    private val stage = File(context.filesDir, "handover")
    private val db get() = context.getDatabasePath("iptv.db")
    private val login get() = context.dataStoreFile("credentials.bin")
    private val live get() = context.preferencesDataStoreFile("live")

    private fun database(file: File, name: String) {
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE profile (name TEXT)")
            it.execSQL("INSERT INTO profile VALUES ('$name')")
        }
    }

    private fun profileIn(file: File) = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
        d.rawQuery("SELECT name FROM profile", null).use { it.moveToFirst(); it.getString(0) }
    }

    @Before
    fun setUp() {
        stage.deleteRecursively(); context.dataStoreFile("x").parentFile?.deleteRecursively(); SQLiteDatabase.deleteDatabase(db)
        database(db, "Vibe")
        login.apply { parentFile?.mkdirs(); writeText("vibe login") }
        stage.mkdirs()
        database(File(stage, "iptv.db"), "BUIS")
        File(stage, "credentials.bin").writeText("buis login")
        File(stage, "live").writeText("buis live")
    }

    @Test
    fun `a finished take-over replaces login, profiles and settings`() {
        File(stage, "ready").createNewFile()
        // Left over from this app's last run; SQLite would play it into the new database.
        File(db.path + "-wal").writeText("old")

        Handover.install(early)

        assertEquals("BUIS", profileIn(db))
        assertFalse(File(db.path + "-wal").exists())
        assertEquals("buis login", login.readText())
        assertEquals("buis live", live.readText())
        assertFalse(stage.exists())
    }

    @Test
    fun `a take-over that broke off leaves this app as it was`() {
        Handover.install(early)

        assertEquals("Vibe", profileIn(db))
        assertEquals("vibe login", login.readText())
        assertFalse(live.exists())
        assertFalse(stage.exists())
    }

    @Test
    fun `cut off while moving, the next start finishes it`() {
        File(stage, "ready").createNewFile()
        SQLiteDatabase.deleteDatabase(db)
        File(stage, "iptv.db").renameTo(db)

        Handover.install(early)

        assertEquals("BUIS", profileIn(db))
        assertEquals("buis login", login.readText())
    }
}
