import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

enum AppTab: Int {
    case home
    case allSongs
    case playlist
    case folder
    case download
    case sync

    var title: String {
        switch self {
        case .home: return "Home"
        case .allSongs: return "All Songs"
        case .playlist: return "Playlist"
        case .folder: return "Folder"
        case .download: return "Download"
        case .sync: return "Sync"
        }
    }
}

struct ContentView: View {
    @ObservedObject var vm: LibraryViewModel

    @State private var activeTab: AppTab = .home
    @State private var reorderSongs = false
    @State private var reorderFolders = false
    @State private var reorderPlaylists = false
    @State private var showNowPlaying = false
    @State private var showAudioImporter = false
    @State private var showSettingsSheet = false
    @State private var editingTrack: Track? = nil
    @State private var trackPendingDelete: Track? = nil

    @State private var showCreatePlaylist = false
    @State private var editingPlaylist: Playlist? = nil
    @State private var addingSongsToPlaylist: Playlist? = nil

    var body: some View {
        ZStack {
            AppBackdropView(track: vm.player.currentTrack)
            DigitalEqualizerBackdrop(
                isPlaying: vm.player.isPlaying,
                seedKey: vm.player.currentTrack?.relativeKey ?? ""
            )

            VStack(spacing: 0) {
                // Top Header
                HStack(spacing: 10) {
                    Image("LogoMark")
                        .resizable()
                        .scaledToFill()
                        .frame(width: 34, height: 34)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(AppTheme.slate800, lineWidth: 1)
                        )

                    VStack(alignment: .leading, spacing: 1) {
                        Text(activeTab.title)
                            .font(AppTheme.editorialFont(size: 21, weight: .semibold))
                            .foregroundColor(AppTheme.slate100)
                        Text("\(vm.visibleTracks.count) TRACKS")
                            .font(AppTheme.editorialFont(size: 10, weight: .semibold))
                            .tracking(1.1)
                            .foregroundColor(AppTheme.teal400)
                    }

                    Spacer()

                    // Single Settings gear icon (Background Color + Check for Updates; refresh is automatic!)
                    Button {
                        showSettingsSheet = true
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: "gearshape.fill")
                                .font(AppTheme.editorialFont(size: 18))
                                .foregroundColor(vm.availableUpdate != nil ? AppTheme.teal400 : AppTheme.slate300)
                                .frame(width: 34, height: 34)
                            if vm.availableUpdate != nil {
                                Circle()
                                    .fill(AppTheme.rose400)
                                    .frame(width: 8, height: 8)
                                    .offset(x: -2, y: 3)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(AppTheme.isRichBackdrop ? Color(hex: 0x090B10).opacity(0.35) : AppTheme.slate950)

            // Active Tab Content
            Group {
                switch activeTab {
                case .home:
                    HomeOverviewView(vm: vm)
                case .allSongs:
                    songsListView
                case .playlist:
                    playlistsTabView
                case .folder:
                    foldersTabView
                case .download:
                    downloadTabView
                case .sync:
                    SyncView(vm: vm)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .animation(.easeInOut(duration: 0.22), value: activeTab)

            // Floating Pill Mini Player Bar
            if let current = vm.player.currentTrack {
                let latest = vm.allTracks.first(where: { $0.relativeKey == current.relativeKey }) ?? current
                MiniPlayerView(vm: vm, track: latest) {
                    showNowPlaying = true
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }

            // Floating Pill Navigation Dock (Reference style with optional Dock labels)
            HStack(spacing: 2) {
                tabButton(.home, title: "Home", icon: "house.fill")
                tabButton(.allSongs, title: "Songs", icon: "music.note")
                tabButton(.playlist, title: "Playlist", icon: "music.note.list")
                tabButton(.folder, title: "Folder", icon: "folder.fill")
                tabButton(.download, title: "Download", icon: "arrow.down.circle.fill")
                tabButton(.sync, title: "Sync", icon: "arrow.triangle.2.circlepath")
            }
            .padding(.horizontal, 6)
            .padding(.vertical, 5)
            .background(Color(hex: 0x121316).opacity(0.95))
            .overlay(
                Capsule()
                    .stroke(Color.white.opacity(0.12), lineWidth: 1)
            )
            .clipShape(Capsule())
            .shadow(color: Color.black.opacity(0.42), radius: 12, y: 4)
            .padding(.horizontal, 12)
            .padding(.top, 4)
            .padding(.bottom, 6)
            .animation(.spring(response: 0.28, dampingFraction: 0.82), value: activeTab)
            .animation(.easeInOut(duration: 0.2), value: vm.showDockLabels)
        }
        }
        .sheet(isPresented: $showNowPlaying) {
            if let current = vm.player.currentTrack {
                let latest = vm.allTracks.first(where: { $0.relativeKey == current.relativeKey }) ?? current
                NowPlayingSheet(vm: vm, track: latest)
            }
        }
        .sheet(isPresented: $showSettingsSheet) {
            SettingsSheet(vm: vm)
        }
        .sheet(item: $editingTrack) { track in
            EditTrackSheet(vm: vm, track: track)
        }
        .sheet(isPresented: $showCreatePlaylist) {
            PlaylistEditorSheet(
                title: "New Playlist",
                initialName: "",
                initialDescription: "",
                initialCoverURL: nil
            ) { name, desc, coverData, _ in
                vm.createPlaylist(name: name, description: desc, coverData: coverData)
            }
        }
        .sheet(item: $editingPlaylist) { pl in
            PlaylistEditorSheet(
                title: "Edit Playlist",
                initialName: pl.name,
                initialDescription: pl.description,
                initialCoverURL: vm.coverURL(for: pl.coverFileName)
            ) { name, desc, coverData, removeCover in
                vm.updatePlaylist(
                    id: pl.id,
                    name: name,
                    description: desc,
                    newCoverData: coverData,
                    removeCover: removeCover
                )
            }
        }
        .sheet(item: $addingSongsToPlaylist) { pl in
            AddMusicSheet(
                allTracks: vm.visibleTracks,
                alreadyInPlaylist: Set(pl.trackKeys)
            ) { selectedKeys in
                vm.addTracksToPlaylist(id: pl.id, keys: selectedKeys)
            }
        }
        .fileImporter(
            isPresented: $showAudioImporter,
            allowedContentTypes: [.audio],
            allowsMultipleSelection: true
        ) { result in
            if case .success(let urls) = result {
                vm.importFiles(urls)
            }
        }
        .alert(
            "Delete Song?",
            isPresented: Binding(
                get: { trackPendingDelete != nil },
                set: { if !$0 { trackPendingDelete = nil } }
            )
        ) {
            Button("Delete", role: .destructive) {
                if let target = trackPendingDelete {
                    vm.deleteTrack(target)
                }
                trackPendingDelete = nil
            }
            Button("Cancel", role: .cancel) {
                trackPendingDelete = nil
            }
        } message: {
            Text("Permanently delete \"\(trackPendingDelete?.title ?? "")\" from your device?")
        }
    }

    private func tabButton(_ tab: AppTab, title: String, icon: String) -> some View {
        let selected = activeTab == tab
        return Button {
            withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                activeTab = tab
                reorderSongs = false
                reorderFolders = false
                reorderPlaylists = false
            }
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon)
                    .font(AppTheme.editorialFont(size: vm.showDockLabels ? 16 : 19))
                if vm.showDockLabels {
                    Text(title)
                        .font(AppTheme.editorialFont(size: 9, weight: selected ? .bold : .medium))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
            }
            .foregroundColor(selected ? Color(hex: 0xEDE2CF) : Color.white.opacity(0.72))
            .frame(maxWidth: .infinity)
            .padding(.vertical, vm.showDockLabels ? 7 : 11)
            .background(selected ? Color(hex: 0x282B33) : Color.clear)
            .clipShape(Capsule())
        }
    }

    // MARK: - All Songs Tab

    private var songsListView: some View {
        let tracks = vm.sortedTracks(vm.visibleTracks)
        let listenCounts = vm.listenCountsMap()
        let showListenCount = vm.sortMode == .listenCount

        return VStack(spacing: 8) {
            // Search box
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .foregroundColor(AppTheme.slate500)
                TextField("Search songs, artist, album...", text: $vm.searchQuery)
                    .foregroundColor(AppTheme.slate100)
                    .font(AppTheme.editorialFont(size: 14))
                if !vm.searchQuery.isEmpty {
                    Button { vm.searchQuery = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundColor(AppTheme.slate500)
                    }
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .background(AppTheme.slate900)
            .overlay(
                RoundedRectangle(cornerRadius: 10)
                    .stroke(AppTheme.slate800, lineWidth: 1)
            )
            .cornerRadius(10)
            .padding(.horizontal, 16)

            // Sort Dropdown + Reorder (no Favs chip)
            HStack {
                Menu {
                    ForEach(SortMode.allCases) { mode in
                        Button {
                            vm.sortMode = mode
                            if mode != .custom { reorderSongs = false }
                        } label: {
                            HStack {
                                Text(mode.rawValue)
                                if vm.sortMode == mode {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    HStack(spacing: 5) {
                        Text("Sort: \(vm.sortMode.rawValue)")
                            .font(AppTheme.editorialFont(size: 11, weight: .medium))
                            .foregroundColor(AppTheme.slate200)
                        Image(systemName: "chevron.down")
                            .font(AppTheme.editorialFont(size: 10, weight: .semibold))
                            .foregroundColor(AppTheme.teal400)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(AppTheme.slate900)
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(AppTheme.slate800, lineWidth: 1)
                    )
                    .cornerRadius(8)
                }

                Spacer()

                Button {
                    reorderSongs.toggle()
                    if reorderSongs { vm.sortMode = .custom }
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: reorderSongs ? "checkmark" : "arrow.up.arrow.down")
                            .font(AppTheme.editorialFont(size: 10, weight: .bold))
                        Text(reorderSongs ? "Done" : "Reorder")
                            .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                    }
                    .foregroundColor(reorderSongs ? AppTheme.accentForeground : AppTheme.teal300)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(reorderSongs ? AppTheme.teal500 : AppTheme.slate900)
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(reorderSongs ? AppTheme.teal400 : AppTheme.slate800, lineWidth: 1)
                    )
                    .cornerRadius(8)
                }
            }
            .padding(.horizontal, 16)

            if tracks.isEmpty {
                VStack(spacing: 8) {
                    Text(
                        vm.isScanning
                            ? "Scanning music files..."
                            : "No songs on iPhone yet.\nOpen Download to import from Files, or Sync with Windows."
                    )
                    .font(AppTheme.editorialFont(size: 13))
                    .foregroundColor(AppTheme.slate400)
                    .multilineTextAlignment(.center)
                }
                .padding(32)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(Array(tracks.enumerated()), id: \.element.relativeKey) { idx, track in
                            TrackRowView(
                                track: track,
                                isCurrent: vm.player.currentTrack?.relativeKey == track.relativeKey,
                                isFavourite: vm.favourites.contains(track.relativeKey),
                                listenCount: listenCounts[track.relativeKey],
                                showListenCount: showListenCount,
                                reorderMode: reorderSongs && vm.searchQuery.isEmpty,
                                canMoveUp: idx > 0,
                                canMoveDown: idx < tracks.count - 1,
                                onPlay: { vm.player.playTrack(track, in: tracks) },
                                onToggleFavourite: { vm.toggleFavourite(track.relativeKey) },
                                onEditTrack: { editingTrack = track },
                                onDeleteTrack: { trackPendingDelete = track },
                                onMoveUp: { vm.moveTrackCustomOrder(track.relativeKey, delta: -1, displayedTracks: tracks) },
                                onMoveDown: { vm.moveTrackCustomOrder(track.relativeKey, delta: +1, displayedTracks: tracks) }
                            )
                            Divider().background(AppTheme.slate900)
                        }
                    }
                }
            }
        }
    }

    // MARK: - Download / Import Tab

    private var downloadTabView: some View {
        let recentTracks = vm.allTracks.sorted { $0.dateAddedSec > $1.dateAddedSec }
        return ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Offline Audio Import")
                        .font(AppTheme.editorialFont(size: 18))
                        .foregroundColor(AppTheme.slate100)
                    Text("Import MP3, FLAC, M4A, or WAV files directly from Files or iCloud Drive, or pull your Windows MP3 downloads over Wi-Fi.")
                        .font(AppTheme.editorialFont(size: 12))
                        .foregroundColor(AppTheme.slate400)
                        .lineSpacing(3)

                    Button {
                        showAudioImporter = true
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "plus.circle.fill")
                            Text("Import Audio Files from iPhone / iCloud")
                        }
                        .font(AppTheme.editorialFont(size: 13, weight: .semibold))
                        .foregroundColor(AppTheme.accentForeground)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(AppTheme.teal500)
                        .cornerRadius(10)
                    }

                    Button {
                        activeTab = .sync
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "wifi")
                            Text("Pull MP3 Downloads from Windows PC")
                        }
                        .font(AppTheme.editorialFont(size: 12, weight: .medium))
                        .foregroundColor(AppTheme.teal300)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(AppTheme.slate950)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(AppTheme.slate700, lineWidth: 1)
                        )
                        .cornerRadius(10)
                    }
                }
                .padding(16)
                .background(AppTheme.analyticsSurface)
                .overlay(
                    RoundedRectangle(cornerRadius: 16)
                        .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                )
                .cornerRadius(16)

                Text("RECENTLY ADDED (\(recentTracks.count))")
                    .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                    .tracking(1.0)
                    .foregroundColor(AppTheme.slate400)

                if recentTracks.isEmpty {
                    Text("Imported and synced songs will appear here automatically.")
                        .font(AppTheme.editorialFont(size: 12))
                        .foregroundColor(AppTheme.slate400)
                        .frame(maxWidth: .infinity)
                        .padding(24)
                        .background(AppTheme.analyticsSurface)
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                        )
                        .cornerRadius(14)
                } else {
                    VStack(spacing: 0) {
                        ForEach(recentTracks) { track in
                            TrackRowView(
                                track: track,
                                isCurrent: vm.player.currentTrack?.relativeKey == track.relativeKey,
                                isFavourite: vm.favourites.contains(track.relativeKey),
                                onPlay: { vm.player.playTrack(track, in: recentTracks) },
                                onToggleFavourite: { vm.toggleFavourite(track.relativeKey) },
                                onEditTrack: { editingTrack = track },
                                onDeleteTrack: { trackPendingDelete = track }
                            )
                            Divider().background(AppTheme.slate800.opacity(0.6))
                        }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14)
                            .stroke(AppTheme.analyticsBorder, lineWidth: 1)
                    )
                }
            }
            .padding(16)
        }
    }

    // MARK: - Folders Tab

    private var foldersTabView: some View {
        NavigationStack {
            let folders = vm.orderedFolders()
            VStack(spacing: 0) {
                HStack {
                    Text("FOLDERS (\(folders.count))")
                        .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                        .tracking(1)
                        .foregroundColor(AppTheme.slate400)
                    Spacer()
                    if folders.count > 1 {
                        Button(reorderFolders ? "Done" : "Reorder") {
                            reorderFolders.toggle()
                        }
                        .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                        .foregroundColor(AppTheme.teal400)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                if folders.isEmpty {
                    Text("No folders yet. Sync with Windows or import songs.")
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.slate400)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 0) {
                            ForEach(Array(folders.enumerated()), id: \.element.name) { idx, item in
                                let hidden = vm.hiddenFolders.contains(item.name)
                                HStack(spacing: 12) {
                                    if reorderFolders {
                                        folderRowLabel(name: item.name, count: item.count, hidden: hidden)
                                        Spacer()
                                        Button { vm.moveFolderOrder(item.name, delta: -1) } label: {
                                            Image(systemName: "arrow.up")
                                                .foregroundColor(idx > 0 ? AppTheme.teal400 : AppTheme.slate700)
                                                .frame(width: 32, height: 32)
                                        }
                                        .disabled(idx == 0)
                                        Button { vm.moveFolderOrder(item.name, delta: +1) } label: {
                                            Image(systemName: "arrow.down")
                                                .foregroundColor(idx < folders.count - 1 ? AppTheme.teal400 : AppTheme.slate700)
                                                .frame(width: 32, height: 32)
                                        }
                                        .disabled(idx == folders.count - 1)
                                    } else {
                                        NavigationLink {
                                            FolderDetailView(
                                                vm: vm,
                                                folderName: item.name,
                                                onEditTrack: { editingTrack = $0 },
                                                onDeleteTrack: { trackPendingDelete = $0 }
                                            )
                                        } label: {
                                            folderRowLabel(name: item.name, count: item.count, hidden: hidden)
                                        }
                                        Spacer()
                                        Button {
                                            vm.toggleFolderHidden(item.name)
                                        } label: {
                                            Image(systemName: hidden ? "eye.slash" : "eye")
                                                .font(AppTheme.editorialFont(size: 15))
                                                .foregroundColor(hidden ? AppTheme.rose400 : AppTheme.slate500)
                                                .frame(width: 34, height: 34)
                                        }
                                    }
                                }
                                .padding(.horizontal, 16)
                                .padding(.vertical, 10)
                                Divider().background(AppTheme.slate900)
                            }
                        }
                    }
                }
            }
            .background(AppTheme.slate950)
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    private func folderRowLabel(name: String, count: Int, hidden: Bool) -> some View {
        HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 8)
                    .fill(AppTheme.slate900)
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate800, lineWidth: 1))
                Image(systemName: "folder.fill")
                    .foregroundColor(hidden ? AppTheme.slate500 : AppTheme.teal400)
            }
            .frame(width: 40, height: 40)

            VStack(alignment: .leading, spacing: 2) {
                Text(name)
                    .font(AppTheme.editorialFont(size: 14, weight: .medium))
                    .foregroundColor(hidden ? AppTheme.slate500 : AppTheme.slate100)
                Text(hidden ? "\(count) songs · Hidden from Home" : "\(count) songs")
                    .font(AppTheme.editorialFont(size: 12))
                    .foregroundColor(AppTheme.slate400)
            }
        }
    }

    // MARK: - Playlists Tab

    private var playlistsTabView: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HStack {
                    Text("PLAYLISTS (\(vm.playlists.count))")
                        .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                        .tracking(1)
                        .foregroundColor(AppTheme.slate400)
                    Spacer()
                    if vm.playlists.count > 1 {
                        Button(reorderPlaylists ? "Done" : "Reorder") {
                            reorderPlaylists.toggle()
                        }
                        .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                        .foregroundColor(AppTheme.slate300)
                        .padding(.trailing, 8)
                    }
                    Button {
                        showCreatePlaylist = true
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "plus")
                            Text("New")
                        }
                        .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                        .foregroundColor(AppTheme.teal300)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate700, lineWidth: 1))
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)

                if vm.playlists.isEmpty {
                    Text("No playlists yet.\nTap '+ New' above or Sync with your Windows PC.")
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.slate400)
                        .multilineTextAlignment(.center)
                        .padding(32)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 0) {
                            ForEach(Array(vm.playlists.enumerated()), id: \.element.id) { idx, pl in
                                HStack(spacing: 12) {
                                    if reorderPlaylists {
                                        playlistRowLabel(pl)
                                        Spacer()
                                        Button { vm.movePlaylistOrder(pl.id, delta: -1) } label: {
                                            Image(systemName: "arrow.up")
                                                .foregroundColor(idx > 0 ? AppTheme.teal400 : AppTheme.slate700)
                                                .frame(width: 32, height: 32)
                                        }
                                        .disabled(idx == 0)
                                        Button { vm.movePlaylistOrder(pl.id, delta: +1) } label: {
                                            Image(systemName: "arrow.down")
                                                .foregroundColor(idx < vm.playlists.count - 1 ? AppTheme.teal400 : AppTheme.slate700)
                                                .frame(width: 32, height: 32)
                                        }
                                        .disabled(idx == vm.playlists.count - 1)
                                    } else {
                                        NavigationLink {
                                            PlaylistDetailView(
                                                vm: vm,
                                                playlistId: pl.id,
                                                onEdit: { editingPlaylist = $0 },
                                                onAddSongs: { addingSongsToPlaylist = $0 },
                                                onEditTrack: { editingTrack = $0 },
                                                onDeleteTrack: { trackPendingDelete = $0 }
                                            )
                                        } label: {
                                            playlistRowLabel(pl)
                                        }
                                    }
                                }
                                .padding(.horizontal, 16)
                                .padding(.vertical, 10)
                                Divider().background(AppTheme.slate900)
                            }
                        }
                    }
                }
            }
            .background(AppTheme.slate950)
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    private func playlistRowLabel(_ pl: Playlist) -> some View {
        HStack(spacing: 12) {
            PlaylistCoverView(url: vm.coverURL(for: pl.coverFileName), size: 50, cornerRadius: 8)
            VStack(alignment: .leading, spacing: 2) {
                Text(pl.name)
                    .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                    .foregroundColor(AppTheme.slate100)
                    .lineLimit(1)
                Text(pl.description.isEmpty ? "\(pl.trackKeys.count) songs" : "\(pl.trackKeys.count) songs · \(pl.description)")
                    .font(AppTheme.editorialFont(size: 12))
                    .foregroundColor(AppTheme.slate400)
                    .lineLimit(1)
            }
            Spacer()
        }
    }

    private func chipButton(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(AppTheme.editorialFont(size: 11, weight: selected ? .semibold : .regular))
                .foregroundColor(selected ? AppTheme.teal300 : AppTheme.slate400)
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(selected ? AppTheme.teal500.opacity(0.2) : AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: 8)
                        .stroke(selected ? AppTheme.teal500.opacity(0.55) : AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(8)
        }
    }
}

