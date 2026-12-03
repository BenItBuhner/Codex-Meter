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

/**
 * The Duo column drawn once over the dashboard and Settings (Glassé's Host overlay), so it never
 * slides with a page, like the iPhone Duo's vertical bar. Its buttons are one glass group keyed by
 * identity, morphing in place with Glassé's toolbar morph; its glass samples the pages under it
 * (Screen.under), so it takes the same fused path as glass over a page. The tab bar belongs to the
 * dashboard: it slides down off the screen as Settings pushes in and comes back up with a back
 * swipe, following the finger.
 */
final class RailOverlay implements Screen {
    private static volatile boolean dirty = true;
    /** The host the column is drawn over, woken when a screen publishes new buttons. */
    private static volatile Host current;
    /** The column's width when it last rendered. */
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

    /**
     * A screen published new buttons or tabs: the column renders again on the next frame. A screen
     * can publish after the column's step in the same frame (a render that runs during drawing, or
     * the account switcher arriving from another thread); if nothing else was animating, the frame
     * loop stopped there and the column kept showing the old buttons until something else woke it,
     * so Edit's merge or a newly added button only showed after a later tap. A zero-delay timer
     * wakes the loop once the frame ends.
     */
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
            return topBar(host, t);
        }
        CodexGlass.RailState dash = CodexGlass.dashboardRail;
        CodexGlass.RailState settings = CodexGlass.settingsRail;
        boolean inSettings = CodexGlass.SETTINGS.equals(host.topApp()) && settings != null;
        CodexGlass.RailState shown = inSettings ? settings : dash;
        List<RailButton> buttons = shown != null ? shown.buttons : Collections.emptyList();
        // how far Settings covers the dashboard: 0 on the dashboard, 1 with Settings on top; a back
        // swipe drags it down with the finger
        double v = host.app == null ? 0 : Math.max(0, Math.min(1, host.push.value));
        int tabs = dash != null && dash.tabs != null ? dash.tabs.size() : 0;
        double tabsH = tabs * CodexGlass.RAIL_TAB + 8;
        double shift = v * (tabsH + t.B + 24);
        // where the buttons start stays put from page to page (room for three)
        return Kit.Box(P.of("fill", true), CodexGlass.duoColumn(t, rail, Math.max(3, buttons.size()), tabs,
                P.of("buttons", buttons,
                        "tabs", tabs > 0 && shift < tabsH + t.B + 23 ? dash.tabs : null,
                        "value", dash != null ? dash.value : null,
                        "onChange", dash != null ? dash.onChange : null,
                        "onReselect", dash != null ? dash.onReselect : null,
                        "tabsShift", shift)));
    }

    /**
     * The top bar's glass buttons without the Duo column, where GlassNavBar puts them: Settings' Back
     * at the leading end, the dashboard's buttons at the trailing end; neither slides with a page.
     */
    private static com.benitbuhner.glasse.kit.El topBar(Host host, KTheme t) {
        Runnable back = CodexGlass.settingsBack;
        boolean inSettings = CodexGlass.SETTINGS.equals(host.topApp()) && back != null;
        List<com.benitbuhner.glasse.kit.El> trailing = CodexGlass.dashboardBar;
        return Kit.Box(P.of("fill", true),
                Kit.Box(P.of("key", "bar:" + Math.round(t.W) + ":" + Math.round(t.T), "abs", true, "left", 16,
                                "right", 16, "top", t.T + 6, "h", 52),
                        // as in a UIKit navigation push, nothing slides across the bar: the dashboard's
                        // buttons fade out where they stand while Back fades in at the leading end, and
                        // closing Settings runs it back
                        Kit.Anim(P.of("key", "lead", "abs", true, "left", 0, "top", 4, "dir", "row",
                                        "to", P.of("opacity", inSettings ? 1 : 0, "scale", inSettings ? 1 : 0.9),
                                        "pointerEvents", inSettings ? null : "none"),
                                back == null ? null : Kit.GlassButton(P.of("key", "back", "icon", "back", "onPress", back))),
                        Kit.Anim(P.of("key", "trail", "abs", true, "right", 0, "top", 4, "dir", "row",
                                        "to", P.of("opacity", inSettings ? 0 : 1, "scale", inSettings ? 0.9 : 1),
                                        "pointerEvents", inSettings ? "none" : null),
                                trailing == null ? null : Kit.GlassGroup(P.of("spacing", 10, "gap", 10), trailing))));
    }

    @Override
    public void under(Picture pic) {
        // the column's strip, with room for a morph's swell: the part of the pages its glass samples
        double rail = railW;
        double m = 24;
        kit.glassArea = rail > 0 ? new double[] {host.env.getW() - rail - m, 0, rail + m, host.env.getH()}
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

    @Override
    public void onScheme() {
        kit.onScheme();
    }
}
