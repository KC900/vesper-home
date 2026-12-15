package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.View;

import java.util.Calendar;
import java.util.Random;

/**
 * Lightweight Canvas ambient atmosphere layer inspired by Nuvio Arc, upgraded with live Open-Meteo
 * weather sync and seasonal Special Days. It moves particles by the time that actually passed, so motion
 * stays even when a frame comes late or is skipped. Zero per-frame allocations; it fades out (never
 * freezes mid-air) under full-screen sheets and stops when Home goes to the background. It draws on every
 * screen refresh where the TV keeps up; less often on a low-memory TV or a 4K screen, while Home moves, and
 * when frames come late (see {@link Pace}).
 */
final class AtmosphereView extends View {
    // Preference values for U.P_ATMOSPHERE
    static final int MODE_OFF = 0;
    static final int MODE_LIVE_WEATHER = 1;
    static final int MODE_SPECIAL_DAYS = 2;
    static final int MODE_CHRISTMAS = 3;
    static final int MODE_STORM = 4;
    static final int MODE_COSY = 5;
    static final int MODE_CINEMA = 6;
    static final int MODE_AUTUMN = 7;

    // Resolved visual effects
    static final int EFF_NONE = 0;
    static final int EFF_RAIN = 1;
    static final int EFF_SNOW = 2;
    static final int EFF_STORM = 3;
    static final int EFF_COSY = 4;
    static final int EFF_CINEMA = 5;
    static final int EFF_AUTUMN = 6;
    static final int EFF_NEWYEAR = 7;
    static final int EFF_SAKURA = 8;

    private static final int MAX_P = 84;
    /** Particle speeds are tuned per 1/30 s; each frame moves them by the real time passed in those units. */
    private static final float TICK_NS = 1_000_000_000f / 30f;

    private final float[] px = new float[MAX_P];
    private final float[] py = new float[MAX_P];
    private final float[] vx = new float[MAX_P];
    private final float[] vy = new float[MAX_P];
    private final float[] rad = new float[MAX_P];
    private final float[] alpha = new float[MAX_P];
    private final float[] phase = new float[MAX_P];
    private final int[] tone = new int[MAX_P];

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rng = new Random();

    private int effect = EFF_NONE;
    private int count = 0;
    private boolean paused = true;
    private boolean running = false;
    private boolean animationsAllowed = true;
    private int viewW, viewH;

    // Soft distant lightning pulse for Storm
    private long nextFlashAt;
    private long flashStartAt;

    private long lastFrameNs;

    /** How lightly it draws: every refresh, about 30 a second, or about 20 a second with half the particles. */
    static final int FULL = 0, HALF = 1, LEAN = 2;
    /** While Home moves (rows scrolling after a D-pad press), about 15 frames a second, so the scroll gets the time. */
    private static final long REST_MS = 450;

