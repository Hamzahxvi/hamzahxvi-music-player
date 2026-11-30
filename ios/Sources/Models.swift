import Foundation

struct LyricEntry: Codable, Equatable, Hashable, Identifiable {
    var id: String { language.lowercased() }
    var language: String
    var content: String
}

struct Track: Identifiable, Hashable {
    var id: String { relativeKey }
    let fileURL: URL
    let relativeKey: String
    let folderName: String
    let title: String
    let artist: String
    let album: String
    let durationSec: Double
    let dateAddedSec: Double
    let sizeBytes: Int64
    let format: String
    var lyricsLoaded: Bool = false
    var lyricEntries: [LyricEntry] = []
}

struct Playlist: Codable, Identifiable, Equatable, Hashable {
    var id: String
    var name: String
    var description: String
    var coverFileName: String?
    var trackKeys: [String]
}

enum SortMode: String, CaseIterable, Identifiable {
    case custom = "Custom Order"
    case name = "Name"
    case recent = "Recently Added"

    var id: String { rawValue }
}

enum RepeatMode: String, Codable {
    case off
    case all
    case one
}

struct SyncPlaylistDto: Codable {
    var name: String
    var description: String
    var coverBase64: String?
    var coverMime: String?
    var trackKeys: [String]

    init(
        name: String,
        description: String = "",
        coverBase64: String? = nil,
        coverMime: String? = nil,
        trackKeys: [String] = []
    ) {
        self.name = name
        self.description = description
        self.coverBase64 = coverBase64
        self.coverMime = coverMime
        self.trackKeys = trackKeys
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        name = try c.decode(String.self, forKey: .name)
        description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        coverBase64 = try c.decodeIfPresent(String.self, forKey: .coverBase64)
        coverMime = try c.decodeIfPresent(String.self, forKey: .coverMime)
        trackKeys = try c.decodeIfPresent([String].self, forKey: .trackKeys) ?? []
    }
}

struct SyncBundleDto: Codable {
    var version: Int
    var exportedAt: Int64
    var favourites: [String]
    var playlists: [SyncPlaylistDto]
    var customTrackOrder: [String]

    init(
        version: Int = 1,
        exportedAt: Int64 = 0,
        favourites: [String] = [],
        playlists: [SyncPlaylistDto] = [],
        customTrackOrder: [String] = []
    ) {
        self.version = version
        self.exportedAt = exportedAt
        self.favourites = favourites
        self.playlists = playlists
        self.customTrackOrder = customTrackOrder
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = try c.decodeIfPresent(Int.self, forKey: .version) ?? 1
        exportedAt = try c.decodeIfPresent(Int64.self, forKey: .exportedAt) ?? 0
        favourites = try c.decodeIfPresent([String].self, forKey: .favourites) ?? []
        playlists = try c.decodeIfPresent([SyncPlaylistDto].self, forKey: .playlists) ?? []
        customTrackOrder = try c.decodeIfPresent([String].self, forKey: .customTrackOrder) ?? []
    }
}

struct PersistedLibraryState: Codable {
    var favourites: [String] = []
    var playlists: [Playlist] = []
    var customTrackOrder: [String] = []
    var folderOrder: [String] = []
    var hiddenFolders: [String] = []
    var localLyrics: [String: [LyricEntry]] = [:]
    var lastWifiIp: String = ""
    var lastWifiPin: String = ""
}

struct SyncImportResult {
    let playlistsMerged: Int
    let favouritesRestored: Int
    let tracksMatched: Int
    let tracksUnmatched: Int
}

struct DiscoveredPc: Identifiable, Equatable {
    var id: String { ip }
    let ip: String
    let port: Int
    let pcName: String
    let trackCount: Int
    let lastSeen: Date
}

struct WifiTrackEntryDto: Codable {
    let relativeKey: String
    let folderName: String
    let fileName: String
    let size: Int64
    let modifiedMs: Int64
}

struct WifiManifestDto: Codable {
    let pcName: String
    let tracks: [WifiTrackEntryDto]
    let bundle: SyncBundleDto
}

struct WifiSyncProgress {
    var active: Bool = false
    var message: String = ""
    var completed: Int = 0
    var total: Int = 0
}

struct OnlineLyricResult: Identifiable {
    let id: Int64
    let trackName: String
    let artistName: String
    let albumName: String
    let durationSecs: Double
    let detectedLanguage: String
    let lyrics: String
}
