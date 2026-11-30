import SwiftUI

@main
struct HamzahxviMusicPlayerApp: App {
    @StateObject private var vm = LibraryViewModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView(vm: vm)
                .preferredColorScheme(.dark)
                .onChange(of: scenePhase) { phase in
                    if phase == .active {
                        Task { await vm.scanLibrary() }
                    }
                }
        }
    }
}