// MARK: - Subviews

struct TrackRowView: View {
    let track: Track
    let isCurrent: Bool
    let isFavourite: Bool
    var listenCount: Int? = nil
    var showListenCount: Bool = false
    var reorderMode: Bool = false
    var canMoveUp: Bool = false
    var canMoveDown: Bool = false
    let onPlay: () -> Void
    let onToggleFavourite: () -> Void
    var onEditTrack: (() -> Void)? = nil
    var onDeleteTrack: (() -> Void)? = nil
    var onMoveUp: (() -> Void)? = nil
    var onMoveDown: (() -> Void)? = nil
    var onRemoveFromPlaylist: (() -> Void)? = nil

    var body: some View {
        let count = listenCount ?? 0
        let displayCount = showListenCount || count > 0

        HStack(spacing: 12) {
            AlbumArtView(
                url: track.fileURL,
                customCoverURL: track.customCoverURL,
                size: 46,
                cornerRadius: 8,
                maxDecodePx: 160
            )

            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(AppTheme.editorialFont(size: 14, weight: isCurrent ? .semibold : .medium))
                    .foregroundColor(isCurrent ? AppTheme.teal400 : AppTheme.slate100)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    Text("\(track.artist) · \(formatDuration(track.durationSec))")
                        .font(AppTheme.editorialFont(size: 12))
                        .foregroundColor(AppTheme.slate400)
                        .lineLimit(1)
                    if displayCount {
                        Text(count == 1 ? "1 listen" : "\(count) listens")
                            .font(AppTheme.editorialFont(size: 11.5, weight: .bold))
                            .foregroundColor(AppTheme.teal400)
                            .lineLimit(1)
                    }
                }
            }

