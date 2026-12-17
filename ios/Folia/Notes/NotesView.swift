import FoliaCore
import SwiftUI

// Every highlight and note across the library: search, open at the spot,
// copy, share, delete, and export as a Markdown file.

private struct Section_: Identifiable {
    let book: BookEntry
    let data: [Highlight]
    var id: String { book.id }
}

private func exportBooks(_ sections: [Section_]) -> [ExportBook] {
    sections.map { s in
        ExportBook(
            title: s.book.title, author: s.book.author,
            highlights: s.data.map { ExportBook.Item(text: $0.text, note: $0.note, chapter: $0.chapter, color: $0.color.rawValue) })
    }
}

func confirmDeleteHighlight(withNote: Bool, onDelete: @escaping () -> Void) {
    Alerts.alert(
        withNote ? "Delete highlight and its note?" : "Delete highlight?", nil,
        [AlertButton("Cancel", .cancel), AlertButton("Delete", .destructive, onDelete)])
}

private func export(_ name: String, _ sections: [Section_]) {
    do { try Alerts.shareFile(name, notesMarkdown(exportBooks(sections))) } catch {
        Alerts.alert("Couldn’t export", "Try again in a moment. If the phone is nearly full, free some space first.")
    }
}

struct NotesView: View {
    @Environment(\.colorScheme) private var scheme
    private let model = AppModel.shared
    @State private var query = ""
    @State private var notesOnly = false

    var body: some View {
        let c = AppColors.of(scheme)
        let all: [Section_] = model.books.sorted { $0.openedAt > $1.openedAt }
            .map { Section_(book: $0, data: model.annotations($0.id).highlights) }
            .filter { !$0.data.isEmpty }
        // Case, accents and the Turkish I/ı/İ/i don't matter: "istanbul" finds "İstanbul".
        let q = foldQuery(query)
        let sections = all.map { s in
            let title = fold(s.book.title)
            return Section_(
                book: s.book,
                data: s.data.filter { h in
                    (!notesOnly || LibraryActions.hasNote(h)) && (q.isEmpty || title.contains(q) || fold("\(h.text)\n\(h.note ?? "")\n\(h.chapter ?? "")").contains(q))
                })
        }
        .filter { !$0.data.isEmpty }
        let count = all.reduce(0) { $0 + $1.data.count }

        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                if count > 0 {
                    HStack(spacing: 8) {
                        HStack(spacing: 6) {
                            Image(systemName: "magnifyingglass").font(.system(size: 14)).foregroundStyle(c.secondary)
                            TextField("Search highlights and notes", text: $query).font(.system(size: 15)).foregroundStyle(c.text)
                                .submitLabel(.search).autocorrectionDisabled()
                            if !query.isEmpty {
                                Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(c.secondary) }
                                    .accessibilityLabel("Clear")
                            }
                        }
                        .padding(.horizontal, 10).padding(.vertical, 10)
                        .background(c.chip, in: RoundedRectangle(cornerRadius: 10))
                        Button {
                            Haptics.select()
                            notesOnly.toggle()
                        } label: {
                            Text("With notes").font(.system(size: 13, weight: .semibold)).foregroundStyle(notesOnly ? c.accentText : c.text)
                                .padding(.horizontal, 12).padding(.vertical, 8)
                                .background(notesOnly ? c.accent : c.chip, in: Capsule())
                                .frame(minHeight: 44)
                        }
                        .accessibilityAddTraits(notesOnly ? .isSelected : [])
                    }
                    .padding(.horizontal, 16).padding(.top, 8).padding(.bottom, 4)
                }
                if sections.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: count > 0 ? "magnifyingglass" : "highlighter").font(.system(size: 44)).foregroundStyle(c.secondary)
                        Text(count > 0 ? "Nothing matches" : "No highlights yet").font(.system(size: 18, weight: .bold)).foregroundStyle(c.text)
                        Text(
                            count > 0
                                ? "Try other words, or show highlights without notes too."
                                : "While reading, use Highlight in the menu and tap or drag over text."
                        )
                        .foregroundStyle(c.secondary).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(40).padding(.top, 60)
                }
                ForEach(sections) { s in
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(s.book.title).font(.system(size: 17, weight: .bold)).foregroundStyle(c.text).lineLimit(1)
                            Text(plural(s.data.count, "highlight", "highlights")).font(.system(size: 13)).foregroundStyle(c.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        Button { export(exportFileName(s.book.title), [s]) } label: {
                            Image(systemName: "square.and.arrow.up").font(.system(size: 18)).foregroundStyle(c.secondary).frame(width: 44, height: 44)
                        }
                        .accessibilityLabel("Export \(s.book.title)")
                    }
                    .padding(.horizontal, 20).padding(.top, 20).padding(.bottom, 8)
                    ForEach(s.data, id: \.id) { h in HighlightRow(h: h, book: s.book, c: c) }
                }
            }
            .padding(.bottom, 40)
            .readableColumn()
        }
        .scrollDismissesKeyboard(.immediately)
        .background(c.bg)
        .navigationTitle("Highlights & notes")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            if count > 0 {
                Button { export("Highlights.md", sections) } label: { Image(systemName: "square.and.arrow.up") }
                    .accessibilityLabel("Export highlights")
            }
        }
    }
}

