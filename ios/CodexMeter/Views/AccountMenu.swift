import CodexMeterCore
import SwiftUI

/// The dashboard's account button: Apple's pull-down menu (a toolbar `Menu`) listing the
/// provider's accounts with a checkmark on the one shown, then Add Account and Manage Accounts.
/// Choosing an account shows it; the others keep their numbers.
struct AccountMenu: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model
    @State private var accounts: [ProviderAccountInfo] = []

    var body: some View {
        Menu {
            Section(provider.displayName) {
                Picker("Shown account", selection: selection) {
                    ForEach(accounts) { account in
                        // A menu shows the second line as the item's subtitle.
                        VStack {
                            Text(account.label)
                            if !account.plan.isEmpty { Text(account.plan) }
                        }
                        .tag(account.key)
                    }
                }
                .pickerStyle(.inline)
            }
            Section {
                Button {
                    if model.addAccount(to: provider) { model.addingAccountFor = provider }
                } label: {
                    Label("Add account", systemImage: "plus")
                }
                .accessibilityIdentifier("account-menu-add")
                Button {
                    model.managingAccountsFor = provider
                } label: {
                    Label("Manage accounts", systemImage: "person.2")
                }
                .accessibilityIdentifier("account-menu-manage")
            }
        } label: {
            Label("Accounts", systemImage: "person.crop.circle")
        }
        .accessibilityIdentifier("account-menu")
        .task(id: model.accountsRevision) {
            accounts = await model.accounts(for: provider)
        }
    }

    private var selection: Binding<String> {
        Binding(
            get: { accounts.first(where: \.active)?.key ?? "" },
            set: { key in
                guard key != accounts.first(where: \.active)?.key else { return }
                Task { await model.switchAccount(provider, to: key) }
            }
        )
    }
}

extension View {
    /// The sheets behind the account menu: another account's sign-in, and Manage Accounts (the
    /// provider's settings page). Attach once, at the root.
    func accountSheets() -> some View {
        modifier(AccountSheets())
    }
}

private struct AccountSheets: ViewModifier {
    @Environment(AppModel.self) private var model

    func body(content: Content) -> some View {
        @Bindable var model = model
        content
            .sheet(item: $model.addingAccountFor) { provider in
                ProviderSignInScreen(provider: provider)
                    #if os(macOS)
                    .frame(minWidth: 520, idealWidth: 560, minHeight: 460, idealHeight: 560)
                    #endif
            }
            // A sign-in for another account changes the provider's accounts: the sheet's job is done.
            .onChange(of: model.accountsRevision) { _, _ in
                if let provider = model.addingAccountFor, model.isSignedIn(provider) {
                    model.addingAccountFor = nil
                }
            }
            .sheet(item: $model.managingAccountsFor) { provider in
                #if os(macOS)
                // A Mac sheet has no navigation bar: a title above the grouped form and Done at
                // the bottom right, like the account sheets in System Settings.
                NavigationStack {
                    VStack(spacing: 0) {
                        HStack(spacing: 10) {
                            ProviderMark(provider: provider)
                                .frame(width: 22, height: 22)
                            Text("\(provider.displayName) accounts")
                                .font(.title3.weight(.semibold))
                            Spacer()
                        }
                        .padding(.horizontal, 20)
                        .padding(.top, 18)
                        .padding(.bottom, 4)
                        ProviderSettingsView(provider: provider)
                        Divider()
                        HStack {
                            Spacer()
                            Button("Done") { model.managingAccountsFor = nil }
                                .keyboardShortcut(.defaultAction)
                        }
                        .padding(16)
                    }
                }
                .frame(minWidth: 500, idealWidth: 540, minHeight: 540, idealHeight: 620)
                #else
                NavigationStack {
                    ProviderSettingsView(provider: provider)
                        .toolbar {
                            ToolbarItem(placement: .confirmationAction) {
                                Button("Done") { model.managingAccountsFor = nil }
                            }
                        }
                }
                #endif
            }
    }
}
