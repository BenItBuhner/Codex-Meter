import CodexMeterCore
import SwiftUI

struct AccountMenu: View {
    static let allTag = "all"

    let provider: UsageProvider
    @Environment(AppModel.self) private var model

    var body: some View {
        let accounts = model.cachedFamilyAccounts(provider)
        Menu {
            Section(provider.displayName) {
                Picker("Shown account", selection: selection(accounts)) {
                    if accounts.count >= 2 {
                        Text(AppModel.allAccountsTitle)
                            .tag(Self.allTag)
                    }
                    ForEach(accounts) { account in
                        VStack {
                            Text(account.label)
                            if !account.detail.isEmpty { Text(account.detail) }
                        }
                        .tag(account.id)
                    }
                }
                .pickerStyle(.inline)
            }
        } label: {
            Label("Accounts", systemImage: "person.crop.circle")
        }
        .accessibilityIdentifier("account-menu")
        .task(id: model.accountsRevision &+ model.accountUsageRevision) {
            await model.reloadFamilyAccounts(provider)
        }
    }

    private func selection(_ accounts: [ProviderAccountInfo]) -> Binding<String> {
        Binding(
            get: {
                model.showsAllAccounts(provider) ? Self.allTag : accounts.first(where: \.active)?.id ?? ""
            },
            set: { tag in
                if tag == Self.allTag {
                    model.setAllAccounts(provider, all: true)
                    return
                }
                guard let account = accounts.first(where: { $0.id == tag }),
                      !account.active || model.showsAllAccounts(provider) else { return }
                Task { await model.showAccount(account, in: provider) }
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
                if let provider = model.addingAccountFor, model.isFamilySignedIn(provider) {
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