            Spacer()

            if reorderMode {
                Button { onMoveUp?() } label: {
                    Image(systemName: "arrow.up")
                        .foregroundColor(canMoveUp ? AppTheme.teal400 : AppTheme.slate700)
                        .frame(width: 32, height: 32)
                }
                .disabled(!canMoveUp)
                Button { onMoveDown?() } label: {
                    Image(systemName: "arrow.down")
                        .foregroundColor(canMoveDown ? AppTheme.teal400 : AppTheme.slate700)
                        .frame(width: 32, height: 32)
                }
                .disabled(!canMoveDown)
            } else {
                Button(action: onToggleFavourite) {
                    Image(systemName: isFavourite ? "heart.fill" : "heart")
                        .font(AppTheme.editorialFont(size: 16))
                        .foregroundColor(isFavourite ? AppTheme.teal400 : AppTheme.slate500)
                        .frame(width: 34, height: 34)
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 9)
        .background(isCurrent ? AppTheme.teal500.opacity(0.14) : Color.clear)
        .contentShape(Rectangle())
        .onTapGesture {
            if !reorderMode { onPlay() }
        }
        .contextMenu {
            if !reorderMode {
                if let onEditTrack {
                    Button {
                        onEditTrack()
                    } label: {
                        Label("Edit Song Details", systemImage: "pencil")
                    }
                }
                if let onRemoveFromPlaylist {
                    Button {
                        onRemoveFromPlaylist()
                    } label: {
                        Label("Remove from Playlist", systemImage: "minus.circle")
                    }
                }
                if let onDeleteTrack {
                    Button(role: .destructive) {
                        onDeleteTrack()
                    } label: {
                        Label("Delete Song", systemImage: "trash")
                    }
                }
            }
        }
    }
}

