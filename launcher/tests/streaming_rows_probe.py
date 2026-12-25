"""Plays See all on the streaming pages (1.9.2, GitHub #10) with a made-up TMDB.

Which rows get the card, and that the page behind it goes on with exactly the titles of its own row: the region's, the
service's home country, a second country, a picked language. Then the poster page itself: page after page, a page that
comes short, titles that shift between pages, no internet, a row that is gone. The methods are the app's own (Streaming,
ServiceActivity) with the real SeeAll; Android, TMDB's answers and the views are small stand-ins. What it can't tell:
what the real TMDB sends, and how it looks.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


streaming = (src / "Streaming.java").read_text(encoding="utf-8")
service = (src / "ServiceActivity.java").read_text(encoding="utf-8")
own = "\n".join(block(streaming, s) for s in (
    "static final class Row {", "private static List<Row> tmdbRows(", "private static List<Row> fetchRegionRows(",
    "private static Row row(", "static JSONArray nextPage(", "static List<Nuvio.Item> titles(",
    "private static void add(List<Row> rows, Row r", "private static void add(List<Row> rows, String title",
    "private static List<Nuvio.Item> parseTmdb("))
page = "\n".join(block(service, s) for s in ("private void loadRow() {", "private static List<String> keys(", "private void more() {"))
card = block(service, "private View addSeeAll(")
at = card.rindex("new Intent(this")  # the one of a service; a folder's own (collections_probe.py) comes before it
opens = card[at:card.index(");\n", at)]
opens = opens[:-1] + ";"  # without startActivity's own bracket
item = block((src / "Nuvio.java").read_text(encoding="utf-8"), "static final class Item {")

PROBE = """package com.vesper.home;
import java.util.*;

class Context { Context getApplicationContext() { return this; } }
class Uri { static String encode(String s) { return s; } static String parse(String s) { return s; } }
class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } static String join(String d, List<String> l) { return String.join(d, l); } }
class JSONObject {
    final Map<String, Object> m = new HashMap<>();
    JSONObject(Object... kv) { for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); }
    long optLong(String k) { return m.containsKey(k) ? ((Number) m.get(k)).longValue() : 0; }
    long optLong(String k, long d) { return m.containsKey(k) ? ((Number) m.get(k)).longValue() : d; }
    int optInt(String k) { return (int) optLong(k); }
    int optInt(String k, int d) { return (int) optLong(k, d); }
    double optDouble(String k, double d) { return d; }
    String optString(String k) { return optString(k, ""); }
    String optString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    JSONArray optJSONArray(String k) { return (JSONArray) m.get(k); }
}
class JSONArray {
    final List<JSONObject> l;
    JSONArray(List<JSONObject> o) { l = o; }
    int length() { return l.size(); }
    int optInt(int i) { return 0; }
    JSONObject optJSONObject(int i) { return i < l.size() ? l.get(i) : null; }
}
class Prefs { String getString(String k, String d) { return d; } }
class U {
    static final String NUVIO = "nuvio", VESPERTV = "v", P_TMDB_LANG = "l";
    static Prefs prefs(Context c) { return new Prefs(); }
    static class Q { void execute(Runnable r) { r.run(); } void post(Runnable r) { r.run(); } }
    static final Q IO = new Q(), MAIN = new Q();
}
class R { static class string { static final int nv_under_min = 0, nv_left = 1, nv_pct_watched = 2, st_row_top10_movies = 10, st_row_popular_series = 11, st_row_popular_movies = 12, st_row_new_series = 13, st_row_new_movies = 14, st_row_top_rated = 15; } }
class Tr { static String s(int id, Object... a) { return "row " + id; } }
class Nuvio { static String duration(long ms) { return ""; } //ITEM
}
class Addons { static class HomeList { String base, genre; Object catalog; } }
class Stremio { static JSONArray catalogPage(String b, Object c, Object e, int skip) { throw new AssertionError("an add-on asked for a service's row"); } }

