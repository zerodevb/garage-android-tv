package com.thegaragedevs.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** The glass gear gate behind everything, with the light that travels through its channels. Camera as in design/gate3d.js. */
final class Gate extends View {
    static final int X = 952, Y = 64;   // where the cropped picture sits on the 1920x1080 grid
    static final float[][] GEARS = {{-1.5f, 1.25f}, {-1.5f, -1.25f}, {0, 1.25f}, {0, -1.25f}, {1.5f, 1.25f}, {1.5f, -1.25f}};
    static final float[] NEUTRAL = {0, 0};
    private static final double[] EYE = {-2.5, -4.3, 5.0};
    private static final float F = 1350, CX = 1375, CY = 322;
    private final double[] w = new double[3], u = new double[3], v = new double[3];
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap bead, beam, softBead, softBeam;   // soft: for the blurred picture behind a menu, which is drawn without the graphics chip
    private Bitmap glass;
    private float[] at = NEUTRAL, goal = NEUTRAL;
    private ValueAnimator anim;

    Gate(Context c) {
        super(c);
        double l = Math.sqrt(EYE[0] * EYE[0] + EYE[1] * EYE[1] + EYE[2] * EYE[2]), k = Math.hypot(EYE[0], EYE[1]);
        for (int i = 0; i < 3; i++) w[i] = -EYE[i] / l;
        u[0] = w[1] / (k / l); u[1] = -w[0] / (k / l);
        v[0] = u[1] * w[2]; v[1] = -u[0] * w[2]; v[2] = u[0] * w[1] - u[1] * w[0];
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        new Thread(() -> { Bitmap g = BitmapFactory.decodeResource(getResources(), R.drawable.gate, o); g.prepareToDraw(); post(() -> { glass = g; invalidate(); }); }).start();
        int q = Ui.px(36);
        beam = Bitmap.createBitmap(q, q, Bitmap.Config.ARGB_8888);
        Paint lp = new Paint();
        lp.setShader(new RadialGradient(q / 2f, q / 2f, q / 2f, new int[]{0xb05ff0de, 0x905ff0de, 0x305ff0de, 0x005ff0de}, new float[]{0, .25f, .6f, 1}, Shader.TileMode.CLAMP));
        new Canvas(beam).drawRect(0, 0, q, q, lp);
        int s = Ui.px(440);
        bead = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas b = new Canvas(bead);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float m = s / 2f, r = Ui.px(29);
        p.setShader(new RadialGradient(m, m, m, new int[]{0x806effec, 0x293cdcc8, 0x003cdcc8}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        b.save(); b.scale(1, .75f, m, m); b.drawCircle(m, m, m, p); b.restore();
        p.setShader(new RadialGradient(m, m, r * 2.2f, new int[]{0xc88cfff0, 0xa08cfff0, 0x008cfff0}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        b.drawCircle(m, m, r * 2.2f, p);
        p.setShader(new RadialGradient(m - r * .24f, m - r * .44f, r * 1.7f, new int[]{0xffffffff, 0xffe9fffb, 0xff8df3e4, 0xff2fb8a8}, new float[]{.12f, .34f, .7f, 1}, Shader.TileMode.CLAMP));
        b.drawCircle(m, m, r, p);
        // Fixed in graphics memory: as ordinary bitmaps the TV scrambled them while a small video window was showing.
        softBead = bead; softBeam = beam;
        bead = bead.copy(Bitmap.Config.HARDWARE, false);
        beam = beam.copy(Bitmap.Config.HARDWARE, false);
    }
    private float[] project(double x, double y, double z) {
        double a = x - EYE[0], b = y - EYE[1], c = z - EYE[2], d = a * w[0] + b * w[1] + c * w[2];
        return new float[]{(float) (CX - X + F * (a * u[0] + b * u[1]) / d) * Ui.scale, (float) (CY - Y - F * (a * v[0] + b * v[1] + c * v[2]) / d) * Ui.scale, (float) (F / d / 215)};
    }

    /** Like a real stick: back to the neutral rail, across, and into the next gear. gear < 0 rests in neutral. */
    void shift(int gear) {
        float[] g = gear >= 0 && gear < GEARS.length ? GEARS[gear] : NEUTRAL;
        if (g == goal) return;
        goal = g;
        if (anim != null) anim.cancel();
        float[][] p = {at, {at[0], 0}, {g[0], 0}, g};
        float a = Math.abs(p[0][1]), b = Math.abs(g[0] - at[0]), d = Math.abs(g[1]), all = a + b + d;
        if (all == 0) return;
        anim = ValueAnimator.ofFloat(0, all).setDuration(Ui.ms(360));
        anim.setInterpolator(Ui.OUT);
        anim.addUpdateListener(x -> {
            float s = (float) x.getAnimatedValue();
            int i = s <= a ? 0 : s <= a + b ? 1 : 2;
            float len = i == 0 ? a : i == 1 ? b : d, k = len == 0 ? 1 : (s - (i == 0 ? 0 : i == 1 ? a : a + b)) / len;
            at = new float[]{p[i][0] + (p[i + 1][0] - p[i][0]) * k, p[i][1] + (p[i + 1][1] - p[i][1]) * k};
            invalidate();
        });
        anim.start();
    }

    /** A ready-made strip of light, stretched between two points: far cheaper for the GPU than soft lines. */
    private void beam(Canvas c, float[] a, float[] b, boolean start) {
        Bitmap beam = c.isHardwareAccelerated() ? this.beam : softBeam;
        float len = (float) Math.hypot(b[0] - a[0], b[1] - a[1]), h = beam.getHeight() / 2f;
        if (len < 1) return;
        c.save();
        c.translate(a[0], a[1]);
        c.rotate((float) Math.toDegrees(Math.atan2(b[1] - a[1], b[0] - a[0])));
        if (start) { from.set(0, 0, (int) h, beam.getHeight()); to.set(-h, -h, 0, h); c.drawBitmap(beam, from, to, pic); }
        from.set((int) h, 0, (int) h + 1, beam.getHeight());
        to.set(0, -h, len, h);
        c.drawBitmap(beam, from, to, pic);
        c.restore();
    }
    private final Rect from = new Rect();
    private final RectF to = new RectF();
    @Override public boolean hasOverlappingRendering() { return false; }   // fades without an extra full-size layer

    @Override protected void onDraw(Canvas c) {
        c.save(); c.scale(Ui.scale, Ui.scale); if (glass != null) c.drawBitmap(glass, 0, 0, pic); c.restore();
        float[] n = project(0, 0, .08), m = project(at[0], 0, .08), e = project(at[0], at[1], .08), b = project(at[0], at[1], .16);
        beam(c, n, m, true);
        beam(c, m, e, true);   // its cap rounds off the corner
        c.save(); c.translate(b[0], b[1]); c.scale(b[2], b[2]); c.drawBitmap(c.isHardwareAccelerated() ? bead : softBead, -bead.getWidth() / 2f, -bead.getHeight() / 2f, pic); c.restore();
    }
}
