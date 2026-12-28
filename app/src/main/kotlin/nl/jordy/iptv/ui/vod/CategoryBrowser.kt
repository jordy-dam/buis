package nl.jordy.iptv.ui.vod

import nl.jordy.iptv.ui.components.GridGap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.paging.LoadState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import nl.jordy.iptv.data.db.CategoryEntity
import nl.jordy.iptv.data.settings.FilteredCategories
import nl.jordy.iptv.ui.components.CategoryList
import nl.jordy.iptv.ui.theme.TextSecondary

/** Remembers which tile was opened, so Back from the detail screen lands on it again. */
class FocusMemory {
    private var pending: String? = null
    fun opened(key: String) { pending = key }
    /** True exactly once for the remembered tile. */
    fun consume(key: String): Boolean = (pending == key).also { if (it) pending = null }
    /** The viewer is somewhere else by now: a tile that shows up later must not take focus. */
    fun clear() { pending = null }
}

/** Focuses this tile when it is the one [memory] remembers. */
@Composable
fun Modifier.returnsFrom(memory: FocusMemory, key: String): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (memory.consume(key)) runCatching { focus.requestFocus() } }
    return focusRequester(focus)
}

/** Grid posters: five columns fit even while the rail is open. */
val GridPosterWidth: Dp = 84.dp
private const val COLUMNS = 5

/**
 * Films and Series, the same way as Live TV: categories (services and genres first) on the left,
 * the whole focused category as a poster grid on the right. A service is a page, not a row to
 * scroll sideways through. [above] goes over the grid (genre chips).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun <T : Any> CategoryBrowser(
    sections: List<Pair<String?, List<CategoryEntity>>>?,
    filter: FilteredCategories?,
    onToggleFilter: () -> Unit,
    selected: String?,
    onSelect: (String) -> Unit,
    items: LazyPagingItems<T>,
    itemKey: (T) -> Int,
    focusMemory: FocusMemory,
    /** [panelLeft]: a widening tile opens to the left, in the columns without room on the right. */
    tile: @Composable (item: T, modifier: Modifier, panelLeft: Boolean) -> Unit,
    above: @Composable () -> Unit = {},
    /** Long-press or Menu on a category pins it to the top, or unpins it. */
    onPin: ((String) -> Unit)? = null,
    /** Shown instead of an empty grid, when a filter left nothing. */
    emptyText: String? = null,
) {
    val s = sections ?: return
    if (s.isEmpty()) {
        Text("Niets gevonden bij deze provider.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        return
    }
    val listFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }
    var gridHasFocus by remember { mutableStateOf(false) }
    // Inside the grid (or the chips), Back first returns to the categories; the shell handles the next Back.
    BackHandler(enabled = gridHasFocus) { listFocus.requestFocus() }

    Row(Modifier.fillMaxSize()) {
        CategoryList(
            sections = s,
            selected = selected,
            onFocus = onSelect,
            onClick = { runCatching { gridFocus.requestFocus() } },
            filter = filter,
            onToggleFilter = onToggleFilter,
            onLongClick = onPin,
            modifier = Modifier.width(208.dp).fillMaxHeight().focusRequester(listFocus),
        )
        Column(Modifier.padding(start = 16.dp).fillMaxSize().onFocusChanged { gridHasFocus = it.hasFocus }) {
            above()
            if (emptyText != null && items.itemCount == 0 && items.loadState.refresh is LoadState.NotLoading) {
                Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 16.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                modifier = Modifier.fillMaxSize().focusRequester(gridFocus).focusRestorer(),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(GridGap),
                verticalArrangement = Arrangement.spacedBy(GridGap),
            ) {
                items(items.itemCount, key = items.itemKey { "$selected/${itemKey(it)}" }) { index ->
                    val item = items[index] ?: return@items
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        if (focusMemory.consume("$selected/${itemKey(item)}")) runCatching { focus.requestFocus() }
                    }
                    tile(item, Modifier.focusRequester(focus), index % COLUMNS >= 3)
                }
            }
        }
    }
}
