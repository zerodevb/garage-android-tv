package com.thegaragedevs.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.util.LruCache;
import android.view.View;

import java.util.Random;

/** The coloured light behind everything: a small opaque picture per colour, enlarged by the GPU. */
final class Glow extends View {
    private static final int W = 320, H = 180;
    private final LruCache<Integer, int[]> made = new LruCache<>(12);
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect all = new Rect();
    private final Bitmap shown = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final int[] a = new int[W * H], b = new int[W * H], mix = new int[W * H];
    private int color = -1, last;
    private ValueAnimator anim;

    Glow(Context c) { super(c); }
    /** Changing it redraws the whole screen, so it waits until you stop moving, then fades in even steps. */
    void show(int rgb) {
        if (rgb == color) return;
        boolean first = color == -1;
        color = rgb;
        removeCallbacks(change);
        if (first) { shown.setPixels(pixels(rgb), 0, W, 0, 0, W, H); invalidate(); } else postDelayed(change, 220);
    }
    private int[] pixels(int rgb) { int[] p = made.get(rgb); if (p == null) made.put(rgb, p = make(rgb)); return p; }
    private final Runnable change = () -> {
        if (anim != null) anim.cancel();
        shown.getPixels(a, 0, W, 0, 0, W, H);
        System.arraycopy(pixels(color), 0, b, 0, b.length);
        anim = ValueAnimator.ofInt(1, 16).setDuration(Ui.ms(420));
        anim.addUpdateListener(x -> {
            int t = (int) x.getAnimatedValue() * 16;
            if (t == last) return;
            last = t;
            for (int i = 0; i < mix.length; i++) {   // red+blue and green blended together, two channels at a time
                int p = a[i], q = b[i];
                mix[i] = 0xff000000 | ((p & 0xff00ff) * (256 - t) + (q & 0xff00ff) * t >>> 8 & 0xff00ff) | ((p >> 8 & 0xff) * (256 - t) + (q >> 8 & 0xff) * t & 0xff00);
            }
            shown.setPixels(mix, 0, W, 0, 0, W, H);
            invalidate();
        });
        anim.start();
    };
    private static int[] make(int rgb) {
        int[] px = new int[W * H];
        Random rnd = new Random(7);
        // centre x/y, radius x/y (in this picture's pixels), strength, colour
        float[][] g = {{250, 43, 208, 137, .70f}, {45, 187, 183, 103, .48f}, {19, 0, 150, 107, .40f}};
        int[] col = {rgb, rgb, 0x12857a};
        for (int y = 0, i = 0; y < H; y++) for (int x = 0; x < W; x++, i++) {
            float r = 0x10, gr = 0x25, b = 0x28;
            for (int k = 2; k >= 0; k--) {
                float dx = (x - g[k][0]) / g[k][2], dy = (y - g[k][1]) / g[k][3], a = 1 - (float) Math.sqrt(dx * dx + dy * dy) / .92f;
                if (a <= 0) continue;
                a = a * a * (3 - 2 * a) * g[k][4];
                r += ((col[k] >> 16 & 255) - r) * a; gr += ((col[k] >> 8 & 255) - gr) * a; b += ((col[k] & 255) - b) * a;
            }
            float n = rnd.nextFloat() * 2.4f - 1.2f;   // a little grain hides banding on the panel
            px[i] = 0xff000000 | c(r + n) << 16 | c(gr + n) << 8 | c(b + n);
        }
        return px;
    }
    private static int c(float v) { return Math.max(0, Math.min(255, Math.round(v))); }
    @Override protected void onDraw(Canvas c) {
        all.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(shown, null, all, p);
    }
}
