package dev.bennett.codexmeter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A release's notes as the app shows them: one short line per change, only the changes that
 * apply to this platform, grouped under the changelog's headings. The changelog writes each
 * change as {@code - **Title.** Detail. Android, Windows.}; the trailing platform list is read and
 * dropped. Free of Android for the self-tests.
 */
public final class ReleaseNotes {
    public static final String PLATFORM = "Android";

    private static final Pattern ITEM = Pattern.compile("^(?:[-*+]|\\d+[.)])\\s+(.*)$");
    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+(.*)$");
    private static final Pattern LEAD = Pattern.compile("^\\*\\*(.+?)\\*\\*\\s*(.*)$", Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)\\s]+\\)");
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern PR_REFERENCE = Pattern.compile("\\s*\\(#\\d+\\)");
    private static final Pattern CHANGELOG_LINK = Pattern.compile("(?i)^\\**full changelog");
    private static final Pattern PLATFORMS = Pattern.compile(
            "(?:^|(?<=[.!?\"”)*])\\s+)((?:(?:All platforms|Android|Wear OS|iOS|iPhone|iPad|Apple Watch|Mac|macOS"
                    + "|Windows|Linux|Liquid Glass|One UI(?: 9(?:\\.5)?)?|Material 3 Expressive|Classic)"
                    + "(?:,\\s*|\\s+and\\s+|,\\s+and\\s+)?)+)\\.?$");

    private ReleaseNotes() {
    }

    /** One change: what changed, and the rest of its sentence or two (may be empty). */
    public static final class Item {
        public final String title;
        public final String detail;

        Item(String title, String detail) {
            this.title = title;
            this.detail = detail;
        }

        /** The change as one line of text. */
        public String line() {
            if (detail.isEmpty()) {
                return title;
            }
            return title + (detail.startsWith(",") ? "" : ". ") + detail;
        }
    }

    /** The changes under one heading such as Added or Fixed (the heading may be empty). */
    public static final class Group {
        public final String heading;
        public final List<Item> items = new ArrayList<>();

        Group(String heading) {
            this.heading = heading;
        }
    }

    /** The changes in {@code markdown} that apply to {@code platform}; groups left empty are dropped. */
    public static List<Group> parse(String markdown, String platform) {
        String source = markdown == null ? "" : COMMENT.matcher(markdown.replace("\r", "")).replaceAll("");
        List<Group> groups = new ArrayList<>();
        Group group = new Group("");
        StringBuilder open = null;
        for (String raw : source.split("\n", -1)) {
            String line = raw.trim();
            Matcher heading = HEADING.matcher(line);
            Matcher item = ITEM.matcher(line);
            boolean continues = open != null && !line.isEmpty() && raw.startsWith(" ") && !item.matches();
            if (continues) {
                open.append(' ').append(line);
                continue;
            }
            if (open != null) {
                add(group, open.toString(), platform);
                open = null;
            }
            if (heading.matches()) {
                if (!group.items.isEmpty()) {
                    groups.add(group);
                }
                group = new Group(plain(heading.group(1)));
            } else if (item.matches()) {
                open = new StringBuilder(item.group(1));
            } else if (!line.isEmpty()) {
                add(group, line, platform);
            }
        }
        if (open != null) {
            add(group, open.toString(), platform);
        }
        if (!group.items.isEmpty()) {
            groups.add(group);
        }
        return groups;
    }

    public static int count(List<Group> groups) {
        int count = 0;
        for (Group group : groups) {
            count += group.items.size();
        }
        return count;
    }

    /** "1 change" or "6 changes"; empty when there are none. */
    public static String countLabel(List<Group> groups) {
        int count = count(groups);
        return count == 0 ? "" : count == 1 ? "1 change" : count + " changes";
    }

    /** Plain text: each heading on its own line, then a bullet per change. */
    public static String text(List<Group> groups) {
        StringBuilder out = new StringBuilder();
        for (Group group : groups) {
            if (out.length() > 0) {
                out.append("\n\n");
            }
            if (!group.heading.isEmpty()) {
                out.append(group.heading).append('\n');
            }
            for (int i = 0; i < group.items.size(); i++) {
                out.append(i == 0 ? "" : "\n").append("• ").append(group.items.get(i).line());
            }
        }
        return out.toString();
    }

    private static void add(Group group, String markdown, String platform) {
        String text = PR_REFERENCE.matcher(markdown).replaceAll("").trim();
        if (CHANGELOG_LINK.matcher(text).find()) {
            return;
        }
        Matcher platforms = PLATFORMS.matcher(text);
        if (platforms.find()) {
            String named = platforms.group(1).toLowerCase(Locale.ROOT);
            if (!named.contains("all platforms") && !named.contains(platform.toLowerCase(Locale.ROOT))) {
                return;
            }
            text = text.substring(0, platforms.start()).trim();
        }
        Matcher lead = LEAD.matcher(text);
        String title;
        String detail;
        if (lead.matches()) {
            title = lead.group(1);
            detail = lead.group(2);
        } else {
            int end = sentenceEnd(text);
            title = text.substring(0, end);
            detail = text.substring(end);
        }
        title = stripEnd(plain(title));
        if (!title.isEmpty()) {
            group.items.add(new Item(title, plain(detail)));
        }
    }

    private static int sentenceEnd(String text) {
        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == '.' && Character.isWhitespace(text.charAt(i + 1))) {
                return i + 1;
            }
        }
        return text.length();
    }

    private static String plain(String markdown) {
        String text = LINK.matcher(markdown).replaceAll("$1");
        return text.replace("**", "").replace("__", "").replace("`", "").replaceAll("\\s+", " ").trim();
    }

    private static String stripEnd(String title) {
        String text = title;
        while (text.endsWith(".") || text.endsWith(":") || text.endsWith(",")) {
            text = text.substring(0, text.length() - 1).trim();
        }
        return text;
    }
}
