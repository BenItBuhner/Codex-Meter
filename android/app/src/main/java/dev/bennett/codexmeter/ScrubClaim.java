package dev.bennett.codexmeter;

/**
 * When a touch on a usage chart starts reading out a moment. The chart sits in a page that scrolls
 * vertically, so a touch only becomes a scrub once it moves sideways past the touch slop or rests
 * for {@link #HOLD_MS}. Until then the page may take it for scrolling. Free of Android for the
 * self-tests.
 */
final class ScrubClaim {
    static final long HOLD_MS = 150L;

    enum State { IDLE, PENDING, SCRUBBING }

    private State state = State.IDLE;
    private float downX;
    private float downY;

    State state() {
        return state;
    }

    void down(float x, float y) {
        state = State.PENDING;
        downX = x;
        downY = y;
    }

    /** The finger moved to {@code x, y}; {@code slop} is the distance that counts as a drag. */
    State move(float x, float y, float slop) {
        if (state == State.PENDING) {
            float dx = Math.abs(x - downX);
            if (dx > slop && dx > Math.abs(y - downY)) {
                state = State.SCRUBBING;
            }
        }
        return state;
    }

    /** The finger has rested since it came down. */
    State held() {
        if (state == State.PENDING) {
            state = State.SCRUBBING;
        }
        return state;
    }

    float downX() {
        return downX;
    }

    void end() {
        state = State.IDLE;
    }
}
