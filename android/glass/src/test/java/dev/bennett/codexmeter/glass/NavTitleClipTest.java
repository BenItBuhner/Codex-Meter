package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Assert;
import org.junit.Test;

/**
 * The bar's small title is always whole. Bennett, alpha.43: it ran under Edit ("Antigrav"); v3
 * feedback: it then ended with … ("Claude C…"). On a page with Back the bar's buttons fold into one
 * menu that mirrors Back, so the title is centred; one short of room is set a little smaller, and
 * one that still cannot fit is left out.
 */
public class NavTitleClipTest {
    private static final double H = 852;

    /** A page More pushed (Back, Edit, Accounts and Settings in the bar), scrolled so the small title shows. */
    private static java.awt.image.BufferedImage pushedPage(double w, boolean longTitle, String name)
            throws java.io.IOException {
        FakeSource src = new FakeSource();
        src.moreTabs = true;
        src.accounts = true;
        Capture c = new Capture(w, H, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        c.tap(MoreTabTest.MORE_X * w / MoreTabTest.W, MoreTabTest.BAR_Y, 80);
        c.run(900);
        src.longTitles = longTitle;
        c.tap(w / 2, MoreTabTest.FIRST_ROW_Y + MoreTabTest.ROW_H, 80);
        c.run(900);
        c.host.down(200, 600);
        for (int i = 1; i <= 20; i++) {
            c.host.move(200, 600 - i * 15);
            c.run(1000.0 / 60);
        }
        c.host.up(200, 300);
        c.run(1500);
        File f = File.createTempFile("navtitle", ".png");
        c.shot(f.getPath());
        String out = System.getProperty("cap.out");
        if (out != null) {
            c.shot(out + "/" + name + ".png");
        }
        if (out != null) {
            c.tap(w - 16 - 22, MoreTabTest.BACK_Y, 80);
            c.run(900);
            c.shot(out + "/" + name + "-menu.png");
        }
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        return img;
    }

    /** White title pixels on the bar's centre line between x0 and x1. */
    private static int bright(java.awt.image.BufferedImage img, double x0, double x1) {
        int bright = 0;
        for (int y = (int) MoreTabTest.BACK_Y - 9; y <= MoreTabTest.BACK_Y + 9; y++) {
            for (int x = (int) x0; x < (int) x1; x++) {
                int rgb = img.getRGB(x, y);
                if (((rgb >> 16) & 0xff) > 200 && ((rgb >> 8) & 0xff) > 200 && (rgb & 0xff) > 200) {
                    bright++;
                }
            }
        }
        return bright;
    }

    /** The bar's one 44 pt menu button ends 16 pt from the right edge. */
    private static double buttonsLeft(double w) {
        return w - 16 - 44;
    }

    @Test
    public void aProviderNameIsWholeOnANarrowPhone() throws java.io.IOException {
        double w = 360;
        java.awt.image.BufferedImage img = pushedPage(w, false, "nav-title-360");
        Assert.assertTrue("the title is drawn", bright(img, 76, buttonsLeft(w) - 6) > 40);
        Assert.assertEquals("and ends before the buttons", 0, bright(img, buttonsLeft(w) - 6, buttonsLeft(w) - 1));
        Assert.assertTrue(CodexGlass.navTitleShows("OpenCode Free", 52, true, w));
        Assert.assertTrue(CodexGlass.navTitleSize("OpenCode Free", 52, true, w) >= CodexGlass.TITLE_MIN_SIZE);
        Assert.assertTrue(CodexGlass.navTitleSize("Claude Code", 52, true, w) >= 17);
    }

    @Test
    public void aTitleThatCannotFitIsLeftOut() throws java.io.IOException {
        double w = 360;
        java.awt.image.BufferedImage img = pushedPage(w, true, "nav-title-too-long");
        Assert.assertFalse(CodexGlass.navTitleShows("Antigravity Enterprise Ultra", 52, true, w));
        Assert.assertEquals("no part of it is drawn", 0, bright(img, 76, buttonsLeft(w) - 1));
    }
}