    private final Pace pace = new Pace();
    private boolean lowRam;
    private long restUntilMs;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            if (!running) return;
            Choreographer.getInstance().postFrameCallback(this);
            boolean resting = android.os.SystemClock.uptimeMillis() < restUntilMs;
            int level = pace.frame(frameTimeNanos, resting);
            if (!Pace.due(frameTimeNanos, lastFrameNs, level, resting)) return; // not this refresh
            if (lastFrameNs != 0) {
                // A long stall (or the first frame back) moves at most three ticks so nothing jumps.
                float f = Math.min(3f, (frameTimeNanos - lastFrameNs) / TICK_NS);
                if (f > 0f) { step(f); invalidate(); }
            }
            lastFrameNs = frameTimeNanos;
        }
    };

    /**
     * Watches whether the screen keeps up. Over each 2 s, when at least a quarter of the frames came late (the main
     * thread missed the display's refresh), it draws one level lighter, until it starts again (Home back on screen,
     * another effect). A stall of several frames (Home building a row) isn't counted: that isn't the particles.
     * Plain Java, so the host checks can run it.
     */
    static final class Pace {
        static final long WINDOW_NS = 2_000_000_000L;
        /** Least time between drawn frames at each level (a little under 2 and 3 refreshes at 60 Hz). */
        private static final long[] GAP_NS = {0L, 1_000_000_000L / 32, 1_000_000_000L / 21};
        private static final long REST_GAP_NS = 1_000_000_000L / 16;

        /** The display's time between refreshes. */
        long periodNs = 16_666_667L;
        private long lastNs, windowStartNs;
        private int frames, late, level;

        void reset(int base) {
            level = Math.max(FULL, Math.min(LEAN, base));
            lastNs = 0;
            windowStartNs = 0;
            frames = 0;
            late = 0;
        }

        int level() {
            return level;
        }

        /** A refresh at {@code now}; the level to draw at. */
        int frame(long now) {
            return frame(now, false);
        }

        /**
         * A refresh at {@code now}, while Home moves ({@code resting}) or not; the level to draw at. Frames that come
         * late while Home moves are Home's own work (building a row, scrolling), not the particles', so they don't count.
         */
        int frame(long now, boolean resting) {
            if (lastNs != 0 && !resting) {
                long d = now - lastNs;
                if (d > 0 && d <= periodNs * 4) {
                    frames++;
                    if (d * 2 > periodNs * 3) late++;
                }
            }
            lastNs = now;
            if (windowStartNs == 0) {
                windowStartNs = now;
            } else if (now - windowStartNs >= WINDOW_NS) {
                if (frames >= 20 && late * 4 >= frames && level < LEAN) level++;
                frames = 0;
                late = 0;
                windowStartNs = now;
            }
            return level;
        }

        /** The least time between drawn frames: the level's, or longer while Home moves. */
        static long gapNs(int level, boolean resting) {
            long g = GAP_NS[Math.max(FULL, Math.min(LEAN, level))];
            return resting ? Math.max(g, REST_GAP_NS) : g;
        }

        /** Whether to draw at the refresh {@code now}, the last drawn at {@code lastDrawnNs} (0: none yet). */
        static boolean due(long now, long lastDrawnNs, int level, boolean resting) {
            return lastDrawnNs == 0 || now - lastDrawnNs >= gapNs(level, resting);
        }
    }

    /** Where it starts: about 30 frames a second on a low-memory TV or a 4K screen, else every refresh. */
    private int baseLevel() {
        return lowRam || viewW >= 2560 ? HALF : FULL;
    }

    /** A low-memory TV: fewer particles, drawn less often. Set before the first effect. */
    void setLowRam(boolean low) {
        if (lowRam == low) return;
        lowRam = low;
        if (effect != EFF_NONE) seed();
        pace.reset(baseLevel());
    }

    /** Home is moving (a D-pad press): draw less often for a moment. */
    void rest() {
        restUntilMs = android.os.SystemClock.uptimeMillis() + REST_MS; // not the wall clock: a clock correction can't stretch it
    }

    /** The particles that move and are drawn: half of them at the lightest level. */
    private int shown() {
        return pace.level() >= LEAN ? (count + 1) / 2 : count;
    }

    AtmosphereView(Context c) {
        super(c);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setAlpha(0f); // starts paused; the first resume fades it in
        checkAnimScale();
    }

    private void checkAnimScale() {
        try {
            float sc = Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            animationsAllowed = sc > 0.01f;
        } catch (Throwable ignored) {
            animationsAllowed = true;
        }
    }

    /** Maps saved preference + live Open-Meteo WMO code into the active visual effect. */
    static int resolveEffect(int mode, int weatherCode, boolean hasWeather, boolean isDay) {
        switch (mode) {
            case MODE_LIVE_WEATHER:
                if (!hasWeather) return EFF_NONE;
                if (weatherCode >= 95) return EFF_STORM;
                if ((weatherCode >= 71 && weatherCode <= 77) || weatherCode == 85 || weatherCode == 86) return EFF_SNOW;
                if ((weatherCode >= 51 && weatherCode <= 67) || (weatherCode >= 80 && weatherCode <= 82)) return EFF_RAIN;
                if (weatherCode == 45 || weatherCode == 48 || !isDay) return EFF_CINEMA;
                return EFF_NONE;
            case MODE_SPECIAL_DAYS:
                return seasonalEffect();
            case MODE_CHRISTMAS:
                return EFF_SNOW;
            case MODE_STORM:
                return EFF_STORM;
            case MODE_COSY:
                return EFF_COSY;
            case MODE_CINEMA:
                return EFF_CINEMA;
            case MODE_AUTUMN:
                return EFF_AUTUMN;
            default:
                return EFF_NONE;
        }
    }

    private static int seasonalEffect() {
        Calendar cal = Calendar.getInstance();
        int m = cal.get(Calendar.MONTH) + 1; // 1..12
        int d = cal.get(Calendar.DAY_OF_MONTH);
        if ((m == 12 && d == 31) || (m == 1 && d <= 2)) return EFF_NEWYEAR;
        if (m == 12) return EFF_SNOW;
        if (m == 10 || (m == 11 && d <= 15)) return EFF_AUTUMN;
        if ((m == 3 && d >= 20) || m == 4 || (m == 5 && d <= 10)) return EFF_SAKURA;
        return EFF_NONE;
    }

    /** Optional understated holiday greeting for the top-left glass capsule. */
    static String specialGreeting(int mode) {
        if (mode == MODE_CHRISTMAS) return Tr.s(R.string.at_christmas);
        if (mode != MODE_SPECIAL_DAYS) return null;
        Calendar cal = Calendar.getInstance();
        int m = cal.get(Calendar.MONTH) + 1;
        int d = cal.get(Calendar.DAY_OF_MONTH);
        if ((m == 12 && d == 31) || (m == 1 && d <= 2)) return Tr.s(R.string.at_new_year);
        if (m == 12 && d >= 24 && d <= 26) return Tr.s(R.string.at_christmas);
        if (m == 12 && d >= 18) return Tr.s(R.string.at_holidays);
        if (m == 2 && d == 14) return Tr.s(R.string.at_valentine);
        if (m == 10 && d == 31) return Tr.s(R.string.at_halloween);
        return null;
    }

    static boolean hasSnowRim(int eff) { return eff == EFF_SNOW; }

    void setEffect(int eff) {
        if (this.effect == eff) {
            updateLoop();
            return;
        }
        this.effect = eff;
        checkAnimScale();
        seed();
        pace.reset(baseLevel());
        setVisibility(eff == EFF_NONE ? GONE : VISIBLE);
        updateLoop();
        invalidate();
    }

    /** Pausing fades the particles out while they keep moving; resuming fades them back in. */
    void setPaused(boolean p) { setPaused(p, true); }

    /** {@code fade} false hides or shows at once, for when Home is not on screen anyway. */
    void setPaused(boolean p, boolean fade) {
        if (this.paused == p) return;
        this.paused = p;
        animate().cancel();
        if (p) {
            if (!fade || getVisibility() != VISIBLE) { setAlpha(0f); updateLoop(); return; }
            animate().alpha(0f).setDuration(280).withEndAction(this::updateLoop).start();
        } else {
            updateLoop();
            if (!fade) setAlpha(1f);
            else animate().alpha(1f).setDuration(700).start();
        }
    }

    private void updateLoop() {
        // Still visible while fading out, so it keeps moving until it is gone.
        boolean shouldRun = (!paused || getAlpha() > 0.01f) && effect != EFF_NONE && animationsAllowed && isAttachedToWindow();
        if (shouldRun && !running) {
            running = true;
            lastFrameNs = 0;
            readRefreshRate(); // the TV may have switched rate (to a film's and back) since Home was attached
            pace.reset(baseLevel()); // Home is back: as light as it starts
            Choreographer.getInstance().removeFrameCallback(frame);
            Choreographer.getInstance().postFrameCallback(frame);
        } else if (!shouldRun && running) {
            running = false;
            Choreographer.getInstance().removeFrameCallback(frame);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        readRefreshRate();
        updateLoop();
    }

    /** How often the screen refreshes now, for {@link Pace}: a frame later than one and a half of these is late. */
    private void readRefreshRate() {
        try {
            android.view.Display d = getDisplay();
            float hz = d == null ? 0f : d.getRefreshRate();
            if (hz > 10f) pace.periodNs = (long) (1_000_000_000d / hz);
        } catch (Throwable ignored) {}
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(frame);
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w;
        viewH = h;
        if (effect != EFF_NONE) seed();
        pace.reset(baseLevel()); // a 4K screen is known from here
    }

    private void seed() {
        int w = viewW > 0 ? viewW : U.W;
        int h = viewH > 0 ? viewH : U.H;
        float k = U.k;
        switch (effect) {
            case EFF_RAIN:    count = 56; break;
            case EFF_STORM:   count = 78; break;
            case EFF_SNOW:    count = 48; break;
            case EFF_COSY:    count = 32; break;
            case EFF_CINEMA:  count = 28; break;
            case EFF_AUTUMN:  count = 24; break;
            case EFF_NEWYEAR: count = 36; break;
            case EFF_SAKURA:  count = 28; break;
            default:          count = 0;  break;
        }
        if (lowRam) count = count * 2 / 3;
        nextFlashAt = System.currentTimeMillis() + 3600 + rng.nextInt(4500);
        flashStartAt = 0;

        for (int i = 0; i < count; i++) {
            px[i] = rng.nextFloat() * w;
            py[i] = rng.nextFloat() * h;
            phase[i] = rng.nextFloat() * 6.283f;
            switch (effect) {
                case EFF_RAIN:
                    vx[i] = -2.2f * k;
                    vy[i] = (10f + rng.nextFloat() * 6f) * k;
                    rad[i] = (0.7f + rng.nextFloat() * 0.5f) * k;
                    alpha[i] = 0.14f + rng.nextFloat() * 0.22f;
                    tone[i] = 0xFFD2E8FF;
                    break;
                case EFF_STORM:
                    vx[i] = -3.6f * k;
                    vy[i] = (14f + rng.nextFloat() * 7f) * k;
                    rad[i] = (0.75f + rng.nextFloat() * 0.55f) * k;
                    alpha[i] = 0.16f + rng.nextFloat() * 0.26f;
                    tone[i] = 0xFFC6DEFF;
                    break;
                case EFF_SNOW:
                    vx[i] = (rng.nextFloat() - 0.5f) * 0.6f * k;
                    vy[i] = (0.75f + rng.nextFloat() * 1.35f) * k;
                    rad[i] = (1.2f + rng.nextFloat() * 2.4f) * k;
                    alpha[i] = 0.24f + rng.nextFloat() * 0.48f;
                    tone[i] = 0xFFF4F9FF;
                    break;
                case EFF_COSY:
                    vx[i] = (rng.nextFloat() - 0.5f) * 0.35f * k;
                    vy[i] = -(0.55f + rng.nextFloat() * 1.15f) * k;
                    rad[i] = (1.6f + rng.nextFloat() * 2.8f) * k;
                    alpha[i] = 0.22f + rng.nextFloat() * 0.42f;
                    tone[i] = rng.nextBoolean() ? 0xFFFFB266 : 0xFFFF8642;
                    break;
                case EFF_CINEMA:
                    vx[i] = (rng.nextFloat() - 0.5f) * 0.35f * k;
                    vy[i] = (rng.nextFloat() - 0.5f) * 0.22f * k;
                    rad[i] = (0.9f + rng.nextFloat() * 1.7f) * k;
                    alpha[i] = 0.10f + rng.nextFloat() * 0.20f;
                    tone[i] = 0xFFFFF4DC;
                    break;
                case EFF_AUTUMN:
                    vx[i] = (0.5f + rng.nextFloat() * 0.9f) * k;
                    vy[i] = (0.85f + rng.nextFloat() * 1.1f) * k;
                    rad[i] = (3.2f + rng.nextFloat() * 2.6f) * k;
                    alpha[i] = 0.28f + rng.nextFloat() * 0.34f;
                    int r = rng.nextInt(3);
                    tone[i] = r == 0 ? 0xFFE38B3A : (r == 1 ? 0xFFC95A2E : 0xFFE6B64E);
                    break;
                case EFF_NEWYEAR:
                    vx[i] = (rng.nextFloat() - 0.5f) * 0.4f * k;
                    vy[i] = -(0.6f + rng.nextFloat() * 1.2f) * k;
                    rad[i] = (1.1f + rng.nextFloat() * 1.9f) * k;
                    alpha[i] = 0.24f + rng.nextFloat() * 0.46f;
                    tone[i] = rng.nextBoolean() ? 0xFFFFE599 : 0xFFFFC966;
                    break;
                case EFF_SAKURA:
                    vx[i] = (0.4f + rng.nextFloat() * 0.8f) * k;
                    vy[i] = (0.7f + rng.nextFloat() * 0.9f) * k;
                    rad[i] = (2.6f + rng.nextFloat() * 2.0f) * k;
                    alpha[i] = 0.26f + rng.nextFloat() * 0.36f;
                    tone[i] = rng.nextBoolean() ? 0xFFFFC7D9 : 0xFFFFE2EC;
                    break;
            }
        }
    }

    /** Moves everything by {@code f} ticks of 1/30 s. */
    private void step(float f) {
        int w = viewW > 0 ? viewW : U.W;
        int h = viewH > 0 ? viewH : U.H;
        float k = U.k;
        long now = System.currentTimeMillis();
        if (effect == EFF_STORM && now >= nextFlashAt) {
            flashStartAt = now;
            nextFlashAt = now + 4500 + rng.nextInt(6500);
        }

        final int n = shown();
        for (int i = 0; i < n; i++) {
            phase[i] += 0.045f * f;
            float sway = (effect == EFF_SNOW || effect == EFF_COSY || effect == EFF_AUTUMN
                    || effect == EFF_SAKURA || effect == EFF_NEWYEAR)
                    ? (float) Math.sin(phase[i]) * 0.55f * k : 0f;
            px[i] += (vx[i] + sway) * f;
            py[i] += vy[i] * f;

            if (py[i] > h + 16 * k) {
                py[i] = -14 * k;
                px[i] = rng.nextFloat() * (w + 120 * k);
            } else if (py[i] < -16 * k) {
                py[i] = h + 12 * k;
                px[i] = rng.nextFloat() * w;
            }
            if (px[i] < -20 * k) px[i] = w + 16 * k;
            else if (px[i] > w + 20 * k) px[i] = -16 * k;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (effect == EFF_NONE || count == 0) return;

        // Soft distant lightning pulse for Storm
        if (effect == EFF_STORM && flashStartAt > 0) {
            long dt = System.currentTimeMillis() - flashStartAt;
            int flashAlpha = 0;
            if (dt < 90) flashAlpha = 34;
            else if (dt >= 150 && dt < 240) flashAlpha = 20;
            if (flashAlpha > 0) {
                canvas.drawARGB(flashAlpha, 188, 214, 255);
            }
        }

        final int n = shown();
        for (int i = 0; i < n; i++) {
            int base = tone[i];
            int a = Math.max(0, Math.min(255, Math.round(alpha[i] * 255f)));
            if (effect == EFF_NEWYEAR) {
                float tw = 0.55f + 0.45f * (float) Math.sin(phase[i] * 2.2f);
                a = Math.round(a * tw);
            }
            if (effect == EFF_RAIN || effect == EFF_STORM) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(rad[i]);
                paint.setColor((base & 0x00FFFFFF) | (a << 24));
                canvas.drawLine(px[i], py[i], px[i] + vx[i] * 1.9f, py[i] + vy[i] * 1.6f, paint);
            } else if (effect == EFF_COSY || effect == EFF_NEWYEAR) {
                paint.setStyle(Paint.Style.FILL);
                // Soft outer halo + crisp core (zero RadialGradient allocations)
                int haloA = Math.round(a * 0.24f);
                paint.setColor((base & 0x00FFFFFF) | (haloA << 24));
                canvas.drawCircle(px[i], py[i], rad[i] * 2.8f, paint);
                paint.setColor((base & 0x00FFFFFF) | (a << 24));
                canvas.drawCircle(px[i], py[i], rad[i], paint);
            } else if (effect == EFF_AUTUMN || effect == EFF_SAKURA) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor((base & 0x00FFFFFF) | (a << 24));
                canvas.save();
                canvas.translate(px[i], py[i]);
                canvas.rotate((float) Math.toDegrees(phase[i]) * 0.65f);
                float r = rad[i];
                canvas.drawOval(-r, -r * 0.52f, r, r * 0.52f, paint);
                canvas.restore();
            } else {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor((base & 0x00FFFFFF) | (a << 24));
                canvas.drawCircle(px[i], py[i], rad[i], paint);
            }
        }
    }
}
