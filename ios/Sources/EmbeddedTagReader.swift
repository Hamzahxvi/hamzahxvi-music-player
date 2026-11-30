import AVFoundation
import Foundation
import UIKit

enum LyricsParser {
    static func parse(_ raw: String?) -> [LyricEntry] {
        guard let text = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else {
            return []
        }

        let lines = text.replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")
            .components(separatedBy: "\n")

        var entries: [LyricEntry] = []
        var currentLang: String? = nil
        var buffer: [String] = []
        var sawHeader = false

        for line in lines {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if let lang = parseHeaderLine(trimmed) {
                if sawHeader, let prev = currentLang {
                    let body = buffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
                    if !body.isEmpty {
                        entries.append(LyricEntry(language: prev, content: body))
                    }
                } else if !sawHeader {
                    let leading = buffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
                    if !leading.isEmpty {
                        entries.append(LyricEntry(language: "Original", content: leading))
                    }
                }
                sawHeader = true
                currentLang = lang
                buffer.removeAll(keepingCapacity: true)
            } else {
                buffer.append(line)
            }
        }

        if sawHeader, let lastLang = currentLang {
            let body = buffer.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
            if !body.isEmpty {
                entries.append(LyricEntry(language: lastLang, content: body))
            }
        } else if !sawHeader {
            entries.append(LyricEntry(language: "Lyrics", content: text))
        }

        return entries
    }

    private static func parseHeaderLine(_ trimmed: String) -> String? {
        guard trimmed.hasPrefix("=== ["), trimmed.hasSuffix("] ===") else { return nil }
        let start = trimmed.index(trimmed.startIndex, offsetBy: 5)
        let end = trimmed.index(trimmed.endIndex, offsetBy: -5)
        guard start < end else { return nil }
        let lang = String(trimmed[start..<end]).trimmingCharacters(in: .whitespaces)
        return lang.isEmpty ? nil : lang
    }
}

final class EmbeddedTagReader {
    static let shared = EmbeddedTagReader()

    private let artCache = NSCache<NSString, UIImage>()
    private let maxHeaderBytes = 4 * 1024 * 1024

    private init() {
        artCache.totalCostLimit = 32 * 1024 * 1024
    }

    func loadAlbumArt(for url: URL, maxPixelSize: CGFloat = 512) async -> UIImage? {
        let key = "\(url.path)@\(Int(maxPixelSize))" as NSString
        if let cached = artCache.object(forKey: key) {
            return cached
        }

        let asset = AVURLAsset(url: url)
        do {
            let metadata = try await asset.load(.commonMetadata)
            for item in metadata where item.commonKey == .commonKeyArtwork {
                if let data = try await item.load(.dataValue),
                   let image = downsample(data: data, maxDimension: maxPixelSize) {
                    let cost = Int(image.size.width * image.size.height * 4)
                    artCache.setObject(image, forKey: key, cost: cost)
                    return image
                }
            }
        } catch {
            // Fall through to nil
        }
        return nil
    }

