package com.thegaragedevs.player;

import android.graphics.*;

/** Clear, neutral frosted glass for menus: what lies behind is blurred, its colours lifted, and bent along the rim like a lens. */
final class Frosting {
    static final int K = 16;   // the blur works on a picture this many times smaller

    /** Blur, richer colour, and a ceiling on brightness so white text stays readable on anything. */
    static void tone(Bitmap b) {
        blur(b, 2);
        int w = b.getWidth(), h = b.getHeight();
        int[] a = new int[w * h];
        b.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < a.length; i++) {
            int p = a[i], r = p >> 16 & 255, g = p >> 8 & 255, l = p & 255;
            float y = .3f * r + .59f * g + .11f * l;
            a[i] = 0xff000000 | lift(y + (r - y) * 1.5f) << 16 | lift(y + (g - y) * 1.5f) << 8 | lift(y + (l - y) * 1.5f);
        }
        b.setPixels(a, 0, w, 0, 0, w, h);
    }
    private static int lift(float v) { return (int) (22 + Math.max(0, Math.min(255, v)) * .4f); }

    /** x, y: where this canvas starts on the screen; s: pixels per design unit. */
    static void paint(Canvas c, Bitmap frost, float x, float y, float l, float t, float r, float b, float radius, float s) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader pic = new BitmapShader(frost, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(K, K); m.postTranslate(-x, -y);
        pic.setLocalMatrix(m);
        p.setShader(pic);
        c.drawRoundRect(l, t, r, b, radius, radius, p);
        // The rim: the same picture squeezed towards the middle and brighter, fading inwards in thin steps.
        BitmapShader bent = new BitmapShader(frost, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
        m.postScale(.72f, .8f, (l + r) / 2, (t + b) / 2);
        bent.setLocalMatrix(m);
        p.setShader(bent);
        p.setColorFilter(new ColorMatrixColorFilter(new float[]{1.7f, 0, 0, 0, 14, 0, 1.7f, 0, 0, 14, 0, 0, 1.7f, 0, 14, 0, 0, 0, 1, 0}));
        p.setStyle(Paint.Style.STROKE);
        int n = 9;
        float step = 2.4f * s;
        p.setStrokeWidth(step + .5f);
        for (int i = 0; i < n; i++) {
            float o = (i + .5f) * step, k = 1 - i / (float) n;
            p.setAlpha(Math.round(200 * k * k));
            c.drawRoundRect(l + o, t + o, r - o, b - o, Math.max(1, radius - o), Math.max(1, radius - o), p);
        }
        p.setColorFilter(null); p.setAlpha(255);
        // A soft sheen across the top left.
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(l, t, l + (r - l) * .7f, t + Math.min(b - t, (r - l) * 1.1f), new int[]{0x24ffffff, 0x0affffff, 0x00ffffff}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(l, t, r, b, radius, radius, p);
        // The edge: one fine line of light, strong at two opposite corners.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * s);
        p.setShader(new LinearGradient(l, t, r, b, new int[]{0xd9ffffff, 0x40ffffff, 0x1fffffff, 0x38ffffff, 0x99ffffff}, new float[]{0, .28f, .55f, .8f, 1}, Shader.TileMode.CLAMP));
        float e = .75f * s;
        c.drawRoundRect(l + e, t + e, r - e, b - e, radius - e, radius - e, p);
    }
    /** Three quick box blurs over a small picture. */
    static void blur(Bitmap b, int r) {
        int w = b.getWidth(), h = b.getHeight();
        int[] a = new int[w * h], o = new int[w * h];
        b.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) { pass(a, o, w, h, r); pass(o, a, h, w, r); }
        b.setPixels(a, 0, w, 0, 0, w, h);
    }
    private static void pass(int[] in, int[] out, int w, int h, int r) {   // blurs rows and turns the picture
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int R = 0, G = 0, B = 0, o = y * w;
            for (int k = -r; k <= r; k++) { int p = in[o + Math.max(0, Math.min(w - 1, k))]; R += p >> 16 & 255; G += p >> 8 & 255; B += p & 255; }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xff000000 | R / n << 16 | G / n << 8 | B / n;
                int p = in[o + Math.min(w - 1, x + r + 1)], q = in[o + Math.max(0, x - r)];
                R += (p >> 16 & 255) - (q >> 16 & 255); G += (p >> 8 & 255) - (q >> 8 & 255); B += (p & 255) - (q & 255);
            }
        }
    }
    private Frosting() {}
}
