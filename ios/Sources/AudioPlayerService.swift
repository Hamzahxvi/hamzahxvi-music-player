import AVFoundation
import Combine
import Foundation
import MediaPlayer
import UIKit

@MainActor
final class AudioPlayerService: ObservableObject {
    @Published var currentTrack: Track? = nil
    @Published var isPlaying: Bool = false
    @Published var positionSec: Double = 0
    @Published var durationSec: Double = 0
    @Published var shuffleEnabled: Bool = false
    @Published var repeatMode: RepeatMode = .off

    private var player: AVPlayer?
    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?

    private var queue: [Track] = []
    private var playOrder: [Int] = []
    private var orderPos: Int = 0

    var onTrackChanged: ((Track) -> Void)?

    init() {
        configureAudioSession()
        configureRemoteCommands()
    }

    private func configureAudioSession() {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            // Audio session will be retried when playback starts
        }
    }

    private func configureRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.play() }
            return .success
        }

        center.pauseCommand.isEnabled = true
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }

        center.togglePlayPauseCommand.isEnabled = true
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlayPause() }
            return .success
        }

        center.nextTrackCommand.isEnabled = true
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.nextTrack() }
            return .success
        }

        center.previousTrackCommand.isEnabled = true
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.previousTrack() }
            return .success
        }

        center.changePlaybackPositionCommand.isEnabled = true
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let posEvent = event as? MPChangePlaybackPositionCommandEvent else {
                return .commandFailed
            }
            Task { @MainActor in self?.seek(to: posEvent.positionTime) }
            return .success
        }
    }

    func playTrack(_ track: Track, in newQueue: [Track]) {
        queue = newQueue.isEmpty ? [track] : newQueue
        let idx = queue.firstIndex(where: { $0.relativeKey == track.relativeKey }) ?? 0
        rebuildOrder(currentQueueIdx: idx)
        loadAndPlay(track)
    }

    func restoreTrack(_ track: Track, in newQueue: [Track], at position: Double, shuffle: Bool, repeatMode mode: RepeatMode) {
        guard currentTrack == nil else { return }
        shuffleEnabled = shuffle
        repeatMode = mode
        queue = newQueue.isEmpty ? [track] : newQueue
        let idx = queue.firstIndex(where: { $0.relativeKey == track.relativeKey }) ?? 0
        rebuildOrder(currentQueueIdx: idx)
        loadTrack(track, autoPlay: false, startSec: position)
    }

    var currentQueueKeys: [String] {
        queue.map { $0.relativeKey }
    }

    func stop() {
        cleanupObservers()
        player?.pause()
        player = nil
        currentTrack = nil
        isPlaying = false
        positionSec = 0
        durationSec = 0
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }

    func play() {
        guard let player else { return }
        configureAudioSession()
        player.play()
        isPlaying = true
        updateNowPlayingPlaybackState()
    }

    func pause() {
        player?.pause()
        isPlaying = false
        updateNowPlayingPlaybackState()
    }

    func togglePlayPause() {
        if isPlaying {
            pause()
        } else {
            play()
        }
    }

    func seek(to seconds: Double) {
        let clamped = max(0, min(seconds, max(durationSec, 1)))
        let cm = CMTime(seconds: clamped, preferredTimescale: 600)
        player?.seek(to: cm, toleranceBefore: .zero, toleranceAfter: .zero)
        positionSec = clamped
        updateNowPlayingPlaybackState()
    }

    func nextTrack(automatic: Bool = false) {
        guard !playOrder.isEmpty else { return }
        if automatic && repeatMode == .one, let cur = currentTrack {
            loadAndPlay(cur)
            return
        }
        if orderPos + 1 < playOrder.count {
            orderPos += 1
            loadAndPlay(queue[playOrder[orderPos]])
        } else if repeatMode == .all || (!automatic && repeatMode == .one) {
            if shuffleEnabled {
                playOrder.shuffle()
            }
            orderPos = 0
            loadAndPlay(queue[playOrder[0]])
        } else {
            pause()
            seek(to: 0)
        }
    }

    func previousTrack() {
        if positionSec > 3 {
            seek(to: 0)
            return
        }
        guard !playOrder.isEmpty else { return }
        if orderPos > 0 {
            orderPos -= 1
            loadAndPlay(queue[playOrder[orderPos]])
        } else if repeatMode == .all {
            orderPos = playOrder.count - 1
            loadAndPlay(queue[playOrder[orderPos]])
        } else {
            seek(to: 0)
        }
    }

    func toggleShuffle() {
        shuffleEnabled.toggle()
        let curIdx = currentTrack.flatMap { cur in
            queue.firstIndex(where: { $0.relativeKey == cur.relativeKey })
        }
        rebuildOrder(currentQueueIdx: curIdx)
    }

    func cycleRepeatMode() {
        switch repeatMode {
        case .off: repeatMode = .all
        case .all: repeatMode = .one
        case .one: repeatMode = .off
        }
    }

    private func rebuildOrder(currentQueueIdx: Int?) {
        let len = queue.count
        guard len > 0 else {
            playOrder = []
            orderPos = 0
            return
        }
        if shuffleEnabled {
            var indices = Array(0..<len)
            if let cur = currentQueueIdx {
                indices.removeAll { $0 == cur }
                indices.shuffle()
                indices.insert(cur, at: 0)
            } else {
                indices.shuffle()
            }
            playOrder = indices
            orderPos = 0
        } else {
            playOrder = Array(0..<len)
            orderPos = min(max(0, currentQueueIdx ?? 0), len - 1)
        }
    }

    private func loadAndPlay(_ track: Track) {
        loadTrack(track, autoPlay: true, startSec: 0)
    }

    private func loadTrack(_ track: Track, autoPlay: Bool, startSec: Double) {
        cleanupObservers()
        if autoPlay {
            configureAudioSession()
        }

        let item = AVPlayerItem(url: track.fileURL)
        let newPlayer = AVPlayer(playerItem: item)
        player = newPlayer
        currentTrack = track
        let clampedStart = track.durationSec > 0 ? min(max(0, startSec), max(0, track.durationSec - 0.5)) : max(0, startSec)
        positionSec = clampedStart
        durationSec = track.durationSec
        isPlaying = autoPlay

        if clampedStart > 0 {
            let cm = CMTime(seconds: clampedStart, preferredTimescale: 600)
            newPlayer.seek(to: cm, toleranceBefore: .zero, toleranceAfter: .zero)
        }

        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = newPlayer.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            guard let self else { return }
            let sec = CMTimeGetSeconds(time)
            if sec.isFinite && sec >= 0 {
                self.positionSec = sec
            }
            if let dur = self.player?.currentItem?.duration {
                let dSec = CMTimeGetSeconds(dur)
                if dSec.isFinite && dSec > 0 {
                    self.durationSec = dSec
                }
            }
        }

        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                self?.nextTrack(automatic: true)
            }
        }

        if autoPlay {
            newPlayer.play()
        } else {
            newPlayer.pause()
        }
        onTrackChanged?(track)
        updateNowPlayingMetadata(for: track)
    }

    private func cleanupObservers() {
        if let observer = timeObserver, let p = player {
            p.removeTimeObserver(observer)
        }
        timeObserver = nil
        if let end = endObserver {
            NotificationCenter.default.removeObserver(end)
        }
        endObserver = nil
    }

    private func updateNowPlayingMetadata(for track: Track) {
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: track.title,
            MPMediaItemPropertyArtist: track.artist,
            MPMediaItemPropertyAlbumTitle: track.album,
            MPMediaItemPropertyPlaybackDuration: max(durationSec, track.durationSec),
            MPNowPlayingInfoPropertyElapsedPlaybackTime: positionSec,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info

        Task {
            if let art = await EmbeddedTagReader.shared.loadAlbumArt(for: track.fileURL, maxPixelSize: 600) {
                guard self.currentTrack?.relativeKey == track.relativeKey else { return }
                let artwork = MPMediaItemArtwork(boundsSize: art.size) { _ in art }
                info[MPMediaItemPropertyArtwork] = artwork
                info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = self.positionSec
                info[MPNowPlayingInfoPropertyPlaybackRate] = self.isPlaying ? 1.0 : 0.0
                MPNowPlayingInfoCenter.default().nowPlayingInfo = info
            }
        }
    }

    private func updateNowPlayingPlaybackState() {
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = positionSec
        info[MPMediaItemPropertyPlaybackDuration] = max(durationSec, currentTrack?.durationSec ?? 0)
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? 1.0 : 0.0
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
