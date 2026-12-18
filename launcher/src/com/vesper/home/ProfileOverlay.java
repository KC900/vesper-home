package com.vesper.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen Liquid Glass "Who's watching?" picker for Home (Option A quick switch) and optional
 * TV wake/boot picker (Option B, off by default). On wake it waits for a choice (OK on the highlighted profile, or
 * Back, keeps the current one): the box wakes long before the TV shows a picture (a Philips TV took ~20 s), and
 * apps can't tell when it does, so a countdown ran out before anyone saw the picker.
 */
final class ProfileOverlay {
    interface Listener {
        void onSelected(Profiles.Profile profile, boolean changed);
        void onManage();
        void onAdd();
        void onClosed();
    }

    private final Activity act;
    private final FrameLayout host;
    private final Listener listener;
    private FrameLayout scrim;
    private boolean open;
    private String activeName = "";
    // Home's views behind the picker, focus-blocked while it's open (as GlassMenu does) so the D-pad can't leave it.
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();
    ProfileOverlay(Activity act, FrameLayout host, Listener listener) {
        this.act = act;
        this.host = host;
        this.listener = listener;
    }

    boolean isOpen() { return open; }

    void show(boolean isWakeMode) {
        dismissInternal(false);
        List<Profiles.Profile> list = Profiles.list(act);
        if (list.isEmpty()) return;
        Profiles.Profile active = Profiles.active(act);
        activeName = active == null ? list.get(0).name : active.name;

        scrim = new FrameLayout(act) {
            @Override public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    dismiss();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        scrim.setBackgroundColor(0xEB070A12);
        scrim.setClickable(true);
        scrim.setFocusable(false);
        scrim.setAlpha(0f);
        scrim.addView(new DuskGlow(act), new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        LinearLayout center = U.col(act);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setClipChildren(false);
        center.setClipToPadding(false);

        TextView title = V.text(act, Tr.s(R.string.po_title), 28, 700, V.TEXT);
        title.setLetterSpacing(-0.02f);
        title.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xAA000000);
        center.addView(title, lp(U.WRAP, U.WRAP, 0, 0, 0, 8));

        TextView sub = V.text(act, Tr.s(R.string.po_sub),
                11.5f, 400, U.alpha(V.TEXT, 0.62f));
        center.addView(sub, lp(U.WRAP, U.WRAP, 0, 0, 0, 28));

        LinearLayout row = U.row(act);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        row.setClipToPadding(false);

        View focusMe = null;
        int cardGap = V.dp(V.still(18));
        View firstCard = null, lastCard = null;
        for (int i = 0; i < list.size(); i++) {
            final Profiles.Profile p = list.get(i);
            final boolean isActive = active != null && p.id.equals(active.id);
            View card = buildProfileCard(p, isActive, () -> {
                boolean changed = !isActive && Profiles.switchTo(act, p.id);
                dismissInternal(false);
                if (listener != null) listener.onSelected(p, changed);
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            if (i > 0) cp.leftMargin = cardGap;
            row.addView(card, cp);
            if (firstCard == null) firstCard = card;
            lastCard = card;
            if (isActive) focusMe = card;
        }

        if (list.size() < Profiles.MAX_PROFILES) {
            View addCard = buildAddCard(() -> {
                dismissInternal(false);
                if (listener != null) listener.onAdd();
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            cp.leftMargin = cardGap;
            row.addView(addCard, cp);
            lastCard = addCard;
        }

        if (firstCard != null) {
            firstCard.setId(View.generateViewId());
            firstCard.setNextFocusLeftId(firstCard.getId());
        }
        if (lastCard != null) {
            if (lastCard != firstCard) lastCard.setId(View.generateViewId());
            lastCard.setNextFocusRightId(lastCard.getId());
        }
        center.addView(row, lp(U.WRAP, U.WRAP, 0, 0, 0, 28));

        // Manage profiles pill
        final TextView manageBtn = V.text(act, Tr.s(R.string.po_manage), 11.5f, 600, U.alpha(V.TEXT, 0.85f));
        manageBtn.setPadding(V.dp(18), V.dp(9), V.dp(18), V.dp(9));
        manageBtn.setFocusable(true);
        manageBtn.setFocusableInTouchMode(true);
        final GradientDrawable idlePill = V.shape(0x18FFFFFF, 20, 0x33FFFFFF);
        final GradientDrawable focPill = V.shape(V.TEXT, 20, 0);
        manageBtn.setBackground(idlePill);
        manageBtn.setOnFocusChangeListener((v, has) -> {
            manageBtn.setBackground(has ? focPill : idlePill);
            manageBtn.setTextColor(has ? V.INK : U.alpha(V.TEXT, 0.85f));
            manageBtn.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(V.FOCUS_MS).start();
        });
        manageBtn.setOnClickListener(v -> {
            dismissInternal(false);
            if (listener != null) listener.onManage();
        });
        manageBtn.setId(View.generateViewId());
        manageBtn.setNextFocusLeftId(manageBtn.getId());
        manageBtn.setNextFocusRightId(manageBtn.getId());
        manageBtn.setNextFocusDownId(manageBtn.getId());
        center.addView(manageBtn, lp(U.WRAP, U.WRAP, 0, 0, 0, 0));

        if (isWakeMode) {
            TextView hint = V.text(act, Tr.s(R.string.po_back_continue, activeName), 10.5f, 500, U.alpha(V.TEXT, 0.55f));
            center.addView(hint, lp(U.WRAP, U.WRAP, 0, 16, 0, 0));
        }

        scrim.addView(center, U.flp(U.WRAP, U.WRAP, Gravity.CENTER));
        V.unclipAll(center);
        blockSiblings();
        // Above anything raised on Home (elevation draws over later children), as GlassMenu does.
        float topZ = 0f;
        for (int i = 0; i < host.getChildCount(); i++) topZ = Math.max(topZ, host.getChildAt(i).getZ());
        scrim.setOutlineProvider(null);
        scrim.setTranslationZ(topZ + 2f);
        host.addView(scrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        scrim.bringToFront();
        open = true;
        scrim.animate().alpha(1f).setDuration(180).start();

        final View target = focusMe != null ? focusMe : firstCard;
        if (target != null) target.post(target::requestFocus);
    }

    // Every card has the same three slots (avatar, name, status), so a row of cards lines up whichever is active.
    private static final int AV_SIZE = 84, RING_PAD = 4, STATUS_H = 15, CARD_W = 116;

    private View buildProfileCard(Profiles.Profile p, boolean active, Runnable onClick) {
        final LinearLayout col = cardColumn();
        col.setContentDescription(active ? Tr.s(R.string.po_active_desc, p.name) : p.name);

        final GradientDrawable idleRing = V.shape(0x00000000, 99, 0x26FFFFFF);
        final GradientDrawable focusRing = focusRing(0x18FFFFFF);
        AvatarArt.AvatarView av = new AvatarArt.AvatarView(act);
        av.bind(act, p);
        final FrameLayout ring = cardOrb(col, av, idleRing, active);

        final TextView name = V.text(act, p.name, 13.5f, 700, U.alpha(V.TEXT, 0.88f));
        name.setSingleLine(true);
        name.setMaxWidth(V.dp(V.still(CARD_W))); // six long names still fit side by side at Large
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(name, lp(U.WRAP, U.WRAP, 0, 0, 0, 0)); // wrap, so the column centres it under the avatar
        statusSlot(col, active ? Tr.s(R.string.prof_active) : "");

        col.setOnFocusChangeListener((v, has) -> {
            ring.setBackground(has ? focusRing : idleRing);
            name.setTextColor(has ? V.TEXT : U.alpha(V.TEXT, 0.84f));
            col.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(V.FOCUS_MS).start();
        });
        col.setOnClickListener(v -> onClick.run());
        return col;
    }

    private View buildAddCard(Runnable onClick) {
        final LinearLayout col = cardColumn();
        col.setContentDescription(Tr.s(R.string.set_profiles_add));

        final GradientDrawable idleRing = V.shape(0x12FFFFFF, 99, 0x33FFFFFF);
        final GradientDrawable focusRing = focusRing(0x28FFFFFF);
        TextView plus = V.text(act, "+", 34, 400, U.alpha(V.TEXT, 0.80f));
        plus.setGravity(Gravity.CENTER);
        final FrameLayout ring = cardOrb(col, plus, idleRing, false);

        final TextView label = V.text(act, Tr.s(R.string.set_profiles_add), 13.5f, 600, U.alpha(V.TEXT, 0.72f));
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(label, lp(U.WRAP, U.WRAP, 0, 0, 0, 0));
        statusSlot(col, "");

        col.setOnFocusChangeListener((v, has) -> {
            ring.setBackground(has ? focusRing : idleRing);
            label.setTextColor(has ? V.TEXT : U.alpha(V.TEXT, 0.72f));
            col.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(V.FOCUS_MS).start();
        });
        col.setOnClickListener(v -> onClick.run());
        return col;
    }

    private LinearLayout cardColumn() {
        LinearLayout col = U.col(act);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setFocusable(true);
        col.setFocusableInTouchMode(true);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(V.dp(8), V.dp(8), V.dp(8), V.dp(8));
        return col;
    }

    /** Focus is a bright white ring on any card and any theme; the accent is kept for the active badge. */
    private static GradientDrawable focusRing(int fill) {
        GradientDrawable d = V.shape(fill, 99, 0xFFFFFFFF);
        d.setStroke(V.dp(2.5f), 0xFFFFFFFF);
        return d;
    }

    /** The round slot: a ring around {@code content}, and the active check badge on its edge (no layout space). */
    private FrameLayout cardOrb(LinearLayout col, View content, GradientDrawable idleRing, boolean active) {
        int avSize = V.dp(AV_SIZE), ringPad = V.dp(RING_PAD), orbSize = avSize + ringPad * 2;
        FrameLayout orb = new FrameLayout(act);
        orb.setClipChildren(false);
        orb.setClipToPadding(false);
        FrameLayout ring = new FrameLayout(act);
        ring.setPadding(ringPad, ringPad, ringPad, ringPad);
        ring.setBackground(idleRing);
        ring.addView(content, new FrameLayout.LayoutParams(avSize, avSize, Gravity.CENTER));
        orb.addView(ring, new FrameLayout.LayoutParams(orbSize, orbSize));
        if (active) {
            int b = V.dp(22);
            orb.addView(new ActiveBadge(act), new FrameLayout.LayoutParams(b, b, Gravity.BOTTOM | Gravity.END));
        }
        col.addView(orb, lp(orbSize, orbSize, 0, 0, 0, 10));
        return ring;
    }

    /** Same height on every card, "Active" or blank: a missing line made the active card taller and lifted it. */
    private void statusSlot(LinearLayout col, String text) {
        TextView status = V.text(act, text, 9.5f, 600, V.accent());
        status.setSingleLine(true);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(status, lp(U.WRAP, V.dp(STATUS_H), 0, 3, 0, 0));
    }

    /** Vesper's evening light: a faint, still amber glow rising from below the picker. Drawn once per size. */
    private static final class DuskGlow extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        DuskGlow(Activity a) {
            super(a);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (w <= 0 || h <= 0) return;
            paint.setShader(new android.graphics.RadialGradient(w / 2f, h * 1.12f, Math.max(w, h) * 0.62f,
                    new int[] {0x2EB77A42, 0x14B77A42, 0x00B77A42}, new float[] {0f, 0.55f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            c.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }

    /** A small accent disc with a dark check and a dark rim that separates it from the avatar. */
    private static final class ActiveBadge extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path check = new android.graphics.Path();

        ActiveBadge(Activity a) {
            super(a);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the card says "active profile"
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float s = Math.min(getWidth(), getHeight()), r = s / 2f, rim = s * 0.13f;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0xFF0C0E18);
            c.drawCircle(r, r, r, paint);
            paint.setColor(V.accent() | 0xFF000000);
            c.drawCircle(r, r, r - rim, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.10f);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setColor(0xFF141319);
            check.reset();
            check.moveTo(s * 0.32f, s * 0.52f);
            check.lineTo(s * 0.45f, s * 0.64f);
            check.lineTo(s * 0.69f, s * 0.38f);
            c.drawPath(check, paint);
        }
    }

    boolean handleBack() {
        if (!open) return false;
        dismiss();
        return true;
    }

    void dismiss() {
        dismissInternal(true);
    }

    private void blockSiblings() {
        restoreSiblings();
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

    private void restoreSiblings() {
        for (int i = 0; i < blockedSiblings.size(); i++) {
            blockedSiblings.get(i).setDescendantFocusability(savedFocusability.get(i));
        }
        blockedSiblings.clear();
        savedFocusability.clear();
    }

    private void dismissInternal(boolean notifyClosed) {
        // Unblock Home first (as GlassMenu does), so focus can land back on Home when the picker's view goes.
        restoreSiblings();
        if (scrim != null) {
            ViewGroup parent = (ViewGroup) scrim.getParent();
            if (parent != null) parent.removeView(scrim);
            scrim = null;
        }
        boolean wasOpen = open;
        open = false;
        if (wasOpen && notifyClosed && listener != null) listener.onClosed();
    }

    private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }
}
