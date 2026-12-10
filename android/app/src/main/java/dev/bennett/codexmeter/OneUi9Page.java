package dev.bennett.codexmeter;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout;

final class OneUi9Page implements Ui.Header {
    final AppCompatActivity activity;
    final CoordinatorLayout root;
    final AppBarLayout appBar;
    final CollapsingToolbarLayout collapsing;
    final FloatingToolbarLayout floating;
    final Toolbar toolbar;
    final FrameLayout body;
    private final boolean expandable;
    private final int toolbarHeight;
    private final float baseCollapsedHeight;
    private int topInset = -1;
    private int bottomInset;
    private int bottomReserve;
    private View boundScroller;
    private int scrollerBasePaddingBottom;
    private final View topScrim;

    private OneUi9Page(AppCompatActivity activity, View root, boolean expandable) {
        this.activity = activity;
        this.root = (CoordinatorLayout) root;
        this.appBar = root.findViewById(R.id.oneui9_app_bar);
        this.collapsing = root.findViewById(R.id.oneui9_collapsing);
        this.floating = root.findViewById(R.id.oneui9_floating_toolbar);
        this.toolbar = root.findViewById(R.id.oneui9_toolbar);
        this.body = root.findViewById(R.id.oneui9_body);
        this.expandable = expandable;
        this.toolbarHeight = toolbar.getLayoutParams().height;
        this.baseCollapsedHeight = Math.max(appBar.seslGetCollapsedHeight(), toolbarHeight);
        this.topScrim = new View(activity);
        int color = pageColor();
        int clear = color & 0x00FFFFFF;
        topScrim.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {color, color, color, clear}));
        topScrim.setAlpha(0f);
        topScrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        CoordinatorLayout.LayoutParams scrimParams = new CoordinatorLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, toolbarHeight);
        scrimParams.gravity = android.view.Gravity.TOP;
        this.root.addView(topScrim, this.root.indexOfChild(floating), scrimParams);
    }

    static float scrimAlpha(int verticalOffset, int totalScrollRange) {
        if (totalScrollRange <= 0) {
            return 1f;
        }
        float collapsed = Math.min(1f, Math.max(0f, -verticalOffset / (float) totalScrollRange));
        return Math.min(1f, Math.max(0f, (collapsed - 0.7f) / 0.3f));
    }

    static boolean isOn(Activity activity) {
        return AppPreferences.isOneUi9Design(activity) || AppPreferences.isLiquidGlassDesign(activity);
    }

    static OneUi9Page install(AppCompatActivity activity, int bodyLayout, CharSequence title,
            boolean back, boolean expandable) {
        ViewGroup parent = activity.findViewById(android.R.id.content);
        LayoutInflater inflater = LayoutInflater.from(activity);
        View root = inflater.inflate(R.layout.oneui9_page, parent, false);
        OneUi9Page page = new OneUi9Page(activity, root, expandable);
        inflater.inflate(bodyLayout, page.body, true);
        activity.setContentView(root);
        page.setUp(title, back);
        return page;
    }

    private void setUp(CharSequence title, boolean back) {
        edgeToEdge();
        activity.setSupportActionBar(toolbar);
        ActionBar actionBar = activity.getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayShowTitleEnabled(true);
        }
        setBack(back);
        setTitle(title);
        floating.enableScrollTransition(false, true);
        floating.enableToolbarItemBackgroundTransition(true);
        if (OneUi95Glass.isOn(activity)) {
            OneUi95Glass.dressHeaderPills(floating);
        }
        appBar.addOnOffsetChangedListener((bar, offset) ->
                topScrim.setAlpha(scrimAlpha(offset, bar.getTotalScrollRange())));
        if (expandable) {
            appBar.setEnabled(true);
            appBar.setExpanded(true, false);
        } else {
            appBar.setEnabled(false);
            appBar.setExpanded(false, false);
        }
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, 0, bars.right, 0);
            applyTopInset(bars.top);
            bottomInset = bars.bottom;
            applyBottomPadding();
            return insets;
        });
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::bindScroller);
        ViewCompat.requestApplyInsets(root);
    }

    @SuppressWarnings("deprecation")
    private void edgeToEdge() {
        Window window = activity.getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        boolean dark = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window,
                window.getDecorView());
        bars.setAppearanceLightStatusBars(!dark);
        bars.setAppearanceLightNavigationBars(!dark);
    }

    private void applyTopInset(int top) {
        if (top == topInset) {
            return;
        }
        topInset = top;
        appBar.setPadding(appBar.getPaddingLeft(), top, appBar.getPaddingRight(),
                appBar.getPaddingBottom());
        CoordinatorLayout.LayoutParams params =
                (CoordinatorLayout.LayoutParams) floating.getLayoutParams();
        params.topMargin = top;
        floating.setLayoutParams(params);
        collapsing.setMinimumHeight(toolbarHeight);
        ViewGroup.LayoutParams scrim = topScrim.getLayoutParams();
        scrim.height = top + toolbarHeight + Ui.dp(activity, 16f);
        topScrim.setLayoutParams(scrim);
        if (expandable) {
            appBar.seslSetProportionExtraHeight(top);
        }
        float collapsedHeight = baseCollapsedHeight + top;
        if (!expandable) {
            appBar.seslSetCustomHeight((int) collapsedHeight);
        }
        appBar.seslSetCollapsedHeight(collapsedHeight);
        appBar.requestLayout();
    }

    void setBottomReserve(int px) {
        if (bottomReserve != px) {
            bottomReserve = px;
            applyBottomPadding();
        }
    }

    int bottomInset() {
        return bottomInset;
    }

    private void bindScroller() {
        View scroller = firstScroller(body);
        if (scroller == null || scroller == boundScroller) {
            return;
        }
        boundScroller = scroller;
        scrollerBasePaddingBottom = scroller.getPaddingBottom();
        if (scroller instanceof NestedScrollView) {
            NestedScrollView scroll = (NestedScrollView) scroller;
            scroll.setClipToPadding(false);
            scroll.seslSetFadingEdgeEnabled(true);
            scroll.seslSetFadingEdgeColor(pageColor());
            floating.setNestedScrollView(scroll);
        } else {
            RecyclerView list = (RecyclerView) scroller;
            list.setClipToPadding(false);
            list.seslSetFadingEdgeEnabled(true);
            list.seslSetFadingEdgeColor(pageColor());
            floating.setRecyclerView(list);
        }
        applyBottomPadding();
        ViewCompat.requestApplyInsets(scroller);
    }

    int pageColor() {
        return activity.getColor(R.color.oui_des_round_and_bgcolor);
    }

    private void applyBottomPadding() {
        View scroller = boundScroller;
        if (scroller == null) {
            return;
        }
        int bottom = scrollerBasePaddingBottom + bottomInset + bottomReserve;
        if (scroller.getPaddingBottom() != bottom) {
            scroller.setPadding(scroller.getPaddingLeft(), scroller.getPaddingTop(),
                    scroller.getPaddingRight(), bottom);
        }
    }

    private static View firstScroller(View view) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        if (view instanceof NestedScrollView || view instanceof RecyclerView) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = firstScroller(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Override
    public void setTitle(CharSequence title) {
        collapsing.setTitle(title);
        ActionBar actionBar = activity.getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle(title);
        } else {
            toolbar.setTitle(title);
        }
    }

    @Override
    public CharSequence getTitle() {
        return collapsing.getTitle();
    }

    @Override
    public void setBack(boolean back) {
        ActionBar actionBar = activity.getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(back);
        }
        if (back) {
            toolbar.setNavigationOnClickListener(
                    v -> activity.getOnBackPressedDispatcher().onBackPressed());
        }
    }
}
