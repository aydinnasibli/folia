// What the library's books, chips and buttons do: open a book, the menus of a
// book, a collection and the View button, removing a book, and what adding
// books from the phone ran into.
package com.aydinnasibli.folia.library

import android.content.Context
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.library.BookEntry
import com.aydinnasibli.folia.core.library.BookStatus
import com.aydinnasibli.folia.core.library.Filter
import com.aydinnasibli.folia.core.library.ImportResult
import com.aydinnasibli.folia.core.library.SortKey
import com.aydinnasibli.folia.core.library.ViewMode
import com.aydinnasibli.folia.core.library.isFinished
import com.aydinnasibli.folia.core.reader.hasNote
import com.aydinnasibli.folia.core.reader.plural
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.nav.Route
import com.aydinnasibli.folia.ui.Action
import com.aydinnasibli.folia.ui.AlertButton
import com.aydinnasibli.folia.ui.Alerts
import com.aydinnasibli.folia.ui.ButtonStyle
import com.aydinnasibli.folia.ui.Dialogs
import com.aydinnasibli.folia.ui.PromptOptions
import com.aydinnasibli.folia.ui.showCrashLog
import com.aydinnasibli.folia.update.CheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val lib get() = FoliaApp.get().lib

/** Run a change to the stores off the main thread (they write their files). */
internal fun inBackground(work: () -> Unit) {
    FoliaApp.get().scope.launch(Dispatchers.IO) { work() }
}

/** What else goes when a book is removed, e.g. "its 3 highlights and 1 bookmark". */
fun annotationsSummary(bookId: String): String? {
    val a = lib.annotations.get(bookId)
    val notes = a.highlights.count { hasNote(it) }
    val parts = listOfNotNull(
        if (a.highlights.isNotEmpty()) plural(a.highlights.size, "highlight", "highlights") + if (notes > 0) " (${plural(notes, "with a note", "with notes")})" else "" else null,
        if (a.bookmarks.isNotEmpty()) plural(a.bookmarks.size, "bookmark", "bookmarks") else null,
    )
    return if (parts.isNotEmpty()) "its ${parts.joinToString(" and ")}" else null
}

/** `leave` runs just before the book is deleted (e.g. to close a screen showing it). */
fun confirmRemoveBook(book: BookEntry, leave: (() -> Unit)? = null) {
    val also = annotationsSummary(book.id)
    Alerts.alert(
        "Remove book?",
        "\"${book.title}\" will be deleted from this phone${if (also != null) ", with $also" else ""}. This can't be undone.",
        listOf(
            AlertButton("Cancel", ButtonStyle.CANCEL),
            AlertButton("Remove", ButtonStyle.DESTRUCTIVE) {
                leave?.invoke()
                Nav.dropBook(book.id)
                inBackground { lib.deleteBook(book.id) }
            },
        ),
    )
}

/** Open a book in the reader; one that failed to prepare says why, with what can be done. */
fun openBook(b: BookEntry) {
    if (b.status == BookStatus.ERROR) {
        Alerts.alert(
            "Couldn't open this book",
            b.error ?: "Unknown error",
            listOf(
                AlertButton("OK", ButtonStyle.CANCEL),
                // The usual confirmation: it says what else goes (highlights, notes).
                AlertButton("Remove", ButtonStyle.DESTRUCTIVE) { confirmRemoveBook(b) },
                AlertButton("Try again") { inBackground { lib.reprocessBook(b.id) } },
            ),
        )
        return
    }
    Nav.pushOnce(Route.Reader(b.id))
}

fun newCollection(then: ((String) -> Unit)? = null) {
    Dialogs.showPrompt(
        "New collection",
        PromptOptions(placeholder = "Name", confirm = "Create", onSubmit = { name ->
            inBackground {
                val id = lib.collections.createCollection(name).id
                then?.invoke(id)
            }
        }),
    )
}

/** A book's menu (long press). */
fun bookMenu(b: BookEntry) {
    val finished = isFinished(b)
    Dialogs.showActions(
        b.title,
        listOf(
            Action("Details", "information-circle-outline") { Nav.pushOnce(Route.Book(b.id)) },
            Action("Add to collection…", "albums-outline") { collectionsMenu(b.id) },
            Action(if (finished) "Mark as unread" else "Mark as finished", if (finished) "book-outline" else "checkmark-done-outline") {
                inBackground { lib.updateBook(b.id) { it.copy(finished = !finished) } }
            },
            Action("Remove from library", "trash-outline", destructive = true) { lib.getBook(b.id)?.let { confirmRemoveBook(it) } },
        ),
    )
}

