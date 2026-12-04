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
    var plays: Int = 0
}

func formatListeningTime(_ totalMinutes: Int) -> String {
    let safe = max(0, totalMinutes)
    if safe < 60 { return "\(safe) min" }
    let hrs = safe / 60
    let mins = safe % 60
    return mins > 0 ? "\(hrs) hr \(mins) min" : "\(hrs) hr"
}

func formatListensCount(_ plays: Int) -> String {
    let count = max(1, plays)
    return count == 1 ? "1 listen" : "\(count) listens"
}

struct RankedArtistItem: Identifiable {
    var id: String { artist }
    let artist: String
    let minutes: Int
    let seconds: Double
    let sampleTrack: Track?
}

enum RecapCardKind: String, CaseIterable, Identifiable {
    case topSongs = "My Top Songs"
    case topArtists = "My Top Artists"
    case summary = "Summary"

    var id: String { rawValue }
}

let recapShareCaption =
    "My Listening Recap in Hamzahxvi Music Player. Download https://github.com/Hamzahxvi/hamzahxvi-music-player"

struct ListeningAnalyticsSummary {
    let totalMinutes: Int
    let percentDelta: Int
    let buckets: [ChartBucket]
    let peakIndex: Int
    let topTracks: [RankedTrackItem]
    let topArtists: [RankedArtistItem]
    let topGenre: String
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
    var trackPlays: [String: Int] = [:]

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
                trackPlays[entry.trackKey, default: 0] += max(entry.plays, 1)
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
                trackPlays[entry.trackKey, default: 0] += max(entry.plays, 1)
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
            let durSec = max(t.durationSec, 15.0)
            let estPlays = max(1, Int((sec / durSec).rounded()))
            let recordedPlays = trackPlays[key] ?? 0
            return RankedTrackItem(
                track: t,
                minutes: max(1, Int((sec / 60.0).rounded())),
                seconds: sec,
                plays: max(recordedPlays, estPlays)
            )
        }
        .prefix(10)

    var artistTotals: [String: Double] = [:]
    var artistBestTrack: [String: (Double, Track)] = [:]
    var genreTotals: [String: Double] = [:]

    for (key, sec) in trackSecs {
        guard let t = trackMap[key] else { continue }
        let name = t.artist.trimmingCharacters(in: .whitespacesAndNewlines)
        let effectiveName = name.isEmpty ? "Unknown Artist" : name
        artistTotals[effectiveName, default: 0] += sec
        if let prev = artistBestTrack[effectiveName] {
            if sec > prev.0 { artistBestTrack[effectiveName] = (sec, t) }
        } else {
            artistBestTrack[effectiveName] = (sec, t)
        }
        let g = t.genre.trimmingCharacters(in: .whitespacesAndNewlines)
        if !g.isEmpty {
            genreTotals[g, default: 0] += sec
        }
    }

    let topArtists: [RankedArtistItem]
    if !artistTotals.isEmpty {
        topArtists = artistTotals
            .sorted { $0.value > $1.value }
            .prefix(5)
            .map { name, sec in
                RankedArtistItem(
                    artist: name,
                    minutes: max(1, Int((sec / 60.0).rounded())),
                    seconds: sec,
                    sampleTrack: artistBestTrack[name]?.1
                )
            }
    } else {
        var counts: [String: (Int, Track)] = [:]
        for t in tracks {
            let name = t.artist.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !name.isEmpty, name != "Unknown Artist" else { continue }
            if let prev = counts[name] {
                counts[name] = (prev.0 + 1, prev.1)
            } else {
                counts[name] = (1, t)
            }
        }
        topArtists = counts
            .sorted { $0.value.0 > $1.value.0 }
            .prefix(5)
            .map { name, pair in
                RankedArtistItem(artist: name, minutes: 0, seconds: 0, sampleTrack: pair.1)
            }
    }

    let topGenre: String
    if let bestG = genreTotals.max(by: { $0.value < $1.value })?.key {
        topGenre = bestG
    } else {
        var libGenres: [String: Int] = [:]
        for t in tracks {
            let g = t.genre.trimmingCharacters(in: .whitespacesAndNewlines)
            if !g.isEmpty { libGenres[g, default: 0] += 1 }
        }
        topGenre = libGenres.max(by: { $0.value < $1.value })?.key ?? "Eclectic"
    }

    return ListeningAnalyticsSummary(
        totalMinutes: totalMin,
        percentDelta: delta,
        buckets: buckets,
        peakIndex: peakIdx,
        topTracks: Array(topTracks),
        topArtists: topArtists,
        topGenre: topGenre
    )
}

