package my.id.airlva;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.ProgressBar;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.PackageInfoCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cek build terbaru, unduh APK di dalam aplikasi, lalu langsung buka pemasangan. */
final class Updater {
    static final String REPO = "xanzzrayway/airapk"; // ganti kalau nama repo-mu berbeda
    private static final String SITE_APK = Api.SITE + "/api/apk";
    private static final String GH_APK = "https://github.com/" + REPO + "/releases/latest/download/AirLva.apk";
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
                final int latest = latestBuild();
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

    /** Nomor build terbaru: lewat situs, kalau gagal langsung dari GitHub. */
    private static int latestBuild() throws Exception {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(SITE_APK + "?v=1").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() == 200) {
                int n = new JSONObject(Api.read(c.getInputStream())).optInt("build", 0);
                if (n > 0) return n;
            }
        } catch (Exception ignored) { }
        HttpURLConnection c = (HttpURLConnection) new URL("https://github.com/" + REPO + "/releases/latest").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        String loc = c.getHeaderField("Location");
        c.disconnect();
        Matcher m = Pattern.compile("build-(\\d+)").matcher(loc == null ? "" : loc);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }

    /** Unduh sendiri (bukan DownloadManager) dengan progres. Coba situs dulu, lalu GitHub. */
    private static void download(final Activity a) {
        final File f = new File(a.getCacheDir(), "AirLva.apk");
        f.delete();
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
            String err = null;
            for (String url : new String[]{SITE_APK, GH_APK}) {
                try {
                    fetch(url, f, bar);
                    err = null;
                    break;
                } catch (Exception e) {
                    err = e.getMessage();
                    f.delete();
                }
            }
            final String fail = err;
            Bg.UI.post(() -> {
                d.dismiss();
                if (fail == null) install(a, f);
                else Ui.toast(a, "Gagal mengunduh update: " + fail);
            });
        });
    }

    private static void fetch(String url, File out, final ProgressBar bar) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        final long total = c.getContentLengthLong();
        long got = 0;
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(out)) {
            byte[] buf = new byte[32 * 1024];
            int n;
            int lastPct = -1;
            while ((n = in.read(buf)) > 0) {
                o.write(buf, 0, n);
                got += n;
                if (total > 0) {
                    final int pct = (int) (got * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        Bg.UI.post(() -> {
                            bar.setIndeterminate(false);
                            bar.setProgress(pct);
                        });
                    }
                }
            }
        } finally {
            c.disconnect();
        }
        if (out.length() < 1_000_000) throw new Exception("file tidak lengkap");
        try (InputStream in = new java.io.FileInputStream(out)) {
            if (in.read() != 'P' || in.read() != 'K') throw new Exception("bukan file APK");
        }
    }

    private static void install(Activity a, File f) {
        if (!canInstall(a)) {
            pending = f;
            Ui.toast(a, "Izinkan AirLva memasang aplikasi, lalu kembali ke sini");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        try {
            Uri u = FileProvider.getUriForFile(a, a.getPackageName() + ".files", f);
            a.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(u, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Ui.toast(a, "Gagal membuka pemasangan");
        }
    }
}
