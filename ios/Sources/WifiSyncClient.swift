import Darwin
import Foundation

struct WifiSyncResult {
    let downloadedCount: Int
    let skippedCount: Int
    let failedCount: Int
    let manifest: WifiManifestDto
}

final class WifiDiscoveryListener {
    static let discoveryPort: UInt16 = 48522

    private var fd: Int32 = -1
    private var running = false
    private let queue = DispatchQueue(label: "com.hamzahxvi.wifi.discovery", qos: .utility)

    func start(onFound: @escaping (DiscoveredPc) -> Void) {
        guard !running else { return }
        running = true

        queue.async { [weak self] in
            guard let self else { return }
            let sock = Darwin.socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
            guard sock >= 0 else { return }
            self.fd = sock

            var yes: Int32 = 1
            setsockopt(sock, SOL_SOCKET, SO_REUSEADDR, &yes, socklen_t(MemoryLayout<Int32>.size))
            setsockopt(sock, SOL_SOCKET, SO_REUSEPORT, &yes, socklen_t(MemoryLayout<Int32>.size))

            var tv = timeval(tv_sec: 1, tv_usec: 0)
            setsockopt(sock, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))

            var addr = sockaddr_in()
            addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
            addr.sin_family = sa_family_t(AF_INET)
            addr.sin_port = Self.discoveryPort.bigEndian
            addr.sin_addr = in_addr(s_addr: INADDR_ANY)

            let bindRes = withUnsafePointer(to: &addr) { ptr in
                ptr.withMemoryRebound(to: sockaddr.self, capacity: 1) { sptr in
                    Darwin.bind(sock, sptr, socklen_t(MemoryLayout<sockaddr_in>.size))
                }
            }
            guard bindRes == 0 else {
                Darwin.close(sock)
                self.fd = -1
                self.running = false
                return
            }

            var buf = [UInt8](repeating: 0, count: 1024)
            while self.running {
                let n = Darwin.recv(sock, &buf, buf.count, 0)
                if n > 0 {
                    if let text = String(bytes: buf[0..<n], encoding: .utf8)?
                        .trimmingCharacters(in: .whitespacesAndNewlines),
                       let pc = WifiSyncClient.parseDiscoveryBeacon(text) {
                        DispatchQueue.main.async {
                            onFound(pc)
                        }
                    }
                }
            }

            Darwin.close(sock)
            self.fd = -1
        }
    }

    func stop() {
        running = false
        if fd >= 0 {
            Darwin.shutdown(fd, SHUT_RDWR)
            Darwin.close(fd)
            fd = -1
        }
    }

    deinit {
        stop()
    }
}

enum WifiSyncClient {
    static let defaultPort = 48521

    static func parseDiscoveryBeacon(_ text: String) -> DiscoveredPc? {
        let parts = text.components(separatedBy: "|")
        guard parts.count >= 5, parts[0] == "HAMZAHXVI_SYNC" else { return nil }
        let ip = parts[1].trimmingCharacters(in: .whitespaces)
        let port = Int(parts[2].trimmingCharacters(in: .whitespaces)) ?? defaultPort
        let pcName = parts[3].trimmingCharacters(in: .whitespaces)
        let count = Int(parts[4].trimmingCharacters(in: .whitespaces)) ?? 0
        guard !ip.isEmpty else { return nil }
        return DiscoveredPc(
            ip: ip,
            port: port,
            pcName: pcName.isEmpty ? "Windows PC" : pcName,
            trackCount: count,
            lastSeen: Date()
        )
    }

