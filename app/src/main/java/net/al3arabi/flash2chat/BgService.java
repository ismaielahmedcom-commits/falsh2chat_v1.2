package net.al3arabi.flash2chat;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** خدمة أمامية: تُبقي التطبيق والمايك والاستطلاع يعملون والشاشة مقفلة */
public class BgService extends Service {
    private PowerManager.WakeLock wl;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        if (in != null && "STOP".equals(in.getAction())) {
            stopForeground(true); stopSelf();
            android.os.Process.killProcess(android.os.Process.myPid());
            return START_NOT_STICKY;
        }
        Notifier.channels(this);
        Intent stop = new Intent(this, BgService.class).setAction("STOP");
        PendingIntent sp = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Notifier.builder(this, Notifier.CH_BG).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Flash2Chat").setContentText("متصل بالدردشة — المايك والتنبيهات تعمل")
            .setOngoing(true).setContentIntent(Notifier.open(this))
            .addAction(new Notification.Action.Builder(null, "خروج", sp).build());
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
                startForeground(1, b.build(), t);
            } else startForeground(1, b.build());
        } catch (Exception e) {
            try { startForeground(1, b.build()); } catch (Exception e2) { }
        }
        if (wl == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flash2chat:bg");
            wl.acquire();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() { if (wl != null && wl.isHeld()) wl.release(); super.onDestroy(); }
}
