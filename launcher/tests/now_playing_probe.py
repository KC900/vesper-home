"""Runs the song at the top (NowPlaying.java, as it is in the app) against a pretend Android (1.9.0, Codex's recheck).

Android's media sessions, notification access and pictures are small stand-ins: a music app's details and cover come as a
fresh copy each time Vesper asks (as from another app), and the small cover is made on a worker that runs only when the
probe says so, so a second change can come while the first cover is still being made.
What it can't tell: how quickly a real TV's music apps answer, and what a real Android 14 does when the access is taken
back and given again quickly (here: it lets go of Vesper's listener at once and says so later, as Codex read in Android).
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"

FAKES = {
"android/os/Build.java": """package android.os;
public class Build { public static class VERSION { public static int SDK_INT = 34; } }""",
"android/os/Handler.java": """package android.os;
import java.util.*;
public class Handler {
    public final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    public boolean post(Runnable r) { queue.add(r); return true; }
    public void runAll() { while (!queue.isEmpty()) queue.poll().run(); }
}""",
"android/content/ComponentName.java": """package android.content;
public class ComponentName {
    final String p, c;
    public ComponentName(String p, String c) { this.p = p; this.c = c; }
    @Override public boolean equals(Object o) { return o instanceof ComponentName && ((ComponentName) o).p.equals(p) && ((ComponentName) o).c.equals(c); }
    @Override public int hashCode() { return p.hashCode() * 31 + c.hashCode(); }
}""",
"android/content/ContentResolver.java": """package android.content;
public class ContentResolver { }""",
"android/content/Context.java": """package android.content;
public class Context {
    public static final String NOTIFICATION_SERVICE = "notification", MEDIA_SESSION_SERVICE = "media_session";
    public Object notifications, sessions;
    public Context getApplicationContext() { return this; }
    public String getPackageName() { return "com.vesper.home"; }
    public ContentResolver getContentResolver() { return new ContentResolver(); }
    public Object getSystemService(String n) { return NOTIFICATION_SERVICE.equals(n) ? notifications : MEDIA_SESSION_SERVICE.equals(n) ? sessions : null; }
}""",
"android/app/NotificationManager.java": """package android.app;
public class NotificationManager {
    public boolean granted;
    public boolean isNotificationListenerAccessGranted(android.content.ComponentName c) { return granted; }
}""",
"android/provider/Settings.java": """package android.provider;
public class Settings { public static class Secure { public static String getString(android.content.ContentResolver r, String k) { return null; } } }""",
"android/graphics/Bitmap.java": """package android.graphics;
public class Bitmap {
    public enum Config { ARGB_8888, HARDWARE }
    public final String name;
    final int w, h;
    boolean recycled;
    public Bitmap(String name, int w, int h) { this.name = name; this.w = w; this.h = h; }
    public boolean isRecycled() { return recycled; }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    public Config getConfig() { return Config.ARGB_8888; }
    public Bitmap copy(Config c, boolean mutable) { return new Bitmap(name, w, h); }
    public static Bitmap createBitmap(Bitmap b, int x, int y, int w, int h) { return new Bitmap(b.name, w, h); }
    public static Bitmap createScaledBitmap(Bitmap b, int w, int h, boolean filter) { return new Bitmap(b.name, w, h); }
    public boolean sameAs(Bitmap o) { return o != null && o.name.equals(name) && o.w == w && o.h == h; }
    public void recycle() { recycled = true; }
}""",
"android/media/AudioAttributes.java": """package android.media;
public class AudioAttributes { public int type; public int getContentType() { return type; } }""",
"android/media/MediaMetadata.java": """package android.media;
import java.util.*;
public class MediaMetadata {
    public static final String METADATA_KEY_TITLE = "title", METADATA_KEY_DISPLAY_TITLE = "display_title", METADATA_KEY_ARTIST = "artist",
            METADATA_KEY_ALBUM_ARTIST = "album_artist", METADATA_KEY_DISPLAY_SUBTITLE = "display_subtitle",
            METADATA_KEY_ALBUM_ART = "album_art", METADATA_KEY_ART = "art";
    public final Map<String, Object> m = new HashMap<>();
    public CharSequence getText(String k) { Object o = m.get(k); return o instanceof CharSequence ? (CharSequence) o : null; }
    public android.graphics.Bitmap getBitmap(String k) { Object o = m.get(k); return o instanceof android.graphics.Bitmap ? (android.graphics.Bitmap) o : null; }
    /** As it reaches Vesper from the music app: a copy, its picture a new one too. */
    public MediaMetadata copy() {
        MediaMetadata c = new MediaMetadata();
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object v = e.getValue();
            if (v instanceof android.graphics.Bitmap) { android.graphics.Bitmap b = (android.graphics.Bitmap) v; v = new android.graphics.Bitmap(b.name, b.getWidth(), b.getHeight()); }
            c.m.put(e.getKey(), v);
        }
        return c;
    }
}""",
"android/media/session/PlaybackState.java": """package android.media.session;
public class PlaybackState { final int s; public PlaybackState(int s) { this.s = s; } public int getState() { return s; } }""",
"android/media/session/MediaSession.java": """package android.media.session;
public class MediaSession { public static class Token { } }""",
"android/media/session/MediaController.java": """package android.media.session;
import java.util.*;
public class MediaController {
    public static class Callback {
        public void onPlaybackStateChanged(PlaybackState state) { }
        public void onMetadataChanged(android.media.MediaMetadata metadata) { }
        public void onAudioInfoChanged(PlaybackInfo info) { }
        public void onSessionDestroyed() { }
    }
    public static class PlaybackInfo {
        android.media.AudioAttributes a;
        public android.media.AudioAttributes getAudioAttributes() { return a; }
    }
    final MediaSession.Token token = new MediaSession.Token();
    public String pkg;
    public int state, kind;
    public android.media.MediaMetadata meta = new android.media.MediaMetadata();
    public final List<Callback> callbacks = new ArrayList<>();
    public int stateAsked, kindAsked, detailsAsked;
    public MediaController(String pkg) { this.pkg = pkg; }
    public void registerCallback(Callback c, android.os.Handler h) { callbacks.add(c); }
    public void unregisterCallback(Callback c) { callbacks.remove(c); }
    public android.media.MediaMetadata getMetadata() { detailsAsked++; return meta.copy(); }
    public PlaybackState getPlaybackState() { stateAsked++; return new PlaybackState(state); }
    public String getPackageName() { return pkg; }
    public PlaybackInfo getPlaybackInfo() { kindAsked++; PlaybackInfo i = new PlaybackInfo(); i.a = new android.media.AudioAttributes(); i.a.type = kind; return i; }
    public MediaSession.Token getSessionToken() { return token; }
}""",
"android/media/session/MediaSessionManager.java": """package android.media.session;
import java.util.*;
public class MediaSessionManager {
    public interface OnActiveSessionsChangedListener { void onActiveSessionsChanged(List<MediaController> controllers); }
    public final List<MediaController> active = new ArrayList<>();
    public final List<OnActiveSessionsChangedListener> listeners = new ArrayList<>();
    public android.app.NotificationManager access;
    public void addOnActiveSessionsChangedListener(OnActiveSessionsChangedListener l, android.content.ComponentName c, android.os.Handler h) {
        if (!access.granted) throw new SecurityException("no notification access");
        listeners.add(l);
    }
    public void removeOnActiveSessionsChangedListener(OnActiveSessionsChangedListener l) { listeners.remove(l); }
    public List<MediaController> getActiveSessions(android.content.ComponentName c) {
        if (!access.granted) throw new SecurityException("no notification access");
        return new ArrayList<>(active);
    }
}""",
"com/vesper/home/U.java": """package com.vesper.home;
import java.util.*;
final class U {
    static final android.os.Handler MAIN = new android.os.Handler();
    /** The picture worker: runs only when the probe says so. */
    static final Jobs IMG = new Jobs();
    static final class Jobs {
        final ArrayDeque<Runnable> queue = new ArrayDeque<>();
        void execute(Runnable r) { queue.add(r); }
    }
}""",
"com/vesper/home/Probe.java": """package com.vesper.home;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.*;
import java.lang.reflect.Field;
import java.util.*;

