package dev.bennett.codexmeter;

import com.benitbuhner.glasse.core.Clock;
import com.benitbuhner.glasse.core.Ticker;
import com.benitbuhner.glasse.core.Timers;
import com.benitbuhner.glasse.ui.Meter;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;

final class GlassLoop {
    private static GlassLoop front;

    private final Function0<Unit> wake;
    private final Function1<? super Double, Unit> schedule;
    private final Function1<? super Boolean, Unit> meter;

    private GlassLoop() {
        this.wake = Ticker.onWake;
        this.schedule = Timers.onSchedule;
        this.meter = Meter.onToggle;
    }

    static GlassLoop of() {
        GlassLoop loop = new GlassLoop();
        front = loop;
        return loop;
    }

    void claim() {
        front = this;
        install();
    }

    void release() {
        if (front == this) {
            front = null;
            return;
        }
        if (front != null) {
            front.install();
        }
    }

    private void install() {
        if (this.wake == null) {
            return;
        }
        Ticker.onWake = this.wake;
        Timers.onSchedule = this.schedule;
        Meter.onToggle = this.meter;
        Double next = Timers.nextDue();
        if (next != null && this.schedule != null) {
            this.schedule.invoke(Math.max(0.0, next - Clock.now()));
        }
        if (Ticker.active()) {
            this.wake.invoke();
        }
    }

    static boolean inFront(GlassLoop loop) {
        return front == loop;
    }
}
