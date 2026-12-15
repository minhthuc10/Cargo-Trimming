import SwiftUI

struct ContentView: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        ZStack(alignment: .top) {
            // Root TabView with per-tab NavigationStack enables native iOS 26/27 Floating Liquid Glass TabBar & Glass Toolbars
            TabView(selection: $store.activeTab) {
                NavigationStack {
                    SurveyView()
                        .maritimeChrome(title: store.vessel.name)
                }
                .tabItem { Label(s.tabSurvey, systemImage: "scope") }
                .tag(0)

                NavigationStack {
                    TrimmingView()
                        .maritimeChrome(title: store.vessel.name)
                }
                .tabItem { Label(s.tabTrimming, systemImage: "scalemass") }
                .tag(1)

                NavigationStack {
                    LoadableView()
                        .maritimeChrome(title: store.vessel.name)
                }
                .tabItem { Label(s.tabLoadable, systemImage: "chart.bar.fill") }
                .tag(2)

                NavigationStack {
                    TrimmingTableView()
                        .maritimeChrome(title: store.vessel.name)
                }
                .tabItem { Label(s.tabTable, systemImage: "tablecells") }
                .tag(3)

                NavigationStack {
                    ReportView()
                        .maritimeChrome(title: store.vessel.name)
                }
                .tabItem { Label(s.tabReport, systemImage: "doc.text.fill") }
                .tag(4)
            }

            if let toast = store.toastMessage {
                Text(toast)
                    .font(.caption.bold())
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .maritimeGlassPill(interactive: false)
                    .padding(.top, 8)
                    .transition(.move(edge: .top).combined(with: .opacity))
                    .zIndex(10)
            }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.85), value: store.toastMessage)
        .sheet(isPresented: $store.editVesselPresented) {
            EditVesselView()
                .environmentObject(store)
        }
        .sheet(isPresented: $store.vesselManagerPresented) {
            VesselManagementView()
                .environmentObject(store)
        }
        .sheet(isPresented: $store.savedSurveysPresented) {
            SavedSurveysView()
                .environmentObject(store)
        }
        .sheet(isPresented: $store.saveSurveySheetPresented) {
            SaveSurveySheet()
                .environmentObject(store)
        }
        .alert(s.resetInputs, isPresented: $store.resetConfirmPresented) {
            Button(s.confirm, role: .destructive) { store.resetInputsKeepVessel() }
            Button(s.cancel, role: .cancel) {}
        } message: {
            Text("Clear all Draft Survey readings, Deductibles, Trimming, and Loadable voyage inputs while keeping \(store.vessel.name)'s particulars & hydrostatics?")
        }
    }
}

private struct MaritimeChromeModifier: ViewModifier {
    @EnvironmentObject var store: MaritimeStore
    let title: String

    func body(content: Content) -> some View {
        let s = store.strings
        content
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .scrollDismissesKeyboard(.interactively)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Menu {
                        Button {
                            store.vesselManagerPresented = true
                        } label: {
                            Label("\(s.vesselManagement) (\(store.fleet.count))", systemImage: "ferry")
                        }
                        Button {
                            store.editVesselPresented = true
                        } label: {
                            Label(s.editVessel, systemImage: "slider.horizontal.3")
                        }
                        Button {
                            store.savedSurveysPresented = true
                        } label: {
                            Label("\(s.savedSurveys) (\(store.savedSurveys.count))", systemImage: "bookmark")
                        }
                        Divider()
                        Button {
                            store.loadMeridianDemo()
                        } label: {
                            Label(s.loadMeridianDemo, systemImage: "flask")
                        }
                        Button(role: .destructive) {
                            store.resetConfirmPresented = true
                        } label: {
                            Label(s.resetInputs, systemImage: "arrow.counterclockwise")
                        }
                    } label: {
                        Label("Menu", systemImage: "line.3.horizontal")
                    }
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
    }
}

private extension View {
    func maritimeChrome(title: String) -> some View {
        modifier(MaritimeChromeModifier(title: title))
    }
}
