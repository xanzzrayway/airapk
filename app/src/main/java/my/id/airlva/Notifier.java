package my.id.airlva;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

/** Notifikasi selesai dan penanda "sedang bekerja". */
final class Notifier {
    static final String DONE = "selesai", WORK = "kerja", GLOBAL = "global", WATCH = "pantau";

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(DONE, "Jawaban AI selesai", NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(GLOBAL, "Pesan Chat Global", NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(WATCH, "Pemantau Chat Global", NotificationManager.IMPORTANCE_MIN));
        nm.createNotificationChannel(new NotificationChannel(WORK, "AI sedang bekerja", NotificationManager.IMPORTANCE_LOW));
    }

    private static Bitmap logo(Context c) {
        Drawable d = ContextCompat.getDrawable(c, R.mipmap.ic_launcher);
        if (d == null) return null;
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, 192, 192);
        d.draw(cv);
        return b;
    }

    static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Notification working(Context c) {
        return new NotificationCompat.Builder(c, WORK)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("AirLva sedang bekerja")
                .setContentText("AI sedang mengerjakan tugasmu...")
                .setOngoing(true)
                .setContentIntent(open(c))
                .build();
    }

    static Notification watching(Context c) {
        return new NotificationCompat.Builder(c, WATCH)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("AirLva aktif")
                .setContentText("Memantau pesan Chat Global")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setContentIntent(open(c))
                .build();
    }

    static void chatGlobal(Context c, String title, java.util.List<String> lines) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Intent i = new Intent(c, GlobalActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, GLOBAL)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFF1565D8)
                .setLargeIcon(logo(c))
                .setAutoCancel(true)
                .setContentIntent(pi);
        if (lines.size() == 1) {
            b.setContentTitle("Chat Global").setContentText(lines.get(0))
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(lines.get(0)));
        } else {
            NotificationCompat.InboxStyle st = new NotificationCompat.InboxStyle();
            for (int k = 0; k < Math.min(6, lines.size()); k++) st.addLine(lines.get(k));
            b.setContentTitle("Chat Global").setContentText(lines.size() + " pesan baru").setStyle(st);
        }
        c.getSystemService(NotificationManager.class).notify(77, b.build());
    }

    static void done(Context c, String title, String text, String big) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Notification n = new NotificationCompat.Builder(c, DONE)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFF1565D8)
                .setLargeIcon(logo(c))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big))
                .setAutoCancel(true)
                .setContentIntent(open(c))
                .build();
        c.getSystemService(NotificationManager.class).notify((int) (System.currentTimeMillis() % 100000), n);
    }
}
