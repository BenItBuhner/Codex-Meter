package dev.bennett.codexmeter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/**
 * Cards side by side, one page wide less a peek of the next, that settle on a card when let go. Used by Pinned
 * on Priority in the One UI and Classic designs, with their own wave cards (Liquid Glass draws Apple Music's
 * shelf in CodexGlass; Material 3 Expressive uses Material's own carousel in ExpressiveCards).
 */
final class MeterCarousel extends HorizontalScrollView {
    static final int GAP_DP = 12;
    static final int PEEK_DP = 28;

    private final LinearLayout row;
    private float downX;

    MeterCarousel(Context context) {
        super(context);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(-2, -2));
    }

    void addCard(View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardWidth(), -2);
        if (row.getChildCount() > 0) {
            lp.setMarginStart(Ui.dp(getContext(), GAP_DP));
        }
        row.addView(card, lp);
    }

    private int cardWidth() {
        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        if (w <= 0) {
            w = getResources().getDisplayMetrics().widthPixels - Ui.dp(getContext(), 40);
        }
        return tileWidth(getContext(), w);
    }

    /** The shelf's tile width (as Liquid Glass): about 2.3 tiles a screen, 150 to 200 dp. */
    static int tileWidth(Context c, int inner) {
        int fit = Math.round((inner - Ui.dp(c, GAP_DP)) / 2.3f);
        return Math.max(Ui.dp(c, 150), Math.min(Ui.dp(c, 200), fit));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        int width = tileWidth(getContext(), w - getPaddingLeft() - getPaddingRight());
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
            if (lp.width != width) {
                lp.width = width;
                child.setLayoutParams(lp);
            }
        }
    }

    @Override
    public void fling(int velocityX) {
        // no coasting past several cards: letting go settles on the next or previous one (onTouchEvent)
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
        }
        boolean handled = super.onTouchEvent(ev);
        if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            float moved = downX - ev.getX();
            int slop = Ui.dp(getContext(), 48);
            settle(moved > slop ? 1 : moved < -slop ? -1 : 0);
        }
        return handled;
    }

    private void settle(int direction) {
        if (row.getChildCount() == 0) {
            return;
        }
        int step = row.getChildAt(0).getWidth() + Ui.dp(getContext(), GAP_DP);
        if (step <= 0) {
            return;
        }
        int current = Math.round(getScrollX() / (float) step);
        if (direction != 0) {
            current = (int) (direction > 0 ? Math.floor(getScrollX() / (float) step) + 1
                    : Math.ceil(getScrollX() / (float) step) - 1);
        }
        current = Math.max(0, Math.min(row.getChildCount() - 1, current));
        smoothScrollTo(current * step, 0);
    }
}
