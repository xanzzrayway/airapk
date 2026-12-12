package my.id.airlva;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Menjalankan kerja jaringan di thread latar, hasilnya kembali ke thread utama. */
final class Bg {
    static final ExecutorService EX = Executors.newCachedThreadPool();
    static final Handler UI = new Handler(Looper.getMainLooper());

    interface Job<T> { T run() throws Exception; }
    interface Ok<T> { void ok(T r); }
    interface Fail { void fail(Exception e); }

    static <T> void run(final Job<T> job, final Ok<T> ok, final Fail fail) {
        EX.execute(() -> {
            try {
                final T r = job.run();
                UI.post(() -> { if (ok != null) ok.ok(r); });
            } catch (final Exception e) {
                UI.post(() -> { if (fail != null) fail.fail(e); });
            }
        });
    }
}
