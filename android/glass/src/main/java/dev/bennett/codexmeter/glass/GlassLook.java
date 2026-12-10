package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.core.GlassStyle;
import com.benitbuhner.glasse.core.GlassStyles;
import com.benitbuhner.glasse.ui.Look;

public final class GlassLook {
    private GlassLook() {}

    public static final class Options {
        public final double tint;

        public Options(double tint) {
            this.tint = Double.isNaN(tint) ? DEFAULT_TINT : Math.max(0, Math.min(1, tint));
        }
    }

    public static final double DEFAULT_TINT = 0.25;

    static final double CLEAREST_TINT_ALPHA = 0.02;
    static final double FULL_TINT_ALPHA = 0.82;

    static final String VERSION = "ios26.4";

    private static volatile Options current = new Options(DEFAULT_TINT);

    public static Options current() {
        return current;
    }

    public static void apply(Options options) {
        current = options;
        if (!VERSION.equals(Look.getVersion())) {
            Look.setGlassVersion(VERSION);
        }
        GlassStyles.setDefaults(style(options));
    }

    public static GlassStyle style(Options o) {
        double alpha = CLEAREST_TINT_ALPHA + (FULL_TINT_ALPHA - CLEAREST_TINT_ALPHA) * o.tint;
        return GlassStyle.EMPTY
                .blur(2.4 + 6.0 * o.tint)
                .saturation(1.45)
                .specular(1.35)
                .shadow(1.15)
                .bezel(18.0)
                .tintAlpha(alpha)
                .light(GlassStyle.EMPTY.tint("#ffffff"))
                .dark(GlassStyle.EMPTY.tint("#1c1c1e"));
    }
}
