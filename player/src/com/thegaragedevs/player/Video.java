package com.thegaragedevs.player;

import android.content.Context;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** Plays one stream with Android's own player. All player calls run on one thread, because stopping a dead stream can block. */
final class Video extends FrameLayout implements SurfaceHolder.Callback {
    interface Events { void on(int id, String name, Object arg); }
    static final String AGENT = "GaragePlayer/1.0";
    private static final String TAG = "GaragePlayer";

    private final SurfaceView surface;
    private final View cover;   // black until the first picture, and when nothing plays
    private final Events events;
    private final Handler ui = new Handler(Looper.getMainLooper()), work;
    private final HandlerThread thread = new HandlerThread("video");
    private int vw, vh;
    private String mode = "fit";
    private boolean small;
    private final int[] at = {0, 0, 1920, 1080};
    // On the video thread only:
    private MediaPlayer mp;
    private boolean ready;
    private SurfaceHolder holder;
    private Runnable waiting;
    private volatile int wanted;
    private volatile String tracks = "[]";

    Video(Context c, Events e) {
        super(c);
        events = e;
        thread.start();
        work = new Handler(thread.getLooper());
        surface = new SurfaceView(c);
        surface.getHolder().addCallback(this);
        addView(surface, new LayoutParams(-1, -1, Gravity.CENTER));
        cover = new View(c);
        cover.setBackgroundColor(Color.BLACK);
        addView(cover, new LayoutParams(-1, -1));
    }

