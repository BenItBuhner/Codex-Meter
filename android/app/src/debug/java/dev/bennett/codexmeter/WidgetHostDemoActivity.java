package dev.bennett.codexmeter;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;

public final class WidgetHostDemoActivity extends Activity {
    private static final String TAG = "WidgetHostDemo";
    private static final int HOST_ID = 4242;
    private AppWidgetHost host;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String backdrop = getIntent().getStringExtra("backdrop");
        int opacity = getIntent().getIntExtra("opacity", 88);
        int wDp = getIntent().getIntExtra("width_dp", 330);
        int hDp = getIntent().getIntExtra("height_dp", 170);
        // Optional: stack the first N signed-in providers, pick a layout, turn on two-tone bars.
        int providerCount = getIntent().getIntExtra("providers", 0);
        String layout = getIntent().getStringExtra("layout");
        boolean twoTone = getIntent().getBooleanExtra("two_tone", false);
        if (getIntent().getBooleanExtra("extra_accounts", false)) {
            // Two more signed-in demo providers (5-hour + weekly), so the 4-provider cap shows a fifth.
            long now = System.currentTimeMillis();
            int n = 0;
            for (UsageProvider p : new UsageProvider[] {UsageProvider.COPILOT, UsageProvider.KIMI}) {
                try {
                    SecureTokenStore.save(this, p, new AuthTokens(DemoMode.ACCESS_TOKEN, DemoMode.ACCESS_TOKEN,
                            "", Long.MAX_VALUE, "demo", DemoMode.EMAIL));
                } catch (Exception e) {
                    Log.w(TAG, "demo sign-in failed", e);
                }
                ProviderPreferences.saveSnapshot(this, p, new UsageSnapshot("Plus", true, false,
                        new UsageWindow(48 + 20 * n, 18000L, 0L, now / 1000L + 7200),
                        new UsageWindow(22 + 30 * n, 604800L, 0L, now / 1000L + 400000),
                        java.util.Collections.emptyList(), null, 0, now));
                n++;
            }
        }
        java.util.List<UsageProvider> stacked = new java.util.ArrayList<>();
        for (UsageProvider p : ProviderPreferences.getOrder(this)) {
            if (stacked.size() < providerCount && SecureTokenStore.isSignedIn(this, p)) stacked.add(p);
        }
        for (UsageProvider p : stacked) Log.i(TAG, "provider " + p.displayName);
        float density = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(backdrop == null ? Color.rgb(236, 178, 64) : Color.parseColor(backdrop));
        setContentView(root);
        host = new AppWidgetHost(this, HOST_ID);
        host.deleteHost();
        host.startListening();
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ComponentName provider = new ComponentName(this, CodexUsageWidget.class);
        String[] themes = {WidgetOptions.THEME_LIGHT, WidgetOptions.THEME_DARK};
        for (int i = 0; i < themes.length; i++) {
            int id = host.allocateAppWidgetId();
            Bundle size = new Bundle();
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp);
            size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp);
            if (!manager.bindAppWidgetIdIfAllowed(id, provider, size)) {
                Log.w(TAG, "bind refused: run adb shell appwidget grantbind --package " + getPackageName());
                return;
            }
            WidgetOptions d = AppPreferences.loadDefaultWidgetOptions(this);
            AppPreferences.saveWidgetOptions(this, id, new WidgetOptions(
                    layout == null ? d.layout : layout, d.density,
                    d.surfaceStyle, d.graphicScale, themes[i], d.accent, opacity, d.resetMode,
                    d.displayMode, d.metricMode, d.showTitle, d.showPlan, d.showUpdated,
                    d.showRefresh, d.showResetCredits, d.showResetAction)
                    .withVisibleMeters(d.visibleMeters).withTwoToneBars(twoTone));
            if (!stacked.isEmpty()) ProviderPreferences.setWidgetProviders(this, id, stacked);
            Log.i(TAG, "id " + themes[i] + " " + id);
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            AppWidgetHostView view = host.createView(getApplicationContext(), id, info);
            view.setPadding(0, 0, 0, 0);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    Math.round(wDp * density), Math.round(hDp * density));
            lp.leftMargin = Math.round(24 * density);
            lp.topMargin = Math.round((120 + i * (hDp + 40)) * density);
            root.addView(view, lp);
            String theme = themes[i];
            view.addOnLayoutChangeListener((View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) -> {
                int[] at = new int[2];
                v.getLocationOnScreen(at);
                Log.i(TAG, "rect " + theme + " " + at[0] + " " + at[1] + " " + v.getWidth() + " " + v.getHeight());
            });
            WidgetRenderer.update(this, manager, id);
        }
    }

    @Override
    protected void onDestroy() {
        if (host != null) {
            host.stopListening();
        }
        super.onDestroy();
    }
}
