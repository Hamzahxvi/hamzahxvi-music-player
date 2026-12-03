import AVFoundation
import Foundation

enum LocalLibraryScanner {
    static let supportedExtensions: Set<String> = ["mp3", "flac", "wav", "m4a", "aac", "ogg"]

    static var documentsDirectory: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }

    static var musicRootDirectory: URL {
        let dir = documentsDirectory.appendingPathComponent("Music", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func sanitizeFolderName(_ name: String) -> String {
        let bad = CharacterSet(charactersIn: "\\/:*?\"<>|")
        let cleaned = name.components(separatedBy: bad).joined(separator: "_")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return cleaned.isEmpty ? "Music" : cleaned
    }

    static func destinationURL(folderName: String, fileName: String) -> URL {
        let cleanFolder = sanitizeFolderName(folderName)
        let targetDir: URL
        if cleanFolder.caseInsensitiveCompare("Music") == .orderedSame {
            targetDir = musicRootDirectory
        } else {
            targetDir = musicRootDirectory.appendingPathComponent(cleanFolder, isDirectory: true)
        }
        try? FileManager.default.createDirectory(at: targetDir, withIntermediateDirectories: true)
        return targetDir.appendingPathComponent(fileName)
    }

    static func importExternalAudioURLs(_ urls: [URL], intoFolder folderName: String = "Imported") -> Int {
        var imported = 0
        let fm = FileManager.default
        for url in urls {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let ext = url.pathExtension.lowercased()
            guard supportedExtensions.contains(ext) else { continue }
            let dest = destinationURL(folderName: folderName, fileName: url.lastPathComponent)
            do {
                if fm.fileExists(atPath: dest.path) {
                    try fm.removeItem(at: dest)
                }
                try fm.copyItem(at: url, to: dest)
                imported += 1
            } catch {
                // Continue importing remaining files
            }
        }
        return imported
    }

    static func scanOfflineMusic() async -> [Track] {
        let fm = FileManager.default
        let docs = documentsDirectory
        _ = musicRootDirectory

        guard let enumerator = fm.enumerator(
            at: docs,
            includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey, .creationDateKey, .contentModificationDateKey],
            options: [.skipsHiddenFiles]
        ) else {
            return []
        }

        var audioURLs: [URL] = []
        while let url = enumerator.nextObject() as? URL {
            let ext = url.pathExtension.lowercased()
            guard supportedExtensions.contains(ext) else { continue }
            let values = try? url.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey])
            guard values?.isRegularFile == true, (values?.fileSize ?? 0) > 0 else { continue }
            audioURLs.append(url)
        }

        var tracks: [Track] = []
        var seenKeys = Set<String>()

        for url in audioURLs {
            let fileName = url.lastPathComponent
            let parentName = url.deletingLastPathComponent().lastPathComponent
            let folderName = (parentName == "Documents" || parentName.isEmpty) ? "Music" : parentName
            let relativeKey = "\(folderName)/\(fileName)"
            if !seenKeys.insert(relativeKey.lowercased()).inserted { continue }

            let values = try? url.resourceValues(forKeys: [.fileSizeKey, .creationDateKey, .contentModificationDateKey])
            let sizeBytes = Int64(values?.fileSize ?? 0)
            let addedDate = values?.creationDate ?? values?.contentModificationDate ?? Date()

            let meta = await readBasicMetadata(for: url, fallbackTitle: url.deletingPathExtension().lastPathComponent)

            tracks.append(
                Track(
                    fileURL: url,
                    relativeKey: relativeKey,
                    folderName: folderName,
                    title: meta.title,
                    artist: meta.artist,
                    album: meta.album,
                    genre: meta.genre,
                    durationSec: meta.durationSec,
                    dateAddedSec: addedDate.timeIntervalSince1970,
                    sizeBytes: sizeBytes,
                    format: url.pathExtension.uppercased()
                )
            )
        }

        return tracks.sorted { $0.dateAddedSec > $1.dateAddedSec }
    }

    private static func readBasicMetadata(
        for url: URL,
        fallbackTitle: String
    ) async -> (title: String, artist: String, album: String, genre: String, durationSec: Double) {
        let asset = AVURLAsset(url: url)
        var title = fallbackTitle
        var artist = "Unknown Artist"
        var album = "Unknown Album"
        var genre = ""
        var durationSec: Double = 0

        if let dur = try? await asset.load(.duration) {
            let secs = CMTimeGetSeconds(dur)
            if secs.isFinite && secs > 0 {
                durationSec = secs
            }
        }

        if let items = try? await asset.load(.commonMetadata) {
            for item in items {
                guard let key = item.commonKey else { continue }
                if let str = try? await item.load(.stringValue)?.trimmingCharacters(in: .whitespacesAndNewlines),
                   !str.isEmpty {
                    switch key {
                    case .commonKeyTitle:
                        title = str
                    case .commonKeyArtist:
                        artist = str
                    case .commonKeyAlbumName:
                        album = str
                    case .commonKeyType:
                        genre = str
                    default:
                        break
                    }
                }
            }
        }

        return (title, artist, album, genre, durationSec)
    }
}
