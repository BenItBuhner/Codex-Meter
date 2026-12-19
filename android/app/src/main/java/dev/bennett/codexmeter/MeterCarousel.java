package dev.bennett.codexmeter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import dev.bennett.codexmeter.glass.GlassModel;

/**
 * Pinned on Priority as a shelf, the way Apple Music (and Glassé's Music demo) lays one out: a bold header with a
 * chevron that opens the Pinned page, then compact tiles side by side that scroll freely past the screen edges.
 * Used by One UI, Material 3 Expressive and Classic; Liquid Glass draws the same shelf in CodexGlass.
 */
final class MeterCarousel {
    static final int GAP_DP = 12;

    /** the shelf: its header above the sideways row of tiles */
    final LinearLayout view;
    private final LinearLayout row;
    private final boolean dark;
    private final int tileColor;

    /** bleedDp: how far the page pads its content, so the tiles run on under both screen edges */
    MeterCarousel(Context context, boolean dark, int tileColor, String title, Runnable onTitle, int bleedDp) {
        this.view = new LinearLayout(context);
        this.dark = dark;
        this.tileColor = tileColor;
        view.setOrientation(LinearLayout.VERTICAL);
        view.setClipChildren(false);
        view.setClipToPadding(false);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(context, title, 22, Ui.mainText(dark));
        label.setTypeface(Ui.mediumTypeface(context), Typeface.BOLD);
        header.addView(label);
        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_m3_chevron_right);
        chevron.setImageTintList(ColorStateList.valueOf(Ui.secondaryText(dark)));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(context, 20), Ui.dp(context, 20));
        cp.setMarginStart(Ui.dp(context, 2));
        header.addView(chevron, cp);
        if (onTitle != null) {
            header.setOnClickListener(v -> onTitle.run());
        }
        header.setContentDescription(title);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
        hp.setMargins(Ui.dp(context, 4), 0, 0, Ui.dp(context, 12));
        view.addView(header, hp);

        HorizontalScrollView scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        int bleed = Ui.dp(context, bleedDp);
        scroller.setPadding(bleed, 0, bleed, 0);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        scroller.addView(row, new HorizontalScrollView.LayoutParams(-2, -2));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(-bleed, 0, -bleed, 0);
        view.addView(scroller, sp);
    }

    /** A tile per pinned meter, from the card its provider's page shows (title "Provider · Window"). */
    void addTile(GlassModel.Card c) {
        Context ctx = view.getContext();
        int screen = ctx.getResources().getDisplayMetrics().widthPixels;
        int width = Math.max(Ui.dp(ctx, 150), Math.min(Ui.dp(ctx, 200),
                Math.round((screen - Ui.dp(ctx, 32 + GAP_DP)) / 2.3f)));
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(ctx, 14);
        tile.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(tileColor);
        bg.setCornerRadius(Ui.dp(ctx, 22));
        tile.setBackground(bg);

        String title = c.title == null ? "" : c.title;
        int dot = title.indexOf(" · ");
        TextView provider = Ui.text(ctx, dot > 0 ? title.substring(0, dot) : title, 15, Ui.mainText(dark));
        provider.setTypeface(Ui.mediumTypeface(ctx));
        oneLine(provider);
        tile.addView(provider);
        TextView window = Ui.text(ctx, dot > 0 ? title.substring(dot + 3) : "", 13, Ui.secondaryText(dark));
        oneLine(window);
        tile.addView(window);

        LinearLayout value = new LinearLayout(ctx);
        value.setOrientation(LinearLayout.HORIZONTAL);
        value.setGravity(Gravity.BOTTOM);
        TextView percent = Ui.text(ctx, c.value, 28, Ui.mainText(dark));
        percent.setTypeface(Ui.mediumTypeface(ctx), Typeface.BOLD);
        value.addView(percent);
        TextView left = Ui.text(ctx, "left", 15, Ui.secondaryText(dark));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(Ui.dp(ctx, 4));
        lp.bottomMargin = Ui.dp(ctx, 4);
        value.addView(left, lp);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
        vp.topMargin = Ui.dp(ctx, 4);
        tile.addView(value, vp);

        ProgressBar bar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress((int) Math.round(Math.max(0, Math.min(1, c.remaining)) * 100));
        int fill = c.remaining <= 0.1 ? Ui.danger(dark) : c.remaining <= 0.25 ? Ui.warning(dark)
                : Color.parseColor(dark ? "#30d158" : "#34c759");
        bar.setProgressTintList(ColorStateList.valueOf(fill));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.secondaryText(dark)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(ctx, 6));
        bp.topMargin = Ui.dp(ctx, 8);
        tile.addView(bar, bp);

        String note = c.surplus ? BurnAll.LABEL : c.fast ? (c.summary != null ? c.summary : "Running out early")
                : c.detail;
        if (note != null) {
            int color = c.surplus ? Color.parseColor(dark ? "#30d158" : "#248a3d")
                    : c.fast ? Ui.warning(dark) : Ui.secondaryText(dark);
            TextView line = Ui.text(ctx, note, 13, color);
            oneLine(line);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
            np.topMargin = Ui.dp(ctx, 10);
            tile.addView(line, np);
        }
        tile.setContentDescription(title + ", " + c.value + " left" + (note != null ? ", " + note : ""));

        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(width, -2);
        if (row.getChildCount() > 0) {
            tp.setMarginStart(Ui.dp(ctx, GAP_DP));
        }
        row.addView(tile, tp);
    }

    private static void oneLine(TextView view) {
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
    }
}
