import SwiftUI
import UIKit

/// Recommended 7-Color Old Money Sequence (Ordered by Luminance):
/// White, Light Grey, Beige, Khaki, Dark Green, Navy Blue, Maroon
struct OldMoneySwatch: Identifiable {
    let id: String
    let name: String
    let color: Color
}

let OLD_MONEY_7_PALETTE: [OldMoneySwatch] = [
    OldMoneySwatch(id: "white", name: "White", color: Color(hex: 0xF5F5F2)),
    OldMoneySwatch(id: "light-grey", name: "Light Grey", color: Color(hex: 0xC4C4BE)),
    OldMoneySwatch(id: "beige", name: "Beige", color: Color(hex: 0xD6C7AE)),
    OldMoneySwatch(id: "khaki", name: "Khaki", color: Color(hex: 0x9E9173)),
    OldMoneySwatch(id: "dark-green", name: "Dark Green", color: Color(hex: 0x2F5947)),
    OldMoneySwatch(id: "navy-blue", name: "Navy Blue", color: Color(hex: 0x263B59)),
    OldMoneySwatch(id: "maroon", name: "Maroon", color: Color(hex: 0x6B2737)),
]

enum OldMoneyThemeId: String, CaseIterable, Identifiable {
    case black = "black"
    case white = "white"
    case lightGrey = "light-grey"
    case beige = "beige"
    case khaki = "khaki"
    case darkGreen = "dark-green"
    case navyBlue = "navy-blue"
    case maroon = "maroon"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .black: return "Pure Black"
        case .white: return "White"
        case .lightGrey: return "Light Grey"
        case .beige: return "Beige"
        case .khaki: return "Khaki"
        case .darkGreen: return "Dark Green"
        case .navyBlue: return "Navy Blue"
        case .maroon: return "Maroon"
        }
    }

    var swatch: Color {
        switch self {
        case .black: return Color(hex: 0x000000)
        case .white: return Color(hex: 0xF5F5F2)
        case .lightGrey: return Color(hex: 0xC4C4BE)
        case .beige: return Color(hex: 0xD6C7AE)
        case .khaki: return Color(hex: 0x9E9173)
        case .darkGreen: return Color(hex: 0x2F5947)
        case .navyBlue: return Color(hex: 0x263B59)
        case .maroon: return Color(hex: 0x6B2737)
        }
    }

    var isLight: Bool {
        switch self {
        case .white, .lightGrey, .beige: return true
        default: return false
        }
    }

    static func from(id: String) -> OldMoneyThemeId {
        OldMoneyThemeId(rawValue: id) ?? .black
    }
}

struct OldMoneyPalette {
    let isLight: Bool
    let slate950: Color
    let slate900: Color
    let slate800: Color
    let slate700: Color
    let slate500: Color
    let slate400: Color
    let slate300: Color
    let slate200: Color
    let slate100: Color
    let teal500: Color
    let teal400: Color
    let teal300: Color
    let rose400: Color
    let analyticsSurface: Color
    let analyticsBorder: Color
    let lyricsTextUI: UIColor
}

enum AppTheme {
    private(set) static var currentTheme: OldMoneyThemeId = .black
    private(set) static var activePalette: OldMoneyPalette = makePalette(for: .black)

    static func apply(themeId: String) {
        let next = OldMoneyThemeId.from(id: themeId)
        currentTheme = next
        activePalette = makePalette(for: next)
    }

    static var isLight: Bool { activePalette.isLight }
    static var slate950: Color { activePalette.slate950 }
    static var slate900: Color { activePalette.slate900 }
    static var slate800: Color { activePalette.slate800 }
    static var slate700: Color { activePalette.slate700 }
    static var slate500: Color { activePalette.slate500 }
    static var slate400: Color { activePalette.slate400 }
    static var slate300: Color { activePalette.slate300 }
    static var slate200: Color { activePalette.slate200 }
    static var slate100: Color { activePalette.slate100 }
    static var teal500: Color { activePalette.teal500 }
    static var teal400: Color { activePalette.teal400 }
    static var teal300: Color { activePalette.teal300 }
    static var rose400: Color { activePalette.rose400 }
    static var analyticsSurface: Color { activePalette.analyticsSurface }
    static var analyticsBorder: Color { activePalette.analyticsBorder }
    static var lyricsTextUI: UIColor { activePalette.lyricsTextUI }
    static var accentForeground: Color { isLight ? Color(hex: 0xFAF9F6) : slate950 }

    static func editorialFont(size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .system(size: size, weight: weight, design: .serif)
    }

    static func editorialUIFont(size: CGFloat) -> UIFont {
        let base = UIFont.systemFont(ofSize: size)
        if let desc = base.fontDescriptor.withDesign(.serif) {
            return UIFont(descriptor: desc, size: size)
        }
        return UIFont(name: "Georgia", size: size) ?? base
    }

