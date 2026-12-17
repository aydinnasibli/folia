import FoliaCore
import SwiftUI

// Reading stats: time today, this week and in all, speed, books finished, and
// the last seven days as bars.

struct StatsSheet: View {
    @Environment(\.colorScheme) private var scheme
    private let model = AppModel.shared

    var body: some View {
        let c = AppColors.of(scheme)
        let _ = model.statsVersion
        let stats = model.library.stats.stats
        let books = model.books
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        let narrow = DateFormatter()
        let _ = narrow.setLocalizedDateFormatFromTemplate("EEEEE")
        let days: [(String, Double)] = (0..<7).map { i in
            let d = cal.date(byAdding: .day, value: i - 6, to: today) ?? today
            return (narrow.string(from: d), stats.days[dayKey(d)] ?? 0)
        }
        let maxDay = max(days.map(\.1).max() ?? 0, 1)
        let totalMs = stats.books.values.reduce(0) { $0 + $1.ms }
        let weekMs = days.reduce(0) { $0 + $1.1 }
        let speed = model.library.stats.readingSpeed()
        let wpm = Int(jsRound(speed.cpm / CHARS_PER_WORD))
        let time = { (ms: Double) -> String in ms > 0 ? formatMinutes(ms / 60_000) : "—" }
        let tiles: [(String, String)] = [
            ("Today", time(days[6].1)), ("Last 7 days", time(weekMs)), ("All time", time(totalMs)),
            (speed.measured ? "Words / minute" : "Words / minute (est.)", "\(wpm)"), ("Books finished", "\(books.filter(isFinished).count)"),
            ("In library", "\(books.count)"),
        ]
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 10) {
                        ForEach(tiles, id: \.0) { label, value in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(value).font(.system(size: 20, weight: .bold)).foregroundStyle(c.text).lineLimit(1).minimumScaleFactor(0.6)
                                Text(label).font(.system(size: 12)).foregroundStyle(c.secondary)
                            }
                            .frame(maxWidth: .infinity, minHeight: 64, alignment: .topLeading)
                            .padding(12)
                            .background(c.card, in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                    .padding(.horizontal, 14)
                    HStack(alignment: .bottom) {
                        ForEach(Array(days.enumerated()), id: \.offset) { i, day in
                            VStack(spacing: 6) {
                                GeometryReader { g in
                                    ZStack(alignment: .bottom) {
                                        Capsule().fill(c.chip)
                                        let f = jsRound(day.1 / maxDay * 100) / 100
                                        if f > 0 { Capsule().fill(i == 6 ? c.accent : c.secondary).frame(height: g.size.height * f) }
                                    }
                                }
                                .frame(width: 14)
                                Text(day.0).font(.system(size: 12)).foregroundStyle(c.secondary)
                            }
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .frame(height: 150)
                    .padding(.horizontal, 24).padding(.top, 22)
                    .accessibilityHidden(true)
                    Text(
                        "Time counts while a book is open in front of you: breaks, other apps and flipping quickly through pages don’t count. Speed comes from pages read at a normal pace, and makes the “time left” estimates fit you."
                    )
                    .font(.system(size: 12)).lineSpacing(3).foregroundStyle(c.secondary)
                    .padding(.horizontal, 20).padding(.top, 16).padding(.bottom, 20)
                }
                .readableColumn()
            }
            .background(c.elevated)
            .navigationTitle("Reading stats")
            .navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
        .presentationBackground(c.elevated)
    }
}
