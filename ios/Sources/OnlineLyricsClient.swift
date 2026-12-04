import Foundation

enum OnlineLyricsClient {
    private struct LrcLibItem: Decodable {
        let id: Int64?
        let trackName: String?
        let artistName: String?
        let albumName: String?
        let duration: Double?
        let plainLyrics: String?
        let syncedLyrics: String?
    }

    static func search(title: String, artist: String) async throws -> [OnlineLyricResult] {
        let cleanArtist = artist.caseInsensitiveCompare("Unknown Artist") == .orderedSame ? "" : artist.trimmingCharacters(in: .whitespacesAndNewlines)
        let query = [title.trimmingCharacters(in: .whitespacesAndNewlines), cleanArtist]
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        guard !query.isEmpty else { return [] }

        var comps = URLComponents(string: "https://lrclib.net/api/search")!
        comps.queryItems = [URLQueryItem(name: "q", value: query)]
        guard let url = comps.url else { return [] }

        var req = URLRequest(url: url)
        req.timeoutInterval = 15
        req.setValue("hamzahxvi-music-player-ios/0.2.2", forHTTPHeaderField: "User-Agent")

        let (data, response) = try await URLSession.shared.data(for: req)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            return []
        }

        let items = try JSONDecoder().decode([LrcLibItem].self, from: data)
        var results: [OnlineLyricResult] = []
        for (idx, item) in items.enumerated() {
            let plain = item.plainLyrics?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let synced = item.syncedLyrics?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let text = synced.isEmpty ? plain : synced
            guard !text.isEmpty else { continue }
            let plainForDetect = plain.isEmpty ? stripTimestamps(synced) : plain

            results.append(
                OnlineLyricResult(
                    id: item.id ?? Int64(idx),
                    trackName: item.trackName ?? title,
                    artistName: item.artistName ?? artist,
                    albumName: item.albumName ?? "",
                    durationSecs: item.duration ?? 0,
                    detectedLanguage: detectLanguageLabel(plainForDetect),
                    lyrics: text
                )
            )
        }
        return Array(results.prefix(12))
    }

    static func stripTimestamps(_ synced: String) -> String {
        guard !synced.isEmpty else { return "" }
        let regex = try? NSRegularExpression(pattern: #"\[\d+:\d+(?:\.\d+)?\]\s*"#)
        return synced
            .components(separatedBy: .newlines)
            .map { line in
                guard let regex else { return line }
                let range = NSRange(line.startIndex..<line.endIndex, in: line)
                return regex.stringByReplacingMatches(in: line, range: range, withTemplate: "")
            }
            .joined(separator: "\n")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func detectLanguageLabel(_ text: String) -> String {
        var jp = 0
        var kr = 0
        var cn = 0
        for scalar in text.unicodeScalars {
            let v = scalar.value
            if (0x3040...0x30FF).contains(v) {
                jp += 1
            } else if (0xAC00...0xD7AF).contains(v) {
                kr += 1
            } else if (0x4E00...0x9FFF).contains(v) {
                cn += 1
            }
        }
        if jp >= 2 { return "Japanese" }
        if kr >= 2 { return "Korean" }
        if cn >= 8 { return "Chinese" }
        return "English"
    }
}
