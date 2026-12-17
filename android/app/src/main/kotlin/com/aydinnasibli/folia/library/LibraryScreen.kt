// The library: the books (grid or list), filters, search, "Continue reading",
// and adding books from the phone.
package com.aydinnasibli.folia.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.engine.fold
import com.aydinnasibli.folia.core.library.BookEntry
import com.aydinnasibli.folia.core.library.BookStatus
import com.aydinnasibli.folia.core.library.Filter
import com.aydinnasibli.folia.core.library.SortKey
import com.aydinnasibli.folia.core.library.ViewMode
import com.aydinnasibli.folia.core.library.isFinished
import com.aydinnasibli.folia.core.library.matches
import com.aydinnasibli.folia.core.library.sortBooks
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.nav.Route
import com.aydinnasibli.folia.platform.ContentFiles
import com.aydinnasibli.folia.ui.Alerts
import com.aydinnasibli.folia.ui.COLUMN_WIDTH
import com.aydinnasibli.folia.ui.HeaderButton
import com.aydinnasibli.folia.ui.Icon
import com.aydinnasibli.folia.ui.Tap
import com.aydinnasibli.folia.ui.appColors
import com.aydinnasibli.folia.ui.gridColumns
import com.aydinnasibli.folia.ui.rememberStore
import com.aydinnasibli.folia.ui.safeInsets
import java.util.WeakHashMap
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A book's title and author, folded for searching (case, accents and the
 * Turkish I/ı/İ/i don't matter). Kept per book entry, which is replaced
 * whenever the book changes, so only that book is folded again.
 */
private val folded = WeakHashMap<BookEntry, String>()

private fun searchText(b: BookEntry): String = synchronized(folded) { folded.getOrPut(b) { fold("${b.title}\n${b.author}") } }

private fun filterFrom(code: String): Filter = when {
    code == "reading" -> Filter.Reading
    code == "finished" -> Filter.Finished
    code.startsWith("c:") -> Filter.InCollection(code.removePrefix("c:"))
    else -> Filter.All
}

private fun codeOf(f: Filter): String = when (f) {
    Filter.All -> "all"
    Filter.Reading -> "reading"
    Filter.Finished -> "finished"
    is Filter.InCollection -> "c:${f.id}"
}

@Composable
fun LibraryScreen() {
    val c = appColors()
    val context = LocalContext.current
    val app = FoliaApp.get()
    val lib = app.lib
    val books = rememberStore(lib.library) { lib.books() }
    val shelves = rememberStore(lib.collections) { lib.collections.get() }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filterCode by rememberSaveable { mutableStateOf("all") }
    val filter = filterFrom(filterCode)
    val setFilter = { f: Filter -> filterCode = codeOf(f) }
    // A collection deleted elsewhere (a restored backup) leaves its filter.
    if (filter is Filter.InCollection && shelves.collections.none { it.id == filter.id }) filterCode = "all"
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) {
            importing = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) { lib.importBooks(uris.map { ContentFiles.incoming(context.applicationContext, it) }) }
                showImportProblems(res)
            } catch (e: Exception) {
                Alerts.alert("Import failed", e.message ?: e.toString())
            } finally {
                importing = false
            }
        }
    }
    val add = {
        if (!importing) {
            importing = true
            try {
                pick.launch(arrayOf("*/*"))
            } catch (_: Exception) {
                importing = false
                Alerts.alert("Couldn’t open the file picker", "Please try again in a moment.")
            }
        }
    }
    val restorePick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) restoreFromFile(context, uri)
    }
    val restore = {
        try {
            restorePick.launch(arrayOf("*/*"))
        } catch (_: Exception) {
            Alerts.alert("Couldn’t open the file picker", "Please try again in a moment.")
        }
    }

    // Back closes the search first, rather than leaving the app.
    BackHandler(enabled = searching) {
        searching = false
        query = ""
    }

    val q = fold(query.trim())
    val visible = remember(books, filter, q, shelves.sort) {
        sortBooks(books.filter { matches(it, filter) && (q.isEmpty() || searchText(it).contains(q)) }, shelves.sort)
    }
    // "Continue reading" card: the last book opened that isn't finished.
    val current = remember(books, filter, q) {
        if (filter == Filter.All && q.isEmpty()) {
            sortBooks(books, SortKey.RECENT).firstOrNull { (it.percent ?: 0.0) > 0 && !isFinished(it) && it.status != BookStatus.ERROR }
        } else {
            null
        }
    }

    // Scrolling the books puts the keyboard away.
    val dismiss = remember(focus) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
                return Offset.Zero
            }
        }
    }

    val insets = safeInsets()
    val dir = LocalLayoutDirection.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.bg).padding(start = insets.calculateLeftPadding(dir), end = insets.calculateRightPadding(dir))) {
        TopBar(
            searching = searching,
            query = query,
            onQuery = { query = it },
            onOpenSearch = { searching = true },
            onCloseSearch = {
                searching = false
                query = ""
            },
            importing = importing,
            onAdd = add,
            onStats = { statsOpen = true },
            onView = { viewMenu(context, { backUp(context) }, restore) },
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().nestedScroll(dismiss)) {
            val width = maxWidth
            val columns = gridColumns(width)
            val cellWidth = (width - GAP * (columns + 1)) / columns
            // The update bar and the "Continue reading" card span whole columns of the grid, at most the shared column's width.
            val span = minOf(columns, maxOf(1, floor((COLUMN_WIDTH + GAP) / (cellWidth + GAP)).toInt()))
            val topWidth = cellWidth * span + GAP * (span - 1)
            val header = @Composable {
                LibraryHeader(
                    c = c,
                    topWidth = topWidth,
                    filter = filter,
                    onFilter = setFilter,
                    collections = shelves.collections,
                    onCollectionMenu = { id, name -> collectionMenu(id, name, filter, setFilter) },
                    current = current,
                    section = current != null && visible.isNotEmpty(),
                )
            }
            val empty = @Composable { Empty(books.isNotEmpty(), add) }
            if (shelves.view == ViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = GAP / 2, end = GAP / 2, bottom = bottom + 40.dp),
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(horizontal = -GAP / 2 + GAP / 2)) { Box(Modifier.layoutOffset(-GAP / 2)) { header() } } }
                    if (visible.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { empty() }
                    items(visible, key = { it.id }) { b -> GridCell(b, cellWidth, c) }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 40.dp)) {
                    item(key = "header") { header() }
                    if (visible.isEmpty()) item(key = "empty") { empty() }
                    visible.forEachIndexed { i, b ->
                        item(key = b.id) {
                            Column {
                                ListRow(b, c)
                                if (i < visible.size - 1) ListSeparator(c)
                            }
                        }
                    }
                }
            }
        }
    }
    StatsSheet(statsOpen, { statsOpen = false })
}

