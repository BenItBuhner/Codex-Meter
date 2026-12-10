package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class PriorityNote {
    final UsageProvider provider;
    final String title;
    final String value;
    final String eventKey;
    final ModelDiscovery.Entry model;

    String id() {
        if (eventKey != null) {
            return "event:" + eventKey;
        }
        return model != null ? "model:" + model.source + ":" + model.id : null;
    }

    PriorityNote(UsageProvider provider, String title, String value) {
        this(provider, title, value, null, null);
    }

    PriorityNote(UsageProvider provider, String title, String value, String eventKey) {
        this(provider, title, value, eventKey, null);
    }

    PriorityNote(UsageProvider provider, String title, String value, String eventKey,
            ModelDiscovery.Entry model) {
        this.provider = provider;
        this.title = title == null ? "" : title;
        this.value = value == null ? "" : value;
        this.eventKey = eventKey;
        this.model = model;
    }

    boolean dismissible() {
        return eventKey != null || model != null;
    }

    String[] lines() {
        String prefix = provider == null ? null : provider.displayName + " · ";
        if (eventKey != null && prefix != null && title.startsWith(prefix)) {
            return new String[] {title.substring(prefix.length()), prefix + value};
        }
        return new String[] {title, value};
    }

    static int dismissible(List<PriorityNote> notes) {
        int n = 0;
        for (PriorityNote note : notes) {
            if (note.dismissible()) {
                n++;
            }
        }
        return n;
    }

    static boolean offersDismissAll(List<PriorityNote> notes) {
        return dismissible(notes) > 1;
    }


    static List<PriorityNote> fromModels(List<ModelDiscovery.Entry> items) {
        List<PriorityNote> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (ModelDiscovery.Entry e : items) {
            String stage = e.stage == null ? "" : e.stage;
            String name = e.name + (stage.isEmpty() ? "" : " (" + stage + ")");
            String value = e.matchedBy == null ? e.source.newOn() : "For " + e.matchedBy.displayName;
            out.add(new PriorityNote(e.matchedBy, name, value, null, e));
        }
        return out;
    }

    static final class Dismissal {
        final List<String> eventKeys = new ArrayList<>();
        final List<ModelDiscovery.Entry> models = new ArrayList<>();
    }

    static Dismissal toDismiss(List<PriorityNote> notes) {
        Dismissal d = new Dismissal();
        for (PriorityNote n : notes == null ? Collections.<PriorityNote>emptyList() : notes) {
            if (n == null) {
                continue;
            }
            if (n.eventKey != null) {
                d.eventKeys.add(n.eventKey);
            }
            if (n.model != null) {
                d.models.add(n.model);
            }
        }
        return d;
    }
}
