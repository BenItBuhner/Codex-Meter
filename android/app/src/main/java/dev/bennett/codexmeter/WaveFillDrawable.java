package dev.bennett.codexmeter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import dev.bennett.codexmeter.glass.WaveEdge;

/**
 * One UI's usage wave card as a background, for Material 3 Expressive's meter cards: the card
 * fills from the left to what's left, and the fill's edge ripples exactly as the One UI card's
 * does ({@link WaveEdge}), calm, or fast and spiky when usage is accelerated. The colors come from
 * the design's own scheme. Still under reduced motion.
 */
final class WaveFillDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean moving;
    private final boolean warning;
    private final boolean hasTrack;
    private final float density;
    private float fraction;

    /** {@code trackColor} 0 draws no track (the card's own color shows). */
    WaveFillDrawable(Context context, int fillColor, int trackColor, boolean warning) {
        this.fill.setColor(fillColor);
        this.track.setColor(trackColor);
        this.hasTrack = trackColor != 0;
        this.warning = warning;
        this.moving = !ReducedMotion.isRequested(context);
        this.density = context.getResources().getDisplayMetrics().density;
    }

    void setFraction(double value) {
        this.fraction = (float) Math.max(0, Math.min(1, value));
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float w = b.width();
        float h = b.height();
        if (w <= 0 || h <= 0) {
            return;
        }
        canvas.save();
        canvas.translate(b.left, b.top);
        if (this.hasTrack) {
            canvas.drawRect(0, 0, w, h, this.track);
        }
        if (this.fraction > 0f) {
            float edge = w * this.fraction;
            // reduced motion keeps the wave's shape, just holds it still
            float phase = this.moving ? WaveEdge.phaseAt(SystemClock.uptimeMillis(), this.warning) : 0f;
            this.path.reset();
            this.path.moveTo(0, 0);
            this.path.lineTo(edge, 0);
            {
                int steps = WaveEdge.steps(this.warning);
                for (int i = 1; i <= steps; i++) {
                    this.path.lineTo(WaveEdge.x(edge, i, h, phase, 0f, this.warning, this.density),
                            WaveEdge.y(i, h, this.warning));
                }
            }
            this.path.lineTo(0, h);
            this.path.close();
            canvas.drawPath(this.path, this.fill);
        }
        canvas.restore();
        if (this.moving && this.fraction > 0f && isVisible()) {
            // keep the wave moving: the next frame redraws the card behind it
            scheduleSelf(this::invalidateSelf, SystemClock.uptimeMillis() + 16);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.fill.setAlpha(alpha);
        this.track.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        this.fill.setColorFilter(filter);
        this.track.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
