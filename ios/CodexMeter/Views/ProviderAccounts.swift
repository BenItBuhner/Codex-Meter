import CodexMeterCore
import SwiftUI

struct ProviderSignInScreen: View {
    let provider: UsageProvider

    var body: some View {
        NavigationStack {
            ProviderSignInContent(provider: provider)
        }
    }
}

struct ProviderSignInContent: View {
    let provider: UsageProvider
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var kind: UsageProvider?

    var body: some View {
        let kinds = ProviderCatalog.signInKinds(provider)
        Group {
            if kinds.count > 1, kind == nil {
                SignInKindList(provider: provider, kinds: kinds) { picked in
                    DiagnosticLog.info("user", "sign_in_kind_picked", details: ["provider": picked.rawValue])
                    kind = picked
                }
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Cancel") { dismiss() }
                    }
                }
            } else {
                BackendSignInContent(provider: kind ?? ProviderCatalog.signInMember(provider))
            }
        }
    }
}

struct BackendSignInContent: View {
    let provider: UsageProvider

    var body: some View {
        Group {
            switch provider {
            case .codex:
                SignInView()
            case .claudeCode:
                ClaudeSignInView()
            case .grokBuild:
                GrokBuildSignInView()
            default:
                AddedProviderSignInView(provider: provider)
            }
        }
    }
}

extension View {
    func providerSignInSheet(_ provider: Binding<UsageProvider?>) -> some View {
        modifier(ProviderSignInSheetModifier(provider: provider))
    }

    func providerAccountPresentations(
        signingIn: Binding<UsageProvider?>,
        confirmingSignOut: Binding<UsageProvider?>,
        addsAccounts: Bool = true
    ) -> some View {
        modifier(ProviderAccountPresentations(
            signingIn: signingIn,
            confirmingSignOut: confirmingSignOut,
            addsAccounts: addsAccounts
        ))
    }
}

private struct ProviderSignInSheetModifier: ViewModifier {
    @Environment(AppModel.self) private var model
    @Binding var provider: UsageProvider?

    func body(content: Content) -> some View {
        content
            .sheet(item: $provider, onDismiss: cancelUnfinishedSignIns) { provider in
                ProviderSignInScreen(provider: provider)
                    .interactiveDismissDisabled(isAuthenticating(provider))
            }
            .onChange(of: model.mode) { _, _ in closeIfSignedIn() }
            .onChange(of: model.claude.phase) { _, _ in closeIfSignedIn() }
            .onChange(of: model.grokBuild.phase) { _, _ in closeIfSignedIn() }
            .onChange(of: model.connectedProviders) { _, _ in closeIfSignedIn() }
    }

    private func isAuthenticating(_ provider: UsageProvider) -> Bool {
        switch provider {
        case .codex: model.isAuthenticating
        case .claudeCode: model.claude.isAuthenticating
        default: ProviderFamily.family(provider).contains { model.addedProviders[$0]?.signInStep == .checking }
        }
    }

    private func closeIfSignedIn() {
        if let provider, model.isFamilySignedIn(provider) {
            self.provider = nil
        }
    }

    private func cancelUnfinishedSignIns() {
        if model.grokBuild.phase == .signedOut {
            model.grokBuild.cancelSignIn()
        }
        for added in model.addedProviders.values where added.phase == .signedOut {
            added.cancelSignIn()
        }
    }
}

private struct ProviderAccountPresentations: ViewModifier {
    @Environment(AppModel.self) private var model
    @Binding var signingIn: UsageProvider?
    @Binding var confirmingSignOut: UsageProvider?
    let addsAccounts: Bool

    func body(content: Content) -> some View {
        @Bindable var model = model
        content
            .providerSignInSheet($signingIn)
            .sheet(isPresented: addsAccounts ? $model.isAddingAccount : .constant(false)) {
                AddAccountFlow()
            }
            .confirmationDialog(
                confirmingSignOut.map { "Sign out of \($0.accountName)?" } ?? "Sign out?",
                isPresented: Binding(
                    get: { confirmingSignOut != nil },
                    set: { if !$0 { confirmingSignOut = nil } }
                ),
                titleVisibility: .visible,
                presenting: confirmingSignOut
            ) { provider in
                Button("Sign out", role: .destructive) {
                    Task { await model.signOut(provider: provider) }
                }
                Button("Cancel", role: .cancel) {}
            } message: { provider in
                Text("Removes the \(provider.accountName) sign-in and cached \(provider.displayName) usage from this device. Your other accounts are not affected.")
            }
    }
}

struct SettingsDemoSection: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        if model.mode == .demo {
            Section {
                LabeledContent("Mode", value: "Demo")
                Button("Leave Demo", role: .destructive) {
                    Task {
                        await model.leaveDemo()
                        dismiss()
                    }
                }
            }
        }
    }
}

struct AddAccountFlow: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var chosen: UsageProvider?

    var body: some View {
        NavigationStack {
            AddAccountView { chosen = $0 }
                .navigationDestination(item: $chosen) { provider in
                    ProviderSignInContent(provider: provider)
                }
        }
        .onChange(of: model.connectedProviders) { before, connected in
            if let chosen, connected.contains(where: { !before.contains($0) && ProviderFamily.same($0, chosen) }) {
                dismiss()
            }
        }
        .onChange(of: chosen) { old, new in
            guard let old, new == nil else { return }
            for member in ProviderFamily.family(old) where !model.isSignedIn(member) {
                model.addedProviders[member]?.cancelSignIn()
                if member == .grokBuild { model.grokBuild.cancelSignIn() }
            }
        }
    }
}
