package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.core.GlassStyle;
import com.benitbuhner.glasse.core.GlassStyles;
import com.benitbuhner.glasse.ui.Look;

public final class GlassLook {
    private GlassLook() {}

    public static final class Options {
        public final double tint;
        /** Glassé's look version: {@link #IOS_26_4} (the default) or {@link #IOS_27} */
        public final String version;

        public Options(double tint) {
            this(tint, IOS_26_4);
        }

        public Options(double tint, String version) {
            this.tint = Double.isNaN(tint) ? DEFAULT_TINT : Math.max(0, Math.min(1, tint));
            this.version = version(version);
        }
    }

    public static final double DEFAULT_TINT = 0.25;

    static final double CLEAREST_TINT_ALPHA = 0.02;
    static final double FULL_TINT_ALPHA = 0.82;

    public static final String IOS_26_4 = "ios26.4";
    public static final String IOS_27 = "ios27";
    static final String VERSION = IOS_26_4;

    /** iOS 27 when asked for; anything else (null, unknown, old names) is iOS 26.4 */
    public static String version(String v) {
        return IOS_27.equals(v) ? IOS_27 : IOS_26_4;
    }

    private static volatile Options current = new Options(DEFAULT_TINT);

    public static Options current() {
        return current;
    }

    public static void apply(Options options) {
        current = options;
        if (!options.version.equals(Look.getVersion())) {
            Look.setGlassVersion(options.version);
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
