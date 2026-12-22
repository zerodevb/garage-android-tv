package com.thegaragedevs.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** If Garage Home crashes three times within two minutes, it opens as this plain list, which depends on nothing else in the app. */
final class Safe {
    private static final String GOOGLE = "com.google.android.tvlauncher";

    static void watch(Context c) {
        SharedPreferences p = c.getSharedPreferences("safe", Context.MODE_PRIVATE);
        Thread.UncaughtExceptionHandler then = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                long now = System.currentTimeMillis();
                StringBuilder s = new StringBuilder();
                for (String x : p.getString("crashes", "").split(" ")) if (!x.isEmpty() && Math.abs(now - Long.parseLong(x)) < 120000) s.append(x).append(' ');
                p.edit().putString("crashes", s.append(now).toString()).commit();
            } catch (Throwable ignored) { }
            if (then != null) then.uncaughtException(t, e);
        });
    }
    static boolean needed(Context c) { return c.getSharedPreferences("safe", Context.MODE_PRIVATE).getString("crashes", "").trim().split(" ").length >= 3; }

    static void show(Activity a) {
        PackageManager pm = a.getPackageManager();
        List<String> names = new ArrayList<>();
        List<Runnable> run = new ArrayList<>();
        names.add("Try Garage Home again");
        run.add(() -> { a.getSharedPreferences("safe", Context.MODE_PRIVATE).edit().clear().commit(); a.recreate(); });
        names.add("Settings");
        run.add(() -> open(a, new Intent(Settings.ACTION_SETTINGS)));
        names.add("Bring back Google's home screen (choose Enable)");
        run.add(() -> open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + GOOGLE))));
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(a.getPackageName())) continue;
            names.add(String.valueOf(r.loadLabel(pm)));
            run.add(() -> open(a, pm.getLeanbackLaunchIntentForPackage(pkg)));
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(116, 60, 116, 0);
        TextView t = new TextView(a);
        t.setText("Garage Home had a problem, so this is the simple version.");
        t.setTextSize(20);
        t.setPadding(0, 0, 0, 24);
        box.addView(t);
        ListView l = new ListView(a);
        l.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, names));
        l.setOnItemClickListener((p, v, i, id) -> run.get(i).run());
        box.addView(l);
        a.setContentView(box);
        l.requestFocus();
    }
    private static void open(Activity a, Intent i) { try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException ignored) { } }
    private Safe() {}
}
