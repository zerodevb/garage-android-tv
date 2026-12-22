package com.thegaragedevs.home;

import android.graphics.*;

/** The glass look, painted with plain gradients: nothing here blurs live. */
final class Glass {
    static final int PAD = 28;   // room around a baked tile for its shadow
    private static Bitmap blank;

    static void fill(Canvas c, float l, float t, float r, float b, float radius, int top, int mid, int bottom, int edge) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, t, 0, b, new int[]{top, mid, bottom}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(l, t, r, b, radius, radius, p);
        edge(c, l, t, r, b, radius, edge);
    }
    /** Light caught by the rim: bright top left, fading, then a glint bottom right. */
    static void edge(Canvas c, float l, float t, float r, float b, float radius, int strength) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.px(2));
        float dx = (b - t) * .27f;
        p.setShader(new LinearGradient(l, t, l + dx, b, new int[]{white(strength), white(strength / 6), white(strength / 14), white(strength / 2)},
                new float[]{0, .32f, .65f, 1}, Shader.TileMode.CLAMP));
        float i = Ui.px(1);
        c.drawRoundRect(l + i, t + i, r - i, b - i, radius - i, radius - i, p);
    }
    static int white(int a) { return Math.min(255, a) << 24 | 0xffffff; }

    interface Inside { void paint(Canvas c, RectF r); }

    /** A tile with shadow, rim and soft light from above. Runs off the main thread. */
    static Bitmap tile(int w, int h, float radius, boolean see, Inside inside) {
        int pad = Ui.px(PAD); w = Ui.px(w); h = Ui.px(h); radius = Ui.px(radius);
        Bitmap b = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        RectF r = new RectF(pad, pad, pad + w, pad + h);
        Path shape = new Path();
        shape.addRoundRect(r, radius, radius, Path.Direction.CW);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setColor(0x01000000);
        s.setShadowLayer(Ui.px(18), 0, Ui.px(9), 0x55000000);
        c.save();
        c.clipOutPath(shape);   // no shadow under see-through glass
        s.setColor(Color.BLACK);
        c.drawRoundRect(r, radius, radius, s);
        c.restore();
        if (see) fill(c, r.left, r.top, r.right, r.bottom, radius, 0x33ffffff, 0x20ffffff, 0x14ffffff, 0);
        if (inside != null) inside.paint(c, r);
        Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        RadialGradient g = new RadialGradient(0, 0, 1, new int[]{0x57ffffff, 0x14ffffff, 0x00ffffff}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(w * 1.2f, h * .75f);
        m.postTranslate(r.centerX(), r.top - h * .12f);
        g.setLocalMatrix(m);
        light.setShader(g);
        c.drawRoundRect(r, radius, radius, light);
        edge(c, r.left, r.top, r.right, r.bottom, radius, 190);
        b.prepareToDraw();
        return b;
    }
    /** src fills the tile, cropped to fit. */
    static Bitmap picture(Bitmap src, int w, int h, float radius) {
        return tile(w, h, radius, false, (c, r) -> c.drawRoundRect(r, Ui.px(radius), Ui.px(radius), cover(src, r)));
    }
    static Paint cover(Bitmap src, RectF r) {
        float s = Math.max(r.width() / src.getWidth(), r.height() / src.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate(r.centerX() - src.getWidth() * s / 2, r.centerY() - src.getHeight() * s / 2);
        BitmapShader sh = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        sh.setLocalMatrix(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(sh);
        return p;
    }
    static synchronized Bitmap blank() { if (blank == null) blank = tile(312, 176, 22, true, null); return blank; }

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
    private Glass() {}
}
