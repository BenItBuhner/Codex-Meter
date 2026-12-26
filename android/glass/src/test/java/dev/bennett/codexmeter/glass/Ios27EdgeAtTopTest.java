package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.Look;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.junit.After;
import org.junit.Test;

/** iOS 27's hard scroll edge (blur, tint, hairline) must not show at all while the page is at scroll top, also
 *  after scrolling down and back up. Compares the top of the screen with the same page drawn with no edge.
 *  -Dcap.top=dir also saves top / scrolled / back-at-top shots for both looks. */
public class Ios27EdgeAtTopTest {
    @After
    public void reset() {
        Look.setGlassVersion("ios26.4");
    }

    @Test
    public void noBarAtScrollTop() throws Exception {
        String dir = System.getProperty("cap.top");
        for (String scheme : new String[]{"light", "dark"}) {
            for (String page : new String[]{"priority", "settings"}) {
                Look.setGlassVersion("ios27");
                Look.setGlassLook(Look.glassLook().with("edgeEffect", "off"));
                Image bare = shoot(page, scheme, false, null);
                Look.setGlassVersion("ios27");
                Image top = shoot(page, scheme, false, dir == null ? null : dir + "/ios27-" + page + "-" + scheme);
                Image back = shoot(page, scheme, true, dir == null ? null : dir + "/ios27-" + page + "-" + scheme);
                int dTop = maxDiff(bare, top), dBack = maxDiff(bare, back);
                assertTrue(page + " " + scheme + " at top differs by " + dTop, dTop <= 6);
                assertTrue(page + " " + scheme + " back at top differs by " + dBack, dBack <= 6);
                if (dir != null) {
                    Look.setGlassVersion("ios26.4");
                    shoot(page, scheme, true, dir + "/ios26.4-" + page + "-" + scheme);
                }
            }
        }
    }

    /** the top 120 dp (status bar, bar and edge) at 2x */
    private static int maxDiff(Image a, Image b) {
        Bitmap x = Bitmap.Companion.makeFromImage(a), y = Bitmap.Companion.makeFromImage(b);
        int worst = 0;
        for (int py = 0; py < 240; py++) {
            for (int px = 0; px < x.getWidth(); px++) {
                int p = x.getColor(px, py), q = y.getColor(px, py);
                for (int s = 0; s < 24; s += 8) {
                    worst = Math.max(worst, Math.abs(((p >> s) & 255) - ((q >> s) & 255)));
                }
            }
        }
        return worst;
    }

    private static Image shoot(String page, String scheme, boolean scrollAndBack, String prefix) throws Exception {
        FakeSource src = new FakeSource();
        Capture c = new Capture(393, 852, 32, 24, 2, scheme,
                env -> page.equals("settings") ? CodexGlass.settings(env, src) : CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        if (prefix != null && !scrollAndBack) {
            c.shot(prefix + "-1-top.png");
        }
        if (scrollAndBack) {
            drag(c, 700, -9);
            c.run(600);
            if (prefix != null) {
                c.shot(prefix + "-2-scrolled.png");
            }
            drag(c, 520, 12);
            c.run(1500);
            if (prefix != null) {
                c.shot(prefix + "-3-back-at-top.png");
            }
        }
        return c.image();
    }

    private static void drag(Capture c, double y, double step) {
        c.host.down(200, y);
        for (int f = 0; f < 20; f++) {
            y += step;
            c.host.move(200, y);
            c.run(1000.0 / 60);
        }
        c.host.up(200, y);
    }
}
