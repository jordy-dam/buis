package nl.jordy.iptv.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.searches by preferencesDataStore("searches")

/** What a profile searched for and then opened something from, newest first. Stays on the device. */
@Singleton
class SearchHistory @Inject constructor(@ApplicationContext private val context: Context) {
    fun recent(profile: Long): Flow<List<String>> = context.searches.data.map { read(it[key(profile)]) }

    suspend fun add(profile: Long, query: String) {
        context.searches.edit { it[key(profile)] = added(read(it[key(profile)]), query).joinToString("\n") }
    }

    suspend fun remove(profile: Long, query: String) {
        context.searches.edit { it[key(profile)] = (read(it[key(profile)]) - query).joinToString("\n") }
    }

    companion object {
        const val MAX = 8
        private fun key(profile: Long) = stringPreferencesKey("recent/$profile")
        private fun read(stored: String?) = stored.orEmpty().split('\n').filter { it.isNotEmpty() }

        /** To the front; the same words in other capitals are the same search. */
        fun added(recent: List<String>, query: String): List<String> {
            val q = query.trim().replace('\n', ' ')
            if (q.isEmpty()) return recent
            return (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(MAX)
        }
    }
}
