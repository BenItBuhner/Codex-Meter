package androidx.preference;

import androidx.appcompat.util.SeslRoundedCorner;

public final class PreferenceListCorners {
    private PreferenceListCorners() {
    }

    public static void drop(PreferenceFragmentCompat fragment) {
        if (fragment.mListRoundedCorner != null) {
            fragment.mListRoundedCorner.setRoundedCorners(SeslRoundedCorner.ROUNDED_CORNER_NONE);
        }
    }
}
