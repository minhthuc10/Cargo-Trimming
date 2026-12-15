import SwiftUI

@main
struct DraftTrimApp: App {
    @StateObject private var store = MaritimeStore()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .preferredColorScheme(store.isDark ? .dark : .light)
        }
    }
}