private fun collectionsMenu(bookId: String) {
    val book = lib.getBook(bookId) ?: return
    Dialogs.showActions(
        "Collections",
        lib.collections.get().collections.map { col ->
            Action(col.name, "albums-outline", checked = book.collections?.contains(col.id) == true) {
                inBackground { lib.collections.toggleInCollection(bookId, col.id) }
            }
        } + Action("New collection…", "add") { newCollection { id -> lib.collections.toggleInCollection(bookId, id) } },
    )
}

/** The View button's menu. */
fun viewMenu(context: Context, backUp: () -> Unit, restore: () -> Unit) {
    val shelves = lib.collections.get()
    val crashes = lib.crashLog.all()
    val updater = FoliaApp.get().updater
    Dialogs.showActions(
        "View",
        buildList {
            add(Action("Grid", "grid-outline", checked = shelves.view == ViewMode.GRID) { inBackground { lib.collections.setView(ViewMode.GRID) } })
            add(Action("List", "list-outline", checked = shelves.view == ViewMode.LIST) { inBackground { lib.collections.setView(ViewMode.LIST) } })
            for (k in SortKey.entries) {
                add(Action("Sort by ${k.label.lowercase()}", "swap-vertical-outline", checked = shelves.sort == k) { inBackground { lib.collections.setSort(k) } })
            }
            if (updater.canSelfUpdate) {
                add(
                    Action("Check for updates (you have 1.0.${updater.build})", "cloud-download-outline") {
                        FoliaApp.get().scope.launch {
                            // A newer build shows the update bar; failures show there too.
                            if (updater.check(manual = true) == CheckResult.NONE) {
                                Alerts.alert("Up to date", "You have the latest version (1.0.${updater.build}).")
                            }
                        }
                    },
                )
            }
            add(Action("Back up highlights & notes", "share-outline", onPress = backUp))
            add(Action("Restore a backup…", "arrow-undo-outline", onPress = restore))
            if (crashes.isNotEmpty()) add(Action("Crash log (${crashes.size})", "bug-outline") { showCrashLog(context, crashes) })
        },
    )
}

/** A collection chip's menu (long press). */
fun collectionMenu(id: String, name: String, filter: Filter, setFilter: (Filter) -> Unit) {
    Dialogs.showActions(
        name,
        listOf(
            Action("Rename", "pencil-outline") {
                Dialogs.showPrompt("Rename collection", PromptOptions(initial = name, onSubmit = { n -> inBackground { lib.collections.renameCollection(id, n) } }))
            },
            Action("Delete collection", "trash-outline", destructive = true) {
                Alerts.alert(
                    "Delete collection?",
                    "\"$name\" will be deleted. The books in it stay in your library.",
                    listOf(
                        AlertButton("Cancel", ButtonStyle.CANCEL),
                        AlertButton("Delete", ButtonStyle.DESTRUCTIVE) {
                            if (filter is Filter.InCollection && filter.id == id) setFilter(Filter.All)
                            inBackground { lib.collections.deleteCollection(id) }
                        },
                    ),
                )
            },
        ),
    )
}

/** What couldn't be added, and why. */
fun showImportProblems(res: ImportResult) {
    if (res.failed.isNotEmpty()) Alerts.alert("Couldn't add some books", "There isn't enough free space on this phone:\n\n${res.failed.joinToString("\n")}")
    // Anything else that went wrong is in the crash log.
    if (res.other.isNotEmpty()) Alerts.alert("Couldn't add some books", "Something went wrong; the crash log has the details (View menu):\n\n${res.other.joinToString("\n")}")
    // Picked from a cloud app or service that wouldn't let this app read them.
    if (res.unreadable.isNotEmpty()) {
        Alerts.alert(
            "Couldn't read some files",
            "The app or service they're in didn't let this app read them. Save them to the phone (Files or Downloads) and add them from there:\n\n${res.unreadable.joinToString("\n")}",
        )
    }
    if (res.skipped.isNotEmpty()) Alerts.alert("Some files were skipped", "Supported formats: EPUB, FB2, MOBI, AZW3 and TXT:\n\n${res.skipped.joinToString("\n")}")
    if (res.duplicates.isNotEmpty()) {
        val list = res.duplicates.joinToString("\n") { (file, title) -> if (file == title || title.isEmpty()) file else "$file — “$title”" }
        Alerts.alert("Already in your library", "Not added again:\n\n$list")
    }
}
