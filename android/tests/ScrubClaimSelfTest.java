package dev.bennett.codexmeter;

/** Chart scrub: sideways or held touches read the chart, vertical ones are left to the page. */
public final class ScrubClaimSelfTest {
    private static final float SLOP = 8f;

    public static void main(String[] args) {
        ScrubClaim claim = new ScrubClaim();
        check(claim.state() == ScrubClaim.State.IDLE, "starts idle");
        claim.down(100f, 100f);
        check(claim.move(102f, 160f, SLOP) == ScrubClaim.State.PENDING, "a vertical drag is not a scrub");
        check(claim.move(120f, 190f, SLOP) == ScrubClaim.State.PENDING, "nor one that drifts sideways while scrolling");
        claim.end();
        claim.down(100f, 100f);
        check(claim.move(104f, 100f, SLOP) == ScrubClaim.State.PENDING, "under the slop nothing is decided");
        check(claim.move(112f, 103f, SLOP) == ScrubClaim.State.SCRUBBING, "a sideways drag scrubs");
        check(claim.move(112f, 300f, SLOP) == ScrubClaim.State.SCRUBBING, "and keeps the touch");
        claim.end();
        check(claim.held() == ScrubClaim.State.IDLE, "a late hold timer does nothing after the finger lifts");
        claim.down(50f, 50f);
        check(claim.held() == ScrubClaim.State.SCRUBBING && claim.downX() == 50f, "a resting finger scrubs where it rests");
        System.out.println("Chart scrub: vertical drags scroll, sideways drags and holds read the chart.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
