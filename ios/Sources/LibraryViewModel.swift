import Combine
import Foundation
import SwiftUI

@MainActor
final class LibraryViewModel: ObservableObject {
    @Published var allTracks: [Track] = []
    @Published var favourites: Set<String> = []
    @Published var playlists: [Playlist] = []
    @Published var customTrackOrder: [String] = []
    @Published var folderOrder: [String] = []
    @Published var hiddenFolders: Set<String> = []
    @Published var localLyrics: [String: [LyricEntry]] = [:]
    @Published var trackOverrides: [String: TrackDetailsOverride] = [:]
    @Published var themeId: String = "black"
    @Published var showDockLabels: Bool = true
    @Published var listeningLog: [ListeningEntry] = []

    // In-App Update Notification
    @Published var availableUpdate: AppUpdateInfo? = nil
    @Published var checkingUpdate: Bool = false
    @Published var updateStatusMessage: String? = nil

    @Published var isScanning: Bool = false
    @Published var searchQuery: String = ""
    @Published var sortMode: SortMode = .custom
    @Published var currentLyrics: [LyricEntry] = []

    // Online Lyrics
    @Published var lyricsSearching: Bool = false
    @Published var lyricsSearchResults: [OnlineLyricResult] = []
    @Published var lyricsSearchError: String? = nil

    // Wi-Fi Sync
    @Published var discoveredPcs: [DiscoveredPc] = []
    @Published var lastWifiIp: String = ""
    @Published var lastWifiPin: String = ""
    @Published var wifiSyncProgress = WifiSyncProgress()
    @Published var syncMessage: String? = nil
    @Published var syncIsError: Bool = false

    let player = AudioPlayerService()
    private let store = LibraryStore()
    private let discovery = WifiDiscoveryListener()
    private var cancellables = Set<AnyCancellable>()
    private var lastLoggedTrackKey: String? = nil
    private var listeningTickCount = 0
    private var savedLastTrackKey: String? = nil
    private var savedLastPositionSec: Double = 0
    private var savedLastQueueKeys: [String] = []
    private var savedLastShuffle: Bool = false
    private var savedLastRepeatMode: RepeatMode = .off
    private var hasRestoredLastPlayback: Bool = false

    var visibleTracks: [Track] {
        if hiddenFolders.isEmpty { return allTracks }
        return allTracks.filter { !hiddenFolders.contains($0.folderName) }
    }

    private var customOrderIndex: [String: Int] {
        var map: [String: Int] = [:]
        for (i, k) in customTrackOrder.enumerated() {
            map[k] = i
        }
        return map
    }

    init() {
        applyPersistedState(store.loadState())
        player.objectWillChange
            .sink { [weak self] _ in self?.objectWillChange.send() }
            .store(in: &cancellables)
        player.onTrackChanged = { [weak self] track in
            guard let self else { return }
            self.loadLyrics(for: track.relativeKey)
            self.savedLastTrackKey = track.relativeKey
            self.savedLastPositionSec = self.player.positionSec
            self.savedLastQueueKeys = self.player.currentQueueKeys
            self.persistState()
        }
        Timer.publish(every: 5.0, on: .main, in: .common)
            .autoconnect()
            .sink { [weak self] _ in
                self?.recordListeningTick()
            }
            .store(in: &cancellables)
        Task { await scanLibrary() }
        Task { await checkForUpdates(manual: false) }
    }

    private func applyPersistedState(_ state: PersistedLibraryState) {
        favourites = Set(state.favourites)
        playlists = state.playlists
        customTrackOrder = state.customTrackOrder
        folderOrder = state.folderOrder
        hiddenFolders = Set(state.hiddenFolders)
        localLyrics = state.localLyrics
        trackOverrides = state.trackOverrides
        themeId = state.themeId
        showDockLabels = state.showDockLabels
        AppTheme.apply(themeId: state.themeId)
        listeningLog = state.listeningLog
        lastWifiIp = state.lastWifiIp
        lastWifiPin = state.lastWifiPin
        savedLastTrackKey = state.lastTrackKey
        savedLastPositionSec = max(0, state.lastPositionSec)
        savedLastQueueKeys = state.lastQueueKeys
        savedLastShuffle = state.lastShuffle
        savedLastRepeatMode = RepeatMode(rawValue: state.lastRepeatMode) ?? .off
    }

