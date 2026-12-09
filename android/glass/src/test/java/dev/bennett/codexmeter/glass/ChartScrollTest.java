package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.util.Arrays;
import java.util.LinkedHashMap;
import org.jetbrains.skia.Bitmap;
import org.jetbrains.skia.Image;
import org.junit.Assert;
import org.junit.Test;

/**
 * The Usage history chart reads out a moment under a finger that moves sideways. A vertical drag
 * that starts on it scrolls the page exactly as one that starts beside it.
 */
public class ChartScrollTest {
    private static final double W = 393;
    private static final double H = 852;
    private static final double CHART_Y = 460;

    @Test
    public void aVerticalDragOnTheChartScrollsThePage() {
        byte[] onChart = afterDrag(150, CHART_Y, 150, CHART_Y + 110);
        byte[] besideChart = afterDrag(150, 300, 150, 410);
        Assert.assertArrayEquals("the chart kept a vertical drag instead of letting the page scroll",
                besideChart, onChart);
        Assert.assertFalse("the page did not scroll at all", Arrays.equals(onChart, afterDrag(150, 300, 150, 300)));
    }

    @Test
    public void aSidewaysDragOnTheChartReadsOutAMoment() {
        Capture c = scrolledToChart();
        byte[] rest = pixels(c);
        c.host.down(150, CHART_Y);
        c.run(40);
        c.host.move(175, CHART_Y);
        c.run(40);
        c.host.move(210, CHART_Y);
        c.run(300);
        Assert.assertFalse("a sideways drag showed no readout", Arrays.equals(rest, pixels(c)));
        c.host.up(210, CHART_Y);
        c.run(600);
        Assert.assertArrayEquals("lifting the finger clears the readout", rest, pixels(c));
    }

    private static byte[] afterDrag(double x0, double y0, double x1, double y1) {
        Capture c = scrolledToChart();
        c.drag(x0, y0, x1, y1, 300);
        c.run(2500);
        return pixels(c);
    }

    private static Capture scrolledToChart() {
        FakeSource src = new FakeSource();
        Capture c = new Capture(W, H, 32, 24, 1, "light", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2000);
        c.drag(W / 2, 650, W / 2, 330, 400);
        c.run(2500);
        return c;
    }

    private static byte[] pixels(Capture c) {
        Image image = c.image();
        Bitmap bitmap = new Bitmap();
        bitmap.allocN32Pixels(image.getWidth(), image.getHeight(), false);
        image.readPixels(bitmap, 0, 0);
        return bitmap.readPixels(bitmap.getImageInfo(), bitmap.getRowBytes(), 0, 0);
    }
}
