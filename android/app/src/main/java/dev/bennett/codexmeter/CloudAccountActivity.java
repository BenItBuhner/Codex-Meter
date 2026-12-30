package dev.bennett.codexmeter;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Settings → Codex Meter account: sign-in, synced devices and connected agents. Liquid Glass and
 * Material 3 Expressive draw it from {@link GlassCloudScreens}; One UI draws it from
 * {@link OneUiCloudScreens}.
 */
public final class CloudAccountActivity extends AppCompatActivity {
    static final String EXTRA_PAGE = "cloud_page";
    static final String EXTRA_AGENT = "cloud_agent";

    LinearLayout content;
    boolean dark;
    private String page;
    private String agentId;

    static Intent intent(Context c) {
        return new Intent(c, CloudAccountActivity.class);
    }

    static Intent agents(Context c) {
        return intent(c).putExtra(EXTRA_PAGE, "agents");
    }

    static Intent agent(Context c, String id) {
        return intent(c).putExtra(EXTRA_PAGE, "agent").putExtra(EXTRA_AGENT, id);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(DesignChrome.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        Ui.applySelectedTheme(this);
        super.onCreate(state);
        if (GlassApp.redirect(this)) {
            return;
        }
        dark = Ui.isDark(this);
        page = getIntent().getStringExtra(EXTRA_PAGE);
        agentId = getIntent().getStringExtra(EXTRA_AGENT);
        content = Ui.installPage(this, OneUiCloudScreens.title(this, page, agentId), true).content;
        androidx.swiperefreshlayout.widget.SwipeRefreshLayout refresh =
                findViewById(R.id.dashboard_refresh);
        if (refresh != null) {
            refresh.setEnabled(false);
        }
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content == null) {
            return;
        }
        render();
        ConnectClient.refresh(this, this::render);
        if (!"agents".equals(page) && !"agent".equals(page)) {
            ConnectClient.refreshReadings(this, this::render);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    void render() {
        if (content == null || isFinishing() || isDestroyed()) {
            return;
        }
        OneUiCloudScreens.render(this, page, agentId);
    }
}
