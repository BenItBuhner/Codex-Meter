package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class PlanPricing {
    private static final double FIVE_HOUR_SHARE_OF_WEEKLY = 1d / 6d;
    public static final String CODEX = "codex";
    public static final String CLAUDE_CODE = "claude_code";
    public static final String GROK_BUILD = "cursor";

    public static final double UNKNOWN = Double.NaN;

    static final String BENCHLEADER = "BenchLeader";
    static final String BENCHLEADER_URL = "https://www.benchleader.com/coding-plans";
    static final String HOLTER = "Adam Holter";
    static final String HOLTER_URL = "https://x.com/AdamHoltererer/status/2115827734223974762";
    static final String OPENAI_PRICING_URL = "https://learn.chatgpt.com/docs/pricing";

    static final String GROK_BUILD_BASIS = "Grok Build's own figure for the usage your plan includes "
            + "at API prices; not a billing statement.";

    public static final class Estimate {
        public final String model;
        public final double monthlyValueUsd;
        public final String source;
        public final String sourceUrl;
        public final String dataDate;

        Estimate(String model, double monthlyValueUsd, String source, String sourceUrl,
                String dataDate) {
            this.model = model;
            this.monthlyValueUsd = monthlyValueUsd;
            this.source = source;
            this.sourceUrl = sourceUrl;
            this.dataDate = dataDate;
        }
    }

    private static Estimate benchLeader(String model, double value, String date) {
        return new Estimate(model, value, BENCHLEADER, BENCHLEADER_URL, date);
    }

    private static Estimate holter(String model, double perDollar, double price) {
        return new Estimate(model, perDollar * price, HOLTER, HOLTER_URL, "2026-10-29");
    }

    public final String planKey;
    public final String planLabel;
    public final double monthlyPriceUsd;
    public final double monthlyValueUsd;
    public final String basis;
    public final boolean reported;
    public final List<Estimate> byModel;

    private PlanPricing(String planKey, String planLabel, double monthlyPriceUsd,
            double monthlyValueUsd, String basis, boolean reported, List<Estimate> byModel) {
        this.planKey = planKey;
        this.planLabel = planLabel;
        this.monthlyPriceUsd = monthlyPriceUsd;
        this.monthlyValueUsd = monthlyValueUsd;
        this.basis = basis;
        this.reported = reported;
        this.byModel = Collections.unmodifiableList(byModel);
    }

    private static PlanPricing estimated(String key, String label, double price,
            Estimate... estimates) {
        Estimate head = estimates[0];
        String basis = "Estimate: " + head.model + " at full use, from " + head.source
                + " (data " + displayDate(head.dataDate) + "). Model rows assume all usage on one "
                + "model. Not a billing statement.";
        return new PlanPricing(key, label, price, head.monthlyValueUsd, basis, false,
                Arrays.asList(estimates));
    }

    private static PlanPricing unknown(String key, String label, double price, String why) {
        return new PlanPricing(key, label, price, UNKNOWN, why + " Not a billing statement.",
                false, new ArrayList<>());
    }

    public boolean hasValue() {
        return !Double.isNaN(monthlyValueUsd) && monthlyValueUsd > 0d;
    }

    public static PlanPricing forProvider(String providerId, UsageSnapshot snapshot) {
        if (providerId == null || snapshot == null) return null;
        switch (providerId) {
            case CODEX:
                return forPlan(snapshot.planType);
            case CLAUDE_CODE:
                return forClaudePlan(snapshot.planType);
            case GROK_BUILD:
                return forGrokBuild(snapshot);
            default:
                return null;
        }
    }

    public static PlanPricing forPlan(String planType) {
        if (planType == null) return null;
        String normalized = planType.trim().toLowerCase(Locale.US)
                .replace("_", "").replace("-", "").replace(" ", "");
        switch (normalized) {
            case "plus":
                return estimated("plus", "Plus", 20d,
                        benchLeader("GPT-6.1 Sol", 299d, "2026-11-09"),
                        holter("GPT-6 Astra", 32d, 20d),
                        holter("GPT-6 Luna", 19d, 20d),
                        holter("GPT-6.1 Terra", 18d, 20d),
                        benchLeader("GPT-6 Sol", 323d, "2026-09-24"));
            case "prolite":
            case "pro5x":
            case "pro100":
                return unknown("pro100", "Pro 100", 100d,
                        "No published estimate for Pro 100 yet (checked Nov 14, 2026).");
            case "pro":
            case "pro20x":
            case "pro200":
                return estimated("pro200", "Pro 200", 200d,
                        benchLeader("GPT-6 Astra", 5604d, "2026-09-21"));
            case "pro500":
                return unknown("pro500", "Pro 500", 500d,
                        "No published estimate for Pro 500 yet (checked Nov 14, 2026).");
            default:
                return null;
        }
    }

    public static PlanPricing forClaudePlan(String planLabel) {
        if (planLabel == null) return null;
        String normalized = planLabel.trim().toLowerCase(Locale.US)
                .replace("claude", "").replace(" ", "").replace("_", "").replace("-", "");
        switch (normalized) {
            case "pro":
                return estimated("claude_pro", "Claude Pro", 20d,
                        benchLeader("Opus 5.5", 1200d, "2026-11-07"),
                        benchLeader("Sonnet 5.5", 1203d, "2026-09-27"),
                        benchLeader("Haiku 5.5", 877d, "2026-09-27"));
            case "max":
            case "max5x":
                return estimated("claude_max", "Claude Max", 100d,
                        benchLeader("Opus 5.5", 7224d, "2026-10-03"),
                        benchLeader("Sonnet 5.5", 7224d, "2026-10-03"),
                        benchLeader("Haiku 5.5", 5263d, "2026-10-03"));
            case "ultra":
            case "max20x":
                return estimated("claude_ultra", "Claude Ultra", 200d,
                        holter("Opus 5.5", 66d, 200d),
                        holter("Sonnet 5.5", 66d, 200d),
                        holter("Haiku 5.5", 47d, 200d),
                        holter("Fable 5.1", 6.4d, 200d));
            default:
                return null;
        }
    }

    public static PlanPricing forGrokBuild(UsageSnapshot snapshot) {
        if (snapshot == null || !snapshot.hasIncludedValue()) return null;
        boolean weekly = snapshot.weekly != null && snapshot.monthly == null;
        double monthlyValue = weekly ? snapshot.includedValueUsd * 4d : snapshot.includedValueUsd;
        String label = snapshot.planType == null ? "" : snapshot.planType.trim();
        return new PlanPricing("cursor_" + label.toLowerCase(Locale.US).replace(" ", "_"),
                label.isEmpty() ? "Grok Build" : "Grok Build " + label, grokBuildMonthlyPrice(label),
                monthlyValue, GROK_BUILD_BASIS, true, new ArrayList<>());
    }

    static double grokBuildMonthlyPrice(String planLabel) {
        switch (planLabel == null ? "" : planLabel.trim().toLowerCase(Locale.US)) {
            case "plus": return 8d;
            case "pro": return 20d;
            case "premium": return 30d;
            case "pro+": return 60d;
            case "super": return 100d;
            case "ultra": return 200d;
            default: return 0d;
        }
    }

    static String displayDate(String iso) {
        String[] months = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct",
                "Nov", "Dec"};
        try {
            String[] parts = iso.split("-");
            return months[Integer.parseInt(parts[1]) - 1] + " " + Integer.parseInt(parts[2])
                    + ", " + parts[0];
        } catch (RuntimeException e) {
            return iso;
        }
    }

    public double weeklyValueUsd() {
        return monthlyValueUsd / 4d;
    }

    public double fiveHourValueUsd() {
        return weeklyValueUsd() * FIVE_HOUR_SHARE_OF_WEEKLY;
    }

    public double windowValueUsd(String historyKind) {
        if (UsageHistory.MONTHLY.equals(historyKind)) return monthlyValueUsd;
        return UsageHistory.WEEKLY.equals(historyKind) ? weeklyValueUsd() : fiveHourValueUsd();
    }

    public double estimatedValueUsd(String historyKind, double usedPercent) {
        double clamped = Math.max(0d, Math.min(100d, usedPercent));
        return windowValueUsd(historyKind) * clamped / 100d;
    }

    public double valueMultiplier() {
        if (monthlyPriceUsd <= 0d) return 0d;
        return monthlyValueUsd / monthlyPriceUsd;
    }

    public String title() {
        return monthlyPriceUsd > 0d ? planLabel + " · " + formatUsd(monthlyPriceUsd) + "/month"
                : planLabel;
    }

    public List<String[]> summaryRows(UsageSnapshot snapshot) {
        List<String[]> rows = new ArrayList<>();
        if (!hasValue()) {
            rows.add(new String[] {"Est. included usage", "Unknown"});
            return rows;
        }
        boolean weeklyCycle = snapshot != null && snapshot.weekly != null
                && snapshot.monthly == null;
        if (reported && weeklyCycle) {
            rows.add(new String[] {"Included usage", formatUsd(weeklyValueUsd()) + "/week"});
        } else {
            rows.add(new String[] {reported ? "Included usage" : "Est. included usage",
                    (reported ? "" : "≈ ") + formatUsd(monthlyValueUsd) + "/month"});
            if (snapshot != null && snapshot.weekly != null) {
                rows.add(new String[] {"Weekly allowance", "≈ " + formatUsd(weeklyValueUsd())});
            }
        }
        if (snapshot != null && snapshot.fiveHour != null) {
            rows.add(new String[] {"5-hour allowance", "≈ " + formatUsd(fiveHourValueUsd())});
        }
        if (monthlyPriceUsd > 0d) {
            rows.add(new String[] {"Vs. subscription price",
                    "≈ " + Math.round(valueMultiplier()) + "x the monthly cost"});
        }
        UsageWindow longWindow = snapshot == null ? null : snapshot.longWindow();
        if (longWindow != null) {
            String kind = snapshot.longWindowIsMonthly() ? UsageHistory.MONTHLY : UsageHistory.WEEKLY;
            String period = snapshot.longWindowIsMonthly() ? "month" : "week";
            rows.add(new String[] {"Value used this " + period, "≈ " + formatUsd(
                    estimatedValueUsd(kind, longWindow.usedPercent))});
            rows.add(new String[] {(snapshot.longWindowIsMonthly() ? "Monthly" : "Weekly")
                    + " value remaining", "≈ " + formatUsd(
                    estimatedValueUsd(kind, longWindow.remainingPercent()))});
        }
        if (byModel.size() > 1) {
            for (Estimate estimate : byModel) {
                rows.add(new String[] {"All on " + estimate.model,
                        "≈ " + formatUsd(estimate.monthlyValueUsd) + "/month"});
            }
        }
        return rows;
    }

    public static String formatUsd(double value) {
        double amount = Math.max(0d, value);
        if (amount >= 10d) {
            return String.format(Locale.US, "$%,d", Math.round(amount));
        }
        return String.format(Locale.US, "$%.2f", amount);
    }
}