    private func snapshotPersistedState() -> PersistedLibraryState {
        let activeKey = player.currentTrack?.relativeKey ?? savedLastTrackKey
        let activePos = player.currentTrack != nil ? max(0, player.positionSec) : savedLastPositionSec
        let activeQueue = player.currentQueueKeys.isEmpty ? savedLastQueueKeys : player.currentQueueKeys
        return PersistedLibraryState(
            favourites: Array(favourites),
            playlists: playlists,
            customTrackOrder: customTrackOrder,
            folderOrder: folderOrder,
            hiddenFolders: Array(hiddenFolders),
            localLyrics: localLyrics,
            trackOverrides: trackOverrides,
            themeId: themeId,
            showDockLabels: showDockLabels,
            listeningLog: listeningLog,
            lastWifiIp: lastWifiIp,
            lastWifiPin: lastWifiPin,
            lastTrackKey: activeKey,
            lastPositionSec: activePos,
            lastQueueKeys: activeQueue,
            lastShuffle: player.shuffleEnabled,
            lastRepeatMode: player.repeatMode.rawValue
        )
    }

    func savePlaybackStateNow() {
        if let cur = player.currentTrack {
            savedLastTrackKey = cur.relativeKey
            savedLastPositionSec = max(0, player.positionSec)
            if !player.currentQueueKeys.isEmpty {
                savedLastQueueKeys = player.currentQueueKeys
            }
        }
        store.saveState(snapshotPersistedState())
    }

    private func maybeRestoreLastPlayback() {
        guard !hasRestoredLastPlayback, player.currentTrack == nil, !allTracks.isEmpty else { return }
        guard let targetKey = savedLastTrackKey else { return }
        let byKey = Dictionary(uniqueKeysWithValues: allTracks.map { ($0.relativeKey, $0) })
        guard let targetTrack = byKey[targetKey] else { return }
        hasRestoredLastPlayback = true

        var restoredQueue = savedLastQueueKeys.compactMap { byKey[$0] }
        if restoredQueue.isEmpty {
            restoredQueue = sortedTracks(visibleTracks)
            if restoredQueue.isEmpty { restoredQueue = allTracks }
        } else if !restoredQueue.contains(where: { $0.relativeKey == targetKey }) {
            restoredQueue.insert(targetTrack, at: 0)
        }
        player.restoreTrack(
            targetTrack,
            in: restoredQueue,
            at: savedLastPositionSec,
            shuffle: savedLastShuffle,
            repeatMode: savedLastRepeatMode
        )
    }

    private func applyOverrides(to raw: [Track]) -> [Track] {
        guard !trackOverrides.isEmpty else { return raw }
        return raw.map { t in
            guard let ov = trackOverrides[t.relativeKey] else { return t }
            let coverURL = ov.coverFileName.flatMap { store.coverURL(for: $0) }
            let newTitle = (ov.title?.isEmpty == false) ? ov.title! : t.title
            let newArtist = (ov.artist?.isEmpty == false) ? ov.artist! : t.artist
            let newAlbum = (ov.album?.isEmpty == false) ? ov.album! : t.album
            let newGenre = (ov.genre?.isEmpty == false) ? ov.genre! : t.genre
            return Track(
                fileURL: t.fileURL,
                relativeKey: t.relativeKey,
                folderName: t.folderName,
                title: newTitle,
                artist: newArtist,
                album: newAlbum,
                genre: newGenre,
                durationSec: t.durationSec,
                dateAddedSec: t.dateAddedSec,
                sizeBytes: t.sizeBytes,
                format: t.format,
                customCoverURL: coverURL,
                lyricsLoaded: t.lyricsLoaded,
                lyricEntries: t.lyricEntries
            )
        }
    }

    func setThemeId(_ id: String) {
        AppTheme.apply(themeId: id)
        themeId = id
        persistState()
    }

    func setShowDockLabels(_ show: Bool) {
        showDockLabels = show
        persistState()
    }

    private func recordListeningTick() {
        guard player.isPlaying, let key = player.currentTrack?.relativeKey else { return }
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        let today = df.string(from: Date())
        let cutoffDate = Calendar.current.date(byAdding: .day, value: -90, to: Date()) ?? Date()
        let cutoffKey = df.string(from: cutoffDate)

        let isNewPlay = lastLoggedTrackKey != key
        lastLoggedTrackKey = key

        var list = listeningLog.filter { $0.dayKey >= cutoffKey }
        if let idx = list.firstIndex(where: { $0.dayKey == today && $0.trackKey == key }) {
            list[idx].seconds += 5.0
            if isNewPlay { list[idx].plays += 1 }
        } else {
            list.append(ListeningEntry(dayKey: today, trackKey: key, seconds: 5.0, plays: isNewPlay ? 1 : 0))
        }
        listeningLog = list
        savedLastTrackKey = key
        savedLastPositionSec = max(0, player.positionSec)
        listeningTickCount += 1
        if isNewPlay || listeningTickCount >= 1 {
            listeningTickCount = 0
            persistState()
        }
    }