private struct HighlightRow: View {
    let h: Highlight
    let book: BookEntry
    let c: AppColors

    private func open() { Router.shared.openReader(book.id, b: h.b, o: h.s) }

    var body: some View {
        let day = h.createdAt > 0 ? Date(timeIntervalSince1970: h.createdAt / 1000).formatted(date: .numeric, time: .omitted) : nil
        let where_ = [h.chapter?.isEmpty == false ? h.chapter : nil, day].compactMap { $0 }
        Button(action: open) {
            HStack(alignment: .top, spacing: 12) {
                RoundedRectangle(cornerRadius: 2).fill(highlightSwiftColor(h.color, dark: c.dark)).frame(width: 4)
                VStack(alignment: .leading, spacing: 0) {
                    Text(h.text).font(.system(size: 15)).lineSpacing(4).foregroundStyle(c.text).lineLimit(4).multilineTextAlignment(.leading)
                    if let note = h.note, !note.isEmpty {
                        HStack(alignment: .top, spacing: 0) {
                            Rectangle().fill(c.border).frame(width: 2)
                            (Text(Image(systemName: "square.and.pencil")).foregroundColor(c.secondary) + Text(" \(note)"))
                                .font(.system(size: 14).italic()).lineSpacing(4).foregroundStyle(c.text).multilineTextAlignment(.leading)
                                .padding(.leading, 8)
                        }
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 8)
                    }
                    Text(where_.joined(separator: " · ")).font(.system(size: 12)).foregroundStyle(c.secondary).lineLimit(1).padding(.top, 6)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .fixedSize(horizontal: false, vertical: true)
            .padding(12)
            .background(c.card, in: RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(CardPress())
        .contextMenu {
            Button(action: open) { Label("Open in book", systemImage: "book") }
            Button { Clipboard.copy(h.note.map { "\(h.text)\n\n\($0)" } ?? h.text) } label: { Label("Copy", systemImage: "doc.on.doc") }
            Button { Alerts.share(["“\(h.text)”\n— \(book.title)\(h.note.map { "\n\n\($0)" } ?? "")"]) } label: {
                Label("Share", systemImage: "square.and.arrow.up")
            }
            Button(role: .destructive) {
                confirmDeleteHighlight(withNote: LibraryActions.hasNote(h)) { AppModel.shared.library.annotations.removeHighlight(book.id, h.id) }
            } label: {
                Label("Delete highlight", systemImage: "trash")
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(([h.text, h.note.map { "note: \($0)" } ?? ""] + where_).filter { !$0.isEmpty }.joined(separator: ", "))
        .accessibilityAddTraits(.isButton)
        .padding(.horizontal, 16).padding(.bottom, 8)
    }
}
