package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * "What's new" (a walkthrough since 1.9.1): Home offers it once after Vesper was updated on the TV (a first install
 * doesn't need it), and Settings › Backup &amp; updates opens it again. When it's due is plain Java here, what it shows
 * and what its buttons do is {@link Tour}'s (the host checks run both); {@link Card} is the view.
 */
final class WhatsNew {
    private WhatsNew() {}

    /** The release the walkthrough is about: Home offers it once per TV for this name. */
    static final String RELEASE = "1.9.1";

    // ------------------------------------------------------------------ when Home offers it

    /** What Home does with the notes: show them, only remember them as seen, or nothing. */
    static final int NOTHING = 0, SHOW = 1, MARK_SEEN = 2;

    /**
     * {@code seen}: the notes this TV had last (null: none yet). {@code updated}: Vesper was updated on this TV, not
     * installed fresh. A first install's news isn't news: it's remembered as seen, so a later small update that
     * keeps the same notes doesn't bring them up either.
     */
    static int decide(String seen, String release, boolean updated) {
        if (release == null || release.isEmpty() || release.equals(seen)) return NOTHING;
        return updated ? SHOW : MARK_SEEN;
    }

    // Its own small file, not "home": it isn't in a backup, so a restore doesn't bring the card back (or skip it).
    private static final String PREFS = "whats_new", K_SEEN = "last_seen_ver";

    /** Whether Home shows the notes now (a first install remembers them as seen instead). */
    static boolean due(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int d = decide(p.getString(K_SEEN, null), RELEASE, updated(c));
        if (d == MARK_SEEN) markSeen(c);
        return d == SHOW;
    }

    /** Answered: not again for this release. */
    static void markSeen(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(K_SEEN, RELEASE).apply();
    }

    /** Vesper was updated on this TV (in the app, with Downloader, with adb...), not only installed. */
    private static boolean updated(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.lastUpdateTime > pi.firstInstallTime;
        } catch (Throwable t) {
            return false;
        }
    }

    interface Answer { void on(boolean seeAll); }

    /**
     * Whether a list on the Watchlist shelf has the See all card, in the profile in use: from the TV's saved copies,
     * as Home's shelf shows them, without asking an add-on. Read off the main thread, answered on it. Its own thread:
     * the shared ones can all be waiting for a slow add-on.
     */
    static void seeAllHere(Context c, final Answer answer) {
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            boolean has = false;
            try {
                for (Addons.HomeList h : Addons.shelfLists(app)) {
                    if (!Addons.shelfItems(app, h, false).isEmpty() && HomeActivity.seeAllOn(h)) has = true;
                }
            } catch (Throwable ignored) { // no step for it then
            }
            final boolean seeAll = has;
            U.MAIN.post(() -> answer.on(seeAll));
        }, "whats-new").start();
    }

    // ------------------------------------------------------------------ the card

    /** Told by the card, on the screen it's over. */
    interface Host {
        /** You answered the offer ({@link Tour.Walk#answered}): it doesn't come back. Told before what the answer opens. */
        void answered();
        /** It's over ({@code taken}: something took over): the highlight goes back, while the card is still there. */
        void closed(boolean taken);
        /** Where the line goes that says where to find it again (only after the offer on Home). */
        default FrameLayout lineOn() { return null; }
    }

    /**
     * The offer at the top right of Home, then the walkthrough over a dimmed screen. Like the other overlays, the
     * screen behind can't take the focus while it's open, nor can a screen reader wander off to it. It opens nothing
     * and changes no setting, and never keeps the TV awake.
     */
    static final class Card {
        private static final int VEIL = 0xC8060910;
        /** How long the line that says where to find it again stays. */
        private static final int LINE_MS = 5000;

        private final Activity act;
        private final FrameLayout host;
        private final Tour.Walk walk;
        private final Host told;
        private final boolean still;
        private FrameLayout scrim;
        /** The offer's card, then the walkthrough's. */
        private LinearLayout card;
        private boolean open;
        /** Presses that began before this (uptime) do nothing: the rest of the one that opened it, or one meant for Home. */
        private long armedAt;
        private long backDown = -1;
        // the offer's buttons
        private TextView see, later;
        // the walkthrough's parts that change with the step
        private TextView count, title, line, next, hint;
        private LinearLayout dots;
        private FrameLayout stage;
        private TourExample example;
        private final List<View> blocked = new ArrayList<>();
        private final List<Integer> savedFocus = new ArrayList<>(), savedReader = new ArrayList<>();

        /** {@code onHome}: starts with the offer; else (Settings) at the first step. {@code seeAll}: {@link #seeAllHere}. */
        Card(Activity act, FrameLayout host, boolean onHome, boolean seeAll, Host told) {
            this.act = act;
            this.host = host;
            this.told = told;
            walk = new Tour.Walk(seeAll, onHome);
            still = U.prefs(act).getBoolean(U.P_REDUCED_MOTION, false);
        }

        boolean isOpen() {
            return open;
        }

        boolean handleBack() {
            if (!open) return false;
            pressed(Tour.BACK);
            return true;
        }

        void show() {
            if (open || walk.over()) return;
            scrim = new FrameLayout(act) {
                @Override public boolean dispatchKeyEvent(KeyEvent e) { return key(e) || super.dispatchKeyEvent(e); }
                // another app, the TV's own panel, the screensaver, an installer: they take over
                @Override public void onWindowFocusChanged(boolean has) {
                    super.onWindowFocusChanged(has);
                    if (!has) post(Card.this::takenOver); // after the change has gone round
                }
            };
            scrim.setClickable(true);
            scrim.setFocusable(false);
            scrim.setClipChildren(false);
            blockSiblings();
            // Above anything raised on the screen (elevation draws over later children), as the other overlays do.
            scrim.setOutlineProvider(null);
            scrim.setTranslationZ(topZ(host) + 2f);
            host.addView(scrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            scrim.bringToFront();
            open = true;
            final long now = SystemClock.uptimeMillis();
            if (walk.offer()) {
                armedAt = Long.MAX_VALUE; // nothing counts until it's there to see
                offer();
                arrive(card);
                waitSeen(scrim, now);
            } else {
                armedAt = now;
                scrim.setBackgroundColor(VEIL);
                steps();
                arrive(card);
            }
        }

        private static float topZ(FrameLayout over) {
            float z = 0f;
            for (int i = 0; i < over.getChildCount(); i++) z = Math.max(z, over.getChildAt(i).getZ());
            return z;
        }

        private void arrive(View c) {
            if (still) return;
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(200).start();
            grow(c);
        }

        private void grow(View c) {
            if (still) return;
            c.setScaleX(0.965f);
            c.setScaleY(0.965f);
            c.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }

        /**
         * The offer's buttons work, and the Home button answers it, once its fade-in has really reached the screen (the
         * rule of the update notice, {@link GlassMenu#seenAt}).
         */
        private void waitSeen(final FrameLayout s, final long openedAt) {
            s.postOnAnimation(new Runnable() {
                @Override public void run() {
                    if (!open || scrim != s) return;
                    long at = GlassMenu.seenAt(s.isShown() && s.hasWindowFocus(), openedAt, SystemClock.uptimeMillis(), s.getAlpha());
                    if (at == GlassMenu.AWAY || at == Long.MAX_VALUE) {
                        s.postOnAnimation(this);
                        return;
                    }
                    armedAt = at;
                }
            });
        }

        // ---------------------------------------------------------------- the buttons

        /** True for a key that ends here. OK on a button of the card is the button's own click, on its release. */
        private boolean key(KeyEvent e) {
            int k = Tour.key(e.getKeyCode());
            if (k == Tour.PASS) return false;
            if (e.getDownTime() < armedAt) return true;
            if (k == Tour.OK) return false;
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            if (k == Tour.BACK) { // on its release, so nothing of the press is left for the screen behind
                if (down) {
                    if (e.getRepeatCount() == 0) backDown = e.getDownTime();
                } else if (!e.isCanceled() && backDown == e.getDownTime()) {
                    pressed(Tour.BACK);
                }
                return true;
            }
            if (down && e.getRepeatCount() == 0) pressed(k);
            return true;
        }

        private void pressed(int key) {
            if (!open) return;
            boolean offered = walk.offer();
            int did = walk.press(key);
            if (offered) tell(); // first: if what comes next stops Vesper, the offer isn't what brings it back
            if (did == Tour.ENDED) end();
            else if (did == Tour.MOVED && walk.offer()) (walk.onLater() ? later : see).requestFocus();
            else if (did == Tour.MOVED && offered) fromOffer();
            else if (did == Tour.MOVED) step(true);
        }

        /** Passes on that the offer was answered, once it was there to see. */
        private void tell() {
            if (armedAt != Long.MAX_VALUE && walk.answered()) told.answered();
        }

        /** See what's new: the walkthrough's card takes the place of the offer, and the screen behind dims. */
        private void fromOffer() {
            final View gone = card;
            steps(); // its button has the focus before the offer's goes
            scrim.removeView(gone);
            see = later = null;
            if (still) {
                scrim.setBackgroundColor(VEIL);
                return;
            }
            final FrameLayout s = scrim;
            android.animation.ValueAnimator dim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            dim.setDuration(220);
            dim.addUpdateListener(a -> s.setBackgroundColor(U.alpha(VEIL, (Float) a.getAnimatedValue() * (VEIL >>> 24) / 255f)));
            dim.start();
            grow(card);
        }

        // ---------------------------------------------------------------- the offer

        private void offer() {
            card = panel(18, 19, 17, 19, 17);
            card.addView(brand("Vesper", 10.5f));
            TextView t = V.text(act, Tr.s(R.string.wn_updated, RELEASE), 19, 800, V.TEXT);
            t.setLetterSpacing(-0.015f);
            card.addView(t, lp(U.WRAP, U.WRAP, 11, 0));
            TextView l = V.text(act, Tr.s(R.string.wn_things, walk.count()), 12, 400, U.alpha(V.TEXT, 0.82f));
            l.setLineSpacing(V.dpf(2.5f), 1f);
            card.addView(l, lp(U.WRAP, U.WRAP, 6, 0));
            LinearLayout row = U.row(act);
            row.setClipChildren(false);
            see = button(Tr.s(R.string.wn_see), 12, 17);
            later = button(Tr.s(R.string.later), 12, 17);
            see.setOnClickListener(v -> picked(false));
            later.setOnClickListener(v -> picked(true));
            row.addView(see, new LinearLayout.LayoutParams(U.WRAP, V.dp(34), 1f)); // the longer words get the most room
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.WRAP, V.dp(34), 1f);
            rp.leftMargin = V.dp(7);
            row.addView(later, rp);
            card.addView(row, lp(U.MATCH, U.WRAP, 13, 0));
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.dp(320), U.WRAP, Gravity.TOP | Gravity.RIGHT);
            cp.topMargin = V.dp(80);
            cp.rightMargin = V.px(V.edge(act)); // in line with the top bar's buttons
            scrim.addView(card, cp);
            focus(see);
            scrim.announceForAccessibility(t.getText() + ". " + l.getText());
        }

        private void picked(boolean onLater) {
            walk.light(onLater); // a screen reader presses without moving the highlight
            pressed(Tour.OK);
        }

        // ---------------------------------------------------------------- the steps

        private void steps() {
            card = panel(22, 28, 21, 28, 20);
            LinearLayout top = U.row(act);
            top.addView(brand(Tr.s(R.string.set_backup_whats_new), 10.5f));
            count = V.text(act, "", 11, 500, U.alpha(V.TEXT, 0.60f));
            count.setGravity(Gravity.END);
            top.addView(count, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
            card.addView(top, lp(U.MATCH, U.WRAP, 0, 15));

            LinearLayout body = U.row(act);
            body.setClipChildren(false); // the button grows a little past its column
            stage = new FrameLayout(act);
            body.addView(stage, new LinearLayout.LayoutParams(V.dp(TourExample.W), V.dp(TourExample.H)));
            LinearLayout words = U.col(act);
            words.setClipChildren(false);
            title = V.text(act, "", 23, 800, V.TEXT);
            title.setLetterSpacing(-0.015f);
            words.addView(title, lp(U.MATCH, U.WRAP, 0, 8));
            line = V.text(act, "", 13, 400, U.alpha(V.TEXT, 0.82f));
            line.setLineSpacing(V.dpf(3), 1f);
            words.addView(line, lp(U.MATCH, U.WRAP, 0, 17));
            next = button("", 13, 19);
            next.setOnClickListener(v -> pressed(Tour.OK));
            words.addView(next, lp(U.MATCH, V.dp(38), 0, 0));
            dots = U.row(act);
            dots.setGravity(Gravity.CENTER);
            words.addView(dots, lp(U.MATCH, V.dp(4), 13, 0));
            hint = V.text(act, "", 9.5f, 500, U.alpha(V.TEXT, 0.55f));
            hint.setGravity(Gravity.CENTER);
            words.addView(hint, lp(U.MATCH, U.WRAP, 7, 0));
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
            wp.leftMargin = V.dp(28);
            body.addView(words, wp);
            card.addView(body, lp(U.MATCH, U.WRAP, 0, 0));

            int wide = host.getWidth() > 0 ? Math.min(V.dp(720), host.getWidth() - V.dp(40)) : V.dp(720);
            scrim.addView(card, new FrameLayout.LayoutParams(wide, U.WRAP, Gravity.CENTER));
            step(false);
            focus(next);
        }

        /** The words, the example, the dots and the button of the step the walk is at. */
        private void step(boolean moved) {
            int s = walk.step();
            String place = Tr.s(R.string.count_of_max, walk.place(), walk.count());
            count.setText(place);
            title.setText(Tr.t(Tour.title(s)));
            line.setText(Tr.t(Tour.line(s)));
            next.setText(walk.last() ? Tr.s(R.string.done) : Tr.s(R.string.wn_next));
            String back = Tr.s(R.string.wn_back_closes);
            hint.setText(walk.place() == 1 ? back : SettingsActivity.dot(Tr.s(R.string.wn_previous), back));
            dots.removeAllViews();
            for (int i = 1; i <= walk.count(); i++) {
                boolean here = i == walk.place();
                View d = new View(act);
                GradientDrawable g = new GradientDrawable();
                g.setColor(here ? V.accent() : U.alpha(V.TEXT, 0.40f));
                g.setCornerRadius(V.dpf(2));
                d.setBackground(g);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(V.dp(here ? 13 : 3.5f), V.dp(here ? 4 : 3.5f));
                if (i > 1) p.leftMargin = V.dp(4.5f);
                dots.addView(d, p);
            }
            if (example != null) example.stop();
            stage.removeAllViews();
            example = new TourExample(act, s, still);
            stage.addView(example, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            if (moved && !still) {
                example.setAlpha(0f);
                example.animate().alpha(1f).setDuration(220).start();
            }
            scrim.announceForAccessibility(place + ". " + title.getText() + ". " + line.getText());
        }

        // ---------------------------------------------------------------- pieces

        /** The glass of today's cards, in the finish in use. */
        private LinearLayout panel(float radius, int l, int t, int r, int b) {
            LinearLayout c = U.col(act);
            c.setPadding(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
            c.setBackground(Finish.panel(c, U.f(radius), new Glass.Panel(c, radius, U.alpha(U.mix(0xFF0B0F18, V.accent(), 0.08f), 0.82f), 235)));
            c.setElevation(U.f(16));
            c.setClipChildren(false);
            c.setClipToPadding(false);
            return c;
        }

        private View brand(String word, float size) {
            LinearLayout b = U.row(act);
            Icon star = new Icon(act, Icon.VESPER_STAR);
            star.setColor(V.accent());
            star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(V.dp(15), V.dp(15));
            sp.rightMargin = V.dp(7);
            b.addView(star, sp);
            TextView w = V.caps(act, word, size, 0xD9F4F5F7);
            w.setLetterSpacing(0.26f);
            w.setMaxLines(1); // not setSingleLine: that undoes the capitals
            b.addView(w);
            return b;
        }

        /** A glass pill as the buttons in Details, with the ring while it has the focus. */
        private TextView button(String s, float size, float radius) {
            final TextView b = V.text(act, s, size, 700, V.TEXT);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setPadding(V.dp(12), 0, V.dp(12), 0);
            b.setFocusable(true);
            b.setFocusableInTouchMode(true);
            b.setClickable(true);
            final GradientDrawable off = V.shape(0x1FFFFFFF, radius, 0);
            off.setStroke(Math.max(1, V.dp(0.9f)), 0x44FFFFFF);
            final GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x30FFFFFF, 0x6E0C1018});
            on.setCornerRadius(V.dpf(radius));
            on.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
            b.setBackground(off);
            b.setTextColor(U.alpha(V.TEXT, 0.80f));
            b.setOnFocusChangeListener((v, has) -> {
                b.setBackground(has ? on : off);
                b.setTextColor(has ? V.TEXT : U.alpha(V.TEXT, 0.80f));
                b.animate().scaleX(has ? 1.02f : 1f).scaleY(has ? 1.02f : 1f).setDuration(still ? 0 : V.FOCUS_MS).start();
            });
            return b;
        }

        /** Now, so the next key is the card's; a view just added can need its layout first. */
        private void focus(final View v) {
            if (!v.requestFocus()) v.post(v::requestFocus);
        }

        /** Width and height as they are (pixels, or U's), the room above and below in dp. */
        private static LinearLayout.LayoutParams lp(int w, int h, float above, float below) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
            p.topMargin = V.dp(above);
            p.bottomMargin = V.dp(below);
            return p;
        }

        // ---------------------------------------------------------------- the end

        /** You ended it: Back, Later or Done. */
        private void end() {
            final FrameLayout gone = scrim;
            finish(false);
            // the highlight can go back in a post: the card goes right after that, or Search would flash first
            host.post(() -> host.removeView(gone));
            if (walk.closingLine()) closingLine();
        }

        /**
         * The Home button (Home closes the card right after): an answer to the offer, unlike whatever else takes over.
         */
        void homeButton() {
            if (!open) return;
            walk.homeButton();
            tell();
        }

        /**
         * Something took over: the Home button, a profile switch or restore, a rebuild of Home, sleep, the
         * screensaver, another app, the installer. The card goes at once, and what took over decides what comes next.
         * An offer nobody answered comes back when Home is next in front with nothing else open.
         */
        void takenOver() {
            if (!open) return;
            walk.takenOver();
            final FrameLayout gone = scrim;
            finish(true);
            host.removeView(gone);
        }

        private void finish(boolean taken) {
            open = false;
            if (example != null) example.stop();
            scrim.animate().cancel();
            restoreSiblings(); // first, so the focus can go back to the screen behind
            // the focus goes back while the card is still here: removing the focused button first would give it to the
            // first view on screen (in Settings the top category, which switches the page and drops the row)
            told.closed(taken);
            scrim = null;
            card = null;
        }

        /** Where to find it again, at the bottom of Home for a moment. Not to press, and not in the way. */
        private void closingLine() {
            final FrameLayout on = told.lineOn();
            if (on == null) return;
            final TextView t = V.text(act, Tr.s(R.string.wn_find_again, Tr.s(R.string.search_rail_page) + " \u203a " + Tr.s(R.string.page_backup)), 11.5f, 600, V.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setPadding(V.dp(16), V.dp(8), V.dp(16), V.dp(8));
            t.setBackground(V.shape(0xF2181820, 15, 0x40FFFFFF));
            t.setOutlineProvider(null);
            t.setTranslationZ(topZ(on) + 2f);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            p.bottomMargin = V.dp(14); // under the dock, over its caption: the highlight is back on Home
            p.leftMargin = p.rightMargin = V.dp(40);
            on.addView(t, p);
            t.announceForAccessibility(t.getText());
            if (!still) {
                t.setAlpha(0f);
                t.animate().alpha(1f).setDuration(200).start();
            }
            t.postDelayed(() -> {
                if (still) on.removeView(t);
                else t.animate().alpha(0f).setDuration(300).withEndAction(() -> on.removeView(t)).start();
            }, LINE_MS);
        }

        private void blockSiblings() {
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                blocked.add(ch);
                savedReader.add(ch.getImportantForAccessibility());
                savedFocus.add(ch instanceof ViewGroup ? ((ViewGroup) ch).getDescendantFocusability() : -1);
                ch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                if (ch instanceof ViewGroup) ((ViewGroup) ch).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
        }

        private void restoreSiblings() {
            for (int i = 0; i < blocked.size(); i++) {
                View ch = blocked.get(i);
                ch.setImportantForAccessibility(savedReader.get(i));
                if (ch instanceof ViewGroup) ((ViewGroup) ch).setDescendantFocusability(savedFocus.get(i));
            }
            blocked.clear();
            savedFocus.clear();
            savedReader.clear();
        }
    }
}