struct MiniPlayerView: View {
    @ObservedObject var vm: LibraryViewModel
    let track: Track
    let onTap: () -> Void

    var body: some View {
        let total = vm.player.durationSec > 0 ? vm.player.durationSec : track.durationSec
        let frac = total > 0 ? min(max(vm.player.positionSec / total, 0), 1) : 0

        VStack(spacing: 6) {
            HStack(spacing: 10) {
                AlbumArtView(
                    url: track.fileURL,
                    customCoverURL: track.customCoverURL,
                    size: 42,
                    cornerRadius: 12,
                    maxDecodePx: 128
                )
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title)
                        .font(AppTheme.editorialFont(size: 14, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text(track.artist)
                        .font(AppTheme.editorialFont(size: 12))
                        .foregroundColor(Color.white.opacity(0.72))
                        .lineLimit(1)
                }
                Spacer()
                Button { vm.player.togglePlayPause() } label: {
                    Image(systemName: vm.player.isPlaying ? "pause.fill" : "play.fill")
                        .font(AppTheme.editorialFont(size: 20))
                        .foregroundColor(.white)
                        .frame(width: 36, height: 36)
                }
                Button { vm.player.nextTrack() } label: {
                    Image(systemName: "forward.fill")
                        .font(AppTheme.editorialFont(size: 18))
                        .foregroundColor(.white)
                        .frame(width: 36, height: 36)
                }
            }
            .contentShape(Rectangle())
            .onTapGesture(perform: onTap)

            // Sleek straight-line progress bar
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.16))
                    Capsule()
                        .fill(Color(hex: 0xEDE2CF))
                        .frame(width: geo.size.width * frac)
                }
            }
            .frame(height: 2.5)
            .padding(.horizontal, 14)
        }
        .padding(.leading, 10)
        .padding(.trailing, 12)
        .padding(.top, 8)
        .padding(.bottom, 7)
        .background(Color(hex: 0x121316).opacity(0.95))
        .overlay(
            Capsule()
                .stroke(Color.white.opacity(0.12), lineWidth: 1)
        )
        .clipShape(Capsule())
        .shadow(color: Color.black.opacity(0.45), radius: 10, y: 4)
        .padding(.horizontal, 12)
        .padding(.vertical, 4)
    }
}

