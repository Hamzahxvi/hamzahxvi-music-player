import SwiftUI
import UIKit

enum AnalyticsPeriod {
    case week
    case month
}

struct ChartBucket {
    let label: String
    let minutes: Int
}

struct RankedTrackItem: Identifiable {
    var id: String { track.relativeKey }
    let track: Track
    let minutes: Int
    let seconds: Double
}

struct ListeningAnalyticsSummary {
    let totalMinutes: Int
    let percentDelta: Int
    let buckets: [ChartBucket]
    let peakIndex: Int
    let topTracks: [RankedTrackItem]
}

private let sparklineDotColors: [Color] = [
    Color(hex: 0x6B2737),
    Color(hex: 0x263B59),
    Color(hex: 0x2F5947),
    Color(hex: 0x9E9173),
    Color(hex: 0xD6C7AE),
    Color(hex: 0xC4C4BE),
    Color(hex: 0xF5F5F2),
]

func computeListeningSummary(
    log: [ListeningEntry],
    tracks: [Track],
    period: AnalyticsPeriod
) -> ListeningAnalyticsSummary {
    let df = DateFormatter()
    df.locale = Locale(identifier: "en_US_POSIX")
    df.dateFormat = "yyyy-MM-dd"
    let cal = Calendar.current
    let now = Date()

    let trackMap = Dictionary(uniqueKeysWithValues: tracks.map { ($0.relativeKey, $0) })
    var buckets: [ChartBucket] = []
    var currentTotalSec = 0.0
    var prevTotalSec = 0.0
    var trackSecs: [String: Double] = [:]

    if period == .week {
        let dayLetters = ["S", "M", "T", "W", "T", "F", "S"]
        let weekday = cal.component(.weekday, from: now)
        let mondayOffset = weekday == 1 ? -6 : (2 - weekday)
        let monday = cal.date(byAdding: .day, value: mondayOffset, to: now) ?? now

        var currentKeys: [String] = []
        var dayTotals: [String: Double] = [:]
        for i in 0..<7 {
            let d = cal.date(byAdding: .day, value: i, to: monday) ?? monday
            let k = df.string(from: d)
            currentKeys.append(k)
            dayTotals[k] = 0
            let wd = cal.component(.weekday, from: d) - 1
            buckets.append(ChartBucket(label: dayLetters[max(0, min(6, wd))], minutes: 0))
        }

        let prevStart = cal.date(byAdding: .day, value: -7, to: monday) ?? monday
        let prevEnd = cal.date(byAdding: .day, value: -1, to: monday) ?? monday
        let prevStartKey = df.string(from: prevStart)
        let prevEndKey = df.string(from: prevEnd)
        let curSet = Set(currentKeys)

        for entry in log {
            if curSet.contains(entry.dayKey) {
                currentTotalSec += entry.seconds
                dayTotals[entry.dayKey, default: 0] += entry.seconds
                trackSecs[entry.trackKey, default: 0] += entry.seconds
            } else if entry.dayKey >= prevStartKey && entry.dayKey <= prevEndKey {
                prevTotalSec += entry.seconds
            }
        }
        for i in 0..<7 {
            let sec = dayTotals[currentKeys[i]] ?? 0
            buckets[i] = ChartBucket(label: buckets[i].label, minutes: Int((sec / 60.0).rounded()))
        }
    } else {
        var bucketStarts: [String] = []
        for i in stride(from: 6, through: 0, by: -1) {
            let start = cal.date(byAdding: .day, value: -i * 4 - 3, to: now) ?? now
            let end = cal.date(byAdding: .day, value: -i * 4, to: now) ?? now
            bucketStarts.append(df.string(from: start))
            let day = cal.component(.day, from: end)
            let month = cal.component(.month, from: end)
            buckets.append(ChartBucket(label: "\(day)/\(month)", minutes: 0))
        }

        let curStartKey = df.string(from: cal.date(byAdding: .day, value: -27, to: now) ?? now)
        let prevStartKey = df.string(from: cal.date(byAdding: .day, value: -55, to: now) ?? now)
        let prevEndKey = df.string(from: cal.date(byAdding: .day, value: -28, to: now) ?? now)
        var bucketSecs = Array(repeating: 0.0, count: 7)

        for entry in log {
            if entry.dayKey >= curStartKey {
                currentTotalSec += entry.seconds
                var bIdx = 6
                for i in 0..<7 {
                    if entry.dayKey >= bucketStarts[i] { bIdx = i }
                }
                bucketSecs[bIdx] += entry.seconds
                trackSecs[entry.trackKey, default: 0] += entry.seconds
            } else if entry.dayKey >= prevStartKey && entry.dayKey <= prevEndKey {
                prevTotalSec += entry.seconds
            }
        }
        for i in 0..<7 {
            buckets[i] = ChartBucket(label: buckets[i].label, minutes: Int((bucketSecs[i] / 60.0).rounded()))
        }
    }

    var peakIdx = 0
    for i in 1..<buckets.count {
        if buckets[i].minutes > buckets[peakIdx].minutes { peakIdx = i }
    }

    let totalMin = Int((currentTotalSec / 60.0).rounded())
    let prevMin = Int((prevTotalSec / 60.0).rounded())
    let delta: Int
    if prevMin > 0 {
        delta = Int((Double(totalMin - prevMin) / Double(prevMin) * 100.0).rounded())
    } else {
        delta = totalMin > 0 ? 100 : 0
    }

    let topTracks = trackSecs
        .sorted { $0.value > $1.value }
        .compactMap { key, sec -> RankedTrackItem? in
            guard let t = trackMap[key] else { return nil }
            return RankedTrackItem(track: t, minutes: max(1, Int((sec / 60.0).rounded())), seconds: sec)
        }
        .prefix(10)

    return ListeningAnalyticsSummary(
        totalMinutes: totalMin,
        percentDelta: delta,
        buckets: buckets,
        peakIndex: peakIdx,
        topTracks: Array(topTracks)
    )
}

