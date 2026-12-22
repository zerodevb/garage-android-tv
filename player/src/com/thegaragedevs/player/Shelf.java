package com.thegaragedevs.player;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Puts the favourite channels on the TV's home screen, as a standard Android TV row that Garage Home shows.
 * Only the name, logo address and an id leave the app: never a stream address, which can hold a login.
 */
final class Shelf {
    static final String EXTRA = "channel";

    static synchronized void publish(Context c, String json) {
        SharedPreferences prefs = c.getSharedPreferences("shelf", Context.MODE_PRIVATE);
        if (json.equals(prefs.getString("shown", ""))) return;
        try {
            JSONArray list = new JSONArray(json);
            long row = row(c);
            c.getContentResolver().delete(TvContract.buildPreviewProgramsUriForChannel(row), null, null);
            for (int i = 0; i < Math.min(20, list.length()); i++) {
                JSONObject o = list.getJSONObject(i);
                ContentValues v = new ContentValues();
                v.put(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, row);
                v.put(TvContract.PreviewPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.TYPE_CHANNEL);
                v.put(TvContract.PreviewPrograms.COLUMN_TITLE, o.getString("name"));
                v.put(TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION, o.optString("group"));
                if (o.optString("logo").startsWith("http")) v.put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, o.getString("logo"));
                v.put(TvContract.PreviewPrograms.COLUMN_INTENT_URI, new Intent(Intent.ACTION_VIEW).setClass(c, MainActivity.class).putExtra(EXTRA, o.getString("id")).toUri(Intent.URI_INTENT_SCHEME));
                v.put(TvContract.PreviewPrograms.COLUMN_WEIGHT, 100 - i);
                c.getContentResolver().insert(TvContract.PreviewPrograms.CONTENT_URI, v);
            }
            prefs.edit().putString("shown", json).apply();
        } catch (Exception e) { Log.w("GaragePlayer", "home row", e); }
    }
    private static long row(Context c) {
        try (Cursor q = c.getContentResolver().query(TvContract.Channels.CONTENT_URI, new String[]{"_id"}, null, null, null)) {
            if (q != null && q.moveToFirst()) return q.getLong(0);   // an app only sees its own
        }
        ContentValues v = new ContentValues();
        v.put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_PREVIEW);
        v.put(TvContract.Channels.COLUMN_DISPLAY_NAME, "Garage Player");
        v.put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, new Intent(Intent.ACTION_MAIN).setClass(c, MainActivity.class).toUri(Intent.URI_INTENT_SCHEME));
        Uri u = c.getContentResolver().insert(TvContract.Channels.CONTENT_URI, v);
        return ContentUris.parseId(u);
    }
    private Shelf() {}
}
