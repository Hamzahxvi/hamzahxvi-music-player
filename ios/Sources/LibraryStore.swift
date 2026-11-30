import CryptoKit
import Foundation

final class LibraryStore {
    private let fm = FileManager.default
    private let encoder: JSONEncoder = {
        let e = JSONEncoder()
        e.outputFormatting = [.prettyPrinted, .sortedKeys]
        return e
    }()
    private let decoder = JSONDecoder()

    private var appSupportDir: URL {
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        let dir = base.appendingPathComponent("hamzahxvi", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    private var stateFileURL: URL {
        appSupportDir.appendingPathComponent("library_state.json")
    }

    private var coversDir: URL {
        let dir = appSupportDir.appendingPathComponent("playlist_covers", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    func loadState() -> PersistedLibraryState {
        guard let data = try? Data(contentsOf: stateFileURL),
              let state = try? decoder.decode(PersistedLibraryState.self, from: data) else {
            return PersistedLibraryState()
        }
        return state
    }

    func saveState(_ state: PersistedLibraryState) {
        if let data = try? encoder.encode(state) {
            try? data.write(to: stateFileURL, options: .atomic)
        }
    }

    func coverURL(for fileName: String?) -> URL? {
        guard let name = fileName, !name.isEmpty else { return nil }
        let url = coversDir.appendingPathComponent(name)
        return fm.fileExists(atPath: url.path) ? url : nil
    }

    func saveCoverData(_ data: Data, mime: String? = nil) -> String? {
        guard !data.isEmpty else { return nil }
        let digest = SHA256.hash(data: data)
        let hex = digest.prefix(16).map { String(format: "%02x", $0) }.joined()
        let ext: String
        if let m = mime?.lowercased(), m.contains("png") {
            ext = "png"
        } else if let m = mime?.lowercased(), m.contains("gif") {
            ext = "gif"
        } else {
            ext = "jpg"
        }
        let fileName = "\(hex).\(ext)"
        let outURL = coversDir.appendingPathComponent(fileName)
        if !fm.fileExists(atPath: outURL.path) {
            try? data.write(to: outURL, options: .atomic)
        }
        return fileName
    }

    func importSyncBundle(
        _ bundle: SyncBundleDto,
        tracks: [Track],
        currentState: PersistedLibraryState
    ) -> (PersistedLibraryState, SyncImportResult) {
        Self.mergeSyncBundle(
            bundle: bundle,
            tracks: tracks,
            currentState: currentState,
            saveCover: { b64, mime in
                guard let raw = Data(base64Encoded: b64, options: .ignoreUnknownCharacters) else { return nil }
                return self.saveCoverData(raw, mime: mime)
            }
        )
    }

    func importSyncJSON(
        _ data: Data,
        tracks: [Track],
        currentState: PersistedLibraryState
    ) throws -> (PersistedLibraryState, SyncImportResult) {
        let bundle = try decoder.decode(SyncBundleDto.self, from: data)
        return importSyncBundle(bundle, tracks: tracks, currentState: currentState)
    }

    func exportSyncJSON(state: PersistedLibraryState, tracks: [Track]) throws -> Data {
        let validKeys = Set(tracks.map { $0.relativeKey })
        var seen = Set<String>()
        var ordered: [String] = []
        for k in state.customTrackOrder where validKeys.contains(k) {
            if seen.insert(k).inserted { ordered.append(k) }
        }
        for t in tracks {
            if seen.insert(t.relativeKey).inserted { ordered.append(t.relativeKey) }
        }

        let playlists: [SyncPlaylistDto] = state.playlists.map { pl in
            var b64: String? = nil
            var mime: String? = nil
            if let url = coverURL(for: pl.coverFileName),
               let bytes = try? Data(contentsOf: url), !bytes.isEmpty {
                b64 = bytes.base64EncodedString()
                switch url.pathExtension.lowercased() {
                case "png": mime = "image/png"
                case "gif": mime = "image/gif"
                default: mime = "image/jpeg"
                }
            }
            return SyncPlaylistDto(
                name: pl.name,
                description: pl.description,
                coverBase64: b64,
                coverMime: mime,
                trackKeys: pl.trackKeys
            )
        }

        let bundle = SyncBundleDto(
            version: 1,
            exportedAt: Int64(Date().timeIntervalSince1970),
            favourites: state.favourites,
            playlists: playlists,
            customTrackOrder: ordered
        )
        return try encoder.encode(bundle)
    }

    static func mergeSyncBundle(
        bundle: SyncBundleDto,
        tracks: [Track],
        currentState: PersistedLibraryState,
        saveCover: (String, String?) -> String? = { _, _ in nil }
    ) -> (PersistedLibraryState, SyncImportResult) {
        var exactMap: [String: String] = [:]
        var fnameCounts: [String: Int] = [:]
        var fnameMap: [String: String] = [:]

        for t in tracks {
            let norm = t.relativeKey.replacingOccurrences(of: "\\", with: "/").lowercased()
            exactMap[norm] = t.relativeKey
            let fname = norm.components(separatedBy: "/").last ?? norm
            fnameCounts[fname, default: 0] += 1
            fnameMap[fname] = t.relativeKey
        }

        func resolveKey(_ raw: String) -> String? {
            let norm = raw.replacingOccurrences(of: "\\", with: "/").lowercased()
            if let hit = exactMap[norm] { return hit }
            let fname = norm.components(separatedBy: "/").last ?? norm
            if fnameCounts[fname] == 1 {
                return fnameMap[fname]
            }
            return nil
        }

        var matchedKeys = Set<String>()
        var unmatchedKeys = Set<String>()

        // 1. Merge favourites
        var favSet = Set(currentState.favourites)
        var favList = currentState.favourites
        var favRestored = 0
        for rawKey in bundle.favourites {
            if let resolved = resolveKey(rawKey) {
                matchedKeys.insert(resolved)
                if favSet.insert(resolved).inserted {
                    favList.append(resolved)
                    favRestored += 1
                }
            } else {
                unmatchedKeys.insert(rawKey)
            }
        }

        // 2. Merge playlists by name
        var existingByName: [String: Playlist] = [:]
        for pl in currentState.playlists {
            existingByName[pl.name.lowercased()] = pl
        }
        var mergedPlaylists: [Playlist] = []
        var playlistsMerged = 0

        for sp in bundle.playlists {
            let existing = existingByName.removeValue(forKey: sp.name.lowercased())
            let coverName = sp.coverBase64.flatMap { saveCover($0, sp.coverMime) } ?? existing?.coverFileName

            var resolvedTracks: [String] = []
            var seenInPl = Set<String>()
            for k in sp.trackKeys {
                if let resolved = resolveKey(k) {
                    matchedKeys.insert(resolved)
                    if seenInPl.insert(resolved).inserted {
                        resolvedTracks.append(resolved)
                    }
                } else {
                    unmatchedKeys.insert(k)
                }
            }
            if let localExisting = existing {
                for localK in localExisting.trackKeys where seenInPl.insert(localK).inserted {
                    resolvedTracks.append(localK)
                }
            }

            mergedPlaylists.append(
                Playlist(
                    id: existing?.id ?? UUID().uuidString,
                    name: sp.name,
                    description: sp.description,
                    coverFileName: coverName,
                    trackKeys: resolvedTracks
                )
            )
            playlistsMerged += 1
        }
        for remaining in currentState.playlists where existingByName[remaining.name.lowercased()] != nil {
            mergedPlaylists.append(remaining)
        }

        // 3. Apply custom track order
        var newOrder: [String] = []
        var seenOrder = Set<String>()
        for k in bundle.customTrackOrder {
            if let resolved = resolveKey(k) {
                matchedKeys.insert(resolved)
                if seenOrder.insert(resolved).inserted {
                    newOrder.append(resolved)
                }
            } else {
                unmatchedKeys.insert(k)
            }
        }
        for t in tracks {
            if seenOrder.insert(t.relativeKey).inserted {
                newOrder.append(t.relativeKey)
            }
        }

        var nextState = currentState
        nextState.favourites = favList
        nextState.playlists = mergedPlaylists
        nextState.customTrackOrder = newOrder

        return (
            nextState,
            SyncImportResult(
                playlistsMerged: playlistsMerged,
                favouritesRestored: favRestored,
                tracksMatched: matchedKeys.count,
                tracksUnmatched: unmatchedKeys.count
            )
        )
    }
}
