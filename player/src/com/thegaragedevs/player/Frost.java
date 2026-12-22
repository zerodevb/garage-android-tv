package com.thegaragedevs.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.View;

/** The glass behind menus and bars. It follows the live picture: a tiny copy, blurred, a few times a second and only while glass is showing. */
final class Frost extends View {
    private static final int W = 1920 / Frosting.K, H = 1088 / Frosting.K, EVERY = 330;
    private final Video video;
    private final Bitmap glow, tiny = Bitmap.createBitmap(120, 68, Bitmap.Config.ARGB_8888);
    private final HandlerThread thread = new HandlerThread("frost");
    private final Handler work;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private float[] panes = {};   // left, top, width, height, corner for each piece of glass, in page units
    private Bitmap shown, last;
    private boolean busy;

    Frost(Context c, Video v, Bitmap glow) { super(c); video = v; this.glow = glow; thread.start(); work = new Handler(thread.getLooper()); setVisibility(GONE); }

    void set(float[] f) {
        boolean was = panes.length > 0;
        panes = f;
        if (f.length == 0) { setVisibility(GONE); shown = last = null; removeCallbacks(tick); return; }
        setVisibility(VISIBLE);
        invalidate();
        if (!was) { setAlpha(0); animate().alpha(1).setDuration(180); removeCallbacks(tick); tick.run(); }
    }
    void quit() { removeCallbacks(tick); thread.quitSafely(); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            postDelayed(this, EVERY);
            if (busy || getWidth() == 0) return;
            busy = true;
            float k = (float) W / getWidth();
            RectF at = video.picture();
            RectF to = new RectF(at.left * k, at.top * k, at.right * k, at.bottom * k);
            boolean full = video.full();
            if (!video.copy(tiny, work, ok -> make(ok, to, full))) work.post(() -> make(false, to, full));
        }
    };
    private void make(boolean picture, RectF to, boolean full) {   // on the frost thread
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (full) c.drawColor(0xff000000); else c.drawBitmap(glow, null, new RectF(0, 0, W, H), p);
        if (picture) c.drawBitmap(tiny, null, to, p);
        Frosting.tone(b);
        Bitmap before = last;
        if (before != null) { p.setAlpha(140); c.drawBitmap(before, 0, 0, p); p.setAlpha(255); }   // glides instead of jumping
        post(() -> { busy = false; if (panes.length == 0) return; if (picture || last == null || !full) { shown = last = b; invalidate(); } });
    }
    @Override protected void onDraw(Canvas c) {
        if (shown == null) return;
        float s = getWidth() / 1920f;
        for (int i = 0; i + 4 < panes.length; i += 5)
            Frosting.paint(c, shown, 0, 0, panes[i] * s, panes[i + 1] * s, (panes[i] + panes[i + 2]) * s, (panes[i + 1] + panes[i + 3]) * s, panes[i + 4] * s, s);
    }
}