    static func syncFromWindowsPc(
        ip: String,
        port: Int,
        pin: String,
        existingTracks: [Track],
        onProgress: @escaping @MainActor (String, Int, Int) -> Void
    ) async throws -> WifiSyncResult {
        let cleanIp = ip.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPin = pin.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let manifestURL = URL(string: "http://\(cleanIp):\(port)/manifest") else {
            throw NSError(domain: "WifiSync", code: 1, userInfo: [NSLocalizedDescriptionKey: "Invalid PC IP address."])
        }

        await onProgress("Connecting to \(cleanIp)...", 0, 1)

        var manifestReq = URLRequest(url: manifestURL)
        manifestReq.timeoutInterval = 20
        manifestReq.setValue(cleanPin, forHTTPHeaderField: "X-Sync-Pin")

        let (manifestData, manifestResp) = try await URLSession.shared.data(for: manifestReq)
        try validateHTTP(manifestResp, body: manifestData)

        let manifest = try JSONDecoder().decode(WifiManifestDto.self, from: manifestData)

        var existingByKey: [String: Track] = [:]
        var existingByFile: [String: Track] = [:]
        for t in existingTracks {
            existingByKey[t.relativeKey.replacingOccurrences(of: "\\", with: "/").lowercased()] = t
            existingByFile[t.fileURL.lastPathComponent.lowercased()] = t
        }

        let toDownload = manifest.tracks.filter { entry in
            let k = entry.relativeKey.replacingOccurrences(of: "\\", with: "/").lowercased()
            let f = entry.fileName.lowercased()
            let match = existingByKey[k] ?? existingByFile[f]
            return match == nil || (entry.size > 0 && match!.sizeBytes > 0 && match!.sizeBytes != entry.size)
        }

        let total = toDownload.count
        let skipped = manifest.tracks.count - total
        var downloaded = 0
        var failed = 0
        let fm = FileManager.default

        for (idx, entry) in toDownload.enumerated() {
            await onProgress("Downloading (\(idx + 1)/\(total)): \(entry.fileName)", idx, total)
            var comps = URLComponents(string: "http://\(cleanIp):\(port)/track")!
            comps.queryItems = [URLQueryItem(name: "key", value: entry.relativeKey)]
            guard let trackURL = comps.url else {
                failed += 1
                continue
            }

            var req = URLRequest(url: trackURL)
            req.timeoutInterval = 120
            req.setValue(cleanPin, forHTTPHeaderField: "X-Sync-Pin")

            do {
                let (tmpURL, resp) = try await URLSession.shared.download(for: req)
                try validateHTTP(resp, body: nil)
                let dest = LocalLibraryScanner.destinationURL(
                    folderName: entry.folderName,
                    fileName: entry.fileName
                )
                if fm.fileExists(atPath: dest.path) {
                    try fm.removeItem(at: dest)
                }
                try fm.moveItem(at: tmpURL, to: dest)
                downloaded += 1
            } catch {
                failed += 1
            }
        }

        await onProgress("Finishing sync...", total, total)
        return WifiSyncResult(
            downloadedCount: downloaded,
            skippedCount: skipped,
            failedCount: failed,
            manifest: manifest
        )
    }

    static func pushBundleToWindowsPc(
        ip: String,
        port: Int,
        pin: String,
        bundleData: Data
    ) async throws {
        let cleanIp = ip.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPin = pin.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: "http://\(cleanIp):\(port)/push-bundle") else {
            throw NSError(domain: "WifiSync", code: 1, userInfo: [NSLocalizedDescriptionKey: "Invalid PC IP address."])
        }

        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 30
        req.httpBody = bundleData
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        req.setValue(cleanPin, forHTTPHeaderField: "X-Sync-Pin")

        let (data, resp) = try await URLSession.shared.data(for: req)
        try validateHTTP(resp, body: data)
    }

    private static func validateHTTP(_ response: URLResponse, body: Data?) throws {
        guard let http = response as? HTTPURLResponse else {
            throw NSError(domain: "WifiSync", code: -1, userInfo: [NSLocalizedDescriptionKey: "No response from PC."])
        }
        guard (200...299).contains(http.statusCode) else {
            if http.statusCode == 401 {
                throw NSError(domain: "WifiSync", code: 401, userInfo: [
                    NSLocalizedDescriptionKey: "Wrong 4-digit code. Check the code shown on your Windows PC."
                ])
            }
            var msg = "Connection failed (HTTP \(http.statusCode))"
            if let body,
               let json = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
               let err = json["error"] as? String {
                msg = err
            }
            throw NSError(domain: "WifiSync", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: msg])
        }
    }
}