struct FolderDetailView: View {
    @ObservedObject var vm: LibraryViewModel
    let folderName: String
    let onEditTrack: (Track) -> Void
    let onDeleteTrack: (Track) -> Void
    @State private var reorderMode = false

    var body: some View {
        let tracks = vm.sortedTracks(vm.allTracks.filter { $0.folderName == folderName })
        VStack(spacing: 0) {
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(Array(tracks.enumerated()), id: \.element.relativeKey) { idx, track in
                        TrackRowView(
                            track: track,
                            isCurrent: vm.player.currentTrack?.relativeKey == track.relativeKey,
                            isFavourite: vm.favourites.contains(track.relativeKey),
                            reorderMode: reorderMode,
                            canMoveUp: idx > 0,
                            canMoveDown: idx < tracks.count - 1,
                            onPlay: { vm.player.playTrack(track, in: tracks) },
                            onToggleFavourite: { vm.toggleFavourite(track.relativeKey) },
                            onEditTrack: { onEditTrack(track) },
                            onDeleteTrack: { onDeleteTrack(track) },
                            onMoveUp: { vm.moveTrackCustomOrder(track.relativeKey, delta: -1, displayedTracks: tracks) },
                            onMoveDown: { vm.moveTrackCustomOrder(track.relativeKey, delta: +1, displayedTracks: tracks) }
                        )
                        Divider().background(AppTheme.slate900)
                    }
                }
            }
        }
        .background(AppTheme.slate950)
        .navigationTitle("\(folderName) (\(tracks.count))")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button(reorderMode ? "Done" : "Reorder") {
                    reorderMode.toggle()
                    if reorderMode { vm.sortMode = .custom }
                }
                .foregroundColor(AppTheme.teal400)
            }
        }
    }
}

