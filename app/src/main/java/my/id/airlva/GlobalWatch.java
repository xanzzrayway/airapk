package my.id.airlva;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Memantau Chat Global di latar dan memunculkan notifikasi untuk pesan orang lain. */
public class GlobalWatch extends Service {
    private volatile boolean run;
    private Thread th;

    static boolean enabled(Context c) {
        return c.getSharedPreferences("set", MODE_PRIVATE).getBoolean("notif_global", true);
    }

    static void set(Context c, boolean on) {
        c.getSharedPreferences("set", MODE_PRIVATE).edit().putBoolean("notif_global", on).apply();
        if (on) start(c);
        else stop(c);
    }

    static void start(Context c) {
        if (!enabled(c) || Api.uid == null || Api.uid.isEmpty()) return;
        try {
            ContextCompat.startForegroundService(c, new Intent(c, GlobalWatch.class));
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, GlobalWatch.class));
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        Notifier.channels(this);
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(3, Notifier.watching(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(3, Notifier.watching(this));
        if (th == null) {
            run = true;
            th = new Thread(this::loop);
            th.start();
        }
        return START_STICKY;
    }

    private void loop() {
        long last = 0;
        boolean ready = false;
        while (run) {
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                break;
            }
            if (Api.uid == null || Api.uid.isEmpty()) {
                stopSelf();
                break;
            }
            try {
                if (!ready) {
                    JSONArray a = Api.list("global_messages?select=id&order=id.desc&limit=1");
                    last = a.length() > 0 ? a.getJSONObject(0).optLong("id") : 0;
                    ready = true;
                    continue;
                }
                JSONArray a = Api.list("global_messages?select=id,user_id,name,kind,content&id=gt." + last + "&order=id.asc&limit=20");
                List<String> lines = new ArrayList<>();
                String first = "Chat Global";
                for (int k = 0; k < a.length(); k++) {
                    JSONObject m = a.getJSONObject(k);
                    last = Math.max(last, m.optLong("id"));
                    if (Api.uid.equals(m.optString("user_id"))) continue;
                    String who = m.optString("name", "Pengguna");
                    String kind = m.optString("kind");
                    String what = "image".equals(kind) ? "mengirim foto"
                            : "voice".equals(kind) ? "mengirim pesan suara"
                            : "project".equals(kind) ? "membagikan project"
                            : "code".equals(kind) ? "membagikan kode"
                            : m.optString("content");
                    if (lines.isEmpty()) first = who;
                    lines.add(who + ": " + what);
                }
                if (!lines.isEmpty() && App.started == 0) Notifier.chatGlobal(this, first, lines);
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        run = false;
        if (th != null) th.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
