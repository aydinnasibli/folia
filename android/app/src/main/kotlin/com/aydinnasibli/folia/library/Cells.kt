// The library's books as the grid and the list draw them, and the "Continue
// reading" card.
package com.aydinnasibli.folia.library

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.library.BookEntry
import com.aydinnasibli.folia.core.library.BookStatus
import com.aydinnasibli.folia.core.library.isFinished
import com.aydinnasibli.folia.core.reader.formatBytes
import com.aydinnasibli.folia.platform.Haptics
import com.aydinnasibli.folia.ui.AppColors
import com.aydinnasibli.folia.ui.Feedback
import com.aydinnasibli.folia.ui.Icon
import com.aydinnasibli.folia.ui.ProgressBar
import com.aydinnasibli.folia.ui.rememberStore
import com.aydinnasibli.folia.ui.tap
import kotlin.math.roundToInt

/** Room between books in the grid, and the library's side margin. */
val GAP = 16.dp

/** "Preparing 40%" while converting (live, so only this cell redraws), or the failure. */
@Composable
private fun statusText(b: BookEntry): String? {
    if (b.status == BookStatus.PROCESSING) {
        val store = FoliaApp.get().lib.library
        val progress = rememberStore(store.liveStore, b.id) { store.live(b.id)?.progress ?: 0.0 }
        return "Preparing ${(progress * 100).roundToInt()}%"
    }
    return if (b.status == BookStatus.ERROR) "Failed to open" else null
}

private fun pct(b: BookEntry) = ((b.percent ?: 0.0) * 100).roundToInt()

/** How far it's been read, as the list says it. */
private fun readText(b: BookEntry): String = when {
    isFinished(b) -> "Finished"
    (b.percent ?: 0.0) > 0 -> "${pct(b)}% read"
    else -> "New"
}

/** What a screen reader says for a book: what the cell shows, once. */
fun bookLabel(b: BookEntry, status: String?, more: List<String> = emptyList()): String =
    (listOf(b.title, b.author, status ?: readText(b)) + more).filter { it.isNotEmpty() }.joinToString(", ")

/** Long press opens the book's menu, with a tick, as the RN app's Haptics.selectionAsync. */
@Composable
private fun bookMenuAction(b: BookEntry): () -> Unit {
    val view = LocalView.current
    return {
        Haptics.select(view)
        bookMenu(b)
    }
}

@Composable
fun GridCell(book: BookEntry, width: Dp, c: AppColors) {
    val status = statusText(book)
    val finished = isFinished(book)
    val label = bookLabel(book, status)
    Column(
        Modifier
            .padding(GAP / 2)
            .tap({ openBook(book) }, Feedback.CARD, onLongClick = bookMenuAction(book))
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Box {
            Cover(book, width)
            if (status != null) {
                val err = book.status == BookStatus.ERROR
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(if (err) c.danger else Color(0xA6000000)).padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(status, color = if (err) c.dangerText else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(
            book.title,
            color = c.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp).heightIn(min = 34.dp).widthIn(max = width),
        )
        Row(Modifier.heightIn(min = 16.dp).widthIn(max = width), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                finished -> Text("Finished", color = c.secondary, fontSize = 12.sp)
                (book.percent ?: 0.0) > 0 -> {
                    ProgressBar(book.percent ?: 0.0, c.accent, c.border, Modifier.weight(1f))
                    Text("${pct(book)}%", color = c.secondary, fontSize = 11.sp)
                }
                else -> Text("New", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ListRow(book: BookEntry, c: AppColors) {
    val status = statusText(book)
    val format = book.format?.code?.uppercase() ?: ""
    val size = formatBytes(book.size)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val label = bookLabel(book, status, listOf(format, size))
    val menu = bookMenuAction(book)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) c.chip else Color.Transparent)
            .combinedClickable(source, null, onLongClick = menu) { openBook(book) }
            .clearAndSetSemantics {
                contentDescription = label
                onClick { openBook(book); true }
                onLongClick { menu(); true }
            }
            .padding(horizontal = GAP, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cover(book, 50.dp, radius = 4.dp)
        Column(Modifier.weight(1f)) {
            Text(book.title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.author.isNotEmpty()) Text(book.author, color = c.secondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${status ?: readText(book)} · $format $size",
                color = if (status != null && book.status == BookStatus.ERROR) c.danger else c.secondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Icon("chevron-forward", 18.dp, c.secondary)
    }
}

/** The line between rows of the list. */
@Composable
fun ListSeparator(c: AppColors) {
    Spacer(Modifier.padding(start = GAP + 64.dp).fillMaxWidth().heightIn(min = 0.5.dp, max = 0.5.dp).background(c.border))
}

@Composable
fun ContinueCard(book: BookEntry, c: AppColors, width: Dp) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .padding(horizontal = GAP)
            .padding(bottom = 8.dp)
            .widthIn(max = width)
            .fillMaxWidth()
            .tap({ openBook(book) }, Feedback.CARD, label = "Continue reading: ${book.title}")
            .shadow(2.dp, shape)
            .background(c.card, shape)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Cover(book, 78.dp)
        Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("CONTINUE READING", color = c.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Text(book.title, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.author.isNotEmpty()) Text(book.author, color = c.secondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProgressBar(book.percent ?: 0.0, c.accent, c.border, Modifier.weight(1f))
                Text("${pct(book)}%", color = c.secondary, fontSize = 13.sp)
            }
        }
    }
}
