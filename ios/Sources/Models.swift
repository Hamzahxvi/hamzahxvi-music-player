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
    var genre: String = ""
    let durationSec: Double
    let dateAddedSec: Double
    let sizeBytes: Int64
    let format: String
    var customCoverURL: URL? = nil
    var lyricsLoaded: Bool = false
    var lyricEntries: [LyricEntry] = []
}

struct TrackDetailsOverride: Codable, Equatable {
    var title: String?
    var artist: String?
    var album: String?
    var genre: String? = nil
    var coverFileName: String?
}

struct ListeningEntry: Codable, Equatable {
    var dayKey: String // YYYY-MM-DD
    var trackKey: String
    var seconds: Double
    var plays: Int
}

struct AppUpdateInfo: Equatable {
    let buildNumber: Int
    let versionName: String
    let downloadURL: URL
    let releaseNotes: String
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
    case listenCount = "Listen Count"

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
    var trackOverrides: [String: TrackDetailsOverride] = [:]
    var themeId: String = "black"
    var showDockLabels: Bool = true
    var listeningLog: [ListeningEntry] = []
    var lastWifiIp: String = ""
    var lastWifiPin: String = ""
    var lastTrackKey: String? = nil
    var lastPositionSec: Double = 0
    var lastQueueKeys: [String] = []
    var lastShuffle: Bool = false
    var lastRepeatMode: String = "off"

    init(
        favourites: [String] = [],
        playlists: [Playlist] = [],
        customTrackOrder: [String] = [],
        folderOrder: [String] = [],
        hiddenFolders: [String] = [],
        localLyrics: [String: [LyricEntry]] = [:],
        trackOverrides: [String: TrackDetailsOverride] = [:],
        themeId: String = "black",
        showDockLabels: Bool = true,
        listeningLog: [ListeningEntry] = [],
        lastWifiIp: String = "",
        lastWifiPin: String = "",
        lastTrackKey: String? = nil,
        lastPositionSec: Double = 0,
        lastQueueKeys: [String] = [],
        lastShuffle: Bool = false,
        lastRepeatMode: String = "off"
    ) {
        self.favourites = favourites
        self.playlists = playlists
        self.customTrackOrder = customTrackOrder
        self.folderOrder = folderOrder
        self.hiddenFolders = hiddenFolders
        self.localLyrics = localLyrics
        self.trackOverrides = trackOverrides
        self.themeId = themeId
        self.showDockLabels = showDockLabels
        self.listeningLog = listeningLog
        self.lastWifiIp = lastWifiIp
        self.lastWifiPin = lastWifiPin
        self.lastTrackKey = lastTrackKey
        self.lastPositionSec = lastPositionSec
        self.lastQueueKeys = lastQueueKeys
        self.lastShuffle = lastShuffle
        self.lastRepeatMode = lastRepeatMode
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        favourites = try c.decodeIfPresent([String].self, forKey: .favourites) ?? []
        playlists = try c.decodeIfPresent([Playlist].self, forKey: .playlists) ?? []
        customTrackOrder = try c.decodeIfPresent([String].self, forKey: .customTrackOrder) ?? []
        folderOrder = try c.decodeIfPresent([String].self, forKey: .folderOrder) ?? []
        hiddenFolders = try c.decodeIfPresent([String].self, forKey: .hiddenFolders) ?? []
        localLyrics = try c.decodeIfPresent([String: [LyricEntry]].self, forKey: .localLyrics) ?? [:]
        trackOverrides = try c.decodeIfPresent([String: TrackDetailsOverride].self, forKey: .trackOverrides) ?? [:]
        themeId = try c.decodeIfPresent(String.self, forKey: .themeId) ?? "black"
        showDockLabels = try c.decodeIfPresent(Bool.self, forKey: .showDockLabels) ?? true
        listeningLog = try c.decodeIfPresent([ListeningEntry].self, forKey: .listeningLog) ?? []
        lastWifiIp = try c.decodeIfPresent(String.self, forKey: .lastWifiIp) ?? ""
        lastWifiPin = try c.decodeIfPresent(String.self, forKey: .lastWifiPin) ?? ""
        lastTrackKey = try c.decodeIfPresent(String.self, forKey: .lastTrackKey)
        lastPositionSec = try c.decodeIfPresent(Double.self, forKey: .lastPositionSec) ?? 0
        lastQueueKeys = try c.decodeIfPresent([String].self, forKey: .lastQueueKeys) ?? []
        lastShuffle = try c.decodeIfPresent(Bool.self, forKey: .lastShuffle) ?? false
        lastRepeatMode = try c.decodeIfPresent(String.self, forKey: .lastRepeatMode) ?? "off"
    }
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
