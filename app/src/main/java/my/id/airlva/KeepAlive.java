package my.id.airlva;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.content.ContextCompat;

/** Menjaga proses tetap hidup selama AI bekerja, supaya jawaban selesai walau aplikasi ditutup ke latar. */
public class KeepAlive extends Service {
    static void start(Context c) {
        try {
            ContextCompat.startForegroundService(c, new Intent(c, KeepAlive.class));
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, KeepAlive.class));
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        Notifier.channels(this);
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(2, Notifier.working(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(2, Notifier.working(this));
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
