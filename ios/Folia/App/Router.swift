import FoliaCore
import Foundation
import Observation

// The app's screens: the library at the bottom of a navigation stack, book
// details and highlights & notes pushed over it, and the reader over all of
// it (full screen: horizontal swipes on the page turn pages, a swipe in from
// the left edge closes it).

enum Route: Hashable {
    case book(String)
    case notes
}

/// The reader for a book; `b`/`o`: open at that place instead of where reading left off (from a highlight).
struct ReaderRoute: Identifiable, Hashable {
    let id = UUID()
    let bookId: String
    var b: Int?
    var o: Int?
}

@MainActor @Observable final class Router {
    static let shared = Router()

    /// How long after one opening another is taken for the same tap again: a quick double tap would otherwise open two.
    private static let REPEAT: TimeInterval = 0.6

    var path: [Route] = []
    var reader: ReaderRoute?
    @ObservationIgnored private var last = Date.distantPast

    private func tooSoon() -> Bool {
        let now = Date()
        if now.timeIntervalSince(last) < Self.REPEAT { return true }
        last = now
        return false
    }

    func pushOnce(_ r: Route) {
        if tooSoon() { return }
        path.append(r)
    }

    /// Open a book in the reader. A book being read is replaced rather than covered.
    func openReader(_ id: String, b: Int? = nil, o: Int? = nil, once: Bool = true) {
        if once && tooSoon() { return }
        reader = ReaderRoute(bookId: id, b: b, o: o)
    }

    func closeReader() { reader = nil }

    /// Close every screen showing this book (it was removed).
    func dropBook(_ id: String) {
        path.removeAll { $0 == .book(id) }
        if reader?.bookId == id { reader = nil }
    }

    /// The crash log's name for the screen on top, like the React Native app's routes.
    var screenPath: String {
        if let r = reader { return "/reader/\(r.bookId)" }
        switch path.last {
        case .book(let id)?: return "/book/\(id)"
        case .notes?: return "/notes"
        case nil: return "/"
        }
    }
}

/// "Open in" / "Open with": a book file handed over by another app (Files, Mail, Safari, Telegram...)
/// arrives as a file URL to a copy in Documents/Inbox. The book is added (or found already on the
/// shelf) and opened in the reader.
enum OpenWith {
    private static var inFlight = Set<URL>()

    static func open(_ url: URL) {
        guard url.isFileURL, !inFlight.contains(url) else { return }
        let model = AppModel.shared
        inFlight.insert(url)
        model.addingShared = inFlight.count
        Task {
            let scoped = url.startAccessingSecurityScopedResource()
            let res = await model.library.importSharedFile(url)
            if scoped { url.stopAccessingSecurityScopedResource() }
            dropInboxCopy(url)
            inFlight.remove(url)
            model.addingShared = inFlight.count
            switch res {
            // A book that failed to prepare before opens too: the reader explains and offers to try again.
            case .book(let b, _): Router.shared.openReader(b.id, once: false)
            case .unsupported:
                Alerts.alert("This file isn’t a book the app can open", "Books can be EPUB, FB2, MOBI, AZW3 or TXT files.")
            case .failed(.space):
                Alerts.alert("Not enough free space", "There isn’t enough free space on this phone for this book. Free some up, then open it again.")
            case .failed(.other):
                Alerts.alert(
                    "Couldn’t add this book",
                    "Something went wrong while adding it. Try opening it again; if it keeps happening, Library → View → Crash log says what went wrong.")
            case .failed(.unreadable):
                Alerts.alert(
                    "Couldn’t open this file",
                    "The app it came from didn’t let this app read it. Save it to the phone (Files) and open it from there.")
            }
        }
    }

    /// iOS hands over a copy in Documents/Inbox that nothing else removes (and Documents goes into
    /// the phone's backups). The book has its own copy once added; refused files aren't kept either.
    private static func dropInboxCopy(_ url: URL) {
        guard url.deletingLastPathComponent().lastPathComponent == "Inbox",
            url.deletingLastPathComponent().deletingLastPathComponent().lastPathComponent == "Documents"
        else { return }
        try? FileManager.default.removeItem(at: url)
    }
}

/// The crash log as people see it: a note after the app was closed by an error, and the log itself.
enum CrashDialogs {
    private static func share() {
        let m = AppModel.shared
        try? Alerts.shareFile("folia-crash-log.txt", m.crashLog.report(system: m.systemText))
    }

    /// After a restart: say once that the app was closed by an error.
    static func noteLastCrash() {
        guard let c = AppModel.shared.crashLog.takeUnseenFatal() else { return }
        Alerts.alert(
            "The app closed because of an error", "\(c.message)\n\nIt’s kept in the crash log (View menu in the library).",
            [AlertButton("Share report") { share() }, AlertButton("OK", .cancel)])
    }

    static func showLog() {
        let crashes = AppModel.shared.crashes
        guard let latest = crashes.last else { return }
        let when = Date(timeIntervalSince1970: latest.at / 1000).formatted(date: .abbreviated, time: .shortened)
        Alerts.alert(
            "Crash log", "\(crashes.count == 1 ? "1 error" : "\(crashes.count) errors") recorded. Latest, \(when):\n\n\(latest.message)",
            [
                AlertButton("Clear", .destructive) { AppModel.shared.crashLog.clear() },
                AlertButton("Share") { share() },
                AlertButton("Close", .cancel),
            ])
    }
}
