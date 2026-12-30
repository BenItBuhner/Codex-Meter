package dev.bennett.codexmeter;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import dev.oneuiproject.oneui.widget.CardItemView;
import dev.oneuiproject.oneui.widget.RoundedLinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** One UI pages for the Codex Meter account: sign-in, connected agents and usage sync. */
final class OneUiCloudScreens {
    private OneUiCloudScreens() {}

    private static String avatarName;
    private static Bitmap avatarBitmap;

    static String title(CloudAccountActivity a, String page, String agentId) {
        if ("agents".equals(page)) {
            return "Connected agents";
        }
        if ("agent".equals(page)) {
            CloudSync.Agent agent = CloudSync.load(a).agent(agentId);
            return agent == null ? "Agent" : agent.name;
        }
        return "Codex Meter account";
    }

    static void render(CloudAccountActivity a, String page, String agentId) {
        LinearLayout content = a.content;
        content.removeAllViews();
        if ("agents".equals(page)) {
            agentsPage(a, content);
        } else if ("agent".equals(page)) {
            agentPage(a, content, agentId);
        } else {
            accountPage(a, content);
        }
    }

    private static void accountPage(CloudAccountActivity a, LinearLayout content) {
        boolean dark = a.dark;
        CloudSync.State s = CloudSync.load(a);
        if (!s.signedIn) {
            signedOut(a, content);
            return;
        }
        RoundedLinearLayout me = Ui.cardGroup(a, dark);
        CardItemView who = Ui.actionRow(a, s.name, "Signed in with " + s.method, 0, null);
        applyAvatar(a, who, s.name);
        me.addView(who);
        content.addView(me);
        note(content, a, dark, "This phone manages access for connected agents.");

        content.addView(Ui.separator(a, "Connected agents"));
        RoundedLinearLayout agents = Ui.cardGroup(a, dark);
        String count = s.agents.isEmpty() ? "None"
                : s.agents.size() == 1 ? "1 agent" : s.agents.size() + " agents";
        agents.addView(Ui.actionRow(a, "Connected agents", count, 0,
                view -> Ui.startSecondaryActivity(a, CloudAccountActivity.agents(a))));
        content.addView(agents);

        content.addView(Ui.separator(a, "Usage sync"));
        boolean example = !ConnectClient.linked(a) && s.syncOn;
        boolean sharing = example || ConnectClient.sharing(a);
        boolean paired = example || ConnectClient.paired(a);
        RoundedLinearLayout sync = Ui.cardGroup(a, dark);
        sync.addView(Ui.actionRow(a,
                sharing ? "Sync now" : paired ? "Resume sync" : "Set up usage sync", null, 0, view -> {
                    if (!ConnectClient.linked(a)) {
                        Toast.makeText(a, "Sign in on this phone to sync usage.", Toast.LENGTH_SHORT).show();
                    } else if (paired) {
                        ConnectClient.startSync(a, null, a::render);
                    } else {
                        setup(a);
                    }
                }));
        if (sharing) {
            CardItemView pause = Ui.actionRow(a, "Pause sync", null, 0,
                    view -> ConnectClient.pause(a, a::render));
            pause.setShowTopDivider(true);
            sync.addView(pause);
        }
        content.addView(sync);
        note(content, a, dark, (example ? "Sample readings" : ConnectClient.syncStatus(a))
                + ". Provider credentials stay on this phone.");
        if (paired) {
            addReadings(a, content);
        }

        Ui.addSpacer(content, 24);
        RoundedLinearLayout out = Ui.cardGroup(a, dark);
        CardItemView signOut = Ui.actionRow(a, "Sign out", null, 0, view -> confirmSignOut(a));
        markDestructive(signOut, dark);
        out.addView(signOut);
        content.addView(out);
    }

    private static void signedOut(CloudAccountActivity a, LinearLayout content) {
        boolean dark = a.dark;
        LinearLayout hero = Ui.card(a, dark);
        TextView title = Ui.text(a, "Connect your agents", 20, Ui.mainText(dark));
        title.setTypeface(Ui.mediumTypeface(a));
        hero.addView(title);
        TextView detail = Ui.text(a,
                "Review which AI apps can access Codex Meter and disconnect them at any time.",
                14, Ui.secondaryText(dark));
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(-1, -2);
        detailParams.setMargins(0, Ui.dp(a, 8), 0, 0);
        hero.addView(detail, detailParams);
        content.addView(hero);

        RoundedLinearLayout features = Ui.cardGroup(a, dark);
        features.addView(Ui.actionRow(a, "Provider sign-ins stay private",
                "Connecting this phone does not share provider credentials or usage.", 0, null));
        CardItemView manage = Ui.actionRow(a, "Manage MCP access",
                "Copy the server address and review each agent's permissions.", 0, null);
        manage.setShowTopDivider(true);
        features.addView(manage);
        addCard(content, features, a, 16);

        LinearLayout signInCard = Ui.card(a, dark);
        Button login = Ui.nativePrimaryButton(a, "Sign in to Codex Meter");
        login.setOnClickListener(view -> ConnectClient.begin(a));
        signInCard.addView(login, new LinearLayout.LayoutParams(-1, Ui.dp(a, 56)));
        addCard(content, signInCard, a, 20);
        note(content, a, dark, "Continue with Google or email in your browser.");
    }

