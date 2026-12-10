import Foundation
import XCTest
@testable import CodexMeterCore

final class GrokBuildUsageParserTests: XCTestCase {
    private let fetchedAt = Date(timeIntervalSince1970: 1_000)

    private let fullBody = """
    {"billingCycleStart":"1791676800000","billingCycleEnd":"2026-11-11T00:00:00Z",
     "planUsage":{"totalSpend":500,"includedSpend":400,"bonusSpend":100,"remaining":1500,
       "limit":2000,"totalPercentUsed":25,"autoPercentUsed":10,"apiPercentUsed":15},
     "spendLimitUsage":{"totalSpend":300,"individualLimit":1000,"individualUsed":300,
       "individualRemaining":700,"pooledLimit":"20000","pooledUsed":5000,"limitType":"team"},
     "enabled":true,"serverTimeOffsetMs":123}
    """

    func testMapsPlanPoolsAndOnDemand() throws {
        let snapshot = try GrokBuildUsageParser.parse(fullBody, planLabel: "Pro", fetchedAt: fetchedAt)
        let end = try XCTUnwrap(ClaudeUsageParser.parseResetDate("2026-11-11T00:00:00Z"))

        let plan = try XCTUnwrap(snapshot.monthly)
        XCTAssertEqual(plan.usedPercent, 25)
        XCTAssertEqual(plan.resetAt, end)
        XCTAssertEqual(plan.windowSeconds, Int64(end.timeIntervalSince1970) - 1_791_676_800)
        XCTAssertNil(snapshot.fiveHour)
        XCTAssertNil(snapshot.weekly)
        XCTAssertEqual(snapshot.planType, "Pro")

        XCTAssertEqual(snapshot.additionalLimits.map(\.id),
                       ["cursor_auto", "cursor_api", "cursor_on_demand"])
        XCTAssertEqual(snapshot.additionalLimits[0].name, "Grok Build models")
        XCTAssertEqual(snapshot.additionalLimits[0].primary?.usedPercent, 10)
        XCTAssertEqual(snapshot.additionalLimits[1].name, "Other models")
        XCTAssertEqual(snapshot.additionalLimits[1].primary?.usedPercent, 15)
        let onDemand = snapshot.additionalLimits[2]
        XCTAssertEqual(onDemand.name, "On-demand ($3 of $10)")
        XCTAssertEqual(onDemand.primary?.usedPercent, 30)
        XCTAssertFalse(onDemand.limitReached)
        XCTAssertFalse(snapshot.limitReached)
        XCTAssertTrue(snapshot.allowed)
    }

    func testWeeklyPlanUsesWeeklyWindowWithoutPools() throws {
        let snapshot = try GrokBuildUsageParser.parse(
            """
            {"billingCycleStart":"1791676800000","billingCycleEnd":"1792281600000",
             "planUsage":{"totalPercentUsed":42,"autoPercentUsed":30,"apiPercentUsed":12},
             "spendLimitUsage":{"individualLimit":2000,"individualUsed":420}}
            """,
            planLabel: "Pro",
            fetchedAt: fetchedAt
        )
        let plan = try XCTUnwrap(snapshot.weekly)
        XCTAssertEqual(plan.usedPercent, 42)
        XCTAssertEqual(plan.windowSeconds, 7 * 24 * 60 * 60)
        XCTAssertEqual(plan.resetAt, Date(timeIntervalSince1970: 1_792_281_600))
        XCTAssertNil(snapshot.monthly)
        XCTAssertNil(snapshot.fiveHour)
        XCTAssertEqual(snapshot.additionalLimits.map(\.id), ["cursor_on_demand"])
        XCTAssertEqual(snapshot.additionalLimits[0].name, "Additional usage ($4.20 of $20)")
        XCTAssertEqual(snapshot.additionalLimits[0].primary?.usedPercent, 21)

        let team = try GrokBuildUsageParser.parse(
            """
            {"billingCycleStart":1791676800000,"billingCycleEnd":1792281600000,
             "planUsage":{"totalPercentUsed":5},
             "spendLimitUsage":{"pooledLimit":"5000","pooledUsed":100}}
            """,
            fetchedAt: fetchedAt
        )
        XCTAssertNotNil(team.weekly)
        XCTAssertEqual(team.additionalLimits.map(\.name), ["Team additional usage ($1 of $50)"])

        XCTAssertTrue(GrokBuildUsageParser.isWeeklyCycle(7 * 24 * 60 * 60))
        XCTAssertTrue(GrokBuildUsageParser.isWeeklyCycle(10 * 24 * 60 * 60))
        XCTAssertFalse(GrokBuildUsageParser.isWeeklyCycle(10 * 24 * 60 * 60 + 1))
        XCTAssertFalse(GrokBuildUsageParser.isWeeklyCycle(GrokBuildUsageParser.defaultCycleSeconds))
        XCTAssertFalse(GrokBuildUsageParser.isWeeklyCycle(0))
    }

