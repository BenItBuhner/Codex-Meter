package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import java.io.File;
import org.junit.After;
import org.junit.Test;

/**
 * Recorder (not a check): the dashboard's ··· menu from the shared top bar opening, closing on a tap outside,
 * opening again, Settings picked (the Home to Settings bar morph) and back. Writes 60 Hz frames to
 * -Dcap.menu=<dir>; does nothing without it.
 */
public class MenuMorphFrames {
    private Capture c;
    private String out;
    private int f;

    @After
    public void reset() {
        CodexGlass.shared = false;
    }

    private void frames(int n) {
        for (int i = 0; i < n; i++) {
            c.run(1000.0 / 60);
            c.shot(String.format("%s/f%04d.png", out, f++));
        }
    }

    private void tap(double x, double y) {
        c.host.down(x, y);
        frames(5);
        c.host.up(x, y);
    }

    @Test
    public void frames() {
        out = System.getProperty("cap.menu");
        if (out == null) {
            return;
        }
        new File(out).mkdirs();
        double settingsY = Double.parseDouble(System.getProperty("cap.settingsY", "0"));
        FakeSource src = new FakeSource();
        c = BarMenuSettingsTest.open(src, "claude_code", System.getProperty("cap.scheme", "light"));
        double mx = BarMenuSettingsTest.MORE_X, my = BarMenuSettingsTest.BAR_Y;
        frames(30);
        tap(mx, my);
        frames(60);
        tap(BarMenuSettingsTest.W / 2, BarMenuSettingsTest.H - 200);
        frames(50);
        tap(mx, my);
        frames(60);
        if (settingsY <= 0) {
            // find the Settings row the way the check does, without recording
            for (double y = my + 40; y < my + 400 && c.host.topApp() == null; y += 22) {
                c.tap(BarMenuSettingsTest.W - 140, y, 80);
                c.run(700);
                if (c.host.topApp() != null) {
                    System.out.println("SETTINGS_Y=" + y);
                }
                if (c.host.topApp() == null) {
                    c.tap(mx, my, 80);
                    c.run(900);
                }
            }
            return;
        }
        tap(BarMenuSettingsTest.W - 140, settingsY);
        frames(80);
        c.host.back();
        frames(80);
    }
}
