package dev.bennett.codexmeter;

import dev.bennett.codexmeter.SamsungLockWidgetSupport;

public final class SamsungLockDialsSquareWidget extends SamsungLockWidgetProvider {
    @Override
    protected SamsungLockWidgetSupport.Shape shape() {
        return SamsungLockWidgetSupport.Shape.SQUARE;
    }

    @Override
    protected SamsungLockWidgetSupport.Style style() {
        return SamsungLockWidgetSupport.Style.DIALS;
    }
}
