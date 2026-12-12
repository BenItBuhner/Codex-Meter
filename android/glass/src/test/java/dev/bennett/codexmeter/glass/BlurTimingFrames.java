package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.io.FileWriter;
import java.util.LinkedHashMap;
import org.junit.Test;

public class BlurTimingFrames {
    private static final double W = 393;
    private static final double H = 852;

    static double sharpness(java.awt.image.BufferedImage img, int y0, int y1) {
        double sum = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = 1; x < img.getWidth(); x++) {
                int a = img.getRGB(x, y), b = img.getRGB(x - 1, y);
                sum += Math.abs(((a >> 8) & 255) - ((b >> 8) & 255));
            }
        }
        return sum / ((y1 - y0) * img.getWidth());
    }

    @Test
    public void record() throws Exception {
        String out = System.getProperty("cap.frames");
        if (out == null) return;
        String dir = out + "/blur";
        new File(dir).mkdirs();
        FakeSource src = new FakeSource();
        Capture c = new Capture(W, H, 32, 24, 1, System.getProperty("cap.scheme", "dark"),
                env -> CodexGlass.dashboard(env, src), new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        try (FileWriter csv = new FileWriter(dir + "/sharp.csv")) {
            c.host.down(200, 600);
            for (int f = 0; f < 90; f++) {
                if (f < 60) c.host.move(200, 600 - (f + 1) * 3);
                if (f == 60) c.host.up(200, 600 - 180);
                c.run(1000.0 / 60);
                String path = String.format("%s/f%03d.png", dir, f);
                c.shot(path);
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new File(path));
                double s = img.getWidth() / W;
                csv.write(f + "," + sharpness(img, (int) (40 * s), (int) (90 * s)) + "\n");
            }
        }
    }
}
