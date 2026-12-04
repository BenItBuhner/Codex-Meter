package dev.bennett.codexmeter.glass;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Liquid Glass screens show, as plain data. The app fills these in from its own state
 * (usage snapshots, settings); the screens in {@link CodexGlass} lay them out with Glassé's kit.
 */
public final class GlassModel {
    private GlassModel() {}

    /** A provider tab in the dashboard's tab bar. */
    public static final class Tab {
        public final String id;
        public final String label;
        public final String icon;

        public Tab(String id, String label, String icon) {
            this.id = id;
            this.label = label;
            this.icon = icon;
        }
    }

    /** One block on the dashboard. */
    public static final class Card {
        public enum Kind {
            METER, BALANCE, LINK, HISTORY, UPDATE, SIGN_IN, MESSAGE, ERROR,
            /** a usage burn chart ({@link #chart}) */
            CHART,
            /** a title over label and value lines ({@link #stats}), with a note under them */
            STATS,
            /** a paragraph of secondary text in a card */
            NOTE,
            /** a section label ({@link #title}) over the cards that follow it */
            HEADING
        }

        public final Kind kind;
        public String title;
        public String value;
        public String summary;
        public String detail;
        public String icon;
        public String color;
        /** METER: the share left, 0 to 1. */
        public double remaining;
        /** METER: usage is running faster than the window allows. */
        public boolean fast;
        /** METER: the pace line under the bar, label and value ("At this pace", "lasts 3d 4h"); null for none. */
        public String paceLabel;
        public String pace;
        /** UPDATE and SIGN_IN: the button. */
        public String button;
        public Runnable onPress;
        /** UPDATE: the button is shown but does nothing (work in progress). */
        public boolean buttonEnabled = true;
        /** UPDATE: a progress bar under the button, 0 to 1; negative hides it. */
        public double progress = -1;
        /** UPDATE: the summary is a warning. */
        public boolean warning;
        /** CHART, and HISTORY (the dashboard's Usage history card): the burn chart. */
        public Chart chart;
        /** STATS: label and value pairs. */
        public final List<String[]> stats = new ArrayList<>();
        /**
         * STATS: per row, what dismissing it does (a swipe left, or touch and hold for a menu); a
         * null entry, or a list shorter than {@link #stats}, leaves that row fixed.
         */
        public final List<Runnable> statDismiss = new ArrayList<>();
        /**
         * STATS: per row, what the row stands for (an event, a model), so a row keeps its identity
         * when one above it is dismissed. Without it a row moving up took over the dismissed row's
         * key, and with it its swiped-away state, and vanished. Null entries key by position.
         */
        public final List<String> statIds = new ArrayList<>();
        /** STATS: "Dismiss all" in a row's hold menu; null for none. */
        public Runnable dismissAll;

        public Card(Kind kind) {
            this.kind = kind;
        }
    }

    /**
     * A usage window's burn chart: this window's line, faint earlier windows on the same axis,
     * the even-pace diagonal and the projection. x runs 0 to 1 across the window, y is % used.
     */
    public static final class Chart {
        /** spoken by screen readers only; the chart draws no caption ("63% used so far") */
        public String description = "";
        /** this window: x, y pairs */
        public double[] current = new double[0];
        /** earlier windows, oldest first: x, y pairs each */
        public final List<double[]> previous = new ArrayList<>();
        /** the projection from the last point: x0, y0, x1, y1; null for none */
        public double[] projection;
        public boolean projectionWarning;
        /** what's under the finger: window -1 is this one, else an index into previous */
        public Scrub scrub;
        /** rows under the chart that pick a window: title, subtitle, window index (-1 current) */
        public final List<Object[]> windows = new ArrayList<>();
        public String emptyText;
        /** Show a legend of the lines under the chart. */
        public boolean legend;
    }

    public interface Scrub {
        /** The label for {@code ratio} (0 to 1) across window {@code window}, or null off the line. */
        String at(int window, double ratio);

        /** The % used at {@code ratio} across window {@code window}, or -1. */
        double percent(int window, double ratio);
    }

    public interface OnToggle {
        void on(boolean value);
    }

    public interface OnText {
        void on(String text);
    }

    public interface OnPick {
        void on(int index);
    }

    public interface OnSlide {
        void on(double value);
    }

    public interface Mover {
        void move(int from, int to);
    }

