package nl.jordy.iptv.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** How subtitles look on this tv. Only for real subtitles: text that is part of the picture can't change. */
data class SubtitleStyle(val size: Size = Size.NORMAL, val font: Font = Font.STANDARD) {
    /** [factor] on top of the tv's own caption size. */
    enum class Size(val label: String, val factor: Float) { SMALL("Klein", 0.75f), NORMAL("Normaal", 1f), LARGE("Groot", 1.25f) }

    /** Android's own families, so nothing to download; [family] null keeps the tv's caption font. */
    enum class Font(val label: String, val family: String?, val bold: Boolean = false) {
        STANDARD("Standaard", null), BOLD("Vet", "sans-serif", bold = true), NARROW("Smal", "sans-serif-condensed"), SERIF("Met schreef", "serif")
    }

    fun nextSize() = copy(size = Size.entries[(size.ordinal + 1) % Size.entries.size])
    fun nextFont() = copy(font = Font.entries[(font.ordinal + 1) % Font.entries.size])

    companion object {
        /** An unknown name (from another version) falls back to the default. */
        fun of(size: String?, font: String?) = SubtitleStyle(
            Size.entries.firstOrNull { it.name == size } ?: Size.NORMAL,
            Font.entries.firstOrNull { it.name == font } ?: Font.STANDARD,
        )
    }
}

private val Context.subtitleStyle by preferencesDataStore("subtitle_style")

/** Per tv, not per profile: the right size depends on the screen and the couch. */
@Singleton
class SubtitleStyleStore @Inject constructor(@ApplicationContext private val context: Context) {
    val style: Flow<SubtitleStyle> = context.subtitleStyle.data.map { SubtitleStyle.of(it[SIZE], it[FONT]) }

    suspend fun update(change: (SubtitleStyle) -> SubtitleStyle) {
        context.subtitleStyle.edit { p ->
            val s = change(SubtitleStyle.of(p[SIZE], p[FONT]))
            p[SIZE] = s.size.name
            p[FONT] = s.font.name
        }
    }

    private companion object {
        val SIZE = stringPreferencesKey("size")
        val FONT = stringPreferencesKey("font")
    }
}
