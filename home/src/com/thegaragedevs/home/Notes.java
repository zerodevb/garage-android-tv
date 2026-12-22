package com.thegaragedevs.home;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Counts notifications for the side panel. It never reads what they say. */
public final class Notes extends NotificationListenerService {
    static volatile int count = -1;   // -1: not allowed to look
    @Override public void onListenerConnected() { recount(); }
    @Override public void onListenerDisconnected() { count = -1; }
    @Override public void onNotificationPosted(StatusBarNotification n) { recount(); }
    @Override public void onNotificationRemoved(StatusBarNotification n) { recount(); }
    private void recount() {
        try {
            int k = 0;
            for (StatusBarNotification n : getActiveNotifications()) if (n.isClearable() && (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0) k++;
            count = k;
        } catch (RuntimeException e) { count = -1; }
    }
}