    /** A button in a page's nav bar. */
    public static final class Action {
        public final String label;
        public final String icon;
        public final boolean prominent;
        public final Runnable onPress;

        /**
         * A pull-down menu instead (Apple's term: a button that opens a menu of its items with
         * Liquid Glass's morph out of the button), or null for a plain button. {@link #onPress} is
         * still the fallback where a menu can't open (the Duo rail's column).
         */
        public List<MenuItem> menu;

        public Action(String label, String icon, boolean prominent, Runnable onPress) {
            this.label = label;
            this.icon = icon;
            this.prominent = prominent;
            this.onPress = onPress;
        }
    }

    /**
     * A pull-down menu's item. With {@link #checked} set it is a toggle (SwiftUI's Toggle in a
     * Menu): a checkmark shows while it's on, and the menu stays open so several can flip in a row.
     */
    public static final class MenuItem {
        public final String label;
        public final String icon;
        /** null: a plain action; true / false: a toggle and its state */
        public final Boolean checked;
        public final Runnable onSelect;
        /** a section title over the items after it (not tappable) */
        public final boolean header;
        /** a second line under the label, or null */
        public String subtitle;
        /** stays open after a tap (toggles do; a choice closes the menu) */
        public boolean keepOpen;

        public MenuItem(String label, String icon, Boolean checked, Runnable onSelect) {
            this(label, icon, checked, onSelect, false);
        }

        private MenuItem(String label, String icon, Boolean checked, Runnable onSelect, boolean header) {
            this.label = label;
            this.icon = icon;
            this.checked = checked;
            this.onSelect = onSelect;
            this.header = header;
            this.keepOpen = checked != null;
        }

        /** A section title in the menu. */
        public static MenuItem header(String label) {
            return new MenuItem(label, null, null, null, true);
        }

        /**
         * One of several choices (a Picker in a Menu): a checkmark on the one picked, an optional
         * second line, and a tap picks it and closes the menu.
         */
        public static MenuItem choice(String label, String subtitle, boolean checked, Runnable onSelect) {
            MenuItem item = new MenuItem(label, null, checked, onSelect, false);
            item.subtitle = subtitle;
            item.keepOpen = false;
            return item;
        }
    }

    /**
     * A provider's dashboard: its title and cards in order. No design draws a line under the title
     * (no "Updated 2m ago", no provider list): the large title stands alone.
     */
    public static final class Dashboard {
        public String title = "";
        public final List<Card> cards = new ArrayList<>();
    }

    /** A settings row. */
    public static final class Row {
        public enum Kind {
            /** opens another settings page (link) or runs press() */
            LINK,
            /** a switch */
            SWITCH,
            /** a row with a switch that also opens its page */
            SWITCH_LINK,
            /** picks one of {@link #entries}, on a page of its own */
            CHOICE,
            /** a segmented control across the row (a few short options) */
            SEGMENTED,
            /** a button-like row that runs press() */
            ACTION,
            /** text only */
            INFO,
            /** a full-width filled button ({@link #onPress}) */
            BUTTON,
            /** a slider, 0 to 1 ({@link #fraction}, {@link #onSlide}) */
            SLIDER,
            /** a picture ({@link #image}) across the row, {@link #imageHeight} tall */
            IMAGE,
            /** A size picker and compact controls for the widget preview. */
            WIDGET_PREVIEW_CONTROLS,
            /** a paragraph of text in the list */
            TEXT,
            /** one option of several, with a check when {@link #checked} ({@link #onPress} picks it) */
            RADIO,
            /** a text field: {@link #value} as typed, {@link #hint} when empty, {@link #onText} on each change;
             *  {@link #onPress}, when set, is a Paste button at its end */
            FIELD,
            /** a large centered code or number ({@link #value}), {@link #title} above it, {@link #summary} under */
            CODE
        }

