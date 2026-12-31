package dev.bennett.codexmeter.glass;

import static com.benitbuhner.glasse.kit.GlassMenuKit.GlassMenu;
import static com.benitbuhner.glasse.kit.Kit.Anim;
import static com.benitbuhner.glasse.kit.Kit.Box;
import static com.benitbuhner.glasse.kit.Kit.Draw;
import static com.benitbuhner.glasse.kit.Kit.EdgeFade;
import static com.benitbuhner.glasse.kit.Kit.GlassButton;
import static com.benitbuhner.glasse.kit.Kit.GlassScrollView;
import static com.benitbuhner.glasse.kit.Kit.GlassSegmented;
import static com.benitbuhner.glasse.kit.Kit.GlassSwitch;
import static com.benitbuhner.glasse.kit.Kit.GlassTabBar;
import static com.benitbuhner.glasse.kit.Kit.GlassSlider;
import static com.benitbuhner.glasse.kit.Kit.Icon;
import static com.benitbuhner.glasse.kit.Kit.Img;
import static com.benitbuhner.glasse.kit.Kit.Row;
import static com.benitbuhner.glasse.kit.Kit.Stack;
import static com.benitbuhner.glasse.kit.Kit.Text;
import static com.benitbuhner.glasse.kit.KitMore.GlassSheet;
import static com.benitbuhner.glasse.kit.KitMore.Presence;
import static com.benitbuhner.glasse.kit.KitControls.ActivityIndicator;
import static com.benitbuhner.glasse.kit.KitControls.ProgressBar;
import static com.benitbuhner.glasse.kit.KitControls.TextFieldRow;
import static com.benitbuhner.glasse.kit.KitPresent.GlassActionSheet;
import static com.benitbuhner.glasse.kit.KitPopup.GlassPopupMenu;
import static com.benitbuhner.glasse.kit.KitLists.SwipeRow;
import static com.benitbuhner.glasse.kit.KitUi.GlassAlert;
import static com.benitbuhner.glasse.kit.KitUi.GlassNavBar;
import static com.benitbuhner.glasse.kit.KitUi.GlassSearchField;
import static com.benitbuhner.glasse.kit.KitUi.LargeTitle;
import static com.benitbuhner.glasse.kit.KitUi.ListPad;
import static com.benitbuhner.glasse.kit.KitUi.ListRow;
import static com.benitbuhner.glasse.kit.KitLists.ReorderList;
import static com.benitbuhner.glasse.kit.KitUi.ListSection;
import static com.benitbuhner.glasse.kit.KitUi.Page;
import static com.benitbuhner.glasse.kit.Adaptive.DuoRail;
import static com.benitbuhner.glasse.kit.Adaptive.Inset;

import com.benitbuhner.glasse.kit.AlertAction;
import com.benitbuhner.glasse.ui.Haptic;
import com.benitbuhner.glasse.ui.Host;
import com.benitbuhner.glasse.ui.RailButton;
import com.benitbuhner.glasse.ui.TabView;
import com.benitbuhner.glasse.kit.BoxDraw;
import com.benitbuhner.glasse.kit.Comp;
import com.benitbuhner.glasse.core.GlassStyles;
import com.benitbuhner.glasse.kit.El;
import com.benitbuhner.glasse.kit.KTheme;
import com.benitbuhner.glasse.kit.Kit;
import com.benitbuhner.glasse.kit.KitScreen;
import com.benitbuhner.glasse.kit.NodeDraw;
import com.benitbuhner.glasse.kit.KitLists;
import com.benitbuhner.glasse.kit.KitMore;
import com.benitbuhner.glasse.kit.KitPresent;
import com.benitbuhner.glasse.kit.OnBool;
import com.benitbuhner.glasse.kit.OnInt;
import com.benitbuhner.glasse.kit.OnNum;
import com.benitbuhner.glasse.kit.OnScroll;
import com.benitbuhner.glasse.kit.OnStr;
import com.benitbuhner.glasse.kit.P;
import com.benitbuhner.glasse.kit.PopupItem;
import com.benitbuhner.glasse.kit.R;
import com.benitbuhner.glasse.kit.Ref;
import com.benitbuhner.glasse.kit.State;
import com.benitbuhner.glasse.core.Clock;
import com.benitbuhner.glasse.core.Ticker;
import com.benitbuhner.glasse.kit.TopTab;
import com.benitbuhner.glasse.port.Sk;
import com.benitbuhner.glasse.ui.Env;
import com.benitbuhner.glasse.ui.MenuItem;
import com.benitbuhner.glasse.ui.Screen;
import com.benitbuhner.glasse.ui.Tab;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

public final class CodexGlass {
    private CodexGlass() {}

    public static final String ACCENT = "#007aff";
    public static final String DASHBOARD = "dashboard";
    public static final String SETTINGS = "settings";
    private static final String ROOT = "root";
    private static final String MORE = "more";
    private static final String CHOICE = "choice:";
    private static final Unit U = Unit.INSTANCE;
    static final double READABLE_W = 720;

    static final double PAST_TITLE = 40;
    static final double UNDER_BAR = 1;

    static final double SLIDER_INSET = 14;

    static double readablePad(double width) {
        return Math.max(16, Math.round((width - READABLE_W) / 2));
    }

    public static final String DUO_OFF = "off";
    public static final String DUO_WIDE = "wide";
    public static final String DUO_ALWAYS = "always";
    private static volatile String duoMode = DUO_WIDE;

    public static void setDuoMode(String mode) {
        duoMode = DUO_OFF.equals(mode) || DUO_ALWAYS.equals(mode) ? mode : DUO_WIDE;
    }

    public static String duoMode() {
        return duoMode;
    }

    static boolean wide(double w, double h) {
        return w >= 600 && Math.min(w, h) >= 500;
    }

    static double rail(KTheme t) {
        return railWidth(t.W, t.H);
    }

    static double railWidth(double w, double h) {
        String mode = duoMode;
        boolean on = DUO_ALWAYS.equals(mode) || DUO_WIDE.equals(mode) && wide(w, h);
        return on ? Kit.railW("duo-open") : 0;
    }

    static final double RAIL_TAB = com.benitbuhner.glasse.ui.RailTabView.IH;
    private static final double RAIL_BUTTON = 44;
    private static final double RAIL_GAP = 10;

    private static double buttonsHeight(int buttons) {
        return buttons <= 0 ? 0 : buttons * RAIL_BUTTON + (buttons - 1) * RAIL_GAP;
    }

    public static final String HAPTICS_OFF = "off";
    public static final String HAPTICS_LIGHT = "light";
    public static final String HAPTICS_STRONG = "strong";

    static {
        setHaptics(HAPTICS_LIGHT);
    }

    public static void setHaptics(String level) {
        com.benitbuhner.glasse.ui.Haptics.setEnabled(!HAPTICS_OFF.equals(level));
        TabView.setTICK(HAPTICS_STRONG.equals(level) ? Haptic.RIGID : Haptic.LIGHT);
    }

    public static void attach(Host host) {
        shared = true;
        synchronized (BARS) {
            BARS.put(host.env, new HashMap<>());
        }
        host.overlay = new RailOverlay(host);
    }

    /**
     * One screen's top bar buttons, held by the host's overlay instead of the screen's own nav bar. The
     * overlay never slides with a page, so going between Home and Settings the buttons stay where they
     * are and change the way the glass does everywhere else: the leaving ones blur out in place, Back
     * materializes at the leading end, and buttons both screens have are simply kept.
     */
    static final class TopBar {
        final Runnable back;
        final List<El> trailing;

        TopBar(Runnable back, List<El> trailing) {
            this.back = back;
            this.trailing = trailing;
        }
    }

    /** The launcher screen's slot in a host's shared bar; an opened screen uses its app name. */
    static final String LAUNCHER = "launcher";

    /**
     * The screens' top bar buttons live in the host overlay, so they stay put while Home and Settings morph.
     * Off in 2.9.0-alpha.52 only: the overlay then took no touches outside the bar, so its ··· menu froze.
     * Glassé's overlay now takes every touch while one of its menus or popups is up (Glasse#184), and
     * BarMenuSettingsTest opens, closes and picks from the menu through the overlay on every tab.
     */
    static boolean SHARED_BAR = true;

    private static final Map<Env, Map<String, TopBar>> BARS = new java.util.WeakHashMap<>();

    /** Whether this screen's host has the overlay that draws its top bar buttons (the app does; bare test screens don't). */
    static boolean sharesBar(Env env) {
        synchronized (BARS) {
            return BARS.containsKey(env);
        }
    }

    /** Hands a screen's buttons to its host's overlay; false when the screen has to draw them itself. */
    static boolean publishBar(Env env, String slot, Runnable back, List<El> trailing) {
        if (!SHARED_BAR) {
            return false;
        }
        synchronized (BARS) {
            Map<String, TopBar> bars = BARS.get(env);
            if (bars == null) {
                return false;
            }
            bars.put(slot, new TopBar(back, trailing));
        }
        RailOverlay.changed();
        return true;
    }

    static TopBar bar(Env env, String slot) {
        synchronized (BARS) {
            Map<String, TopBar> bars = BARS.get(env);
            return bars == null ? null : bars.get(slot);
        }
    }

    static final class RailState {
        final List<RailButton> buttons;
        final List<TopTab> tabs;
        final String value;
        final OnStr onChange;
        final OnStr onReselect;

        RailState(List<RailButton> buttons, List<TopTab> tabs, String value, OnStr onChange) {
            this(buttons, tabs, value, onChange, null);
        }

        RailState(List<RailButton> buttons, List<TopTab> tabs, String value, OnStr onChange, OnStr onReselect) {
            this.buttons = buttons;
            this.tabs = tabs;
            this.value = value;
            this.onChange = onChange;
            this.onReselect = onReselect;
        }
    }

    static boolean shared;
    static volatile RailState dashboardRail;
    static volatile RailState settingsRail;

    static final String LEAD = "lead";

    static final double RAIL_PAD = 16;

    static double railTop(double h, double top, double bottom, int buttons, int tabs) {
        double tabsTop = h - bottom - 8 - (tabs * RAIL_TAB + 8);
        double room = tabsTop - 16 - buttonsHeight(buttons);
        return Math.max(top + 12, Math.min(top + RAIL_PAD, room));
    }

    static int railTabsFit(double h, double top, double bottom, int buttons) {
        double room = h - bottom - 8 - 8 - (top + RAIL_PAD) - buttonsHeight(buttons) - 16;
        return Math.max(2, (int) Math.floor(room / RAIL_TAB));
    }

    static El duoColumn(KTheme t, double rail, int buttons, int tabs, P props) {
        KTheme column = t.with(t.W, null, rail);
        double top = railTop(t.H, t.T, t.B, buttons, tabs);
        return R.h(Kit.ThemeCtx.Provider, P.of("key", "duo-rail", "value", column),
                DuoRail(props.with("accent", ACCENT, "top", top)));
    }

    public static Screen dashboard(Env env, GlassSource source) {
        GlassIcons.register();
        Comp app = p -> R.h(DashboardApp, p.with("src", source));
        return Kit.makeKitScreen(env, app, ACCENT);
    }

    public static Screen settings(Env env, GlassSource source) {
        GlassIcons.register();
        Comp app = p -> R.h(SettingsApp, p.with("src", source));
        return Kit.makeKitScreen(env, app, ACCENT);
    }

