package dev.bennett.codexmeter;

import android.content.Context;
import android.widget.LinearLayout;
import dev.oneuiproject.oneui.widget.CardItemView;
import dev.oneuiproject.oneui.widget.RoundedLinearLayout;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class WidgetAccountRows {
    private WidgetAccountRows() {
    }

    static void render(Context context, boolean dark, LinearLayout container,
            List<UsageProvider> providers, Supplier<String> stored, Consumer<String> changed) {
        container.removeAllViews();
        RoundedLinearLayout card = Ui.seslRowCard(context, dark);
        for (UsageProvider provider : providers) {
            PooledAccounts.WidgetChoice choice =
                    PooledAccounts.widgetChoice(context, provider, stored.get());
            if (choice == null) continue;
            String[] labels = choice.labelArray();
            CardItemView row = new CardItemView(context);
            row.setTitle(provider.displayName);
            row.setSummary(labels[choice.selected]);
            row.setShowTopDivider(card.getChildCount() > 0);
            row.setShowBottomDivider(false);
            row.setOnClickListener(view -> OneUiChoiceDialog.show(view, provider.displayName,
                    labels, choice.selected, position -> {
                        changed.accept(WidgetAccounts.with(stored.get(),
                                ProviderFamily.id(provider), choice.values.get(position)));
                        render(context, dark, container, providers, stored, changed);
                    }));
            card.addView(row);
        }
        if (card.getChildCount() == 0) return;
        container.addView(Ui.separator(context, "Account"));
        container.addView(card);
    }
}
