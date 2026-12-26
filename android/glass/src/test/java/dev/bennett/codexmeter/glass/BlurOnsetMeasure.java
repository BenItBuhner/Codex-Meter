package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.io.FileWriter;
import java.util.LinkedHashMap;
import org.junit.Test;

/** Measures, per page and scroll speed, how many 60 fps frames pass between the first scroll movement and the
 *  top scroll-edge blur reaching 90 % of its settled strength (-Dcap.onset=dir). */
public class BlurOnsetMeasure {
    private static final double W = 393, H = 852;
    static final boolean HOLD = Boolean.getBoolean("cap.hold");

    interface Make { com.benitbuhner.glasse.ui.Screen make(com.benitbuhner.glasse.ui.Env env, FakeSource s); }

    static double[] run(String dir, String name, Make make, String tab, double speed) throws Exception {
        FakeSource src = new FakeSource();
        if (tab != null) src.selectTab(tab);
        Capture c = new Capture(W, H, 32, 24, 1, "dark", env -> make.make(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        double[] s = new double[70];
        c.host.down(200, 700);
        double y = 700;
        for (int f = 0; f < s.length; f++) {
            int stop = HOLD ? 4 : 12;
            if (f < stop) { y -= speed; c.host.move(200, y); }
            if (f == 12 && !HOLD) c.host.up(200, y);
            c.run(1000.0 / 60);
            new File(dir + "/" + name).mkdirs();
            String path = String.format("%s/%s/f%03d.png", dir, name, f);
            c.shot(path);
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new File(path));
            double k = img.getWidth() / W;
            s[f] = BlurTimingFrames.sharpness(img, (int) (20 * k), (int) (100 * k));
        }
        return s;
    }

    @Test
    public void measure() throws Exception {
        String dir = System.getProperty("cap.onset");
        if (dir == null) return;
        new File(dir).mkdirs();
        try (FileWriter out = new FileWriter(dir + "/onset.csv")) {
            for (String page : new String[]{"priority", "claude_code", "settings"}) {
                for (double speed : new double[]{2, 6, 25, 60}) {
                    Make m = page.equals("settings") ? (env, s) -> CodexGlass.settings(env, s)
                            : (env, s) -> CodexGlass.dashboard(env, s);
                    double[] s = run(dir, page + "-" + (int) speed, m, page.equals("settings") ? null
                            : page.equals("priority") ? null : page, speed);
                    StringBuilder b = new StringBuilder(page + "," + (int) speed);
                    for (double v : s) b.append(',').append(String.format("%.2f", v));
                    out.write(b + "\n");
                }
            }
        }
    }
}
