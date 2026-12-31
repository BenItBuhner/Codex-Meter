package dev.bennett.codexmeter.glass;

import java.util.List;

public interface GlassSource {
    Runnable subscribe(Runnable onChange);

    /** Standalone Settings hosts are always active. */
    default boolean settingsActive() {
        return true;
    }

    List<GlassModel.Tab> tabs();

    String selectedTab();

    void selectTab(String id);

    GlassModel.Dashboard dashboard();

    boolean refreshing();

    void refresh();

    List<MenuEntry> menu();

    default GlassModel.Section editSections() {
        return null;
    }

    final class MenuEntry {
        public final String label;
        public final String icon;
        public final boolean destructive;
        public final Runnable onSelect;
        public List<GlassModel.MenuItem> menu;

        public MenuEntry(String label, String icon, boolean destructive, Runnable onSelect) {
            this.label = label;
            this.icon = icon;
            this.destructive = destructive;
            this.onSelect = onSelect;
        }
    }

    GlassModel.Page page(String id);

    void toggle(String page, String key, boolean on);

    void choose(String page, String key, int index);

    void press(String page, String key);

    void closeSettings();

    Nav takeNav();

    default void shown(String page) {
    }

    final class Nav {
        public final boolean reset;
        public final String page;
        public final boolean alone;
        public final boolean pop;

        public Nav(boolean reset, String page) {
            this(reset, page, false, false);
        }

        public Nav(boolean reset, String page, boolean alone, boolean pop) {
            this.reset = reset;
            this.page = page;
            this.alone = alone;
            this.pop = pop;
        }
    }

    GlassModel.Dialog dialog(String screen);
}
