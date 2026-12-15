package my.id.airlva;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.ProgressBar;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.PackageInfoCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.io.File;
import java.net.HttpURLConnection;
import java.net.URL;

/** Cek build terbaru lewat airlva.my.id/api/apk, unduh APK di dalam aplikasi, lalu langsung buka pemasangan. */
final class Updater {
    private static final String APK = Api.SITE + "/api/apk";
    private static long lastCheck;
    private static int shown = -1;
    private static File pending; // sudah diunduh, menunggu izin "pasang aplikasi"

    static void check(final Activity a) {
        if (pending != null && canInstall(a)) {
            File f = pending;
            pending = null;
            install(a, f);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (lastCheck != 0 && now - lastCheck < 5 * 60 * 1000L) return;
        lastCheck = now;
        Bg.EX.execute(() -> {
            try {
                PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
                final int mine = (int) PackageInfoCompat.getLongVersionCode(pi) - 2; // versionCode = 2 + nomor build
                HttpURLConnection c = (HttpURLConnection) new URL(APK + "?v=1").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                if (c.getResponseCode() != 200) return;
                final int latest = new JSONObject(Api.read(c.getInputStream())).optInt("build", 0);
                c.disconnect();
                if (latest <= mine || latest == shown) return;
                Bg.UI.post(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    shown = latest;
                    new MaterialAlertDialogBuilder(a)
                            .setTitle("Update tersedia")
                            .setMessage("Versi baru AirLva (build " + latest + ") sudah selesai dibuat. Perbarui sekarang?")
                            .setPositiveButton("Update", (d, w) -> download(a))
                            .setNegativeButton("Nanti", null)
                            .show();
                });
            } catch (Exception ignored) { }
        });
    }

    private static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }

    private static void download(final Activity a) {
        final File f = new File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AirLva.apk");
        f.delete();
        final DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
        final long id;
        try {
            id = dm.enqueue(new DownloadManager.Request(Uri.parse(APK))
                    .setTitle("AirLva (versi terbaru)")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS, "AirLva.apk"));
        } catch (Exception e) {
            Ui.toast(a, "Gagal mengunduh");
            return;
        }
        final ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        final int pad = (int) (24 * a.getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad / 2, pad, 0);
        final AlertDialog d = new MaterialAlertDialogBuilder(a)
                .setTitle("Mengunduh update...")
                .setView(bar)
                .setCancelable(false)
                .show();
        Bg.EX.execute(() -> {
            boolean ok = false;
            while (true) {
                try { Thread.sleep(400); } catch (InterruptedException e) { break; }
                try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
                    if (c == null || !c.moveToFirst()) break;
                    int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    final long got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    final long all = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    if (all > 0) Bg.UI.post(() -> {
                        bar.setIndeterminate(false);
                        bar.setProgress((int) (got * 100 / all));
                    });
                    if (st == DownloadManager.STATUS_SUCCESSFUL) { ok = true; break; }
                    if (st == DownloadManager.STATUS_FAILED) break;
                }
            }
            final boolean done = ok;
            Bg.UI.post(() -> {
                d.dismiss();
                if (done) install(a, f);
                else Ui.toast(a, "Gagal mengunduh update");
            });
        });
    }

    private static void install(Activity a, File f) {
        if (!canInstall(a)) {
            pending = f;
            Ui.toast(a, "Izinkan AirLva memasang aplikasi, lalu kembali ke sini");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        Uri u = FileProvider.getUriForFile(a, a.getPackageName() + ".files", f);
        a.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(u, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
