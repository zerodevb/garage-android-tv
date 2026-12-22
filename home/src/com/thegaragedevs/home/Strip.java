package com.thegaragedevs.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** One row of tiles, or a grid. It draws only what is on screen, so 200 channels cost the same as 20. */
final class Strip extends View {
    static final int W = 312, H = 176, STEP = 344, LINE = 212, LEFT = 116, TOP = 40, SHOWN = 5;
    List<Item> items = new ArrayList<>();
    int sel;
    boolean moving;
    private final boolean grid;
    private boolean on;
    private int prev = -1;
    private float scroll, from, to, t = 1;
    private ValueAnimator anim;
    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap lock;
    private final Apps apps;
    private final RectF box = new RectF();

    Strip(Context c, boolean grid, Apps apps) {
        super(c);
        this.grid = grid;
        this.apps = apps;
        ring.setStyle(Paint.Style.STROKE);
        text.setTypeface(Ui.MEDIUM); text.setColor(Ui.CHALK); text.setTextSize(Ui.px(28));
        small.setTypeface(Ui.REGULAR); small.setColor(Ui.SOFT); small.setTextSize(Ui.px(28));
        lock = Bitmap.createBitmap(Ui.px(44), Ui.px(44), Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(lock);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xcc0f2326);
        k.drawCircle(Ui.px(22), Ui.px(22), Ui.px(22), p);
        android.graphics.drawable.Drawable d = Ui.drawable(c, "lock");
        d.setBounds(Ui.px(10), Ui.px(10), Ui.px(34), Ui.px(34));
        d.draw(k);
    }
    Item item() { return items.isEmpty() ? null : items.get(Math.min(sel, items.size() - 1)); }
    boolean opensLeft() { return !grid && target() > 0; }
    boolean opensRight() { return !grid && target() < items.size() - SHOWN; }

    void set(List<Item> list) {
        items = list;
        sel = Math.max(0, Math.min(sel, list.size() - 1));
        prev = -1; t = 1;
        scroll = from = to = target();
        invalidate();
    }
    void setOn(boolean v) { if (on != v) { on = v; go(sel, true); } }
    /** false: there is nothing further that way. */
    boolean move(int dx, int dy) {
        int n = grid ? sel + dx + dy * SHOWN : sel + dx;
        if (grid && dx != 0 && (sel % SHOWN + dx < 0 || sel % SHOWN + dx >= SHOWN)) return true;
        if (grid && dy > 0 && n >= items.size() && sel / SHOWN < (items.size() - 1) / SHOWN) n = items.size() - 1;
        if (n < 0 || n >= items.size()) return dx != 0;
        if (moving) items.add(n, items.remove(sel));
        go(n, false);
        return true;
    }
    void go(int n, boolean still) {
        prev = still ? -1 : sel;
        sel = n;
        from = scroll; to = target();
        if (anim != null) anim.cancel();
        t = 0;
        anim = ValueAnimator.ofFloat(0, 1).setDuration(Ui.ms(170));
        anim.setInterpolator(Ui.OUT);
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); scroll = from + (to - from) * t; invalidate(); });
        anim.start();
    }
    private float target() {
        if (grid) return Math.max(0, Math.min(sel / SHOWN - 1, (items.size() - 1) / SHOWN - 3));
        int cur = Math.round(to);
        int lo = Math.max(0, sel - SHOWN + 1), hi = Math.min(sel, Math.max(0, items.size() - SHOWN));
        return Math.max(lo, Math.min(cur, Math.max(lo, hi)));
    }

    @Override protected void onDraw(Canvas c) {
        for (int i = 0; i < items.size(); i++) if (i != sel) tile(c, i, on && i == prev ? 1 - t : 0);
        if (!items.isEmpty()) tile(c, sel, on ? t : 1 - t);
    }
    private void tile(Canvas c, int i, float zoom) {
        if (i == sel && !on && t == 1) zoom = 0;
        float x = Ui.px(LEFT + (grid ? i % SHOWN * STEP : (i - scroll) * STEP)), y = Ui.px(TOP + (grid ? (i / SHOWN - scroll) * LINE : 0));
        int w = Ui.px(W), h = Ui.px(H), pad = Ui.px(Glass.PAD);
        if (x + w + pad < 0 || x - pad > getWidth() || y + h + pad < 0 || y - pad > getHeight()) return;
        Item a = items.get(i);
        c.save();
        if (zoom > 0) { float s = 1 + .07f * zoom; c.scale(s, s, x + w / 2f, y + h / 2f); }
        c.drawBitmap(a.art != null ? a.art : Glass.blank(), x - pad, y - pad, pic);
        if (a.art == null) {
            int in = Ui.px(26);
            if (a.icon != null) { 
                int iw = Ui.px(40), ih = iw;
                if (a.logo != null) { float k = Math.min(Ui.px(150) / (float) a.icon.getIntrinsicWidth(), Ui.px(64) / (float) a.icon.getIntrinsicHeight()); iw = Math.round(a.icon.getIntrinsicWidth() * k); ih = Math.round(a.icon.getIntrinsicHeight() * k); }
                a.icon.setBounds((int) x + in, (int) y + in, (int) x + in + iw, (int) y + in + ih);
                a.icon.draw(c);
            }
            if (a.number != null) c.drawText(a.number, x + in, y + Ui.px(56), small);
            if (a.label != null) {
                if (a.fitted == null) a.fitted = TextUtils.ellipsize(a.label, text, w - 2 * in, TextUtils.TruncateAt.END);
                c.drawText(a.fitted, 0, a.fitted.length(), x + in, y + h - Ui.px(32), text);
            }
        }
        if (a.progress >= 0) {
            float l = x + Ui.px(20), r = x + w - Ui.px(20), b = y + h - Ui.px(16), k = Ui.px(6);
            bar.setColor(0x59eef5f4); c.drawRoundRect(l, b - k, r, b, k / 2, k / 2, bar);
            bar.setColor(Ui.CHALK); c.drawRoundRect(l, b - k, l + (r - l) * a.progress, b, k / 2, k / 2, bar);
        }
        if (a.app != null && apps.locked(a.app.id)) c.drawBitmap(lock, x + w - Ui.px(56), y + Ui.px(12), pic);
        if (zoom > 0) {
            int alpha = Math.round(255 * zoom);
            rim(c, x, y, w, h, 2.5f, 5, 0x0b1a1c, alpha);
            rim(c, x, y, w, h, 7.5f, 5, moving && i == sel ? 0x5ff0de : 0xffffff, alpha);
        }
        c.restore();
    }
    private void rim(Canvas c, float x, float y, float w, float h, float out, float width, int rgb, int alpha) {
        float o = out * Ui.scale, r = Ui.px(22) + o;
        ring.setStrokeWidth(width * Ui.scale);
        ring.setColor(alpha << 24 | rgb);
        box.set(x - o, y - o, x + w + o, y + h + o);
        c.drawRoundRect(box, r, r, ring);
    }
}
