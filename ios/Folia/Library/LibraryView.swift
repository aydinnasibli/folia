import FoliaCore
import SwiftUI
import UniformTypeIdentifiers

// The library: the books (grid or list), filters and collections, search,
// "Continue reading", adding books from Files, and the View menu (layout,
// sort, backup and restore, the crash log).

private enum Picking { case books, backup }

struct LibraryView: View {
    @Environment(\.colorScheme) private var scheme
    private let model = AppModel.shared
    @State private var query = ""
    @State private var filter: Filter = .all
    @State private var statsOpen = false
    @State private var importing = false
    @State private var picking: Picking?

    var body: some View {
        let c = AppColors.of(scheme)
        let books = model.books
        let shelves = model.shelves
        let q = foldQuery(query)
        let visible = sortBooks(books.filter { matches($0, filter) && (q.isEmpty || fold("\($0.title)\n\($0.author)").contains(q)) }, shelves.sort)
        // "Continue reading": the last book opened that isn't finished.
        let current =
            filter == .all && q.isEmpty
            ? sortBooks(books, .recent).first { ($0.percent ?? 0) > 0 && !isFinished($0) && $0.status != .error } : nil

        GeometryReader { geo in
            let width = geo.size.width
            let columns = gridColumns(width)
            let cellWidth = ((width - GAP * CGFloat(columns + 1)) / CGFloat(columns)).rounded(.down)
            // The "Continue reading" card spans whole columns of the grid, at most the shared column's width.
            let span = min(columns, max(1, Int(((COLUMN_WIDTH + GAP) / (cellWidth + GAP)).rounded(.down))))
            let topWidth = cellWidth * CGFloat(span) + GAP * CGFloat(span - 1)
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    LibraryHeader(
                        c: c, topWidth: topWidth, filter: $filter, collections: shelves.collections, current: current,
                        section: current != nil && !visible.isEmpty)
                    if visible.isEmpty {
                        EmptyLibrary(c: c, hasBooks: !books.isEmpty, onAdd: add)
                    } else if shelves.view == .grid {
                        LazyVGrid(columns: Array(repeating: GridItem(.fixed(cellWidth), spacing: GAP, alignment: .top), count: columns), spacing: GAP) {
                            ForEach(visible) { b in GridCell(book: b, width: cellWidth, c: c) }
                        }
                        .padding(.horizontal, GAP)
                        .padding(.top, 10)
                    } else {
                        ForEach(Array(visible.enumerated()), id: \.element.id) { i, b in
                            ListRow(book: b, c: c)
                            if i < visible.count - 1 {
                                Rectangle().fill(c.border).frame(height: hairline).padding(.leading, GAP + 64)
                            }
                        }
                    }
                }
                .padding(.bottom, 40)
            }
            .scrollDismissesKeyboard(.immediately)
        }
        .background(c.bg)
        .navigationTitle("Library")
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .automatic), prompt: "Search title or author")
        .toolbar { toolbar(c) }
        .sheet(isPresented: $statsOpen) { StatsSheet() }
        .fileImporter(
            isPresented: Binding(get: { picking != nil }, set: { if !$0 { picking = nil } }),
            allowedContentTypes: picking == .backup ? [.json, .item] : [.item],
            allowsMultipleSelection: picking == .books
        ) { result in
            let mode = picking
            picking = nil
            guard case .success(let urls) = result, !urls.isEmpty else {
                importing = false
                return
            }
            Task {
                if mode == .backup {
                    await LibraryActions.restore(from: urls[0])
                } else {
                    await LibraryActions.importBooks(urls)
                    importing = false
                }
            }
        }
        .onChange(of: shelves.collections) { _, cols in
            // A collection deleted elsewhere (a restored backup) leaves its filter.
            if case .collection(let id) = filter, !cols.contains(where: { $0.id == id }) { filter = .all }
        }
    }

    private func add() {
        if importing { return }
        importing = true
        picking = .books
    }

    @ToolbarContentBuilder
    private func toolbar(_ c: AppColors) -> some ToolbarContent {
        ToolbarItemGroup(placement: .topBarTrailing) {
            Button { Router.shared.pushOnce(.notes) } label: { Image(systemName: "highlighter") }
                .accessibilityLabel("Highlights and notes")
            Button { statsOpen = true } label: { Image(systemName: "chart.bar") }
                .accessibilityLabel("Reading stats")
            ViewMenu(onRestore: { picking = .backup })
            if importing {
                ProgressView()
            } else {
                Button(action: add) { Image(systemName: "plus").fontWeight(.semibold) }
                    .accessibilityLabel("Add books")
            }
        }
    }
}

/// The View button's menu.
private struct ViewMenu: View {
    let onRestore: () -> Void
    private let model = AppModel.shared

    var body: some View {
        let shelves = model.shelves
        Menu {
            Picker("Layout", selection: Binding(get: { shelves.view }, set: { model.collections.setView($0) })) {
                Label("Grid", systemImage: "square.grid.2x2").tag(ViewMode.grid)
                Label("List", systemImage: "list.bullet").tag(ViewMode.list)
            }
            Picker("Sort", selection: Binding(get: { shelves.sort }, set: { model.collections.setSort($0) })) {
                ForEach(SortKey.allCases, id: \.self) { k in Text("Sort by \(k.label.lowercased())").tag(k) }
            }
            Section {
                Button { Task { await LibraryActions.backUp() } } label: {
                    Label("Back up highlights & notes", systemImage: "square.and.arrow.up")
                }
                Button(action: onRestore) { Label("Restore a backup…", systemImage: "arrow.uturn.backward") }
                if !model.crashes.isEmpty {
                    Button { CrashDialogs.showLog() } label: { Label("Crash log (\(model.crashes.count))", systemImage: "ladybug") }
                }
            }
        } label: {
            Image(systemName: "slider.horizontal.3")
        }
        .accessibilityLabel("View options")
    }
}

private struct EmptyLibrary: View {
    let c: AppColors
    let hasBooks: Bool
    let onAdd: () -> Void

    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: hasBooks ? "magnifyingglass" : "books.vertical").font(.system(size: 50)).foregroundStyle(c.secondary)
                .padding(.bottom, 6)
            Text(hasBooks ? "Nothing here" : "Your library is empty").font(.system(size: 20, weight: .bold)).foregroundStyle(c.text)
            Text(hasBooks ? "No books match this filter or search." : "Add EPUB, FB2, MOBI, AZW3 or TXT books from Files. Huge ones are fine.")
                .font(.system(size: 15)).foregroundStyle(c.secondary).multilineTextAlignment(.center)
            if !hasBooks {
                Button(action: onAdd) {
                    Text("Add books").font(.system(size: 16, weight: .semibold)).foregroundStyle(c.accentText)
                        .padding(.horizontal, 22).padding(.vertical, 12)
                        .background(c.accent, in: RoundedRectangle(cornerRadius: 12))
                }
                .padding(.top, 12)
            }
        }
        .frame(maxWidth: 420)
        .padding(40)
        .frame(maxWidth: .infinity, minHeight: 360)
    }
}
