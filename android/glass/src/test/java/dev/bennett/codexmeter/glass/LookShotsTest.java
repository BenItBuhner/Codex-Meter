package dev.bennett.codexmeter.glass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.benitbuhner.glasse.core.GlassStyle;
import com.benitbuhner.glasse.demo.Capture;
import com.benitbuhner.glasse.ui.Look;
import com.benitbuhner.glasse.ui.ScreenMaker;
import java.util.LinkedHashMap;
import org.junit.After;
import org.junit.Test;

public class LookShotsTest {
    private static final double W = 393;
    private static final double H = 852;

    @After
    public void reset() {
        GlassLook.apply(new GlassLook.Options(GlassLook.DEFAULT_TINT));
    }

    @Test
    public void theLookSetsMaterialDefaults() {
        assertNotNull(GlassLook.style(new GlassLook.Options(GlassLook.DEFAULT_TINT)));
    }

    @Test
    public void theLookMovesLikeIos264AndBlursTheScrollEdges() {
        Look.setGlassVersion("wwdc25");
        GlassLook.apply(new GlassLook.Options(GlassLook.DEFAULT_TINT));
        assertEquals("ios26.4", Look.getVersion());
        assertEquals("ios26.4", Look.glassLook().getMenuMorph());
        assertEquals("progressive", Look.glassLook().getEdgeEffect());
    }

    @Test
    public void theDefaultVersionIsIos264() {
        assertEquals(GlassLook.IOS_26_4, new GlassLook.Options(GlassLook.DEFAULT_TINT).version);
        assertEquals(GlassLook.IOS_26_4, GlassLook.version(null));
        assertEquals(GlassLook.IOS_26_4, GlassLook.version("ios26.2"));
        assertEquals(GlassLook.IOS_26_4, GlassLook.version("wwdc25"));
        assertEquals(GlassLook.IOS_27, GlassLook.version("ios27"));
    }

    @Test
    public void ios27TurnsOnGlassesIos27LookAndBackAgain() {
        GlassLook.apply(new GlassLook.Options(GlassLook.DEFAULT_TINT, GlassLook.IOS_27));
        assertEquals("ios27", Look.getVersion());
        assertEquals("ios27", Look.glassLook().getMenuMorph());
        assertEquals("rect", Look.glassLook().getEdgeEffect());
        GlassLook.apply(new GlassLook.Options(GlassLook.DEFAULT_TINT, GlassLook.IOS_26_4));
        assertEquals("ios26.4", Look.getVersion());
        assertEquals("progressive", Look.glassLook().getEdgeEffect());
    }

    @Test
    public void tintRunsFromUltraClearToFullyTinted() {
        GlassStyle clear = GlassLook.style(new GlassLook.Options(0.0));
        GlassStyle tinted = GlassLook.style(new GlassLook.Options(1.0));
        assertEquals(GlassLook.CLEAREST_TINT_ALPHA, clear.tintAlpha, 1e-9);
        assertEquals(GlassLook.FULL_TINT_ALPHA, tinted.tintAlpha, 1e-9);
        assertTrue(tinted.blur > clear.blur);
    }

    @Test
    public void shots() {
        String out = System.getProperty("cap.out");
        if (out == null) {
            return;
        }
        String scheme = System.getProperty("cap.scheme", "light");
        Object[][] looks = {
                {"default", new GlassLook.Options(GlassLook.DEFAULT_TINT)},
                {"clear", new GlassLook.Options(0.0)},
                {"tinted", new GlassLook.Options(1.0)},
                {"ios26.4", new GlassLook.Options(GlassLook.DEFAULT_TINT, GlassLook.IOS_26_4)},
                {"ios27", new GlassLook.Options(GlassLook.DEFAULT_TINT, GlassLook.IOS_27)},
        };
        for (Object[] look : looks) {
            GlassLook.apply((GlassLook.Options) look[1]);
            FakeSource src = new FakeSource();
            Capture c = new Capture(W, H, 32, 24, 2, scheme, env -> CodexGlass.dashboard(env, src),
                    new LinkedHashMap<String, ScreenMaker>());
            c.run(2500);
            c.drag(W / 2, 600, W / 2, 250, 300);
            c.run(1500);
            c.shot(out + "/look-" + look[0] + "-" + scheme + ".png");
        }
    }
}
