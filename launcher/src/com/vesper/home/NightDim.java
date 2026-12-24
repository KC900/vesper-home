package com.vesper.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Map;
import java.util.TimeZone;
import java.util.WeakHashMap;

/**
 * Night dim (1.9.1, part 6f of the build brief): one plain dark layer over the whole window, switched on from the
 * gear's menu, until the next sunrise (Kristof, 22 Dec: "Yes, until morning"). Opening an app doesn't end it. It is
 * stored as the moment it ends, for this TV only: not per profile, not a setting, and never in a backup.
 */
final class NightDim {
    private NightDim() {}

    /** Black at about a quarter. */
    static final int ALPHA = 64;
    static final int FADE_MS = 400;
    /** Where Evening mode has no sunrise from the weather: half past seven (V.eveningNow's own default). */
    static final int RISE_DEFAULT_MIN = 7 * 60 + 30;

    /**
     * When Night dim switched on at {@code now} ends: the next sunrise, the one Evening mode goes by
     * ({@code riseMin}, minutes after midnight). Before the sunrise that's today's, after it tomorrow's.
     */
    static long end(long now, int riseMin, TimeZone tz) {
        int rise = riseMin >= 0 && riseMin < 24 * 60 ? riseMin : RISE_DEFAULT_MIN;
        Calendar c = Calendar.getInstance(tz == null ? TimeZone.getDefault() : tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, rise / 60);
        c.set(Calendar.MINUTE, rise % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    /** The furthest away a next sunrise can be: a day, the hour the clocks change, and a little. */
    static final long MOST_MS = 26 * 3600_000L;

    /** On while its end is still to come. An end further away than a next sunrise can be: the TV's clock was wrong. */
    static boolean on(long now, long until) {
        return until > now && until - now <= MOST_MS;
    }

    /**
     * Whether it's on now; once its morning has come, its stored end goes. One too far away stays stored: a TV stick
     * that starts up has an old time until the internet gives it the right one, and it's on again then.
     */
    static boolean on(SharedPreferences p) {
        long until = p.getLong(U.P_NIGHT_DIM, 0);
        if (on(System.currentTimeMillis(), until)) return true;
        if (until != 0 && until <= System.currentTimeMillis()) p.edit().remove(U.P_NIGHT_DIM).apply();
        return false;
    }

    /** From the gear's menu: on until the next sunrise, or off. */
    static void toggle(SharedPreferences p) {
        long now = System.currentTimeMillis();
        if (on(p)) p.edit().remove(U.P_NIGHT_DIM).apply();
        else p.edit().putLong(U.P_NIGHT_DIM, end(now, p.getInt("sun_rise_min", RISE_DEFAULT_MIN), TimeZone.getDefault())).apply();
    }

    private static final Map<View, ColorDrawable> LAYERS = new WeakHashMap<>();
    private static final Map<View, ValueAnimator> FADES = new WeakHashMap<>();

    /**
     * The layer over {@code a}'s whole window, as the stored value says: drawn over the window's own drawing, so over
     * every sheet, menu and Ambient that comes later, and it takes no highlight and no touch. A window that opens
     * while it's on is dark from its first frame. Off, nothing is drawn.
     */
    static void apply(Activity a, boolean reduced) {
        apply(a, reduced, false);
    }

    /**
     * The same; {@code showing}: the window is on screen already and it may be switched on just now (the gear's menu,
     * the minute tick), so it fades in. It always fades out. With Reduced motion it's there, or gone, at once.
     */
    static void apply(Activity a, boolean reduced, boolean showing) {
        if (a == null || a.getWindow() == null) return;
        apply(a.getWindow().getDecorView(), reduced, showing);
        U.MAIN.removeCallbacks(MORNING);
        if (on(U.prefs(a))) U.MAIN.postDelayed(MORNING, LOOK_MS);
    }

    /** How often a window that stays in front is looked at. */
    static final long LOOK_MS = 60_000L;

    /**
     * It ends in the morning on every page that's on the screen, also one that stays open: only Home hears each
     * minute go by. Rests while none is dark and on the screen; the next page that comes to the front starts it again.
     */
    private static final Runnable MORNING = NightDim::morning;

    private static void morning() {
        boolean dark = false;
        for (View decor : new ArrayList<>(LAYERS.keySet())) {
            if (decor == null || decor.getWindowVisibility() != View.VISIBLE) continue;
            SharedPreferences p = U.prefs(decor.getContext());
            apply(decor, p.getBoolean(U.P_REDUCED_MOTION, false), true);
            dark |= on(p);
        }
        if (dark) U.MAIN.postDelayed(MORNING, LOOK_MS);
    }

    private static void apply(final View decor, boolean reduced, boolean showing) {
        boolean on = on(U.prefs(decor.getContext()));
        ColorDrawable layer = LAYERS.get(decor);
        if (layer == null) {
            if (!on) return;
            final ColorDrawable d = new ColorDrawable(Color.BLACK);
            d.setAlpha(showing ? 0 : ALPHA);
            d.setBounds(0, 0, decor.getWidth(), decor.getHeight());
            decor.getOverlay().add(d);
            decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> d.setBounds(0, 0, r - l, b - t));
            LAYERS.put(decor, d);
            layer = d;
        }
        final ColorDrawable d = layer;
        int to = on ? ALPHA : 0;
        ValueAnimator was = FADES.remove(decor);
        if (was != null) was.cancel();
        if (reduced || d.getAlpha() == to) {
            d.setAlpha(to);
            return;
        }
        ValueAnimator fade = ValueAnimator.ofInt(d.getAlpha(), to).setDuration(FADE_MS);
        fade.addUpdateListener(an -> d.setAlpha((int) an.getAnimatedValue()));
        FADES.put(decor, fade);
        fade.start();
    }
}
