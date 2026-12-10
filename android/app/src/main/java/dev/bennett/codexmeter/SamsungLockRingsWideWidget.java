package dev.bennett.codexmeter;

import dev.bennett.codexmeter.SamsungLockWidgetSupport;

public final class SamsungLockRingsWideWidget extends SamsungLockWidgetProvider {
    @Override
    protected SamsungLockWidgetSupport.Shape shape() {
        return SamsungLockWidgetSupport.Shape.WIDE;
    }

    @Override
    protected SamsungLockWidgetSupport.Style style() {
        return SamsungLockWidgetSupport.Style.RINGS;
    }
}
