package dev.bennett.codexmeter;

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

    State move(float x, float y, float slop) {
        if (state == State.PENDING) {
            float dx = Math.abs(x - downX);
            if (dx > slop && dx > Math.abs(y - downY)) {
                state = State.SCRUBBING;
            }
        }
        return state;
    }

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
