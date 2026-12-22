package com.thegaragedevs.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** What Android TV knows: things to keep watching, broadcast channels and inputs. Off the main thread, please. */
final class Programs {
    static final String PERMISSION = "android.permission.READ_TV_LISTINGS", TV = "com.sony.dtv.tvx";
    // Fills the row with web videos nobody chose to keep.
    private static final Set<String> SKIP = new HashSet<>(Collections.singletonList("com.tcl.browser"));

    static boolean allowed(Context c) { return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED; }

    static List<Item> watching(Context c, Apps apps) {
        List<Item> out = new ArrayList<>();
        if (!allowed(c)) return out;
        List<Object[]> found = new ArrayList<>();
        long oldest = System.currentTimeMillis() - 365L * 86400000;
        try (Cursor q = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String pkg = str(q, "package_name"), title = str(q, "title"), link = str(q, "intent_uri");
                long at = num(q, "last_engagement_time_utc_millis"), pos = num(q, "last_playback_position_millis"), dur = num(q, "duration_millis");
                if (pkg == null || title == null || link == null || SKIP.contains(pkg) || apps.locked(pkg) || at > 0 && at < oldest) continue;
                Intent go = safe(c, link, pkg);
                if (go == null) continue;
                Item x = new Item();
                String app = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(), ep = str(q, "episode_title");
                x.title = title; x.label = title;
                x.line = pos > 0 && dur > pos ? left(dur - pos) + " left in " + app : (ep != null && !ep.isEmpty() ? ep + ", in " : "In ") + app;
                if (pos > 0 && dur > 0) x.progress = Math.min(1, pos / (float) dur);
                x.picture = str(q, "poster_art_uri");
                if (x.picture == null) x.picture = str(q, "thumbnail_uri");
                x.color = apps.color(pkg, app);
                x.open = () -> apps.start(go);
                found.add(new Object[]{at, x});
            }
        } catch (Exception e) { Log.w("GarageHome", "watch next", e); }
        found.sort((a, b) -> Long.compare((long) b[0], (long) a[0]));
        Set<String> seen = new HashSet<>();
        for (Object[] f : found) { Item x = (Item) f[1]; if (seen.add(x.title + x.line) && out.size() < 15) out.add(x); }
        return out;
    }
    /** The favourite channels Garage Player puts on the home screen. */
    static List<Item> favourites(Context c, Apps apps) {
        String pkg = "com.thegaragedevs.player";
        List<Item> out = new ArrayList<>();
        if (!allowed(c) || apps.locked(pkg)) return out;
        try (Cursor q = c.getContentResolver().query(TvContract.PreviewPrograms.CONTENT_URI, null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                if (!pkg.equals(str(q, "package_name")) || str(q, "title") == null) continue;
                Intent go = safe(c, String.valueOf(str(q, "intent_uri")), pkg);
                if (go == null) continue;
                Item x = new Item();
                x.title = x.label = str(q, "title");
                x.line = "Live in Garage Player";
                x.logo = str(q, "poster_art_uri");
                x.open = () -> apps.start(go);
                out.add(x);
            }
        } catch (Exception e) { Log.w("GarageHome", "favourites", e); }
        return out;
    }
    /** Another app wrote this link: it may open that app and nothing else. */
    private static Intent safe(Context c, String link, String pkg) {
        try {
            Intent i = Intent.parseUri(link, Intent.URI_INTENT_SCHEME);
            i.setSelector(null);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.getComponent() != null && !pkg.equals(i.getComponent().getPackageName())) return null;
            i.setPackage(pkg);
            ResolveInfo r = c.getPackageManager().resolveActivity(i, 0);
            return r != null && r.activityInfo.exported ? i : null;
        } catch (Exception e) { return null; }
    }
    private static String left(long ms) { long m = Math.max(1, ms / 60000); return m < 60 ? m + (m == 1 ? " minute" : " minutes") : m / 60 + " h " + m % 60 + " min"; }

    static List<Item> channels(Context c, Apps apps) {
        List<Item> out = new ArrayList<>();
        if (!allowed(c)) return out;
        String[] want = {"_id", "display_number", "display_name", "type", "service_type", "input_id"};
        try (Cursor q = c.getContentResolver().query(TvContract.Channels.CONTENT_URI, want, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String type = q.getString(3), name = q.getString(2);
                if (type == null || !type.contains("DVB") && !type.contains("PAL") || name == null || name.trim().isEmpty()) continue;
                Item x = new Item();
                x.number = q.getString(1); x.title = x.label = name.trim();
                x.line = "Channel " + x.number;
                Uri u = TvContract.buildChannelUri(q.getLong(0));
                x.open = () -> apps.start(new Intent(Intent.ACTION_VIEW, u).setPackage(TV));
                out.add(x);
            }
        } catch (Exception e) { Log.w("GarageHome", "channels", e); }
        out.sort(Comparator.comparingDouble(x -> { try { return Double.parseDouble(x.number.replace('-', '.')); } catch (Exception e) { return 1e9; } }));
        return out;
    }

    static List<Item> inputs(Context c, Apps apps) {
        List<Item> named = new ArrayList<>(), ports = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        try {
            TvInputManager m = c.getSystemService(TvInputManager.class);
            List<TvInputInfo> all = new ArrayList<>(m.getTvInputList());
            for (TvInputInfo i : all) if (i.getParentId() != null) taken.add(i.getParentId());
            Map<String, String> names = new HashMap<>();
            for (TvInputInfo i : all) names.put(i.getId(), String.valueOf(i.loadLabel(c)));
            for (TvInputInfo i : all) {
                if (!i.isPassthroughInput() || i.isHidden(c) || taken.contains(i.getId())) continue;
                boolean hdmi = i.getType() == TvInputInfo.TYPE_HDMI, device = i.getParentId() != null;
                Item x = new Item();
                CharSequence own = i.loadCustomLabel(c);
                x.title = x.label = own != null && own.length() > 0 ? own.toString() : names.get(i.getId());
                x.line = device ? names.get(i.getParentId()) : hdmi ? "HDMI input" : "Input";
                x.icon = Ui.drawable(c, x.title.toLowerCase(Locale.ROOT).matches(".*(playstation|xbox|switch|ps[345]).*") ? "game" : "hdmi");
                Uri u = TvContract.buildChannelUriForPassthroughInput(i.getId());
                x.open = () -> apps.start(new Intent(Intent.ACTION_VIEW, u).setPackage(TV));
                (device ? named : ports).add(x);
            }
        } catch (RuntimeException e) { Log.w("GarageHome", "inputs", e); }
        ports.sort(Comparator.comparing((Item x) -> !x.title.startsWith("HDMI")).thenComparing(x -> x.title));
        named.addAll(ports);
        return named;
    }

    static Bitmap picture(Context c, String uri, int w, int h) throws IOException {
        if (uri.startsWith("http")) return Feed.image(uri, w, h);
        try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri))) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 12 << 20) throw new IOException("too large"); }
            return Feed.decode(o.toByteArray(), w, h);
        } catch (SecurityException e) { throw new IOException(e); }
    }
    private static String str(Cursor q, String col) { int i = q.getColumnIndex(col); return i < 0 ? null : q.getString(i); }
    private static long num(Cursor q, String col) { int i = q.getColumnIndex(col); return i < 0 ? 0 : q.getLong(i); }
    private Programs() {}
}
