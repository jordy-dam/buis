package nl.jordy.iptv.data.handover

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.jordy.iptv.MainActivity
import nl.jordy.iptv.data.auth.CredentialStore
import nl.jordy.iptv.data.db.AppDatabase
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Takes over login, profiles and settings from the ordinary BUIS on the same tv, once: after that the
 * two go their own way. BUIS hands them out through its HandoverProvider, which checks our signature.
 *
 * The database and the settings files are open while the app runs, so they can't be replaced then.
 * [fetch] puts everything ready in a folder, [restart] starts the app anew and [install] moves it into
 * place before anything opens. A take-over that breaks off halfway leaves this app as it was.
 */
@Singleton
class Handover @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentials: CredentialStore,
) {
    /** Is there a BUIS on this tv that is logged in and can hand over? */
    suspend fun offered(): Boolean = withContext(Dispatchers.IO) {
        runCatching { logins().containsKey(LOGIN) }.getOrDefault(false)
    }

    /** Gets everything ready; false when BUIS didn't deliver or is newer than this app. */
    suspend fun fetch(): Boolean = withContext(Dispatchers.IO) {
        val stage = stage(context)
        runCatching {
            stage.deleteRecursively()
            check(stage.mkdirs())
            val logins = logins()
            check(logins.containsKey(LOGIN))
            LOGIN_FILES.forEach { (file, aad) ->
                logins.getString(file)?.let { File(stage, file).writeBytes(credentials.seal(it, aad)) }
            }
            check(read(DATABASE, File(stage, DATABASE)))
            // An older schema migrates when it opens; a newer one would crash the app at every start.
            val version = SQLiteDatabase.openDatabase(File(stage, DATABASE).path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            check(version in 1..AppDatabase.VERSION)
            SETTINGS.forEach { read(it, File(stage, it)) }
            check(File(stage, READY).createNewFile())
        }.onFailure { stage.deleteRecursively() }.isSuccess
    }

    fun restart() {
        context.startActivity(Intent.makeRestartActivityTask(ComponentName(context, MainActivity::class.java)))
        Process.killProcess(Process.myPid())
    }

    private fun logins(): Bundle = client { it.call(LOGINS, null, null) } ?: Bundle.EMPTY

    /** False when BUIS has no such file: a setting that was never touched. */
    private fun read(name: String, to: File): Boolean = client { c ->
        try {
            c.openFile(Uri.parse("content://$AUTHORITY/$name"), "r")?.use { fd ->
                java.io.FileInputStream(fd.fileDescriptor).use { from -> to.outputStream().use { from.copyTo(it) } }
                true
            } ?: false
        } catch (_: FileNotFoundException) {
            false
        }
    }

    /** Unstable: if BUIS stops halfway, this app gets an error instead of being closed along with it. */
    private fun <T> client(block: (android.content.ContentProviderClient) -> T): T =
        (context.contentResolver.acquireUnstableContentProviderClient(AUTHORITY) ?: throw IOException("No BUIS")).use(block)

    companion object {
        private const val AUTHORITY = "nl.jordy.iptv.handover"
        private const val LOGINS = "logins"
        private const val LOGIN = "credentials.bin"
        private const val DATABASE = "iptv.db"
        private const val READY = "ready"
        private val SETTINGS = listOf("live", "idle", "display", "playback_quality", "subtitle_style", "bioscoop", "continue_hidden")
        private val LOGIN_FILES = mapOf(
            LOGIN to "xtream-credentials",
            "homeassistant.bin" to "homeassistant-login",
            "opensubtitles.bin" to "opensubtitles-login",
        )

        private fun stage(context: Context) = File(context.filesDir, "handover")

        /**
         * Moves a finished take-over into place. Call before anything opens the database or the settings.
         * "ready" goes last, so a start that was cut off carries on with what is still in the folder.
         */
        fun install(context: Context) {
            val stage = stage(context)
            if (!stage.exists()) return
            // Where DataStore keeps its files. Its own helpers ask for the application, which doesn't exist this early.
            val settings = File(context.filesDir, "datastore")
            if (File(stage, READY).exists()) {
                val db = File(stage, DATABASE)
                if (db.exists()) {
                    val target = context.getDatabasePath(DATABASE).apply { parentFile?.mkdirs() }
                    // The old write-ahead log would be played into the new database.
                    SQLiteDatabase.deleteDatabase(target)
                    move(db, target)
                }
                LOGIN_FILES.keys.forEach { move(File(stage, it), File(settings, it)) }
                SETTINGS.forEach { move(File(stage, it), File(settings, "$it.preferences_pb")) }
                // Which server the old data was for: belongs to what was just replaced.
                context.getSharedPreferences("subscription", Context.MODE_PRIVATE).edit().clear().commit()
                File(stage, READY).delete()
            }
            stage.deleteRecursively()
        }

        private fun move(from: File, to: File) {
            if (!from.exists()) return
            to.parentFile?.mkdirs()
            if (!from.renameTo(to)) throw IOException("Could not move ${from.name}")
        }
    }
}
