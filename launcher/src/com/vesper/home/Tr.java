package com.vesper.home;

import java.util.Locale;

/**
 * Every on-screen text that has something filled in (1.7.0): {@code Tr.s(R.string.x, args)} and
 * {@code Tr.n(R.plurals.x, count, more)}, from screens and plain-Java helpers alike, with the R name written out as
 * the first argument. Such a text is never read any other way (not through a variable, not with String.format); a
 * text with nothing to fill in may also come from Android directly, {@code getString(R.string.x)}.
 *
 * <p>Why not Android's {@code getString(id, args)}: a translation Java can't fill in throws there. Here it gives the
 * English instead, and a text that can't be found at all gives the English or, last, "". strings_check.py stops such
 * a translation before a language is offered, and the host checks hold every call's arguments against its text; this
 * is what's left if both miss something.
 *
 * <p>The text lives in res/values/strings.xml (English) and, once a language is offered, in its translation
 * (launcher/translations). On the TV it comes from the app's resources; in the host checks, from strings.xml.
 */
final class Tr {
    private Tr() {}

    /** Where the text comes from. */
    interface Source {
        /** The text, as written (placeholders not filled in). {@code english}: the English, whatever the language. */
        String text(int id, boolean english);

        /** The text of a plural for this count, as written. */
        String plural(int id, int count, boolean english);

        /** For numbers in filled-in text. */
        Locale locale();
    }

    private static volatile Source source;

    static void use(Source s) {
        source = s;
    }

    static String s(int id) {
        return get(source, id, 0, false, null);
    }

    /**
     * A plain text (nothing to fill in) whose id was kept in a field, like a setting's title in SettingsIndex. Safe:
     * a text with placeholders may be named only as the first argument of {@code s} or {@code n}, so no such id can
     * reach a field (the host checks hold every R name to that).
     */
    static String t(int id) {
        return get(source, id, 0, false, null);
    }

    /** A plain text in English, whatever the TV's language: what Search settings also matches against. */
    static String en(int id) {
        Source src = source;
        if (src == null) return "";
        try {
            String text = src.text(id, true);
            return text == null ? "" : text;
        } catch (RuntimeException notFound) {
            return "";
        }
    }

    /**
     * How a date is written: in English Vesper's own pattern ({@code english}, like "EEEE, d MMMM"); in another
     * language Android's best pattern for the same fields ({@code fields}, like "EEEEdMMMM"), as its day and month
     * names already are.
     */
    static String datePattern(Locale l, String english, String fields) {
        if (l == null || "en".equals(l.getLanguage())) return english;
        return android.text.format.DateFormat.getBestDateTimePattern(l, fields);
    }

