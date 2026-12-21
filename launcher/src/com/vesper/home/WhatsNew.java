package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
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
 * "What's new": a glass card with the highlights of this release. Home shows it once after Vesper was updated on
 * the TV (a first install doesn't need it), and Settings › Backup &amp; updates opens it again. The notes, and when
 * they're due, are plain Java (the host checks run them); {@link Card} is the view.
 */
final class WhatsNew {
    private WhatsNew() {}

    /**
     * One highlight: a line icon ({@link Icon}), its colour, a short title and a line or two (strings.xml ids), and
     * which TVs it's true for ({@link #EVERY_TV}, or what it needs).
     */
    static final class Item {
        final int icon, color, title, text, needs;

        Item(int icon, int color, int title, int text) {
            this(icon, color, title, text, EVERY_TV);
        }

        Item(int icon, int color, int title, int text, int needs) {
            this.icon = icon;
            this.color = color;
            this.title = title;
            this.text = text;
            this.needs = needs;
        }
    }

    /** What a highlight needs to be true on a TV: nothing; not a Fire TV (it keeps Amazon's screensaver); a TMDB key. */
    static final int EVERY_TV = 0, NOT_FIRE_TV = 1, TMDB_KEY = 2;

    /** The release these notes are for: Home shows them once per TV for this name. */
    static final String RELEASE = "1.9.0";

    /**
     * At most {@link #MAX_ITEMS}, so the card fits a TV screen as it is (it scrolls on a smaller one). The badges
     * take the profile colours ({@link Profiles#PALETTE}).
     */
    static final Item[] ITEMS = {
            // 1.9.0's new things, a proposal for Kristof (the fixes are in the changelog). 1.8.2's one highlight, the
            // shelves all together, is in git at v1.8.2; 1.8.0's six at v1.8.0.
            new Item(Icon.WALL, Profiles.PALETTE[3], R.string.wn_pictures_title, R.string.wn_pictures, TMDB_KEY),
            new Item(Icon.SUN, Profiles.PALETTE[4], R.string.wn_light_title, R.string.wn_light),
            new Item(Icon.MOON, Profiles.PALETTE[1], R.string.wn_evening_title, R.string.wn_evening, NOT_FIRE_TV),
            new Item(Icon.NEXT, Profiles.PALETTE[2], R.string.wn_spotlight_title, R.string.wn_spotlight),
            new Item(Icon.PLAY, Profiles.PALETTE[5], R.string.wn_music_title, R.string.wn_music),
            // a Fire TV can't switch Notification access on from the TV itself (Settings says so there)
            new Item(Icon.NOTE, Profiles.PALETTE[6], R.string.wn_song_title, R.string.wn_song, NOT_FIRE_TV),
    };

    static final int MAX_ITEMS = 6, MAX_TITLE = 30, MAX_TEXT = 120;

    /**
     * The highlights this TV gets: only what's true on it. A Fire TV keeps Amazon's screensaver, so it isn't promised
     * Vesper's in the evening; a TV without a TMDB key gets no second pictures. Pure.
     */
    static Item[] items(boolean fireTv, boolean tmdbKey) {
        java.util.List<Item> out = new java.util.ArrayList<>();
        for (Item it : ITEMS) {
            if (it.needs == NOT_FIRE_TV && fireTv) continue;
            if (it.needs == TMDB_KEY && !tmdbKey) continue;
            out.add(it);
        }
        return out.toArray(new Item[0]);
    }

    // ------------------------------------------------------------------ when Home shows it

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

    /** Shown: not again for this release. */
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

    // ------------------------------------------------------------------ the card

    /**
     * The card over a dimmed screen, with a Continue button that has the focus: OK or Back closes it, Up and Down
     * scroll the highlights when a screen is too small for all of them. Like the other overlays, the screen behind
     * can't take the focus while it's open.
     */
    static final class Card {
        private final Activity act;
        private final FrameLayout host;
        private final boolean inSettings;
        private final Runnable onClosed;
        private FrameLayout scrim;
        private ScrollView scroll;
        private boolean open;
        private final List<ViewGroup> blocked = new ArrayList<>();
        private final List<Integer> savedFocus = new ArrayList<>();

        /** {@code inSettings}: opened from Settings (no "find this again" line); {@code onClosed} runs once it's gone. */
        Card(Activity act, FrameLayout host, boolean inSettings, Runnable onClosed) {
            this.act = act;
            this.host = host;
            this.inSettings = inSettings;
            this.onClosed = onClosed;
        }

        boolean isOpen() {
            return open;
        }

        boolean handleBack() {
            if (!open) return false;
            dismiss();
            return true;
        }

        void show() {
            if (open) return;
            final int accent = V.accent();
            scrim = new FrameLayout(act) {
                @Override public boolean dispatchKeyEvent(KeyEvent e) {
                    int k = e.getKeyCode();
                    boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
                    if (k == KeyEvent.KEYCODE_BACK) {
                        if (down) dismiss();
                        return true;
                    }
                    if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                        // the focus stays on Continue; the highlights scroll if there are more than fit
                        if (down && scroll != null) scroll.smoothScrollBy(0, (k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1) * V.dp(96));
                        return true;
                    }
                    if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
                    return super.dispatchKeyEvent(e);
                }
            };
            scrim.setBackgroundColor(0xC8060910);
            scrim.setClickable(true);
            scrim.setFocusable(false);
            scrim.setAlpha(0f);

            // Sized to fit a 16:9 TV (540 dp high) whole: the highlights scroll only on a smaller screen
            final LinearLayout card = U.col(act);
            card.setPadding(V.dp(32), V.dp(22), V.dp(32), V.dp(inSettings ? 22 : 14));
            card.setBackground(Finish.panel(card, U.f(22f), new Glass.Panel(card, 22f, U.alpha(U.mix(0xFF0B0F18, accent, 0.08f), 0.82f), 235)));
            card.setElevation(U.f(16));
            card.setClipChildren(false);
            card.setClipToPadding(false);

            // The header, as in an app's own "What's new": the brand, a big title, the release in a pill
            LinearLayout brand = U.row(act);
            brand.setGravity(Gravity.CENTER_VERTICAL);
            Icon star = new Icon(act, Icon.VESPER_STAR);
            star.setColor(accent);
            star.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            brand.addView(star, lp(15, 15, 0, 0, 7, 0));
            TextView word = V.caps(act, "Vesper", 10.5f, 0xD9F4F5F7);
            word.setLetterSpacing(0.26f);
            brand.addView(word);
            card.addView(brand, lp(U.WRAP, U.WRAP, 0, 0, 0, 9));

            TextView title = V.text(act, Tr.s(R.string.set_backup_whats_new), 28, 800, V.TEXT);
            title.setLetterSpacing(-0.02f);
            card.addView(title, lp(U.WRAP, U.WRAP, 0, 0, 0, 9));

            TextView pill = V.text(act, "Vesper " + RELEASE, 11, 700, U.mix(accent, 0xFFFFFFFF, 0.38f));
            pill.setPadding(V.dp(11), V.dp(5), V.dp(11), V.dp(5));
            pill.setBackground(V.shape(U.alpha(accent, 0.20f), 11, U.alpha(accent, 0.34f)));
            card.addView(pill, lp(U.WRAP, U.WRAP, 0, 0, 0, 16));

            // The highlights, two by two: a tinted round badge with its icon, a bold title, a line or two
            scroll = new ScrollView(act) {
                // Clips its own content: Home's unclip passes (and a parent that doesn't clip its children) would
                // otherwise let scrolled highlights show over the header
                @Override protected void dispatchDraw(Canvas c) {
                    int save = c.save();
                    c.clipRect(getScrollX(), getScrollY(), getScrollX() + getWidth(), getScrollY() + getHeight());
                    super.dispatchDraw(c);
                    c.restoreToCount(save);
                }
            };
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setFocusable(false);
            scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            LinearLayout grid = U.col(act);
            final Item[] shown = items(SettingsActivity.isFireTv(android.os.Build.MANUFACTURER,
                    act.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")), !android.text.TextUtils.isEmpty(Streaming.tmdbKey(act)));
            for (int i = 0; i < shown.length; i += 2) {
                LinearLayout row = U.row(act);
                row.setBaselineAligned(false);
                row.setGravity(Gravity.TOP); // two titles side by side start on one line, however long their texts are
                row.addView(item(shown[i]), new LinearLayout.LayoutParams(0, U.WRAP, 1f));
                if (i + 1 < shown.length) { // a highlight on its own takes the whole row (1.8.2 has one)
                    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
                    rp.leftMargin = V.dp(30);
                    row.addView(item(shown[i + 1]), rp);
                }
                grid.addView(row, lp(U.MATCH, U.WRAP, 0, i == 0 ? 0 : 14, 0, 0));
            }
            scroll.addView(grid, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
            // weight: on a screen too small for the whole card the highlights give way (and scroll), not Continue
            card.addView(scroll, new LinearLayout.LayoutParams(U.MATCH, U.WRAP, 1f));

            // One wide glass pill, as the buttons in Details: frosted, with the focus ring while it has the focus
            final TextView cont = V.text(act, Tr.s(R.string.wn_continue), 14, 700, V.TEXT);
            cont.setGravity(Gravity.CENTER);
            cont.setFocusable(true);
            cont.setFocusableInTouchMode(true);
            cont.setClickable(true);
            final GradientDrawable off = V.shape(0x1FFFFFFF, 21, 0);
            off.setStroke(Math.max(1, V.dp(0.9f)), 0x44FFFFFF);
            final GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x30FFFFFF, 0x6E0C1018});
            on.setCornerRadius(V.dpf(21));
            on.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
            cont.setBackground(off);
            cont.setOnFocusChangeListener((v, has) -> {
                cont.setBackground(has ? on : off);
                cont.setTextColor(has ? V.TEXT : U.alpha(V.TEXT, 0.80f));
                cont.animate().scaleX(has ? 1.02f : 1f).scaleY(has ? 1.02f : 1f).setDuration(V.FOCUS_MS).start();
            });
            cont.setOnClickListener(v -> dismiss());
            card.addView(cont, lp(U.MATCH, 42, 0, 18, 0, 0));

            if (!inSettings) {
                TextView again = V.text(act, Tr.s(R.string.wn_find_again, Tr.s(R.string.search_rail_page) + " \u203a " + Tr.s(R.string.page_backup)), 10, 500, U.alpha(V.TEXT, 0.42f));
                again.setGravity(Gravity.CENTER);
                card.addView(again, lp(U.MATCH, U.WRAP, 0, 9, 0, 0));
            }

            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(Math.min(V.dp(720), host.getWidth() > 0 ? host.getWidth() - V.dp(80) : V.dp(720)), U.WRAP, Gravity.CENTER);
            cp.topMargin = cp.bottomMargin = V.dp(20);
            scrim.addView(card, cp);

            blockSiblings();
            // Above anything raised on the screen (elevation draws over later children), as the other overlays do.
            float topZ = 0f;
            for (int i = 0; i < host.getChildCount(); i++) topZ = Math.max(topZ, host.getChildAt(i).getZ());
            scrim.setOutlineProvider(null);
            scrim.setTranslationZ(topZ + 2f);
            host.addView(scrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            scrim.bringToFront();
            open = true;
            card.setScaleX(0.965f);
            card.setScaleY(0.965f);
            scrim.animate().alpha(1f).setDuration(200).start();
            card.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(new DecelerateInterpolator(1.6f)).start();
            cont.post(cont::requestFocus);
        }

        private View item(Item it) {
            LinearLayout row = U.row(act);
            row.setGravity(Gravity.TOP);
            FrameLayout badge = new FrameLayout(act);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(U.alpha(it.color, 0.17f));
            bg.setStroke(Math.max(1, V.dp(1)), U.alpha(it.color, 0.30f));
            badge.setBackground(bg);
            Icon ic = new Icon(act, it.icon);
            ic.setColor(it.color);
            ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            badge.addView(ic, U.flp(V.dp(20), V.dp(20), Gravity.CENTER));
            row.addView(badge, lp(42, 42, 0, 0, 15, 0));

            LinearLayout words = U.col(act);
            TextView t = V.text(act, Tr.t(it.title), 13.5f, 700, V.TEXT);
            words.addView(t, lp(U.WRAP, U.WRAP, 0, 2, 0, 5));
            TextView d = V.text(act, Tr.t(it.text), 11, 400, U.alpha(V.TEXT, 0.64f));
            d.setLineSpacing(V.dpf(2.5f), 1f);
            words.addView(d, lp(U.MATCH, U.WRAP, 0, 0, 0, 0));
            row.addView(words, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
            return row;
        }

        void dismiss() {
            if (!open) return;
            open = false;
            restoreSiblings(); // first, so the focus can go back to the screen behind
            // onClosed hands the focus back while the card is still here: removing the focused Continue first would
            // give it to the first view on screen (in Settings the top category, which switches the page and drops
            // the row the focus should go back to)
            if (onClosed != null) onClosed.run();
            // Home takes its focus back in a post: the card goes right after that, or Search would flash first
            final FrameLayout gone = scrim;
            scrim = null;
            scroll = null;
            host.post(() -> {
                if (gone != null) host.removeView(gone);
            });
        }

        /** Takes the card away without onClosed: the screen behind is being rebuilt, so there's nothing to focus. */
        void discard() {
            if (open) close();
        }

        private void close() {
            open = false;
            restoreSiblings(); // first, so the focus can go back to the screen behind
            removeCard();
        }

        private void removeCard() {
            if (scrim != null) {
                ViewGroup parent = (ViewGroup) scrim.getParent();
                if (parent != null) parent.removeView(scrim);
            }
            scrim = null;
            scroll = null;
        }

        private void blockSiblings() {
            restoreSiblings();
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) ch;
                    blocked.add(vg);
                    savedFocus.add(vg.getDescendantFocusability());
                    vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
        }

        private void restoreSiblings() {
            for (int i = 0; i < blocked.size(); i++) blocked.get(i).setDescendantFocusability(savedFocus.get(i));
            blocked.clear();
            savedFocus.clear();
        }

        private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? w : V.dp(w), h < 0 ? h : V.dp(h));
            p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
            return p;
        }
    }
}