struct PlaylistDetailView: View {
    @ObservedObject var vm: LibraryViewModel
    let playlistId: String
    let onEdit: (Playlist) -> Void
    let onAddSongs: (Playlist) -> Void
    let onEditTrack: (Track) -> Void
    let onDeleteTrack: (Track) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var reorderMode = false
    @State private var showDeletePlaylistConfirm = false

    var body: some View {
        if let pl = vm.playlists.first(where: { $0.id == playlistId }) {
            let trackMap = Dictionary(uniqueKeysWithValues: vm.allTracks.map { ($0.relativeKey, $0) })
            let tracks = pl.trackKeys.compactMap { trackMap[$0] }

            VStack(spacing: 0) {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        PlaylistCoverView(url: vm.coverURL(for: pl.coverFileName), size: 60, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(pl.name)
                                .font(AppTheme.editorialFont(size: 18, weight: .semibold))
                                .foregroundColor(AppTheme.slate100)
                            if !pl.description.isEmpty {
                                Text(pl.description)
                                    .font(AppTheme.editorialFont(size: 12))
                                    .foregroundColor(AppTheme.slate400)
                                    .lineLimit(2)
                            }
                            Text("\(tracks.count) songs")
                                .font(AppTheme.editorialFont(size: 11, weight: .medium))
                                .foregroundColor(AppTheme.teal400)
                        }
                        Spacer()
                    }

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            if let first = tracks.first {
                                Button {
                                    vm.player.playTrack(first, in: tracks)
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "play.fill")
                                        Text("Play")
                                    }
                                    .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                                    .foregroundColor(AppTheme.accentForeground)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(AppTheme.teal500)
                                    .cornerRadius(8)
                                }
                            }

