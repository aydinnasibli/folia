// The reader screen: the book's page (WebReader) and what's drawn over it, the
// menu, sheets, panels and chips. What it keeps track of outside Compose is in
// ReaderSession: the book, the place read, auto reading, the Display panel's
// draft and the highlight tool.
package com.aydinnasibli.folia.reader

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.engine.Position
import com.aydinnasibli.folia.core.engine.blockText
import com.aydinnasibli.folia.core.engine.jsTrim
import com.aydinnasibli.folia.core.library.BookStatus
import com.aydinnasibli.folia.core.library.ReadMode
import com.aydinnasibli.folia.core.library.ReaderSettings
import com.aydinnasibli.folia.core.library.highlightColor
import com.aydinnasibli.folia.core.library.readerTheme
import com.aydinnasibli.folia.core.library.snippetAt
import com.aydinnasibli.folia.core.reader.AutoReader
import com.aydinnasibli.folia.core.reader.BackLayer
import com.aydinnasibli.folia.core.reader.Layers
import com.aydinnasibli.folia.core.reader.Mark
import com.aydinnasibli.folia.core.reader.TextSel
import com.aydinnasibli.folia.core.reader.autoWpm
import com.aydinnasibli.folia.core.reader.backLayer
import com.aydinnasibli.folia.core.reader.bookContinues
import com.aydinnasibli.folia.core.reader.bookTextOf
import com.aydinnasibli.folia.core.reader.hasNote
import com.aydinnasibli.folia.core.reader.ownLanguage
import com.aydinnasibli.folia.core.reader.pageSizesFile
import com.aydinnasibli.folia.core.reader.readerInfo
import com.aydinnasibli.folia.core.reader.selectionTexts
import com.aydinnasibli.folia.core.reader.shareText
import com.aydinnasibli.folia.core.reader.stepWpm
import com.aydinnasibli.folia.core.reader.web.FOOTER
import com.aydinnasibli.folia.core.reader.web.PageCaret
import com.aydinnasibli.folia.core.reader.web.PageInfo
import com.aydinnasibli.folia.core.reader.web.PageSelection
import com.aydinnasibli.folia.core.reader.web.toolBar
import com.aydinnasibli.folia.nav.Nav
import com.aydinnasibli.folia.nav.Route
import com.aydinnasibli.folia.platform.Clipboard
import com.aydinnasibli.folia.platform.Haptics
import com.aydinnasibli.folia.platform.Share
import com.aydinnasibli.folia.reader.sheets.DisplayPanel
import com.aydinnasibli.folia.reader.sheets.GoToPage
import com.aydinnasibli.folia.reader.sheets.GoToSheet
import com.aydinnasibli.folia.reader.sheets.LivePreview
import com.aydinnasibli.folia.reader.sheets.LookupSheet
import com.aydinnasibli.folia.reader.sheets.NavigatorSheet
import com.aydinnasibli.folia.reader.sheets.NoteSheet
import com.aydinnasibli.folia.reader.sheets.SearchSheet
import com.aydinnasibli.folia.ui.Dialogs
import com.aydinnasibli.folia.ui.ErrorAction
import com.aydinnasibli.folia.ui.ErrorScreen
import com.aydinnasibli.folia.ui.PromptOptions
import com.aydinnasibli.folia.ui.Tap
import com.aydinnasibli.folia.ui.hexColor
import com.aydinnasibli.folia.ui.rememberStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import kotlin.math.roundToInt

private enum class SheetKind { NAV, SEARCH, DISPLAY, GOTO }

private fun before(a: Position, b: Position) = a.b < b.b || (a.b == b.b && a.o <= b.o)

private fun strictlyBefore(a: Position, b: Position) = a.b < b.b || (a.b == b.b && a.o < b.o)

/** The build of the page (page.html), which a layout's page sizes are kept for. Read once. */
@Volatile private var pageHashCache: String? = null

private fun pageHash(context: Context): String = pageHashCache ?: run {
    val bytes = context.assets.open("reader/page.html").use { it.readBytes() }
    val d = MessageDigest.getInstance("SHA-256").digest(bytes)
    d.take(8).joinToString("") { "%02x".format(it) }.also { pageHashCache = it }
}

