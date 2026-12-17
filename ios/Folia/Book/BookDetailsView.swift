import FoliaCore
import SwiftUI

// A book's details: cover, title and author (editable), what the file is, its
// language (detected, or set by hand), and how the reading is going.

private let FORMAT_NAMES: [String: String] = ["epub": "EPUB", "fb2": "FB2", "txt": "Plain text", "mobi": "MOBI", "azw3": "AZW3 (Kindle)"]

/// Languages a book can be set to by hand, the ones read most first. A book's language decides how
/// its words are hyphenated, the dictionary Look Up uses and the language translations start from.
private let BOOK_LANGUAGES: [(String, String)] = [
    ("tr", "Turkish"), ("en", "English"), ("az", "Azerbaijani"), ("ru", "Russian"), ("de", "German"), ("fr", "French"), ("es", "Spanish"),
    ("it", "Italian"), ("pt", "Portuguese"), ("uk", "Ukrainian"),
]

/// Other languages a book may name or be found to be in.
private let OTHER_NAMES: [String: String] = [
    "pl": "Polish", "nl": "Dutch", "sv": "Swedish", "cs": "Czech", "sk": "Slovak", "el": "Greek", "be": "Belarusian", "bg": "Bulgarian",
    "kk": "Kazakh", "uz": "Uzbek", "ar": "Arabic", "fa": "Persian", "he": "Hebrew", "zh": "Chinese", "ja": "Japanese", "ko": "Korean",
]

private func bookLanguageName(_ code: String) -> String {
    BOOK_LANGUAGES.first { $0.0 == code }?.1 ?? OTHER_NAMES[code] ?? code.uppercased()
}

private func date(_ ms: Double) -> String { ms > 0 ? formatLongDate(ms) : "—" }

struct BookDetailsView: View {
    let id: String
    @Environment(\.colorScheme) private var scheme
    private let model = AppModel.shared
    @State private var manifest: Manifest?

