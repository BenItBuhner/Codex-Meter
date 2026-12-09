import CodexMeterCore
import SwiftUI

/// The Grok Build tab: sign-in when signed out, otherwise the included-usage meter plus any pool and
/// extra-spend cards, in the order chosen in Grok Build's own Edit dashboard.
struct GrokBuildDashboardView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var body: some View {
        @Bindable var grokBuild = model.grokBuild

        ScrollView {
            LazyVStack(spacing: AppChrome.sectionSpacing) {
                if grokBuild.phase == .signedOut {
                    GrokBuildSignedOutView()
                        .frame(maxWidth: AppChrome.signedOutMaxWidth)
                } else {
                    if grokBuild.phase == .demo {
                        StatusBanner(
                            message: "Demo data — no Grok Build requests",
                            systemImage: "sparkles",
                            tint: .blue
                        )
                    }

                    if let error = grokBuild.visibleError {
                        StatusBanner(
                            message: error,
                            systemImage: "exclamationmark.triangle.fill",
                            tint: .orange
                        )
                    }

                    if let usage = grokBuild.usage {
                        GrokBuildStatusStrip(usage: usage, isCached: grokBuild.isUsingCachedData)
                        ProviderDashboardCards(provider: .grokBuild, usage: usage)
                    } else {
                        GrokBuildEmptyUsageCard()
                    }

                    GrokBuildPrivacyFootnote()
                }
            }
            .frame(maxWidth: AppChrome.contentMaxWidth)
            .dashboardColumnsFromWidth()
            .padding(.horizontal, horizontalSizeClass == .regular ? 28 : 16)
            .padding(.vertical, 18)
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Grok Build")
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                if grokBuild.phase != .signedOut {
                    NavigationLink {
                        DashboardEditView(provider: .grokBuild)
                    } label: {
                        Label("Edit dashboard", systemImage: "slider.horizontal.3")
                    }

                    Button {
                        Task { await model.grokBuild.refresh() }
                    } label: {
                        if grokBuild.isRefreshing {
                            ProgressView()
                        } else {
                            Label("Refresh", systemImage: "arrow.clockwise")
                        }
                    }
                    .disabled(grokBuild.isRefreshing)
                    .accessibilityLabel(grokBuild.isRefreshing ? "Refreshing Grok Build usage" : "Refresh Grok Build usage")
                }

                Button {
                    model.isShowingSettings = true
                } label: {
                    Label("Settings", systemImage: "gearshape")
                }
                // The account button sits at the far right, like Android's dashboards.
                if grokBuild.phase != .signedOut {
                    AccountMenu(provider: .grokBuild)
                }
            }
        }
        .refreshable {
            await model.grokBuild.refresh()
        }
        .task {
            await model.grokBuild.tabOpened()
        }
        .sheet(isPresented: $grokBuild.isShowingSignIn, onDismiss: {
            if model.grokBuild.phase == .signedOut {
                model.grokBuild.cancelSignIn()
            }
        }, content: {
            NavigationStack {
                GrokBuildSignInView()
            }
        })
    }
}

private struct GrokBuildStatusStrip: View {
    let usage: UsageSnapshot
    let isCached: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                if !usage.planType.isEmpty {
                    PlanBadge(title: usage.planType)
                }
                TimelineView(.periodic(from: .now, by: 60)) { context in
                    HStack(spacing: 6) {
                        Image(systemName: isCached ? "internaldrive" : "checkmark.circle")
                            .foregroundStyle(isCached ? .orange : .secondary)
                        Text(
                            isCached
                                ? "Showing cached data · \(UsageFormat.updated(fetchedAt: usage.fetchedAt, now: context.date))"
                                : UsageFormat.updated(fetchedAt: usage.fetchedAt, now: context.date)
                        )
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .accessibilityElement(children: .combine)
                }
                Spacer(minLength: 0)
            }

            if usage.limitReached {
                Label("Grok Build's included usage is used up until it refreshes.", systemImage: "exclamationmark.circle.fill")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.orange)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 4)
    }
}

private struct GrokBuildEmptyUsageCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let grokBuild = model.grokBuild

        VStack(alignment: .leading, spacing: 10) {
            if grokBuild.isRefreshing {
                HStack(spacing: 10) {
                    ProgressView()
                    Text("Loading Grok Build usage…")
                }
                .font(.headline)
            } else {
                Label("No Grok Build usage loaded yet", systemImage: "rectangle.slash")
                    .font(.headline)
                Text("Pull to refresh or tap Refresh.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                Button("Refresh now") {
                    Task { await model.grokBuild.refresh() }
                }
                .buttonStyle(.bordered)
            }
        }
        .padding(AppChrome.cardPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface()
    }
}

private struct GrokBuildSignedOutView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(spacing: 22) {
            Image(systemName: "gauge.with.dots.needle.50percent")
                .font(.system(size: 58, weight: .medium))
                .foregroundStyle(.tint)
                .symbolRenderingMode(.hierarchical)
                .accessibilityHidden(true)

            VStack(spacing: 8) {
                Text("Your Grok Build usage at a glance")
                    .font(.title2.bold())
                    .multilineTextAlignment(.center)
                Text("Connect your Grok Build account to see how much included usage is left and when it refreshes, plus any extra spend on top of your plan.")
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }

            VStack(spacing: 12) {
                Button(UsageProvider.grokBuild.signInLabel) {
                    model.grokBuild.isShowingSignIn = true
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .frame(maxWidth: .infinity)

                if model.mode == .signedOut {
                    Button("Explore demo") {
                        Task { await model.enterDemo() }
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.large)
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(maxWidth: 420)

            Label("Signing in to Grok Build does not affect your other accounts.", systemImage: "person.2")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(28)
        .cardSurface()
    }
}

private struct GrokBuildPrivacyFootnote: View {
    var body: some View {
        Label {
            Text("Grok Build tokens stay in Keychain, separate from your other accounts. Requests go directly to Grok Build, only when this tab opens with data older than five minutes or when you refresh.")
        } icon: {
            Image(systemName: "lock.shield.fill")
                .foregroundStyle(.tint)
        }
        .font(.footnote)
        .foregroundStyle(.secondary)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 4)
        .accessibilityElement(children: .combine)
    }
}

/// Grok Build's browser sign-in: approve the login on cursor.com and Codex Meter picks up the
/// tokens on its own. Nothing to paste; the password is entered only on Grok Build's page.
struct GrokBuildSignInView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var browserURL: URL?
    @State private var showingBrowser = false

    var body: some View {
        let grokBuild = model.grokBuild

        ScrollView {
            VStack(spacing: 24) {
                VStack(spacing: 20) {
                    Image(systemName: "person.crop.circle.badge.checkmark")
                        .font(.system(size: 54))
                        .foregroundStyle(.tint)
                        .symbolRenderingMode(.hierarchical)
                        .accessibilityHidden(true)

                    VStack(spacing: 8) {
                        Text(UsageProvider.grokBuild.signInLabel)
                            .font(.title2.bold())
                        Text("Codex Meter uses the same sign-in as the Grok Build editor. Log in on cursor.com and approve the request; this screen finishes on its own. Your password is never visible to this app.")
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }

                    if grokBuild.isWaitingForBrowser {
                        HStack(spacing: 10) {
                            ProgressView()
                            Text("Waiting for you to approve in the browser…")
                        }
                        .font(.subheadline)
                        .foregroundStyle(.secondary)

                        Button("Open Grok Build sign-in again") {
                            browserURL = grokBuild.login?.loginURL
                            showingBrowser = browserURL != nil
                        }
                        .font(.footnote)
                    } else {
                        Button("Open Grok Build sign-in") {
                            browserURL = model.grokBuild.beginSignIn()
                            showingBrowser = true
                        }
                        .buttonStyle(.borderedProminent)
                        .controlSize(.large)
                    }
                }
                .padding(AppChrome.cardPadding)
                .frame(maxWidth: .infinity)
                .cardSurface()

                if let error = grokBuild.authenticationError {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .font(.footnote)
                        .foregroundStyle(.red)
                        .multilineTextAlignment(.center)
                        .bannerSurface(tint: .red)
                }
            }
            .frame(maxWidth: 520)
            .padding(28)
            .frame(maxWidth: .infinity)
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Connect Grok Build")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Cancel") {
                    model.grokBuild.cancelSignIn()
                    dismiss()
                }
            }
        }
        .sheet(isPresented: $showingBrowser) {
            if let browserURL {
                SafariView(url: browserURL)
                    .ignoresSafeArea()
            }
        }
    }
}
