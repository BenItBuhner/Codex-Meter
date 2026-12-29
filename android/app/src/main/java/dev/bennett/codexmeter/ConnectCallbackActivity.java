package dev.bennett.codexmeter;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class ConnectCallbackActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!Intent.ACTION_VIEW.equals(getIntent().getAction()) || !ConnectClient.hasPending(this)) {
            finish();
            return;
        }
        ConnectClient.finish(this, getIntent().getData());
    }
}
