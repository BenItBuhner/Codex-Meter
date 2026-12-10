package dev.bennett.codexmeter;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import java.util.List;

public class AppOpenActivity extends Activity {
    static final String ACTION_OPEN = "dev.bennett.codexmeter.action.OPEN_APP";

    static Intent widgetIntent(Context context, Uri tag) {
        return new Intent(context, AppOpenActivity.class)
                .setAction(ACTION_OPEN)
                .setData(tag)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!resumeAppTask()) {
            startActivity(new Intent(this, MainActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
        overridePendingTransition(0, 0);
    }

    private boolean resumeAppTask() {
        ActivityManager manager = getSystemService(ActivityManager.class);
        if (manager == null) return false;
        try {
            List<ActivityManager.AppTask> tasks = manager.getAppTasks();
            for (ActivityManager.AppTask task : tasks) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (info == null || taskId(info) == getTaskId() || isOwnTask(info)) continue;
                task.moveToFront();
                return true;
            }
        } catch (RuntimeException e) {
            Log.w("CodexMeter", "Could not bring the app back; starting it instead", e);
        }
        return false;
    }

    private boolean isOwnTask(ActivityManager.RecentTaskInfo info) {
        ComponentName base = info.baseIntent == null ? null : info.baseIntent.getComponent();
        if (base == null) return false;
        String name = base.getClassName();
        return AppOpenActivity.class.getName().equals(name)
                || WidgetConfigActivity.class.getName().equals(name)
                || LockWidgetConfigActivity.class.getName().equals(name);
    }

    @SuppressWarnings("deprecation")
    private static int taskId(ActivityManager.RecentTaskInfo info) {
        return Build.VERSION.SDK_INT >= 29 ? info.taskId : info.persistentId;
    }
}
