package com.vesper.home;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Type on your phone (1.9.2): the page behind the QR code in Search. What you type there appears in Search on the TV,
 * and a film you tap opens on it. {@link PhoneSetup} serves it, with its random address and limits, but while this page
 * is up nothing of the setup answers: no keys, backup, photos or apps, whatever is asked. It has no Context, so it
 * couldn't. Runs while Search is open (SearchSheet). Plain Java, so the checks can ask it everything.
 */
final class PhoneSearch {
    /** The TV's side. {@link #typed} and {@link #open} come in the order of asking, off the main thread. */
    interface Tv {
        /** The newest text, for the TV's own search field. */
        void typed(String text);
        /** Films and series for it, best match first; waits for TMDB. */
        List<Nuvio.Item> search(String text);
        /** A film's poster as it came from TMDB, or null. */
        byte[] poster(Nuvio.Item it);
        /** Its Details on the TV. */
        void open(Nuvio.Item it, String text);
        /** The phone is there. */
        void asked();
        /** There's a TMDB key: without one, Search only finds apps. */
        boolean hasKey();
    }

    private static final String HTML = "text/html; charset=utf-8";
    static final int NOTHING = 0, PAGE = 1, FIND = 2, POSTER = 3, OPEN = 4;
    /** The longest text the TV takes, and the most a request may carry for it. */
    static final int MAX_TEXT = 100, MAX_BODY = 2048;
    /** The films it has shown the phone, so that only those can be opened: this many, the newest stay. */
    static final int MAX_SHOWN = 200;

