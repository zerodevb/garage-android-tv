package com.thegaragedevs.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.View;

import java.util.Random;

/** The petrol glow behind the pages, with a rounded opening for the preview. Drawn here because the web page repainted it on every key. */
final class Backdrop extends View {
    private static final int W = 384, H = 216;
    private final Bitmap glow;
    final Bitmap soft;   // for the blur, which is worked out without the graphics chip
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect all = new Rect();
    private final Path hole = new Path();
    private final int[] at = {0, 0, 1920, 1080};
    private boolean guide;

    Backdrop(Context c) {
        super(c);
        int[] px = new int[W * H];
        Random dots = new Random(7);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double a = light(x * 5 - 77, y * 5 + 86, 1300, 900), b = light(x * 5 - 1997, y * 5 - 1166, 1200, 900);
            double n = dots.nextDouble() - .5;   // a little grain, or the dark parts show steps
            px[y * W + x] = 0xff000000 | mix(11, 20, 26, a, b, n) << 16 | mix(23, 101, 77, a, b, n) << 8 | mix(25, 94, 82, a, b, n);
        }
        soft = Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888);
        glow = soft.copy(Bitmap.Config.HARDWARE, false);
    }
    private static double light(double x, double y, double rx, double ry) { double d = Math.max(0, 1 - Math.hypot(x / rx, y / ry) / .72); return d * d * (3 - 2 * d); }
    private static int mix(int base, int one, int two, double a, double b, double n) { return (int) Math.max(0, Math.min(255, base + (one - base) * a + (two - base) * b + n + .5)); }

    void place(int x, int y, int w, int h) { at[0] = x; at[1] = y; at[2] = w; at[3] = h; update(); }
    void guide(boolean on) { guide = on; update(); }
    private void update() {
        boolean full = at[0] == 0 && at[1] == 0;
        setVisibility(full && !guide ? GONE : VISIBLE);
        paint.setAlpha(full ? 232 : 255);   // the guide lets the channel you are watching shine through
        invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        c.save();
        if (!guide) {
            float k = getWidth() / 1920f, r = 24 * k;
            hole.rewind();
            hole.addRoundRect(at[0] * k, at[1] * k, (at[0] + at[2]) * k, (at[1] + at[3]) * k, r, r, Path.Direction.CW);
            c.clipOutPath(hole);
        }
        all.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(glow, null, all, paint);
        c.restore();
    }
}
