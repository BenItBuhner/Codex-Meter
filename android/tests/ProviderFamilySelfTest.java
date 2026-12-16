package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ProviderFamilySelfTest {
    private static final UsageProvider CODEX = UsageProvider.CODEX;
    private static final UsageProvider CLAUDE = UsageProvider.CLAUDE_CODE;
    private static final UsageProvider BUILD = UsageProvider.GROK_BUILD;
    private static final UsageProvider GROK = UsageProvider.GROK;
    private static final UsageProvider GO = UsageProvider.OPENCODE_GO;
    private static final UsageProvider FREE = UsageProvider.OPENCODE_FREE;

    public static void main(String[] args) {
        families();
        names();
        collapsing();
        shownMember();
        enabledMigration();
        orderMigration();
        selection();
        widgets();
        catalog();
        appMappings();
        logo();
        System.out.println("Provider families: Grok and OpenCode collapse, migrate and keep every stored id.");
    }

    private static void families() {
        check(ProviderFamily.family(BUILD).equals(Arrays.asList(BUILD, GROK)), "Grok members");
        check(ProviderFamily.family(GROK).equals(Arrays.asList(BUILD, GROK)), "Grok members from xAI");
        check(ProviderFamily.family(FREE).equals(Arrays.asList(GO, FREE)), "OpenCode members");
        check(ProviderFamily.family(CODEX).equals(Collections.singletonList(CODEX)), "single provider");
        check(ProviderFamily.primary(GROK) == BUILD && ProviderFamily.primary(FREE) == GO
                && ProviderFamily.primary(CLAUDE) == CLAUDE, "primaries");
        check("grok".equals(ProviderFamily.id(BUILD)) && "grok".equals(ProviderFamily.id(GROK))
                && "opencode".equals(ProviderFamily.id(FREE)) && "codex".equals(ProviderFamily.id(CODEX)),
                "family ids");
        check(ProviderFamily.same(BUILD, GROK) && !ProviderFamily.same(GROK, GO)
                && !ProviderFamily.same(null, GO), "same family");
        for (UsageProvider provider : UsageProvider.values()) {
            check(ProviderFamily.family(provider).contains(provider), provider + " is in its own family");
            check(UsageProvider.fromId(provider.id) == provider, provider + " keeps its stored id");
        }
    }

    private static void names() {
        check("Grok".equals(BUILD.displayName) && "Grok".equals(GROK.displayName), "Grok is one name");
        check("OpenCode".equals(GO.displayName) && "OpenCode".equals(FREE.displayName), "OpenCode is one name");
        check("Grok".equals(ProviderFamily.name(BUILD)) && "OpenCode".equals(ProviderFamily.name(FREE)),
                "family names");
        check("Grok Build".equals(BUILD.backendName) && "Grok".equals(GROK.backendName)
                && "OpenCode Go".equals(GO.backendName) && "OpenCode Free".equals(FREE.backendName),
                "backends keep their own names");
        check("cursor".equals(BUILD.id) && "grok".equals(GROK.id) && "opencode_go".equals(GO.id)
                && "opencode_free".equals(FREE.id), "backend ids are unchanged");
        for (UsageProvider provider : UsageProvider.values()) {
            if (!ProviderFamily.isMerged(provider)) {
                check(provider.displayName.equals(provider.backendName), provider + " has one name");
            }
        }
    }

    private static void collapsing() {
        check(ProviderFamily.shown(Arrays.asList(CODEX, BUILD, CLAUDE, GROK, FREE, GO))
                .equals(Arrays.asList(CODEX, BUILD, CLAUDE, FREE)), "each family once, at its first member");
        check(ProviderFamily.shown(Arrays.asList(GROK, CODEX, BUILD), member -> BUILD)
                .equals(Arrays.asList(BUILD, CODEX)), "the shown member takes the first member's place");
        check(ProviderFamily.shown(Arrays.asList(GROK, CODEX), member -> CLAUDE)
                .equals(Arrays.asList(GROK, CODEX)), "a foreign shown member is ignored");
        List<UsageProvider> once = ProviderFamily.shown(Arrays.asList(CODEX, BUILD, GROK, GO, FREE));
        check(ProviderFamily.shown(once).equals(once), "collapsing twice changes nothing");
        check(ProviderFamily.shown(null).isEmpty(), "no list");
        check(ProviderFamily.expanded(Arrays.asList(GROK, CODEX, GO))
                .equals(Arrays.asList(GROK, BUILD, CODEX, GO, FREE)), "expanding keeps siblings together");
        check(ProviderFamily.shown(ProviderFamily.expanded(Arrays.asList(GROK, CODEX, GO)))
                .equals(Arrays.asList(GROK, CODEX, GO)), "expand then collapse round-trips");
        check(ProviderFamily.memberIn(Arrays.asList(CODEX, GROK), BUILD) == GROK
                && ProviderFamily.memberIn(Arrays.asList(CODEX), BUILD) == null
                && ProviderFamily.memberIn(Arrays.asList(BUILD, GROK), GROK) == GROK, "member lookup");
    }

    private static void shownMember() {
        List<UsageProvider> order = UsageProvider.orderFromIds(null);
        List<UsageProvider> grokFirst = UsageProvider.orderFromIds(Arrays.asList("grok", "cursor"));
        check(ProviderFamily.shownMember(GROK, null, Collections.<UsageProvider>emptyList(), order) == BUILD,
                "nobody signed in: Grok Build");
        check(ProviderFamily.shownMember(BUILD, null, Arrays.asList(GROK), order) == GROK,
                "only xAI signed in: Grok");
        check(ProviderFamily.shownMember(GROK, null, Arrays.asList(BUILD), grokFirst) == BUILD,
                "only Grok Build signed in: Grok Build");
        check(ProviderFamily.shownMember(GROK, null, Arrays.asList(BUILD, GROK), order) == BUILD,
                "both signed in: the earlier one in the user's order");
        check(ProviderFamily.shownMember(BUILD, null, Arrays.asList(BUILD, GROK), grokFirst) == GROK,
                "both signed in, Grok dragged first");
        check(ProviderFamily.shownMember(BUILD, "grok", Arrays.asList(BUILD, GROK), order) == GROK,
                "a saved choice wins");
        check(ProviderFamily.shownMember(BUILD, "grok", Arrays.asList(BUILD), order) == BUILD,
                "a saved choice that signed out gives way");
        check(ProviderFamily.shownMember(BUILD, "grok", Collections.<UsageProvider>emptyList(), order) == GROK,
                "a saved choice stays while nobody is signed in");
        check(ProviderFamily.shownMember(BUILD, "codex", Arrays.asList(GROK), order) == GROK,
                "a saved id from another family is ignored");
        check(ProviderFamily.shownMember(FREE, "opencode_free", Arrays.asList(FREE), order) == GO,
                "OpenCode always shows the Go page");
        check(ProviderFamily.shownMember(CODEX, "grok", null, null) == CODEX, "single providers show themselves");
    }

    private static void enabledMigration() {
        List<UsageProvider> order = UsageProvider.orderFromIds(Arrays.asList("claude_code", "grok", "codex",
                "opencode_free", "cursor", "opencode_go"));
        List<UsageProvider> enabled = UsageProvider.inOrder(UsageProvider.enabledFromIds(
                Arrays.asList("codex", "cursor", "grok", "opencode_free", "claude_code"),
                Collections.<UsageProvider>emptyList()), order);
        List<UsageProvider> tabs = ProviderFamily.shown(enabled,
                member -> ProviderFamily.shownMember(member, null, Arrays.asList(BUILD, GROK, FREE), order));
        check(tabs.equals(Arrays.asList(CLAUDE, GROK, CODEX, GO)),
                "both ids saved: one tab each, where the first member was, showing the earlier signed-in one");
        check(ProviderFamily.shown(tabs,
                member -> ProviderFamily.shownMember(member, null, Arrays.asList(BUILD, GROK, FREE), order))
                .equals(tabs), "migrating the migrated list changes nothing");
        check(ProviderFamily.containsFamily(Arrays.asList(FREE), GO)
                && ProviderFamily.containsFamily(Arrays.asList(GROK), BUILD)
                && !ProviderFamily.containsFamily(Arrays.asList(CODEX), BUILD), "enabled if either member was");

        List<UsageProvider> off = ProviderFamily.withEnabled(Arrays.asList(CODEX, BUILD, GROK), GROK, false);
        check(off.equals(Arrays.asList(CODEX)), "turning the tab off turns both members off");
        List<UsageProvider> on = ProviderFamily.withEnabled(Arrays.asList(CODEX, GROK), BUILD, true);
        check(on.equals(Arrays.asList(CODEX, BUILD, GROK)), "turning one on keeps its sibling");
        check(ProviderFamily.withEnabled(Arrays.asList(BUILD, GROK), BUILD, false).isEmpty(),
                "the caller refuses to turn the last tab off");
        check(ProviderFamily.withEnabled(Arrays.asList(CODEX, CLAUDE), CLAUDE, false)
                .equals(Arrays.asList(CODEX)), "single providers toggle as before");
    }

    private static void orderMigration() {
        List<UsageProvider> saved = UsageProvider.orderFromIds(Arrays.asList("grok", "codex", "cursor"));
        List<UsageProvider> rows = ProviderFamily.shown(saved, member -> BUILD);
        check(rows.get(0) == BUILD && rows.get(1) == CODEX && !rows.contains(GROK),
                "the family row sits where its first member was");
        check(rows.indexOf(GO) >= 0 && !rows.contains(FREE), "OpenCode has one row");
        List<UsageProvider> moved = new ArrayList<>(rows);
        moved.add(0, moved.remove(1));
        List<UsageProvider> stored = ProviderFamily.expanded(moved);
        check(stored.size() == UsageProvider.values().length, "saving the order keeps every backend id");
        check(stored.indexOf(GROK) == stored.indexOf(BUILD) + 1, "siblings are stored side by side");
        check(ProviderFamily.shown(UsageProvider.orderFromIds(ids(stored)), member -> BUILD).equals(moved),
                "the reordered list reads back the same");
    }

    private static void selection() {
        check(UsageProvider.visibleSelection(GROK, Arrays.asList(CODEX, BUILD)) == BUILD,
                "a saved tab of the other member opens the family tab");
        check(UsageProvider.visibleSelection(FREE, Arrays.asList(CODEX, GO)) == GO,
                "a saved OpenCode Free tab opens OpenCode");
        check(UsageProvider.visibleSelection(GROK, Arrays.asList(CODEX, CLAUDE)) == CODEX,
                "a hidden family falls back to the first tab");
        check(UsageProvider.visibleSelection(CLAUDE, Arrays.asList(CODEX, CLAUDE)) == CLAUDE, "plain selection");
    }

    private static void widgets() {
        check(WidgetProviders.parse("cursor,grok,codex").equals(Arrays.asList(BUILD, CODEX)),
                "a widget with both Grok members shows Grok once");
        check(WidgetProviders.parse("grok").equals(Arrays.asList(GROK)),
                "a widget on the other member keeps its own backend");
        check(WidgetProviders.parse("opencode_free,codex,opencode_go").equals(Arrays.asList(GO, CODEX)),
                "a widget with both OpenCode members keeps the one with meters");
        check("grok,codex".equals(WidgetProviders.serialize(WidgetProviders.parse("grok,cursor,codex"))),
                "the stored member id survives a save");
        check(WidgetProviders.parse(WidgetProviders.serialize(WidgetProviders.parse("cursor,grok,codex")))
                .equals(WidgetProviders.parse("cursor,grok,codex")), "parsing is idempotent");

        List<UsageProvider> order = ProviderFamily.shown(UsageProvider.orderFromIds(null));
        List<UsageProvider> signedIn = Arrays.asList(CODEX, BUILD, GROK, GO, FREE);
        List<UsageProvider> choices = WidgetProviders.choices(order, signedIn, Arrays.asList(GROK));
        check(choices.contains(GROK) && !choices.contains(BUILD), "the picker has one Grok row: the widget's member");
        check(choices.contains(GO) && !choices.contains(FREE), "the picker has one OpenCode row");
        check(WidgetProviders.choices(UsageProvider.orderFromIds(null), signedIn, null)
                .equals(Arrays.asList(CODEX, BUILD, GO)), "an uncollapsed order still lists families once");
        check(WidgetProviders.pickerOrder(Arrays.asList(GROK), Arrays.asList(CODEX, BUILD, GO))
                .equals(Arrays.asList(GROK, CODEX, GO)), "picker rows list a family once");
        check(WidgetProviders.toggled(Arrays.asList(GROK, CODEX), BUILD, true, order, 4)
                .equals(Arrays.asList(GROK, CODEX)), "turning Grok on twice keeps the stored member");
        check(WidgetProviders.toggled(Arrays.asList(GROK, CODEX), BUILD, false, order, 4)
                .equals(Arrays.asList(CODEX)), "turning Grok off removes whichever member was stored");
        check(WidgetProviders.canTurnOn(Arrays.asList(GROK, CODEX), BUILD, 2), "Grok is already on");
        check("Grok + ChatGPT".equals(WidgetProviders.summary(Arrays.asList(GROK, CODEX)))
                && "Grok".equals(WidgetProviders.summary(Arrays.asList(BUILD))), "widget summary uses the family name");
        check("GROK".equals(WidgetProviders.shortTag(BUILD)) && "GROK".equals(WidgetProviders.shortTag(GROK))
                && "OPENCO".equals(WidgetProviders.shortTag(GO)), "widget tags use the family name");
        check(MonitorProviderPicker.pick(GROK, Arrays.asList(CODEX, BUILD), provider -> provider == GROK) == GROK,
                "the live monitor keeps a stored member that can still be monitored");
    }

    private static void catalog() {
        List<UsageProvider> all = ProviderCatalog.pickerProviders(null, "");
        check(all.contains(BUILD) && !all.contains(GROK), "Add account lists Grok once");
        check(all.contains(GO) && !all.contains(FREE), "Add account lists OpenCode once");
        check(ProviderCatalog.tested(all).contains(BUILD), "Grok is in the tested group");
        check(ProviderCatalog.pickerProviders(Arrays.asList(BUILD), "").contains(BUILD),
                "Grok stays while one of its sign-ins is unused");
        check(!ProviderCatalog.pickerProviders(Arrays.asList(BUILD, GROK), "").contains(BUILD),
                "Grok goes once both sign-ins are connected");
        check(!ProviderCatalog.pickerProviders(Arrays.asList(GO), "").contains(GO),
                "OpenCode goes once Go is connected");
        check(ProviderCatalog.pickerProviders(Arrays.asList(FREE), "").contains(GO),
                "OpenCode Free being on doesn't hide the OpenCode sign-in");
        check(ProviderCatalog.pickerProviders(null, "xai").equals(Arrays.asList(BUILD))
                && ProviderCatalog.pickerProviders(null, "cursor").equals(Arrays.asList(BUILD))
                && ProviderCatalog.pickerProviders(null, "supergrok").equals(Arrays.asList(BUILD)),
                "searching either backend finds Grok");
        check(ProviderCatalog.pickerProviders(null, "daily free").equals(Arrays.asList(GO)),
                "searching the free limit finds OpenCode");
        check(ProviderCatalog.signInKinds(GROK).equals(Arrays.asList(BUILD, GROK)), "Grok asks which sign-in");
        check(ProviderCatalog.signInKinds(GO).isEmpty() && ProviderCatalog.signInKinds(CODEX).isEmpty(),
                "nobody else asks");
        check(ProviderCatalog.connectable(FREE, null).equals(Arrays.asList(GO)), "OpenCode signs in through Go");
        check("Grok Build · Formerly Cursor".equals(ProviderCatalog.kindLabel(BUILD))
                && "Grok · xAI sign-in".equals(ProviderCatalog.kindLabel(GROK)), "sign-in choice labels");
        check("Sign in to Grok".equals(ProviderCatalog.signInLabel(BUILD))
                && "Sign in with OpenCode".equals(ProviderCatalog.signInLabel(GO))
                && "Sign in with ChatGPT".equals(ProviderCatalog.signInLabel(CODEX)),
                "only Grok's button leads to a choice");
        check("your Grok Build or xAI account".equals(ProviderCatalog.signInAccount(GROK))
                && CLAUDE.signInAccount().equals(ProviderCatalog.signInAccount(CLAUDE)),
                "the Grok prompt names both accounts");
        check(("See your OpenCode Go 5-hour, weekly and monthly limits. Sign in with your OpenCode "
                + "account. Your tokens stay encrypted on this device.").equals(ProviderCatalog.signInIntro(GO)),
                "OpenCode's prompt: " + ProviderCatalog.signInIntro(GO));
        check(ProviderCatalog.signInIntro(BUILD).startsWith("See your Grok usage and when it refreshes")
                && ProviderCatalog.signInIntro(BUILD).contains("Sign in with your Grok Build or xAI account."),
                "Grok's prompt: " + ProviderCatalog.signInIntro(BUILD));
        check(ProviderCatalog.signInIntro(UsageProvider.ANTIGRAVITY)
                .startsWith("See your Antigravity Gemini and Claude model limits")
                && ProviderCatalog.signInIntro(UsageProvider.COPILOT).contains(
                        "Sign in with the GitHub account you use in Copilot."),
                "prompts keep names in their case");
        check(ProviderCatalog.get(BUILD).signIn == ProviderCatalog.SignIn.BROWSER
                && ProviderCatalog.get(GROK).signIn == ProviderCatalog.SignIn.DEVICE_CODE,
                "each backend keeps its own sign-in flow");
    }

    private static void appMappings() {
        check(AppSessionRules.resolve(null, null).get("ai.x.grok") == GROK, "the Grok app still maps to xAI");
        java.util.Map<String, String> added = new java.util.LinkedHashMap<>();
        added.put("com.example.cursor", "cursor");
        added.put("com.example.opencode", "opencode_free");
        java.util.Map<String, UsageProvider> mapping = AppSessionRules.resolve(added, null);
        check(mapping.get("com.example.cursor") == BUILD && mapping.get("com.example.opencode") == FREE,
                "apps added to either member keep resolving");
    }

    private static void logo() {
        check(ProviderFamily.LOGO_GROK_BUILD.equals(ProviderFamily.logo(null))
                && ProviderFamily.LOGO_GROK_BUILD.equals(ProviderFamily.logo("nonsense")),
                "the Grok Build logo is the default");
        check(ProviderFamily.logoProvider(GROK, null) == BUILD && ProviderFamily.logoProvider(BUILD, null) == BUILD,
                "both members draw the Grok Build logo by default");
        check(ProviderFamily.logoProvider(BUILD, ProviderFamily.LOGO_GROK) == GROK
                && ProviderFamily.logoProvider(GROK, ProviderFamily.LOGO_GROK) == GROK,
                "both members draw the Grok logo when chosen");
        check(ProviderFamily.logoProvider(FREE, ProviderFamily.LOGO_GROK) == GO
                && ProviderFamily.logoProvider(CODEX, ProviderFamily.LOGO_GROK) == CODEX,
                "the choice only touches Grok");
    }

    private static List<String> ids(List<UsageProvider> providers) {
        List<String> ids = new ArrayList<>();
        for (UsageProvider provider : providers) ids.add(provider.id);
        return ids;
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
