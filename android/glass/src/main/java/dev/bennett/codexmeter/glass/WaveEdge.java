package dev.bennett.codexmeter.glass;

/**
 * The One UI usage card's wave: the fill's right edge ripples up and down its height, calm for a
 * normal pace and faster, taller and doubled ("spiky") when usage is accelerated. One UI, Liquid
 * Glass and Material 3 Expressive all draw it from here, so the three keep the exact same motion;
 * each design only picks its own colors.
 */
public final class WaveEdge {
    /** One full wave cycle at a normal pace. */
    public static final long NORMAL_MS = 2400L;
    /** One full wave cycle when usage is accelerated. */
    public static final long WARNING_MS = 950L;

    private WaveEdge() {
    }

    /** How many points the edge is drawn with, top to bottom. */
    public static int steps(boolean warning) {
        return warning ? 36 : 28;
    }

    /** The phase, 0 to 2π, at a time in milliseconds. */
    public static float phaseAt(long millis, boolean warning) {
        long period = warning ? WARNING_MS : NORMAL_MS;
        return (float) (Math.PI * 2 * (millis % period) / period);
    }

    /**
     * The edge's x at point {@code i} of {@link #steps} (1-based), for a fill reaching {@code edge}
     * in a box {@code height} tall. {@code offset} is π for the second card in a pair, so the two
     * ripple out of step.
     */
    public static float x(float edge, int i, float height, float phase, float offset, boolean warning,
            float density) {
        int steps = steps(warning);
        float y = height * i / (float) steps;
        float amplitude = (warning ? 10f : 8f) * density;
        float envelope = (float) Math.sin(Math.PI * y / height);
        float angle = (float) ((warning ? Math.PI * 4 : Math.PI * 2) * y / height + phase + offset);
        return edge + amplitude * envelope * (float) Math.sin(angle);
    }

    /** The y of point {@code i}. */
    public static float y(int i, float height, boolean warning) {
        return height * i / (float) steps(warning);
    }
}
