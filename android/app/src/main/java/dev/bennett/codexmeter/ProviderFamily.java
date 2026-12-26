package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

public final class ProviderFamily {
    public static final String GROK = "grok";
    public static final String OPENCODE = "opencode";
    public static final String LOGO_GROK_BUILD = "grok_build";
    public static final String LOGO_GROK = "grok";

    private static final List<UsageProvider> GROK_MEMBERS = Collections.unmodifiableList(
            Arrays.asList(UsageProvider.GROK_BUILD, UsageProvider.GROK));
    private static final List<UsageProvider> OPENCODE_MEMBERS = Collections.unmodifiableList(
            Arrays.asList(UsageProvider.OPENCODE_GO, UsageProvider.OPENCODE_FREE));

    private ProviderFamily() {
    }

    public static List<UsageProvider> family(UsageProvider provider) {
        if (provider == UsageProvider.GROK_BUILD || provider == UsageProvider.GROK) {
            return GROK_MEMBERS;
        }
        if (provider == UsageProvider.OPENCODE_GO || provider == UsageProvider.OPENCODE_FREE) {
            return OPENCODE_MEMBERS;
        }
        return Collections.singletonList(provider);
    }

    public static boolean isMerged(UsageProvider provider) {
        return family(provider).size() > 1;
    }

    public static boolean same(UsageProvider a, UsageProvider b) {
        return a != null && b != null && family(a).contains(b);
    }

    public static UsageProvider primary(UsageProvider provider) {
        return family(provider).get(0);
    }

    public static String id(UsageProvider provider) {
        UsageProvider primary = primary(provider);
        if (primary == UsageProvider.GROK_BUILD) return GROK;
        if (primary == UsageProvider.OPENCODE_GO) return OPENCODE;
        return provider.id;
    }

    public static String name(UsageProvider provider) {
        return provider.displayName;
    }

    public static boolean choosesAccountKind(UsageProvider provider) {
        return primary(provider) == UsageProvider.GROK_BUILD;
    }

    public static List<UsageProvider> shown(List<UsageProvider> providers) {
        return shown(providers, UnaryOperator.identity());
    }

    public static List<UsageProvider> shown(List<UsageProvider> providers,
            UnaryOperator<UsageProvider> shownMember) {
        List<UsageProvider> result = new ArrayList<>();
        List<UsageProvider> seen = new ArrayList<>();
        if (providers == null) return result;
        for (UsageProvider provider : providers) {
            if (provider == null) continue;
            UsageProvider primary = primary(provider);
            if (seen.contains(primary)) continue;
            seen.add(primary);
            UsageProvider member = isMerged(provider) ? shownMember.apply(provider) : provider;
            result.add(member != null && same(member, provider) ? member : provider);
        }
        return result;
    }

    public static List<UsageProvider> expanded(List<UsageProvider> providers) {
        List<UsageProvider> result = new ArrayList<>();
        if (providers == null) return result;
        for (UsageProvider provider : providers) {
            if (provider == null) continue;
            if (!result.contains(provider)) result.add(provider);
            for (UsageProvider member : family(provider)) {
                if (!result.contains(member)) result.add(member);
            }
        }
        return result;
    }

    public static boolean containsFamily(Collection<UsageProvider> providers,
            UsageProvider provider) {
        if (providers == null || provider == null) return false;
        for (UsageProvider member : family(provider)) {
            if (providers.contains(member)) return true;
        }
        return false;
    }

    public static UsageProvider memberIn(Collection<UsageProvider> providers,
            UsageProvider provider) {
        if (providers == null || provider == null) return null;
        if (providers.contains(provider)) return provider;
        for (UsageProvider member : family(provider)) {
            if (providers.contains(member)) return member;
        }
        return null;
    }

    public static UsageProvider shownMember(UsageProvider provider, String savedId,
            Collection<UsageProvider> signedIn, List<UsageProvider> order) {
        List<UsageProvider> members = family(provider);
        if (members.size() == 1) return provider;
        UsageProvider primary = members.get(0);
        if (!choosesAccountKind(provider)) return primary;
        List<UsageProvider> usable = new ArrayList<>();
        for (UsageProvider member : members) {
            if (signedIn != null && signedIn.contains(member)) usable.add(member);
        }
        UsageProvider saved = null;
        if (savedId != null) {
            for (UsageProvider member : members) {
                if (member.id.equals(savedId.trim())) saved = member;
            }
        }
        if (usable.isEmpty()) return saved != null ? saved : primary;
        if (saved != null && usable.contains(saved)) return saved;
        if (usable.size() == 1) return usable.get(0);
        if (order != null) {
            for (UsageProvider candidate : order) {
                if (usable.contains(candidate)) return candidate;
            }
        }
        return usable.get(0);
    }

    public static List<UsageProvider> withEnabled(List<UsageProvider> enabled,
            UsageProvider provider, boolean on) {
        List<UsageProvider> result = new ArrayList<>();
        for (UsageProvider candidate : UsageProvider.values()) {
            boolean wasOn = enabled != null && enabled.contains(candidate);
            if (same(candidate, provider)) {
                if (on && (candidate == provider || wasOn)) result.add(candidate);
            } else if (wasOn) {
                result.add(candidate);
            }
        }
        return result;
    }

    public static String logo(String saved) {
        return LOGO_GROK.equals(saved) ? LOGO_GROK : LOGO_GROK_BUILD;
    }

    public static UsageProvider logoProvider(UsageProvider provider, String grokLogo) {
        if (primary(provider) == UsageProvider.GROK_BUILD) {
            return LOGO_GROK.equals(logo(grokLogo)) ? UsageProvider.GROK : UsageProvider.GROK_BUILD;
        }
        return primary(provider);
    }
}
