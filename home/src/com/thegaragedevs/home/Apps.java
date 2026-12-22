package com.thegaragedevs.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.regex.Pattern;

/** The installed apps: which to show, in what order, their artwork, and opening them. */
final class Apps {
    static final class App { String id, name; long updated; boolean banner; Bitmap art; ActivityInfo info; }
    private static final class Brand { Pattern match; int rgb; String line; }

    static final String TIMERS = "com.sony.dtv.timers", LIVE_TV = "com.sony.dtv.tvx", STORE = "com.android.vending";
    // Shown elsewhere on the home screen, or not useful as an app tile.
    private static final Pattern HIDDEN = Pattern.compile("flar2\\.homebutton|com\\.sony\\.dtv\\.(timers|tvx|tvxlauncher\\..*)|com\\.android\\.vending");
    // First in the row until you arrange the apps yourself; the rest follow A to Z.
    private static final String[] ORDER = {"digitalb", "netflix", "siptv", "disney", "youtube.tv", "amazonvideo", "emby", "tibo", "tubi"};

    private final Context c;
    private final PackageManager pm;
    private final SharedPreferences prefs;
    private final List<Brand> brands = new ArrayList<>();
    private Map<String, App> known = new HashMap<>();

    Apps(Context c, SharedPreferences prefs) {
        this.c = c;
        this.prefs = prefs;
        pm = c.getPackageManager();
        try (InputStream in = c.getAssets().open("brands.json"); Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            JSONArray all = new JSONArray(s.next());
            for (int i = 0; i < all.length(); i++) {
                JSONArray b = all.getJSONArray(i);
                String[] rgb = b.getString(1).split(",");
                Brand x = new Brand();
                x.match = Pattern.compile(b.getString(0), Pattern.CASE_INSENSITIVE);
                x.rgb = Color.rgb(Integer.parseInt(rgb[0].trim()), Integer.parseInt(rgb[1].trim()), Integer.parseInt(rgb[2].trim()));
                x.line = b.getString(2);
                brands.add(x);
            }
        } catch (Exception e) { Log.w("GarageHome", "brands", e); }
    }

    /** Slow the first time (draws every banner): call it off the main thread. */
    synchronized List<App> load() {
        Map<String, App> found = new LinkedHashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                ActivityInfo a = r.activityInfo;
                boolean system = (a.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                // Apps without a TV entry are listed only if you installed them.
                if (cat.equals(Intent.CATEGORY_LAUNCHER) && system) continue;
                if (a.packageName.equals(c.getPackageName()) || found.containsKey(a.packageName) || HIDDEN.matcher(a.packageName).matches()) continue;
                try {
                    long updated = pm.getPackageInfo(a.packageName, 0).lastUpdateTime;
                    App x = known.get(a.packageName);
                    if (x == null || x.updated != updated) x = read(a, updated);
                    found.put(x.id, x);
                } catch (PackageManager.NameNotFoundException e) { /* removed just now */ }
            }
        }
        known = found;
        return sort(new ArrayList<>(found.values()));
    }
    private App read(ActivityInfo a, long updated) {
        App x = new App();
        x.id = a.packageName;
        x.name = a.loadLabel(pm).toString().trim().replaceAll(" - .*$", "");
        x.updated = updated;
        x.info = a;
        x.banner = a.getBannerResource() != 0 || a.applicationInfo.banner != 0;
        x.art = x.banner ? Glass.picture(draw(a.loadBanner(pm), 320, 180), Strip.W, Strip.H, 22) : named(x.name, draw(a.loadIcon(pm), 84, 84));
        return x;
    }
    /** Apps without a TV banner: icon and name on glass. */
    private static Bitmap named(String name, Bitmap icon) {
        return Glass.tile(Strip.W, Strip.H, 22, true, (c, r) -> {
            c.drawBitmap(icon, r.centerX() - icon.getWidth() / 2f, r.top + Ui.px(24), null);
            TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
            p.setTypeface(Ui.MEDIUM); p.setTextSize(Ui.px(26)); p.setColor(Ui.CHALK); p.setTextAlign(TextPaint.Align.CENTER);
            CharSequence s = TextUtils.ellipsize(name, p, r.width() - Ui.px(40), TextUtils.TruncateAt.END);
            c.drawText(s, 0, s.length(), r.centerX(), r.bottom - Ui.px(26), p);
        });
    }
    private static Bitmap draw(Drawable d, int w, int h) {
        Bitmap b = Bitmap.createBitmap(Ui.px(w), Ui.px(h), Bitmap.Config.ARGB_8888);
        if (d != null) { d.setBounds(0, 0, b.getWidth(), b.getHeight()); d.draw(new Canvas(b)); }
        return b;
    }

    List<App> sort(List<App> list) {
        List<String> mine = order();
        list.sort((a, b) -> {
            int ia = mine.indexOf(a.id), ib = mine.indexOf(b.id);
            if (ia >= 0 || ib >= 0) return Integer.compare(ia < 0 ? 9999 : ia, ib < 0 ? 9999 : ib);
            int d = Integer.compare(rank(a), rank(b));
            return d != 0 ? d : a.name.compareToIgnoreCase(b.name);
        });
        return list;
    }
    private static int rank(App a) {
        for (int i = 0; i < ORDER.length; i++) if (a.id.contains(ORDER[i]) && !a.id.endsWith("tvmusic")) return i;
        return ORDER.length;
    }
    List<String> order() {
        String s = prefs.getString("order", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split(" ")));
    }
    void saveOrder(List<App> list) {
        StringBuilder s = new StringBuilder();
        if (list != null) for (App a : list) s.append(s.length() == 0 ? "" : " ").append(a.id);
        prefs.edit().putString("order", s.toString()).apply();
    }

    private Brand brand(String id, String name) {
        for (Brand b : brands) if (b.match.matcher(id + " " + name).find()) return b;
        return null;
    }
    int color(String id, String name) { Brand b = brand(id, name); return b == null ? MainActivity.TEAL : b.rgb; }
    String line(App a) { Brand b = brand(a.id, a.name); return b == null ? "Open " + a.name : b.line; }

    boolean locked(String id) { return prefs.getStringSet("locked", new HashSet<>()).contains(id); }
    void setLocked(String id, boolean on) {
        Set<String> s = new HashSet<>(prefs.getStringSet("locked", new HashSet<>()));
        if (on) s.add(id); else s.remove(id);
        prefs.edit().putStringSet("locked", s).apply();
    }

    boolean open(String pkg) {
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return start(i != null ? i : pm.getLaunchIntentForPackage(pkg));
    }
    boolean action(String action) { return start(new Intent(action)); }
    boolean info(String pkg) { return start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }
    boolean link(String url) { return url.startsWith("https://") && start(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    boolean start(Intent i) {
        if (i == null) return false;
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (RuntimeException e) { Log.w("GarageHome", "didn't open: " + e); return false; }
    }
}