struct HomeOverviewView: View {
    @ObservedObject var vm: LibraryViewModel
    @Environment(\.openURL) private var openURL
    @State private var period: AnalyticsPeriod = .week
    @State private var showSharePicker = false
    @State private var selectedRecapCard: RecapCardKind = .summary
    @State private var renderingShare = false
    @State private var shareImage: UIImage? = nil
    @State private var showActivitySheet = false

    var body: some View {
        let summary = computeListeningSummary(log: vm.listeningLog, tracks: vm.visibleTracks, period: period)
        let displayTracks: [RankedTrackItem] = summary.topTracks.isEmpty
            ? vm.visibleTracks.prefix(5).map { RankedTrackItem(track: $0, minutes: 0, seconds: 0) }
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
                                .font(AppTheme.editorialFont(size: 18))
                                .foregroundColor(AppTheme.teal400)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Update Available · v\(update.versionName)")
                                    .font(AppTheme.editorialFont(size: 13, weight: .semibold))
                                    .foregroundColor(AppTheme.slate100)
                                Text("A newer build is ready on GitHub Releases.")
                                    .font(AppTheme.editorialFont(size: 11))
                                    .foregroundColor(AppTheme.slate400)
                            }
                            Spacer()
                            Button {
                                vm.dismissUpdateBanner()
                            } label: {
                                Image(systemName: "xmark")
                                    .font(AppTheme.editorialFont(size: 12))
                                    .foregroundColor(AppTheme.slate500)
                            }
                        }
                        Button {
                            openURL(update.downloadURL)
                        } label: {
                            Text("Download Latest IPA")
                                .font(AppTheme.editorialFont(size: 12, weight: .semibold))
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
                            .font(AppTheme.editorialFont(size: 10, weight: .bold))
                            .tracking(1.5)
                            .foregroundColor(AppTheme.teal400)
                        Text("Listening Recap")
                            .font(AppTheme.editorialFont(size: 20))
                            .foregroundColor(AppTheme.slate100)
                    }
                    Spacer()
                    Button {
                        showSharePicker = true
                        renderRecapPreview(kind: selectedRecapCard, summary: summary, displayTracks: displayTracks)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "square.and.arrow.up")
                                .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                            Text("Share Recap")
                                .font(AppTheme.editorialFont(size: 11, weight: .semibold))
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
                                Text("Time Listened")
                                    .font(AppTheme.editorialFont(size: 14))
                                    .foregroundColor(AppTheme.slate400)

                                Text(formatListeningTime(summary.totalMinutes))
                                    .font(AppTheme.editorialFont(size: 28, weight: .bold))
                                    .foregroundColor(AppTheme.slate100)

                                Text(period == .week ? "Based on weekly trends" : "Based on 28-day monthly trends")
                                    .font(AppTheme.editorialFont(size: 11))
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
                        .font(AppTheme.editorialFont(size: 11))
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
                                .font(AppTheme.editorialFont(size: 10, weight: .bold))
                                .tracking(1.2)
                                .foregroundColor(AppTheme.teal400)
                            Text(primary.track.title)
                                .font(AppTheme.editorialFont(size: 18, weight: .bold))
                                .foregroundColor(isPrimaryPlaying ? AppTheme.teal400 : AppTheme.slate100)
                                .lineLimit(2)
                            Text(primary.track.artist)
                                .font(AppTheme.editorialFont(size: 13))
                                .foregroundColor(AppTheme.slate400)
                                .lineLimit(1)
                            if primary.plays > 0 {
                                Text(formatListensCount(primary.plays))
                                    .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                                    .foregroundColor(AppTheme.slate300)
                            }
                        }

                        Spacer(minLength: 4)

                        ZStack {
                            Circle()
                                .fill(AppTheme.teal500)
                                .frame(width: 38, height: 38)
                            Image(systemName: "play.fill")
                                .font(AppTheme.editorialFont(size: 14))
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
                                            .font(AppTheme.editorialFont(size: 10, weight: .bold))
                                            .foregroundColor(AppTheme.teal400)
                                        Spacer()
                                        if item.plays > 0 {
                                            Text(formatListensCount(item.plays))
                                                .font(AppTheme.editorialFont(size: 9.5))
                                                .foregroundColor(AppTheme.slate400)
                                                .lineLimit(1)
                                        }
                                    }
                                    Text(item.track.title)
                                        .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                                        .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                                        .lineLimit(1)
                                    Text(item.track.artist)
                                        .font(AppTheme.editorialFont(size: 10))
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
                                        .font(AppTheme.editorialFont(size: 12))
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
                                            .font(AppTheme.editorialFont(size: 13))
                                            .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                                            .lineLimit(1)
                                        Text(item.track.artist)
                                            .font(AppTheme.editorialFont(size: 11))
                                            .foregroundColor(AppTheme.slate400)
                                            .lineLimit(1)
                                    }
                                    Spacer()
                                    if item.plays > 0 {
                                        Text(formatListensCount(item.plays))
                                            .font(AppTheme.editorialFont(size: 11))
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
                        .font(AppTheme.editorialFont(size: 12))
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
        .sheet(isPresented: $showSharePicker) {
            NavigationStack {
                VStack(spacing: 14) {
                    // 3 Selectable Recap Card Pills
                    HStack(spacing: 6) {
                        ForEach(RecapCardKind.allCases) { kind in
                            let selected = selectedRecapCard == kind
                            Button {
                                selectedRecapCard = kind
                                renderRecapPreview(kind: kind, summary: summary, displayTracks: displayTracks)
                            } label: {
                                Text(kind.rawValue)
                                    .font(AppTheme.editorialFont(size: 11, weight: selected ? .bold : .medium))
                                    .foregroundColor(selected ? AppTheme.slate950 : AppTheme.slate300)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? AppTheme.teal500 : AppTheme.slate900)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(selected ? AppTheme.teal400 : AppTheme.slate800, lineWidth: 1)
                                    )
                                    .cornerRadius(8)
                            }
                        }
                    }

                    // Visual Preview Image before sharing
                    ZStack {
                        RoundedRectangle(cornerRadius: 14)
                            .fill(AppTheme.slate900)
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(AppTheme.slate800, lineWidth: 1))
                        if let img = shareImage {
                            Image(uiImage: img)
                                .resizable()
                                .scaledToFit()
                                .cornerRadius(10)
                                .padding(8)
                        }
                        if renderingShare {
                            ProgressView()
                                .tint(AppTheme.teal400)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: 420)

                    Button {
                        showSharePicker = false
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                            if shareImage != nil { showActivitySheet = true }
                        }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "square.and.arrow.up")
                            Text("Share to WhatsApp & Apps")
                                .font(AppTheme.editorialFont(size: 14, weight: .bold))
                        }
                        .foregroundColor(Color(hex: 0x0A140D))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Color(hex: 0x25D366))
                        .cornerRadius(10)
                    }
                    .disabled(shareImage == nil || renderingShare)
                }
                .padding(16)
                .background(AppTheme.slate950)
                .navigationTitle("Share Listening Recap")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Close") { showSharePicker = false }
                            .foregroundColor(AppTheme.slate400)
                    }
                }
            }
            .editorialFontEverywhere()
            .preferredColorScheme(AppTheme.isLight ? .light : .dark)
        }
        .sheet(isPresented: $showActivitySheet) {
            if let img = shareImage {
                ActivityShareSheet(items: [img, recapShareCaption])
            }
        }
    }

    @MainActor
    private func renderRecapPreview(
        kind: RecapCardKind,
        summary: ListeningAnalyticsSummary,
        displayTracks: [RankedTrackItem]
    ) {
        renderingShare = true
        Task {
            var tracksToLoad: [Track] = Array(displayTracks.prefix(5)).map(\.track)
            for a in summary.topArtists.prefix(5) {
                if let st = a.sampleTrack { tracksToLoad.append(st) }
            }
            var artMap: [String: UIImage] = [:]
            for t in tracksToLoad {
                if artMap[t.relativeKey] != nil { continue }
                if let custom = t.customCoverURL, let img = UIImage(contentsOfFile: custom.path) {
                    artMap[t.relativeKey] = img
                } else if let img = await EmbeddedTagReader.shared.loadAlbumArt(for: t.fileURL, maxPixelSize: 320) {
                    artMap[t.relativeKey] = img
                }
            }
            let poster = RecapPosterView(
                kind: kind,
                summary: summary,
                tracks: Array(displayTracks.prefix(5)),
                artMap: artMap,
                period: period
            )
            let renderer = ImageRenderer(content: poster)
            renderer.scale = 3.0
            shareImage = renderer.uiImage
            renderingShare = false
        }
    }

    private func periodPill(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                .foregroundColor(selected ? Color(hex: 0x111110) : AppTheme.slate400)
                .padding(.horizontal, 12)
                .padding(.vertical, 5)
                .background(selected ? Color(hex: 0xD6C7AE) : Color.clear)
                .clipShape(Capsule())
        }
    }
}

