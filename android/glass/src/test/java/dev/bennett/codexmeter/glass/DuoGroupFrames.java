package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

/**
 * Frames of a provider tab's buttons with an account switcher: Edit → Done → Edit on the Cursor tab,
 * then Settings open and closed, in the Duo column ({@code -Dcap.duo=always}) or the top bar
 * ({@code -Dcap.duo=off}). Only with {@code -Dcap.grp=<dir>}.
 */
public class DuoGroupFrames {
    private Capture c;
    private String out;
    private int frame;

    private void step(int n) {
        for (int i = 0; i < n; i++) {
            c.run(1000.0 / 60);
            if (out != null) {
                c.shot(String.format("%s/f%04d.png", out, frame++));
            }
        }
    }

    private void tap(double x, double y) {
        c.host.down(x, y);
        step(5);
        c.host.up(x, y);
    }

    @Test
    public void frames() {
        out = System.getProperty("cap.grp");
        if (out == null) {
            return;
        }
        double w = 412;
        double h = 891;
        double top = 40;
        double bottom = 24;
        String duo = System.getProperty("cap.duo", CodexGlass.DUO_ALWAYS);
        CodexGlass.setDuoMode(duo);
        FakeSource src = new FakeSource();
        src.accounts = true;
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        makers.put(CodexGlass.SETTINGS, env -> CodexGlass.settings(env, src));
        c = new Capture(w, h, top, bottom, 1.5, System.getProperty("cap.scheme", "dark"),
                env -> CodexGlass.dashboard(env, src), makers);
        CodexGlass.attach(c.host);
        src.onSettings = () -> {
            if (CodexGlass.embedsSettings(w, h)) {
                src.nav = new GlassSource.Nav(true, "root");
                CodexGlass.openEmbeddedSettings();
                src.changed();
            } else {
                c.host.open(CodexGlass.SETTINGS, false);
            }
        };
        c.run(2500);
        boolean rail = !CodexGlass.DUO_OFF.equals(duo);
        double x = rail ? w - CodexGlass.railWidth(w, h) / 2 : 0;
        int tabs = Math.min(src.tabs().size(), CodexGlass.railTabsFit(h, top, bottom, 3));
        double buttons = CodexGlass.railTop(h, top, bottom, 3, tabs);
        step(10);
        int late = Integer.getInteger("cap.late", -1);
        if (late >= 0) {
            // the account switcher arrives a moment after the tab opens, as AccountSwitcher.cached loads it
            src.accounts = false;
            src.selectTab("cursor");
            step(4);
            src.accounts = true;
            src.changed();
            step(late);
        } else {
            src.selectTab("cursor");
            step(40);
        }
        double editX = rail ? x : Double.parseDouble(System.getProperty("cap.editx", "250"));
        double editY = rail ? buttons + 22 : top + 28;
        double gearX = rail ? x : w - 38;
        double gearY = rail ? buttons + 22 + 54 * 2 : top + 28;
        tap(editX, editY);
        step(60);
        tap(rail ? x : w - 38, editY);
        step(60);
        tap(editX, editY);
        step(60);
        tap(rail ? x : w - 38, editY);
        step(60);
        tap(gearX, gearY);
        step(70);
        c.host.back();
        step(70);
        // into a Settings page and back out, then back to the dashboard
        src.navigate(new GlassSource.Nav(false, "x:about"));
        step(70);
        c.host.back();
        step(60);
        tap(gearX, gearY);
        step(70);
        c.host.back();
        step(70);
    }
}
