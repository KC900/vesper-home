"""Runs the lookups that give a title its ids (Streaming.java) with a made-up TMDB, up to the link a player app gets.

A title an app or add-on named exactly (an IMDb id) must never go out with the TMDB id of a namesake, whatever was
opened or looked up before (Codex's second 1.8.0 review, F3). The methods are the app's own; Android, TMDB's answers
and starting an app are small stand-ins. What it can't tell: what a player does with the link.
"""
from pathlib import Path
import os
import re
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
addons = (src / "Addons.java").read_text(encoding="utf-8")
item = block((src / "Nuvio.java").read_text(encoding="utf-8"), "static final class Item {")
details = block(streaming, "static Details tmdbDetails(")
own_ids = details[details.index('JSONObject ext = o.optJSONObject("external_ids");'):details.index("String date = ")]

PROBE = """package com.vesper.home;
import java.util.*;

class Context { Context getApplicationContext() { return this; } }
class Uri { static String encode(String s) { return s; } static String parse(String s) { return s; } }
class Intent { static final String ACTION_VIEW = "view"; final String link; Intent(String a, String l) { link = l; } Intent setPackage(String p) { return this; } }
class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } static String join(String d, List<String> l) { return String.join(d, l); } }
class JSONObject {
    final Map<String, Object> m = new HashMap<>();
    JSONObject(Object... kv) { for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); }
    long optLong(String k, long d) { return m.containsKey(k) ? ((Number) m.get(k)).longValue() : d; }
    String optString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    JSONArray optJSONArray(String k) { return (JSONArray) m.get(k); }
    JSONObject optJSONObject(String k) { return (JSONObject) m.get(k); }
}
class JSONArray {
    final List<JSONObject> l;
    JSONArray(JSONObject... o) { l = Arrays.asList(o); }
    int length() { return l.size(); }
    JSONObject optJSONObject(int i) { return i < l.size() ? l.get(i) : null; }
}
class U { static final String VESPERTV = "com.nox.nox_iptv"; }
class R { static class string { static final int nv_under_min = 0, nv_left = 1, nv_pct_watched = 2; } }
class Tr { static String s(int id, Object... a) { return ""; } }
class Apps { static boolean start(Context c, Intent i) { Probe.link = i.link; return true; } static void noteLaunch(Context c, String p) {} }
class Addons {
@ADDONS@
}
class Nuvio {
    static String duration(long ms) { return ""; }
@ITEM@
}
class Details { String imdbId; }

class Streaming {
    /** TMDB's answers by the part of the link after /3/ and before the key; null where it can't be reached. */
    static final Map<String, Object> tmdb = new HashMap<>();
    static int asked;
    static String tmdbKey(Context c) { return "k"; }
    static Object answer(String url) { asked++; return tmdb.get(url.substring("https://api.themoviedb.org/3/".length()).replaceAll("[?]api_key=k", "").replaceAll("^(find/tt\\\\d+).*", "$1")); }
    static JSONObject cachedObj(Context c, String url) { return (JSONObject) answer(url); }
    static JSONArray cachedGet(Context c, String url, String key) { return (JSONArray) answer(url); }
    static boolean openApp(Context c, String p, String t) { Probe.link = "app"; return true; }
    static void details(Nuvio.Item it, JSONObject o) { Details d = new Details(); @OWN_IDS@ }
@STREAMING@
    static class LocaleCfg {
@LOCALE@
    }
}

public class Probe {
    static String link;
    static int checks;
    static final Context c = new Context();
    static void is(Object want, Object got, String what) {
        checks++;
        if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got);
    }
    static Nuvio.Item item(String imdb, String title) { Nuvio.Item it = new Nuvio.Item(); it.imdbId = imdb; it.title = title; it.type = "movie"; return it; }
    /** The links VesperTV and Nuvio get for it, after the lookups each of them starts (Streaming.openIn's order). */
    static String vesperTv(Nuvio.Item it) {
        String imdb = null;
        if (Streaming.LocaleCfg.missesAnId(it.imdbId, it.linkId())) {
            if (it.tmdbId <= 0) it.tmdbId = Addons.tmdbOf(it.imdbId);
            Streaming.resolveTmdb(c, it);
            imdb = Streaming.resolveImdbId(c, it);
        }
        Streaming.launchTitle(c, it, U.VESPERTV, imdb);
        return link;
    }
    static String nuvio(Nuvio.Item it) {
        if (it.tmdbId <= 0 && TextUtils.isEmpty(it.imdbId)) Streaming.resolveTmdb(c, it);
        Streaming.launchTitle(c, it, "nuvio", null);
        return link;
    }

    public static void main(String[] args) {
        Map<String, Object> t = Streaming.tmdb;
        t.put("find/tt1", new JSONObject("movie_results", new JSONArray(new JSONObject("id", 1, "backdrop_path", "/own.jpg"))));
        t.put("find/tt2", new JSONObject("movie_results", new JSONArray(), "tv_results", new JSONArray())); // TMDB doesn't know it
        t.put("search/movie&query=Same name", new JSONArray(new JSONObject("id", 42, "backdrop_path", "/namesake.jpg")));
        t.put("movie/42/external_ids", new JSONObject("imdb_id", "tt42"));
        t.put("movie/7/external_ids", new JSONObject("imdb_id", "tt7"));

        is("vespertv://title?type=movie&imdb=tt1&tmdb=1", vesperTv(item("tt1", "Same name")), "found by its IMDb id: both ids");
        String only = "vespertv://title?type=movie&imdb=tt2", by = "nuvio://movie/tt2";

        Nuvio.Item it = item("tt2", "Same name");
        is(only, vesperTv(it), "TMDB doesn't know its IMDb id: that id alone, not a namesake's number next to it");
        is(only, vesperTv(it), "nor the second time");
        is(by, nuvio(it), "Nuvio gets its own id too");
        is(null, it.poster, "and no namesake's picture");
        is(null, it.tmdbPath(), "or logo");
        is("vespertv://title?type=movie&imdb=tt3", vesperTv(item("tt3", "Same name")), "TMDB out of reach for that question: the same");

        // Continue watching guessed it by name; then Details opened, and back on Home
        it = item("tt2", "Same name");
        it.matched(42, false);
        it.guessed = true;
        Streaming.resolveTmdb(c, it);
        is(42L, it.tmdbId, "Details shows what was found by name");
        Streaming.details(it, new JSONObject("external_ids", new JSONObject("imdb_id", "tt42")));
        is("tt2", it.imdbId, "but a namesake's IMDb id never replaces its own");
        is(null, it.tmdbPath(), "back on Home: no namesake's logo");
        is(only, vesperTv(it), "opened after that: its own id");
        is(by, nuvio(it), "in Nuvio as well");

        // the guess came first, and TMDB knows the exact id by now
        it = item("tt1", "Same name");
        it.matched(42, false);
        it.guessed = true;
        is("vespertv://title?type=movie&imdb=tt1&tmdb=1", vesperTv(it), "the exact answer wins over the guess");
        is("movie/1", it.tmdbPath(), "and is sure from then on");

        // only a name: the best guess there is, one title all the way
        it = item(null, "Same name");
        is("vespertv://title?type=movie&imdb=tt42&tmdb=42", vesperTv(it), "known by name only: both ids of the one that was found");
        is("vespertv://title?type=movie&imdb=tt42&tmdb=42", vesperTv(it), "the second time too");
        is("nuvio://tmdb/movie/42", nuvio(it), "and the same one in Nuvio");
        is(null, it.tmdbPath(), "still a guess, so no logo");

        it = item("tmdb:7", "Same name");
        is("vespertv://title?type=movie&imdb=tt7&tmdb=7", vesperTv(it), "a title from a service's page: its IMDb id is looked up");
        is("tt7", it.imdbId, "and kept, as it's sure");
        Streaming.asked = 0;
        is("vespertv://title?type=movie&imdb=tt7&tmdb=7", vesperTv(it), "then both are known");
        is(0, Streaming.asked, "without asking again");
        is("app", link = vesperTv(item(null, "Nobody knows it")), "nothing found: the app itself");
        System.out.println("PASS: a title's own ids, up to the player's link (" + checks + " checks)");
    }
}
"""

