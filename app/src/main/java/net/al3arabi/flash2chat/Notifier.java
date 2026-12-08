package net.al3arabi.flash2chat;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class Notifier {
    static final String CH_ALERT = "alerts", CH_BG = "bg";
    static int n = 100;

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel a = new NotificationChannel(CH_ALERT, "تنبيهات الدردشة", NotificationManager.IMPORTANCE_HIGH);
        a.enableVibration(true); a.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(a);
        NotificationChannel b = new NotificationChannel(CH_BG, "التشغيل في الخلفية", NotificationManager.IMPORTANCE_LOW);
        m.createNotificationChannel(b);
    }

    static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static Notification.Builder builder(Context c, String ch) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
    }

    static void show(Context c, String title, String body, boolean silent) {
        try {
            channels(c);
            Notification.Builder b = builder(c, CH_ALERT).setSmallIcon(R.drawable.ic_stat).setContentTitle(title)
                .setContentText(body).setAutoCancel(true).setContentIntent(open(c))
                .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PUBLIC);
            if (Build.VERSION.SDK_INT < 26) {
                b.setPriority(Notification.PRIORITY_HIGH);
                if (!silent) b.setDefaults(Notification.DEFAULT_ALL);
            }
            c.getSystemService(NotificationManager.class).notify(n++ % 50 + 100, b.build());
        } catch (Exception e) { }
    }

    static void clear(Context c) {
        try { NotificationManager m = c.getSystemService(NotificationManager.class); for (int i = 100; i < 150; i++) m.cancel(i); } catch (Exception e) { }
    }
}
