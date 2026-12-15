package com.vesper.home;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.SystemClock;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The live TV picture in the TV guide and behind Home's Live TV tile: the part of Android's VideoView that Vesper
 * uses, with one change. VideoView resets and releases a channel's player on the main thread, and while a stream
 * is still connecting MediaPlayer.reset() waits for the network. Leaving the guide during "Buffering…" (or zapping
 * away from such a channel) froze all of Vesper for up to ~20 s, and Android dropped the remote's keys meanwhile
 * (an ANR in Settings). Here an old player is handed to a background thread to be reset and released.
 *
 * <p>A player stuck on the network can take a long time to let go of the picture's surface, and no other player
 * can draw on it until then: every channel after it failed with "already connected". So when a new player fails
 * while an older one of this view is still being released, the view waits for that release (up to
 * {@link Surfaces#WAIT_MS}) and then tries the same link once more. A fresh surface (hidden for a moment and shown
 * again) is only the last try: on the Shield, Android hands the hidden view the same buffer queue back, still
 * held, so a guide that only swapped burned through all of a channel's links in milliseconds (1.7.0).
 */
final class LiveVideo extends SurfaceView {
    private static final int ERROR = -1, IDLE = 0, PREPARING = 1, PREPARED = 2, PLAYING = 3, COMPLETED = 5;

    /** One thread per release: a stream stuck on the network mustn't hold up releasing the next one. */
    private static final ExecutorService RELEASER = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "vesper-player-release");
        t.setDaemon(true);
        return t;
    });

    private Uri uri;
    private Map<String, String> headers;
    private SurfaceHolder holder;
    private MediaPlayer player;
    private int state = IDLE, target = IDLE;
    private int videoW, videoH, surfaceW, surfaceH;
    private int focusGain = AudioManager.AUDIOFOCUS_GAIN;
    private AudioFocusRequest focusRequest;
    private AudioAttributes attrs;
    private MediaPlayer.OnPreparedListener onPrepared;
    private MediaPlayer.OnInfoListener onInfo;
    private MediaPlayer.OnErrorListener onError;
    private MediaPlayer.OnCompletionListener onCompletion;
    /** Players of this view still being reset and released on another thread. Main thread only. */
    private int releasing;
    /** The current link has already had its second try; {@code swapping}: the surface is being swapped now. */
    private boolean freshTried, swapping;
    /** The current link failed while an older player held the surface, and waits for it to be released. */
    private boolean waitingForRelease;
    /** When the current link's player was really opened (elapsed realtime), for the guide's tuning limit. */
    private long openedAt;
    /** Still held after {@link Surfaces#WAIT_MS}: a fresh surface as the last try, else straight on. */
    private final Runnable stopWaiting = () -> {
        if (!waitingForRelease) return;
        waitingForRelease = false;
        if (!swapSurface()) open();
    };

    LiveVideo(Context c) {
        super(c);
        getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) {
                holder = h;
                open();
            }

            @Override public void surfaceChanged(SurfaceHolder h, int format, int w, int hh) {
                surfaceW = w;
                surfaceH = hh;
                if (player != null && target == PLAYING && videoW == w && videoH == hh) start();
            }

            @Override public void surfaceDestroyed(SurfaceHolder h) {
                holder = null;
                boolean keep = swapping; // a swap opens the same link again on the new surface
                swapping = false;
                release(!keep);
            }
        });
        // As VideoView does: the guide's keys reach the activity through this view.
        setFocusable(true);
        setFocusableInTouchMode(true);
        requestFocus();
    }

    void setOnPreparedListener(MediaPlayer.OnPreparedListener l) { onPrepared = l; }
    void setOnInfoListener(MediaPlayer.OnInfoListener l) { onInfo = l; }
    void setOnErrorListener(MediaPlayer.OnErrorListener l) { onError = l; }
    void setOnCompletionListener(MediaPlayer.OnCompletionListener l) { onCompletion = l; }

    /** AudioManager.AUDIOFOCUS_NONE: play without taking sound from other apps (Home's muted preview). */
    void setAudioFocusRequest(int gain) {
        focusGain = gain;
        focusRequest = null;
    }

    void setVideoURI(Uri u, Map<String, String> h) {
        uri = u;
        headers = h;
        freshTried = false;
        open();
        requestLayout();
        invalidate();
    }

    void start() {
        if (inPlayback()) {
            player.start();
            state = PLAYING;
        }
        target = PLAYING;
    }

    boolean isPlaying() {
        return inPlayback() && player.isPlaying();
    }

    /** Height of the current stream's picture: 0 for audio only, -1 before it has started. No call into the player. */
    int videoHeight() {
        return player == null || state == PREPARING || state == ERROR ? -1 : videoH;
    }

    /** Stops the channel. Unlike VideoView this forgets the link too, so a new surface doesn't connect to it again. */
    void stopPlayback() {
        uri = null;
        headers = null;
        swapping = false;
        waitingForRelease = false;
        U.MAIN.removeCallbacks(stopWaiting);
        release(true);
    }

    /** The link is waiting for an older player to let go of the surface (not tuning yet). */
    boolean waiting() {
        return waitingForRelease;
    }

    /** When the current link's player was really opened (elapsed realtime); 0 before any. */
    long openedAt() {
        return openedAt;
    }

    private boolean inPlayback() {
        return player != null && state != ERROR && state != IDLE && state != PREPARING;
    }

    private void open() {
        if (uri == null || holder == null) return;
        waitingForRelease = false;
        U.MAIN.removeCallbacks(stopWaiting);
        openedAt = SystemClock.elapsedRealtime();
        release(false);
        requestAudioFocus();
        final MediaPlayer mp = new MediaPlayer();
        player = mp;
        try {
            mp.setOnPreparedListener(p -> prepared(mp));
            mp.setOnVideoSizeChangedListener((p, w, h) -> sizeChanged(mp, w, h));
            mp.setOnCompletionListener(p -> {
                if (mp != player) return;
                state = COMPLETED;
                target = COMPLETED;
                if (onCompletion != null) onCompletion.onCompletion(mp);
            });
            mp.setOnErrorListener((p, what, extra) -> {
                if (mp != player) return true;
                // an older player still holding the surface makes this one fail, whatever the link: wait until it
                // has let go and try the same link again before calling it broken
                if (Surfaces.retry(releasing, freshTried)) {
                    waitForRelease();
                    return true;
                }
                state = ERROR;
                target = ERROR;
                if (onError != null) onError.onError(mp, what, extra);
                return true;
            });
            mp.setOnInfoListener((p, what, extra) -> mp == player && onInfo != null && onInfo.onInfo(mp, what, extra));
            mp.setDataSource(getContext(), uri, headers);
            mp.setDisplay(holder);
            mp.setAudioAttributes(attributes());
            mp.setScreenOnWhilePlaying(true);
            mp.prepareAsync();
            state = PREPARING;
        } catch (Exception e) {
            // Some players refuse the surface at once instead of in an error later: an older one still holding it, so
            // wait for it to let go and try the same link again, as the error listener does (Gemini's 1.7.0 review).
            if (Surfaces.retry(releasing, freshTried)) {
                waitForRelease();
                return;
            }
            // A link the player can't even open is reported like VideoView does: as an error on the same listener.
            state = ERROR;
            target = ERROR;
            if (onError != null) onError.onError(mp, MediaPlayer.MEDIA_ERROR_UNKNOWN, 0);
        }
    }

    private void prepared(MediaPlayer mp) {
        if (mp != player) return;
        state = PREPARED;
        if (onPrepared != null) onPrepared.onPrepared(mp);
        if (mp != player) return; // the listener moved on to another channel
        videoW = mp.getVideoWidth();
        videoH = mp.getVideoHeight();
        if (videoW != 0 && videoH != 0) {
            getHolder().setFixedSize(videoW, videoH);
            // Otherwise surfaceChanged starts it once the surface has the picture's size (as in VideoView).
            if (surfaceW == videoW && surfaceH == videoH && target == PLAYING) start();
        } else if (target == PLAYING) {
            start();
        }
    }

    private void sizeChanged(MediaPlayer mp, int w, int h) {
        if (mp != player) return;
        videoW = w;
        videoH = h;
        if (w != 0 && h != 0) {
            getHolder().setFixedSize(w, h);
            requestLayout();
        }
    }

    private void release(boolean clearTarget) {
        final MediaPlayer old = player;
        if (old == null) return;
        player = null;
        state = IDLE;
        if (clearTarget) target = IDLE;
        old.setOnPreparedListener(null);
        old.setOnVideoSizeChangedListener(null);
        old.setOnCompletionListener(null);
        old.setOnErrorListener(null);
        old.setOnInfoListener(null);
        releasing++;
        releaseOffMain(() -> {
            try { old.reset(); } catch (Throwable ignored) {}
            try { old.release(); } catch (Throwable ignored) {}
            U.MAIN.post(() -> {
                releasing--;
                if (Surfaces.reopen(releasing, waitingForRelease)) open(); // the surface is free: the same link again
            });
        });
        abandonAudioFocus();
    }

    /** Lets go of the failed player and opens the same link again once every older player is released. */
    private void waitForRelease() {
        freshTried = true;
        release(false); // keeps the link and whether it should play
        waitingForRelease = true;
        U.MAIN.removeCallbacks(stopWaiting);
        U.MAIN.postDelayed(stopWaiting, Surfaces.WAIT_MS);
    }

    /**
     * Hides the view for a moment and shows it again, which gives it a new surface: surfaceDestroyed lets go of the
     * failed player (keeping the link and whether it should play), surfaceCreated opens the link again. False when
     * the view isn't on screen, so there's no surface to swap.
     */
    private boolean swapSurface() {
        if (holder == null || getVisibility() != VISIBLE || !isAttachedToWindow()) return false;
        freshTried = true;
        swapping = true; // until surfaceDestroyed
        setVisibility(INVISIBLE);
        // shown again on the next pass, unless the screen hid it meanwhile (Home's preview goes GONE)
        U.MAIN.post(() -> { if (getVisibility() == INVISIBLE) setVisibility(VISIBLE); });
        return true;
    }

    /** When a failed player gets a second try, apart so the host tests can run it. */
    static final class Surfaces {
        private Surfaces() {}

        /** How long a link waits for an older player to let go of the surface before trying anyway. */
        static final long WAIT_MS = 12_000;

        /** {@code releasing}: older players of the view not yet released; {@code tried}: this link had one already. */
        static boolean retry(int releasing, boolean tried) {
            return releasing > 0 && !tried;
        }

        /** After a release: the waiting link opens once no older player is left. */
        static boolean reopen(int releasing, boolean waiting) {
            return waiting && releasing <= 0;
        }

        /**
         * How much longer the guide lets a link tune before trying the next one: the limit counts from when its
         * player really opened, and a link still waiting for the surface isn't timed yet (asked again in a second;
         * the wait itself ends after {@link #WAIT_MS}).
         */
        static long tuneLeft(boolean waiting, long now, long openedAt, long limit) {
            if (waiting) return 1_000;
            return Math.max(0, openedAt + limit - now);
        }
    }

    /** Resets and releases a player away from the main thread; both can wait on the network for many seconds. */
    static void releaseOffMain(Runnable job) {
        RELEASER.execute(job);
    }

    private AudioAttributes attributes() {
        if (attrs == null) {
            attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build();
        }
        return attrs;
    }

    private void requestAudioFocus() {
        if (focusGain == AudioManager.AUDIOFOCUS_NONE) return;
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(focusGain).setAudioAttributes(attributes()).build();
        }
        am.requestAudioFocus(focusRequest);
    }

    private void abandonAudioFocus() {
        if (focusRequest == null || focusGain == AudioManager.AUDIOFOCUS_NONE) return;
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        if (am != null) am.abandonAudioFocusRequest(focusRequest);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = getDefaultSize(videoW, widthSpec);
        int h = getDefaultSize(videoH, heightSpec);
        if (videoW > 0 && videoH > 0) {
            int[] s = fit(MeasureSpec.getMode(widthSpec), MeasureSpec.getSize(widthSpec),
                    MeasureSpec.getMode(heightSpec), MeasureSpec.getSize(heightSpec), videoW, videoH);
            w = s[0];
            h = s[1];
        }
        setMeasuredDimension(w, h);
    }

    /** VideoView's sizing: the picture as large as the box allows, without stretching it. */
    static int[] fit(int wMode, int wSize, int hMode, int hSize, int vw, int vh) {
        int w, h;
        if (wMode == MeasureSpec.EXACTLY && hMode == MeasureSpec.EXACTLY) {
            w = wSize;
            h = hSize;
            if (vw * h < w * vh) w = h * vw / vh;
            else if (vw * h > w * vh) h = w * vh / vw;
        } else if (wMode == MeasureSpec.EXACTLY) {
            w = wSize;
            h = w * vh / vw;
            if (hMode == MeasureSpec.AT_MOST && h > hSize) h = hSize;
        } else if (hMode == MeasureSpec.EXACTLY) {
            h = hSize;
            w = h * vw / vh;
            if (wMode == MeasureSpec.AT_MOST && w > wSize) w = wSize;
        } else {
            w = vw;
            h = vh;
            if (hMode == MeasureSpec.AT_MOST && h > hSize) {
                h = hSize;
                w = h * vw / vh;
            }
            if (wMode == MeasureSpec.AT_MOST && w > wSize) {
                w = wSize;
                h = w * vh / vw;
            }
        }
        return new int[] {w, h};
    }
}
