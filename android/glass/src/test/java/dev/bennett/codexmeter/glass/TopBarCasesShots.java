package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.demo.Capture;
import java.io.File;
import org.junit.Test;

/** Stills of the shared top bar's other states: the More menu, Edit, a Settings page with its own buttons, a swipe back (-Dcap.cases=dir). */
public class TopBarCasesShots {
    @Test
    public void shots() {
        String out = System.getProperty("cap.cases");
        if (out == null) {
            return;
        }
        new File(out).mkdirs();
        double w = TopBarMorphFrames.W, y = TopBarMorphFrames.T + 32;
        FakeSource src = new FakeSource();
        src.accounts = true;
        Capture c = TopBarMorphFrames.open(src, true, "dark");
        c.tap(w - 110, y, 80);
        c.run(900);
        c.shot(out + "/1-priority-edit.png");
        c.tap(w - 38, y, 80);
        c.run(900);
        src.priority = false;
        src.selectTab("claude_code");
        src.changed();
        c.run(900);
        c.shot(out + "/2-provider.png");
        c.tap(w - 38, y, 80);
        c.run(900);
        c.shot(out + "/3-provider-menu.png");
        c.host.back();
        c.run(900);
        src.priority = true;
        src.selectTab("priority");
        src.changed();
        c.run(600);
        c.tap(w - 38, y, 80);
        c.run(1500);
        c.shot(out + "/4-settings.png");
        c.tap(w / 2, 330, 80);
        c.run(1500);
        c.shot(out + "/5-settings-page.png");
        c.host.back();
        c.run(1500);
        c.host.down(2, 400);
        for (int i = 1; i <= 12; i++) {
            c.host.move(2 + i * 15, 400);
            c.run(1000.0 / 60);
        }
        c.shot(out + "/6-swipe-back-held.png");
        c.host.up(182, 400);
        c.run(1500);
        c.shot(out + "/7-after-swipe.png");
        CodexGlass.shared = false;
    }
}