    public static Screen page(Env env, GlassSource source, String start) {
        GlassIcons.register();
        Comp app = p -> R.h(SettingsApp, p.with("src", source, "start", start));
        return Kit.makeKitScreen(env, app, ACCENT);
    }

    public static Screen whatsNew(Env env, GlassModel.Intro intro) {
        GlassIcons.register();
        Comp app = p -> R.h(WhatsNewPage, p.with("intro", intro));
        return Kit.makeKitScreen(env, app, ACCENT);
    }

    static final double INTRO_BUTTON_H = 52;

    private static final Comp WhatsNewPage = p -> {
        KTheme t = Kit.useTheme();
        GlassModel.Intro intro = p.g("intro");
        double[] bg = t.pal.pageRGB;
        List<Object> body = new ArrayList<>();
        body.add(Box(P.of("align", "center", "mb", 22),
                intro.logo == null ? null : Img(P.of("src", GlassImages.of(intro.logo),
                        "w", 96, "h", 96, "r", 96 * 0.225))));
        body.add(Text(P.of("size", 34, "weight", 700, "ls", -1.19, "lh", 39, "lines", 3,
                "align", "center", "ml", 12, "mr", 12, "mb", 34, "color", t.pal.label), intro.title));
        for (int i = 0; i < intro.features.size(); i++) {
            GlassModel.Row f = intro.features.get(i);
            body.add(Row(P.of("key", "f" + i, "align", "start", "gap", 16, "ml", 8, "mr", 8, "mb", 24),
                    Box(P.of("w", 40, "align", "center", "mt", 2),
                            Icon(P.of("name", f.icon, "size", 30, "color", f.color != null ? f.color : t.accent))),
                    Box(P.of("flex", 1),
                            Text(P.of("size", 17, "weight", 600, "ls", -0.41, "lines", 2,
                                    "color", t.pal.label), f.title),
                            f.summary == null ? null : Text(P.of("size", 15, "ls", -0.24, "lh", 20,
                                    "lines", 4, "mt", 2, "color", t.pal.label2), f.summary))));
        }
        double bottom = t.B + 16 + INTRO_BUTTON_H + 16;
        double width = Math.min(t.W - 2 * 24, 420);
        return Box(P.of("fill", true, "bg", t.pal.bg),
                GlassScrollView(P.of("padT", t.T + 56, "padX", Math.max(24, Math.round((t.W - 520) / 2)),
                        "tail", bottom + 8), body.toArray()),
                EdgeFade(P.of("edge", "top", "h", t.T + 28, "color", bg)),
                Box(P.of("abs", true, "left", 0, "w", t.W, "top", 0, "h", t.T, "bg", t.pal.bg)),
                EdgeFade(P.of("edge", "bottom", "h", bottom + 36, "color", bg)),
                Box(P.of("abs", true, "left", 0, "w", t.W, "top", t.H - bottom, "h", bottom, "bg", t.pal.bg)),
                Box(P.of("abs", true, "left", Math.round((t.W - width) / 2), "w", width,
                                "top", t.H - t.B - 16 - INTRO_BUTTON_H),
                        GlassButton(P.of("key", "done", "w", width, "h", INTRO_BUTTON_H, "r", INTRO_BUTTON_H / 2,
                                "variant", "filled", "fillColor", t.accent, "color", "#fff",
                                "label", intro.button, "onPress", intro.onDone))));
    };

    private static int useSource(KitScreen kit, GlassSource src, boolean settings) {
        State<Integer> version = R.useState(0);
        R.useEffect(R.deps(src), () -> {
            Runnable off = src.subscribe(() -> {
                if (settings && !src.settingsActive()) {
                    return;
                }
                version.update(v -> v + 1);
                kit.scene.env.wake.invoke();
            });
            return () -> {
                off.run();
                return U;
            };
        });
        return version.get();
    }

    private static final Comp DashboardApp = props -> {
        KitScreen kit = props.g("kit");
        GlassSource src = props.g("src");
        KTheme t = Kit.useTheme();
        int version = useSource(kit, src, false);
        State<Boolean> past = R.useState(false);
        State<Boolean> min = R.useState(false);
        State<Boolean> more = R.useState(false);
        State<Boolean> morePast = R.useState(false);
        State<Boolean> editing = R.useState(false);
        State<Boolean> editPast = R.useState(false);
        State<Boolean> under = R.useState(false);
        State<Boolean> moreUnder = R.useState(false);
        State<Boolean> editUnder = R.useState(false);
        OnScroll onEditScroll = R.useMemo(R.deps(), () -> (OnScroll) (y, s) -> {
            editPast.set(y > 46);
            editUnder.set(y > UNDER_BAR);
        });
        OnScroll onMoreScroll = R.useMemo(R.deps(), () -> (OnScroll) (y, s) -> {
            morePast.set(y > PAST_TITLE);
            moreUnder.set(y > UNDER_BAR);
            min.set(s.minimized);
        });
        OnScroll onScroll = R.useMemo(R.deps(), () -> (OnScroll) (y, s) -> {
            past.set(y > PAST_TITLE);
            under.set(y > UNDER_BAR);
            min.set(s.minimized);
        });

        List<GlassModel.Tab> tabs = R.useMemo(R.deps(version), src::tabs);
        String selected = src.selectedTab();
        R.useEffectRun(R.deps(selected), () -> {
            past.set(false);
            under.set(false);
            min.set(false);
            editing.set(false);
        });
        GlassModel.Dashboard d = R.useMemo(R.deps(version, selected), src::dashboard);
        GlassModel.Section sections = R.useMemo(R.deps(version, selected), src::editSections);
        boolean edit = editing.get() && sections != null;
        Runnable toggleEdit = R.useMemo(R.deps(), () -> (Runnable) () -> {
            editPast.set(false);
            editUnder.set(false);
            editing.update(e -> !e);
        });
        KitMore.useBackHandler(edit, () -> editing.set(false));

        double rail = rail(t);
        int railButtonCount = buttons(src.menu()) + (sections != null ? 1 : 0);
        int fit = rail > 0 ? railTabsFit(t.H, t.T, t.B, railButtonCount) : 4;
        if (rail > 0 && tabs.size() > fit && !more.get() && indexOf(tabs, src.selectedTab()) >= fit - 1) {
            fit = railTabsFit(t.H, t.T, t.B, railButtonCount + 1);
        }
        boolean showsMore = tabs.size() > fit;
        int own = showsMore ? fit - 1 : tabs.size();
        List<Tab> kitTabs = new ArrayList<>();
        StringBuilder tabKey = new StringBuilder("tabs");
        for (int i = 0; i < own; i++) {
            GlassModel.Tab tab = tabs.get(i);
            kitTabs.add(new Tab(tab.id, tab.label, tab.icon));
            tabKey.append('|').append(tab.id);
        }
        if (showsMore) {
            kitTabs.add(new Tab(MORE, "More", "more"));
            tabKey.append("|more");
        }
        int index = indexOf(tabs, selected);
        boolean pushed = showsMore && !more.get() && index >= own;
        boolean moreRoot = showsMore && more.get();
        boolean onMore = moreRoot || pushed;
        String value = onMore ? MORE : selected;
        R.useEffectRun(R.deps(onMore), () -> {
            morePast.set(false);
            moreUnder.set(false);
        });

        boolean hasEdit = sections != null && !moreRoot;
        List<GlassSource.MenuEntry> menu = moreRoot ? withoutAccounts(src.menu()) : src.menu();
        boolean fold = foldsMenu(pushed, moreRoot, hasEdit, edit, menu, moreRoot ? "More" : d.title, t.W);
        List<El> trailing = R.useMemo(R.deps(version, selected, edit, hasEdit, fold, moreRoot), () -> {
            List<El> out = new ArrayList<>();
            if (hasEdit) {
                out.add(edit
                        ? GlassButton(P.of("key", "edit", "id", "edit", "icon", "check", "w", 44, "h", 44,
                                "glass", GlassStyles.tinted(t.accent, 0.92), "color", "#ffffff", "onPress", toggleEdit))
                        : GlassButton(P.of("key", "edit", "id", "edit", "label", "Edit", "h", 44, "padX", 14,
                                "onPress", toggleEdit)));
            }
            if (fold) {
                List<GlassModel.MenuItem> items = foldedItems(menu);
                out.add(pullDown(new GlassModel.Action("More", "ellipsis", false, null), items));
                return out;
            }
            if (!edit || !hasEdit) {
                for (GlassSource.MenuEntry entry : menu) {
                    if (entry != null && entry.menu != null) {
                        out.add(pullDown(new GlassModel.Action(entry.label, entry.icon, false, entry.onSelect),
                                entry.menu));
                    } else if (entry != null) {
                        out.add(GlassButton(P.of("key", "b:" + entry.label, "id", "b:" + entry.icon,
                                "icon", entry.icon, "onPress", entry.onSelect)));
                    }
                }
            }
            return out;
        });

        List<Object> cards = R.useMemo(R.deps(d, t), () -> {
            List<Object> out = new ArrayList<>();
            for (int i = 0; i < d.cards.size(); i++) {
                out.add(card(d.cards.get(i), t, "c" + i));
            }
            return out;
        });
        List<Object> body = new ArrayList<>(cards.size() + 1);
        body.add(largeTitle(d.title, 18.0, past.get()));
        body.addAll(cards);

        double[] bg = t.pal.groupedRGB;
        boolean fade = moreRoot ? morePast.get() : edit ? editPast.get() : past.get();
        boolean edge = moreRoot ? moreUnder.get() : edit ? editUnder.get() : under.get();
        String barTitle = moreRoot ? "More" : d.title;
        List<GlassModel.Tab> rest = showsMore ? tabs.subList(own, tabs.size()) : Collections.<GlassModel.Tab>emptyList();
        OnStr pickTab = id -> {
            if (MORE.equals(id)) {
                more.set(true);
            } else {
                more.set(false);
                src.selectTab(id);
            }
        };
        Runnable popMore = () -> {
            editing.set(false);
            more.set(true);
        };
        Runnable back = () -> {
            if (!kit.back()) {
                popMore.run();
            }
        };
        OnStr reselect = id -> {
            if (MORE.equals(id) && pushed) {
                back.run();
            }
        };
        OnStr pickFromMore = id -> {
            past.set(false);
            under.set(false);
            min.set(false);
            more.set(false);
            src.selectTab(id);
        };
        double pageW = rail > 0 ? t.W - rail : t.W;
        double tail = rail > 0 ? 110 : 150;
        El page = GlassScrollView(P.of("key", "page:" + selected, "padT", t.T + 64, "padX", readablePad(pageW),
                "tail", tail, "onScroll", onScroll, "onRefresh", (Runnable) src::refresh,
                "refreshing", src.refreshing()), body.toArray());
        if (onMore) {
            List<El> stackPages = new ArrayList<>();
            stackPages.add(Box(P.of("key", "more-list", "fill", true),
                    GlassScrollView(P.of("key", "more-scroll", "padT", t.T + 64, "padX", readablePad(pageW),
                                    "tail", tail, "onScroll", onMoreScroll),
                            largeTitle("More", 18.0, morePast.get()),
                            moreList(rest, t, pickFromMore))));
            if (pushed) {
                stackPages.add(Box(P.of("key", "more:" + selected, "fill", true), page));
            }
            page = Stack(P.of("key", "more-stack", "onPop", popMore, "bg", t.pal.grouped), stackPages);
        }
        El edits = moreRoot ? null : editLayer(sections, edit, d.title, t, pageW, tail, onEditScroll, editPast.get());
        if (rail > 0) {
            List<TopTab> railTabs = new ArrayList<>();
            for (Tab tab : kitTabs) {
                railTabs.add(new TopTab(tab.id, tab.label, tab.icon));
            }
            List<RailButton> railButtons = new ArrayList<>();
            if (pushed) {
                railButtons.add(new RailButton("b:back", "back", back, false));
            }
            if (hasEdit) {
                railButtons.add(new RailButton("edit", edit ? "check" : "squarePencil", toggleEdit, edit));
            }
            for (GlassSource.MenuEntry entry : menu) {
                if (entry != null && !(edit && hasEdit)) {
                    boolean lead = "gearshape".equals(entry.icon);
                    railButtons.add(new RailButton(lead ? LEAD : "b:" + entry.icon, entry.icon, entry.onSelect, false));
                }
            }
            if (shared) {
                dashboardRail = new RailState(railButtons, railTabs.size() >= 2 ? railTabs : null, value, pickTab, reselect);
                RailOverlay.changed();
            }
            return Box(P.of("fill", true, "bg", t.pal.grouped),
                    Inset(P.of("key", "duo-page", "right", rail),
                            page,
                            edits,
                            EdgeFade(P.of("edge", "top", "h", t.T + 92, "color", bg, "shown", edge)),
                            EdgeFade(P.of("edge", "top", "h", t.T + 56, "color", bg, "shown", edge)),
                            EdgeFade(P.of("edge", "bottom", "h", t.B + 40, "color", bg)),
                            GlassNavBar(P.of("key", navKey(t) + ":duo", "title", barTitle,
                                    "titleVisible", fade))),
                    shared ? null : duoColumn(t, rail, railButtons.size(), railTabs.size() >= 2 ? railTabs.size() : 0,
                            P.of("buttons", railButtons,
                            "tabs", railTabs.size() >= 2 ? railTabs : null,
                            "value", value, "onChange", pickTab, "onReselect", reselect)),
                    R.h(CodexGlass.DialogLayer, P.of("src", src, "screen", DASHBOARD, "v", version)));
        }
        boolean barShared = publishBar(kit.scene.env, LAUNCHER, pushed ? back : null, trailing);
        return Box(P.of("fill", true, "bg", t.pal.grouped),
                page,
                edits,
                EdgeFade(P.of("edge", "top", "h", t.T + 92, "color", bg, "shown", edge)),
                EdgeFade(P.of("edge", "top", "h", t.T + 56, "color", bg, "shown", edge)),
                EdgeFade(P.of("edge", "bottom", "h", t.B + 110, "color", bg)),
                GlassNavBar(P.of("key", navKey(t), "title", barTitle,
                        "titleVisible", fade && navTitleShows(barTitle, trailingWidth(hasEdit, edit, fold, menu), pushed, t.W),
                        "trailing", barShared ? null : trailing, "onBack", barShared || !pushed ? null : back)
                        .with(navTitleInsets(barTitle, trailingWidth(hasEdit, edit, fold, menu), pushed, t.W))),
                kitTabs.size() >= 2 ? GlassTabBar(P.of(
                        "key", tabKey.toString(),
                        "tabs", kitTabs,
                        "value", value,
                        "onChange", pickTab,
                        "onReselect", reselect,
                        "minimized", min.get(),
                        "onExpand", (Runnable) () -> min.set(false))) : null,
                R.h(CodexGlass.DialogLayer, P.of("src", src, "screen", DASHBOARD, "v", version)));
    };