public class Probe {
    static int checks;
    static void truth(boolean ok, String what) {
        checks++;
        if (!ok) { System.out.println("FAIL: song at the top: " + what); System.exit(1); }
    }

    static NotificationManager access;
    static MediaSessionManager android;
    static NowPlaying np;
    static String shown;
    static Bitmap shownCover;
    static int coversShown;
    /** Every song the pill was told about, with its cover: "title | cover". */
    static final List<String> pairs = new ArrayList<>();
    static final int SIZE = 48;

    static void fresh() {
        U.MAIN.queue.clear();
        U.IMG.queue.clear();
        access = new NotificationManager();
        access.granted = true;
        android = new MediaSessionManager();
        android.access = access;
        Context c = new Context();
        c.notifications = access;
        c.sessions = android;
        shown = null;
        shownCover = null;
        coversShown = 0;
        pairs.clear();
        np = new NowPlaying(c, (title, artist, cover) -> {
            shown = title;
            shownCover = cover;
            if (cover != null) coversShown++;
            pairs.add(title + " | " + (cover == null ? "-" : cover.name));
        });
    }

    static MediaController session(String pkg, String title, int state, int kind, boolean cover) {
        MediaController s = new MediaController(pkg);
        s.state = state;
        s.kind = kind;
        if (title != null) s.meta.m.put(MediaMetadata.METADATA_KEY_TITLE, title);
        s.meta.m.put(MediaMetadata.METADATA_KEY_ARTIST, "Artist");
        if (cover) s.meta.m.put(MediaMetadata.METADATA_KEY_ALBUM_ART, new Bitmap(pkg + " cover", 1000, 1000));
        return s;
    }

