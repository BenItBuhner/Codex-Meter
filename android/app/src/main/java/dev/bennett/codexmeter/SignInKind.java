package dev.bennett.codexmeter;

import android.app.Activity;
import java.util.List;

final class SignInKind {
    interface Picked {
        void pick(UsageProvider kind);
    }

    private SignInKind() {
    }

    static void choose(Activity activity, UsageProvider provider, Picked picked) {
        List<UsageProvider> kinds = ProviderCatalog.signInKinds(provider);
        if (kinds.size() < 2) {
            picked.pick(kinds.isEmpty() ? signInMember(provider) : kinds.get(0));
            return;
        }
        CharSequence[] labels = new CharSequence[kinds.size()];
        for (int i = 0; i < kinds.size(); i++) {
            labels[i] = ProviderCatalog.kindLabel(kinds.get(i));
        }
        new AppDialog(activity)
                .setTitle("Sign in to " + provider.displayName)
                .setItems(labels, (dialog, which) -> picked.pick(kinds.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    static UsageProvider signInMember(UsageProvider provider) {
        List<UsageProvider> members = ProviderCatalog.connectable(provider, null);
        return members.isEmpty() || members.contains(provider) ? provider : members.get(0);
    }
}
