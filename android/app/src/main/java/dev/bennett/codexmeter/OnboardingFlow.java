package dev.bennett.codexmeter;

public final class OnboardingFlow {
    public static final int STEP_WELCOME = 0;
    public static final int STEP_PROVIDERS = 1;
    public static final int FIRST_SIGN_IN_STEP = 2;

    public static final int LAUNCH_MAIN = 0;
    public static final int LAUNCH_ONBOARDING = 1;
    public static final int LAUNCH_MAIN_AND_COMPLETE = 2;

    private OnboardingFlow() {
    }

    public static int launchAction(boolean completed, boolean signedIn, boolean oauthReturn,
            boolean inProgress) {
        if (completed) return LAUNCH_MAIN;
        if (oauthReturn || inProgress || !signedIn) return LAUNCH_ONBOARDING;
        return LAUNCH_MAIN_AND_COMPLETE;
    }

    public static int stepCount(int chosen) {
        return Math.max(chosen, 0) + 3;
    }

    public static int completeStep(int chosen) {
        return stepCount(chosen) - 1;
    }

    public static int signInIndex(int step, int chosen) {
        int index = step - FIRST_SIGN_IN_STEP;
        return index >= 0 && index < Math.max(chosen, 0) ? index : -1;
    }

    public static int initialStep(int savedStep, int chosen) {
        return normalizeStep(savedStep, chosen);
    }

    public static int normalizeStep(int step, int chosen) {
        if (step < STEP_WELCOME || step > completeStep(chosen)) return STEP_WELCOME;
        if (chosen <= 0 && step > STEP_PROVIDERS) return STEP_PROVIDERS;
        return step;
    }

    public static int nextStep(int step, int chosen) {
        return normalizeStep(Math.min(normalizeStep(step, chosen) + 1, completeStep(chosen)),
                chosen);
    }

    public static int previousStep(int step, int chosen) {
        return Math.max(normalizeStep(step, chosen) - 1, STEP_WELCOME);
    }
}
