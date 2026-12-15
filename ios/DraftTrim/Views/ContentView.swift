import SwiftUI

struct ContentView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var selectedTab: Int = 0

    var body: some View {
        let s = store.strings
        NavigationView {
            TabView(selection: $selectedTab) {
                SurveyView()
                    .tabItem { Label(s.tabSurvey, systemImage: "scope") }
                    .tag(0)

                TrimmingView()
                    .tabItem { Label(s.tabTrimming, systemImage: "scalemass") }
                    .tag(1)

                LoadableView()
                    .tabItem { Label(s.tabLoadable, systemImage: "chart.bar.fill") }
                    .tag(2)

                TrimmingTableView()
                    .tabItem { Label(s.tabTable, systemImage: "tablecells") }
                    .tag(3)

                ReportView()
                    .tabItem { Label(s.tabReport, systemImage: "doc.text.fill") }
                    .tag(4)
            }
            .navigationTitle(store.vessel.name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Text("Rust v\(store.engineVersion)")
                        .font(.caption2.bold())
                        .padding(.horizontal, 6)
                        .padding(.vertical, 3)
                        .background(Color.accentColor.opacity(0.16))
                        .clipShape(Capsule())
                }
                ToolbarItemGroup(placement: .navigationBarTrailing) {
                    Button(store.lang.badge) {
                        store.toggleLanguage()
                    }
                    .font(.caption.bold())

                    Button {
                        store.toggleTheme()
                    } label: {
                        Image(systemName: store.isDark ? "sun.max.fill" : "moon.fill")
                    }

                    Button {
                        store.editVesselPresented = true
                    } label: {
                        Image(systemName: "slider.horizontal.3")
                    }
                }
            }
            .sheet(isPresented: $store.editVesselPresented) {
                EditVesselView()
                    .environmentObject(store)
            }
        }
        .navigationViewStyle(.stack)
    }
}