struct HomeOverviewView: View {
    @ObservedObject var vm: LibraryViewModel
    @Environment(\.openURL) private var openURL
    @State private var period: AnalyticsPeriod = .week
    @State private var renderingShare = false
    @State private var shareImage: UIImage? = nil
    @State private var showActivitySheet = false

    var body: some View {
        let summary = computeListeningSummary(log: vm.listeningLog, tracks: vm.visibleTracks, period: period)
        let displayTracks: [RankedTrackItem] = summary.topTracks.isEmpty
            ? vm.visibleTracks.prefix(4).map { RankedTrackItem(track: $0, minutes: 0, seconds: 0) }
            : summary.topTracks
        let primaryTrack = displayTracks.first
        let secondaryTracks = Array(displayTracks.dropFirst().prefix(3))
        let extraTracks = Array(displayTracks.dropFirst(4))

        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                // In-App Update Notification Banner
                if let update = vm.availableUpdate {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .top, spacing: 8) {
                            Image(systemName: "arrow.down.app.fill")
                                .font(.system(size: 18))
                                .foregroundColor(AppTheme.teal400)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Update Available · v\(update.versionName)")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(AppTheme.slate100)
                                Text("A newer build is ready on GitHub Releases.")
                                    .font(.system(size: 11))
                                    .foregroundColor(AppTheme.slate400)
                            }
                            Spacer()
                            Button {
                                vm.dismissUpdateBanner()
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.system(size: 12))
                                    .foregroundColor(AppTheme.slate500)
                            }
                        }
                        Button {
                            openURL(update.downloadURL)
                        } label: {
                            Text("Download Latest IPA")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(AppTheme.accentForeground)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(AppTheme.teal500)
                                .cornerRadius(9)
                        }
                    }
                    .padding(14)
                    .background(AppTheme.analyticsSurface)
                    .overlay(
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(AppTheme.teal500.opacity(0.55), lineWidth: 1)
                    )
                    .cornerRadius(14)
                }

                // Recap Header + Share Recap Button (Spotify Wrapped / YouTube Music Recap style)
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(period == .week ? "WEEKLY RECAP" : "MONTHLY RECAP")
                            .font(.system(size: 10, weight: .bold))
                            .tracking(1.5)
                            .foregroundColor(AppTheme.teal400)
                        Text("Listening Recap")
                            .font(AppTheme.editorialFont(size: 20))
                            .foregroundColor(AppTheme.slate100)
                    }
                    Spacer()
                    Button {
                        renderAndShareRecap(summary: summary, displayTracks: displayTracks)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 12, weight: .semibold))
                            Text(renderingShare ? "Preparing..." : "Share Recap")
                                .font(.system(size: 11, weight: .semibold))
                        }
                        .foregroundColor(AppTheme.slate100)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(AppTheme.analyticsSurface)
                        .overlay(
                            Capsule().stroke(AppTheme.teal400.opacity(0.55), lineWidth: 1)
                        )
                        .clipShape(Capsule())
                    }
                    .disabled(renderingShare)
                }

                // Deep Obsidian Elevated Minutes Listened Card
                VStack(spacing: 0) {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack(alignment: .top) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Minutes Listened")
                                    .font(AppTheme.editorialFont(size: 14))
                                    .foregroundColor(AppTheme.slate400)

                                HStack(alignment: .center, spacing: 8) {
                                    Text("\(summary.totalMinutes) min")
                                        .font(.system(size: 30, weight: .bold))
                                        .foregroundColor(AppTheme.slate100)

                                    let deltaStr = summary.percentDelta >= 0 ? "+\(summary.percentDelta)%" : "\(summary.percentDelta)%"
                                    Text(deltaStr)
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundColor(Color(hex: 0x4F8A6E))
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 3)
                                        .background(AppTheme.slate950.opacity(0.75))
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 6)
                                                .stroke(AppTheme.slate800, lineWidth: 1)
                                        )
                                        .cornerRadius(6)
                                }

                                Text(period == .week ? "This Week" : "This Month")
                                    .font(.system(size: 12))
                                    .foregroundColor(AppTheme.slate400)
                                Text(period == .week ? "Based on weekly trends" : "Based on 28-day monthly trends")
                                    .font(.system(size: 11))
                                    .foregroundColor(AppTheme.slate500)
                            }

                            Spacer()

                            HStack(spacing: 2) {
                                periodPill("Week", selected: period == .week) { period = .week }
                                periodPill("Month", selected: period == .month) { period = .month }
                            }
                            .padding(3)
                            .background(AppTheme.slate950)
                            .overlay(Capsule().stroke(AppTheme.slate800, lineWidth: 1))
                            .clipShape(Capsule())
                        }

                        SmoothTrendSparklineView(buckets: summary.buckets, peakIndex: summary.peakIndex)
                            .frame(height: 128)
                    }
                    .padding(16)

                    HStack(spacing: 0) {
                        ForEach(OLD_MONEY_7_PALETTE) { seg in
                            Rectangle()
                                .fill(seg.color)
                                .frame(maxWidth: .infinity)
                        }
                    }
                    .frame(height: 8)
                }
                .background(AppTheme.analyticsSurface)
                .overlay(
                    RoundedRectangle(cornerRadius: 18)
                        .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                )
                .clipShape(RoundedRectangle(cornerRadius: 18))

                // Most Listened Tracks — #1 Primary Bigger Display + #2-#4 Three Secondary Smaller Cards
                HStack(alignment: .bottom) {
                    Text("Most Listened Tracks")
                        .font(AppTheme.editorialFont(size: 20))
                        .foregroundColor(AppTheme.slate100)
                    Spacer()
                    Text(summary.topTracks.isEmpty ? "Play songs to track" : (period == .week ? "This week" : "This month"))
                        .font(.system(size: 11))
                        .foregroundColor(AppTheme.slate500)
                }

                if let primary = primaryTrack {
                    let isPrimaryPlaying = vm.player.currentTrack?.relativeKey == primary.track.relativeKey
                    HStack(spacing: 14) {
                        AlbumArtView(
                            url: primary.track.fileURL,
                            customCoverURL: primary.track.customCoverURL,
                            size: 86,
                            cornerRadius: 12,
                            maxDecodePx: 256
                        )

                        VStack(alignment: .leading, spacing: 4) {
                            Text("#01 · TOP TRACK")
                                .font(.system(size: 10, weight: .bold))
                                .tracking(1.2)
                                .foregroundColor(AppTheme.teal400)
                            Text(primary.track.title)
                                .font(AppTheme.editorialFont(size: 18, weight: .bold))
                                .foregroundColor(isPrimaryPlaying ? AppTheme.teal400 : AppTheme.slate100)
                                .lineLimit(2)
                            Text(primary.track.artist)
                                .font(.system(size: 13))
                                .foregroundColor(AppTheme.slate400)
                                .lineLimit(1)
                            if primary.minutes > 0 {
                                Text("\(primary.minutes) min listened")
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundColor(AppTheme.slate300)
                            }
                        }

                        Spacer(minLength: 4)

                        ZStack {
                            Circle()
                                .fill(AppTheme.teal500)
                                .frame(width: 38, height: 38)
                            Image(systemName: "play.fill")
                                .font(.system(size: 14))
                                .foregroundColor(AppTheme.accentForeground)
                                .offset(x: 1)
                        }
                    }
                    .padding(14)
                    .background(AppTheme.analyticsSurface)
                    .overlay(
                        RoundedRectangle(cornerRadius: 18)
                            .stroke(isPrimaryPlaying ? AppTheme.teal400 : AppTheme.teal400.opacity(0.4), lineWidth: 1)
                    )
                    .cornerRadius(18)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        vm.player.playTrack(primary.track, in: displayTracks.map { $0.track })
                    }

                    // #2, #3, #4 Secondary Smaller Trio
                    if !secondaryTracks.isEmpty {
                        HStack(spacing: 10) {
                            ForEach(Array(secondaryTracks.enumerated()), id: \.element.id) { idx, item in
                                let isCurrent = vm.player.currentTrack?.relativeKey == item.track.relativeKey
                                VStack(alignment: .leading, spacing: 6) {
                                    AlbumArtView(
                                        url: item.track.fileURL,
                                        customCoverURL: item.track.customCoverURL,
                                        size: 86,
                                        cornerRadius: 9,
                                        maxDecodePx: 192
                                    )
                                    .frame(maxWidth: .infinity)

                                    HStack {
                                        Text("#0\(idx + 2)")
                                            .font(.system(size: 10, weight: .bold))
                                            .foregroundColor(AppTheme.teal400)
                                        Spacer()
                                        if item.minutes > 0 {
                                            Text("\(item.minutes)m")
                                                .font(.system(size: 10))
                                                .foregroundColor(AppTheme.slate400)
                                        }
                                    }
                                    Text(item.track.title)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                                        .lineLimit(1)
                                    Text(item.track.artist)
                                        .font(.system(size: 10))
                                        .foregroundColor(AppTheme.slate400)
                                        .lineLimit(1)
                                }
                                .padding(10)
                                .frame(maxWidth: .infinity)
                                .background(AppTheme.analyticsSurface)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 14)
                                        .stroke(isCurrent ? AppTheme.teal400 : AppTheme.analyticsBorder, lineWidth: 1)
                                )
                                .cornerRadius(14)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    vm.player.playTrack(item.track, in: displayTracks.map { $0.track })
                                }
                            }
                            if secondaryTracks.count < 3 {
                                ForEach(0..<(3 - secondaryTracks.count), id: \.self) { _ in
                                    Spacer().frame(maxWidth: .infinity)
                                }
                            }
                        }
                    }

                    // Remaining #5+ compact rows
                    if !extraTracks.isEmpty {
                        VStack(spacing: 0) {
                            ForEach(Array(extraTracks.enumerated()), id: \.element.id) { idx, item in
                                let rank = idx + 5
                                let isCurrent = vm.player.currentTrack?.relativeKey == item.track.relativeKey
                                HStack(spacing: 10) {
                                    Text(String(format: "%02d", rank))
                                        .font(.system(size: 12))
                                        .foregroundColor(AppTheme.slate500)
                                        .frame(width: 24)
                                    AlbumArtView(
                                        url: item.track.fileURL,
                                        customCoverURL: item.track.customCoverURL,
                                        size: 36,
                                        cornerRadius: 6,
                                        maxDecodePx: 96
                                    )
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.track.title)
                                            .font(.system(size: 13))
                                            .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                                            .lineLimit(1)
                                        Text(item.track.artist)
                                            .font(.system(size: 11))
                                            .foregroundColor(AppTheme.slate400)
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                    if item.minutes > 0 {
                                        Text("\(item.minutes) min")
                                            .font(.system(size: 11))
                                            .foregroundColor(AppTheme.slate400)
                                    }
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 9)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    vm.player.playTrack(item.track, in: displayTracks.map { $0.track })
                                }
                                if idx < extraTracks.count - 1 {
                                    Divider().background(AppTheme.slate800.opacity(0.6))
                                }
                            }
                        }
                        .background(AppTheme.analyticsSurface)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                        )
                        .cornerRadius(14)
                    }
                } else {
                    Text("Sync with Windows or import songs to build your listening recap.")
                        .font(.system(size: 12))
                        .foregroundColor(AppTheme.slate400)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity)
                        .padding(24)
                        .background(AppTheme.analyticsSurface)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                        )
                        .cornerRadius(14)
                }

                // Small App Logo Watermark Footer
                HStack(spacing: 6) {
                    Spacer()
                    Image("LogoMark")
                        .resizable()
                        .scaledToFill()
                        .frame(width: 18, height: 18)
                        .clipShape(RoundedRectangle(cornerRadius: 4))
                        .overlay(RoundedRectangle(cornerRadius: 4).stroke(AppTheme.slate700, lineWidth: 0.5))
                    Text("hamzahxvi music player")
                        .font(AppTheme.editorialFont(size: 11))
                        .foregroundColor(AppTheme.slate500)
                    Spacer()
                }
                .padding(.top, 4)
                .padding(.bottom, 10)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
        .sheet(isPresented: $showActivitySheet) {
            if let img = shareImage {
                ActivityShareSheet(items: [img, "My Listening Recap · hamzahxvi music player"])
            }
        }
    }

    @MainActor
    private func renderAndShareRecap(summary: ListeningAnalyticsSummary, displayTracks: [RankedTrackItem]) {
        guard !renderingShare else { return }
        renderingShare = true
        Task {
            let topFour = Array(displayTracks.prefix(4))
            var artMap: [String: UIImage] = [:]
            for item in topFour {
                if let custom = item.track.customCoverURL, let img = UIImage(contentsOfFile: custom.path) {
                    artMap[item.track.relativeKey] = img
                } else if let img = await EmbeddedTagReader.shared.loadAlbumArt(for: item.track.fileURL, maxPixelSize: 256) {
                    artMap[item.track.relativeKey] = img
                }
            }
            let poster = RecapPosterView(
                summary: summary,
                tracks: topFour,
                artMap: artMap,
                period: period
            )
            let renderer = ImageRenderer(content: poster)
            renderer.scale = 3.0
            shareImage = renderer.uiImage
            renderingShare = false
            if shareImage != nil {
                showActivitySheet = true
            }
        }
    }

    private func periodPill(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11, weight: .semibold))
                .foregroundColor(selected ? Color(hex: 0x111110) : AppTheme.slate400)
                .padding(.horizontal, 12)
                .padding(.vertical, 5)
                .background(selected ? Color(hex: 0xD6C7AE) : Color.clear)
                .clipShape(Capsule())
        }
    }
}

