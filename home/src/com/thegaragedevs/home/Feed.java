package com.thegaragedevs.home;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** Free, key-less web services (the same ones as on the Samsung TV). Every call blocks: use a background thread. */
final class Feed {
    static final class Place { String city; double lat, lon; }
    static final class Story { String title, source, link, image; }

    static byte[] get(String url, int max) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(15000);
        try (InputStream in = h.getInputStream()) {   // throws for 4xx and 5xx
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); if (out.size() > max) throw new IOException("too large"); }
            return out.toByteArray();
        } finally { h.disconnect(); }
    }
    static String text(String url) throws IOException { return new String(get(url, 8 << 20), "UTF-8"); }

    static Bitmap image(String url, int w, int h) throws IOException {
        return decode(get(url, 12 << 20), w, h);
    }
    static Bitmap decode(byte[] b, int w, int h) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
    }

    /** By connection, kept for a day. That service limits requests, so the TV's time zone is the fallback. */
    static Place place(SharedPreferences prefs) throws Exception {
        Place p = new Place();
        String saved = prefs.getString("place", null);
        if (saved != null && System.currentTimeMillis() - prefs.getLong("placeAt", 0) < 86400000L) {
            JSONObject o = new JSONObject(saved);
            p.city = o.getString("city"); p.lat = o.getDouble("latitude"); p.lon = o.getDouble("longitude");
            return p;
        }
        try {
            JSONObject o = new JSONObject(text("https://ipwho.is/?fields=success,city,latitude,longitude"));
            if (!o.getBoolean("success")) throw new IOException("no location");
            p.city = o.getString("city").replaceFirst("^Bashkia\\s+", ""); p.lat = o.getDouble("latitude"); p.lon = o.getDouble("longitude");
            prefs.edit().putString("place", o.put("city", p.city).toString()).putLong("placeAt", System.currentTimeMillis()).apply();
            return p;
        } catch (Exception e) {
            String zone = TimeZone.getDefault().getID(), city = zone.substring(zone.lastIndexOf('/') + 1).replace('_', ' ');
            JSONArray r = new JSONObject(text("https://geocoding-api.open-meteo.com/v1/search?count=10&name=" + URLEncoder.encode(city, "UTF-8"))).getJSONArray("results");
            for (int i = 0; i < r.length(); i++) {
                JSONObject o = r.getJSONObject(i);
                // The same name exists in other countries, and airports are listed too: want a populated place here.
                if (!zone.equals(o.optString("timezone")) || !o.optString("feature_code").startsWith("PPL")) continue;
                p.city = o.getString("name"); p.lat = o.getDouble("latitude"); p.lon = o.getDouble("longitude");
                return p;
            }
            throw e;
        }
    }
    static JSONObject weather(Place p) throws Exception {
        return new JSONObject(text("https://api.open-meteo.com/v1/forecast?latitude=" + p.lat + "&longitude=" + p.lon
                + "&current=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=5&timezone=auto"));
    }
    static String weatherIcon(int code, boolean day) {
        if (code <= 1) return day ? "wx_sun" : "wx_moon";
        if (code == 2) return day ? "wx_partly" : "wx_cloud";
        if (code == 3) return "wx_cloud";
        if (code == 45 || code == 48) return "wx_fog";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "wx_snow";
        return code >= 95 ? "wx_storm" : "wx_rain";
    }

    static List<Story> news() throws Exception {
        JSONArray a = new JSONObject(text("https://ok.surf/api/v1/cors/news-feed")).getJSONArray("World");
        List<Story> out = new ArrayList<>();
        for (int i = 0; i < a.length() && out.size() < 12; i++) {
            JSONObject o = a.getJSONObject(i);
            Story s = new Story();
            s.title = o.optString("title"); s.source = o.optString("source"); s.link = o.optString("link"); s.image = o.optString("og");
            if (!s.title.isEmpty()) out.add(s);
        }
        return out;
    }
    static JSONObject holiday() throws Exception { return new JSONArray(text("https://date.nager.at/api/v3/NextPublicHolidays/AL")).getJSONObject(0); }
    static JSONObject rates() throws Exception { return new JSONObject(text("https://open.er-api.com/v6/latest/EUR")); }
    static JSONArray photos() throws Exception { return new JSONArray(text("https://peapix.com/bing/feed?country=us")); }
    private Feed() {}
}
