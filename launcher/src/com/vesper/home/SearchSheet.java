package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Universal Liquid Glass Quick Search Overlay:
 * Voice Search (the remote's mic) + keyboard typing across installed apps, TMDB movies & series,
 * and actors/directors — opening straight into the navigable Details Sheet or launching apps.
 */
final class SearchSheet {
    interface Callbacks {
        List<Apps.App> installedApps();
        void onVoiceRequest();
        void onOpenTitle(Nuvio.Item item);
        void onOpenPerson(long id, String name, String photoUrl, String role);
        void onDismiss();
        /** Your phone typed something, or opened a film (1.9.2): you're there. */
        void onPhone();
    }

    private static final String PREF_RECENT = "recent_searches_v1";

    private final Activity act;
    private final FrameLayout host;
    private final Callbacks cb;
    private final FrameLayout overlay, card;
    private final ImageView cardArt;
    private final EditText input;
    private final LinearLayout voiceBtn;
    private TextView voiceLabel;
    private final TextView clearBtn;
    private final TextView emptyHint;
    private final LinearLayout recentSec, recentRow, appsSec, appsRow, titlesSec, titlesRow, peopleSec, peopleRow;
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();
    private boolean open;
    private boolean listening;
    private SpeechRecognizer speech;
    private int searchToken;
    /** The query whose results are on screen (null: none, the recent searches show), and whether its TMDB part is in. */
    private String shownQuery;
    private boolean tmdbShown;
    /** The result last opened from here; Search comes back focused on it after Back. */
    private View lastPicked;
    private final Runnable runSearch = this::performSearch;
    // Type on your phone (1.9.2): OK on Phone starts its page and shows the code to scan, in the results' place
    private PhoneSetup phone;
    /** Another number each time it starts or stops: what the phone asked an earlier one does nothing any more. */
    private volatile int phoneSession;
    private final LinearLayout phoneBtn, phoneBox;
    private final ScrollView found;
    private final ImageView phoneCode;
    private final Runnable phoneIdle = this::phoneStop;
    private static final long PHONE_IDLE_MS = 10 * 60_000L;
    private static final int PHONE_CODE = 224; // dp: to be scanned from the sofa

    SearchSheet(Activity a, FrameLayout host, Callbacks cb) {
        this.act = a;
        this.host = host;
        this.cb = cb;

        overlay = new FrameLayout(a);
        overlay.setBackgroundColor(0xC205070C);
        overlay.setClickable(true);
        overlay.setFocusable(false);
        overlay.setAlpha(0f);

        card = new FrameLayout(a);
        card.setClipChildren(true);
        card.setClipToOutline(true);
        V.round(card, 22);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xE6141926, 0xE60B0E16});
        cardBg.setCornerRadius(V.dpf(22));
        card.setBackground(Finish.panel(card, V.dpf(22), cardBg));

        cardArt = new ImageView(a);
        cardArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cardArt.setAlpha(Finish.art(0.20f));
        card.addView(cardArt, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View veil = new View(a);
        veil.setBackground(Finish.veil(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x780A0D14, 0xC20A0D14, 0xE6080A10}));
        card.addView(veil, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View rim = new View(a);
        GradientDrawable rimBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x1AFFFFFF, 0x00FFFFFF, 0x08FFFFFF});
        rimBg.setCornerRadius(V.dpf(22));
        rimBg.setStroke(Math.max(1, V.dp(1)), 0x45FFFFFF);
        rim.setBackground(Finish.rim(rim, V.dpf(22), rimBg));
        card.addView(rim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        LinearLayout content = U.col(a);
        content.setPadding(V.dp(26), V.dp(22), V.dp(26), V.dp(18));
        content.setClipChildren(false);
        content.setClipToPadding(false);

        // Top Search Bar: Voice pill + Glass Input + Close pill
        LinearLayout bar = U.row(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setClipChildren(false);

        voiceBtn = pill(Icon.MIC, Tr.s(R.string.sr_voice), v -> cb.onVoiceRequest());
        voiceLabel = (TextView) voiceBtn.getChildAt(1);
        bar.addView(voiceBtn, new LinearLayout.LayoutParams(U.WRAP, V.dp(36)));
        phoneBtn = pill(Icon.PHONE, Tr.s(R.string.sr_phone_btn), v -> phonePressed());
        bar.addView(phoneBtn, lp(U.WRAP, V.dp(36), 8, 0, 0, 0));

        LinearLayout inputBox = U.row(a);
        inputBox.setGravity(Gravity.CENTER_VERTICAL);
        inputBox.setPadding(V.dp(14), 0, V.dp(14), 0);
        final GradientDrawable boxIdle = V.shape(0x18FFFFFF, 18, 0);
        boxIdle.setStroke(Math.max(1, V.dp(0.9f)), 0x3DFFFFFF);
        inputBox.setBackground(boxIdle);

        Icon si = new Icon(a, Icon.SEARCH);
        si.setColor(U.alpha(V.TEXT, 0.72f));
        inputBox.addView(si, new LinearLayout.LayoutParams(V.dp(14), V.dp(14)));

        clearBtn = V.text(a, "\u00d7", 15, 700, U.alpha(V.TEXT, 0.72f));
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setFocusable(true);
        clearBtn.setFocusableInTouchMode(true);
        clearBtn.setVisibility(View.GONE);
        clearBtn.setContentDescription(Tr.s(R.string.sr_clear_search));
        clearBtn.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable cf = V.shape(0x26FFFFFF, 12, 0);
                cf.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                clearBtn.setBackground(cf);
                clearBtn.setTextColor(V.TEXT);
            } else {
                clearBtn.setBackground(null);
                clearBtn.setTextColor(U.alpha(V.TEXT, 0.72f));
            }
        });

        input = new EditText(a);
        clearBtn.setOnClickListener(v -> {
            input.setText("");
            U.MAIN.removeCallbacks(runSearch);
            performSearch();
            voiceBtn.post(voiceBtn::requestFocus);
        });
        input.setHint(Tr.s(R.string.sr_hint));
        input.setHintTextColor(0x78FFFFFF);
        input.setTextColor(V.TEXT);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(13));
        input.setTypeface(U.MED);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setPadding(input.getPaddingLeft(), 0, input.getPaddingRight(), 0); // Android's own don't shrink: they cut the text at Compact
        input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x24FFFFFF, 0x620C1018});
                foc.setCornerRadius(V.dpf(18));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                inputBox.setBackground(foc);
            } else {
                inputBox.setBackground(boxIdle);
            }
        });
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard();
                U.MAIN.removeCallbacks(runSearch);
                performSearch();
                return true;
            }
            return false;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a1) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                clearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                codeAway(); // the first letter, from your phone too
                U.MAIN.removeCallbacks(runSearch);
                U.MAIN.postDelayed(runSearch, 420);
            }
        });
        inputBox.addView(input, lp(0, U.MATCH, 10, 0, 0, 0));
        ((LinearLayout.LayoutParams) input.getLayoutParams()).weight = 1f;
        inputBox.addView(clearBtn, lp(V.dp(24), V.dp(24), 6, 0, 0, 0));

        bar.addView(inputBox, lp(0, V.dp(36), 10, 0, 10, 0));
        ((LinearLayout.LayoutParams) inputBox.getLayoutParams()).weight = 1f;

        LinearLayout closeBtn = pill(-1, Tr.s(R.string.close), v -> dismiss());
        bar.addView(closeBtn, new LinearLayout.LayoutParams(U.WRAP, V.dp(36)));
        // Down from the bar always lands on the first result. Left to Android, it picks whichever card sits
        // under the middle of the wide search field (often the 2nd) and scrolls the 1st half out of view.
        final View.OnKeyListener downToResults = (v, code, ev) -> {
            if (code != KeyEvent.KEYCODE_DPAD_DOWN || ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            View first = firstResult();
            if (first == null) return false;
            first.requestFocus();
            return true;
        };
        // Typing (a keyboard, or a phone app used as a remote) while Voice or a button has focus goes into the
        // field: the sheet opens on Voice, and the letters were lost until you moved to the field yourself.
        final View.OnKeyListener barKeys = (v, code, ev) -> {
            if (downToResults.onKey(v, code, ev)) return true;
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            int ch = ev.getUnicodeChar();
            if (!typed(ch)) return false;
            input.requestFocus();
            input.append(new String(Character.toChars(ch)));
            input.setSelection(input.length());
            return true;
        };
        voiceBtn.setOnKeyListener(barKeys);
        phoneBtn.setOnKeyListener(barKeys);
        input.setOnKeyListener(downToResults);
        clearBtn.setOnKeyListener(barKeys);
        closeBtn.setOnKeyListener(barKeys);
        content.addView(bar, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        View div = new View(a);
        div.setBackgroundColor(0x22FFFFFF);
        content.addView(div, lp(U.MATCH, Math.max(1, V.dp(1)), 0, 14, 0, 10));

        // Scrollable Results Area
        found = new ScrollView(a);
        found.setVerticalScrollBarEnabled(false);
        found.setClipChildren(false);
        found.setClipToPadding(false);

        LinearLayout results = U.col(a);
        results.setClipChildren(false);
        results.setClipToPadding(false);
        results.setPadding(0, V.dp(2), 0, V.dp(8));

        emptyHint = V.text(a, Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice)),
                12, 400, U.alpha(V.TEXT, 0.62f));
        emptyHint.setPadding(0, V.dp(16), 0, V.dp(10));
        results.addView(emptyHint);

        // Recent searches section (shown when input is empty)
        recentSec = U.col(a);
        recentSec.setClipChildren(false);
        recentSec.addView(V.caps(a, Tr.s(R.string.sr_recent), 8.5f, V.accent()));
        recentRow = hRow(a, recentSec);
        recentSec.setVisibility(View.GONE);
        results.addView(recentSec, lp(U.MATCH, U.WRAP, 0, 4, 0, 10));

        // Apps section
        appsSec = U.col(a);
        appsSec.setClipChildren(false);
        appsSec.addView(V.caps(a, Tr.s(R.string.sr_apps), 8.5f, V.accent()));
        appsRow = hRow(a, appsSec);
        appsSec.setVisibility(View.GONE);
        results.addView(appsSec, lp(U.MATCH, U.WRAP, 0, 0, 0, 10));

        // Movies & Series section
        titlesSec = U.col(a);
        titlesSec.setClipChildren(false);
        titlesSec.addView(V.caps(a, Tr.s(R.string.sr_titles), 8.5f, V.accent()));
        titlesRow = hRow(a, titlesSec);
        titlesSec.setVisibility(View.GONE);
        results.addView(titlesSec, lp(U.MATCH, U.WRAP, 0, 0, 0, 10));

        // People section
        peopleSec = U.col(a);
        peopleSec.setClipChildren(false);
        peopleSec.addView(V.caps(a, Tr.s(R.string.sr_people), 8.5f, V.accent()));
        peopleRow = hRow(a, peopleSec);
        peopleSec.setVisibility(View.GONE);
        results.addView(peopleSec, lp(U.MATCH, U.WRAP, 0, 0, 0, 4));

        found.addView(results, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        FrameLayout under = new FrameLayout(a);
        under.addView(found, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        phoneBox = U.col(a); // nothing in it takes the highlight: that stays on Phone
        phoneBox.setGravity(Gravity.CENTER_HORIZONTAL);
        phoneBox.setVisibility(View.GONE);
        phoneCode = new ImageView(a);
        phoneCode.setBackground(V.shape(0xFFFFFFFF, 12, 0)); // the code has its own white edge
        phoneCode.setClipToOutline(true);
        phoneCode.setScaleType(ImageView.ScaleType.CENTER); // its own size: sharp edges
        phoneBox.addView(phoneCode, new LinearLayout.LayoutParams(V.dp(PHONE_CODE), V.dp(PHONE_CODE)));
        phoneBox.addView(V.text(a, Tr.s(R.string.sr_phone), 14, 700, V.TEXT), lp(U.WRAP, U.WRAP, 0, 12, 0, 0));
        phoneBox.addView(V.text(a, Tr.s(R.string.sr_phone_how), 11, 400, U.alpha(V.TEXT, 0.72f)), lp(U.WRAP, U.WRAP, 0, 3, 0, 0));
        under.addView(phoneBox, U.flp(U.WRAP, U.WRAP, Gravity.CENTER));
        content.addView(under, new LinearLayout.LayoutParams(U.MATCH, 0, 1f));

        card.addView(content, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.panel(960 * 0.82f), V.panelTall(426), Gravity.CENTER);
        overlay.addView(card, cp);
        V.unclip(content);
    }

    private LinearLayout hRow(Activity a, LinearLayout parent) {
        HorizontalScrollView hs = new HorizontalScrollView(a) {
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
                if (getChildCount() == 0) return 0;
                int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
                int target = Math.max(0, Math.min(max, r.left - V.dp(12)));
                return target - getScrollX();
            }
        };
        hs.setSmoothScrollingEnabled(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(false); // it ended before the panel does: a hard strip after the fade
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        LinearLayout row = U.row(a);
        row.setGravity(Gravity.TOP); // pictures on one line, whatever stands under them
        row.setPadding(V.dp(4), V.dp(8), V.dp(24), V.dp(6));
        row.setClipChildren(false);
        hs.addView(row);
        parent.addView(hs, lp(U.MATCH, U.WRAP, -4, 2, 0, 0));
        return row;
    }

    /**
     * Empties a results row and scrolls it back to its start (1.6.0-beta.10): a new search's row began where the
     * last one had been scrolled to, its first card half under the row's fade.
     */
    private static void emptyRow(LinearLayout row) {
        row.removeAllViews();
        ((View) row.getParent()).scrollTo(0, 0);
    }

    boolean isOpen() { return open; }

    void show() {
        showOverlay();
        final String q = input.getText().toString().trim();
        if (q.length() < 2) renderRecent();
        // closed before TMDB answered (its answer was dropped), or typed just before Back: the titles are asked again
        else if (!q.equals(shownQuery) || !tmdbShown) performSearch();
        voiceBtn.post(voiceBtn::requestFocus);
    }

    /** Brings Search back as it was (query and results), focused on the result that was opened, after the user
     *  comes back from that title or person with Back. */
    void reopen() {
        if (open) return;
        showOverlay();
        final String q = input.getText().toString().trim();
        if (!q.equals(shownQuery) || !tmdbShown) { // your phone went on typing meanwhile (1.9.2): that search
            performSearch();
            voiceBtn.post(voiceBtn::requestFocus);
            return;
        }
        final View f = lastPicked;
        if (f != null && f.getParent() != null) f.post(f::requestFocus);
        else voiceBtn.post(voiceBtn::requestFocus);
    }

    /** OK on Phone: the code, or away with it again. Its page goes on answering the phone that scanned it. */
    private void phonePressed() {
        stopVoiceListening();
        if (codeAway()) return;
        if (phoneCode.getDrawable() != null) codeShow();
        else phoneStart();
    }

    /** The code where the results are, as long as the highlight stays on Phone. */
    private void codeShow() {
        if (!open || !phoneBtn.hasFocus()) return; // you went on meanwhile
        found.setAlpha(0f);
        phoneBox.setVisibility(View.VISIBLE);
    }

    /** The code away, the results back: OK again, Back, the highlight elsewhere, something typed. Whether it was there. */
    private boolean codeAway() {
        if (phoneBox.getVisibility() != View.VISIBLE) return false;
        phoneBox.setVisibility(View.GONE);
        found.setAlpha(1f);
        return true;
    }

    /** Type on your phone: from here the page answers, and the code shows. Only the button starts it. */
    private void phoneStart() {
        if (phone != null || !HomeActivity.inFront) return;
        final Context app = act.getApplicationContext();
        final int session = ++phoneSession;
        final PhoneSetup p = new PhoneSetup(new PhoneSearch(new PhoneSearch.Tv() {
            @Override public void typed(String text) { U.MAIN.post(() -> { if (session == phoneSession) phoneTyped(text); }); }
            @Override public List<Nuvio.Item> search(String text) { return Streaming.searchMulti(app, text).titles; }
            @Override public byte[] poster(Nuvio.Item it) { return Img.bytes(app, posterOf(it)); }
            @Override public void open(Nuvio.Item it, String text) { U.MAIN.post(() -> { if (session == phoneSession) phoneOpen(it, text); }); }
            @Override public void asked() {
                if (session != phoneSession) return;
                U.MAIN.removeCallbacks(phoneIdle);
                U.MAIN.postDelayed(phoneIdle, PHONE_IDLE_MS);
            }
            @Override public boolean hasKey() { return !Streaming.tmdbKey(app).isEmpty(); }
        }));
        phone = p;
        final int px = V.dp(PHONE_CODE);
        U.IO.execute(() -> {
            Bitmap code = null;
            try {
                String url = p.start();
                if (url != null) code = QrCode.toBitmap(url, px);
            } catch (Throwable ignored) {}
            final Bitmap qr = code;
            U.MAIN.post(() -> {
                if (phone != p) { p.stop(); return; } // Search closed before it was up
                if (qr == null) { // no network: said, and OK tries again
                    phoneStop();
                    Say.show(act, Tr.s(R.string.phone_needs_network), Toast.LENGTH_LONG);
                    return;
                }
                phoneCode.setImageBitmap(qr);
                phoneIdleFromNow();
                codeShow();
            });
        });
    }

    private void phoneIdleFromNow() {
        U.MAIN.removeCallbacks(phoneIdle);
        U.MAIN.postDelayed(phoneIdle, PHONE_IDLE_MS);
    }

    /** Search has closed, Home isn't in front, or the phone has been still for ten minutes: the address is worth nothing now. */
    void phoneStop() {
        U.MAIN.removeCallbacks(phoneIdle);
        if (phone == null) return;
        PhoneSetup p = phone;
        phone = null;
        phoneSession++; // what it still had on its way does nothing
        p.stop();
        phoneCode.setImageDrawable(null);
        codeAway();
    }

    /** The phone's text in the field; the search follows by itself, as for a keyboard. Behind Details it waits for reopen. */
    private void phoneTyped(String text) {
        if (phone == null) return;
        cb.onPhone();
        if (text.equals(input.getText().toString().trim())) return;
        stopVoiceListening();
        if (open && !voiceBtn.hasFocus() && !phoneBtn.hasFocus()) { // off the results that go, and out of the field: that would bring up the TV's keyboard
            hideKeyboard();
            voiceBtn.requestFocus();
        }
        input.setText(text);
        input.setSelection(input.length());
    }

    /** A film tapped on the phone: as OK on it here, also from Details of the one before. */
    private void phoneOpen(Nuvio.Item it, String text) {
        if (phone == null) return;
        cb.onPhone();
        saveRecent(text);
        dismiss(false);
        cb.onOpenTitle(it);
    }

    private static String posterOf(Nuvio.Item it) {
        return !TextUtils.isEmpty(it.posterTall) ? it.posterTall : it.cardArt();
    }

    private void showOverlay() {
        Bitmap bl = Glass.latestBlurred();
        if (bl != null) cardArt.setImageBitmap(bl);
        if (!open) {
            open = true;
            Streaming.dropOpening(); // you went on to Search (1.9.2)
            blockedSiblings.clear();
            savedFocusability.clear();
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch != overlay && ch instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) ch;
                    blockedSiblings.add(vg);
                    savedFocusability.add(vg.getDescendantFocusability());
                    vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
            if (overlay.getParent() == null) host.addView(overlay, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            overlay.bringToFront();
            overlay.setVisibility(View.VISIBLE);
            overlay.animate().cancel();
            card.animate().cancel();
            overlay.setAlpha(0f);
            card.setScaleX(0.95f);
            card.setScaleY(0.95f);
            overlay.animate().alpha(1f).setDuration(200).start();
            card.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    /** First card of the first visible results row (recent searches, apps, titles, people). */
    private View firstResult() {
        LinearLayout[][] rows = {{recentSec, recentRow}, {appsSec, appsRow}, {titlesSec, titlesRow}, {peopleSec, peopleRow}};
        for (LinearLayout[] r : rows) {
            if (r[0].getVisibility() != View.VISIBLE || r[1].getChildCount() == 0) continue;
            View f = firstFocusable(r[1].getChildAt(0));
            if (f != null) {
                ((View) r[1].getParent()).scrollTo(0, 0);
                return f;
            }
        }
        return null;
    }

    private static View firstFocusable(View v) {
        if (v.isFocusable() && v.getVisibility() == View.VISIBLE) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusable(g.getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    /** A character a key types into the search field: not a control key, and not Space (which presses a button). */
    static boolean typed(int ch) {
        return ch > 0 && !Character.isWhitespace(ch) && !Character.isISOControl(ch);
    }

    void setVoiceQuery(String q) {
        if (TextUtils.isEmpty(q)) return;
        if (!open) show();
        input.setText(q);
        input.setSelection(q.length());
        U.MAIN.removeCallbacks(runSearch);
        performSearch();
    }

    /** Starts or stops in-sheet speech recognition directly via SpeechRecognizer (avoids Katniss Android 11 same-process bug). */
    void toggleVoiceListening() {
        if (listening) {
            stopVoiceListening();
            return;
        }
        if (!open) show();
        codeAway();
        hideKeyboard();
        try {
            if (speech == null) {
                speech = SpeechRecognizer.createSpeechRecognizer(act);
                speech.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {
                        if (emptyHint != null && titlesSec.getVisibility() != View.VISIBLE && appsSec.getVisibility() != View.VISIBLE) {
                            emptyHint.setText(Tr.s(R.string.sr_listening_hint));
                            emptyHint.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override public void onBeginningOfSpeech() {
                        if (voiceLabel != null && listening) voiceLabel.setText(Tr.s(R.string.sr_hearing));
                    }
                    @Override public void onRmsChanged(float rmsdB) {}
                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() {
                        if (voiceLabel != null && listening) voiceLabel.setText(Tr.s(R.string.sr_searching));
                    }
                    @Override public void onError(int error) {
                        Log.w("VesperVoice", "speech error=" + error);
                        listening = false;
                        updateVoicePill();
                        if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                            destroyVoice();
                        }
                        String msg;
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            msg = Tr.s(R.string.sr_didnt_catch, Tr.s(R.string.sr_voice));
                        } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                            msg = Tr.s(R.string.sr_no_network);
                        } else if (error == SpeechRecognizer.ERROR_AUDIO || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            msg = Tr.s(R.string.sr_no_mic);
                        } else {
                            msg = Tr.s(R.string.sr_voice_failed);
                        }
                        if (emptyHint != null && titlesSec.getVisibility() != View.VISIBLE && appsSec.getVisibility() != View.VISIBLE) {
                            emptyHint.setText(msg);
                            emptyHint.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override public void onResults(Bundle results) {
                        listening = false;
                        updateVoicePill();
                        ArrayList<String> matches = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (matches != null && !matches.isEmpty() && !TextUtils.isEmpty(matches.get(0))) {
                            setVoiceQuery(matches.get(0));
                        } else if (emptyHint != null && titlesSec.getVisibility() != View.VISIBLE) {
                            emptyHint.setText(Tr.s(R.string.sr_didnt_catch, Tr.s(R.string.sr_voice)));
                            emptyHint.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override public void onPartialResults(Bundle partial) {
                        if (!listening) return;
                        ArrayList<String> matches = partial == null ? null : partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (matches != null && !matches.isEmpty() && !TextUtils.isEmpty(matches.get(0))) {
                            String p = matches.get(0);
                            input.setText(p);
                            input.setSelection(p.length());
                        }
                    }
                    @Override public void onEvent(int eventType, Bundle params) {}
                });
            }
            Intent vi = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            vi.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            vi.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.getPackageName());
            vi.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            vi.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            listening = true;
            updateVoicePill();
            speech.startListening(vi);
        } catch (Throwable t) {
            Log.w("VesperVoice", "startListening failed", t);
            listening = false;
            updateVoicePill();
            destroyVoice();
        }
    }

    void stopVoiceListening() {
        if (!listening) return;
        listening = false;
        updateVoicePill();
        try { if (speech != null) speech.cancel(); } catch (Throwable ignored) {}
    }

    void destroyVoice() {
        listening = false;
        updateVoicePill();
        if (speech != null) {
            try { speech.destroy(); } catch (Throwable ignored) {}
            speech = null;
        }
    }

    private void updateVoicePill() {
        if (voiceBtn == null || voiceLabel == null) return;
        voiceLabel.setText(listening ? Tr.s(R.string.sr_listening) : Tr.s(R.string.sr_voice));
        if (listening) {
            GradientDrawable bg = V.shape(U.alpha(V.accent(), 0.28f), 18, 0);
            bg.setStroke(Math.max(1, V.dp(1.5f)), V.accent());
            voiceBtn.setBackground(bg);
            V.tint(voiceBtn, V.TEXT);
        } else {
            boolean has = voiceBtn.hasFocus();
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(18));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                voiceBtn.setBackground(foc);
                V.tint(voiceBtn, V.TEXT);
            } else {
                GradientDrawable idle = V.shape(0x18FFFFFF, 18, 0);
                idle.setStroke(Math.max(1, V.dp(0.9f)), 0x3CFFFFFF);
                voiceBtn.setBackground(idle);
                V.tint(voiceBtn, U.alpha(V.TEXT, 0.84f));
            }
        }
    }

    boolean handleBack() {
        if (!open) return false;
        if (listening) {
            stopVoiceListening();
            return true;
        }
        if (codeAway()) return true;
        dismiss();
        return true;
    }

    void dismiss() {
        dismiss(true);
    }

    /** Dismisses SearchSheet. When handing off to DetailsSheet/app (notifyDismiss=false), removes synchronously so focus never races. */
    void dismiss(boolean notifyDismiss) {
        if (!open) return;
        stopVoiceListening();
        open = false;
        if (notifyDismiss) {
            searchToken++; // a hand-off keeps the results (and their posters) for reopen()
            phoneStop();
        } else lastPicked = act.getCurrentFocus();
        U.MAIN.removeCallbacks(runSearch);
        hideKeyboard();
        for (int i = 0; i < blockedSiblings.size(); i++) {
            blockedSiblings.get(i).setDescendantFocusability(savedFocusability.get(i));
        }
        blockedSiblings.clear();
        savedFocusability.clear();
        overlay.animate().cancel();
        card.animate().cancel();
        if (!notifyDismiss) {
            if (overlay.getParent() == host) host.removeView(overlay);
            return;
        }
        overlay.animate().alpha(0f).setDuration(170).withEndAction(() -> {
            if (!open) {
                if (overlay.getParent() == host) host.removeView(overlay);
                cb.onDismiss();
            }
        }).start();
        card.animate().scaleX(0.96f).scaleY(0.96f).setDuration(170).start();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {}
    }

    private void performSearch() {
        if (!open) return; // the phone types behind Details (1.9.2): reopen looks at it
        final String q = input.getText().toString().trim();
        final int token = ++searchToken;
        emptyRow(appsRow);
        emptyRow(titlesRow);
        emptyRow(peopleRow);
        appsSec.setVisibility(View.GONE);
        titlesSec.setVisibility(View.GONE);
        peopleSec.setVisibility(View.GONE);

        shownQuery = null;
        tmdbShown = false;
        if (q.length() < 2) {
            emptyHint.setText(Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice)));
            emptyHint.setVisibility(View.VISIBLE);
            renderRecent();
            return;
        }
        recentSec.setVisibility(View.GONE);
        shownQuery = q;

        // 1. Instant local app matches
        boolean anyApps = fillAppMatches(q);

        emptyHint.setText(Tr.s(R.string.sr_searching_for, q));
        emptyHint.setVisibility(anyApps ? View.GONE : View.VISIBLE);

        // 2. TMDB multi-search (Movies, Series, Actors & Directors)
        final Context app = act.getApplicationContext();
        U.IO.execute(() -> {
            final Streaming.SearchResults res = Streaming.searchMulti(app, q);
            U.MAIN.post(() -> {
                if (token != searchToken || !open) return;
                renderTmdbResults(q, res, appsRow.getChildCount() > 0, token); // as the app matches are now
            });
        });
    }

    /** The installed apps whose name has {@code q} in it, as chips (8 at most): whether there were any. */
    private boolean fillAppMatches(final String q) {
        String ql = q.toLowerCase(Locale.ROOT);
        List<Apps.App> matchedApps = new ArrayList<>();
        for (Apps.App a : cb.installedApps()) {
            if (a.label != null && a.label.toLowerCase(Locale.ROOT).contains(ql)) matchedApps.add(a);
        }
        if (!matchedApps.isEmpty()) {
            appsSec.setVisibility(View.VISIBLE);
            for (int i = 0; i < Math.min(8, matchedApps.size()); i++) {
                final Apps.App a = matchedApps.get(i);
                LinearLayout chip = U.row(act);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setTag(a.pkg); // focus stays on this app when the list is read again
                chip.setFocusable(true);
                chip.setFocusableInTouchMode(true);
                chip.setPadding(V.dp(8), V.dp(6), V.dp(12), V.dp(6));
                final GradientDrawable idle = V.shape(0x18FFFFFF, 12, 0);
                idle.setStroke(Math.max(1, V.dp(0.8f)), 0x33FFFFFF);
                chip.setBackground(idle);
                ImageView ic = V.image(act, ImageView.ScaleType.CENTER_CROP);
                ic.setImageDrawable(a.icon);
                V.round(ic, 6);
                chip.addView(ic, new LinearLayout.LayoutParams(V.dp(24), V.dp(24)));
                final TextView nm = V.text(act, a.label, 11, 600, V.TEXT);
                chip.addView(nm, lp(U.WRAP, U.WRAP, 8, 0, 0, 0));
                chip.setOnFocusChangeListener((v, has) -> {
                    if (has) {
                        GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                                new int[] {0x26FFFFFF, 0x6E0C1018});
                        foc.setCornerRadius(V.dpf(12));
                        foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                        chip.setBackground(foc);
                        nm.setTextColor(V.TEXT);
                    } else {
                        chip.setBackground(idle);
                        nm.setTextColor(U.alpha(V.TEXT, 0.85f));
                    }
                    chip.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(V.FOCUS_MS).start();
                });
                chip.setOnClickListener(v -> {
                    saveRecent(q);
                    dismiss(false);
                    Apps.launch(act, a);
                });
                appsRow.addView(chip, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 8, 0, 0, 0));
            }
        }
        return !matchedApps.isEmpty();
    }

    /**
     * Home read its apps again (one installed or removed while it was away): the app matches of the search on screen
     * follow, its titles and people stay (Codex's beta.6 review, F3). Focus on an app chip stays on that app, else
     * the one now in its place, else the first title or Voice.
     */
    void appsChanged() {
        if (!open || shownQuery == null) return;
        View cur = act.getCurrentFocus();
        boolean inApps = cur != null && cur.getParent() == appsRow;
        Object pkg = inApps ? cur.getTag() : null;
        int at = inApps ? appsRow.indexOfChild(cur) : -1;
        emptyRow(appsRow); // focus put back below scrolls the row to it
        appsSec.setVisibility(View.GONE);
        boolean any = fillAppMatches(shownQuery);
        boolean others = titlesSec.getVisibility() == View.VISIBLE || peopleSec.getVisibility() == View.VISIBLE;
        if (any || others) {
            emptyHint.setVisibility(View.GONE);
        } else {
            emptyHint.setText(tmdbShown ? Tr.s(R.string.sr_no_matches, shownQuery) : Tr.s(R.string.sr_searching_for, shownQuery));
            emptyHint.setVisibility(View.VISIBLE);
        }
        if (!inApps) return;
        View to = null;
        for (int i = 0; i < appsRow.getChildCount() && to == null; i++) {
            if (pkg != null && pkg.equals(appsRow.getChildAt(i).getTag())) to = appsRow.getChildAt(i);
        }
        if (to == null && appsRow.getChildCount() > 0) to = appsRow.getChildAt(Math.min(at, appsRow.getChildCount() - 1));
        if (to == null) to = titlesRow.getChildCount() > 0 ? titlesRow.getChildAt(0) : voiceBtn;
        to.requestFocus();
    }

    private void renderTmdbResults(String q, Streaming.SearchResults res, boolean hadApps, final int token) {
        tmdbShown = true;
        boolean any = hadApps || !res.titles.isEmpty() || !res.people.isEmpty();
        if (!any) {
            emptyHint.setText(Tr.s(R.string.sr_no_matches, q));
            emptyHint.setVisibility(View.VISIBLE);
            return;
        }
        emptyHint.setVisibility(View.GONE);

        View firstFocus = null;

        // Movies & Series
        if (!res.titles.isEmpty()) {
            titlesSec.setVisibility(View.VISIBLE);
            int pw = V.dp(68), ph = V.dp(100), pad = V.dp(3);
            for (int i = 0; i < res.titles.size(); i++) {
                final Nuvio.Item it = res.titles.get(i);
                final FrameLayout wrap = new FrameLayout(act);
                wrap.setFocusable(true);
                wrap.setFocusableInTouchMode(true);
                wrap.setClipChildren(false);
                wrap.setContentDescription(it.title);

                FrameLayout inner = new FrameLayout(act);
                inner.setBackground(V.shape(0x1EFFFFFF, 9, 0));
                V.round(inner, 9);
                final ImageView iv = V.image(act, ImageView.ScaleType.CENTER_CROP);
                inner.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                final TextView fb = V.text(act, it.title, 8.5f, 600, U.alpha(V.TEXT, 0.85f));
                fb.setGravity(Gravity.CENTER);
                fb.setMaxLines(3);
                fb.setPadding(V.dp(4), 0, V.dp(4), 0);
                inner.addView(fb, new FrameLayout.LayoutParams(U.MATCH, U.WRAP, Gravity.CENTER));
                String artUrl = posterOf(it);
                if (!TextUtils.isEmpty(artUrl)) {
                    Img.load(act, artUrl, pw, bm -> {
                        if (token == searchToken && bm != null) { iv.setImageBitmap(bm); fb.setVisibility(View.GONE); }
                    });
                }
                wrap.addView(inner, new FrameLayout.LayoutParams(pw, ph, Gravity.CENTER));

                final View ring = new View(act);
                GradientDrawable rg = V.shape(0, 12, 0);
                rg.setStroke(V.dp(1.5f), V.FOCUS);
                ring.setBackground(rg);
                ring.setAlpha(0f);
                wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

                final TextView t = V.text(act, it.title, 9.5f, 600, V.TEXT);
                wrap.setOnFocusChangeListener((v, has) -> {
                    V.marquee(t, has); // a cut-off name passes by
                    wrap.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(140).start();
                    ring.animate().alpha(has ? 1f : 0f).setDuration(130).start();
                });
                wrap.setOnClickListener(v -> {
                    saveRecent(q);
                    dismiss(false);
                    cb.onOpenTitle(it);
                });

                LinearLayout col = U.col(act);
                col.setClipChildren(false);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.addView(wrap, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER);
                col.addView(t, lp(pw + pad * 2, U.WRAP, 0, 4, 0, 0));
                String sub = !TextUtils.isEmpty(it.year) ? it.year + (!TextUtils.isEmpty(it.rating) ? " \u00b7 " + it.rating : "") : (it.rating == null ? "" : it.rating);
                if (!TextUtils.isEmpty(sub)) {
                    TextView s = V.text(act, sub, 8, 400, U.alpha(V.TEXT, 0.58f));
                    s.setSingleLine(true);
                    s.setEllipsize(TextUtils.TruncateAt.END);
                    s.setGravity(Gravity.CENTER);
                    col.addView(s, lp(pw + pad * 2, U.WRAP, 0, 1, 0, 0));
                }
                titlesRow.addView(col, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 8, 0, 0, 0));
                if (firstFocus == null) firstFocus = wrap;
            }
        }

        // Actors & Directors
        if (!res.people.isEmpty()) {
            peopleSec.setVisibility(View.VISIBLE);
            for (int i = 0; i < res.people.size(); i++) {
                final Streaming.CastMember pm = res.people.get(i);
                final LinearLayout c = U.col(act);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.setFocusable(true);
                c.setFocusableInTouchMode(true);
                c.setPadding(V.dp(3), V.dp(3), V.dp(3), V.dp(3));
                c.setClipChildren(false);

                FrameLayout avWrap = new FrameLayout(act);
                avWrap.setClipChildren(false);
                FrameLayout av = new FrameLayout(act);
                av.setBackground(V.shape(0x1EFFFFFF, 24, 0));
                V.circle(av);
                TextView init = V.text(act, V.initials(pm.name), 12, 700, U.alpha(V.TEXT, 0.85f));
                init.setGravity(Gravity.CENTER);
                av.addView(init, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                if (!TextUtils.isEmpty(pm.photoUrl)) {
                    final ImageView ph = V.image(act, ImageView.ScaleType.CENTER_CROP);
                    av.addView(ph, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                    Img.load(act, pm.photoUrl, V.dp(50), bm -> {
                        if (token == searchToken && bm != null) { ph.setImageBitmap(bm); init.setVisibility(View.GONE); }
                    });
                }
                avWrap.addView(av, new FrameLayout.LayoutParams(V.dp(46), V.dp(46), Gravity.CENTER));

                final View ring = new View(act);
                GradientDrawable rg = V.shape(0, 26, 0);
                rg.setStroke(V.dp(1.5f), V.FOCUS);
                ring.setBackground(rg);
                ring.setAlpha(0f);
                avWrap.addView(ring, new FrameLayout.LayoutParams(V.dp(52), V.dp(52), Gravity.CENTER));
                c.addView(avWrap, new LinearLayout.LayoutParams(V.dp(52), V.dp(52)));

                final TextView nm = V.text(act, pm.name, 9.5f, 600, V.TEXT);
                nm.setGravity(Gravity.CENTER);
                nm.setMaxLines(2); // as the cast on Details
                nm.setEllipsize(TextUtils.TruncateAt.END);
                V.fitWords(nm, V.dp(72));
                c.addView(nm, lp(V.dp(72), U.WRAP, 0, 4, 0, 0));
                if (!TextUtils.isEmpty(pm.role)) {
                    TextView rl = V.text(act, pm.role, 8, 400, U.alpha(V.TEXT, 0.56f));
                    rl.setGravity(Gravity.CENTER);
                    rl.setSingleLine(true);
                    rl.setEllipsize(TextUtils.TruncateAt.END);
                    c.addView(rl, lp(V.dp(72), U.WRAP, 0, 1, 0, 0));
                }
                c.setOnFocusChangeListener((v, has) -> {
                    c.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(140).start();
                    ring.animate().alpha(has ? 1f : 0f).setDuration(130).start();
                    nm.setTextColor(has ? V.accent() : V.TEXT);
                });
                c.setOnClickListener(v -> {
                    saveRecent(q);
                    dismiss(false);
                    cb.onOpenPerson(pm.id, pm.name, pm.photoUrl, pm.role);
                });
                peopleRow.addView(c, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 8, 0, 0, 0));
                if (firstFocus == null) firstFocus = c;
            }
        }

        // The first film or person takes the focus only when it's in neither the search field nor an app chip,
        // also by the time the post runs: an app you went to while TMDB answered keeps it (Codex's final review, F2).
        if (firstFocus != null && resultsTakeFocus(open, token == searchToken, input.hasFocus(), appsRow.hasFocus())) {
            final View ff = firstFocus;
            ff.post(() -> {
                if (resultsTakeFocus(open, token == searchToken, input.hasFocus(), appsRow.hasFocus())) ff.requestFocus();
            });
        }
    }

    /** Whether TMDB's results may take the focus: the search still open and current, the focus not in the field or on an app. */
    static boolean resultsTakeFocus(boolean open, boolean current, boolean inField, boolean onApp) {
        return open && current && !inField && !onApp;
    }

    private void renderRecent() {
        emptyRow(recentRow);
        List<String> list = loadRecent();
        if (list.isEmpty()) {
            recentSec.setVisibility(View.GONE);
            return;
        }
        recentSec.setVisibility(View.VISIBLE);
        for (int i = 0; i < list.size(); i++) {
            final String term = list.get(i);
            LinearLayout chip = pill(Icon.SEARCH, term, v -> {
                input.setText(term);
                input.setSelection(term.length());
                U.MAIN.removeCallbacks(runSearch);
                performSearch();
            });
            recentRow.addView(chip, lp(U.WRAP, V.dp(30), i == 0 ? 0 : 8, 0, 0, 0));
        }
        LinearLayout clr = pill(-1, Tr.s(R.string.sr_clear), v -> {
            U.prefs(act).edit().remove(PREF_RECENT).apply();
            renderRecent();
            voiceBtn.post(voiceBtn::requestFocus);
        });
        recentRow.addView(clr, lp(U.WRAP, V.dp(30), 10, 0, 0, 0));
    }

    private List<String> loadRecent() {
        List<String> out = new ArrayList<>();
        String raw = U.prefs(act).getString(PREF_RECENT, "");
        if (TextUtils.isEmpty(raw)) return out;
        for (String s : raw.split("\n")) {
            String t = s.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private void saveRecent(String q) {
        if (TextUtils.isEmpty(q)) return;
        String clean = q.trim().replace('\n', ' ');
        if (clean.length() < 2) return;
        List<String> list = loadRecent();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).equalsIgnoreCase(clean)) list.remove(i);
        }
        list.add(0, clean);
        while (list.size() > 5) list.remove(list.size() - 1);
        U.prefs(act).edit().putString(PREF_RECENT, TextUtils.join("\n", list)).apply();
    }

    private LinearLayout pill(int iconType, String label, View.OnClickListener onClick) {
        final LinearLayout p = U.row(act);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(V.dp(13), 0, V.dp(14), 0);
        p.setFocusable(true);
        p.setFocusableInTouchMode(true);
        final GradientDrawable idle = V.shape(0x18FFFFFF, 18, 0);
        idle.setStroke(Math.max(1, V.dp(0.9f)), 0x3CFFFFFF);
        p.setBackground(idle);
        if (iconType >= 0) p.addView(new Icon(act, iconType), new LinearLayout.LayoutParams(V.dp(13), V.dp(13)));
        p.addView(V.text(act, label, 11, 700, V.TEXT), lp(U.WRAP, U.WRAP, iconType >= 0 ? 6 : 0, 0, 0, 0));
        V.tint(p, U.alpha(V.TEXT, 0.84f));
        p.setOnFocusChangeListener((v, has) -> {
            if (p == phoneBtn && !has) codeAway();
            if (p == voiceBtn && listening) {
                updateVoicePill();
            } else if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(18));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                p.setBackground(foc);
                V.tint(p, V.TEXT);
            } else {
                p.setBackground(idle);
                V.tint(p, U.alpha(V.TEXT, 0.84f));
            }
            p.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(V.FOCUS_MS).start();
        });
        p.setOnClickListener(onClick);
        return p;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }
}
