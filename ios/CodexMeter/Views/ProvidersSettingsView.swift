import CodexMeterCore
import SwiftUI

/// Settings → Providers: accounts and dashboard tabs in one list, as on Android. Each connected
/// (or shown) provider has its account line, a switch for its tab and a page of its own; Edit
/// reorders the tabs, and Add account connects another service.
struct ProvidersSettingsView: View {
    @Environment(AppModel.self) private var model
    @State private var editMode: EditMode = .inactive
    @State private var signingIn: UsageProvider?
    @State private var confirmingSignOut: UsageProvider?

    private var shown: [UsageProvider] {
        model.providerOrder.filter { model.enabledProviders.contains($0) || model.isSignedIn($0) }
    }

    var body: some View {
        let shown = shown
        List {
            Section {
                ForEach(shown) { provider in
                    NavigationLink {
                        ProviderSettingsView(provider: provider)
                    } label: {
                        row(provider)
                    }
                    .accessibilityIdentifier("provider-\(provider.rawValue)")
                }
                .onMove { source, destination in
                    model.moveProviders(shown, fromOffsets: source, toOffset: destination)
                }
            } header: {
                Text("On your dashboard")
            }

            Section {
                Button {
                    DiagnosticLog.info("user", "add_account_opened")
                    model.isAddingAccount = true
                } label: {
                    Label {
                        Text("Add account")
                            .foregroundStyle(Color.primary)
                    } icon: {
                        Image(systemName: "plus")
                            .foregroundStyle(Color.green)
                    }
                }
                .accessibilityIdentifier("account-add")
            }
        }
        .environment(\.editMode, $editMode)
        #if os(iOS)
        .toolbar { EditButton() }
        #endif
        .navigationTitle("Providers")
        .navigationBarTitleDisplayMode(.inline)
        .providerAccountPresentations(signingIn: $signingIn, confirmingSignOut: $confirmingSignOut)
    }