    /**
     * A sentence put inside another ("guide: couldn't read it", "(the TV is offline right now)"): its first letter
     * small, as English, Dutch, French and the others write it. German keeps it, as a whole sentence after a colon
     * starts with a capital there and a noun always does; so does a word like "TV" whose second letter is a capital.
     */
    static String lowerFirst(String s) {
        if (s == null || s.length() < 2 || !Character.isUpperCase(s.charAt(0)) || Character.isUpperCase(s.charAt(1))) return s;
        if ("de".equals(locale().getLanguage())) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * The language the texts on screen are in, for the names that go with them (languages, countries): the TV's when
     * Vesper has its texts in the TV's language, else English. A TV in Swedish shows the English texts, so English
     * names too ("German", not "Tyska"): every strings.xml says its own language in tr_language.
     */
    static Locale locale() {
        Source src = source;
        if (src == null) return Locale.ENGLISH;
        try {
            Locale tv = src.locale();
            String in = src.text(R.string.tr_language, false);
            return tv != null && tv.getLanguage().equals(in) ? tv : Locale.ENGLISH;
        } catch (RuntimeException notFound) {
            return Locale.ENGLISH;
        }
    }

    /**
     * A language's name in the language {@code in} ({@code code}: ISO 639-1, or 639-2 where there's none): English
     * keeps Vesper's own; another language gets the name Android and Java know in it, with a capital as at the start
     * of a menu item; one they don't know, the English.
     */
    static String languageName(String code, String english, Locale in) {
        if (in == null || "en".equals(in.getLanguage()) || code == null || code.isEmpty()) return english;
        return named(new Locale(code).getDisplayLanguage(in), code, english, in);
    }

    /** A country's name from its two-letter code, the same way. */
    static String countryName(String cc, String english, Locale in) {
        if (in == null || "en".equals(in.getLanguage()) || cc == null || cc.length() != 2) return english;
        return named(new Locale("", cc.toUpperCase(Locale.ROOT)).getDisplayCountry(in), cc, english, in);
    }

    private static String named(String name, String code, String english, Locale in) {
        if (name == null || name.isEmpty() || name.equalsIgnoreCase(code)) return english;
        return name.substring(0, 1).toUpperCase(in) + name.substring(1);
    }

    static String s(int id, Object... args) {
        return get(source, id, 0, false, args);
    }

    /** One or many: the count picks the text and is the first thing filled in; {@code more} follow it. */
    static String n(int id, int count, Object... more) {
        Object[] args = new Object[1 + (more == null ? 0 : more.length)];
        args[0] = count;
        if (more != null) System.arraycopy(more, 0, args, 1, more.length);
        return get(source, id, count, true, args);
    }

    /**
     * The TV's language first; if its text can't be found or filled in, the English, filled in the English way; if
     * that fails too, the text as written; never an exception.
     */
    static String get(Source src, int id, int count, boolean plural, Object[] args) {
        if (src == null) return "";
        String text = null;
        try {
            text = plural ? src.plural(id, count, false) : src.text(id, false);
            if (text != null) return args == null || args.length == 0 ? text : String.format(src.locale(), text, args);
        } catch (RuntimeException notFoundOrBroken) {
            // the English below
        }
        String en = null;
        try {
            en = plural ? src.plural(id, count, true) : src.text(id, true);
            if (en != null) return args == null || args.length == 0 ? en : String.format(Locale.ENGLISH, en, args);
        } catch (RuntimeException brokenEnglish) {
            // as written, below
        }
        return en != null ? en : text != null ? text : "";
    }

    /** What Tr needs from a set of Android resources. */
    interface Res {
        String string(int id);

        String plural(int id, int count);

        Locale locale();
    }

    /**
     * The TV's language, with English beside it for the fallback. The English is made when first needed and then kept
     * (two first calls at the same moment may each make one; either will do, and the field is volatile so every thread
     * sees a whole one); if it can't be made, the next call tries again. The TV's own is asked afresh each time, so it
     * follows a change of the TV's language. Plain Java, so the checks run it.
     */
    static final class Pair implements Source {
        private final Res local;
        private final java.util.concurrent.Callable<Res> makeEnglish;
        private volatile Res english;

        Pair(Res local, java.util.concurrent.Callable<Res> makeEnglish) {
            this.local = local;
            this.makeEnglish = makeEnglish;
        }

        @Override public String text(int id, boolean en) {
            return (en ? english() : local).string(id);
        }

        @Override public String plural(int id, int count, boolean en) {
            return (en ? english() : local).plural(id, count);
        }

        @Override public Locale locale() {
            return local.locale();
        }

        private Res english() {
            Res r = english;
            if (r == null) {
                try {
                    r = makeEnglish.call();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                english = r;
            }
            return r;
        }
    }

    /** On the TV: the app's resources (never a screen's, which closes), with the English beside them. */
    static void init(android.content.Context c) {
        final android.content.Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        use(new Pair(res(app), () -> {
            android.content.res.Configuration english = new android.content.res.Configuration();
            english.setLocale(Locale.ENGLISH); // only the language; everything else stays the TV's
            return res(app.createConfigurationContext(english));
        }));
    }

    /** A context's resources, asked afresh each time. */
    private static Res res(final android.content.Context c) {
        return new Res() {
            @Override public String string(int id) { return c.getResources().getString(id); }
            @Override public String plural(int id, int count) { return c.getResources().getQuantityString(id, count); }
            @Override public Locale locale() { return c.getResources().getConfiguration().getLocales().get(0); }
        };
    }
}
