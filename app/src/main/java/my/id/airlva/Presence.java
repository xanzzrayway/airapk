package my.id.airlva;

import android.os.SystemClock;

/** Penanda online: kirim denyut tiap ~15 detik, server menghitung yang aktif dalam 45 detik terakhir. */
final class Presence {
    interface CB {
        void on(int n);
    }

    static int count = -1;
    private static long last;
    private static boolean busy;

    static void ping(final CB cb) {
        long now = SystemClock.elapsedRealtime();
        if (count >= 0 && now - last < 15000) {
            if (cb != null) cb.on(count);
            return;
        }
        if (busy) return;
        busy = true;
        last = now;
        Bg.run(() -> Integer.parseInt(Api.rpc("ping_online", "{}").trim()), n -> {
            busy = false;
            count = n;
            if (cb != null) cb.on(n);
        }, e -> busy = false);
    }
}
