package my.id.airlva;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Loader logo gelombang yang sama dengan di situs: kotak bulat, bernapas, garis tergambar berulang. */
public class LogoLoader extends View {
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p1 = new Path(), p2 = new Path();
    private final RectF box = new RectF();
    private final AccelerateDecelerateInterpolator ease = new AccelerateDecelerateInterpolator();
    private ValueAnimator anim;
    private float t;

    public LogoLoader(Context c, AttributeSet a) {
        super(c, a);
        float d = c.getResources().getDisplayMetrics().density;
        bg.setColor(Ui.attr(c, com.google.android.material.R.attr.colorPrimaryContainer));
        bg.setAlpha(150);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(d);
        edge.setColor(Ui.attr(c, com.google.android.material.R.attr.colorPrimaryContainer));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(Ui.attr(c, androidx.appcompat.R.attr.colorPrimary));
        // path logo (kotak 24x24), sama persis dengan situs
        p1.moveTo(3, 15);
        p1.cubicTo(6, 14, 7, 10, 11, 10);
        p1.cubicTo(15, 10, 15, 14, 21, 13);
        p2.moveTo(5, 19);
        p2.cubicTo(7, 18.5f, 8, 16, 11, 16);
        p2.cubicTo(14, 16, 14, 18, 19, 18);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int s = (int) (30 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(s, s);
    }

    private void sync() {
        boolean on = isAttachedToWindow() && getVisibility() == VISIBLE;
        if (on && anim == null) {
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(1400);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> {
                t = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        } else if (!on && anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        sync();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        sync();
    }

    @Override
    protected void onVisibilityChanged(View v, int vis) {
        super.onVisibilityChanged(v, vis);
        sync();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        // bernapas: skala 1 -> 1.14 -> 1
        float b = t < 0.5f ? ease.getInterpolation(t * 2) : ease.getInterpolation((1 - t) * 2);
        float sc = 1f + 0.14f * b;
        c.save();
        c.scale(sc, sc, w / 2, w / 2);
        float r = w / 3f;
        box.set(1, 1, w - 1, w - 1);
        c.drawRoundRect(box, r, r, bg);
        c.drawRoundRect(box, r, r, edge);
        // ikon 18/30 dari kotak, di tengah
        float icon = w * 0.6f, k = icon / 24f;
        c.translate((w - icon) / 2f, (w - icon) / 2f);
        c.scale(k, k);
        line.setStrokeWidth(2.4f);
        // garis tergambar lalu terhapus (stroke-dashoffset 60 -> 0 -> -60)
        float off = t < 0.6f ? 60f * (1f - ease.getInterpolation(t / 0.6f))
                : -60f * ease.getInterpolation((t - 0.6f) / 0.4f);
        float phase = ((off % 120f) + 120f) % 120f;
        line.setPathEffect(new DashPathEffect(new float[]{60f, 60f}, phase));
        c.drawPath(p1, line);
        c.drawPath(p2, line);
        c.restore();
    }
}
