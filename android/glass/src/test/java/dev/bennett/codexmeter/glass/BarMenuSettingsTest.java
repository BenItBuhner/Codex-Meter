package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.After;
import org.junit.Test;

/**
 * Guard for the alpha.51 freeze: in the app's real host (CodexGlass.attach, the overlay the phone uses)
 * the dashboard's ··· menu with accounts and Settings must open, close again, and its Settings item must
 * open Settings. Runs on every provider tab and on Priority, light and dark.
 */
public class BarMenuSettingsTest {
    static final double W = 393, H = 852, T = 32, B = 24;
    static final double MORE_X = W - 16 - 22, BAR_Y = T + 30;

    @After
    public void reset() {
        CodexGlass.shared = false;
    }

    static Capture open(FakeSource src, String tab, String scheme) {
        CodexGlass.setDuoMode(CodexGlass.DUO_OFF);
        src.accounts = true;
        if (tab != null) src.selectTab(tab);
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        makers.put(CodexGlass.SETTINGS, env -> CodexGlass.settings(env, src));
        Capture c = new Capture(W, H, T, B, 2, scheme, env -> CodexGlass.dashboard(env, src), makers);
        CodexGlass.attach(c.host);
        src.onSettings = () -> c.host.open(CodexGlass.SETTINGS, false);
        c.run(2500);
        return c;
    }

    @Test
    public void dashboardChangesSkipHiddenSettingsAndReopeningReadsFreshData() {
        FakeSource src = new FakeSource();
        Capture c = open(src, "codex", "light");
        src.settingsVisible = false;
        int before = src.pageReads;
        src.selectTab("claude_code");
        src.changed();
        c.run(700);
        assertEquals(before, src.pageReads);
        src.settingsVisible = true;
        src.onSettings.run();
        src.changed();
        c.run(900);
        assertTrue(src.pageReads > before);
        int visible = src.pageReads;
        src.changed();
        c.run(700);
        assertEquals(visible + 1, src.pageReads);
    }

    static BufferedImage shot(Capture c, String name) throws Exception {
        File f = File.createTempFile("menu", ".png");
        c.shot(f.getPath());
        String out = System.getProperty("cap.out");
        if (out != null) {
            new File(out).mkdirs();
            c.shot(out + "/" + name + ".png");
        }
        BufferedImage img = ImageIO.read(f);
        f.delete();
        return img;
    }

    static long diff(BufferedImage a, BufferedImage b) {
        long n = 0;
        for (int y = 0; y < a.getHeight(); y += 2) {
            for (int x = 0; x < a.getWidth(); x += 2) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) n++;
            }
        }
        return n;
    }

    /** Taps ···, finds the Settings row by scanning down the open menu, and taps it. */
    private void opensSettings(String tab, String scheme) throws Exception {
        FakeSource src = new FakeSource();
        Capture c = open(src, tab, scheme);
        BufferedImage closed = shot(c, tab + "-" + scheme + "-0");
        c.tap(MORE_X, BAR_Y, 80);
        c.run(900);
        BufferedImage opened = shot(c, tab + "-" + scheme + "-1-open");
        assertTrue(tab + " " + scheme + ": the ··· menu should open", diff(closed, opened) > 2000);
        // Tap outside: the menu must close and the screen must come back to rest.
        c.tap(W / 2, H - 200, 80);
        c.run(1200);
        BufferedImage shut = shot(c, tab + "-" + scheme + "-2-closed");
        assertTrue(tab + " " + scheme + ": the ··· menu should close, not freeze", diff(closed, shut) < diff(closed, opened) / 4);
        // Open again and pick Settings, the menu's last row.
        c.tap(MORE_X, BAR_Y, 80);
        c.run(900);
        for (double y = BAR_Y + 40; y < BAR_Y + 400 && c.host.topApp() == null; y += 22) {
            c.tap(W - 140, y, 80);
            c.run(700);
            if (c.host.topApp() == null && diff(closed, shot(c, "probe")) < 2000) {
                c.tap(MORE_X, BAR_Y, 80);
                c.run(900);
            }
        }
        c.run(1200);
        shot(c, tab + "-" + scheme + "-3-settings");
        assertEquals(tab + " " + scheme + ": Settings from the ··· menu", CodexGlass.SETTINGS, c.host.topApp());
    }

    @Test
    public void providerTabMenuOpensClosesAndOpensSettings() throws Exception {
        for (String scheme : new String[] {"dark", "light"}) {
            opensSettings("claude_code", scheme);
        }
    }

    /** Android back closes the ··· menu (opened from the shared bar's overlay) and leaves the dashboard open. */
    @Test
    public void backClosesTheMenu() throws Exception {
        FakeSource src = new FakeSource();
        Capture c = open(src, "claude_code", "light");
        BufferedImage closed = shot(c, "back-0");
        c.tap(MORE_X, BAR_Y, 80);
        c.run(900);
        assertTrue("menu open", diff(closed, shot(c, "back-1-open")) > 2000);
        assertTrue("back has the menu to close", c.host.backActive());
        assertTrue(c.host.back());
        c.run(1200);
        assertTrue("back closed the menu", diff(closed, shot(c, "back-2-closed")) < 2000);
        assertNull("still on the dashboard", c.host.topApp());
    }

    /** A data refresh that re-publishes the bar while the menu opens must not shut it (device: instant adb taps). */
    @Test
    public void menuSurvivesABarRepublish() throws Exception {
        FakeSource src = new FakeSource();
        Capture c = open(src, "claude_code", "light");
        BufferedImage closed = shot(c, "repub-0");
        c.host.down(MORE_X, BAR_Y);
        c.host.up(MORE_X, BAR_Y);
        for (int i = 0; i < 30; i++) {
            RailOverlay.changed();
            src.changed();
            c.run(1000.0 / 60);
        }
        c.run(900);
        assertTrue("menu still open after re-publishes", diff(closed, shot(c, "repub-1")) > 2000);
    }

    @Test
    public void everyTabMenuOpensSettings() throws Exception {
        for (GlassModel.Tab t : new FakeSource().tabs()) {
            String tab = t.id;
            opensSettings(tab, "dark");
        }
    }
}