                            Button {
                                onAddSongs(pl)
                            } label: {
                                HStack(spacing: 4) {
                                    Image(systemName: "plus")
                                    Text("Add Music")
                                }
                                .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                .foregroundColor(AppTheme.teal300)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate700, lineWidth: 1))
                            }

                            Button {
                                onEdit(pl)
                            } label: {
                                Text("Edit")
                                    .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                    .foregroundColor(AppTheme.slate200)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 7)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate700, lineWidth: 1))
                            }

                            if tracks.count > 1 {
                                Button {
                                    reorderMode.toggle()
                                } label: {
                                    Text(reorderMode ? "Done" : "Reorder")
                                        .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                        .foregroundColor(AppTheme.teal300)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate700, lineWidth: 1))
                                }
                            }

                            Button {
                                showDeletePlaylistConfirm = true
                            } label: {
                                Image(systemName: "trash")
                                    .font(AppTheme.editorialFont(size: 13))
                                    .foregroundColor(AppTheme.rose400)
                                    .padding(8)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppTheme.slate700, lineWidth: 1))
                            }
                        }
                    }
                }
                .padding(14)
                .background(AppTheme.slate900)

                if tracks.isEmpty {
                    Text("This playlist is empty.\nTap '+ Add Music' above to pick songs.")
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.slate400)
                        .multilineTextAlignment(.center)
                        .padding(32)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 0) {
                            ForEach(Array(tracks.enumerated()), id: \.element.relativeKey) { idx, track in
                                TrackRowView(
                                    track: track,
                                    isCurrent: vm.player.currentTrack?.relativeKey == track.relativeKey,
                                    isFavourite: vm.favourites.contains(track.relativeKey),
                                    reorderMode: reorderMode,
                                    canMoveUp: idx > 0,
                                    canMoveDown: idx < tracks.count - 1,
                                    onPlay: { vm.player.playTrack(track, in: tracks) },
                                    onToggleFavourite: { vm.toggleFavourite(track.relativeKey) },
                                    onEditTrack: { onEditTrack(track) },
                                    onDeleteTrack: { onDeleteTrack(track) },
                                    onMoveUp: { vm.moveTrackInPlaylist(pl.id, trackKey: track.relativeKey, delta: -1) },
                                    onMoveDown: { vm.moveTrackInPlaylist(pl.id, trackKey: track.relativeKey, delta: +1) },
                                    onRemoveFromPlaylist: { vm.removeTrackFromPlaylist(id: pl.id, key: track.relativeKey) }
                                )
                                Divider().background(AppTheme.slate900)
                            }
                        }
                    }
                }
            }
            .background(AppTheme.slate950)
            .navigationTitle(pl.name)
            .navigationBarTitleDisplayMode(.inline)
            .alert("Delete Playlist?", isPresented: $showDeletePlaylistConfirm) {
                Button("Delete", role: .destructive) {
                    vm.deletePlaylist(id: pl.id)
                    dismiss()
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("Are you sure you want to delete \"\(pl.name)\"? Your audio files on your iPhone will not be deleted.")
            }
        }
    }
}

