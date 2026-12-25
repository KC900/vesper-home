package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Vesper's own menus and questions in place of Android's dialogs. Keeps the remote's highlight inside while open,
 * goes at once when it hands over to another sheet, and tells its screen when it opens and closes.
 */
final class GlassMenu {
    interface Pick { void onPick(int index); }
    interface Text { void onText(String text); }
    /** What the rows say after OK on {@code index}, for a menu that stays open; null for a row that leaves it. */
    interface Stay { String[] after(int index); }
    /** Search's results for what's typed so far, as the rows to show (at most a handful). */
    interface Finder { List<CharSequence> find(String query); }

    /**
     * The screens whose menus open next to what you hold (1.9.2: Home, All apps, the service page). Without one, and
     * for questions, text fields and menus that come by themselves, a menu is in the middle of a dark screen.
     */
    interface Near {
        /** Whether it may now: not over a playing picture, which would compete with the menu. */
        boolean now();
        /** The corners of {@code item}'s own ring, in px; below 0: half its height. */
        float corner(View item);
        /** How thick that ring is, in px. */
        float ring();
        /** How far inside {@code item} its picture is, in px: the ring lies on that picture's edge ({@link EdgeRing}); 0: on its own. */
        int pad(View item);
    }

    Near near;

    private final Activity act;
    private final FrameLayout host;
    private final Runnable onStateChange;
    private FrameLayout overlay;
    /** The menu on screen stays open while its values change ({@link #showStaying}); null: a pick closes it, as usual. */
    private Stay stay;
    /** Runs once when the dialog on screen goes, however it goes; see {@link #onClose}. */
    private Runnable closeHook;
    private View returnFocus;
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();
    // The text prompt's field, and the window's keyboard mode to put back when the prompt closes (-1: none).
    private EditText promptInput;
    private int savedSoftInput = -1;

    GlassMenu(Activity act, FrameLayout host) {
        this(act, host, null);
    }

    GlassMenu(Activity act, FrameLayout host, Runnable onStateChange) {
        this.act = act;
        this.host = host;
        this.onStateChange = onStateChange;
    }

    boolean isOpen() { return overlay != null; }

    /**
     * Runs {@code r} once when the dialog now on screen goes, whichever way: a pick, Back, a click beside it, or
     * another dialog taking its place. Call it right after showing that dialog.
     */
    void onClose(Runnable r) {
        closeHook = overlay == null ? null : r;
    }

    /** The dialog that just went: its close hook, once. */
    private void closed() {
        Runnable h = closeHook;
        closeHook = null;
        if (h != null) h.run();
    }

    void show(String title, String[] options, final Pick pick) {
        show(title, options, 0, pick);
    }

    /** A menu you open yourself: a film still being looked up doesn't come up over it (1.9.2). Not so for {@link #offer}. */
    void show(String title, String[] options, int initialFocus, final Pick pick) {
        Streaming.dropOpening();
        showInternal(title, null, options, initialFocus, -1, pick);
    }

    /**
     * A menu of values that stays open while they change: only the words change. Closing it and opening it again let
     * Home light up behind it with every OK (1.9.1-beta.7; Kristof, 23 Dec). A row for which {@code changed} gives null
     * closes it, and then {@code leave} runs, as in every other menu.
     */
    void showStaying(String title, String[] options, int initialFocus, Stay changed, final Pick leave) {
        Streaming.dropOpening(); // you open this one yourself too (1.9.2)
        showInternal(title, null, options, initialFocus, -1, leave);
        stay = changed;
    }

    /** A menu whose options each start with a colour dot ({@code colors[i]}, or 0 for none). */
    void showSwatches(String title, String[] options, int[] colors, int initialFocus, final Pick pick) {
        showInternal(title, null, options, initialFocus, -1, colors, pick);
    }

