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
    private GlassCloudScreens() {}

    static final String BLUE = "#007aff";
    static final String GREEN = "#34c759";
    static final String PURPLE = "#af52de";
    static final String GREY = "#8e8e93";

    /** The account row at the top of Settings, like the Apple Account row. */
    static Section settingsRow(AppCompatActivity c) {
        CloudSync.State s = CloudSync.load(c);
        Section top = section(null);
        Row r = row(Row.Kind.LINK, "settings_cloud_account",
                s.signedIn ? s.name : "Sign in to Codex Meter",
                ConnectClient.ORIGIN.isEmpty() ? (s.signedIn ? "Sync, devices and agents" : "See every account's usage on all your devices")
                        : "Manage connected agents");
        r.image = s.signedIn ? avatar(c, s.name) : GlassScreens.png(c, R.mipmap.ic_launcher,
                Math.round(120 * c.getResources().getDisplayMetrics().density));
        r.roundImage = true;
        r.imageSize = 52;
        r.link = PREFIX + "cloud";
        top.rows.add(r);
        return top;
    }

    static byte[] avatar(Context c, String name) {
        int px = Math.round(120 * c.getResources().getDisplayMetrics().density);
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
        String initial = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        canvas.drawText(initial, px / 2f, px / 2f - (t.descent() + t.ascent()) / 2f, t);
        return GlassScreens.png(b);
    }

    static final class Account extends GlassScreens.Screen {
        Account(GlassScreens screens) {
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
        }

        @Override
        GlassModel.Page page() {
            AppCompatActivity c = activity();
            CloudSync.State s = CloudSync.load(c);
            GlassModel.Page page = new GlassModel.Page(PREFIX + "cloud", "Codex Meter account");
            if (!ConnectClient.ORIGIN.isEmpty() && !s.signedIn) {
                Section start = section(null);
                Row login = row(Row.Kind.BUTTON, "cloud_login", "Sign in to Codex Meter", null);
                login.onPress = () -> ConnectClient.begin(c);
                start.rows.add(login);
                start.footer = "Continue with Google or email in your browser to manage MCP agents. Usage sync is off.";
                page.sections.add(start);
                return page;
            }
            return s.signedIn ? signedIn(c, s, page) : signedOut(c, page);
        }

        private GlassModel.Page signedOut(AppCompatActivity c, GlassModel.Page page) {
            Section hero = section(null);
            Row card = row(Row.Kind.INFO, "cloud_hero", "Your usage, everywhere",
                    "Sign in to see every account's usage on your phone, computer and agents.");
            card.image = GlassScreens.png(c, R.mipmap.ic_launcher, Math.round(120 * c.getResources().getDisplayMetrics().density));
            card.imageSize = 60;
            hero.rows.add(card);
            page.sections.add(hero);

            Section how = section(null);
            how.rows.add(feature("cloud_devices", "desktop", BLUE, "One device fetches, all of them see",
                    "If it goes offline, another one takes over."));
            how.rows.add(feature("cloud_private", "lock", GREEN, "Sign-ins stay on this phone",
                    "Only usage numbers sync, encrypted end to end."));
            how.rows.add(feature("cloud_agents", "agent", PURPLE, "Works with your agents",
                    "Agents can read usage. Reset credits stay off unless you allow them."));
            page.sections.add(how);

            Section buttons = section(null);
            Row google = row(Row.Kind.BUTTON, "cloud_google", "Continue with Google", null);
            google.onPress = () -> signIn("Google");
            buttons.rows.add(google);
            Row email = row(Row.Kind.BUTTON, "cloud_email", "Continue with email", null);
            email.secondary = true;
            email.onPress = () -> signIn("email");
            buttons.rows.add(email);
            page.sections.add(buttons);
            return page;
        }

        private Row feature(String key, String icon, String color, String title, String text) {
            Row r = row(Row.Kind.INFO, key, title, text);
            r.icon = icon;
            r.color = color;
            return r;
        }

        private void signIn(String method) {
            // Clerk sign-in lands with the Clerk keys; until then this only reaches the demo build.
            Toast.makeText(activity(), "Sign-in with " + method + " isn't connected yet.", Toast.LENGTH_SHORT).show();
        }

        private GlassModel.Page signedIn(AppCompatActivity c, CloudSync.State s, GlassModel.Page page) {
            long now = System.currentTimeMillis();
            Section me = section(null);
            Row who = row(Row.Kind.INFO, "cloud_me", s.name, "Signed in with " + s.method);
            who.image = avatar(c, s.name);
            who.roundImage = true;
            who.imageSize = 60;
            me.rows.add(who);
            page.sections.add(me);

            Section sync = section(null);
            Row on = row(Row.Kind.SWITCH, "cloud_sync_on", "Sync usage", null);
            on.icon = "refresh";
            on.color = GREEN;
            on.checked = s.syncOn;
            on.onToggle = value -> {
                s.syncOn = value;
                CloudSync.save(c, s);
                changed();
            };
            sync.rows.add(on);
            sync.footer = s.syncOn ? "Only usage numbers leave this phone, encrypted so only your devices can read them."
                    : "This phone keeps its own usage and stops seeing your other devices.";
            if (ConnectClient.linked(c)) {
                sync.rows.clear();
                sync.rows.add(GlassScreens.text("connect_status", "This phone is connected for agent management. Usage sync is off."));
                sync.footer = null;
            }
            page.sections.add(sync);

            if (s.syncOn) {
                Section devices = section("Devices");
                for (CloudSync.Device d : s.devices) {
                    String title = d.thisDevice ? d.name + " (this phone)" : d.name;
                    String fetches = CloudSync.fetchesLine(d.fetches);
                    String state = d.thisDevice || d.online ? "" : "Offline · " + CloudSync.ago(d.lastSeen, now);
                    String summary = fetches.isEmpty() ? (state.isEmpty() ? "Standing by" : state)
                            : state.isEmpty() ? fetches : fetches + " · " + state;
                    Row r = row(Row.Kind.INFO, "cloud_device:" + d.id, title, summary);
                    r.icon = d.desktop() ? "desktop" : "phone";
                    r.color = d.thisDevice || d.online ? BLUE : GREY;
                    devices.rows.add(r);
                }
                devices.footer = "If a device goes offline for 10 minutes, another one that's signed in to the same account takes over.";
                page.sections.add(devices);
            }

            Section agents = section(null);
            Row a = row(Row.Kind.LINK, "cloud_agents", "Connected agents", null);
            a.icon = "agent";
            a.color = PURPLE;
            a.value = s.agents.isEmpty() ? "None" : String.valueOf(s.agents.size());
            a.link = PREFIX + "cloud_agents";
            agents.rows.add(a);
            page.sections.add(agents);

            Section out = section(null);
            Row signOut = row(Row.Kind.ACTION, "cloud_sign_out", "Sign out", null);
            signOut.destructive = true;
            signOut.onPress = () -> new AppDialog(c)
                    .setTitle("Sign out of Codex Meter?")
                    .setMessage(ConnectClient.linked(c)
                            ? "This removes the phone from Connect. Your provider accounts stay signed in here."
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
                    r.link = PREFIX + "cloud_agent:" + a.id;
                    list.rows.add(r);
                }
                page.sections.add(list);
            }
            Section add = section("Connect an agent");
            Row url = row(Row.Kind.INFO, "agent_url", "MCP server", null);
            String address = ConnectClient.linked(c) ? ConnectClient.ORIGIN + "/mcp" : CloudSync.MCP_URL;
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
            Row refresh = row(Row.Kind.SWITCH, "agent_refresh", "Refresh usage", null);
            refresh.checked = a.refresh;
            refresh.onToggle = on -> {
                a.refresh = on;
                CloudSync.save(c, s);
                changed();
            };
            access.rows.add(refresh);
            Row resets = row(Row.Kind.SWITCH, "agent_resets", "Use reset credits", null);
            resets.checked = a.resets;
            resets.onToggle = on -> {
                if (!on) {
                    a.resets = false;
                    CloudSync.save(c, s);
                    changed();
                    return;
                }
                new AppDialog(c)
                        .setTitle("Let " + a.name + " use reset credits?")
                        .setMessage("It could spend a saved reset without asking you first.")
                        .setNegativeButton("Cancel", (dialog, which) -> changed())
                        .setPositiveButton("Allow", (dialog, which) -> {
                            a.resets = true;
                            CloudSync.save(c, s);
                            changed();
                        })
                        .show();
            };
            access.rows.add(resets);
            access.footer = a.resets ? "The agent can spend a saved reset on any account."
                    : "When the agent tries a reset, it's told reset credits are turned off. Nothing is spent.";
            if (ConnectClient.linked(c)) {
                access.rows.clear();
                access.rows.add(read);
                access.rows.add(row(Row.Kind.INFO, "permission_refresh", "Refresh usage", a.refresh ? "Allowed" : "Off"));
                access.rows.add(row(Row.Kind.INFO, "permission_reset", "Use reset credits", a.resets ? "Allowed" : "Off"));
                access.footer = "Disconnect and authorize the agent again to change its permissions.";
            }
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