class Tmdb {
    static final String KEY = "SECRETKEY";
    static final List<String> asked = new ArrayList<>();
    static final Map<String, Integer> pages = new LinkedHashMap<>(); // what an address holds -> its pages; the last match counts
    static final Map<String, Integer> full = new LinkedHashMap<>(); // the same -> titles on its last page
    static boolean down;
    static int shortPage = -1, shifted = -1;

    static int of(Map<String, Integer> m, String url, int d) { for (String k : m.keySet()) if (all(url, k)) d = m.get(k); return d; }
    static boolean all(String url, String words) { for (String w : words.split(" ")) if (!(url + "&").contains(w)) return false; return true; }
    static JSONObject answer(String url) {
        if (url == null) return null;
        asked.add(url);
        if (down) return null;
        int at = url.indexOf("&page="), n = at < 0 ? 1 : Integer.parseInt(url.substring(at + 6)), pages = of(Tmdb.pages, url, 3);
        String base = at < 0 ? url : url.substring(0, at);
        List<JSONObject> l = new ArrayList<>();
        int titles = n > pages ? 0 : n == pages ? of(full, url, 20) : n == shortPage ? 19 : 20;
        for (int i = 0; i < titles; i++) {
            int no = (n - 1) * 20 + i - (n == shifted ? 3 : 0); // the order moved: three titles of the page before again
            String key = base.contains("/list/") ? "items" : "results";
            l.add(new JSONObject("id", (long) (Math.abs(base.hashCode() % 100_000) * 1000L + no + 1), "title", "T" + no + "@" + base, "name", "T" + no + "@" + base));
        }
        return new JSONObject("results", new JSONArray(l), "items", new JSONArray(l), "total_pages", (long) pages);
    }
}

class Streaming {
    static class Service { String key = "x", name = "Fjord", providers = "8", region = "US"; long tmdbList; }
    static class LocaleCfg {
        static final int MADE_HERE_MIN = //MIN
        ;
        static boolean wantsLocal(String r) { return !"US".equals(r); }
        static String madeHereLanguage(String l, String r) { return lang; }
        static String madeHereTitle(String t, String r) { return t + " from " + r; }
        static String madeHereTitle(String t, String r, String l) { return t + " from " + r + " in " + l; }
    }
    static String home = "US", second, lang;
    static String contentLanguage(Context c) { return "en"; }
    static String contentRegion(Context c) { return home; }
    static String secondRegion(Context c) { return second; }
    static String genreName(int id) { return null; }
    static JSONObject cachedObj(Context c, String u, long ms) { return Tmdb.answer(u); }
    static JSONArray cachedGet(Context c, String u, String key) { JSONObject o = Tmdb.answer(u); return o == null ? null : o.optJSONArray(key); }
    static JSONObject[] cachedObjAll(Context c, String[] urls, long ms) { JSONObject[] o = new JSONObject[urls.length]; for (int i = 0; i < o.length; i++) o[i] = Tmdb.answer(urls[i]); return o; }
    interface Cb { void done(List<Row> rows); }
    static void load(Context c, String key, Cb cb) { cb.done(rows()); }
    static final Service svc = new Service();
    static String fell;
    static List<Row> rows() { String[] fb = {null}; List<Row> r = tmdbRows(new Context(), svc, Tmdb.KEY, fb); fell = fb[0]; return r; }
//OWN
}