    /**
     * A menu that comes up by itself, not from a press (Home's update notice): the focus starts on
     * {@code initialFocus}, and OK picks nothing until the menu is there to see. A press that began before then
     * (while it faded in, or a button already held) does nothing, so an OK meant for what was behind it never lands
     * on an option (Codex's review of RC4). "There to see" is when its fade-in has really reached the screen, not a
     * fixed time: on a TV slow to draw it, OK waits longer (Codex, RC5). {@code onSeen} runs then, once; not if the
     * menu goes first.
     */
    void offer(String title, String message, String[] options, int initialFocus, final Runnable onSeen, final Pick pick) {
        showInternal(title, message, options, initialFocus, -1, pick);
        if (!(overlay instanceof Overlay)) return;
        final Overlay ov = (Overlay) overlay;
        final long openedAt = android.os.SystemClock.uptimeMillis();
        armedAt = Long.MAX_VALUE; // no OK counts yet
        ov.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (overlay != ov) return; // closed or replaced before it was seen
                long at = seenAt(ov.isShown() && ov.getWindowVisibility() == View.VISIBLE, openedAt,
                        android.os.SystemClock.uptimeMillis(), ov.getAlpha());
                if (at == AWAY) {
                    // Home went away while it faded in: no frame-by-frame wait while it's gone (Android 14 pauses the
                    // fade there, RC5-RC6 review), and not seen; the check goes on when Home is back
                    ov.whenShown = this;
                    return;
                }
                if (at == Long.MAX_VALUE) {
                    ov.postOnAnimation(this); // next frame
                    return;
                }
                armedAt = at;
                if (onSeen != null) onSeen.run();
            }
        });
    }

    /** The least time after an offered menu opens before OK works in it: its fade-in (160 ms) and grow (190 ms), and a little. */
    static final long ARM_MS = 300;
    /** How far an offered menu has faded in when it counts as seen. */
    static final float SEEN_ALPHA = 0.98f;
    /** {@link #seenAt}: the menu isn't on the screen (Home has gone away), so it can't count as seen yet. */
    static final long AWAY = Long.MIN_VALUE;

    /** {@link #armAt}, for a menu that's on the screen ({@code onScreen}); {@link #AWAY} for one that isn't. */
    static long seenAt(boolean onScreen, long openedAt, long now, float alpha) {
        return onScreen ? armAt(openedAt, now, alpha) : AWAY;
    }

    /** Presses that began before this (uptime) pick nothing; 0 for a menu opened by a press (no press began before 0). */
    private long armedAt;

    /**
     * From when OK counts in an offered menu opened at {@code openedAt}, checked on a frame at {@code now} with the
     * menu faded in to {@code alpha}: once it's fully there, and never sooner than {@link #ARM_MS} after it opened.
     * {@code Long.MAX_VALUE}: not yet (check again next frame).
     */
    static long armAt(long openedAt, long now, float alpha) {
        return alpha >= SEEN_ALPHA ? Math.max(openedAt + ARM_MS, now) : Long.MAX_VALUE;
    }

    /** Whether a key is an OK that began too early to count ({@code downTime} before {@code armedAt}). */
    static boolean early(int code, long downTime, long armedAt) {
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_SPACE || code == KeyEvent.KEYCODE_BUTTON_A;
        return ok && downTime < armedAt;
    }

    /** A menu with a short status line under its title; {@code danger} (or -1) is the option shown in red. */
    void show(String title, String message, String[] options, int danger, final Pick pick) {
        showInternal(title, message, options, 0, danger, pick);
    }

    void confirm(String title, String message, String yesLabel, final Runnable onYes) {
        showInternal(title, message, new String[] {yesLabel, Tr.s(R.string.cancel)}, 0, -1, which -> {
            if (which == 0 && onYes != null) onYes.run();
        });
    }

    /** For something that can't be undone: Cancel comes first and has focus, the action is red. */
    void confirmDanger(String title, String message, String yesLabel, final Runnable onYes) {
        showInternal(title, message, new String[] {Tr.s(R.string.cancel), yesLabel}, 0, 1, which -> {
            if (which == 1 && onYes != null) onYes.run();
        });
    }

    private static final int DANGER = 0xFFFF7A72;

    private void showInternal(String title, String message, String[] options, int initialFocus, final int danger, final Pick pick) {
        showInternal(title, message, options, initialFocus, danger, null, pick);
    }

    private void showInternal(String title, String message, String[] options, int initialFocus, final int danger,
                              final int[] swatches, final Pick pick) {
        dismissImmediate(false);
        armedAt = 0; // offer() arms its own after this
        stay = null; // and showStaying() sets its own
        returnFocus = act.getCurrentFocus();
        final View item = near != null && near.now() && !itemGone && TextUtils.isEmpty(message) && danger < 0 ? returnFocus : null;
        blockSiblings();
        final FrameLayout ov = newOverlay();
        final LinearLayout card = newCard();

        if (!TextUtils.isEmpty(title)) {
            TextView tt = V.text(act, title, 14.5f, 700, V.TEXT);
            tt.setMaxLines(2);
            tt.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            tp.bottomMargin = V.dp(TextUtils.isEmpty(message) ? 12 : 6);
            card.addView(tt, tp);
        }

        if (!TextUtils.isEmpty(message)) {
            TextView msg = V.text(act, message, 11.5f, 400, U.alpha(V.TEXT, 0.76f));
            msg.setLineSpacing(V.dpf(2.5f), 1f);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            mp.bottomMargin = V.dp(14);
            card.addView(msg, mp);
        }

        LinearLayout listBox = options.length > 7 ? U.col(act) : card;
        if (listBox != card) {
            listBox.setPadding(V.dp(4), V.dp(3), V.dp(4), V.dp(3));
            listBox.setClipChildren(false);
            listBox.setClipToPadding(false);
        }

        View focusBtn = null;
        final TextView[] rows = new TextView[options.length];
        int wantFocus = Math.max(0, Math.min(options.length - 1, initialFocus));
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            final TextView row = optionRow("", i == danger);
            say(row, options[i], item != null);
            rows[i] = row;
            if (swatches != null && i < swatches.length && swatches[i] != 0) {
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(swatches[i]);
                dot.setStroke(Math.max(1, V.dp(1)), 0x40FFFFFF);
                dot.setSize(V.dp(14), V.dp(14));
                row.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
                row.setCompoundDrawablePadding(V.dp(10));
            }
            row.setOnKeyListener((v, code, ev) ->
                    (ev.getAction() == KeyEvent.ACTION_DOWN
                            && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT))
                            || early(code, ev.getDownTime(), armedAt)); // its press and its release: no pick
            row.setOnClickListener(v -> {
                if (overlay != ov) return; // fading out (Back, or a quick second OK): no second pick (sweep, 21 Dec)
                String[] now = stay == null ? null : stay.after(idx);
                if (now != null) {
                    for (int n = 0; n < rows.length; n++) say(rows[n], now[n], item != null);
                    row.announceForAccessibility(now[idx]); // a screen reader said it when the menu opened again
                    return;
                }
                View prev = returnFocus;
                // Hand focus back before the overlay goes: when the focused button is removed, Android moves
                // focus to the first focusable view on screen (in Settings, the back arrow).
                restoreSiblings();
                if (prev != null && prev.isAttachedToWindow()) prev.requestFocus();
                // Remove synchronously so handing off to DetailsSheet never ghosts or collides
                dismissImmediate(false);
                // its card was filled in again behind this menu: the next one has nothing to stand next to
                itemGone = prev == null || !prev.isAttachedToWindow();
                if (pick != null) pick.onPick(idx);
                itemGone = false;
                // If callback didn't open another modal or move focus, restore focus cleanly
                if (act.getCurrentFocus() == null && prev != null && prev.isAttachedToWindow()) {
                    prev.post(prev::requestFocus);
                }
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            if (i > 0) rp.topMargin = V.dp(7);
            listBox.addView(row, rp);
            if (i == wantFocus || focusBtn == null) focusBtn = row;
        }

        if (listBox != card) {
            ScrollView sv = new ScrollView(act) {
                // Clips its rows at the top and bottom: it doesn't clip its children (nor does the card), so the
                // focused row's glow and zoom reach past its sides, but rows scrolled out of view would otherwise
                // draw over the menu's title. The sides stay open.
                @Override protected void dispatchDraw(Canvas c) {
                    int save = c.save();
                    c.clipRect(getScrollX() - getWidth(), getScrollY(), getScrollX() + 2 * getWidth(), getScrollY() + getHeight());
                    super.dispatchDraw(c);
                    c.restoreToCount(save);
                }
            };
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            sv.setClipToPadding(false);
            sv.addView(listBox, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
            card.addView(sv, new LinearLayout.LayoutParams(U.MATCH, Math.min(V.dp(360), U.H - V.dp(150))));
        }

        int widthDp = TextUtils.isEmpty(message) ? 340 : 410;
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.dp(widthDp), U.WRAP, Gravity.CENTER);
        Spot spot = item == null ? null : new Spot(item, card);
        if (spot != null && spot.fits()) {
            ov.setBackground(null);
            ov.addView(spot, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            cp = new FrameLayout.LayoutParams(V.dp(NEAR_W), U.WRAP, Gravity.TOP | Gravity.START);
            // the next menu of the same item (the sleep timer's, from the gear's): no second fade, or Home would flash
            atOnce = item == goneFrom && android.os.SystemClock.uptimeMillis() - goneAt < 250;
        }
        present(ov, card, cp, focusBtn);
        atOnce = false;
    }

    // ------------------------------------------------------------------ next to its item (1.9.2)

    /** dp: such a menu's width, the gap to its item, and the room it keeps to the top and bottom of the screen. */
    private static final float NEAR_W = 300, NEAR_GAP = 7, NEAR_END = 24;
    /** The rest of the screen at 45% of its light: you still see what a choice does. */
    static final int NEAR_DIM = 0x8C05070C;

    /** What the last menu was about and when it went; whether the one opening now takes its place without a fade. */
    private View goneFrom;
    private long goneAt;
    private boolean atOnce;
    /** While a pick runs: what its menu was about isn't on screen any more, and the focus is just somewhere. */
    private boolean itemGone;

    /**
     * Where a menu of {@code w} by {@code h} goes, next to its item ({@code l, t, r, b}): above it in the lower half
     * of the screen, below it in the upper half, lined up with its left side and inside the margins ({@code side},
     * {@code end}); else on the other side of it; else beside it. Never over the item. {x, y}, or null when it fits
     * nowhere.
     */
    static int[] place(int l, int t, int r, int b, int w, int h, int screenW, int screenH, int side, int end, int gap) {
        if (w > screenW - 2 * side || h > screenH - 2 * end) return null;
        int x = Math.max(side, Math.min(l, screenW - side - w));
        int above = t - gap - h, below = b + gap;
        boolean up = above >= end, down = below + h <= screenH - end, lower = (t + b) / 2 > screenH / 2;
        if (up && (lower || !down)) return new int[] {x, above};
        if (down) return new int[] {x, below};
        int y = Math.max(end, Math.min(lower ? b - h : t, screenH - end - h));
        int right = Math.max(side, r + gap), left = Math.min(l - gap, screenW - side) - w; // an item half off the screen
        if (right + w <= screenW - side) return new int[] {right, y};
        if (left >= side) return new int[] {left, y};
        return null;
    }

    /** An option's label and its value ("Date  ·  On", as SettingsActivity.dot joins them); the value null when it has none. */
    static String[] value(String option) {
        int i = option == null ? -1 : option.lastIndexOf("  \u00b7  ");
        return i <= 0 ? new String[] {option, null} : new String[] {option.substring(0, i), option.substring(i + 5)};
    }

    /** Writes an option in its row: next to its item ({@code apart}) the value stands at the right, else all in one line. */
    private static void say(TextView row, String option, boolean apart) {
        String[] parts = apart ? value(option) : new String[] {option, null};
        boolean two = parts[1] != null;
        row.setText(parts[0]);
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, two ? new Value(row, parts[1]) : null, null);
        row.setCompoundDrawablePadding(two ? V.dp(10) : 0);
        row.setContentDescription(two ? parts[0] + ", " + parts[1] : null);
    }

    /** An option's value, at the right end of its row. */
    private static final class Value extends Drawable {
        private final android.text.TextPaint paint;
        private final String text;

        Value(TextView row, String value) {
            paint = new android.text.TextPaint(row.getPaint());
            paint.setColor(V.accent());
            text = TextUtils.ellipsize(value, paint, V.dp(130), TextUtils.TruncateAt.END).toString();
        }

        @Override public int getIntrinsicWidth() { return (int) Math.ceil(paint.measureText(text)); }
        @Override public int getIntrinsicHeight() { return Math.round(paint.getTextSize()); }
        @Override public void draw(Canvas c) {
            c.drawText(text, getBounds().left, getBounds().exactCenterY() - (paint.ascent() + paint.descent()) / 2f, paint);
        }
        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * The layer behind a menu next to its item: the rest dims, the item stays bright in its own ring. The item itself
     * isn't touched. It has lost the highlight, so it's taken at its size at rest; and it's followed while the menu is
     * there (the pill grows by the date, a row glides to its place), menu and all.
     */
    private final class Spot extends View implements android.view.ViewTreeObserver.OnPreDrawListener {
        private final View item, card;
        private final float corner;
        private final int pad;
        private final RectF box = new RectF();
        private final Rect at = new Rect(), now = new Rect();
        private final Path rest = new Path();
        private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);

        Spot(View item, View card) {
            super(act);
            this.item = item;
            this.card = card;
            corner = near.corner(item);
            pad = near.pad(item);
            dim.setColor(NEAR_DIM);
            ring.setStyle(Paint.Style.STROKE);
        }

        /** Whether the menu fits next to its item; it's put there then. */
        boolean fits() {
            card.measure(MeasureSpec.makeMeasureSpec(V.dp(NEAR_W), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            return find(now) && follow();
        }

        private boolean follow() {
            int[] to = place(now.left, now.top, now.right, now.bottom, V.dp(NEAR_W), card.getMeasuredHeight(), host.getWidth(), host.getHeight(),
                    V.px(V.edge(act)), V.px(NEAR_END), V.dp(NEAR_GAP));
            if (to == null) return false; // grown out of room since: the menu stays where it is
            at.set(now);
            card.setTranslationX(to[0]);
            card.setTranslationY(to[1]);
            invalidate();
            return true;
        }

        /** Where the item is in the host, without the zoom and lift of the highlight. False: it's gone. */
        private boolean find(Rect out) {
            if (!item.isAttachedToWindow() || !item.isShown() || item.getWidth() == 0) return false;
            float x = 0, y = 0;
            for (View v = item; v != host; v = (View) v.getParent()) {
                x += v.getLeft() + (v == item ? 0f : v.getTranslationX());
                y += v.getTop() + (v == item ? 0f : v.getTranslationY());
                if (!(v.getParent() instanceof View)) return false;
                x -= ((View) v.getParent()).getScrollX();
                y -= ((View) v.getParent()).getScrollY();
            }
            out.set(Math.round(x), Math.round(y), Math.round(x) + item.getWidth(), Math.round(y) + item.getHeight());
            return true;
        }

        @Override public boolean onPreDraw() {
            if (overlay != getParent()) return true; // on its way out: it stays as it is
            if (!find(now)) {
                if (!at.isEmpty()) { // the item went (its row was filled again): only the dim is left
                    at.setEmpty();
                    invalidate();
                }
            } else if (!now.equals(at)) {
                follow();
            }
            return true;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(this);
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            rest.reset();
            rest.setFillType(Path.FillType.EVEN_ODD);
            rest.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
            float wide = near.ring(), half = wide / 2f, in = pad > 0 ? V.ringIn(pad) : half; // to the middle of the ring's line
            float r = Math.max(0f, (corner < 0 ? at.height() / 2f : corner) - in);
            box.set(at);
            box.inset(in - half, in - half); // bright up to the ring's outside
            if (!at.isEmpty()) rest.addRoundRect(box, r + half, r + half, Path.Direction.CW);
            c.drawPath(rest, dim);
            box.inset(half, half);
            if (!at.isEmpty()) EdgeRing.draw(c, box, r, wide, pad > 0, V.FOCUS, ring);
        }
    }

    /**
     * A glass text prompt (profile names). The keyboard's Done/Enter saves, Back or Cancel closes. The card sits in
     * the upper half and the window doesn't resize while it's open, so the on-screen keyboard neither covers it nor
     * squeezes the Settings drawer. An empty field doesn't save.
     */
    void prompt(String title, String hint, String initial, String okLabel, final Text cb) {
        dismissImmediate(false);
        returnFocus = act.getCurrentFocus();
        blockSiblings();
        final FrameLayout ov = newOverlay();
        final LinearLayout card = newCard();

        if (!TextUtils.isEmpty(title)) {
            TextView tt = V.text(act, title, 14.5f, 700, V.TEXT);
            tt.setSingleLine(true);
            tt.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            tp.bottomMargin = V.dp(12);
            card.addView(tt, tp);
        }

        final EditText input = newField(hint, initial, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                EditorInfo.IME_ACTION_DONE);
        card.addView(input, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        final boolean[] done = {false};
        final Runnable save = () -> {
            if (done[0] || promptInput != input) return;
            String text = input.getText().toString().trim();
            if (text.isEmpty()) { input.requestFocus(); return; }
            done[0] = true;
            View prev = returnFocus;
            restoreSiblings();
            if (prev != null && prev.isAttachedToWindow()) prev.requestFocus();
            dismissImmediate(false);
            if (cb != null) cb.onText(text);
            if (act.getCurrentFocus() == null && prev != null && prev.isAttachedToWindow()) prev.post(prev::requestFocus);
        };
        input.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enterKey = ev != null && (ev.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    || ev.getKeyCode() == KeyEvent.KEYCODE_NUMPAD_ENTER);
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_NEXT || (enterKey && ev.getAction() == KeyEvent.ACTION_DOWN)) {
                save.run();
                return true;
            }
            return enterKey; // swallow the Enter key-up too, so it can't move focus to Cancel
        });

        TextView ok = optionRow(okLabel, false);
        ok.setOnClickListener(v -> save.run());
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
        op.topMargin = V.dp(14);
        card.addView(ok, op);
        TextView cancel = optionRow(Tr.s(R.string.cancel), false);
        cancel.setOnClickListener(v -> dismiss(true));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
        np.topMargin = V.dp(7);
        card.addView(cancel, np);
        for (View b : new View[] {ok, cancel}) {
            b.setOnKeyListener((v, code, ev) -> ev.getAction() == KeyEvent.ACTION_DOWN
                    && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT));
        }

        holdWindowForKeyboard(input);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.dp(380), U.WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cp.topMargin = V.dp(64);
        present(ov, card, cp, input);
        showKeyboardSoon(input);
    }

    /** The glass text field of the prompt and of search. */
    private EditText newField(String hint, String initial, int inputType, int imeAction) {
        final EditText input = new EditText(act);
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setImeOptions(imeAction | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(13.5f));
        input.setTypeface(V.font(act, 600));
        input.setTextColor(V.TEXT);
        input.setHintTextColor(U.alpha(V.TEXT, 0.42f));
        input.setHint(hint == null ? "" : hint);
        input.setText(initial == null ? "" : initial);
        input.setSelection(input.getText().length());
        input.setPadding(V.dp(14), V.dp(11), V.dp(14), V.dp(11));
        input.setIncludeFontPadding(false);
        final GradientDrawable fieldIdle = V.shape(0x1FFFFFFF, 12, 0);
        fieldIdle.setStroke(Math.max(1, V.dp(0.8f)), 0x33FFFFFF);
        final GradientDrawable fieldFocus = V.shape(0x29FFFFFF, 12, 0);
        fieldFocus.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
        input.setBackground(fieldIdle);
        input.setOnFocusChangeListener((v, has) -> input.setBackground(has ? fieldFocus : fieldIdle));
        return input;
    }

    /** Keep the window as it is while the keyboard is up (no resize of the drawer behind the card). */
    private void holdWindowForKeyboard(EditText input) {
        WindowManager.LayoutParams wl = act.getWindow().getAttributes();
        savedSoftInput = wl.softInputMode;
        act.getWindow().setSoftInputMode((wl.softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE)
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        promptInput = input;
    }

    private void showKeyboardSoon(final EditText input) {
        input.postDelayed(() -> {
            if (promptInput != input || !input.hasFocus()) return;
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        }, 220);
    }

    /** Search's field and results while the search card is open (for a voice result); null otherwise. */
    private EditText searchInput;
    private LinearLayout searchResults;

    /**
     * A search card: a field at the top, live results under it as you type (the keyboard's mic works too), OK on
     * a result closes the card and hands its index to {@code pick}. {@code idle} is the line shown before anything
     * is typed. {@code voice}: the keyboard isn't raised (a voice prompt is about to cover it).
     */
    void search(String title, String hint, final String idle, boolean voice, final Finder finder, final Pick pick) {
        dismissImmediate(false);
        returnFocus = act.getCurrentFocus();
        blockSiblings();
        final FrameLayout ov = newOverlay();
        final LinearLayout card = newCard();

        TextView tt = V.text(act, title, 14.5f, 700, V.TEXT);
        tt.setSingleLine(true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
        tp.bottomMargin = V.dp(12);
        card.addView(tt, tp);

        final EditText input = newField(hint, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                EditorInfo.IME_ACTION_SEARCH);
        card.addView(input, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        final TextView note = V.text(act, idle, 10.5f, 400, U.alpha(V.TEXT, 0.62f));
        note.setPadding(V.dp(4), 0, V.dp(4), 0);
        card.addView(note, U.llp(U.MATCH, U.WRAP, 0, 10, 0, 0));
        final LinearLayout results = U.col(act);
        results.setClipChildren(false);
        results.setClipToPadding(false);
        card.addView(results, U.llp(U.MATCH, U.WRAP, 0, 4, 0, 0));

        final Runnable update = () -> {
            if (searchInput != input) return;
            String q = input.getText().toString().trim();
            List<CharSequence> rows = q.isEmpty() ? new ArrayList<CharSequence>() : finder.find(q);
            results.removeAllViews();
            for (int i = 0; i < rows.size(); i++) {
                final int idx = i;
                TextView row = optionRow("", false);
                row.setText(rows.get(i));
                row.setMaxLines(2);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setPadding(V.dp(14), V.dp(7), V.dp(14), V.dp(7));
                row.setOnKeyListener((v, code, ev) -> ev.getAction() == KeyEvent.ACTION_DOWN
                        && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                        || (code == KeyEvent.KEYCODE_DPAD_DOWN && idx == rows.size() - 1)));
                row.setOnClickListener(v -> {
                    if (overlay != ov) return; // fading out: no second pick
                    View prev = returnFocus;
                    restoreSiblings();
                    if (prev != null && prev.isAttachedToWindow()) prev.requestFocus();
                    dismissImmediate(false);
                    if (pick != null) pick.onPick(idx);
                });
                results.addView(row, U.llp(U.MATCH, U.WRAP, 0, 6, 0, 0));
            }
            String n = q.isEmpty() ? idle : rows.isEmpty() ? Tr.s(R.string.gm_nothing_found, q) : "";
            note.setText(n);
            note.setVisibility(n.isEmpty() ? View.GONE : View.VISIBLE);
        };
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable e) { update.run(); }
        });
        // the keyboard's Search (or Enter): put the keyboard away and go to the first result
        input.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enterKey = ev != null && (ev.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    || ev.getKeyCode() == KeyEvent.KEYCODE_NUMPAD_ENTER);
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_GO || (enterKey && ev.getAction() == KeyEvent.ACTION_DOWN)) {
                InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
                if (results.getChildCount() > 0) results.getChildAt(0).requestFocus();
                return true;
            }
            return enterKey;
        });
        input.setOnKeyListener((v, code, ev) -> ev.getAction() == KeyEvent.ACTION_DOWN
                && code == KeyEvent.KEYCODE_DPAD_DOWN && results.getChildCount() > 0 && results.getChildAt(0).requestFocus());

        holdWindowForKeyboard(input);
        searchInput = input;
        searchResults = results;
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.dp(470), U.WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cp.topMargin = V.dp(36);
        present(ov, card, cp, input);
        if (!voice) showKeyboardSoon(input);
    }

    boolean isSearching() {
        return searchInput != null && isOpen();
    }

    /** Raises the keyboard for the open search card (voice wasn't there, or was cancelled). */
    void searchKeyboard() {
        if (!isSearching()) return;
        searchInput.requestFocus();
        showKeyboardSoon(searchInput);
    }

    /** Puts {@code text} (what was said) in the open search card's field and goes to its first result. */
    boolean searchFor(String text) {
        if (!isSearching()) return false;
        searchInput.setText(text == null ? "" : text); // the results update as it changes
        searchInput.setSelection(searchInput.getText().length());
        if (searchResults != null && searchResults.getChildCount() > 0) searchResults.getChildAt(0).requestFocus();
        return true;
    }

    private void blockSiblings() {
        // Block focus on all sibling views behind the modal so D-pad cannot escape
        blockedSiblings.clear();
        savedFocusability.clear();
        for (int i = 0; i < host.getChildCount(); i++) {
            View ch = host.getChildAt(i);
            if (ch instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) ch;
                blockedSiblings.add(vg);
                savedFocusability.add(vg.getDescendantFocusability());
                vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
        }
    }

    /** The dark layer behind a menu. An offered menu's seen-check waits here while Home is off the screen. */
    static final class Overlay extends FrameLayout {
        /** The seen-check, parked while the menu isn't on the screen: it goes on at the next frame once it is again. */
        Runnable whenShown;

        Overlay(Context c) { super(c); }

        @Override public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            if (!isVisible || whenShown == null) return;
            Runnable check = whenShown;
            whenShown = null;
            postOnAnimation(check);
        }
    }

    private FrameLayout newOverlay() {
        final FrameLayout ov = new Overlay(act);
        ov.setBackgroundColor(0xD605070C); // dark enough that video, subtitles and rows behind don't compete
        ov.setClickable(true);
        ov.setClipChildren(false); // the card's shadow (Crystal, Basalt)
        ov.setOnClickListener(v -> dismiss(true));
        return ov;
    }

    private LinearLayout newCard() {
        final LinearLayout card = U.col(act);
        card.setPadding(V.dp(22), V.dp(18), V.dp(22), V.dp(18));
        card.setClipChildren(false);
        card.setClipToPadding(false);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xF8161B28, 0xF80C0F18});
        cardBg.setCornerRadius(V.dpf(20));
        cardBg.setStroke(Math.max(1, V.dp(1)), 0x45FFFFFF);
        card.setBackground(Finish.panel(card, V.dpf(20), cardBg));
        return card;
    }

    private TextView optionRow(String label, final boolean red) {
        final int ink = red ? DANGER : U.alpha(V.TEXT, 0.86f);
        final TextView row = V.text(act, label, 12.5f, red ? 700 : 600, ink);
        row.setPadding(V.dp(14), V.dp(10), V.dp(14), V.dp(10));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        final GradientDrawable idle = V.shape(red ? 0x1AFF5A5A : 0x14FFFFFF, 12, 0);
        idle.setStroke(Math.max(1, V.dp(0.8f)), red ? 0x59FF6B6B : 0x24FFFFFF);
        row.setBackground(idle);
        row.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(12));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                row.setBackground(foc);
                row.setTextColor(red ? DANGER : V.TEXT);
            } else {
                row.setBackground(idle);
                row.setTextColor(ink);
            }
            row.animate().scaleX(has ? 1.025f : 1f).scaleY(has ? 1.025f : 1f).setDuration(V.FOCUS_MS).start();
        });
        return row;
    }

    private void present(FrameLayout ov, View card, FrameLayout.LayoutParams cp, View focusBtn) {
        ov.addView(card, cp);
        overlay = ov;
        // Raised views (the Settings drawer floats at 16dp) draw above later siblings, so lift the overlay
        // just above the highest one; no outline, so it casts no shadow.
        float top = 0f;
        for (int i = 0; i < host.getChildCount(); i++) top = Math.max(top, host.getChildAt(i).getZ());
        ov.setOutlineProvider(null);
        ov.setTranslationZ(top + 1f);
        host.addView(ov, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        ov.bringToFront();

        if (!atOnce) {
            ov.setAlpha(0f);
            card.setScaleX(0.94f);
            card.setScaleY(0.94f);
            ov.animate().alpha(1f).setDuration(160).start();
            card.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }

        if (onStateChange != null) onStateChange.run();
        if (focusBtn != null) {
            final View ff = focusBtn;
            ff.post(ff::requestFocus);
        }
    }

    boolean handleBack() {
        if (!isOpen()) return false;
        dismiss(true);
        return true;
    }

    void dismiss(boolean restoreFocus) {
        if (overlay == null) return;
        final FrameLayout ov = overlay;
        overlay = null;
        closePrompt();
        restoreSiblings();
        ov.animate().cancel();
        ov.animate().alpha(0f).setDuration(130).withEndAction(() -> {
            if (ov.getParent() == host) host.removeView(ov);
        }).start();
        restoreFocusIfNeeded(restoreFocus);
        closed();
        if (onStateChange != null) onStateChange.run();
    }

    void dismissImmediate(boolean restoreFocus) {
        if (overlay == null) return;
        goneFrom = returnFocus;
        goneAt = android.os.SystemClock.uptimeMillis();
        final FrameLayout ov = overlay;
        overlay = null;
        closePrompt();
        restoreSiblings();
        ov.animate().cancel();
        if (ov.getParent() == host) host.removeView(ov);
        restoreFocusIfNeeded(restoreFocus);
        closed();
        if (onStateChange != null) onStateChange.run();
    }

    /** Hides the keyboard and gives the window its keyboard mode back after a text prompt. */
    private void closePrompt() {
        searchInput = null;
        searchResults = null;
        if (promptInput != null) {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(promptInput.getWindowToken(), 0);
            promptInput = null;
        }
        if (savedSoftInput != -1) {
            act.getWindow().setSoftInputMode(savedSoftInput);
            savedSoftInput = -1;
        }
    }

    private void restoreSiblings() {
        for (int i = 0; i < blockedSiblings.size(); i++) {
            blockedSiblings.get(i).setDescendantFocusability(savedFocusability.get(i));
        }
        blockedSiblings.clear();
        savedFocusability.clear();
    }

    private void restoreFocusIfNeeded(boolean restoreFocus) {
        if (restoreFocus && returnFocus != null) {
            final View rf = returnFocus;
            returnFocus = null;
            rf.post(rf::requestFocus);
        } else {
            returnFocus = null;
        }
    }
}
