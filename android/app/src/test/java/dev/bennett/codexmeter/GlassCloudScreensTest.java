package dev.bennett.codexmeter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public final class GlassCloudScreensTest {
    @Test public void pendingPortraitIsSharedAndLateResultsCannotUndoSignOut() {
        GlassCloudScreens.Portrait portrait = new GlassCloudScreens.Portrait();
        org.junit.Assert.assertTrue(portrait.request("A", 180, 0));
        assertFalse(portrait.request("A", 180, 0));
        org.junit.Assert.assertTrue(portrait.request(null, 180, 0));
        assertFalse(portrait.complete(1, new byte[] {1}));
        org.junit.Assert.assertTrue(portrait.complete(2, new byte[] {2}));
        assertFalse(portrait.request(null, 180, 0));
        org.junit.Assert.assertTrue(portrait.request(null, 240, 0));
    }

    @Test public void rebuildingPagesReusesEncodedImagesUntilThePortraitChanges() {
        Context app = RuntimeEnvironment.getApplication();
        GlassCloudScreens screen = new GlassCloudScreens();
        CloudSync.State state = new CloudSync.State();
        byte[] logo = screen.portrait(app, state);
        assertNotNull(logo);
        assertSame(logo, screen.portrait(app, state));

        state.signedIn = true;
        state.name = "Alex";
        byte[] avatar = screen.portrait(app, state);
        assertNotNull(avatar);
        assertNotSame(logo, avatar);
        state.name = "Avery";
        assertSame(avatar, screen.portrait(app, state));
        state.name = "Blair";
        byte[] changed = screen.portrait(app, state);
        assertNotSame(avatar, changed);
        state.signedIn = false;
        assertNotSame(changed, screen.portrait(app, state));
    }

    @Test public void previewTracksSavesAndSignOutWithoutSharingMutableWriterState() {
        Context app = RuntimeEnvironment.getApplication();
        CloudSync.Preview preview = new CloudSync.Preview();
        CloudSync.State state = new CloudSync.State();
        state.signedIn = true;
        state.name = "Alex";
        CloudSync.save(app, state);
        CloudSync.State first = preview.read(app);
        assertSame(first, preview.read(app));
        CloudSync.State edit = CloudSync.load(app);
        edit.name = "Blair";
        assertEquals("Alex", preview.read(app).name);
        CloudSync.save(app, edit);
        assertEquals("Blair", preview.read(app).name);
        CloudSync.signOut(app);
        assertFalse(preview.read(app).signedIn);
    }
}
