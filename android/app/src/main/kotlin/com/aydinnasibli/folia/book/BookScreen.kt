// A book's details: cover, title and author (editable), what the file is,
// its language (detected, or set by hand), and how the reading is going.
package com.aydinnasibli.folia.book

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.engine.Manifest
import com.aydinnasibli.folia.core.library.BookStatus
import com.aydinnasibli.folia.core.library.isFinished
import com.aydinnasibli.folia.core.reader.formatBytes
import com.aydinnasibli.folia.core.reader.formatLongDate
import com.aydinnasibli.folia.core.reader.formatMinutes
import com.aydinnasibli.folia.core.reader.hasNote
import com.aydinnasibli.folia.library.Cover
import com.aydinnasibli.folia.library.confirmRemoveBook
import com.aydinnasibli.folia.library.inBackground
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.nav.Route
import com.aydinnasibli.folia.ui.Action
import com.aydinnasibli.folia.ui.AppColors
import com.aydinnasibli.folia.ui.Dialogs
import com.aydinnasibli.folia.ui.Feedback
import com.aydinnasibli.folia.ui.HAIRLINE
import com.aydinnasibli.folia.ui.Icon
import com.aydinnasibli.folia.ui.PromptOptions
import com.aydinnasibli.folia.ui.ScreenBar
import com.aydinnasibli.folia.ui.Tap
import com.aydinnasibli.folia.ui.appColors
import com.aydinnasibli.folia.ui.columnPadding
import com.aydinnasibli.folia.ui.rememberStore
import com.aydinnasibli.folia.ui.tap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val FORMAT_NAMES = mapOf("epub" to "EPUB", "fb2" to "FB2", "txt" to "Plain text", "mobi" to "MOBI", "azw3" to "AZW3 (Kindle)")

private fun date(ms: Long) = if (ms > 0) formatLongDate(ms) else "—"

/**
 * Languages a book can be set to by hand, the ones read most first. A book's
 * language decides how its words are hyphenated, the dictionary Look Up uses
 * and the language translations start from.
 */
private val LANGUAGES = listOf(
    "tr" to "Turkish",
    "en" to "English",
    "az" to "Azerbaijani",
    "ru" to "Russian",
    "de" to "German",
    "fr" to "French",
    "es" to "Spanish",
    "it" to "Italian",
    "pt" to "Portuguese",
    "uk" to "Ukrainian",
)

/** Other languages a book may name or be found to be in. */
private val OTHER_NAMES = mapOf(
    "pl" to "Polish", "nl" to "Dutch", "sv" to "Swedish", "cs" to "Czech", "sk" to "Slovak", "el" to "Greek", "be" to "Belarusian",
    "bg" to "Bulgarian", "kk" to "Kazakh", "uz" to "Uzbek", "ar" to "Arabic", "fa" to "Persian", "he" to "Hebrew", "zh" to "Chinese",
    "ja" to "Japanese", "ko" to "Korean",
)

private fun languageName(code: String) = LANGUAGES.firstOrNull { it.first == code }?.second ?: OTHER_NAMES[code] ?: code.uppercase()

