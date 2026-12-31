package dev.bennett.codexmeter;

import android.content.Context;
import java.util.List;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.widget.TextViewCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.shape.ShapeAppearanceModel;
import dev.bennett.codexmeter.glass.GlassModel;

final class ExpressiveCards {
    private final Context ctx;
    private final boolean dark;
    private final ViewGroup parent;
    private String motionKey;

    ExpressiveCards(Context ctx, boolean dark, ViewGroup parent) {
        this.ctx = ctx;
        this.dark = dark;
        this.parent = parent;
    }

    void setMotionKey(String key) {
        this.motionKey = key;
    }

    int cardColor() {
        return color(this.dark ? R.attr.colorSurfaceContainerHigh : R.attr.colorSurfaceContainerLowest);
    }

    View card(GlassModel.Card c, boolean joinsPrev, boolean joinsNext) {
        if (c.kind == GlassModel.Card.Kind.CAROUSEL) {
            return carousel(c);
        }
        LayoutInflater inflater = LayoutInflater.from(this.ctx);
        MaterialCardView card = (MaterialCardView) inflater.inflate(R.layout.expressive_card,
                this.parent, false);
        card.setCardBackgroundColor(cardColor());
        float big = Ui.dp(this.ctx, 28);
        float small = Ui.dp(this.ctx, ExpressiveRows.INNER);
        card.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                .setTopLeftCornerSize(joinsPrev ? small : big).setTopRightCornerSize(joinsPrev ? small : big)
                .setBottomLeftCornerSize(joinsNext ? small : big)
                .setBottomRightCornerSize(joinsNext ? small : big).build());
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) card.getLayoutParams();
        if (margins == null) {
            margins = new ViewGroup.MarginLayoutParams(-1, -2);
        }
        margins.bottomMargin = Ui.dp(this.ctx, joinsNext ? ExpressiveRows.GAP : 14);
        card.setLayoutParams(margins);
        LinearLayout body = card.findViewById(R.id.expressive_card_body);
        switch (c.kind) {
            case METER:
                // the wave fills the whole card, so keep it inside the card's rounded corners
                card.setClipToOutline(true);
                meter(body, c);
                break;
            case HISTORY:
            case CHART:
                chartCard(body, c);
                break;
            case STATS:
                for (int i = 0; i < c.stats.size(); i++) {
                    String[] row = c.stats.get(i);
                    Runnable dismiss = i < c.statDismiss.size() ? c.statDismiss.get(i) : null;
                    View statRow;
                    if (dismiss != null) {
                        statRow = twoLineRow(row[0], row.length > 1 ? row[1] : "");
                        SwipeDismiss.attach(statRow, dismiss, c.dismissAll);
                    } else if (i < c.statPress.size() && c.statPress.get(i) != null) {
                        Runnable press = c.statPress.get(i);
                        statRow = twoLineRow(row[0], row.length > 1 ? row[1] : "");
                        statRow.setOnClickListener(v -> press.run());
                        ExpressiveMotion.pressable(statRow);
                    } else {
                        statRow = statRow(row[0], row.length > 1 ? row[1] : "");
                    }
                    body.addView(statRow);
                }
                line(body, c.summary, R.attr.textAppearanceBodyMedium,
                        R.attr.colorOnSurfaceVariant, 12);
                if (c.onPress != null) {
                    button(body, c.value == null || c.value.isEmpty() ? "More" : c.value,
                            c.onPress, true, false);
                }
                break;
            case ERROR:
                card.setCardBackgroundColor(color(R.attr.colorErrorContainer));
                line(body, c.title, R.attr.textAppearanceTitleMedium,
                        R.attr.colorOnErrorContainer, 0);
                line(body, c.summary, R.attr.textAppearanceBodyMedium,
                        R.attr.colorOnErrorContainer, 6);
                break;
            case UPDATE:
            case SIGN_IN:
                int onColor = R.attr.colorOnSurface;
                int onVariant = R.attr.colorOnSurfaceVariant;
                if (c.kind == GlassModel.Card.Kind.UPDATE) {
                    card.setCardBackgroundColor(color(c.warning
                            ? R.attr.colorErrorContainer
                            : R.attr.colorSecondaryContainer));
                    onColor = c.warning ? R.attr.colorOnErrorContainer
                            : R.attr.colorOnSecondaryContainer;
                    onVariant = onColor;
                }
                weight(line(body, c.title, R.attr.textAppearanceTitleLarge, onColor, 0), 560);
                line(body, c.summary, R.attr.textAppearanceBodyMedium, onVariant, 6);
                if (c.button != null && c.onPress != null) {
                    button(body, c.button, c.onPress, false, !c.buttonEnabled);
                }
                if (c.progress >= 0) {
                    ExpressiveWave bar = new ExpressiveWave(this.ctx, color(R.attr.colorPrimary),
                            color(R.attr.colorSurfaceContainerHighest));
                    ExpressiveMotion.fill(bar, null, c.progress);
                    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
                    bp.topMargin = Ui.dp(this.ctx, 14);
                    body.addView(bar, bp);
                }
                break;
            case LINK:
            case BALANCE:
                if (c.value != null && c.value.length() > 16) {
                    header(body, c.title, null);
                    line(body, c.value, R.attr.textAppearanceLabelLarge, R.attr.colorPrimary, 4);
                } else {
                    header(body, c.title, c.value);
                }
                line(body, c.summary, R.attr.textAppearanceBodyMedium,
                        R.attr.colorOnSurfaceVariant, 6);
                line(body, c.detail, R.attr.textAppearanceBodySmall,
                        R.attr.colorOnSurfaceVariant, 4);
                if (c.onPress != null) {
                    card.setOnClickListener(v -> c.onPress.run());
                    ExpressiveMotion.pressable(card);
                }
                break;
            case NOTE:
                weight(line(body, c.title, R.attr.textAppearanceTitleMedium, R.attr.colorOnSurface, 0), 560);
                line(body, c.summary, R.attr.textAppearanceBodyMedium,
                        R.attr.colorOnSurfaceVariant, 8);
                if (c.onPress != null) {
                    card.setOnClickListener(v -> c.onPress.run());
                    ExpressiveMotion.pressable(card);
                }
                break;
            case MESSAGE:
            default:
                card.setCardBackgroundColor(color(R.attr.colorSurfaceContainerHigh));
                if (c.kind == GlassModel.Card.Kind.MESSAGE) {
                    line(body, c.title, R.attr.textAppearanceBodyLarge,
                            R.attr.colorOnSurfaceVariant, 0);
                } else {
                    line(body, c.title, R.attr.textAppearanceTitleMedium,
                            R.attr.colorOnSurface, 0);
                }
                line(body, c.summary, R.attr.textAppearanceBodyMedium,
                        R.attr.colorOnSurfaceVariant, 6);
                line(body, c.detail, R.attr.textAppearanceBodySmall,
                        R.attr.colorOnSurfaceVariant, 6);
                if (c.onPress != null) {
                    card.setOnClickListener(v -> c.onPress.run());
                    ExpressiveMotion.pressable(card);
                }
                break;
        }
        return card;
    }

    private void chartCard(LinearLayout body, GlassModel.Card c) {
        boolean dashboard = c.kind == GlassModel.Card.Kind.HISTORY;
        header(body, c.title, dashboard ? c.value : null);
        GlassModel.Chart data = c.chart;
        if (data != null) {
            ExpressiveChartView chart = new ExpressiveChartView(this.ctx,
                    color(R.attr.colorPrimary), color(R.attr.colorError),
                    color(R.attr.colorOutline), cardColor());
            String rest = data.emptyText != null ? data.emptyText : "";
            TextView readout = text(rest, R.attr.textAppearanceBodySmall, R.attr.colorOnSurfaceVariant);
            readout.setVisibility(rest.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            chart.setChart(data, value -> {
                String shown = value != null ? value : rest;
                readout.setText(shown);
                readout.setVisibility(shown.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, Ui.dp(this.ctx, dashboard ? 140 : 180));
            cp.topMargin = Ui.dp(this.ctx, 8);
            body.addView(chart, cp);
            LinearLayout ends = new LinearLayout(this.ctx);
            ends.addView(text("0%", R.attr.textAppearanceLabelSmall, R.attr.colorOnSurfaceVariant),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            ends.addView(text("reset", R.attr.textAppearanceLabelSmall, R.attr.colorOnSurfaceVariant));
            body.addView(ends, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = Ui.dp(this.ctx, 6);
            body.addView(readout, rp);
            if (data.legend) {
                line(body, "Solid: this window · faint: earlier windows · dashed: even pace"
                        + (data.projection != null ? " and projection" : ""),
                        R.attr.textAppearanceBodySmall, R.attr.colorOnSurfaceVariant, 8);
            }
            if (!data.windows.isEmpty()) {
                List<View> checks = new java.util.ArrayList<>();
                int[] picked = {-1};
                for (Object[] w : data.windows) {
                    int index = (Integer) w[2];
                    View row = twoLineRow((String) w[0], (String) w[1]);
                    row.setBackgroundColor(index == picked[0] ? color(R.attr.colorSecondaryContainer) : cardColor());
                    row.setPadding(Ui.dp(this.ctx, 12), row.getPaddingTop(), Ui.dp(this.ctx, 12), row.getPaddingBottom());
                    row.setTag(index);
                    checks.add(row);
                    row.setOnClickListener(v -> {
                        picked[0] = picked[0] == index ? -1 : index;
                        chart.setWindow(picked[0]);
                        for (View other : checks) {
                            other.setBackgroundColor((Integer) other.getTag() == picked[0] && picked[0] != -1
                                    ? color(R.attr.colorSecondaryContainer) : cardColor());
                        }
                    });
                    LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
                    wp.topMargin = Ui.dp(this.ctx, 2);
                    body.addView(row, wp);
                }
            }
        }
        line(body, c.summary, R.attr.textAppearanceBodyMedium, R.attr.colorOnSurfaceVariant, 10);
        if (dashboard && c.onPress != null) {
            button(body, "View history", c.onPress, true, false);
        }
    }

    /** True while building a Pinned carousel item: a narrow tile that stacks its text. */
    private boolean tile;

    private void meter(LinearLayout body, GlassModel.Card c) {
        LinearLayout top = new LinearLayout(this.ctx);
        top.setGravity(tile ? Gravity.START : Gravity.CENTER_VERTICAL);
        top.setOrientation(tile ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        TextView name = text(c.title, R.attr.textAppearanceTitleMediumEmphasized,
                c.fast ? R.attr.colorOnErrorContainer : R.attr.colorOnPrimaryContainer);
        weight(name, 560);
        if (tile) {
            oneLine(name);
            top.addView(name, new LinearLayout.LayoutParams(-1, -2));
        } else {
            top.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (c.detail != null && !c.detail.isEmpty()) {
            TextView detail = text(c.detail, R.attr.textAppearanceLabelLarge, R.attr.colorOnSurfaceVariant);
            if (tile) {
                oneLine(detail);
            }
            top.addView(detail, new LinearLayout.LayoutParams(-2, -2));
        }
        body.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout amount = new LinearLayout(this.ctx);
        amount.setGravity(Gravity.BOTTOM);
        boolean empty = c.remaining <= 0.001;
        TextView value = text(c.value, tile ? R.attr.textAppearanceDisplaySmallEmphasized
                        : R.attr.textAppearanceDisplayMediumEmphasized,
                empty ? R.attr.colorError : c.fast ? R.attr.colorOnErrorContainer : R.attr.colorOnPrimaryContainer);
        weight(value, 600);
        value.setIncludeFontPadding(false);
        amount.addView(value, new LinearLayout.LayoutParams(-2, -2));
        TextView left = text(" left", R.attr.textAppearanceTitleMedium,
                c.fast ? R.attr.colorOnErrorContainer : R.attr.colorOnPrimaryContainer);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.bottomMargin = Ui.dp(this.ctx, 6);
        amount.addView(left, lp);
        if (!tile && c.paceLabel != null && c.pace != null) {
            // the pace sits at the end of this row, so every meter card keeps one height
            TextView paceText = text(c.pace, R.attr.textAppearanceTitleMedium,
                    c.fast ? R.attr.colorOnErrorContainer : R.attr.colorOnSurface);
            weight(paceText, 600);
            paceText.setGravity(Gravity.END);
            paceText.setContentDescription(c.paceLabel + " " + c.pace);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -2, 1f);
            pl.bottomMargin = Ui.dp(this.ctx, 6);
            amount.addView(paceText, pl);
        }
        amount.setContentDescription(c.title + ", " + c.value + " left");
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = Ui.dp(this.ctx, 10);
        body.addView(amount, ap);

        // One UI's wave card behind the meter, in this design's own tonal colors, solid as One UI
        // draws it: primary container, or error container over a light error track when usage is
        // accelerated.
        boolean fast = c.fast;
        int card = cardColor();
        int err = color(R.attr.colorError);
        WaveFillDrawable wave = new WaveFillDrawable(this.ctx,
                color(fast ? R.attr.colorErrorContainer : R.attr.colorPrimaryContainer),
                fast ? androidx.core.graphics.ColorUtils.blendARGB(card, err, this.dark ? 0.16f : 0.10f) : 0,
                fast);
        body.setBackground(wave);
        ExpressiveMotion.fill(body, wave, this.motionKey == null ? null : this.motionKey + "/" + c.title,
                c.remaining);

        if (tile && c.paceLabel != null && c.pace != null) {
            TextView paceText = text(c.pace, R.attr.textAppearanceLabelLarge,
                    c.fast ? R.attr.colorOnErrorContainer : R.attr.colorOnSurface);
            paceText.setContentDescription(c.paceLabel + " " + c.pace);
            oneLine(paceText);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.topMargin = Ui.dp(this.ctx, 8);
            body.addView(paceText, pp);
        }
        line(body, c.summary, R.attr.textAppearanceBodySmall,
                R.attr.colorOnSurfaceVariant, 8);
    }

    private static void oneLine(TextView view) {
        view.setMaxLines(1);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private void header(LinearLayout body, String name, String value) {
        LinearLayout row = new LinearLayout(this.ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = text(name, R.attr.textAppearanceTitleMediumEmphasized,
                R.attr.colorOnSurface);
        weight(left, 560);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        if (value != null && !value.isEmpty()) {
            TextView right = text(value, R.attr.textAppearanceLabelLarge,
                    R.attr.colorPrimary);
            row.addView(right, new LinearLayout.LayoutParams(-2, -2));
        }
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private View statRow(String label, String value) {
        LinearLayout row = new LinearLayout(this.ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this.ctx, 10), 0, 0);
        row.addView(text(label, R.attr.textAppearanceBodyLarge,
                R.attr.colorOnSurface),
                new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(text(value, R.attr.textAppearanceLabelLarge,
                R.attr.colorOnSurfaceVariant),
                new LinearLayout.LayoutParams(-2, -2));
        return row;
    }
    private View twoLineRow(String title, String fact) {
        LinearLayout row = new LinearLayout(this.ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, Ui.dp(this.ctx, 10), 0, Ui.dp(this.ctx, 10));
        row.setMinimumHeight(Ui.dp(this.ctx, 56));
        row.setBackgroundColor(cardColor());
        row.addView(text(title, R.attr.textAppearanceBodyLarge, R.attr.colorOnSurface));
        if (fact != null && !fact.isEmpty()) {
            row.addView(text(fact, R.attr.textAppearanceBodyMedium, R.attr.colorOnSurfaceVariant));
        }
        return row;
    }

    private void button(LinearLayout body, String label, Runnable onPress, boolean tonal,
            boolean disabled) {
        MaterialButton button = (MaterialButton) LayoutInflater.from(this.ctx).inflate(
                tonal ? R.layout.expressive_tonal_button : R.layout.expressive_button, body, false);
        button.setText(label);
        button.setEnabled(!disabled);
        button.setOnClickListener(v -> onPress.run());
        ExpressiveMotion.pressable(button);
        body.addView(button);
    }

    private TextView line(LinearLayout body, String text, int appearance, int colorAttr, int top) {
        TextView view = text(text, appearance, colorAttr);
        if (text == null || text.isEmpty()) {
            return view;
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(this.ctx, top);
        body.addView(view, params);
        return view;
    }

    static TextView weight(TextView view, int weight) {
        if (view != null && android.os.Build.VERSION.SDK_INT >= 28) {
            view.setTypeface(android.graphics.Typeface.create(view.getTypeface(), weight, false));
        }
        return view;
    }

    /**
     * Material 3's own carousel (CarouselLayoutManager, uncontained strategy): the cards keep their size and the
     * one leaving the edge is masked down as it goes, settling card by card.
     */
    private View carousel(GlassModel.Card c) {
        androidx.recyclerview.widget.RecyclerView list = new androidx.recyclerview.widget.RecyclerView(this.ctx);
        list.setLayoutManager(new com.google.android.material.carousel.CarouselLayoutManager(
                new com.google.android.material.carousel.UncontainedCarouselStrategy()));
        new com.google.android.material.carousel.CarouselSnapHelper().attachToRecyclerView(list);
        list.setNestedScrollingEnabled(false);
        list.setClipChildren(false);
        int width = MeterCarousel.tileWidth(this.ctx, this.ctx.getResources().getDisplayMetrics().widthPixels - Ui.dp(this.ctx, 32));
        int gap = Ui.dp(this.ctx, 8);
        list.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<
                androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            @Override
            public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                com.google.android.material.carousel.MaskableFrameLayout frame =
                        new com.google.android.material.carousel.MaskableFrameLayout(parent.getContext());
                frame.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                        .setAllCornerSizes(Ui.dp(ExpressiveCards.this.ctx, 28)).build());
                androidx.recyclerview.widget.RecyclerView.LayoutParams lp =
                        new androidx.recyclerview.widget.RecyclerView.LayoutParams(width, -2);
                lp.setMargins(gap / 2, 0, gap / 2, 0);
                frame.setLayoutParams(lp);
                return new androidx.recyclerview.widget.RecyclerView.ViewHolder(frame) { };
            }

            @Override
            public void onBindViewHolder(androidx.recyclerview.widget.RecyclerView.ViewHolder holder, int position) {
                ViewGroup frame = (ViewGroup) holder.itemView;
                frame.removeAllViews();
                tile = true;
                View card;
                try {
                    card = card(c.items.get(position), false, false);
                } finally {
                    tile = false;
                }
                ((ViewGroup.MarginLayoutParams) card.getLayoutParams()).bottomMargin = 0;
                frame.addView(card);
            }

            @Override
            public int getItemCount() {
                return c.items.size();
            }
        });
        ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this.ctx, 14);
        list.setLayoutParams(lp);
        return list;
    }

    static String headingAbove(GlassModel.Card c) {
        String text = c.kind == GlassModel.Card.Kind.STATS || c.kind == GlassModel.Card.Kind.CAROUSEL
                ? (c.title != null ? c.title : c.detail)
                : c.kind == GlassModel.Card.Kind.NOTE ? c.detail : null;
        return text == null || text.isEmpty() ? null : text;
    }

    View heading(String text) {
        TextView view = text(text, R.attr.textAppearanceTitleSmallEmphasized, R.attr.colorPrimary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(Ui.dp(this.ctx, 16), Ui.dp(this.ctx, 8), Ui.dp(this.ctx, 16),
                Ui.dp(this.ctx, 8));
        view.setLayoutParams(params);
        return view;
    }

    TextView text(String text, int appearance, int colorAttr) {
        TextView view = new TextView(this.ctx);
        android.util.TypedValue value = new android.util.TypedValue();
        if (this.ctx.getTheme().resolveAttribute(appearance, value, true)) {
            TextViewCompat.setTextAppearance(view, value.resourceId);
        }
        view.setTextColor(color(colorAttr));
        view.setText(text == null ? "" : text);
        return view;
    }

    int color(int attr) {
        return MaterialColors.getColor(this.ctx, attr, 0xFF808080);
    }
}
