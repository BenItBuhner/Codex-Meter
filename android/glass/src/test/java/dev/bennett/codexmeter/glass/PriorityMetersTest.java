package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public class PriorityMetersTest {
    private static final double W = 393;
    private static final double H = 852;
    private static final double ADD_Y = 226;

    private static void shot(Capture c, String name) {
        String out = System.getProperty("cap.out");
        if (out != null) {
            new File(out).mkdirs();
            c.shot(out + "/" + name + "-" + System.getProperty("cap.scheme", "light") + ".png");
        }
    }

    private static void tap(Capture c, double x, double y) {
        c.host.down(x, y);
        c.run(80);
        c.host.up(x, y);
    }

    @Test
    public void editOffersAddMeterAboveTheSections() {
        FakeSource src = new FakeSource();
        src.priority = true;
        src.pinMeters("Claude Code · Weekly", "Codex · 5-hour");
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        Capture c = new Capture(W, H, 32, 24, 2, System.getProperty("cap.scheme", "light"),
                env -> CodexGlass.dashboard(env, src), makers);
        c.run(2500);
        shot(c, "priority-pinned-meters");

        tap(c, EditModeTest.EX, EditModeTest.EY);
        c.run(1200);
        shot(c, "priority-edit-add-meter");
        assertEquals("Meters is one more section to reorder and hide", FakeSource.METERS, src.priorityOrder.get(0));
        boolean tapped = false;
        for (double y = ADD_Y - 20; y <= ADD_Y + 20 && !tapped; y += 10) {
            tap(c, W / 2, y);
            c.run(300);
            tapped = src.addMeterTaps > 0;
        }
        assertTrue("Add meter sits above the section list and takes a tap", tapped);
        assertEquals("the tap did not flip a section switch", 0, src.hidden.size());
    }

    @Test
    public void thePickerPinsWithASwitch() {
        FakeSource src = new FakeSource();
        src.pinMeters("Claude Code · Weekly", "Codex · 5-hour");
        Map<String, ScreenMaker> makers = new LinkedHashMap<>();
        Capture c = new Capture(W, H, 32, 24, 2, System.getProperty("cap.scheme", "light"),
                env -> CodexGlass.page(env, src, "x:priority_meters"), makers);
        c.run(2500);
        shot(c, "priority-meters-picker");
        GlassModel.Page page = src.page("x:priority_meters");
        assertEquals("Claude Code · Weekly", page.sections.get(0).rows.get(0).title);
        assertTrue(page.sections.get(0).rows.get(0).checked);
        page.sections.get(0).rows.get(2).onToggle.on(true);
        c.run(600);
        assertEquals(3, src.pinned.size());
    }
}