members = ["static void resolveTmdb(", "private static void useMatch(", "static final class Art {", "private static boolean launchTitle(",
           "static String resolveImdbId("]
locale = ["static String vesperTvUri(", "static boolean missesAnId("]
ids = re.findall(r"[^\n]*static final java\.util\.regex\.Pattern (?:IMDB_ID|TMDB_ID)[^;]*;|[^\n]*static final Pattern (?:IMDB_ID|TMDB_ID)[^;]*;", addons)


def run():
    home = os.environ.get("JAVA_HOME")
    tool = lambda n: str(Path(home) / "bin" / n) if home else n
    work = Path(tempfile.mkdtemp(prefix="vesper-ids-"))
    try:
        text = PROBE.replace("@ITEM@", item).replace("@OWN_IDS@", own_ids)
        text = text.replace("@ADDONS@", "\n".join(ids + [block(addons, "static String imdbOf("), block(addons, "static long tmdbOf(")]))
        text = text.replace("@STREAMING@", "\n".join(block(streaming, m) for m in members).replace("private static boolean launchTitle", "static boolean launchTitle"))
        text = text.replace("@LOCALE@", "\n".join(block(streaming, m) for m in locale)).replace("import java.util.*;", "import java.util.*;\nimport java.util.regex.Pattern;", 1)
        (work / "Probe.java").write_text(text, encoding="utf-8")
        subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out"), str(work / "Probe.java")], check=True)
        done = subprocess.run([tool("java"), "-cp", str(work / "out"), "com.vesper.home.Probe"])
        sys.exit(done.returncode)
    finally:
        shutil.rmtree(work, ignore_errors=True)


run()