struct PlaylistEditorSheet: View {
    let title: String
    let initialName: String
    let initialDescription: String
    let initialCoverURL: URL?
    let onSave: (String, String, Data?, Bool) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var desc = ""
    @State private var pickedItem: PhotosPickerItem? = nil
    @State private var pickedData: Data? = nil
    @State private var removeCover = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Cover Photo") {
                    HStack(spacing: 14) {
                        if let data = pickedData, let img = UIImage(data: data) {
                            Image(uiImage: img)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 60, height: 60)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        } else {
                            PlaylistCoverView(url: removeCover ? nil : initialCoverURL, size: 60, cornerRadius: 10)
                        }

                        VStack(alignment: .leading, spacing: 6) {
                            PhotosPicker(selection: $pickedItem, matching: .images) {
                                Text(pickedData != nil ? "Photo Selected ✓" : "Choose Cover Photo")
                                    .font(AppTheme.editorialFont(size: 13, weight: .semibold))
                                    .foregroundColor(AppTheme.teal400)
                            }
                            if (initialCoverURL != nil || pickedData != nil) && !removeCover {
                                Button("Remove Cover") {
                                    pickedData = nil
                                    pickedItem = nil
                                    removeCover = true
                                }
                                .font(AppTheme.editorialFont(size: 12))
                                .foregroundColor(AppTheme.rose400)
                            }
                        }
                    }
                }

                Section("Details") {
                    TextField("Playlist name", text: $name)
                    TextField("Description (optional)", text: $desc, axis: .vertical)
                        .lineLimit(2...4)
                }
            }
            .scrollContentBackground(.hidden)
            .background(AppTheme.slate950)
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(AppTheme.slate400)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(name, desc, pickedData, removeCover)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    .foregroundColor(AppTheme.teal400)
                }
            }
            .onAppear {
                name = initialName
                desc = initialDescription
            }
            .onChange(of: pickedItem) { item in
                guard let item else { return }
                Task {
                    if let data = try? await item.loadTransferable(type: Data.self) {
                        pickedData = data
                        removeCover = false
                    }
                }
            }
        }
        .editorialFontEverywhere()
        .preferredColorScheme(AppTheme.isLight ? .light : .dark)
    }
}

struct AddMusicSheet: View {
    let allTracks: [Track]
    let alreadyInPlaylist: Set<String>
    let onAdd: ([String]) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var selected = Set<String>()

    private var available: [Track] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return allTracks.filter { t in
            !alreadyInPlaylist.contains(t.relativeKey)
                && (q.isEmpty || t.title.lowercased().contains(q) || t.artist.lowercased().contains(q))
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                TextField("Search songs...", text: $query)
                    .padding(10)
                    .background(AppTheme.slate900)
                    .cornerRadius(8)
                    .padding(12)

                if available.isEmpty {
                    Text("No more songs available to add.")
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.slate400)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List(available) { track in
                        let checked = selected.contains(track.relativeKey)
                        Button {
                            if checked { selected.remove(track.relativeKey) }
                            else { selected.insert(track.relativeKey) }
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                                    .foregroundColor(checked ? AppTheme.teal400 : AppTheme.slate500)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(track.title)
                                        .font(AppTheme.editorialFont(size: 14))
                                        .foregroundColor(AppTheme.slate100)
                                        .lineLimit(1)
                                    Text(track.artist)
                                        .font(AppTheme.editorialFont(size: 12))
                                        .foregroundColor(AppTheme.slate400)
                                        .lineLimit(1)
                                }
                            }
                        }
                        .listRowBackground(AppTheme.slate900)
                    }
                    .scrollContentBackground(.hidden)
                }
            }
            .background(AppTheme.slate950)
            .navigationTitle("Add Music")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(AppTheme.slate400)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add (\(selected.count))") {
                        onAdd(Array(selected))
                        dismiss()
                    }
                    .disabled(selected.isEmpty)
                    .foregroundColor(AppTheme.teal400)
                }
            }
        }
        .editorialFontEverywhere()
        .preferredColorScheme(AppTheme.isLight ? .light : .dark)
    }
}
