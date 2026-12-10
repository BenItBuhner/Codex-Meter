package dev.bennett.codexmeter;

import android.content.Context;
import android.content.res.Configuration;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.lang.reflect.Field;

final class ExpressiveSwitch extends MaterialSwitch {
    static final int WIDTH_DP = 52;
    private static final Field SWITCH_WIDTH = switchWidthField();

    ExpressiveSwitch(Context context) {
        super(context);
        fixWidth();
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        fixWidth();
    }

    private void fixWidth() {
        int width = Ui.dp(getContext(), WIDTH_DP);
        setSwitchMinWidth(width);
        if (SWITCH_WIDTH != null) {
            try {
                SWITCH_WIDTH.setInt(this, width);
            } catch (IllegalAccessException ignored) {
            }
        }
        requestLayout();
    }

    private static Field switchWidthField() {
        try {
            Field field = androidx.appcompat.widget.SwitchCompat.class.getDeclaredField("mSwitchWidth");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException missing) {
            return null;
        }
    }
}
