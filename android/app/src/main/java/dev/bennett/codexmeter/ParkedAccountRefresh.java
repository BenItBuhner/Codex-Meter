package dev.bennett.codexmeter;

import android.content.Context;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class ParkedAccountRefresh {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "parked-accounts");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile Future<?> last;

    private ParkedAccountRefresh() {
    }

    static void request(Context context, UsageProvider provider) {
        Context app = context.getApplicationContext();
        if (!ProviderAccountSlots.hasOthers(app, provider) || DemoMode.isOn(app, provider)) {
            return;
        }
        last = EXECUTOR.submit(() -> {
            try {
                if (ProviderAccountSlots.refreshParked(app, provider) > 0) {
                    ProviderAccountSlots.afterChange(app, provider);
                }
            } catch (RuntimeException failed) {
                DiagnosticLog.error(app, "refresh", "parked_accounts_refresh_failed", failed,
                        "provider", provider.id);
            }
        });
    }

    static void await() {
        Future<?> pending = last;
        if (pending == null) return;
        try {
            pending.get();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException failed) {
            last = null;
        }
    }
}