struct RecapPosterView: View {
    let summary: ListeningAnalyticsSummary
    let tracks: [RankedTrackItem]
    let artMap: [String: UIImage]
    let period: AnalyticsPeriod

    var body: some View {
        let primary = tracks.first
        let secondary = Array(tracks.dropFirst().prefix(3))

        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 3) {
                Text("LISTENING RECAP · \(period == .week ? "WEEKLY" : "MONTHLY")")
                    .font(.system(size: 10, weight: .bold, design: .serif))
                    .tracking(1.6)
                    .foregroundColor(AppTheme.teal400)
                Text("My Listening Journal")
                    .font(.system(size: 24, weight: .regular, design: .serif))
                    .foregroundColor(AppTheme.slate100)
            }

            VStack(spacing: 0) {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Minutes Listened")
                        .font(.system(size: 13, design: .serif))
                        .foregroundColor(AppTheme.slate400)
                    HStack(spacing: 8) {
                        Text("\(summary.totalMinutes) min")
                            .font(.system(size: 28, weight: .bold, design: .serif))
                            .foregroundColor(AppTheme.slate100)
                        let deltaStr = summary.percentDelta >= 0 ? "+\(summary.percentDelta)%" : "\(summary.percentDelta)%"
                        Text(deltaStr)
                            .font(.system(size: 11, weight: .semibold, design: .serif))
                            .foregroundColor(Color(hex: 0x4F8A6E))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(AppTheme.slate950)
                            .cornerRadius(6)
                    }
                    SmoothTrendSparklineView(buckets: summary.buckets, peakIndex: summary.peakIndex)
                        .frame(height: 110)
                }
                .padding(14)

