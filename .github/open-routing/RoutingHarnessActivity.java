package dev.bennett.codexmeter;

import android.app.Activity;
import android.app.ActivityManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.util.Log;

public class RoutingHarnessActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String action = getIntent().getStringExtra("do");
        String id = getIntent().getStringExtra("id");
        try {
            if ("pin".equals(action)) {
                AppWidgetManager.getInstance(this).requestPinAppWidget(
                        new ComponentName(this, CodexUsageWidget.class), null, null);
            } else if ("widget_count".equals(action)) {
                int placed = AppWidgetManager.getInstance(this).getAppWidgetIds(
                        new ComponentName(this, CodexUsageWidget.class)).length;
                Log.i("RoutingHarness", "widgets=" + placed);
            } else if ("widget_provider".equals(action)) {
                AppWidgetManager manager = AppWidgetManager.getInstance(this);
                for (int widget : manager.getAppWidgetIds(
                        new ComponentName(this, CodexUsageWidget.class))) {
                    ProviderPreferences.setWidgetProvider(this, widget, UsageProvider.fromId(id));
                }
                WidgetRenderer.updateAll(this);
            } else if ("live".equals(action)) {
                UsageProvider provider = UsageProvider.fromId(id);
                boolean ok = NowBarManager.startForApp(this, provider, "harness." + provider.id);
                Log.i("RoutingHarness", "live " + id + " started=" + ok);
            } else if ("stop_live".equals(action)) {
                NowBarManager.stop(this, false);
            } else if ("clear_tasks".equals(action)) {
                for (ActivityManager.AppTask task
                        : getSystemService(ActivityManager.class).getAppTasks()) {
                    if (task.getTaskInfo().taskId != getTaskId()) task.finishAndRemoveTask();
                }
            }
        } catch (RuntimeException e) {
            Log.e("RoutingHarness", "failed: " + action, e);
        }
        finish();
    }
}
