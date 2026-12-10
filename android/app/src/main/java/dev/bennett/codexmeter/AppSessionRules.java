package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AppSessionRules {
    public static final class KnownApp {
        public final String packageName;
        public final String label;
        public final UsageProvider provider;

        KnownApp(String packageName, String label, UsageProvider provider) {
            this.packageName = packageName;
            this.label = label;
            this.provider = provider;
        }
    }

    public enum Action {
        NONE,
        STAY,
        ENTER,
        LEAVE
    }

    public static final class Decision {
        public final Action action;
        public final UsageProvider provider;

        Decision(Action action, UsageProvider provider) {
            this.action = action;
            this.provider = provider;
        }
    }

    private static final KnownApp[] KNOWN = {
            new KnownApp("com.openai.chatgpt", "ChatGPT", UsageProvider.CODEX),
            new KnownApp("com.anthropic.claude", "Claude", UsageProvider.CLAUDE_CODE),
            new KnownApp("com.github.android", "GitHub", UsageProvider.COPILOT),
            new KnownApp("ai.x.grok", "Grok", UsageProvider.GROK),
            new KnownApp("com.moonshot.kimichat", "Kimi", UsageProvider.KIMI),
    };

    private AppSessionRules() {
    }

    public static List<KnownApp> knownApps(UsageProvider provider) {
        List<KnownApp> apps = new ArrayList<>();
        for (KnownApp app : KNOWN) {
            if (app.provider == provider) apps.add(app);
        }
        return apps;
    }

    public static KnownApp known(String packageName) {
        if (packageName == null) return null;
        for (KnownApp app : KNOWN) {
            if (app.packageName.equals(packageName)) return app;
        }
        return null;
    }

    public static Map<String, UsageProvider> resolve(Map<String, String> added,
            Collection<String> off) {
        Map<String, UsageProvider> mapping = new LinkedHashMap<>();
        for (KnownApp app : KNOWN) mapping.put(app.packageName, app.provider);
        if (added != null) {
            for (Map.Entry<String, String> entry : added.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isEmpty()) continue;
                mapping.put(entry.getKey(), UsageProvider.fromId(entry.getValue()));
            }
        }
        if (off != null) {
            for (String packageName : off) mapping.remove(packageName);
        }
        return Collections.unmodifiableMap(mapping);
    }

    public static Decision decide(String packageName, boolean isAppWindow,
            Map<String, UsageProvider> mapping, String currentPackage) {
        if (packageName == null) return new Decision(Action.NONE, null);
        UsageProvider provider = mapping == null ? null : mapping.get(packageName);
        if (provider == null && !isAppWindow) return new Decision(Action.NONE, null);
        if (provider != null) {
            return packageName.equals(currentPackage)
                    ? new Decision(Action.STAY, null)
                    : new Decision(Action.ENTER, provider);
        }
        return currentPackage == null
                ? new Decision(Action.NONE, null)
                : new Decision(Action.LEAVE, null);
    }

    public static final class Session {
        public enum Phase { IDLE, SHOWING, LEAVING }

        public static final long LEAVE_GRACE_MILLIS = 600L;

        private Phase phase = Phase.IDLE;
        private String app;
        private long leaveAt;

        public Phase phase() {
            return phase;
        }

        public String app() {
            return app;
        }

        public long leaveAt() {
            return leaveAt;
        }

        public void enter(String packageName) {
            phase = Phase.SHOWING;
            app = packageName;
        }

        public void stay() {
            if (phase == Phase.LEAVING) phase = Phase.SHOWING;
        }

        public long startLeaving(long now) {
            if (phase != Phase.SHOWING) return -1;
            phase = Phase.LEAVING;
            leaveAt = now + LEAVE_GRACE_MILLIS;
            return leaveAt;
        }

        public String graceElapsed(long now) {
            if (phase != Phase.LEAVING || now < leaveAt) return null;
            return end();
        }

        public String end() {
            String left = app;
            phase = Phase.IDLE;
            app = null;
            return left;
        }
    }
}
