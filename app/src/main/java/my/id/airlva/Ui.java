package my.id.airlva;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;

import com.google.android.material.snackbar.Snackbar;

final class Ui {
    /** Ambil warna dari atribut tema (ikut warna dinamis Material You). */
    static int attr(Context c, int attr) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    static void toast(Activity a, String t) {
        Snackbar.make(a.findViewById(android.R.id.content), t, Snackbar.LENGTH_SHORT).show();
    }
}