    private static El editLayer(GlassModel.Section sections, boolean visible, String title, KTheme t,
            double width, double tail, OnScroll onScroll, boolean past) {
        if (sections == null) {
            return null;
        }
        List<String> items = new ArrayList<>();
        Map<String, GlassModel.Row> byKey = new HashMap<>();
        for (int i = 0; i < sections.rows.size(); i++) {
            GlassModel.Row r = sections.rows.get(i);
            String k = r.key != null && !byKey.containsKey(r.key) ? r.key : "row" + i;
            items.add(k);
            byKey.put(k, r);
        }
        GlassModel.Mover mover = sections.onMove;
        return Presence(P.of("key", "edit-layer", "visible", visible, "abs", true, "left", 0, "top", 0,
                        "w", width, "h", t.H, "from", P.of("opacity", 0, "scale", 1.0), "k", 300, "d", 34),
                Box(P.of("fill", true, "bg", t.pal.grouped),
                        GlassScrollView(P.of("key", "edit-list", "padT", t.T + 64, "padX", readablePad(width),
                                        "tail", tail, "onScroll", onScroll),
                                largeTitle(title, 6.0, past),
                                Text(P.of("size", 15, "lh", 20, "lines", 4, "ml", 4, "mr", 4, "mb", 22,
                                        "color", t.pal.label2), sections.header),
                                sections.action == null ? null : ListSection(P.of("key", "edit-action"),
                                        Collections.singletonList(row(sections.action, null, null, null, t))),
                                R.h(EditList, P.of("key", "edit-sections", "footer", sections.footer,
                                        "items", items, "rowH", EDIT_ROW_H, "inset", 52,
                                        "onMove", mover == null ? null : (KitLists.OnMove) mover::move,
                                        "renderRow", (KitLists.RenderRow) (k, i) -> editRow(byKey.get(k), t))))));
    }

    private static final Comp EditList = p -> {
        State<Boolean> armed = R.useState(false);
        R.useEffectRun(R.deps(), () -> armed.set(true));
        return ReorderList(p.with("editing", armed.get()));
    };

    static final double EDIT_ROW_H = 60;

    private static El editRow(GlassModel.Row r, KTheme t) {
        if (r == null) {
            return null;
        }
        boolean on = r.checked;
        Runnable flip = () -> {
            com.benitbuhner.glasse.ui.Haptics.selection();
            if (r.onToggle != null) {
                r.onToggle.on(!on);
            }
        };
        El check = on
                ? Box(P.of("key", "on", "w", 24, "h", 24, "r", 12, "bg", t.accent, "align", "center", "justify", "center"),
                        Icon(P.of("name", "check", "size", 14, "color", "#fff")))
                : Box(P.of("key", "off", "w", 24, "h", 24, "r", 12, "bg", t.pal.label3, "align", "center",
                        "justify", "center"),
                        Box(P.of("w", 21, "h", 21, "r", 10.5, "bg", t.pal.cell)));
        return Row(P.of("flex", 1, "h", EDIT_ROW_H, "gap", 16, "align", "center", "onPress", flip),
                check,
                Box(P.of("flex", 1),
                        Text(P.of("size", 17, "ls", -0.34, "lines", 1,
                                "color", on ? t.pal.label : t.pal.label2), r.title),
                        r.summary == null ? null : Text(P.of("size", 13, "ls", -0.08, "lines", 1, "mt", 1,
                                "color", t.pal.label2), r.summary)));
    }

    private static El pullDown(GlassModel.Action a) {
        return pullDown(a, a.menu);
    }

    private static El pullDown(GlassModel.Action a, List<GlassModel.MenuItem> items) {
        List<MenuItem> rows = new ArrayList<>();
        for (GlassModel.MenuItem item : items) {
            if (item == null) {
                rows.add(null);
            } else if (item.header) {
                rows.add(new MenuItem(item.label, null, false, null, null, null, false, false, true));
            } else {
                rows.add(new MenuItem(item.label, item.icon, false, item.onSelect, item.checked, item.subtitle,
                        false, item.keepOpen));
            }
        }
        return GlassMenu(P.of("key", "a:" + a.label, "id", "a:" + a.label, "icon", a.icon != null ? a.icon : "ellipsis",
                "width", 280, "items", rows));
    }

    private static int buttons(List<GlassSource.MenuEntry> menu) {
        int n = 0;
        for (GlassSource.MenuEntry entry : menu) {
            if (entry != null) {
                n++;
            }
        }
        return n;
    }

