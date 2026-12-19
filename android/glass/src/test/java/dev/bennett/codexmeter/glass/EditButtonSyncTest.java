package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.demo.Capture;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.junit.After;
import org.junit.Test;

/**
 * The shared bar's Edit button turns into the blue check and back every time, even when another host
 * (a second activity: Settings, sign-in, What's new) has its own overlay. Those overlays used to share
 * one dirty flag, so whichever stepped first swallowed the other's redraw and the button stuck.
 */
public class EditButtonSyncTest {
    private static final double W = TopBarMorphFrames.W, T = TopBarMorphFrames.T;
    private static final double BAR_Y = T + 32;

    @After
    public void reset() {
        CodexGlass.shared = false;
        CodexGlass.SHARED_BAR = true;
    }

    /** Strongly blue pixels in the bar's trailing half: the tinted check button. */
    private static int bluePixels(Capture c) throws Exception {
        File f = File.createTempFile("edit", ".png");
        c.shot(f.getPath());
        BufferedImage img = ImageIO.read(f);
        f.delete();
        double k = img.getWidth() / W;
        int n = 0;
        for (int y = (int) ((BAR_Y - 18) * k); y < (BAR_Y + 18) * k; y++) {
            for (int x = (int) (W / 2 * k); x < img.getWidth(); x++) {
                int p = img.getRGB(x, y);
                int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                if (b > 180 && r < 90 && b - g > 60) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Edit sits left of the gear; the check alone takes the gear's place. */
    private static double editX() {
        return W - 16 - 44 - 8 - 30;
    }

    /** Light pixels where the bar's trailing buttons sit. */
    private static int barPixels(Capture c) throws Exception {
        File f = File.createTempFile("bar", ".png");
        c.shot(f.getPath());
        BufferedImage img = ImageIO.read(f);
        f.delete();
        double k = img.getWidth() / W;
        int n = 0;
        for (int y = (int) ((BAR_Y - 18) * k); y < (BAR_Y + 18) * k; y++) {
            for (int x = (int) (W / 2 * k); x < img.getWidth(); x++) {
                int p = img.getRGB(x, y);
                if (((p >> 16) & 255) > 120 && ((p >> 8) & 255) > 120 && (p & 255) > 120) {
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * The page publishes new buttons while nothing else on screen moves (edit mode ending from Back, a tab
     * switch, a refresh). The overlay redrew its tree, but the frame that showed it was never painted
     * because the host's loop had already gone idle, so the old Edit or check stayed on screen.
     */
    @Test
    public void anIdleBarShowsNewlyPublishedButtons() throws Exception {
        Capture a = TopBarMorphFrames.open(new FakeSource(), true, "dark");
        a.run(1500);
        assertTrue("Edit and the gear show", barPixels(a) > 200);
        CodexGlass.publishBar(a.host.env, CodexGlass.LAUNCHER, null, java.util.Collections.emptyList());
        a.run(800);
        assertTrue("the bar empties once its screen publishes no buttons", barPixels(a) < 20);
    }

    @Test
    public void editAndCheckFollowEditModeWithASecondHostOpen() throws Exception {
        FakeSource src = new FakeSource();
        Capture a = TopBarMorphFrames.open(src, true, "dark");
        Capture b = TopBarMorphFrames.open(new FakeSource(), true, "dark");
        assertTrue("no check before editing", bluePixels(a) < 50);
        for (int round = 0; round < 3; round++) {
            a.tap(editX(), BAR_Y, 80);
            b.run(100);
            a.run(1200);
            assertTrue("check should show in edit mode, round " + round, bluePixels(a) > 200);
            a.tap(W - 38, BAR_Y, 80);
            b.run(100);
            a.run(1200);
            assertTrue("Edit should come back, round " + round, bluePixels(a) < 50);
        }
    }
}
