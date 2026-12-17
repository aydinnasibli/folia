// The root: the screen on top of the back stack, the dialogs over it, and
// the system bars' icon colours for the screens around the reader.
package com.aydinnasibli.folia

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.aydinnasibli.folia.book.BookScreen
import com.aydinnasibli.folia.library.LibraryScreen
import com.aydinnasibli.folia.nav.Entry
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.nav.Route
import com.aydinnasibli.folia.notes.NotesScreen
import com.aydinnasibli.folia.reader.ReaderScreen
import com.aydinnasibli.folia.ui.Alerts
import com.aydinnasibli.folia.ui.DialogHost
import com.aydinnasibli.folia.ui.appColors

@Composable
fun App() {
    val c = appColors()
    val stack = Nav.stack
    val top = stack.last()
    val holder = rememberSaveableStateHolder()
    val known = remember { HashSet<Long>() }
    LaunchedEffect(stack) {
        val keys = stack.map { it.key }.toSet()
        for (k in known - keys) holder.removeState(k)
        known.retainAll(keys)
        known.addAll(keys)
    }
    LaunchedEffect(top) { FoliaApp.get().lib.crashLog.setCrashScreen(top.route.path) }
    BackHandler(enabled = stack.size > 1) { Nav.back() }

    val view = LocalView.current
    if (top.route !is Route.Reader) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctl = WindowCompat.getInsetsController(window, view)
            ctl.isAppearanceLightStatusBars = !c.dark
            ctl.isAppearanceLightNavigationBars = !c.dark
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                val forward = Nav.stack.any { it.key == initialState.key } && initialState.key < targetState.key
                if (forward) {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith fadeOut(tween(160))
                } else {
                    fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(200)))
                }
            },
            contentKey = Entry::key,
            label = "screens",
        ) { entry ->
            holder.SaveableStateProvider(entry.key) {
                Box(Modifier.fillMaxSize().background(c.bg)) {
                    when (val r = entry.route) {
                        Route.Library -> LibraryScreen()
                        is Route.Book -> BookScreen(r.id)
                        Route.Notes -> NotesScreen()
                        is Route.Reader -> ReaderScreen(r)
                    }
                }
            }
        }
        DialogHost()
        Alerts.Host()
    }
}
