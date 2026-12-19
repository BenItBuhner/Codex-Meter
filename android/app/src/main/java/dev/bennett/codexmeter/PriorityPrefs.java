package dev.bennett.codexmeter;

import android.content.Context;
import java.util.List;

final class PriorityPrefs {
    private PriorityPrefs() {}

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences("priority_summary", Context.MODE_PRIVATE);
    }

    static boolean isViewEnabled(Context context) {
        return prefs(context).getBoolean("view", true);
    }

    static void setViewEnabled(Context context, boolean on) {
        prefs(context).edit().putBoolean("view", on).apply();
    }

    static boolean isSectionShown(Context context, String key) {
        return !prefs(context).getBoolean("hide_" + key, false);
    }

    static void setSectionShown(Context context, String key, boolean shown) {
        prefs(context).edit().putBoolean("hide_" + key, !shown).apply();
    }

    static List<String> sectionOrder(Context context) {
        List<String> order = new java.util.ArrayList<>();
        for (String key : prefs(context).getString("order", "").split(",")) {
            if (PriorityPage.isSection(key) && !order.contains(key)) {
                order.add(key);
            }
        }
        for (int i = 0; i < PriorityPage.SECTIONS.length; i++) {
            String key = PriorityPage.SECTIONS[i][0];
            if (!order.contains(key)) {
                // a section added later goes right after the one before it in SECTIONS, wherever the user put that
                int after = i == 0 ? -1 : order.indexOf(PriorityPage.SECTIONS[i - 1][0]);
                order.add(after >= 0 ? after + 1 : Math.min(i, order.size()), key);
            }
        }
        return order;
    }

    static void setSectionOrder(Context context, List<String> order) {
        prefs(context).edit().putString("order", String.join(",", order)).apply();
    }

    static List<String> meters(Context context) {
        return PriorityMeters.parse(prefs(context).getString("meters", ""));
    }

    static void setMeters(Context context, List<String> ids) {
        prefs(context).edit().putString("meters", PriorityMeters.serialize(ids)).apply();
    }

    /** Pinned meters as a sideways carousel (the default) or as a list down the page. */
    static boolean pinnedCarousel(Context context) {
        return prefs(context).getBoolean("pinned_carousel", true);
    }

    static void setPinnedCarousel(Context context, boolean on) {
        prefs(context).edit().putBoolean("pinned_carousel", on).apply();
    }

    static boolean isTabSelected(Context context) {
        return prefs(context).getBoolean("tab_selected", false);
    }

    static void setTabSelected(Context context, boolean selected) {
        prefs(context).edit().putBoolean("tab_selected", selected).apply();
    }
}
