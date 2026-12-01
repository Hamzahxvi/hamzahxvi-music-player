import SwiftUI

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
        let weekday = cal.component(.weekday, from: now) // 1=Sun, 2=Mon...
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

    var body: some View {
        let summary = computeListeningSummary(log: vm.listeningLog, tracks: vm.visibleTracks, period: period)
        let displayTracks: [RankedTrackItem] = summary.topTracks.isEmpty
            ? vm.visibleTracks.prefix(6).map { RankedTrackItem(track: $0, minutes: 0, seconds: 0) }
            : summary.topTracks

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

                            // Week | Month Champagne Beige Pill Switcher
                            HStack(spacing: 2) {
                                periodPill("Week", selected: period == .week) { period = .week }
                                periodPill("Month", selected: period == .month) { period = .month }
                            }
                            .padding(3)
                            .background(AppTheme.slate950)
                            .overlay(
                                Capsule().stroke(AppTheme.slate800, lineWidth: 1)
                            )
                            .clipShape(Capsule())
                        }

                        SmoothTrendSparklineView(buckets: summary.buckets, peakIndex: summary.peakIndex)
                            .frame(height: 132)
                    }
                    .padding(16)

                    // Flush 7-Segment Old Money Mix Bar (Ordered by Luminance)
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

                // Most Listened Tracks
                HStack(alignment: .bottom) {
                    Text("Most Listened Tracks")
                        .font(AppTheme.editorialFont(size: 20))
                        .foregroundColor(AppTheme.slate100)
                    Spacer()
                    Text(summary.topTracks.isEmpty ? "Play songs to track" : (period == .week ? "This week" : "This month"))
                        .font(.system(size: 11))
                        .foregroundColor(AppTheme.slate500)
                }

                if displayTracks.isEmpty {
                    Text("Sync with Windows or import songs to see your most listened tracks here.")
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
                } else {
                    VStack(spacing: 0) {
                        ForEach(Array(displayTracks.enumerated()), id: \.element.id) { idx, item in
                            let isCurrent = vm.player.currentTrack?.relativeKey == item.track.relativeKey
                            let swatch = OLD_MONEY_7_PALETTE[idx % OLD_MONEY_7_PALETTE.count].color
                            HStack(spacing: 12) {
                                Text(String(format: "%02d", idx + 1))
                                    .font(AppTheme.editorialFont(size: 14))
                                    .foregroundColor(idx < 3 ? AppTheme.teal400 : AppTheme.slate500)
                                    .frame(width: 26)

                                AlbumArtView(
                                    url: item.track.fileURL,
                                    customCoverURL: item.track.customCoverURL,
                                    size: 42,
                                    cornerRadius: 8,
                                    maxDecodePx: 128
                                )

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.track.title)
                                        .font(.system(size: 14, weight: .medium))
                                        .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                                        .lineLimit(1)
                                    Text(item.track.artist)
                                        .font(.system(size: 12))
                                        .foregroundColor(AppTheme.slate400)
                                        .lineLimit(1)
                                }

                                Spacer()

                                if item.minutes > 0 {
                                    Text("\(item.minutes) min")
                                        .font(.system(size: 12, weight: .medium))
                                        .foregroundColor(AppTheme.slate300)
                                }
                                Circle()
                                    .fill(swatch)
                                    .frame(width: 8, height: 8)
                                Image(systemName: "play.fill")
                                    .font(.system(size: 11))
                                    .foregroundColor(AppTheme.slate400)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 11)
                            .background(isCurrent ? AppTheme.teal500.opacity(0.12) : Color.clear)
                            .contentShape(Rectangle())
                            .onTapGesture {
                                vm.player.playTrack(item.track, in: displayTracks.map { $0.track })
                            }

                            if idx < displayTracks.count - 1 {
                                Divider().background(AppTheme.slate800.opacity(0.7))
                            }
                        }
                    }
                    .background(AppTheme.analyticsSurface)
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                    )
                    .cornerRadius(16)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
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

struct SmoothTrendSparklineView: View {
    let buckets: [ChartBucket]
    let peakIndex: Int

    var body: some View {
        let maxVal = max(10, buckets.map(\.minutes).max() ?? 10)

        VStack(spacing: 4) {
            // Peak Callout Row
            HStack(spacing: 0) {
                ForEach(Array(buckets.enumerated()), id: \.offset) { idx, b in
                    Group {
                        if idx == peakIndex && b.minutes > 0 {
                            Text("\(b.minutes)m")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(Color(hex: 0xD6C7AE))
                        } else {
                            Text(" ")
                                .font(.system(size: 11))
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 16)

            // Smooth Cubic Bezier Sparkline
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
                    areaPath
                        .fill(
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

                    linePath
                        .stroke(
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

            // Day / Bucket Labels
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

struct AtmosphereAndUpdatesSheet: View {
    @ObservedObject var vm: LibraryViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.3.0"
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
            .navigationTitle("Background Color & Updates")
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
