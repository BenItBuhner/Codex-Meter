import Foundation
#if canImport(Darwin)
import Darwin
#endif

@MainActor
public enum PerfBudgetProbe {
    public static let argument = "-perf-budget"
    public static let marker = "codexmeter.first_frame_ms="
    public static let fileName = "codexmeter-first-frame.txt"
    public static let phasesMarker = "codexmeter.phases="
    private static var reported = false
    private static var phasesClosed = false
    private static var phases: [String] = []
    private static let enabled = ProcessInfo.processInfo.arguments.contains(argument)

    public static var isEnabled: Bool { enabled }

    public static func mark(_ phase: String) {
        guard enabled, !phasesClosed else { return }
        phases.append("\(phase):\(millisecondsSinceProcessStart() ?? -1)")
    }

    static func phasesLine() -> String {
        phasesMarker + phases.joined(separator: " ")
    }

    public static func firstScreenAppeared() {
        guard isEnabled, !reported else { return }
        reported = true
        mark("appeared")
        DispatchQueue.main.async {
            phasesClosed = true
            let line = "\(marker)\(millisecondsSinceProcessStart() ?? -1)"
            let phases = phasesLine()
            NSLog("%@", phases)
            NSLog("%@", line)
            let file = FileManager.default.temporaryDirectory.appendingPathComponent(fileName)
            try? Data((phases + "\n" + line + "\n").utf8).write(to: file, options: .atomic)
        }
    }

    public nonisolated static func millisecondsSinceProcessStart(now: Date = Date()) -> Int? {
        var info = kinfo_proc()
        var size = MemoryLayout<kinfo_proc>.stride
        var mib: [Int32] = [CTL_KERN, KERN_PROC, KERN_PROC_PID, getpid()]
        guard sysctl(&mib, u_int(mib.count), &info, &size, nil, 0) == 0, size > 0 else { return nil }
        let start = info.kp_proc.p_un.__p_starttime
        let startMilliseconds = Double(start.tv_sec) * 1_000 + Double(start.tv_usec) / 1_000
        return Int((now.timeIntervalSince1970 * 1_000 - startMilliseconds).rounded())
    }
}