                HStack(spacing: 0) {
                    ForEach(OLD_MONEY_7_PALETTE) { seg in
                        Rectangle().fill(seg.color).frame(maxWidth: .infinity)
                    }
                }
                .frame(height: 7)
            }
            .background(AppTheme.analyticsSurface)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(AppTheme.analyticsBorder, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 16))

            Text("Most Listened Tracks")
                .font(.system(size: 18, design: .serif))
                .foregroundColor(AppTheme.slate100)

            if let p = primary {
                HStack(spacing: 12) {
                    posterArt(for: p.track.relativeKey, size: 76, corner: 10)
                    VStack(alignment: .leading, spacing: 3) {
                        Text("#01 · TOP TRACK")
                            .font(.system(size: 9, weight: .bold, design: .serif))
                            .tracking(1.1)
                            .foregroundColor(AppTheme.teal400)
                        Text(p.track.title)
                            .font(.system(size: 16, weight: .bold, design: .serif))
                            .foregroundColor(AppTheme.slate100)
                            .lineLimit(2)
                        Text(p.track.artist)
                            .font(.system(size: 12, design: .serif))
                            .foregroundColor(AppTheme.slate400)
                            .lineLimit(1)
                        if p.minutes > 0 {
                            Text("\(p.minutes) min listened")
                                .font(.system(size: 10, weight: .semibold, design: .serif))
                                .foregroundColor(AppTheme.slate300)
                        }
                    }
                    Spacer()
                }
                .padding(12)
                .background(AppTheme.analyticsSurface)
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(AppTheme.teal400.opacity(0.45), lineWidth: 1))
                .cornerRadius(14)
            }

            if !secondary.isEmpty {
                HStack(spacing: 8) {
                    ForEach(Array(secondary.enumerated()), id: \.element.id) { idx, item in
                        VStack(alignment: .leading, spacing: 5) {
                            posterArt(for: item.track.relativeKey, size: 84, corner: 8)
                            Text("#0\(idx + 2)")
                                .font(.system(size: 9, weight: .bold, design: .serif))
                                .foregroundColor(AppTheme.teal400)
                            Text(item.track.title)
                                .font(.system(size: 11, weight: .semibold, design: .serif))
                                .foregroundColor(AppTheme.slate100)
                                .lineLimit(1)
                            Text(item.track.artist)
                                .font(.system(size: 9, design: .serif))
                                .foregroundColor(AppTheme.slate400)
                                .lineLimit(1)
                        }
                        .padding(8)
                        .frame(maxWidth: .infinity)
                        .background(AppTheme.analyticsSurface)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(AppTheme.analyticsBorder, lineWidth: 1))
                        .cornerRadius(12)
                    }
                }
            }

            HStack(spacing: 6) {
                Spacer()
                Image("LogoMark")
                    .resizable()
                    .scaledToFill()
                    .frame(width: 20, height: 20)
                    .clipShape(RoundedRectangle(cornerRadius: 4))
                Text("hamzahxvi music player")
                    .font(.system(size: 11, design: .serif))
                    .foregroundColor(AppTheme.slate400)
                Spacer()
            }
            .padding(.top, 4)
        }
        .padding(22)
        .frame(width: 360)
        .background(AppTheme.slate950)
    }

    @ViewBuilder
    private func posterArt(for key: String, size: CGFloat, corner: CGFloat) -> some View {
        if let img = artMap[key] {
            Image(uiImage: img)
                .resizable()
                .scaledToFill()
                .frame(width: size, height: size)
                .clipShape(RoundedRectangle(cornerRadius: corner))
        } else {
            ZStack {
                RoundedRectangle(cornerRadius: corner)
                    .fill(AppTheme.slate950)
                    .overlay(RoundedRectangle(cornerRadius: corner).stroke(AppTheme.slate800, lineWidth: 1))
                Image(systemName: "music.note")
                    .foregroundColor(AppTheme.slate700)
            }
            .frame(width: size, height: size)
        }
    }
}

