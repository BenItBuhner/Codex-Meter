package dev.bennett.codexmeter;

import java.net.URI;
import dev.bennett.codexmeter.wear.WearSettingsState;
import dev.bennett.codexmeter.wear.WearSurfaceMode;
import dev.bennett.codexmeter.wear.WearSyncStatus;
import dev.bennett.codexmeter.wear.WearUsageState;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

public final class ParserSelfTest {
    public static void main(String[] args) throws Exception {
        testStandardUsage();
        testSharedCodexFixtures();
        testGoStyleSingleWindow();
        testMonthlyWindow();
        testWindowIdentification();
        testAdditionalLimits();
        testPrimaryLimitWinsOverAdditional();
        testOptionalUsageSections();
        testUsageCredits();
        testSpendControl();
        testSpendControlLivePayload();
        testUsageCreditsAutoHide();
        testResetCreditsAutoHide();
        testDashboardSectionOrder();
        testUnusableWindowsIgnored();
        testNextResetSelection();
        testCelebrationDetection();
        testResetCreditExpiry();
        testResetCountdownFollowsApiTimeline();
        testResetCreditExpiryAutoApply();
        testResetCreditLowUsageAutoUse();
        testClaudeSavedResets();
        testClaudeResetAutoUse();
        testLowUsageAlertDedup();
        testUsageHistory();
        testUsagePace();
        testPlanPricing();
        testPlanPricingPerProvider();
        testHistoryAfterIdleReset();
        testUsageStats();
        testHistorySections();
        testAdaptiveRefreshPolicy();
        testNowBarAutoStart();
        testNowBarDisplayModes();
        testWearSurfaceModes();
        testWearSettingsState();
        testWearSyncState();
        testNowBarPercentModes();
        testJwtMerge();
        testPkce();
        testWidgetOptions();
        testWidgetMeters();
        testOnboardingFlow();
        testOAuthBrowserPage();
        testReleaseVersions();
        testGitHubReleases();
        testText();
        testUpdateChannel();
        testReleaseChecksums();
        testReleaseNotesMarkdown();
        testReleaseUpdatePolicy();
        testUpdateCheckFrequency();
        testDiagnosticSanitizer();
        testSettingsTransfer();
        testUsageProviders();
        testWidgetProviders();
        testClaudeUsageParsing();
        testClaudeOAuthRequests();
        testGrokBuildUsageParsing();
        testGrokBuildAuth();
        System.out.println("All parser, updater, OAuth, onboarding, and widget-option self-tests passed.");
    }

    private static void testDiagnosticSanitizer() {
        String jwt = "abcdefghijklmnop.qrstuvwxyzABCDE.FGHIJKLMNOP";
        String input = "Authorization: Bearer top-secret "
                + "access_token=\"access-secret\" refresh_token=refresh-secret "
                + "Cookie: session=private-cookie email=user@example.com jwt=" + jwt + " "
                + "https://example.com/callback?code=oauth-code&state=oauth-state";
        String redacted = DiagnosticSanitizer.redact(input);
        check(!redacted.contains("top-secret"), "bearer token redacted");
        check(!redacted.contains("access-secret"), "access token redacted");
        check(!redacted.contains("refresh-secret"), "refresh token redacted");
        check(!redacted.contains("private-cookie"), "cookie redacted");
        check(!redacted.contains("user@example.com"), "email redacted");
        check(!redacted.contains(jwt), "JWT redacted");
        check(!redacted.contains("oauth-code"), "OAuth code redacted");
        check(!redacted.contains("oauth-state"), "OAuth state redacted");
        check(redacted.contains("[REDACTED]"), "redaction marker present");
        check("https://example.com:8443/path/to/resource".equals(
                        DiagnosticSanitizer.safeUrl(
                                "https://example.com:8443/path/to/resource?token=secret#fragment")),
                "safe URL strips query and fragment");
        check("The authorization server returned an error.".equals(
                        DiagnosticSanitizer.redact(
                                "The authorization server returned an error.")),
                "ordinary authorization wording remains readable");
        System.out.println("Diagnostic sanitizer strips credentials, identity, and URL queries.");
    }

    private static void testResetCountdownFollowsApiTimeline() {
        UsageWindow unusedNoReset = new UsageWindow(0, 18000L, 0L, 0L);
        UsageWindow unusedWithResetAt = new UsageWindow(0, 18000L, 0L, 2000000000L);
        UsageWindow unusedWithResetAfter = new UsageWindow(0, 18000L, 600L, 0L);
        UsageWindow usedNoReset = new UsageWindow(37, 18000L, 0L, 0L);
        UsageWindow usedWithReset = new UsageWindow(37, 18000L, 600L, 2000000000L);
        check(unusedNoReset.remainingPercent() == 100, "unused window remaining");
        check(!unusedNoReset.showsResetCountdown(),
                "unused window without API reset stays blank");
        check(unusedWithResetAt.showsResetCountdown(),
                "100% remaining still shows API reset_at");
        check(unusedWithResetAfter.showsResetCountdown(),
                "100% remaining still shows API reset_after");
        check(!usedNoReset.showsResetCountdown(),
                "used window without API reset stays blank");
        check(usedWithReset.showsResetCountdown(),
                "used window with API reset shows countdown");
        System.out.println("Reset countdown follows the API timeline, including at 100% remaining.");
    }

    private static void testLowUsageAlertDedup() {
        long windowSeconds = TimeUnit.HOURS.toSeconds(5);
        long reset = 2_000_000_000_000L;
        check(UsageWindow.shouldAnnounceLowUsage(0L, reset, windowSeconds),
                "first low-usage sighting announces");
        check(!UsageWindow.shouldAnnounceLowUsage(reset, reset, windowSeconds),
                "exact same reset does not re-announce");
        check(!UsageWindow.shouldAnnounceLowUsage(reset, reset + TimeUnit.SECONDS.toMillis(1),
                        windowSeconds),
                "one-second reset drift does not re-announce");
        check(!UsageWindow.shouldAnnounceLowUsage(reset, reset + TimeUnit.MINUTES.toMillis(1),
                        windowSeconds),
                "one-minute reset drift does not re-announce");
        check(!UsageWindow.shouldAnnounceLowUsage(reset, reset + TimeUnit.MINUTES.toMillis(14),
                        windowSeconds),
                "sub-tolerance drift does not re-announce");
        check(UsageWindow.shouldAnnounceLowUsage(reset,
                        reset + TimeUnit.HOURS.toMillis(5), windowSeconds),
                "next five-hour window announces again");
        check(UsageWindow.sameResetWindow(reset, windowSeconds,
                        reset + TimeUnit.SECONDS.toMillis(45), windowSeconds),
                "nearby resets are the same window");
        check(!UsageWindow.sameResetWindow(reset, windowSeconds,
                        reset + TimeUnit.HOURS.toMillis(5), windowSeconds),
                "hours-apart resets are distinct windows");
        long fetchedAt = reset - TimeUnit.HOURS.toMillis(2);
        UsageWindow relative = new UsageWindow(75, windowSeconds,
                TimeUnit.HOURS.toSeconds(2), 0L);
        long computed = relative.effectiveResetAtMillis(fetchedAt);
        check(computed == reset, "reset-after fallback yields absolute reset");
        check(!UsageWindow.shouldAnnounceLowUsage(reset,
                        relative.effectiveResetAtMillis(fetchedAt + 500L), windowSeconds),
                "millisecond fetch skew with reset-after does not re-announce");
        System.out.println("Low-usage alert dedupe: one shot per window despite reset drift.");
    }

    private static void testUsagePace() {
        long now = 2_000_000_000_000L;
        long hour = TimeUnit.HOURS.toMillis(1);
        long week = TimeUnit.DAYS.toMillis(7);
        UsageWindow fastWeekly = new UsageWindow(15, TimeUnit.DAYS.toSeconds(7), 0L,
                (now - hour + week) / 1000L);
        UsagePace.Assessment fast = UsagePace.assess(
                fastWeekly, now, now, UsagePace.BALANCED);
        check(fast.available, "weekly pace is available after a meaningful sample");
        check(fast.accelerated, "15% of a weekly quota in one hour is accelerated");
        UsageWindow usedUp = new UsageWindow(100, TimeUnit.DAYS.toSeconds(7), 0L,
                (now - hour + week) / 1000L);
        check(!UsagePace.assess(usedUp, now, now, UsagePace.BALANCED).accelerated,
                "a used-up limit is not running out early: it already ran out");
        check(Math.abs(fast.estimatedTotalMillis - TimeUnit.MINUTES.toMillis(400))
                        < TimeUnit.MINUTES.toMillis(1),
                "15 percent per hour projects roughly 6 hours 40 minutes total");
        UsageWindow fallbackWeekly = new UsageWindow(15, TimeUnit.DAYS.toSeconds(7),
                TimeUnit.DAYS.toSeconds(7) - TimeUnit.HOURS.toSeconds(1), 0L);
        UsagePace.Assessment fallback = UsagePace.assess(
                fallbackWeekly, now, now, UsagePace.BALANCED);
        check(fallback.available && fallback.accelerated,
                "reset-after fallback produces the same full-window pace");

        UsageWindow sameRateFiveHour = new UsageWindow(15, TimeUnit.HOURS.toSeconds(5), 0L,
                (now - hour + TimeUnit.HOURS.toMillis(5)) / 1000L);
        UsagePace.Assessment sustainable = UsagePace.assess(
                sameRateFiveHour, now, now, UsagePace.BALANCED);
        check(sustainable.available && !sustainable.accelerated,
                "same consumption rate lasts beyond a five-hour reset");

        // 15% used in the first hour of a 5-hour window, same pace: 30% at the 2h mark and
        // 75% at reset. The chart projects toward that instead of a flat line.
        check(Math.abs(UsagePace.projectedUsedPercent(sustainable, now, 15d, now + hour) - 30d)
                        < 0.5d,
                "projection climbs at the estimated burn rate");
        check(Math.abs(UsagePace.projectedUsedPercent(sustainable, now, 15d,
                        sustainable.resetAtMillis) - 75d) < 0.5d,
                "projection lands at the reset level when it will not run out");
        check(UsagePace.projectedUsedPercent(fast, now, 15d, now + week) == 100d,
                "projection never passes 100%");

        UsageWindow pausedWeekly = new UsageWindow(15, TimeUnit.DAYS.toSeconds(7), 0L,
                (now + TimeUnit.DAYS.toMillis(3) + TimeUnit.HOURS.toMillis(12)) / 1000L);
        UsagePace.Assessment paused = UsagePace.assess(
                pausedWeekly, now, now, UsagePace.BALANCED);
        check(paused.available && !paused.accelerated,
                "idle time remains in the full-window average and reduces noise");

        UsageWindow borderline = new UsageWindow(55, TimeUnit.HOURS.toSeconds(5), 0L,
                (now + TimeUnit.HOURS.toMillis(3)) / 1000L);
        check(UsagePace.assess(borderline, now, now, UsagePace.SENSITIVE).accelerated,
                "sensitive policy warns before reset");
        check(UsagePace.assess(borderline, now, now, UsagePace.BALANCED).accelerated,
                "balanced policy warns at 75 percent projected coverage");
        check(!UsagePace.assess(borderline, now, now, UsagePace.RELAXED).accelerated,
                "relaxed policy requires a more severe shortfall");
        UsagePace.Assessment offWarning = UsagePace.assess(
                fastWeekly, now, now, UsagePace.OFF);
        check(offWarning.available && !offWarning.accelerated,
                "off sensitivity keeps estimates without accelerated warnings");
        check(!UsagePace.warningsEnabled(UsagePace.OFF),
                "off sensitivity disables warning triggers");

        UsageWindow tinySample = new UsageWindow(4, TimeUnit.DAYS.toSeconds(7), 0L,
                (now - hour + week) / 1000L);
        check(!UsagePace.assess(tinySample, now, now, UsagePace.BALANCED).available,
                "balanced policy suppresses low-percentage sample noise");
        check(UsagePace.assess(tinySample, now, now, UsagePace.SENSITIVE).available,
                "sensitive policy accepts earlier samples");

        UsageSnapshot both = new UsageSnapshot("pro", true, false, sameRateFiveHour,
                fastWeekly, now);
        check(UsagePace.mostAcceleratedWindow(both, now, UsagePace.BALANCED)
                        == UsagePace.WINDOW_WEEKLY,
                "accelerated window selection identifies weekly quota");
        check(UsagePace.mostAcceleratedWindow(both, now, UsagePace.OFF)
                        == UsagePace.WINDOW_NONE,
                "off sensitivity never selects an accelerated window");
        UsageWindow fastMonthly = new UsageWindow(15, TimeUnit.DAYS.toSeconds(30), 0L,
                (now - 12L * hour + TimeUnit.DAYS.toMillis(30)) / 1000L);
        UsageSnapshot monthlyOnly = new UsageSnapshot("free", true, false, null, null,
                fastMonthly, java.util.Collections.emptyList(), null, -1, now);
        check(UsagePace.mostAcceleratedWindow(monthlyOnly, now, UsagePace.BALANCED)
                        == UsagePace.WINDOW_MONTHLY,
                "accelerated window selection covers the monthly free-tier quota");
        check(UsagePace.BALANCED.equals(UsagePace.normalizeSensitivity("invalid")),
                "invalid sensitivity falls back to balanced");
        check(UsagePace.OFF.equals(UsagePace.normalizeSensitivity(UsagePace.OFF)),
                "off sensitivity is preserved");
        check(!UsagePace.assess(fastWeekly, now, fast.resetAtMillis, UsagePace.BALANCED).available,
                "expired windows do not produce stale warnings");
        System.out.println("Usage-pace demo: 15% of a week in one hour projects about 6h 40m.");
    }

    /**
     * Claude Code saved resets drop usage to zero without moving the weekly reset. The estimate
     * must restart from the reset instead of averaging post-reset usage over the whole week.
     */
    private static void testInWindowResetPace(long start) {
        long hour = TimeUnit.HOURS.toMillis(1);
        long weekSeconds = TimeUnit.DAYS.toSeconds(7);
        long weeklyReset = start + TimeUnit.DAYS.toMillis(7);
        UsageHistory weekly = UsageHistory.empty(UsageHistory.WEEKLY);
        // Steady climb to 70% over the first 66 hours of the week.
        for (int h = 6; h <= 66; h += 6) {
            weekly = weekly.append(new UsageWindow(h * 70 / 66, weekSeconds, 0L,
                    weeklyReset / 1000L), start + h * hour);
        }
        long resetSampleAt = start + 67 * hour;
        weekly = weekly.append(new UsageWindow(0, weekSeconds, 0L, weeklyReset / 1000L),
                resetSampleAt);
        check(weekly.inWindowResetAtMillis() == resetSampleAt,
                "a drop to zero inside the window marks a saved reset");
        long now = resetSampleAt + 2 * hour;
        weekly = weekly.append(new UsageWindow(5, weekSeconds, 0L, weeklyReset / 1000L),
                resetSampleAt + hour);
        UsageWindow afterReset = new UsageWindow(10, weekSeconds, 0L, weeklyReset / 1000L);
        weekly = weekly.append(afterReset, now);
        check(weekly.samplesSinceInWindowReset().size() == 3,
                "burn trend only uses samples taken after the saved reset");
        UsagePace.Assessment wholeWeek = UsagePace.assess(afterReset, now, now,
                UsagePace.BALANCED);
        UsagePace.Assessment sinceReset = UsagePace.assess(afterReset, weekly, now, now,
                UsagePace.BALANCED);
        check(wholeWeek.estimatedRemainingMillis > TimeUnit.DAYS.toMillis(20),
                "averaging over the whole week badly overestimates after a saved reset");
        check(sinceReset.available && Math.abs(sinceReset.estimatedRemainingMillis - 18 * hour)
                        < hour,
                "10% in two hours since a saved reset runs out in about 18 hours");
        check(sinceReset.accelerated, "fast use after a saved reset is flagged as accelerated");
        check(sinceReset.resetAtMillis == weeklyReset, "a saved reset keeps the weekly deadline");

        // A one-point dip is rounding noise, not a reset.
        UsageHistory jitter = UsageHistory.empty(UsageHistory.WEEKLY)
                .append(new UsageWindow(20, weekSeconds, 0L, weeklyReset / 1000L), start + hour)
                .append(new UsageWindow(19, weekSeconds, 0L, weeklyReset / 1000L),
                        start + 2 * hour);
        check(jitter.inWindowResetAtMillis() == 0L, "a one-point dip is not a saved reset");

        // A reset that moves the deadline (Codex) starts a new window; nothing extra to detect.
        UsageHistory moved = UsageHistory.empty(UsageHistory.WEEKLY)
                .append(new UsageWindow(60, weekSeconds, 0L, weeklyReset / 1000L), start + hour)
                .append(new UsageWindow(2, weekSeconds, 0L,
                        (start + 2 * hour + TimeUnit.DAYS.toMillis(7)) / 1000L), start + 2 * hour);
        check(moved.inWindowResetAtMillis() == 0L,
                "a reset that restarts the week is handled as a new window");

        // History from a different window never shifts the current estimate.
        UsageWindow nextWeek = new UsageWindow(10, weekSeconds, 0L,
                (weeklyReset + TimeUnit.DAYS.toMillis(7)) / 1000L);
        long nextNow = weeklyReset + TimeUnit.DAYS.toMillis(1);
        check(UsagePace.assess(nextWeek, weekly, nextNow, nextNow, UsagePace.BALANCED)
                        .estimatedExhaustionAtMillis
                        == UsagePace.assess(nextWeek, nextNow, nextNow, UsagePace.BALANCED)
                        .estimatedExhaustionAtMillis,
                "a saved reset from an older window is ignored");
        System.out.println("Saved reset pace: 10% in 2h after a mid-week reset projects ~18h.");
    }

    private static void testUsageHistory() throws Exception {
        long start = 2_000_000_000_000L;
        long reset = start + TimeUnit.HOURS.toMillis(5);
        UsageHistory history = UsageHistory.empty(UsageHistory.FIVE_HOUR);
        history = history.append(new UsageWindow(5, TimeUnit.HOURS.toSeconds(5), 0L,
                reset / 1000L), start + TimeUnit.MINUTES.toMillis(5));
        history = history.append(new UsageWindow(5, TimeUnit.HOURS.toSeconds(5), 0L,
                reset / 1000L), start + TimeUnit.MINUTES.toMillis(6));
        check(history.samples.size() == 1, "near-identical history samples are coalesced");
        history = history.append(new UsageWindow(20, TimeUnit.HOURS.toSeconds(5), 0L,
                reset / 1000L), start + TimeUnit.MINUTES.toMillis(20));
        check(history.currentWindowSamples().size() == 2, "same-window samples are retained");
        check(history.observedBurnRate() > 0d, "sustained usage produces an observed burn rate");

        UsageWindow current = new UsageWindow(20, TimeUnit.HOURS.toSeconds(5), 0L,
                reset / 1000L);
        long observed = start + TimeUnit.MINUTES.toMillis(20);
        UsagePace.Assessment baseline = UsagePace.assess(current, observed, observed,
                UsagePace.BALANCED);
        UsagePace.Assessment refined = UsagePace.assess(current, history, observed, observed,
                UsagePace.BALANCED);
        check(refined.available, "history-refined pace is available");
        check(refined.estimatedExhaustionAtMillis != baseline.estimatedExhaustionAtMillis,
                "history changes the estimate after a meaningful trend");

        long nextReset = reset + TimeUnit.HOURS.toMillis(5);
        history = history.append(new UsageWindow(1, TimeUnit.HOURS.toSeconds(5), 0L,
                nextReset / 1000L), reset + TimeUnit.MINUTES.toMillis(2));
        check(history.completedWindowCount() == 1, "reset boundary creates a historical window");
        check(history.currentWindowSamples().size() == 1, "latest reset window is isolated");
        check(history.recentWindows(5).size() == 2,
                "chart receives current and completed historical windows");

        testInWindowResetPace(start);

        UsageHistory restored = UsageHistory.fromJson(history.toJson(), UsageHistory.FIVE_HOUR);
        check(restored.samples.size() == history.samples.size(), "usage history JSON round trip");
        check(UsageHistory.WEEKLY.equals(
                        UsageHistory.empty(UsageHistory.WEEKLY).kind),
                "weekly history kind is preserved");
        check(UsageHistory.MONTHLY.equals(
                        UsageHistory.empty(UsageHistory.MONTHLY).kind),
                "monthly history kind is preserved");
        UsageHistory monthly = UsageHistory.empty(UsageHistory.MONTHLY).append(
                new UsageWindow(12, TimeUnit.DAYS.toSeconds(30), 0L,
                        (start + TimeUnit.DAYS.toMillis(30)) / 1000L), start);
        check(monthly.samples.size() == 1
                        && UsageHistory.MONTHLY.equals(
                        UsageHistory.fromJson(monthly.toJson(), UsageHistory.MONTHLY).kind),
                "monthly history samples round-trip with their kind");
        System.out.println("Usage-history demo: local samples produce reset-aware burn trends.");
    }