    private static void addReadings(CloudAccountActivity a, LinearLayout content) {
        boolean dark = a.dark;
        JSONArray readings = ConnectClient.readings(a);
        content.addView(Ui.separator(a, "Synced usage"));
        RoundedLinearLayout meters = Ui.cardGroup(a, dark);
        boolean first = true;
        for (int i = 0; i < readings.length(); i++) {
            JSONObject r = readings.optJSONObject(i);
            if (r == null || r.optJSONObject("summary") == null) {
                continue;
            }
            JSONArray windows = r.optJSONObject("summary").optJSONArray("windows");
            if (windows == null) {
                continue;
            }
            StringBuilder detail = new StringBuilder();
            for (int j = 0; j < windows.length(); j++) {
                JSONObject w = windows.optJSONObject(j);
                if (w == null) {
                    continue;
                }
                if (detail.length() > 0) {
                    detail.append(" · ");
                }
                detail.append(w.optString("name")).append(" ").append(w.optInt("usedPercent")).append("%");
            }
            String id = r.optString("provider");
            String title = "chatgpt".equals(id) ? "ChatGPT" : "claude".equals(id) ? "Claude"
                    : "grok_build".equals(id) ? "Grok Build" : id;
            for (UsageProvider provider : UsageProvider.values()) {
                if (provider.id.equals(id)) {
                    title = provider.backendName;
                }
            }
            String ref = r.optString("ref");
            String heading = title;
            String summary = detail + " · " + CloudSync.ago(r.optLong("at"), System.currentTimeMillis());
            CardItemView item = ref.isEmpty()
                    ? Ui.actionRow(a, title, summary, 0, null)
                    : Ui.actionRow(a, title, summary, 0, view -> ConnectClient.history(a, ref, heading));
            item.setShowTopDivider(!first);
            first = false;
            meters.addView(item);
        }
        if (first) {
            meters.addView(Ui.actionRow(a, "No account readings yet.", null, 0, null));
        }
        content.addView(meters);
        if (!first && ConnectClient.linked(a)) {
            note(content, a, dark, "Tap a reading to see the last 6 hours.");
        }
    }

