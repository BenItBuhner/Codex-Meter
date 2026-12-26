package dev.bennett.codexmeter;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class AppSessionService extends AccessibilityService {
    static final String TAG = "CodexAppSession";
    private static final long SETTLE_RECHECK_MILLIS = 400L;

    private static AppSessionService running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private HandlerThread workerThread;
    private Handler worker;
    private final Map<Integer, String> windowPackages = new ConcurrentHashMap<>();
    private final Map<String, Boolean> activityCache = new HashMap<>();
    private final Runnable graceCheck = this::onGraceElapsed;
    private final Runnable readNow = () -> readWindows(false);
    private final Runnable readSettled = () -> readWindows(true);
    private volatile int eventGeneration;
    private final AppSessionRules.Session session = new AppSessionRules.Session();
    private boolean debuggable;

    static boolean isRunning() {
        return running != null;
    }

    static void disableIfRunning() {
        AppSessionService service = running;
        if (service != null) service.disableSelf();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = this;
        debuggable = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (workerThread == null) {
            workerThread = new HandlerThread("AppSessionWindows");
            workerThread.start();
            worker = new Handler(workerThread.getLooper());
        }
        DiagnosticLog.info(this, "app_session", "detector_connected");
        Log.i(TAG, "App detection connected");
        scheduleRead();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            return;
        }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence pkg = event.getPackageName();
            CharSequence cls = event.getClassName();
            int windowId = event.getWindowId();
            if (pkg != null && windowId != -1) windowPackages.put(windowId, pkg.toString());
            if (pkg != null && cls != null) {
                onScreenOpened(pkg.toString(), cls.toString(), event.getEventTime());
            }
        }
        scheduleRead();
    }

    private void onScreenOpened(String packageName, String className, long eventUptime) {
        if (!AppSessionPreferences.isEnabled(this)) return;
        if (AppSessionPreferences.mapping(this).get(packageName) == null) return;
        if (!isActivity(packageName, className)) return;
        eventGeneration++;
        apply(packageName, eventUptime, "event");
    }

    private void scheduleRead() {
        if (worker == null) return;
        worker.removeCallbacks(readNow);
        worker.post(readNow);
        worker.removeCallbacks(readSettled);
        worker.postDelayed(readSettled, SETTLE_RECHECK_MILLIS);
    }

    private void readWindows(boolean settled) {
        int generation = eventGeneration;
        long started = SystemClock.uptimeMillis();
        String front = frontAppPackage();
        if (front == null) return;
        handler.post(() -> {
            if (running != this || generation != eventGeneration) return;
            apply(front, started, settled ? "settled" : "windows");
        });
    }

    private void apply(String front, long sinceUptime, String source) {
        if (!AppSessionPreferences.isEnabled(this)) {
            if (session.app() != null) leaveNow();
            return;
        }
        Map<String, UsageProvider> mapping = AppSessionPreferences.mapping(this);
        AppSessionRules.Decision decision = AppSessionRules.decide(front, true, mapping,
                session.app());
        switch (decision.action) {
            case ENTER:
                handler.removeCallbacks(graceCheck);
                session.enter(front);
                AppSessionPreferences.setDismissed(this, null);
                show(decision.provider, front, sinceUptime, source);
                break;
            case STAY:
                handler.removeCallbacks(graceCheck);
                session.stay();
                if (!NowBarManager.isAppSessionFor(this, front)
                        && !front.equals(AppSessionPreferences.getDismissed(this))) {
                    UsageProvider provider = mapping.get(front);
                    if (provider != null) show(provider, front, sinceUptime, source);
                }
                break;
            case LEAVE:
                long checkAt = session.startLeaving(SystemClock.uptimeMillis());
                if (checkAt >= 0) handler.postAtTime(graceCheck, checkAt);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void onGraceElapsed() {
        String left = session.graceElapsed(SystemClock.uptimeMillis());
        if (left != null) hide(left);
    }

    private void show(UsageProvider provider, String packageName, long sinceUptime,
            String source) {
        long started = SystemClock.uptimeMillis();
        boolean shown = NowBarManager.startForApp(this, ProviderPreferences.usable(this, provider),
                packageName);
        if (debuggable) {
            long done = SystemClock.uptimeMillis();
            Log.i(TAG, "show " + packageName + " shown=" + shown + " source=" + source
                    + " wait_ms=" + (sinceUptime > 0 ? started - sinceUptime : -1)
                    + " post_ms=" + (done - started));
        }
    }

    private void leaveNow() {
        handler.removeCallbacks(graceCheck);
        hide(session.end());
    }

    private void hide(String left) {
        AppSessionPreferences.setDismissed(this, null);
        long started = SystemClock.uptimeMillis();
        NowBarManager.endAppSession(this);
        if (debuggable) {
            Log.i(TAG, "hide " + left + " end_ms=" + (SystemClock.uptimeMillis() - started));
        }
    }

    private String frontAppPackage() {
        List<AccessibilityWindowInfo> windows;
        try {
            windows = getWindows();
        } catch (RuntimeException unavailable) {
            return null;
        }
        if (windows == null || windows.isEmpty()) return null;
        AccessibilityWindowInfo best = null;
        for (AccessibilityWindowInfo window : windows) {
            if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            if (window.isActive()) {
                best = window;
                break;
            }
            if (best == null || window.getLayer() > best.getLayer()) best = window;
        }
        if (best == null) return null;
        int id = best.getId();
        String known = windowPackages.get(id);
        if (known != null) return known;
        AccessibilityNodeInfo root;
        try {
            root = Build.VERSION.SDK_INT >= 33 ? best.getRoot(0) : best.getRoot();
        } catch (RuntimeException unavailable) {
            return null;
        }
        if (root == null) return null;
        CharSequence pkg = root.getPackageName();
        if (pkg == null) return null;
        String packageName = pkg.toString();
        if (windowPackages.size() > 64) {
            Set<Integer> live = new HashSet<>();
            for (AccessibilityWindowInfo window : windows) live.add(window.getId());
            windowPackages.keySet().retainAll(live);
        }
        windowPackages.put(id, packageName);
        return packageName;
    }

    private boolean isActivity(String packageName, String className) {
        if (className == null || className.isEmpty()) return false;
        String key = packageName + "/" + className;
        Boolean cached = activityCache.get(key);
        if (cached != null) return cached;
        boolean activity;
        try {
            getPackageManager().getActivityInfo(new ComponentName(packageName, className), 0);
            activity = true;
        } catch (PackageManager.NameNotFoundException | RuntimeException notAnActivity) {
            activity = false;
        }
        if (activityCache.size() > 256) activityCache.clear();
        activityCache.put(key, activity);
        return activity;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        if (worker != null) worker.removeCallbacksAndMessages(null);
        if (workerThread != null) workerThread.quitSafely();
        handler.removeCallbacksAndMessages(null);
        if (session.app() != null) leaveNow();
        super.onDestroy();
    }
}
