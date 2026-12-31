package dev.bennett.codexmeter.glass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class FakeSource implements GlassSource {
    private final Set<Runnable> subs = new LinkedHashSet<>();
    private String selected = "codex";
    private boolean usagePace = true;
    private boolean refreshOnLaunch = true;
    private boolean systemTheme = true;
    private boolean materialYou;
    private int design = 2;
    private int schedule = 1;
    GlassModel.Dialog dialog;
    String dialogScreen;
    int refreshes;
    boolean settingsVisible = true;
    int pageReads;

    @Override
    public boolean settingsActive() {
        return settingsVisible;
    }
    int moves;
    final List<String> tabOrderView() {
        return tabOrder;
    }
    boolean shortDashboard;
    boolean historyFirst;
    static final String[] HIGHLIGHTS = {"How to read the charts", "Previous window list", "Pace vs. typical",
        "Projected exhaustion", "Average completed window", "Peak burn rate", "Value estimates ($)"};
    final java.util.Set<String> hiddenHighlights = new java.util.LinkedHashSet<>();

    FakeSource() {
        for (String id : new String[] {"codex", "claude_code", "cursor", "copilot"}) {
            GlassIcons.provider(id, pathOf(id));
        }
    }

    private static String pathOf(String id) {
        Path file = Paths.get("../app/src/main/res/drawable/ic_provider_" + id + ".xml");
        try {
            Matcher m = Pattern.compile("pathData=\"([^\"]+)\"")
                    .matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            return m.find() ? m.group(1) : "";
        } catch (IOException e) {
            return "";
        }
    }

    void changed() {
        for (Runnable r : new ArrayList<>(subs)) {
            r.run();
        }
    }

    @Override
    public Runnable subscribe(Runnable onChange) {
        subs.add(onChange);
        return () -> subs.remove(onChange);
    }

    @Override
    public List<GlassModel.Tab> tabs() {
        List<GlassModel.Tab> out = new ArrayList<>();
        if (priorityTab) out.add(new GlassModel.Tab("priority", "Priority", "flag"));
        out.addAll(Arrays.asList(
                new GlassModel.Tab("codex", "ChatGPT", "provider_codex"),
                new GlassModel.Tab("claude_code", "Claude", "provider_claude_code"),
                new GlassModel.Tab("cursor", "Grok", "provider_cursor"),
                new GlassModel.Tab("copilot", "Copilot", "provider_copilot")));
        if (moreTabs) {
            out.add(new GlassModel.Tab("antigravity", "Antigravity", "provider_antigravity"));
            out.add(new GlassModel.Tab("kimi", "Kimi Code", "provider_kimi"));
        }
        return out;
    }

    boolean moreTabs;

    boolean priorityTab;

    boolean longTitles;

    @Override
    public String selectedTab() {
        return selected;
    }

    @Override
    public void selectTab(String id) {
        selected = id;
        changed();
    }

    boolean priority;
    final java.util.Set<String> hidden = new java.util.HashSet<>();
    final List<Integer> dismissed = new ArrayList<>();

    private GlassModel.Dashboard priorityDashboard() {
        GlassModel.Dashboard d = new GlassModel.Dashboard();
        d.title = "Priority";
        GlassModel.Card news = new GlassModel.Card(GlassModel.Card.Kind.STATS);
        news.title = "Recent activity";
        news.detail = news.title;
        String[][] rows = {{"Fable reset used · Fable only refilled", "Claude · 32m ago"},
                {"1 Weekly reset added", "Claude · 9h ago"}};
        for (int i = 0; i < rows.length; i++) {
            if (dismissed.contains(i)) {
                continue;
            }
            int index = i;
            news.stats.add(rows[i]);
            news.statDismiss.add(() -> {
                dismissed.add(index);
                changed();
            });
        }
        news.dismissAll = () -> {
            dismissed.add(0);
            dismissed.add(1);
            changed();
        };
        java.util.Map<String, GlassModel.Card> built = new java.util.HashMap<>();
        if (!news.stats.isEmpty()) {
            built.put("Recent activity", news);
        }
        GlassModel.Card used = new GlassModel.Card(GlassModel.Card.Kind.STATS);
        used.title = "Used up";
        used.detail = used.title;
        used.stats.add(new String[] {"Grok · Monthly", "Resets Dec 1"});
        built.put("Used up", used);
        GlassModel.Card models = new GlassModel.Card(GlassModel.Card.Kind.STATS);
        models.title = "New models";
        models.detail = models.title;
        String[][] listed = {{"Claude Fable 5.1", "For Claude"}, {"GPT-5.6 Codex", "For ChatGPT"},
                {"GPT-5.6 Sol", "For ChatGPT"}, {"GPT-5.6 Sol Pro", "For ChatGPT"}};
        for (int i = 0; i < listed.length; i++) {
            if (dismissedModels.contains(i)) {
                continue;
            }
            int index = i;
            models.stats.add(listed[i]);
            models.statDismiss.add(() -> {
                dismissedModels.add(index);
                changed();
            });
        }
        models.dismissAll = () -> {
            for (int i = 0; i < listed.length; i++) {
                dismissedModels.add(i);
            }
            changed();
        };
        if (!models.stats.isEmpty()) {
            built.put("New models", models);
        }
        for (String label : sectionOrder()) {
            GlassModel.Card c = built.get(label);
            if (c != null && !hidden.contains(label)) {
                d.cards.add(c);
            }
            if (METERS.equals(label) && !hidden.contains(label) && !pinned.isEmpty()) {
                String last = null;
                for (String title : pinned) {
                    String provider = title.substring(0, title.indexOf(" · "));
                    if (!provider.equals(last)) {
                        GlassModel.Card heading = new GlassModel.Card(GlassModel.Card.Kind.HEADING);
                        heading.title = provider;
                        d.cards.add(heading);
                        last = provider;
                    }
                    d.cards.add(pinnedMeter(title));
                }
            }
        }
        return d;
    }

    static final String METERS = "Pinned";
    static final String[][] METER_CHOICES = {{"Claude · Weekly", "66% left"}, {"ChatGPT · 5-hour", "63% left"},
            {"ChatGPT · Weekly", "39% left"}, {"Claude · 5-hour", "29% left"}};
    final List<String> pinned = new ArrayList<>();
    int addMeterTaps;

    /** Turns on the Meters section the way the app has it: first in the order, with these meters pinned. */
    void pinMeters(String... titles) {
        if (!priorityOrder.contains(METERS)) {
            priorityOrder.add(0, METERS);
        }
        pinned.clear();
        pinned.addAll(Arrays.asList(titles));
    }

    private static GlassModel.Card pinnedMeter(String title) {
        GlassModel.Card c = new GlassModel.Card(GlassModel.Card.Kind.METER);
        boolean weekly = title.endsWith("Weekly");
        int left = 0;
        for (String[] choice : METER_CHOICES) {
            if (choice[0].equals(title)) {
                left = Integer.parseInt(choice[1].substring(0, choice[1].indexOf('%')));
            }
        }
        c.title = title.substring(title.indexOf(" · ") + 3);
        c.icon = weekly ? "calendar" : "clock";
        c.color = weekly ? "#5856d6" : "#007aff";
        c.remaining = left / 100.0;
        c.value = left + "%";
        c.detail = weekly ? "Resets Sat 9:40 AM" : "Resets in 2 h 14 min";
        c.paceLabel = "At this pace it lasts";
        c.pace = weekly ? "5d 2h" : "3h 40m";
        return c;
    }

    private GlassModel.Page metersPage() {
        GlassModel.Page p = new GlassModel.Page("x:priority_meters", METERS);
        p.intro = "Turn on the meters Priority should show, and drag them into order.";
        GlassModel.Section list = new GlassModel.Section(null);
        List<String> order = new ArrayList<>(pinned);
        for (String[] choice : METER_CHOICES) {
            if (!order.contains(choice[0])) {
                order.add(choice[0]);
            }
        }
        for (String title : order) {
            GlassModel.Row r = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, title);
            r.title = title;
            for (String[] choice : METER_CHOICES) {
                if (choice[0].equals(title)) {
                    r.summary = choice[1];
                }
            }
            r.checked = pinned.contains(title);
            r.onToggle = on -> {
                pinned.remove(title);
                if (on) {
                    pinned.add(title);
                }
                changed();
            };
            list.rows.add(r);
        }
        list.onMove = (from, to) -> changed();
        p.sections.add(list);
        return p;
    }

    final List<Integer> dismissedModels = new ArrayList<>();
    final List<Double> scrubbed = new ArrayList<>();

    int dashboardBuilds;

    @Override
    public GlassModel.Dashboard dashboard() {
        dashboardBuilds++;
        if (priority) {
            return priorityDashboard();
        }
        GlassModel.Dashboard d = new GlassModel.Dashboard();
        d.title = longTitles ? "Antigravity Enterprise Ultra" : "codex".equals(selected) ? "ChatGPT" : "Claude";
        GlassModel.Card five = new GlassModel.Card(GlassModel.Card.Kind.METER);
        // still waves: tests compare frames taken at different moments
        five.still = true;
        five.title = "5-hour";
        five.icon = "clock";
        five.color = "#007aff";
        five.remaining = 0.72;
        five.value = "72%";
        five.detail = "Resets in 2 h 14 min";
        five.paceLabel = "At this pace it lasts";
        five.pace = "1d 6h";
        d.cards.add(five);
        GlassModel.Card week = new GlassModel.Card(GlassModel.Card.Kind.METER);
        week.still = true;
        week.title = "Weekly";
        week.icon = "calendar";
        week.color = "#5856d6";
        week.remaining = 0.19;
        week.value = "19%";
        week.detail = "Resets Sat 9:40 AM";
        week.paceLabel = "Running out early";
        week.pace = "2d 3h left";
        week.fast = true;
        d.cards.add(week);
        GlassModel.Card resets = new GlassModel.Card(GlassModel.Card.Kind.LINK);
        resets.title = "Reset credits";
        resets.icon = "bolt";
        resets.color = "#ff9500";
        resets.value = "2 available";
        resets.summary = "The next one expires in 6 days.";
        resets.onPress = () -> { };
        d.cards.add(resets);
        GlassModel.Card history = new GlassModel.Card(GlassModel.Card.Kind.HISTORY);
        history.title = "Usage history";
        GlassModel.Chart hc = new GlassModel.Chart();
        hc.current = new double[] {0, 0, 0.1, 6, 0.2, 14, 0.3, 19, 0.42, 31, 0.55, 38};
        hc.previous.add(new double[] {0, 0, 0.2, 10, 0.5, 40, 0.8, 70, 1, 82});
        hc.projection = new double[] {0.55, 38, 1, 71};
        hc.scrub = new GlassModel.Scrub() {
            @Override
            public String at(int window, double ratio) {
                scrubbed.add(ratio);
                return "Nov 12, 3:40 PM — " + Math.round(ratio * 55) + "% used";
            }

            @Override
            public double percent(int window, double ratio) {
                return ratio * 55;
            }
        };
        history.chart = hc;
        history.value = "Weekly";
        history.color = "#007aff";
        history.onPress = () -> { };
        d.cards.add(history);
        GlassModel.Card credits = new GlassModel.Card(GlassModel.Card.Kind.BALANCE);
        credits.title = "Usage credits";
        credits.icon = "creditcard";
        credits.color = "#34c759";
        credits.value = "1,240 credits";
        credits.summary = "Used after your plan's limits run out";
        d.cards.add(credits);
        if (historyFirst) {
            d.cards.remove(history);
            d.cards.add(0, history);
            d.cards.subList(1, d.cards.size()).clear();
        }
        if (shortDashboard) {
            d.cards.subList(1, d.cards.size()).clear();
        }
        return d;
    }

    @Override
    public boolean refreshing() {
        return false;
    }

    @Override
    public void refresh() {
        refreshes++;
    }

    @Override
    public List<MenuEntry> menu() {
        if (noEdit) {
            return Arrays.asList(new MenuEntry("Settings", "gearshape", false, null));
        }
        List<MenuEntry> out = new ArrayList<>();
        if (accounts && !priority) {
            MenuEntry a = new MenuEntry("Accounts", "personCircle", false, () -> { });
            a.menu = new ArrayList<>();
            a.menu.add(new GlassModel.MenuItem("Work", null, true, () -> { }));
            a.menu.add(new GlassModel.MenuItem("Personal", null, false, () -> { }));
            out.add(a);
        }
        out.add(new MenuEntry("Settings", "gearshape", false, () -> {
                    if (onSettings != null) {
                        onSettings.run();
                    }
                }));
        return out;
    }

    boolean accounts;

    final List<String> priorityOrder = new ArrayList<>(Arrays.asList("Outages and slowdowns", "Recent activity",
            "Limits to watch", "Used up", "Saved resets you can use", "Coming up", "New models"));
    final List<String> cardOrder = new ArrayList<>(Arrays.asList("5-hour limit", "Weekly limit", "Reset credits",
            "Usage history"));

    List<String> sectionOrder() {
        return priority ? priorityOrder : cardOrder;
    }

    @Override
    public GlassModel.Section editSections() {
        if (noEdit) {
            return null;
        }
        GlassModel.Section s = new GlassModel.Section(null);
        s.header = priority ? "Choose what Priority shows. Drag to change the order."
                : "Choose the cards this tab shows. Drag to change the order.";
        s.footer = "Sections show only while they have something in them.";
        for (String label : sectionOrder()) {
            GlassModel.Row r = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, label);
            r.title = label;
            r.summary = "Coming up".equals(label) || "Saved resets you can use".equals(label)
                    || "Outages and slowdowns".equals(label) || "Limits to watch".equals(label)
                    ? "Nothing right now" : priority ? "2 items" : "Shown when there is data";
            r.checked = !hidden.contains(label);
            r.onToggle = on -> {
                if (on) {
                    hidden.remove(label);
                } else {
                    hidden.add(label);
                }
                changed();
            };
            if (METERS.equals(label)) {
                r.summary = pinned.isEmpty() ? "Nothing right now" : pinned.size() + " items now";
            }
            s.rows.add(r);
        }
        if (priority && priorityOrder.contains(METERS)) {
            GlassModel.Row add = new GlassModel.Row(GlassModel.Row.Kind.ACTION, "add_meter");
            add.title = "Add meter";
            add.onPress = () -> addMeterTaps++;
            s.action = add;
        }
        s.onMove = (from, to) -> {
            List<String> order = sectionOrder();
            order.add(to, order.remove(from));
            moves++;
            changed();
        };
        return s;
    }

    private static GlassModel.Row link(String key, String title, String icon, String color, String page) {
        GlassModel.Row r = new GlassModel.Row(GlassModel.Row.Kind.LINK, key);
        r.title = title;
        r.icon = icon;
        r.color = color;
        r.link = page;
        return r;
    }

    @Override
    public GlassModel.Page page(String id) {
        pageReads++;
        switch (id) {
            case "root": {
                GlassModel.Page p = new GlassModel.Page("root", "Settings");
                GlassModel.Section accounts = new GlassModel.Section(null);
                GlassModel.Row providers = link("settings_providers", "Providers", "tabs", "#5856d6", "x:tabs");
                accounts.rows.add(providers);
                p.sections.add(accounts);
                GlassModel.Section live = new GlassModel.Section(null);
                live.rows.add(link("settings_now_bar", "Now Bar", "waveform", "#ff9500", "now_bar"));
                live.rows.add(link("settings_notifications", "Notifications", "bell", "#ff3b30", "notifications"));
                live.rows.add(link("settings_lock_widgets", "Lock screen widgets", "lock", "#34c759", null));
                p.sections.add(live);
                GlassModel.Section usage = new GlassModel.Section(null);
                usage.rows.add(link("settings_refresh_usage", "Refresh & dashboard", "refresh", "#007aff", "refresh_usage"));
                usage.rows.add(link("settings_reset_credits", "Reset credits", "bolt", "#ff9f0a", "reset_credits"));
                usage.rows.add(link("settings_appearance", "Appearance", "paintbrush", "#5856d6", "appearance"));
                p.sections.add(usage);
                GlassModel.Section app = new GlassModel.Section(null);
                GlassModel.Row upd = link("settings_updates", "Updates", "download", "#8e8e93", "updates");
                upd.value = "v3.0.0 available";
                app.rows.add(upd);
                app.rows.add(link("settings_transfer", "Backup & transfer", "arrows", "#34c759", "transfer"));
                app.rows.add(link("settings_privacy", "Privacy", "hand", "#007aff", "privacy"));
                p.sections.add(app);
                GlassModel.Section about = new GlassModel.Section(null);
                about.rows.add(link("about_codex_meter", "About Codex Meter", "info", "#8e8e93", "x:about"));
                p.sections.add(about);
                return p;
            }
            case "appearance": {
                GlassModel.Page p = new GlassModel.Page(id, "Appearance");
                GlassModel.Section theme = new GlassModel.Section("Theme");
                GlassModel.Row seg = new GlassModel.Row(GlassModel.Row.Kind.SEGMENTED, "app_theme");
                seg.entries = new String[] {"Light", "Dark"};
                seg.selected = 0;
                seg.enabled = !systemTheme;
                theme.rows.add(seg);
                GlassModel.Row sys = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "theme_system_ui");
                sys.title = "System default";
                sys.checked = systemTheme;
                theme.rows.add(sys);
                GlassModel.Row you = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "material_you");
                you.title = "Wallpaper colors";
                you.summary = "Use the system color palette when available";
                you.checked = materialYou;
                theme.rows.add(you);
                p.sections.add(theme);
                GlassModel.Section design = new GlassModel.Section("Design");
                GlassModel.Row d = new GlassModel.Row(GlassModel.Row.Kind.CHOICE, "app_design_ui");
                d.title = "App design";
                d.entries = new String[] {"One UI 8.5", "One UI 9", "One UI 9.5", "iOS 26.4", "iOS 27", "Material 3 Expressive"};
                d.selected = this.design;
                design.rows.add(d);
                p.sections.add(design);
                return p;
            }
            case "refresh_usage": {
                GlassModel.Page p = new GlassModel.Page(id, "Refresh & dashboard");
                GlassModel.Section refresh = new GlassModel.Section("Refresh");
                GlassModel.Row sched = new GlassModel.Row(GlassModel.Row.Kind.CHOICE, "refresh_schedule_ui");
                sched.title = "Refresh usage";
                sched.entries = new String[] {"Every 15 minutes", "Adaptive (recommended)", "Every hour", "Manually"};
                sched.selected = schedule;
                sched.summary = "Adaptive refreshes more often while you're using your allowance.";
                refresh.rows.add(sched);
                GlassModel.Row launch = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "refresh_on_launch");
                launch.title = "Refresh when opening the app";
                launch.checked = refreshOnLaunch;
                refresh.rows.add(launch);
                p.sections.add(refresh);
                GlassModel.Section dash = new GlassModel.Section("Dashboard");
                GlassModel.Row edit = new GlassModel.Row(GlassModel.Row.Kind.LINK, "dashboard_reorder_ui");
                edit.title = "Edit dashboard";
                edit.summary = "Choose and order the cards for each provider";
                dash.rows.add(edit);
                GlassModel.Row pace = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "usage_pace_enabled_ui");
                pace.title = "Usage estimates";
                pace.summary = "Estimate what will be left when each window resets";
                pace.checked = usagePace;
                dash.rows.add(pace);
                GlassModel.Row warn = new GlassModel.Row(GlassModel.Row.Kind.CHOICE, "usage_pace_sensitivity_ui");
                warn.title = "Fast-usage warnings";
                warn.entries = new String[] {"Off", "Relaxed", "Balanced", "Sensitive"};
                warn.selected = 2;
                warn.enabled = usagePace;
                dash.rows.add(warn);
                p.sections.add(dash);
                GlassModel.Section danger = new GlassModel.Section(null);
                GlassModel.Row clear = new GlassModel.Row(GlassModel.Row.Kind.ACTION, "clear_history");
                clear.title = "Clear local history";
                clear.destructive = true;
                danger.rows.add(clear);
                p.sections.add(danger);
                return p;
            }
            case "x:priority_meters":
                return metersPage();
            case "x:add_account":
                return addAccount();
            case "x:signin":
                return signIn();
            case "x:history":
                return history();
            case "x:tabs":
                return tabsPage();
            case "x:provider":
                return providerPage();
            case "x:about": {
                GlassModel.Page p = new GlassModel.Page(id, "About");
                p.actions.add(new GlassModel.Action("GitHub", "github", false, () -> { }));
                p.actions.add(new GlassModel.Action("App info", "info", false, () -> { }));
                GlassModel.Section app = new GlassModel.Section(null);
                app.rows.add(link("about_app", "Codex Meter", "info", "#007aff", null));
                p.sections.add(app);
                return p;
            }
            case "x:widget":
                return widgetPage();
            case "x:update": {
                GlassModel.Page p = new GlassModel.Page(id, "App update");
                p.onRefresh = () -> {
                    refreshes++;
                    changed();
                };
                GlassModel.Section s = new GlassModel.Section(null);
                s.rows.add(link("history", "Release history", "clock", "#8e8e93", null));
                p.sections.add(s);
                return p;
            }
            default: {
                GlassModel.Page p = new GlassModel.Page(id, id);
                return p;
            }
        }
    }

    @Override
    public void toggle(String page, String key, boolean on) {
        if ("usage_pace_enabled_ui".equals(key)) usagePace = on;
        if ("refresh_on_launch".equals(key)) refreshOnLaunch = on;
        if ("theme_system_ui".equals(key)) systemTheme = on;
        if ("material_you".equals(key)) materialYou = on;
        changed();
    }

    @Override
    public void choose(String page, String key, int index) {
        if ("app_design_ui".equals(key)) design = index;
        if ("refresh_schedule_ui".equals(key)) schedule = index;
        changed();
    }

    @Override
    public void press(String page, String key) {
        if ("clear_history".equals(key)) {
            GlassModel.Dialog d = new GlassModel.Dialog();
            d.title = "Clear local history?";
            d.message = "This removes the usage history saved on this device. Your account is not changed.";
            d.buttons.add(new GlassModel.Dialog.Button("Cancel", GlassModel.Dialog.CANCEL, null));
            d.buttons.add(new GlassModel.Dialog.Button("Clear", GlassModel.Dialog.DESTRUCTIVE, null));
            d.onClose = () -> {
                dialog = null;
                changed();
            };
            dialog = d;
            dialogScreen = CodexGlass.SETTINGS;
            changed();
        }
    }

    @Override
    public void closeSettings() {
    }

    @Override
    public Nav takeNav() {
        Nav n = nav;
        nav = null;
        return n;
    }

    Nav nav;
    Runnable onSettings;
    boolean noEdit;

    void setNoEdit(boolean on) {
        noEdit = on;
        changed();
    }

    void navigate(Nav n) {
        nav = n;
        changed();
    }

    @Override
    public GlassModel.Dialog dialog(String screen) {
        return screen.equals(dialogScreen) ? dialog : null;
    }

    private final List<String> tabOrder = new ArrayList<>(Arrays.asList("ChatGPT", "Claude", "Grok", "Copilot"));
    private int tap;
    private double opacity = 0.5;

    private GlassModel.Page addAccount() {
        GlassModel.Page p = new GlassModel.Page("x:add_account", "Add account");
        p.intro = "Choose a service to connect. Each one gets its own tab on the dashboard.";
        GlassModel.Section search = new GlassModel.Section(null);
        GlassModel.Row field = new GlassModel.Row(GlassModel.Row.Kind.FIELD, "search");
        field.hint = "Search providers";
        field.value = "";
        search.rows.add(field);
        p.sections.add(search);
        GlassModel.Section tested = new GlassModel.Section(null);
        addAccountRows(tested, new String[][] {
                {"cursor", "Grok", "Weekly limit or SuperGrok credits · Grok Build or xAI sign-in", null},
                {"codex", "OpenCode", "5-hour, weekly and monthly limits, daily free reset · OpenCode sign-in", null}});
        p.sections.add(tested);
        GlassModel.Section untested = new GlassModel.Section("Untested");
        untested.footer = "These haven't been checked against a real account yet, so their numbers may be off.";
        addAccountRows(untested, new String[][] {
                {"copilot", "Copilot", "Monthly premium requests and chat · GitHub sign-in", null},
                {"claude_code", "Kimi Code", "5-hour and weekly limits · Kimi sign-in", null},
                {"codex", "Devin", "Daily and weekly quota · Devin session", null}});
        p.sections.add(untested);
        return p;
    }

    private static void addAccountRows(GlassModel.Section section, String[][] rows) {
        for (String[] r : rows) {
            GlassModel.Row row = new GlassModel.Row(GlassModel.Row.Kind.LINK, r[1]);
            row.title = r[1];
            row.summary = r[2];
            row.icon = "provider_" + r[0];
            row.plainIcon = true;
            row.tag = r[3];
            row.onPress = () -> { };
            section.rows.add(row);
        }
    }

    private GlassModel.Page signIn() {
        GlassModel.Page p = new GlassModel.Page("x:signin", "Copilot");
        GlassModel.Section hero = new GlassModel.Section(null);
        GlassModel.Row head = new GlassModel.Row(GlassModel.Row.Kind.INFO, "hero");
        head.title = "Connect Copilot";
        head.summary = "Monthly premium requests and chat";
        head.icon = "provider_copilot";
        head.plainIcon = true;
        hero.rows.add(head);
        GlassModel.Row how = new GlassModel.Row(GlassModel.Row.Kind.TEXT, "how");
        how.summary = "Codex Meter shows a short code. Enter it on GitHub’s sign-in page and approve; "
                + "this screen finishes on its own.";
        hero.rows.add(how);
        p.sections.add(hero);
        GlassModel.Section code = new GlassModel.Section(null);
        GlassModel.Row c = new GlassModel.Row(GlassModel.Row.Kind.CODE, "code");
        c.title = "Your code";
        c.value = "8F2K-QX4T";
        c.summary = "Waiting for you to enter it…";
        code.rows.add(c);
        p.sections.add(code);
        GlassModel.Section actions = new GlassModel.Section(null);
        GlassModel.Row open = new GlassModel.Row(GlassModel.Row.Kind.BUTTON, "open");
        open.title = "Copy code and open GitHub";
        open.onPress = () -> { };
        actions.rows.add(open);
        GlassModel.Row cancel = new GlassModel.Row(GlassModel.Row.Kind.ACTION, "cancel");
        cancel.title = "Cancel";
        cancel.onPress = () -> { };
        actions.rows.add(cancel);
        p.sections.add(actions);
        GlassModel.Section key = new GlassModel.Section("Or use an API key");
        GlassModel.Row field = new GlassModel.Row(GlassModel.Row.Kind.FIELD, "key");
        field.hint = "Paste your Copilot key";
        field.value = "";
        field.secret = true;
        field.onPress = () -> { };
        key.rows.add(field);
        p.sections.add(key);
        GlassModel.Section privacy = new GlassModel.Section(null);
        privacy.footer = "Sign-in details are encrypted with Android Keystore and only sent to GitHub.";
        p.sections.add(privacy);
        return p;
    }

    private GlassModel.Page history() {
        GlassModel.Page p = new GlassModel.Page("x:history", "Usage history");
        GlassModel.Action highlights = new GlassModel.Action("Highlights", "sliders", false, () -> { });
        highlights.menu = new ArrayList<>();
        highlights.menu.add(GlassModel.MenuItem.header("Show on this page"));
        for (String label : HIGHLIGHTS) {
            highlights.menu.add(new GlassModel.MenuItem(label, null, !hiddenHighlights.contains(label), () -> {
                if (!hiddenHighlights.remove(label)) {
                    hiddenHighlights.add(label);
                }
                changed();
            }));
        }
        p.actions.add(highlights);
        GlassModel.Section pick = new GlassModel.Section(null);
        GlassModel.Row seg = new GlassModel.Row(GlassModel.Row.Kind.SEGMENTED, "window");
        seg.entries = new String[] {"Weekly", "5-hour"};
        seg.selected = 0;
        seg.onChoose = i -> { };
        pick.rows.add(seg);
        p.sections.add(pick);
        GlassModel.Card chart = new GlassModel.Card(GlassModel.Card.Kind.CHART);
        chart.title = "Weekly window";
        GlassModel.Chart c = new GlassModel.Chart();
        c.legend = true;
        c.current = new double[] {0, 0, 0.1, 6, 0.2, 14, 0.3, 19, 0.42, 31, 0.55, 38};
        c.previous.add(new double[] {0, 0, 0.2, 10, 0.5, 40, 0.8, 70, 1, 82});
        c.previous.add(new double[] {0, 0, 0.3, 22, 0.6, 51, 1, 96});
        c.projection = new double[] {0.55, 38, 1, 71};
        c.windows.add(new Object[] {"Current window", "38% used · avg 0.4%/h", -1});
        c.windows.add(new Object[] {"Oct 20 – Oct 27", "96% used · avg 0.6%/h", 1});
        c.windows.add(new Object[] {"Oct 13 – Oct 20", "82% used · avg 0.5%/h", 0});
        chart.chart = c;
        GlassModel.Card stats = new GlassModel.Card(GlassModel.Card.Kind.STATS);
        stats.title = "Insights";
        stats.stats.add(new String[] {"Vs. earlier windows", "4 pts behind"});
        stats.stats.add(new String[] {"Runs out", "in 9 days"});
        stats.stats.add(new String[] {"Average window", "89% used"});
        GlassModel.Section week = new GlassModel.Section(null);
        week.cards.add(chart);
        week.cards.add(stats);
        p.sections.add(week);
        return p;
    }

    private GlassModel.Page tabsPage() {
        GlassModel.Page p = new GlassModel.Page("x:tabs", "Providers");
        GlassModel.Section list = new GlassModel.Section("On your dashboard");
        String[] ids = {"codex", "claude_code", "cursor", "copilot"};
        String[] accounts = {null, null, null, "Not signed in"};
        List<String> names = Arrays.asList("ChatGPT", "Claude", "Grok", "Copilot");
        for (String name : tabOrder) {
            int i = names.indexOf(name);
            GlassModel.Row r = new GlassModel.Row(GlassModel.Row.Kind.SWITCH_LINK, name);
            r.title = name;
            r.summary = accounts[i];
            r.icon = "provider_" + ids[i];
            r.plainIcon = true;
            r.checked = !"Copilot".equals(name);
            r.onPress = () -> navigate(new Nav(false, "x:provider"));
            list.rows.add(r);
        }
        list.onMove = (from, to) -> {
            tabOrder.add(to, tabOrder.remove(from));
            moves++;
            changed();
        };
        p.sections.add(list);
        GlassModel.Section add = new GlassModel.Section(null);
        GlassModel.Row a = new GlassModel.Row(GlassModel.Row.Kind.ACTION, "account_add");
        a.title = "Add account";
        a.icon = "plus";
        a.plainIcon = true;
        a.color = "#34c759";
        a.onPress = () -> { };
        add.rows.add(a);
        p.sections.add(add);
        return p;
    }

    private GlassModel.Page providerPage() {
        GlassModel.Page p = new GlassModel.Page("x:provider", "ChatGPT");
        GlassModel.Section account = new GlassModel.Section("Account");
        GlassModel.Row who = new GlassModel.Row(GlassModel.Row.Kind.INFO, "who");
        who.title = "Signed in as";
        who.value = "you@example.com";
        account.rows.add(who);
        GlassModel.Row plan = new GlassModel.Row(GlassModel.Row.Kind.INFO, "plan");
        plan.title = "Plan";
        plan.value = "Pro";
        account.rows.add(plan);
        p.sections.add(account);
        GlassModel.Section dashboard = new GlassModel.Section("Dashboard");
        GlassModel.Row show = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "show");
        show.title = "Show on dashboard";
        show.checked = true;
        dashboard.rows.add(show);
        GlassModel.Row cards = new GlassModel.Row(GlassModel.Row.Kind.LINK, "cards");
        cards.title = "Arrange cards";
        cards.onPress = () -> { };
        dashboard.rows.add(cards);
        p.sections.add(dashboard);
        GlassModel.Section resets = new GlassModel.Section("Reset credits");
        GlassModel.Row saved = new GlassModel.Row(GlassModel.Row.Kind.LINK, "saved_resets");
        saved.title = "Saved resets";
        saved.onPress = () -> { };
        resets.rows.add(saved);
        p.sections.add(resets);
        GlassModel.Section out = new GlassModel.Section(null);
        GlassModel.Row signOut = new GlassModel.Row(GlassModel.Row.Kind.ACTION, "sign_out");
        signOut.title = "Sign out";
        signOut.destructive = true;
        signOut.onPress = () -> { };
        out.rows.add(signOut);
        out.footer = "Removes this account's tokens and cached usage from this device. Other accounts stay "
                + "signed in.";
        p.sections.add(out);
        return p;
    }

    private static byte[] widgetPreview() {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(720, 200,
                java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x5b6cff), 720, 200,
                new java.awt.Color(0xff7aa8)));
        g.fillRect(0, 0, 720, 200);
        g.setColor(new java.awt.Color(255, 255, 255, 190));
        g.fillRoundRect(360 - 166, 28, 332, 144, 56, 56);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(img, "png", out);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    private GlassModel.Page widgetPage() {
        GlassModel.Page p = new GlassModel.Page("x:widget", "Customize widget");
        p.actions.add(new GlassModel.Action("Save", null, true, () -> { }));
        GlassModel.Section top = new GlassModel.Section(null);
        GlassModel.Row preview = new GlassModel.Row(GlassModel.Row.Kind.IMAGE, "preview");
        preview.title = "";
        preview.image = widgetPreview();
        preview.imageHeight = 200;
        preview.imageFill = true;
        top.rows.add(preview);
        p.sections.add(top);
        GlassModel.Section look = new GlassModel.Section("Appearance");
        GlassModel.Row bg = new GlassModel.Row(GlassModel.Row.Kind.SWITCH, "bg");
        bg.title = "Background";
        bg.checked = true;
        look.rows.add(bg);
        GlassModel.Row slider = new GlassModel.Row(GlassModel.Row.Kind.SLIDER, "opacity");
        slider.title = "Opacity";
        slider.steps = 3;
        slider.fraction = opacity;
        slider.onSlide = v -> {
            opacity = v;
            changed();
        };
        look.rows.add(slider);
        GlassModel.Row theme = new GlassModel.Row(GlassModel.Row.Kind.CHOICE, "theme");
        theme.title = "Theme";
        theme.entries = new String[] {"Match app", "Light", "Dark"};
        theme.selected = 0;
        look.rows.add(theme);
        p.sections.add(look);
        GlassModel.Section tapSection = new GlassModel.Section("Widget tap action");
        String[] labels = {"Open Codex Meter", "Refresh usage", "Use reset if available"};
        for (int i = 0; i < labels.length; i++) {
            int which = i;
            GlassModel.Row r = new GlassModel.Row(GlassModel.Row.Kind.RADIO, "tap" + i);
            r.title = labels[i];
            r.checked = i == tap;
            r.onPress = () -> {
                tap = which;
                changed();
            };
            tapSection.rows.add(r);
        }
        p.sections.add(tapSection);
        GlassModel.Section save = new GlassModel.Section(null);
        GlassModel.Row button = new GlassModel.Row(GlassModel.Row.Kind.BUTTON, "use");
        button.title = "Use 1 reset";
        save.rows.add(button);
        p.sections.add(save);
        return p;
    }

    void showAmount(String screen) {
        GlassModel.Dialog d = new GlassModel.Dialog();
        d.title = "Add reminder time";
        d.message = "Notify me this long before each available reset credit expires.";
        GlassModel.Amount a = new GlassModel.Amount();
        a.value = 2;
        a.units = new String[] {"Minutes", "Hours", "Days", "Weeks"};
        a.unit = 1;
        d.amount = a;
        d.buttons.add(new GlassModel.Dialog.Button("Cancel", GlassModel.Dialog.CANCEL, null));
        d.buttons.add(new GlassModel.Dialog.Button("Add", GlassModel.Dialog.PROMINENT, null));
        dialog = d;
        dialogScreen = screen;
        changed();
    }
}
