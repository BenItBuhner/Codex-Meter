import CodexMeterCore
import SwiftUI

struct ProvidersSettingsView: View {
    @Environment(AppModel.self) private var model
    @State private var editMode: EditMode = .inactive
    @State private var signingIn: UsageProvider?
    @State private var confirmingSignOut: UsageProvider?

    private var shown: [UsageProvider] {
        model.providerOrder.filter { model.isEnabled($0) || model.isFamilySignedIn($0) }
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
            VStack(alignment: .leading, spacing: 2) {
                Text(provider.displayName)
                if !model.isFamilySignedIn(provider) {
                    Text("Not signed in")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            Toggle("Show \(provider.displayName) tab", isOn: binding(for: provider))
                .labelsHidden()
                .disabled(model.isOnlyEnabled(provider))
        }
    }

    private func binding(for provider: UsageProvider) -> Binding<Bool> {
        Binding(
            get: { model.isEnabled(provider) },
            set: { model.setProvider(provider, enabled: $0) }
        )
    }
}

struct ProviderSettingsView: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model
    @State private var signingIn: UsageProvider?
    @State private var confirmingSignOut: UsageProvider?
    @State private var accounts: [ProviderAccountInfo] = []
    @State private var confirmingAccount: ProviderAccountInfo?
    @State private var addingAccount: UsageProvider?

    var body: some View {
        let signedIn = model.isFamilySignedIn(provider)
        Form {
            if signedIn || !accounts.isEmpty {
                Section {
                    ForEach(accounts) { account in
                        Button {
                            guard !account.active else { return }
                            Task { await model.showAccount(account, in: provider) }
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: "person.crop.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.secondary)
                                    .accessibilityHidden(true)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(account.label)
                                        .foregroundStyle(Color.primary)
                                    if !account.detail.isEmpty {
                                        Text(account.detail)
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
                                    Task { await model.showAccount(account, in: provider) }
                                }
                            }
                            Button("Sign out", systemImage: "rectangle.portrait.and.arrow.right", role: .destructive) {
                                confirmingAccount = account
                            }
                        }
                    }
                    Button {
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

            if ProviderFamily.choosesAccountKind(provider) {
                Section {
                    Picker("Logo", selection: Binding(
                        get: { model.grokLogo },
                        set: { model.setGrokLogo($0) }
                    )) {
                        Text(UsageProvider.grokBuild.backendName).tag(ProviderFamily.logoGrokBuild)
                        Text(UsageProvider.grok.backendName).tag(ProviderFamily.logoGrok)
                    }
                    .accessibilityIdentifier("provider-logo")
                }
            }

            Section("Dashboard") {
                Toggle("Show on dashboard", isOn: Binding(
                    get: { model.isEnabled(provider) },
                    set: { model.setProvider(provider, enabled: $0) }
                ))
                .disabled(model.isOnlyEnabled(provider))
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
                Task { await model.signOut(provider: account.provider, account: account) }
            }
            Button("Cancel", role: .cancel) {}
        } message: { account in
            Text(accounts.count > 1
                ? "Removes this \(account.provider.accountName) sign-in and its cached usage from this device. Your other \(provider.displayName) accounts stay signed in."
                : "Removes the \(account.provider.accountName) sign-in and cached \(provider.displayName) usage from this device. Your other accounts are not affected.")
        }
        .sheet(item: $addingAccount) { provider in
            ProviderSignInScreen(provider: provider)
                #if os(macOS)
                .frame(minWidth: 520, idealWidth: 560, minHeight: 460, idealHeight: 560)
                #endif
        }
        .task(id: model.accountsRevision) {
            accounts = await model.reloadFamilyAccounts(provider)
            if addingAccount != nil, model.isFamilySignedIn(provider) { addingAccount = nil }
        }
    }
}
