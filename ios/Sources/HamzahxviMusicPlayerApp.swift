import SwiftUI

@main
struct HamzahxviMusicPlayerApp: App {
    @StateObject private var vm = LibraryViewModel()
    @Environment(\.scenePhase) private var scenePhase

    init() {
        AppTheme.registerBundledFonts()
    }

    var body: some Scene {
        WindowGroup {
            ContentView(vm: vm)
                .editorialFontEverywhere()
                .preferredColorScheme(OldMoneyThemeId.from(id: vm.themeId).isLight ? .light : .dark)
                .onChange(of: scenePhase) { phase in
                    if phase == .active {
                        Task { await vm.scanLibrary() }
                    } else {
                        vm.savePlaybackStateNow()
                    }
                }
        }
    }
}