        public final Kind kind;
        public final String key;
        public String title = "";
        public String summary;
        public String value;
        public String icon;
        public String color;
        public boolean checked;
        public boolean enabled = true;
        public boolean destructive;
        /** BUTTON: a secondary action under the primary one (tonal in Material 3 Expressive). */
        public boolean secondary;
        public String[] entries;
        public int selected = -1;
        public Runnable onPinPreview;
        public Runnable onTogglePreview;
        public boolean previewPinned;
        public boolean previewExpanded;
        /** LINK and SWITCH_LINK: the page this row opens, when it is a settings page. */
        public String link;
        /** A picture at the start of the row (PNG bytes), or the IMAGE row's picture. */
        public byte[] image;
        public boolean roundImage;
        public double imageSize = 30;
        public double imageHeight = 180;
        /**
         * The IMAGE row's picture fills its card edge to edge, centre-cropped, its corners the card's
         * own: for a picture with a background of its own (the widget preview), which would otherwise
         * sit as a square-cornered box inside the rounded card.
         */
        public boolean imageFill;
        /** A provider mark or other icon drawn in the text color, without a colored tile. */
        public boolean plainIcon;
        /** SLIDER: the position, 0 to 1. */
        public double fraction;
        /** SLIDER: the number of stops (2 or more), or 0 for a smooth slider. */
        public int steps;
        /** A small capsule after the title ("Experimental"). */
        public String tag;
        /** FIELD: the placeholder. */
        public String hint;
        /** FIELD: draws dots in place of the text. */
        public boolean secret;
        public OnText onText;
        /** Handlers for rows that are not settings preferences; null falls back to the source. */
        public Runnable onPress;
        public OnToggle onToggle;
        public OnPick onChoose;
        public OnSlide onSlide;

        public Row(Kind kind, String key) {
            this.kind = kind;
            this.key = key;
        }
    }

    /** A group of rows under an optional header, with an optional footer. */
    public static final class Section {
        public String header;
        public String footer;
        public final List<Row> rows = new ArrayList<>();
        /** Cards shown in place of the rows (pages that reuse the dashboard's blocks). */
        public final List<Card> cards = new ArrayList<>();
        /** Rows get drag handles; a drop calls this with the old and new positions. */
        public Mover onMove;

        public Section(String header) {
            this.header = header;
        }
    }

    /** A settings page. */
    public static final class Page {
        public final String id;
        public String title;
        public final List<Section> sections = new ArrayList<>();
        /** Section kept above the scrollable settings content. */
        public Section pinnedSection;
        /** Buttons at the end of the nav bar. */
        public final List<Action> actions = new ArrayList<>();
        /** Text under the large title. */
        public String intro;
        /** Pull down to run this (check again, reload); null when the page has nothing to refresh. */
        public Runnable onRefresh;
        /** The refresh is running: the pull spinner stays out until it ends. */
        public boolean refreshing;
        /**
         * An Edit button in the bar for the page's reorderable lists. Off for a long page whose list is
         * far down (the widget editor): Edit would change rows out of sight and look like it did
         * nothing, so there the rows are dragged by touch and hold.
         */
        public boolean editButton = true;

        public Page(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    /**
     * A full-screen page about a big update: the app's logo, a title, one row per feature (icon,
     * title and summary) and a button that closes it.
     */
    public static final class Intro {
        public String title = "";
        public String button = "Continue";
        /** The app icon as PNG bytes; null for none. */
        public byte[] logo;
        public final List<Row> features = new ArrayList<>();
        public Runnable onDone;
    }

    /** A number with − and + buttons over a unit picker. */
    public static final class Amount {
        public int value = 1;
        public int min = 1;
        public int max = 999;
        public String[] units = new String[0];
        public int unit;
        /** under the picker; red when {@link #error} */
        public String note;
        public boolean error;
        public OnPick onValue;
        public OnPick onUnit;
    }

    /** An alert (no items) or a sheet (items or an amount to pick). */
    public static final class Dialog {
        public static final String CANCEL = "cancel";
        public static final String DEFAULT = "default";
        public static final String PROMINENT = "prominent";
        public static final String DESTRUCTIVE = "destructive";

        public static final class Button {
            public final String label;
            public final String style;
            public final Runnable onPress;

            public Button(String label, String style, Runnable onPress) {
                this.label = label;
                this.style = style;
                this.onPress = onPress;
            }
        }

        public interface OnItem {
            void pick(int index, boolean checked);
        }

        public String title = "";
        public String message;
        public final List<Button> buttons = new ArrayList<>();
        public String[] items;
        /** single choice: the picked item; -1 for none */
        public int selected = -1;
        /** multiple choice: each item's switch */
        public boolean[] checked;
        public OnItem onItem;
        /** an amount and its unit to pick (a reminder time, say), in a sheet; null for none */
        public Amount amount;
        /** runs when the dialog closes, however it closes */
        public Runnable onClose;
    }
}