    private func persistState() {
        let snap = snapshotPersistedState()
        let storeRef = store
        Task.detached(priority: .utility) {
            storeRef.saveState(snap)
        }
    }

    func coverURL(for fileName: String?) -> URL? {
        store.coverURL(for: fileName)
    }

    func scanLibrary() async {
        isScanning = true
        let scannedRaw = await LocalLibraryScanner.scanOfflineMusic()
        let scanned = applyOverrides(to: scannedRaw)
        let scannedKeys = Set(scanned.map { $0.relativeKey })

        if let cur = player.currentTrack, !scannedKeys.contains(cur.relativeKey) {
            player.stop()
            currentLyrics = []
        }

        var seen = Set<String>()
        var nextOrder: [String] = []
        for k in customTrackOrder where scannedKeys.contains(k) {
            if seen.insert(k).inserted { nextOrder.append(k) }
        }
        for t in scanned {
            if seen.insert(t.relativeKey).inserted { nextOrder.append(t.relativeKey) }
        }

        allTracks = scanned
        customTrackOrder = nextOrder
        isScanning = false

        if let cur = player.currentTrack {
            loadLyrics(for: cur.relativeKey)
        } else {
            maybeRestoreLastPlayback()
        }
    }

    func importFiles(_ urls: [URL]) {
        Task {
            let count = await Task.detached(priority: .userInitiated) {
                LocalLibraryScanner.importExternalAudioURLs(urls)
            }.value
            await scanLibrary()
            if count > 0 {
                syncIsError = false
                syncMessage = "Imported \(count) song\(count == 1 ? "" : "s") into your offline library!"
            }
        }
    }

    func sortedTracks(_ source: [Track], keepOriginalOrder: Bool = false) -> [Track] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let filtered: [Track] = q.isEmpty ? source : source.filter {
            $0.title.lowercased().contains(q)
                || $0.artist.lowercased().contains(q)
                || $0.album.lowercased().contains(q)
        }

        if keepOriginalOrder && sortMode == .custom {
            return filtered
        }

