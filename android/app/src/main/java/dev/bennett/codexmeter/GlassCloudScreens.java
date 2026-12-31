package dev.bennett.codexmeter;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import dev.bennett.codexmeter.glass.GlassModel;
import dev.bennett.codexmeter.glass.GlassModel.Row;
import dev.bennett.codexmeter.glass.GlassModel.Section;

import java.text.DateFormat;
import java.util.Date;

import static dev.bennett.codexmeter.GlassScreens.PREFIX;
import static dev.bennett.codexmeter.GlassScreens.row;
import static dev.bennett.codexmeter.GlassScreens.section;

/** Liquid Glass pages for the Codex Meter account: sign-in, devices, and connected agents. */
final class GlassCloudScreens {
    private final CloudSync.Preview preview = new CloudSync.Preview();
    private final Portrait localPortrait = new Portrait();

    static final String BLUE = "#007aff";
    static final String GREEN = "#34c759";
    static final String PURPLE = "#af52de";

    // Glass pushes link IDs directly. Expressive dispatches presses through the row callback.
    private static void link(AppCompatActivity activity, Row row, String target) {
        row.link = PREFIX + target;
        if (AppPreferences.isMaterialExpressiveDesign(activity)) {
            row.onPress = () -> Ui.startSecondaryActivity(activity, GlassScreens.intentFor(activity, row.link));
        }
    }

    /** The account row at the top of Settings, like the Apple Account row. */
    Section settingsRow(AppCompatActivity c) {
        CloudSync.State s = preview.read(c);
        Section top = section(null);
        Row r = row(Row.Kind.LINK, "settings_cloud_account",
                s.signedIn ? s.name : "Sign in to Codex Meter",
                "Manage connected agents");
        r.image = portrait(c, s);
        r.reserveImageSpace = true;
        r.roundImage = true;
        r.imageSize = 52;
        link(c, r, "cloud");
        top.rows.add(r);
        return top;
    }

    private static String initial(CloudSync.State state) {
        if (!state.signedIn) return null;
        String name = state.name;
        return name == null || name.isEmpty() ? "?"
                : new String(Character.toChars(Character.toUpperCase(name.codePointAt(0))));
    }

    byte[] portrait(Context c, CloudSync.State state) {
        GlassApp glass = GlassApp.of(c);
        int px = Math.round(60 * c.getResources().getDisplayMetrics().density);
        int night = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        Portrait cache = glass == null ? localPortrait : glass.portrait;
        String letter = initial(state);
        if (cache.request(letter, px, night)) {
            if (glass == null) cache.complete(cache.version, Portrait.render(c, letter, px));
            else glass.loadPortrait(cache.version, letter, px);
        }
        return cache.image;
    }

    // Share the same byte array between Settings and Account. Never publish a late
    // result for a previous account, even if the user signs out during encoding.
    static final class Portrait {
        private String imageInitial;
        private int imagePx, imageNight, version;
        private byte[] image;

        boolean request(String initial, int px, int night) {
            if (px == imagePx && night == imageNight && java.util.Objects.equals(initial, imageInitial)) return false;
            version++;
            image = null;
            imagePx = px;
            imageNight = night;
            imageInitial = initial;
            return true;
        }

        boolean complete(int requested, byte[] result) {
            if (requested != version) return false;
            image = result;
            return true;
        }

        static byte[] render(Context c, String initial, int px) {
            return initial == null ? GlassScreens.png(c, R.mipmap.ic_launcher, px) : avatar(px, initial);
        }
    }