struct ActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

struct SmoothTrendSparklineView: View {
    let buckets: [ChartBucket]
    let peakIndex: Int

    var body: some View {
        let maxVal = max(10, buckets.map(\.minutes).max() ?? 10)

        VStack(spacing: 4) {
            HStack(spacing: 0) {
                ForEach(Array(buckets.enumerated()), id: \.offset) { idx, b in
                    Group {
                        if idx == peakIndex && b.minutes > 0 {
                            Text("\(b.minutes)m")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(Color(hex: 0xD6C7AE))
                        } else {
                            Text(" ").font(.system(size: 11))
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 16)

            GeometryReader { geo in
                let padX: CGFloat = 16
                let padTop: CGFloat = 8
                let padBottom: CGFloat = 8
                let usableW = max(1, geo.size.width - padX * 2)
                let usableH = max(1, geo.size.height - padTop - padBottom)

                let pts: [CGPoint] = buckets.enumerated().map { idx, b in
                    let x = padX + (CGFloat(idx) / CGFloat(max(1, buckets.count - 1))) * usableW
                    let ratio = min(1, max(0, CGFloat(b.minutes) / CGFloat(maxVal)))
                    let y = padTop + (1 - ratio) * usableH
                    return CGPoint(x: x, y: y)
                }

                let linePath = Path { path in
                    guard let first = pts.first else { return }
                    path.move(to: first)
                    for i in 0..<(pts.count - 1) {
                        let p0 = pts[max(0, i - 1)]
                        let p1 = pts[i]
                        let p2 = pts[i + 1]
                        let p3 = pts[min(pts.count - 1, i + 2)]
                        let cp1x = p1.x + (p2.x - p0.x) / 6
                        let cp1y = min(geo.size.height - padBottom, max(padTop, p1.y + (p2.y - p0.y) / 6))
                        let cp2x = p2.x - (p3.x - p1.x) / 6
                        let cp2y = min(geo.size.height - padBottom, max(padTop, p2.y - (p3.y - p1.y) / 6))
                        path.addCurve(to: p2, control1: CGPoint(x: cp1x, y: cp1y), control2: CGPoint(x: cp2x, y: cp2y))
                    }
                }

                let areaPath = Path { path in
                    guard let first = pts.first, let last = pts.last else { return }
                    path.addPath(linePath)
                    path.addLine(to: CGPoint(x: last.x, y: geo.size.height))
                    path.addLine(to: CGPoint(x: first.x, y: geo.size.height))
                    path.closeSubpath()
                }

                ZStack {
                    areaPath.fill(
                        LinearGradient(
                            colors: [
                                Color(hex: 0xD6C7AE).opacity(0.25),
                                Color(hex: 0x2F5947).opacity(0.08),
                                Color.clear,
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )

                    linePath.stroke(
                        LinearGradient(colors: sparklineDotColors, startPoint: .leading, endPoint: .trailing),
                        style: StrokeStyle(lineWidth: 2.4, lineCap: .round, lineJoin: .round)
                    )

                    ForEach(Array(pts.enumerated()), id: \.offset) { idx, pt in
                        let isPeak = idx == peakIndex && buckets[idx].minutes > 0
                        let dotColor = sparklineDotColors[idx % sparklineDotColors.count]
                        let size: CGFloat = isPeak ? 12 : 9
                        Circle()
                            .fill(dotColor)
                            .frame(width: size, height: size)
                            .overlay(Circle().stroke(AppTheme.analyticsSurface, lineWidth: 2))
                            .position(pt)
                    }
                }
            }

            HStack(spacing: 0) {
                ForEach(Array(buckets.enumerated()), id: \.offset) { _, b in
                    Text(b.label)
                        .font(.system(size: 11))
                        .foregroundColor(AppTheme.slate500)
                        .frame(maxWidth: .infinity)
                }
            }
        }
    }
}

struct SettingsSheet: View {
    @ObservedObject var vm: LibraryViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.3.2"
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("BACKGROUND COLOR")
                        .font(.system(size: 10, weight: .bold))
                        .tracking(1.1)
                        .foregroundColor(AppTheme.slate400)

                    ForEach(OldMoneyThemeId.allCases) { option in
                        let selected = option.rawValue == vm.themeId
                        Button {
                            vm.setThemeId(option.rawValue)
                        } label: {
                            HStack(spacing: 12) {
                                Circle()
                                    .fill(option.swatch)
                                    .frame(width: 22, height: 22)
                                    .overlay(Circle().stroke(AppTheme.slate500, lineWidth: 1))
                                Text(option.label)
                                    .font(.system(size: 14, weight: selected ? .semibold : .regular))
                                    .foregroundColor(AppTheme.slate100)
                                Spacer()
                                if selected {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundColor(AppTheme.teal400)
                                }
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 11)
                            .background(selected ? AppTheme.teal500.opacity(0.18) : AppTheme.slate900)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(selected ? AppTheme.teal400 : AppTheme.slate800, lineWidth: 1)
                            )
                            .cornerRadius(10)
                        }
                    }

                    Divider().background(AppTheme.slate800).padding(.vertical, 4)

                    Text("APP UPDATES (v\(appVersion))")
                        .font(.system(size: 10, weight: .bold))
                        .tracking(1.1)
                        .foregroundColor(AppTheme.slate400)

                    Button {
                        Task { await vm.checkForUpdates(manual: true) }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.down.app")
                            Text(vm.checkingUpdate ? "Checking GitHub Releases..." : "Check for Updates")
                        }
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(AppTheme.teal300)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(AppTheme.slate900)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(AppTheme.slate700, lineWidth: 1)
                        )
                        .cornerRadius(10)
                    }
                    .disabled(vm.checkingUpdate)

                    if let msg = vm.updateStatusMessage, !msg.isEmpty {
                        Text(msg)
                            .font(.system(size: 12))
                            .foregroundColor(AppTheme.slate300)
                    }
                }
                .padding(16)
            }
            .background(AppTheme.slate950)
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                        .foregroundColor(AppTheme.teal400)
                }
            }
        }
        .editorialFontEverywhere()
        .preferredColorScheme(AppTheme.isLight ? .light : .dark)
    }
}