    private static void agentsPage(CloudAccountActivity a, LinearLayout content) {
        boolean dark = a.dark;
        CloudSync.State s = CloudSync.load(a);
        long now = System.currentTimeMillis();
        if (!s.agents.isEmpty()) {
            content.addView(Ui.separator(a, "Authorized agents"));
            RoundedLinearLayout list = Ui.cardGroup(a, dark);
            boolean first = true;
            for (CloudSync.Agent agent : s.agents) {
                String used = agent.lastUsed == 0 ? "Never used"
                        : "Used " + CloudSync.ago(agent.lastUsed, now).toLowerCase(Locale.ROOT);
                String permission = agent.resets ? "Can use resets"
                        : agent.refresh ? "Read & refresh" : "Read only";
                CardItemView row = Ui.actionRow(a, agent.name, used + " · " + permission, 0,
                        view -> Ui.startSecondaryActivity(a, CloudAccountActivity.agent(a, agent.id)));
                row.setShowTopDivider(!first);
                first = false;
                list.addView(row);
            }
            content.addView(list);
        }
        content.addView(Ui.separator(a, "Connect an agent"));
        RoundedLinearLayout add = Ui.cardGroup(a, dark);
        String address = ConnectClient.ORIGIN + "/mcp";
        add.addView(Ui.actionRow(a, "MCP server", address.replace("https://", ""), 0, null));
        CardItemView copy = Ui.actionRow(a, "Copy address", null, 0, view -> {
            ClipboardManager clipboard = a.getSystemService(ClipboardManager.class);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Codex Meter MCP", address));
            }
            Toast.makeText(a, "Copied", Toast.LENGTH_SHORT).show();
        });
        copy.setShowTopDivider(true);
        add.addView(copy);
        content.addView(add);
        note(content, a, dark,
                "Add this address in Claude, ChatGPT or any MCP app, then sign in to choose what it can do.");
    }

    private static void agentPage(CloudAccountActivity a, LinearLayout content, String agentId) {
        boolean dark = a.dark;
        CloudSync.State s = CloudSync.load(a);
        CloudSync.Agent agent = s.agent(agentId);
        if (agent == null) {
            LinearLayout card = Ui.card(a, dark);
            card.addView(Ui.text(a, "This agent is no longer connected.", 15, Ui.secondaryText(dark)));
            content.addView(card);
            return;
        }
        content.addView(Ui.separator(a, "Allow"));
        RoundedLinearLayout access = Ui.cardGroup(a, dark);
        access.addView(Ui.actionRow(a, "See usage", "Always", 0, null));
        CardItemView refresh = Ui.actionRow(a, "Refresh usage", agent.refresh ? "Allowed" : "Off", 0, null);
        refresh.setShowTopDivider(true);
        access.addView(refresh);
        CardItemView resets = Ui.actionRow(a, "Use reset credits", agent.resets ? "Allowed" : "Off", 0, null);
        resets.setShowTopDivider(true);
        access.addView(resets);
        content.addView(access);
        note(content, a, dark, "Disconnect and authorize the agent again to change its permissions.");

        Ui.addSpacer(content, 20);
        RoundedLinearLayout info = Ui.cardGroup(a, dark);
        info.addView(Ui.actionRow(a, "Connected",
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(agent.connected)), 0, null));
        CardItemView used = Ui.actionRow(a, "Last used",
                agent.lastUsed == 0 ? "Never" : CloudSync.ago(agent.lastUsed, System.currentTimeMillis()),
                0, null);
        used.setShowTopDivider(true);
        info.addView(used);
        content.addView(info);

        Ui.addSpacer(content, 24);
        RoundedLinearLayout out = Ui.cardGroup(a, dark);
        CardItemView disconnect = Ui.actionRow(a, "Disconnect", null, 0, view -> {
            if (ConnectClient.linked(a)) {
                ConnectClient.update(a, agent.id, false, a::finish);
                return;
            }
            s.agents.remove(agent);
            CloudSync.save(a, s);
            a.finish();
        });
        markDestructive(disconnect, dark);
        out.addView(disconnect);
        content.addView(out);
    }

    private static void setup(CloudAccountActivity a) {
        EditText field = new EditText(a);
        field.setHint("Sync passphrase");
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        new AppDialog(a).setTitle("Share usage with Connect?")
                .setMessage("Connect and authorized agents can read provider names, percentages and reset times for enabled accounts. Pausing stops new uploads. Existing readings remain available.\n\nUse a unique passphrase of at least 20 characters. Save it and enter it on each phone to unlock synced readings. It cannot be recovered.")
                .setView(field).setNegativeButton("Cancel", null)
                .setPositiveButton("Enable sync", (dialog, which) -> {
                    Editable input = field.getText();
                    if (input.length() < 20 || TextUtils.getTrimmedLength(input) < 20) {
                        Toast.makeText(a, "Use at least 20 characters.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    char[] phrase = new char[input.length()];
                    input.getChars(0, input.length(), phrase, 0);
                    input.clear();
                    ConnectClient.startSync(a, phrase, a::render);
                }).show();
    }

    private static void confirmSignOut(CloudAccountActivity a) {
        new AppDialog(a)
                .setTitle("Sign out of Codex Meter?")
                .setMessage(ConnectClient.linked(a)
                        ? "This removes the phone and its local sync key. Keep your passphrase. Shared readings remain available to connected agents."
                        : "This phone stops syncing. Your provider accounts stay signed in here.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out", (dialog, which) -> {
                    if (ConnectClient.linked(a)) {
                        ConnectClient.update(a, null, true, a::render);
                        return;
                    }
                    CloudSync.signOut(a);
                    a.render();
                })
                .show();
    }

    private static void applyAvatar(Context c, CardItemView row, String name) {
        String key = name == null ? "" : name;
        if (avatarBitmap == null || !key.equals(avatarName)) {
            avatarName = key;
            avatarBitmap = avatarBitmap(key, Math.round(120 * c.getResources().getDisplayMetrics().density));
        }
        row.setIcon(new BitmapDrawable(c.getResources(), avatarBitmap));
        row.setIconSize(Ui.dp(c, 44));
        Ui.makeAvatar(row.getIconImageView());
    }

    private static Bitmap avatarBitmap(String name, int px) {
        Bitmap bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        background.setShader(new android.graphics.LinearGradient(0, 0, 0, px, 0xff8e8e93,
                0xff636366, android.graphics.Shader.TileMode.CLAMP));
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, background);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xffffffff);
        text.setTextSize(px * 0.46f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        String initial = name.isEmpty() ? "?"
                : new String(Character.toChars(Character.toUpperCase(name.codePointAt(0))));
        canvas.drawText(initial, px / 2f, px / 2f - (text.descent() + text.ascent()) / 2f, text);
        return bitmap;
    }

    private static void markDestructive(CardItemView row, boolean dark) {
        TextView title = row.findViewById(dev.oneuiproject.oneui.design.R.id.cardview_title);
        if (title != null) {
            title.setTextColor(dark ? 0xFFFF6B5E : 0xFFE5372C);
        }
    }

    private static void addCard(LinearLayout content, View card, Context c, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        if (topDp > 0) {
            params.setMargins(0, Ui.dp(c, topDp), 0, 0);
        }
        content.addView(card, params);
    }

    private static void note(LinearLayout content, Context c, boolean dark, String text) {
        TextView view = Ui.text(c, text, 13, Ui.secondaryText(dark));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6), 0);
        content.addView(view, params);
    }
}
