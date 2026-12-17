import FoliaCore
import SwiftUI

// The library's books as the grid and the list draw them, the filter chips,
// "Adding book…" and the "Continue reading" card.

private func pct(_ b: BookEntry) -> Int { Int(jsRound((b.percent ?? 0) * 100)) }

/// How far it's been read, as the list says it.
private func readText(_ b: BookEntry) -> String {
    if isFinished(b) { return "Finished" }
    return (b.percent ?? 0) > 0 ? "\(pct(b))% read" : "New"
}

/// "Preparing 40%" while converting (live), or the failure.
@MainActor private func statusText(_ b: BookEntry) -> String? {
    switch b.status {
    case .processing: "Preparing \(Int(jsRound((AppModel.shared.live[b.id]?.progress ?? 0) * 100)))%"
    case .error: "Failed to open"
    case .ready: nil
    }
}

/// What VoiceOver says for a book: what the cell shows, once.
private func bookLabel(_ b: BookEntry, _ status: String?, _ more: [String] = []) -> String {
    ([b.title, b.author, status ?? readText(b)] + more).filter { !$0.isEmpty }.joined(separator: ", ")
}

/// A book's menu (long press).
struct BookMenu: View {
    let book: BookEntry
    private let model = AppModel.shared

    var body: some View {
        let finished = isFinished(book)
        Button { Router.shared.pushOnce(.book(book.id)) } label: { Label("Details", systemImage: "info.circle") }
        Menu {
            ForEach(model.shelves.collections) { col in
                let on = book.collections?.contains(col.id) == true
                Button { model.collections.toggleInCollection(book.id, col.id) } label: {
                    if on { Label(col.name, systemImage: "checkmark") } else { Text(col.name) }
                }
            }
            Button { LibraryActions.newCollection { id in model.collections.toggleInCollection(book.id, id) } } label: {
                Label("New collection…", systemImage: "plus")
            }
        } label: {
            Label("Add to collection", systemImage: "rectangle.stack")
        }
        Button { LibraryActions.setFinished(book, !finished) } label: {
            Label(finished ? "Mark as unread" : "Mark as finished", systemImage: finished ? "book" : "checkmark.circle")
        }
        Button(role: .destructive) {
            if let b = model.book(book.id) { LibraryActions.confirmRemove(b) }
        } label: {
            Label("Remove from library", systemImage: "trash")
        }
    }
}

struct ProgressLine: View {
    let value: Double
    let color: Color
    let track: Color
    var height: CGFloat = 3

    var body: some View {
        GeometryReader { g in
            ZStack(alignment: .leading) {
                track
                color.frame(width: g.size.width * CGFloat(min(1, max(0, jsRound(value * 100) / 100))))
            }
        }
        .frame(height: height)
        .clipShape(RoundedRectangle(cornerRadius: 2))
    }
}

struct GridCell: View {
    let book: BookEntry
    let width: CGFloat
    let c: AppColors

    var body: some View {
        let status = statusText(book)
        Button { LibraryActions.open(book) } label: {
            VStack(alignment: .leading, spacing: 0) {
                CoverView(book: book, width: width)
                    .overlay(alignment: .bottom) {
                        if let status {
                            let err = book.status == .error
                            Text(status).font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(err ? c.dangerText : .white)
                                .frame(maxWidth: .infinity).padding(.vertical, 4)
                                .background(err ? c.danger : Color.black.opacity(0.65))
                                .clipShape(UnevenRoundedRectangle(bottomLeadingRadius: 6, bottomTrailingRadius: 6))
                        }
                    }
                Text(book.title).font(.system(size: 13, weight: .semibold)).foregroundStyle(c.text)
                    .lineLimit(2).multilineTextAlignment(.leading)
                    .frame(minHeight: 34, alignment: .topLeading)
                    .padding(.top, 8)
                HStack(spacing: 6) {
                    if isFinished(book) {
                        Text("Finished").font(.system(size: 12)).foregroundStyle(c.secondary)
                    } else if (book.percent ?? 0) > 0 {
                        ProgressLine(value: book.percent ?? 0, color: c.accent, track: c.border)
                        Text("\(pct(book))%").font(.system(size: 11)).foregroundStyle(c.secondary)
                    } else {
                        Text("New").font(.system(size: 12, weight: .semibold)).foregroundStyle(c.accent)
                    }
                }
                .frame(minHeight: 16)
            }
            .frame(width: width, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(CardPress())
        .contextMenu { BookMenu(book: book) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(bookLabel(book, status))
        .accessibilityAddTraits(.isButton)
    }
}

struct ListRow: View {
    let book: BookEntry
    let c: AppColors

    var body: some View {
        let status = statusText(book)
        let format = book.format?.rawValue.uppercased() ?? ""
        let size = formatBytes(Int(book.size))
        Button { LibraryActions.open(book) } label: {
            HStack(spacing: 14) {
                CoverView(book: book, width: 50, radius: 4)
                VStack(alignment: .leading, spacing: 2) {
                    Text(book.title).font(.system(size: 16, weight: .semibold)).foregroundStyle(c.text).lineLimit(2)
                        .multilineTextAlignment(.leading)
                    if !book.author.isEmpty {
                        Text(book.author).font(.system(size: 14)).foregroundStyle(c.secondary).lineLimit(1)
                    }
                    Text("\(status ?? readText(book)) · \(format) \(size)").font(.system(size: 12))
                        .foregroundStyle(status != nil && book.status == .error ? c.danger : c.secondary)
                        .padding(.top, 4)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(c.secondary)
            }
            .padding(.horizontal, GAP).padding(.vertical, 10)
            .contentShape(Rectangle())
        }
        .buttonStyle(RowPress(c: c))
        .contextMenu { BookMenu(book: book) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(bookLabel(book, status, [format, size]))
        .accessibilityAddTraits(.isButton)
    }
}

/// Cards dim a little while pressed.
struct CardPress: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.7 : 1)
    }
}

/// Rows get the chip colour behind them while pressed.
struct RowPress: ButtonStyle {
    let c: AppColors
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.background(configuration.isPressed ? c.chip : .clear)
    }
}

struct ContinueCard: View {
    let book: BookEntry
    let c: AppColors
    let width: CGFloat

