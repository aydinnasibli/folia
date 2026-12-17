import FoliaCore
import SwiftUI
import UIKit

// App-wide colours for everything outside the reading page (the page uses the
// reader themes in core's Settings). Text in them is at least 4.5:1 against
// what it's drawn on. The same values as the Android and React Native apps.

struct AppColors {
    let bg: Color
    let card: Color
    let elevated: Color
    let text: Color
    let secondary: Color
    let border: Color
    let accent: Color
    /// Text on an accent-coloured button.
    let accentText: Color
    let danger: Color
    let dangerText: Color
    let chip: Color
    let dark: Bool

    static let light = AppColors(
        bg: Color(rgb: 0xF6F5F2), card: Color(rgb: 0xFFFFFF), elevated: Color(rgb: 0xFFFFFF), text: Color(rgb: 0x1C1C1E), secondary: Color(rgb: 0x66666B),
        border: Color(rgb: 0xD8D5CE), accent: Color(rgb: 0x2568EA), accentText: Color(rgb: 0xFFFFFF), danger: Color(rgb: 0xD52F24),
        dangerText: Color(rgb: 0xFFFFFF), chip: Color(rgb: 0xE8E5DE), dark: false)

    // Dark text on the light accent and danger fills: white on them is under 3:1.
    static let darkColors = AppColors(
        bg: Color(rgb: 0x111113), card: Color(rgb: 0x1C1C1F), elevated: Color(rgb: 0x26262B), text: Color(rgb: 0xF2F2F4), secondary: Color(rgb: 0x9E9EA4),
        border: Color(rgb: 0x3A3A40), accent: Color(rgb: 0x5B95FF), accentText: Color(rgb: 0x111113), danger: Color(rgb: 0xFF6B5E),
        dangerText: Color(rgb: 0x111113), chip: Color(rgb: 0x2A2A30), dark: true)

    static func of(_ scheme: ColorScheme) -> AppColors { scheme == .dark ? darkColors : light }
}

extension Color {
    init(rgb: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB, red: Double((rgb >> 16) & 0xFF) / 255, green: Double((rgb >> 8) & 0xFF) / 255, blue: Double(rgb & 0xFF) / 255, opacity: alpha)
    }

    /// "#RGB", "#RRGGBB" or "#RRGGBBAA" (CSS order); black if it isn't one.
    init(hex: String) {
        self.init(uiColor: UIColor(hex: hex))
    }
}

extension UIColor {
    convenience init(hex: String) {
        var h = hex.hasPrefix("#") ? String(hex.dropFirst()) : hex
        if h.count == 3 || h.count == 4 { h = h.map { "\($0)\($0)" }.joined() }
        let v = UInt64(h, radix: 16) ?? 0
        switch h.count {
        case 6:
            self.init(
                red: CGFloat((v >> 16) & 0xFF) / 255, green: CGFloat((v >> 8) & 0xFF) / 255, blue: CGFloat(v & 0xFF) / 255, alpha: 1)
        case 8:
            self.init(
                red: CGFloat((v >> 24) & 0xFF) / 255, green: CGFloat((v >> 16) & 0xFF) / 255, blue: CGFloat((v >> 8) & 0xFF) / 255,
                alpha: CGFloat(v & 0xFF) / 255)
        default:
            self.init(white: 0, alpha: 1)
        }
    }
}

/// A highlight colour as drawn on a light or dark page.
func highlightSwiftColor(_ color: HighlightColor, dark: Bool) -> Color { Color(hex: color.hex(dark: dark)) }

/// The reader theme's colours, ready to draw with.
struct ThemeColors {
    let bg: Color
    let text: Color
    let muted: Color
    let chrome: Color
    let border: Color
    let accent: Color
    /// The accent faint behind a search hit, and fainter behind a chosen chip.
    let accentHit: Color
    let accentTint: Color
    let dark: Bool

    init(_ t: Theme) {
        bg = Color(hex: t.bg)
        text = Color(hex: t.text)
        muted = Color(hex: t.muted)
        chrome = Color(hex: t.chrome)
        border = Color(hex: t.border)
        accent = Color(hex: t.accent)
        accentHit = Color(hex: t.accent + "44")
        accentTint = Color(hex: t.accent + "22")
        dark = t.dark
    }
}

/// The widest a screen of text and rows gets (book details, highlights & notes, sheets), so that on an
/// iPad or a phone on its side text keeps a readable line length.
let COLUMN_WIDTH: CGFloat = 680

/// Room between books in the grid, and the library's side margin.
let GAP: CGFloat = 16

/// Lines between rows and along bars.
let hairline: CGFloat = 0.5

/// Columns of the library's grid for a width: three on a phone, up to eight on a big iPad.
func gridColumns(_ width: CGFloat) -> Int { min(8, max(3, Int((width / 150).rounded(.down)))) }

extension View {
    /// Content kept to COLUMN_WIDTH, centred.
    func readableColumn() -> some View { frame(maxWidth: COLUMN_WIDTH).frame(maxWidth: .infinity) }
}
