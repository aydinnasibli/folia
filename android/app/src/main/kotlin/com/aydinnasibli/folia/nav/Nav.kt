// The app's screens as a small back stack: the library at the bottom, then
// book details, highlights & notes or the reader over it.
package com.aydinnasibli.folia.nav

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Route {
    /** The crash log's name for the screen, like the React Native app's route paths. */
    val path: String

    data object Library : Route {
        override val path = "/"
    }

    data class Book(val id: String) : Route {
        override val path = "/book/$id"
    }

    data object Notes : Route {
        override val path = "/notes"
    }

    /** `b`/`o`: open at that place instead of where reading left off (from the highlights screen). */
    data class Reader(val id: String, val b: Int? = null, val o: Int? = null) : Route {
        override val path = "/reader/$id"
    }
}

/** A route on the stack, with a key of its own (the same book can be on the stack twice). */
data class Entry(val route: Route, val key: Long)

object Nav {
    /**
     * How long after one opening another is taken for the same tap again: a
     * quick double tap would otherwise open two readers.
     */
    const val REPEAT_MS = 600L

    private var nextKey = 1L
    private var last = Long.MIN_VALUE / 2

    var stack by mutableStateOf(listOf(Entry(Route.Library, 0)))
        private set

    val top: Route get() = stack.last().route

    private fun entry(r: Route) = Entry(r, nextKey++)

    fun push(r: Route) {
        stack = stack + entry(r)
    }

    /** push, unless a screen was opened less than REPEAT_MS ago. */
    fun pushOnce(r: Route) {
        val now = SystemClock.uptimeMillis()
        if (now - last < REPEAT_MS) return
        last = now
        push(r)
    }

    fun replace(r: Route) {
        stack = stack.dropLast(1) + entry(r)
    }

    /** Close the top screen; false at the library (the app should go to the background). */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack = stack.dropLast(1)
        return true
    }

    /** Close every screen showing this book (it was removed). */
    fun dropBook(id: String) {
        stack = stack.filter { e ->
            val r = e.route
            !(r is Route.Book && r.id == id) && !(r is Route.Reader && r.id == id)
        }.ifEmpty { listOf(Entry(Route.Library, 0)) }
    }

    /**
     * Open a book in the reader. A book being read is replaced rather than
     * covered: each reader left underneath keeps its page (a web view) in memory.
     */
    fun openReader(id: String, b: Int? = null, o: Int? = null) {
        val r = Route.Reader(id, b, o)
        if (top is Route.Reader) replace(r) else push(r)
    }
}