    func testComputesPercentAndFallsBackToTeamPool() throws {
        let snapshot = try GrokBuildUsageParser.parse(
            """
            {"billingCycleStart":1791676800000,"billingCycleEnd":"1794355200000",
             "planUsage":{"includedSpend":2000,"limit":2000},
             "spendLimitUsage":{"pooledLimit":"5000","pooledUsed":"5000"}}
            """,
            fetchedAt: fetchedAt
        )
        XCTAssertEqual(snapshot.monthly?.usedPercent, 100)
        XCTAssertEqual(snapshot.monthly?.resetAt, Date(timeIntervalSince1970: 1_794_355_200))
        XCTAssertEqual(snapshot.additionalLimits.count, 1)
        XCTAssertEqual(snapshot.additionalLimits[0].name, "Team on-demand ($50 of $50)")
        XCTAssertTrue(snapshot.additionalLimits[0].limitReached)
        XCTAssertTrue(snapshot.limitReached)
    }

    func testLightUsageAndMissingCycle() throws {
        let light = try GrokBuildUsageParser.parse(#"{"planUsage":{"totalPercentUsed":0.36}}"#)
        XCTAssertEqual(light.monthly?.usedPercent, 1)
        XCTAssertEqual(light.monthly?.windowSeconds, GrokBuildUsageParser.defaultCycleSeconds)
        XCTAssertNil(light.monthly?.resetAt)

        XCTAssertTrue(light.additionalLimits.isEmpty)

        let oneSided = try GrokBuildUsageParser.parse(#"{"planUsage":{"limit":2000,"autoPercentUsed":40}}"#)
        XCTAssertEqual(oneSided.monthly?.usedPercent, 0)
        XCTAssertEqual(oneSided.additionalLimits.map(\.id), ["cursor_auto", "cursor_api"])
        XCTAssertEqual(oneSided.additionalLimits[1].primary?.usedPercent, 0)

        let empty = try GrokBuildUsageParser.parse(#"{"enabled":false}"#)
        XCTAssertNil(empty.monthly)
        XCTAssertTrue(empty.additionalLimits.isEmpty)
        XCTAssertEqual(GrokBuildUsageParser.dollars(1_250), "$12.50")
    }

    func testPlanLabelsAndEmail() {
        XCTAssertEqual(GrokBuildUsageParser.planLabel(profile: #"{"membershipType":"pro_plus"}"#), "Pro+")
        XCTAssertEqual(GrokBuildUsageParser.planLabel(profile: #"{"membershipType":"ultra"}"#), "Ultra")
        XCTAssertEqual(GrokBuildUsageParser.planLabel(profile: #"{"membershipType":"free"}"#), "Hobby")
        XCTAssertEqual(GrokBuildUsageParser.planLabel(profile: #"{"membership_type":"team"}"#), "Teams")
        XCTAssertEqual(GrokBuildUsageParser.planLabel(profile: "nope"), "")
        XCTAssertEqual(GrokBuildUsageParser.email(profile: Data(#"{"email":"me@example.com"}"#.utf8)),
                       "me@example.com")
    }

    func testLoginRequestAndTokens() throws {
        let login = GrokBuildLoginRequest.make()
        XCTAssertEqual(login.verifier.count, 43)
        XCTAssertEqual(login.challenge, GrokBuildLoginRequest.challenge(for: login.verifier))
        XCTAssertEqual(
            GrokBuildLoginRequest.challenge(for: "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        )
        XCTAssertEqual(
            login.loginURL.absoluteString,
            "https://cursor.com/loginDeepControl?challenge=\(login.challenge)&uuid=\(login.uuid)&mode=login"
        )
        XCTAssertEqual(
            login.pollURL.absoluteString,
            "https://api2.cursor.sh/auth/poll?uuid=\(login.uuid)&verifier=\(login.verifier)"
        )

        let polled = GrokBuildTokenResponse.parse(
            #"{"authId":"auth0|user_01ABC","accessToken":"a","refreshToken":"r"}"#
        )
        XCTAssertEqual(polled.accessToken, "a")
        XCTAssertEqual(polled.refreshToken, "r")
        XCTAssertEqual(polled.authID, "auth0|user_01ABC")
        let refreshed = GrokBuildTokenResponse.parse(#"{"access_token":"new"}"#)
        XCTAssertEqual(refreshed.refreshToken, "new")
        XCTAssertTrue(GrokBuildTokenResponse.parse(#"{"shouldLogout":true}"#).shouldLogout)
        XCTAssertEqual(GrokBuildAPI.refreshBody(refreshToken: "r")["client_id"], GrokBuildAPI.clientID)
    }

    func testJWTClaimsAndAuthErrors() {
        let payload = Data(#"{"sub":"auth0|user_01ABC","exp":1800000000,"email":"a@b.co"}"#.utf8)
            .base64EncodedString()
            .replacingOccurrences(of: "=", with: "")
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
        let jwt = "eyJhbGciOiJIUzI1NiJ9.\(payload).sig"
        XCTAssertEqual(GrokBuildAPI.expiry(of: jwt), Date(timeIntervalSince1970: 1_800_000_000))
        XCTAssertEqual(GrokBuildAPI.email(in: jwt), "a@b.co")
        XCTAssertNil(GrokBuildAPI.expiry(of: "not-a-jwt"))

        XCTAssertTrue(GrokBuildAPI.isUnauthenticated(statusCode: 401, body: Data()))
        XCTAssertTrue(GrokBuildAPI.isUnauthenticated(
            statusCode: 200, body: Data(#"{"error":"not_authenticated"}"#.utf8)))
        XCTAssertFalse(GrokBuildAPI.isUnauthenticated(
            statusCode: 200, body: Data(#"{"planUsage":{}}"#.utf8)))
        let checkpoint = Data("<html>Vercel Security Checkpoint</html>".utf8)
        XCTAssertTrue(GrokBuildAPI.isBotCheckpoint(statusCode: 403, body: checkpoint))
        XCTAssertFalse(GrokBuildAPI.isUnauthenticated(statusCode: 403, body: checkpoint))
    }

    func testProviderEntry() {
        XCTAssertEqual(UsageProvider.resolve("cursor"), .grokBuild)
        XCTAssertEqual(UsageProvider.grokBuild.signInLabel, "Sign in with Grok Build")
        XCTAssertEqual(Array(UsageProvider.allCases.prefix(3)), [.codex, .claudeCode, .grokBuild])
    }

    func testEnabledProviderTabs() {
        XCTAssertEqual(UsageProvider.enabled(from: nil), [.codex])
        XCTAssertEqual(UsageProvider.enabled(from: ["", "bogus"]), [.codex])
        XCTAssertEqual(UsageProvider.enabled(from: nil, signedIn: [.grokBuild]), [.codex, .grokBuild])
        XCTAssertEqual(UsageProvider.migrationDefault(signedIn: [.codex]), [.codex])
        XCTAssertEqual(
            UsageProvider.migrationDefault(signedIn: [.grokBuild, .claudeCode]),
            [.codex, .claudeCode, .grokBuild]
        )
        XCTAssertEqual(UsageProvider.enabled(from: ["cursor", " CODEX "]), [.codex, .grokBuild])
        XCTAssertEqual(
            UsageProvider.enabled(from: ["cursor"], signedIn: [.claudeCode]),
            [.grokBuild],
            "a saved choice wins over sign-in state"
        )
        XCTAssertEqual(UsageProvider.chosen([.grokBuild, .codex]), [.codex, .grokBuild])
        XCTAssertEqual(UsageProvider.chosen([]), [])

        let two = UsageProvider.enabled([.codex, .claudeCode, .grokBuild], setting: .claudeCode, on: false)
        XCTAssertEqual(two, [.codex, .grokBuild])
        let one = UsageProvider.enabled(
            UsageProvider.enabled(two, setting: .codex, on: false),
            setting: .grokBuild,
            on: false
        )
        XCTAssertEqual(one, [.grokBuild], "the last provider stays on")
        XCTAssertEqual(UsageProvider.enabled(one, setting: .claudeCode, on: true), [.claudeCode, .grokBuild])

        XCTAssertEqual(UsageProvider.visibleSelection(.claudeCode, enabled: two), .codex)
        XCTAssertEqual(UsageProvider.visibleSelection(.grokBuild, enabled: two), .grokBuild)

        XCTAssertTrue(UsageProvider.runsInBackground(.codex, enabled: two))
        XCTAssertFalse(UsageProvider.runsInBackground(.claudeCode, enabled: two), "a disabled provider never polls or notifies")
        XCTAssertEqual(UsageProvider.backgroundProviders([.claudeCode, .grokBuild, .grok], enabled: two), [.grokBuild])

        XCTAssertEqual(UsageProvider.order(from: nil), UsageProvider.allCases)
        let custom = UsageProvider.order(from: ["cursor", "bogus", "CURSOR", " codex "])
        XCTAssertEqual(Array(custom.prefix(4)), [.grokBuild, .codex, .claudeCode, .copilot])
        XCTAssertEqual(custom.count, UsageProvider.allCases.count)
        XCTAssertEqual(UsageProvider.inOrder(two, order: custom), [.grokBuild, .codex])
    }

    func testOnboardingSteps() {
        XCTAssertEqual(OnboardingFlow.steps(for: []), [.welcome, .providers, .done])
        let steps = OnboardingFlow.steps(for: [.claudeCode, .grokBuild])
        XCTAssertEqual(
            steps,
            [.welcome, .providers, .connect(.claudeCode), .connect(.grokBuild), .done]
        )
        XCTAssertEqual(OnboardingFlow.next(after: .providers, in: steps), .connect(.claudeCode))
        XCTAssertEqual(OnboardingFlow.next(after: .connect(.grokBuild), in: steps), .done)
        XCTAssertEqual(OnboardingFlow.next(after: .done, in: steps), .done)
        XCTAssertEqual(OnboardingFlow.previous(before: .connect(.claudeCode), in: steps), .providers)
        XCTAssertEqual(OnboardingFlow.previous(before: .welcome, in: steps), .welcome)

        XCTAssertTrue(OnboardingFlow.shouldShow(completed: false, hasExistingSetup: false))
        XCTAssertFalse(OnboardingFlow.shouldShow(completed: false, hasExistingSetup: true))
        XCTAssertFalse(OnboardingFlow.shouldShow(completed: true, hasExistingSetup: false))
    }
}
