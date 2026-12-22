package com.thegaragedevs.player;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.util.Rational;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The player's pages (web/) on top, the video behind them. */
public class MainActivity extends Activity {
    private WebView web;
    private Video video;
    private Backdrop back;
    private Frost frost;
    private final Phone phone = new Phone();
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private volatile boolean autoPip;
    private volatile String wanted = "";   // the channel chosen on the home screen

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        wanted = channel(getIntent());
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new Video(this, this::event);
        root.addView(video, new FrameLayout.LayoutParams(0, 0));
        root.addView(back = new Backdrop(this), new FrameLayout.LayoutParams(-1, -1));
        root.addView(frost = new Frost(this, video, back.soft), new FrameLayout.LayoutParams(-1, -1));
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        WebView.setWebContentsDebuggingEnabled(Log.isLoggable("GaragePlayer", Log.DEBUG));   // only after `setprop log.tag.GaragePlayer DEBUG`
        web.setWebViewClient(new Web(getAssets()));
        web.addJavascriptInterface(new Bridge(), "Native");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        web.requestFocus();
        web.loadUrl(Web.HOME + "index.html");
    }

    private void js(String s) { web.evaluateJavascript(s, null); }
    private void event(int id, String name, Object arg) {
        if (name.equals("playing")) keepOn(true);
        js("GP.native(" + id + "," + JSONObject.quote(name) + "," + (arg instanceof String ? JSONObject.quote((String) arg) : String.valueOf(arg)) + ")");
    }
    private void keepOn(boolean on) {
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private static int code(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_BACK: return 10009;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: return 427;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: return 428;
            case KeyEvent.KEYCODE_INFO: return 457;
            case KeyEvent.KEYCODE_PROG_RED: return 403;
            case KeyEvent.KEYCODE_PROG_GREEN: case KeyEvent.KEYCODE_GUIDE: return 404;
            case KeyEvent.KEYCODE_PROG_YELLOW: case KeyEvent.KEYCODE_CAPTIONS: case KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK: return 405;
            case KeyEvent.KEYCODE_PROG_BLUE: return 406;
            case KeyEvent.KEYCODE_MENU: return 18;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return 10252;
            case KeyEvent.KEYCODE_MEDIA_PLAY: return 415;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: return 19;
            case KeyEvent.KEYCODE_MEDIA_STOP: return 413;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: return 417;
            case KeyEvent.KEYCODE_MEDIA_REWIND: return 412;
            default: return 0;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = code(e.getKeyCode());
        if (c == 0) return super.dispatchKeyEvent(e);
        js("GP.key('" + (e.getAction() == KeyEvent.ACTION_DOWN ? "keydown" : "keyup") + "'," + c + "," + (e.getRepeatCount() > 0) + ")");
        return true;
    }
    @Override protected void onResume() { super.onResume(); web.onResume(); if (!web.hasFocus()) web.requestFocus(); }

    /* ---------- opened from the home screen ---------- */
    private static String channel(Intent i) { String c = i == null ? null : i.getStringExtra(Shelf.EXTRA); return c == null || !c.matches("[a-z0-9]{1,12}") ? "" : c; }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String c = channel(i);
        if (!c.isEmpty()) { wanted = c; js("GP.wanted&&GP.wanted()"); }
    }

    /* ---------- small window ---------- */
    private boolean small() {
        try { return enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9)).build()); }
        catch (RuntimeException e) { Log.w("GaragePlayer", "small window", e); return false; }
    }
    @Override protected void onUserLeaveHint() { super.onUserLeaveHint(); if (autoPip) small(); }
    @Override public void onPictureInPictureModeChanged(boolean on, Configuration c) {
        super.onPictureInPictureModeChanged(on, c);
        web.setAlpha(on ? 0 : 1);   // hidden, but still running: it looks after the retries
        back.setAlpha(on ? 0 : 1);
        if (on) frost.set(new float[0]);
        video.small(on);
    }

    /* ---------- voice search ---------- */
    @Override protected void onActivityResult(int request, int result, Intent data) {
        ArrayList<String> said = result == RESULT_OK && data != null ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
        if (said != null && !said.isEmpty()) js("GP.voice(" + JSONObject.quote(said.get(0)) + ")");
    }
    @Override protected void onStop() { super.onStop(); web.onPause(); phone.stop(); video.stop(); keepOn(false); }
    @Override protected void onDestroy() { frost.quit(); phone.stop(); video.quit(); web.destroy(); work.shutdown(); super.onDestroy(); }

    /** What the page may ask for. Only the app's own page is ever loaded (Web.java). Calls arrive on another thread. */
    private final class Bridge {
        @JavascriptInterface public void open(int id, String url, String ua) { runOnUiThread(() -> video.open(id, url, ua)); }
        @JavascriptInterface public void stop() { runOnUiThread(() -> { video.stop(); keepOn(false); }); }
        @JavascriptInterface public void pause() { runOnUiThread(() -> { video.pause(); keepOn(false); }); }
        @JavascriptInterface public void resume() { runOnUiThread(() -> { video.resume(); keepOn(true); }); }
        @JavascriptInterface public void place(int x, int y, int w, int h) { runOnUiThread(() -> { video.place(x, y, w, h); back.place(x, y, w, h); }); }
        @JavascriptInterface public void glass(String panes) {
            String[] n = panes.isEmpty() ? new String[0] : panes.split(",");
            float[] f = new float[n.length];
            for (int i = 0; i < n.length; i++) f[i] = Float.parseFloat(n[i]);
            runOnUiThread(() -> frost.set(f));
        }
        @JavascriptInterface public void guide(boolean on) { runOnUiThread(() -> back.guide(on)); }
        @JavascriptInterface public void setMode(String m) { runOnUiThread(() -> video.setMode(m)); }
        @JavascriptInterface public String tracks() { return video.tracks(); }
        @JavascriptInterface public void selectTrack(int i) { runOnUiThread(() -> video.select(i)); }
        @JavascriptInterface public void subtitlesOff() { runOnUiThread(() -> video.subtitlesOff()); }
        @JavascriptInterface public void small() { runOnUiThread(MainActivity.this::small); }
        @JavascriptInterface public void autoSmall(boolean on) { autoPip = on; }
        @JavascriptInterface public void favourites(String json) { work.execute(() -> Shelf.publish(getApplicationContext(), json)); }
        @JavascriptInterface public String wanted() { String w = wanted; wanted = ""; return w; }
        @JavascriptInterface public void listen() {
            runOnUiThread(() -> {
                try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a channel name"), 1); }
                catch (RuntimeException e) { js("GP.voice('')"); }
            });
        }
        @JavascriptInterface public void exit() { runOnUiThread(MainActivity.this::finish); }
        @JavascriptInterface public void keyboard(boolean on) {
            runOnUiThread(() -> {
                InputMethodManager m = getSystemService(InputMethodManager.class);
                if (on) m.showSoftInput(web, 0); else m.hideSoftInputFromWindow(web.getWindowToken(), 0);
            });
        }
        @JavascriptInterface public String phoneStart(String code) {
            try { return phone.start(code, getAssets()); } catch (Exception e) { Log.w("GaragePlayer", "phone setup", e); return ""; }
        }
        @JavascriptInterface public void phoneStop() { phone.stop(); }
        @JavascriptInterface public String phoneItem() { return phone.take(); }
    }
}
