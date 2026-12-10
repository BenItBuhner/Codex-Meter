import CodexMeterCore
import SwiftUI

struct AccountMenu: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model
    @State private var accounts: [ProviderAccountInfo] = []

    var body: some View {
        Menu {
            Section(provider.displayName) {
                Picker("Shown account", selection: selection) {
                    ForEach(accounts) { account in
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
            .onChange(of: model.accountsRevision) { _, _ in
                if let provider = model.addingAccountFor, model.isSignedIn(provider) {
                    model.addingAccountFor = nil
                }
            }
            .sheet(item: $model.managingAccountsFor) { provider in
                #if os(macOS)
                NavigationStack {
                    VStack(spacing: 0) {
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
