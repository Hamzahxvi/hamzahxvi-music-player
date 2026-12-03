import PhotosUI
import SwiftUI

private let quickLanguages = ["Japanese", "Romaji", "English", "Malay", "Korean", "Chinese"]

struct EditTrackSheet: View {
    @ObservedObject var vm: LibraryViewModel
    let track: Track
    var onDeleted: (() -> Void)? = nil

    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var artist = ""
    @State private var album = ""
    @State private var genre = ""
    @State private var pickedItem: PhotosPickerItem? = nil
    @State private var pickedCoverData: Data? = nil
    @State private var removeCover = false

    @State private var entries: [LyricEntry] = []
    @State private var activeLang: String = ""
    @State private var showAddLangAlert = false
    @State private var customLangInput = ""
    @State private var pendingDeleteLang: String? = nil
    @State private var showDeleteSongConfirm = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // Cover Art Picker with Instant Preview
                    HStack(spacing: 14) {
                        AlbumArtView(
                            url: removeCover ? nil : track.fileURL,
                            customCoverURL: removeCover ? nil : track.customCoverURL,
                            previewImageData: removeCover ? nil : pickedCoverData,
                            size: 68,
                            cornerRadius: 10,
                            maxDecodePx: 256
                        )

                        VStack(alignment: .leading, spacing: 6) {
                            PhotosPicker(selection: $pickedItem, matching: .images) {
                                HStack(spacing: 6) {
                                    Image(systemName: "photo")
                                    Text(pickedCoverData != nil ? "New Cover Selected ✓" : "Choose Album Art")
                                }
                                .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                                .foregroundColor(AppTheme.teal300)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(AppTheme.slate900)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(AppTheme.slate700, lineWidth: 1)
                                )
                                .cornerRadius(8)
                            }

                            if (track.customCoverURL != nil || pickedCoverData != nil) && !removeCover {
                                Button("Reset to original cover") {
                                    pickedCoverData = nil
                                    pickedItem = nil
                                    removeCover = true
                                }
                                .font(AppTheme.editorialFont(size: 11))
                                .foregroundColor(AppTheme.rose400)
                            }
                        }
                        Spacer()
                    }

                    // Metadata Fields
                    fieldBox(label: "Title", text: $title)
                    fieldBox(label: "Artist", text: $artist)
                    fieldBox(label: "Album", text: $album)
                    fieldBox(label: "Genre (for Recap analytics)", text: $genre)

                    // Multi-Language Lyrics Header
                    HStack {
                        Text("MULTI-LANGUAGE LYRICS (\(entries.count))")
                            .font(AppTheme.editorialFont(size: 10, weight: .bold))
                            .tracking(1.0)
                            .foregroundColor(AppTheme.slate400)
                        Spacer()
                        Button {
                            customLangInput = ""
                            showAddLangAlert = true
                        } label: {
                            HStack(spacing: 3) {
                                Image(systemName: "plus")
                                Text("Custom Lang")
                            }
                            .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                            .foregroundColor(AppTheme.teal400)
                        }
                    }
                    .padding(.top, 4)

                    // Language Pills
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(entries) { entry in
                                let selected = entry.language == activeLang
                                HStack(spacing: 5) {
                                    Button {
                                        activeLang = entry.language
                                    } label: {
                                        Text(entry.language)
                                            .font(AppTheme.editorialFont(size: 11, weight: selected ? .semibold : .regular))
                                            .foregroundColor(selected ? AppTheme.teal300 : AppTheme.slate300)
                                    }
                                    Button {
                                        pendingDeleteLang = entry.language
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(AppTheme.editorialFont(size: 10))
                                            .foregroundColor(AppTheme.slate500)
                                    }
                                }
                                .padding(.horizontal, 9)
                                .padding(.vertical, 6)
                                .background(selected ? AppTheme.teal500.opacity(0.2) : AppTheme.slate900)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(selected ? AppTheme.teal400 : AppTheme.slate800, lineWidth: 1)
                                )
                                .cornerRadius(8)
                            }

                            ForEach(quickLanguages, id: \.self) { lang in
                                if !entries.contains(where: { $0.language.caseInsensitiveCompare(lang) == .orderedSame }) {
                                    Button {
                                        addOrSelectLanguage(lang)
                                    } label: {
                                        Text("+ \(lang)")
                                            .font(AppTheme.editorialFont(size: 11))
                                            .foregroundColor(AppTheme.slate400)
                                            .padding(.horizontal, 9)
                                            .padding(.vertical, 6)
                                            .background(AppTheme.slate900)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 8)
                                                    .stroke(AppTheme.slate800, lineWidth: 1)
                                            )
                                            .cornerRadius(8)
                                    }
                                }
                            }
                        }
                    }

                    // Active Language Editor
                    if let idx = entries.firstIndex(where: { $0.language == activeLang }) {
                        TextEditor(text: Binding(
                            get: { entries[idx].content },
                            set: { entries[idx].content = $0 }
                        ))
                        .font(AppTheme.editorialFont(size: 13))
                        .foregroundColor(AppTheme.slate100)
                        .scrollContentBackground(.hidden)
                        .frame(minHeight: 140, maxHeight: 220)
                        .padding(8)
                        .background(AppTheme.slate900)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(AppTheme.slate800, lineWidth: 1)
                        )
                        .cornerRadius(10)
                    } else {
                        Text("Tap a language above (e.g. + Japanese, + English) to add or edit lyrics.")
                            .font(AppTheme.editorialFont(size: 12))
                            .foregroundColor(AppTheme.slate500)
                    }

                    // Delete Song from Device
                    Button {
                        showDeleteSongConfirm = true
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "trash")
                            Text("Delete Song from Device")
                        }
                        .font(AppTheme.editorialFont(size: 13, weight: .semibold))
                        .foregroundColor(AppTheme.rose400)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(AppTheme.slate900)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(AppTheme.rose400.opacity(0.45), lineWidth: 1)
                        )
                        .cornerRadius(10)
                    }
                    .padding(.top, 8)
                }
                .padding(16)
            }
            .background(AppTheme.slate950)
            .navigationTitle("Edit Music Details")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(AppTheme.slate400)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        vm.saveTrackDetails(
                            relativeKey: track.relativeKey,
                            title: title,
                            artist: artist,
                            album: album,
                            genre: genre,
                            newCoverData: pickedCoverData,
                            removeCover: removeCover,
                            lyrics: entries
                        )
                        dismiss()
                    }
                    .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                    .foregroundColor(AppTheme.teal400)
                }
            }
            .task {
                title = track.title
                artist = track.artist
                album = track.album
                genre = track.genre
                let merged = await vm.loadMergedLyricsForEditor(track: track)
                entries = merged
                activeLang = merged.first?.language ?? ""
            }
            .onChange(of: pickedItem) { item in
                guard let item else { return }
                Task {
                    if let data = try? await item.loadTransferable(type: Data.self) {
                        pickedCoverData = data
                        removeCover = false
                    }
                }
            }
            .alert("Add Lyrics Language", isPresented: $showAddLangAlert) {
                TextField("e.g. Indonesian, Arabic, Romaji", text: $customLangInput)
                Button("Add") { addOrSelectLanguage(customLangInput) }
                Button("Cancel", role: .cancel) {}
            }
            .alert(
                "Delete Lyrics?",
                isPresented: Binding(
                    get: { pendingDeleteLang != nil },
                    set: { if !$0 { pendingDeleteLang = nil } }
                )
            ) {
                Button("Delete", role: .destructive) {
                    if let lang = pendingDeleteLang {
                        entries.removeAll { $0.language == lang }
                        if activeLang == lang {
                            activeLang = entries.first?.language ?? ""
                        }
                    }
                    pendingDeleteLang = nil
                }
                Button("Cancel", role: .cancel) { pendingDeleteLang = nil }
            } message: {
                Text("Are you sure you want to delete the \"\(pendingDeleteLang ?? "")\" lyrics for \"\(track.title)\"?")
            }
            .alert("Delete Song?", isPresented: $showDeleteSongConfirm) {
                Button("Delete Permanently", role: .destructive) {
                    vm.deleteTrack(track)
                    onDeleted?()
                    dismiss()
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("Permanently delete \"\(track.title)\" from your iPhone? This removes the audio file and removes it from your playlists.")
            }
        }
        .editorialFontEverywhere()
        .preferredColorScheme(AppTheme.isLight ? .light : .dark)
    }

    private func addOrSelectLanguage(_ lang: String) {
        let clean = lang.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        if let existing = entries.first(where: { $0.language.caseInsensitiveCompare(clean) == .orderedSame }) {
            activeLang = existing.language
        } else {
            entries.append(LyricEntry(language: clean, content: ""))
            activeLang = clean
        }
    }

    private func fieldBox(label: String, text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(AppTheme.editorialFont(size: 11, weight: .medium))
                .foregroundColor(AppTheme.slate400)
            TextField(label, text: text)
                .font(AppTheme.editorialFont(size: 14))
                .foregroundColor(AppTheme.slate100)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(10)
        }
    }
}
