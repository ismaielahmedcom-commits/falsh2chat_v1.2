package net.al3arabi.flash2chat;

import android.content.Context;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

/** يستقبل إشعارات Firebase حتى لو كان التطبيق مغلقاً */
public class FcmService extends FirebaseMessagingService {
    @Override public void onNewToken(String token) {
        getSharedPreferences("f2c", Context.MODE_PRIVATE).edit().putString("token", token).apply();
    }

    @Override public void onMessageReceived(RemoteMessage msg) {
        Map<String, String> d = msg.getData();
        String title = d.get("title"), body = d.get("body");
        if (title == null) return;
        if (!MainActivity.foreground) Notifier.show(this, title, body == null ? "" : body, false);
    }
}
