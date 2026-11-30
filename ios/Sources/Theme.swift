import SwiftUI

enum AppTheme {
    static let slate950 = Color(red: 2/255, green: 6/255, blue: 23/255)
    static let slate900 = Color(red: 15/255, green: 23/255, blue: 42/255)
    static let slate800 = Color(red: 30/255, green: 41/255, blue: 59/255)
    static let slate700 = Color(red: 51/255, green: 65/255, blue: 85/255)
    static let slate500 = Color(red: 100/255, green: 116/255, blue: 139/255)
    static let slate400 = Color(red: 148/255, green: 163/255, blue: 184/255)
    static let slate300 = Color(red: 203/255, green: 213/255, blue: 225/255)
    static let slate200 = Color(red: 226/255, green: 232/255, blue: 240/255)
    static let slate100 = Color(red: 241/255, green: 245/255, blue: 249/255)
    static let teal500 = Color(red: 20/255, green: 184/255, blue: 166/255)
    static let teal400 = Color(red: 45/255, green: 212/255, blue: 191/255)
    static let teal300 = Color(red: 94/255, green: 234/255, blue: 212/255)
    static let rose400 = Color(red: 251/255, green: 113/255, blue: 133/255)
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
    let size: CGFloat
    var cornerRadius: CGFloat = 8
    var maxDecodePx: CGFloat = 256

    @State private var image: UIImage? = nil

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: cornerRadius)
                .fill(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
            if let image {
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
        .task(id: url) {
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