    var body: some View {
        Button { LibraryActions.open(book) } label: {
            HStack(spacing: 16) {
                CoverView(book: book, width: 78)
                VStack(alignment: .leading, spacing: 3) {
                    Text("CONTINUE READING").font(.system(size: 11, weight: .bold)).kerning(0.8).foregroundStyle(c.secondary)
                    Text(book.title).font(.system(size: 18, weight: .bold)).foregroundStyle(c.text).lineLimit(2).multilineTextAlignment(.leading)
                    if !book.author.isEmpty {
                        Text(book.author).font(.system(size: 14)).foregroundStyle(c.secondary).lineLimit(1)
                    }
                    HStack(spacing: 10) {
                        ProgressLine(value: book.percent ?? 0, color: c.accent, track: c.border)
                        Text("\(pct(book))%").font(.system(size: 13)).foregroundStyle(c.secondary)
                    }
                    .padding(.top, 8)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(14)
            .background(c.card, in: RoundedRectangle(cornerRadius: 16))
            .shadow(color: .black.opacity(c.dark ? 0 : 0.08), radius: 4, y: 1)
            .frame(maxWidth: width)
        }
        .buttonStyle(CardPress())
        .contextMenu { BookMenu(book: book) }
        .accessibilityLabel("Continue reading: \(book.title)")
        .padding(.horizontal, GAP)
        .padding(.bottom, 8)
    }
}

/// Above the books: "Adding book…", the filter chips (All, Reading, Finished, then the collections) and the
/// "Continue reading" card.
struct LibraryHeader: View {
    let c: AppColors
    let topWidth: CGFloat
    @Binding var filter: Filter
    let collections: [Collection]
    let current: BookEntry?
    let section: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if AppModel.shared.addingShared > 0 {
                HStack(spacing: 10) {
                    ProgressView()
                    Text("Adding book…").font(.system(size: 14)).foregroundStyle(c.secondary)
                }
                .padding(.horizontal, GAP).padding(.bottom, 10)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    chip("All", .all)
                    chip("Reading", .reading)
                    chip("Finished", .finished)
                    ForEach(collections) { col in
                        chip(col.name, .collection(col.id))
                            .contextMenu {
                                Button { LibraryActions.renameCollection(col) } label: { Label("Rename", systemImage: "pencil") }
                                Button(role: .destructive) {
                                    LibraryActions.confirmDeleteCollection(col) {
                                        if filter == .collection(col.id) { filter = .all }
                                    }
                                } label: {
                                    Label("Delete collection", systemImage: "trash")
                                }
                            }
                    }
                    Button { LibraryActions.newCollection() } label: {
                        Image(systemName: "plus").font(.system(size: 15, weight: .semibold)).foregroundStyle(c.text)
                            .frame(width: 46, height: 34)
                            .background(c.chip, in: Capsule())
                            .frame(height: 44)
                    }
                    .accessibilityLabel("New collection")
                }
                .padding(.horizontal, GAP)
            }
            .padding(.bottom, 2)
            if let current {
                ContinueCard(book: current, c: c, width: topWidth).padding(.top, 4)
            }
            if section {
                Text("All books").font(.system(size: 20, weight: .bold)).foregroundStyle(c.text)
                    .padding(.horizontal, GAP).padding(.top, 18).padding(.bottom, 2)
            }
        }
    }

    private func chip(_ label: String, _ f: Filter) -> some View {
        let on = f == filter
        return Button {
            Haptics.select()
            filter = f
        } label: {
            Text(label).font(.system(size: 14, weight: .semibold)).foregroundStyle(on ? c.bg : c.text)
                .padding(.horizontal, 14).frame(minHeight: 34)
                .background(on ? c.text : c.chip, in: Capsule())
                .frame(minHeight: 44)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
