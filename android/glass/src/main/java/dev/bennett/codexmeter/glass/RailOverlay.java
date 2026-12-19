package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.kit.Comp;
import com.benitbuhner.glasse.kit.KTheme;
import com.benitbuhner.glasse.kit.Kit;
import com.benitbuhner.glasse.kit.KitScreen;
import com.benitbuhner.glasse.kit.P;
import com.benitbuhner.glasse.kit.R;
import com.benitbuhner.glasse.ui.Host;
import com.benitbuhner.glasse.ui.RailButton;
import com.benitbuhner.glasse.ui.Screen;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.Picture;

final class RailOverlay implements Screen {
    /**
     * Bumped whenever a screen publishes bar or rail buttons. Each overlay keeps the version it last drew,
     * so a second host (Settings, sign-in, What's new) can no longer swallow the dashboard overlay's
     * redraw: a single shared dirty flag let one overlay clear it while the other kept showing a stale
     * Edit or check button.
     */
    private static final java.util.concurrent.atomic.AtomicLong VERSION = new java.util.concurrent.atomic.AtomicLong(1);
    private static final java.util.Set<Host> HOSTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new java.util.WeakHashMap<>()));
    private long drawn;
    /** Frames still to draw after a redraw, so a change ends on screen even when nothing else is moving. */
    private int settle;
    private static volatile double railW;
    private final Host host;
    private final KitScreen kit;
    private double lastV = -1;
    private String lastTop;

    RailOverlay(Host host) {
        this.host = host;
        Comp layer = p -> layer(host);
        kit = Kit.makeKitScreen(host.env, layer, CodexGlass.ACCENT);
        kit.transparent = true;
        HOSTS.add(host);
    }

    static void changed() {
        VERSION.incrementAndGet();
        Host[] hosts;
        synchronized (HOSTS) {
            hosts = HOSTS.toArray(new Host[0]);
        }
        com.benitbuhner.glasse.core.Timers.set(0, () -> {
            for (Host h : hosts) {
                h.wake();
            }
            return kotlin.Unit.INSTANCE;
        });
    }

    private static com.benitbuhner.glasse.kit.El layer(Host host) {
        KTheme t = Kit.useTheme();
        double rail = CodexGlass.rail(t);
        railW = rail;
        if (rail <= 0) {
            return CodexGlass.SHARED_BAR ? topBar(host) : null;
        }
        CodexGlass.RailState dash = CodexGlass.dashboardRail;
        CodexGlass.RailState settings = CodexGlass.settingsRail;
        boolean inSettings = CodexGlass.SETTINGS.equals(host.topApp()) && settings != null;
        CodexGlass.RailState shown = inSettings ? settings : dash;
        List<RailButton> buttons = shown != null ? shown.buttons : Collections.emptyList();
        double v = host.app == null ? 0 : Math.max(0, Math.min(1, host.push.value));
        int tabs = dash != null && dash.tabs != null ? dash.tabs.size() : 0;
        double tabsH = tabs * CodexGlass.RAIL_TAB + 8;
        double shift = v * (tabsH + t.B + 24);
        return Kit.Box(P.of("fill", true), CodexGlass.duoColumn(t, rail, Math.max(3, buttons.size()), tabs,
                P.of("buttons", buttons,
                        "tabs", tabs > 0 && shift < tabsH + t.B + 23 ? dash.tabs : null,
                        "value", dash != null ? dash.value : null,
                        "onChange", dash != null ? dash.onChange : null,
                        "onReselect", dash != null ? dash.onReselect : null,
                        "tabsShift", shift)));
    }

    /**
     * Without the Duo column: the top screen's bar buttons in the same nav bar component the screens
     * use, so they sit exactly where each screen's own bar would put them but never slide with a page.
     */
    private static com.benitbuhner.glasse.kit.El topBar(Host host) {
        String top = host.topApp();
        CodexGlass.TopBar bar = CodexGlass.bar(host.env, top != null ? top : CodexGlass.LAUNCHER);
        if (bar == null && top != null) {
            bar = CodexGlass.bar(host.env, CodexGlass.LAUNCHER);
        }
        return Kit.Box(P.of("fill", true),
                com.benitbuhner.glasse.kit.KitUi.GlassNavBar(P.of("key", "shared-bar", "title", "", "titleVisible", false,
                        "trailing", bar == null ? null : bar.trailing,
                        "onBack", bar == null ? null : bar.back)));
    }

    @Override
    public void under(Picture pic) {
        double rail = railW;
        double m = 24;
        kit.glassArea = rail > 0 || !CodexGlass.SHARED_BAR ? new double[] {host.env.getW() - rail - m, 0, rail + m, host.env.getH()}
                : new double[] {0, 0, host.env.getW(), host.env.getH()};
        kit.under(pic);
    }

    @Override
    public void draw(Canvas cv) {
        kit.draw(cv);
    }

    @Override
    public boolean step(double dt) {
        double v = host.push.value;
        String top = host.topApp();
        long version = VERSION.get();
        if (version != drawn || v != lastV || !Objects.equals(top, lastTop)) {
            drawn = version;
            lastV = v;
            lastTop = top;
            kit.rerender();
            // Keep the loop going a few frames: the overlay's new tree is only painted on a later frame,
            // and when nothing else moved (edit mode ending from Back or a tab switch, a tap on the check)
            // the host went idle first and the old Edit or check stayed on screen until the next touch.
            settle = 3;
        }
        boolean busy = kit.step(dt);
        if (settle > 0) {
            settle--;
            return true;
        }
        return busy;
    }

    @Override
    public boolean hits(double x, double y) {
        return kit.hits(x, y);
    }

    @Override
    public void down(double x, double y) {
        kit.down(x, y);
    }

    @Override
    public void move(double x, double y) {
        kit.move(x, y);
    }

    @Override
    public void up(double x, double y, boolean cancel) {
        kit.up(x, y, cancel);
    }

    /** Back closes a menu or popup the overlay opened (the ··· menu) before it reaches the page under it. */
    @Override
    public boolean back() {
        return kit.back();
    }

    @Override
    public boolean canBack() {
        return kit.canBack();
    }

    /** Back goes to the pages under the bar unless its own ··· menu or a popup is open. */
    @Override
    public boolean overlayBack() {
        return kit.overlayBack();
    }

    @Override
    public boolean modal() {
        return kit.modal();
    }

    @Override
    public void onScheme() {
        kit.onScheme();
    }
}
