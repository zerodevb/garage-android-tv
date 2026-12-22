package com.thegaragedevs.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;

import java.security.MessageDigest;
import java.security.SecureRandom;

/** Four digits, from the number keys or the pad on screen. It guards apps opened from Garage Home only. */
final class Pin extends View {
    private static final String KEYS = "123456789<0";
    private final SharedPreferences prefs;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String typed = "", first, title, note;
    private int sel;
    private Runnable then;
    boolean open;

    Pin(Context c, SharedPreferences prefs) { super(c); this.prefs = prefs; setVisibility(GONE); }

    /** Asks for the PIN (or lets you choose one the first time), then runs then. */
    void ask(String why, Runnable then) {
        this.then = then;
        typed = ""; first = null; sel = 4; open = true;
        title = prefs.contains("pin") ? "Enter your PIN" : "Choose a PIN";
        note = why;
        setVisibility(VISIBLE);
        setAlpha(0);
        animate().alpha(1).setDuration(Ui.ms(150));
        invalidate();
    }
    void close() { open = false; then = null; setVisibility(GONE); }

    void key(int code) {
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) digit((char) ('0' + code - KeyEvent.KEYCODE_0));
        else if (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9) digit((char) ('0' + code - KeyEvent.KEYCODE_NUMPAD_0));
        else if (code == KeyEvent.KEYCODE_DPAD_LEFT && sel % 3 > 0) sel--;
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT && sel % 3 < 2 && sel < 10) sel++;
        else if (code == KeyEvent.KEYCODE_DPAD_UP && sel > 2) sel -= 3;
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN && sel < 9) sel = Math.min(10, sel + 3);
        else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) digit(KEYS.charAt(sel));
        invalidate();
    }
    private void digit(char d) {
        if (d == '<') { if (!typed.isEmpty()) typed = typed.substring(0, typed.length() - 1); return; }
        typed += d;
        if (typed.length() < 4) return;
        String pin = typed;
        typed = "";
        if (prefs.contains("pin")) { if (hash(pin, prefs.getString("salt", "")).equals(prefs.getString("pin", null))) done(); else note = "That PIN isn't right. Try again."; }
        else if (first == null) { first = pin; title = "Enter it again"; note = "To make sure it's right"; }
        else if (first.equals(pin)) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            String salt = Base64.encodeToString(b, Base64.NO_WRAP);
            prefs.edit().putString("salt", salt).putString("pin", hash(pin, salt)).apply();
            done();
        } else { first = null; title = "Choose a PIN"; note = "Those didn't match. Start again."; }
    }
    private void done() { Runnable r = then; close(); if (r != null) r.run(); }
    private static String hash(String pin, String salt) {
        try {
            byte[] h = (salt + pin).getBytes("UTF-8");
            for (int i = 0; i < 2000; i++) h = MessageDigest.getInstance("SHA-256").digest(h);
            return Base64.encodeToString(h, Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(0xb8081416);
        float w = Ui.px(620), h = Ui.px(820), l = (getWidth() - w) / 2, t = (getHeight() - h) / 2, m = l + w / 2;
        p.setShader(null); p.setColor(0xff17363a);
        c.drawRoundRect(l, t, l + w, t + h, Ui.px(48), Ui.px(48), p);
        Glass.fill(c, l, t, l + w, t + h, Ui.px(48), 0x2bffffff, 0x0fffffff, 0x17ffffff, 190);
        p.setTextAlign(Paint.Align.CENTER);
        label(c, title, 48, Ui.MEDIUM, Ui.CHALK, m, t + Ui.px(100));
        label(c, note, 28, Ui.REGULAR, Ui.SOFT, m, t + Ui.px(150));
        for (int i = 0; i < 4; i++) { p.setColor(i < typed.length() ? Ui.CHALK : 0x40ffffff); c.drawCircle(m + Ui.px((i - 1.5f) * 56), t + Ui.px(218), Ui.px(12), p); }
        for (int i = 0; i < KEYS.length(); i++) {
            float x = m + Ui.px((i % 3 - 1) * 150), y = t + Ui.px(330 + i / 3 * 124);
            p.setColor(i == sel ? Color.WHITE : 0x24ffffff);
            c.drawCircle(x, y, Ui.px(52), p);
            String k = KEYS.substring(i, i + 1);
            label(c, k.equals("<") ? "\u2190" : k, 40, Ui.MEDIUM, i == sel ? Ui.NIGHT : Ui.CHALK, x, y + Ui.px(14));
        }
    }
    private void label(Canvas c, String s, float size, Typeface f, int color, float x, float y) {
        p.setTypeface(f); p.setTextSize(size * Ui.scale); p.setColor(color); c.drawText(s, x, y, p);
    }
}
