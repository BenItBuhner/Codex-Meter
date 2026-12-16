package dev.bennett.codexmeter;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class OneUi9ProviderBar implements ProviderBar {
    private static final int MORE_ID = 1000;

    private final OneUi9Page page;
    private final BottomNavigationView nav;
    private final Consumer<UsageProvider> onSelected;
    private final Runnable onPriority;
    private final int gap;
    private final View lens;
    private List<UsageProvider> providers = new ArrayList<>();
    private UsageProvider selected;
    private boolean selectedSet;
    private boolean syncing;

    OneUi9ProviderBar(OneUi9Page page, Consumer<UsageProvider> onSelected, Runnable onPriority) {
        this.page = page;
        this.onSelected = onSelected;
        this.onPriority = onPriority;
        this.gap = Ui.dp(page.activity, 16.0f);
        this.nav = (BottomNavigationView) LayoutInflater.from(page.activity)
                .inflate(OneUi95Glass.drawsBarGlass(page.activity)
                        ? R.layout.oneui95_provider_bar : R.layout.oneui9_provider_bar,
                        page.root, false);
        page.root.addView(nav);
        this.lens = OneUi95Glass.isOn(page.activity) ? OneUi95Glass.dressBar(page, nav) : null;
        nav.setOnItemSelectedListener(this::onItemSelected);
        nav.setOnItemReselectedListener(item -> {
            if (!syncing && item.getItemId() == MORE_ID) {
                showMore();
            }
        });
        ViewCompat.setOnApplyWindowInsetsListener(nav, (view, insets) -> {
            int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            CoordinatorLayout.LayoutParams params =
                    (CoordinatorLayout.LayoutParams) view.getLayoutParams();
            if (params.bottomMargin != bottom + gap) {
                params.bottomMargin = bottom + gap;
                view.setLayoutParams(params);
            }
            return insets;
        });
        nav.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> reserveRoom());
        keepBlurCurrent();
    }

    private void keepBlurCurrent() {
        ViewTreeObserver.OnScrollChangedListener onScroll = this::refreshBlur;
        ViewTreeObserver.OnGlobalLayoutListener onLayout = this::refreshBlur;
        nav.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                ViewTreeObserver observer = view.getViewTreeObserver();
                observer.addOnScrollChangedListener(onScroll);
                observer.addOnGlobalLayoutListener(onLayout);
                refreshBlur();
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                ViewTreeObserver observer = view.getViewTreeObserver();
                observer.removeOnScrollChangedListener(onScroll);
                observer.removeOnGlobalLayoutListener(onLayout);
            }
        });
        if (nav.isAttachedToWindow()) {
            ViewTreeObserver observer = nav.getViewTreeObserver();
            observer.addOnScrollChangedListener(onScroll);
            observer.addOnGlobalLayoutListener(onLayout);
        }
        page.appBar.addOnOffsetChangedListener(
                (AppBarLayout.OnOffsetChangedListener) (bar, offset) -> refreshBlur());
    }

    private void refreshBlur() {
        if (nav.getVisibility() == View.VISIBLE) {
            nav.invalidate();
        }
        OneUi95Glass.refresh(lens);
    }

    private String shownLogo = "";

    @Override
    public void update(List<UsageProvider> enabled, UsageProvider current, boolean withPriority,
            boolean onPriority) {
        List<UsageProvider> entries = new ArrayList<>();
        if (withPriority) {
            entries.add(null);
        }
        entries.addAll(enabled);
        String logo = ProviderPreferences.cachedGrokLogo();
        if (!entries.equals(providers) || !logo.equals(shownLogo)) {
            shownLogo = logo;
            providers = entries;
            Menu menu = nav.getMenu();
            menu.clear();
            int own = ProviderTabs.ownTabs(entries.size());
            for (int i = 0; i < own; i++) {
                UsageProvider provider = entries.get(i);
                menu.add(Menu.NONE, i + 1, i, provider == null ? PriorityPage.TITLE : provider.displayName)
                        .setIcon(provider == null ? R.drawable.ic_priority : ProvidersActivity.iconRes(provider))
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            }
            if (ProviderTabs.showsMore(entries.size())) {
                menu.add(Menu.NONE, MORE_ID, own, R.string.oneui9_more_providers)
                        .setIcon(R.drawable.ic_oui_apps_outline)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            }
            menu.setGroupCheckable(Menu.NONE, true, true);
            nav.setVisibility(ProviderTabs.showsBar(entries.size()) ? View.VISIBLE : View.GONE);
            OneUi95Glass.refresh(lens);
            selectedSet = false;
        }
        select(withPriority && onPriority ? null : current);
        reserveRoom();
    }

    private void select(UsageProvider provider) {
        if (selectedSet && provider == selected) {
            return;
        }
        selected = provider;
        selectedSet = true;
        int index = providers.indexOf(provider);
        int own = ProviderTabs.ownTabs(providers.size());
        int id = index < 0 ? 0 : (index < own ? index + 1 : MORE_ID);
        MenuItem item = id == 0 ? null : nav.getMenu().findItem(id);
        if (item == null) {
            return;
        }
        syncing = true;
        item.setChecked(true);
        nav.setSelectedItemId(id);
        syncing = false;
        nav.post(this::styleLabels);
    }

    private boolean onItemSelected(MenuItem item) {
        if (syncing) {
            return true;
        }
        if (item.getItemId() == MORE_ID) {
            showMore();
            return false;
        }
        int index = item.getItemId() - 1;
        if (index >= 0 && index < providers.size()) {
            selected = providers.get(index);
            selectedSet = true;
            pick(selected);
            nav.post(this::styleLabels);
            return true;
        }
        return false;
    }

    private void showMore() {
        int own = ProviderTabs.ownTabs(providers.size());
        List<UsageProvider> rest = providers.subList(own, providers.size());
        CharSequence[] names = new CharSequence[rest.size()];
        int checked = -1;
        for (int i = 0; i < rest.size(); i++) {
            names[i] = rest.get(i) == null ? PriorityPage.TITLE : rest.get(i).displayName;
            if (rest.get(i) == selected) {
                checked = i;
            }
        }
        new AppDialog(page.activity)
                .setTitle(R.string.oneui9_more_providers)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    UsageProvider picked = rest.get(which);
                    selectedSet = false;
                    select(picked);
                    pick(picked);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void pick(UsageProvider entry) {
        if (entry == null) {
            onPriority.run();
        } else {
            onSelected.accept(entry);
        }
    }

    private void styleLabels() {
        Menu menu = nav.getMenu();
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            View view = nav.findViewById(item.getItemId());
            if (view instanceof ViewGroup) {
                bold((ViewGroup) view, item.isChecked());
            }
        }
    }

    private static void bold(ViewGroup group, boolean checked) {
        int style = checked ? Typeface.BOLD : Typeface.NORMAL;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                TextView label = (TextView) child;
                Typeface face = label.getTypeface();
                if (face == null || face.getStyle() != style) {
                    label.setTypeface(Typeface.create(face, style));
                }
            } else if (child instanceof ViewGroup) {
                bold((ViewGroup) child, checked);
            }
        }
    }

    private void reserveRoom() {
        int reserve = nav.getVisibility() == View.VISIBLE && nav.getHeight() > 0
                ? nav.getHeight() + gap * 2
                : 0;
        page.setBottomReserve(reserve);
    }
}
