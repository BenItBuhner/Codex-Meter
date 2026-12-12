package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Assert;
import org.junit.Test;

/** The small bar title is centered on the screen, whatever buttons sit on either side. */
public class NavTitleCenterTest {
    private static final double H = 852;

    private static BufferedImage page(double w, boolean pushed, String name) throws java.io.IOException {
        FakeSource src = new FakeSource();
        src.moreTabs = true;
        src.accounts = true;
        Capture c = new Capture(w, H, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        if (pushed) {
            c.tap(MoreTabTest.MORE_X * w / MoreTabTest.W, MoreTabTest.BAR_Y, 80);
            c.run(900);
            c.tap(w / 2, MoreTabTest.FIRST_ROW_Y + MoreTabTest.ROW_H, 80);
        } else {
            c.tap(MoreTabTest.CODEX_X * w / MoreTabTest.W, MoreTabTest.BAR_Y, 80);
        }
        c.run(900);
        c.host.down(200, 600);
        for (int i = 1; i <= 20; i++) {
            c.host.move(200, 600 - i * 15);
            c.run(1000.0 / 60);
        }
        c.host.up(200, 300);
        c.run(1500);
        File f = File.createTempFile("navcenter", ".png");
        c.shot(f.getPath());
        String out = System.getProperty("cap.out");
        if (out != null) {
            c.shot(out + "/" + name + ".png");
        }
        BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        return img;
    }

    /** Center x of the title's bright pixels between the leading and trailing buttons. */
    static double titleCenter(BufferedImage img, double x0, double x1) {
        int min = Integer.MAX_VALUE;
        int max = -1;
        for (int y = (int) MoreTabTest.BACK_Y - 9; y <= MoreTabTest.BACK_Y + 9; y++) {
            for (int x = (int) x0; x < (int) x1; x++) {
                int rgb = img.getRGB(x, y);
                if (((rgb >> 16) & 0xff) > 200 && ((rgb >> 8) & 0xff) > 200 && (rgb & 0xff) > 200) {
                    min = Math.min(min, x);
                    max = Math.max(max, x);
                }
            }
        }
        Assert.assertTrue("the title is drawn", max > min);
        return (min + max) / 2.0;
    }

    private static void check(double w, boolean pushed, String name) throws java.io.IOException {
        BufferedImage img = page(w, pushed, name);
        double left = pushed ? 16 + 52 : 16;
        double right = w - 16 - CodexGlass.trailingWidth(true, false, true, java.util.Arrays.asList(
                new GlassSource.MenuEntry("Settings", "gearshape", false, () -> { })));
        double center = titleCenter(img, left, right);
        System.out.println(name + ": title center " + center + ", screen center " + w / 2);
        Assert.assertEquals(name + " title is centered on the screen", w / 2, center, 2.0);
    }

    @Test
    public void aProviderTabTitleIsCentered() throws java.io.IOException {
        check(393, false, "tab-393");
        check(360, false, "tab-360");
    }

    @Test
    public void aPushedPageTitleIsCentered() throws java.io.IOException {
        check(393, true, "pushed-393");
        check(360, true, "pushed-360");
    }
}
