import SwiftUI
import UIKit

struct NowPlayingSheet: View {
    @ObservedObject var vm: LibraryViewModel
    let track: Track
    @Environment(\.dismiss) private var dismiss

    @State private var showLyricsView = false
    @State private var sideBySide = false
    @State private var syncScroll = true
    @State private var selectedLang = ""
    @State private var leftLang = ""
    @State private var rightLang = ""
    @State private var showOnlineLyricsSheet = false
    @State private var showEditTrackSheet = false
    @State private var scrubPreviewSec: Double? = nil

    @StateObject private var syncCoordinator = LyricsScrollSyncCoordinator()

    private var totalDuration: Double {
        vm.player.durationSec > 0 ? vm.player.durationSec : track.durationSec
    }

    private var displayPosition: Double {
        scrubPreviewSec ?? vm.player.positionSec
    }

    var body: some View {
        ZStack {
            AppBackdropView(track: track)
            DigitalEqualizerBackdrop(
                isPlaying: vm.player.isPlaying,
                seedKey: track.relativeKey
            )

            VStack(spacing: 14) {
            // Top bar
            HStack {
                Button {
                    if showLyricsView {
                        showLyricsView = false
                    } else {
                        dismiss()
                    }
                } label: {
                    Image(systemName: "chevron.down")
                        .font(AppTheme.editorialFont(size: 18, weight: .semibold))
                        .foregroundColor(AppTheme.slate200)
                        .frame(width: 36, height: 36)
                }

                Spacer()

                if !showLyricsView {
                    Text("NOW PLAYING")
                        .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                        .tracking(1.4)
                        .foregroundColor(AppTheme.teal400)
                }

                Spacer()

                HStack(spacing: 6) {
                    Button {
                        showEditTrackSheet = true
                    } label: {
                        Image(systemName: "pencil")
                            .font(AppTheme.editorialFont(size: 14, weight: .medium))
                            .foregroundColor(AppTheme.slate300)
                            .frame(width: 32, height: 32)
                    }

                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            showLyricsView.toggle()
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "text.quote")
                                .font(AppTheme.editorialFont(size: 12))
                            Text("Lyrics")
                                .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                        }
                        .foregroundColor(showLyricsView ? AppTheme.teal300 : AppTheme.slate300)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(showLyricsView ? AppTheme.teal500.opacity(0.22) : AppTheme.slate900.opacity(0.72))
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(showLyricsView ? AppTheme.teal500.opacity(0.55) : AppTheme.slate800, lineWidth: 1)
                        )
                        .cornerRadius(10)
                    }
                }
            }
            .padding(.top, 8)

            // Main content: Cover Art + 3-Line Lyrics Preview OR Full Lyrics
            if showLyricsView {
                lyricsPane
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                Spacer(minLength: 4)
                AlbumArtView(
                    url: track.fileURL,
                    customCoverURL: track.customCoverURL,
                    size: 236,
                    cornerRadius: 22,
                    maxDecodePx: 640
                )
                Spacer(minLength: 4)

                HStack(alignment: .center, spacing: 12) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(track.title)
                            .font(AppTheme.editorialFont(size: 22, weight: .bold))
                            .foregroundColor(AppTheme.slate100)
                            .lineLimit(2)
                        Text(track.artist)
                            .font(AppTheme.editorialFont(size: 14, weight: .medium))
                            .foregroundColor(AppTheme.slate400)
                            .lineLimit(1)
                    }
                    Spacer()
                    Button {
                        vm.toggleFavourite(track.relativeKey)
                    } label: {
                        let isFav = vm.favourites.contains(track.relativeKey)
                        ZStack {
                            Circle()
                                .fill(AppTheme.slate900.opacity(0.55))
                                .overlay(
                                    Circle().stroke(AppTheme.slate700.opacity(0.85), lineWidth: 1)
                                )
                                .frame(width: 42, height: 42)
                            Image(systemName: isFav ? "heart.fill" : "heart")
                                .font(AppTheme.editorialFont(size: 18))
                                .foregroundColor(isFav ? AppTheme.teal400 : AppTheme.slate300)
                        }
                    }
                }

                // Compact 3-Line Synced Lyrics Preview Card (Tap to open Full Lyrics)
                threeLineLyricsPreviewCard
            }

            // Open, Modern Controls Floating Directly Over the Ambient Digital Equalizer
            let isLightUi = AppTheme.isLight
            let primaryCtrlTint: Color = isLightUi ? Color(hex: 0x14171F) : .white
            let accentCtrlTint: Color = isLightUi ? Color(hex: 0x14171F) : Color(hex: 0xEDE2CF)
            let mutedCtrlTint: Color = isLightUi ? Color(hex: 0x14171F).opacity(0.45) : Color.white.opacity(0.52)
            let playBtnBg: Color = isLightUi ? Color(hex: 0x181C24) : Color(hex: 0xEDE2CF)
            let playBtnIcon: Color = isLightUi ? Color(hex: 0xFAF9F6) : Color(hex: 0x0A0C10)

            VStack(spacing: 10) {
                VStack(spacing: 2) {
                    ModernSeekBar(
                        positionSec: displayPosition,
                        durationSec: max(totalDuration, 1),
                        isLightSurface: isLightUi,
                        onScrubPreview: { scrubPreviewSec = $0 },
                        onSeek: { vm.player.seek(to: $0) }
                    )

                    HStack {
                        Text(formatDuration(displayPosition))
                            .font(AppTheme.editorialFont(size: 11.5, weight: .semibold))
                            .foregroundColor(primaryCtrlTint.opacity(0.86))
                        Spacer()
                        Text(formatDuration(totalDuration))
                            .font(AppTheme.editorialFont(size: 11.5, weight: .medium))
                            .foregroundColor(primaryCtrlTint.opacity(0.62))
                    }
                }

                // Transport controls
                HStack {
                    Button { vm.player.toggleShuffle() } label: {
                        Image(systemName: "shuffle")
                            .font(AppTheme.editorialFont(size: 19))
                            .foregroundColor(vm.player.shuffleEnabled ? accentCtrlTint : mutedCtrlTint)
                    }
                    Spacer()
                    Button { vm.player.previousTrack() } label: {
                        Image(systemName: "backward.fill")
                            .font(AppTheme.editorialFont(size: 27))
                            .foregroundColor(primaryCtrlTint)
                    }
                    Spacer()
                    Button { vm.player.togglePlayPause() } label: {
                        ZStack {
                            Circle()
                                .fill(playBtnBg)
                                .frame(width: 62, height: 62)
                            Image(systemName: vm.player.isPlaying ? "pause.fill" : "play.fill")
                                .font(AppTheme.editorialFont(size: 26))
                                .foregroundColor(playBtnIcon)
                                .offset(x: vm.player.isPlaying ? 0 : 2)
                        }
                    }
                    Spacer()
                    Button { vm.player.nextTrack() } label: {
                        Image(systemName: "forward.fill")
                            .font(AppTheme.editorialFont(size: 27))
                            .foregroundColor(primaryCtrlTint)
                    }
                    Spacer()
                    Button { vm.player.cycleRepeatMode() } label: {
                        Image(systemName: vm.player.repeatMode == .one ? "repeat.1" : "repeat")
                            .font(AppTheme.editorialFont(size: 19))
                            .foregroundColor(vm.player.repeatMode != .off ? accentCtrlTint : mutedCtrlTint)
                    }
                }
                .padding(.horizontal, 6)
            }
            .padding(.horizontal, 4)
            .padding(.vertical, 6)
            .padding(.bottom, 10)
        }
        .padding(.horizontal, 20)
        }
        .editorialFontEverywhere()
        .onAppear { syncLanguageDefaults() }
        .onChange(of: vm.currentLyrics) { _ in syncLanguageDefaults() }
        .onChange(of: syncScroll) { enabled in syncCoordinator.syncEnabled = enabled }
        .sheet(isPresented: $showOnlineLyricsSheet) {
            onlineLyricsSheet
        }
        .sheet(isPresented: $showEditTrackSheet) {
            let latestTrack = vm.allTracks.first(where: { $0.relativeKey == track.relativeKey }) ?? track
            EditTrackSheet(vm: vm, track: latestTrack) {
                dismiss()
            }
        }
    }

    private func syncLanguageDefaults() {
        let lyrics = vm.currentLyrics
        if selectedLang.isEmpty || !lyrics.contains(where: { $0.language == selectedLang }) {
            selectedLang = lyrics.first?.language ?? ""
        }
        if leftLang.isEmpty || !lyrics.contains(where: { $0.language == leftLang }) {
            leftLang = lyrics.first?.language ?? ""
        }
        if rightLang.isEmpty || !lyrics.contains(where: { $0.language == rightLang }) {
            rightLang = lyrics.count > 1 ? lyrics[1].language : (lyrics.first?.language ?? "")
        }
    }

    private var threeLineLyricsPreviewCard: some View {
        let isLight = AppTheme.isLight
        let cardBg: Color = isLight ? Color.white.opacity(0.58) : Color(hex: 0x14151A).opacity(0.55)
        let cardBorder: Color = isLight ? Color(hex: 0x181C24).opacity(0.22) : Color.white.opacity(0.24)
        let highlightBg: Color = isLight ? Color(hex: 0x181C24).opacity(0.10) : Color.white.opacity(0.12)
        let highlightBorder: Color = isLight ? Color(hex: 0x181C24).opacity(0.16) : Color.white.opacity(0.18)

        let activeEntry = vm.currentLyrics.first(where: { $0.language == selectedLang }) ?? vm.currentLyrics.first
        let content = activeEntry?.content ?? ""

        let linesTriple: (String, String, String) = {
            guard !content.isEmpty else { return ("", "", "") }
            if let synced = Self.parseSyncedLyrics(content) {
                let idx = Self.findActiveLyricIndex(lines: synced, positionSec: displayPosition)
                let c = idx < 0 ? 0 : idx
                let p = c > 0 ? (synced[c - 1].text.isEmpty ? "♪" : synced[c - 1].text) : ""
                let cur = c < synced.count ? (synced[c].text.isEmpty ? "♪" : synced[c].text) : ""
                let n = (c + 1) < synced.count ? (synced[c + 1].text.isEmpty ? "♪" : synced[c + 1].text) : ""
                return (p, cur, n)
            } else {
                let plain = OnlineLyricsClient.stripTimestamps(content)
                    .components(separatedBy: .newlines)
                    .map { $0.trimmingCharacters(in: .whitespaces) }
                    .filter { !$0.isEmpty }
                if plain.isEmpty { return ("", "", "") }
                return (
                    plain.indices.contains(0) ? plain[0] : "",
                    plain.indices.contains(1) ? plain[1] : plain[0],
                    plain.indices.contains(2) ? plain[2] : ""
                )
            }
        }()

        let hasLyrics = !linesTriple.0.isEmpty || !linesTriple.1.isEmpty || !linesTriple.2.isEmpty

        return Button {
            withAnimation(.easeInOut(duration: 0.2)) {
                showLyricsView = true
            }
        } label: {
            VStack(alignment: .leading, spacing: 6) {
                if !hasLyrics {
                    HStack(spacing: 8) {
                        Spacer()
                        Image(systemName: "text.quote")
                            .font(AppTheme.editorialFont(size: 14))
                            .foregroundColor(AppTheme.slate400)
                        Text("Tap to view or find lyrics")
                            .font(AppTheme.editorialFont(size: 13, weight: .medium))
                            .foregroundColor(AppTheme.slate300)
                        Spacer()
                    }
                    .padding(.vertical, 14)
                } else {
                    Text(linesTriple.0.isEmpty ? " " : linesTriple.0)
                        .font(AppTheme.editorialFont(size: 13, weight: .medium))
                        .foregroundColor(AppTheme.slate400.opacity(0.62))
                        .lineLimit(1)
                        .padding(.horizontal, 8)

                    Text(linesTriple.1)
                        .font(AppTheme.editorialFont(size: 15, weight: .bold))
                        .foregroundColor(AppTheme.slate100)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(highlightBg)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(highlightBorder, lineWidth: 0.8)
                        )
                        .cornerRadius(10)

                    Text(linesTriple.2.isEmpty ? " " : linesTriple.2)
                        .font(AppTheme.editorialFont(size: 13, weight: .medium))
                        .foregroundColor(AppTheme.slate300.opacity(0.85))
                        .lineLimit(1)
                        .padding(.horizontal, 8)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(cardBg)
            .overlay(
                RoundedRectangle(cornerRadius: 18)
                    .stroke(cardBorder, lineWidth: 1)
            )
            .cornerRadius(18)
        }
        .buttonStyle(.plain)
    }

    private var lyricsPane: some View {
        let isLight = AppTheme.isLight
        let paneBg: Color = isLight ? Color.white.opacity(0.60) : AppTheme.slate900.opacity(0.62)
        let paneBorder: Color = isLight ? AppTheme.slate800 : Color.white.opacity(0.14)

        return VStack(spacing: 0) {
            // Song Image + Title + Artist Header above Lyrics
            HStack(spacing: 12) {
                AlbumArtView(
                    url: track.fileURL,
                    customCoverURL: track.customCoverURL,
                    size: 50,
                    cornerRadius: 11,
                    maxDecodePx: 192
                )
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title)
                        .font(AppTheme.editorialFont(size: 15.5, weight: .bold))
                        .foregroundColor(AppTheme.slate100)
                        .lineLimit(1)
                    Text(track.artist)
                        .font(AppTheme.editorialFont(size: 12.5, weight: .medium))
                        .foregroundColor(AppTheme.slate400)
                        .lineLimit(1)
                }
                Spacer()
                pillButton("Find Online", selected: false) {
                    showOnlineLyricsSheet = true
                    vm.searchOnlineLyrics(for: track)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)

            if vm.currentLyrics.count >= 2 {
                HStack(spacing: 6) {
                    pillButton("Single", selected: !sideBySide) { sideBySide = false }
                    pillButton("Side by Side", selected: sideBySide) { sideBySide = true }
                    if sideBySide {
                        pillButton(syncScroll ? "Sync On" : "Sync Off", selected: syncScroll) {
                            syncScroll.toggle()
                        }
                    }
                    Spacer()
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 10)
            }

            Divider().background(paneBorder)

            if vm.currentLyrics.isEmpty {
                VStack(spacing: 8) {
                    Text("No lyrics saved for this song yet.")
                        .font(AppTheme.editorialFont(size: 14, weight: .medium))
                        .foregroundColor(AppTheme.slate300)
                    Text("Tap 'Find Online' above to search LRCLIB, or sync embedded multi-language lyrics from Windows.")
                        .font(AppTheme.editorialFont(size: 12))
                        .foregroundColor(AppTheme.slate500)
                        .multilineTextAlignment(.center)
                }
                .padding(24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if !sideBySide || vm.currentLyrics.count < 2 {
                if vm.currentLyrics.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(vm.currentLyrics) { entry in
                                pillButton(entry.language, selected: entry.language == selectedLang) {
                                    selectedLang = entry.language
                                }
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                    }
                    Divider().background(AppTheme.slate800.opacity(0.6))
                }
                let active = vm.currentLyrics.first(where: { $0.language == selectedLang }) ?? vm.currentLyrics[0]
                if let syncedLines = Self.parseSyncedLyrics(active.content) {
                    let activeIdx = Self.findActiveLyricIndex(lines: syncedLines, positionSec: displayPosition)
                    ScrollViewReader { proxy in
                        ScrollView {
                            LazyVStack(alignment: .leading, spacing: 10) {
                                ForEach(Array(syncedLines.enumerated()), id: \.offset) { idx, line in
                                    let isCurrentLine = idx == activeIdx
                                    let isPastLine = activeIdx >= 0 && idx < activeIdx
                                    Button {
                                        vm.player.seek(to: line.timeSec)
                                    } label: {
                                        let activeHighlightBg: Color = AppTheme.isLight
                                            ? Color(hex: 0x181C24).opacity(0.09)
                                            : Color.white.opacity(0.11)
                                        Text(line.text.isEmpty ? "♪" : line.text)
                                            .font(AppTheme.editorialFont(
                                                size: isCurrentLine ? 18 : 14.5,
                                                weight: isCurrentLine ? .bold : .medium
                                            ))
                                            .foregroundColor(
                                                isCurrentLine
                                                    ? AppTheme.slate100
                                                    : (isPastLine ? AppTheme.slate400.opacity(0.50) : AppTheme.slate300.opacity(0.80))
                                            )
                                            .multilineTextAlignment(.leading)
                                            .frame(maxWidth: .infinity, alignment: .leading)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 7)
                                            .background(isCurrentLine ? activeHighlightBg : Color.clear)
                                            .cornerRadius(10)
                                    }
                                    .buttonStyle(.plain)
                                    .id(idx)
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 14)
                        }
                        .onChange(of: activeIdx) { newIdx in
                            guard newIdx >= 0 else { return }
                            withAnimation(.easeInOut(duration: 0.28)) {
                                proxy.scrollTo(newIdx, anchor: .center)
                            }
                        }
                    }
                } else {
                    ScrollView {
                        Text(active.content)
                            .font(AppTheme.editorialFont(size: 15))
                            .lineSpacing(7)
                            .foregroundColor(AppTheme.slate200)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(16)
                    }
                }
            } else {
                // Side-by-Side with Smooth Bidirectional Sync Scroll
                HStack(spacing: 0) {
                    VStack(spacing: 0) {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 4) {
                                ForEach(vm.currentLyrics) { entry in
                                    pillButton(entry.language, selected: entry.language == leftLang) {
                                        leftLang = entry.language
                                    }
                                }
                            }
                            .padding(6)
                        }
                        Divider().background(AppTheme.slate800.opacity(0.6))
                        let leftEntry = vm.currentLyrics.first(where: { $0.language == leftLang }) ?? vm.currentLyrics[0]
                        SyncedLyricsTextView(
                            text: OnlineLyricsClient.stripTimestamps(leftEntry.content),
                            isLeft: true,
                            coordinator: syncCoordinator
                        )
                    }

                    Rectangle()
                        .fill(AppTheme.slate800)
                        .frame(width: 1)

                    VStack(spacing: 0) {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 4) {
                                ForEach(vm.currentLyrics) { entry in
                                    pillButton(entry.language, selected: entry.language == rightLang) {
                                        rightLang = entry.language
                                    }
                                }
                            }
                            .padding(6)
                        }
                        Divider().background(AppTheme.slate800.opacity(0.6))
                        let rightEntry = vm.currentLyrics.first(where: { $0.language == rightLang }) ?? vm.currentLyrics.last!
                        SyncedLyricsTextView(
                            text: OnlineLyricsClient.stripTimestamps(rightEntry.content),
                            isLeft: false,
                            coordinator: syncCoordinator
                        )
                    }
                }
            }
        }
        .background(paneBg)
        .overlay(
            RoundedRectangle(cornerRadius: 20)
                .stroke(paneBorder, lineWidth: 1)
        )
        .cornerRadius(20)
    }

    private func pillButton(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(AppTheme.editorialFont(size: 11, weight: selected ? .semibold : .regular))
                .foregroundColor(selected ? AppTheme.teal300 : AppTheme.slate400)
                .padding(.horizontal, 8)
                .padding(.vertical, 5)
                .background(selected ? AppTheme.teal500.opacity(0.2) : AppTheme.slate950)
                .overlay(
                    RoundedRectangle(cornerRadius: 6)
                        .stroke(selected ? AppTheme.teal500.opacity(0.5) : AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(6)
        }
    }

    private var onlineLyricsSheet: some View {
        NavigationStack {
            Group {
                if vm.lyricsSearching {
                    VStack(spacing: 12) {
                        ProgressView().tint(AppTheme.teal400)
                        Text("Searching LRCLIB...")
                            .font(AppTheme.editorialFont(size: 13))
                            .foregroundColor(AppTheme.slate400)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if let err = vm.lyricsSearchError {
                    Text(err)
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.rose400)
                        .padding()
                } else {
                    List(vm.lyricsSearchResults) { res in
                        Button {
                            vm.saveOnlineLyrics(for: track.relativeKey, language: res.detectedLanguage, content: res.lyrics)
                            showOnlineLyricsSheet = false
                        } label: {
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(res.trackName)
                                        .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                                        .foregroundColor(AppTheme.slate100)
                                    Spacer()
                                    Text(res.detectedLanguage)
                                        .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                                        .foregroundColor(AppTheme.teal300)
                                }
                                Text(res.artistName)
                                    .font(AppTheme.editorialFont(size: 12))
                                    .foregroundColor(AppTheme.slate400)
                                Text(
                                    OnlineLyricsClient.stripTimestamps(res.lyrics)
                                        .components(separatedBy: .newlines)
                                        .filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
                                        .prefix(2)
                                        .joined(separator: " / ")
                                )
                                    .font(AppTheme.editorialFont(size: 11))
                                    .foregroundColor(AppTheme.slate500)
                                    .lineLimit(2)
                            }
                            .padding(.vertical, 4)
                        }
                        .listRowBackground(AppTheme.slate900)
                    }
                    .scrollContentBackground(.hidden)
                }
            }
            .background(AppTheme.slate950)
            .navigationTitle("Find Online Lyrics")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { showOnlineLyricsSheet = false }
                        .foregroundColor(AppTheme.teal400)
                }
            }
        }
        .preferredColorScheme(AppTheme.isLight ? .light : .dark)
    }

    private struct SyncedLyricLine {
        let timeSec: Double
        let text: String
    }

    private static let lrcTagRegex = try? NSRegularExpression(pattern: #"\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]"#)

    private static func parseSyncedLyrics(_ content: String) -> [SyncedLyricLine]? {
        guard !content.isEmpty, let regex = lrcTagRegex else { return nil }
        var parsed: [SyncedLyricLine] = []
        for rawLine in content.components(separatedBy: .newlines) {
            let fullRange = NSRange(rawLine.startIndex..<rawLine.endIndex, in: rawLine)
            let matches = regex.matches(in: rawLine, range: fullRange)
            guard !matches.isEmpty else { continue }
            let cleanText = regex.stringByReplacingMatches(in: rawLine, range: fullRange, withTemplate: "")
                .trimmingCharacters(in: .whitespaces)
            for m in matches {
                guard
                    let minR = Range(m.range(at: 1), in: rawLine),
                    let secR = Range(m.range(at: 2), in: rawLine),
                    let mins = Double(rawLine[minR]),
                    let secs = Double(rawLine[secR])
                else { continue }
                var fracSec: Double = 0
                if m.range(at: 3).location != NSNotFound, let fracR = Range(m.range(at: 3), in: rawLine) {
                    let fracStr = String(rawLine[fracR])
                    if fracStr.count == 1 {
                        fracSec = (Double(fracStr) ?? 0) / 10.0
                    } else if fracStr.count == 2 {
                        fracSec = (Double(fracStr) ?? 0) / 100.0
                    } else {
                        fracSec = (Double(String(fracStr.prefix(3))) ?? 0) / 1000.0
                    }
                }
                parsed.append(SyncedLyricLine(timeSec: mins * 60.0 + secs + fracSec, text: cleanText))
            }
        }
        guard parsed.count >= 2 else { return nil }
        return parsed.sorted { $0.timeSec < $1.timeSec }
    }

    private static func findActiveLyricIndex(lines: [SyncedLyricLine], positionSec: Double) -> Int {
        guard !lines.isEmpty else { return -1 }
        let adjusted = positionSec + 0.18
        var active = -1
        for (i, line) in lines.enumerated() {
            if line.timeSec <= adjusted {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

final class LyricsScrollSyncCoordinator: NSObject, ObservableObject, UITextViewDelegate {
    var syncEnabled = true
    weak var leftTextView: UITextView?
    weak var rightTextView: UITextView?
    private var isSyncing = false

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        guard syncEnabled, !isSyncing else { return }
        let sourceIsLeft = (scrollView === leftTextView)
        guard let target = sourceIsLeft ? rightTextView : leftTextView else { return }

        let srcMax = scrollView.contentSize.height - scrollView.bounds.height
        let dstMax = target.contentSize.height - target.bounds.height
        guard srcMax > 1, dstMax > 1 else { return }

        let ratio = max(0, min(1, scrollView.contentOffset.y / srcMax))
        isSyncing = true
        target.contentOffset.y = ratio * dstMax
        isSyncing = false
    }
}

struct SyncedLyricsTextView: UIViewRepresentable {
    let text: String
    let isLeft: Bool
    let coordinator: LyricsScrollSyncCoordinator

    func makeUIView(context: Context) -> UITextView {
        let tv = UITextView()
        tv.isEditable = false
        tv.isSelectable = true
        tv.backgroundColor = .clear
        tv.textColor = AppTheme.lyricsTextUI
        tv.font = AppTheme.editorialUIFont(size: 13.5)
        tv.textContainerInset = UIEdgeInsets(top: 10, left: 8, bottom: 16, right: 8)
        tv.delegate = coordinator
        if isLeft {
            coordinator.leftTextView = tv
        } else {
            coordinator.rightTextView = tv
        }
        return tv
    }

    func updateUIView(_ uiView: UITextView, context: Context) {
        if uiView.text != text {
            uiView.text = text
        }
        uiView.textColor = AppTheme.lyricsTextUI
        if isLeft {
            coordinator.leftTextView = uiView
        } else {
            coordinator.rightTextView = uiView
        }
    }
}