@Composable
fun ReaderScreen(route: Route.Reader) {
    val lib = FoliaApp.get().lib
    val entry = remember(route.id) { lib.getBook(route.id) }
    val settings = rememberStore(lib.settings) { lib.settings.get() }
    RotationLock(settings.rotation)
    if (entry == null) {
        ErrorScreen("Book not found", actions = listOf(ErrorAction("Back to library", primary = true) { Nav.back() }))
        return
    }
    val session = remember(route) { ReaderSession(route.id, lib, entry, route.b, route.o) }
    DisposableEffect(session) { onDispose { session.close() } }
    Reader(session, settings)
}

@Composable
private fun Reader(session: ReaderSession, settings: ReaderSettings) {
    val lib = FoliaApp.get().lib
    val id = session.id
    val book = session.book
    val place = session.place
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val theme = readerTheme(settings, isSystemInDarkTheme())
    // Read so that any change in the core's state draws this again.
    session.tick

    // ---- the book, kept in step while it's still converting ----
    val status = rememberStore(lib.library, id) { lib.getBook(id)?.status }
    val live = rememberStore(lib.library.liveStore, id) { lib.library.live(id) }
    if (status == BookStatus.READY) session.takeManifest()
    LaunchedEffect(live) { if (live != null) session.liveChanged() }
    LaunchedEffect(status) { session.statusChanged(status) }
    val version = session.version

    // The book's language: set by hand in Book details, or the book's own. A
    // book converted before languages were worked out has neither: it's told
    // from the text before anything is drawn (hyphenation depends on it).
    val ownLang = ownLanguage(lib.getBook(id)?.lang, book.manifest?.lang)
    var guessed by remember { mutableStateOf<String?>(null) }
    var guessedYet by remember { mutableStateOf(false) }
    val needGuess = ownLang == null && !guessedYet
    val canGuess = book.chunkCount > 0
    LaunchedEffect(needGuess, canGuess) {
        if (!needGuess || !canGuess) return@LaunchedEffect
        guessed = withContext(Dispatchers.IO) { runCatching { book.guessLanguage(session.startPos) }.getOrNull() }
        guessedYet = true
    }
    val lang = ownLang ?: guessed
    val hash by produceState<String?>(pageHashCache) {
        if (value == null) value = withContext(Dispatchers.IO) { pageHash(context) }
    }

    // ---- what's shown over the page ----
    var chrome by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<SheetKind?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var highlighting by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf<TextSel?>(null) }
    var selEnds by remember { mutableStateOf<Pair<PageCaret, PageCaret>?>(null) }
    var lookup by remember { mutableStateOf<LookupRequest?>(null) }
    val tickedFor = remember { arrayOf("") }
    session.onJump = {
        sheet = null
        chrome = false
    }
    session.feedback = { Haptics.light(view) }

    // A jump (contents, search, a note...) leaves the selection behind.
    LaunchedEffect(place.jump.key) { sel = null }
    LaunchedEffect(sel) {
        if (sel != null) return@LaunchedEffect
        selEnds = null
        tickedFor[0] = ""
    }

    val ann = rememberStore(lib.annotations, id) { lib.annotations.get(id) }
    val tool = session.tool
    tool.color = settings.highlightColor

    // Highlights and the current search hit, as drawable marks per block.
    val searchMark = place.searchMark
    val marks = remember(ann, searchMark, theme.dark, theme.accent) {
        val m = HashMap<Int, List<Mark>>()
        for ((b, list) in lib.annotations.highlightsByBlock(id)) m[b] = list.map { Mark(it.s, it.e, highlightColor(it.color, theme.dark)) }
        if (searchMark != null) m[searchMark.b] = (m[searchMark.b] ?: emptyList()) + Mark(searchMark.s, searchMark.e, theme.accent + "55")
        m as Map<Int, List<Mark>>
    }
    val stroke = tool.stroke
    val strokeMarks = remember(stroke, theme, settings.highlightColor) { tool.strokeMarks(theme) }

    // ---- the page ----
    val ctl = hash?.let { h ->
        remember(session, h) {
            PageController(book, lib.crashLog, h, pageSizesFile(session.bookDir), ::assetUrl)
        }
    }
    if (ctl != null) DisposableEffect(ctl) { onDispose { ctl.close() } }
    val pageInfo: PageInfo? = ctl?.pageInfo
    place.pageInfo = { ctl?.pageInfo }

    // ---- auto reading ----
    val auto = session.auto
    val running = auto.running
    place.autoRunning = { auto.running == true }
    val pos = place.pos
    val end = place.end
    val covered = chrome || sheet != null || note != null || sel != null || highlighting

    // Turning past the last page: the book is read; say so (instead of nothing happening).
    val pastEnd = {
        auto.stop()
        if (place.readingStory()) place.markFinished()
    }
    // A tap in the middle of the page pauses auto reading rather than opening the menu.
    val toggleChrome = {
        if (auto.running == true) auto.pause() else chrome = !chrome
    }
    // The screen stays on while reading, counted from the last page turn or tap.
    ScreenAwake(settings.screenAwake, listOf(pos, chrome, sheet, sel != null, note != null, highlighting), auto.active)
    // First time in page mode: the tap zones are shown.
    val showGuide = settings.mode == ReadMode.PAGE && !settings.seenTapZones && !highlighting && sheet == null

    val stopHighlighting = {
        highlighting = false
        tool.endMarking()
    }
    // Android back closes what's drawn over the page first, then leaves the book.
    val layer = backLayer(Layers(sel != null, sheet == SheetKind.DISPLAY, highlighting, chrome, running != null, showGuide))
    BackHandler(enabled = layer != null) {
        when (layer) {
            BackLayer.SELECTION -> sel = null
            BackLayer.DISPLAY -> {
                sheet = null
                chrome = false
            }
            BackLayer.HIGHLIGHT -> stopHighlighting()
            BackLayer.MENU -> chrome = false
            BackLayer.AUTO -> auto.stop()
            BackLayer.GUIDE -> lib.settings.set { it.copy(seenTapZones = true) }
            null -> {}
        }
    }

    // Bookmarks on the visible page. `end` is where the next page starts, so it isn't part of this page.
    val pageBookmarks = ann.bookmarks.filter { before(pos, Position(it.b, it.o)) && (end?.let { e -> strictlyBefore(Position(it.b, it.o), e) } ?: (it.b == pos.b)) }
    val toggleBookmark: () -> Unit = {
        Haptics.light(view)
        if (pageBookmarks.isNotEmpty()) {
            for (bm in pageBookmarks) lib.annotations.removeBookmark(id, bm.id)
        } else {
            val blk = book.block(pos.b)
            // The label the library also makes for a bookmark moved to a book converted again.
            lib.annotations.addBookmark(id, pos.b, pos.o, snippetAt(blk?.let(::blockText) ?: "", pos.o), book.chapterAt(pos.b)?.t)
        }
    }

    // The menu shows unless the display panel has taken its place; the system bars show with it.
    val menu = chrome && sheet != SheetKind.DISPLAY

    // Opened at a highlight: the place the chip goes back to may be in a chunk not in memory.
    val backChunk = place.backNeedsChunk
    LaunchedEffect(backChunk) {
        val c = backChunk ?: return@LaunchedEffect
        val ok = withContext(Dispatchers.IO) { runCatching { book.tryLoadChunk(c) }.isSuccess }
        if (ok) place.backChunkLoaded()
    }

    // The app went to the background or came back: the place is saved, and time away isn't reading.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, place) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> place.setActive(false)
                Lifecycle.Event.ON_START -> place.setActive(true)
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val bg = hexColor(theme.bg)
    val failed = session.failed
    // Converted data missing or damaged: offer to convert again from the original file.
    if (status == BookStatus.ERROR || failed != null || (status == BookStatus.READY && !book.complete)) {
        ErrorScreen(
            "This book couldn't be opened",
            failed ?: lib.getBook(id)?.error ?: "Its prepared data is missing or damaged.",
            listOf(
                ErrorAction("Try again", primary = true) {
                    lib.reprocessBook(id)
                    Nav.back()
                },
                ErrorAction("Back to library") { Nav.back() },
            ),
        )
        return
    }
    if (book.chunkCount == 0 || needGuess || ctl == null) {
        Column(Modifier.fillMaxSize().background(bg).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            CircularProgressIndicator(Modifier.size(28.dp), color = hexColor(theme.muted), strokeWidth = 2.5.dp)
            if (book.chunkCount == 0) {
                Text("Preparing book… ${((live?.progress ?: 0.0) * 100).roundToInt()}%", color = hexColor(theme.muted), modifier = Modifier.padding(top = 12.dp))
            }
            Tap({ Nav.back() }, Modifier.padding(top = 24.dp), label = "Back to library") {
                Text("Back to library", color = hexColor(theme.accent), fontSize = 16.sp)
            }
        }
        return
    }

    SystemBars(menu, theme.dark)
    val info = readerInfo(book, pos, pageInfo, place.back, lib.stats.charsPerMinute(id))
    /** Go to page `n` by its number, or to a fraction of the book. */
    val goToPlace = { f: Double, n: Int? ->
        scope.launch {
            val p = withContext(Dispatchers.IO) { book.positionAt(f) } ?: return@launch
            place.goTo(p, null, true, n)
        }
        Unit
    }
    // A link on the page: a note opens over the page; any other place in the book (a note's link back to its reference) is jumped to.
    val onLink = { target: String ->
        chrome = false
        val m = book.manifest
        val anchor = m?.anchors?.get(target)
        // To the page with the reference itself, where the converter says where in its paragraph it is.
        if (anchor != null && m.notes?.get(target) == null) place.goTo(Position(anchor, m.anchorOffsets?.get(target) ?: 0)) else note = target
    }
    val textOf = remember(book) { bookTextOf(book) }
    val continues = remember(book) { bookContinues(book) }
    val texts = sel?.let { selectionTexts(it, textOf, continues) }
    val title = lib.getBook(id)?.title ?: ""

    BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
        val now = liveArea(maxWidth, maxHeight)
        val (area, settled, steady) = rememberReadingArea(menu, now)
        val autoInputs = AutoReader.Inputs(book, settings, lib.stats.charsPerMinute(id), pos, end, covered, area.width.toDouble())
        SideEffect { auto.update(autoInputs) }

        ctl.events = PageEvents(
            onPosition = { p, e, turned, toLast ->
                // Scroll mode: the text scrolled under the selection, so its menu no longer points at it.
                if (turned && settings.mode == ReadMode.SCROLL) selEnds = null
                place.onPosition(p, e, turned, toLast)
            },
            onTap = toggleChrome,
            onLink = onLink,
            onLayoutReady = { session.draft.onLayoutReady() },
            onEnd = pastEnd,
            onAutoInterrupt = { auto.pause() },
            onAutoEnd = { auto.stop() },
            onReachEnd = { place.onScrolledToEnd() },
            onMarkTap = { p -> if (p != null) tool.markTap(p) },
            onMarkDrag = { a, z, done -> tool.markDrag(a, z, done) },
            onSelection = { s: PageSelection? ->
                val range = s?.let { "${it.a.b}:${it.a.o}-${it.z.b}:${it.z.o}" } ?: ""
                if (s != null && range != tickedFor[0]) Haptics.select(view)
                tickedFor[0] = range
                chrome = false
                sel = s?.let { TextSel(it.a, it.z) }
                selEnds = s?.let { it.start to it.end }
            },
        )
        val props = PageProps(
            settings = settings,
            theme = theme,
            lang = lang,
            area = area,
            settled = settled,
            steady = steady,
            start = place.latest,
            startKey = place.jump.key,
            startPage = place.jump.page,
            version = version,
            marks = marks,
            stroke = strokeMarks,
            turn = session.turn,
            autoScroll = auto.scrollSpeed,
            marking = highlighting,
            selected = sel != null,
        )
        SideEffect { ctl.update(props) }

        WebReader(ctl, props, book, session.bookDir, title, pageBookmarks.isNotEmpty(), info.footerRight)

        if (place.endChip && !chrome && !highlighting && sel == null && sheet == null) {
            BackChip("Finished · Back to library", theme, { Nav.back() }, { place.hideEndChip() }, icon = "checkmark-done")
        } else {
            val back = place.back
            if (back != null && !chrome && !highlighting && sel == null && sheet == null && running == null) {
                BackChip(info.backLabel, theme, {
                    place.setBack(null)
                    place.goTo(back.pos, null, false)
                }, { place.setBack(null) })
            }
        }
        session.draft.draft?.let { LivePreview(book, lang, area, it, theme, pos) }
        Chrome(
            visible = menu,
            theme = theme,
            title = title,
            chapter = book.chapterAt(pos.b)?.t,
            chapterAt = info.dragChapter,
            fraction = info.fraction,
            info = info.chromeInfo,
            infoAt = info.dragInfo,
            pageLabel = info.pageLabel,
            bookmarked = pageBookmarks.isNotEmpty(),
            autoLabel = if (settings.mode == ReadMode.PAGE) "Auto page turn" else "Auto-scroll",
            a = ChromeActions(
                onBack = { Nav.back() },
                onAuto = {
                    chrome = false
                    auto.start()
                },
                onSearch = { sheet = SheetKind.SEARCH },
                onBookmark = toggleBookmark,
                onContents = { sheet = SheetKind.NAV },
                onDisplay = { sheet = SheetKind.DISPLAY },
                onHighlight = {
                    chrome = false
                    highlighting = true
                },
                // With page numbers the slider goes to the page its label says.
                onSeek = { f -> goToPlace(f, info.sliderPage?.invoke(f)) },
                onGoTo = { sheet = SheetKind.GOTO },
                onPrevChapter = info.prevChapter?.let { b -> { place.goTo(Position(b, 0)) } },
                onNextChapter = info.nextChapter?.let { b -> { place.goTo(Position(b, 0)) } },
            ),
        )
        if (showGuide) TapZones(theme, settings.tapForward) { lib.settings.set { it.copy(seenTapZones = true) } }
        if (running != null && !chrome && !highlighting && sel == null) {
            val wpm = autoWpm(settings, lib.stats.charsPerMinute(id))
            AutoBar(
                theme = theme,
                bottom = area.bottom + (if (settings.mode == ReadMode.PAGE) FOOTER else SCROLL_BADGE).toFloat() + 6,
                wpm = wpm,
                running = running,
                pageTimer = auto.pageTimer,
                onSlower = { lib.settings.set { it.copy(autoWpm = stepWpm(wpm, -1).toDouble()) } },
                onFaster = { lib.settings.set { it.copy(autoWpm = stepWpm(wpm, 1).toDouble()) } },
                onToggle = { if (running) auto.pause() else auto.start() },
                onStop = { auto.stop() },
            )
        }
        if (highlighting) {
            val bar = toolBar(area.top.toDouble(), settings.mode)
            val made = tool.made
            HighlightBar(
                theme = theme,
                height = bar.height.toFloat(),
                row = bar.row.toFloat(),
                reach = bar.reach.toFloat(),
                left = area.left,
                right = area.right,
                color = settings.highlightColor,
                made = made.isNotEmpty(),
                hasNote = made.firstOrNull()?.let(::hasNote) == true,
                onColor = { c -> lib.settings.set { it.copy(highlightColor = c) } },
                onNote = {
                    made.firstOrNull()?.let { h ->
                        val had = !h.note.isNullOrEmpty()
                        Dialogs.showPrompt(
                            if (had) "Edit note" else "Add note",
                            // Emptying an existing note removes it.
                            PromptOptions(initial = h.note ?: "", placeholder = "Your note", multiline = true, allowEmpty = had) { n ->
                                lib.annotations.updateHighlight(id, h.id, note = n)
                            },
                        )
                    }
                },
                onCopy = {
                    if (made.isNotEmpty()) {
                        Clipboard.copy(context, tool.madeText())
                        Haptics.light(view)
                    }
                },
                onRemove = { tool.removeMade() },
                onDone = stopHighlighting,
            )
        }
        val ends = selEnds
        if (sel != null && ends != null && !highlighting && texts != null) {
            SelectionMenu(
                start = ends.first,
                end = ends.second,
                width = area.width,
                height = area.height,
                canLookUp = texts.oneWord,
                onCopy = {
                    Clipboard.copy(context, texts.exact)
                    Haptics.light(view)
                    sel = null
                },
                onLookUp = {
                    lookup = LookupRequest(LookupKind.DEFINE, jsTrim(texts.words))
                    sel = null
                },
                onTranslate = {
                    lookup = LookupRequest(LookupKind.TRANSLATE, jsTrim(texts.words))
                    sel = null
                },
                onShare = {
                    Share.text(context, shareText(texts.exact, title))
                    sel = null
                },
            )
        }
        NavigatorSheet(sheet == SheetKind.NAV, { sheet = null }, theme, book, pos.b) { p, mark -> place.goTo(p, mark) }
        SearchSheet(sheet == SheetKind.SEARCH, { sheet = null }, theme, book) { p, mark -> place.goTo(p, mark) }
        GoToSheet(
            visible = sheet == SheetKind.GOTO,
            theme = theme,
            page = pageInfo?.let { GoToPage(it.page, it.total, it.approx, it.numbers.ready) },
            preparing = if (book.complete) null else (book.progress * 100).roundToInt(),
            fraction = info.fraction,
            onClose = { sheet = null },
            onGo = { f, page -> goToPlace(f, page) },
        )
        DisplayPanel(
            visible = sheet == SheetKind.DISPLAY,
            onClose = {
                sheet = null
                chrome = false
            },
            settings = settings,
            theme = theme,
            onSlide = { patch, done -> session.draft.onSlide(settings, patch, done) },
        )
        NoteSheet(book, lang, note, settings, theme, { note = null }) { p ->
            note = null
            place.goTo(p)
        }
        LookupSheet(lookup, lang, theme) { lookup = it }
    }
}