    private static void testAdaptiveRefreshPolicy() {
        long now = 2_000_000_000_000L;
        UsageWindow healthy = new UsageWindow(5, TimeUnit.HOURS.toSeconds(5), 0L,
                (now + TimeUnit.HOURS.toMillis(4)) / 1000L);
        UsageWindow mid = new UsageWindow(60, TimeUnit.HOURS.toSeconds(5), 0L,
                (now + TimeUnit.HOURS.toMillis(2)) / 1000L);
        UsageWindow low = new UsageWindow(92, TimeUnit.HOURS.toSeconds(5), 0L,
                (now + TimeUnit.HOURS.toMillis(2)) / 1000L);
        UsageWindow nearReset = new UsageWindow(20, TimeUnit.HOURS.toSeconds(5), 0L,
                (now + TimeUnit.MINUTES.toMillis(10)) / 1000L);

        check(AdaptiveRefreshPolicy.chooseMinutes(null, 0.0d, 12, 0, now) == 30,
                "automatic refresh uses a balanced interval before data exists");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, healthy, null, now),
                        0.0d, 12, 0, now) == 60,
                "healthy quota refreshes less often");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, mid, null, now),
                        0.0d, 12, 0, now) == 15,
                "lower quota increases refresh frequency");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, low, null, now),
                        0.0d, 12, 0, now) == 5,
                "critical quota uses the fastest interval");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, healthy, null, now),
                        3.0d, 12, 0, now) == 10,
                "frequent attention increases refresh frequency");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, healthy, null, now),
                        0.0d, 3, 0, now) == 120,
                "quiet hours reduce healthy unattended polling");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, nearReset, null, now),
                        0.0d, 12, 0, now) == 5,
                "an approaching used-window reset refreshes precisely");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", true, false, low, null, now),
                        0.0d, 12, 2, now) == 15,
                "consecutive failures back off even when quota is low");
        check(AdaptiveRefreshPolicy.chooseMinutes(
                        new UsageSnapshot("plus", false, true, low, null, now),
                        0.0d, 12, 3, now) == 30,
                "failure backoff remains bounded for a limited account");
        System.out.println("Automatic refresh demo: quota, attention, resets, quiet hours, and failures adapt the cadence.");
    }

    private static void testNowBarAutoStart() {
        UsageWindow high = new UsageWindow(10, 18000L, 600L, 2000000000L); // 90% remaining
        UsageWindow mid = new UsageWindow(80, 18000L, 600L, 2000000000L); // 20% remaining
        UsageWindow low = new UsageWindow(95, 604800L, 600L, 2000000000L); // 5% remaining

        check(!NowBarAutoStart.shouldStart(false, "both", 25, mid, null),
                "disabled auto-start never fires");
        check(!NowBarAutoStart.shouldStart(true, "both", 25, high, high),
                "above threshold does not start");
        check(NowBarAutoStart.shouldStart(true, "both", 25, mid, high),
                "five-hour at-or-below threshold starts for both");
        check(NowBarAutoStart.shouldStart(true, "both", 25, high, low),
                "weekly at-or-below threshold starts for both");
        check(NowBarAutoStart.shouldStart(true, "five_hour", 25, mid, high),
                "five-hour metric watches five-hour only");
        check(!NowBarAutoStart.shouldStart(true, "five_hour", 25, high, low),
                "five-hour metric ignores weekly");
        check(NowBarAutoStart.shouldStart(true, "weekly", 10, high, low),
                "weekly metric watches weekly only");
        check(!NowBarAutoStart.shouldStart(true, "weekly", 10, mid, high),
                "weekly metric ignores five-hour");
        check(NowBarAutoStart.shouldStart(true, "both", 100, high, high),
                "Always threshold starts whenever a window exists");
        check(!NowBarAutoStart.shouldStart(true, "both", 25, null, null),
                "missing windows do not start");
        check("both".equals(NowBarAutoStart.normalizeMetric("nope")), "invalid metric falls back");
        check(NowBarAutoStart.normalizeThreshold(3) == 25, "invalid threshold falls back");
        check(NowBarAutoStart.isValidThreshold(50), "50 is a valid threshold");
        System.out.println("Now Bar auto-start threshold rules match low-usage alert semantics.");
    }

    private static void testNowBarDisplayModes() {
        check(NowBarDisplayMode.AUTO.equals(NowBarDisplayMode.normalize(null)),
                "missing Now Bar mode defaults to automatic");
        check(NowBarDisplayMode.AUTO.equals(NowBarDisplayMode.normalize("invalid")),
                "invalid Now Bar mode defaults to automatic");
        check(NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.AUTO, true, 36, false)),
                "automatic mode falls back when Samsung blocks Android promotion");
        check(NowBarDisplayMode.ANDROID_LIVE_UPDATE.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.AUTO, true, 36, true)),
                "automatic mode uses Android Live Update when Samsung allows promotion");
        check(NowBarDisplayMode.ANDROID_LIVE_UPDATE.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.AUTO, false, 36, false)),
                "automatic mode does not send private Samsung extras to other devices");
        check(NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY, false, 36, true)),
                "explicit Samsung compatibility override is preserved");
        check(NowBarDisplayMode.ANDROID_LIVE_UPDATE.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, true, 35, false)),
                "explicit Android Live Update override is preserved");
        check(!NowBarDisplayMode.notificationContractChanged(
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY, false,
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY, false),
                "unchanged Samsung notification contract does not need a repost");
        check(NowBarDisplayMode.notificationContractChanged(
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY, false,
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, true),
                "granting promotion access rebuilds automatic Samsung fallback");
        check(NowBarDisplayMode.notificationContractChanged(
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, false,
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, true),
                "granting promotion access rebuilds an explicit Android Live Update");
        check(NowBarDisplayMode.notificationContractChanged(
                        null, true, NowBarDisplayMode.ANDROID_LIVE_UPDATE, true),
                "missing posted contract is refreshed");
        check(NowBarDisplayMode.BOTH.equals(NowBarDisplayMode.normalize("both")),
                "Both is a saved display mode");
        check(NowBarDisplayMode.BOTH.equals(NowBarDisplayMode.resolve(
                        NowBarDisplayMode.BOTH, true, 36, false)),
                "explicit Both override is preserved");
        check(NowBarDisplayMode.usesSamsungPayload(NowBarDisplayMode.SAMSUNG_COMPATIBILITY)
                        && !NowBarDisplayMode.usesAndroidLiveUpdate(
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY),
                "Now Bar only carries the Samsung payload");
        check(!NowBarDisplayMode.usesSamsungPayload(NowBarDisplayMode.ANDROID_LIVE_UPDATE)
                        && NowBarDisplayMode.usesAndroidLiveUpdate(
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE),
                "live notification only requests Android promotion");
        check(NowBarDisplayMode.usesSamsungPayload(NowBarDisplayMode.BOTH)
                        && NowBarDisplayMode.usesAndroidLiveUpdate(NowBarDisplayMode.BOTH),
                "Both carries the Samsung payload and requests Android promotion");
        System.out.println("Now Bar display mode isolates Android and Samsung notification paths.");
    }

    private static void testWearSurfaceModes() {
        check(WearSurfaceMode.ONGOING_ACTIVITY == WearSurfaceMode.resolve(
                        NowBarDisplayMode.SAMSUNG_COMPATIBILITY, 36, true),
                "Samsung compatibility maps to Wear Ongoing Activity");
        check(WearSurfaceMode.LIVE_UPDATE == WearSurfaceMode.resolve(
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, 36, true),
                "Wear OS 7 local Live Updates can be used when available");
        check(WearSurfaceMode.ONGOING_ACTIVITY == WearSurfaceMode.resolve(
                        NowBarDisplayMode.ANDROID_LIVE_UPDATE, 35, true),
                "pre-36 Wear falls back to Ongoing Activity");
        check(WearSurfaceMode.ONGOING_ACTIVITY == WearSurfaceMode.resolve(
                        NowBarDisplayMode.AUTO, 36, false),
                "automatic Wear mode falls back when Live Updates are unavailable");
        check(WearSurfaceMode.LIVE_UPDATE == WearSurfaceMode.resolve(
                        NowBarDisplayMode.AUTO, 36, true),
                "automatic Wear mode uses local Live Updates on API 36+");
        System.out.println("Wear surface mode maps phone Now Bar choices to Wear-native surfaces.");
    }

    private static void testWearSettingsState() throws Exception {
        WearSettingsState phone = new WearSettingsState(
                NowBarDisplayMode.SAMSUNG_COMPATIBILITY,
                NowBarPercentMode.WEEKLY,
                true,
                NowBarAutoStart.METRIC_WEEKLY,
                50,
                true,
                15,
                1000L,
                WearSettingsState.SOURCE_PHONE);
        WearSettingsState roundTrip = WearSettingsState.fromJson(phone.toJson());
        check(phone.equals(roundTrip), "Wear settings round trip preserves content");
        WearSettingsState newerSameContent = new WearSettingsState(
                NowBarDisplayMode.SAMSUNG_COMPATIBILITY,
                NowBarPercentMode.WEEKLY,
                true,
                NowBarAutoStart.METRIC_WEEKLY,
                50,
                true,
                15,
                2000L,
                WearSettingsState.SOURCE_PHONE);
        check(phone.equals(newerSameContent), "Wear settings equality ignores update time");
        WearSettingsState normalized = WearSettingsState.fromJson(new org.json.JSONObject()
                .put("display_mode", "bad")
                .put("percent_mode", "bad")
                .put("metric", "bad")
                .put("threshold", 3)
                .put("refresh_minutes", 7)
                .put("source_node", "wear"));
        check(NowBarDisplayMode.AUTO.equals(normalized.displayMode), "Wear settings normalize display mode");
        check(NowBarPercentMode.AUTO.equals(normalized.percentMode), "Wear settings normalize percent mode");
        check(NowBarAutoStart.METRIC_BOTH.equals(normalized.metric), "Wear settings normalize metric");
        check(normalized.threshold == 25, "Wear settings normalize threshold");
        check(normalized.refreshMinutes == 30, "Wear settings normalize refresh interval");
        check(WearSettingsState.SOURCE_WEAR.equals(normalized.sourceNode), "Wear settings preserve Wear source");
        WearSettingsState pace = new WearSettingsState(
                NowBarDisplayMode.AUTO, NowBarPercentMode.AUTO, true,
                NowBarAutoStart.METRIC_BOTH, 25, false, 30, 3000L,
                WearSettingsState.SOURCE_PHONE, "dev.bennett.codexmeter",
                true, UsagePace.SENSITIVE, true);
        WearSettingsState paceRoundTrip = WearSettingsState.fromJson(pace.toJson());
        check(pace.equals(paceRoundTrip), "Wear settings preserve pace and accelerated start");
        check(paceRoundTrip.acceleratedStartEnabled,
                "Wear accelerated monitor preference survives sync");
        check(UsagePace.SENSITIVE.equals(paceRoundTrip.usagePaceSensitivity),
                "Wear pace sensitivity survives sync");
        System.out.println("Wear settings JSON preserves normalized sync preferences.");
    }

    private static void testWearSyncState() throws Exception {
        WearUsageState clear = new WearUsageState(null, 4000L,
                WearSettingsState.SOURCE_PHONE, false);
        WearUsageState clearRoundTrip = WearUsageState.fromJson(clear.toJson());
        check(clearRoundTrip != null && clearRoundTrip.snapshot == null,
                "Wear usage clear payload preserves an empty snapshot");
        check(!clearRoundTrip.signedIn,
                "Wear usage clear payload preserves signed-out state");
        WearSyncStatus status = new WearSyncStatus(true, true, 3000L,
                "Network unavailable", "2.6.10", 4000L);
        WearSyncStatus statusRoundTrip = WearSyncStatus.fromJson(status.toJson());
        check(statusRoundTrip != null && statusRoundTrip.signedIn,
                "Wear status preserves phone sign-in state");
        check(statusRoundTrip.refreshInProgress,
                "Wear status preserves refresh progress");
        check("Network unavailable".equals(statusRoundTrip.lastError),
                "Wear status preserves safe refresh errors");
        System.out.println("Wear sync status covers clear, sign-in, refresh, and error states.");
    }


    private static void testNowBarPercentModes() {
        UsageWindow high = new UsageWindow(10, 18000L, 600L, 2000000000L); // 90% remaining
        UsageWindow mid = new UsageWindow(80, 18000L, 600L, 2000000000L); // 20% remaining
        UsageWindow low = new UsageWindow(95, 604800L, 600L, 2000000000L); // 5% remaining

        check(NowBarPercentMode.AUTO.equals(NowBarPercentMode.normalize(null)),
                "missing percent mode defaults to auto");
        check(NowBarPercentMode.AUTO.equals(NowBarPercentMode.normalize("nope")),
                "invalid percent mode defaults to auto");
        check(NowBarPercentMode.FIVE_HOUR.equals(NowBarPercentMode.normalize("five_hour")),
                "five-hour percent mode preserved");
        check(NowBarPercentMode.WEEKLY.equals(NowBarPercentMode.normalize("weekly")),
                "weekly percent mode preserved");

        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.resolveFocus("five_hour", mid, low, null)),
                "explicit five-hour mode uses five-hour");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.resolveFocus("weekly", mid, low, null)),
                "explicit weekly mode uses weekly");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.resolveFocus("five_hour", null, low, null)),
                "explicit five-hour falls back to weekly when missing");
        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.resolveFocus("weekly", mid, null, null)),
                "explicit weekly falls back to five-hour when missing");

        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.triggeredFocus("both", 25, high, low)),
                "auto trigger picks weekly when only weekly crossed threshold");
        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.triggeredFocus("both", 25, mid, high)),
                "auto trigger picks five-hour when only five-hour crossed threshold");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.triggeredFocus("both", 25, mid, low)),
                "auto trigger picks lower remaining when both crossed threshold");
        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.triggeredFocus("five_hour", 25, mid, low)),
                "auto trigger respects five-hour-only watch metric");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.triggeredFocus("weekly", 25, mid, low)),
                "auto trigger respects weekly-only watch metric");

        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.resolveFocus("auto", mid, low, "weekly")),
                "auto mode keeps locked weekly focus from trigger");
        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.resolveFocus("auto", mid, low, "five_hour")),
                "auto mode keeps locked five-hour focus from trigger");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.resolveFocus("auto", mid, low, null)),
                "auto mode without lock picks lower remaining");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.lowerRemainingFocus(high, low)),
                "lower remaining prefers weekly when it is lower");
        check(NowBarPercentMode.selectWindow("weekly", mid, low) == low,
                "selectWindow returns the focused window");
        check(NowBarPercentMode.selectWindow("weekly", mid, low).remainingPercent() == 5,
                "focused weekly remaining is used for the pill");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.focusForSettingsChange("auto", mid, low, "weekly")),
                "settings change back to AUTO restores session auto-start trigger");
        check(NowBarPercentMode.FIVE_HOUR.equals(
                        NowBarPercentMode.focusForSettingsChange("five_hour", mid, low, "weekly")),
                "settings change to five-hour ignores session auto-start trigger");
        check(NowBarPercentMode.WEEKLY.equals(
                        NowBarPercentMode.focusForSettingsChange("auto", mid, low, null)),
                "settings change to AUTO without trigger picks lower remaining");
        System.out.println("Now Bar percent mode selects auto-trigger, weekly, or five-hour focus.");
    }


    private static void testStandardUsage() throws Exception {
        String json = "{\"plan_type\":\"plus\",\"rate_limit\":{" +
                "\"allowed\":true,\"limit_reached\":false," +
                "\"primary_window\":{\"used_percent\":37,\"limit_window_seconds\":18000,\"reset_after_seconds\":5400,\"reset_at\":2000000000}," +
                "\"secondary_window\":{\"used_percent\":61,\"limit_window_seconds\":604800,\"reset_after_seconds\":200000,\"reset_at\":2000200000}}}";
        UsageSnapshot snapshot = UsageParser.parse(json, 1234L);
        check("plus".equals(snapshot.planType), "plan");
        check(snapshot.fiveHour != null && snapshot.fiveHour.remainingPercent() == 63, "five-hour remaining");
        check(snapshot.weekly != null && snapshot.weekly.remainingPercent() == 39, "weekly remaining");
        check(snapshot.fetchedAtMillis == 1234L, "fetch timestamp");
    }

    /**
     * Free-tier accounts report a single ~30-day Codex window. It must parse into the monthly
     * slot, stay displayable, and adapt every long-window surface (widgets, Wear, Now Bar).
     */
    private static void testMonthlyWindow() throws Exception {
        long now = 2_000_000_000_000L;
        String freeTier = "{\"plan_type\":\"free\",\"rate_limit\":{"
                + "\"allowed\":true,\"limit_reached\":false,"
                + "\"primary_window\":{\"used_percent\":28,\"limit_window_seconds\":2592000,"
                + "\"reset_after_seconds\":1209600,\"reset_at\":"
                + ((now + TimeUnit.DAYS.toMillis(14)) / 1000L) + "}}}";
        UsageSnapshot snapshot = UsageParser.parse(freeTier, now);
        check("free".equals(snapshot.planType), "free plan type preserved");
        check(snapshot.fiveHour == null && snapshot.weekly == null,
                "monthly-only response leaves 5-hour and weekly absent");
        check(snapshot.monthly != null && snapshot.monthly.usedPercent == 28,
                "monthly window classified by its ~30-day duration");
        check(snapshot.hasDisplayableData(),
                "monthly-only response is displayable instead of erroring");
        check(snapshot.longWindow() == snapshot.monthly && snapshot.longWindowIsMonthly(),
                "monthly window fills the long-window slot");
        check(snapshot.nextResetMillis(now) == now + TimeUnit.DAYS.toMillis(14),
                "monthly reset drives the next-reset selection");

        UsageSnapshot restored = UsageSnapshot.fromJson(snapshot.toJson());
        check(restored != null && restored.monthly != null
                        && restored.monthly.usedPercent == 28
                        && restored.monthly.windowSeconds == 2_592_000L,
                "monthly window survives the cache round trip");

        // Calendar months drift between 28 and 31 days; both bounds classify.
        UsageSnapshot shortMonth = UsageParser.parse(
                "{\"plan_type\":\"free\",\"rate_limit\":{\"primary_window\":"
                        + "{\"used_percent\":5,\"limit_window_seconds\":2419200}}}", now);
        check(shortMonth.monthly != null, "28-day window classifies as monthly");
        UsageSnapshot longMonth = UsageParser.parse(
                "{\"plan_type\":\"free\",\"rate_limit\":{\"primary_window\":"
                        + "{\"used_percent\":5,\"limit_window_seconds\":2678400}}}", now);
        check(longMonth.monthly != null, "31-day window classifies as monthly");

        // A Pro-style response after resubscribing keeps its slots; monthly stays empty.
        String proTier = "{\"plan_type\":\"pro\",\"rate_limit\":{"
                + "\"primary_window\":{\"used_percent\":10,\"limit_window_seconds\":18000},"
                + "\"secondary_window\":{\"used_percent\":72,\"limit_window_seconds\":604800}}}";
        UsageSnapshot pro = UsageParser.parse(proTier, now);
        check(pro.fiveHour != null && pro.weekly != null && pro.monthly == null,
                "paid-tier responses keep the 5-hour and weekly slots without a monthly one");
        check(pro.longWindow() == pro.weekly && !pro.longWindowIsMonthly(),
                "weekly stays the long window whenever it is reported");

        // Long-window consumers adapt: widgets and Wear surfaces label the monthly window.
        check(WidgetMeters.meterWindow(WidgetMeters.WEEKLY, snapshot) == snapshot.monthly,
                "weekly widget meter falls back to the monthly window");
        check("Mo".equals(WidgetMeters.shortLabel(WidgetMeters.WEEKLY, snapshot)),
                "weekly widget meter relabels to Mo on the free tier");
        check("Monthly".equals(
                        WidgetMeters.configLabel(WidgetMeters.WEEKLY, snapshot)),
                "widget config row names the monthly window");
        check("Wk".equals(WidgetMeters.shortLabel(WidgetMeters.WEEKLY, pro)),
                "weekly widget meter keeps its label on paid tiers");
        check("Monthly".equals(WearGlanceFormat.longWindowLabel(snapshot))
                        && "Month".equals(WearGlanceFormat.longWindowShortLabel(snapshot)),
                "Wear surfaces label the monthly long window");
        check("Weekly".equals(WearGlanceFormat.longWindowLabel(pro)),
                "Wear surfaces keep the weekly label on paid tiers");
        check(WearGlanceFormat.dualLongText(snapshot).contains("Month 72%"),
                "Wear dual text reports monthly remaining");
        check(WearGlanceFormat.focusSummary(snapshot).contains("Month"),
                "Wear focus summary includes the monthly window");
        check("Month".equals(WearGlanceFormat.compactWindowLabel(snapshot.monthly, "5h")),
                "compact window label recognizes month-length windows");
        check("Month reset".equals(WearGlanceFormat.nextResetWindowLabel(snapshot, now)),
                "next-reset label names the monthly window");

        // Refresh cadence and low-usage automation follow the monthly window too.
        check(AdaptiveRefreshPolicy.chooseMinutes(snapshot, 0.0d, 12, 0, now) == 30,
                "72% remaining monthly quota refreshes at a balanced cadence");
        UsageSnapshot lowMonthly = UsageParser.parse(
                "{\"plan_type\":\"free\",\"rate_limit\":{\"primary_window\":"
                        + "{\"used_percent\":92,\"limit_window_seconds\":2592000,"
                        + "\"reset_at\":" + ((now + TimeUnit.DAYS.toMillis(3)) / 1000L)
                        + "}}}", now);
        check(AdaptiveRefreshPolicy.chooseMinutes(lowMonthly, 0.0d, 12, 0, now) == 5,
                "critical monthly quota uses the fastest interval");
        check(NowBarAutoStart.shouldStart(true, "both", 25, null, lowMonthly.longWindow()),
                "monthly window triggers low-usage auto-start through the long slot");
        System.out.println("Monthly-window demo: Pro 200 expiring to Free swaps weekly for "
                + "a monthly card, widgets/Wear relabel, and nothing errors.");
    }

    private static void testWindowIdentification() throws Exception {
        String json = "{\"plan_type\":\"pro\",\"rate_limit\":{" +
                "\"allowed\":true,\"limit_reached\":false," +
                "\"primary_window\":{\"used_percent\":12,\"limit_window_seconds\":604800,\"reset_after_seconds\":1,\"reset_at\":2}," +
                "\"secondary_window\":{\"used_percent\":88,\"limit_window_seconds\":18000,\"reset_after_seconds\":1,\"reset_at\":2}}}";
        UsageSnapshot snapshot = UsageParser.parse(json, 1L);
        check(snapshot.fiveHour.usedPercent == 88, "duration-based five-hour identification");
        check(snapshot.weekly.usedPercent == 12, "duration-based weekly identification");
    }

    private static void testAdditionalLimits() throws Exception {
        String json = "{\"plan_type\":\"team\",\"additional_rate_limits\":[{" +
                "\"rate_limit\":{\"primary_window\":{\"used_percent\":150,\"limit_window_seconds\":18000,\"reset_after_seconds\":1,\"reset_at\":2}," +
                "\"secondary_window\":{\"used_percent\":-5,\"limit_window_seconds\":604800,\"reset_after_seconds\":1,\"reset_at\":3}}}]}";
        UsageSnapshot snapshot = UsageParser.parse(json, 1L);
        check(snapshot.fiveHour == null && snapshot.weekly == null,
                "additional limits do not masquerade as standard limits");
        check(snapshot.additionalLimits.size() == 1, "additional limit preserved");
        check(snapshot.additionalLimits.get(0).primary.remainingPercent() == 0, "upper clamp");
        check(snapshot.additionalLimits.get(0).secondary.remainingPercent() == 100, "lower clamp");
    }



    private static void testPrimaryLimitWinsOverAdditional() throws Exception {
        String json = "{\"plan_type\":\"pro\",\"rate_limit\":{" +
                "\"primary_window\":{\"used_percent\":10,\"limit_window_seconds\":21600,\"reset_after_seconds\":1,\"reset_at\":2}," +
                "\"secondary_window\":{\"used_percent\":20,\"limit_window_seconds\":604800,\"reset_after_seconds\":1,\"reset_at\":3}}," +
                "\"additional_rate_limits\":[{\"rate_limit\":{" +
                "\"primary_window\":{\"used_percent\":90,\"limit_window_seconds\":18000,\"reset_after_seconds\":1,\"reset_at\":4}}}]}";
        UsageSnapshot snapshot = UsageParser.parse(json, 1L);
        check(snapshot.fiveHour != null && snapshot.fiveHour.usedPercent == 10,
                "main Codex limit takes precedence over additional feature limits");
        check(snapshot.weekly != null && snapshot.weekly.usedPercent == 20,
                "main weekly limit takes precedence");
        check(snapshot.additionalLimits.size() == 1
                        && snapshot.additionalLimits.get(0).primary.usedPercent == 90,
                "additional feature limit remains independently available");
    }

    private static void testOptionalUsageSections() throws Exception {
        String weeklyOnly = "{\"plan_type\":\"pro\",\"rate_limit\":{"
                + "\"secondary_window\":{\"used_percent\":25,"
                + "\"limit_window_seconds\":604800,\"reset_at\":2000}}}";
        UsageSnapshot snapshot = UsageParser.parse(weeklyOnly, 1L);
        check(snapshot.fiveHour == null, "missing five-hour limit stays absent");
        check(snapshot.weekly != null && snapshot.weekly.usedPercent == 25,
                "weekly limit remains available without five-hour data");

        String namedAdditional = "{\"additional_rate_limits\":[{"
                + "\"limit_name\":\"GPT-5.3-Codex-Spark\","
                + "\"metered_feature\":\"codex_bengalfox\","
                + "\"rate_limit\":{\"allowed\":false,\"limit_reached\":true,"
                + "\"primary_window\":{\"used_percent\":40,\"limit_window_seconds\":18000}}}]}";
        UsageSnapshot additional = UsageParser.parse(namedAdditional, 2L);
        UsageLimit limit = additional.additionalLimits.get(0);
        check("GPT-5.3-Codex-Spark".equals(limit.displayName()),
                "API-provided additional limit label preserved");
        check(!limit.allowed && limit.limitReached, "additional limit status preserved");
        check(additional.hasDisplayableData(), "additional-only response is displayable");
    }

    private static void testUsageCredits() throws Exception {
        UsageSnapshot snapshot = UsageParser.parse(
                "{\"credits\":{\"has_credits\":true,\"unlimited\":false,"
                        + "\"balance\":\"2500.5\"}}",
                3L);
        check(snapshot.usageCredits != null && snapshot.usageCredits.hasCredits,
                "purchased usage credits parsed");
        check("2500.5".equals(snapshot.usageCredits.balance), "usage-credit balance preserved");
        check(snapshot.hasDisplayableData(), "credit-only response is displayable");
        UsageSnapshot restored = UsageSnapshot.fromJson(snapshot.toJson());
        check(restored != null && restored.usageCredits != null
                        && "2500.5".equals(restored.usageCredits.balance),
                "usage credits survive cache round trip");
        UsageSnapshot empty = UsageParser.parse("{\"credits\":{}}", 4L);
        check(empty.usageCredits == null && !empty.hasDisplayableData(),
                "empty credits object does not become dashboard data");
        UsageSnapshot none = UsageParser.parse(
                "{\"credits\":{\"has_credits\":false,\"balance\":\"0\"}}", 5L);
        check(none.usageCredits != null && none.usageCredits.balance.isEmpty()
                        && !none.hasDisplayableData(),
                "zero balance for an account without purchased credits is not standalone data");
    }

    /*
     * Workspace spend controls (#98): {@code spend_control.individual_limit} parses into its own
     * slot beside the windows and credits, survives the cache and Wear round trips, accepts
     * string-or-number field types, and stays null for accounts without one so their dashboards
     * do not change.
     */
    /**
     * The sanitized live payload from #98: amounts as strings with a long fractional {@code used},
     * {@code remaining_percent} as the only percentage, an epoch-seconds {@code reset_at}, and no
     * {@code source}, {@code remaining}, {@code used_percent}, or {@code reset_after_seconds}.
     */
    private static void testSpendControlLivePayload() throws Exception {
        long resetAt = 1_790_812_801L;
        long now = resetAt * 1000L - TimeUnit.DAYS.toMillis(10);
        SpendControl control = UsageParser.parse(fixture("usage-spend-control-live.json"), now)
                .spendControl;
        check(control != null, "live spend control parses");
        check(!control.reached, "live reached flag preserved");
        check(control.source.isEmpty() && "Workspace spend limit".equals(control.sourceLabel()),
                "a missing source still reads as the workspace limit");
        check("1000".equals(control.limit) && "426.10000133514404".equals(control.used)
                        && control.remaining.isEmpty(),
                "live amount strings preserved verbatim");
        check(control.usedPercent == -1 && control.remainingPercent == 57,
                "only remaining_percent is reported");
        check(control.effectiveRemainingPercent() == 57 && control.effectiveUsedPercent() == 43,
                "the used share is the complement of remaining_percent");
        check(new BigDecimal("573.89999866485596").compareTo(control.numericRemaining()) == 0,
                "the remainder is derived from limit minus used");
        check(SpendControl.pluralQuantity(control.numericRemaining()) != 1,
                "a fractional remainder never takes the singular form");
        check(control.resetAfterSeconds == 0L && control.showsResetCountdown()
                        && control.effectiveResetAtMillis(now) == resetAt * 1000L,
                "reset_at alone drives the reset instant");
        UsageSnapshot restored = UsageSnapshot.fromJson(
                UsageParser.parse(fixture("usage-spend-control-live.json"), now).toJson());
        check(restored != null && restored.spendControl != null
                        && "426.10000133514404".equals(restored.spendControl.used)
                        && restored.spendControl.remainingPercent == 57
                        && restored.spendControl.usedPercent == -1
                        && restored.spendControl.resetAtEpochSeconds == resetAt,
                "live spend control survives the cache round trip");
    }

    private static void testSpendControl() throws Exception {
        long resetAt = 1_735_689_720L;
        long now = resetAt * 1000L - TimeUnit.HOURS.toMillis(12);
        UsageSnapshot snapshot = UsageParser.parse(fixture("usage-spend-control.json"), now);
        SpendControl control = snapshot.spendControl;
        check(control != null, "spend control parsed from the usage response");
        check(!control.reached, "reached flag preserved");
        check(SpendControl.SOURCE_WORKSPACE.equals(control.source), "source preserved");
        check("25000".equals(control.limit) && "8000".equals(control.used)
                        && "17000".equals(control.remaining),
                "amount strings preserved verbatim");
        check(control.usedPercent == 32 && control.remainingPercent == 68,
                "percentages preserved");
        check(control.effectiveRemainingPercent() == 68 && control.effectiveUsedPercent() == 32,
                "explicit percentages win over derived ones");
        check(control.resetAfterSeconds == 43_200L && control.resetAtEpochSeconds == resetAt,
                "reset timeline preserved");
        check(control.showsResetCountdown()
                        && control.effectiveResetAtMillis(now) == resetAt * 1000L,
                "explicit reset_at drives the reset instant");
        check(new BigDecimal("25000").compareTo(control.numericLimit()) == 0
                        && new BigDecimal("8000").compareTo(control.numericUsed()) == 0
                        && new BigDecimal("17000").compareTo(control.numericRemaining()) == 0,
                "amounts parse as numbers");
        check("Workspace spend limit".equals(control.sourceLabel()),
                "workspace source gets a human label");
        check(SpendControl.pluralQuantity(new BigDecimal("17000")) == 17_000
                        && SpendControl.pluralQuantity(new BigDecimal("25000")) == 25_000
                        && SpendControl.pluralQuantity(BigDecimal.ZERO) == 0,
                "integral amounts select their own plurals quantity");
        check(SpendControl.pluralQuantity(BigDecimal.ONE) == 1
                        && SpendControl.pluralQuantity(new BigDecimal("1.00")) == 1,
                "exactly one credit is singular");
        check(SpendControl.pluralQuantity(new BigDecimal("1.5")) != 1
                        && SpendControl.pluralQuantity(new BigDecimal("2500.5")) != 1
                        && SpendControl.pluralQuantity(new BigDecimal("99999999999")) != 1
                        && SpendControl.pluralQuantity(null) != 1,
                "fractional, oversized, and missing amounts never take the singular form");

        // Everything else in the response is untouched and stays a separate concept.
        check(snapshot.fiveHour != null && snapshot.fiveHour.usedPercent == 42
                        && snapshot.weekly != null && snapshot.weekly.usedPercent == 5,
                "rate-limit windows still parse beside the spend control");
        check(snapshot.usageCredits != null && "2500.5".equals(snapshot.usageCredits.balance),
                "purchased usage credits stay separate from the spend control");
        check(snapshot.resetCreditsAvailable == 3,
                "banked reset credits stay separate from the spend control");
        check(snapshot.additionalLimits.size() == 1, "additional limits still parse");
        check(snapshot.nextResetMillis(now) == 1_735_647_120_000L,
                "the earliest rate-limit reset, not the spend-control reset, drives the "
                        + "next-reset selection");
        check(snapshot.hasDisplayableData(), "response remains displayable");

        UsageSnapshot restored = UsageSnapshot.fromJson(snapshot.toJson());
        check(restored != null && restored.spendControl != null
                        && !restored.spendControl.reached
                        && "8000".equals(restored.spendControl.used)
                        && "25000".equals(restored.spendControl.limit)
                        && restored.spendControl.usedPercent == 32
                        && restored.spendControl.remainingPercent == 68
                        && restored.spendControl.resetAtEpochSeconds == resetAt
                        && restored.spendControl.resetAfterSeconds == 43_200L
                        && SpendControl.SOURCE_WORKSPACE.equals(restored.spendControl.source),
                "spend control survives the cache round trip");
        WearUsageState wear = WearUsageState.fromJson(
                new WearUsageState(snapshot, now, WearSettingsState.SOURCE_PHONE).toJson());
        check(wear != null && wear.snapshot != null && wear.snapshot.spendControl != null
                        && "8000".equals(wear.snapshot.spendControl.used)
                        && "25000".equals(wear.snapshot.spendControl.limit)
                        && wear.snapshot.spendControl.usedPercent == 32,
                "spend control rides along in the Wear Data Layer payload");

        // Absent, null, or empty spend controls leave the slot empty: no card, no change.
        String windowsOnly = "\"rate_limit\":{\"primary_window\":{\"used_percent\":10,"
                + "\"limit_window_seconds\":18000}}";
        check(UsageParser.parse("{" + windowsOnly + "}", now).spendControl == null,
                "responses without spend_control leave the slot empty");
        check(UsageParser.parse("{\"spend_control\":null," + windowsOnly + "}", now)
                        .spendControl == null,
                "null spend_control is tolerated");
        check(UsageParser.parse("{\"spend_control\":{\"reached\":true}," + windowsOnly + "}",
                        now).spendControl == null,
                "reached without an individual_limit has nothing to show");
        check(UsageParser.parse("{\"spend_control\":{\"reached\":false,"
                        + "\"individual_limit\":null}," + windowsOnly + "}", now)
                        .spendControl == null,
                "null individual_limit is tolerated");
        check(UsageParser.parse("{\"spend_control\":{\"individual_limit\":{}}," + windowsOnly
                        + "}", now).spendControl == null,
                "empty individual_limit is not displayable");
        UsageSnapshot sourceOnly = UsageParser.parse(
                "{\"spend_control\":{\"individual_limit\":{\"source\":\"x\"}}}", now);
        check(sourceOnly.spendControl == null && !sourceOnly.hasDisplayableData(),
                "individual_limit without amounts or percentages is ignored");
        UsageSnapshot spendOnly = UsageParser.parse("{\"spend_control\":{\"reached\":false,"
                + "\"individual_limit\":{\"limit\":\"100\",\"used\":\"1\"}}}", now);
        check(spendOnly.spendControl != null && spendOnly.hasDisplayableData(),
                "a spend-control-only response is still recognizable usage data");

        // Field types are not trusted: numbers where strings are documented and vice versa.
        SpendControl typed = UsageParser.parse("{\"spend_control\":{\"reached\":false,"
                + "\"individual_limit\":{\"limit\":25000,\"used\":8000.0,\"remaining\":17000,"
                + "\"used_percent\":\"32\",\"remaining_percent\":\"68%\","
                + "\"reset_after_seconds\":\"43200\",\"reset_at\":\"" + resetAt + "\"}}}", now)
                .spendControl;
        check(typed != null && "25000".equals(typed.limit) && "8000".equals(typed.used)
                        && "17000".equals(typed.remaining),
                "numeric amounts normalize to plain strings");
        check(typed.usedPercent == 32 && typed.remainingPercent == 68,
                "string percentages parse, with or without a percent sign");
        check(typed.resetAfterSeconds == 43_200L && typed.resetAtEpochSeconds == resetAt,
                "string reset fields parse");
        check(new BigDecimal("8000").compareTo(typed.numericUsed()) == 0
                        && new BigDecimal("25000").compareTo(typed.numericLimit()) == 0,
                "typed variant yields the same amounts");

        // Missing fields are derived from whatever was reported.
        SpendControl amountsOnly = SpendControl.fromJson(new JSONObject(
                "{\"individual_limit\":{\"limit\":\"25000\",\"used\":\"8000\"}}"));
        check(amountsOnly != null
                        && new BigDecimal("17000").compareTo(amountsOnly.numericRemaining()) == 0
                        && amountsOnly.effectiveRemainingPercent() == 68
                        && amountsOnly.effectiveUsedPercent() == 32,
                "remainder and percentages derive from limit and used");
        SpendControl percentOnly = SpendControl.fromJson(new JSONObject(
                "{\"individual_limit\":{\"used_percent\":32}}"));
        check(percentOnly != null && percentOnly.numericLimit() == null
                        && percentOnly.numericUsed() == null
                        && percentOnly.numericRemaining() == null
                        && percentOnly.effectiveUsedPercent() == 32
                        && percentOnly.effectiveRemainingPercent() == 68,
                "percent-only payloads keep the percentages and no amounts");
        SpendControl restoredPercentOnly = SpendControl.fromJson(percentOnly.toJson());
        check(restoredPercentOnly != null && restoredPercentOnly.limit.isEmpty()
                        && restoredPercentOnly.usedPercent == 32
                        && restoredPercentOnly.remainingPercent == -1
                        && !restoredPercentOnly.showsResetCountdown(),
                "unknown fields stay unknown through the round trip");

        // Reached, overspent, clamped, and garbage payloads.
        SpendControl reached = SpendControl.fromJson(new JSONObject("{\"reached\":true,"
                + "\"individual_limit\":{\"limit\":\"25000\",\"used\":\"25000\","
                + "\"remaining\":\"0\",\"used_percent\":100,\"remaining_percent\":0}}"));
        check(reached != null && reached.reached && reached.effectiveRemainingPercent() == 0
                        && reached.numericRemaining().signum() == 0,
                "exhausted allocation reports the reached state");
        SpendControl reachedEarly = SpendControl.fromJson(new JSONObject("{\"reached\":true,"
                + "\"individual_limit\":{\"limit\":\"25000\",\"used\":\"8000\","
                + "\"remaining\":\"17000\"}}"));
        check(reachedEarly != null && reachedEarly.reached
                        && new BigDecimal("17000").compareTo(reachedEarly.numericRemaining()) == 0,
                "workspace reached flag is preserved even when a remainder is still reported");
        SpendControl overspent = SpendControl.fromJson(new JSONObject(
                "{\"individual_limit\":{\"limit\":\"100\",\"used\":\"120\",\"remaining\":\"-20\"}}"));
        check(overspent != null && overspent.effectiveRemainingPercent() == 0
                        && overspent.numericRemaining().signum() < 0,
                "negative remainders report zero percent remaining");
        SpendControl clamped = SpendControl.fromJson(new JSONObject(
                "{\"individual_limit\":{\"used_percent\":150,\"remaining_percent\":-5}}"));
        check(clamped != null && clamped.usedPercent == 100 && clamped.remainingPercent == -1
                        && clamped.effectiveRemainingPercent() == 0,
                "out-of-range percentages clamp or become unknown");
        check(SpendControl.fromJson(new JSONObject("{\"individual_limit\":{\"limit\":\"lots\","
                        + "\"used\":\"some\",\"used_percent\":\"forty\"}}")) == null,
                "non-numeric payloads are ignored rather than rendered");
        SpendControl relative = SpendControl.fromJson(new JSONObject(
                "{\"individual_limit\":{\"limit\":\"1\",\"used\":\"0\","
                        + "\"reset_after_seconds\":3600}}"));
        check(relative != null && relative.showsResetCountdown() && relative.resetAtMillis() == 0L
                        && relative.effectiveResetAtMillis(now) == now + TimeUnit.HOURS.toMillis(1),
                "reset_after_seconds falls back to a fetch-relative reset instant");
        check(!SpendControl.fromJson(new JSONObject(
                        "{\"individual_limit\":{\"limit\":\"1\",\"used\":\"0\"}}"))
                        .showsResetCountdown(),
                "no reset fields means no countdown");
        System.out.println("Spend control: monthly credit limit parses beside the windows and "
                + "credits, round-trips, tolerates field types, and hides when absent.");
    }

    /** The Codex fixtures iOS and Windows already run, so all three parsers agree on them. */
    private static String sharedFixture(String name) throws Exception {
        return new String(Files.readAllBytes(Paths.get(
                System.getProperty("codex.fixtures", "tests/fixtures"))
                .resolve("../../../ios/CodexMeterCore/Tests/CodexMeterCoreTests/Fixtures")
                .resolve(name + ".json").normalize()), StandardCharsets.UTF_8);
    }

    private static void testSharedCodexFixtures() throws Exception {
        long at = 1_900_000_000_000L;
        UsageSnapshot standard = UsageParser.parse(sharedFixture("usage-standard"), at);
        check("plus".equals(standard.planType) && standard.allowed && !standard.limitReached,
                "shared usage-standard: plan and flags");
        check(standard.fiveHour.usedPercent == 37 && standard.fiveHour.remainingPercent() == 63
                        && standard.fiveHour.windowSeconds == 18_000L,
                "shared usage-standard: 5-hour meter");
        check(standard.weekly.usedPercent == 62 && standard.resetCreditsAvailable == 3,
                "shared usage-standard: weekly meter and reset credits");

        UsageSnapshot reversed = UsageParser.parse(sharedFixture("usage-reversed"), at);
        check(reversed.fiveHour.usedPercent == 88 && reversed.weekly.usedPercent == 12,
                "shared usage-reversed: windows identified by duration, not slot");

        UsageSnapshot additional = UsageParser.parse(sharedFixture("usage-additional"), at);
        check(additional.fiveHour == null && additional.weekly == null,
                "shared usage-additional: no main windows");
        UsageLimit spark = additional.additionalLimits.get(0);
        check("codex_bengalfox".equals(spark.meteredFeature) && !spark.allowed
                        && spark.limitReached && spark.primary.usedPercent == 100
                        && spark.secondary.usedPercent == 0,
                "shared usage-additional: per-model limit clamps and flags");

        UsageSnapshot precedence = UsageParser.parse(sharedFixture("usage-primary-precedence"), at);
        check(precedence.fiveHour.usedPercent == 10 && precedence.fiveHour.windowSeconds == 21_600L
                        && precedence.weekly.usedPercent == 20,
                "shared usage-primary-precedence: the main rate limit wins");
        System.out.println("Shared Codex fixtures: Android reads them the same as iOS and Windows.");
    }

    /** Matches iOS testUnrecognizedSingleWindowStillDisplaysForGoStylePlans. */
    private static void testGoStyleSingleWindow() throws Exception {
        UsageSnapshot sixtyDays = UsageParser.parse("{\"plan_type\":\"go\",\"rate_limit\":"
                + "{\"primary_window\":{\"used_percent\":41,\"limit_window_seconds\":5184000}}}",
                2_000_000_000_000L);
        check(sixtyDays.fiveHour == null && sixtyDays.weekly == null
                        && sixtyDays.monthly != null && sixtyDays.monthly.usedPercent == 41
                        && sixtyDays.monthly.windowSeconds == 5_184_000L,
                "a Go plan's single 60-day window shows as the monthly meter");
        UsageSnapshot twoDays = UsageParser.parse("{\"plan_type\":\"go\",\"rate_limit\":"
                + "{\"primary_window\":{\"used_percent\":9,\"limit_window_seconds\":172800}}}",
                2_000_000_000_000L);
        check(twoDays.weekly != null && twoDays.weekly.usedPercent == 9 && twoDays.fiveHour == null,
                "a single 2-day window shows as the long meter, not nothing");
        System.out.println("Go-style plans: a single window outside the usual buckets still shows.");
    }

    private static String fixture(String name) throws Exception {
        return new String(Files.readAllBytes(Paths.get(
                System.getProperty("codex.fixtures", "tests/fixtures")).resolve(name)),
                StandardCharsets.UTF_8);
    }

    private static void testUsageCreditsAutoHide() {
        check(new UsageCredits(true, false, "2500").shouldDisplay(),
                "positive usage-credit balance stays visible");
        check(new UsageCredits(true, false, "0.01").shouldDisplay(),
                "smallest renderable balance stays visible");
        check(new UsageCredits(false, true, "").shouldDisplay(),
                "unlimited plans always show the credits card");
        check(new UsageCredits(true, false, "").shouldDisplay(),
                "credits without a reported amount stay visible");
        check(new UsageCredits(true, false, "12k credits").shouldDisplay(),
                "unparseable non-empty balance stays visible rather than silently vanishing");
        check(!new UsageCredits(true, false, "0").shouldDisplay(),
                "zero balance is always hidden");
        check(!new UsageCredits(true, false, "0.00").shouldDisplay(),
                "fractional zero balance is always hidden");
        check(!new UsageCredits(true, false, "0.004").shouldDisplay(),
                "balance that would render as 0 is always hidden");
        check(!new UsageCredits(true, false, "-12.5").shouldDisplay(),
                "negative balance is always hidden");
        check(!new UsageCredits(false, false, "500").shouldDisplay(),
                "no purchased credits hides the card entirely");
        UsageSnapshot zeroOnly = new UsageSnapshot("plus", true, false, null, null,
                java.util.Collections.emptyList(), new UsageCredits(true, false, "0"), -1, 9L);
        check(!zeroOnly.hasDisplayableData(),
                "snapshot with only a zero balance has nothing to display");
        System.out.println("Usage-credit auto-hide: zero, near-zero, and negative balances "
                + "never render.");
    }

    private static void testResetCreditsAutoHide() {
        check(new ResetCreditsSnapshot(3, java.util.Collections.emptyList(), 1L).shouldDisplay(),
                "positive reset-credit inventory stays visible");
        check(new ResetCreditsSnapshot(1, java.util.Collections.emptyList(), 1L).shouldDisplay(),
                "single available reset stays visible");
        check(!new ResetCreditsSnapshot(0, java.util.Collections.emptyList(), 1L).shouldDisplay(),
                "zero available resets always hide the card");
        check(ResetCreditsSnapshot.shouldDisplayCount(2),
                "usage-endpoint summary count above zero stays visible");
        check(!ResetCreditsSnapshot.shouldDisplayCount(0),
                "usage-endpoint summary of zero hides the card");
        check(!ResetCreditsSnapshot.shouldDisplayCount(-1),
                "unknown reset-credit count never displays");
        UsageSnapshot zeroResetsOnly = new UsageSnapshot("plus", true, false, null, null,
                java.util.Collections.emptyList(), null, 0, 10L);
        check(!zeroResetsOnly.hasDisplayableData(),
                "snapshot with only a zero reset-credit count has nothing to display");
        UsageSnapshot positiveResetsOnly = new UsageSnapshot("plus", true, false, null, null,
                java.util.Collections.emptyList(), null, 2, 11L);
        check(positiveResetsOnly.hasDisplayableData(),
                "snapshot with available resets remains displayable");
        System.out.println("Reset-credit shouldDisplay: zero inventory is treated as empty.");
    }

    private static void testDashboardSectionOrder() {
        // Providers other than Codex list only what they report, then usage history.
        check(DashboardSections.providerSections(null, UsageProvider.GROK_BUILD.usualDashboardSections())
                        .equals(Arrays.asList(DashboardSections.WEEKLY,
                                DashboardSections.USAGE_HISTORY)),
                "Grok Build's editor lists included usage and history before any data");
        check(DashboardSections.providerSections(null,
                        UsageProvider.CLAUDE_CODE.usualDashboardSections())
                        .equals(Arrays.asList(DashboardSections.FIVE_HOUR,
                                DashboardSections.WEEKLY, DashboardSections.USAGE_HISTORY)),
                "Claude Code's editor lists 5-hour, weekly, and history before any data");
        UsageLimit spark = new UsageLimit("codex-spark", "GPT-5.3-Codex-Spark",
                "codex_bengalfox", true, false,
                new UsageWindow(24, 18000L, 0L, 2_000_000_000L), null);
        String sparkKey = DashboardSections.limitKey(spark);
        check("limit:codex-spark".equals(sparkKey), "limit key prefers the API id");
        check("limit:gpt-5.3-codex-spark".equals(DashboardSections.limitKey(new UsageLimit(
                        "", "GPT-5.3-Codex-Spark", "", true, false,
                        new UsageWindow(1, 18000L, 0L, 2_000_000_000L), null))),
                "limit key falls back to the display name");
        List<String> defaults = DashboardSections.defaultOrder(Arrays.asList(spark));
        check(defaults.equals(Arrays.asList(
                        DashboardSections.FIVE_HOUR, DashboardSections.WEEKLY,
                        DashboardSections.MONTHLY, DashboardSections.SPEND_CONTROL, sparkKey,
                        DashboardSections.USAGE_CREDITS, DashboardSections.USAGE_HISTORY,
                        DashboardSections.RESET_CREDITS)),
                "default order is 5-hour, weekly, monthly, monthly credit limit, detected "
                        + "limits, credits, history, resets");

        check(DashboardSections.resolveOrder("", defaults).equals(defaults),
                "no saved order keeps the defaults");
        List<String> saved = DashboardSections.resolveOrder(
                "usage_credits, limit:codex-spark ,five_hour,weekly", defaults);
        check(saved.equals(Arrays.asList(DashboardSections.USAGE_CREDITS, sparkKey,
                        DashboardSections.FIVE_HOUR, DashboardSections.WEEKLY,
                        DashboardSections.MONTHLY, DashboardSections.SPEND_CONTROL,
                        DashboardSections.USAGE_HISTORY, DashboardSections.RESET_CREDITS)),
                "saved order is applied with whitespace tolerated and the new monthly, spend "
                        + "control, history, and reset-credit sections slot in at their default "
                        + "positions");
        List<String> withoutSpark = DashboardSections.resolveOrder(
                "weekly,five_hour,usage_credits",
                DashboardSections.defaultOrder(Arrays.asList(spark)));
        check(withoutSpark.equals(Arrays.asList(DashboardSections.WEEKLY,
                        DashboardSections.FIVE_HOUR, DashboardSections.MONTHLY,
                        DashboardSections.SPEND_CONTROL, sparkKey,
                        DashboardSections.USAGE_CREDITS,
                        DashboardSections.USAGE_HISTORY, DashboardSections.RESET_CREDITS)),
                "newly detected Spark limit slots in before credits, not at the end");
        List<String> staleKeys = DashboardSections.resolveOrder(
                "limit:old-model,weekly,five_hour",
                Arrays.asList(DashboardSections.FIVE_HOUR, DashboardSections.WEEKLY));
        check(staleKeys.equals(Arrays.asList(DashboardSections.WEEKLY,
                        DashboardSections.FIVE_HOUR)),
                "keys for limits no longer reported are dropped");
        check(DashboardSections.serialize(saved)
                        .equals("usage_credits,limit:codex-spark,five_hour,weekly,monthly,"
                                + "spend_control,usage_history,reset_credits"),
                "order round-trips through the stored CSV form");
        check(DashboardSections.resolveOrder(null,
                        Arrays.asList(DashboardSections.FIVE_HOUR))
                        .equals(Arrays.asList(DashboardSections.FIVE_HOUR)),
                "null saved order is tolerated");

        check(!DashboardSections.isHidden("", sparkKey)
                        && !DashboardSections.isHidden(null, sparkKey),
                "no sections are hidden by default");
        String hidden = DashboardSections.setHidden("", sparkKey, true);
        check(sparkKey.equals(hidden) && DashboardSections.isHidden(hidden, sparkKey),
                "hiding a section stores its key");
        hidden = DashboardSections.setHidden(hidden, DashboardSections.USAGE_HISTORY, true);
        check(DashboardSections.isHidden(hidden, sparkKey)
                        && DashboardSections.isHidden(hidden, DashboardSections.USAGE_HISTORY),
                "multiple hidden sections coexist");
        check(DashboardSections.setHidden(hidden, sparkKey, true).equals(hidden),
                "re-hiding an already hidden section is idempotent");
        hidden = DashboardSections.setHidden(hidden, sparkKey, false);
        check(!DashboardSections.isHidden(hidden, sparkKey)
                        && DashboardSections.isHidden(hidden, DashboardSections.USAGE_HISTORY),
                "unhiding removes only the requested key");
        check("".equals(DashboardSections.setHidden(hidden,
                        DashboardSections.USAGE_HISTORY, false)),
                "unhiding the last section empties the CSV");
        System.out.println("Dashboard sections: saved order honored, auto-detected limits "
                + "keep a stable slot, and hidden-section keys round-trip.");
    }




    /** A window with no fields, or one with a zero-length duration, is dropped; valid siblings stay. */
    private static void testUnusableWindowsIgnored() throws Exception {
        UsageSnapshot malformed = UsageParser.parse("{\"plan_type\":\"plus\",\"rate_limit\":{"
                + "\"allowed\":true,\"limit_reached\":false,\"primary_window\":{},"
                + "\"secondary_window\":{\"used_percent\":25,\"limit_window_seconds\":604800,"
                + "\"reset_after_seconds\":1,\"reset_at\":2}}}", 1L);
        check(malformed.fiveHour == null, "malformed primary window ignored");
        check(malformed.weekly != null && malformed.weekly.usedPercent == 25, "valid secondary preserved");
        UsageSnapshot zero = UsageParser.parse("{\"plan_type\":\"plus\",\"rate_limit\":{"
                + "\"primary_window\":{\"used_percent\":30,\"limit_window_seconds\":0,"
                + "\"reset_after_seconds\":1,\"reset_at\":2}}}", 1L);
        check(zero.fiveHour == null && zero.weekly == null, "zero-duration usage window ignored");
    }

    private static void testNextResetSelection() {
        long now = 1_000_000L;
        UsageWindow fiveHour = new UsageWindow(10, 18_000L, 0L, 1_100L);
        UsageWindow weekly = new UsageWindow(20, 604_800L, 0L, 1_200L);
        check(new UsageSnapshot("pro", true, false, fiveHour, weekly, now)
                        .nextResetMillis(now) == 1_100_000L,
                "earliest active reset ends the live monitor");
        check(new UsageSnapshot("pro", true, false, null, weekly, now)
                        .nextResetMillis(now) == 1_200_000L,
                "weekly-only account still has a monitor end time");

        UsageWindow expiredFiveHour = new UsageWindow(10, 18_000L, 0L, 900L);
        check(new UsageSnapshot("pro", true, false, expiredFiveHour, weekly, now)
                        .nextResetMillis(now) == 1_200_000L,
                "expired five-hour reset falls back to weekly");
        check(UsageSnapshot.currentWindow(expiredFiveHour, now) == null,
                "expired five-hour window is not displayed as current");
        check(UsageSnapshot.currentWindow(weekly, now) == weekly,
                "future weekly window remains available for display");
        check(new UsageSnapshot("pro", true, false, expiredFiveHour, null, now)
                        .nextResetMillis(now) == 0L,
                "no future reset does not create an unbounded monitor");
        UsageWindow fallback = new UsageWindow(10, 18_000L, 600L, 0L);
        UsageSnapshot fallbackSnapshot = new UsageSnapshot(
                "pro", true, false, fallback, null, now);
        check(fallbackSnapshot.nextResetMillis(now) == now + 600_000L,
                "reset-after fallback schedules the monitor from observation time");
        check(UsageSnapshot.currentWindow(fallback, now, now + 600_000L) == null,
                "reset-after fallback expires the current window consistently");
    }

    private static void testCelebrationDetection() {
        long firstFetch = 1_000_000L;
        UsageSnapshot previous = snapshot(8, 3, 3600L, firstFetch);
        UsageSnapshot earlyFull = snapshot(0, 0, 7200L, firstFetch + 1000L);
        int both = CelebrationDetector.detectUnexpectedRefills(previous, earlyFull);
        check(both == (CelebrationDetector.FIVE_HOUR | CelebrationDetector.WEEKLY),
                "92% and 97% remaining refills both celebrate");
        UsageSnapshot barelyTouched = snapshot(2, 1, 3600L, firstFetch);
        check(CelebrationDetector.detectUnexpectedRefills(barelyTouched, earlyFull) == 0,
                "a point or two of wobble back to 0% is not a refill");
        check(!RefillGuard.suspect(barelyTouched, earlyFull), "and it is saved without a hold");

        UsageSnapshot fullyUsed = snapshot(100, 50, 3600L, firstFetch);
        UsageSnapshot weeklyOnlyFull = snapshot(0, 0, 7200L, firstFetch + 2000L);
        int refill = CelebrationDetector.detectUnexpectedRefills(fullyUsed, weeklyOnlyFull);
        check(refill == (CelebrationDetector.FIVE_HOUR | CelebrationDetector.WEEKLY),
                "any non-full percentage reaching 100% celebrates");

        UsageSnapshot notFull = snapshot(1, 1, 7200L, firstFetch + 2000L);
        check(CelebrationDetector.detectUnexpectedRefills(previous, notFull) == 0,
                "99% is not a complete refill");

        UsageSnapshot atNaturalReset = snapshot(0, 0, 7200L, firstFetch + 3_600_000L);
        check(CelebrationDetector.detectUnexpectedRefills(previous, atNaturalReset) == 0,
                "countdown expiry is a natural reset");

        UsageSnapshot withoutCountdown = snapshot(50, 50, 0L, firstFetch);
        check(CelebrationDetector.detectUnexpectedRefills(withoutCountdown, earlyFull) == 0,
                "unknown reset time does not guess");
        check(CelebrationDetector.detectUnexpectedRefills(null, earlyFull) == 0,
                "first snapshot establishes a baseline");

        int allRefills = CelebrationDetector.FIVE_HOUR | CelebrationDetector.WEEKLY;
        check(CelebrationDetector.withoutUserResetRefills(allRefills, firstFetch + 1000L,
                firstFetch + 5000L, firstFetch + 5000L) == 0,
                "manual reset suppresses both refill celebrations");
        check(CelebrationDetector.withoutUserResetRefills(allRefills, firstFetch + 6000L,
                firstFetch + 5000L, firstFetch + 5000L) == allRefills,
                "expired manual reset suppression does not hide external refills");
        check(CelebrationDetector.withoutUserResetRefills(CelebrationDetector.MONTHLY,
                firstFetch + 1000L, 0L, 0L, firstFetch + 5000L) == 0,
                "manual reset suppresses a monthly refill celebration");

        UsageSnapshot monthlyUsed = monthlySnapshot(40, 3600L, firstFetch);
        UsageSnapshot monthlyFull = monthlySnapshot(0, 7200L, firstFetch + 1000L);
        check(CelebrationDetector.detectUnexpectedRefills(monthlyUsed, monthlyFull)
                        == CelebrationDetector.MONTHLY,
                "early monthly refill celebrates on the free tier");

        check(CelebrationDetector.resetCreditsAdded(-1, 2) == 0,
                "first reset-credit count establishes a baseline");
        check(CelebrationDetector.resetCreditsAdded(2, 3) == 1,
                "single reset-credit increase");
        check(CelebrationDetector.resetCreditsAdded(2, 5) == 3,
                "multiple reset-credit increase");
        check(CelebrationDetector.resetCreditsAdded(3, 2) == 0,
                "reset-credit decrease is not celebrated");

        System.out.println("Celebration demo: 98% and 99% remaining -> surprise refill for both windows.");
        System.out.println("Celebration demo: countdown elapsed -> natural reset, no surprise notification.");
        System.out.println("Celebration demo: user reset marker -> no surprise notification.");
        System.out.println("Celebration demo: reset credits 2 -> 5 -> notification reports 3 added credits.");
    }



    /** Available credits sort by expiry, and each gets one reminder per valid lead time. */
    private static void testResetCreditExpiry() {
        long now = 1_000_000L;
        RateLimitResetCredit soon = new RateLimitResetCredit("soon", "both", "available",
                now - 1, now + TimeUnit.HOURS.toMillis(48), "", "");
        RateLimitResetCredit later = new RateLimitResetCredit("later", "both", "available",
                now - 1, now + TimeUnit.DAYS.toMillis(7), "", "");
        RateLimitResetCredit noExpiry = new RateLimitResetCredit("no-expiry", "both",
                "available", now - 1, 0L, "", "");
        RateLimitResetCredit redeemed = new RateLimitResetCredit("used", "both", "redeemed",
                now - 1, now + TimeUnit.HOURS.toMillis(2), "", "");
        RateLimitResetCredit expired = new RateLimitResetCredit("expired", "both", "available",
                now - 1, now - 1, "", "");

        ResetCreditsSnapshot snapshot = new ResetCreditsSnapshot(3,
                Arrays.asList(later, noExpiry, redeemed, expired, soon), now);
        List<RateLimitResetCredit> ordered = snapshot.availableCreditsByExpiry(now);
        check(ordered.size() == 3, "only current available reset credits are shown");
        check("soon".equals(ordered.get(0).id) && "later".equals(ordered.get(1).id)
                && "no-expiry".equals(ordered.get(2).id), "soonest expiry first, no expiry last");
        check(snapshot.nextExpiryMillis(now) == soon.expiresAtMillis,
                "dashboard expiry uses the first sorted credit");

        long ninetyMinutes = TimeUnit.MINUTES.toMillis(90);
        List<ResetCreditExpiryReminder> reminders = ResetCreditExpiryReminder.plan(
                Arrays.asList(soon, later, redeemed, expired),
                Arrays.asList(TimeUnit.HOURS.toMillis(1), TimeUnit.HOURS.toMillis(24),
                        ninetyMinutes, ninetyMinutes, 1L,
                        ResetCreditExpiryReminder.MAX_LEAD_TIME_MS + 1L),
                now);
        check(reminders.size() == 6, "every available credit gets each valid unique expiry reminder");
        check(reminders.get(0).creditId.equals("soon")
                        && reminders.get(0).leadTimeMillis == TimeUnit.HOURS.toMillis(24),
                "expiry reminders are sorted by trigger time");
        check(reminders.stream().anyMatch(reminder -> reminder.creditId.equals("later")
                        && reminder.leadTimeMillis == ninetyMinutes),
                "arbitrary whole-minute reminder time is accepted");
        check(reminders.stream().noneMatch(reminder -> reminder.creditId.equals("used")
                        || reminder.creditId.equals("expired")),
                "redeemed and expired credits are excluded");
        check(reminders.stream().map(ResetCreditExpiryReminder::token).distinct().count() == reminders.size(),
                "reminder identities are unique across credits and lead times");
        System.out.println("Reset-credit expiry: inventory sorts by expiry and reminders plan per lead time.");
    }

    private static void testResetCreditExpiryAutoApply() {
        long now = 3_000_000_000L;
        long minute = TimeUnit.MINUTES.toMillis(1);
        long lead = ResetCreditExpiryApply.DEFAULT_LEAD_MS;
        check(lead == TimeUnit.MINUTES.toMillis(30), "default auto-use lead is 30 minutes");
        RateLimitResetCredit due = new RateLimitResetCredit("due", "both", "available",
                now - 1, now + 20 * minute, "", "");
        RateLimitResetCredit later = new RateLimitResetCredit("later", "both", "available",
                now - 1, now + 90 * minute, "", "");
        RateLimitResetCredit redeemed = new RateLimitResetCredit("used", "both", "redeemed",
                now - 1, now + 10 * minute, "", "");
        RateLimitResetCredit expired = new RateLimitResetCredit("expired", "both", "available",
                now - 1, now - 1, "", "");
        RateLimitResetCredit noExpiry = new RateLimitResetCredit("none", "both", "available",
                now - 1, 0L, "", "");
        List<ResetCreditExpiryApply> planned = ResetCreditExpiryApply.plan(
                Arrays.asList(later, redeemed, expired, noExpiry, due), now, lead);
        check(planned.size() == 2, "only unexpired available credits are scheduled to auto-apply");
        check("due".equals(planned.get(0).creditId), "soonest expiry is scheduled first");
        check(planned.get(0).triggerAtMillis == due.expiresAtMillis - lead,
                "auto-apply triggers the chosen lead time before expiry");
        List<ResetCreditExpiryApply> dueNow = ResetCreditExpiryApply.due(
                Arrays.asList(due, later, expired), now, lead);
        check(dueNow.size() == 1 && "due".equals(dueNow.get(0).creditId),
                "only credits inside the lead window are due now");
        check(ResetCreditExpiryApply.isDue(now + 30 * minute, now, lead),
                "exactly the lead time remaining is inside the apply window");
        check(!ResetCreditExpiryApply.isDue(now + 31 * minute, now, lead),
                "just outside the lead time is not applied yet");
        check(ResetCreditExpiryApply.isDue(later.expiresAtMillis, now,
                        TimeUnit.HOURS.toMillis(2)),
                "a 2-hour lead picks up a credit expiring in 90 minutes");
        check(!ResetCreditExpiryApply.isDue(due.expiresAtMillis, now, minute),
                "the last-minute option waits until the final minute");
        check(!ResetCreditExpiryApply.isDue(expired.expiresAtMillis, now, lead),
                "already-expired credits are not applied");
        check(ResetCreditExpiryApply.normalizeLead(0L) == lead,
                "missing lead falls back to the default");
        check(ResetCreditExpiryApply.normalizeLead(TimeUnit.MINUTES.toMillis(50))
                        == TimeUnit.HOURS.toMillis(1),
                "an off-menu lead snaps to the nearest option");
        check("30 minutes".equals(ResetCreditExpiryApply.leadLabel(lead))
                        && "1 hour".equals(ResetCreditExpiryApply.leadLabel(60 * minute))
                        && "1 minute".equals(ResetCreditExpiryApply.leadLabel(minute)),
                "lead labels read naturally");
        RateLimitResetCredit alsoDue = new RateLimitResetCredit("also-due", "both", "available",
                now - 1, now + 5 * minute, "", "");
        List<ResetCreditExpiryApply> twoDue = ResetCreditExpiryApply.due(
                Arrays.asList(alsoDue, due, later), now, lead);
        check(twoDue.size() == 2
                        && "also-due".equals(twoDue.get(0).creditId)
                        && "due".equals(twoDue.get(1).creditId),
                "several due credits apply soonest first");
        System.out.println("Reset-credit auto-apply demo: credits inside the chosen lead window "
                + "apply, later and expired credits do not.");
    }

    private static void testResetCreditLowUsageAutoUse() {
        long now = 3_000_000_000L;
        long hour = 3600L;
        // 5-hour at 1% remaining, weekly at 40%, both resetting in an hour.
        UsageSnapshot low = snapshot(99, 60, hour, now);
        ResetCreditLowUsageAutoUse fire = ResetCreditLowUsageAutoUse.evaluate(low,
                ResetCreditLowUsageAutoUse.METRIC_BOTH, 1, 2, "", now);
        check(fire.fires() && "5-hour".equals(fire.windowLabel) && fire.remainingPercent == 1,
                "1% remaining on the 5-hour limit fires at a 1% threshold");
        check(!ResetCreditLowUsageAutoUse.evaluate(low,
                        ResetCreditLowUsageAutoUse.METRIC_WEEKLY, 1, 2, "", now).fires(),
                "weekly-only rule ignores a low 5-hour limit");
        check(!ResetCreditLowUsageAutoUse.evaluate(snapshot(97, 60, hour, now),
                        ResetCreditLowUsageAutoUse.METRIC_BOTH, 2, 2, "", now).fires(),
                "3% remaining waits at a 2% threshold");
        check(ResetCreditLowUsageAutoUse.evaluate(snapshot(98, 60, hour, now),
                        ResetCreditLowUsageAutoUse.METRIC_BOTH, 2, 2, "", now).fires(),
                "2% remaining fires at a 2% threshold");
        ResetCreditLowUsageAutoUse again = ResetCreditLowUsageAutoUse.evaluate(
                snapshot(100, 60, hour - 60, now + 60_000L),
                ResetCreditLowUsageAutoUse.METRIC_BOTH, 1, 1, fire.windowToken, now + 60_000L);
        check(ResetCreditLowUsageAutoUse.SKIP_ALREADY_USED.equals(again.outcome),
                "a rule fires once per usage window");
        check(ResetCreditLowUsageAutoUse.SKIP_NO_CREDIT.equals(ResetCreditLowUsageAutoUse
                        .evaluate(low, ResetCreditLowUsageAutoUse.METRIC_BOTH, 1, 0, "", now)
                        .outcome),
                "no credit means no attempt");
        check(ResetCreditLowUsageAutoUse.SKIP_RESET_IMMINENT.equals(ResetCreditLowUsageAutoUse
                        .evaluate(snapshot(100, 60, 600L, now),
                                ResetCreditLowUsageAutoUse.METRIC_BOTH, 1, 1, "", now).outcome),
                "a window refilling within 15 minutes is not worth a credit");
        check(ResetCreditLowUsageAutoUse.WAIT.equals(ResetCreditLowUsageAutoUse.evaluate(low,
                        ResetCreditLowUsageAutoUse.METRIC_BOTH, 1, 1, "",
                        now + TimeUnit.MINUTES.toMillis(5)).outcome),
                "a stale snapshot never spends a credit");
        ResetCreditLowUsageAutoUse monthly = ResetCreditLowUsageAutoUse.evaluate(
                monthlySnapshot(100, 86_400L, now),
                ResetCreditLowUsageAutoUse.METRIC_WEEKLY, 0, 1, "", now);
        check(monthly.fires() && "monthly".equals(monthly.windowLabel),
                "the weekly rule covers a free-tier monthly window");
        check(ResetCreditLowUsageAutoUse.normalizeThreshold(7)
                        == ResetCreditLowUsageAutoUse.DEFAULT_THRESHOLD,
                "an off-menu threshold falls back to 1%");
        testLowUsageRefillWaits(now);
        System.out.println("Reset-credit low-usage demo: one credit fires per window at the "
                + "threshold, never from stale data or right before a natural refill.");
    }

    private static String claudeUsageBody(boolean atLimit, boolean usableNow, String endsAt,
            int resetsLeft) {
        return "{\"five_hour\":{\"utilization\":100,\"resets_at\":\"2070-01-01T00:00:00Z\"},"
                + "\"cedar_ember\":{\"eligible\":true,\"at_limit\":" + atLimit + ","
                + "\"grants\":[{\"id\":\"grant_late\",\"label\":\"Reset\",\"resets_total\":1,"
                + "\"resets_left\":1,\"ends_at\":\"2071-01-01T00:00:00Z\",\"clears\":[\"seven_day\"],"
                + "\"usable_now\":" + usableNow + ",\"type\":\"weekly\"},"
                + "{\"id\":\"grant_soon\",\"label\":\"Reset\",\"resets_total\":2,"
                + "\"resets_left\":" + resetsLeft + ",\"ends_at\":" + endsAt + ","
                + "\"clears\":[\"five_hour\"],\"paused\":false,\"usable_now\":" + usableNow + ","
                + "\"use_requires_limit\":true,\"type\":\"session\","
                + "\"unavailable_reason\":" + (usableNow ? "null" : "\"needs_limit\"") + "},"
                + "{\"id\":\"BAD ID\",\"resets_left\":5}],"
                + "\"next_grant_id\":\"grant_soon\",\"cooldown_until\":null}}";
    }

    private static void testClaudeSavedResets() throws Exception {
        long now = java.time.Instant.parse("2070-06-01T00:00:00Z").toEpochMilli();
        ClaudeSavedResets parsed = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(false, false, "\"2070-06-03T00:00:00Z\"", 2), now);
        check(parsed != null && parsed.eligible && !parsed.atLimit,
                "cedar_ember block parses");
        check(parsed.grants.size() == 2, "grants with malformed ids are dropped");
        check(ClaudeSavedResets.needsClaudeCodeSignIn("user:profile user:inference")
                && !ClaudeSavedResets.needsClaudeCodeSignIn(ClaudeCodeApi.SCOPE)
                && !ClaudeSavedResets.needsClaudeCodeSignIn(""),
                "sign-ins without the Claude Code scope are flagged; unknown is not");
        check(ClaudeCodeApi.SCOPE.contains("user:sessions:claude_code")
                && "user:sessions:claude_code".equals(ClaudeCodeApi.refreshBody("r",
                        "user:sessions:claude_code").get("scope"))
                && !ClaudeCodeApi.refreshBody("r").containsKey("scope"),
                "Claude sign-in and refresh ask for Claude Code's scopes");
        String report = ClaudeSavedResets.describeCheck(200,
                claudeUsageBody(false, true, "\"2070-06-03T00:00:00Z\"", 2),
                "user:profile user:inference", now);
        check(report.contains("HTTP 200") && report.contains("Offered resets: yes")
                && report.contains("Resets you can use: 3") && report.contains("Sign out")
                && report.contains("Raw: {"), "reset check report shows the server's answer");
        check(ClaudeSavedResets.describeCheck(200,
                "{\"cedar_ember\":{\"eligible\":false,\"ineligible_reason\":\"surface\"}}",
                ClaudeCodeApi.SCOPE, now).contains("Offered resets: no (surface)")
                && ClaudeSavedResets.describeCheck(200, "{}", "", now)
                        .contains("not included"),
                "reset check report explains an ineligible or missing block");
        check(parsed.availableCount(now) == 3 && parsed.shouldDisplay(now),
                "available resets add up across grants");
        check("grant_soon".equals(parsed.nextGrant(now).id), "server's next grant comes first");
        check("5-hour limit".equals(parsed.nextGrant(now).clearsLabel()),
                "session grant clears the 5-hour limit");
        check(parsed.usableGrant(now) == null
                        && "Works once you hit a usage limit".equals(
                                parsed.unavailableMessage(now)),
                "a grant the server marks needs_limit waits for a limit");
        check("Session reset".equals(parsed.nextGrant(now).title())
                        && parsed.grants.get(0).clearsWeekly(),
                "grant titles and cleared limits read from type and clears");
        ClaudeSavedResets roundTrip = ClaudeSavedResets.fromJson(
                new org.json.JSONObject(parsed.toJson().toString()));
        check(roundTrip.availableCount(now) == 3 && "grant_soon".equals(roundTrip.nextGrantId)
                        && roundTrip.grants.get(1).endsAtMillis == parsed.grants.get(1).endsAtMillis,
                "saved resets survive the on-device cache");
        ClaudeSavedResets usable = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(true, true, "\"2070-06-03T00:00:00Z\"", 2), now);
        check("grant_soon".equals(usable.usableGrant(now).id), "usable grant is picked at a limit");
        check(usable.afterUse("grant_soon").availableCount(now) == 2,
                "using a reset takes one off the card right away");
        check(ClaudeSavedResets.fromUsageBody("{\"five_hour\":{}}", now) == null,
                "no cedar_ember block means no saved resets");
        check(ClaudeSavedResets.fromUsageBody("not json", now) == null,
                "unreadable body means no saved resets");
        ClaudeSavedResets none = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(false, false, "\"2070-05-01T00:00:00Z\"", 0), now);
        check(none.availableCount(now) == 1, "expired or empty grants don't count");

        org.json.JSONObject body = ClaudeSavedResets.claimBody("grant_soon", "req-123");
        check("cedar_ember".equals(body.getString("program"))
                        && "grant_soon".equals(body.getString("grant_id"))
                        && "req-123".equals(body.getString("request_id")),
                "claim body matches Claude Code's request");
        boolean rejected = false;
        try {
            ClaudeSavedResets.claimBody("../evil", "req");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "malformed grant ids are never sent");
        check(ClaudeCodeApi.resetRateLimitsUrl("0f1e2d3c-aaaa-bbbb-cccc-1234567890ab").equals(
                        "https://api.anthropic.com/api/organizations/"
                                + "0f1e2d3c-aaaa-bbbb-cccc-1234567890ab/reset_rate_limits"),
                "claim URL targets the organization");
        check(ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL.endsWith("/api/oauth/usage?cedar_ember=1&skip_spend=1"),
                "usage refresh asks for saved resets");

        ClaudeSavedResets.ClaimResult reset = ClaudeSavedResets.ClaimResult.parse(
                "{\"result\":\"reset\",\"resets_left\":1,\"cleared\":[\"five_hour\"]}");
        check(reset.applied() && reset.resetsLeft == 1 && reset.cleared.contains("five_hour"),
                "successful claim parses");
        check("Reset applied to 1 usage window.".equals(reset.userMessage()),
                "success uses the Codex wording");
        ClaudeSavedResets.ClaimResult notLimited = ClaudeSavedResets.ClaimResult.parse(
                "{\"result\":\"not_limited\"}");
        check(!notLimited.applied() && !notLimited.retryable()
                        && notLimited.userMessage().contains("no used Claude Code allowance"),
                "not_limited is final, worded like Codex's nothing-to-reset");
        check(ClaudeSavedResets.ClaimResult.UNAVAILABLE.equals(
                        ClaudeSavedResets.ClaimResult.parse("{\"result\":\"surprise\"}").result),
                "unknown results read as unavailable");
        check(ClaudeSavedResets.ClaimResult.parse("<html>").retryable(),
                "unreadable claim responses retry");
        System.out.println("Claude saved resets: status, cache, claim body, and results parse.");
    }

    /** Issue #214: the wait before a refill is a setting, separate for 5-hour and weekly. */
    private static void testLowUsageRefillWaits(long now) {
        long hour = 3600L;
        String both = ResetCreditLowUsageAutoUse.METRIC_BOTH;
        // Weekly used up, refilling on its own in exactly 24 hours; 5-hour healthy.
        UsageSnapshot weeklyOut = new UsageSnapshot("pro", true, false,
                new UsageWindow(30, 18_000L, 2 * hour, 0L),
                new UsageWindow(100, 604_800L, 24 * hour, 0L), now);
        check(ResetCreditLowUsageAutoUse.evaluate(weeklyOut, both, 1, 1, "", 15, 15, now)
                        .fires(),
                "a 15-minute wait still spends a credit on a week that refills tomorrow");
        ResetCreditLowUsageAutoUse dayWait = ResetCreditLowUsageAutoUse.evaluate(weeklyOut, both,
                1, 1, "", 15, 1440, now);
        check(ResetCreditLowUsageAutoUse.SKIP_RESET_IMMINENT.equals(dayWait.outcome)
                        && "weekly".equals(dayWait.windowLabel)
                        && dayWait.resetAtMillis == now + TimeUnit.HOURS.toMillis(24),
                "a one-day wait keeps the credit when the week refills in exactly 24 hours");
        check(ResetCreditLowUsageAutoUse.evaluate(weeklyOut, both, 1, 1, "", 15, 720, now)
                        .fires(),
                "a 12-hour wait spends the credit when the week refills in 24 hours");
        check(ResetCreditLowUsageAutoUse.evaluate(weeklyOut, both, 1, 1, "", 240, 15, now)
                        .fires(),
                "a long 5-hour wait doesn't hold back a low weekly limit");
        // 5-hour used up, refilling in 90 minutes; weekly healthy.
        UsageSnapshot fiveOut = new UsageSnapshot("pro", true, false,
                new UsageWindow(100, 18_000L, 90 * 60L, 0L),
                new UsageWindow(40, 604_800L, 72 * hour, 0L), now);
        check(ResetCreditLowUsageAutoUse.evaluate(fiveOut, both, 1, 1, "", 60, 4320, now)
                        .fires(),
                "a 1-hour 5-hour wait spends a credit 90 minutes before the refill");
        check(ResetCreditLowUsageAutoUse.SKIP_RESET_IMMINENT.equals(ResetCreditLowUsageAutoUse
                        .evaluate(fiveOut, both, 1, 1, "", 120, 0, now).outcome),
                "a 2-hour 5-hour wait keeps the credit 90 minutes before the refill");
        check(ResetCreditLowUsageAutoUse.evaluate(snapshot(100, 60, 60L, now), both, 1, 1, "",
                        0, 0, now).fires(),
                "Don't wait spends a credit even a minute before the refill");
        check(ResetCreditLowUsageAutoUse.evaluate(monthlySnapshot(100, 2 * 86_400L, now),
                        ResetCreditLowUsageAutoUse.METRIC_WEEKLY, 0, 1, "", 15, 2880, now)
                        .outcome.equals(ResetCreditLowUsageAutoUse.SKIP_RESET_IMMINENT),
                "a monthly window uses the weekly wait");
        check(ResetCreditLowUsageAutoUse.normalizeWeeklyWait(1440) == 1440
                        && ResetCreditLowUsageAutoUse.normalizeWeeklyWait(999) == 15
                        && ResetCreditLowUsageAutoUse.normalizeFiveHourWait(1440) == 15
                        && ResetCreditLowUsageAutoUse.normalizeFiveHourWait(0) == 0,
                "waits off the menu fall back to 15 minutes; 0 (Don't wait) is kept");
        check("Don't wait".equals(ResetCreditLowUsageAutoUse.waitLabel(0))
                        && "15 minutes".equals(ResetCreditLowUsageAutoUse.waitLabel(15))
                        && "1 hour".equals(ResetCreditLowUsageAutoUse.waitLabel(60))
                        && "12 hours".equals(ResetCreditLowUsageAutoUse.waitLabel(720))
                        && "1 day".equals(ResetCreditLowUsageAutoUse.waitLabel(1440))
                        && "3 days".equals(ResetCreditLowUsageAutoUse.waitLabel(4320)),
                "wait labels read in minutes, hours and days");
        System.out.println("Running-low waits: the 5-hour and weekly limits each wait for "
                + "their own refill window.");
    }

    private static ClaudeResetAutoUse claudeAuto(ClaudeSavedResets status, UsageSnapshot usage,
            boolean expiry, boolean lowUsage, String lastExpiry, String lastLow, long now) {
        return ClaudeResetAutoUse.evaluate(status, usage, expiry, TimeUnit.HOURS.toMillis(2),
                lowUsage, 1, ResetCreditLowUsageAutoUse.METRIC_BOTH, lastExpiry, lastLow, now);
    }

    private static void testClaudeResetAutoUse() {
        long now = java.time.Instant.parse("2070-06-01T00:00:00Z").toEpochMilli();
        long hour = 3600L;
        UsageSnapshot healthy = snapshot(19, 49, hour, now);
        UsageSnapshot low = snapshot(99, 49, hour, now);
        // A full reset works any time, like claude.ai's "Reset for free".
        ClaudeSavedResets usableLater = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(false, true, "\"2070-06-20T00:00:00Z\"", 1), now);
        ClaudeSavedResets usableSoon = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(false, true, "\"2070-06-01T01:30:00Z\"", 1), now);
        ClaudeSavedResets heldBack = ClaudeSavedResets.fromUsageBody(
                claudeUsageBody(false, false, "\"2070-06-01T01:30:00Z\"", 1), now);

        check(!claudeAuto(usableLater, healthy, true, true, "", "", now).fires(),
                "nothing fires with plenty left and no reset expiring");
        ClaudeResetAutoUse expiring = claudeAuto(usableSoon, healthy, true, false, "", "", now);
        check(ClaudeResetAutoUse.FIRE_EXPIRING.equals(expiring.outcome)
                        && "grant_soon".equals(expiring.grant.id),
                "a reset inside the lead time is used before it expires");
        check(!claudeAuto(usableSoon, healthy, false, false, "", "", now).fires(),
                "both rules off means nothing fires");
        check(!claudeAuto(heldBack, healthy, true, true, "", "", now).fires(),
                "a grant the server holds back is never spent");
        check(ClaudeResetAutoUse.SKIP_ALREADY_TRIED.equals(claudeAuto(usableSoon, healthy, true,
                        false, expiring.attemptKey, "", now).outcome),
                "an expiring reset is tried once");
        ClaudeResetAutoUse lowFire = claudeAuto(usableLater, low, false, true, "", "", now);
        check(ClaudeResetAutoUse.FIRE_LOW_USAGE.equals(lowFire.outcome)
                        && "grant_soon".equals(lowFire.grant.id)
                        && "5-hour".equals(lowFire.windowLabel),
                "running low on the 5-hour limit uses a reset that refills it");
        check(ClaudeResetAutoUse.SKIP_ALREADY_TRIED.equals(claudeAuto(usableLater, low, false,
                        true, "", lowFire.attemptKey, now).outcome),
                "running-low rule fires once per window");
        UsageSnapshot weeklyLow = snapshot(19, 100, 2 * hour, now);
        ClaudeResetAutoUse weekly = claudeAuto(usableLater, weeklyLow, false, true, "", "", now);
        check(weekly.fires() && "grant_late".equals(weekly.grant.id),
                "a low weekly limit picks the reset that refills the weekly limit");
        check(!claudeAuto(usableLater, snapshot(100, 49, 600L, now), false, true, "", "", now)
                        .fires(),
                "a limit that refills within 15 minutes is not worth a reset");
        ClaudeResetAutoUse soon = claudeAuto(usableLater, snapshot(100, 49, 600L, now), false,
                true, "", "", now);
        check(ClaudeResetAutoUse.SKIP_REFILLS_SOON.equals(soon.outcome)
                        && "5-hour".equals(soon.windowLabel)
                        && soon.resetAtMillis == now + 600_000L,
                "a reset held back for a refill says which limit and when it refills");
        UsageSnapshot weeklyTomorrow = new UsageSnapshot("pro", true, false,
                new UsageWindow(40, 18_000L, 3 * hour, 0L),
                new UsageWindow(100, 604_800L, 20 * hour, 0L), now);
        check(claudeAuto(usableLater, weeklyTomorrow, false, true, "", "", now).fires(),
                "with the default wait, a weekly limit refilling in 20 hours uses a reset");
        ClaudeResetAutoUse waitDay = ClaudeResetAutoUse.evaluate(usableLater, weeklyTomorrow,
                false, TimeUnit.HOURS.toMillis(2), true, 1,
                ResetCreditLowUsageAutoUse.METRIC_BOTH, 15, 1440, "", "", now);
        check(ClaudeResetAutoUse.SKIP_REFILLS_SOON.equals(waitDay.outcome)
                        && "weekly".equals(waitDay.windowLabel),
                "a one-day weekly wait keeps the reset when the week refills tomorrow");
        check(ClaudeResetAutoUse.FIRE_EXPIRING.equals(ClaudeResetAutoUse.evaluate(usableSoon,
                        weeklyTomorrow, true, TimeUnit.HOURS.toMillis(2), true, 1,
                        ResetCreditLowUsageAutoUse.METRIC_BOTH, 15, 1440, "", "", now).outcome),
                "waiting for a refill never blocks using a reset before it expires");
        check(!claudeAuto(usableSoon, low, true, true, "", "",
                        now + TimeUnit.MINUTES.toMillis(5)).fires(),
                "a stale status never spends a reset");
        ResetCreditsSnapshot shared = usableLater.toResetCreditsSnapshot(now);
        check(shared.availableCount == 2 && "Session reset".equals(
                        shared.nextExpiringAvailable(now).title),
                "Claude resets feed the shared Reset credits inventory");
        check(shared.nextExpiryMillis(now) == usableLater.nextExpiryMillis(now),
                "shared inventory keeps the next expiry");
        System.out.println("Claude saved-reset auto-use: expiry lead time and running-low rules.");
    }

    private static UsageSnapshot snapshot(int fiveHourUsed, int weeklyUsed,
            long resetAfterSeconds, long fetchedAtMillis) {
        return new UsageSnapshot("pro", true, false,
                new UsageWindow(fiveHourUsed, 18_000L, resetAfterSeconds, 0L),
                new UsageWindow(weeklyUsed, 604_800L, resetAfterSeconds, 0L),
                fetchedAtMillis);
    }

    private static UsageSnapshot monthlySnapshot(int monthlyUsed, long resetAfterSeconds,
            long fetchedAtMillis) {
        return new UsageSnapshot("free", true, false, null, null,
                new UsageWindow(monthlyUsed, 2_592_000L, resetAfterSeconds, 0L),
                java.util.Collections.emptyList(), null, -1, fetchedAtMillis);
    }

    private static void testJwtMerge() {
        String id = jwt("{\"email\":\"person@example.com\"}");
        String access = jwt("{\"https://api.openai.com/auth\":{\"chatgpt_account_id\":\"acct_123\"}}");
        JwtClaims claims = JwtClaims.fromTokens(id, access);
        check("person@example.com".equals(claims.email), "JWT email");
        check("acct_123".equals(claims.accountId), "JWT account merge");
    }

    private static void testPkce() throws Exception {
        Pkce pkce = Pkce.generate();
        check(pkce.verifier.length() >= 43 && pkce.verifier.length() <= 128, "PKCE verifier length");
        String expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(pkce.verifier.getBytes(StandardCharsets.US_ASCII)));
        check(expected.equals(pkce.challenge), "PKCE S256 challenge");
        check(pkce.state.length() >= 43, "OAuth state entropy");
    }


    private static void testSettingsTransfer() throws Exception {
        WidgetOptions widget = new WidgetOptions(WidgetOptions.STYLE_DIALS,
                WidgetOptions.DENSITY_COMFORTABLE, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_MAX, WidgetOptions.THEME_DARK, WidgetOptions.ACCENT_BLUE,
                94, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                WidgetOptions.METRIC_BOTH, false, true, false, true, true, false)
                .withPercentSymbol(false)
                .withVisibleMeters("five_hour,limit:codex-spark:primary,weekly");
        org.json.JSONObject appSettings = new org.json.JSONObject()
                .put("app_theme", WidgetOptions.THEME_DARK)
                .put("material_you", true)
                .put("refresh_minutes", 15)
                .put("refresh_on_launch", false)
                .put("usage_pace_enabled", true)
                .put("usage_pace_sensitivity", UsagePace.RELAXED)
                .put("automatic_update_checks", true)
                .put("notify_updates", true)
                .put("check_interval_hours", 24)
                .put("default_widget", SettingsTransfer.widgetOptionsToJson(widget));
        org.json.JSONObject notifications = new org.json.JSONObject()
                .put("style", "notification")
                .put("metric", "weekly")
                .put("threshold", 50)
                .put("unexpected_refills", false)
                .put("reset_credit_increases", true)
                .put("reset_credit_expiry", true)
                .put("reset_credit_expiry_auto_apply", true)
                .put("reset_credit_expiry_auto_apply_lead_ms", 3_600_000L)
                .put("reset_credit_low_usage_auto_use", true)
                .put("reset_credit_low_usage_threshold", 2)
                .put("reset_credit_low_usage_metric", "weekly")
                .put("reset_credit_expiry_lead_times",
                        SettingsTransfer.leadTimesToJson(Arrays.asList(
                                TimeUnit.HOURS.toMillis(1),
                                TimeUnit.DAYS.toMillis(1))));
        org.json.JSONObject nowBar = new org.json.JSONObject()
                .put("display_mode", NowBarDisplayMode.SAMSUNG_COMPATIBILITY)
                .put("percent_mode", NowBarPercentMode.WEEKLY)
                .put("auto_enabled", true)
                .put("accelerated_enabled", true)
                .put("metric", "five_hour")
                .put("threshold", 10);
        org.json.JSONObject authentication = new org.json.JSONObject()
                .put("access_token", "access-demo")
                .put("refresh_token", "refresh-demo")
                .put("id_token", "id-demo")
                .put("expires_at", 1_700_000_000_000L)
                .put("account_id", "acct_demo")
                .put("email", "demo@example.com");

        SettingsTransfer.Document full = SettingsTransfer.create(1_700_000_000_000L, appSettings,
                notifications, nowBar, authentication);
        String json = full.toJsonString();
        check(json.contains("\"contains_authentication\": true"), "auth flag present");
        check(json.contains(SettingsTransfer.SECURITY_WARNING), "security warning embedded");
        SettingsTransfer.Document parsed = SettingsTransfer.parse(json);
        check(parsed.hasAppSettings() && parsed.hasNotifications()
                        && parsed.hasNowBar() && parsed.hasAuthentication(),
                "all sections round-trip");
        check(parsed.presentSections().size() == 4, "four present sections");
        WidgetOptions restored = SettingsTransfer.widgetOptionsFromJson(
                parsed.appSettings.getJSONObject("default_widget"));
        check(WidgetOptions.THEME_DARK.equals(restored.theme), "widget theme restored");
        check(WidgetOptions.ACCENT_BLUE.equals(restored.accent), "widget accent restored");
        check(WidgetOptions.STYLE_DIALS.equals(restored.layout), "widget layout preference restored");
        check("five_hour,limit:codex-spark:primary,weekly".equals(restored.visibleMeters),
                "widget visible meters restored");
        check(parsed.appSettings.getBoolean("material_you"), "material you preference restored");
        check(UsagePace.RELAXED.equals(
                        parsed.appSettings.getString("usage_pace_sensitivity")),
                "usage pace sensitivity preserved");
        check(!restored.showPercentSymbol, "percent symbol flag restored");
        check(parsed.notifications.getInt("threshold") == 50, "notification threshold restored");
        check(parsed.notifications.getBoolean("reset_credit_expiry_auto_apply"),
                "expiry auto-apply preference restored");
        check(parsed.notifications.getLong("reset_credit_expiry_auto_apply_lead_ms")
                        == 3_600_000L,
                "expiry auto-apply lead time restored");
        check(parsed.notifications.getBoolean("reset_credit_low_usage_auto_use")
                        && parsed.notifications.getInt("reset_credit_low_usage_threshold") == 2
                        && "weekly".equals(parsed.notifications.getString(
                                "reset_credit_low_usage_metric")),
                "low-usage auto-use preferences restored");
        check(SettingsTransfer.leadTimesFromJson(
                parsed.notifications.getJSONArray("reset_credit_expiry_lead_times")).size() == 2,
                "lead times restored");
        check(NowBarDisplayMode.SAMSUNG_COMPATIBILITY.equals(
                        parsed.nowBar.getString("display_mode")),
                "Now Bar mode restored");
        check(parsed.nowBar.getBoolean("accelerated_enabled"),
                "accelerated Now Bar preference preserved");
        check("refresh-demo".equals(parsed.authentication.getString("refresh_token")),
                "auth refresh token restored");

        WidgetOptions currentDefaults = new WidgetOptions(WidgetOptions.STYLE_DIALS,
                WidgetOptions.DENSITY_COMPACT, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_LARGE, WidgetOptions.THEME_LIGHT, WidgetOptions.ACCENT_ROSE,
                72, WidgetOptions.RESET_RELATIVE, WidgetOptions.DISPLAY_USED,
                WidgetOptions.METRIC_WEEKLY, true, true, true, false, true, true)
                .withPercentSymbol(true);
        WidgetOptions merged = SettingsTransfer.widgetOptionsFromJson(
                new org.json.JSONObject().put("accent", WidgetOptions.ACCENT_CYAN),
                currentDefaults);
        check(WidgetOptions.ACCENT_CYAN.equals(merged.accent), "partial widget updates accent");
        check(WidgetOptions.THEME_LIGHT.equals(merged.theme),
                "partial widget keeps current theme");
        check(WidgetOptions.STYLE_DIALS.equals(merged.layout),
                "partial widget keeps current layout");
        check(merged.showPlan && merged.showResetCredits,
                "partial widget keeps current visibility flags");

        boolean malformedLeadTimesRejected = false;
        try {
            SettingsTransfer.requireLeadTimes(
                    new org.json.JSONObject().put("reset_credit_expiry_lead_times", "oops"),
                    "reset_credit_expiry_lead_times");
        } catch (IllegalArgumentException expected) {
            malformedLeadTimesRejected = true;
        }
        check(malformedLeadTimesRejected, "malformed lead times rejected");
        boolean badElementRejected = false;
        try {
            SettingsTransfer.leadTimesFromJson(new org.json.JSONArray().put("oops"));
        } catch (IllegalArgumentException expected) {
            badElementRejected = true;
        }
        check(badElementRejected, "non-numeric lead time element rejected");
        boolean outOfRangeRejected = false;
        try {
            SettingsTransfer.leadTimesFromJson(new org.json.JSONArray().put(1L));
        } catch (IllegalArgumentException expected) {
            outOfRangeRejected = true;
        }
        check(outOfRangeRejected, "out-of-range lead time element rejected");
        check(SettingsTransfer.leadTimesFromJson(new org.json.JSONArray()).isEmpty(),
                "empty lead times array remains allowed");
        boolean nullLeadTimesRejected = false;
        try {
            SettingsTransfer.leadTimesFromJson(null);
        } catch (IllegalArgumentException expected) {
            nullLeadTimesRejected = true;
        }
        check(nullLeadTimesRejected, "null lead times array rejected");

        SettingsTransfer.Document settingsOnly = parsed.selecting(true, true, true, false);
        check(settingsOnly.hasAppSettings() && !settingsOnly.hasAuthentication(),
                "section selection drops auth");
        check(!settingsOnly.toJson().optBoolean("contains_authentication", true),
                "settings-only export clears auth flag");
        check(!settingsOnly.toJson().has("security_warning"),
                "settings-only export omits security warning");

        boolean rejected = false;
        try {
            SettingsTransfer.parse(new org.json.JSONObject()
                    .put("format", "not_codex")
                    .put("version", 1)
                    .put("sections", new org.json.JSONObject().put("app_settings", appSettings)));
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "unknown format rejected");

        boolean emptyRejected = false;
        try {
            SettingsTransfer.parse(new org.json.JSONObject()
                    .put("format", SettingsTransfer.FORMAT)
                    .put("version", SettingsTransfer.VERSION)
                    .put("sections", new org.json.JSONObject()));
        } catch (IllegalArgumentException expected) {
            emptyRejected = true;
        }
        check(emptyRejected, "empty sections rejected");
        check(SettingsTransfer.isAuthenticationSection(
                        SettingsTransfer.SECTION_AUTHENTICATION),
                "auth section detector");
        check("App settings".equals(
                        SettingsTransfer.sectionTitle(SettingsTransfer.SECTION_APP_SETTINGS)),
                "section title helper");
        System.out.println("Settings transfer JSON sections and auth warning round-trip cleanly.");
    }

    private static void testWidgetOptions() {
        WidgetOptions migrated = new WidgetOptions(WidgetOptions.LAYOUT_DETAILED,
                WidgetOptions.THEME_DARK, WidgetOptions.ACCENT_BLUE, 72,
                WidgetOptions.RESET_BOTH, WidgetOptions.DISPLAY_USED);
        check(WidgetOptions.STYLE_BARS.equals(migrated.layout), "legacy detailed migration");
        check(WidgetOptions.DENSITY_AUTO.equals(migrated.density), "default density");
        // 72 is equidistant from 56 and 88; prefer the stronger fill (88).
        check(migrated.opacity == 88, "legacy 72% opacity snaps to medium fill");
        WidgetOptions safe = new WidgetOptions("invalid", "invalid", "invalid", "invalid", 13,
                "invalid", "invalid", true, false, true);
        check(WidgetOptions.STYLE_AUTO.equals(safe.layout), "invalid style fallback");
        check(safe.opacity == 88, "invalid opacity fallback");
        check(WidgetOptions.ACCENT_MINT.equals(safe.accent), "invalid accent fallback");
        check(WidgetOptions.SURFACE_MATERIAL.equals(safe.surfaceStyle), "legacy surface fallback");
        check(WidgetOptions.GRAPHIC_AUTO.equals(safe.graphicScale), "legacy graphic fallback");
        check(!safe.showUpdated && safe.showRefresh, "boolean options");

        check(WidgetOptions.OPACITY_LEVELS.length == 3,
                "One UI widget opacity uses three levels");
        check(WidgetOptions.snapOpacity(0) == 0, "background-off stays at 0");
        check(WidgetOptions.snapOpacity(15) == 56, "legacy 15% maps to low fill");
        check(WidgetOptions.snapOpacity(40) == 56, "legacy 40% maps to low fill");
        check(WidgetOptions.snapOpacity(70) == 56, "legacy 70% maps to low fill");
        check(WidgetOptions.snapOpacity(94) == 100, "legacy 94% maps to full fill");
        check(WidgetOptions.opacityIndex(0) == 1, "background-off restores medium slider");
        check(WidgetOptions.opacityIndex(88) == 1, "default opacity is middle tick");

        WidgetOptions transparent = new WidgetOptions(WidgetOptions.STYLE_RINGS,
                WidgetOptions.DENSITY_COMFORTABLE, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_MAX, WidgetOptions.THEME_LIGHT, WidgetOptions.ACCENT_VIOLET,
                0, WidgetOptions.RESET_RELATIVE, WidgetOptions.DISPLAY_REMAINING,
                false, true, false);
        check(transparent.opacity == 0, "transparent background accepted");
        check(WidgetOptions.SURFACE_ONE_UI.equals(transparent.surfaceStyle), "One UI widget style");
        check(WidgetOptions.GRAPHIC_MAX.equals(transparent.graphicScale), "maximum graphic scale");
        check(!WidgetOptions.defaults().showTitle, "widget title defaults off");
        check(WidgetOptions.defaults().opacity == WidgetOptions.DEFAULT_OPACITY,
                "default fill uses medium opacity");

        WidgetOptions low = new WidgetOptions(WidgetOptions.STYLE_RINGS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                56, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                "both", false, false, false, false, false, false);
        WidgetOptions high = new WidgetOptions(WidgetOptions.STYLE_RINGS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                100, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                "both", false, false, false, false, false, false);
        check(low.opacity == 56, "low fill strength accepted");
        check(high.opacity == 100, "full fill strength accepted");
        WidgetOptions fiveOnly = new WidgetOptions(WidgetOptions.STYLE_RINGS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                88, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                WidgetOptions.METRIC_FIVE_HOUR, false, false, false, false, false, false);
        WidgetOptions weeklyOnly = new WidgetOptions(WidgetOptions.STYLE_RINGS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                88, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                WidgetOptions.METRIC_WEEKLY, false, false, false, false, false, false);
        check(fiveOnly.singleMetric() && fiveOnly.showsFiveHour()
                        && !fiveOnly.showsWeekly(),
                "5-hour-only widget exposes one dial");
        check(weeklyOnly.singleMetric() && !weeklyOnly.showsFiveHour()
                        && weeklyOnly.showsWeekly(),
                "weekly-only widget exposes one dial");
        check(WidgetMeters.PREF_AUTO.equals(WidgetOptions.defaults().layoutPreference()),
                "default layout preference is adaptive");
        WidgetOptions dialsPref = new WidgetOptions(WidgetOptions.STYLE_DIALS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                88, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                "both", false, false, false, false, false, false);
        check(WidgetMeters.PREF_DIALS.equals(dialsPref.layoutPreference()),
                "dials layout preference preserved");
        WidgetOptions barsPref = new WidgetOptions(WidgetOptions.STYLE_BARS,
                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM, WidgetOptions.ACCENT_BLUE,
                88, WidgetOptions.RESET_HIDDEN, WidgetOptions.DISPLAY_REMAINING,
                "both", false, false, false, false, false, false);
        check(WidgetMeters.PREF_BARS.equals(barsPref.layoutPreference()),
                "bars layout preference preserved");
        check(WidgetMeters.PREF_AUTO.equals(
                        new WidgetOptions(WidgetOptions.STYLE_RINGS,
                                WidgetOptions.DENSITY_AUTO, WidgetOptions.SURFACE_ONE_UI,
                                WidgetOptions.GRAPHIC_AUTO, WidgetOptions.THEME_SYSTEM,
                                WidgetOptions.ACCENT_BLUE, 88, WidgetOptions.RESET_HIDDEN,
                                WidgetOptions.DISPLAY_REMAINING, "both", false, false, false,
                                false, false, false).layoutPreference()),
                "legacy rings maps to adaptive preference");
    }

    private static void testWidgetMeters() {
        check(WidgetMeters.serialize(WidgetMeters.defaultVisible())
                        .equals("five_hour,weekly,next_reset,reset_credits"),
                "default visible meters csv");
        check(WidgetMeters.serialize(WidgetMeters.fromMetricMode("five_hour"))
                        .equals("five_hour"),
                "metric mode five-hour migrates");
        check(WidgetMeters.serialize(WidgetMeters.fromMetricMode("weekly"))
                        .equals("weekly"),
                "metric mode weekly migrates");
        check(WidgetMeters.effectiveVisibleCsv("", "both")
                        .equals("five_hour,weekly,next_reset,reset_credits"),
                "empty visible meters falls back to metric mode");
        check(WidgetMeters.effectiveVisibleCsv("weekly,five_hour", "both")
                        .equals("weekly,five_hour"),
                "saved visible meters keep order");

        UsageLimit spark = new UsageLimit("codex-spark", "GPT-5.3-Codex-Spark",
                "codex_bengalfox", true, false,
                new UsageWindow(40, 18000L, 600L, 0L),
                new UsageWindow(70, 604800L, 600L, 0L));
        UsageSnapshot snapshot = new UsageSnapshot("plus", true, false,
                new UsageWindow(20, 18000L, 600L, 0L),
                new UsageWindow(50, 604800L, 600L, 0L),
                java.util.Arrays.asList(spark), null, 0, System.currentTimeMillis());
        List<String> available = WidgetMeters.availableKeys(snapshot);
        check(available.equals(java.util.Arrays.asList(
                        WidgetMeters.FIVE_HOUR,
                        WidgetMeters.WEEKLY,
                        WidgetMeters.NEXT_RESET,
                        WidgetMeters.RESET_CREDITS)),
                "available meters exclude model-specific Spark limits");
        check(!available.contains(WidgetMeters.limitPrimaryKey(spark))
                        && !available.contains(WidgetMeters.limitSecondaryKey(spark)),
                "Spark limit keys are not offered for widgets");
        List<String> resolved = WidgetMeters.resolveVisible(
                "five_hour,limit:codex-spark:primary,limit:missing:primary,weekly",
                available);
        check(resolved.equals(java.util.Arrays.asList(
                        WidgetMeters.FIVE_HOUR,
                        WidgetMeters.WEEKLY)),
                "resolveVisible drops Spark and stale keys and keeps order");
        check(WidgetMeters.cap(resolved, 2).equals(java.util.Arrays.asList(
                        WidgetMeters.FIVE_HOUR, WidgetMeters.WEEKLY)),
                "capacity truncates to first N meters");
        check(WidgetMeters.resolveVisibleOrDefault(
                        "limit:gone-model:primary", available, "both")
                        .equals(WidgetMeters.defaultVisible()),
                "all-stale Spark-only selection falls back to default meters");
        check(WidgetMeters.resolveVisibleOrDefault(
                        "limit:gone-model:primary", available, "weekly")
                        .equals(WidgetMeters.defaultVisible()),
                "stale Spark-only selection falls back to defaults, not single weekly");
        check(WidgetMeters.resolveVisibleOrDefault(
                        "weekly,five_hour", available, "both")
                        .equals(java.util.Arrays.asList(WidgetMeters.WEEKLY,
                                WidgetMeters.FIVE_HOUR)),
                "valid selection is not replaced by fallback");
        check(WidgetMeters.resolveVisibleForWidget(
                        "five_hour,limit:codex-spark:primary", available, "both")
                        .equals(java.util.Arrays.asList(
                                WidgetMeters.FIVE_HOUR, WidgetMeters.WEEKLY)),
                "dropping Spark restores weekly so adaptive stays multi-meter");
        check(!WidgetMeters.resolvedSingleUsageMetric(
                        "five_hour,limit:codex-spark:primary", available, "both"),
                "Spark-stripped multi selection is not single-metric");
        check(WidgetMeters.VISUAL_BATTERY_LIST.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_AUTO,
                        WidgetMeters.resolvedSingleUsageMetric(
                                "five_hour,limit:codex-spark:primary", available, "both"),
                        2, 2, 156, 110)),
                "adaptive tall stays bars after Spark keys are stripped");
        check(WidgetMeters.resolvedSingleUsageMetric("five_hour", available, "five_hour"),
                "intentional five-hour-only selection stays single-metric");
        check(WidgetMeters.lockSlotCapacity() == 2, "lock widgets cap at two meters");
        check(WidgetMeters.shortLabel(WidgetMeters.limitPrimaryKey(spark), snapshot)
                        .equals("Spark 5h"),
                "limit primary short label still formats from display name");
        check(WidgetMeters.shortLabel(WidgetMeters.limitSecondaryKey(spark), snapshot)
                        .equals("Spark W"),
                "limit secondary short label still formats from display name");
        check(WidgetMeters.shortLabel(WidgetMeters.FIVE_HOUR, snapshot).equals("5h"),
                "five-hour short label");
        check(WidgetMeters.shortLabel(WidgetMeters.WEEKLY, snapshot).equals("Wk"),
                "weekly short label");

        check(WidgetMeters.VISUAL_RINGS.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_AUTO, false, 1, 2, 70, 110)),
                "auto short both uses rings");
        check(WidgetMeters.VISUAL_FOUR_DIALS.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_AUTO, false, 1, 4, 70, 250)),
                "auto wide short both uses four dials");
        check(WidgetMeters.VISUAL_BATTERY_LIST.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_AUTO, false, 2, 2, 156, 110)),
                "auto tall both uses battery list");
        check(WidgetMeters.VISUAL_DIALS.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_AUTO, true, 2, 2, 156, 110)),
                "auto tall single uses dials");
        check(WidgetMeters.VISUAL_FOUR_DIALS.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_DIALS, false, 2, 2, 156, 110)),
                "forced dials never returns battery list");
        check(WidgetMeters.VISUAL_BATTERY_LIST.equals(WidgetMeters.resolveHomeVisualStyle(
                        WidgetMeters.PREF_BARS, true, 1, 2, 70, 110)),
                "forced bars always returns battery list");
        check(WidgetMeters.slotCapacity(WidgetMeters.VISUAL_BATTERY_LIST, 70) == 2,
                "short bars capacity is 2");
        check(WidgetMeters.slotCapacity(WidgetMeters.VISUAL_BATTERY_LIST, 156) == 4,
                "tall bars capacity is 4");
        check(WidgetMeters.slotCapacity(WidgetMeters.VISUAL_FOUR_DIALS, 70) == 4,
                "four dials capacity is 4");
        check(WidgetMeters.slotCapacity(WidgetMeters.VISUAL_RINGS, 70) == 2,
                "rings capacity is 2");
        System.out.println("Widget meter catalog, capacity, and layout preference checks passed.");
    }

    private static void testOnboardingFlow() {
        check(OnboardingFlow.launchAction(false, false, false, false)
                        == OnboardingFlow.LAUNCH_ONBOARDING,
                "fresh install opens onboarding");
        check(OnboardingFlow.launchAction(false, true, false, false)
                        == OnboardingFlow.LAUNCH_MAIN_AND_COMPLETE,
                "signed-in upgrade is not interrupted");
        check(OnboardingFlow.launchAction(false, true, true, false)
                        == OnboardingFlow.LAUNCH_ONBOARDING,
                "OAuth return resumes onboarding");
        check(OnboardingFlow.launchAction(false, true, false, true)
                        == OnboardingFlow.LAUNCH_ONBOARDING,
                "a setup in progress resumes after a sign-in");
        check(OnboardingFlow.launchAction(true, false, false, false)
                        == OnboardingFlow.LAUNCH_MAIN,
                "completed onboarding stays completed after sign-out");
        check(OnboardingFlow.stepCount(2) == 5, "two providers: welcome, pick, two sign-ins, done");
        check(OnboardingFlow.completeStep(1) == 3, "one provider finishes on step four");
        check(OnboardingFlow.signInIndex(2, 2) == 0 && OnboardingFlow.signInIndex(3, 2) == 1,
                "sign-in steps map to the chosen providers in order");
        check(OnboardingFlow.signInIndex(4, 2) == -1
                        && OnboardingFlow.signInIndex(OnboardingFlow.STEP_PROVIDERS, 2) == -1,
                "other steps are not sign-in steps");
        check(OnboardingFlow.initialStep(3, 2) == 3,
                "a saved sign-in step survives the browser round trip");
        check(OnboardingFlow.initialStep(4, 0) == OnboardingFlow.STEP_WELCOME,
                "a saved step past the end resets safely");
        check(OnboardingFlow.normalizeStep(2, 0) == OnboardingFlow.STEP_PROVIDERS,
                "no providers chosen keeps the picker open");
        check(OnboardingFlow.nextStep(OnboardingFlow.STEP_PROVIDERS, 0)
                        == OnboardingFlow.STEP_PROVIDERS,
                "the picker needs at least one provider");
        check(OnboardingFlow.nextStep(OnboardingFlow.completeStep(3), 3)
                        == OnboardingFlow.completeStep(3),
                "next step clamps at completion");
        check(OnboardingFlow.previousStep(OnboardingFlow.STEP_WELCOME, 1)
                        == OnboardingFlow.STEP_WELCOME,
                "previous step clamps at welcome");
        check(OnboardingFlow.normalizeStep(99, 1) == OnboardingFlow.STEP_WELCOME,
                "invalid persisted page resets safely");
    }

    /** The page shown after browser sign-in escapes what it echoes and only returns on its own after success. */
    private static void testOAuthBrowserPage() {
        String success = OAuthBrowserPage.render(
                "Connected <securely> & ready.", true, "codexmeter://auth/complete");
        check(success.contains("Connected &lt;securely&gt; &amp; ready.") && !success.contains("<securely>"),
                "browser message HTML escaping");
        check(success.contains("setTimeout"), "successful browser page automatically returns");
        String failure = OAuthBrowserPage.render("Denied", false, "codexmeter://auth/complete");
        check(!failure.contains("setTimeout"), "failure page waits for user");
        String escapedScript = OAuthBrowserPage.javascriptString("x'\\\n\u2028");
        check("x\\'\\\\\\n\\u2028".equals(escapedScript), "browser script escaping");
    }

    private static void testReleaseVersions() {
        check(ReleaseVersion.compare("v2.2.0", "2.1.9") > 0,
                "release tag version ordering");
        check(ReleaseVersion.compare("2.1", "2.1.0") == 0,
                "short release version normalization");
        check(ReleaseVersion.compare("3.0.0", "3.0.0-rc.2") > 0,
                "stable release follows prerelease");
        check(ReleaseVersion.compare("3.0.0-rc.10", "3.0.0-rc.2") > 0,
                "numeric prerelease ordering");
        check(ReleaseVersion.parse("release-2.0") == null,
                "invalid release tag rejected");
    }

    private static void testText() {
        check("".equals(Text.clean(null)) && "a b".equals(Text.clean("  a b \n")), "clean trims and nulls to empty");
        check("fallback".equals(Text.orDefault("   ", "fallback")), "blank text uses the fallback");
        check("abc".equals(Text.clip(" abcdef ", 3)) && "ab".equals(Text.clip("ab", 3)), "clip bounds length");
        check("a".equals(Text.clip("a\uD83D\uDE00", 2)), "clip never splits an emoji");
        check("abcd…".equals(Text.ellipsize("abcdefgh", 5)) && Text.ellipsize("abcdefgh", 5).length() == 5,
                "ellipsize fits its marker inside the limit");
        check("ab…".equals(Text.ellipsize("ab cdef", 4)), "ellipsize drops a dangling space");
        System.out.println("Text helper: trims, falls back, clips and ellipsizes without splitting characters.");
    }

    private static void testGitHubReleases() throws Exception {
        check("https://github.com/BenItBuhner/Codex-Meter".equals( // pragma: allowlist secret
                        GitHubReleaseSource.REPOSITORY_URL),
                "canonical release repository");
        check("https://api.github.com/repos/BenItBuhner/Codex-Meter/releases?per_page=30" // pragma: allowlist secret
                        .equals(GitHubReleaseSource.RELEASES_API_URL),
                "canonical release API endpoint");
        String json = "["
                + releaseJson("v2.2.0", false, false, true, true)
                + "," + releaseJson("v3.0.0-beta.1", false, true, true, true)
                + "," + releaseJson("v9.0.0", true, false, true, true)
                + "," + releaseJson("v2.3.0", false, false, true, false)
                + "]";
        java.util.List<GitHubRelease> releases = GitHubReleaseParser.parse(json);
        check(releases.size() == 2, "only complete published releases accepted");
        check("3.0.0-beta.1".equals(releases.get(0).version),
                "release history sorted semantically");
        GitHubRelease latest = GitHubReleaseParser.latestStable(releases);
        check(latest != null && "2.2.0".equals(latest.version),
                "automatic updates exclude prereleases");
        check(latest.isNewerThan("2.1.0"), "new release detected");
        check(GitHubReleaseParser.findVersion(releases, "v2.2") == latest,
                "release version lookup normalized");
        check(GitHubReleaseParser.parse("[]").isEmpty(), "empty release history accepted");
        check(!GitHubReleaseParser.isGitHubHttps("http://github.com/file.apk"),
                "non-HTTPS release URL rejected");
        check(!GitHubReleaseParser.isGitHubHttps("https://github.com.evil.example/file.apk"),
                "lookalike GitHub host rejected");
        String releasesRoot = GitHubReleaseSource.REPOSITORY_URL + "/releases/";
        check(GitHubReleaseParser.isGitHubHttps(releasesRoot + "download/v2.2.0/CodexMeter-2.2.0.apk"),
                "this repository's release assets are trusted");
        check(!GitHubReleaseParser.isGitHubHttps("https://github.com/someone/Codex-Meter/releases/download/v9/x.apk"),
                "another repository's releases are rejected");
        check(!GitHubReleaseParser.isGitHubHttps("https://gist.github.com/BenItBuhner/Codex-Meter/releases/x.apk"),
                "GitHub subdomains are rejected");
        check(!GitHubReleaseParser.isGitHubHttps(GitHubReleaseSource.REPOSITORY_URL + "/raw/main/x.apk"),
                "files outside the releases are rejected");
        check(!GitHubReleaseParser.isGitHubHttps(releasesRoot + "download/../../../evil/x.apk"),
                "path traversal out of the releases is rejected");
        check(!GitHubReleaseParser.isGitHubHttps("https://github.com:8443" + URI.create(releasesRoot).getPath() + "x.apk"),
                "non-default ports are rejected");
        String localFixture = "[" + releaseJson(
                "v2.2.0", false, false, true, true).replace(
                GitHubReleaseSource.REPOSITORY_URL,
                "http://10.0.2.2:8765") + "]";
        check(GitHubReleaseParser.parse(localFixture).isEmpty(),
                "local fixture rejected by production parser");
        check(GitHubReleaseParser.parse(localFixture, true).size() == 1,
                "local fixture accepted only in explicit debug mode");
        testCompactReleaseListing(json);
    }

    /** GitHub lists every build of every release; the cache keeps only what the updater reads. */
    private static void testCompactReleaseListing(String json) throws Exception {
        String compact = GitHubReleaseParser.compact(json);
        java.util.List<GitHubRelease> original = GitHubReleaseParser.parse(json);
        java.util.List<GitHubRelease> compacted = GitHubReleaseParser.parse(compact);
        check(original.size() == compacted.size(), "compaction keeps every installable release");
        for (int index = 0; index < original.size(); index++) {
            GitHubRelease left = original.get(index);
            GitHubRelease right = compacted.get(index);
            check(left.version.equals(right.version) && left.apkUrl.equals(right.apkUrl)
                            && left.checksumUrl.equals(right.checksumUrl)
                            && left.apkSize == right.apkSize && left.notes.equals(right.notes)
                            && left.pageUrl.equals(right.pageUrl)
                            && left.prerelease == right.prerelease,
                    "compaction keeps release fields for " + left.version);
        }
        check(!compact.contains("v9.0.0"), "compaction drops drafts");

        // Shape of a real release: 17 builds, each asset carrying its uploader profile.
        StringBuilder uploader = new StringBuilder("{");
        for (int field = 0; field < 20; field++) {
            if (field > 0) uploader.append(',');
            uploader.append("\"field").append(field)
                    .append("\":\"https://api.github.com/users/someone/something\"");
        }
        uploader.append('}');
        StringBuilder listing = new StringBuilder("[");
        int releases = 40;
        for (int index = 0; index < releases; index++) {
            String tag = "v2.9.0-alpha." + (releases - index);
            String release = releaseJson(tag, false, true, true, true);
            StringBuilder extra = new StringBuilder();
            for (int asset = 0; asset < 15; asset++) {
                extra.append(",{\"name\":\"CodexMeter-desktop-").append(asset)
                        .append(".zip\",\"size\":5,\"browser_download_url\":\"")
                        .append(GitHubReleaseSource.REPOSITORY_URL)
                        .append("/releases/download/x/y.zip\",\"uploader\":")
                        .append(uploader).append('}');
            }
            int assetsEnd = release.lastIndexOf("]}");
            release = release.substring(0, assetsEnd) + extra + release.substring(assetsEnd);
            if (index > 0) listing.append(',');
            listing.append(release);
        }
        listing.append(']');
        check(listing.length() > 512 * 1024, "fixture exceeds the old raw response cap");
        String trimmed = GitHubReleaseParser.compact(listing.toString());
        check(trimmed.length() < 64 * 1024,
                "compacted listing is small: " + trimmed.length());
        java.util.List<GitHubRelease> parsed = GitHubReleaseParser.parse(trimmed);
        check(parsed.size() == GitHubReleaseParser.MAX_RELEASES,
                "compaction keeps at most one page of releases");
        check("2.9.0-alpha.40".equals(parsed.get(0).version),
                "newest release survives compaction");
        check(!trimmed.contains("uploader") && !trimmed.contains("desktop"),
                "compaction drops other builds and uploader profiles");
        check(GitHubReleaseParser.compact(trimmed).equals(trimmed), "compaction is stable");

        // Fallback when the full listing can't be read: newest page plus /releases/latest.
        StringBuilder page = new StringBuilder("[");
        for (int index = 0; index < GitHubReleaseParser.FALLBACK_PAGE_SIZE; index++) {
            if (index > 0) page.append(',');
            page.append(releaseJson("v2.9.0-alpha." + (27 - index), false, true, true, true));
        }
        page.append(']');
        String latestStable = releaseJson("v2.8.3", false, false, true, true);
        java.util.List<GitHubRelease> small = GitHubReleaseParser.parse(
                GitHubReleaseParser.mergeCompact(page.toString(), latestStable));
        check(small.size() == GitHubReleaseParser.FALLBACK_PAGE_SIZE + 1,
                "fallback keeps the newest page and the latest stable release");
        check("2.9.0-alpha.27".equals(small.get(0).version), "fallback keeps the newest alpha first");
        GitHubRelease stable = GitHubReleaseParser.latestStable(small);
        check(stable != null && "2.8.3".equals(stable.version),
                "stable users still get an update when the alphas fill the page");
        check(GitHubReleaseParser.parse(GitHubReleaseParser.mergeCompact(
                "[" + latestStable + "]", latestStable)).size() == 1,
                "the latest release is not listed twice");
        check(GitHubReleaseParser.parse(GitHubReleaseParser.mergeCompact(null, latestStable)).size() == 1,
                "the latest release alone is enough");
        check(GitHubReleaseParser.parse(GitHubReleaseParser.mergeCompact(page.toString(), null)).size()
                == GitHubReleaseParser.FALLBACK_PAGE_SIZE, "the page alone is enough");
    }

    private static void testUpdateChannel() throws Exception {
        check(UpdateChannel.STABLE.equals(UpdateChannel.normalize(null)),
                "update channel defaults to stable");
        check(UpdateChannel.ALPHA.equals(UpdateChannel.normalize(" Alpha ")),
                "update channel normalization");
        check(!UpdateChannel.isAlpha("nonsense"), "unknown channel treated as stable");
        String json = "["
                + releaseJson("v2.7.0-alpha.2", false, true, true, true)
                + "," + releaseJson("v2.6.10", false, false, true, true)
                + "," + releaseJson("v2.6.9", false, false, true, true)
                + "]";
        java.util.List<GitHubRelease> releases = GitHubReleaseParser.parse(json);
        check(UpdateChannel.selectUpdate(releases, "2.6.10", UpdateChannel.STABLE) == null,
                "stable channel ignores alpha builds");
        GitHubRelease alphaPick = UpdateChannel.selectUpdate(
                releases, "2.6.10", UpdateChannel.ALPHA);
        check(alphaPick != null && "2.7.0-alpha.2".equals(alphaPick.version),
                "alpha channel offers newest alpha");
        GitHubRelease alphaHop = UpdateChannel.selectUpdate(
                releases, "2.7.0-alpha.1", UpdateChannel.ALPHA);
        check(alphaHop != null && "2.7.0-alpha.2".equals(alphaHop.version),
                "alpha channel upgrades between alphas");
        check(UpdateChannel.selectUpdate(releases, "2.7.0-alpha.2", UpdateChannel.ALPHA) == null,
                "alpha channel idle on newest alpha");
        GitHubRelease revert = UpdateChannel.selectUpdate(
                releases, "2.7.0-alpha.2", UpdateChannel.STABLE);
        check(revert != null && "2.6.10".equals(revert.version),
                "stable channel offers in-place return from alpha");
        check(UpdateChannel.isReturnToStable(revert, "2.7.0-alpha.2"),
                "return-to-stable detected from alpha build");
        check(!UpdateChannel.isReturnToStable(revert, "2.6.9"),
                "stable-to-stable downgrade is not a return");
        check(UpdateChannel.selectUpdate(releases, "2.6.9", UpdateChannel.STABLE) != null,
                "stable channel still upgrades stable builds");
        String promoted = "[" + releaseJson("v2.7.0", false, false, true, true)
                + "," + releaseJson("v2.7.0-alpha.2", false, true, true, true) + "]";
        java.util.List<GitHubRelease> promotedReleases = GitHubReleaseParser.parse(promoted);
        GitHubRelease promotedPick = UpdateChannel.selectUpdate(
                promotedReleases, "2.7.0-alpha.2", UpdateChannel.ALPHA);
        check(promotedPick != null && "2.7.0".equals(promotedPick.version),
                "alpha channel follows stable promotions");
        // The first alpha cut after a shipped stable must be named for the NEXT stable
        // (2.8.0-alpha.1 after 2.7.0, never 2.7.0-alpha.1): SemVer orders X.Y.Z-alpha.N
        // below X.Y.Z, so an alpha suffixing the shipped stable is never offered.
        String firstAlpha = "[" + releaseJson("v2.8.0-alpha.1", false, true, true, true)
                + "," + releaseJson("v2.7.0", false, false, true, true) + "]";
        java.util.List<GitHubRelease> firstAlphaReleases = GitHubReleaseParser.parse(firstAlpha);
        GitHubRelease firstAlphaPick = UpdateChannel.selectUpdate(
                firstAlphaReleases, "2.7.0", UpdateChannel.ALPHA);
        check(firstAlphaPick != null && "2.8.0-alpha.1".equals(firstAlphaPick.version),
                "alpha channel offers first alpha after installed stable");
        String staleAlpha = "[" + releaseJson("v2.7.0-alpha.1", false, true, true, true)
                + "," + releaseJson("v2.7.0", false, false, true, true) + "]";
        check(UpdateChannel.selectUpdate(GitHubReleaseParser.parse(staleAlpha),
                "2.7.0", UpdateChannel.ALPHA) == null,
                "alpha suffixing the shipped stable is invisible to the updater");
    }

    private static String releaseJson(String tag, boolean draft, boolean prerelease,
            boolean apk, boolean checksum) {
        String normalized = tag.startsWith("v") ? tag.substring(1) : tag;
        StringBuilder assets = new StringBuilder();
        if (apk) {
            assets.append("{\"name\":\"CodexMeter-").append(normalized)
                    .append(".apk\",\"size\":123,\"browser_download_url\":")
                    .append("\"").append(GitHubReleaseSource.REPOSITORY_URL)
                    .append("/releases/download/")
                    .append(tag).append("/CodexMeter-").append(normalized).append(".apk\"}");
        }
        if (checksum) {
            if (assets.length() > 0) assets.append(',');
            assets.append("{\"name\":\"SHA256SUMS.txt\",\"size\":90,")
                    .append("\"browser_download_url\":")
                    .append("\"").append(GitHubReleaseSource.REPOSITORY_URL)
                    .append("/releases/download/")
                    .append(tag).append("/SHA256SUMS.txt\"}");
        }
        return "{\"tag_name\":\"" + tag + "\",\"name\":\"Codex Meter " + normalized
                + "\",\"body\":\"Changes\",\"published_at\":\"2026-07-13T00:00:00Z\","
                + "\"html_url\":\"" + GitHubReleaseSource.REPOSITORY_URL + "/releases/tag/"
                + tag + "\",\"draft\":" + draft + ",\"prerelease\":" + prerelease
                + ",\"assets\":[" + assets + "]}";
    }

    private static void testReleaseChecksums() {
        String digest = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String checksums = digest + "  CodexMeter-2.2.0.apk\n"
                + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
                + "  other.apk\n";
        check(digest.equals(ReleaseIntegrity.expectedSha256(
                        checksums, "CodexMeter-2.2.0.apk")),
                "matching APK checksum selected");
        check(ReleaseIntegrity.expectedSha256(checksums, "../other.apk").isEmpty(),
                "unsafe checksum filename rejected");
        check(ReleaseIntegrity.expectedSha256("not-a-checksum", "app.apk").isEmpty(),
                "malformed checksum rejected");
        check(ReleaseIntegrity.expectedSha256(checksums + digest
                        + "  CodexMeter-2.2.0.apk\n", "CodexMeter-2.2.0.apk").isEmpty(),
                "duplicate APK checksum rejected");
    }

    private static void testReleaseNotesMarkdown() {
        String html = ReleaseNotesMarkdown.toHtml("### Fixed\n\n"
                + "- Improved reset-duration contrast (#23).\n"
                + "- Restored in-app update discovery (#24).\n\n"
                + "### Development\n\n"
                + "- Centralized production GitHub release URLs (#24).\n\n"
                + "**Full Changelog**: https://github.com/example/Codex-Meter/compare/v2.2.0...v2.3.0 "
                + "<!-- pragma: allowlist secret -->");
        check(html.contains("<p><b>Fixed</b></p>"), "markdown heading rendered");
        check(html.contains("<ul>"), "markdown list opened");
        check(html.contains("<li>Improved reset-duration contrast (#23).</li>"),
                "markdown bullet rendered");
        check(html.contains("<li>Restored in-app update discovery (#24).</li>"),
                "second markdown bullet rendered");
        check(html.contains("<p><b>Development</b></p>"), "second markdown heading rendered");
        check(html.contains("<b>Full Changelog</b>"), "markdown bold rendered");
        check(html.contains("<a href=\"https://github.com/example/Codex-Meter/compare/v2.2.0...v2.3.0\">"),
                "markdown autolink rendered");
        check(!html.contains("pragma"), "html comments stripped from release notes");
        check(!html.contains("###"), "raw heading markers removed");
        check(!html.contains("- Improved"), "raw bullet markers removed");

        String linked = ReleaseNotesMarkdown.toHtml("See [the release](https://github.com/example/x).");
        check(linked.contains("<a href=\"https://github.com/example/x\">the release</a>"),
                "markdown link rendered");
        check(ReleaseNotesMarkdown.toHtml("").isEmpty(), "empty notes stay empty");
        check(ReleaseNotesMarkdown.toHtml("[bad](javascript:alert(1))")
                        .contains("javascript:alert(1)"),
                "unsafe markdown links stay plain text");
        check(!ReleaseNotesMarkdown.toHtml("[bad](javascript:alert(1))").contains("<a "),
                "unsafe markdown links are not anchored");

        String redactedNotes = "**Full Changelog**: https://github.com/[REDACTED]/Codex-Meter"
                + "/compare/v2.6.9...v2.6.10";
        String repaired = ReleaseNotesMarkdown.toHtml(redactedNotes);
        String expectedHref = GitHubReleaseSource.REPOSITORY_URL
                + "/compare/v2.6.9...v2.6.10";
        check(repaired.contains("<a href=\"" + expectedHref + "\">"),
                "redacted changelog owner rewritten to canonical repository");
        check(!repaired.contains("[REDACTED]"),
                "redacted changelog owner placeholder removed from rendered notes");
        check(ReleaseNotesMarkdown.repairRedactedRepositoryLinks(redactedNotes)
                        .startsWith("**Full Changelog**: " + GitHubReleaseSource.REPOSITORY_URL),
                "redacted repository link repair is reusable");
    }

    private static void testReleaseUpdatePolicy() {
        check(ReleaseUpdatePolicy.isIrreversible("2.2.0"),
                "pre-2.3.0 release is irreversible");
        check(ReleaseUpdatePolicy.isIrreversible("v2.1.0"),
                "tagged pre-2.3.0 release is irreversible");
        check(ReleaseUpdatePolicy.isIrreversible("2.2.9"),
                "latest pre-threshold release is irreversible");
        check(!ReleaseUpdatePolicy.isIrreversible("2.3.0"),
                "first in-app update release is reversible");
        check(!ReleaseUpdatePolicy.isIrreversible("2.3.1"),
                "post-threshold release is reversible");
        check(!ReleaseUpdatePolicy.isIrreversible("not-a-version"),
                "invalid versions are not flagged irreversible");
        check(ReleaseUpdatePolicy.irreversibleSummary().contains("Manual GitHub"),
                "irreversible summary mentions GitHub");
        check(ReleaseUpdatePolicy.irreversibleDetail()
                        .contains(ReleaseUpdatePolicy.FIRST_IN_APP_UPDATE_VERSION),
                "irreversible detail cites threshold version");
    }

    private static void testUpdateCheckFrequency() {
        check(UpdateCheckFrequency.normalize(1) == UpdateCheckFrequency.HOURLY,
                "hourly interval preserved");
        check(UpdateCheckFrequency.normalize(6) == UpdateCheckFrequency.EVERY_6_HOURS,
                "6-hour interval preserved");
        check(UpdateCheckFrequency.normalize(12) == UpdateCheckFrequency.EVERY_12_HOURS,
                "12-hour interval preserved");
        check(UpdateCheckFrequency.normalize(24) == UpdateCheckFrequency.DAILY,
                "daily interval preserved");
        check(UpdateCheckFrequency.normalize(168) == UpdateCheckFrequency.WEEKLY,
                "weekly interval preserved");
        check(UpdateCheckFrequency.normalize(0) == UpdateCheckFrequency.DAILY,
                "unknown interval defaults to daily");
        check(UpdateCheckFrequency.normalize(48) == UpdateCheckFrequency.DAILY,
                "unsupported interval defaults to daily");
        check(UpdateCheckFrequency.periodMillis(UpdateCheckFrequency.HOURLY)
                        == TimeUnit.HOURS.toMillis(1),
                "hourly period is one hour");
        check(UpdateCheckFrequency.periodMillis(UpdateCheckFrequency.WEEKLY)
                        == TimeUnit.DAYS.toMillis(7),
                "weekly period is seven days");
        check(UpdateCheckFrequency.flexMillis(UpdateCheckFrequency.DAILY)
                        == TimeUnit.HOURS.toMillis(6),
                "daily flex stays at six hours");
        check(UpdateCheckFrequency.flexMillis(UpdateCheckFrequency.HOURLY)
                        < UpdateCheckFrequency.periodMillis(UpdateCheckFrequency.HOURLY),
                "hourly flex is shorter than period");
        check(UpdateCheckFrequency.label(UpdateCheckFrequency.EVERY_6_HOURS)
                        .equals("Every 6 hours"),
                "6-hour label");
        check(UpdateCheckFrequency.summary(UpdateCheckFrequency.WEEKLY)
                        .toLowerCase().contains("weekly"),
                "weekly summary mentions weekly");
        for (int hours : UpdateCheckFrequency.SUPPORTED_HOURS) {
            check(UpdateCheckFrequency.flexMillis(hours)
                            <= UpdateCheckFrequency.periodMillis(hours),
                    "flex does not exceed period for " + hours + "h");
        }
    }

    private static String jwt(String payload) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8)) + "." +
                encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".x";
    }

    /**
     * Tester report, 13 Nov: the Claude Code 5-hour chart drew a tall bar at "reset". After a
     * window ends Claude reports the idle session with no reset time, so the chart axis collapsed
     * to the epoch and the finished window's 35 samples all landed on the right edge. Read against
     * the live window, those samples are a completed window and the live one is empty.
     */
    private static void testHistoryAfterIdleReset() {
        long start = 2_000_000_000_000L;
        long fiveHours = TimeUnit.HOURS.toSeconds(5);
        long reset = start + TimeUnit.HOURS.toMillis(5);
        UsageHistory history = UsageHistory.empty(UsageHistory.FIVE_HOUR);
        for (int i = 0; i < 35; i++) {
            history = history.append(new UsageWindow(i * 2, fiveHours, 0L, reset / 1000L),
                    start + TimeUnit.MINUTES.toMillis(6L * (i + 1)));
        }
        check(history.currentWindowSamples().size() == 35, "35 samples recorded in one window");
        long afterReset = reset + TimeUnit.MINUTES.toMillis(10);
        UsageWindow idle = new UsageWindow(0, fiveHours, 0L, 0L);
        check(history.append(idle, afterReset) == history,
                "an idle session with no reset time records nothing");
        UsageHistory live = history.withLiveWindow(idle, afterReset);
        check(live.currentWindowSamples().isEmpty(),
                "after an idle reset the finished window is not drawn on the live axis");
        check(!live.hasLiveAxis(), "an idle session has no live axis");
        List<List<UsageSample>> windows = live.recentWindows(5);
        check(windows.size() == 2 && windows.get(0).size() == 35 && windows.get(1).isEmpty(),
                "the finished window becomes a previous line and the live window is empty");
        List<UsageStats.WindowStats> breakdown = UsageStats.windowBreakdown(live, 5);
        check(breakdown.size() == 1 && breakdown.get(0).complete,
                "the window list shows the finished window as complete, not current");
        check(live.observedBurnRate() == 0d, "no burn rate from a finished window");

        // A window whose reset passed but is still reported with its old time reads the same way.
        UsageWindow stale = new UsageWindow(68, fiveHours, 0L, reset / 1000L);
        check(history.withLiveWindow(stale, afterReset).currentWindowSamples().isEmpty(),
                "a window past its reset has no current samples");

        // A new window: only its own samples are current, the old one is previous.
        long nextReset = afterReset + TimeUnit.HOURS.toMillis(5);
        UsageWindow next = new UsageWindow(3, fiveHours, 0L, nextReset / 1000L);
        UsageHistory resumed = history.append(next, afterReset);
        UsageHistory resumedLive = resumed.withLiveWindow(next, afterReset);
        check(resumedLive.currentWindowSamples().size() == 1, "new window starts with its own sample");
        check(resumedLive.recentWindows(5).size() == 2, "new window keeps the old one as previous");

        // While the window runs, the live view matches the recorded one.
        UsageWindow running = new UsageWindow(68, fiveHours, 0L, reset / 1000L);
        long during = start + TimeUnit.HOURS.toMillis(4);
        check(history.withLiveWindow(running, during).currentWindowSamples().size() == 35,
                "a running window keeps all of its samples");
    }

    private static void testPlanPricing() {
        check(PlanPricing.forPlan(null) == null, "null plan has no pricing");
        check(PlanPricing.forPlan("free") == null, "free plan has no researched estimates");
        check(PlanPricing.forPlan("go") == null, "go plan has no researched estimates");
        check(PlanPricing.forPlan("enterprise") == null, "unknown plans have no estimates");

        // The figures themselves are checked against fixtures/plan-pricing.json (PayloadBudgetSelfTest),
        // which the desktop tests read too; here only the shape and the arithmetic.
        PlanPricing plus = PlanPricing.forPlan("plus");
        check(plus != null && plus.monthlyPriceUsd == 20d, "plus subscription price");
        check(plus.weeklyValueUsd() == plus.monthlyValueUsd / 4d, "plus weekly value is month over four weeks");
        check(plus.byModel.size() > 1, "plus keeps per-model figures");
        for (PlanPricing.Estimate estimate : plus.byModel) {
            check(estimate.sourceUrl.startsWith("https://") && estimate.dataDate.startsWith("2026-"),
                    "every figure carries a source URL and data date");
        }

        PlanPricing pro100 = PlanPricing.forPlan("pro_100");
        check(pro100 != null && pro100.monthlyPriceUsd == 100d && "Pro 100".equals(pro100.planLabel),
                "pro 100 normalizes underscores");
        check(!pro100.hasValue(), "pro 100 has no published figure, so its value is unknown");
        check(PlanPricing.forPlan("prolite").planLabel.equals("Pro 100")
                && PlanPricing.forPlan("pro5x").planLabel.equals("Pro 100"),
                "prolite and the old Pro 5x are Pro 100");
        check(pro100.summaryRows(null).size() == 1
                && "Unknown".equals(pro100.summaryRows(null).get(0)[1]),
                "an unknown plan shows Unknown and no dollar rows");
        PlanPricing pro500 = PlanPricing.forPlan("Pro 500");
        check(pro500 != null && pro500.monthlyPriceUsd == 500d && !pro500.hasValue(),
                "pro 500 is $500 with an unknown value");

        PlanPricing pro200 = PlanPricing.forPlan("pro");
        check(pro200 != null && pro200.monthlyPriceUsd == 200d && "Pro 200".equals(pro200.planLabel),
                "pro (the old Pro 20x) is Pro 200");
        check(pro200.valueMultiplier() == pro200.monthlyValueUsd / pro200.monthlyPriceUsd,
                "pro 200 multiplier of price");
        check(pro200.fiveHourValueUsd() > 0d
                && pro200.fiveHourValueUsd() < pro200.weeklyValueUsd(),
                "5-hour burst allowance is a fraction of the weekly value");

        check(pro200.estimatedValueUsd(UsageHistory.WEEKLY, 0) == 0d, "zero percent burns nothing");
        check(pro200.estimatedValueUsd(UsageHistory.WEEKLY, 50) == pro200.weeklyValueUsd() / 2d,
                "half the weekly window burns half the weekly value");
        check(pro200.estimatedValueUsd(UsageHistory.WEEKLY, 250)
                == pro200.weeklyValueUsd(), "burned value clamps at the full allowance");
        check("Nov 7, 2026".equals(PlanPricing.displayDate("2026-11-07")), "data dates read as dates");

        check("$3,500".equals(PlanPricing.formatUsd(3500d)), "thousands formatting");
        check("$29".equals(PlanPricing.formatUsd(29.2d)), "two-digit dollars drop cents");
        check("$4.20".equals(PlanPricing.formatUsd(4.2d)), "small values keep cents");
        check("$0.00".equals(PlanPricing.formatUsd(-3d)), "negative values clamp to zero");
        System.out.println("Plan pricing: plan names, unknown values, weekly and 5-hour shares, formatting verified.");
    }

    /**
     * Tester report, 10-14 Nov: a Claude Pro user saw "Pro 20x · $200/month" and $583 per
     * 5 hours, because Claude's "Pro" badge matched the Codex table. Pricing is per provider now.
     */
    private static void testPlanPricingPerProvider() throws Exception {
        long now = 2_000_000_000_000L;
        long resetFive = (now + TimeUnit.HOURS.toMillis(3)) / 1000L;
        long resetWeek = (now + TimeUnit.DAYS.toMillis(3)) / 1000L;
        UsageSnapshot claudePro = new UsageSnapshot("Pro", true, false,
                new UsageWindow(0, TimeUnit.HOURS.toSeconds(5), 0L, resetFive),
                new UsageWindow(40, TimeUnit.DAYS.toSeconds(7), 0L, resetWeek), now);
        PlanPricing claude = PlanPricing.forProvider(PlanPricing.CLAUDE_CODE, claudePro);
        check(claude != null && "Claude Pro".equals(claude.planLabel),
                "Claude Pro is priced as Claude Pro");
        check(!"Pro 200".equals(claude.planLabel) && claude.monthlyPriceUsd == 20d,
                "Claude Pro never shows the Codex Pro 200 plan");
        check("Claude Pro · $20/month".equals(claude.title()), "Claude Pro card title");
        boolean usedRow = false;
        int modelRows = 0;
        String usedWeek = "≈ " + PlanPricing.formatUsd(claude.weeklyValueUsd() * 0.4d);
        for (String[] row : claude.summaryRows(claudePro)) {
            if ("Value used this week".equals(row[0])) usedRow = usedWeek.equals(row[1]);
            if (row[0].startsWith("All on ") && row[1].endsWith("/month")) modelRows++;
        }
        check(usedRow, "40% of the Claude Pro week is 40% of its weekly value");
        check(modelRows > 0, "the card lists per-model figures");
        check(claude.basis.contains("BenchLeader") && claude.basis.contains("Nov 7, 2026"),
                "the card names its source and data date");
        check(PlanPricing.forClaudePlan("Max 20x").planLabel.equals("Claude Ultra"),
                "a saved Max 20x badge prices as Ultra");
        check(PlanPricing.forClaudePlan("Claude Pro") != null, "a Claude Pro display name prices");
        check(PlanPricing.forClaudePlan("Team") == null && PlanPricing.forClaudePlan("Free") == null,
                "Team and Free Claude plans get no card");

        check(PlanPricing.forProvider("copilot", claudePro) == null,
                "providers without figures get no card");
        check(PlanPricing.forProvider(PlanPricing.CODEX,
                claudePro.withPlanType("pro")).planLabel.equals("Pro 200"),
                "Codex Pro prices as Pro 200");

        // Grok Build reports its own included usage: planUsage.limit, in cents.
        String weeklyBody = "{\"billingCycleStart\":\"" + now + "\",\"billingCycleEnd\":\""
                + (now + TimeUnit.DAYS.toMillis(7)) + "\",\"planUsage\":{\"includedSpend\":1250,"
                + "\"limit\":5000,\"totalPercentUsed\":25}}";
        UsageSnapshot grokBuildWeekly = GrokBuildUsageParser.parse(weeklyBody, "Premium", now);
        check(grokBuildWeekly.includedValueUsd == 50d, "Grok Build included usage is read in dollars");
        UsageSnapshot restored = UsageSnapshot.fromJson(grokBuildWeekly.toJson());
        check(restored.includedValueUsd == 50d, "included usage survives a save and load");
        check(restored.withPlanType("Pro+").includedValueUsd == 50d,
                "renaming the plan keeps the included usage");
        PlanPricing cursor = PlanPricing.forProvider(PlanPricing.GROK_BUILD, grokBuildWeekly);
        check(cursor != null && cursor.reported && "Grok Build Premium · $30/month".equals(cursor.title()),
                "Grok Build card uses the reported plan and its price");
        boolean included = false;
        boolean fiveHour = false;
        boolean used = false;
        for (String[] row : cursor.summaryRows(grokBuildWeekly)) {
            included |= "Included usage".equals(row[0]) && "$50/week".equals(row[1]);
            fiveHour |= "5-hour allowance".equals(row[0]);
            used |= "Value used this week".equals(row[0]) && "≈ $13".equals(row[1]);
        }
        check(included, "Grok Build shows its weekly included usage");
        check(!fiveHour, "no 5-hour row for a plan without a 5-hour limit");
        check(used, "25% of $50 is about $13 used");
        String monthlyBody = "{\"billingCycleStart\":\"" + now + "\",\"billingCycleEnd\":\""
                + (now + TimeUnit.DAYS.toMillis(30)) + "\",\"planUsage\":{\"limit\":2000,"
                + "\"totalPercentUsed\":10}}";
        PlanPricing legacy = PlanPricing.forProvider(PlanPricing.GROK_BUILD,
                GrokBuildUsageParser.parse(monthlyBody, "Pro", now));
        check(legacy != null && legacy.monthlyValueUsd == 20d, "legacy Grok Build Pro includes $20/month");
        check(PlanPricing.forProvider(PlanPricing.GROK_BUILD, GrokBuildUsageParser.parse(
                "{\"planUsage\":{\"totalPercentUsed\":10}}", "Pro", now)) == null,
                "no Grok Build card without Grok Build's own figure");
        System.out.println("Plan pricing per provider: Claude Pro $1,200/mo, Max $7,224, Ultra $13,200;"
                + " Grok Build from its own included usage; nothing for other providers.");
    }

    private static void testUsageStats() {
        long start = 2_100_000_000_000L;
        long windowSeconds = TimeUnit.HOURS.toSeconds(5);
        long firstReset = start + TimeUnit.HOURS.toMillis(5);
        UsageHistory history = UsageHistory.empty(UsageHistory.FIVE_HOUR);
        // Completed window: 10% -> 40% -> 90% over four hours.
        history = history.append(new UsageWindow(10, windowSeconds, 0L, firstReset / 1000L),
                start + TimeUnit.HOURS.toMillis(1));
        history = history.append(new UsageWindow(40, windowSeconds, 0L, firstReset / 1000L),
                start + TimeUnit.HOURS.toMillis(3));
        history = history.append(new UsageWindow(90, windowSeconds, 0L, firstReset / 1000L),
                start + TimeUnit.HOURS.toMillis(5) - TimeUnit.MINUTES.toMillis(1));
        // Current window: slow burn.
        long secondReset = firstReset + TimeUnit.HOURS.toMillis(5);
        history = history.append(new UsageWindow(5, windowSeconds, 0L, secondReset / 1000L),
                firstReset + TimeUnit.HOURS.toMillis(1));
        history = history.append(new UsageWindow(10, windowSeconds, 0L, secondReset / 1000L),
                firstReset + TimeUnit.HOURS.toMillis(2));

        List<UsageStats.WindowStats> breakdown =
                UsageStats.windowBreakdown(history, 5);
        check(breakdown.size() == 2, "breakdown covers completed plus current window");
        UsageStats.WindowStats completed = breakdown.get(0);
        UsageStats.WindowStats current = breakdown.get(1);
        check(completed.complete && !current.complete, "completion flags follow window order");
        check(completed.finalPercent == 90, "completed window final percent");
        check(completed.sampleCount == 3, "completed window sample count");
        check(!completed.exhausted, "90% never reached the limit");
        check(current.finalPercent == 10, "current window final percent");
        double expectedAverage = 80d / (4d - 1d / 60d);
        check(Math.abs(completed.averageBurnPercentPerHour - expectedAverage) < 0.1d,
                "average burn spans first to last sample");
        check(completed.peakBurnPercentPerHour > completed.averageBurnPercentPerHour,
                "peak burn exceeds the average for an accelerating window");

        // Interpolation: halfway between the 10% and 40% samples reads 25%.
        List<UsageSample> completedSamples = history.recentWindows(5).get(0);
        double midpoint = UsageStats.usedPercentAt(completedSamples,
                start + TimeUnit.HOURS.toMillis(2));
        check(Math.abs(midpoint - 25d) < 0.01d, "scrub interpolation between samples");
        check(UsageStats.usedPercentAt(completedSamples, start) < 0d,
                "times before the first sample are unavailable");
        check(UsageStats.usedPercentAt(completedSamples,
                start + TimeUnit.HOURS.toMillis(1)) == 10d, "exact sample time reads its value");

        // Typical pace across completed windows at 60% elapsed (three hours in) is 40%.
        double typical = UsageStats.typicalUsedPercentAt(history, 0.6d);
        check(Math.abs(typical - 40d) < 0.01d, "typical pace at an elapsed fraction");
        check(UsageStats.typicalUsedPercentAt(UsageHistory.empty(UsageHistory.FIVE_HOUR), 0.5d)
                < 0d, "typical pace needs a completed window");
        check(Math.abs(UsageStats.averageFinalPercent(history) - 90d) < 0.01d,
                "average completed final percent");
        check(UsageStats.peakBurnPercentPerHour(history) > 0d, "peak burn is available");
        check(UsageStats.windowStats(java.util.Collections.emptyList(), false) == null,
                "empty windows produce no stats");
        System.out.println("Usage stats demo: completed window avg "
                + Math.round(completed.averageBurnPercentPerHour) + "%/h, typical@60% = "
                + Math.round(typical) + "%.");
    }

    private static void testHistorySections() {
        check(HistorySections.all().size() == 7, "seven customizable history highlights");
        check(!HistorySections.defaultVisible(HistorySections.GUIDE),
                "chart guide starts hidden for a minimal default page");
        check(HistorySections.defaultVisible(HistorySections.WINDOW_LIST),
                "previous-window list starts visible");
        check(HistorySections.defaultVisible(HistorySections.VALUE_ESTIMATES),
                "value estimates start visible");
        check(HistorySections.isVisible("", HistorySections.INSIGHT_PACE),
                "empty overrides keep defaults");
        check(!HistorySections.isVisible(null, HistorySections.GUIDE),
                "null overrides keep defaults");

        String overrides = HistorySections.setVisible("", HistorySections.GUIDE, true);
        check(HistorySections.isVisible(overrides, HistorySections.GUIDE),
                "guide can be switched on");
        overrides = HistorySections.setVisible(overrides,
                HistorySections.VALUE_ESTIMATES, false);
        check(!HistorySections.isVisible(overrides, HistorySections.VALUE_ESTIMATES),
                "value estimates can be switched off");
        check(HistorySections.isVisible(overrides, HistorySections.INSIGHT_PEAK),
                "untouched highlights keep their defaults");
        check("guide,value_estimates".equals(overrides),
                "overrides serialize as a stable csv");

        overrides = HistorySections.setVisible(overrides, HistorySections.GUIDE, false);
        overrides = HistorySections.setVisible(overrides,
                HistorySections.VALUE_ESTIMATES, true);
        check(overrides.isEmpty(), "restoring defaults clears every override");
        check("guide".equals(HistorySections.setVisible("guide, guide ,",
                HistorySections.WINDOW_LIST, true)),
                "duplicate and blank override entries collapse");

        // Full minimal mode: everything optional switched off leaves just the charts.
        String minimal = "";
        for (String key : HistorySections.all()) {
            minimal = HistorySections.setVisible(minimal, key, false);
            check(!HistorySections.label(key).isEmpty(), "every highlight has a label");
        }
        for (String key : HistorySections.all()) {
            check(!HistorySections.isVisible(minimal, key),
                    "minimal mode hides every optional highlight");
        }
        System.out.println("History highlights: minimal defaults + per-insight overrides verified.");
    }

    private static void testWidgetProviders() {
        java.util.List<UsageProvider> order = java.util.Arrays.asList(UsageProvider.GROK_BUILD,
                UsageProvider.CODEX, UsageProvider.CLAUDE_CODE);
        check(WidgetProviders.parse("claude_code").equals(
                java.util.Arrays.asList(UsageProvider.CLAUDE_CODE)),
                "a single saved widget provider parses as one item");
        check(WidgetProviders.parse(" cursor,codex,cursor,bogus ").equals(
                java.util.Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.CODEX)),
                "widget providers keep order and skip duplicates and unknown ids");
        check(WidgetProviders.parse(null).isEmpty() && WidgetProviders.parse(" ").isEmpty(),
                "no saved widget providers parses empty");
        check("codex,claude_code".equals(WidgetProviders.serialize(java.util.Arrays.asList(
                UsageProvider.CODEX, UsageProvider.CLAUDE_CODE))),
                "widget providers serialize as csv");
        java.util.List<UsageProvider> one = java.util.Arrays.asList(UsageProvider.CODEX);
        check(WidgetProviders.toggled(one, UsageProvider.CODEX, false, order, 3).equals(one),
                "the last widget provider can't be turned off");
        check(WidgetProviders.toggled(one, UsageProvider.GROK_BUILD, true, order, 3).equals(
                java.util.Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.CODEX)),
                "turning a widget provider on follows tab order");
        java.util.List<UsageProvider> two = java.util.Arrays.asList(UsageProvider.CODEX,
                UsageProvider.CLAUDE_CODE);
        check(WidgetProviders.toggled(two, UsageProvider.GROK_BUILD, true, order, 2).equals(two),
                "wide lock widgets refuse a third provider");
        check(WidgetProviders.fallback(order, java.util.Arrays.asList(UsageProvider.CODEX,
                UsageProvider.GROK_BUILD)) == UsageProvider.CODEX,
                "unsaved widgets stay on Codex while it's signed in");
        check(WidgetProviders.fallback(order, java.util.Arrays.asList(UsageProvider.CLAUDE_CODE,
                UsageProvider.GROK_BUILD)) == UsageProvider.GROK_BUILD,
                "unsaved widgets without Codex follow tab order");
        check(WidgetProviders.fallback(order, java.util.Collections.emptyList())
                == UsageProvider.CODEX, "unsaved widgets with nobody signed in show Codex");
        java.util.List<String> both = java.util.Arrays.asList(WidgetMeters.FIVE_HOUR,
                WidgetMeters.WEEKLY, WidgetMeters.NEXT_RESET);
        check(WidgetProviders.metersFor(both, true, true, 2).equals(java.util.Arrays.asList(
                WidgetMeters.FIVE_HOUR, WidgetMeters.WEEKLY)),
                "multi-provider rows take both usage meters when they fit");
        check(WidgetProviders.metersFor(both, false, true, 1).equals(java.util.Arrays.asList(
                WidgetMeters.WEEKLY)), "Grok Build rows skip the missing five-hour window");
        check(WidgetProviders.metersFor(java.util.Arrays.asList(WidgetMeters.FIVE_HOUR), false,
                true, 1).equals(java.util.Arrays.asList(WidgetMeters.WEEKLY)),
                "a provider without the chosen meter falls back to its long window");
        check(WidgetProviders.metersFor(both, false, false, 1).equals(java.util.Arrays.asList(
                WidgetMeters.FIVE_HOUR)), "signed-out providers keep a placeholder meter");
        check(WidgetProviders.metersPerProvider(2, 4) == 2
                && WidgetProviders.metersPerProvider(3, 4) == 1
                && WidgetProviders.metersPerProvider(2, 2) == 1,
                "providers get two rows only when all of them fit twice");
        check("Codex + Claude Code".equals(WidgetProviders.summary(two))
                && "Grok Build + 2 more".equals(WidgetProviders.summary(order)),
                "widget provider summary");
        check("CLAUDE".equals(WidgetProviders.shortTag(UsageProvider.CLAUDE_CODE)),
                "lock labels use short provider tags");
        for (UsageProvider provider : UsageProvider.values()) {
            String tag = WidgetProviders.shortTag(provider);
            check(!tag.isEmpty() && tag.length() <= 6, "every provider has a short lock tag");
        }
        check(WidgetProviders.lockDefault(order, java.util.Arrays.asList(UsageProvider.CODEX,
                UsageProvider.GROK_BUILD, UsageProvider.CLAUDE_CODE), 2).equals(
                java.util.Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.CODEX)),
                "unsaved wide lock widgets show the first two signed-in tabs");
        check(WidgetProviders.lockDefault(order, java.util.Arrays.asList(UsageProvider.CLAUDE_CODE),
                2).equals(java.util.Arrays.asList(UsageProvider.CLAUDE_CODE)),
                "unsaved lock widgets show only signed-in providers");
        check(WidgetProviders.lockDefault(order, java.util.Arrays.asList(UsageProvider.CODEX,
                UsageProvider.GROK_BUILD), 1).equals(java.util.Arrays.asList(UsageProvider.GROK_BUILD)),
                "unsaved tiny lock widgets show the first signed-in tab");
        check(WidgetProviders.lockDefault(order, java.util.Collections.emptyList(), 2).equals(
                java.util.Arrays.asList(UsageProvider.GROK_BUILD)),
                "unsaved lock widgets with nobody signed in show the first tab");
        check(WidgetProviders.metersFor(java.util.Arrays.asList(WidgetMeters.FIVE_HOUR),
                false, true, 1).equals(java.util.Arrays.asList(WidgetMeters.WEEKLY)),
                "Grok Build lock gauges show the long window instead of an empty 5-hour dial");
        java.util.List<String> all = WidgetMeters.defaultVisible();
        check(WidgetProviders.homeMetersFor(all, true, true, true, 4).equals(all),
                "a stacked Codex row can show next reset and reset credits too");
        check(WidgetProviders.homeMetersFor(java.util.Arrays.asList(WidgetMeters.NEXT_RESET,
                WidgetMeters.WEEKLY), true, true, false, 1).equals(java.util.Arrays.asList(
                WidgetMeters.NEXT_RESET)), "stacked rows keep the user's meter order");
        check(WidgetProviders.homeMetersFor(java.util.Arrays.asList(WidgetMeters.RESET_CREDITS,
                WidgetMeters.FIVE_HOUR), false, true, false, 1).equals(java.util.Arrays.asList(
                WidgetMeters.WEEKLY)), "providers without resets or a 5-hour window fall back to weekly");
        java.util.List<UsageProvider> picked = WidgetProviders.choices(order,
                java.util.Arrays.asList(UsageProvider.CLAUDE_CODE), java.util.Arrays.asList(UsageProvider.CODEX));
        check(picked.size() == 2 && picked.contains(UsageProvider.CODEX)
                && picked.contains(UsageProvider.CLAUDE_CODE)
                && order.indexOf(picked.get(0)) < order.indexOf(picked.get(1)),
                "widget settings list signed-in providers plus the ones the widget shows");
        check(WidgetProviders.choices(order, java.util.Collections.emptyList(),
                java.util.Collections.emptyList()).equals(java.util.Arrays.asList(order.get(0))),
                "widget settings never list zero providers");
        check(WidgetProviders.choices(order, java.util.Collections.emptyList(),
                java.util.Collections.emptyList()).size() == 1
                && WidgetProviders.choices(order, java.util.Arrays.asList(UsageProvider.GROK_BUILD),
                java.util.Collections.emptyList()).equals(java.util.Arrays.asList(UsageProvider.GROK_BUILD)),
                "providers nobody signed in to stay out of widget settings");
        check(WidgetMeters.offeredKeys(true, true).equals(all)
                && WidgetMeters.offeredKeys(false, false).equals(java.util.Arrays.asList(
                WidgetMeters.WEEKLY, WidgetMeters.NEXT_RESET)),
                "widget settings offer only meters the providers can fill");
        UsageWindow week = new UsageWindow(10, 604800L, 0L, 0L);
        UsageWindow month = new UsageWindow(10, 2592000L, 0L, 0L);
        UsageSnapshot weekly = new UsageSnapshot("plus", true, false, null, week, 0L);
        UsageSnapshot monthly = new UsageSnapshot("free", true, false, null, null, month, null, null, -1, 0L);
        check("Weekly".equals(WidgetMeters.configLabel(WidgetMeters.WEEKLY,
                java.util.Arrays.asList(monthly, weekly))), "one weekly provider makes the row Weekly");
        check("Monthly".equals(WidgetMeters.configLabel(WidgetMeters.WEEKLY,
                java.util.Arrays.asList(monthly, null))), "only monthly providers make the row Monthly");
        check("Weekly".equals(WidgetMeters.configLabel(WidgetMeters.WEEKLY,
                java.util.Collections.<UsageSnapshot>emptyList())), "no data yet reads Weekly");
        check(!WidgetMeters.mayHaveFiveHour(weekly) && WidgetMeters.mayHaveFiveHour(null),
                "a plan without a 5-hour window hides the 5-hour meter");
    }

    private static void testUsageProviders() {
        check(UsageProvider.DEFAULT == UsageProvider.CODEX, "Codex stays the default provider");
        check(UsageProvider.fromId(null) == UsageProvider.CODEX, "missing provider -> Codex");
        check(UsageProvider.fromId("unknown") == UsageProvider.CODEX, "unknown provider -> Codex");
        check(UsageProvider.fromId(" CLAUDE_CODE ") == UsageProvider.CLAUDE_CODE,
                "provider ids are case-insensitive");
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (UsageProvider provider : UsageProvider.values()) {
            check(ids.add(provider.id), "provider ids are unique");
            check(UsageProvider.fromId(provider.id) == provider, "provider id round-trips");
        }
        check("Sign in with Claude".equals(UsageProvider.CLAUDE_CODE.signInLabel()),
                "Claude sign-in label");

        List<UsageProvider> all = Arrays.asList(UsageProvider.values());
        List<UsageProvider> codexOnly = Arrays.asList(UsageProvider.CODEX);
        check(UsageProvider.migrationDefault(null).equals(codexOnly),
                "an upgrade with no saved choice shows only Codex");
        check(UsageProvider.migrationDefault(Arrays.asList(UsageProvider.GROK_BUILD,
                UsageProvider.CODEX)).equals(Arrays.asList(UsageProvider.CODEX,
                UsageProvider.GROK_BUILD)), "an upgrade keeps providers it already signed in to");
        check(UsageProvider.enabledFromIds(null, codexOnly).equals(codexOnly),
                "no saved choice -> the fallback");
        check(UsageProvider.enabledFromIds(Arrays.asList("", "bogus"), codexOnly)
                .equals(codexOnly), "unreadable choice -> the fallback");
        check(UsageProvider.enabledFromIds(Arrays.asList("cursor", " CODEX "), codexOnly)
                .equals(Arrays.asList(UsageProvider.CODEX, UsageProvider.GROK_BUILD)),
                "enabled tabs keep enum order");
        List<UsageProvider> firstThree = Arrays.asList(UsageProvider.CODEX,
                UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD);
        List<UsageProvider> two = UsageProvider.withEnabled(firstThree, UsageProvider.CLAUDE_CODE,
                false);
        check(two.equals(Arrays.asList(UsageProvider.CODEX, UsageProvider.GROK_BUILD)),
                "turning a provider off removes only its tab");
        List<UsageProvider> one = UsageProvider.withEnabled(
                UsageProvider.withEnabled(two, UsageProvider.CODEX, false),
                UsageProvider.GROK_BUILD, false);
        check(one.equals(Arrays.asList(UsageProvider.GROK_BUILD)),
                "the last provider can't be turned off");
        check(UsageProvider.withEnabled(one, UsageProvider.CLAUDE_CODE, true)
                .equals(Arrays.asList(UsageProvider.CLAUDE_CODE, UsageProvider.GROK_BUILD)),
                "turning a provider back on restores its place");
        check(UsageProvider.visibleSelection(UsageProvider.CLAUDE_CODE, two)
                == UsageProvider.CODEX, "a hidden selected tab falls back to the first one on");
        check(UsageProvider.visibleSelection(UsageProvider.GROK_BUILD, two) == UsageProvider.GROK_BUILD,
                "a visible selected tab stays selected");
        check(UsageProvider.orderFromIds(null).equals(all), "default tab order is enum order");
        List<UsageProvider> custom = UsageProvider.orderFromIds(
                Arrays.asList("cursor", "bogus", "CURSOR", " codex "));
        check(custom.subList(0, 3).equals(Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.CODEX,
                UsageProvider.CLAUDE_CODE)) && custom.size() == all.size()
                && custom.get(3) == UsageProvider.COPILOT,
                "saved order first, duplicates and unknown ids skipped, the rest appended");
        check(UsageProvider.inOrder(two, custom)
                .equals(Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.CODEX)),
                "enabled tabs follow the chosen order");
        System.out.println("Usage providers: Codex default, stable ids, and enabled tabs verified.");
    }

    private static void testClaudeUsageParsing() throws Exception {
        // Legacy-only shape: five_hour / seven_day objects. Per-model and codename keys are
        // ignored because Claude Code no longer shows them.
        String legacy = "{"
                + "\"five_hour\":{\"utilization\":6.0,\"resets_at\":\"2026-10-19T18:59:59.943648+00:00\"},"
                + "\"seven_day\":{\"utilization\":35.4,\"resets_at\":\"2026-10-23T03:00:00Z\"},"
                + "\"seven_day_oauth_apps\":null,"
                + "\"seven_day_opus\":{\"utilization\":0.0,\"resets_at\":null},"
                + "\"seven_day_sonnet\":{\"utilization\":100,\"resets_at\":\"2026-10-23T03:00:00+00:00\"},"
                + "\"seven_day_omelette\":{\"utilization\":3.0,\"resets_at\":null},"
                + "\"iguana_necktie\":null,"
                + "\"extra_usage\":{\"is_enabled\":true,\"monthly_limit\":5000,"
                + "\"used_credits\":1200,\"utilization\":24.0}"
                + "}";
        UsageSnapshot snapshot = ClaudeUsageParser.parse(legacy, "Max 20x", 1_000L);
        check(snapshot.fiveHour != null && snapshot.fiveHour.usedPercent == 6,
                "Claude five_hour utilization is percent used");
        check(snapshot.fiveHour.windowSeconds == 18_000L, "Claude five_hour is a 5-hour window");
        check(snapshot.fiveHour.resetAtEpochSeconds
                        == java.time.OffsetDateTime.parse("2026-10-19T18:59:59Z").toEpochSecond(),
                "Claude resets_at with fractional seconds parses");
        check(snapshot.weekly != null && snapshot.weekly.usedPercent == 35
                        && snapshot.weekly.windowSeconds == 604_800L,
                "Claude seven_day maps to weekly");
        check(snapshot.weekly.remainingPercent() == 65, "Claude weekly remaining");
        check(snapshot.monthly == null, "Claude has no monthly window");
        check("Max 20x".equals(snapshot.planType), "Claude plan label kept");
        check(snapshot.additionalLimits.size() == 1,
                "legacy Opus, Sonnet, and codename keys are not shown");
        UsageLimit extra = snapshot.additionalLimits.get(0);
        check("Extra usage".equals(extra.displayName()) && extra.primary.usedPercent == 24,
                "Claude extra usage maps to a monthly cap");
        check(!snapshot.limitReached && snapshot.allowed,
                "ignored legacy keys never mark the snapshot limited");

        // Current shape: the server-built limits[] list drives the cards.
        String current = "{"
                + "\"five_hour\":{\"utilization\":40.0,\"resets_at\":\"2026-10-19T14:59:59+00:00\"},"
                + "\"seven_day\":{\"utilization\":19.0,\"resets_at\":\"2026-10-23T03:00:00+00:00\"},"
                + "\"seven_day_sonnet\":{\"utilization\":2.0,\"resets_at\":null},"
                + "\"limits\":["
                + "{\"kind\":\"session\",\"group\":\"session\",\"percent\":41,\"severity\":\"normal\","
                + "\"resets_at\":\"2026-10-19T14:59:59.729061+00:00\",\"scope\":null,\"is_active\":true},"
                + "{\"kind\":\"weekly_all\",\"group\":\"weekly\",\"percent\":20,\"severity\":\"normal\","
                + "\"resets_at\":\"2026-10-23T03:00:00+00:00\",\"scope\":null,\"is_active\":false},"
                + "{\"kind\":\"weekly_scoped\",\"group\":\"weekly\",\"percent\":100,"
                + "\"severity\":\"critical\",\"resets_at\":\"2026-10-23T03:00:00+00:00\","
                + "\"scope\":{\"model\":{\"id\":null,\"display_name\":\"Fable\"},\"surface\":null},"
                + "\"is_active\":false},"
                + "{\"kind\":\"weekly_scoped\",\"group\":\"weekly\",\"percent\":5,"
                + "\"scope\":{\"model\":{\"id\":null,\"display_name\":\"All models\"}}},"
                + "{\"kind\":\"session\",\"group\":\"session\",\"percent\":null}"
                + "],"
                + "\"extra_usage\":{\"is_enabled\":null,\"utilization\":null}"
                + "}";
        UsageSnapshot fromLimits = ClaudeUsageParser.parse(current, "Max 5x", 2_000L);
        check(fromLimits.fiveHour.usedPercent == 41 && fromLimits.fiveHour.windowSeconds == 18_000L,
                "limits[] session row is the 5-hour meter");
        check(fromLimits.weekly.usedPercent == 20 && fromLimits.weekly.windowSeconds == 604_800L,
                "limits[] weekly_all row is the weekly meter");
        check(fromLimits.additionalLimits.size() == 1,
                "only server-listed meters are shown; legacy Sonnet and All models are not");
        UsageLimit fable = fromLimits.additionalLimits.get(0);
        check("Fable only".equals(fable.displayName()) && fable.limitReached
                        && fable.primary.windowSeconds == 604_800L,
                "model-scoped weekly row becomes a Fable-only card");
        check(DashboardSections.limitKey(fable).equals("limit:claude_weekly_scoped_fable"),
                "Claude limits get stable dashboard keys");
        check(fromLimits.limitReached && !fromLimits.allowed,
                "an exhausted scoped meter marks the snapshot limited");

        String plain = "{\"limits\":["
                + "{\"kind\":\"session\",\"group\":\"session\",\"percent\":7,\"resets_at\":null},"
                + "{\"kind\":\"weekly_all\",\"group\":\"weekly\",\"percent\":3,\"resets_at\":null}]}";
        UsageSnapshot unified = ClaudeUsageParser.parse(plain, "Pro", 3L);
        check(unified.fiveHour.usedPercent == 7 && unified.weekly.usedPercent == 3
                        && unified.additionalLimits.isEmpty(),
                "a unified plan shows only the 5-hour and weekly meters");

        UsageSnapshot legacyFable = ClaudeUsageParser.parse(
                "{\"seven_day_fable\":{\"utilization\":12,\"resets_at\":null}}", "", 4L);
        check(legacyFable.additionalLimits.size() == 1
                        && "Fable only".equals(legacyFable.additionalLimits.get(0).displayName()),
                "older top-level Fable keys still show a Fable-only card");

        UsageSnapshot roundTrip = UsageSnapshot.fromJson(fromLimits.toJson());
        check(roundTrip.weekly.usedPercent == 20 && roundTrip.additionalLimits.size() == 1,
                "Claude snapshot survives the cache round-trip");

        UsageSnapshot minimal = ClaudeUsageParser.parse(
                "{\"five_hour\":null,\"seven_day\":{\"utilization\":12.6,\"resets_at\":null},"
                        + "\"extra_usage\":{\"is_enabled\":false,\"utilization\":null}}",
                "", 1L);
        check(minimal.fiveHour == null && minimal.weekly.usedPercent == 13
                        && minimal.additionalLimits.isEmpty() && !minimal.limitReached,
                "Claude null windows and disabled extra usage are skipped");
        check(ClaudeUsageParser.parseResetSeconds("not a date") == 0L,
                "bad Claude reset timestamps are ignored");
        long zoned = ClaudeUsageParser.parseResetSeconds("2026-12-01T15:30:00Z");
        check(zoned == 1796139000L, "Claude reset with a zone");
        check(ClaudeUsageParser.parseResetSeconds("2026-12-01T15:30:00") == zoned
                        && ClaudeUsageParser.parseResetSeconds("2026-12-01T15:30:00.250") == zoned,
                "a Claude reset with no zone is UTC and keeps its time of day");
        check(ClaudeUsageParser.parseResetSeconds(1796139000L) == zoned
                        && ClaudeUsageParser.parseResetSeconds(1796139000000L) == zoned
                        && ClaudeUsageParser.parseResetSeconds(1796139000.0) == zoned,
                "a numeric Claude reset is epoch seconds or milliseconds");
        UsageSnapshot numericReset = ClaudeUsageParser.parse(
                "{\"five_hour\":{\"utilization\":30,\"resets_at\":1796139000000},"
                        + "\"seven_day\":{\"utilization\":5,\"resets_at\":\"2026-12-01T15:30:00\"}}",
                "", 1L);
        check(numericReset.fiveHour.resetAtEpochSeconds == zoned
                        && numericReset.weekly.resetAtEpochSeconds == zoned,
                "Claude windows keep numeric and zoneless reset times");

        // Anthropic renamed Max 5x to Max and Max 20x to Ultra (October 2026). The tier string
        // did not change, and the profile now also carries the current name.
        check("Ultra".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"organization_type\":\"claude_max\","
                        + "\"rate_limit_tier\":\"default_claude_max_20x\"}}")),
                "Claude Max 20x tier is now called Ultra");
        check("Max".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"rate_limit_tier\":\"default_claude_max_5x\"}}")),
                "Claude Max 5x tier is now called Max");
        check("Ultra".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"organization_type\":\"claude_max\","
                        + "\"rate_limit_tier\":\"default_claude_max_20x\","
                        + "\"plan_display_name\":\"Ultra\","
                        + "\"plan_display_label\":\"Ultra plan\"}}")),
                "Claude plan_display_name wins");
        check("Max".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"rate_limit_tier\":\"default_claude_max_5x\","
                        + "\"plan_display_name\":\"<script>alert(1)</script>\"}}")),
                "Claude ignores a display name that is not a plan name");
        check("Max".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"rate_limit_tier\":\"default_claude_max_5x\","
                        + "\"plan_display_name\":null}}")),
                "Claude null display name falls back to the tier");
        check("Ultra".equals(ClaudeUsageParser.currentPlanName("Max 20x"))
                        && "Max".equals(ClaudeUsageParser.currentPlanName("Max 5x"))
                        && "Pro".equals(ClaudeUsageParser.currentPlanName("Pro")),
                "saved Claude badges are renamed");

        // No session running: Claude still lists the 5-hour limit, without a number. That is a
        // 5-hour limit with nothing used, not a plan without one.
        UsageSnapshot idle = ClaudeUsageParser.parse(
                "{\"five_hour\":{\"utilization\":null,\"resets_at\":null},"
                        + "\"seven_day\":{\"utilization\":10,\"resets_at\":null},"
                        + "\"limits\":[{\"kind\":\"session\",\"group\":\"session\",\"percent\":null,"
                        + "\"resets_at\":null,\"scope\":null}]}", "Max", 4L);
        check(idle.fiveHour != null && idle.fiveHour.usedPercent == 0 && !idle.fiveHour.showsResetCountdown(),
                "an idle Claude 5-hour limit reads as unused, not missing");
        UsageSnapshot idleRow = ClaudeUsageParser.parse(
                "{\"five_hour\":null,\"limits\":[{\"kind\":\"session\",\"group\":\"session\","
                        + "\"percent\":null,\"scope\":null},{\"kind\":\"weekly_all\",\"group\":\"weekly\","
                        + "\"percent\":5,\"scope\":null}]}", "Max", 4L);
        check(idleRow.fiveHour != null && idleRow.fiveHour.usedPercent == 0, "an idle session row counts too");

        // Verified Ultra: five_hour is null and limits[] has no session row. Usage must still load.
        UsageSnapshot ultra = ClaudeUsageParser.parse(
                "{\"five_hour\":null,\"seven_day\":{\"utilization\":47.0,"
                        + "\"resets_at\":\"2026-11-03T17:00:00.036205+00:00\","
                        + "\"limit_dollars\":null,\"used_dollars\":null,"
                        + "\"remaining_dollars\":null,\"locked_reason\":null},"
                        + "\"seven_day_opus\":null,\"seven_day_sonnet\":null,"
                        + "\"extra_usage\":{\"is_enabled\":false,\"utilization\":null},"
                        + "\"limits\":[{\"kind\":\"weekly_all\",\"group\":\"weekly\","
                        + "\"percent\":47,\"severity\":\"normal\","
                        + "\"resets_at\":\"2026-11-03T17:00:00.036205+00:00\","
                        + "\"scope\":null,\"is_active\":true},"
                        + "{\"kind\":\"weekly_scoped\",\"group\":\"weekly\",\"percent\":2,"
                        + "\"resets_at\":\"2026-11-03T17:00:00+00:00\","
                        + "\"scope\":{\"model\":{\"id\":null,\"display_name\":\"Fable\"},"
                        + "\"surface\":null},\"is_active\":false}],"
                        + "\"cedar_ember\":{\"eligible\":false,\"grants\":[]}}",
                "Ultra", 5L);
        check(ultra.fiveHour == null && ultra.weekly.usedPercent == 47
                        && ultra.additionalLimits.size() == 1
                        && "Fable only".equals(ultra.additionalLimits.get(0).name)
                        && ultra.hasDisplayableData() && !ultra.limitReached,
                "Claude Ultra without a 5-hour limit keeps weekly and Fable meters");
        UsageSnapshot ultraRoundTrip = UsageSnapshot.fromJson(ultra.toJson());
        check(ultraRoundTrip.fiveHour == null && ultraRoundTrip.weekly.usedPercent == 47
                        && "Ultra".equals(ultraRoundTrip.planType),
                "Claude Ultra snapshot survives the saved-snapshot round trip");
        check(ClaudeCodeApi.USAGE_WITH_SAVED_RESETS_URL.endsWith("?cedar_ember=1&skip_spend=1"),
                "Claude usage read matches Claude Code's saved-reset query");
        check("Pro".equals(ClaudeUsageParser.planLabel(
                "{\"account\":{\"has_claude_pro\":true},\"organization\":{}}")),
                "Claude Pro from account flags");
        check("Team".equals(ClaudeUsageParser.planLabel(
                "{\"organization\":{\"organization_type\":\"claude_team\"}}")),
                "Claude Team from organization type");
        check("".equals(ClaudeUsageParser.planLabel("not json")), "bad profile -> no badge");
        check("me@example.com".equals(ClaudeUsageParser.email(
                "{\"account\":{\"email_address\":\"me@example.com\"}}")),
                "Claude profile email");
        System.out.println("Claude Code usage: limits list, legacy windows, extra usage, plans verified.");
    }

    private static void testClaudeOAuthRequests() throws Exception {
        String redirect = ClaudeCodeApi.redirectUri(54545);
        check("http://localhost:54545/callback".equals(redirect), "Claude loopback redirect");
        String url = ClaudeCodeApi.authorizeUrl(redirect, "challenge-value", "state-value");
        check(url.startsWith("https://claude.ai/oauth/authorize?code=true&client_id="
                + ClaudeCodeApi.CLIENT_ID + "&response_type=code&"), "Claude authorize URL");
        check(url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A54545%2Fcallback"),
                "Claude authorize redirect encoded");
        check(url.contains("scope=user%3Aprofile+user%3Ainference"), "Claude read-only scopes");
        check(url.contains("code_challenge=challenge-value&code_challenge_method=S256"),
                "Claude PKCE S256");
        check(url.endsWith("&state=state-value"), "Claude state param");
        java.util.Map<String, String> exchange = ClaudeCodeApi.codeExchangeBody(
                "auth-code#state-value", redirect, "verifier", "state-value");
        check("auth-code".equals(exchange.get("code")), "Claude strips #state from the code");
        check("authorization_code".equals(exchange.get("grant_type"))
                        && redirect.equals(exchange.get("redirect_uri"))
                        && "verifier".equals(exchange.get("code_verifier"))
                        && "state-value".equals(exchange.get("state")),
                "Claude code exchange body");
        java.util.Map<String, String> refresh = ClaudeCodeApi.refreshBody("refresh-token");
        check("refresh_token".equals(refresh.get("grant_type"))
                        && ClaudeCodeApi.CLIENT_ID.equals(refresh.get("client_id")),
                "Claude refresh body");
        long minute = 60_000L;
        long interval = ClaudeCodeApi.BACKGROUND_INTERVAL_MILLIS;
        check(ClaudeCodeApi.isRefreshDue(100 * minute, 0L, 0L, interval),
                "Claude refresh due with no cached data");
        check(!ClaudeCodeApi.isRefreshDue(100 * minute, 90 * minute, 0L, interval),
                "Claude background refresh waits 30 minutes");
        check(ClaudeCodeApi.isRefreshDue(100 * minute, 70 * minute, 0L, interval),
                "Claude background refresh runs after 30 minutes");
        check(!ClaudeCodeApi.isRefreshDue(100 * minute, 0L, 70 * minute, interval),
                "Claude backs off for an hour after a 429");
        check(ClaudeCodeApi.isRefreshDue(200 * minute, 0L, 70 * minute, interval),
                "Claude retries once the 429 back-off ends");
        check(ClaudeCodeApi.isRefreshDue(100 * minute, 94 * minute, 0L, 5 * minute),
                "widget refresh taps use the 5-minute spacing");
        check(ClaudeCodeApi.isRefreshDue(100 * minute, 200 * minute, 0L, interval),
                "a cache from the future (clock change) does not block refresh");
        System.out.println("Claude Code OAuth: authorize URL, code exchange, refresh verified.");
    }

    private static void testGrokBuildUsageParsing() throws Exception {
        check(UsageProvider.fromId("cursor") == UsageProvider.GROK_BUILD, "Grok Build provider id");
        check("Sign in with Grok Build".equals(UsageProvider.GROK_BUILD.signInLabel()),
                "Grok Build sign-in label");
        String body = "{\"billingCycleStart\":\"1791676800000\","
                + "\"billingCycleEnd\":\"2026-11-11T00:00:00Z\","
                + "\"planUsage\":{\"totalSpend\":500,\"includedSpend\":400,\"bonusSpend\":100,"
                + "\"remaining\":1500,\"limit\":2000,\"totalPercentUsed\":25,"
                + "\"autoPercentUsed\":10,\"apiPercentUsed\":15},"
                + "\"spendLimitUsage\":{\"totalSpend\":300,\"individualLimit\":1000,"
                + "\"individualUsed\":300,\"individualRemaining\":700,"
                + "\"pooledLimit\":\"20000\",\"pooledUsed\":5000,\"limitType\":\"team\"},"
                + "\"enabled\":true,\"serverTimeOffsetMs\":123}";
        UsageSnapshot snapshot = GrokBuildUsageParser.parse(body, "Pro", 1_000L);
        long end = java.time.OffsetDateTime.parse("2026-11-11T00:00:00Z").toEpochSecond();
        check(snapshot.monthly != null && snapshot.monthly.usedPercent == 25,
                "Grok Build totalPercentUsed is the included-usage window");
        check(snapshot.monthly.resetAtEpochSeconds == end,
                "Grok Build ISO billingCycleEnd is the reset");
        check(snapshot.monthly.windowSeconds == end - 1_791_676_800L,
                "Grok Build window spans the billing cycle");
        check(snapshot.fiveHour == null && snapshot.weekly == null,
                "Grok Build has no 5-hour or weekly window");
        check(snapshot.longWindowIsMonthly(), "Grok Build widgets fall back to the monthly window");
        check(snapshot.additionalLimits.size() == 3,
                "Grok Build legacy plan: two model pools and on-demand");
        check("Grok Build models".equals(snapshot.additionalLimits.get(0).name)
                        && snapshot.additionalLimits.get(0).primary.usedPercent == 10,
                "Grok Build models pool percent");
        check("Other models".equals(snapshot.additionalLimits.get(1).name)
                        && snapshot.additionalLimits.get(1).primary.usedPercent == 15,
                "Other models pool percent");
        UsageLimit onDemand = snapshot.additionalLimits.get(2);
        check("On-demand ($3 of $10)".equals(onDemand.name)
                        && onDemand.primary.usedPercent == 30 && !onDemand.limitReached,
                "Grok Build individual on-demand cap wins over the team pool, in dollars");
        check(!snapshot.limitReached && snapshot.allowed, "Grok Build snapshot not limited");
        check(UsageSnapshot.fromJson(snapshot.toJson()).monthly.usedPercent == 25,
                "Grok Build snapshot survives the cache round-trip");

        UsageSnapshot computed = GrokBuildUsageParser.parse(
                "{\"billingCycleStart\":1791676800000,\"billingCycleEnd\":\"1794355200000\","
                        + "\"planUsage\":{\"includedSpend\":2000,\"limit\":2000},"
                        + "\"spendLimitUsage\":{\"pooledLimit\":\"5000\",\"pooledUsed\":\"5000\"}}",
                "", 1L);
        check(computed.monthly.usedPercent == 100 && computed.monthly.resetAtEpochSeconds
                        == 1_794_355_200L,
                "Grok Build percent from includedSpend/limit with epoch-ms strings");
        check(computed.additionalLimits.size() == 1
                        && "Team on-demand ($50 of $50)".equals(computed.additionalLimits.get(0).name)
                        && computed.additionalLimits.get(0).limitReached,
                "Grok Build team pool on-demand fallback");
        check(computed.limitReached, "Grok Build plan and on-demand both spent -> limited");
        UsageSnapshot light = GrokBuildUsageParser.parse(
                "{\"planUsage\":{\"totalPercentUsed\":0.36}}", "", 1L);
        check(light.monthly.usedPercent == 1
                        && light.monthly.windowSeconds == GrokBuildUsageParser.DEFAULT_CYCLE_SECONDS,
                "Grok Build fractional usage shows at least 1% and defaults to a 30-day cycle");
        check(light.additionalLimits.isEmpty(), "Grok Build plans without pools show no pool cards");
        UsageSnapshot oneSided = GrokBuildUsageParser.parse(
                "{\"planUsage\":{\"limit\":2000,\"autoPercentUsed\":40}}", "", 1L);
        check(oneSided.monthly.usedPercent == 0 && oneSided.additionalLimits.size() == 2
                        && oneSided.additionalLimits.get(1).primary.usedPercent == 0,
                "Grok Build omitted zero pool and zero spend still show as 0%");
        // Current plans: one included pool that refreshes weekly, no pool split.
        UsageSnapshot weeklyPlan = GrokBuildUsageParser.parse(
                "{\"billingCycleStart\":\"1791676800000\",\"billingCycleEnd\":\"1792281600000\","
                        + "\"planUsage\":{\"totalPercentUsed\":100,\"autoPercentUsed\":100},"
                        + "\"spendLimitUsage\":{\"individualLimit\":2000,\"individualUsed\":500}}",
                "Premium", 1L);
        check(weeklyPlan.weekly != null && weeklyPlan.monthly == null
                        && weeklyPlan.weekly.usedPercent == 100
                        && weeklyPlan.weekly.windowSeconds == 7L * 24L * 3600L,
                "Grok Build weekly cycle is the weekly window");
        check(weeklyPlan.additionalLimits.size() == 1
                        && "Additional usage ($5 of $20)".equals(
                                weeklyPlan.additionalLimits.get(0).name),
                "Grok Build current plan shows no model pools and calls extra spend additional usage");
        UsageSnapshot empty = GrokBuildUsageParser.parse("{\"enabled\":false}", "", 1L);
        check(empty.monthly == null && empty.additionalLimits.isEmpty(),
                "Grok Build response without usage yields no windows");
        check("$12.50".equals(GrokBuildUsageParser.dollars(1250)), "Grok Build cents to dollars");

        check("Pro+".equals(GrokBuildUsageParser.planLabel("{\"membershipType\":\"pro_plus\"}")),
                "Grok Build Pro+ plan");
        check("Ultra".equals(GrokBuildUsageParser.planLabel("{\"membershipType\":\"ultra\"}")),
                "Grok Build Ultra plan");
        check("Hobby".equals(GrokBuildUsageParser.planLabel("{\"membershipType\":\"free\"}")),
                "Grok Build free plan is Hobby");
        check("Teams".equals(GrokBuildUsageParser.planLabel("{\"membership_type\":\"team\"}")),
                "Grok Build team plan");
        check("".equals(GrokBuildUsageParser.planLabel("nope")), "bad Grok Build profile -> no badge");
        check("me@example.com".equals(GrokBuildUsageParser.email("{\"email\":\"me@example.com\"}")),
                "Grok Build profile email");
        System.out.println("Grok Build usage: billing cycle, model pools, on-demand, plans verified.");
    }

    private static void testGrokBuildAuth() throws Exception {
        GrokBuildApi.LoginRequest login = GrokBuildApi.newLoginRequest();
        check(login.verifier.length() == 43, "Grok Build verifier is 32 bytes base64url");
        check(login.challenge.equals(GrokBuildApi.challengeFor(login.verifier)),
                "Grok Build challenge is SHA-256 of the verifier");
        // RFC 7636 appendix B test vector.
        check("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM".equals(
                        GrokBuildApi.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")),
                "Grok Build S256 challenge matches RFC 7636");
        check(login.loginUrl().equals("https://cursor.com/loginDeepControl?challenge="
                        + login.challenge + "&uuid=" + login.uuid + "&mode=login"),
                "Grok Build login URL");
        check(login.pollUrl().equals("https://api2.cursor.sh/auth/poll?uuid=" + login.uuid
                + "&verifier=" + login.verifier), "Grok Build poll URL");
        String payload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"auth0|user_01ABC\",\"exp\":1800000000,\"email\":\"a@b.co\"}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String jwt = "eyJhbGciOiJIUzI1NiJ9." + payload + ".sig";
        check(GrokBuildApi.expiresAtMillis(jwt) == 1_800_000_000_000L, "Grok Build JWT exp");
        check("a@b.co".equals(GrokBuildApi.email(jwt)), "Grok Build JWT email");
        check(GrokBuildApi.expiresAtMillis("not-a-jwt") == 0L, "bad Grok Build JWT -> no expiry");
        GrokBuildApi.Tokens polled = GrokBuildApi.parseTokens(
                "{\"authId\":\"auth0|user_01ABC\",\"accessToken\":\"a\",\"refreshToken\":\"r\"}");
        check("a".equals(polled.accessToken) && "r".equals(polled.refreshToken)
                && "auth0|user_01ABC".equals(polled.authId), "Grok Build poll tokens");
        GrokBuildApi.Tokens refreshed = GrokBuildApi.parseTokens("{\"access_token\":\"new\"}");
        check("new".equals(refreshed.accessToken) && "new".equals(refreshed.refreshToken),
                "Grok Build refresh reuses the access token as refresh token, like the editor");
        check(GrokBuildApi.parseTokens("{\"shouldLogout\":true}").shouldLogout,
                "Grok Build shouldLogout is read");
        check(GrokBuildApi.refreshBody("r").contains("\"client_id\":\"" + GrokBuildApi.CLIENT_ID + "\""),
                "Grok Build refresh body carries the client id");
        check(GrokBuildApi.isUnauthenticated(401, ""), "Grok Build 401 is unauthenticated");
        check(GrokBuildApi.isUnauthenticated(200, "{\"error\":\"not_authenticated\"}"),
                "Grok Build 200 with auth error body is unauthenticated");
        check(!GrokBuildApi.isUnauthenticated(200, "{\"planUsage\":{}}"), "Grok Build usage is not an auth error");
        check(GrokBuildApi.isBotCheckpoint(403, "<html>Vercel Security Checkpoint</html>")
                        && !GrokBuildApi.isUnauthenticated(403, "<html>Vercel Security Checkpoint</html>"),
                "Grok Build bot checkpoint is not a sign-in failure");
        long minute = 60_000L;
        check(!GrokBuildApi.isRefreshDue(100 * minute, 90 * minute,
                GrokBuildApi.BACKGROUND_INTERVAL_MILLIS), "Grok Build background refresh waits");
        check(GrokBuildApi.isRefreshDue(100 * minute, 80 * minute,
                GrokBuildApi.BACKGROUND_INTERVAL_MILLIS), "Grok Build background refresh runs");
        System.out.println("Grok Build auth: PKCE poll login, JWT expiry, refresh verified.");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError("Failed: " + name);
    }
}