    private static func makePalette(for theme: OldMoneyThemeId) -> OldMoneyPalette {
        switch theme {
        case .black:
            return OldMoneyPalette(
                isLight: false,
                slate950: Color(hex: 0x000000),
                slate900: Color(hex: 0x121212),
                slate800: Color(hex: 0x222220),
                slate700: Color(hex: 0x33322D),
                slate500: Color(hex: 0x7F7C73),
                slate400: Color(hex: 0xA8A49B),
                slate300: Color(hex: 0xC4C4BE),
                slate200: Color(hex: 0xE5E2DA),
                slate100: Color(hex: 0xF5F5F2),
                teal500: Color(hex: 0xD6C7AE),
                teal400: Color(hex: 0xD6C7AE),
                teal300: Color(hex: 0xF5F5F2),
                rose400: Color(hex: 0xC96B7D),
                analyticsSurface: Color(hex: 0x121212),
                analyticsBorder: Color(hex: 0x242422),
                lyricsTextUI: UIColor(red: 229/255, green: 226/255, blue: 218/255, alpha: 1)
            )
        case .darkGreen:
            return OldMoneyPalette(
                isLight: false,
                slate950: Color(hex: 0x0B1812),
                slate900: Color(hex: 0x13251D),
                slate800: Color(hex: 0x1F382C),
                slate700: Color(hex: 0x2F4F40),
                slate500: Color(hex: 0x7B9688),
                slate400: Color(hex: 0xA4B8AD),
                slate300: Color(hex: 0xC9D4CE),
                slate200: Color(hex: 0xE6EBE8),
                slate100: Color(hex: 0xF5F5F2),
                teal500: Color(hex: 0xD6C7AE),
                teal400: Color(hex: 0xD6C7AE),
                teal300: Color(hex: 0xF5F5F2),
                rose400: Color(hex: 0xD17485),
                analyticsSurface: Color(hex: 0x13251D),
                analyticsBorder: Color(hex: 0x243E32),
                lyricsTextUI: UIColor(red: 230/255, green: 235/255, blue: 232/255, alpha: 1)
            )
        case .navyBlue:
            return OldMoneyPalette(
                isLight: false,
                slate950: Color(hex: 0x0A121F),
                slate900: Color(hex: 0x121E31),
                slate800: Color(hex: 0x1D2E49),
                slate700: Color(hex: 0x2C4163),
                slate500: Color(hex: 0x7B8CA6),
                slate400: Color(hex: 0xA3B1C4),
                slate300: Color(hex: 0xC7D0DC),
                slate200: Color(hex: 0xE5E9F0),
                slate100: Color(hex: 0xF5F5F2),
                teal500: Color(hex: 0xD6C7AE),
                teal400: Color(hex: 0xD6C7AE),
                teal300: Color(hex: 0xF5F5F2),
                rose400: Color(hex: 0xD17485),
                analyticsSurface: Color(hex: 0x121E31),
                analyticsBorder: Color(hex: 0x23344F),
                lyricsTextUI: UIColor(red: 229/255, green: 233/255, blue: 240/255, alpha: 1)
            )
        case .maroon:
            return OldMoneyPalette(
                isLight: false,
                slate950: Color(hex: 0x18090E),
                slate900: Color(hex: 0x241016),
                slate800: Color(hex: 0x361922),
                slate700: Color(hex: 0x4F2533),
                slate500: Color(hex: 0x99717C),
                slate400: Color(hex: 0xBD9CA5),
                slate300: Color(hex: 0xD6C3C8),
                slate200: Color(hex: 0xEDE3E6),
                slate100: Color(hex: 0xF5F5F2),
                teal500: Color(hex: 0xD6C7AE),
                teal400: Color(hex: 0xD6C7AE),
                teal300: Color(hex: 0xF5F5F2),
                rose400: Color(hex: 0xE08295),
                analyticsSurface: Color(hex: 0x241016),
                analyticsBorder: Color(hex: 0x3D1D27),
                lyricsTextUI: UIColor(red: 237/255, green: 227/255, blue: 230/255, alpha: 1)
            )
        case .khaki:
            return OldMoneyPalette(
                isLight: false,
                slate950: Color(hex: 0x1E1A12),
                slate900: Color(hex: 0x2A251A),
                slate800: Color(hex: 0x3B3426),
                slate700: Color(hex: 0x514835),
                slate500: Color(hex: 0x968C74),
                slate400: Color(hex: 0xB8AF99),
                slate300: Color(hex: 0xD4CDBD),
                slate200: Color(hex: 0xEAE5DA),
                slate100: Color(hex: 0xF5F5F2),
                teal500: Color(hex: 0xE5D8C0),
                teal400: Color(hex: 0xE5D8C0),
                teal300: Color(hex: 0xF5F5F2),
                rose400: Color(hex: 0xD67E8D),
                analyticsSurface: Color(hex: 0x2A251A),
                analyticsBorder: Color(hex: 0x423B2B),
                lyricsTextUI: UIColor(red: 234/255, green: 229/255, blue: 218/255, alpha: 1)
            )
        case .beige:
            return OldMoneyPalette(
                isLight: true,
                slate950: Color(hex: 0xEFE8DA),
                slate900: Color(hex: 0xE4DBC9),
                slate800: Color(hex: 0xD4C8B2),
                slate700: Color(hex: 0xBFB096),
                slate500: Color(hex: 0x695E4C),
                slate400: Color(hex: 0x4F4638),
                slate300: Color(hex: 0x383126),
                slate200: Color(hex: 0x241F18),
                slate100: Color(hex: 0x14120E),
                teal500: Color(hex: 0x2F5947),
                teal400: Color(hex: 0x2F5947),
                teal300: Color(hex: 0x1E3D30),
                rose400: Color(hex: 0x7F293B),
                analyticsSurface: Color(hex: 0xE4DBC9),
                analyticsBorder: Color(hex: 0xCFC2AB),
                lyricsTextUI: UIColor(red: 36/255, green: 31/255, blue: 24/255, alpha: 1)
            )
        case .lightGrey:
            return OldMoneyPalette(
                isLight: true,
                slate950: Color(hex: 0xE7E7E2),
                slate900: Color(hex: 0xDCDCD6),
                slate800: Color(hex: 0xCCCCC4),
                slate700: Color(hex: 0xB5B5AC),
                slate500: Color(hex: 0x5D5D56),
                slate400: Color(hex: 0x45453F),
                slate300: Color(hex: 0x2E2E2A),
                slate200: Color(hex: 0x1D1D1A),
                slate100: Color(hex: 0x11110F),
                teal500: Color(hex: 0x263B59),
                teal400: Color(hex: 0x263B59),
                teal300: Color(hex: 0x192940),
                rose400: Color(hex: 0x7A2638),
                analyticsSurface: Color(hex: 0xDCDCD6),
                analyticsBorder: Color(hex: 0xC4C4BC),
                lyricsTextUI: UIColor(red: 29/255, green: 29/255, blue: 26/255, alpha: 1)
            )
        case .white:
            return OldMoneyPalette(
                isLight: true,
                slate950: Color(hex: 0xFAF9F6),
                slate900: Color(hex: 0xF0EEE8),
                slate800: Color(hex: 0xE2DFD7),
                slate700: Color(hex: 0xCCC8BE),
                slate500: Color(hex: 0x66635B),
                slate400: Color(hex: 0x4A4741),
                slate300: Color(hex: 0x302E2A),
                slate200: Color(hex: 0x1D1C19),
                slate100: Color(hex: 0x100F0E),
                teal500: Color(hex: 0x6B2737),
                teal400: Color(hex: 0x6B2737),
                teal300: Color(hex: 0x4D1925),
                rose400: Color(hex: 0x8C2337),
                analyticsSurface: Color(hex: 0xF0EEE8),
                analyticsBorder: Color(hex: 0xDCD8CE),
                lyricsTextUI: UIColor(red: 29/255, green: 28/255, blue: 25/255, alpha: 1)
            )
        }
    }
}