@Composable
fun BookScreen(id: String) {
    val c = appColors()
    val lib = FoliaApp.get().lib
    val book = rememberStore(lib.library, id) { lib.getBook(id) }
    val ann = rememberStore(lib.annotations, id) { lib.annotations.get(id) }
    val shelves = rememberStore(lib.collections) { lib.collections.get() }
    // Read again as reading time changes.
    val timeMs = rememberStore(lib.stats, id) { lib.stats.bookTimeMs(id) }
    var manifest by remember { mutableStateOf<Manifest?>(null) }
    val ready = book?.status == BookStatus.READY
    LaunchedEffect(id, ready) {
        manifest = if (ready) withContext(Dispatchers.IO) { lib.library.loadManifest(id) } else null
    }
    val column = columnPadding(20.dp)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(c.bg)) {
        ScreenBar(if (book == null) "Book" else "Details")
        if (book == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This book is no longer in the library.", color = c.secondary)
            }
            return@Column
        }
        val percent = book.percent ?: 0.0
        val finished = isFinished(book)
        val m = manifest
        val leftMin = if (m != null && !finished) m.totalChars * (1 - percent) / lib.stats.readingSpeed(id).cpm else null
        val notes = ann.highlights.count { hasNote(it) }
        val collections = shelves.collections.filter { book.collections?.contains(it.id) == true }.map { it.name }

        val editTitle = {
            Dialogs.showPrompt("Title", PromptOptions(initial = book.title, confirm = "Save", onSubmit = { t -> if (t.isNotBlank()) inBackground { lib.renameBook(id, title = t) } }))
        }
        val editAuthor = {
            Dialogs.showPrompt(
                "Author",
                PromptOptions(initial = book.author, placeholder = "Author", confirm = "Save", allowEmpty = true, onSubmit = { a -> inBackground { lib.renameBook(id, author = a) } }),
            )
        }
        // The language the app found (the book's own, or guessed from its text) and the one set by hand.
        val detected = m?.lang
        val language = when {
            book.lang != null -> languageName(book.lang!!)
            detected != null -> "${languageName(detected)} (automatic)"
            else -> "Automatic"
        }
        val pickLanguage = {
            Dialogs.showActions(
                "Book language",
                listOf(Action(if (detected != null) "Automatic (${languageName(detected)})" else "Automatic", checked = book.lang == null) { inBackground { lib.setBookLanguage(id, null) } }) +
                    LANGUAGES.map { (code, name) -> Action(name, checked = book.lang == code) { inBackground { lib.setBookLanguage(id, code) } } },
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = column.left, end = column.right, top = 20.dp, bottom = bottom + 48.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Cover(book, 110.dp, radius = 8.dp)
                Column(Modifier.weight(1f)) {
                    // Title, author and the link under them are each at least 44 tall, a target a finger can hit.
                    Row(Modifier.defaultMinSize(minHeight = 44.dp).tap(editTitle, label = "Edit title"), verticalAlignment = Alignment.CenterVertically) {
                        Text(book.title, color = c.text, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.padding(start = 6.dp))
                        Icon("pencil", 15.dp, c.secondary)
                    }
                    Row(Modifier.defaultMinSize(minHeight = 44.dp).tap(editAuthor, label = "Edit author"), verticalAlignment = Alignment.CenterVertically) {
                        Text(book.author.ifEmpty { "Add author" }, color = if (book.author.isNotEmpty()) c.text else c.secondary, fontSize = 16.sp, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.padding(start = 6.dp))
                        Icon("pencil", 13.dp, c.secondary)
                    }
                    if (book.titleEdited == true) {
                        Tap({ inBackground { lib.restoreBookTitle(id) } }, Modifier.defaultMinSize(minHeight = 44.dp).padding(end = 12.dp), contentAlignment = Alignment.CenterStart) {
                            Text("Use the book’s own title", color = c.accent, fontSize = 13.sp)
                        }
                    }
                }
            }

            Tap(
                { Nav.pushOnce(Route.Reader(id)) },
                Modifier.padding(top = 20.dp).fillMaxWidth().background(c.accent, RoundedCornerShape(12.dp)).padding(vertical = 13.dp),
                label = if (percent > 0) "Continue reading" else "Start reading",
            ) {
                Text(
                    if (percent > 0 && !finished) "Continue reading · ${(percent * 100).roundToInt()}%" else "Read",
                    color = c.accentText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Heading("READING", c)
            Card(c) {
                InfoRow("Progress", if (finished) "Finished" else "${(percent * 100).roundToInt()}%", c)
                InfoRow("Time spent reading", if (timeMs >= 30_000) formatMinutes(timeMs / 60_000) else "—", c)
                if (leftMin != null) InfoRow("Time left", formatMinutes(leftMin), c)
                InfoRow("Highlights", ann.highlights.size.toString(), c)
                InfoRow("Notes", notes.toString(), c)
                InfoRow("Bookmarks", ann.bookmarks.size.toString(), c)
                InfoRow("Last opened", date(book.openedAt), c)
            }

            Heading("FILE", c)
            Card(c) {
                InfoRow("Format", FORMAT_NAMES[book.format?.code ?: ""] ?: "—", c)
                InfoRow("Size", formatBytes(book.size), c)
                InfoRow("File name", book.fileName, c)
                InfoRow("Added", date(book.addedAt), c)
                Row(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp).tap(pickLanguage, Feedback.DIM, label = "Book language").padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Language", color = c.secondary, fontSize = 15.sp)
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text(language, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.padding(start = 4.dp))
                        Icon("chevron-forward", 16.dp, c.secondary)
                    }
                }
                if (collections.isNotEmpty()) { Divider(c); InfoRow("Collections", collections.joinToString(", "), c) }
                if (book.status == BookStatus.PROCESSING) { Divider(c); InfoRow("Status", "Still being prepared", c) }
                if (book.status == BookStatus.ERROR) { Divider(c); InfoRow("Status", "Could not be opened", c) }
            }

            Tap(
                { confirmRemoveBook(book) },
                Modifier.align(Alignment.CenterHorizontally).padding(top = 28.dp).padding(12.dp),
                label = "Remove from library",
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon("trash-outline", 18.dp, c.danger)
                    Text("Remove from library", color = c.danger, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, c: AppColors) {
    Text(text, color = c.secondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 26.dp, bottom = 8.dp))
}

@Composable
private fun Card(c: AppColors, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(c.card, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp)) { content() }
}

@Composable
private fun Divider(c: AppColors) {
    Box(Modifier.fillMaxWidth().height(HAIRLINE).background(c.border))
}

@Composable
private fun InfoRow(label: String, value: String, c: AppColors) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(label, color = c.secondary, fontSize = 15.sp)
            Text(value, color = c.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Divider(c)
    }
}
