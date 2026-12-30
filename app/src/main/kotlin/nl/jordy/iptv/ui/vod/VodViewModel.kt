package nl.jordy.iptv.ui.vod

import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.profile.ProfileRepository
import nl.jordy.iptv.data.repo.FilmFilters
import nl.jordy.iptv.data.repo.VodCatalog
import nl.jordy.iptv.data.repo.VodGroup
import nl.jordy.iptv.data.repo.VodRef
import nl.jordy.iptv.data.repo.VodRow
import nl.jordy.iptv.data.repo.VodTitle
import nl.jordy.iptv.data.settings.filteredBy

/** What is on in the row above the grid; the default is "Alles". [group] is a [VodGroup.id]. */
data class VodFilters(val group: String? = null, val genre: String? = null, val maxSecs: Int = 0) : java.io.Serializable

/**
 * One grid of titles for Films and Series. The whole list is worked out in memory from light rows (some
 * 20,000 films on a tv), because labels, versions and order don't fit in one query; the posters
 * themselves are read a screenful at a time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class VodViewModel<T : Any>(
    categories: Flow<List<CategoryEntity>>,
    /** Emits at the start and whenever the tables behind [rows] change. */
    private val changes: Flow<*>,
    profiles: ProfileRepository,
    series: Boolean,
) : ViewModel() {
    protected abstract suspend fun rows(categoryIds: List<String>): List<VodRow>
    protected abstract suspend fun byIds(ids: List<Int>): List<T>
    protected abstract fun idOf(item: T): Int
    /** Films have a running time to filter on. */
    abstract val hasLength: Boolean

    val focusMemory = FocusMemory()

    private val showAll = MutableStateFlow(false)
    val filtered = categories.filteredBy(profiles.prefs, showAll).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun toggleShowAll() { showAll.update { !it } }

    val filters = MutableStateFlow(VodFilters())
    fun clear() { filters.value = VodFilters() }
    fun pick(group: String?) = filters.update { it.copy(group = group) }
    fun genre(genre: String?) = filters.update { it.copy(genre = genre) }
    fun nextLength() = filters.update { it.copy(maxSecs = FilmFilters.nextLength(it.maxSecs)) }

    /** Id to name of the categories "Alles" is about: the profile's countries, or everything without a preference. */
    private val home: Flow<Map<String, String>> = combine(filtered.filterNotNull(), profiles.prefs) { f, p ->
        f.shown.filter { !it.adult && (p.preferredCountries.isEmpty() || it.country in p.preferredCountries) }.associate { it.id to it.name }
    }.distinctUntilChanged()

    val groups = combine(filtered.filterNotNull(), home) { f, h -> VodCatalog.groups(f.shown, h.keys, series) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Lists without a country ("NETFLIX" Multi) aren't in the grid, but they do say which service has a title. */
    private val multi: Flow<Map<String, String>> = combine(filtered.filterNotNull(), home) { f, h ->
        f.shown.filter { it.country == null && !it.adult && it.id !in h && VodCatalog.service(it.name) != null }.associate { it.id to it.name }
    }.distinctUntilChanged()

    private fun titlesOf(categories: Map<String, String>, multi: Map<String, String> = emptyMap()): Flow<List<VodTitle>> = changes.conflate().transform {
        // Old Androids take at most 999 values in one query.
        suspend fun read(ids: Set<String>) = ids.chunked(900).flatMap { rows(it) }
        val titles = VodCatalog.titles(read(categories.keys), categories, read(multi.keys), multi)
        emit(titles)
        // The sync and the film details write for minutes on end; the grid needn't follow every step.
        delay(if (titles.isEmpty()) 2_000 else 60_000)
    }.flowOn(Dispatchers.Default)

    private val homeTitles = combine(home, multi) { h, m -> h to m }.distinctUntilChanged().flatMapLatest { (h, m) -> titlesOf(h, m) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class Source(val group: VodGroup?, val groups: List<VodGroup>, val outside: Map<String, String>?)
    private val source: Flow<Source> = combine(filters.map { it.group }.distinctUntilChanged(), groups.filterNotNull(), home, filtered.filterNotNull()) { id, all, home, f ->
        val group = all.firstOrNull { it.id == id }
        // A list from another country isn't in "Alles", so it is read when picked.
        Source(group, all, group?.takeIf { g -> g.categoryIds.any { it !in home } }?.let { g -> f.shown.filter { it.id in g.categoryIds }.associate { it.id to it.name } })
    }.distinctUntilChanged()
    private val titles: Flow<Pair<Source, List<VodTitle>>> = source.flatMapLatest { s ->
        (if (s.outside == null) homeTitles.filterNotNull() else titlesOf(s.outside)).map { s to it }
    }

    /** Null until the first list is there. */
    val refs = titles.flatMapLatest { (s, t) ->
        filters.map { f -> VodCatalog.filter(t, s.group, s.groups, f.genre, f.maxSecs) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Moods lead the genres; the genre that's on stays in the row, also when the picked service has little of it. */
    val genres = titles.map { (s, t) -> VodCatalog.topGenres(t, s.group) }.distinctUntilChanged()
        .flatMapLatest { top ->
            if (top.isEmpty()) flowOf(emptyList())
            else filters.map { f -> (FilmFilters.MOODS.keys + top + listOfNotNull(f.genre)).distinct() }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val cache = LruCache<Int, T>(1_000)
    private val loading = Mutex()
    fun cached(id: Int): T? = cache.get(id)

    /** The title at [index], read together with its neighbours. */
    suspend fun load(refs: List<VodRef>, index: Int): T? = loading.withLock {
        val id = refs[index].id
        cached(id) ?: run {
            val from = index / PAGE * PAGE
            byIds(refs.subList(from, minOf(from + PAGE, refs.size)).map { it.id }).forEach { cache.put(idOf(it), it) }
            cached(id)
        }
    }

    private companion object { const val PAGE = 42 }
}