extension Color {
    init(hex: UInt32) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}

extension View {
    @ViewBuilder
    func editorialFontEverywhere() -> some View {
        if #available(iOS 16.1, *) {
            self.fontDesign(.serif)
        } else {
            self.font(.system(.body, design: .serif))
        }
    }
}

func formatDuration(_ seconds: Double) -> String {
    guard seconds.isFinite, seconds > 0 else { return "0:00" }
    let total = Int(seconds)
    let hrs = total / 3600
    let mins = (total % 3600) / 60
    let secs = total % 60
    if hrs > 0 {
        return String(format: "%d:%02d:%02d", hrs, mins, secs)
    }
    return String(format: "%d:%02d", mins, secs)
}

struct AlbumArtView: View {
    let url: URL?
    var customCoverURL: URL? = nil
    var previewImageData: Data? = nil
    let size: CGFloat
    var cornerRadius: CGFloat = 8
    var maxDecodePx: CGFloat = 256

    @State private var image: UIImage? = nil

    private var taskKey: String {
        "\(previewImageData?.count ?? 0)|\(customCoverURL?.path ?? "")|\(url?.path ?? "")"
    }

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: cornerRadius)
                .fill(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
            if let data = previewImageData, let previewImg = UIImage(data: data) {
                Image(uiImage: previewImg)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
            } else if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
            } else {
                Image(systemName: "music.note")
                    .font(.system(size: size * 0.36))
                    .foregroundColor(AppTheme.slate700)
            }
        }
        .frame(width: size, height: size)
        .task(id: taskKey) {
            if previewImageData != nil { return }
            if let customCoverURL, let customImg = UIImage(contentsOfFile: customCoverURL.path) {
                image = customImg
                return
            }
            guard let url else {
                image = nil
                return
            }
            image = await EmbeddedTagReader.shared.loadAlbumArt(for: url, maxPixelSize: maxDecodePx)
        }
    }
}

struct PlaylistCoverView: View {
    let url: URL?
    let size: CGFloat
    var cornerRadius: CGFloat = 10

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: cornerRadius)
                .fill(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
            if let url, let img = UIImage(contentsOfFile: url.path) {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
            } else {
                Image(systemName: "music.note.list")
                    .font(.system(size: size * 0.36))
                    .foregroundColor(AppTheme.slate700)
            }
        }
        .frame(width: size, height: size)
    }
}
