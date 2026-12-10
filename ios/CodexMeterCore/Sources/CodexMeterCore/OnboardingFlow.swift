import Foundation

public enum OnboardingStep: Equatable, Hashable, Sendable {
    case welcome
    case providers
    case connect(UsageProvider)
    case done
}

public enum OnboardingFlow {
    public static func steps(for chosen: [UsageProvider]) -> [OnboardingStep] {
        [.welcome, .providers] + chosen.map { .connect($0) } + [.done]
    }

    public static func shouldShow(completed: Bool, hasExistingSetup: Bool) -> Bool {
        !completed && !hasExistingSetup
    }

    public static func next(after step: OnboardingStep, in steps: [OnboardingStep]) -> OnboardingStep {
        guard let index = steps.firstIndex(of: step), index + 1 < steps.count else { return step }
        return steps[index + 1]
    }

    public static func previous(before step: OnboardingStep, in steps: [OnboardingStep]) -> OnboardingStep {
        guard let index = steps.firstIndex(of: step), index > 0 else { return .welcome }
        return steps[index - 1]
    }
}
