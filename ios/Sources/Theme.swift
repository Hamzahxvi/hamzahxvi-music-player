import CoreText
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

enum ThemeCategory: String, CaseIterable, Identifiable {
    case dynamic = "DYNAMIC BACKGROUND"
    case gradient = "SMOOTH GRADIENT"
    case solid = "BACKGROUND COLOR"

    var id: String { rawValue }
}

enum OldMoneyThemeId: String, CaseIterable, Identifiable {
    case frostedGlass = "frosted-glass"
    case gradientOnyxCharcoal = "gradient-onyx-charcoal"
    case gradientYachtIvy = "gradient-yacht-ivy"
    case gradientEstateTweed = "gradient-estate-tweed"
    case black = "black"
    case white = "white"
    case lightGrey = "light-grey"
    case beige = "beige"
    case khaki = "khaki"
    case darkGreen = "dark-green"
    case navyBlue = "navy-blue"
    case maroon = "maroon"

    var id: String { rawValue }

    var category: ThemeCategory {
        switch self {
        case .frostedGlass: return .dynamic
        case .gradientOnyxCharcoal, .gradientYachtIvy, .gradientEstateTweed: return .gradient
        default: return .solid
        }
    }

    var label: String {
        switch self {
        case .frostedGlass: return "Frosted Glass"
        case .gradientOnyxCharcoal: return "Onyx & Charcoal"
        case .gradientYachtIvy: return "Yacht Club & Ivy"
        case .gradientEstateTweed: return "Estate & Tweed"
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

    var subtitle: String? {
        switch self {
        case .frostedGlass: return "Lit by current cover"
        case .gradientOnyxCharcoal: return "Option 1 · Smooth Gradient"
        case .gradientYachtIvy: return "Option 2 · Smooth Gradient"
        case .gradientEstateTweed: return "Option 3 · Smooth Gradient"
        default: return nil
        }
    }

    var swatch: Color {
        switch self {
        case .frostedGlass: return Color(hex: 0x6B5CE7)
        case .gradientOnyxCharcoal: return Color(hex: 0x1F242E)
        case .gradientYachtIvy: return Color(hex: 0x133A49)
        case .gradientEstateTweed: return Color(hex: 0x372A1D)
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

    var swatchGradient: [Color]? {
        switch self {
        case .frostedGlass:
            return [Color(hex: 0x3B82F6), Color(hex: 0xA855F7), Color(hex: 0xEC4899), Color(hex: 0xF59E0B)]
        case .gradientOnyxCharcoal:
            return [Color(hex: 0x06070A), Color(hex: 0x1B1F29), Color(hex: 0x343B4A)]
        case .gradientYachtIvy:
            return [Color(hex: 0x0B1E38), Color(hex: 0x123B4F), Color(hex: 0x1D4D3E)]
        case .gradientEstateTweed:
            return [Color(hex: 0x1E160F), Color(hex: 0x3A2B1D), Color(hex: 0x3D3B26)]
        default:
            return nil
        }
    }

    var isLight: Bool {
        switch self {
        case .white, .lightGrey, .beige: return true
        default: return false
        }
    }

    var isFrostedGlass: Bool { self == .frostedGlass }
    var isRichBackdrop: Bool { category == .dynamic || category == .gradient }

    static func from(id: String) -> OldMoneyThemeId {
        OldMoneyThemeId(rawValue: id) ?? .black
    }
}

struct OldMoneyPalette {
    let isLight: Bool
    let isFrostedGlass: Bool
    let isRichBackdrop: Bool
    let gradientStops: [Color]?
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
    private static var fontsRegistered = false

    static func registerBundledFonts() {
        guard !fontsRegistered else { return }
        fontsRegistered = true
        let names = [
            "Manrope-Regular",
            "Manrope-Medium",
            "Manrope-SemiBold",
            "Manrope-Bold",
            "Manrope-ExtraBold",
        ]
        for name in names {
            if let url = Bundle.main.url(forResource: name, withExtension: "ttf") {
                CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
            }
        }
    }

    static func apply(themeId: String) {
        let next = OldMoneyThemeId.from(id: themeId)
        currentTheme = next
        activePalette = makePalette(for: next)
    }

    static var isLight: Bool { activePalette.isLight }
    static var isFrostedGlass: Bool { activePalette.isFrostedGlass }
    static var isRichBackdrop: Bool { activePalette.isRichBackdrop }
    static var gradientStops: [Color]? { activePalette.gradientStops }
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
    static var accentForeground: Color { isLight ? Color(hex: 0xFAF9F6) : Color(hex: 0x0A0C10) }

    static func manropeName(for weight: Font.Weight) -> String {
        switch weight {
        case .heavy, .black: return "Manrope-ExtraBold"
        case .bold: return "Manrope-Bold"
        case .semibold: return "Manrope-SemiBold"
        case .medium: return "Manrope-Medium"
        default: return "Manrope-Regular"
        }
    }

    static func editorialFont(size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .custom(manropeName(for: weight), size: size)
    }

    static func editorialUIFont(size: CGFloat) -> UIFont {
        UIFont(name: "Manrope-Regular", size: size) ?? UIFont.systemFont(ofSize: size)
    }

    private static func makePalette(for theme: OldMoneyThemeId) -> OldMoneyPalette {
        switch theme {
        case .frostedGlass:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: true,
                isRichBackdrop: true,
                gradientStops: [Color(hex: 0x0E1424), Color(hex: 0x1B1930), Color(hex: 0x0B0D14)],
                slate950: Color(hex: 0x0A0C12),
                slate900: Color(hex: 0x11141E).opacity(0.65),
                slate800: Color.white.opacity(0.18),
                slate700: Color.white.opacity(0.28),
                slate500: Color(hex: 0xB5BECD),
                slate400: Color(hex: 0xD5DCE8),
                slate300: Color(hex: 0xEAF0F7),
                slate200: Color(hex: 0xF6F9FC),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xF2E8D5),
                teal400: Color(hex: 0xF7EFE0),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xF292A4),
                analyticsSurface: Color(hex: 0x10131C).opacity(0.62),
                analyticsBorder: Color.white.opacity(0.18),
                lyricsTextUI: UIColor(white: 0.97, alpha: 1)
            )
        case .gradientOnyxCharcoal:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: true,
                gradientStops: [Color(hex: 0x050608), Color(hex: 0x151922), Color(hex: 0x272D39), Color(hex: 0x0B0D12)],
                slate950: Color(hex: 0x0A0C10),
                slate900: Color(hex: 0x151821).opacity(0.75),
                slate800: Color.white.opacity(0.14),
                slate700: Color.white.opacity(0.22),
                slate500: Color(hex: 0xA2ABBC),
                slate400: Color(hex: 0xC8D0DE),
                slate300: Color(hex: 0xE3E8F0),
                slate200: Color(hex: 0xF3F6FA),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE7DBC5),
                teal400: Color(hex: 0xF0E6D4),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xEA889B),
                analyticsSurface: Color(hex: 0x141821).opacity(0.72),
                analyticsBorder: Color.white.opacity(0.15),
                lyricsTextUI: UIColor(red: 243/255, green: 246/255, blue: 250/255, alpha: 1)
            )
        case .gradientYachtIvy:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: true,
                gradientStops: [Color(hex: 0x071324), Color(hex: 0x0E2B45), Color(hex: 0x16433E), Color(hex: 0x0A1F1A)],
                slate950: Color(hex: 0x081524),
                slate900: Color(hex: 0x0D202D).opacity(0.72),
                slate800: Color(hex: 0xD6EFEA).opacity(0.16),
                slate700: Color(hex: 0xD6EFEA).opacity(0.24),
                slate500: Color(hex: 0xA0BEC7),
                slate400: Color(hex: 0xC7DEE3),
                slate300: Color(hex: 0xE2EFF2),
                slate200: Color(hex: 0xF2F8F9),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE9DCC4),
                teal400: Color(hex: 0xF3E9D6),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xEA8B9D),
                analyticsSurface: Color(hex: 0x0E222E).opacity(0.70),
                analyticsBorder: Color(hex: 0xD6EFEA).opacity(0.17),
                lyricsTextUI: UIColor(red: 242/255, green: 248/255, blue: 249/255, alpha: 1)
            )
        case .gradientEstateTweed:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: true,
                gradientStops: [Color(hex: 0x16100B), Color(hex: 0x2F2317), Color(hex: 0x363421), Color(hex: 0x15120D)],
                slate950: Color(hex: 0x17120C),
                slate900: Color(hex: 0x231B13).opacity(0.72),
                slate800: Color(hex: 0xF0E2CA).opacity(0.16),
                slate700: Color(hex: 0xF0E2CA).opacity(0.24),
                slate500: Color(hex: 0xBDB29C),
                slate400: Color(hex: 0xD9D0BC),
                slate300: Color(hex: 0xEDE7D8),
                slate200: Color(hex: 0xF8F4EC),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xF0E2C7),
                teal400: Color(hex: 0xF8EED9),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xEC8E9E),
                analyticsSurface: Color(hex: 0x241C14).opacity(0.70),
                analyticsBorder: Color(hex: 0xF0E2CA).opacity(0.17),
                lyricsTextUI: UIColor(red: 248/255, green: 244/255, blue: 236/255, alpha: 1)
            )
        case .black:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
                slate950: Color(hex: 0x000000),
                slate900: Color(hex: 0x121316),
                slate800: Color(hex: 0x23252A),
                slate700: Color(hex: 0x34373F),
                slate500: Color(hex: 0x969DA9),
                slate400: Color(hex: 0xBCC4D0),
                slate300: Color(hex: 0xDCE1E9),
                slate200: Color(hex: 0xF0F3F7),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE5D8C2),
                teal400: Color(hex: 0xEDE2CF),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xE07D90),
                analyticsSurface: Color(hex: 0x121316),
                analyticsBorder: Color(hex: 0x26282E),
                lyricsTextUI: UIColor(red: 240/255, green: 243/255, blue: 247/255, alpha: 1)
            )
        case .darkGreen:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
                slate950: Color(hex: 0x0B1812),
                slate900: Color(hex: 0x13251D),
                slate800: Color(hex: 0x1F382C),
                slate700: Color(hex: 0x2F4F40),
                slate500: Color(hex: 0x96B3A4),
                slate400: Color(hex: 0xBED3C8),
                slate300: Color(hex: 0xDDE8E2),
                slate200: Color(hex: 0xF0F5F2),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE5D8C2),
                teal400: Color(hex: 0xEFE4D1),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xE38395),
                analyticsSurface: Color(hex: 0x13251D),
                analyticsBorder: Color(hex: 0x274336),
                lyricsTextUI: UIColor(red: 240/255, green: 245/255, blue: 242/255, alpha: 1)
            )
        case .navyBlue:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
                slate950: Color(hex: 0x0A121F),
                slate900: Color(hex: 0x121E31),
                slate800: Color(hex: 0x1D2E49),
                slate700: Color(hex: 0x2C4163),
                slate500: Color(hex: 0x98ACC7),
                slate400: Color(hex: 0xBFCEE3),
                slate300: Color(hex: 0xDFE7F2),
                slate200: Color(hex: 0xF1F5FA),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE5D8C2),
                teal400: Color(hex: 0xEFE4D1),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xE38395),
                analyticsSurface: Color(hex: 0x121E31),
                analyticsBorder: Color(hex: 0x263957),
                lyricsTextUI: UIColor(red: 241/255, green: 245/255, blue: 250/255, alpha: 1)
            )
        case .maroon:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
                slate950: Color(hex: 0x18090E),
                slate900: Color(hex: 0x241016),
                slate800: Color(hex: 0x361922),
                slate700: Color(hex: 0x4F2533),
                slate500: Color(hex: 0xB58E99),
                slate400: Color(hex: 0xD4B7C0),
                slate300: Color(hex: 0xE9D8DD),
                slate200: Color(hex: 0xF6EEF0),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xE5D8C2),
                teal400: Color(hex: 0xEFE4D1),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xF091A4),
                analyticsSurface: Color(hex: 0x241016),
                analyticsBorder: Color(hex: 0x42202B),
                lyricsTextUI: UIColor(red: 246/255, green: 238/255, blue: 240/255, alpha: 1)
            )
        case .khaki:
            return OldMoneyPalette(
                isLight: false,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
                slate950: Color(hex: 0x1E1A12),
                slate900: Color(hex: 0x2A251A),
                slate800: Color(hex: 0x3B3426),
                slate700: Color(hex: 0x514835),
                slate500: Color(hex: 0xB3A991),
                slate400: Color(hex: 0xD2C9B5),
                slate300: Color(hex: 0xE7E1D3),
                slate200: Color(hex: 0xF5F1E8),
                slate100: Color(hex: 0xFFFFFF),
                teal500: Color(hex: 0xF0E4CE),
                teal400: Color(hex: 0xF6ECDA),
                teal300: Color(hex: 0xFFFFFF),
                rose400: Color(hex: 0xE88D9C),
                analyticsSurface: Color(hex: 0x2A251A),
                analyticsBorder: Color(hex: 0x47402F),
                lyricsTextUI: UIColor(red: 245/255, green: 241/255, blue: 232/255, alpha: 1)
            )
        case .beige:
            return OldMoneyPalette(
                isLight: true,
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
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
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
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
                isFrostedGlass: false,
                isRichBackdrop: false,
                gradientStops: nil,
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
    func editorialFontEverywhere() -> some View {
        self
            .font(.custom("Manrope-Regular", size: 15))
            .shadow(color: AppTheme.isLight ? .clear : Color.white.opacity(0.25), radius: 3, x: 0, y: 0)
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

/// Full-bleed atmospheric backdrop for Frosted Glass (lit by current cover),
/// Smooth Gradients (Onyx & Charcoal, Yacht Club & Ivy, Estate & Tweed), or Solid colors.
struct AppBackdropView: View {
    let track: Track?
    @State private var coverImage: UIImage? = nil

    private var taskKey: String {
        guard AppTheme.isFrostedGlass else { return "static" }
        return "\(track?.customCoverURL?.path ?? "")|\(track?.fileURL.path ?? "")"
    }

    var body: some View {
        ZStack {
            if let stops = AppTheme.gradientStops {
                LinearGradient(
                    colors: stops,
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            } else {
                AppTheme.slate950
            }

            if AppTheme.isFrostedGlass {
                if let img = coverImage {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFill()
                        .scaleEffect(1.28)
                        .blur(radius: 52)
                        .saturation(1.45)
                } else {
                    ZStack {
                        RadialGradient(
                            colors: [Color(hex: 0x5E7CE2).opacity(0.36), .clear],
                            center: .topLeading,
                            startRadius: 20,
                            endRadius: 360
                        )
                        RadialGradient(
                            colors: [Color(hex: 0xB972A5).opacity(0.30), .clear],
                            center: .bottomTrailing,
                            startRadius: 20,
                            endRadius: 360
                        )
                    }
                }

                LinearGradient(
                    colors: [
                        Color.black.opacity(0.46),
                        Color.black.opacity(0.40),
                        Color.black.opacity(0.65),
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }
        }
        .ignoresSafeArea()
        .task(id: taskKey) {
            guard AppTheme.isFrostedGlass, let track else {
                coverImage = nil
                return
            }
            if let custom = track.customCoverURL, let img = UIImage(contentsOfFile: custom.path) {
                coverImage = img
                return
            }
            coverImage = await EmbeddedTagReader.shared.loadAlbumArt(for: track.fileURL, maxPixelSize: 160)
        }
    }
}

/// Interactive waveform-style seek bar with deterministic per-song organic bars.
struct WaveformSeekBar: View {
    let seedKey: String
    let positionSec: Double
    let durationSec: Double
    let isPlaying: Bool
    var barCount: Int = 44
    var height: CGFloat = 36
    let onSeek: (Double) -> Void
    var onScrubPreview: ((Double?) -> Void)? = nil

    @State private var dragFraction: Double? = nil

    private var bars: [CGFloat] {
        var hash: UInt64 = 2166136261
        for scalar in seedKey.unicodeScalars {
            hash = ((hash ^ UInt64(scalar.value)) &* 16777619) & 0xFFFFFFFF
        }
        var state: UInt64 = hash == 0 ? 0x9E3779B9 : hash
        var out: [CGFloat] = []
        out.reserveCapacity(barCount)
        let denom = Double(max(barCount - 1, 1))
        for i in 0..<barCount {
            state ^= (state << 13) & 0xFFFFFFFF
            state ^= (state >> 17)
            state ^= (state << 5) & 0xFFFFFFFF
            let rand = Double(state % 1000) / 1000.0
            let t = Double(i) / denom
            let env = 0.52
                + 0.26 * sin(t * .pi)
                + 0.16 * sin(t * .pi * 5.2 + Double(hash % 7))
                + 0.10 * cos(t * .pi * 11.4)
            let val = max(0.18, min(1.0, env * (0.58 + rand * 0.56)))
            out.append(CGFloat(val))
        }
        return out
    }

    private var progress: Double {
        if let dragFraction { return dragFraction }
        guard durationSec > 0 else { return 0 }
        return min(max(positionSec / durationSec, 0), 1)
    }

    var body: some View {
        GeometryReader { geo in
            let activeIdx = min(max(Int(progress * Double(bars.count)), 0), max(bars.count - 1, 0))
            HStack(alignment: .center, spacing: 2.5) {
                ForEach(Array(bars.enumerated()), id: \.offset) { idx, amp in
                    let barFrac = (Double(idx) + 0.5) / Double(max(bars.count, 1))
                    let isHead = idx == activeIdx && durationSec > 0
                    let isPlayed = barFrac <= progress
                    let barHeight = max(4, height * amp * (isHead && isPlaying ? 1.08 : 1.0))

                    Capsule()
                        .fill(
                            isHead
                                ? Color.white
                                : (isPlayed ? Color(hex: 0xEDE2CF) : Color.white.opacity(0.24))
                        )
                        .frame(maxWidth: .infinity)
                        .frame(height: min(barHeight, height))
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        guard durationSec > 0, geo.size.width > 0 else { return }
                        let frac = min(max(value.location.x / geo.size.width, 0), 1)
                        dragFraction = frac
                        onScrubPreview?(frac * durationSec)
                    }
                    .onEnded { value in
                        guard durationSec > 0, geo.size.width > 0 else {
                            dragFraction = nil
                            onScrubPreview?(nil)
                            return
                        }
                        let frac = min(max(value.location.x / geo.size.width, 0), 1)
                        dragFraction = nil
                        onScrubPreview?(nil)
                        onSeek(frac * durationSec)
                    }
            )
        }
        .frame(height: height)
    }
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

/// Minimalist ambient digital music equalizer positioned behind the bottom dock,
/// rising gently from the bottom edge up to ~48% (middle) of the screen.
struct DigitalEqualizerBackdrop: View {
    let isPlaying: Bool
    var seedKey: String = ""

    private let barCount = 26

    private var seedOffset: Double {
        var h = 19
        for scalar in seedKey.unicodeScalars {
            h = (h &* 31 &+ Int(scalar.value)) & 0xFFFF
        }
        return Double(h % 360) * 0.01745
    }

    var body: some View {
        let theme = AppTheme.currentTheme
        let isBrightBg = theme == .white || theme == .lightGrey || theme == .beige || theme == .khaki
        let tint: Color = isBrightBg ? Color(hex: 0x181C24) : Color(hex: 0xEDE2CF)
        let baseAlpha: Double = isPlaying
            ? (isBrightBg ? 0.28 : 0.26)
            : (isBrightBg ? 0.14 : 0.11)

        GeometryReader { geo in
            VStack(spacing: 0) {
                Spacer(minLength: 0)
                TimelineView(.animation(minimumInterval: isPlaying ? 1.0 / 28.0 : 1.0 / 8.0)) { timeline in
                    let t = timeline.date.timeIntervalSinceReferenceDate
                    Canvas { context, size in
                        let w = size.width
                        let h = size.height
                        guard w > 0, h > 0 else { return }

                        let padX: CGFloat = 10
                        let usableW = max(1, w - padX * 2)
                        let stepW = usableW / CGFloat(barCount)
                        let barW = min(max(stepW * 0.58, 3), 10)
                        let segH: CGFloat = 3.2
                        let segGap: CGFloat = 3.0
                        let segPitch = segH + segGap
                        let radius = barW * 0.30

                        for i in 0..<barCount {
                            let nx = Double(i) / Double(max(1, barCount - 1))
                            let centerBias = 0.58 + 0.42 * sin(nx * .pi)
                            let ratio: Double
                            if isPlaying {
                                let phase = t * 2.65
                                let w1 = sin(phase * 1.35 + Double(i) * 0.62 + seedOffset) * 0.5 + 0.5
                                let w2 = sin(phase * 2.35 - Double(i) * 0.43 + seedOffset * 1.7) * 0.5 + 0.5
                                let w3 = abs(sin(phase * 0.8 + Double(i) * 1.15))
                                let raw = (w1 * 0.46 + w2 * 0.34 + w3 * 0.20) * centerBias
                                ratio = min(max(0.10 + raw * 0.80, 0.08), 0.92)
                            } else {
                                let idle = sin(t * 0.45 + Double(i) * 0.45) * 0.5 + 0.5
                                ratio = 0.06 + idle * 0.04 * centerBias
                            }

                            let barTotalH = CGFloat(ratio) * h * 0.94
                            let segments = max(2, Int(barTotalH / segPitch))
                            let x = padX + CGFloat(i) * stepW + (stepW - barW) * 0.5

                            for s in 0..<segments {
                                let y = h - CGFloat(s + 1) * segPitch
                                if y < 0 { break }
                                let verticalProgress = 1.0 - min(max(Double(y / h), 0), 1)
                                let fade = min(max(1.0 - verticalProgress * 0.90, 0.04), 1.0)
                                let alpha = min(max(baseAlpha * fade * fade * (s == segments - 1 ? 1.25 : 1.0), 0.02), 0.36)
                                let rect = CGRect(x: x, y: y, width: barW, height: segH)
                                context.fill(
                                    Path(roundedRect: rect, cornerRadius: radius),
                                    with: .color(tint.opacity(alpha))
                                )
                            }
                        }
                    }
                }
                .frame(height: geo.size.height * 0.48)
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

/// Sleek modern straight-line seek bar with thin rounded track and smooth circular thumb.
struct ModernSeekBar: View {
    let positionSec: Double
    let durationSec: Double
    var isLightSurface: Bool = false
    var onScrubPreview: ((Double?) -> Void)? = nil
    let onSeek: (Double) -> Void

    @State private var dragFraction: Double? = nil
    @State private var isDragging = false

    private var activeFraction: Double {
        if let dragFraction { return dragFraction }
        guard durationSec > 0 else { return 0 }
        return min(max(positionSec / durationSec, 0), 1)
    }

    var body: some View {
        let inactiveColor = isLightSurface ? Color(hex: 0x181C24).opacity(0.20) : Color.white.opacity(0.18)
        let activeColor = isLightSurface ? Color(hex: 0x181C24) : Color(hex: 0xEDE2CF)
        let thumbColor = isLightSurface ? Color(hex: 0x101218) : Color(hex: 0xF6EFE2)

        GeometryReader { geo in
            let w = max(geo.size.width, 1)
            let trackH: CGFloat = isDragging ? 5.0 : 3.5
            let thumbR: CGFloat = isDragging ? 8.5 : 6.0
            let fillW = w * CGFloat(activeFraction)
            let thumbX = min(max(fillW, thumbR), max(w - thumbR, thumbR))

            ZStack(alignment: .leading) {
                Capsule()
                    .fill(inactiveColor)
                    .frame(height: trackH)

                Capsule()
                    .fill(activeColor)
                    .frame(width: max(0, fillW), height: trackH)

                Circle()
                    .fill(activeColor.opacity(isDragging ? 0.28 : 0.16))
                    .frame(width: thumbR * 3.6, height: thumbR * 3.6)
                    .position(x: thumbX, y: geo.size.height * 0.5)

                Circle()
                    .fill(thumbColor)
                    .frame(width: thumbR * 2, height: thumbR * 2)
                    .position(x: thumbX, y: geo.size.height * 0.5)
            }
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        guard durationSec > 0, geo.size.width > 0 else { return }
                        isDragging = true
                        let frac = min(max(Double(value.location.x / geo.size.width), 0), 1)
                        dragFraction = frac
                        onScrubPreview?(frac * durationSec)
                    }
                    .onEnded { value in
                        defer {
                            isDragging = false
                            dragFraction = nil
                            onScrubPreview?(nil)
                        }
                        guard durationSec > 0, geo.size.width > 0 else { return }
                        let frac = min(max(Double(value.location.x / geo.size.width), 0), 1)
                        onSeek(frac * durationSec)
                    }
            )
            .animation(.easeOut(duration: 0.14), value: isDragging)
        }
        .frame(height: 30)
    }
}
