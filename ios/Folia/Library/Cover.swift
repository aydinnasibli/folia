import FoliaCore
import ImageIO
import SwiftUI
import UIKit

// A book's cover, or a generated one with the title when the book has none.

private let PALETTE: [UInt32] = [0x4E6E9E, 0x9E6A4E, 0x5E8A5A, 0x7E5E98, 0x98884E, 0x4E8E92, 0x8E4E62]
private let AUTHOR_LINE: CGFloat = 15
/// How far a generated cover's text sits in from its padding, clear of the spine.
private let TEXT_INSET: CGFloat = 4
/// About how wide a bold letter is, in ems.
private let LETTER_EM: CGFloat = 0.6

/// The same colour for a book as the other apps pick (Java's String.hashCode).
private func paletteIndex(_ s: String) -> Int {
    var h: Int32 = 0
    for u in s.utf16 { h = h &* 31 &+ Int32(u) }
    return Int(h.magnitude % UInt32(PALETTE.count))
}

/// A title as a generated cover draws it. Titles made from file names are long words joined by
/// "-", "." or "_": lines may break after those marks, and the size comes down until the longest
/// word fits on a line (not below `minSize`).
func coverTitle(_ title: String, boxWidth: CGFloat, size: CGFloat, minSize: CGFloat) -> (String, CGFloat) {
    var out = ""
    let chars = Array(title)
    for (i, ch) in chars.enumerated() {
        out.append(ch)
        if "-._".contains(ch), i + 1 < chars.count, !chars[i + 1].isWhitespace { out.append("\u{200B}") }
    }
    let longest = max(1, out.split { $0.isWhitespace || $0 == "\u{200B}" }.map(\.count).max() ?? 1)
    return (out, max(minSize, min(size, (boxWidth / (CGFloat(longest) * LETTER_EM)).rounded(.down))))
}

/// Decoded covers, by file and width, so lists don't decode them again while scrolling.
private let coverCache: NSCache<NSString, UIImage> = {
    let c = NSCache<NSString, UIImage>()
    c.totalCostLimit = 24 * 1024 * 1024
    return c
}()

nonisolated private func decodeCover(_ url: URL, _ pixels: CGFloat) -> UIImage? {
    guard let src = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
    let opts: [CFString: Any] = [
        kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceThumbnailMaxPixelSize: pixels * 1.5,
        kCGImageSourceCreateThumbnailWithTransform: true,
    ]
    guard let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary) else { return nil }
    return UIImage(cgImage: cg)
}

struct CoverView: View {
    let book: BookEntry
    let width: CGFloat
    var radius: CGFloat = 6
    @Environment(\.displayScale) private var scale
    @State private var image: UIImage?

    private var file: URL? { AppModel.shared.library.store.coverURL(book) }

    var body: some View {
        let height = (width * 1.5).rounded()
        let key = file.map { "\($0.path)@\(Int(width * scale))" }
        ZStack(alignment: .topLeading) {
            Color(rgb: PALETTE[paletteIndex(book.id)])
            if let img = image ?? key.flatMap({ coverCache.object(forKey: $0 as NSString) }) {
                Image(uiImage: img).resizable().scaledToFill().frame(width: width, height: height).clipped()
            } else if file == nil {
                Generated(book: book, width: width, height: height)
            }
        }
        .frame(width: width, height: height)
        .clipShape(RoundedRectangle(cornerRadius: radius))
        .shadow(color: .black.opacity(0.18), radius: 2.5, y: 1.5)
        .accessibilityHidden(true)
        .task(id: key) {
            guard let key, let url = file, coverCache.object(forKey: key as NSString) == nil else { return }
            let px = width * scale
            let img = await Task.detached(priority: .utility) { decodeCover(url, px) }.value
            if let img {
                coverCache.setObject(img, forKey: key as NSString, cost: Int(img.size.width * img.size.height * img.scale * img.scale * 4))
                image = img
            }
        }
    }
}

/// A picture of the title, not text to read out: the title is beside it.
private struct Generated: View {
    let book: BookEntry
    let width: CGFloat
    let height: CGFloat

    var body: some View {
        let small = width < 70
        let pad: CGFloat = small ? 5 : 10
        let (text, titleSize) = coverTitle(book.title, boxWidth: width - 2 * pad - TEXT_INSET, size: small ? 9 : 14, minSize: small ? 6 : 8)
        let titleLine = (titleSize * 1.25).rounded()
        let author = !small && !book.author.isEmpty
        let authorLines = author ? 2 : 0
        let titleLines = max(1, min(small ? 4 : 6, Int(((height - 2 * pad - CGFloat(authorLines) * AUTHOR_LINE - 4) / titleLine).rounded(.down))))
        ZStack(alignment: .leading) {
            Color.black.opacity(0.15).frame(width: 4)
            VStack(alignment: .leading) {
                Text(text)
                    .font(.system(size: titleSize, weight: .bold))
                    .lineSpacing(titleLine - titleSize * 1.2)
                    .foregroundStyle(.white)
                    .lineLimit(titleLines)
                Spacer(minLength: 0)
                if author {
                    Text(book.author)
                        .font(.system(size: 12))
                        .foregroundStyle(.white.opacity(0.8))
                        .lineLimit(authorLines)
                }
            }
            .padding(.leading, TEXT_INSET)
            .padding(pad)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
        .dynamicTypeSize(.large)
    }
}
