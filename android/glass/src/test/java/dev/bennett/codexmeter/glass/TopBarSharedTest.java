package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.demo.Capture;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.junit.After;
import org.junit.Test;

/** The app's shared top bar: its buttons work from the overlay, stay put during a push, and leave the page's touches alone. */
public class TopBarSharedTest {
    private static final double W = TopBarMorphFrames.W, T = TopBarMorphFrames.T;
    private static final double GEAR_X = W - 38, BACK_X = 38, BAR_Y = T + 32;

    @After
    public void reset() {
        CodexGlass.shared = false;
        CodexGlass.SHARED_BAR = false;
    }

    /** Light chevron pixels where Back rests at the leading end. */
    private static int backPixels(Capture c) throws Exception {
        File f = File.createTempFile("bar", ".png");
        c.shot(f.getPath());
        BufferedImage img = ImageIO.read(f);
        f.delete();
        double k = img.getWidth() / W;
        int n = 0;
        for (int y = (int) ((BAR_Y - 10) * k); y < (BAR_Y + 10) * k; y++) {
            for (int x = (int) ((BACK_X - 10) * k); x < (BACK_X + 10) * k; x++) {
                int p = img.getRGB(x, y);
                if (((p >> 16) & 255) > 60 && ((p >> 8) & 255) > 60 && (p & 255) > 60) {
                    n++;
                }
            }
        }
        return n;
    }

    @Test
    public void settingsOpensAndBackReturnsFromTheSharedBar() {
        Capture c = TopBarMorphFrames.open(new FakeSource(), true, "dark");
        c.tap(GEAR_X, BAR_Y, 80);
        c.run(1500);
        assertEquals(CodexGlass.SETTINGS, c.host.topApp());
        c.tap(BACK_X, BAR_Y, 80);
        c.run(1500);
        assertNull(c.host.topApp());
    }

    @Test
    public void backIsAlreadyAtTheLeadingEndBeforeThePushLands() throws Exception {
        Capture c = TopBarMorphFrames.open(new FakeSource(), true, "dark");
        assertEquals(0, backPixels(c));
        c.tap(GEAR_X, BAR_Y, 80);
        for (int i = 0; i < 120 && c.host.push.value < 0.7; i++) {
            c.run(1000.0 / 60);
        }
        assertTrue(c.host.push.value < 0.95);
        assertTrue("Back should not ride in with the page", backPixels(c) > 0);
    }

    @Test
    public void thePageUnderTheSharedBarStillTakesTouches() {
        FakeSource src = new FakeSource();
        Capture c = TopBarMorphFrames.open(src, true, "dark");
        c.tap(W * 0.4, TopBarMorphFrames.H - 24 - 14 - 31, 80);
        c.run(800);
        assertNotEquals("priority", src.selectedTab());
    }
}
