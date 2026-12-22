package com.thegaragedevs.home;

import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;

/** Anything you can select: an app, something to keep watching, an input, a channel, a news card. */
final class Item {
    String title, line, label, number, picture, logo;   // label: text on the tile; picture: where the large artwork comes from
    int color = MainActivity.TEAL;
    Bitmap art;          // baked tile; without one the item sits on clear glass
    Drawable icon;
    float progress = -1;
    Apps.App app;
    Runnable open;
    CharSequence fitted;   // label cut to the tile's width, worked out once
}
