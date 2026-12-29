package dev.bennett.codexmeter;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Settings → Codex Meter account: sign-in, synced devices and connected agents. Liquid Glass and
 * Material 3 Expressive draw it from {@link GlassCloudScreens}; other designs get it in a later stage.
 */
public final class CloudAccountActivity extends AppCompatActivity {
    static final String EXTRA_PAGE = "cloud_page";
    static final String EXTRA_AGENT = "cloud_agent";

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
        finish();
    }
}
