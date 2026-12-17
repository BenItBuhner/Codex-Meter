package dev.bennett.codexmeter;

import android.app.Activity;
import android.os.Build;
import android.animation.TimeInterpolator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import com.google.android.material.button.MaterialButton;
import java.util.HashMap;
import java.util.Map;

final class ExpressiveMotion {
    private static final PathInterpolator EMPHASIZED_ACCELERATE =
            new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);

    static final Spring FAST_SPATIAL = new Spring(800f, 0.6f);
    static final Spring DEFAULT_SPATIAL = new Spring(380f, 0.8f);
    static final Spring SLOW_SPATIAL = new Spring(200f, 0.8f);
    static final Spring DEFAULT_EFFECTS = new Spring(1600f, 1f);

    private static final float PRESSED_SCALE = 0.96f;
    private static final long STAGGER_MS = 35;
    private static final int STAGGER_MAX = 8;

    private static final Map<String, Float> SHOWN_FRACTIONS = new HashMap<>();

    private ExpressiveMotion() {
    }

    static final class Spring implements TimeInterpolator {
        final float stiffness;
        final float damping;
        private final double omega;
        private final long duration;

        Spring(float stiffness, float damping) {
            this.stiffness = stiffness;
            this.damping = damping;
            this.omega = Math.sqrt(stiffness);
            this.duration = Math.round(1000.0 * Math.log(1000.0) / (damping * this.omega));
        }

        long duration() {
            return this.duration;
        }

        double at(double seconds) {
            double zw = this.damping * this.omega;
            double decay = Math.exp(-zw * seconds);
            if (this.damping < 1f) {
                double wd = this.omega * Math.sqrt(1 - this.damping * this.damping);
                return 1 - decay * (Math.cos(wd * seconds) + zw / wd * Math.sin(wd * seconds));
            }
            return 1 - decay * (1 + this.omega * seconds);
        }

        @Override
        public float getInterpolation(float input) {
            if (input >= 1f) {
                return 1f;
            }
            return (float) at(input * this.duration / 1000.0);
        }
    }

    static void sharedAxis(Activity activity) {
        if (Build.VERSION.SDK_INT < 34 || ReducedMotion.isRequested(activity)) {
            return;
        }
        activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN,
                R.anim.m3_axis_open_enter, R.anim.m3_axis_open_exit);
        activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.m3_axis_close_enter, R.anim.m3_axis_close_exit);
    }

    static void fadeThrough(View view) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (ReducedMotion.isRequested(view.getContext())) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setPivotX(view.getWidth() / 2f);
        view.setPivotY(0f);
        view.setAlpha(0f);
        view.setScaleX(0.92f);
        view.setScaleY(0.92f);
        view.animate().scaleX(1f).scaleY(1f).setStartDelay(40)
                .setDuration(DEFAULT_SPATIAL.duration()).setInterpolator(DEFAULT_SPATIAL).start();
        fadeIn(view, 40);
    }

    private static void fadeIn(View view, long delay) {
        android.animation.ObjectAnimator fade = android.animation.ObjectAnimator.ofFloat(view, View.ALPHA, 1f);
        fade.setStartDelay(delay);
        fade.setDuration(DEFAULT_EFFECTS.duration());
        fade.setInterpolator(DEFAULT_EFFECTS);
        fade.start();
    }

    static void staggerIn(ViewGroup list) {
        if (list == null) {
            return;
        }
        boolean instant = ReducedMotion.isRequested(list.getContext());
        float rise = Ui.dp(list.getContext(), 48);
        int shown = 0;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            child.animate().cancel();
            if (instant) {
                child.setAlpha(1f);
                child.setTranslationY(0f);
                continue;
            }
            long delay = STAGGER_MS * Math.min(shown, STAGGER_MAX);
            shown++;
            child.setAlpha(0f);
            child.setTranslationY(rise);
            child.animate().translationY(0f).setStartDelay(delay)
                    .setDuration(DEFAULT_SPATIAL.duration()).setInterpolator(DEFAULT_SPATIAL).start();
            fadeIn(child, delay);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    static void pressable(View view) {
        if (view == null) {
            return;
        }
        float[] rest = {-1f};
        view.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    press(v, true, rest);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    press(v, false, rest);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private static void press(View v, boolean down, float[] rest) {
        if (!v.isEnabled() || ReducedMotion.isRequested(v.getContext())) {
            return;
        }
        float scale = down ? PRESSED_SCALE : 1f;
        Spring spring = FAST_SPATIAL;
        v.animate().scaleX(scale).scaleY(scale).setStartDelay(0).setDuration(spring.duration())
                .setInterpolator(spring).start();
        if (v instanceof MaterialButton) {
            MaterialButton button = (MaterialButton) v;
            if (rest[0] < 0) {
                rest[0] = button.getCornerRadius();
            }
            float from = button.getCornerRadius();
            float to = down ? rest[0] / 3f : rest[0];
            android.animation.ValueAnimator morph = android.animation.ValueAnimator.ofFloat(from, to);
            morph.setDuration(spring.duration());
            morph.setInterpolator(spring);
            morph.addUpdateListener(a -> button.setCornerRadius(
                    Math.max(0, Math.round((float) a.getAnimatedValue()))));
            Object old = button.getTag(R.id.expressive_press_morph);
            if (old instanceof android.animation.Animator) {
                ((android.animation.Animator) old).cancel();
            }
            button.setTag(R.id.expressive_press_morph, morph);
            morph.start();
        }
    }

    static void fill(ExpressiveWave bar, String key, double fraction) {
        fill(bar, bar::setFraction, key, fraction);
    }

    /** {@link #fill} for the One UI wave card behind {@code host}. */
    static void fill(View host, WaveFillDrawable wave, String key, double fraction) {
        fill(host, wave::setFraction, key, fraction);
    }

    private static void fill(View bar, java.util.function.DoubleConsumer set, String key, double fraction) {
        float to = (float) Math.max(0, Math.min(1, fraction));
        Float last = key == null ? null : SHOWN_FRACTIONS.get(key);
        if (key != null) {
            SHOWN_FRACTIONS.put(key, to);
        }
        float from = last != null ? last : 0f;
        if (ReducedMotion.isRequested(bar.getContext()) || from == to) {
            set.accept(to);
            return;
        }
        set.accept(from);
        android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(from, to);
        anim.setStartDelay(120);
        anim.setDuration(SLOW_SPATIAL.duration());
        anim.setInterpolator(SLOW_SPATIAL);
        anim.addUpdateListener(a -> set.accept((float) a.getAnimatedValue()));
        anim.start();
    }

    static void morphTabs(ViewGroup scene) {
        if (scene == null || ReducedMotion.isRequested(scene.getContext())
                || !scene.isLaidOut()) {
            return;
        }
        android.transition.ChangeBounds bounds = new android.transition.ChangeBounds();
        bounds.setDuration(DEFAULT_SPATIAL.duration());
        bounds.setInterpolator(DEFAULT_SPATIAL);
        android.transition.TransitionManager.beginDelayedTransition(scene, bounds);
    }

    static void slideToolbar(View toolbar, boolean show) {
        if (toolbar == null) {
            return;
        }
        toolbar.animate().cancel();
        float away = toolbar.getHeight() + bottomMargin(toolbar) + Ui.dp(toolbar.getContext(), 24);
        boolean instant = ReducedMotion.isRequested(toolbar.getContext());
        if (!show) {
            if (toolbar.getVisibility() != View.VISIBLE) {
                return;
            }
            if (instant) {
                toolbar.setVisibility(View.GONE);
                return;
            }
            toolbar.animate().translationY(away).setDuration(200).setInterpolator(EMPHASIZED_ACCELERATE)
                    .withEndAction(() -> {
                        toolbar.setVisibility(View.GONE);
                        toolbar.setTranslationY(0f);
                    }).start();
            return;
        }
        if (toolbar.getVisibility() != View.VISIBLE || instant) {
            toolbar.setTranslationY(0f);
            return;
        }
        toolbar.setTranslationY(away);
        toolbar.animate().translationY(0f).setDuration(DEFAULT_SPATIAL.duration())
                .setInterpolator(DEFAULT_SPATIAL).start();
    }

    private static int bottomMargin(View view) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        return params instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) params).bottomMargin : 0;
    }
}
