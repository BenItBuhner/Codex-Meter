package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

/** Records Priority to Settings and back at 60 fps, with the app's shared top bar or (-Dcap.own=true) with each
 *  screen drawing its own buttons as before (-Dcap.bar=dir). */
public class TopBarMorphFrames {
    static final double W = 393, H = 852, T = 40, B = 24;

    static Capture open(FakeSource src, boolean sharedBar, String scheme) {
        CodexGlass.setDuoMode(CodexGlass.DUO_OFF);
        src.priorityTab = true;
        src.priority = true;
        src.selectTab("priority");
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        makers.put(CodexGlass.SETTINGS, env -> CodexGlass.settings(env, src));
        Capture c = new Capture(W, H, T, B, 2, scheme, env -> CodexGlass.dashboard(env, src), makers);
        if (sharedBar) {
            CodexGlass.SHARED_BAR = true;
            CodexGlass.attach(c.host);
        }
        src.onSettings = () -> c.host.open(CodexGlass.SETTINGS, false);
        c.run(2500);
        return c;
    }

    @Test
    public void frames() {
        String out = System.getProperty("cap.bar");
        if (out == null) {
            return;
        }
        new File(out).mkdirs();
        Capture c = open(new FakeSource(), !Boolean.getBoolean("cap.own"), System.getProperty("cap.scheme", "dark"));
        int f = 0;
        for (int i = 0; i < 200; i++) {
            if (i == 10) c.host.down(W - 38, T + 32);
            if (i == 14) c.host.up(W - 38, T + 32);
            if (i == 110) c.host.back();
            c.run(1000.0 / 60);
            c.shot(String.format("%s/f%03d.png", out, f++));
        }
        CodexGlass.shared = false;
    }
}
