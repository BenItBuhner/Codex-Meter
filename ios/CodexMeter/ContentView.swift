import CodexMeterCore
import SwiftUI

struct ContentView: View {
    @Environment(AppModel.self) private var model
    @State private var moreSelected = false
    @State private var morePath: [UsageProvider] = []

    static let moreTag = "more"
    static var usesMoreTab: Bool { UIDevice.current.userInterfaceIdiom == .phone }

    var body: some View {
        @Bindable var model = model

        let showsPriority = model.settings.showPriority && model.hasPriorityContent
        let tabCount = model.enabledProviders.count + (showsPriority ? 1 : 0)
        let overflow = Self.usesMoreTab && tabCount > 5
        let ownProviders = overflow
            ? Array(model.enabledProviders.prefix(showsPriority ? 3 : 4))
            : model.enabledProviders
        let moreProviders = overflow ? Array(model.enabledProviders.dropFirst(ownProviders.count)) : []
        TabView(selection: Binding(
            get: {
                if overflow && (moreSelected || moreProviders.contains(model.selectedProvider)) {
                    return Self.moreTag
                }
                return model.isPriorityTabSelected && showsPriority ? AppModel.priorityTag : model.selectedProvider.rawValue
            },
            set: { tag in
                if tag == Self.moreTag {
                    moreSelected = true
                    if let shown = morePath.last {
                        model.select(provider: shown)
                    }
                    return
                }
                moreSelected = false
                if tag == AppModel.priorityTag {
                    model.setPriorityTabSelected(true)
                } else if let provider = UsageProvider(rawValue: tag) {
                    model.select(provider: provider)
                }
            }
        )) {
            if showsPriority {
                Tab("Priority", systemImage: "exclamationmark.circle", value: AppModel.priorityTag) {
                    NavigationStack {
                        PriorityView()
                    }
                    .toolbar(tabCount > 1 ? .visible : .hidden, for: .tabBar)
                }
                .accessibilityIdentifier("tab-priority")
            }
            ForEach(ownProviders) { provider in
                Tab(provider.displayName, image: provider.markImageName, value: provider.rawValue) {
                    NavigationStack {
                        DashboardView(provider: provider)
                    }
                    .toolbar(tabCount > 1 ? .visible : .hidden, for: .tabBar)
                }
            }
            if overflow {
                Tab("More", systemImage: "ellipsis", value: Self.moreTag) {
                    NavigationStack(path: $morePath) {
                        MoreList(providers: moreProviders)
                            .navigationDestination(for: UsageProvider.self) { provider in
                                DashboardView(provider: provider)
                                    .onAppear { model.select(provider: provider) }
                            }
                    }
                }
                .accessibilityIdentifier("tab-more")
            }
        }
        .tabViewStyle(.sidebarAdaptable)
        .appHaptics()
        .onChange(of: model.priorityProviders.map { model.usageSnapshot(for: $0)?.fetchedAt }) {
            Task { await model.syncLiveActivity() }
        }
        .tabViewSidebarBottomBar {
            Button {
                model.isShowingSettings = true
            } label: {
                Label("Settings", systemImage: "gearshape")
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .buttonStyle(.borderless)
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .accessibilityIdentifier("sidebar-settings")
        }
        .accountSheets()
        .sheet(isPresented: $model.isShowingSettings) {
            NavigationStack {
                SettingsView()
            }
        }
        .sheet(isPresented: $model.isShowingReset) {
            NavigationStack {
                ResetCreditView()
            }
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $model.isShowingSignIn) {
            NavigationStack {
                SignInView()
            }
            .interactiveDismissDisabled(model.isAuthenticating)
        }
        .fullScreenCover(isPresented: $model.isShowingOnboarding) {
            OnboardingView()
        }
        .sheet(isPresented: $model.isShowingWhatsNew, onDismiss: model.finishWhatsNew) {
            WhatsNewView()
        }
        .preferredColorScheme(model.settings.appearance.colorScheme)
        .onOpenURL { model.handle(url: $0) }
        .task {
            WatchSyncCoordinator.shared.start { await model.refreshForWatch() }
        }
        .onChange(of: model.watchProviders, initial: true) { _, providers in
            WatchSyncCoordinator.shared.publish(providers: providers,
                                                selectedID: model.selectedProvider.rawValue)
        }
        .onChange(of: model.selectedProvider) { _, selected in
            WatchSyncCoordinator.shared.publish(providers: model.watchProviders,
                                                selectedID: selected.rawValue)
        }
    }
}

private struct MoreList: View {
    let providers: [UsageProvider]

    var body: some View {
        List(providers) { provider in
            NavigationLink(value: provider) {
                Label {
                    Text(provider.displayName)
                } icon: {
                    ProviderMark(provider: provider)
                        .frame(width: 22, height: 22)
                }
            }
            .accessibilityIdentifier("more-\(provider.rawValue)")
        }
        .listStyle(.plain)
        .navigationTitle("More")
    }
}

#Preview {
    ContentView()
        .environment(AppModel.preview)
}
