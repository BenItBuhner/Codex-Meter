package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Test;

/** Saves each page scrolled under its bars, light and dark, to look at the scroll-edge effect (-Dcap.edge=dir). */
public class EdgeLookShots {
    @Test
    public void shots() throws Exception {
        String dir = System.getProperty("cap.edge");
        if (dir == null) return;
        new File(dir).mkdirs();
        for (String scheme : new String[]{"light", "dark"}) {
            for (String page : new String[]{"priority", "claude_code", "settings"}) {
                FakeSource src = new FakeSource();
                if (page.equals("claude_code")) src.selectTab(page);
                Capture c = new Capture(393, 852, 32, 24, 2, scheme,
                        env -> page.equals("settings") ? CodexGlass.settings(env, src) : CodexGlass.dashboard(env, src),
                        new LinkedHashMap<String, ScreenMaker>());
                c.run(2500);
                c.host.down(200, 700);
                double y = 700;
                for (int f = 0; f < 20; f++) {
                    y -= 9;
                    c.host.move(200, y);
                    c.run(1000.0 / 60);
                }
                c.run(600);
                c.shot(dir + "/" + page + "-" + scheme + ".png");
                c.host.up(200, y);
            }
        }
    }
}
