package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import org.junit.Test;

/** Records tapping More from the first tab (Priority) and from a provider page (-Dcap.merge=dir). */
public class MergeDepthFrames {
    static final double W = 393, H = 852;

    static void rec(String dir, boolean priority, String tab) {
        new File(dir).mkdirs();
        FakeSource src = new FakeSource();
        src.moreTabs = true;
        src.priorityTab = true;
        src.priority = priority;
        src.selectTab(priority ? "priority" : tab);
                Capture c = new Capture(W, H, 32, 24, 1, "light", env -> CodexGlass.dashboard(env, src),
                new LinkedHashMap<String, ScreenMaker>());
        c.run(2500);
        int f = 0;
        c.host.down(MoreTabTest.MORE_X, MoreTabTest.BAR_Y);
        for (int i = 0; i < 70; i++) {
            if (i == 8) c.host.up(MoreTabTest.MORE_X, MoreTabTest.BAR_Y);
            c.run(1000.0 / 60);
            c.shot(String.format("%s/f%03d.png", dir, f++));
        }
    }

    @Test
    public void record() {
        String out = System.getProperty("cap.merge");
        if (out == null) return;
        rec(out + "/priority", true, null);
        rec(out + "/claude", false, "claude_code");
    }
}
