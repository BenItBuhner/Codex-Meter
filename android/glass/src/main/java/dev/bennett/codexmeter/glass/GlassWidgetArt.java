package dev.bennett.codexmeter.glass;

import com.benitbuhner.glasse.core.DefaultGlass;
import com.benitbuhner.glasse.outside.OutsideGlass;
import com.benitbuhner.glasse.port.Sk;
import com.benitbuhner.glasse.port.Smooth;
import org.jetbrains.skia.Canvas;
import org.jetbrains.skia.ClipMode;
import org.jetbrains.skia.FilterBlurMode;
import org.jetbrains.skia.Image;
import org.jetbrains.skia.MaskFilter;
import org.jetbrains.skia.Paint;
import org.jetbrains.skia.Path;
import org.jetbrains.skia.RRect;
import org.jetbrains.skia.Surface;

public final class GlassWidgetArt {
    private GlassWidgetArt() {}

    public static final double MARGIN = 4;
    static final double SHADOW_DY = 0;
    static final double SHADOW_BLUR = 2.5;
    public static final double RADIUS = 24;

    public static double tint(int opacity) {
        if (opacity <= 0) {
            return 0;
        }
        return Math.min(0.7, 0.25 + 0.45 * (opacity - 56) / 44.0);
    }

    public static double fill(int opacity, boolean dark) {
        if (opacity <= 0) {
            return 0;
        }
        double base = 0.36 + 0.46 * (opacity - 56) / 44.0;
        return Math.min(0.86, dark ? base + 0.06 : base);
    }

    public static Image render(Image backdrop, double bx, double by, int wPx, int hPx,
            double density, boolean dark, int opacity) {
        double w = Math.max(8, wPx / density - 2 * MARGIN);
        double h = Math.max(8, hPx / density - 2 * MARGIN);
        double r = Math.min(RADIUS, Math.min(w, h) / 2);
        OutsideGlass.Spec spec = new OutsideGlass.Spec(w, h, r, density, dark ? "dark" : "light",
                MARGIN, false, 5.0, DefaultGlass.bezel, DefaultGlass.thickness, tint(opacity));
        Image glass = OutsideGlass.render(backdrop, bx + MARGIN * density, by + MARGIN * density, spec);
        Surface surface = Surface.Companion.makeRasterN32Premul(glass.getWidth(), glass.getHeight());
        Canvas c = surface.getCanvas();
        c.save();
        c.scale((float) density, (float) density);
        shadow(c, w, h, r, Sk.col(0, 0, 0, dark ? 0.30 : 0.14));
        if (backdrop == null) {
            Paint p = dark ? Sk.paint(Sk.col(28, 28, 30, fill(opacity, dark)))
                    : Sk.paint(Sk.col(250, 250, 252, fill(opacity, dark)));
            Smooth.drawRRect(c, Sk.rrect(MARGIN, MARGIN, w, h, r), p);
        }
        c.restore();
        c.drawImage(glass, 0, 0);
        return surface.makeImageSnapshot();
    }

    private static void shadow(Canvas c, double w, double h, double r, float[] color) {
        Paint p = Sk.paint(color);
        p.setMaskFilter(MaskFilter.Companion.makeBlur(FilterBlurMode.NORMAL, (float) (SHADOW_BLUR / 2), false));
        RRect outline = Sk.rrect(MARGIN, MARGIN, w, h, r);
        c.save();
        Smooth.clipRRect(c, outline, ClipMode.DIFFERENCE, true);
        Path path = Smooth.path(MARGIN, MARGIN + SHADOW_DY, w, h, r);
        if (path != null) {
            c.drawPath(path, p);
        } else {
            c.drawRRect(Sk.rrect(MARGIN, MARGIN + SHADOW_DY, w, h, r), p);
        }
        c.restore();
    }
}
