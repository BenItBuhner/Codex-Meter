package dev.bennett.codexmeter.glass;

import java.util.ArrayList;
import java.util.List;

public final class GlassModel {
    private GlassModel() {}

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

    public static final class Card {
        public enum Kind {
            METER, BALANCE, LINK, HISTORY, UPDATE, SIGN_IN, MESSAGE, ERROR,
            CHART,
            STATS,
            NOTE,
            HEADING,
            /** {@link #items} side by side in a sideways scroller, one card wide with the next peeking in */
            CAROUSEL
        }

        public final Kind kind;
        public String title;
        public String value;
        public String summary;
        public String detail;
        public String icon;
        public String color;
        public double remaining;
        public boolean fast;
        /** the wave holds still (reduced motion) */
        public boolean still;
        /** a meter with allowance to spare before its reset (Burn all): the pace line turns green */
        public boolean surplus;
        public final List<Card> items = new ArrayList<>();
        public String paceLabel;
        public String pace;
        public String button;
        public Runnable onPress;
        public boolean buttonEnabled = true;
        public double progress = -1;
        public boolean warning;
        public Chart chart;
        public final List<String[]> stats = new ArrayList<>();
        public final List<Runnable> statDismiss = new ArrayList<>();
        public final List<String> statIds = new ArrayList<>();
        public final List<Runnable> statPress = new ArrayList<>();
        public boolean attached;
        public Runnable dismissAll;

        public Card(Kind kind) {
            this.kind = kind;
        }
    }

    public static final class Chart {
        public String description = "";
        public double[] current = new double[0];
        public final List<double[]> previous = new ArrayList<>();
        public double[] projection;
        public boolean projectionWarning;
        public Scrub scrub;
        public final List<Object[]> windows = new ArrayList<>();
        public String emptyText;
        public boolean legend;
    }

    public interface Scrub {
        String at(int window, double ratio);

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

    public static final class Action {
        public final String label;
        public final String icon;
        public final boolean prominent;
        public final Runnable onPress;

        public List<MenuItem> menu;

        public Action(String label, String icon, boolean prominent, Runnable onPress) {
            this.label = label;
            this.icon = icon;
            this.prominent = prominent;
            this.onPress = onPress;
        }
    }

    public static final class MenuItem {
        public final String label;
        public final String icon;
        public final Boolean checked;
        public final Runnable onSelect;
        public final boolean header;
        public String subtitle;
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

        public static MenuItem header(String label) {
            return new MenuItem(label, null, null, null, true);
        }

        public static MenuItem choice(String label, String subtitle, boolean checked, Runnable onSelect) {
            MenuItem item = new MenuItem(label, null, checked, onSelect, false);
            item.subtitle = subtitle;
            item.keepOpen = false;
            return item;
        }
    }

    public static final class Dashboard {
        public String title = "";
        public final List<Card> cards = new ArrayList<>();
    }

    public static final class Row {
        public enum Kind {
            LINK,
            SWITCH,
            SWITCH_LINK,
            CHOICE,
            SEGMENTED,
            ACTION,
            INFO,
            BUTTON,
            SLIDER,
            IMAGE,
            TEXT,
            RADIO,
            FIELD,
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
        public boolean secondary;
        public String[] entries;
        public int selected = -1;
        public String link;
        public byte[] image;
        public boolean roundImage;
        public double imageSize = 30;
        public boolean reserveImageSpace;
        public double imageHeight = 180;
        public boolean imageFill;
        public boolean plainIcon;
        public double fraction;
        public int steps;
        public String tag;
        public String hint;
        public boolean secret;
        public OnText onText;
        public Runnable onPress;
        public OnToggle onToggle;
        public OnPick onChoose;
        public OnSlide onSlide;

        public Row(Kind kind, String key) {
            this.kind = kind;
            this.key = key;
        }
    }

    public static final class Section {
        public String header;
        public String footer;
        public final List<Row> rows = new ArrayList<>();
        public final List<Card> cards = new ArrayList<>();
        public Mover onMove;
        /** One more row above an edit list, such as "Add meter". */
        public Row action;

        public Section(String header) {
            this.header = header;
        }
    }

    public static final class Page {
        public final String id;
        public String title;
        public final List<Section> sections = new ArrayList<>();
        public final List<Action> actions = new ArrayList<>();
        public String intro;
        public Runnable onRefresh;
        public boolean refreshing;
        public boolean editButton = true;

        public Page(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    public static final class Intro {
        public String title = "";
        public String button = "Continue";
        public byte[] logo;
        public final List<Row> features = new ArrayList<>();
        public Runnable onDone;
    }

    public static final class Amount {
        public int value = 1;
        public int min = 1;
        public int max = 999;
        public String[] units = new String[0];
        public int unit;
        public String note;
        public boolean error;
        public OnPick onValue;
        public OnPick onUnit;
    }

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
        public int selected = -1;
        public boolean[] checked;
        public OnItem onItem;
        public Amount amount;
        public Runnable onClose;
    }
}
