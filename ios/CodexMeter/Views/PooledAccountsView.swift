import CodexMeterCore
import SwiftUI

struct PooledAccountsSection: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model

    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { context in
            let pool = model.pooledUsage(for: provider, now: context.date)
            let meters = model.visiblePooledMeters(provider, pool: pool)
            VStack(alignment: .leading, spacing: AppChrome.sectionSpacing) {
                Text(AppModel.allAccountsHeading)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, 4)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("pooled-heading")

                if meters.isEmpty {
                    PooledAccountRows(provider: provider, lines: PooledUsage.idle(pool.members), now: context.date)
                    Text(AppModel.allAccountsEmpty)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)
                } else {
                    ForEach(meters) { meter in
                        UsageMeterCard(
                            title: LocalizedStringKey(meter.title),
                            systemImage: Self.systemImage(meter),
                            window: meter.window,
                            accent: Self.accent(meter),
                            fetchedAt: pool.fetchedAt ?? context.date
                        )
                        PooledAccountRows(provider: provider, lines: meter.lines, now: context.date)
                    }
                }

                if provider.hasFreeLimit,
                   model.settings.isDashboardSectionVisible(DashboardSections.freeLimit, for: provider) {
                    OpenCodeFreeResetCard()
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private static func systemImage(_ meter: PooledUsage.Meter) -> String {
        switch meter.sectionKey {
        case DashboardSections.fiveHour: "clock"
        case DashboardSections.weekly: "calendar"
        case DashboardSections.monthly: "calendar.badge.clock"
        default: "square.stack.3d.up"
        }
    }

    private static func accent(_ meter: PooledUsage.Meter) -> Color {
        switch meter.sectionKey {
        case DashboardSections.fiveHour: .orange
        case DashboardSections.weekly: .brown
        case DashboardSections.monthly: .indigo
        default: .teal
        }
    }
}

private struct PooledAccountRows: View {
    let provider: UsageProvider
    let lines: [PooledUsage.Line]
    let now: Date
    @Environment(AppModel.self) private var model

    var body: some View {
        VStack(spacing: 0) {
            ForEach(Array(lines.enumerated()), id: \.element.id) { index, line in
                if index > 0 {
                    Divider()
                        .padding(.leading, AppChrome.cardPadding)
                }
                Button {
                    Task { await model.showPooledAccount(line.member.id, in: provider) }
                } label: {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(line.member.title)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(Color.primary)
                                .lineLimit(1)
                            Text(PooledUsage.lineValue(line, now: now))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .monospacedDigit()
                        }
                        Spacer(minLength: 8)
                        Image(systemName: "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                            .accessibilityHidden(true)
                    }
                    .padding(.horizontal, AppChrome.cardPadding)
                    .padding(.vertical, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("pooled-account-\(index)")
                .accessibilityHint("Shows this account")
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardSurface()
    }
}

struct SignInKindList: View {
    let provider: UsageProvider
    let kinds: [UsageProvider]
    let pick: (UsageProvider) -> Void

    var body: some View {
        List {
            Section {
                ForEach(kinds) { kind in
                    Button {
                        pick(kind)
                    } label: {
                        HStack(spacing: 12) {
                            Image(UsageProvider.markImageName(kind, grokLogo: kind == .grok
                                ? ProviderFamily.logoGrok : ProviderFamily.logoGrokBuild))
                                .renderingMode(.template)
                                .resizable()
                                .scaledToFit()
                                .frame(width: 24, height: 24)
                                .foregroundStyle(.tint)
                                .accessibilityHidden(true)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(kind.backendName)
                                    .foregroundStyle(Color.primary)
                                Text(ProviderCatalog.kindSummary(kind))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.tertiary)
                                .accessibilityHidden(true)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("sign-in-kind-\(kind.rawValue)")
                }
            }
        }
        .navigationTitle("Sign in to \(provider.displayName)")
        .navigationBarTitleDisplayMode(.inline)
    }
}
