package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A short message in Vesper's own style (1.9.2): a small dark pill with Vesper's star, in place of Android's grey
 * bubble. Settings had one already, in its help bar; Home, All apps, the service page and the TV guide now use the
 * same. Android's own still speaks where Vesper isn't in front or is about to leave: the sleep timer, the Home button,
 * the updater, "Opening in…" and Safe mode.
 */
final class Say {
    /** Home's lines of text at the bottom, in whose place the message comes; they step aside meanwhile. */
    interface Lines { View[] sayLines(); }

    private static final String TAG = "say";
    private static final float BOTTOM = 30;

    private Say() {}

    /** How long a message stays: {@code duration} is Android's own Toast.LENGTH_SHORT or LENGTH_LONG. */
    static long time(int duration) {
        return duration == Toast.LENGTH_LONG ? 4000 : 2500;
    }

    /**
     * The message's top on a screen {@code screenH} high: around the middle of the line it stands in for
     * ({@code lineTop}, {@code lineH}; -1: there is none), never lower than {@code margin} from the bottom.
     */
    static int top(int lineTop, int lineH, int pillH, int screenH, int margin) {
        int lowest = screenH - margin - pillH;
        boolean there = lineH > 0 && lineTop >= 0 && lineTop + lineH <= screenH;
        return Math.max(0, there ? Math.min(lineTop + (lineH - pillH) / 2, screenH - pillH) : lowest);
    }

    /** Says {@code msg} over {@code c}'s screen; a new message takes the place of the one before. */
    static void show(Context c, CharSequence msg, int duration) {
        if (TextUtils.isEmpty(msg)) return;
        Activity a = c instanceof Activity ? (Activity) c : null;
        FrameLayout over = a == null || a.isFinishing() || a.isDestroyed() || !a.hasWindowFocus() ? null : (FrameLayout) a.findViewById(android.R.id.content);
        if (over == null || over.getHeight() == 0) { // not in front: Android's own, which outlives this screen
            Toast.makeText(c.getApplicationContext(), msg, duration).show();
            return;
        }
        Pill pill = in(over);
        if (pill == null) {
            pill = new Pill(a);
            pill.setTag(TAG);
            over.addView(pill, new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        }
        pill.text.setMaxWidth(over.getWidth() - 2 * V.px(V.edge(a)));
        pill.text.setText(msg);
        pill.measure(View.MeasureSpec.makeMeasureSpec(over.getWidth(), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        View[] lines = a instanceof Lines ? ((Lines) a).sayLines() : new View[0];
        int lineTop = -1, lineH = 0;
        int[] at = new int[2];
        over.getLocationInWindow(at);
        int overTop = at[1];
        for (View l : lines) {
            if (l == null || !l.isShown() || l.getHeight() == 0) continue;
            l.getLocationInWindow(at);
            lineTop = at[1] - overTop;
            lineH = l.getHeight();
        }
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) pill.getLayoutParams();
        p.topMargin = top(lineTop, lineH, pill.getMeasuredHeight(), over.getHeight(), V.px(BOTTOM));
        pill.setLayoutParams(p);
        pill.say(msg, duration, lines);
    }

    private static Pill in(FrameLayout over) {
        for (int i = 0; i < over.getChildCount(); i++) if (TAG.equals(over.getChildAt(i).getTag())) return (Pill) over.getChildAt(i);
        return null;
    }

    /** Home steps aside for Ambient or Settings: a message still up goes with it. */
    static void hush(Activity a) {
        FrameLayout over = a.findViewById(android.R.id.content);
        Pill pill = over == null ? null : in(over);
        if (pill != null) pill.hide();
    }

    /** The pill itself: Vesper's star and up to two lines. Settings keeps one in its help bar. */
    static final class Pill extends LinearLayout {
        final TextView text;
        private View[] aside = new View[0];
        private final Runnable hide = this::hide;

        Pill(Context c) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(V.dp(11), V.dp(6), V.dp(13), V.dp(6));
            setBackground(V.shape(0xF0141925, 10, 0x40FFFFFF));
            Icon star = new Icon(c, Icon.VESPER_STAR);
            star.setColor(V.accent());
            addView(star, U.llp(V.dp(11), V.dp(11), 0, 0, 7, 0));
            text = V.text(c, "", 10f, 600, V.TEXT);
            text.setMaxLines(2);
            text.setEllipsize(TextUtils.TruncateAt.END);
            addView(text, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
            setAlpha(0f);
            setVisibility(INVISIBLE);
        }

        /** Shows {@code msg} for as long as Android would; {@code lines} (null: none there) fade out meanwhile. */
        void say(CharSequence msg, int duration, View... lines) {
            text.setText(msg);
            for (View v : aside) if (v != null) { v.animate().cancel(); v.setAlpha(1f); } // the ones of the message before
            aside = lines;
            for (View v : aside) if (v != null) { v.animate().cancel(); v.animate().alpha(0f).setDuration(120).start(); }
            animate().cancel();
            setVisibility(VISIBLE);
            animate().alpha(1f).setDuration(160).start();
            announceForAccessibility(msg); // read aloud, as Android's own is
            U.MAIN.removeCallbacks(hide);
            U.MAIN.postDelayed(hide, time(duration));
        }

        private void hide() {
            U.MAIN.removeCallbacks(hide);
            animate().cancel();
            animate().alpha(0f).setDuration(180).withEndAction(() -> setVisibility(INVISIBLE)).start();
            for (View v : aside) if (v != null) { v.animate().cancel(); v.animate().alpha(1f).setDuration(180).start(); }
            aside = new View[0];
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            U.MAIN.removeCallbacks(hide);
        }
    }
}