    var body: some View {
        let c = AppColors.of(scheme)
        Group {
            if let book = model.book(id) {
                content(book, c)
            } else {
                Text("This book is no longer in the library.").foregroundStyle(c.secondary)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .background(c.bg)
        .navigationTitle(model.book(id) == nil ? "Book" : "Details")
        .navigationBarTitleDisplayMode(.inline)
        .task(id: model.book(id)?.status == .ready) {
            let ready = model.book(id)?.status == .ready
            manifest = ready ? model.library.store.loadManifest(id) : nil
        }
    }

    @ViewBuilder
    private func content(_ book: BookEntry, _ c: AppColors) -> some View {
        let ann = model.annotations(id)
        let timeMs = model.bookTimeMs(id)
        let percent = book.percent ?? 0
        let finished = isFinished(book)
        let leftMin = manifest.flatMap { m in finished ? nil : Double(m.totalChars) * (1 - percent) / model.library.stats.readingSpeed(id).cpm }
        let notes = ann.highlights.filter(LibraryActions.hasNote).count
        let collections = model.shelves.collections.filter { book.collections?.contains($0.id) == true }.map(\.name)
        // The language the app found (the book's own, or guessed from its text) and the one set by hand.
        let detected = manifest?.lang
        let language = book.lang.map(bookLanguageName) ?? detected.map { "\(bookLanguageName($0)) (automatic)" } ?? "Automatic"

        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .top, spacing: 16) {
                    CoverView(book: book, width: 110, radius: 8)
                    VStack(alignment: .leading, spacing: 0) {
                        Button {
                            Alerts.prompt("Title", initial: book.title, confirm: "Save") { model.library.renameBook(id, title: $0) }
                        } label: {
                            HStack(spacing: 6) {
                                Text(book.title).font(.system(size: 21, weight: .bold)).foregroundStyle(c.text).multilineTextAlignment(.leading)
                                Image(systemName: "pencil").font(.system(size: 14)).foregroundStyle(c.secondary)
                            }
                            .frame(minHeight: 44, alignment: .leading)
                        }
                        .accessibilityLabel("Edit title, \(book.title)")
                        Button {
                            Alerts.prompt("Author", initial: book.author, placeholder: "Author", confirm: "Save", allowEmpty: true) {
                                model.library.renameBook(id, author: $0)
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Text(book.author.isEmpty ? "Add author" : book.author).font(.system(size: 16))
                                    .foregroundStyle(book.author.isEmpty ? c.secondary : c.text).multilineTextAlignment(.leading)
                                Image(systemName: "pencil").font(.system(size: 12)).foregroundStyle(c.secondary)
                            }
                            .frame(minHeight: 44, alignment: .leading)
                        }
                        .accessibilityLabel("Edit author")
                        if book.titleEdited == true {
                            Button { model.library.restoreBookTitle(id) } label: {
                                Text("Use the book’s own title").font(.system(size: 13)).foregroundStyle(c.accent).frame(minHeight: 44)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }

                Button { Router.shared.openReader(id) } label: {
                    Text(percent > 0 && !finished ? "Continue reading · \(Int(jsRound(percent * 100)))%" : "Read")
                        .font(.system(size: 16, weight: .semibold)).foregroundStyle(c.accentText)
                        .frame(maxWidth: .infinity).padding(.vertical, 13)
                        .background(c.accent, in: RoundedRectangle(cornerRadius: 12))
                }
                .buttonStyle(CardPress())
                .padding(.top, 20)

                heading("READING", c)
                card(c) {
                    InfoRow(label: "Progress", value: finished ? "Finished" : "\(Int(jsRound(percent * 100)))%", c: c)
                    InfoRow(label: "Time spent reading", value: timeMs >= 30_000 ? formatMinutes(timeMs / 60_000) : "—", c: c)
                    if let leftMin { InfoRow(label: "Time left", value: formatMinutes(leftMin), c: c) }
                    InfoRow(label: "Highlights", value: "\(ann.highlights.count)", c: c)
                    InfoRow(label: "Notes", value: "\(notes)", c: c)
                    InfoRow(label: "Bookmarks", value: "\(ann.bookmarks.count)", c: c)
                    InfoRow(label: "Last opened", value: date(book.openedAt), c: c, last: true)
                }

                heading("FILE", c)
                card(c) {
                    InfoRow(label: "Format", value: FORMAT_NAMES[book.format?.rawValue ?? ""] ?? "—", c: c)
                    InfoRow(label: "Size", value: formatBytes(Int(book.size)), c: c)
                    InfoRow(label: "File name", value: book.fileName, c: c)
                    InfoRow(label: "Added", value: date(book.addedAt), c: c)
                    Menu {
                        Picker(
                            "Book language",
                            selection: Binding(get: { book.lang ?? "" }, set: { model.library.setBookLanguage(id, $0.isEmpty ? nil : $0) })
                        ) {
                            Text(detected.map { "Automatic (\(bookLanguageName($0)))" } ?? "Automatic").tag("")
                            ForEach(BOOK_LANGUAGES, id: \.0) { code, name in Text(name).tag(code) }
                        }
                    } label: {
                        HStack(spacing: 16) {
                            Text("Language").font(.system(size: 15)).foregroundStyle(c.secondary)
                            Spacer(minLength: 0)
                            Text(language).font(.system(size: 15)).foregroundStyle(c.text).lineLimit(1)
                            Image(systemName: "chevron.up.chevron.down").font(.system(size: 12)).foregroundStyle(c.secondary)
                        }
                        .padding(.vertical, 12)
                        .frame(minHeight: 44)
                    }
                    .accessibilityLabel("Book language, \(language)")
                    if !collections.isEmpty || book.status != .ready { Rectangle().fill(c.border).frame(height: hairline) }
                    if !collections.isEmpty { InfoRow(label: "Collections", value: collections.joined(separator: ", "), c: c, last: book.status == .ready) }
                    if book.status == .processing { InfoRow(label: "Status", value: "Still being prepared", c: c, last: true) }
                    if book.status == .error { InfoRow(label: "Status", value: "Could not be opened", c: c, last: true) }
                }

                Button { LibraryActions.confirmRemove(book) } label: {
                    Label("Remove from library", systemImage: "trash").font(.system(size: 16)).foregroundStyle(c.danger).padding(12)
                }
                .frame(maxWidth: .infinity)
                .padding(.top, 28)
            }
            .padding(.horizontal, 20)
            .padding(.top, 20)
            .padding(.bottom, 48)
            .readableColumn()
        }
    }

    private func heading(_ text: String, _ c: AppColors) -> some View {
        Text(text).font(.system(size: 12, weight: .semibold)).foregroundStyle(c.secondary)
            .padding(.leading, 4).padding(.top, 26).padding(.bottom, 8)
    }

    private func card<V: View>(_ c: AppColors, @ViewBuilder _ content: () -> V) -> some View {
        VStack(alignment: .leading, spacing: 0) { content() }
            .padding(.horizontal, 14)
            .background(c.card, in: RoundedRectangle(cornerRadius: 12))
    }
}

private struct InfoRow: View {
    let label: String
    let value: String
    let c: AppColors
    var last = false

    var body: some View {
        VStack(spacing: 0) {
            HStack(alignment: .top, spacing: 16) {
                Text(label).font(.system(size: 15)).foregroundStyle(c.secondary)
                Spacer(minLength: 0)
                Text(value).font(.system(size: 15)).foregroundStyle(c.text).lineLimit(2).multilineTextAlignment(.trailing)
            }
            .padding(.vertical, 12)
            if !last { Rectangle().fill(c.border).frame(height: hairline) }
        }
        .accessibilityElement(children: .combine)
    }
}
