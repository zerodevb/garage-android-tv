package com.thegaragedevs.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** A frosted sheet at the right edge: the side panel, and the menu of an app. The frost is one snapshot, blurred when it opens. */
final class Panel extends View {
    static final int W = 640, H = 1024;
    static final class Line {
        Drawable icon; String label; Supplier<String> value; Runnable ok; IntConsumer adjust;
        Line(Drawable i, String l, Supplier<String> v, Runnable ok) { icon = i; label = l; value = v; this.ok = ok; }
    }
    static final class Day { String name; Drawable icon; String high, low; }
    String title = "", sub = "";
    List<Day> days = new ArrayList<>();
    List<Line> lines = new ArrayList<>();
    int sel;
    boolean open;
    private Bitmap frost;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Panel(Context c) { super(c); setVisibility(GONE); }

    void show(View behind) {
        int k = 8;
        Bitmap b = Bitmap.createBitmap(behind.getWidth() / k, behind.getHeight() / k, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(1f / k, 1f / k);
        behind.draw(c);
        Glass.blur(b, 4);
        frost = b;
       
        sel = 0;
        open = true;
        setVisibility(VISIBLE);
        setTranslationX(Ui.px(W + 40));
        animate().translationX(0).setDuration(Ui.ms(220)).setInterpolator(Ui.OUT).withEndAction(null);
        invalidate();
    }
    void hide() {
        if (!open) return;
        open = false;
        animate().translationX(Ui.px(W + 40)).setDuration(Ui.ms(160)).withEndAction(() -> { setVisibility(GONE); frost = null; });
    }
    void move(int dx, int dy) {
        if (dy != 0) sel = Math.max(0, Math.min(lines.size() - 1, sel + dy));
        else if (lines.get(sel).adjust != null) lines.get(sel).adjust.accept(dx);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = Ui.px(W), h = Ui.px(H), r = Ui.px(48);
        if (frost != null) {
            BitmapShader s = new BitmapShader(frost, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(8, 8);
            m.postTranslate(-getLeft(), -getTop());
            s.setLocalMatrix(m);
            p.setShader(s);
            p.setFilterBitmap(true);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            p.setShader(null);
        }
        Glass.fill(c, 0, 0, w, h, r, 0xbd2a4d51, 0xb81c3d41, 0xb3153034, 190);
        text(c, title, title.length() > 6 ? 56 : 88, Ui.LIGHT, Ui.CHALK, 60, title.length() > 6 ? 116 : 122, 520, Paint.Align.LEFT);
        text(c, sub, 28, Ui.REGULAR, Ui.SOFT, 60, title.length() > 6 ? 166 : 174, 520, Paint.Align.LEFT);
        float y = 220;
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            float x = 88 + i * 116;
            text(c, d.name, 26, Ui.REGULAR, Ui.SOFT, x, y + 26, 110, Paint.Align.CENTER);
            if (d.icon != null) { d.icon.setBounds(Ui.px(x - 22), Ui.px(y + 44), Ui.px(x + 22), Ui.px(y + 88)); d.icon.draw(c); }
            text(c, d.high, 28, Ui.MEDIUM, Ui.CHALK, x, y + 126, 110, Paint.Align.CENTER);
            text(c, d.low, 26, Ui.REGULAR, Ui.SOFT, x, y + 162, 110, Paint.Align.CENTER);
        }
        if (!days.isEmpty()) y += 200;
        for (int i = 0; i < lines.size(); i++, y += 84) {
            Line l = lines.get(i);
            boolean on = i == sel;
            if (on) { p.setShader(new LinearGradient(0, Ui.px(y), 0, Ui.px(y + 80), 0xffffffff, 0xffdfe9e8, Shader.TileMode.CLAMP));
                c.drawRoundRect(Ui.px(32), Ui.px(y), Ui.px(W - 32), Ui.px(y + 80), Ui.px(40), Ui.px(40), p); p.setShader(null); }
            int ink = on ? Ui.NIGHT : Ui.CHALK;
            l.icon.setTint(ink);
            l.icon.setBounds(Ui.px(60), Ui.px(y + 22), Ui.px(96), Ui.px(y + 58));
            l.icon.draw(c);
            text(c, l.label, 30, Ui.REGULAR, ink, 122, y + 51, 300, Paint.Align.LEFT);
            String v = l.value == null ? null : l.value.get();
            if (v != null) text(c, v, 28, Ui.REGULAR, on ? 0xff35555a : Ui.SOFT, W - 60, y + 50, 240, Paint.Align.RIGHT);
        }
    }
    private void text(Canvas c, String s, float size, Typeface f, int color, float x, float y, float max, Paint.Align a) {
        if (s == null) return;
        tp.setTypeface(f); tp.setTextSize(size * Ui.scale); tp.setColor(color); tp.setTextAlign(a);
        CharSequence q = TextUtils.ellipsize(s, tp, Ui.px(max), TextUtils.TruncateAt.END);
        c.drawText(q, 0, q.length(), Ui.px(x), Ui.px(y), tp);
    }
}
