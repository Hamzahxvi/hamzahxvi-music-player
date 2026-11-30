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
            self?.loadLyrics(for: track.relativeKey)
        }
        Task { await scanLibrary() }
    }

    private func applyPersistedState(_ state: PersistedLibraryState) {
        favourites = Set(state.favourites)
        playlists = state.playlists
        customTrackOrder = state.customTrackOrder
        folderOrder = state.folderOrder
        hiddenFolders = Set(state.hiddenFolders)
        localLyrics = state.localLyrics
        lastWifiIp = state.lastWifiIp
        lastWifiPin = state.lastWifiPin
    }

    private func snapshotPersistedState() -> PersistedLibraryState {
        PersistedLibraryState(
            favourites: Array(favourites),
            playlists: playlists,
            customTrackOrder: customTrackOrder,
            folderOrder: folderOrder,
            hiddenFolders: Array(hiddenFolders),
            localLyrics: localLyrics,
            lastWifiIp: lastWifiIp,
            lastWifiPin: lastWifiPin
        )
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
        let scanned = await LocalLibraryScanner.scanOfflineMusic()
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
        }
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

    // --- 1-Tap Wi-Fi Sync with Windows PC ---

    func startPcDiscovery() {
        discovery.start { [weak self] pc in
            guard let self else { return }
            self.discoveredPcs.removeAll { $0.ip == pc.ip }
            self.discoveredPcs.insert(pc, at: 0)
        }
    }

    func stopPcDiscovery() {
        discovery.stop()
    }

    func syncFromWindowsPc(ip: String, port: Int, pin: String) {
        let cleanIp = ip.trimmingCharacters(in: .whitespacesAndNewlines)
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
        wifiSyncProgress = WifiSyncProgress(active: true, message: "Connecting to \(cleanIp)...", completed: 0, total: 1)

        Task {
            do {
                let res = try await WifiSyncClient.syncFromWindowsPc(
                    ip: cleanIp,
                    port: port,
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
        let cleanIp = ip.trimmingCharacters(in: .whitespacesAndNewlines)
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
                try await WifiSyncClient.pushBundleToWindowsPc(ip: cleanIp, port: port, pin: cleanPin, bundleData: data)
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