struct RecapPosterView: View {
    let kind: RecapCardKind
    let summary: ListeningAnalyticsSummary
    let tracks: [RankedTrackItem]
    let artMap: [String: UIImage]
    let period: AnalyticsPeriod

    var body: some View {
        let periodLabel = period == .week ? "WEEKLY RECAP" : "MONTHLY RECAP"
        let accents: [Color] = [
            Color(hex: 0xD6C7AE),
            Color(hex: 0x9E9173),
            Color(hex: 0x2F5947),
            Color(hex: 0x263B59),
            Color(hex: 0x6B2737),
        ]

        VStack(spacing: 16) {
            switch kind {
            case .topSongs:
                VStack(spacing: 4) {
                    Text(periodLabel)
                        .font(AppTheme.editorialFont(size: 10, weight: .bold))
                        .tracking(1.6)
                        .foregroundColor(AppTheme.teal400)
                    Text("My Top Songs")
                        .font(AppTheme.editorialFont(size: 24, weight: .bold))
                        .foregroundColor(AppTheme.slate100)
                }
                .padding(.top, 10)

                VStack(spacing: 10) {
                    ForEach(Array(tracks.prefix(5).enumerated()), id: \.element.id) { idx, item in
                        HStack(spacing: 12) {
                            Text("\(idx + 1)")
                                .font(AppTheme.editorialFont(size: idx == 0 ? 18 : 15, weight: .bold))
                                .foregroundColor(idx == 0 ? AppTheme.teal400 : AppTheme.slate400)
                                .frame(width: 22)
                            posterArt(for: item.track.relativeKey, size: idx == 0 ? 66 : 56, corner: 8)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(item.track.title)
                                    .font(AppTheme.editorialFont(size: idx == 0 ? 15 : 13, weight: .bold))
                                    .foregroundColor(AppTheme.slate100)
                                    .lineLimit(1)
                                Text(item.track.artist)
                                    .font(AppTheme.editorialFont(size: 11))
                                    .foregroundColor(AppTheme.slate400)
                                    .lineLimit(1)
                                if item.plays > 0 {
                                    Text(formatListensCount(item.plays))
                                        .font(AppTheme.editorialFont(size: 10, weight: .semibold))
                                        .foregroundColor(AppTheme.teal400)
                                }
                            }
                            Spacer()
                        }
                        .padding(10)
                        .background(AppTheme.analyticsSurface)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12)
                                .stroke(idx == 0 ? AppTheme.teal400 : AppTheme.analyticsBorder, lineWidth: 1)
                        )
                        .cornerRadius(12)
                    }
                }

