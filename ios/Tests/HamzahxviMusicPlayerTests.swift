import XCTest
@testable import HamzahxviMusicPlayer

final class HamzahxviMusicPlayerTests: XCTestCase {
    func testMultiLanguageLyricsParsing() {
        let raw = """
        === [Japanese] ===
        光の旋律
        空に響く

        === [English] ===
        Melody of light
        Resonating in the sky
        """
        let entries = LyricsParser.parse(raw)
        XCTAssertEqual(entries.count, 2)
        XCTAssertEqual(entries[0].language, "Japanese")
        XCTAssertTrue(entries[0].content.contains("光の旋律"))
        XCTAssertEqual(entries[1].language, "English")
        XCTAssertTrue(entries[1].content.contains("Melody of light"))
    }

    func testId3v2UsltUtf8Extraction() {
        let lyrics = "=== [Japanese] ===\n光の旋律"
        var payload: [UInt8] = [3] // UTF-8
        payload.append(contentsOf: "jpn".utf8)
        payload.append(0) // empty description null terminator
        payload.append(contentsOf: lyrics.utf8)

        let frameSize = payload.count
        let tagBodySize = 10 + frameSize
        var id3: [UInt8] = Array("ID3".utf8)
        id3.append(contentsOf: [3, 0, 0])
        id3.append(UInt8((tagBodySize >> 21) & 0x7F))
        id3.append(UInt8((tagBodySize >> 14) & 0x7F))
        id3.append(UInt8((tagBodySize >> 7) & 0x7F))
        id3.append(UInt8(tagBodySize & 0x7F))
        id3.append(contentsOf: "USLT".utf8)
        id3.append(UInt8((frameSize >> 24) & 0xFF))
        id3.append(UInt8((frameSize >> 16) & 0xFF))
        id3.append(UInt8((frameSize >> 8) & 0xFF))
        id3.append(UInt8(frameSize & 0xFF))
        id3.append(contentsOf: [0, 0])
        id3.append(contentsOf: payload)

        let extracted = EmbeddedTagReader.shared.parseId3v2Lyrics(id3)
        XCTAssertEqual(extracted, lyrics)
    }

    func testWifiDiscoveryBeaconAndLanguageDetection() {
        let pc = WifiSyncClient.parseDiscoveryBeacon("HAMZAHXVI_SYNC|192.168.1.42|48521|HAMZAH-PC|16")
        XCTAssertNotNil(pc)
        XCTAssertEqual(pc?.ip, "192.168.1.42")
        XCTAssertEqual(pc?.port, 48521)
        XCTAssertEqual(pc?.pcName, "HAMZAH-PC")
        XCTAssertEqual(pc?.trackCount, 16)

        XCTAssertEqual(OnlineLyricsClient.detectLanguageLabel("光の旋律が空に響くよ"), "Japanese")
        XCTAssertEqual(OnlineLyricsClient.detectLanguageLabel("Melody of light in the sky"), "English")
    }

    func testWindowsSyncBundleMerge() {
        let track = Track(
            fileURL: URL(fileURLWithPath: "/tmp/Japanese/Never Ending.mp3"),
            relativeKey: "Japanese/Never Ending.mp3",
            folderName: "Japanese",
            title: "Never Ending",
            artist: "Kalafina",
            album: "After Eden",
            durationSec: 263,
            dateAddedSec: 1_700_000_000,
            sizeBytes: 9_000_000,
            format: "MP3"
        )

        let bundle = SyncBundleDto(
            version: 1,
            exportedAt: 1_700_000_000,
            favourites: ["Japanese/Never Ending.mp3"],
            playlists: [
                SyncPlaylistDto(
                    name: "Kalafina Favs",
                    description: "Synced from Windows",
                    trackKeys: ["Japanese/Never Ending.mp3"]
                )
            ],
            customTrackOrder: ["Japanese/Never Ending.mp3"]
        )

        let (state, result) = LibraryStore.mergeSyncBundle(
            bundle: bundle,
            tracks: [track],
            currentState: PersistedLibraryState()
        )
        XCTAssertEqual(result.favouritesRestored, 1)
        XCTAssertEqual(result.playlistsMerged, 1)
        XCTAssertEqual(result.tracksMatched, 1)
        XCTAssertEqual(result.tracksUnmatched, 0)
        XCTAssertEqual(state.favourites, ["Japanese/Never Ending.mp3"])
        XCTAssertEqual(state.playlists.first?.name, "Kalafina Favs")
    }
}