    private func downsample(data: Data, maxDimension: CGFloat) -> UIImage? {
        guard let image = UIImage(data: data) else { return nil }
        let maxSide = max(image.size.width, image.size.height)
        if maxSide <= maxDimension || maxSide <= 0 {
            return image
        }
        let scale = maxDimension / maxSide
        let target = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        let renderer = UIGraphicsImageRenderer(size: target)
        return renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: target))
        }
    }

    func readLyrics(from url: URL, format: String) -> [LyricEntry] {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return [] }
        defer { try? handle.close() }
        let data = (try? handle.read(upToCount: maxHeaderBytes)) ?? Data()
        let raw = readRawLyrics(from: data, format: format.uppercased())
        return LyricsParser.parse(raw)
    }

    func readRawLyrics(from data: Data, format: String) -> String? {
        guard data.count >= 12 else { return nil }
        let bytes = [UInt8](data)

        if bytes[0] == 0x49, bytes[1] == 0x44, bytes[2] == 0x33 { // "ID3"
            if let id3 = parseId3v2Lyrics(bytes, startOffset: 0) {
                return id3
            }
        }

        switch format {
        case "FLAC":
            return parseFlacVorbisLyrics(bytes)
        case "M4A", "MP4", "AAC":
            return parseMp4Lyrics(bytes)
        case "WAV":
            return parseWavId3Lyrics(bytes)
        default:
            return parseFlacVorbisLyrics(bytes)
                ?? parseMp4Lyrics(bytes)
                ?? parseWavId3Lyrics(bytes)
        }
    }

    func parseId3v2Lyrics(_ data: [UInt8], startOffset: Int = 0) -> String? {
        guard startOffset + 10 <= data.count else { return nil }
        guard data[startOffset] == 0x49, data[startOffset + 1] == 0x44, data[startOffset + 2] == 0x33 else {
            return nil
        }

        let majorVersion = Int(data[startOffset + 3])
        let flags = Int(data[startOffset + 5])
        let tagSize = readSyncSafeInt(data, offset: startOffset + 6)
        let endPos = min(data.count, startOffset + 10 + tagSize)
        var pos = startOffset + 10

        if (flags & 0x40) != 0, pos + 4 <= endPos {
            let extSize = majorVersion >= 4
                ? readSyncSafeInt(data, offset: pos)
                : readBigEndianInt(data, offset: pos)
            pos += majorVersion >= 4 ? extSize : (extSize + 4)
        }

        var txxxLyrics: String? = nil
        while pos + 10 <= endPos {
            if data[pos] == 0 { break }
            let frameId = String(bytes: data[pos..<(pos + 4)], encoding: .isoLatin1) ?? ""
            let frameSize = majorVersion >= 4
                ? readSyncSafeInt(data, offset: pos + 4)
                : readBigEndianInt(data, offset: pos + 4)
            pos += 10
            if frameSize <= 0 || pos + frameSize > endPos { break }

            if frameId == "USLT" {
                if let text = decodeUsltFrame(data, offset: pos, length: frameSize) {
                    return text
                }
            } else if frameId == "TXXX", txxxLyrics == nil {
                if let text = decodeTxxxLyricsFrame(data, offset: pos, length: frameSize) {
                    txxxLyrics = text
                }
            }
            pos += frameSize
        }

        return txxxLyrics
    }

    private func decodeUsltFrame(_ data: [UInt8], offset: Int, length: Int) -> String? {
        guard length >= 5 else { return nil }
        let encoding = Int(data[offset])
        let contentStart = offset + 4
        let contentEnd = offset + length
        let nullWidth = (encoding == 1 || encoding == 2) ? 2 : 1
        let descEnd = findNullTerminator(data, start: contentStart, end: contentEnd, width: nullWidth)
        let lyricsStart = descEnd >= 0 ? (descEnd + nullWidth) : contentStart
        guard lyricsStart < contentEnd else { return nil }

        let text = decodeString(data, offset: lyricsStart, length: contentEnd - lyricsStart, encoding: encoding)
            .trimmingCharacters(in: CharacterSet(charactersIn: "\0").union(.whitespacesAndNewlines))
        return text.isEmpty ? nil : text
    }

    private func decodeTxxxLyricsFrame(_ data: [UInt8], offset: Int, length: Int) -> String? {
        guard length >= 3 else { return nil }
        let encoding = Int(data[offset])
        let nullWidth = (encoding == 1 || encoding == 2) ? 2 : 1
        let start = offset + 1
        let end = offset + length
        let descEnd = findNullTerminator(data, start: start, end: end, width: nullWidth)
        guard descEnd >= 0 else { return nil }
        let desc = decodeString(data, offset: start, length: descEnd - start, encoding: encoding)
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .uppercased()
        guard desc == "LYRICS" || desc == "UNSYNCEDLYRICS" else { return nil }
        let valStart = descEnd + nullWidth
        guard valStart < end else { return nil }
        let text = decodeString(data, offset: valStart, length: end - valStart, encoding: encoding)
            .trimmingCharacters(in: CharacterSet(charactersIn: "\0").union(.whitespacesAndNewlines))
        return text.isEmpty ? nil : text
    }

    private func decodeString(_ data: [UInt8], offset: Int, length: Int, encoding: Int) -> String {
        guard length > 0 else { return "" }
        let slice = Array(data[offset..<(offset + length)])
        switch encoding {
        case 0:
            return String(bytes: slice, encoding: .isoLatin1) ?? ""
        case 1:
            if slice.count >= 2 {
                if slice[0] == 0xFF && slice[1] == 0xFE {
                    return String(bytes: slice.dropFirst(2), encoding: .utf16LittleEndian) ?? ""
                } else if slice[0] == 0xFE && slice[1] == 0xFF {
                    return String(bytes: slice.dropFirst(2), encoding: .utf16BigEndian) ?? ""
                }
            }
            return String(bytes: slice, encoding: .utf16) ?? ""
        case 2:
            return String(bytes: slice, encoding: .utf16BigEndian) ?? ""
        default:
            return String(bytes: slice, encoding: .utf8) ?? ""
        }
    }

    private func findNullTerminator(_ data: [UInt8], start: Int, end: Int, width: Int) -> Int {
        var i = start
        if width == 1 {
            while i < end {
                if data[i] == 0 { return i }
                i += 1
            }
        } else {
            while i + 1 < end {
                if data[i] == 0 && data[i + 1] == 0 { return i }
                i += 2
            }
        }
        return -1
    }

    private func parseFlacVorbisLyrics(_ data: [UInt8]) -> String? {
        guard data.count >= 8 else { return nil }
        guard String(bytes: data[0..<4], encoding: .isoLatin1) == "fLaC" else { return nil }
        var pos = 4
        while pos + 4 <= data.count {
            let headerByte = Int(data[pos])
            let isLast = (headerByte & 0x80) != 0
            let blockType = headerByte & 0x7F
            let length = (Int(data[pos + 1]) << 16) | (Int(data[pos + 2]) << 8) | Int(data[pos + 3])
            pos += 4
            if pos + length > data.count { break }
            if blockType == 4 {
                return parseVorbisComment(data, start: pos, end: pos + length)
            }
            pos += length
            if isLast { break }
        }
        return nil
    }

    private func parseVorbisComment(_ data: [UInt8], start: Int, end: Int) -> String? {
        var pos = start
        guard pos + 4 <= end else { return nil }
        let vendorLen = readLittleEndianInt(data, offset: pos)
        pos += 4 + vendorLen
        guard pos + 4 <= end else { return nil }
        let count = readLittleEndianInt(data, offset: pos)
        pos += 4

        for _ in 0..<max(0, count) {
            guard pos + 4 <= end else { break }
            let len = readLittleEndianInt(data, offset: pos)
            pos += 4
            guard len >= 0, pos + len <= end else { break }
            if let entry = String(bytes: data[pos..<(pos + len)], encoding: .utf8),
               let eq = entry.firstIndex(of: "=") {
                let key = entry[..<eq].uppercased()
                if key == "LYRICS" || key == "UNSYNCEDLYRICS" {
                    let val = entry[entry.index(after: eq)...].trimmingCharacters(in: .whitespacesAndNewlines)
                    if !val.isEmpty { return val }
                }
            }
            pos += len
        }
        return nil
    }

    private func parseWavId3Lyrics(_ data: [UInt8]) -> String? {
        guard data.count >= 12 else { return nil }
        guard String(bytes: data[0..<4], encoding: .isoLatin1) == "RIFF" else { return nil }
        var pos = 12
        while pos + 8 <= data.count {
            let chunkId = String(bytes: data[pos..<(pos + 4)], encoding: .isoLatin1) ?? ""
            let chunkSize = readLittleEndianInt(data, offset: pos + 4)
            pos += 8
            guard chunkSize >= 0, pos + chunkSize <= data.count else { break }
            if chunkId.lowercased() == "id3 " {
                if let res = parseId3v2Lyrics(data, startOffset: pos) {
                    return res
                }
            }
            pos += chunkSize + (chunkSize & 1)
        }
        return nil
    }

    private func parseMp4Lyrics(_ data: [UInt8]) -> String? {
        var i = 4
        while i + 20 < data.count {
            if data[i] == 0xA9 && data[i + 1] == 0x6C && data[i + 2] == 0x79 && data[i + 3] == 0x72 {
                let atomSize = readBigEndianInt(data, offset: i - 4)
                let atomEnd = min(data.count, i - 4 + atomSize)
                var sub = i + 4
                while sub + 16 <= atomEnd {
                    let subSize = readBigEndianInt(data, offset: sub)
                    let subType = String(bytes: data[(sub + 4)..<(sub + 8)], encoding: .isoLatin1) ?? ""
                    if subSize <= 16 || sub + subSize > atomEnd { break }
                    if subType == "data" {
                        if let text = String(bytes: data[(sub + 16)..<(sub + subSize)], encoding: .utf8)?
                            .trimmingCharacters(in: .whitespacesAndNewlines),
                           !text.isEmpty {
                            return text
                        }
                    }
                    sub += subSize
                }
            }
            i += 1
        }
        return nil
    }

    private func readSyncSafeInt(_ data: [UInt8], offset: Int) -> Int {
        ((Int(data[offset]) & 0x7F) << 21)
            | ((Int(data[offset + 1]) & 0x7F) << 14)
            | ((Int(data[offset + 2]) & 0x7F) << 7)
            | (Int(data[offset + 3]) & 0x7F)
    }

    private func readBigEndianInt(_ data: [UInt8], offset: Int) -> Int {
        (Int(data[offset]) << 24)
            | (Int(data[offset + 1]) << 16)
            | (Int(data[offset + 2]) << 8)
            | Int(data[offset + 3])
    }

    private func readLittleEndianInt(_ data: [UInt8], offset: Int) -> Int {
        Int(data[offset])
            | (Int(data[offset + 1]) << 8)
            | (Int(data[offset + 2]) << 16)
            | (Int(data[offset + 3]) << 24)
    }
}
