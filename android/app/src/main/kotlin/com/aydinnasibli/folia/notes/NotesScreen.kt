// Every highlight and note across the library: search, open at the spot,
// copy/share/delete, and export as a Markdown file.
package com.aydinnasibli.folia.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.engine.fold
import com.aydinnasibli.folia.core.library.BookEntry
import com.aydinnasibli.folia.core.library.ExportBook
import com.aydinnasibli.folia.core.library.ExportHighlight
import com.aydinnasibli.folia.core.library.Highlight
import com.aydinnasibli.folia.core.library.exportFileName
import com.aydinnasibli.folia.core.library.notesMarkdown
import com.aydinnasibli.folia.core.reader.hasNote
import com.aydinnasibli.folia.library.inBackground
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.platform.Clipboard
import com.aydinnasibli.folia.platform.Share
import com.aydinnasibli.folia.ui.Action
import com.aydinnasibli.folia.ui.AlertButton
import com.aydinnasibli.folia.ui.Alerts
import com.aydinnasibli.folia.ui.ButtonStyle
import com.aydinnasibli.folia.ui.Dialogs
import com.aydinnasibli.folia.ui.Feedback
import com.aydinnasibli.folia.ui.Haptic
import com.aydinnasibli.folia.ui.HeaderButton
import com.aydinnasibli.folia.ui.Icon
import com.aydinnasibli.folia.ui.ScreenBar
import com.aydinnasibli.folia.ui.Tap
import com.aydinnasibli.folia.ui.appColors
import com.aydinnasibli.folia.ui.columnPadding
import com.aydinnasibli.folia.ui.highlightComposeColor
import com.aydinnasibli.folia.ui.rememberStore
import com.aydinnasibli.folia.ui.tap
import java.text.DateFormat
import java.util.Date

private data class Section(val book: BookEntry, val data: List<Highlight>)

/** A section with what a search looks through, folded: per highlight its text, note and chapter, and the book's title. */
private data class Searchable(val book: BookEntry, val data: List<Highlight>, val title: String, val folded: List<String>)

private fun exportBooks(sections: List<Section>) =
    sections.map { s -> ExportBook(s.book.title, s.book.author, s.data.map { ExportHighlight(it.text, it.note, it.chapter, it.color.code) }) }

private fun confirmDeleteHighlight(withNote: Boolean, onDelete: () -> Unit) {
    Alerts.alert(
        if (withNote) "Delete highlight and its note?" else "Delete highlight?",
        null,
        listOf(AlertButton("Cancel", ButtonStyle.CANCEL), AlertButton("Delete", ButtonStyle.DESTRUCTIVE, onDelete)),
    )
}

