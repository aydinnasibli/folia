package com.aydinnasibli.folia

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aydinnasibli.folia.platform.OpenWith
import com.aydinnasibli.folia.ui.FoliaTheme
import com.aydinnasibli.folia.ui.noteLastCrash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var firstStart = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FoliaTheme { App() } }
        // A restored activity already handled its intent (and Android hands it over again).
        if (savedInstanceState == null) handle(intent, initial = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent, initial = false)
    }

    private fun handle(intent: Intent?, initial: Boolean) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (OpenWith.isSharedFile(uri)) OpenWith.open(applicationContext, uri, initial)
    }

    override fun onStart() {
        super.onStart()
        val app = FoliaApp.get()
        app.lib.setAppForeground(true)
        app.updater.onForeground()
        if (firstStart) {
            firstStart = false
            app.updater.cleanOldDownloads()
            noteLastCrash(this)
        }
    }

    override fun onStop() {
        super.onStop()
        val app = FoliaApp.get()
        // The app may be killed any time it's in the background: what's
        // pending is saved, after the screens have saved theirs (the reader's place).
        app.scope.launch { withContext(Dispatchers.IO) { app.lib.setAppForeground(false) } }
    }
}