/** The poster page of one row: the app's own loading and paging, the views left out. */
class Page extends Context {
    Streaming.Service svc = Streaming.svc;
    String rowId;
    Addons.HomeList list;
    Streaming.Row row;
    SeeAll pager; int across() { return 6; }
    int focusAt = -1, drawn, failed;
    final List<Nuvio.Item> items = new ArrayList<>();
    Page(String id) { rowId = id; loadRow(); }
    boolean isFinishing() { return false; }
    boolean isDestroyed() { return false; }
    void gridAppend(int from) { Probe.is(drawn, from, "each title is drawn once"); drawn = items.size(); }
    void gridPictures(int r) {}
    void sayFailed() { failed++; }
    static void titles(JSONArray a, Addons.HomeList h, List<Nuvio.Item> its, List<String> keys) { throw new AssertionError("read as an add-on's titles"); }
    void down(int at) { focusAt = at; more(); }
    void toTheEnd() { for (int i = 0; i < 700; i++) down(Math.min(i, items.size() - 1)); }
//PAGE
}
class Intent {
    final Map<String, String> extras = new LinkedHashMap<>();
    Intent(Object a, Class<?> c) {}
    Intent putExtra(String k, String v) { extras.put(k, v); return this; }
}
class ServiceActivity {
    static final String EXTRA_ROW = "row", EXTRA_NAME = "list_name";
    final Streaming.Service svc = Streaming.svc;
    Intent opens(final Streaming.Row r) {
        return //OPENS
    }
}

public class Probe {
    static int checks;
    static void is(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static void yes(boolean b, String what) { is(true, b, what); }
    static void fresh() { Tmdb.asked.clear(); Tmdb.pages.clear(); Tmdb.full.clear(); Tmdb.down = false; Tmdb.shortPage = Tmdb.shifted = -1; Streaming.home = "US"; Streaming.second = Streaming.lang = null; Streaming.svc.tmdbList = 0; }

    /** Every row with a card: what its page shows next is the row's own list, asked at the row's own address. */
    static List<Streaming.Row> goesOn(int cards, String what) {
        List<Streaming.Row> rows = Streaming.rows(), with = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Streaming.Row r : rows) {
            is(r.id == null, r.from == null, what + ": the card and its address go together");
            if (r.id == null) continue;
            with.add(r);
            yes(ids.add(r.id), what + ": two rows are never the same row, " + r.id);
            yes(!r.id.contains(Tmdb.KEY), "the row's id doesn't hold the key");
            String list = r.items.get(0).title.substring(r.items.get(0).title.indexOf('@'));
            Page p = new Page(r.id);
            is(r.title, p.row.title, what + ": the page finds its own row again");
            is(20, p.items.size(), what + ": the row's titles at once");
            p.toTheEnd();
            is(60, p.items.size(), what + ": three pages, all of them: " + r.title);
            for (int i = 0; i < 60; i++) { is("T" + i + list, p.items.get(i).title, what + ": in TMDB's order"); is(r.items.get(0).type, p.items.get(i).type, what + ": films stay films, series series"); }
            is(0, p.failed, what + ": and it just ends");
        }
        is(cards, with.size(), what + ": rows with a card");
        return rows;
    }
    static Streaming.Row named(List<Streaming.Row> rows, String title) { for (Streaming.Row r : rows) if (r.title.equals(title)) return r; throw new AssertionError("no row " + title); }

