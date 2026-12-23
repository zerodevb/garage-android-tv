package com.thegaragedevs.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.*;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Garage Home for Android TV. One screen that handles every key itself, so moving never waits for a layout. */
public final class MainActivity extends Activity {
    static final int TEAL = 0x0e968a, ROW = 306, ROWS_TOP = 640;
    private static final String[] TABS = {"Home", "Live", "Apps"};

    private static final class Row { String name; Strip strip; TextView title; Row(String n, Strip s, TextView t) { name = n; strip = s; title = t; } }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newFixedThreadPool(2), pictures = Executors.newFixedThreadPool(2);
    private SharedPreferences prefs;
    private Apps apps;
    private FrameLayout root, scene, rowsBox;
    private Glow glow;
    private Gate gate;
    private Art art;
    private Shelf shelf;
    private Bar bar;
    private TextView name, line, empty;
    private Panel panel;
    private Pin pin;
    private View veil;
    private Strip liveGrid, appGrid;
    private final List<Row> all = new ArrayList<>(), rows = new ArrayList<>();
    private int page, row;
    private boolean inBar, okHeld, resumed;
    private int barSel;
    private List<Apps.App> appList = new ArrayList<>();
    private List<Feed.Story> news = new ArrayList<>();
    private int story;
    private JSONObject weather;
    private String city = "", temp = "";
    private long feedAt;
    private final LruCache<String, Bitmap> big = new LruCache<>(6);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Safe.watch(this);
        if (safe = Safe.needed(this)) { Safe.show(this); return; }
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        Ui.scale = getResources().getDisplayMetrics().widthPixels / 1920f;
        apps = new Apps(this, prefs);
        long t0 = android.os.SystemClock.uptimeMillis();
        build();
        Log.i("GarageHome", "built in " + (android.os.SystemClock.uptimeMillis() - t0) + " ms");
        setContentView(root);
        getWindow().setBackgroundDrawable(null);   // the glow covers the whole screen
        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);   // turned on or off
        f.addDataScheme("package");
        registerReceiver(changed, f);
        loadApps();
        loadInputs();
        today(null, null);
        if (!Programs.allowed(this)) requestPermissions(new String[]{Programs.PERMISSION}, 1);
        refresh();
    }
    private boolean safe;
    @Override public void onBackPressed() { }   // a home screen never closes
    @Override public void onTrimMemory(int level) { if (level >= TRIM_MEMORY_BACKGROUND) big.evictAll(); }
    @Override protected void onDestroy() { if (!safe) unregisterReceiver(changed); work.shutdownNow(); pictures.shutdownNow(); super.onDestroy(); }
    private final BroadcastReceiver changed = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { loadApps(); } };

    @Override protected void onResume() {
        super.onResume();
        if (safe) return;
        resumed = true;
        Ui.speed = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1);
        loadWatching();
        if (System.currentTimeMillis() - feedAt > 30 * 60000) loadFeeds();
        tick.run();
    }
    @Override protected void onPause() { resumed = false; ui.removeCallbacks(tick); super.onPause(); }
    /** Home pressed while Garage Home is showing, or coming back to it: start at the first app. */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!safe) toStart(); }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { if (safe) return; loadWatching(); liveGrid.set(new ArrayList<>()); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            bar.invalidate();
            if (panel.open && panel.days.size() > 0) { panel.title = clock(); panel.invalidate(); }
            if (System.currentTimeMillis() - feedAt > 30 * 60000) loadFeeds();
            ui.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 50);
        }
    };
    private static String clock() { return new SimpleDateFormat("HH:mm", Locale.ENGLISH).format(new Date()); }

    // ---------- what is on screen ----------
    private void build() {
        root = new FrameLayout(this);
        scene = new FrameLayout(this);
        root.addView(scene, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        int tl = Gravity.TOP | Gravity.LEFT;
        scene.addView(glow = new Glow(this), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        Ui.place(scene, gate = new Gate(this), 852 + 40, 628, tl, Gate.X, Gate.Y);
        Ui.place(scene, art = new Art(this), 704, 396, tl, 1100, 196);
        Ui.place(scene, shelf = new Shelf(this), Ui.MATCH, 244, tl, 0, 666);
        name = Ui.lines(Ui.text(this, "", 116, Ui.MEDIUM, Ui.CHALK), 2);
        name.setLetterSpacing(-.03f);
        line = Ui.lines(Ui.text(this, "", 32, Ui.REGULAR, Ui.SOFT), 1);
        FrameLayout hero = new FrameLayout(this);
        android.widget.LinearLayout words = new android.widget.LinearLayout(this);
        words.setOrientation(android.widget.LinearLayout.VERTICAL);
        words.addView(name);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        lp.topMargin = Ui.px(20);
        words.addView(line, lp);
        hero.addView(words, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER_VERTICAL));
        Ui.place(scene, hero, 940, 396, tl, 116, 196);
        heroBox = hero;

        rowsBox = new FrameLayout(this);
        rowsBox.setClipChildren(false);
        scene.setClipChildren(false);
        Ui.place(scene, rowsBox, Ui.MATCH, 5 * ROW, tl, 0, ROWS_TOP);
        for (String n : new String[]{"Your apps", "Continue watching", "Your channels", "TV and inputs", "Today"}) {
            Strip s = new Strip(this, false, apps);
            TextView t = Ui.text(this, n, 28, Ui.MEDIUM, Ui.SOFT);
            rowsBox.addView(s, new FrameLayout.LayoutParams(Ui.MATCH, Ui.px(Strip.H + 2 * Strip.TOP)));
            rowsBox.addView(t, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
            t.setTranslationX(Ui.px(116));
            all.add(new Row(n, s, t));
        }
        Ui.place(scene, liveGrid = new Strip(this, true, apps), Ui.MATCH, 930, tl, 0, 150);
        Ui.place(scene, appGrid = new Strip(this, true, apps), Ui.MATCH, 930, tl, 0, 150);
        empty = Ui.text(this, "", 32, Ui.REGULAR, Ui.SOFT);
        Ui.place(scene, empty, 1200, Ui.WRAP, tl, 116, 300);
        Ui.place(scene, bar = new Bar(this), Ui.MATCH, 132, tl, 0, 20);
        veil = new View(this);
        veil.setBackgroundColor(0xff081416);
        veil.setAlpha(0);
        root.addView(veil, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        Ui.place(root, panel = new Panel(this), Panel.W, Panel.H, tl, 1920 - 28 - Panel.W, 28);
        root.addView(pin = new Pin(this, prefs), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        Glass.blank();
        arrange(false);
    }
    private View heroBox;

    /** Which rows exist right now, where they sit, and what has focus. */
    private void arrange(boolean animate) {
        rows.clear();
        for (Row r : all) if (!r.strip.items.isEmpty() || r == all.get(0)) rows.add(r);
        row = Math.min(row, rows.size() - 1);
        boolean home = page == 0;
        for (Row r : all) {
            int i = rows.indexOf(r);
            boolean here = i >= 0;
            r.strip.setVisibility(here ? View.VISIBLE : View.GONE);
            r.title.setVisibility(here && i > 0 ? View.VISIBLE : View.GONE);
            if (!here) continue;
            r.strip.setTranslationY(Ui.px(i * ROW + 60 - Strip.TOP));
            r.title.setTranslationY(Ui.px(i * ROW - 20));
            float a = i < row ? 0 : 1;
            for (View v : new View[]{r.strip, r.title}) if (animate) v.animate().alpha(a).setDuration(Ui.ms(180)); else { v.animate().cancel(); v.setAlpha(a); }
            r.strip.setOn(home && !inBar && i == row);
        }
        float y = Ui.px(ROWS_TOP - row * ROW);
        if (animate) rowsBox.animate().y(y).setDuration(Ui.ms(230)).setInterpolator(Ui.OUT); else { rowsBox.animate().cancel(); rowsBox.setY(y); }
        rowsBox.setVisibility(home ? View.VISIBLE : View.GONE);
        shelf.setVisibility(home ? View.VISIBLE : View.GONE);
        heroBox.setVisibility(home ? View.VISIBLE : View.GONE);
        liveGrid.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
        appGrid.setVisibility(page == 2 ? View.VISIBLE : View.GONE);
        liveGrid.setOn(page == 1 && !inBar);
        appGrid.setOn(page == 2 && !inBar);
        boolean none = page == 1 && liveGrid.items.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        if (none) empty.setText(Programs.allowed(this) ? "Looking for channels\u2026" : "Garage Home needs permission to read TV listings before it can show your channels.");
        refresh();
    }
    private Strip strip() { return page == 1 ? liveGrid : page == 2 ? appGrid : rows.get(row).strip; }

    /** The large text, the light and the gate follow whatever is selected. */
    private void refresh() {
        Item x = strip().item();
        shelf.set(rows.get(row).strip.opensLeft(), rows.get(row).strip.opensRight());
        bar.invalidate();
        boolean home = page == 0;
        gate.animate().alpha(!home ? .22f : x != null && x.picture != null ? .35f : 1).translationX(home && x != null ? -Ui.px(10) * Math.min(5, strip().sel) : 0).setDuration(Ui.ms(300));
        gate.shift(home && row == 0 && x != null && strip().sel < 5 ? strip().sel : -1);
        glow.show(!home && x != null && x.app == null || x == null ? TEAL : dim(x.color));
        if (!home || x == null) { art.show(null); return; }
        name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(x.title.length() > 32 ? 60 : x.title.length() > 15 ? 84 : 116));
        name.setText(x.title);
        line.setText(x.line);
        if (x.picture == null) { art.show(null); return; }
        Bitmap have = big.get(x.picture);
        art.show(have);
        if (have == null) pictures.execute(() -> {
            try {
                Bitmap src = Programs.picture(this, x.picture, 704, 396), done = Glass.picture(src, 704, 396, 30);
                ui.post(() -> { big.put(x.picture, done); if (page == 0 && strip().item() == x) art.show(done); });
            } catch (Exception | OutOfMemoryError e) { Log.w("GarageHome", "picture: " + e); }
        });
    }
    private static int dim(int rgb) { return Color.rgb(Math.round(Color.red(rgb) * .74f), Math.round(Color.green(rgb) * .74f), Math.round(Color.blue(rgb) * .74f)); }

    private void toStart() {
        panelOff(); if (pin.open) pin.close();
        stopMoving();
        page = 0; row = 0; inBar = false; barSel = 0;
        for (Row r : all) { r.strip.sel = 0; r.strip.set(r.strip.items); }
        for (Strip g : new Strip[]{liveGrid, appGrid}) { g.sel = 0; g.set(g.items); }
        arrange(false);
    }

    // ---------- keys ----------
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (safe) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (pin.open) { if (k == KeyEvent.KEYCODE_BACK) { if (!down) pin.close(); return true; } if (ok || k >= 7 && k <= 22 || k >= 144 && k <= 153) { if (down && (!ok || e.getRepeatCount() == 0)) pin.key(k); return true; } return super.dispatchKeyEvent(e); }
        if (ok) {   // short press on release, menu when held
            if (down && e.getRepeatCount() == 0) okHeld = false;
            if (down && !okHeld && (e.isLongPress() || e.getRepeatCount() > 0)) { okHeld = true; held(); }
            if (!down && !okHeld) press();
            if (!down) okHeld = false;
            return true;
        }
        if (k == KeyEvent.KEYCODE_BACK) { if (!down) back(); return true; }
        if (k == KeyEvent.KEYCODE_MENU) { if (down && e.getRepeatCount() == 0) held(); return true; }
        int dx = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0, dy = k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
        if (dx != 0 || dy != 0) { if (down) move(dx, dy, e.getRepeatCount() > 0); return true; }
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_5 && !panel.open) { if (down && e.getRepeatCount() == 0) gear(k - KeyEvent.KEYCODE_0); return true; }
        return super.dispatchKeyEvent(e);
    }
    private void move(int dx, int dy, boolean repeat) {
        if (panel.open) { panel.move(dx, dy); return; }
        if (inBar) {
            if (dx != 0) { int n = Math.max(0, Math.min(3, barSel + dx)); if (n == barSel) return; barSel = n; if (n < 3) { page = n; if (n == 1) loadChannels(); arrange(false); } else refresh(); }
            else if (dy > 0) { inBar = false; if (barSel == 3) barSel = page; arrange(true); }
            return;
        }
        Strip s = strip();
        if (s.moving && page == 0) dy = 0;
        if (page == 0 && dy != 0) {
            if (dy < 0 && row == 0) { if (!repeat) toBar(); return; }
            int n = Math.max(0, Math.min(rows.size() - 1, row + dy));
            if (n != row) { row = n; arrange(true); }
            return;
        }
        if (!s.move(dx, dy) && dy < 0 && !s.moving && !repeat) toBar();
        refresh();
    }
    private void toBar() { inBar = true; barSel = page; arrange(true); }
    private void press() {
        if (panel.open) { Panel.Line l = panel.lines.get(panel.sel); if (l.ok != null) l.ok.run(); panel.invalidate(); return; }
        if (inBar) { if (barSel == 3) side(); else { inBar = false; arrange(true); } return; }
        if (strip().moving) { stopMoving(); return; }
        Item x = strip().item();
        if (x != null && x.open != null) x.open.run();
    }
    private void held() {
        if (panel.open || inBar || strip().moving) return;
        Item x = strip().item();
        if (x != null && x.app != null) menu(x.app);
    }
    private void back() {
        if (panel.open) panelOff();
        else if (strip().moving) stopMoving();
        else if (page != 0 || row != 0 || inBar || strip().sel != 0) toStart();
    }
    /** 1 to 5 open the first five apps; 0 is reverse, the app you used last. */
    private void gear(int n) {
        if (n == 0) { String last = prefs.getString("last", null); for (Apps.App a : appList) if (a.id.equals(last)) { open(a); return; } return; }
        Strip s = all.get(0).strip;
        if (n > s.items.size()) return;
        page = 0; row = 0; inBar = false;
        s.sel = n - 1;
        arrange(true);
        Item x = s.item();
        ui.postDelayed(() -> { if (resumed && x.open != null) x.open.run(); }, 380);   // let the light reach the gear
    }

    // ---------- apps ----------
    private void open(Apps.App a) {
        Runnable go = () -> { prefs.edit().putString("last", a.id).apply(); if (!apps.open(a.id)) say(a.name + " didn't open"); };
        if (apps.locked(a.id)) ask("To open " + a.name, go); else go.run();
    }
    private void loadApps() { work.execute(() -> { long t0 = android.os.SystemClock.uptimeMillis(); List<Apps.App> l = apps.load(); Log.i("GarageHome", "apps in " + (android.os.SystemClock.uptimeMillis() - t0) + " ms"); ui.post(() -> { appList = l; showApps(); }); }); }
    private void showApps() {
        List<Item> l = new ArrayList<>();
        for (Apps.App a : appList) {
            Item x = new Item();
            x.app = a; x.title = a.name; x.line = apps.line(a); x.art = a.art; x.color = apps.color(a.id, a.name);
            x.open = () -> open(a);
            l.add(x);
        }
        all.get(0).strip.set(new ArrayList<>(l.subList(0, Math.min(12, l.size()))));
        appGrid.set(l);
        arrange(false);
        reportFullyDrawn();
    }
    private void menu(Apps.App a) {
        panel.title = a.name.length() > 6 ? a.name : a.name + "       "; panel.sub = apps.line(a); panel.days = new ArrayList<>();
        List<Panel.Line> l = new ArrayList<>();
        l.add(new Panel.Line(Ui.drawable(this, "open"), "Open", null, () -> { panelOff(); open(a); }));
        l.add(new Panel.Line(Ui.drawable(this, "move"), "Move", null, () -> { panelOff(); strip().moving = true; strip().invalidate(); say("Arrows move it. OK when done."); }));
        l.add(new Panel.Line(Ui.drawable(this, "lock"), apps.locked(a.id) ? "Unlock" : "Lock with PIN", null, () -> {
            boolean lock = !apps.locked(a.id);
            panelOff();
            ask(lock ? "Locks " + a.name + " in Garage Home" : "To unlock " + a.name, () -> { apps.setLocked(a.id, lock); strip().invalidate(); loadWatching(); });
        }));
        l.add(new Panel.Line(Ui.drawable(this, "info"), "App info", null, () -> { panelOff(); apps.info(a.id); }));
        panel.lines = l;
        panelOn();
    }
    private void stopMoving() {
        Strip s = strip();
        if (!s.moving) return;
        s.moving = false;
        List<Apps.App> l = new ArrayList<>();
        for (Item x : s.items) if (x.app != null) l.add(x.app);
        for (Apps.App a : appList) if (!l.contains(a)) l.add(a);
        apps.saveOrder(l);
        appList = l;
        int at = s.sel;
        showApps();
        s.sel = at; s.set(s.items);
        refresh();
    }

    // ---------- rows ----------
    /** Rows come and go with their contents; the one you are on stays the one you are on. */
    private void fill(Row r, List<Item> l) {
        Row at = rows.get(row);
        r.strip.set(l);
        int n = 0;
        for (Row x : all) { if (x == at) break; if (!x.strip.items.isEmpty() || x == all.get(0)) n++; }
        row = at.strip.items.isEmpty() && at != all.get(0) ? 0 : n;
        arrange(false);
    }
    private void loadWatching() {
        work.execute(() -> {
            List<Item> mine = Programs.favourites(this, apps);
            ui.post(() -> {
                Map<String, android.graphics.drawable.Drawable> had = new HashMap<>();
                for (Item x : all.get(2).strip.items) had.put(x.logo, x.icon);
                for (Item x : mine) x.icon = had.get(x.logo);
                fill(all.get(2), mine);
                for (Item x : mine) if (x.icon == null && x.logo != null) pictures.execute(() -> {
                    try { Bitmap b = Programs.picture(this, x.logo, 220, 88); ui.post(() -> { x.icon = new android.graphics.drawable.BitmapDrawable(getResources(), b); all.get(2).strip.invalidate(); }); }
                    catch (Exception | OutOfMemoryError e) { Log.w("GarageHome", "logo: " + e.getClass().getSimpleName()); }
                });
            });
            List<Item> l = Programs.watching(this, apps);
            ui.post(() -> {
                Strip s = all.get(1).strip;
                Map<String, Bitmap> had = new HashMap<>();
                for (Item x : s.items) if (x.art != null) had.put(x.picture, x.art);
                for (Item x : l) x.art = had.get(x.picture);
                fill(all.get(1), l);
                for (Item x : l) if (x.art == null && x.picture != null) pictures.execute(() -> {
                    try {
                        Bitmap b = Glass.picture(Programs.picture(this, x.picture, Strip.W, Strip.H), Strip.W, Strip.H, 22);
                        ui.post(() -> { x.art = b; s.invalidate(); });
                    } catch (Exception | OutOfMemoryError e) { Log.w("GarageHome", "tile picture: " + e); }
                });
            });
        });
    }
    private Item card(String icon, String title, String line, Runnable open) {
        Item x = new Item();
        x.icon = Ui.drawable(this, icon); x.title = x.label = title; x.line = line; x.open = open;
        return x;
    }
    private void loadInputs() {
        work.execute(() -> {
            List<Item> found = Programs.inputs(this, apps), l = new ArrayList<>();
            l.add(card("tv", "Live TV", "Back to the last channel", () -> apps.open(Programs.TV)));
            l.add(card("guide", "TV guide", "Opens the Sony programme guide", () -> apps.action("com.sony.dtv.intent.action.GUIDE")));
            l.addAll(found);
            l.add(card("source", "All inputs", "The Sony input list", () -> apps.start(new Intent().setClassName(Programs.TV, Programs.TV + ".inputselect.InputSelectionActivity"))));
            ui.post(() -> { all.get(3).strip.set(l); arrange(false); });
        });
    }
    private void loadChannels() {
        if (!liveGrid.items.isEmpty()) return;
        work.execute(() -> { List<Item> l = Programs.channels(this, apps); ui.post(() -> { if (l.isEmpty()) empty.setText(Programs.allowed(this) ? "No broadcast channels found. Tune the TV in Settings first." : empty.getText()); else { liveGrid.set(l); arrange(false); } }); });
    }

    // ---------- today and weather ----------
    private void today(JSONObject holiday, JSONObject rates) {
        List<Item> l = new ArrayList<>();
        if (!news.isEmpty()) {
            Item x = card("news", "World news", "", null);
            Runnable fill = () -> { Feed.Story s = news.get(story % news.size()); x.title = s.title; x.line = s.source + ". Press OK for the next story"; x.picture = s.image != null && s.image.startsWith("https://") ? s.image : null; };
            fill.run();
            x.open = () -> { story++; fill.run(); refresh(); };
            l.add(x);
        }
        if (holiday != null) try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse(holiday.getString("date"));
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            long n = Math.round((d.getTime() - c.getTimeInMillis()) / 86400000.0);
            Item x = card("flag", holiday.getString("localName"), new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(d) + (n <= 0 ? ", today" : n == 1 ? ", tomorrow" : ", in " + n + " days"), null);
            x.label = "Next holiday";
            l.add(x);
        } catch (Exception e) { Log.w("GarageHome", "holiday", e); }
        if (rates != null) try {
            double all = rates.getJSONObject("rates").getDouble("ALL"), usd = rates.getJSONObject("rates").getDouble("USD");
            Item x = card("coin", String.format(Locale.ENGLISH, "1 \u20ac = %.2f L", all), String.format(Locale.ENGLISH, "1 $ = %.2f L", all / usd), null);
            x.label = "Exchange rate";
            l.add(x);
        } catch (Exception e) { Log.w("GarageHome", "rates", e); }
        all.get(4).strip.set(l);
        arrange(false);
    }
    private interface Get<T> { T get() throws Exception; }
    private static <T> T quiet(String what, Get<T> g) { try { return g.get(); } catch (Exception e) { Log.w("GarageHome", what + ": " + e); return null; } }
    private void loadFeeds() {
        feedAt = System.currentTimeMillis();
        pictures.execute(() -> {
            JSONObject w = quiet("weather", () -> { Feed.Place p = Feed.place(prefs); city = p.city; return Feed.weather(p); });
            List<Feed.Story> n = quiet("news", Feed::news);
            JSONObject h = quiet("holiday", Feed::holiday), r = quiet("rates", Feed::rates);
            ui.post(() -> {
                if (w != null) { weather = w; temp = Math.round(w.optJSONObject("current").optDouble("temperature_2m")) + "\u00b0"; }
                if (n != null) { news = n; story = 0; }
                if (w == null || n == null) feedAt = System.currentTimeMillis() - 25 * 60000;   // try again in five minutes
                today(h, r);
            });
        });
    }

    // ---------- side panel ----------
    private void side() {
        AudioManager am = getSystemService(AudioManager.class);
        panel.title = clock();
        panel.sub = new SimpleDateFormat("EEEE d MMMM", Locale.ENGLISH).format(new Date()) + (city.isEmpty() ? "" : ", " + city);
        panel.days = new ArrayList<>();
        if (weather != null) try {
            JSONObject d = weather.getJSONObject("daily");
            JSONArray t = d.getJSONArray("time"), hi = d.getJSONArray("temperature_2m_max"), lo = d.getJSONArray("temperature_2m_min"), code = d.getJSONArray("weather_code");
            for (int i = 0; i < t.length() && i < 5; i++) {
                Panel.Day x = new Panel.Day();
                x.name = i == 0 ? "Today" : new SimpleDateFormat("EEE", Locale.ENGLISH).format(new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse(t.getString(i)));
                x.icon = Ui.drawable(this, Feed.weatherIcon(code.getInt(i), true));
                x.high = Math.round(hi.getDouble(i)) + "\u00b0"; x.low = Math.round(lo.getDouble(i)) + "\u00b0";
                panel.days.add(x);
            }
        } catch (Exception e) { Log.w("GarageHome", "forecast", e); }
        List<Panel.Line> l = new ArrayList<>();
        l.add(new Panel.Line(Ui.drawable(this, "search"), "Search", null, () -> { panelOff(); search(); }));
        l.add(new Panel.Line(Ui.drawable(this, "bell"), "Notifications", () -> Notes.count < 0 ? null : Notes.count == 0 ? "None" : String.valueOf(Notes.count), () -> { panelOff(); apps.action("com.android.tv.NOTIFICATIONS_PANEL"); }));
        Panel.Line v = new Panel.Line(Ui.drawable(this, "volume"), "Volume", () -> am.isStreamMute(AudioManager.STREAM_MUSIC) ? "Muted" : "\u2039  " + am.getStreamVolume(AudioManager.STREAM_MUSIC) + "  \u203a", null);
        v.adjust = d -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, d > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        v.ok = () -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
        l.add(v);
        l.add(new Panel.Line(Ui.drawable(this, "sleep"), "Sleep timer", null, () -> { panelOff(); apps.open(Apps.TIMERS); }));
        l.add(new Panel.Line(Ui.drawable(this, "picture"), "Picture", null, () -> { panelOff(); apps.action("com.sony.dtv.base.picturesettings"); }));
        l.add(new Panel.Line(Ui.drawable(this, "settings"), "Settings", null, () -> { panelOff(); apps.action(Settings.ACTION_SETTINGS); }));
        panel.lines = l;
        panelOn();
    }
    /** The same path as the remote's search key. Google's search closes itself when it is opened with a plain intent. */
    private void search() {
        long t = android.os.SystemClock.uptimeMillis();
        for (int a : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
            getWindow().getDecorView().dispatchKeyEvent(new KeyEvent(t, t, a, KeyEvent.KEYCODE_SEARCH, 0, 0, -1, 0, 0x200 /* tracking */));
    }
    private void ask(String why, Runnable then) { pin.frost = Frost.snap(scene); pin.ask(why, then); }
    private void panelOn() { panel.show(scene); veil.animate().alpha(.35f).setDuration(Ui.ms(200)); }
    private void panelOff() { panel.hide(); veil.animate().alpha(0).setDuration(Ui.ms(160)); }
    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- small views ----------
    /** The glass tray under the active row. It runs off the screen on a side that has more to show. */
    private static final class Shelf extends View {
        private boolean l, r;
        Shelf(Context c) { super(c); }
        void set(boolean l, boolean r) { if (l != this.l || r != this.r) { this.l = l; this.r = r; invalidate(); } }
        @Override protected void onDraw(Canvas c) { Glass.fill(c, Ui.px(l ? -60 : 76), 0, Ui.px(r ? 1980 : 1844), getHeight(), Ui.px(44), 0x2bffffff, 0x10ffffff, 0x17ffffff, 190); }
    }
    private static final class Art extends View {
        private Bitmap b;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        Art(Context c) { super(c); setAlpha(0); }
        void show(Bitmap x) {
            if (x == null) { animate().alpha(0).setDuration(Ui.ms(150)); return; }
            if (x != b) { b = x; setAlpha(0); invalidate(); }
            animate().alpha(1).setDuration(Ui.ms(220));
        }
        @Override protected void onDraw(Canvas c) { if (b != null) c.drawBitmap(b, -Ui.px(Glass.PAD), -Ui.px(Glass.PAD), p); }
        @Override public boolean hasOverlappingRendering() { return false; }
    }
    private final class Bar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c) { super(c); }
        private float text(Canvas c, String s, float size, Typeface f, int color, float x, float y, Paint.Align a) {
            p.setShader(null); p.setTypeface(f); p.setTextSize(size * Ui.scale); p.setColor(color); p.setTextAlign(a);
            c.drawText(s, x, Ui.px(y), p);
            return p.measureText(s);
        }
        private void white(Canvas c, float l, float r, float t, float b) {
            p.setShader(new LinearGradient(0, Ui.px(t), 0, Ui.px(b), 0xffffffff, 0xffdfe9e8, Shader.TileMode.CLAMP));
            c.drawRoundRect(l, Ui.px(t), r, Ui.px(b), Ui.px(40), Ui.px(40), p);
        }
        @Override protected void onDraw(Canvas c) {
            float x = Ui.px(116);
            x += text(c, "garage", 32, Ui.BOLD, Ui.CHALK, x, 79, Paint.Align.LEFT);
            text(c, "home", 32, Ui.LIGHT, Ui.CHALK, x, 79, Paint.Align.LEFT);
            Glass.fill(c, Ui.px(759), Ui.px(31), Ui.px(1161), Ui.px(105), Ui.px(37), 0x2bffffff, 0x0fffffff, 0x17ffffff, 190);
            for (int i = 0; i < 3; i++) {
                float l = Ui.px(766 + i * 130), r = Ui.px(766 + i * 130 + 128);
                boolean focus = inBar && barSel == i, on = page == i;
                if (focus) white(c, l, r, 38, 98);
                else if (on) Glass.fill(c, l, Ui.px(38), r, Ui.px(98), Ui.px(30), 0x57ffffff, 0x38ffffff, 0x24ffffff, 190);
                text(c, TABS[i], 28, Ui.REGULAR, focus ? Ui.NIGHT : on ? Ui.CHALK : Ui.SOFT, (l + r) / 2, 78, Paint.Align.CENTER);
            }
            boolean focus = inBar && barSel == 3;
            String now = clock();
            p.setTypeface(Ui.REGULAR); p.setTextSize(Ui.px(30));
            float w = p.measureText(now), tw = temp.isEmpty() ? 0 : p.measureText(temp) + Ui.px(22), r = Ui.px(1804), l = r - w - tw - Ui.px(64);
            if (focus) white(c, l, r, 31, 105);
            else Glass.fill(c, l, Ui.px(31), r, Ui.px(105), Ui.px(37), 0x2bffffff, 0x0fffffff, 0x17ffffff, 190);
            text(c, now, 30, Ui.REGULAR, focus ? Ui.NIGHT : Ui.CHALK, r - Ui.px(32), 79, Paint.Align.RIGHT);
            text(c, temp, 30, Ui.REGULAR, focus ? 0xff35555a : Ui.SOFT, l + Ui.px(32), 79, Paint.Align.LEFT);
        }
    }
}