        let orderIdx = customOrderIndex
        switch sortMode {
        case .custom:
            return filtered.sorted { a, b in
                let ia = orderIdx[a.relativeKey] ?? Int.max
                let ib = orderIdx[b.relativeKey] ?? Int.max
                if ia != ib { return ia < ib }
                let aa = a.artist.lowercased(), ab = b.artist.lowercased()
                if aa != ab { return aa < ab }
                return a.title.lowercased() < b.title.lowercased()
            }
        case .name:
            return filtered.sorted { $0.title.lowercased() < $1.title.lowercased() }
        case .recent:
            return filtered.sorted { $0.dateAddedSec > $1.dateAddedSec }
        case .listenCount:
            let counts = listenCountsMap()
            var secByTrack: [String: Double] = [:]
            for e in listeningLog {
                secByTrack[e.trackKey, default: 0] += e.seconds
            }
            return filtered.sorted { a, b in
                let ca = counts[a.relativeKey] ?? 0
                let cb = counts[b.relativeKey] ?? 0
                if ca != cb { return ca > cb }
                let sa = secByTrack[a.relativeKey] ?? 0
                let sb = secByTrack[b.relativeKey] ?? 0
                if sa != sb { return sa > sb }
                return a.title.lowercased() < b.title.lowercased()
            }
        }
    }

    func listenCountsMap() -> [String: Int] {
        var agg: [String: (plays: Int, seconds: Double)] = [:]
        for entry in listeningLog {
            let prev = agg[entry.trackKey] ?? (0, 0)
            agg[entry.trackKey] = (prev.plays + entry.plays, prev.seconds + entry.seconds)
        }
        let trackByKey = Dictionary(uniqueKeysWithValues: allTracks.map { ($0.relativeKey, $0) })
        var result: [String: Int] = [:]
        for (key, pair) in agg {
            let count: Int
            if pair.plays > 0 {
                count = pair.plays
            } else if pair.seconds > 0 {
                let dur = max(30.0, trackByKey[key]?.durationSec ?? 180.0)
                count = max(1, Int(pair.seconds / dur))
            } else {
                count = 0
            }
            if count > 0 {
                result[key] = count
            }
        }
        return result
    }

    func orderedFolders() -> [(name: String, count: Int)] {
        var counts: [String: Int] = [:]
        for t in allTracks {
            counts[t.folderName, default: 0] += 1
        }
        var orderMap: [String: Int] = [:]
        for (i, name) in folderOrder.enumerated() {
            orderMap[name] = i
        }
        return counts
            .map { (name: $0.key, count: $0.value) }
            .sorted { a, b in
                let ia = orderMap[a.name] ?? Int.max
                let ib = orderMap[b.name] ?? Int.max
                if ia != ib { return ia < ib }
                return a.name.lowercased() < b.name.lowercased()
            }
    }

    func toggleFolderHidden(_ folderName: String) {
        if hiddenFolders.contains(folderName) {
            hiddenFolders.remove(folderName)
        } else {
            hiddenFolders.insert(folderName)
        }
        persistState()
    }

    func moveTrackCustomOrder(_ trackKey: String, delta: Int, displayedTracks: [Track]) {
        guard let idx = displayedTracks.firstIndex(where: { $0.relativeKey == trackKey }) else { return }
        let target = max(0, min(displayedTracks.count - 1, idx + delta))
        guard target != idx else { return }

        var subset = displayedTracks.map { $0.relativeKey }
        let moved = subset.remove(at: idx)
        subset.insert(moved, at: target)

        let subsetSet = Set(subset)
        let full = customTrackOrder.isEmpty ? allTracks.map { $0.relativeKey } : customTrackOrder
        var subIdx = 0
        var merged: [String] = []
        for k in full {
            if subsetSet.contains(k) {
                if subIdx < subset.count {
                    merged.append(subset[subIdx])
                    subIdx += 1
                }
            } else {
                merged.append(k)
            }
        }
        while subIdx < subset.count {
            merged.append(subset[subIdx])
            subIdx += 1
        }

        sortMode = .custom
        customTrackOrder = merged
        persistState()
    }

    func moveTrackInPlaylist(_ playlistId: String, trackKey: String, delta: Int) {
        guard let pIdx = playlists.firstIndex(where: { $0.id == playlistId }) else { return }
        var list = playlists[pIdx].trackKeys
        guard let idx = list.firstIndex(of: trackKey) else { return }
        let target = max(0, min(list.count - 1, idx + delta))
        guard target != idx else { return }
        let moved = list.remove(at: idx)
        list.insert(moved, at: target)
        playlists[pIdx].trackKeys = list
        sortMode = .custom
        persistState()
    }

    func moveFolderOrder(_ folderName: String, delta: Int) {
        var names = orderedFolders().map { $0.name }
        guard let idx = names.firstIndex(of: folderName) else { return }
        let target = max(0, min(names.count - 1, idx + delta))
        guard target != idx else { return }
        let moved = names.remove(at: idx)
        names.insert(moved, at: target)
        folderOrder = names
        persistState()
    }

    func movePlaylistOrder(_ playlistId: String, delta: Int) {
        guard let idx = playlists.firstIndex(where: { $0.id == playlistId }) else { return }
        let target = max(0, min(playlists.count - 1, idx + delta))
        guard target != idx else { return }
        let moved = playlists.remove(at: idx)
        playlists.insert(moved, at: target)
        persistState()
    }

    func toggleFavourite(_ relativeKey: String) {
        if favourites.contains(relativeKey) {
            favourites.remove(relativeKey)
        } else {
            favourites.insert(relativeKey)
        }
        persistState()
    }

    func createPlaylist(name: String, description: String, coverData: Data?) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let coverName = coverData.flatMap { store.saveCoverData($0, mime: "image/jpeg") }
        let pl = Playlist(
            id: UUID().uuidString,
            name: trimmed,
            description: description.trimmingCharacters(in: .whitespacesAndNewlines),
            coverFileName: coverName,
            trackKeys: []
        )
        playlists.append(pl)
        persistState()
    }

    func updatePlaylist(id: String, name: String, description: String, newCoverData: Data?, removeCover: Bool) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let idx = playlists.firstIndex(where: { $0.id == id }) else { return }
        playlists[idx].name = trimmed
        playlists[idx].description = description.trimmingCharacters(in: .whitespacesAndNewlines)
        if removeCover {
            playlists[idx].coverFileName = nil
        } else if let data = newCoverData, let saved = store.saveCoverData(data, mime: "image/jpeg") {
            playlists[idx].coverFileName = saved
        }
        persistState()
    }

    func addTracksToPlaylist(id: String, keys: [String]) {
        guard let idx = playlists.firstIndex(where: { $0.id == id }) else { return }
        var existing = playlists[idx].trackKeys
        for k in keys where !existing.contains(k) {
            existing.append(k)
        }
        playlists[idx].trackKeys = existing
        persistState()
    }

    func removeTrackFromPlaylist(id: String, key: String) {
        guard let idx = playlists.firstIndex(where: { $0.id == id }) else { return }
        playlists[idx].trackKeys.removeAll { $0 == key }
        persistState()
    }

    func deletePlaylist(id: String) {
        playlists.removeAll { $0.id == id }
        persistState()
    }

    // --- Embedded + Online Lyrics ---

    func loadLyrics(for relativeKey: String) {
        let savedLocal = localLyrics[relativeKey] ?? []
        guard let idx = allTracks.firstIndex(where: { $0.relativeKey == relativeKey }) else {
            currentLyrics = savedLocal
            return
        }
        let track = allTracks[idx]
        if track.lyricsLoaded {
            currentLyrics = mergeLyrics(embedded: track.lyricEntries, local: savedLocal)
            return
        }

        let url = track.fileURL
        let format = track.format
        Task {
            let embedded = await Task.detached(priority: .userInitiated) {
                EmbeddedTagReader.shared.readLyrics(from: url, format: format)
            }.value
            if let i = self.allTracks.firstIndex(where: { $0.relativeKey == relativeKey }) {
                self.allTracks[i].lyricsLoaded = true
                self.allTracks[i].lyricEntries = embedded
            }
            if self.player.currentTrack?.relativeKey == relativeKey {
                self.currentLyrics = self.mergeLyrics(embedded: embedded, local: self.localLyrics[relativeKey] ?? [])
            }
        }
    }

    private func mergeLyrics(embedded: [LyricEntry], local: [LyricEntry]) -> [LyricEntry] {
        if local.isEmpty { return embedded }
        var order: [String] = []
        var byLang: [String: LyricEntry] = [:]
        for e in embedded {
            let k = e.language.lowercased()
            if byLang[k] == nil { order.append(k) }
            byLang[k] = e
        }
        for e in local {
            let k = e.language.lowercased()
            if byLang[k] == nil { order.append(k) }
            byLang[k] = e
        }
        return order.compactMap { byLang[$0] }
    }

    func searchOnlineLyrics(for track: Track) {
        lyricsSearching = true
        lyricsSearchResults = []
        lyricsSearchError = nil

        Task {
            do {
                let res = try await OnlineLyricsClient.search(title: track.title, artist: track.artist)
                lyricsSearching = false
                lyricsSearchResults = res
                if res.isEmpty {
                    lyricsSearchError = "No lyrics found online for this song."
                }
            } catch {
                lyricsSearching = false
                lyricsSearchError = error.localizedDescription
            }
        }
    }

    func saveOnlineLyrics(for relativeKey: String, language: String, content: String) {
        let cleanLang = language.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Lyrics" : language.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanBody = content.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanBody.isEmpty else { return }

        var list = localLyrics[relativeKey] ?? []
        if let i = list.firstIndex(where: { $0.language.caseInsensitiveCompare(cleanLang) == .orderedSame }) {
            list[i] = LyricEntry(language: cleanLang, content: cleanBody)
        } else {
            list.append(LyricEntry(language: cleanLang, content: cleanBody))
        }
        localLyrics[relativeKey] = list
        let embedded = allTracks.first(where: { $0.relativeKey == relativeKey })?.lyricEntries ?? []
        if player.currentTrack?.relativeKey == relativeKey {
            currentLyrics = mergeLyrics(embedded: embedded, local: list)
        }
        persistState()
    }

    // --- Edit Song Details & Delete Song (Full Android Parity) ---

    func loadMergedLyricsForEditor(track: Track) async -> [LyricEntry] {
        let local = localLyrics[track.relativeKey] ?? []
        let embedded: [LyricEntry]
        if track.lyricsLoaded {
            embedded = track.lyricEntries
        } else {
            let url = track.fileURL
            let format = track.format
            embedded = await Task.detached(priority: .userInitiated) {
                EmbeddedTagReader.shared.readLyrics(from: url, format: format)
            }.value
        }
        return mergeLyrics(embedded: embedded, local: local)
    }

    func saveTrackDetails(
        relativeKey: String,
        title: String,
        artist: String,
        album: String,
        genre: String = "",
        newCoverData: Data?,
        removeCover: Bool,
        lyrics: [LyricEntry]
    ) {
        let existing = trackOverrides[relativeKey]
        let savedCoverName: String?
        if removeCover {
            savedCoverName = nil
        } else if let data = newCoverData {
            savedCoverName = store.saveCoverData(data, mime: "image/jpeg")
        } else {
            savedCoverName = existing?.coverFileName
        }

        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanArtist = artist.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanAlbum = album.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanGenre = genre.trimmingCharacters(in: .whitespacesAndNewlines)

        // Rename underlying audio file to "<Title>.<ext>" when title changed
        var finalKey = relativeKey
        var renamedURL: URL? = nil
        if let curTrack = allTracks.first(where: { $0.relativeKey == relativeKey }),
           !cleanTitle.isEmpty, cleanTitle != curTrack.title {
            let safeStem = cleanTitle
                .replacingOccurrences(of: #"[\\/:*?"<>|]"#, with: " ", options: .regularExpression)
                .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
                .trimmingCharacters(in: CharacterSet(charactersIn: " ."))
            if !safeStem.isEmpty {
                let ext = curTrack.fileURL.pathExtension.isEmpty ? "mp3" : curTrack.fileURL.pathExtension
                let dir = curTrack.fileURL.deletingLastPathComponent()
                var dest = dir.appendingPathComponent("\(safeStem).\(ext)")
                let fm = FileManager.default
                if dest.path != curTrack.fileURL.path {
                    if fm.fileExists(atPath: dest.path) {
                        var n = 2
                        while fm.fileExists(atPath: dest.path) && n < 500 {
                            dest = dir.appendingPathComponent("\(safeStem) (\(n)).\(ext)")
                            n += 1
                        }
                    }
                    if (try? fm.moveItem(at: curTrack.fileURL, to: dest)) != nil {
                        renamedURL = dest
                        finalKey = "\(curTrack.folderName)/\(dest.lastPathComponent)"
                    }
                }
            }
        }

        if finalKey != relativeKey {
            trackOverrides.removeValue(forKey: relativeKey)
            localLyrics.removeValue(forKey: relativeKey)
            if favourites.remove(relativeKey) != nil {
                favourites.insert(finalKey)
            }
            playlists = playlists.map { pl in
                var copy = pl
                copy.trackKeys = copy.trackKeys.map { $0 == relativeKey ? finalKey : $0 }
                return copy
            }
            customTrackOrder = customTrackOrder.map { $0 == relativeKey ? finalKey : $0 }
            listeningLog = listeningLog.map { entry in
                var copy = entry
                if copy.trackKey == relativeKey { copy.trackKey = finalKey }
                return copy
            }
            if savedLastTrackKey == relativeKey {
                savedLastTrackKey = finalKey
            }
        }

        trackOverrides[finalKey] = TrackDetailsOverride(
            title: cleanTitle,
            artist: cleanArtist,
            album: cleanAlbum,
            genre: cleanGenre.isEmpty ? nil : cleanGenre,
            coverFileName: savedCoverName
        )

        let cleanedLyrics = lyrics.filter { !$0.content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        if cleanedLyrics.isEmpty {
            localLyrics.removeValue(forKey: finalKey)
        } else {
            localLyrics[finalKey] = cleanedLyrics
        }

        let coverURL = savedCoverName.flatMap { store.coverURL(for: $0) }
        allTracks = allTracks.map { t in
            guard t.relativeKey == relativeKey else { return t }
            return Track(
                fileURL: renamedURL ?? t.fileURL,
                relativeKey: finalKey,
                folderName: t.folderName,
                title: cleanTitle.isEmpty ? t.title : cleanTitle,
                artist: cleanArtist.isEmpty ? "Unknown Artist" : cleanArtist,
                album: cleanAlbum.isEmpty ? "Unknown Album" : cleanAlbum,
                genre: cleanGenre,
                durationSec: t.durationSec,
                dateAddedSec: t.dateAddedSec,
                sizeBytes: t.sizeBytes,
                format: t.format,
                customCoverURL: coverURL,
                lyricsLoaded: true,
                lyricEntries: cleanedLyrics
            )
        }

        if player.currentTrack?.relativeKey == relativeKey || player.currentTrack?.relativeKey == finalKey {
            currentLyrics = cleanedLyrics
        }
        persistState()
    }

    func deleteTrack(_ track: Track) {
        if player.currentTrack?.relativeKey == track.relativeKey {
            player.stop()
            currentLyrics = []
        }
        try? FileManager.default.removeItem(at: track.fileURL)
        allTracks.removeAll { $0.relativeKey == track.relativeKey }
        favourites.remove(track.relativeKey)
        playlists = playlists.map { pl in
            var copy = pl
            copy.trackKeys.removeAll { $0 == track.relativeKey }
            return copy
        }
        customTrackOrder.removeAll { $0 == track.relativeKey }
        localLyrics.removeValue(forKey: track.relativeKey)
        trackOverrides.removeValue(forKey: track.relativeKey)
        persistState()
    }

    // --- In-App Update Notification ---

    func checkForUpdates(manual: Bool = false) async {
        if manual {
            checkingUpdate = true
            updateStatusMessage = nil
        }
        defer { checkingUpdate = false }

        guard let apiURL = URL(string: "https://api.github.com/repos/Hamzahxvi/hamzahxvi-music-player/releases/latest") else {
            return
        }
        var req = URLRequest(url: apiURL)
        req.timeoutInterval = 8
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("hamzahxvi-music-player-ios", forHTTPHeaderField: "User-Agent")

        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                if manual { updateStatusMessage = "Could not reach GitHub Releases." }
                return
            }
            guard let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
            let body = obj["body"] as? String ?? ""
            let localBuild = Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1") ?? 1

            let remoteBuild = Self.extractInt(pattern: #"ios_build_number:\s*(\d+)"#, in: body)
            guard let remoteBuild, remoteBuild > localBuild else {
                availableUpdate = nil
                if manual { updateStatusMessage = "You're already on the latest version." }
                return
            }

            let remoteVersion = Self.extractString(pattern: #"ios_version_name:\s*([^\s\r\n]+)"#, in: body) ?? "build \(remoteBuild)"
            var dlURL = URL(string: "https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-ios.ipa")!
            if let assets = obj["assets"] as? [[String: Any]] {
                for a in assets {
                    if let name = a["name"] as? String, name.lowercased().hasSuffix(".ipa"),
                       let raw = a["browser_download_url"] as? String, let parsed = URL(string: raw) {
                        dlURL = parsed
                        break
                    }
                }
            }

            availableUpdate = AppUpdateInfo(
                buildNumber: remoteBuild,
                versionName: remoteVersion,
                downloadURL: dlURL,
                releaseNotes: body
            )
            updateStatusMessage = "New version v\(remoteVersion) is available!"
        } catch {
            if manual {
                updateStatusMessage = "Update check failed: \(error.localizedDescription)"
            }
        }
    }

    func dismissUpdateBanner() {
        availableUpdate = nil
    }

    private static func extractInt(pattern: String, in text: String) -> Int? {
        guard let str = extractString(pattern: pattern, in: text) else { return nil }
        return Int(str)
    }

    private static func extractString(pattern: String, in text: String) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]),
              let match = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
              match.numberOfRanges > 1,
              let range = Range(match.range(at: 1), in: text) else {
            return nil
        }
        return String(text[range])
    }

    // --- 1-Tap Wi-Fi Sync with Windows PC ---

    private var subnetScanTask: Task<Void, Never>? = nil

    func startPcDiscovery(forceRescan: Bool = false) {
        if forceRescan {
            discovery.stop()
            subnetScanTask?.cancel()
        }
        let handleFound: @MainActor (DiscoveredPc) -> Void = { [weak self] pc in
            guard let self else { return }
            self.discoveredPcs.removeAll { $0.ip == pc.ip }
            self.discoveredPcs.insert(pc, at: 0)
        }
        discovery.start { pc in
            Task { @MainActor in handleFound(pc) }
        }
        let pref = lastWifiIp.trimmingCharacters(in: .whitespacesAndNewlines)
        subnetScanTask?.cancel()
        subnetScanTask = Task {
            await WifiSyncClient.scanSubnetForPcs(preferredIp: pref.isEmpty ? nil : pref, onFound: handleFound)
        }
    }

    func stopPcDiscovery() {
        discovery.stop()
        subnetScanTask?.cancel()
        subnetScanTask = nil
    }

    func syncFromWindowsPc(ip: String, port: Int, pin: String) {
        let (cleanIp, effectivePort) = WifiSyncClient.parseHostAndPort(ip, fallbackPort: port)
        let cleanPin = pin.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanIp.isEmpty, cleanPin.count >= 4 else {
            syncIsError = true
            syncMessage = "Tap your PC (or enter its IP) and enter the 4-digit code shown on Windows."
            return
        }

        lastWifiIp = cleanIp
        lastWifiPin = cleanPin
        persistState()

        syncMessage = nil
        syncIsError = false
        wifiSyncProgress = WifiSyncProgress(active: true, message: "Connecting to \(cleanIp):\(effectivePort)...", completed: 0, total: 1)

        Task {
            do {
                let res = try await WifiSyncClient.syncFromWindowsPc(
                    ip: cleanIp,
                    port: effectivePort,
                    pin: cleanPin,
                    existingTracks: allTracks
                ) { [weak self] msg, done, total in
                    self?.wifiSyncProgress = WifiSyncProgress(active: true, message: msg, completed: done, total: total)
                }

                await scanLibrary()
                let (merged, summary) = store.importSyncBundle(
                    res.manifest.bundle,
                    tracks: allTracks,
                    currentState: snapshotPersistedState()
                )
                store.saveState(merged)
                applyPersistedState(merged)

                wifiSyncProgress = WifiSyncProgress(active: false)
                syncIsError = false
                var parts: [String] = ["Synced with \(res.manifest.pcName)!"]
                if res.downloadedCount > 0 { parts.append("\(res.downloadedCount) new songs saved offline.") }
                if res.skippedCount > 0 { parts.append("\(res.skippedCount) already up to date.") }
                parts.append("\(summary.playlistsMerged) playlists & \(summary.favouritesRestored) favourites synced.")
                if res.failedCount > 0 { parts.append("(\(res.failedCount) failed)") }
                syncMessage = parts.joined(separator: " ")
            } catch {
                wifiSyncProgress = WifiSyncProgress(active: false)
                syncIsError = true
                syncMessage = error.localizedDescription
            }
        }
    }

    func pushChangesToWindowsPc(ip: String, port: Int, pin: String) {
        let (cleanIp, effectivePort) = WifiSyncClient.parseHostAndPort(ip, fallbackPort: port)
        let cleanPin = pin.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanIp.isEmpty, cleanPin.count >= 4 else {
            syncIsError = true
            syncMessage = "Select your PC and enter the 4-digit code first."
            return
        }

        wifiSyncProgress = WifiSyncProgress(active: true, message: "Sending playlists & favourites to PC...", completed: 0, total: 1)
        syncMessage = nil

        Task {
            do {
                let data = try store.exportSyncJSON(state: snapshotPersistedState(), tracks: allTracks)
                try await WifiSyncClient.pushBundleToWindowsPc(ip: cleanIp, port: effectivePort, pin: cleanPin, bundleData: data)
                wifiSyncProgress = WifiSyncProgress(active: false)
                syncIsError = false
                syncMessage = "Sent your iPhone's playlists, favourites & custom order to Windows!"
            } catch {
                wifiSyncProgress = WifiSyncProgress(active: false)
                syncIsError = true
                syncMessage = error.localizedDescription
            }
        }
    }

    func importSyncJSONFile(_ url: URL) {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        do {
            let data = try Data(contentsOf: url)
            let (nextState, res) = try store.importSyncJSON(data, tracks: allTracks, currentState: snapshotPersistedState())
            store.saveState(nextState)
            applyPersistedState(nextState)
            syncIsError = false
            syncMessage = "Imported \(res.playlistsMerged) playlists, \(res.favouritesRestored) favourites, \(res.tracksMatched) songs matched."
        } catch {
            syncIsError = true
            syncMessage = "Import failed: \(error.localizedDescription)"
        }
    }

    func exportSyncJSONToDocuments() {
        do {
            let data = try store.exportSyncJSON(state: snapshotPersistedState(), tracks: allTracks)
            let outURL = LocalLibraryScanner.documentsDirectory.appendingPathComponent("hamzahxvi-sync.json")
            try data.write(to: outURL, options: .atomic)
            syncIsError = false
            syncMessage = "Saved hamzahxvi-sync.json in Files → On My iPhone → hamzahxvi music player!"
        } catch {
            syncIsError = true
            syncMessage = "Export failed: \(error.localizedDescription)"
        }
    }
}