    @Override public void surfaceCreated(SurfaceHolder h) { work.post(() -> { holder = h; if (waiting != null) { waiting.run(); waiting = null; } else if (mp != null) mp.setDisplay(h); }); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { work.post(() -> { holder = null; if (mp != null) mp.setDisplay(null); }); }

    private void tell(int id, String name, Object arg) { ui.post(() -> { if (id == wanted) events.on(id, name, arg); }); }

    void open(int id, String url, String ua) {
        wanted = id;
        cover.setVisibility(VISIBLE);
        work.post(() -> {
            release();
            if (id != wanted) return;   // already moved on while the last one was closing
            Runnable go = () -> start(id, url, ua == null || ua.isEmpty() ? AGENT : ua);
            if (holder != null) go.run(); else waiting = go;
        });
    }
    private void start(int id, String url, String ua) {
        if (id != wanted) return;
        try {
            Uri u = Uri.parse(url);
            if (!"http".equalsIgnoreCase(u.getScheme()) && !"https".equalsIgnoreCase(u.getScheme())) throw new IllegalArgumentException("scheme " + u.getScheme());
            MediaPlayer p = mp = new MediaPlayer();
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            p.setDisplay(holder);
            p.setOnPreparedListener(x -> {
                if (x != mp) return;
                ready = true;
                list();
                x.start();
                tell(id, "playing", null);
            });
            p.setOnVideoSizeChangedListener((x, w, h) -> ui.post(() -> { if (id == wanted) { vw = w; vh = h; fit(); if (w > 0 && h > 0) events.on(id, "size", w + "x" + h); } }));
            p.setOnInfoListener((x, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) ui.post(() -> { if (id == wanted) cover.setVisibility(GONE); });
                else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) tell(id, "buffering", true);
                else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) tell(id, "buffering", false);
                else if (what == MediaPlayer.MEDIA_INFO_METADATA_UPDATE) list();
                return true;
            });
            p.setOnErrorListener((x, what, extra) -> { Log.w(TAG, "playback error " + what + "/" + extra); tell(id, "ended", null); return true; });
            p.setOnCompletionListener(x -> tell(id, "ended", null));
            p.setOnTimedTextListener((x, t) -> tell(id, "subtitle", t == null || t.getText() == null ? "" : t.getText()));
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", ua);
            p.setDataSource(getContext(), u, h);
            p.prepareAsync();
        } catch (Exception e) { Log.w(TAG, "could not open: " + e.getClass().getSimpleName()); tell(id, "ended", null); }
    }
    private void release() {
        waiting = null; ready = false; tracks = "[]";
        if (mp == null) return;
        MediaPlayer old = mp;
        mp = null;
        old.release();
    }
    void stop() { wanted = -1; cover.setVisibility(VISIBLE); vw = vh = 0; work.post(this::release); }
    void pause() { work.post(() -> { if (ready) mp.pause(); }); }
    void resume() { work.post(() -> { if (ready) mp.start(); }); }
    void quit() { stop(); thread.quitSafely(); }

    /** Audio and text tracks in the shape app.js expects. */
    private void list() {
        JSONArray a = new JSONArray();
        try {
            MediaPlayer.TrackInfo[] t = mp.getTrackInfo();
            for (int i = 0; i < t.length; i++) {
                int k = t[i].getTrackType();
                boolean audio = k == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO;
                if (!audio && k != MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT) continue;
                String l = t[i].getLanguage();
                a.put(new JSONObject().put("type", audio ? "AUDIO" : "TEXT").put("index", i).put("label", (l == null || l.isEmpty() || l.equals("und") ? audio ? "Audio" : "Subtitles" : l.toUpperCase()) + " " + (i + 1)));
            }
        } catch (Exception ignored) { }
        tracks = a.toString();
    }
    String tracks() { return tracks; }
    void select(int i) { work.post(() -> { try { if (ready) mp.selectTrack(i); } catch (RuntimeException e) { Log.w(TAG, "track " + i); } }); }
    void subtitlesOff() {
        work.post(() -> { try { int i = ready ? mp.getSelectedTrack(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT) : -1; if (i >= 0) mp.deselectTrack(i); } catch (RuntimeException ignored) { } });
    }

    /* ---------- for the glass ---------- */
    boolean full() { return at[0] == 0 && at[1] == 0; }
    android.graphics.RectF picture() { float l = getLeft() + surface.getLeft(), t = getTop() + surface.getTop(); return new android.graphics.RectF(l, t, l + surface.getWidth(), t + surface.getHeight()); }
    boolean copy(android.graphics.Bitmap to, Handler on, java.util.function.Consumer<Boolean> done) {
        if (cover.getVisibility() == VISIBLE || !surface.getHolder().getSurface().isValid()) return false;
        try { android.view.PixelCopy.request(surface, to, r -> done.accept(r == android.view.PixelCopy.SUCCESS), on); return true; } catch (RuntimeException e) { return false; }
    }

    /* ---------- where the picture goes (in 1920x1080 page units) ---------- */
    /** In the small window the picture fills it, wherever the page had put it. */
    void small(boolean on) { small = on; place(at[0], at[1], at[2], at[3]); }
    void place(int x, int y, int w, int h) {
        at[0] = x; at[1] = y; at[2] = w; at[3] = h;
        if (small) { setLayoutParams(new LayoutParams(-1, -1)); LayoutParams p = (LayoutParams) surface.getLayoutParams(); p.width = p.height = -1; surface.setLayoutParams(p); return; }
        float k = getResources().getDisplayMetrics().widthPixels / 1920f;
        LayoutParams p = (LayoutParams) getLayoutParams();
        p.leftMargin = Math.round(x * k); p.topMargin = Math.round(y * k); p.width = Math.round(w * k); p.height = Math.round(h * k);
        setLayoutParams(p);
        fit();
    }
    void setMode(String m) { mode = m; fit(); }
    private void fit() {
        if (small) return;
        LayoutParams box = (LayoutParams) getLayoutParams(), p = (LayoutParams) surface.getLayoutParams();
        int w = -1, h = -1;
        boolean full = box.leftMargin == 0 && box.topMargin == 0;   // the preview is always filled
        if (full && vw > 0 && vh > 0 && !mode.equals("fill")) {
            float k = mode.equals("zoom") ? Math.max(box.width / (float) vw, box.height / (float) vh) : Math.min(box.width / (float) vw, box.height / (float) vh);
            w = Math.round(vw * k); h = Math.round(vh * k);
        }
        if (p.width == w && p.height == h) return;
        p.width = w; p.height = h;
        surface.setLayoutParams(p);
    }
}
