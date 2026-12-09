package dev.bennett.codexmeter;

import java.util.HashMap;
import java.util.Map;

final class RefreshTracker {
    static final long STUCK_MS = 90_000L;

    enum Phase { IDLE, RUNNING }

    static final class Run {
        final String key;
        final long id;

        Run(String key, long id) {
            this.key = key;
            this.id = id;
        }
    }

    private static final class Slot {
        long id;
        long startedAt;
        boolean running;
    }

    private final Map<String, Slot> slots = new HashMap<>();
    private long nextId = 1;

    Run begin(String key, long now) {
        Slot s = this.slots.get(key);
        if (s == null) {
            s = new Slot();
            this.slots.put(key, s);
        }
        if (s.running && now - s.startedAt < STUCK_MS) {
            return null;
        }
        s.running = true;
        s.startedAt = now;
        s.id = this.nextId++;
        return new Run(key, s.id);
    }

    boolean end(Run run) {
        if (run == null) {
            return false;
        }
        Slot s = this.slots.get(run.key);
        if (s == null || s.id != run.id) {
            return false;
        }
        s.running = false;
        return true;
    }

    Phase phase(String key, long now) {
        Slot s = this.slots.get(key);
        return s != null && s.running && now - s.startedAt < STUCK_MS ? Phase.RUNNING : Phase.IDLE;
    }

    boolean running(String key, long now) {
        return phase(key, now) == Phase.RUNNING;
    }

    boolean anyRunning(long now) {
        for (String key : this.slots.keySet()) {
            if (running(key, now)) {
                return true;
            }
        }
        return false;
    }
}
