package my.id.airlva;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/** Gelombang suara: bergerak saat merekam, berisi progres saat memutar. */
public class WaveView extends View {
    private static final int N = 40;
    private final Paint on = new Paint(Paint.ANTI_ALIAS_FLAG), off = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float[] levels = new float[N], base = new float[N];
    private boolean live;
    private float progress;

    public WaveView(Context c, AttributeSet a) {
        super(c, a);
        on.setColor(Ui.attr(c, androidx.appcompat.R.attr.colorPrimary));
        off.setColor(Ui.attr(c, com.google.android.material.R.attr.colorOutlineVariant));
        setSeed(1);
    }

    void pushLevel(float v) {
        System.arraycopy(levels, 1, levels, 0, N - 1);
        levels[N - 1] = v;
        live = true;
        invalidate();
    }

    void setSeed(long s) {
        Random rnd = new Random(s * 7919L + 13);
        for (int i = 0; i < N; i++) base[i] = 0.18f + 0.82f * rnd.nextFloat();
        live = false;
        invalidate();
    }

    void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float step = w / N, bw = step * 0.58f;
        for (int i = 0; i < N; i++) {
            float v = live ? Math.max(0.08f, levels[i]) : base[i];
            float bh = Math.max(bw, v * h);
            float x = i * step + (step - bw) / 2f;
            r.set(x, (h - bh) / 2f, x + bw, (h + bh) / 2f);
            c.drawRoundRect(r, bw / 2f, bw / 2f, live || (i + 0.5f) / N <= progress ? on : off);
        }
    }
}
