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
    private static volatile boolean dirty = true;
    private static volatile Host current;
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
        current = this.host;
    }

    static void changed() {
        boolean was = dirty;
        dirty = true;
        Host h = current;
        if (!was && h != null) {
            com.benitbuhner.glasse.core.Timers.set(0, () -> {
                h.wake();
                return kotlin.Unit.INSTANCE;
            });
        }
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

    private int traceFrames;

    private void trace(String what) {
        StringBuilder b = new StringBuilder("BarTrace ").append(what).append(" menus=").append(kit.scene.menus.size());
        for (com.benitbuhner.glasse.kit.KNode n : kit.scene.menus) {
            Object m = n.ctl.menu;
            if (m instanceof com.benitbuhner.glasse.ui.Menu) {
                com.benitbuhner.glasse.port.MenuModel md = ((com.benitbuhner.glasse.ui.Menu) m).model;
                b.append(" [open=").append(md.open).append(" phase=").append(md.phase).append(" at ")
                        .append((int) n.x).append(",").append((int) n.y).append(" ").append((int) n.w).append("]");
            }
        }
        System.out.println(b);
    }

    @Override
    public boolean step(double dt) {
        if (traceFrames > 0) {
            traceFrames--;
            trace("step dirty=" + dirty);
        }
        double v = host.push.value;
        String top = host.topApp();
        if (dirty || v != lastV || !Objects.equals(top, lastTop)) {
            dirty = false;
            lastV = v;
            lastTop = top;
            kit.rerender();
        }
        return kit.step(dt);
    }

    @Override
    public boolean hits(double x, double y) {
        if (y < 140) System.out.println("BarTrace hits " + x + "," + y + " -> " + kit.hits(x, y) + " shared=" + CodexGlass.SHARED_BAR + " top=" + host.topApp());
        return kit.hits(x, y);
    }

    @Override
    public void down(double x, double y) {
        System.out.println("BarTrace overlay down " + x + "," + y);
        traceFrames = 40;
        trace("before down");
        kit.down(x, y);
    }

    @Override
    public void move(double x, double y) {
        kit.move(x, y);
    }

    @Override
    public void up(double x, double y, boolean cancel) {
        trace("before up cancel=" + cancel);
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
