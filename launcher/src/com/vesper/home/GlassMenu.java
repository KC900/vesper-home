package com.vesper.home;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Sleek floating Liquid Glass context menu & confirmation modal replacing stock Android
 * AlertDialogs. Traps D-pad focus cleanly while open, removes synchronously when handing off
 * to another modal, and notifies the host on open/close so Atmosphere can pause/resume.
 */
final class GlassMenu {
    interface Pick { void onPick(int index); }

    private final Activity act;
    private final FrameLayout host;
    private final Runnable onStateChange;
    private FrameLayout overlay;
    private View returnFocus;
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();

    GlassMenu(Activity act, FrameLayout host) {
        this(act, host, null);
    }

    GlassMenu(Activity act, FrameLayout host, Runnable onStateChange) {
        this.act = act;
        this.host = host;
        this.onStateChange = onStateChange;
    }

    boolean isOpen() { return overlay != null; }

    void show(String title, String[] options, final Pick pick) {
        showInternal(title, null, options, 0, -1, pick);
    }

    void show(String title, String[] options, int initialFocus, final Pick pick) {
        showInternal(title, null, options, initialFocus, -1, pick);
    }

    /** A menu with a short status line under its title; {@code danger} (or -1) is the option shown in red. */
    void show(String title, String message, String[] options, int danger, final Pick pick) {
        showInternal(title, message, options, 0, danger, pick);
    }

    void confirm(String title, String message, String yesLabel, final Runnable onYes) {
        showInternal(title, message, new String[] {yesLabel, "Cancel"}, 0, -1, which -> {
            if (which == 0 && onYes != null) onYes.run();
        });
    }

    /** For something that can't be undone: Cancel comes first and has focus, the action is red. */
    void confirmDanger(String title, String message, String yesLabel, final Runnable onYes) {
        showInternal(title, message, new String[] {"Cancel", yesLabel}, 0, 1, which -> {
            if (which == 1 && onYes != null) onYes.run();
        });
    }

    private static final int DANGER = 0xFFFF7A72;

    private void showInternal(String title, String message, String[] options, int initialFocus, final int danger, final Pick pick) {
        dismissImmediate(false);
        returnFocus = act.getCurrentFocus();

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

        final FrameLayout ov = new FrameLayout(act);
        ov.setBackgroundColor(0xD605070C); // dark enough that video, subtitles and rows behind don't compete
        ov.setClickable(true);
        ov.setOnClickListener(v -> dismiss(true));

        final LinearLayout card = U.col(act);
        card.setPadding(V.dp(22), V.dp(18), V.dp(22), V.dp(18));
        card.setClipChildren(false);
        card.setClipToPadding(false);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xF8161B28, 0xF80C0F18});
        cardBg.setCornerRadius(V.dpf(20));
        cardBg.setStroke(Math.max(1, V.dp(1)), 0x45FFFFFF);
        card.setBackground(cardBg);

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
        int wantFocus = Math.max(0, Math.min(options.length - 1, initialFocus));
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            final boolean red = i == danger;
            final int ink = red ? DANGER : U.alpha(V.TEXT, 0.86f);
            final TextView row = V.text(act, options[i], 12.5f, red ? 700 : 600, ink);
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
            row.setOnKeyListener((v, code, ev) ->
                    ev.getAction() == KeyEvent.ACTION_DOWN
                            && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT));
            row.setOnClickListener(v -> {
                View prev = returnFocus;
                // Hand focus back before the overlay goes: when the focused button is removed, Android moves
                // focus to the first focusable view on screen (in Settings, the back arrow).
                restoreSiblings();
                if (prev != null && prev.isAttachedToWindow()) prev.requestFocus();
                // Remove synchronously so handing off to DetailsSheet never ghosts or collides
                dismissImmediate(false);
                if (pick != null) pick.onPick(idx);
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
            ScrollView sv = new ScrollView(act);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            sv.setClipToPadding(false);
            sv.addView(listBox, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
            card.addView(sv, new LinearLayout.LayoutParams(U.MATCH, V.dp(360)));
        }

        int widthDp = TextUtils.isEmpty(message) ? 340 : 410;
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.dp(widthDp), U.WRAP, Gravity.CENTER);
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

        ov.setAlpha(0f);
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        ov.animate().alpha(1f).setDuration(160).start();
        card.animate().scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(new DecelerateInterpolator(1.6f)).start();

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
        restoreSiblings();
        ov.animate().cancel();
        ov.animate().alpha(0f).setDuration(130).withEndAction(() -> {
            if (ov.getParent() == host) host.removeView(ov);
        }).start();
        restoreFocusIfNeeded(restoreFocus);
        if (onStateChange != null) onStateChange.run();
    }

    void dismissImmediate(boolean restoreFocus) {
        if (overlay == null) return;
        final FrameLayout ov = overlay;
        overlay = null;
        restoreSiblings();
        ov.animate().cancel();
        if (ov.getParent() == host) host.removeView(ov);
        restoreFocusIfNeeded(restoreFocus);
        if (onStateChange != null) onStateChange.run();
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
