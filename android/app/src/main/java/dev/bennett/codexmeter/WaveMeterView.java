package dev.bennett.codexmeter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import dev.bennett.codexmeter.glass.WaveEdge;

/**
 * One UI's usage wave as a meter bar for Material 3 Expressive: a rounded track whose fill's edge
 * ripples exactly as the One UI card's does ({@link WaveEdge}), calm, or fast and spiky when usage
 * is accelerated. The colors come from the design's own scheme. Still under reduced motion.
 */
final class WaveMeterView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clip = new Path();
    private final android.graphics.RectF box = new android.graphics.RectF();
    private final boolean moving;
    private final boolean warning;
    private final float radius;
    private float fraction;

    WaveMeterView(Context context, int fillColor, int trackColor, boolean warning) {
        super(context);
        this.fill.setColor(fillColor);
        this.track.setColor(trackColor);
        this.warning = warning;
        this.moving = !ReducedMotion.isRequested(context);
        this.radius = 12 * context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setFraction(double value) {
        this.fraction = (float) Math.max(0, Math.min(1, value));
        invalidate();
    }

    float fraction() {
        return this.fraction;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int h = Math.round(40 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(h, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        this.box.set(0, 0, w, h);
        canvas.drawRoundRect(this.box, this.radius, this.radius, this.track);
        if (this.fraction > 0f) {
            float density = getResources().getDisplayMetrics().density;
            float edge = w * this.fraction;
            float phase = WaveEdge.phaseAt(SystemClock.uptimeMillis(), this.warning);
            this.path.reset();
            this.path.moveTo(0, 0);
            this.path.lineTo(edge, 0);
            if (!this.moving) {
                this.path.lineTo(edge, h);
            } else {
                int steps = WaveEdge.steps(this.warning);
                for (int i = 1; i <= steps; i++) {
                    this.path.lineTo(WaveEdge.x(edge, i, h, phase, 0f, this.warning, density),
                            WaveEdge.y(i, h, this.warning));
                }
            }
            this.path.lineTo(0, h);
            this.path.close();
            this.clip.reset();
            this.clip.addRoundRect(this.box, this.radius, this.radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(this.clip);
            canvas.drawPath(this.path, this.fill);
            canvas.restore();
        }
        if (this.moving && this.fraction > 0f && isShown()) {
            postInvalidateOnAnimation();
        }
    }
}
