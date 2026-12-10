package dev.bennett.codexmeter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class WidgetRefreshReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && AppConstants.ACTION_REFRESH_WIDGET.equals(intent.getAction())) {
            int widgetId = intent.getIntExtra("appWidgetId", -1);
            if (widgetId < 0) {
                RefreshScheduler.scheduleImmediate(context);
            } else {
                RefreshScheduler.scheduleWidgetRefresh(context,
                        ProviderPreferences.getWidgetProviders(context, widgetId));
            }
            WidgetRenderer.updateAll(context);
        }
    }
}
