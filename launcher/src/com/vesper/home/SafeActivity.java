package com.vesper.home;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The plain screen that stands in for Home after it stopped again and again (see {@link CrashGuard}): the TV's apps,
 * Android's settings, Vesper's settings and "Try Vesper again".
 *
 * On purpose it uses nothing else of Vesper: no pictures, no network, no saved settings, no themes or glass, only
 * Android's own views. Whatever made Home stop must not be able to stop this screen too. (So it also shows apps you
 * hid on Home: it can't read that list.)
 */
public class SafeActivity extends Activity {
    private static final int BG = 0xFF0B0E14, TEXT = 0xFFF4F5F7, DIM = 0xB3F4F5F7;
    private static final int COLUMNS = 3;
    private float density;
    /** Everything on this screen but its plain background: stepped out of the way while Vesper settings is over it. */
    private View content;
    private boolean resumed;
    /**
     * The language this screen was built in. Like Home it keeps running through a configuration change (the manifest
     * lists locale), so a new TV language would leave its texts in the old one: build it again instead (1.7.0). The same
     * line as Home's, written out: this screen leans on nothing of Vesper but the guard and Settings.
     */
    private String builtIn;

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        String now = c.getLocales().get(0).toLanguageTag();
        if (builtIn != null && !builtIn.equals(now) && !isFinishing()) recreate();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        builtIn = getResources().getConfiguration().getLocales().get(0).toLanguageTag();
        // From here on a fault is this screen's, also one Android's drawing code reports without this class in its
        // trace (its first layout runs after onCreate): this screen must never be the trap (1.6.0-beta.7).
        CrashGuard.safeUp(this, true);
        density = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(56), dp(40), dp(56), dp(40));
        scroll.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        content = col;

        col.addView(text(getString(R.string.safe_title), 24, TEXT, true));
        TextView why = text(getString(R.string.safe_why), 14, DIM, false);
        why.setLineSpacing(dp(3), 1f);
        col.addView(why, margins(dp(620), 0, dp(8), 0, dp(22)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        View again = button(getString(R.string.safe_try_again), v -> tryAgain());
        actions.addView(again, margins(LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, dp(10), 0));
        actions.addView(button(getString(R.string.hm_settings), v -> openSettings()),
                margins(LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, dp(10), 0));
        actions.addView(button(getString(R.string.safe_android_settings), v -> open(new Intent(android.provider.Settings.ACTION_SETTINGS))),
                margins(LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0));
        col.addView(actions);

        TextView heading = text(getString(R.string.safe_your_apps), 11, DIM, true);
        heading.setAllCaps(true);
        heading.setLetterSpacing(0.14f);
        col.addView(heading, margins(LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(30), 0, dp(10)));
        LinearLayout apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        col.addView(apps);

        // For a bug report, typed over by hand: nothing is sent from here.
        TextView report = text(getString(R.string.safe_bug_report) + " " + reportLine(), 11, DIM, false);
        col.addView(report, margins(LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(22), 0, 0));

        setContentView(scroll);
        again.requestFocus();
        loadApps(apps);
    }

    /** Vesper's version and where Home's last stop happened, such as "1.6.0 · NullPointerException at HomeActivity.buildUi:1234". */
    private String reportLine() {
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {}
        String where = CrashGuard.lastNote(this);
        return "Vesper Home " + version + (where.isEmpty() ? "" : " \u00b7 " + where);
    }

    /** No longer held back (Vesper was updated while this was up)? Then Home is the screen to show. */
    @Override protected void onResume() {
        super.onResume();
        if (!CrashGuard.holds(this)) goHome();
        CrashGuard.safeUp(this, true);
        resumed = true;
        content.setAlpha(1f); // back from Vesper settings
    }

    @Override protected void onPause() {
        super.onPause();
        CrashGuard.safeUp(this, false); // Vesper settings or an app in front: their faults aren't this screen's
        resumed = false;
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        CrashGuard.safeUp(this, false); // a copy that's gone is never left marked
    }

    /** Standing in for the home screen: Back has nowhere to go. */
    @Override public void onBackPressed() {}

    private void tryAgain() {
        CrashGuard.release(this);
        goHome();
    }

    private void goHome() {
        try {
            startActivity(homeIntent());
            finish();
        } catch (Throwable t) {
            say(getString(R.string.safe_home_failed));
        }
    }

    private boolean open(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Throwable t) {
            say(getString(R.string.safe_open_failed));
            return false;
        }
    }

    /**
     * Vesper settings is a see-through glass panel, made to sit over Home's picture: over this screen its text would show
     * through the panel. So this screen's content steps out of the way (alpha, so focus stays on the button) until it is
     * back in front (1.6.0-beta.6). If Settings didn't come up after all, the content comes back a moment later.
     */
    /**
     * The same intent as HomeActivity.homeIntent, written out: asking Home's class for it would load that class.
     * Its own method so the host checks can run {@link #goHome} itself (1.6.0-beta.9).
     */
    Intent homeIntent() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private void openSettings() {
        content.setAlpha(0f);
        if (!open(new Intent(this, SettingsActivity.class))) {
            content.setAlpha(1f);
            return;
        }
        content.postDelayed(() -> { if (resumed) content.setAlpha(1f); }, 1500);
    }

    private void openApp(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) { say(getString(R.string.safe_open_failed)); return; }
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            say(getString(R.string.safe_open_failed));
        }
    }

    /** The TV's apps by name, read off the main thread: on a slow TV their names take a moment. */
    private void loadApps(final LinearLayout into) {
        new Thread(() -> {
            final List<String[]> apps = new ArrayList<>(); // {name, package}
            try {
                PackageManager pm = getPackageManager();
                Set<String> seen = new HashSet<>();
                seen.add(getPackageName());
                for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                    Intent main = new Intent(Intent.ACTION_MAIN).addCategory(category);
                    for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
                        if (r.activityInfo == null || !seen.add(r.activityInfo.packageName)) continue;
                        CharSequence name = r.loadLabel(pm);
                        apps.add(new String[] {TextUtils.isEmpty(name) ? r.activityInfo.packageName : name.toString(),
                                r.activityInfo.packageName});
                    }
                }
                Collections.sort(apps, (x, y) -> x[0].compareToIgnoreCase(y[0]));
            } catch (Throwable ignored) {
                // whatever was read so far is shown
            }
            runOnUiThread(() -> { if (!isDestroyed()) showApps(into, apps); });
        }, "vesper-safe-apps").start();
    }

    private void showApps(LinearLayout into, List<String[]> apps) {
        into.removeAllViews();
        if (apps.isEmpty()) {
            into.addView(text(getString(R.string.safe_no_apps), 13, DIM, false));
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                into.addView(row, margins(LinearLayout.LayoutParams.MATCH_PARENT, 0, 0, 0, dp(8)));
            }
            final String pkg = apps.get(i)[1];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            lp.rightMargin = dp(8);
            row.addView(button(apps.get(i)[0], v -> openApp(pkg)), lp);
        }
        for (int i = apps.size(); i % COLUMNS != 0; i++) { // keep the last row's tiles the same width
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1);
            lp.rightMargin = dp(8);
            row.addView(new View(this), lp);
        }
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** A focusable pill: light with dark text while focused, so focus is never in doubt. */
    private View button(String label, View.OnClickListener onClick) {
        final TextView t = text(label, 14, TEXT, false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(18), dp(11), dp(18), dp(11));
        t.setFocusable(true);
        t.setClickable(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0x1FFFFFFF);
        t.setBackground(bg);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? TEXT : 0x1FFFFFFF);
            t.setTextColor(has ? BG : TEXT);
        });
        t.setOnClickListener(onClick);
        return t;
    }

    private LinearLayout.LayoutParams margins(int width, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(left, top, right, bottom);
        return lp;
    }

    private void say(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * density);
    }
}
