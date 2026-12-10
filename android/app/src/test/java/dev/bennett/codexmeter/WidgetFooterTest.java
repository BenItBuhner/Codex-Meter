package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class WidgetFooterTest {
    @Test
    public void footerControlsAreIndependent() {
        for (boolean refresh : new boolean[]{false, true}) {
            for (boolean updated : new boolean[]{false, true}) {
                View preview = preview(refresh, updated, 180, List.of(UsageProvider.CODEX));
                assertVisibility(preview, R.id.refresh_button, refresh);
                assertVisibility(preview, R.id.updated_label, updated);
                assertVisibility(preview, R.id.widget_battery_footer, refresh || updated);
            }
        }
    }

    @Test
    public void shortAndMultiProviderWidgetsOmitTheFooter() {
        assertVisibility(preview(true, true, 170, List.of(UsageProvider.CODEX)),
                R.id.widget_battery_footer, false);
        assertVisibility(preview(true, true, 230, List.of(UsageProvider.CODEX, UsageProvider.CLAUDE_CODE)),
                R.id.widget_battery_footer, false);
    }

    private static View preview(boolean refresh, boolean updated, int height, List<UsageProvider> providers) {
        Context context = RuntimeEnvironment.getApplication();
        Bundle bounds = new Bundle();
        bounds.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280);
        bounds.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height);
        WidgetOptions options = new WidgetOptions(WidgetOptions.STYLE_BARS, "auto", WidgetOptions.SURFACE_ONE_UI,
                "auto", WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE, 88, WidgetOptions.RESET_HIDDEN,
                WidgetOptions.DISPLAY_REMAINING, WidgetOptions.METRIC_BOTH, false, false,
                updated, refresh, false, false);
        return WidgetRenderer.buildPreview(context, 42, options, bounds, providers)
                .apply(context, new FrameLayout(context));
    }

    private static void assertVisibility(View root, int id, boolean visible) {
        assertEquals(visible ? View.VISIBLE : View.GONE, root.findViewById(id).getVisibility());
    }
}