    static void played(MediaController s) { for (MediaController.Callback cb : new ArrayList<>(s.callbacks)) cb.onPlaybackStateChanged(new PlaybackState(s.state)); }
    static void newSong(MediaController s) { for (MediaController.Callback cb : new ArrayList<>(s.callbacks)) cb.onMetadataChanged(s.meta.copy()); }
    static void covers() { while (!U.IMG.queue.isEmpty()) U.IMG.queue.poll().run(); U.MAIN.runAll(); }

    @SuppressWarnings("unchecked")
    static List<Object> watched() throws Exception {
        Field f = NowPlaying.class.getDeclaredField("watched");
        f.setAccessible(true);
        return (List<Object>) f.get(np);
    }

    static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** The music apps' big pictures Vesper still holds. */
    static int bigPictures() throws Exception {
        int n = 0;
        for (Object w : watched()) if (field(w, "art") != null) n++;
        return n;
    }

    public static void main(String[] a) throws Exception {
        final int PLAYING = NowPlaying.PLAYING, PAUSED = NowPlaying.PAUSED, MOVIE = NowPlaying.CONTENT_MOVIE, MUSIC = NowPlaying.CONTENT_MUSIC;

        // 1. Two changes before the first cover is made: one cover is made, not two (Codex planted this one: it slipped through)
        fresh();
        MediaController music = session("music.app", "Harbour Lights", PLAYING, 0, true);
        android.active.add(music);
        np.covers(SIZE);
        np.start();
        truth(U.IMG.queue.size() == 1, "the song's cover is being made");
        played(music);
        played(music);
        truth(U.IMG.queue.size() == 1, "two more changes before it's made: still one being made, not three");
        covers();
        truth("Harbour Lights".equals(shown) && shownCover != null && shownCover.getWidth() == SIZE && shownCover.getHeight() == SIZE,
                "the song with its cover, at the pill's size");
        truth(coversShown == 1, "shown once");

        // 2. Only the song shown keeps its big picture; a session that can't be shown isn't asked more than it needs
        fresh();
        MediaController untitled = session("radio.app", null, PLAYING, 0, true);
        MediaController video = session("video.app", "A Film", PLAYING, MOVIE, true);
        music = session("music.app", "Harbour Lights", PLAYING, MUSIC, true);
        MediaController paused = session("other.app", "Night Drive", PAUSED, 0, true);
        android.active.addAll(Arrays.asList(untitled, video, music, paused));
        np.covers(SIZE);
        np.start();
        truth(bigPictures() == 0, "while the cover is made, no session's big picture is kept, the shown one's is lent to the worker only (Codex)");
        truth(untitled.stateAsked == 0 && untitled.kindAsked == 0, "a session with no title: not asked what it plays or whether it plays");
        truth(video.kindAsked >= 1, "a playing session is asked what it plays");
        truth(paused.stateAsked == 0 && paused.kindAsked == 0, "past the one shown: nothing asked");
        covers();
        truth("Harbour Lights".equals(shown) && shownCover != null && shownCover.name.equals("music.app cover"), "the music, not the film, with its own cover");
        truth(bigPictures() == 0, "once made: only the small copy");

        // 3. The other song starts and this one pauses: its picture was let go of, so it's read again, once
        int before = paused.detailsAsked;
        music.state = PAUSED;
        played(music);
        paused.state = PLAYING;
        played(paused);
        truth(paused.detailsAsked == before + 1, "its cover read again, once");
        covers();
        truth("Night Drive".equals(shown) && shownCover != null && shownCover.name.equals("other.app cover"), "the other song, with its cover");

        // 4. A music session that turns to a video, with no word from Android: gone with the next change
        paused.kind = MOVIE;
        played(paused);
        truth(shown == null, "a session that now says it's a video: nothing shown");

        // 5. The words, then the cover again, while the first cover is still being made: the late one is dropped
        fresh();
        music = session("music.app", "Harbour Lights", PLAYING, 0, true);
        android.active.add(music);
        np.covers(SIZE);
        np.start();
        truth(U.IMG.queue.size() == 1, "a cover on its way");
        np.covers(0);
        truth("Harbour Lights".equals(shown) && shownCover == null, "Song and artist: the words at once");
        np.covers(SIZE);
        truth(U.IMG.queue.size() == 2, "the cover again: made anew");
        covers();
        truth(coversShown == 1 && shownCover != null, "the one made for the earlier choice is dropped: the pill changes once");
        np.covers(0);
        np.covers(SIZE);
        truth(U.IMG.queue.size() == 1, "off and on a second time: the cover is read and made again, not left at the words");
        covers();
        truth(shownCover != null, "and it's back");

        // 6. The access taken back and given again quickly: Android let go of Vesper's listener at once and says so later
        fresh();
        music = session("music.app", "Harbour Lights", PLAYING, 0, false);
        android.active.add(music);
        np.covers(0);
        np.start();
        truth("Harbour Lights".equals(shown) && android.listeners.size() == 1, "watching");
        final MediaSessionManager.OnActiveSessionsChangedListener l = android.listeners.get(0);
        access.granted = false;
        android.listeners.clear(); // taken back: Android drops the listener at once...
        access.granted = true; // ...given back before Android's empty list reaches Vesper
        l.onActiveSessionsChanged(new ArrayList<>());
        truth(shown == null, "the empty list: nothing shown");
        np.start(); // Home back in front
        truth(android.listeners.size() == 1 && android.listeners.get(0) == l, "Home back in front: listening again (Codex)");
        truth("Harbour Lights".equals(shown), "and the song is back");
        np.start();
        np.start();
        truth(android.listeners.size() == 1, "never listening twice");
        MediaController next = session("next.app", "Blue Hour", PLAYING, 0, false);
        android.active.add(0, next);
        for (MediaSessionManager.OnActiveSessionsChangedListener x : new ArrayList<>(android.listeners)) x.onActiveSessionsChanged(new ArrayList<>(android.active));
        truth("Blue Hour".equals(shown), "a new music app is seen again");

        // 7. Taken back for good: let go, nothing shown, nothing listening
        access.granted = false;
        np.start();
        truth(shown == null && android.listeners.isEmpty() && watched().isEmpty(), "taken back: stopped, and every session let go of");
        for (MediaController s : Arrays.asList(music, next)) truth(s.callbacks.isEmpty(), "no session still told about Vesper: " + s.pkg);

        // 8. The music app moves on to its next song and says it plays before it says which (Codex's second recheck):
        //    the cover read then is the next song's, so its words come from that same read, never the last song's
        fresh();
        music = session("music.app", "Track A", PAUSED, 0, false);
        music.meta.m.put(MediaMetadata.METADATA_KEY_ALBUM_ART, new Bitmap("Track A cover", 1000, 1000));
        android.active.add(music);
        np.covers(SIZE);
        np.start();
        truth(shown == null && bigPictures() == 0, "paused: nothing shown, and its big picture not kept");
        music.meta.m.put(MediaMetadata.METADATA_KEY_TITLE, "Track B");
        music.meta.m.put(MediaMetadata.METADATA_KEY_ALBUM_ART, new Bitmap("Track B cover", 1000, 1000));
        music.state = PLAYING;
        int read = music.detailsAsked;
        played(music); // the state first...
        truth(music.detailsAsked == read + 1, "its details read again once, the words and the cover together");
        covers();
        truth("Track B".equals(shown) && shownCover != null && shownCover.name.equals("Track B cover"), "the next song with its own cover: " + pairs);
        newSong(music); // ...then which song
        covers();
        truth("Track B".equals(shown) && shownCover != null && shownCover.name.equals("Track B cover"), "still the next song with its cover: " + pairs);
        for (String p : pairs) truth(!p.startsWith("Track A | Track B"), "never one song's name with another's cover: " + pairs);
        int asked = music.detailsAsked;
        music.meta.m.remove(MediaMetadata.METADATA_KEY_ALBUM_ART); // a song with no cover at all
        music.meta.m.put(MediaMetadata.METADATA_KEY_TITLE, "Track C");
        newSong(music);
        truth("Track C".equals(shown) && shownCover == null, "a song without a cover: the words");
        truth(music.detailsAsked <= asked + 1, "and its details read again once at most, not over and over");

        System.out.println("PASS: the song at the top, " + checks + " checks on a pretend Android");
    }
}""",
}


def run():
    home = os.environ.get("JAVA_HOME")
    tool = lambda n: str(Path(home) / "bin" / n) if home else n
    work = Path(tempfile.mkdtemp(prefix="vesper-song-"))
    try:
        for name, text in FAKES.items():
            f = work / "src" / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(text, encoding="utf-8")
        (work / "src/com/vesper/home/NowPlaying.java").write_text((src / "NowPlaying.java").read_text(encoding="utf-8"), encoding="utf-8")
        files = [str(p) for p in (work / "src").rglob("*.java")]
        subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out"), *files], check=True)
        done = subprocess.run([tool("java"), "-cp", str(work / "out"), "com.vesper.home.Probe"])
        sys.exit(done.returncode)
    finally:
        shutil.rmtree(work, ignore_errors=True)


run()