    public static void main(String[] a) {
        fresh();
        goesOn(5, "a service in the US");
        fresh(); Streaming.svc.tmdbList = 77;
        List<Streaming.Row> rows = goesOn(5, "with a Top 10");
        is(null, rows.get(0).id, "the fixed Top 10 has no card"); is("row 10", rows.get(0).title, "and stays first");

        fresh(); Streaming.home = "BE"; Streaming.second = "FR";
        rows = goesOn(9, "Belgium, with France as second country");
        yes(named(rows, "movie from FR").from.contains("&with_origin_country=FR") && named(rows, "movie from FR").from.contains("&watch_region=BE"), "made in France, on the service in Belgium");
        yes(named(rows, "series from BE").from.contains("&with_origin_country=BE"), "made in Belgium");
        is("series from BE,movie from BE,series from FR,movie from FR,row 11,row 12,row 13,row 14,row 15", titles(rows), "the rows and their order as before");
        fresh(); Streaming.second = "FR";
        is("series from FR,movie from FR,row 11,row 12,row 13,row 14,row 15", titles(goesOn(7, "the US with a second country")), "the US gets none of its own");

        fresh(); Streaming.home = "IN"; Streaming.lang = "ta";
        rows = goesOn(7, "India, in Tamil");
        yes(named(rows, "movie from IN in ta").from.contains("&with_original_language=ta"), "Tamil goes on in Tamil");
        Tmdb.pages.put("/discover/tv with_original_language", 1); Tmdb.full.put("/discover/tv with_original_language", 2);
        rows = goesOn(7, "too few series in Tamil");
        yes(!named(rows, "series from IN").from.contains("with_original_language"), "all of India's, and it goes on that way");
        yes(named(rows, "movie from IN in ta").from.contains("&with_original_language=ta"), "the films still in Tamil");

        fresh(); Streaming.home = "BE"; Streaming.second = "FR";
        Tmdb.pages.put("watch_region=BE", 1); Tmdb.full.put("watch_region=BE", 0);
        rows = goesOn(5, "not in Belgium: the service's own country");
        is("US", Streaming.fell, "it fell back");
        for (Streaming.Row r : rows) yes(r.from.contains("&watch_region=US"), "and goes on there");

        // when there's a card
        fresh(); Tmdb.pages.put("/discover/", 1);
        for (Streaming.Row r : Streaming.rows()) is(null, r.id, "twenty titles and that is all: no card");
        fresh(); Tmdb.pages.put("/discover/", 1); Tmdb.full.put("/discover/", 7);
        for (Streaming.Row r : Streaming.rows()) { is(null, r.id, "seven titles: no card"); is(7, r.items.size(), "and all seven show"); }

        // a country's own rows need four titles, each of the four by itself
        for (String kind : new String[] {"tv", "movie"}) for (String cc : new String[] {"BE", "FR"}) for (int n = 3; n <= 4; n++) {
            fresh(); Streaming.home = "BE"; Streaming.second = "FR";
            String one = "/discover/" + kind, made = "with_origin_country=" + cc, row = (kind.equals("tv") ? "series" : "movie") + " from " + cc;
            Tmdb.pages.put(one + " " + made, 1); Tmdb.full.put(one + " " + made, n);
            String all = titles(Streaming.rows());
            is(n == 4, all.contains(row), n + " titles, " + row);
            is(n == 4 ? 9 : 8, all.split(",").length, "and only that one: " + row);
        }

        // TMDB's first page may come a title short as well: there's still more
        fresh(); Streaming.home = "BE"; Streaming.second = "FR"; Tmdb.shortPage = 1;
        for (Streaming.Row r : Streaming.rows()) {
            yes(r.id != null, "nineteen titles and more pages: the card, " + r.title);
            Page p = new Page(r.id); is(19, p.items.size(), "the nineteen at once"); p.toTheEnd(); is(59, p.items.size(), "then page 2 and 3, none twice");
        }

        // another second country or language in Settings: the row that was open is gone, never another list under its name
        for (String kind : new String[] {"series", "movie"}) {
            fresh(); Streaming.home = "BE"; Streaming.second = "FR";
            String fr = named(Streaming.rows(), kind + " from FR").id, be = named(Streaming.rows(), kind + " from BE").id;
            Streaming.second = "DE";
            Page p = new Page(fr); is(1, p.failed, "France was changed for Germany: that row is gone, " + kind); is(0, p.items.size(), "not one German title under France's name");
            is(kind + " from BE", new Page(be).row.title, "Belgium's own is still there");
            Streaming.second = "FR"; is(kind + " from FR", new Page(fr).row.title, "France again: found again");
            fresh(); Streaming.home = "IN"; Streaming.lang = "ta";
            String ta = named(Streaming.rows(), kind + " from IN in ta").id;
            Streaming.lang = "hi";
            p = new Page(ta); is(1, p.failed, "Tamil was changed for Hindi: that row is gone, " + kind); is(0, p.items.size(), "nothing in Hindi under Tamil's name");
            Streaming.lang = "ta"; is(kind + " from IN in ta", new Page(ta).row.title, "Tamil again: found again");
        }

        // what goes in the Intent
        fresh();
        Streaming.Row films = named(Streaming.rows(), "row 12");
        Intent i = new ServiceActivity().opens(films);
        is("{service=x, row=" + films.id + ", list_name=row 12}", i.extras, "the service, which row, and its name");
        yes(films.from.contains(Tmdb.KEY) && !i.extras.toString().contains(Tmdb.KEY) && !i.extras.toString().contains("http"), "never the address: it holds the key");

        // the page itself
        Tmdb.asked.clear();
        Page p = new Page(films.id);
        List<String> next = new ArrayList<>();
        for (String u : Tmdb.asked) if (u.contains("&page=")) next.add(u);
        is(0, next.size(), "no highlight yet and three rows more to go: nothing asked");
        p.down(11); is(20, p.items.size(), "the second row: not yet"); p.down(12); is(40, p.items.size(), "the last two rows: the next page");
        yes(Tmdb.asked.get(Tmdb.asked.size() - 1).equals(films.from + "&page=2"), "page 2 of the row's own address");
        p.down(39); is(60, p.items.size(), "page 3"); yes(Tmdb.asked.get(Tmdb.asked.size() - 1).endsWith("&page=3"), "by its number");
        Tmdb.shortPage = 2;
        p = new Page(films.id); p.toTheEnd(); is(59, p.items.size(), "a page one title short: the page after it still comes, no page twice");
        Tmdb.shortPage = -1; Tmdb.shifted = 2;
        p = new Page(films.id); p.toTheEnd(); is(57, p.items.size(), "titles that moved between two pages show once");
        fresh(); Tmdb.pages.put("/discover/", 400);
        p = new Page(films.id); p.toTheEnd(); is(500, p.items.size(), "it stops at 500"); is(25, Tmdb.asked.stream().filter(u -> u.contains("movie") && u.contains("popularity") && u.contains("region=US") && (u.contains("&page=") || u.equals(films.from))).count(), "after 25 pages");

        // no internet halfway: what's there stays, one line, nothing asked over and over
        fresh(); p = new Page(films.id); p.down(12); Tmdb.down = true; Tmdb.asked.clear(); p.toTheEnd();
        is(40, p.items.size(), "what was there stays"); is(1, p.failed, "said once"); is(1, Tmdb.asked.size(), "asked once");
        fresh(); Tmdb.down = true; p = new Page(films.id); is(1, p.failed, "no internet at all: it says so, never Loading for good"); is(null, p.pager, "and there's nothing to page");
        fresh(); Streaming.home = "BE"; p = new Page(films.id); is(1, p.failed, "another region meanwhile: that row is gone, and it says so"); is(0, p.items.size(), "never another row's titles");
        System.out.println("PASS: " + checks + " streaming row checks with the app's own methods");
    }
    static String titles(List<Streaming.Row> rows) { StringBuilder b = new StringBuilder(); for (Streaming.Row r : rows) b.append(b.length() == 0 ? "" : ",").append(r.title); return b.toString(); }
}
"""

least = streaming[streaming.index("MADE_HERE_MIN = ") + 16:]
probe = PROBE.replace("//MIN", least[:least.index(";")]).replace("//ITEM", item).replace("//OWN", own).replace("//PAGE", page).replace("//OPENS", opens)

work = Path(tempfile.mkdtemp())
try:
    (work / "Probe.java").write_text(probe, encoding="utf-8")
    shutil.copy(src / "SeeAll.java", work / "SeeAll.java")
    java = os.environ.get("JAVA_HOME")
    if not java and Path("/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home").is_dir():
        java = "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    tool = (lambda n: str(Path(java) / "bin" / n)) if java else (lambda n: n)
    built = subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work), str(work / "Probe.java"), str(work / "SeeAll.java")],
                           capture_output=True, text=True)
    if built.returncode:
        print(built.stdout + built.stderr)
        sys.exit("FAILED: the probe doesn't compile with the app's own methods")
    ran = subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", str(work), "com.vesper.home.Probe"], capture_output=True, text=True)
    print((ran.stdout + ran.stderr).strip())
    sys.exit(ran.returncode)
finally:
    shutil.rmtree(work, ignore_errors=True)