@Composable
fun NotesScreen() {
    val c = appColors()
    val context = LocalContext.current
    val lib = FoliaApp.get().lib
    val books = rememberStore(lib.library) { lib.books() }
    // Annotations of every book, read again whenever any of them changes.
    val all = rememberStore(lib.annotations, books) {
        books.sortedByDescending { it.openedAt }
            .map { book ->
                val data = lib.annotations.get(book.id).highlights
                Searchable(book, data, fold(book.title), data.map { h -> fold("${h.text}\n${h.note ?: ""}\n${h.chapter ?: ""}") })
            }
            .filter { it.data.isNotEmpty() }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var notesOnly by rememberSaveable { mutableStateOf(false) }
    val sections = remember(all, query, notesOnly) {
        // Case, accents and the Turkish I/ı/İ/i don't matter: "istanbul" finds "İstanbul".
        val q = fold(query.trim())
        all.map { s ->
            Section(s.book, s.data.filterIndexed { i, h -> (!notesOnly || hasNote(h)) && (q.isEmpty() || s.folded[i].contains(q) || s.title.contains(q)) })
        }.filter { it.data.isNotEmpty() }
    }
    val count = all.sumOf { it.data.size }
    val column = columnPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val focus = LocalFocusManager.current
    val dismiss = remember(focus) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
                return Offset.Zero
            }
        }
    }

    val open = { book: BookEntry, h: Highlight -> Nav.pushOnce(com.aydinnasibli.folia.nav.Route.Reader(book.id, h.b, h.s)) }
    val menu = { book: BookEntry, h: Highlight ->
        Dialogs.showActions(
            null,
            listOf(
                Action("Open in book", "book-outline") { open(book, h) },
                Action("Copy", "copy-outline") { Clipboard.copy(context, if (h.note != null) "${h.text}\n\n${h.note}" else h.text) },
                Action("Share", "share-outline") { Share.text(context, "“${h.text}”\n— ${book.title}${if (h.note != null) "\n\n${h.note}" else ""}") },
                Action("Delete highlight", "trash-outline", destructive = true) {
                    confirmDeleteHighlight(hasNote(h)) { inBackground { lib.annotations.removeHighlight(book.id, h.id) } }
                },
            ),
        )
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenBar("Highlights & notes") {
            if (count > 0) {
                HeaderButton("share-outline", c.accent, "Export highlights", { Share.textFile(context, "Highlights.md", notesMarkdown(exportBooks(sections))) }, size = 24.dp)
            }
        }
        if (count > 0) {
            // In line with the list below.
            Row(
                Modifier.padding(start = 16.dp + column.left, end = 16.dp + column.right, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.weight(1f).background(c.chip, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon("search", 16.dp, c.secondary)
                    Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("Search highlights and notes", color = c.secondary, fontSize = 15.sp, maxLines = 1)
                        BasicTextField(
                            query,
                            { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Tap({ query = "" }, Modifier.size(28.dp), label = "Clear") { Icon("close-circle", 16.dp, c.secondary) }
                    }
                }
                Box(
                    Modifier.tap({ notesOnly = !notesOnly }, haptic = Haptic.SELECT).semantics { selected = notesOnly }.padding(top = 4.dp, bottom = 4.dp),
                ) {
                    Box(Modifier.background(if (notesOnly) c.accent else c.chip, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("With notes", color = if (notesOnly) c.accentText else c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(dismiss),
            contentPadding = PaddingValues(start = column.left, end = column.right, bottom = bottom + 40.dp),
        ) {
            if (sections.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 60.dp).padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(if (count > 0) "search-outline" else "color-wand-outline", 48.dp, c.secondary)
                        Text(if (count > 0) "Nothing matches" else "No highlights yet", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (count > 0) "Try other words, or show highlights without notes too." else "While reading, use Highlight in the menu and drag over text, or long-press a word.",
                            color = c.secondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
            for (s in sections) {
                item(key = "h:${s.book.id}") {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(s.book.title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${s.data.size} ${if (s.data.size == 1) "highlight" else "highlights"}", color = c.secondary, fontSize = 13.sp)
                        }
                        Tap(
                            { Share.textFile(context, exportFileName(s.book.title), notesMarkdown(exportBooks(listOf(s)))) },
                            Modifier.size(44.dp),
                            label = "Export ${s.book.title}",
                        ) { Icon("share-outline", 20.dp, c.secondary) }
                    }
                }
                items(s.data, key = { it.id }) { h -> HighlightRow(s.book, h, { open(s.book, h) }, { menu(s.book, h) }) }
            }
        }
    }
}

@Composable
private fun HighlightRow(book: BookEntry, h: Highlight, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = appColors()
    val day = if (h.createdAt > 0) DateFormat.getDateInstance(DateFormat.SHORT).format(Date(h.createdAt)) else null
    val where = listOfNotNull(h.chapter?.takeIf { it.isNotEmpty() }, day)
    // Read out as the quote, its note and where it is (not the note's icon).
    val label = (listOf(h.text, if (h.note != null) "note: ${h.note}" else "") + where).filter { it.isNotEmpty() }.joinToString(", ")
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .tap(onOpen, Feedback.CARD, onLongClick = onMenu)
            .clearAndSetSemantics { contentDescription = label }
            .background(c.card, RoundedCornerShape(12.dp))
            .height(IntrinsicSize.Min)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(highlightComposeColor(h.color, c.dark), RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f)) {
            Text(h.text, color = c.text, fontSize = 15.sp, lineHeight = 21.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (!h.note.isNullOrEmpty()) {
                Row(Modifier.padding(top = 8.dp).height(IntrinsicSize.Min)) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(c.border))
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = c.secondary)) { append("✎ ") }
                            append(h.note)
                        },
                        color = c.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            Text(where.joinToString(" · "), color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
    }
    @Suppress("UNUSED_EXPRESSION") book
}