/** The grid's content is inset by half a gap; the header undoes that. */
private fun Modifier.layoutOffset(dx: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val extra = (-dx).roundToPx() * 2
        val loose = constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
        val p = measurable.measure(loose)
        layout(constraints.maxWidth, p.height) { p.place(dx.roundToPx(), 0) }
    },
)

@Composable
private fun TopBar(
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    importing: Boolean,
    onAdd: () -> Unit,
    onStats: () -> Unit,
    onView: () -> Unit,
) {
    val c = appColors()
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searching) {
            HeaderButton("arrow-back", c.text, "Close search", onCloseSearch)
            val req = remember { FocusRequester() }
            LaunchedEffect(Unit) { req.requestFocus() }
            Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Search title or author", color = c.secondary, fontSize = 17.sp)
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 17.sp),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().focusRequester(req),
                )
            }
            if (query.isNotEmpty()) HeaderButton("close", c.text, "Clear search", { onQuery("") })
        } else {
            Text("Library", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp))
            HeaderButton("search", c.text, "Search", onOpenSearch)
            HeaderButton("color-wand-outline", c.text, "Highlights and notes", { Nav.pushOnce(Route.Notes) })
            HeaderButton("stats-chart-outline", c.text, "Reading stats", onStats)
            HeaderButton("options-outline", c.text, "View options", onView, size = 24.dp)
            if (importing) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = c.secondary, strokeWidth = 2.dp)
                }
            } else {
                HeaderButton("add", c.accent, "Add books", onAdd, size = 28.dp)
            }
        }
    }
}

@Composable
private fun Empty(hasBooks: Boolean, onAdd: () -> Unit) {
    val c = appColors()
    Column(
        Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(if (hasBooks) "search-outline" else "library-outline", 56.dp, c.secondary)
        Spacer(Modifier.width(0.dp).height(6.dp))
        Text(if (hasBooks) "Nothing here" else "Your library is empty", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            if (hasBooks) "No books match this filter or search." else "Add EPUB, FB2, MOBI, AZW3 or TXT books from Files. Huge ones are fine.",
            color = c.secondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (!hasBooks) {
            Tap(onAdd, Modifier.padding(top = 12.dp).background(c.accent, RoundedCornerShape(12.dp)).padding(horizontal = 22.dp, vertical = 12.dp)) {
                Text("Add books", color = c.accentText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
