package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import android.content.Context;
import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class ModelSpeedCacheTest {
    @Test public void dashboardReusesWorkerResultAndInvalidatesOnTimeOrBodyChange() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        SharedPreferences prefs = app.getSharedPreferences("model_speed", Context.MODE_PRIVATE);
        String body = "{\"data\":{\"id\":\"sample\",\"name\":\"First\"}}";
        ModelSpeed worker = ModelSpeedStore.cachedSpeed("sample", body, 10L);
        prefs.edit().putString("body_sample", body).putLong("fetched_sample", 10L).apply();
        assertSame(worker, ModelSpeedStore.load(app, "sample"));

        prefs.edit().putLong("fetched_sample", 20L).apply();
        ModelSpeed newer = ModelSpeedStore.load(app, "sample");
        assertEquals(20L, newer.fetchedAtMillis);
        assertSame(newer, ModelSpeedStore.load(app, "sample"));
        prefs.edit().putString("body_sample", body.replace("First", "Second")).apply();
        assertEquals("Second", ModelSpeedStore.load(app, "sample").modelName);
        prefs.edit().putString("body_sample", "broken").apply();
        assertNull(ModelSpeedStore.load(app, "sample"));
    }
}