            case .topArtists:
                let artists5 = Array(summary.topArtists.prefix(5))
                VStack(spacing: 4) {
                    Text(periodLabel)
                        .font(AppTheme.editorialFont(size: 10, weight: .bold))
                        .tracking(1.6)
                        .foregroundColor(AppTheme.teal400)
                    Text("My Top Artists")
                        .font(AppTheme.editorialFont(size: 24, weight: .bold))
                        .foregroundColor(AppTheme.slate100)
                }
                .padding(.top, 8)

                // Top 2 larger artist cards
                if !artists5.isEmpty {
                    HStack(spacing: 10) {
                        ForEach(Array(artists5.prefix(2).enumerated()), id: \.element.id) { idx, item in
                            artistBadgeCard(idx: idx, item: item, accent: accents[idx % accents.count], avatarSize: 72)
                        }
                    }
                }
                // #3, #4, #5 artist cards
                if artists5.count > 2 {
                    HStack(spacing: 8) {
                        ForEach(Array(artists5.dropFirst(2).prefix(3).enumerated()), id: \.element.id) { offset, item in
                            let idx = offset + 2
                            artistBadgeCard(idx: idx, item: item, accent: accents[idx % accents.count], avatarSize: 52)
                        }
                    }
                }
                // Ranked 1..5 list
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(Array(artists5.enumerated()), id: \.element.id) { idx, a in
                        HStack(spacing: 10) {
                            Text("\(idx + 1)")
                                .font(AppTheme.editorialFont(size: 13, weight: .bold))
                                .foregroundColor(AppTheme.slate400)
                                .frame(width: 18)
                            Text(a.artist)
                                .font(AppTheme.editorialFont(size: 14, weight: .bold))
                                .foregroundColor(idx == 0 ? AppTheme.teal400 : AppTheme.slate100)
                                .lineLimit(1)
                        }
                    }
                }
                .padding(.top, 4)

            case .summary:
                let heroTrack = summary.topArtists.first?.sampleTrack ?? tracks.first?.track
                if let ht = heroTrack {
                    posterArt(for: ht.relativeKey, size: 220, corner: 16)
                        .overlay(RoundedRectangle(cornerRadius: 16).stroke(AppTheme.teal400, lineWidth: 1.5))
                        .padding(.top, 8)
                }

                Text("LISTENING SUMMARY · \(periodLabel)")
                    .font(AppTheme.editorialFont(size: 9, weight: .bold))
                    .tracking(1.4)
                    .foregroundColor(AppTheme.teal400)

                HStack(alignment: .top, spacing: 14) {
                    VStack(alignment: .leading, spacing: 5) {
                        Text("Top Artists")
                            .font(AppTheme.editorialFont(size: 10))
                            .foregroundColor(AppTheme.slate400)
                        ForEach(Array(summary.topArtists.prefix(5).enumerated()), id: \.element.id) { idx, a in
                            HStack(spacing: 5) {
                                Text("\(idx + 1)")
                                    .font(AppTheme.editorialFont(size: 12, weight: .bold))
                                    .foregroundColor(AppTheme.teal400)
                                Text(a.artist)
                                    .font(AppTheme.editorialFont(size: 12, weight: .bold))
                                    .foregroundColor(AppTheme.slate100)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    VStack(alignment: .leading, spacing: 5) {
                        Text("Top Songs")
                            .font(AppTheme.editorialFont(size: 10))
                            .foregroundColor(AppTheme.slate400)
                        ForEach(Array(tracks.prefix(5).enumerated()), id: \.element.id) { idx, s in
                            HStack(spacing: 5) {
                                Text("\(idx + 1)")
                                    .font(AppTheme.editorialFont(size: 12, weight: .bold))
                                    .foregroundColor(AppTheme.teal400)
                                Text(s.track.title)
                                    .font(AppTheme.editorialFont(size: 12, weight: .bold))
                                    .foregroundColor(AppTheme.slate100)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }

                HStack(alignment: .top, spacing: 14) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Time Listened")
                            .font(AppTheme.editorialFont(size: 10))
                            .foregroundColor(AppTheme.slate400)
                        Text(formatListeningTime(summary.totalMinutes))
                            .font(AppTheme.editorialFont(size: 20, weight: .bold))
                            .foregroundColor(AppTheme.slate100)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Top Genre")
                            .font(AppTheme.editorialFont(size: 10))
                            .foregroundColor(AppTheme.slate400)
                        Text(summary.topGenre)
                            .font(AppTheme.editorialFont(size: 18, weight: .bold))
                            .foregroundColor(AppTheme.teal400)
                            .lineLimit(2)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.top, 4)
            }

            Spacer(minLength: 10)
            Divider().background(AppTheme.slate800)

            HStack {
                Image("LogoMark")
                    .resizable()
                    .scaledToFill()
                    .frame(width: 22, height: 22)
                    .clipShape(RoundedRectangle(cornerRadius: 5))
                Spacer()
                Text("HAMZAHXVI MUSIC PLAYER")
                    .font(AppTheme.editorialFont(size: 10, weight: .bold))
                    .tracking(1.1)
                    .foregroundColor(AppTheme.teal400)
            }
        }
        .padding(22)
        .frame(width: 360, height: 640)
        .background(AppTheme.slate950)
    }

    @ViewBuilder
    private func artistBadgeCard(idx: Int, item: RankedArtistItem, accent: Color, avatarSize: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Rectangle().fill(accent).frame(height: 3)
            HStack {
                Spacer()
                if let st = item.sampleTrack {
                    posterArt(for: st.relativeKey, size: avatarSize, corner: avatarSize / 2)
                } else {
                    Circle().fill(AppTheme.slate950).frame(width: avatarSize, height: avatarSize)
                }
                Spacer()
            }
            Text("#0\(idx + 1)")
                .font(AppTheme.editorialFont(size: 9, weight: .bold))
                .foregroundColor(AppTheme.teal400)
            Text(item.artist)
                .font(AppTheme.editorialFont(size: avatarSize > 60 ? 13 : 11, weight: .bold))
                .foregroundColor(AppTheme.slate100)
                .lineLimit(1)
            Text(item.minutes > 0 ? "\(item.minutes) min" : "Featured")
                .font(AppTheme.editorialFont(size: 9))
                .foregroundColor(AppTheme.slate400)
                .lineLimit(1)
        }
        .padding(8)
        .frame(maxWidth: .infinity)
        .background(AppTheme.analyticsSurface)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(accent, lineWidth: 1))
        .cornerRadius(12)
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
                                .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                                .foregroundColor(Color(hex: 0xD6C7AE))
                        } else {
                            Text(" ").font(AppTheme.editorialFont(size: 11))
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
                        .font(AppTheme.editorialFont(size: 11))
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

    private let swatchColumns = Array(repeating: GridItem(.flexible(), spacing: 12), count: 4)

    var body: some View {
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.5.0"
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Combined, completely label-free background swatch grid (Dynamic + Gradients + Solids)
                    LazyVGrid(columns: swatchColumns, spacing: 14) {
                        ForEach(OldMoneyThemeId.allCases) { option in
                            let selected = option.rawValue == vm.themeId
                            Button {
                                withAnimation(.easeInOut(duration: 0.22)) {
                                    vm.setThemeId(option.rawValue)
                                }
                            } label: {
                                ZStack {
                                    if let grad = option.swatchGradient {
                                        Circle()
                                            .fill(
                                                LinearGradient(
                                                    colors: grad,
                                                    startPoint: .topLeading,
                                                    endPoint: .bottomTrailing
                                                )
                                            )
                                    } else {
                                        Circle()
                                            .fill(option.swatch)
                                    }

                                    Circle()
                                        .stroke(Color.white.opacity(0.22), lineWidth: 1)

                                    if selected {
                                        Image(systemName: "checkmark")
                                            .font(AppTheme.editorialFont(size: 16, weight: .bold))
                                            .foregroundColor(option.isLight ? Color(hex: 0x0A0C10) : .white)
                                    }
                                }
                                .frame(width: 44, height: 44)
                                .padding(selected ? 4 : 2)
                                .overlay(
                                    Circle()
                                        .stroke(selected ? Color(hex: 0xD6C7AE) : Color.clear, lineWidth: 2)
                                )
                            }
                            .accessibilityLabel(option.label)
                        }
                    }
                    .padding(16)
                    .background(Color(hex: 0x090A0D))
                    .overlay(
                        RoundedRectangle(cornerRadius: 20)
                            .stroke(Color.white.opacity(0.08), lineWidth: 1)
                    )
                    .cornerRadius(20)

                    Divider().background(Color.white.opacity(0.1))

                    // Dock labels Toggle Switch
                    Toggle(
                        isOn: Binding(
                            get: { vm.showDockLabels },
                            set: { newVal in
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    vm.setShowDockLabels(newVal)
                                }
                            }
                        )
                    ) {
                        Text("Dock labels")
                            .font(AppTheme.editorialFont(size: 16, weight: .bold))
                            .foregroundColor(.white)
                    }
                    .tint(Color(hex: 0xEDE2CF))
                    .padding(.horizontal, 4)

                    Divider().background(Color.white.opacity(0.1))

                    // Prominent Check for Updates Card
                    Button {
                        Task { await vm.checkForUpdates(manual: true) }
                    } label: {
                        HStack(spacing: 12) {
                            ZStack {
                                RoundedRectangle(cornerRadius: 11)
                                    .fill(Color(hex: 0x24272E))
                                    .frame(width: 40, height: 40)
                                if vm.checkingUpdate {
                                    ProgressView()
                                        .tint(Color(hex: 0xEDE2CF))
                                } else {
                                    Image(systemName: "arrow.triangle.2.circlepath")
                                        .font(AppTheme.editorialFont(size: 17, weight: .semibold))
                                        .foregroundColor(Color(hex: 0xEDE2CF))
                                }
                            }

                            VStack(alignment: .leading, spacing: 2) {
                                Text(vm.checkingUpdate ? "Checking for Updates..." : "Check for Updates")
                                    .font(AppTheme.editorialFont(size: 15, weight: .bold))
                                    .foregroundColor(.white)
                                Text("Version \(appVersion)")
                                    .font(AppTheme.editorialFont(size: 12))
                                    .foregroundColor(Color(hex: 0x9EA6B4))
                            }

                            Spacer()

                            Image(systemName: "chevron.right")
                                .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                                .foregroundColor(Color(hex: 0x8C94A3))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 13)
                        .background(Color(hex: 0x191B20))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke(Color.white.opacity(0.1), lineWidth: 1)
                        )
                        .cornerRadius(16)
                    }
                    .disabled(vm.checkingUpdate)

                    if let msg = vm.updateStatusMessage, !msg.isEmpty {
                        Text(msg)
                            .font(AppTheme.editorialFont(size: 12))
                            .foregroundColor(Color(hex: 0xD5DCE8))
                    }
                }
                .padding(16)
            }
            .background(Color(hex: 0x121316).ignoresSafeArea())
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                        .foregroundColor(Color(hex: 0xEDE2CF))
                }
            }
        }
        .editorialFontEverywhere()
        .preferredColorScheme(.dark)
    }
}
