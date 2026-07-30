import SwiftUI
import FirebaseCore

@main
struct LocalBuzzApp: App {
    init() {
        FirebaseApp.configure()
    }

    var body: some Scene {
        WindowGroup {
            // Chunk 4: route through Splash -> Auth/Onboarding/Main instead
            // of always showing the tab shell directly (Chunk 1's
            // placeholder root). See `Core/Navigation/RootView.swift`.
            RootView()
        }
    }
}
