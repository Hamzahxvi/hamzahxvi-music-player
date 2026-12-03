import SwiftUI
import UniformTypeIdentifiers

struct SyncView: View {
    @ObservedObject var vm: LibraryViewModel

    @State private var ipText = ""
    @State private var pinText = ""
    @State private var selectedPort = WifiSyncClient.defaultPort
    @State private var showAdvanced = false
    @State private var showJsonImporter = false
    @State private var showAudioImporter = false

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // Primary 1-Tap Wi-Fi Sync Card
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 8) {
                        Image(systemName: "wifi")
                            .foregroundColor(AppTheme.teal400)
                        Text("Easy Wi-Fi Sync with PC")
                            .font(AppTheme.editorialFont(size: 16, weight: .bold))
                            .foregroundColor(AppTheme.slate100)
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("1. On your Windows PC, click Sync → Start Wi-Fi Sync.")
                            .font(AppTheme.editorialFont(size: 12))
                            .foregroundColor(AppTheme.slate200)
                        Text("2. Tap your PC below, enter the 4-digit code, and tap Sync Now.")
                            .font(AppTheme.editorialFont(size: 12))
                            .foregroundColor(AppTheme.slate200)
                        Text("Songs save permanently on your iPhone — plays 100% offline even when your PC is off.")
                            .font(AppTheme.editorialFont(size: 11))
                            .foregroundColor(AppTheme.teal400)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(AppTheme.slate950)
                    .cornerRadius(10)

                    // Discovered Windows PCs
                    if !vm.discoveredPcs.isEmpty {
                        Text("FOUND ON YOUR WI-FI")
                            .font(AppTheme.editorialFont(size: 10, weight: .bold))
                            .tracking(1)
                            .foregroundColor(AppTheme.teal400)

                        ForEach(vm.discoveredPcs) { pc in
                            let selected = ipText == pc.ip
                            Button {
                                ipText = pc.ip
                                selectedPort = pc.port
                            } label: {
                                HStack(spacing: 10) {
                                    Image(systemName: "desktopcomputer")
                                        .font(AppTheme.editorialFont(size: 20))
                                        .foregroundColor(AppTheme.teal400)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(pc.pcName)
                                            .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                                            .foregroundColor(AppTheme.slate100)
                                        Text("\(pc.trackCount) songs · \(pc.ip)")
                                            .font(AppTheme.editorialFont(size: 11))
                                            .foregroundColor(AppTheme.slate400)
                                    }
                                    Spacer()
                                    Text(selected ? "SELECTED" : "TAP")
                                        .font(AppTheme.editorialFont(size: 10, weight: .bold))
                                        .foregroundColor(AppTheme.teal300)
                                }
                                .padding(12)
                                .background(selected ? AppTheme.teal500.opacity(0.16) : AppTheme.slate950)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(selected ? AppTheme.teal400 : AppTheme.slate800, lineWidth: 1)
                                )
                                .cornerRadius(10)
                            }
                        }
                    } else {
                        HStack(spacing: 10) {
                            ProgressView()
                                .tint(AppTheme.teal400)
                                .scaleEffect(0.85)
                            Text("Scanning Wi-Fi for your Windows PC...")
                                .font(AppTheme.editorialFont(size: 12))
                                .foregroundColor(AppTheme.slate400)
                            Spacer()
                            Button {
                                vm.startPcDiscovery(forceRescan: true)
                            } label: {
                                Text("Scan Again")
                                    .font(AppTheme.editorialFont(size: 11, weight: .semibold))
                                    .foregroundColor(AppTheme.teal400)
                            }
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(AppTheme.slate950.opacity(0.75))
                        .cornerRadius(10)

                        VStack(alignment: .leading, spacing: 4) {
                            Text("PC Address (or wait for auto-find)")
                                .font(AppTheme.editorialFont(size: 11, weight: .medium))
                                .foregroundColor(AppTheme.slate400)
                            TextField("e.g. 192.168.1.58", text: $ipText)
                                .keyboardType(.URL)
                                .autocorrectionDisabled()
                                .textInputAutocapitalization(.never)
                                .foregroundColor(AppTheme.slate100)
                                .padding(11)
                                .background(AppTheme.slate950)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(AppTheme.slate800, lineWidth: 1)
                                )
                                .cornerRadius(10)
                        }
                    }

                    // 4-Digit Code
                    VStack(alignment: .leading, spacing: 4) {
                        Text("4-Digit Code from PC")
                            .font(AppTheme.editorialFont(size: 11, weight: .medium))
                            .foregroundColor(AppTheme.slate400)
                        TextField("e.g. 4829", text: $pinText)
                            .keyboardType(.numberPad)
                            .foregroundColor(AppTheme.slate100)
                            .padding(11)
                            .background(AppTheme.slate950)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .stroke(AppTheme.slate800, lineWidth: 1)
                            )
                            .cornerRadius(10)
                    }

                    // Progress
                    if vm.wifiSyncProgress.active {
                        VStack(alignment: .leading, spacing: 6) {
                            let frac = vm.wifiSyncProgress.total > 0
                                ? Double(vm.wifiSyncProgress.completed) / Double(vm.wifiSyncProgress.total)
                                : 0
                            ProgressView(value: min(max(frac, 0), 1))
                                .tint(AppTheme.teal400)
                            Text(vm.wifiSyncProgress.message)
                                .font(AppTheme.editorialFont(size: 12))
                                .foregroundColor(AppTheme.teal300)
                        }
                    }

                    // Primary Sync Button
                    Button {
                        vm.syncFromWindowsPc(ip: ipText, port: selectedPort, pin: pinText)
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "arrow.down.circle.fill")
                            Text("Sync Now (PC → iPhone)")
                                .font(AppTheme.editorialFont(size: 14, weight: .semibold))
                        }
                        .foregroundColor(AppTheme.slate950)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(
                            (!vm.wifiSyncProgress.active && !ipText.isEmpty && pinText.count >= 4)
                                ? AppTheme.teal500
                                : AppTheme.slate800
                        )
                        .cornerRadius(10)
                    }
                    .disabled(vm.wifiSyncProgress.active || ipText.isEmpty || pinText.count < 4)

                    // Push Phone Changes Back to PC
                    Button {
                        vm.pushChangesToWindowsPc(ip: ipText, port: selectedPort, pin: pinText)
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "arrow.up.circle")
                                .foregroundColor(AppTheme.teal400)
                            Text("Send iPhone Playlists & Favourites to PC")
                                .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                .foregroundColor(AppTheme.slate200)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(AppTheme.slate700, lineWidth: 1)
                        )
                    }
                    .disabled(vm.wifiSyncProgress.active || ipText.isEmpty || pinText.count < 4)

                    if let msg = vm.syncMessage {
                        Text(msg)
                            .font(AppTheme.editorialFont(size: 12))
                            .foregroundColor(vm.syncIsError ? AppTheme.rose400 : AppTheme.teal300)
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background((vm.syncIsError ? AppTheme.rose400 : AppTheme.teal500).opacity(0.14))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke((vm.syncIsError ? AppTheme.rose400 : AppTheme.teal500).opacity(0.4), lineWidth: 1)
                            )
                            .cornerRadius(8)
                    }
                }
                .padding(16)
                .background(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: 14)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(14)

                // iPhone Library Card + Import from Files
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("iPhone Offline Library")
                            .font(AppTheme.editorialFont(size: 13, weight: .semibold))
                            .foregroundColor(AppTheme.slate200)
                        Text("\(vm.visibleTracks.count) songs · \(vm.playlists.count) playlists · \(vm.favourites.count) favourites")
                            .font(AppTheme.editorialFont(size: 11))
                            .foregroundColor(AppTheme.slate400)
                    }
                    Spacer()
                    Button {
                        showAudioImporter = true
                    } label: {
                        Text("+ Import")
                            .font(AppTheme.editorialFont(size: 12, weight: .semibold))
                            .foregroundColor(AppTheme.teal300)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(AppTheme.slate950)
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(AppTheme.slate700, lineWidth: 1)
                            )
                            .cornerRadius(8)
                    }
                    Button {
                        Task { await vm.scanLibrary() }
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .foregroundColor(AppTheme.slate300)
                            .padding(8)
                            .background(AppTheme.slate950)
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(AppTheme.slate700, lineWidth: 1)
                            )
                            .cornerRadius(8)
                    }
                }
                .padding(14)
                .background(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(12)

                // Collapsible Manual IP / Backup File
                VStack(spacing: 0) {
                    Button {
                        withAnimation { showAdvanced.toggle() }
                    } label: {
                        HStack {
                            Text("Manual PC IP or Backup File (Optional)")
                                .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                .foregroundColor(AppTheme.slate400)
                            Spacer()
                            Image(systemName: showAdvanced ? "chevron.up" : "chevron.down")
                                .font(AppTheme.editorialFont(size: 12))
                                .foregroundColor(AppTheme.slate400)
                        }
                        .padding(14)
                    }

                    if showAdvanced {
                        VStack(spacing: 10) {
                            TextField("PC IP Address (e.g. 192.168.1.5)", text: $ipText)
                                .keyboardType(.numbersAndPunctuation)
                                .foregroundColor(AppTheme.slate100)
                                .padding(10)
                                .background(AppTheme.slate950)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(AppTheme.slate800, lineWidth: 1)
                                )
                                .cornerRadius(8)

                            HStack(spacing: 8) {
                                Button {
                                    showJsonImporter = true
                                } label: {
                                    Text("Import JSON")
                                        .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                        .foregroundColor(AppTheme.teal300)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 9)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 8)
                                                .stroke(AppTheme.slate700, lineWidth: 1)
                                        )
                                }
                                Button {
                                    vm.exportSyncJSONToDocuments()
                                } label: {
                                    Text("Export JSON")
                                        .font(AppTheme.editorialFont(size: 12, weight: .medium))
                                        .foregroundColor(AppTheme.slate200)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 9)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 8)
                                                .stroke(AppTheme.slate700, lineWidth: 1)
                                        )
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.bottom, 14)
                    }
                }
                .background(AppTheme.slate900)
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(AppTheme.slate800, lineWidth: 1)
                )
                .cornerRadius(12)
            }
            .padding(16)
        }
        .background(AppTheme.slate950)
        .onAppear {
            if ipText.isEmpty { ipText = vm.lastWifiIp }
            if pinText.isEmpty { pinText = vm.lastWifiPin }
            vm.startPcDiscovery()
        }
        .onDisappear {
            vm.stopPcDiscovery()
        }
        .onChange(of: vm.discoveredPcs) { pcs in
            if ipText.isEmpty, let first = pcs.first {
                ipText = first.ip
                selectedPort = first.port
            }
        }
        .fileImporter(
            isPresented: $showJsonImporter,
            allowedContentTypes: [.json],
            allowsMultipleSelection: false
        ) { result in
            if case .success(let urls) = result, let first = urls.first {
                vm.importSyncJSONFile(first)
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
    }
}
