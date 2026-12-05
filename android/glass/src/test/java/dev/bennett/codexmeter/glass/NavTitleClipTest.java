package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Assert;
import org.junit.Test;

/**
 * Bennett, alpha.43: once a page scrolled, its small title ran under Edit ("Antigrav", "Claude Co").
 * The bar now lays the title out between Back and its buttons, as UINavigationBar does.
 */
public class NavTitleClipTest {
    private static final double W = 393;
    private static final double H = 852;

    @Test
    public void theSmallTitleStaysClearOfTheBarsButtons() throws java.io.IOException {
        FakeSource src = new FakeSource();
        src.moreTabs = true;
        Capture c = new Capture(W, H, 32, 24, 1, "dark", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        c.tap(MoreTabTest.MORE_X, MoreTabTest.BAR_Y, 80);
        c.run(900);
        src.longTitles = true;
        c.tap(W / 2, MoreTabTest.FIRST_ROW_Y + MoreTabTest.ROW_H, 80); // Antigravity, with Back
        c.run(900);
        // scroll the page so the small title takes over from the large one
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
            c.shot(out + "/nav-title-clear.png");
        }
        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(f);
        f.delete();
        // the gap left of Edit's glass (Edit and Settings take about 115 pt on the right)
        int bright = 0;
        for (int y = (int) MoreTabTest.BACK_Y - 9; y <= MoreTabTest.BACK_Y + 9; y++) {
            for (int x = (int) (W - 16 - 130); x < (int) (W - 16 - 116); x++) {
                int rgb = img.getRGB(x, y);
                if (((rgb >> 16) & 0xff) > 200 && ((rgb >> 8) & 0xff) > 200 && (rgb & 0xff) > 200) {
                    bright++;
                }
            }
        }
        Assert.assertEquals("no title text runs up to the bar's buttons", 0, bright);
        Assert.assertNotNull(CodexGlass.navTitleInsets("Antigravity", 184, true, W).get("titleR"));
    }
}
