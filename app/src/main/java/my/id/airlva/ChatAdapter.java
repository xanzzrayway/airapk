package my.id.airlva;

import android.content.Context;
import android.content.Intent;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.animation.LinearInterpolator;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

final class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private List<Msg> items = new ArrayList<>();

    void set(List<Msg> m) {
        items = m;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int pos) {
        return "u".equals(items.get(pos).role) ? 0 : 1;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int type) {
        LayoutInflater in = LayoutInflater.from(p.getContext());
        if (type == 0) return new UserVH(in.inflate(R.layout.item_msg_user, p, false));
        return new AiVH(in.inflate(R.layout.item_msg_ai, p, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int pos) {
        Msg m = items.get(pos);
        if (h instanceof UserVH) ((UserVH) h).txt.setText(m.text);
        else ((AiVH) h).bind(m);
    }

    static final class UserVH extends RecyclerView.ViewHolder {
        final TextView txt;

        UserVH(View v) {
            super(v);
            txt = v.findViewById(R.id.txt);
        }
    }

    static final class AiVH extends RecyclerView.ViewHolder {
        final View loader, taskCard, artCard;
        final TextView taskTxt, body, artTitle, artSub, thinkBody;

        AiVH(View v) {
            super(v);
            loader = v.findViewById(R.id.loader);
            taskCard = v.findViewById(R.id.taskCard);
            artCard = v.findViewById(R.id.artCard);
            taskTxt = v.findViewById(R.id.taskTxt);
            thinkBody = v.findViewById(R.id.thinkBody);
            body = v.findViewById(R.id.body);
            artTitle = v.findViewById(R.id.artTitle);
            artSub = v.findViewById(R.id.artSub);
        }

        private Runnable tick;
        private ValueAnimator shimmer;
        private boolean waiting;

        {
            itemView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    if (waiting) startShimmer();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    stopShimmer();
                }
            });
        }

        /** Teks "Memikirkan..." berkilau bergerak dengan titik yang bergantian. */
        private void startShimmer() {
            stopShimmer();
            final TextView tv = (TextView) loader;
            final int base = Ui.attr(tv.getContext(), com.google.android.material.R.attr.colorOnSurfaceVariant);
            final int hi = Ui.attr(tv.getContext(), androidx.appcompat.R.attr.colorPrimary);
            shimmer = ValueAnimator.ofFloat(0f, 1f);
            shimmer.setDuration(1500);
            shimmer.setRepeatCount(ValueAnimator.INFINITE);
            shimmer.setInterpolator(new LinearInterpolator());
            final int[] last = {-1};
            shimmer.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                int dots = (int) (f * 4) % 4;
                if (dots != last[0]) {
                    last[0] = dots;
                    tv.setText("Memikirkan" + "...".substring(0, dots));
                }
                int w = Math.max(1, tv.getWidth());
                float x = -w * 0.6f + f * w * 2.2f;
                tv.getPaint().setShader(new LinearGradient(x, 0, x + w * 0.7f, 0,
                        new int[]{base, hi, base}, null, Shader.TileMode.CLAMP));
                tv.invalidate();
            });
            shimmer.start();
        }

        private void stopShimmer() {
            if (shimmer != null) shimmer.cancel();
            shimmer = null;
            ((TextView) loader).getPaint().setShader(null);
        }

        /** Teks muncul perlahan dengan ujung memudar, seperti Gemini. */
        private void reveal(final Msg m, final String full) {
            body.setVisibility(full.isEmpty() ? View.GONE : View.VISIBLE);
            tick = new Runnable() {
                @Override
                public void run() {
                    int len = full.length();
                    float left = len - m.shown;
                    if (left > 0) m.shown += Math.min(left, Math.max(4f, left / 10f));
                    int end = Math.max(0, Math.min(len, (int) m.shown));
                    SpannableString s = new SpannableString(full.substring(0, end));
                    if (m.live || end < len) {
                        int color = body.getCurrentTextColor();
                        int fade = 140;
                        for (int i = Math.max(0, end - fade); i < end; i += 4) {
                            int alpha = Math.min(255, (end - i) * 255 / fade);
                            s.setSpan(new ForegroundColorSpan((color & 0x00FFFFFF) | (alpha << 24)),
                                    i, Math.min(end, i + 4), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                    }
                    View parent = (View) itemView.getParent();
                    boolean atEnd = parent != null && !parent.canScrollVertically(1);
                    body.setText(s);
                    if (atEnd) parent.post(() -> parent.scrollBy(0, 100000));
                    if (end < len) body.postDelayed(this, 16);
                    else if (!m.live) m.anim = false;
                }
            };
            tick.run();
        }

        void bind(final Msg m) {
            if (tick != null) body.removeCallbacks(tick);
            Context ctx = itemView.getContext();
            waiting = m.live && m.text.isEmpty() && !m.err;
            if (!waiting && m.think == 0 && !m.text.isEmpty() && !m.err) {
                long ms = m.thinkMs > 0 ? m.thinkMs : (m.t0 > 0 ? System.currentTimeMillis() - m.t0 : 0);
                if (ms > 0) m.think = (int) Math.max(1, Math.round(ms / 1000.0));
            }
            final String th = m.thought == null ? "" : m.thought.replace("**", "").trim();
            if (waiting) {
                loader.setVisibility(View.VISIBLE);
                ((TextView) loader).setTextColor(Ui.attr(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant));
                if (shimmer == null) startShimmer();
                // pikiran asli model, bagian terbarunya saja
                thinkBody.setVisibility(th.isEmpty() ? View.GONE : View.VISIBLE);
                thinkBody.setText(th.length() > 220 ? "\u2026" + th.substring(th.length() - 220) : th);
                loader.setOnClickListener(null);
            } else {
                stopShimmer();
                if (m.think > 0) {
                    ((TextView) loader).setText("Memikirkan " + m.think + " detik" + (th.isEmpty() ? "" : (m.open ? "  \u25B4" : "  \u25BE")));
                    thinkBody.setText(th);
                    thinkBody.setVisibility(m.open && !th.isEmpty() ? View.VISIBLE : View.GONE);
                    loader.setOnClickListener(th.isEmpty() ? null : v -> {
                        m.open = !m.open;
                        bind(m);
                    });
                    ((TextView) loader).setTextColor(Ui.attr(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant));
                    loader.setVisibility(View.VISIBLE);
                } else {
                    loader.setVisibility(View.GONE);
                    thinkBody.setVisibility(View.GONE);
                }
            }
            taskCard.setVisibility(View.GONE);
            artCard.setVisibility(View.GONE);
            body.setTextColor(m.err ? Ui.attr(ctx, androidx.appcompat.R.attr.colorError)
                    : Ui.attr(ctx, com.google.android.material.R.attr.colorOnSurface));
            if ("chat".equals(m.mode) || m.err) {
                if (m.anim && !m.err) { reveal(m, m.text); return; }
                body.setText(m.text);
                body.setVisibility(m.text.isEmpty() ? View.GONE : View.VISIBLE);
                return;
            }
            Fmt.Parsed pr = Fmt.parse(m.text);
            int n = pr.tasks.size();
            if (n > 0) {
                int done = !m.live ? n : (!pr.has ? Math.max(0, n - 1) : Math.min(n - 1, (int) Math.floor(pr.hasil.length() / 2500.0 * n)));
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < n; i++) {
                    if (i > 0) sb.append('\n');
                    String mark = i < done ? "\u2713  " : (i == done && m.live ? "\u25CF  " : "\u25CB  ");
                    sb.append(mark).append(pr.tasks.get(i));
                }
                taskTxt.setText(sb.toString());
                taskCard.setVisibility(View.VISIBLE);
            }
            String plain = Fmt.plain(pr.hasil);
            if (m.anim) reveal(m, plain);
            else {
                body.setText(plain);
                body.setVisibility(plain.isEmpty() ? View.GONE : View.VISIBLE);
            }
            if (!m.live) {
                final Fmt.Code c = Fmt.best(pr.hasil);
                if (!c.body.isEmpty()) {
                    final String title = Fmt.artTitle(m.mode, c);
                    artTitle.setText(title);
                    artSub.setText("Artefak \u00B7 " + (c.lang.isEmpty() ? "kode" : c.lang));
                    artCard.setVisibility(View.VISIBLE);
                    artCard.setOnClickListener(v -> {
                        Hold.title = title;
                        Hold.lang = c.lang;
                        Hold.code = c.body;
                        Hold.desc = "";
                        Hold.codeId = 0;
                        Hold.runnable = Fmt.runnable(c.lang, c.body);
                        v.getContext().startActivity(new Intent(v.getContext(), ArtifactActivity.class));
                    });
                }
            }
        }
    }
}
