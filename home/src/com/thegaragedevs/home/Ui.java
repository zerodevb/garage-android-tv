package com.thegaragedevs.home;

import android.animation.TimeInterpolator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Colours, sizes (designed on a 1920x1080 grid) and small view builders. */
final class Ui {
    static final int NIGHT = 0xff0f2326, CHALK = 0xffeef5f4, SOFT = 0xffc9d6d6;
    static final TimeInterpolator OUT = new PathInterpolator(0, 0, .2f, 1);
    static float speed = 1;   // the TV's animation setting; ms() cancels it out so ours keep their timing
    static long ms(int v) { return speed <= 0 ? 0 : Math.round(v / speed); }
    static Drawable drawable(Context c, String name) {
        Drawable d = c.getDrawable(c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName())).mutate();
        d.setTint(CHALK);
        return d;
    }
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL),
            MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL),
            BOLD = Typeface.create("sans-serif", Typeface.BOLD), LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static float scale = 1;

    static int px(float v) { return Math.round(v * scale); }

    static TextView text(Context c, String s, float size, Typeface face, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * scale);
        t.setTypeface(face);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }
    static TextView lines(TextView t, int max) { t.setMaxLines(max); t.setEllipsize(TextUtils.TruncateAt.END); return t; }

    static <T extends View> T place(FrameLayout to, T v, float w, float h, int gravity, float x, float y) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(size(w), size(h), gravity);
        if ((gravity & Gravity.RIGHT) == Gravity.RIGHT) p.rightMargin = px(x); else p.leftMargin = px(x);
        if ((gravity & Gravity.BOTTOM) == Gravity.BOTTOM) p.bottomMargin = px(y); else p.topMargin = px(y);
        to.addView(v, p);
        return v;
    }
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static int size(float v) { return v < 0 ? (int) v : px(v); }
    private Ui() {}
}
