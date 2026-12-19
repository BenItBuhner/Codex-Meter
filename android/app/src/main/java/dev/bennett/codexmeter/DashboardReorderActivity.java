package dev.bennett.codexmeter;

import android.content.Context;
import android.content.Intent;
import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import dev.oneuiproject.oneui.widget.RoundedLinearLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DashboardReorderActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    public static final String EXTRA_PROVIDER = "provider";
    static final String EXTRA_PRIORITY = "priority";
    static final String EXTRA_PRIORITY_SIZES = "priority_sizes";

    static Intent priority(Context context, PriorityPage page) {
        ArrayList<String> sizes = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : page.sizes.entrySet()) {
            sizes.add(e.getKey() + "=" + e.getValue());
        }
        return new Intent(context, DashboardReorderActivity.class)
                .putExtra(EXTRA_PRIORITY, true)
                .putStringArrayListExtra(EXTRA_PRIORITY_SIZES, sizes);
    }

    static final String EXTRA_METERS = "priority_meters";

    static Intent meters(Context context) {
        return new Intent(context, DashboardReorderActivity.class).putExtra(EXTRA_METERS, true);
    }

    private boolean priority;
    private boolean meters;
    private final List<SectionItem> items = new ArrayList<>();
    private UsageProvider provider = UsageProvider.CODEX;
    private RecyclerView recycler;
    private boolean dark;

    private static final class SectionItem {
        final String key;
        final String title;
        final String summary;

        SectionItem(String key, String title, String summary) {
            this.key = key;
            this.title = title;
            this.summary = summary;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.applySelectedTheme(this);
        super.onCreate(state);
        if (GlassApp.redirect(this)) {
            return;
        }
        this.dark = Ui.isDark(this);
        this.provider = UsageProvider.fromId(getIntent().getStringExtra(EXTRA_PROVIDER));
        this.priority = getIntent().getBooleanExtra(EXTRA_PRIORITY, false);
        this.meters = getIntent().getBooleanExtra(EXTRA_METERS, false);
        LinearLayout content = Ui.installPage(this, meters ? PriorityMeters.TITLE
                : priority ? "Edit Priority" : "Edit dashboard", true).content;
        androidx.swiperefreshlayout.widget.SwipeRefreshLayout refresh =
                findViewById(R.id.dashboard_refresh);
        refresh.setEnabled(false);

        TextView hint = Ui.text(this, meters ? PriorityPage.METERS_INTRO : priority
                ? "Choose what Priority shows, and drag the handles to change the order."
                : provider == UsageProvider.CODEX
                ? "Drag the handles to arrange your ChatGPT cards and use the switches to hide the "
                        + "ones you don't need. Model-specific limits such as GPT-5.3-Codex-Spark "
                        + "appear here automatically once OpenAI reports them for your account."
                : "Drag the handles to arrange your " + provider.displayName + " cards and use "
                        + "the switches to hide the ones you don't need. Each provider keeps its "
                        + "own layout.",
                14.0f, Ui.secondaryText(dark));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.setMargins(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 16));
        content.addView(hint, hintParams);

        buildItems();

        if (meters) {
            RoundedLinearLayout lookCard = Ui.cardGroup(this, dark);
            LinearLayout row = Ui.horizontal(this, Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(this, 64));
            row.setPadding(Ui.dp(this, 22), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
            row.addView(Ui.text(this, PriorityPage.CAROUSEL, 17.0f, Ui.mainText(dark)),
                    new LinearLayout.LayoutParams(0, -2, 1.0f));
            SwitchCompat carousel = new SwitchCompat(this);
            carousel.setContentDescription(PriorityPage.CAROUSEL);
            carousel.setChecked(PriorityPrefs.pinnedCarousel(this));
            carousel.setOnCheckedChangeListener((b, on) -> PriorityPrefs.setPinnedCarousel(this, on));
            row.addView(carousel);
            row.setOnClickListener(v -> carousel.toggle());
            lookCard.addView(row, new LinearLayout.LayoutParams(-1, -2));
            content.addView(lookCard);
            TextView lookNote = Ui.text(this, PriorityPage.CAROUSEL_FOOTER, 12.0f, Ui.secondaryText(dark));
            LinearLayout.LayoutParams lookNoteParams = new LinearLayout.LayoutParams(-1, -2);
            lookNoteParams.setMargins(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 20));
            content.addView(lookNote, lookNoteParams);
        }

        RoundedLinearLayout listCard = Ui.cardGroup(this, dark);
        recycler = new RecyclerView(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setNestedScrollingEnabled(false);
        SectionAdapter adapter = new SectionAdapter();
        recycler.setAdapter(adapter);
        ItemTouchHelper touchHelper = new ItemTouchHelper(new ReorderCallback());
        touchHelper.attachToRecyclerView(recycler);
        adapter.touchHelper = touchHelper;
        listCard.addView(recycler, new LinearLayout.LayoutParams(-1, -2));
        content.addView(listCard);
        if (priority) {
            android.widget.Button add = Ui.button(this, PriorityMeters.ADD, false, dark);
            add.setOnClickListener(v -> {
                DiagnosticLog.info(this, "user", "priority_meters_opened");
                Ui.startSecondaryActivity(this, meters(this));
            });
            LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-1, -2);
            addParams.setMargins(0, Ui.dp(this, 14), 0, 0);
            content.addView(add, addParams);
        }

        TextView note = Ui.text(this, meters ? (items.isEmpty() ? PriorityPage.NO_METERS
                : "Changes are saved instantly.") : priority
                ? "Changes are saved instantly. A section shows only while it has something in it."
                : provider == UsageProvider.CODEX
                ? "Changes are saved instantly. Usage-credit balance and reset credits stay hidden "
                        + "when they have nothing to show (zero or below); 5-hour, weekly, "
                        + "monthly, and usage-history cards appear only while OpenAI reports data "
                        + "for them; and the monthly credit limit appears only for accounts under "
                        + "workspace spend controls — no matter where each card is placed or "
                        + "whether its switch is on."
                : "Changes are saved instantly. Cards appear only while " + provider.vendorName
                        + " reports data for them, and new ones show up here automatically.",
                12.0f, Ui.secondaryText(dark));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.setMargins(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), 0);
        content.addView(note, noteParams);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void buildItems() {
        if (meters) {
            for (PriorityPage.MeterChoice choice : PriorityPage.meterChoices(this)) {
                items.add(new SectionItem(choice.id, choice.title, choice.summary));
            }
            return;
        }
        if (priority) {
            buildPriorityItems();
            return;
        }
        if (provider != UsageProvider.CODEX) {
            buildProviderItems();
            return;
        }
        UsageSnapshot snapshot = AppPreferences.loadSnapshot(this);
        List<UsageLimit> limits = snapshot == null
                ? Collections.<UsageLimit>emptyList() : snapshot.additionalLimits;
        List<String> ordered = DashboardSections.resolveOrder(
                ProviderPreferences.getDashboardOrder(this, provider),
                DashboardSections.defaultOrder(limits));
        for (String key : ordered) {
            if (DashboardSections.FIVE_HOUR.equals(key)) {
                items.add(new SectionItem(key, "5-hour limit", "Rolling 5-hour ChatGPT window"));
            } else if (DashboardSections.WEEKLY.equals(key)) {
                items.add(new SectionItem(key, "Weekly limit", "Rolling 7-day ChatGPT window"));
            } else if (DashboardSections.MONTHLY.equals(key)) {
                items.add(new SectionItem(key, "Monthly limit",
                        "Rolling ~30-day ChatGPT window (free tier)"));
            } else if (DashboardSections.SPEND_CONTROL.equals(key)) {
                items.add(new SectionItem(key, "Monthly credit limit",
                        "Workspace spend limit · shown only when OpenAI reports one"));
            } else if (DashboardSections.USAGE_CREDITS.equals(key)) {
                items.add(new SectionItem(key, "Usage-credit balance",
                        "Hidden automatically at a zero or negative balance"));
            } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                items.add(new SectionItem(key, "Usage history",
                        "Shown only when a 5-hour or weekly window is available"));
            } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                items.add(new SectionItem(key, "Reset credits",
                        "Hidden automatically when no resets are available"));
            } else {
                items.add(new SectionItem(key, limitName(limits, key, "Additional limit"),
                        "Model-specific limit · detected automatically"));
            }
        }
    }

    private void buildPriorityItems() {
        java.util.Map<String, Integer> sizes = new java.util.HashMap<>();
        List<String> pairs = getIntent().getStringArrayListExtra(EXTRA_PRIORITY_SIZES);
        if (pairs != null) {
            for (String pair : pairs) {
                int eq = pair.lastIndexOf('=');
                if (eq > 0) {
                    try {
                        sizes.put(pair.substring(0, eq), Integer.parseInt(pair.substring(eq + 1)));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        for (String key : PriorityPrefs.sectionOrder(this)) {
            items.add(new SectionItem(key, PriorityPage.label(key), itemCount(sizes.get(key))));
        }
    }

    static String itemCount(Integer size) {
        int n = size == null ? 0 : size;
        return n == 0 ? "Nothing right now" : n == 1 ? "1 item now" : n + " items now";
    }

    private void buildProviderItems() {
        UsageSnapshot snapshot = ProviderPreferences.loadSnapshot(this, provider);
        List<UsageLimit> limits = snapshot == null
                ? Collections.<UsageLimit>emptyList() : snapshot.additionalLimits;
        List<String> sections = new ArrayList<>(DashboardSections.providerSections(snapshot,
                provider.usualDashboardSections()));
        if (provider == UsageProvider.CLAUDE_CODE
                && ProviderPreferences.loadSavedResets(this, provider) != null) {
            sections.add(DashboardSections.RESET_CREDITS);
        }
        if (provider.hasFreeLimit()) {
            sections.add(DashboardSections.FREE_LIMIT);
        }
        List<String> ordered = DashboardSections.resolveOrder(
                ProviderPreferences.getDashboardOrder(this, provider), sections);
        boolean cursor = provider == UsageProvider.GROK_BUILD;
        for (String key : ordered) {
            if (DashboardSections.FIVE_HOUR.equals(key)) {
                items.add(new SectionItem(key, "5-hour limit",
                        "Rolling 5-hour " + provider.displayName + " window"));
            } else if (DashboardSections.WEEKLY.equals(key)) {
                items.add(new SectionItem(key, cursor ? "Weekly usage" : "Weekly limit",
                        cursor ? "Your plan's usage, refreshed weekly"
                                : "Rolling 7-day " + provider.displayName + " window"));
            } else if (DashboardSections.MONTHLY.equals(key)) {
                items.add(new SectionItem(key, cursor ? "Monthly usage" : "Monthly limit",
                        cursor ? "Your plan's usage for the billing month"
                                : "Monthly " + provider.displayName + " window"));
            } else if (DashboardSections.USAGE_HISTORY.equals(key)) {
                items.add(new SectionItem(key, "Usage history",
                        "Burn charts from usage samples kept on this device"));
            } else if (DashboardSections.RESET_CREDITS.equals(key)) {
                items.add(new SectionItem(key, "Reset credits",
                        "Hidden automatically when no resets are available"));
            } else if (DashboardSections.FREE_LIMIT.equals(key)) {
                items.add(new SectionItem(key, OpenCodeFree.CARD_TITLE,
                        OpenCodeFree.EDIT_SUMMARY));
            } else {
                items.add(new SectionItem(key, limitName(limits, key, "Additional limit"),
                        "Reported by " + provider.vendorName + " for your plan"));
            }
        }
    }

    private static String limitName(List<UsageLimit> limits, String key, String fallback) {
        for (UsageLimit limit : limits) {
            if (limit != null && DashboardSections.limitKey(limit).equals(key)) {
                return MainActivity.limitEditTitle(limit);
            }
        }
        return fallback;
    }

    private void lockAncestorScrolling() {
        if (recycler != null && recycler.getParent() != null) {
            recycler.getParent().requestDisallowInterceptTouchEvent(true);
        }
    }

    private void persistOrder() {
        List<String> order = new ArrayList<>();
        for (SectionItem item : items) {
            order.add(item.key);
        }
        if (meters) {
            PriorityPage.setMeterOrder(this, order);
            return;
        }
        if (priority) {
            PriorityPrefs.setSectionOrder(this, order);
            return;
        }
        ProviderPreferences.setDashboardOrder(this, provider, order);
    }

    private boolean isSectionVisible(String key) {
        if (meters) {
            return PriorityPrefs.meters(this).contains(key);
        }
        if (priority) {
            return PriorityPrefs.isSectionShown(this, key);
        }
        return ProviderPreferences.isDashboardSectionVisible(this, provider, key);
    }

    private void setSectionVisible(String key, boolean visible) {
        if (meters) {
            List<String> order = new ArrayList<>();
            for (SectionItem item : items) {
                order.add(item.key);
            }
            PriorityPage.setMeterPinned(this, key, visible, order);
            return;
        }
        if (priority) {
            DiagnosticLog.info(this, "user", "priority_section " + key + " " + visible);
            PriorityPrefs.setSectionShown(this, key, visible);
            return;
        }
        ProviderPreferences.setDashboardSectionVisible(this, provider, key, visible);
    }

    private final class SectionAdapter extends RecyclerView.Adapter<SectionHolder> {
        ItemTouchHelper touchHelper;

        @Override
        public SectionHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = Ui.horizontal(DashboardReorderActivity.this,
                    Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(DashboardReorderActivity.this, 72));
            row.setPadding(Ui.dp(DashboardReorderActivity.this, 22),
                    Ui.dp(DashboardReorderActivity.this, 12),
                    Ui.dp(DashboardReorderActivity.this, 16),
                    Ui.dp(DashboardReorderActivity.this, 12));
            row.setBackgroundColor(Ui.cardColor(DashboardReorderActivity.this, dark));
            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));

            LinearLayout labels = new LinearLayout(DashboardReorderActivity.this);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView title = Ui.text(DashboardReorderActivity.this, "", 17.0f, Ui.mainText(dark));
            labels.addView(title);
            TextView summary = Ui.text(DashboardReorderActivity.this, "", 13.0f,
                    Ui.secondaryText(dark));
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-2, -2);
            summaryParams.setMargins(0, Ui.dp(DashboardReorderActivity.this, 2), 0, 0);
            labels.addView(summary, summaryParams);
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1.0f));

            SwitchCompat toggle = new SwitchCompat(DashboardReorderActivity.this);
            toggle.setContentDescription(priority || meters ? "Show on Priority" : "Show on dashboard");
            LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(-2, -2);
            toggleParams.setMargins(Ui.dp(DashboardReorderActivity.this, 8), 0,
                    Ui.dp(DashboardReorderActivity.this, 4), 0);
            row.addView(toggle, toggleParams);

            ImageView handle = new ImageView(DashboardReorderActivity.this);
            handle.setImageResource(R.drawable.ic_oui_reorder);
            handle.setImageTintList(ColorStateList.valueOf(Ui.secondaryText(dark)));
            handle.setContentDescription("Reorder");
            int pad = Ui.dp(DashboardReorderActivity.this, 12);
            handle.setPadding(pad, pad, pad, pad);
            row.addView(handle, new LinearLayout.LayoutParams(
                    Ui.dp(DashboardReorderActivity.this, 48),
                    Ui.dp(DashboardReorderActivity.this, 48)));

            SectionHolder holder = new SectionHolder(row, title, summary, toggle, handle);
            bindDragHandle(holder);
            return holder;
        }

        @SuppressLint("ClickableViewAccessibility")
        private void bindDragHandle(SectionHolder holder) {
            holder.handle.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN && touchHelper != null) {
                    lockAncestorScrolling();
                    touchHelper.startDrag(holder);
                    return true;
                }
                return false;
            });
        }

        @Override
        public void onBindViewHolder(SectionHolder holder, int position) {
            SectionItem item = items.get(position);
            holder.title.setText(item.title);
            holder.summary.setText(item.summary);
            holder.toggle.setOnCheckedChangeListener(null);
            boolean visible = isSectionVisible(item.key);
            holder.toggle.setChecked(visible);
            applyRowVisibility(holder, visible);
            holder.toggle.setOnCheckedChangeListener((button, checked) -> {
                setSectionVisible(item.key, checked);
                applyRowVisibility(holder, checked);
            });
        }

        private void applyRowVisibility(SectionHolder holder, boolean visible) {
            float alpha = visible ? 1.0f : 0.45f;
            holder.title.setAlpha(alpha);
            holder.summary.setAlpha(alpha);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private static final class SectionHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView summary;
        final SwitchCompat toggle;
        final ImageView handle;

        SectionHolder(View row, TextView title, TextView summary, SwitchCompat toggle,
                ImageView handle) {
            super(row);
            this.title = title;
            this.summary = summary;
            this.toggle = toggle;
            this.handle = handle;
        }
    }

    private final class ReorderCallback extends ItemTouchHelper.Callback {
        @Override
        public int getMovementFlags(RecyclerView recyclerView, RecyclerView.ViewHolder holder) {
            return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
        }

        @Override
        public boolean isLongPressDragEnabled() {
            return true;
        }

        @Override
        public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder from,
                RecyclerView.ViewHolder to) {
            int fromPosition = from.getBindingAdapterPosition();
            int toPosition = to.getBindingAdapterPosition();
            if (fromPosition < 0 || toPosition < 0) {
                return false;
            }
            if (fromPosition < toPosition) {
                for (int i = fromPosition; i < toPosition; i++) {
                    Collections.swap(items, i, i + 1);
                }
            } else {
                for (int i = fromPosition; i > toPosition; i--) {
                    Collections.swap(items, i, i - 1);
                }
            }
            recyclerView.getAdapter().notifyItemMoved(fromPosition, toPosition);
            persistOrder();
            return true;
        }

        @Override
        public void onSelectedChanged(RecyclerView.ViewHolder holder, int actionState) {
            super.onSelectedChanged(holder, actionState);
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && holder != null) {
                lockAncestorScrolling();
                holder.itemView.setAlpha(0.85f);
                holder.itemView.setElevation(Ui.dp(holder.itemView.getContext(), 4));
            }
        }

        @Override
        public void clearView(RecyclerView recyclerView, RecyclerView.ViewHolder holder) {
            super.clearView(recyclerView, holder);
            holder.itemView.setAlpha(1.0f);
            holder.itemView.setElevation(0.0f);
            persistOrder();
        }

        @Override
        public void onSwiped(RecyclerView.ViewHolder holder, int direction) {
        }
    }
}