    private final Tv tv;
    private long newest = -1;
    private final Map<String, Nuvio.Item> shown = new LinkedHashMap<String, Nuvio.Item>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Nuvio.Item> eldest) { return size() > MAX_SHOWN; }
    };

    PhoneSearch(Tv tv) { this.tv = tv; }

    /** All there is to ask. {@code sub}: the address after the random part. */
    static int route(String method, String sub) {
        if ("GET".equals(method)) return "/".equals(sub) ? PAGE : "/poster".equals(sub) ? POSTER : NOTHING;
        if ("POST".equals(method)) return "/find".equals(sub) ? FIND : "/open".equals(sub) ? OPEN : NOTHING;
        return NOTHING;
    }

    /** Answers one request that had the right address. {@code body}: what came with it, null when it was too much. */
    void answer(OutputStream out, String token, String method, String sub, String query, byte[] body) throws Exception {
        int what = route(method, sub);
        if (what == NOTHING) {
            PhoneSetup.sendText(out, 404, HTML, expiredPage());
            return;
        }
        tv.asked();
        if (what == PAGE) {
            PhoneSetup.sendText(out, 200, HTML, page(token, tv.hasKey()));
        } else if (body == null) {
            PhoneSetup.sendText(out, 413, "text/plain", "");
        } else if (what == FIND) {
            long n = 0;
            try { n = Long.parseLong(PhoneSetup.queryParam(query, "n")); } catch (NumberFormatException ignored) {}
            find(out, n, clean(new String(body, StandardCharsets.UTF_8)));
        } else {
            Nuvio.Item it;
            synchronized (shown) { it = shown.get(PhoneSetup.queryParam(query, "id")); }
            byte[] picture = it != null && what == POSTER ? tv.poster(it) : null;
            if (it == null || what == POSTER && picture == null) PhoneSetup.sendText(out, 404, "text/plain", "");
            else if (what == POSTER) PhoneSetup.sendBytes(out, 200, "image/jpeg", picture);
            else {
                tv.open(it, clean(new String(body, StandardCharsets.UTF_8)));
                PhoneSetup.sendJson(out, 200, "{\"ok\":true}");
            }
        }
    }

    /** {@code n} grows with every text the phone sends: one that was overtaken on the way changes nothing any more. */
    private void find(OutputStream out, long n, String text) throws Exception {
        synchronized (this) {
            if (n > newest) {
                newest = n;
                tv.typed(text);
            }
        }
        List<Nuvio.Item> found = text.length() < 2 ? new ArrayList<>() : tv.search(text);
        synchronized (shown) { for (Nuvio.Item it : found) shown.put(id(it), it); }
        PhoneSetup.sendJson(out, 200, json(found));
    }

    static String id(Nuvio.Item it) { return it.type + "-" + it.tmdbId; }

    /** One line, no control characters, not endless. */
    static String clean(String text) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.length() && b.length() < MAX_TEXT; i++) {
            char ch = text.charAt(i);
            b.append(ch < 0x20 || ch == 0x7F || ch == '\u2028' || ch == '\u2029' ? ' ' : ch);
        }
        if (b.length() > 0 && Character.isHighSurrogate(b.charAt(b.length() - 1))) b.setLength(b.length() - 1); // half an emoji
        return b.toString().trim();
    }

    /** What the phone's list shows: {"titles":[{"id","t" the name,"s" film or series and the year}]}. */
    static String json(List<Nuvio.Item> found) {
        StringBuilder b = new StringBuilder("{\"titles\":[");
        for (Nuvio.Item it : found) {
            String kind = "series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film);
            if (b.charAt(b.length() - 1) == '}') b.append(',');
            b.append("{\"id\":").append(PhoneSetup.js(id(it))).append(",\"t\":").append(PhoneSetup.js(it.title == null ? "" : it.title))
                    .append(",\"s\":").append(PhoneSetup.js(it.year == null || it.year.isEmpty() ? kind : kind + " \u00b7 " + it.year)).append('}');
        }
        return b.append("]}").toString();
    }

    private static final String LOOK = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<title>Vesper Home</title><style>"
            + ":root{color-scheme:dark}body{margin:0;background:#0b0f18;color:#f3f5fa;font-family:-apple-system,BlinkMacSystemFont,sans-serif;padding:20px 16px 48px}"
            + ".wrap{max-width:520px;margin:0 auto}h1{font-size:22px;margin:0 0 4px}p{color:#9ca5b8;font-size:14px;line-height:1.5;margin:0 0 16px}"
            + "input{width:100%;box-sizing:border-box;padding:14px;border-radius:12px;border:1px solid rgba(255,255,255,.18);background:#121826;color:#fff;font-size:17px;-webkit-appearance:none}"
            + "input:focus{outline:none;border-color:#ffb36b}.top{position:sticky;top:0;background:#0b0f18;padding:4px 0 8px}"
            + ".msg{font-size:13px;color:#8be29b;min-height:18px;margin:8px 2px 0;line-height:1.4}.err{color:#ff8686}"
            + ".film{display:flex;align-items:center;gap:14px;width:100%;box-sizing:border-box;padding:9px 6px;border:0;border-top:1px solid rgba(255,255,255,.08);"
            + "background:none;color:inherit;font:inherit;text-align:left;cursor:pointer}.film:first-child{border-top:0}.film:active{background:rgba(255,255,255,.07)}"
            + ".film img{width:46px;height:69px;border-radius:7px;background:#1a2030;object-fit:cover;flex:none}"
            + ".film b{display:block;font-size:15px;font-weight:600}.film small{color:#9ca5b8;font-size:12.5px}"
            + "</style></head><body><div class=wrap>";

    /** The page. The films' names come later, from {@link #json}, and go in as text. */
    static String page(String token, boolean hasKey) {
        String where = PhoneSetup.path(R.string.search_rail_page, R.string.page_setup);
        return LOOK + "<h1>Vesper Home</h1><p>" + PhoneSetup.html(Tr.s(R.string.pt_sub)) + "</p>"
                + (hasKey ? "" : "<p class=err>" + PhoneSetup.html(Tr.s(R.string.pt_no_key, PhoneSetup.MARK1), PhoneSetup.bold(where)) + "</p>")
                + "<div class=top><input id=q type=search enterkeyhint=search autocomplete=off autocorrect=off spellcheck=false autofocus maxlength=" + MAX_TEXT
                + " placeholder='" + PhoneSetup.html(Tr.s(R.string.sr_hint)) + "'><div id=msg class=msg></div></div><div id=list></div></div><script>"
                + "var base=" + PhoneSetup.js("/" + token) + ",noTv=" + PhoneSetup.js(Tr.s(R.string.pt_no_tv)) + ",isOpen=" + PhoneSetup.js(Tr.s(R.string.pt_open, "%1$s"))
                + ",none=" + PhoneSetup.js(Tr.s(R.string.sr_no_matches, "%1$s")) + ",hasKey=" + hasKey + ",n=Date.now(),wait=0;"
                + "function el(i){return document.getElementById(i)}var q=el('q'),list=el('list'),msg=el('msg');"
                + "function say(t,bad){msg.textContent=t;msg.className=bad?'msg err':'msg'}"
                + "function put(t,v){return t.split('%1$s').join(v)}"
                + "function ask(what,text){return fetch(base+what,{method:'POST',body:text}).then(function(r){if(!r.ok)throw 0;return r.json()})}"
                + "function find(){clearTimeout(wait);var my=++n,text=q.value.trim();"
                + "ask('/find?n='+my,text).then(function(d){if(my===n)show(d.titles,text)}).catch(function(){if(my===n)say(noTv,true)})}"
                + "function show(films,text){list.textContent='';say(!films.length&&text.length>1&&hasKey?put(none,text):'',false);films.forEach(function(f){"
                + "var b=document.createElement('button'),i=document.createElement('img'),s=document.createElement('span'),t=document.createElement('b'),y=document.createElement('small');"
                + "b.type='button';b.className='film';i.alt='';i.src=base+'/poster?id='+encodeURIComponent(f.id);t.textContent=f.t;y.textContent=f.s;"
                + "s.appendChild(t);s.appendChild(y);b.appendChild(i);b.appendChild(s);b.onclick=function(){open1(f,text)};list.appendChild(b)})}"
                + "function open1(f,text){q.blur();ask('/open?id='+encodeURIComponent(f.id),text).then(function(){say(put(isOpen,f.t),false)}).catch(function(){say(noTv,true)})}"
                + "q.addEventListener('input',function(){clearTimeout(wait);wait=setTimeout(find,300)});"
                + "q.addEventListener('keydown',function(e){if(e.key==='Enter'){find();q.blur()}});"
                + "</script></body></html>";
    }

    /** Search has closed since, or the address is from another time. */
    static String expiredPage() {
        return LOOK + "<h1>" + PhoneSetup.html(Tr.s(R.string.pt_closed)) + "</h1><p>" + PhoneSetup.html(Tr.s(R.string.pt_closed_text)) + "</p></div></body></html>";
    }
}