    private static byte[] avatar(int px, String initial) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new android.graphics.LinearGradient(0, 0, 0, px, 0xff8e8e93, 0xff636366,
                android.graphics.Shader.TileMode.CLAMP));
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, bg);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xffffffff);
        t.setTextSize(px * 0.46f);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(initial, px / 2f, px / 2f - (t.descent() + t.ascent()) / 2f, t);
        return GlassScreens.png(b);
    }

    static final class Account extends GlassScreens.Screen {
        private final GlassCloudScreens profile = new GlassCloudScreens();

        Account(GlassScreens screens) {
            super(screens);
        }

        @Override
        void shown() {
            ConnectClient.refresh(activity(), this::changed);
            ConnectClient.refreshReadings(activity(), this::changed);
        }

        @Override
        void resumed() {
            changed();
            ConnectClient.refresh(activity(), this::changed);
        }

        @Override
        GlassModel.Page page() {
            AppCompatActivity c = activity();
            CloudSync.State s = profile.preview.read(c);
            GlassModel.Page page = new GlassModel.Page(PREFIX + "cloud", "Codex Meter account");
            return s.signedIn ? signedIn(c, s, page) : signedOut(c, s, page);
        }

        private GlassModel.Page signedOut(AppCompatActivity c, CloudSync.State s, GlassModel.Page page) {
            Section hero = section(null);
            Row card = row(Row.Kind.INFO, "cloud_hero", "Connect your agents",
                    "Review which AI apps can access Codex Meter and disconnect them at any time.");
            card.image = profile.portrait(c, s);
            card.reserveImageSpace = true;
            card.imageSize = 60;
            hero.rows.add(card);
            page.sections.add(hero);

            Section how = section(null);
            how.rows.add(feature("cloud_private", "lock", GREEN, "Provider sign-ins stay private",
                    "Connecting this phone does not share provider credentials or usage."));
            how.rows.add(feature("cloud_agents", "agent", PURPLE, "Manage MCP access",
                    "Copy the server address and review each agent's permissions."));
            page.sections.add(how);

            Section buttons = section(null);
            Row login = row(Row.Kind.BUTTON, "cloud_login", "Sign in to Codex Meter", null);
            login.onPress = () -> ConnectClient.begin(c);
            buttons.rows.add(login);
            buttons.footer = "Continue with Google or email in your browser.";
            page.sections.add(buttons);
            return page;
        }

        private Row feature(String key, String icon, String color, String title, String text) {
            Row r = row(Row.Kind.INFO, key, title, text);
            r.icon = icon;
            r.color = color;
            return r;
        }

        private GlassModel.Page signedIn(AppCompatActivity c, CloudSync.State s, GlassModel.Page page) {
            Section me = section(null);
            Row who = row(Row.Kind.INFO, "cloud_me", s.name, "Signed in with " + s.method);
            who.image = profile.portrait(c, s);
            who.reserveImageSpace = true;
            who.roundImage = true;
            who.imageSize = 60;
            me.rows.add(who);
            page.sections.add(me);

            me.footer = "This phone manages access for connected agents.";

            Section agents = section(null);
            Row a = row(Row.Kind.LINK, "cloud_agents", "Connected agents", null);
            a.icon = "agent";
            a.color = PURPLE;
            a.value = s.agents.isEmpty() ? "None" : String.valueOf(s.agents.size());
            link(c, a, "cloud_agents");
            agents.rows.add(a);
            page.sections.add(agents);

            Section sync = section("Usage sync");
            boolean example = !ConnectClient.linked(c) && s.syncOn;
            boolean sharing = example || ConnectClient.sharing(c);
            boolean paired = example || ConnectClient.paired(c);
            Row action = row(Row.Kind.ACTION, "sync_usage", sharing ? "Sync now"
                    : paired ? "Resume sync" : "Set up usage sync", null);
            action.onPress = () -> {
                if (!ConnectClient.linked(c)) {
                    Toast.makeText(c, "Sign in on this phone to sync usage.", Toast.LENGTH_SHORT).show();
                } else if (paired) {
                    ConnectClient.startSync(c, null, this::changed);
                } else {
                    setup(c);
                }
            };
            sync.rows.add(action);
            if (sharing) {
                Row pause = row(Row.Kind.ACTION, "pause_usage", "Pause sync", null);
                pause.onPress = () -> ConnectClient.pause(c, this::changed);
                sync.rows.add(pause);
            }
            sync.footer = (example ? "Sample readings" : ConnectClient.syncStatus(c)) + ". Provider credentials stay on this phone.";
            page.sections.add(sync);
            if (paired) addReadings(c, page);

            Section out = section(null);
            Row signOut = row(Row.Kind.ACTION, "cloud_sign_out", "Sign out", null);
            signOut.destructive = true;
            signOut.onPress = () -> new AppDialog(c)
                    .setTitle("Sign out of Codex Meter?")
                    .setMessage(ConnectClient.linked(c)
                            ? "This removes the phone and its local sync key. Keep your passphrase. Shared readings remain available to connected agents."
                            : "This phone stops syncing. Your provider accounts stay signed in here.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Sign out", (dialog, which) -> {
                        if (ConnectClient.linked(c)) {
                            ConnectClient.update(c, null, true, this::changed);
                            return;
                        }
                        CloudSync.signOut(c);
                        changed();
                    })
                    .show();
            out.rows.add(signOut);
            page.sections.add(out);
            return page;
        }

        private void setup(AppCompatActivity c) {
            android.widget.EditText field = new android.widget.EditText(c);
            field.setHint("Sync passphrase");
            field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            field.setSaveEnabled(false);
            field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
            new AppDialog(c).setTitle("Share usage with Connect?")
                    .setMessage("Connect and authorized agents can read provider names, percentages and reset times for enabled accounts. Pausing stops new uploads. Existing readings remain available.\n\nUse a unique passphrase of at least 20 characters. Save it and enter it on each phone to unlock synced readings. It cannot be recovered.")
                    .setView(field).setNegativeButton("Cancel", null)
                    .setPositiveButton("Enable sync", (dialog, which) -> {
                        android.text.Editable input = field.getText();
                        if (input.length() < 20 || android.text.TextUtils.getTrimmedLength(input) < 20) {
                            Toast.makeText(c, "Use at least 20 characters.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        char[] phrase = new char[input.length()];
                        input.getChars(0, input.length(), phrase, 0);
                        input.clear();
                        ConnectClient.startSync(c, phrase, this::changed);
                    }).show();
        }

        private void addReadings(AppCompatActivity c, GlassModel.Page page) {
            org.json.JSONArray readings = ConnectClient.readings(c);
            Section meters = section("Synced usage");
            for (int i = 0; i < readings.length(); i++) {
                org.json.JSONObject r = readings.optJSONObject(i);
                if (r == null || r.optJSONObject("summary") == null) continue;
                org.json.JSONArray windows = r.optJSONObject("summary").optJSONArray("windows");
                if (windows == null) continue;
                StringBuilder detail = new StringBuilder();
                for (int j = 0; j < windows.length(); j++) {
                    org.json.JSONObject w = windows.optJSONObject(j);
                    if (w == null) continue;
                    if (detail.length() > 0) detail.append(" · ");
                    detail.append(w.optString("name")).append(" ").append(w.optInt("usedPercent")).append("%");
                }
                String id = r.optString("provider");
                String title = "chatgpt".equals(id) ? "ChatGPT" : "claude".equals(id) ? "Claude"
                        : "grok_build".equals(id) ? "Grok Build" : id;
                for (UsageProvider provider : UsageProvider.values()) {
                    if (provider.id.equals(id)) title = provider.backendName;
                }
                String ref = r.optString("ref");
                String heading = title;
                Row item = row(ref.isEmpty() ? Row.Kind.INFO : Row.Kind.LINK, "reading_" + i, title,
                        detail + " · " + CloudSync.ago(r.optLong("at"), System.currentTimeMillis()));
                if (!ref.isEmpty()) item.onPress = () -> ConnectClient.history(c, ref, heading);
                meters.rows.add(item);
            }
            if (meters.rows.isEmpty()) meters.rows.add(GlassScreens.text("empty_sync", "No account readings yet."));
            else if (ConnectClient.linked(c)) meters.footer = "Tap a reading to see the last 6 hours.";
            page.sections.add(meters);
        }
    }

    static final class Agents extends GlassScreens.Screen {
        Agents(GlassScreens screens) {
            super(screens);
        }

        @Override
        void shown() {
            ConnectClient.refresh(activity(), this::changed);
        }

        @Override
        void resumed() {
            changed();
            ConnectClient.refresh(activity(), this::changed);
        }

        @Override
        GlassModel.Page page() {
            AppCompatActivity c = activity();
            CloudSync.State s = CloudSync.load(c);
            GlassModel.Page page = new GlassModel.Page(PREFIX + "cloud_agents", "Connected agents");
            long now = System.currentTimeMillis();
            if (!s.agents.isEmpty()) {
                Section list = section(null);
                for (CloudSync.Agent a : s.agents) {
                    Row r = row(Row.Kind.LINK, "agent:" + a.id, a.name, a.lastUsed == 0 ? "Never used" : "Used " + CloudSync.ago(a.lastUsed, now).toLowerCase(java.util.Locale.ROOT));
                    r.icon = "agent";
                    r.color = PURPLE;
                    r.value = a.resets ? "Can use resets" : a.refresh ? "Read & refresh" : "Read only";
                    link(c, r, "cloud_agent:" + a.id);
                    list.rows.add(r);
                }
                page.sections.add(list);
            }
            Section add = section("Connect an agent");
            Row url = row(Row.Kind.INFO, "agent_url", "MCP server", null);
            String address = ConnectClient.ORIGIN + "/mcp";
            url.value = address.replace("https://", "");
            add.rows.add(url);
            Row copy = row(Row.Kind.ACTION, "agent_copy", "Copy address", null);
            copy.onPress = () -> {
                ClipboardManager clipboard = c.getSystemService(ClipboardManager.class);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Codex Meter MCP", address));
                }
                Toast.makeText(c, "Copied", Toast.LENGTH_SHORT).show();
            };
            add.rows.add(copy);
            add.footer = "Add this address in Claude, ChatGPT or any MCP app, then sign in to choose what it can do.";
            page.sections.add(add);
            return page;
        }
    }

    static final class AgentPage extends GlassScreens.Screen {
        private final String id;

        AgentPage(GlassScreens screens, String id) {
            super(screens);
            this.id = id;
        }

        @Override
        GlassModel.Page page() {
            AppCompatActivity c = activity();
            CloudSync.State s = CloudSync.load(c);
            CloudSync.Agent a = s.agent(id);
            GlassModel.Page page = new GlassModel.Page(PREFIX + "cloud_agent:" + id, a == null ? "Agent" : a.name);
            if (a == null) {
                Section gone = section(null);
                gone.rows.add(GlassScreens.text("gone", "This agent is no longer connected."));
                page.sections.add(gone);
                return page;
            }
            Section access = section("Allow");
            Row read = row(Row.Kind.INFO, "agent_read", "See usage", null);
            read.value = "Always";
            access.rows.add(read);
            access.rows.add(row(Row.Kind.INFO, "permission_refresh", "Refresh usage", a.refresh ? "Allowed" : "Off"));
            access.rows.add(row(Row.Kind.INFO, "permission_reset", "Use reset credits", a.resets ? "Allowed" : "Off"));
            access.footer = "Disconnect and authorize the agent again to change its permissions.";
            page.sections.add(access);

            Section info = section(null);
            Row connected = row(Row.Kind.INFO, "agent_connected", "Connected", null);
            connected.value = DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(a.connected));
            info.rows.add(connected);
            Row used = row(Row.Kind.INFO, "agent_used", "Last used", null);
            used.value = a.lastUsed == 0 ? "Never" : CloudSync.ago(a.lastUsed, System.currentTimeMillis());
            info.rows.add(used);
            page.sections.add(info);

            Section out = section(null);
            Row disconnect = row(Row.Kind.ACTION, "agent_disconnect", "Disconnect", null);
            disconnect.destructive = true;
            disconnect.onPress = () -> {
                if (ConnectClient.linked(c)) {
                    ConnectClient.update(c, id, false, () -> screens.app.pop());
                    return;
                }
                s.agents.remove(a);
                CloudSync.save(c, s);
                screens.app.pop();
            };
            out.rows.add(disconnect);
            page.sections.add(out);
            return page;
        }
    }
}