    private static int indexOf(List<GlassModel.Tab> tabs, String id) {
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id.equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static El moreList(List<GlassModel.Tab> rest, KTheme t, OnStr pick) {
        List<El> rows = new ArrayList<>();
        for (GlassModel.Tab tab : rest) {
            rows.add(ListRow(P.of("key", tab.id, "label", tab.label, "chevron", true,
                    "onPress", (Runnable) () -> pick.on(tab.id),
                    "leading", Box(P.of("w", 30, "h", 30, "align", "center", "justify", "center"),
                            Icon(P.of("name", tab.icon, "size", 22, "color", t.pal.label))))));
        }
        return ListSection(P.of("key", "more-rows"), rows);
    }

    private static El card(GlassModel.Card c, KTheme t, String key) {
        switch (c.kind) {
            case METER:
                return R.h(WaveMeter, P.of("key", key, "card", c, "theme", t));
            case CAROUSEL:
                return carousel(c, t, key);
            case BALANCE:
                return ListSection(P.of("key", key, "header", c.title, "footer", c.detail),
                        ListRow(P.of("h", balanceHeight(c.summary), "icon", c.icon, "color", tile(c.color),
                                "label", twoLine(c.value, c.summary, t))));
            case LINK:
                return ListSection(P.of("key", key, "footer", c.summary),
                        ListRow(P.of("icon", c.icon, "color", tile(c.color), "label", c.title, "value", c.value,
                                "chevron", c.onPress != null, "onPress", c.onPress)));
            case HISTORY:
                if (c.chart != null) {
                    return GlassChart.card(c, key);
                }
                return ListSection(P.of("key", key, "footer", c.summary),
                        ListRow(P.of("icon", "chart", "color", tile(c.color), "label", c.title,
                                "value", c.value, "chevron", c.onPress != null, "onPress", c.onPress)));
            case UPDATE:
                return ListSection(P.of("key", key),
                        ListPad(P.of("padY", 18),
                                Text(P.of("size", 17, "weight", 600, "ls", -0.34, "lh", 22, "lines", 2,
                                        "color", t.pal.label), c.title),
                                c.summary != null ? Text(P.of("size", 15, "ls", -0.15, "lh", 20, "lines", 8,
                                        "mt", 4, "color", c.warning ? red(t) : t.pal.label2), c.summary) : null,
                                c.detail != null ? Text(P.of("size", 13, "lh", 17.55, "lines", 8, "mt", 8,
                                        "color", t.pal.label2), c.detail) : null,
                                c.button != null ? Box(P.of("mt", 16, "opacity", c.buttonEnabled ? 1.0 : 0.4,
                                                "pointerEvents", c.buttonEnabled ? null : "none"),
                                        GlassButton(P.of("variant", "filled", "label", c.button, "h", 50, "r", 25,
                                                "fillColor", t.accent, "color", "#fff", "onPress", c.onPress)))
                                        : null,
                                c.progress >= 0 ? bar(Math.min(1, c.progress), t.accent, t.pal.fill, 14) : null,
                                c.value != null ? Text(P.of("size", 13, "lh", 17.55, "lines", 4, "mt", 10,
                                        "color", c.fast ? red(t) : t.pal.label2), c.value) : null));
            case CHART:
                return GlassChart.card(c, key);
            case STATS:
                return stats(c, t, key);
            case NOTE:
                return ListSection(P.of("key", key, "header", c.detail),
                        ListPad(P.of("padY", 14),
                                c.title != null ? Text(P.of("size", 17, "weight", 600, "lines", 2, "mb", 6,
                                        "color", t.pal.label), c.title) : null,
                                Text(P.of("size", 15, "lh", 20, "lines", 40, "color", t.pal.label2),
                                        c.summary == null ? "" : c.summary)));
            case HEADING:
                return Text(P.of("key", key, "size", 13, "ls", -0.08, "lines", 1, "ml", 16, "mr", 16,
                        "mt", 6, "mb", 7, "color", t.pal.label2), c.title);
            case SIGN_IN:
                return Box(P.of("key", key, "align", "center", "padT", 24, "padX", 8),
                        Box(P.of("w", 72, "h", 72, "r", 18, "bg", tile(c.color), "align", "center",
                                "justify", "center", "mb", 18),
                                Icon(P.of("name", c.icon, "size", 44, "color", "#fff"))),
                        Text(P.of("size", 22, "weight", 700, "ls", -0.55, "lh", 28, "lines", 2,
                                "align", "center", "color", t.pal.label), c.title),
                        Text(P.of("size", 15, "ls", -0.15, "lh", 20.25, "lines", 8, "mt", 8,
                                "align", "center", "color", t.pal.label2), c.summary),
                        GlassButton(P.of("mt", 26, "alignSelf", "stretch", "h", 50, "r", 25,
                                "variant", "filled", "label", c.button, "fillColor", t.accent,
                                "color", "#fff", "onPress", c.onPress)));
            case ERROR:
                return Text(P.of("key", key, "size", 15, "lh", 20, "lines", 6, "ml", 16, "mr", 16, "mb", 18,
                        "color", "dark".equals(t.scheme) ? "#ff453a" : "#ff3b30"), c.title);
            case MESSAGE:
            default:
                return Text(P.of("key", key, "size", 15, "lh", 20, "lines", 6, "align", "center",
                        "mt", 24, "ml", 24, "mr", 24, "mb", 18, "color", t.pal.label2), c.title);
        }
    }

    private static final Comp DismissRow = p -> {
        KTheme t = Kit.useTheme();
        State<Boolean> confirm = R.useState(false);
        Runnable dismiss = (Runnable) p.get("dismiss");
        Runnable dismissAll = (Runnable) p.get("dismissAll");
        double h = p.d("h", 66.0);
        List<PopupItem> items = new ArrayList<>();
        items.add(new PopupItem("Dismiss").icon("xmark").deletesRow(true).onSelect(dismiss));
        if (dismissAll != null) {
            items.add(new PopupItem("Dismiss all").icon("trash").destructive(true).onSelect(() -> confirm.set(true)));
        }
        String section = p.s("section");
        int count = p.i("count");
        El sheet = dismissAll == null ? null : GlassActionSheet(P.of("open", confirm.get(),
                "onClose", (Runnable) () -> confirm.set(false),
                "message", "All " + count + (section != null ? " in " + section : "") + " will be dismissed for good.",
                "actions", java.util.Arrays.asList(
                        new KitPresent.SheetAction("Dismiss All", "destructive", dismissAll),
                        new KitPresent.SheetAction("Cancel", "cancel", null))));
        return Box(P.of(),
                SwipeRow(P.of("h", h, "actionLabel", "Dismiss", "onDelete", dismiss, "contextMenu", items),
                        Box(P.of("flex", 1, "gap", 2),
                                Text(P.of("size", 17, "ls", -0.34, "lh", 22, "lines", 1, "color", t.pal.label), p.s("title")),
                                Text(P.of("size", 13, "lh", 16.5, "lines", 1, "color", t.pal.label2), p.s("value")))),
                sheet);
    };

    private static El stats(GlassModel.Card c, KTheme t, String key) {
        List<El> rows = new ArrayList<>();
        int n = c.stats.size() + (c.onPress != null ? 1 : 0);
        for (int i = 0; i < c.stats.size(); i++) {
            String[] stat = c.stats.get(i);
            Runnable dismiss = i < c.statDismiss.size() ? c.statDismiss.get(i) : null;
            String id = i < c.statIds.size() ? c.statIds.get(i) : null;
            String title = stat[0];
            String value = stat.length > 1 ? stat[1] : "";
            El row;
            if (dismiss != null) {
                double h = 66;
                row = R.h(DismissRow, P.of("key", id != null ? "d:" + id : "s" + i + ":" + title, "h", h, "title", title, "value", value,
                        "dismiss", dismiss, "dismissAll", c.dismissAll, "count", c.statDismiss.size(),
                        "section", c.title != null ? c.title : c.detail));
            } else {
                Runnable press = i < c.statPress.size() ? c.statPress.get(i) : null;
                if (press != null) {
                    row = ListRow(P.of("key", "s" + i, "h", 60, "chevron", true, "onPress", press,
                            "label", twoLine(title, value, t)));
                } else {
                    double h = title.length() + value.length() > 36 ? 66 : 52;
                    row = ListRow(P.of("key", "s" + i, "h", h,
                                    "label", Text(P.of("size", 17, "ls", -0.34, "lines", 2, "color", t.pal.label), title)),
                            Text(P.of("size", 17, "ls", -0.34, "lines", 1, "color", t.pal.label2), value));
                }
            }
            rows.add(withHairline(row, i > 0, t, id != null ? "r:" + id : "r" + i + ":" + title));
        }
        if (c.onPress != null) {
            rows.add(withHairline(ListRow(P.of("key", "press", "label", c.value != null ? c.value : "More",
                    "chevron", true, "onPress", c.onPress)), n > 1, t, "press"));
        }
        String header = c.title != null ? c.title : c.detail;
        String footer = c.summary;
        return Box(P.of("key", key, "mb", 22),
                header != null && !header.isEmpty() ? Text(P.of("size", 13, "weight", 500, "ls", 0.26, "ml", 16,
                        "mb", 7, "color", t.pal.label2), header) : null,
                Box(P.of("bg", t.pal.cell, "r", 22, "clip", true), rows),
                footer != null && !footer.isEmpty() ? Text(P.of("size", 13, "lh", 17.55, "lines", 6, "ml", 16,
                        "mr", 16, "mt", 8, "color", t.pal.label2), footer) : null);
    }

    private static El withHairline(El row, boolean line, KTheme t, String key) {
        if (!line) {
            return Box(P.of("key", key), row);
        }
        return Box(P.of("key", key), row,
                Draw(P.of("abs", true, "left", 16, "right", 0, "top", 0, "h", 1, "pointerEvents", "none",
                        "color", t.pal.sep, "draw", (NodeDraw) (cv, w, h, nd, ax, ay) ->
                                cv.drawRect(org.jetbrains.skia.Rect.makeXYWH(0f, 0f, (float) w, 0.5f),
                                        Sk.paint(Sk.color(nd.props.s("color")))))));
    }

    /**
     * A usage window, with One UI's wave card behind it: the card fills from the left to what's
     * left, and the fill's edge ripples (WaveEdge), calm, or fast and spiky when usage is
     * accelerated, exactly as One UI's card does, in Liquid Glass's own colors. Still when Android
     * asks for reduced motion.
     */
    private static final Comp WaveMeter = p -> {
        GlassModel.Card c = (GlassModel.Card) p.get("card");
        KTheme t = (KTheme) p.get("theme");
        boolean still = c.still;
        boolean fast = c.fast;
        State<Float> phase = R.useState(0f);
        R.useEffect(R.deps(still, fast), () -> {
            if (still) {
                return () -> U;
            }
            Function0<Unit> stop = Ticker.tick(dt -> {
                phase.set(WaveEdge.phaseAt((long) Clock.now(), fast));
                return true;
            });
            return () -> {
                stop.invoke();
                return U;
            };
        });
        return meter(c, t, p.s("key"), phase.get());
    };

    /** An iPhone system color in its dark-mode tone, as iOS switches them. */
    private static String iosAccent(String color, boolean dark) {
        if (color == null) {
            return dark ? "#0a84ff" : "#007aff";
        }
        if (!dark) {
            return color;
        }
        switch (color) {
            case "#00c7be": return "#63e6e2";
            case "#5856d6": return "#5e5ce6";
            case "#007aff": return "#0a84ff";
            default: return color;
        }
    }

    /** A color at a share of its opacity. */
    private static float[] alpha(String hex, double share) {
        float[] rgba = Sk.color(hex).clone();
        rgba[3] = (float) (rgba[3] * share);
        return rgba;
    }

    static final double SHELF_GAP = 12;
    static final double SHELF_PAD = 16;

    /**
     * Apple Music's shelf, as Glassé's Music demo draws it: a bold header with a chevron (opens the Pinned page),
     * then compact tiles side by side that scroll freely and run out under both screen edges.
     */
    private static El carousel(GlassModel.Card c, KTheme t, String key) {
        double pad = readablePad(t.W);
        double inner = Math.min(t.W - 2 * pad, READABLE_W);
        double w = Math.max(150, Math.min(200, Math.floor((inner - SHELF_GAP) / 2.3)));
        List<Object> kids = new ArrayList<>();
        for (int i = 0; i < c.items.size(); i++) {
            kids.add(tile(c.items.get(i), t, key + "t" + i, w));
        }
        return Box(P.of("key", key, "mb", 22),
                Row(P.of("gap", 4, "align", "center", "mb", 12, "ml", 4, "onPress", c.onPress),
                        Text(P.of("size", 22, "weight", 700, "ls", -0.66, "lh", 28.6, "color", t.pal.label), c.title),
                        c.onPress != null ? Icon(P.of("name", "chevronRight", "size", 16, "color", t.pal.label3)) : null),
                GlassScrollView(P.of("horizontal", true, "ml", -pad, "mr", -pad, "padL", pad, "padR", pad,
                        "gap", SHELF_GAP, "align", "start"), kids.toArray()));
    }

    /** One pinned meter as a shelf tile: provider and window, the percent left, its bar, and when it resets. */
    private static El tile(GlassModel.Card c, KTheme t, String key, double w) {
        boolean dark = "dark".equals(t.scheme);
        String fill = c.remaining <= 0.1 ? (dark ? "#ff453a" : "#ff3b30")
                : c.remaining <= 0.25 ? (dark ? "#ff9f0a" : "#ff9500")
                : (dark ? "#30d158" : "#34c759");
        String title = c.title == null ? "" : c.title;
        int dot = title.indexOf(" · ");
        String provider = dot > 0 ? title.substring(0, dot) : title;
        String window = dot > 0 ? title.substring(dot + 3) : "";
        String note = c.surplus ? "Surplus to burn" : c.fast ? (c.summary != null ? c.summary : "Running out early")
                : c.detail;
        String noteColor = c.surplus ? (dark ? "#30d158" : "#248a3d") : c.fast ? (dark ? "#ff9f0a" : "#c93400")
                : t.pal.label2;
        return Box(P.of("key", key, "w", w, "r", 22, "bg", t.pal.cell, "padX", 14, "padT", 14, "padB", 14),
                Row(P.of("gap", 8, "align", "center"),
                        Box(P.of("w", 24, "h", 24, "r", 7, "bg", tile(c.color), "align", "center", "justify", "center"),
                                Icon(P.of("name", c.icon, "size", 15, "color", "#fff"))),
                        Text(P.of("flex", 1, "size", 15, "weight", 600, "ls", -0.2, "lines", 1, "color", t.pal.label),
                                provider)),
                Text(P.of("size", 13, "lines", 1, "mt", 8, "color", t.pal.label2), window),
                Row(P.of("mt", 2, "align", "end", "gap", 4),
                        Text(P.of("size", 28, "weight", 700, "ls", -0.9, "lh", 32, "tabular", true, "color", t.pal.label),
                                c.value),
                        Text(P.of("size", 15, "mb", 3, "color", t.pal.label2), "left")),
                ProgressBar(P.of("mt", 10, "h", 6, "value", Math.max(0, Math.min(1, c.remaining)), "color", fill)),
                note != null ? Text(P.of("size", 13, "lines", 1, "mt", 10, "color", noteColor), note) : null);
    }

    private static El meter(GlassModel.Card c, KTheme t, String key, float phase) {
        boolean dark = "dark".equals(t.scheme);
        String warn = c.surplus ? (dark ? "#30d158" : "#248a3d") : dark ? "#ff9f0a" : "#c93400";
        boolean tinted = c.fast || c.surplus;
        double v = Math.max(0, Math.min(1, c.remaining));
        boolean pace = c.pace != null && !c.pace.isEmpty();
        boolean fast = c.fast;
        // The iPhone app's colors: the card's accent (orange when usage is accelerated) over a
        // track of that accent at 16%, as the iPhone ring draws it, with the fill strong enough to
        // read as the meter while the text on it stays legible.
        String accent = fast ? (dark ? "#ff9f0a" : "#ff9500") : iosAccent(c.color, dark);
        float[] waveFill = alpha(accent, dark ? 0.62 : 0.55);
        float[] waveTrack = alpha(accent, 0.16);
        BoxDraw wave = (cv, w, h) -> {
            {
                cv.drawRect(org.jetbrains.skia.Rect.makeXYWH(0f, 0f, (float) w, (float) h), Sk.paint(waveTrack));
            }
            if (v <= 0) {
                return;
            }
            float edge = (float) (w * v);
            float hh = (float) h;
            StringBuilder d = new StringBuilder("M 0 0 L ").append(edge).append(" 0 ");
            {
                // reduced motion keeps the wave's shape, just without moving it
                int steps = WaveEdge.steps(fast);
                for (int i = 1; i <= steps; i++) {
                    d.append("L ").append(WaveEdge.x(edge, i, hh, phase, 0f, fast, 1f)).append(' ')
                            .append(WaveEdge.y(i, hh, fast)).append(' ');
                }
            }
            d.append("L 0 ").append(hh).append(" Z");
            org.jetbrains.skia.Path path = Sk.INSTANCE.svg(d.toString());
            if (path != null) {
                cv.drawPath(path, Sk.paint(waveFill));
            }
        };
        return ListSection(P.of("key", key),
                Box(P.of("padY", 16, "padX", 16, "draw", wave, "v", v, "ph", phase),
                        Row(P.of("gap", 10),
                                Box(P.of("w", 30, "h", 30, "r", 8, "bg", tile(c.color), "align", "center",
                                        "justify", "center"),
                                        Icon(P.of("name", c.icon, "size", 19, "color", "#fff"))),
                                Text(P.of("flex", 1, "size", 17, "weight", 600, "ls", -0.34, "lines", 1,
                                        "color", t.pal.label), c.title),
                                c.detail != null ? Text(P.of("size", 15, "ls", -0.2, "lines", 1,
                                        "color", t.pal.label2), c.detail) : null),
                        Row(P.of("mt", 12, "align", "end", "gap", 6),
                                Text(P.of("size", 34, "weight", 700, "ls", -1.19, "lh", 38.08, "tabular", true,
                                        "color", t.pal.label), c.value),
                                Text(P.of("flex", 1, "size", 17, "ls", -0.34, "mb", 5, "color", t.pal.label2),
                                        "left")),
                        pace ? Row(P.of("mt", 14, "gap", 8, "align", "center"),
                                Icon(P.of("name", c.surplus ? "flame" : c.fast ? "bolt" : "waveform", "size", 15,
                                        "color", tinted ? warn : t.pal.label2)),
                                Text(P.of("flex", 1, "size", 15, "ls", -0.2, "lines", 1,
                                        "color", tinted ? warn : t.pal.label2), c.paceLabel),
                                Text(P.of("size", 15, "weight", 600, "ls", -0.2, "lines", 1, "tabular", true,
                                        "color", tinted ? warn : t.pal.label), c.pace)) : null,
                        !pace && c.summary != null ? Text(P.of("size", 13, "lh", 17.55, "lines", 3, "mt", 10,
                                "color", c.fast ? warn : t.pal.label2), c.summary) : null));
    }

    private static String tile(String color) {
        return color != null ? color : ACCENT;
    }

    private static String red(KTheme t) {
        return "dark".equals(t.scheme) ? "#ff453a" : "#ff3b30";
    }

    private static El bar(double v, String fill, String track, double mt) {
        return Draw(P.of("h", 8, "mt", mt, "v", v, "fill", fill, "track", track,
                "draw", (NodeDraw) (cv, w, h, n, ax, ay) -> {
                    double r = h / 2;
                    cv.drawRRect(Sk.rrect(0, 0, w, h, r), Sk.paint(Sk.color(n.props.s("track"))));
                    double fw = Math.max(h, w * n.props.d("v", 0.0));
                    if (n.props.d("v", 0.0) > 0) {
                        cv.drawRRect(Sk.rrect(0, 0, fw, h, r), Sk.paint(Sk.color(n.props.s("fill"))));
                    }
                }));
    }

    private static Object tagged(GlassModel.Row r, KTheme t) {
        El title = Row(P.of("gap", 8, "align", "center"),
                Text(P.of("size", 17, "ls", -0.34, "lh", 22, "lines", 1, "color", t.pal.label), r.title),
                Box(P.of("h", 20, "r", 10, "padX", 8, "justify", "center", "bg", t.pal.fill),
                        Text(P.of("size", 12, "weight", 600, "lines", 1, "color", t.pal.label2), r.tag)));
        if (r.summary == null || r.summary.isEmpty()) {
            return Box(P.of("flex", 1), title);
        }
        return Box(P.of("flex", 1, "gap", 2), title,
                Text(P.of("size", 13, "lh", 16.5, "lines", 3, "color", t.pal.label2), r.summary));
    }

    private static Object twoLine(String title, String summary, KTheme t) {
        if (summary == null || summary.isEmpty()) {
            return title == null ? "" : title;
        }
        return Box(P.of("flex", 1, "gap", 2),
                Text(P.of("size", 17, "ls", -0.34, "lh", 22, "lines", 1, "color", t.pal.label), title),
                Text(P.of("size", 13, "lh", 16.5, "lines", 3, "color", t.pal.label2), summary));
    }

    private static final Comp SettingsApp = props -> {
        KitScreen kit = props.g("kit");
        GlassSource src = props.g("src");
        KTheme t = Kit.useTheme();
        int version = useSource(kit, src, true);
        String start = props.s("start");
        State<List<String>> stack = R.useState(Collections.singletonList(start != null ? start : ROOT));
        State<Boolean> past = R.useState(false);
        State<Boolean> under = R.useState(false);
        State<String> query = R.useState("");
        State<String> editing = R.useState("");
        Ref<Map<String, Double>> scrolled = R.useRef(new HashMap<>());
        Ref<String> shownTop = R.useRef(start != null ? start : ROOT);
        Ref<Map<String, OnScroll>> scrolls = R.useRef(new HashMap<>());
        OnStr push = R.useMemo(R.deps(), () -> (OnStr) id -> stack.update(s -> {
            List<String> n = new ArrayList<>(s);
            n.add(id);
            return n;
        }));
        Runnable pop = R.useMemo(R.deps(), () -> (Runnable) () -> stack.update(s ->
                s.size() <= 1 ? s : new ArrayList<>(s.subList(0, s.size() - 1))));
        List<String> pages = stack.get();
        String top = pages.get(pages.size() - 1);
        R.useEffectRun(R.deps(top), () -> {
            shownTop.current = top;
            Double y = scrolled.current.get(top);
            past.set(y != null && y > PAST_TITLE);
            under.set(y != null && y > UNDER_BAR);
            src.shown(top);
        });
        R.useEffectRun(R.deps(version), () -> {
            GlassSource.Nav nav = src.takeNav();
            if (nav == null) {
                return;
            }
            if (nav.reset) {
                query.set("");
            }
            if (nav.pop) {
                if (!kit.back()) {
                    src.closeSettings();
                }
                return;
            }
            stack.update(s -> {
                if (nav.reset && nav.alone && nav.page != null) {
                    return Collections.singletonList(nav.page);
                }
                List<String> n = new ArrayList<>(nav.reset ? Collections.singletonList(ROOT) : s);
                if (nav.page != null && !ROOT.equals(nav.page) && !nav.page.equals(n.get(n.size() - 1))) {
                    n.add(nav.page);
                }
                return n;
            });
        });
        Env env = kit.scene.env;
        boolean sub = pages.size() > 1 || !ROOT.equals(top);
        GlassModel.Page topPage = R.useMemo(R.deps(version, top), () -> top.startsWith(CHOICE) ? null : src.page(top));
        List<El> actions = new ArrayList<>();
        if (topPage != null && reorderable(topPage)) {
            boolean on = top.equals(editing.get());
            Runnable flip = () -> editing.set(on ? "" : top);
            actions.add(on
                    ? GlassButton(P.of("key", "edit", "id", "edit", "icon", "check", "w", 44, "h", 44,
                            "glass", GlassStyles.tinted(t.accent, 0.92), "color", "#ffffff", "onPress", flip))
                    : GlassButton(P.of("key", "edit", "id", "edit", "label", "Edit", "padX", 16, "onPress", flip)));
        }
        if (topPage != null) {
            for (GlassModel.Action a : topPage.actions) {
                actions.add(a.menu != null ? pullDown(a)
                        : a.icon != null
                        ? GlassButton(P.of("key", "a:" + a.label, "icon", a.icon, "onPress", a.onPress))
                        : GlassButton(P.of("key", "a:" + a.label, "label", a.label, "padX", 16,
                                "variant", a.prominent ? "filled" : null, "fillColor", a.prominent ? t.accent : null,
                                "color", a.prominent ? "#fff" : null, "onPress", a.onPress)));
            }
        }

        String navTitle = R.useMemo(R.deps(version, top), () -> {
            if (top.startsWith(CHOICE)) {
                GlassModel.Row choice = choiceRow(src, top);
                return choice == null ? "" : choice.title;
            }
            return topPage == null ? "" : topPage.title;
        });
        double labelsWidth = 0;
        if (topPage != null) {
            if (reorderable(topPage)) {
                labelsWidth += buttonWidth(top.equals(editing.get()) ? null : "Edit");
            }
            for (GlassModel.Action a : topPage.actions) {
                labelsWidth += buttonWidth(a.icon != null ? null : a.label);
            }
        }

        List<El> els = new ArrayList<>();
        for (String id : pages) {
            OnScroll onScroll = scrolls.current.computeIfAbsent(id, page -> (y, s) -> {
                scrolled.current.put(page, y);
                if (page.equals(shownTop.current)) {
                    past.set(y > PAST_TITLE);
                    under.set(y > UNDER_BAR);
                }
            });
            els.add(Box(P.of("key", id, "fill", true),
                    R.h(CodexGlass.SettingsPageMemo, P.of("id", id, "src", src, "v", version, "onScroll", onScroll,
                            "topPage", id.equals(top) ? topPage : null,
                            "past", id.equals(top) && past.get(),
                            "editing", id.equals(editing.get()),
                            "push", push, "query", ROOT.equals(id) ? query.get() : ""))));
        }
        double[] bg = t.pal.groupedRGB;
        Runnable back = () -> {
            if (!kit.back()) {
                if (start != null) {
                    src.closeSettings();
                } else {
                    env.getBack().invoke();
                }
            }
        };
        double rail = rail(t);
        if (rail > 0) {
            List<RailButton> railButtons = new ArrayList<>();
            railButtons.add(new RailButton(LEAD, "back", back, false));
            if (topPage != null && reorderable(topPage)) {
                boolean on = top.equals(editing.get());
                railButtons.add(new RailButton("edit", on ? "check" : "squarePencil",
                        () -> editing.set(on ? "" : top), on));
            }
            if (topPage != null) {
                for (GlassModel.Action a : topPage.actions) {
                    railButtons.add(new RailButton("a:" + a.label,
                            a.icon != null ? a.icon : a.prominent ? "check" : "more", a.onPress, a.prominent));
                }
            }
            if (shared) {
                settingsRail = new RailState(railButtons, null, null, null);
                RailOverlay.changed();
            }
            return Box(P.of("fill", true, "bg", t.pal.grouped),
                    Inset(P.of("key", "duo-page", "right", rail),
                            Stack(P.of("onPop", pop, "bg", t.pal.grouped), els),
                            EdgeFade(P.of("edge", "top", "h", t.T + 92, "color", bg, "shown", under.get())),
                            EdgeFade(P.of("edge", "top", "h", t.T + 56, "color", bg, "shown", under.get())),
                            EdgeFade(P.of("edge", "bottom", "h", t.B + 110, "color", bg)),
                            GlassNavBar(P.of("key", navKey(t) + ":duo", "title", navTitle, "titleVisible",
                                    past.get() && navTitleFits(navTitle, 0, false, t.W - rail))),
                            ROOT.equals(pages.get(0)) ? Anim(P.of("abs", true,
                                            "left", readablePad(t.W - rail), "right", readablePad(t.W - rail),
                                            "bottom", t.B + 14,
                                            "to", P.of("opacity", sub ? 0 : 1, "scale", sub ? 0.96 : 1),
                                            "pointerEvents", sub ? "none" : null),
                                    GlassSearchField(P.of("placeholder", "Search", "value", query.get(),
                                            "onChange", (OnStr) query::set))) : null),
                    shared ? null : duoColumn(t, rail, railButtons.size(), 0, P.of("buttons", railButtons)),
                    R.h(CodexGlass.DialogLayer, P.of("src", src, "screen", SETTINGS, "v", version)));
        }
        boolean barShared = publishBar(env, start != null ? LAUNCHER : SETTINGS, back,
                actions.isEmpty() ? null : actions);
        return Box(P.of("fill", true, "bg", t.pal.grouped),
                Stack(P.of("onPop", pop, "bg", t.pal.grouped), els),
                EdgeFade(P.of("edge", "top", "h", t.T + 92, "color", bg, "shown", under.get())),
                EdgeFade(P.of("edge", "top", "h", t.T + 56, "color", bg, "shown", under.get())),
                EdgeFade(P.of("edge", "bottom", "h", t.B + 110, "color", bg)),
                GlassNavBar(P.of("key", navKey(t), "title", navTitle, "titleVisible",
                        past.get() && navTitleFits(navTitle, labelsWidth, sub, t.W),
                        "trailing", barShared || actions.isEmpty() ? null : actions,
                        "onBack", barShared ? null : back)),
                ROOT.equals(pages.get(0)) ? Anim(P.of("abs", true, "left", 16, "right", 16, "bottom", t.B + 14,
                                "to", P.of("opacity", sub ? 0 : 1, "scale", sub ? 0.96 : 1),
                                "pointerEvents", sub ? "none" : null),
                        GlassSearchField(P.of("placeholder", "Search", "value", query.get(),
                                "onChange", (OnStr) query::set))) : null,
                R.h(CodexGlass.DialogLayer, P.of("src", src, "screen", SETTINGS, "v", version)));
    };

    static El largeTitle(String title, double mb, boolean past) {
        return Anim(P.of("key", "large-title", "to", P.of("opacity", past ? 0 : 1)), LargeTitle(title, mb));
    }

    static String navKey(com.benitbuhner.glasse.kit.KTheme t) {
        return "nav:" + Math.round(t.W) + ":" + Math.round(t.T);
    }

    static List<GlassSource.MenuEntry> withoutAccounts(List<GlassSource.MenuEntry> menu) {
        List<GlassSource.MenuEntry> out = new ArrayList<>();
        for (GlassSource.MenuEntry entry : menu) {
            if (entry != null && !"personCircle".equals(entry.icon)) {
                out.add(entry);
            }
        }
        return out;
    }

    static List<GlassModel.MenuItem> foldedItems(List<GlassSource.MenuEntry> menu) {
        List<GlassModel.MenuItem> items = new ArrayList<>();
        for (GlassSource.MenuEntry entry : menu) {
            if (entry == null) {
                continue;
            }
            if (!items.isEmpty() && items.get(items.size() - 1) != null) {
                items.add(null);
            }
            if (entry.menu != null) {
                items.add(GlassModel.MenuItem.header(entry.label));
                items.addAll(entry.menu);
            } else {
                items.add(new GlassModel.MenuItem(entry.label, entry.icon, null, entry.onSelect));
            }
        }
        return items;
    }

    static boolean foldsMenu(boolean pushed, boolean moreRoot, boolean hasEdit, boolean edit,
            List<GlassSource.MenuEntry> menu, String title, double width) {
        if (moreRoot || (edit && hasEdit)) {
            return false;
        }
        if (pushed) {
            return true;
        }
        for (GlassSource.MenuEntry entry : menu) {
            if (entry != null && entry.menu != null) {
                return true;
            }
        }
        return !navTitleFits(title, trailingWidth(hasEdit, false, false, menu), false, width);
    }

    static double trailingWidth(boolean hasEdit, boolean edit, boolean fold, List<GlassSource.MenuEntry> menu) {
        double w = hasEdit ? buttonWidth(edit ? null : "Edit") : 0;
        if (fold) {
            return w + buttonWidth(null);
        }
        if (!(edit && hasEdit)) {
            for (GlassSource.MenuEntry entry : menu) {
                if (entry != null) {
                    w += buttonWidth(null);
                }
            }
        }
        return w;
    }

    static final double TITLE_SIZE = 17;
    static final double TITLE_MIN_SIZE = 14;

    static P navTitleInsets(String title, double trailingWidth, boolean back, double width) {
        double lead = back ? 52 : 0;
        double side = Math.max(lead, trailingWidth);
        // Same inset on both sides, so the title stays centered on the screen however
        // many buttons sit beside it; a long title shrinks (or hides) instead of shifting.
        return P.of("titleL", Math.max(side, 8), "titleR", Math.max(side, 8),
                "titleSize", navTitleSize(title, trailingWidth, back, width));
    }

    static double navTitleSize(String title, double trailingWidth, boolean back, double width) {
        double room = centeredRoom(trailingWidth, back, width);
        double need = title == null ? 0 : title.length() * 9.5;
        if (need <= room) {
            return TITLE_SIZE;
        }
        return Math.max(TITLE_MIN_SIZE, Math.floor(TITLE_SIZE * room / need * 2) / 2);
    }

    static boolean navTitleShows(String title, double trailingWidth, boolean back, double width) {
        if (title == null || title.isEmpty()) {
            return true;
        }
        // Shrunk to the smallest size, a title that still overflows ends in "…" while
        // it stays centered; only a bar too tight for a few letters leaves it out.
        return centeredRoom(trailingWidth, back, width) >= 48;
    }

    /** Width a centered title may use: the gap between the wider side's buttons, mirrored. */
    static double centeredRoom(double trailingWidth, boolean back, double width) {
        return width - 2 * (16 + Math.max(back ? 52 : 0, trailingWidth) + 8);
    }

    static double buttonWidth(String label) {
        return (label == null ? 44 : Math.max(44, label.length() * 10.0 + 32)) + 8;
    }

    static boolean navTitleFits(String title, double trailingWidth, boolean back, double width) {
        if (title == null || title.isEmpty()) {
            return true;
        }
        double side = 16 + Math.max(back ? 52 : 0, trailingWidth) + 8;
        return title.length() * 9.5 / 2 <= width / 2 - side;
    }

    private static GlassModel.Row choiceRow(GlassSource src, String id) {
        String rest = id.substring(CHOICE.length());
        int split = rest.indexOf(':');
        if (split < 0) {
            return null;
        }
        return find(src.page(rest.substring(0, split)), rest.substring(split + 1));
    }

    private static GlassModel.Row find(GlassModel.Page page, String key) {
        if (page == null) {
            return null;
        }
        for (GlassModel.Section section : page.sections) {
            for (GlassModel.Row row : section.rows) {
                if (row.key != null && row.key.equals(key)) {
                    return row;
                }
            }
        }
        return null;
    }

    private static final com.benitbuhner.glasse.kit.Memo SettingsPageMemo;

    static {
        SettingsPageMemo = R.memo(p -> CodexGlass.SettingsPage.render(p));
    }

    private static final Comp SettingsPage = p -> {
        KTheme t = Kit.useTheme();
        GlassSource src = p.g("src");
        String id = p.s("id");
        OnStr push = p.g("push");
        boolean root = ROOT.equals(id);
        List<Object> body = new ArrayList<>();
        if (id.startsWith(CHOICE)) {
            String rest = id.substring(CHOICE.length());
            String pageId = rest.substring(0, Math.max(0, rest.indexOf(':')));
            GlassModel.Row row = choiceRow(src, id);
            body.add(largeTitle(row == null ? "" : row.title, 18.0, p.b("past")));
            if (row != null && row.entries != null) {
                List<El> rows = new ArrayList<>();
                for (int i = 0; i < row.entries.length; i++) {
                    int which = i;
                    rows.add(ListRow(P.of("key", "e" + i, "label", row.entries[i],
                                    "onPress", (Runnable) () -> {
                                        if (row.onChoose != null) {
                                            row.onChoose.on(which);
                                        } else {
                                            src.choose(pageId, row.key, which);
                                        }
                                    }),
                            i == row.selected ? Icon(P.of("name", "check", "size", 18, "color", t.accent)) : null));
                }
                body.add(ListSection(P.of("footer", row.summary), rows));
            }
            return Page(P.of("onScroll", p.get("onScroll"), "tail", 60, "maxW", READABLE_W), body);
        }
        GlassModel.Page current = p.g("topPage");
        GlassModel.Page page = current != null ? current : src.page(id);
        if (page == null) {
            return Page(P.of("onScroll", p.get("onScroll"), "maxW", READABLE_W));
        }
        body.add(largeTitle(page.title, page.intro != null ? 6.0 : 18.0, p.b("past")));
        if (page.intro != null) {
            body.add(Text(P.of("size", 15, "lh", 20, "lines", 12, "ml", 4, "mr", 4, "mb", 22,
                    "color", t.pal.label2), page.intro));
        }
        String query = p.s("query");
        if (root && query != null && !query.trim().isEmpty()) {
            body.add(searchResults(src, query.trim(), push, t));
        } else {
            for (int s = 0; s < page.sections.size(); s++) {
                El section = section(page.sections.get(s), id, src, push, t, "s" + s, p.b("editing"));
                if (section != null) {
                    body.add(section);
                }
            }
        }
        if (page.onRefresh != null) {
            return GlassScrollView(P.of("padT", t.T + 64, "padX", readablePad(t.W), "tail", root ? 110 : 60,
                    "onScroll", p.get("onScroll"), "onRefresh", page.onRefresh, "refreshing", page.refreshing),
                    body.toArray());
        }
        return Page(P.of("onScroll", p.get("onScroll"), "tail", root ? 110 : 60, "maxW", READABLE_W), body);
    };

    private static boolean reorderable(GlassModel.Page page) {
        if (!page.editButton) {
            return false;
        }
        for (GlassModel.Section section : page.sections) {
            if (section.onMove != null && section.rows.size() > 1) {
                return true;
            }
        }
        return false;
    }

    private static El section(GlassModel.Section section, String pageId, GlassSource src, OnStr push,
            KTheme t, String key, boolean editing) {
        if (!section.cards.isEmpty()) {
            List<El> cards = new ArrayList<>();
            for (int i = 0; i < section.cards.size(); i++) {
                cards.add(card(section.cards.get(i), t, key + "c" + i));
            }
            return Box(P.of("key", key), cards);
        }
        if (section.onMove != null && !section.rows.isEmpty()) {
            List<GlassModel.Row> list = section.rows;
            List<String> items = new ArrayList<>();
            Map<String, GlassModel.Row> byKey = new HashMap<>();
            double rowH = 52;
            for (int i = 0; i < list.size(); i++) {
                GlassModel.Row r = list.get(i);
                String k = r.key != null && !byKey.containsKey(r.key) ? r.key : "row" + i;
                items.add(k);
                byKey.put(k, r);
                rowH = Math.max(rowH, rowHeight(r));
            }
            GlassModel.Mover mover = section.onMove;
            return ReorderList(P.of("key", key, "header", section.header, "footer", section.footer,
                    "items", items, "editing", editing, "rowH", rowH, "inset", 58,
                    "onMove", (KitLists.OnMove) mover::move,
                    "renderRow", (KitLists.RenderRow) (k, i) -> reorderRow(byKey.get(k), pageId, src, t)));
        }
        List<El> rows = new ArrayList<>();
        for (GlassModel.Row row : section.rows) {
            rows.add(row(row, pageId, src, push, t, null));
        }
        if (rows.isEmpty() && section.footer == null) {
            return null;
        }
        if (rows.isEmpty()) {
            return Text(P.of("key", key, "size", 13, "lh", 17.55, "lines", 8, "ml", 16, "mr", 16, "mb", 22,
                    "color", t.pal.label2), section.footer);
        }
        return ListSection(P.of("key", key, "header", section.header, "footer", section.footer), rows);
    }

    private static El reorderRow(GlassModel.Row r, String pageId, GlassSource src, KTheme t) {
        if (r == null) {
            return null;
        }
        String icon = r.plainIcon || r.image != null ? null : r.icon;
        Object leading = icon != null
                ? Box(P.of("w", 30, "h", 30, "r", 30 * 0.225, "bg", r.color, "align", "center", "justify", "center"),
                        Icon(P.of("name", icon, "size", 20, "color", "#fff")))
                : leading(r, t);
        Object label = r.tag != null ? tagged(r, t) : twoLine(r.title, r.summary, t);
        if (label instanceof String) {
            label = Text(P.of("size", 17, "ls", -0.34, "lines", 1, "color", t.pal.label), label);
        }
        El trailing = null;
        if (r.kind == GlassModel.Row.Kind.SWITCH || r.kind == GlassModel.Row.Kind.SWITCH_LINK) {
            trailing = GlassSwitch(P.of("value", r.checked, "onChange", (OnBool) v -> {
                if (r.onToggle != null) {
                    r.onToggle.on(v);
                } else {
                    src.toggle(pageId, r.key, v);
                }
            }));
        } else if (r.value != null) {
            trailing = Text(P.of("size", 17, "ls", -0.34, "lines", 1, "color", t.pal.label2), r.value);
        }
        Runnable press = r.onPress;
        return Row(P.of("flex", 1, "gap", 12, "align", "center", "onPress", press),
                leading, Box(P.of("flex", 1), label), trailing,
                press != null ? Icon(P.of("name", "chevronRight", "size", 15, "color", t.pal.label3)) : null);
    }

    private static final Comp ChoiceRow = p -> {
        KTheme t = Kit.useTheme();
        GlassModel.Row r = p.g("r");
        OnInt choose = p.g("choose");
        State<Boolean> open = R.useState(false);
        List<PopupItem> items = new ArrayList<>();
        for (int i = 0; i < r.entries.length; i++) {
            int index = i;
            items.add(new PopupItem(r.entries[i]).checked(i == r.selected).onSelect(() -> choose.on(index)));
        }
        String value = r.selected >= 0 && r.selected < r.entries.length ? shortValue(r.entries[r.selected]) : null;
        return R.frag(
                ListRow(P.of("h", p.d("h", 52.0), "icon", p.s("icon"), "color", r.color, "label", p.get("label"),
                                "leading", p.get("leading"),
                                "onPress", r.enabled ? (Runnable) () -> open.set(true) : null),
                        Row(P.of("gap", 5, "align", "center", "ml", 8),
                                value != null ? Text(P.of("size", 17, "ls", -0.34, "lines", 1,
                                        "color", t.pal.label2), value) : null,
                                Icon(P.of("name", "chevronUpDown", "size", 15, "color", t.pal.label2)))),
                GlassPopupMenu(P.of("open", open.get(), "onClose", (Runnable) () -> open.set(false),
                        "items", items, "width", 280)));
    };

    private static El row(GlassModel.Row r, String pageId, GlassSource src, OnStr push, KTheme t) {
        return row(r, pageId, src, push, t, null);
    }

    private static El row(GlassModel.Row r, String pageId, GlassSource src, OnStr push, KTheme t, El extra) {
        String key = r.key != null ? r.key : r.title;
        double h = rowHeight(r);
        Object label = r.tag != null ? tagged(r, t) : twoLine(r.title, r.summary, t);
        OnBool toggle = v -> {
            if (r.onToggle != null) {
                r.onToggle.on(v);
            } else {
                src.toggle(pageId, r.key, v);
            }
        };
        OnInt choose = i -> {
            if (r.onChoose != null) {
                r.onChoose.on(i);
            } else {
                src.choose(pageId, r.key, i);
            }
        };
        Runnable press = () -> {
            if (r.onPress != null) {
                r.onPress.run();
            } else {
                src.press(pageId, r.key);
            }
        };
        String icon = r.plainIcon || r.image != null ? null : r.icon;
        Object leading = leading(r, t);
        El el;
        switch (r.kind) {
            case SWITCH:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "label", label,
                                "leading", leading),
                        GlassSwitch(P.of("value", r.checked, "onChange", toggle)), extra);
                break;
            case SWITCH_LINK:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "label", label,
                                "leading", leading, "onPress", open(r, pageId, src, push)),
                        GlassSwitch(P.of("value", r.checked, "onChange", toggle)),
                        Icon(P.of("name", "chevronRight", "size", 15, "color", t.pal.label3)));
                break;
            case BUTTON:
                el = ListPad(P.of("key", key, "padY", 12, "padX", 16),
                        GlassButton(P.of("variant", "filled", "label", r.title, "h", 50, "r", 25,
                                "fillColor", r.destructive ? null : t.accent,
                                "color", r.destructive ? red(t) : "#fff", "onPress", press)));
                break;
            case SLIDER:
                el = ListPad(P.of("key", key),
                        r.title.isEmpty() ? null : Row(P.of("mb", 6),
                                Text(P.of("flex", 1, "size", 17, "ls", -0.34, "lines", 1, "color", t.pal.label),
                                        r.title),
                                r.value != null ? Text(P.of("size", 17, "lines", 1, "color", t.pal.label2),
                                        r.value) : null),
                        Box(P.of("padX", SLIDER_INSET),
                                GlassSlider(P.of("value", r.fraction, "min", 0.0, "max", 1.0,
                                        "step", r.steps > 1 ? 1.0 / (r.steps - 1) : 0.0, "ticks", r.steps > 1,
                                        "onChange", (OnNum) v -> {
                                            if (r.onSlide != null) {
                                                r.onSlide.on(v);
                                            }
                                        }))));
                break;
            case IMAGE:
                el = r.imageFill
                        ? Img(P.of("key", key, "src", GlassImages.of(r.image), "h", r.imageHeight, "fit", "cover"))
                        : ListPad(P.of("key", key, "padY", 16),
                                Img(P.of("src", GlassImages.of(r.image), "h", r.imageHeight, "fit", "contain")));
                break;
            case FIELD: {
                OnStr typed = text -> {
                    if (r.onText != null) {
                        r.onText.on(text);
                    }
                };
                el = Row(P.of("key", key, "align", "center", "padR", r.onPress != null ? 12 : 0),
                        Box(P.of("flex", 1),
                                TextFieldRow(P.of("label", r.title.isEmpty() ? null : r.title,
                                        "value", r.value == null ? "" : r.value, "placeholder", r.hint,
                                        "secure", r.secret, "onChange", typed))),
                        r.onPress != null ? GlassButton(P.of("label", "Paste", "h", 34, "padX", 14,
                                "onPress", r.onPress)) : null);
                break;
            }
            case CODE:
                el = ListPad(P.of("key", key, "padY", 18, "align", "center"),
                        r.title.isEmpty() ? null : Text(P.of("size", 13, "lines", 1, "color", t.pal.label2,
                                "align", "center"), r.title),
                        Text(P.of("size", 34, "weight", 700, "ls", 3, "lines", 1, "mt", 6, "tabular", true,
                                "align", "center", "color", t.pal.label), r.value == null ? "" : r.value),
                        r.summary == null ? null : Row(P.of("mt", 12, "gap", 8, "align", "center"),
                                ActivityIndicator(P.of()),
                                Text(P.of("size", 15, "lines", 2, "color", t.pal.label2), r.summary)));
                break;
            case TEXT:
                el = ListPad(P.of("key", key, "padY", 12),
                        r.title.isEmpty() ? null : Text(P.of("size", 17, "weight", 600, "lines", 2, "mb", 4,
                                "color", t.pal.label), r.title),
                        Text(P.of("size", 15, "lh", 20, "lines", 60, "color", t.pal.label2),
                                r.summary == null ? "" : r.summary));
                break;
            case CHOICE:
                if (r.entries != null && r.entries.length > 0 && r.entries.length <= 12) {
                    el = R.h(ChoiceRow, P.of("key", key, "r", r, "h", h, "icon", icon, "label", label,
                            "leading", leading, "choose", choose));
                    break;
                }
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "label", label,
                        "leading", leading,
                        "value", r.selected >= 0 && r.entries != null && r.selected < r.entries.length
                                ? shortValue(r.entries[r.selected]) : null,
                        "chevron", true,
                        "onPress", (Runnable) () -> push.on(CHOICE + pageId + ":" + r.key)));
                break;
            case SEGMENTED:
                List<String> labels = new ArrayList<>();
                if (r.entries != null) {
                    Collections.addAll(labels, r.entries);
                }
                el = ListPad(P.of("key", key),
                        GlassSegmented(P.of("labels", labels, "index", Math.max(0, r.selected),
                                "onChange", choose)));
                break;
            case RADIO:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "leading", leading,
                                "label", label, "onPress", press),
                        r.checked ? Icon(P.of("name", "check", "size", 18, "color", t.accent)) : null);
                break;
            case ACTION:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "leading", leading,
                        "label", actionLabel(r, t), "onPress", press));
                break;
            case INFO:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "label", label,
                        "leading", leading, "value", r.value), extra);
                break;
            case LINK:
            default:
                el = ListRow(P.of("key", key, "h", h, "icon", icon, "color", r.color, "label", label,
                        "leading", leading, "value", r.value, "chevron", true,
                        "onPress", r.onPress != null ? r.onPress : open(r, pageId, src, push)));
                break;
        }
        if (!r.enabled) {
            return Box(P.of("key", key, "icon", r.icon, "opacity", 0.38, "pointerEvents", "none"), el);
        }
        return el;
    }

    private static Object leading(GlassModel.Row r, KTheme t) {
        if (r.reserveImageSpace && r.image == null) {
            return Box(P.of("w", r.imageSize, "h", r.imageSize));
        }
        if (r.image != null && r.kind != GlassModel.Row.Kind.IMAGE) {
            double s = r.imageSize;
            return Img(P.of("src", GlassImages.of(r.image), "w", s, "h", s, "r", r.roundImage ? s / 2 : s * 0.225));
        }
        if (r.plainIcon && r.icon != null) {
            return Box(P.of("w", 30, "h", 30, "align", "center", "justify", "center"),
                    Icon(P.of("name", r.icon, "size", 22, "color", r.color != null ? r.color : t.pal.label)));
        }
        return null;
    }

    private static Runnable open(GlassModel.Row r, String pageId, GlassSource src, OnStr push) {
        return () -> {
            if (r.link != null) {
                push.on(r.link);
            } else {
                src.press(pageId, r.key);
            }
        };
    }

    private static String shortValue(String value) {
        int paren = value.indexOf(" (");
        return paren > 0 ? value.substring(0, paren) : value;
    }

    private static Object actionLabel(GlassModel.Row r, KTheme t) {
        String color = r.destructive ? ("dark".equals(t.scheme) ? "#ff453a" : "#ff3b30") : t.pal.label;
        El title = Text(P.of("size", 17, "ls", -0.34, "lh", 22, "lines", 1, "color", color), r.title);
        if (r.summary == null || r.summary.isEmpty()) {
            return Box(P.of("flex", 1), title);
        }
        return Box(P.of("flex", 1, "gap", 2), title,
                Text(P.of("size", 13, "lh", 16.5, "lines", 3, "color", t.pal.label2), r.summary));
    }

    static double balanceHeight(String summary) {
        if (summary == null || summary.isEmpty()) {
            return 52;
        }
        int lines = Math.min(3, 1 + summary.length() / 44);
        return 66 + (lines - 1) * 16.5;
    }

    private static double rowHeight(GlassModel.Row r) {
        double min = (r.image != null || r.reserveImageSpace) && r.imageSize > 36 ? r.imageSize + 24 : 0;
        if (r.summary == null || r.summary.isEmpty()) {
            return Math.max(52, min);
        }
        int lines = Math.min(3, 1 + r.summary.length() / 44);
        return Math.max(min, 44 + 22 + lines * 16.5 - 8);
    }

    private static El searchResults(GlassSource src, String query, OnStr push, KTheme t) {
        String q = query.toLowerCase(Locale.ROOT);
        List<El> hits = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        collect(src, ROOT, q, push, t, hits, seen, 0);
        if (hits.isEmpty()) {
            return Text(P.of("size", 17, "align", "center", "mt", 30, "color", t.pal.label2),
                    "No Results for “" + query + "”");
        }
        return ListSection(P.of("header", "Results"), hits);
    }

    private static void collect(GlassSource src, String pageId, String q, OnStr push, KTheme t,
            List<El> hits, List<String> seen, int depth) {
        if (depth > 2 || seen.contains(pageId)) {
            return;
        }
        seen.add(pageId);
        GlassModel.Page page = src.page(pageId);
        if (page == null) {
            return;
        }
        for (GlassModel.Section section : page.sections) {
            for (GlassModel.Row row : section.rows) {
                boolean match = row.title.toLowerCase(Locale.ROOT).contains(q)
                        || (row.summary != null && row.summary.toLowerCase(Locale.ROOT).contains(q));
                if (match) {
                    String target = row.link != null ? row.link : pageId;
                    String where = ROOT.equals(pageId) ? null : page.title;
                    hits.add(ListRow(P.of("key", "hit:" + pageId + ":" + row.key + ":" + hits.size(),
                            "h", where != null ? 62 : 52, "label", twoLine(row.title, where, t), "chevron", true,
                            "onPress", (Runnable) () -> {
                                if (ROOT.equals(target)) {
                                    src.press(pageId, row.key);
                                } else {
                                    push.on(target);
                                }
                            })));
                }
                if (row.link != null) {
                    collect(src, row.link, q, push, t, hits, seen, depth + 1);
                }
            }
        }
    }

    private static final Comp DialogLayer = p -> {
        KTheme t = Kit.useTheme();
        GlassSource src = p.g("src");
        GlassModel.Dialog d = src.dialog(p.s("screen"));
        Ref<GlassModel.Dialog> last = R.useRef(null);
        if (d != null) {
            last.current = d;
        }
        GlassModel.Dialog shown = last.current;
        Runnable close = () -> {
            if (shown != null && shown.onClose != null) {
                shown.onClose.run();
            }
        };
        boolean alertOpen = d != null && d.items == null && d.amount == null;
        boolean sheetOpen = d != null && (d.items != null || d.amount != null);
        List<AlertAction> actions = new ArrayList<>();
        if (shown != null) {
            for (GlassModel.Dialog.Button b : shown.buttons) {
                actions.add(new AlertAction(b.label, b.style, b.onPress));
            }
        }
        if (actions.isEmpty()) {
            actions.add(new AlertAction("OK", GlassModel.Dialog.PROMINENT, null));
        }
        boolean isSheet = shown != null && (shown.items != null || shown.amount != null);
        return Box(P.of("abs", true, "left", 0, "top", 0, "w", t.W, "h", t.H, "pointerEvents", null),
                !isSheet ? GlassAlert(P.of("key", "alert", "open", alertOpen, "onClose", close,
                        "title", shown == null ? "" : shown.title,
                        "message", shown == null ? null : shown.message,
                        "actions", actions)) : null,
                isSheet ? GlassSheet(P.of("key", "sheet", "open", sheetOpen, "onClose", close,
                                "title", shown.title,
                                "detents", new double[] {sheetDetent(t, shown.items != null ? shown.items.length : 3,
                                        shown.message == null ? 0 : shown.message.length(),
                                        !shown.buttons.isEmpty())}),
                        sheetBody(shown, t)) : null);
    };

    private static double sheetHead(KTheme t) {
        return com.benitbuhner.glasse.kit.KitMore.sheetHead(
                com.benitbuhner.glasse.ui.Look.concentricR(34.0, 8.0, t.W, t.H));
    }

    private static double sheetDetent(KTheme t, int rows, int messageChars, boolean buttons) {
        double h = sheetHead(t) + 24 + rows * 52.5 + 8;
        if (messageChars > 0) {
            h += 20 * (1 + messageChars / 46) + 14;
        }
        if (buttons) {
            h += 48 + 16;
        }
        h += t.B;
        return Math.max(0.3, Math.min(0.92, h / t.H));
    }

    private static El sheetBody(GlassModel.Dialog d, KTheme t) {
        List<El> rows = new ArrayList<>();
        String[] items = d.items != null ? d.items : new String[0];
        for (int i = 0; i < items.length; i++) {
            int which = i;
            if (d.checked != null) {
                rows.add(ListRow(P.of("key", "i" + i, "label", d.items[i]),
                        GlassSwitch(P.of("value", d.checked[i],
                                "onChange", (OnBool) v -> {
                                    if (d.onItem != null) {
                                        d.onItem.pick(which, v);
                                    }
                                }))));
            } else {
                rows.add(ListRow(P.of("key", "i" + i, "label", d.items[i], "onPress", (Runnable) () -> {
                            if (d.onItem != null) {
                                d.onItem.pick(which, true);
                            }
                        }),
                        i == d.selected ? Icon(P.of("name", "check", "size", 18, "color", t.accent)) : null));
            }
        }
        List<El> buttons = new ArrayList<>();
        for (GlassModel.Dialog.Button b : d.buttons) {
            boolean prominent = GlassModel.Dialog.PROMINENT.equals(b.style);
            boolean destructive = GlassModel.Dialog.DESTRUCTIVE.equals(b.style);
            buttons.add(GlassButton(P.of("key", b.label, "flex", 1, "variant", "filled", "label", b.label,
                    "fillColor", prominent ? t.accent : null,
                    "color", prominent ? "#fff" : destructive ? "#ff3b30" : null,
                    "onPress", b.onPress)));
        }
        El list = d.amount != null ? amountPicker(d.amount, t) : ListSection(P.of("mb", 0, "r", 26), rows);
        double maxList = t.H * 0.92 - sheetHead(t) - 24 - (buttons.isEmpty() ? 0 : 64) - t.B;
        return Box(P.of(),
                d.message != null ? Text(P.of("size", 15, "ls", -0.15, "lh", 20, "lines", 8, "mb", 14,
                        "ml", 4, "mr", 4, "color", t.pal.label2), d.message) : null,
                items.length * 52.5 > maxList
                        ? GlassScrollView(P.of("h", maxList, "noSheetDrag", true), list)
                        : list,
                buttons.isEmpty() ? null : Row(P.of("gap", 10, "mt", 16), buttons));
    }

    private static El amountPicker(GlassModel.Amount a, KTheme t) {
        List<String> units = new ArrayList<>();
        Collections.addAll(units, a.units);
        return ListSection(P.of("mb", 0, "r", 26),
                ListPad(P.of("padY", 16),
                        Row(P.of("align", "center", "gap", 16),
                                GlassButton(P.of("key", "minus", "label", "−", "w", 56, "h", 44, "r", 22,
                                        "variant", "filled", "onPress", (Runnable) () -> {
                                            if (a.onValue != null && a.value > a.min) {
                                                a.onValue.on(a.value - 1);
                                            }
                                        })),
                                Text(P.of("flex", 1, "size", 34, "weight", 600, "align", "center", "lines", 1,
                                        "color", t.pal.label), String.valueOf(a.value)),
                                GlassButton(P.of("key", "plus", "label", "+", "w", 56, "h", 44, "r", 22,
                                        "variant", "filled", "onPress", (Runnable) () -> {
                                            if (a.onValue != null && a.value < a.max) {
                                                a.onValue.on(a.value + 1);
                                            }
                                        }))),
                        units.isEmpty() ? null : Box(P.of("mt", 16),
                                GlassSegmented(P.of("labels", units, "index", Math.max(0, a.unit),
                                        "onChange", (OnInt) i -> {
                                            if (a.onUnit != null) {
                                                a.onUnit.on(i);
                                            }
                                        }))),
                        a.note == null ? null : Text(P.of("size", 13, "lh", 17.55, "lines", 3, "mt", 12,
                                "color", a.error ? red(t) : t.pal.label2), a.note)));
    }
}