    private func row(_ provider: UsageProvider) -> some View {
        HStack(spacing: 12) {
            ProviderMark(provider: provider)
                .frame(width: 22, height: 22)
            // Connected rows are just the name; the provider's page has the email and plan.
            VStack(alignment: .leading, spacing: 2) {
                Text(provider.displayName)
                if !model.isSignedIn(provider) {
                    Text("Not signed in")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            Toggle("Show \(provider.displayName) tab", isOn: binding(for: provider))
                .labelsHidden()
                .disabled(model.enabledProviders == [provider])
        }
    }

    private func binding(for provider: UsageProvider) -> Binding<Bool> {
        Binding(
            get: { model.enabledProviders.contains(provider) },
            set: { model.setProvider(provider, enabled: $0) }
        )
    }
}

/// Settings → Providers → one provider: its account, its tab and cards, and Sign out (or Sign in).
struct ProviderSettingsView: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model
    @State private var signingIn: UsageProvider?
    @State private var confirmingSignOut: UsageProvider?
    @State private var accounts: [ProviderAccountInfo] = []
    @State private var confirmingAccount: ProviderAccountInfo?
    @State private var addingAccount: UsageProvider?

    var body: some View {
        let signedIn = model.isSignedIn(provider)
        Form {
            if signedIn || !accounts.isEmpty {
                // Every account of this provider: tap one to show it, swipe (or right-click) to
                // sign out of it, and Add Account for another sign-in to the same provider.
                Section {
                    ForEach(accounts) { account in
                        Button {
                            guard !account.active else { return }
                            Task { await model.switchAccount(provider, to: account.key) }
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: "person.crop.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.secondary)
                                    .accessibilityHidden(true)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(account.label)
                                        .foregroundStyle(Color.primary)
                                    if !account.plan.isEmpty {
                                        Text(account.plan)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                if account.active {
                                    Image(systemName: "checkmark")
                                        .foregroundStyle(Color.accentColor)
                                        .accessibilityLabel("Shown")
                                }
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("account-row-\(accounts.firstIndex(of: account) ?? 0)")
                        .accessibilityAddTraits(account.active ? .isSelected : [])
                        .swipeActions {
                            Button("Sign out", role: .destructive) { confirmingAccount = account }
                        }
                        .contextMenu {
                            if !account.active {
                                Button("Show this account", systemImage: "checkmark") {
                                    Task { await model.switchAccount(provider, to: account.key) }
                                }
                            }
                            Button("Sign out", systemImage: "rectangle.portrait.and.arrow.right", role: .destructive) {
                                confirmingAccount = account
                            }
                        }
                    }
                    Button {
                        // Its own sheet: this page may itself be in a sheet (Settings, Manage accounts).
                        if model.addAccount(to: provider) { addingAccount = provider }
                    } label: {
                        Label("Add account", systemImage: "plus")
                    }
                    .accessibilityIdentifier("provider-add-account")
                } header: {
                    Text("Accounts")
                } footer: {
                    if accounts.count > 1 {
                        Text("The checked account is the one on your dashboard, widgets and alerts. The others keep their usage until you switch back.")
                    }
                }
            } else {
                Section("Account") {
                    Button("Sign in to \(provider.displayName)") {
                        signingIn = provider
                    }
                    .accessibilityIdentifier("provider-sign-in")
                }
            }

            Section("Dashboard") {
                Toggle("Show on dashboard", isOn: Binding(
                    get: { model.enabledProviders.contains(provider) },
                    set: { model.setProvider(provider, enabled: $0) }
                ))
                .disabled(model.enabledProviders == [provider])
                NavigationLink("Arrange cards") {
                    DashboardEditView(provider: provider)
                }
            }

            if signedIn, let shown = accounts.first(where: \.active) {
                Section {
                    Button(accounts.count > 1 ? "Sign out of \(shown.label)" : "Sign out", role: .destructive) {
                        confirmingAccount = shown
                    }
                    .accessibilityIdentifier("provider-sign-out")
                } footer: {
                    Text(accounts.count > 1
                        ? "Removes this account's sign-in and cached usage from this device. Your other \(provider.displayName) accounts stay signed in."
                        : "Removes this account's sign-in and cached usage from this device. Other accounts stay signed in.")
                }
            }
        }
        // Grouped, like System Settings: on the Mac a plain Form lays its sections out in two
        // columns, which squeezes the account rows into the right half of a sheet.
        .formStyle(.grouped)
        .navigationTitle(provider.displayName)
        .navigationBarTitleDisplayMode(.inline)
        .providerAccountPresentations(
            signingIn: $signingIn,
            confirmingSignOut: $confirmingSignOut,
            addsAccounts: false
        )
        .confirmationDialog(
            confirmingAccount.map { "Sign out of \($0.label)?" } ?? "Sign out?",
            isPresented: Binding(
                get: { confirmingAccount != nil },
                set: { if !$0 { confirmingAccount = nil } }
            ),
            titleVisibility: .visible,
            presenting: confirmingAccount
        ) { account in
            Button("Sign out", role: .destructive) {
                Task { await model.signOut(provider: provider, account: account) }
            }
            Button("Cancel", role: .cancel) {}
        } message: { _ in
            Text(accounts.count > 1
                ? "Removes this \(provider.accountName) sign-in and its cached usage from this device. Your other \(provider.displayName) accounts stay signed in."
                : "Removes the \(provider.accountName) sign-in and cached \(provider.displayName) usage from this device. Your other accounts are not affected.")
        }
        .sheet(item: $addingAccount) { provider in
            ProviderSignInScreen(provider: provider)
                #if os(macOS)
                .frame(minWidth: 520, idealWidth: 560, minHeight: 460, idealHeight: 560)
                #endif
        }
        .task(id: model.accountsRevision) {
            accounts = await model.accounts(for: provider)
            // A finished sign-in changes the accounts: the sign-in sheet's job is done.
            if addingAccount != nil, model.isSignedIn(provider) { addingAccount = nil }
        }
    }
}
