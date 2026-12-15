package my.id.airlva;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.chip.Chip;
import android.widget.PopupMenu;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.style.StyleSpan;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import android.graphics.Color;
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
    interface Actions {
        void suggest(String text);

        void regen(Msg ai);

        void redo(Msg user);

        void edit(Msg user);
    }

    private final Actions actions;
    private List<Msg> items = new ArrayList<>();

    ChatAdapter(Actions a) {
        actions = a;
    }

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
        if (h instanceof UserVH) {
            final TextView t = ((UserVH) h).txt;
            t.setText(m.text);
            t.setTextIsSelectable(false);
            t.setOnLongClickListener(v -> {
                PopupMenu pm = new PopupMenu(v.getContext(), v);
                pm.getMenu().add(0, 1, 0, "Edit");
                pm.getMenu().add(0, 2, 1, "Ulangi");
                pm.setOnMenuItemClickListener(it -> {
                    if (it.getItemId() == 1) actions.edit(m);
                    else actions.redo(m);
                    return true;
                });
                pm.show();
                return true;
            });
        } else ((AiVH) h).bind(m, pos == items.size() - 1, actions);
    }

    static final class UserVH extends RecyclerView.ViewHolder {
        final TextView txt;

        UserVH(View v) {
            super(v);
            txt = v.findViewById(R.id.txt);
        }
    }

    static final class AiVH extends RecyclerView.ViewHolder {
        final View loader, taskCard, artCard, rowThink, rowTasks, actRow;
        final ChipGroup sugg;
        final TextView body, artTitle, artSub, taskHead, thinkSub, tasksTitle, tasksSub;

        AiVH(View v) {
            super(v);
            loader = v.findViewById(R.id.loader);
            taskCard = v.findViewById(R.id.taskCard);
            artCard = v.findViewById(R.id.artCard);
            actRow = v.findViewById(R.id.actRow);
            sugg = v.findViewById(R.id.sugg);
            rowThink = v.findViewById(R.id.rowThink);
            rowTasks = v.findViewById(R.id.rowTasks);
            taskHead = v.findViewById(R.id.taskHead);
            thinkSub = v.findViewById(R.id.thinkSub);
            tasksTitle = v.findViewById(R.id.tasksTitle);
            tasksSub = v.findViewById(R.id.tasksSub);
            body = v.findViewById(R.id.body);
            artTitle = v.findViewById(R.id.artTitle);
            artSub = v.findViewById(R.id.artSub);
        }

        private Runnable tick;
        private boolean waiting;

        /** **tebal** dari ringkasan pikiran model jadi huruf tebal sungguhan. */
        private CharSequence rich(String raw) {
            SpannableStringBuilder sb = new SpannableStringBuilder();
            String[] parts = raw.split("\\*\\*", -1);
            for (int i = 0; i < parts.length; i++) {
                int st = sb.length();
                sb.append(parts[i]);
                if (i % 2 == 1) sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return sb;
        }

        /** Panel yang naik dari bawah. */
        private void sheet(String title, CharSequence body) {
            Context ctx = itemView.getContext();
            BottomSheetDialog d = new BottomSheetDialog(ctx);
            View v = LayoutInflater.from(ctx).inflate(R.layout.sheet_text, null, false);
            ((TextView) v.findViewById(R.id.sTitle)).setText(title);
            ((TextView) v.findViewById(R.id.sBody)).setText(body);
            d.setContentView(v);
            d.show();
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

        void bind(final Msg m, final boolean last, final Actions act) {
            if (tick != null) body.removeCallbacks(tick);
            final Context ctx = itemView.getContext();
            waiting = m.live && m.text.isEmpty() && !m.err;
            if (!waiting && m.think == 0 && !m.text.isEmpty() && !m.err) {
                long ms = m.thinkMs > 0 ? m.thinkMs : (m.t0 > 0 ? System.currentTimeMillis() - m.t0 : 0);
                if (ms > 0) m.think = (int) Math.max(1, Math.round(ms / 1000.0));
            }
            loader.setVisibility(waiting ? View.VISIBLE : View.GONE);
            artCard.setVisibility(View.GONE);
            body.setTextColor(m.err ? Ui.attr(ctx, androidx.appcompat.R.attr.colorError)
                    : Ui.attr(ctx, com.google.android.material.R.attr.colorOnSurface));

            // kotak "Tugas": baris Berpikir dan baris tugas
            final String th = m.thought == null ? "" : m.thought.trim();
            final boolean chat = "chat".equals(m.mode) || m.err;
            Fmt.Parsed pr = m.err ? null : Fmt.parse(m.text);
            final int n = pr == null ? 0 : pr.tasks.size();
            final boolean showThink = !m.err && (!th.isEmpty() || m.think > 0);
            rowThink.setVisibility(showThink ? View.VISIBLE : View.GONE);
            rowTasks.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
            taskHead.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
            taskCard.setVisibility(showThink || n > 0 ? View.VISIBLE : View.GONE);
            if (showThink) {
                thinkSub.setText(m.think > 0 ? m.think + " detik" : "sedang berpikir");
                rowThink.setOnClickListener(v -> sheet(m.think > 0 ? "Berpikir " + m.think + " detik" : "Berpikir",
                        rich(th.isEmpty() ? "Model tidak mengirim ringkasan pikiran." : th)));
            }
            if (n > 0) {
                final int done = !m.live ? n : (!pr.has ? Math.max(0, n - 1) : Math.min(n - 1, (int) Math.floor(pr.hasil.length() / 2500.0 * n)));
                final String name = "website".equals(m.mode) ? "Tugas Website" : "code".equals(m.mode) ? "Tugas Kode" : "Tugas";
                tasksTitle.setText(name);
                tasksSub.setText(done + "/" + n);
                final StringBuilder sb = new StringBuilder();
                for (int i = 0; i < n; i++) {
                    if (i > 0) sb.append("\n\n");
                    String mark = i < done ? "\u2713  " : (i == done && m.live ? "\u25CF  " : "\u25CB  ");
                    sb.append(mark).append(pr.tasks.get(i));
                }
                rowTasks.setOnClickListener(v -> sheet(name, sb.toString()));
            }
            // saran lanjutan + tombol Copy, Ulangi, Share di paling bawah
            final boolean ended = !m.live && !m.err && !m.text.isEmpty();
            actRow.setVisibility(ended ? View.VISIBLE : View.GONE);
            sugg.removeAllViews();
            sugg.setVisibility(View.GONE);
            if (ended) {
                final String copy = chat ? pr.hasil.replaceAll("\\s+$", "") : Fmt.plain(pr.hasil);
                actRow.findViewById(R.id.aCopy).setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("jawaban", copy));
                    android.widget.Toast.makeText(ctx, "Disalin", android.widget.Toast.LENGTH_SHORT).show();
                });
                actRow.findViewById(R.id.aRedo).setOnClickListener(v -> act.regen(m));
                actRow.findViewById(R.id.aShare).setOnClickListener(v -> {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, copy);
                    ctx.startActivity(Intent.createChooser(i, "Bagikan"));
                });
                if (last && pr != null && !pr.saran.isEmpty()) {
                    for (final String sg : pr.saran) {
                        Chip ch = (Chip) LayoutInflater.from(ctx).inflate(R.layout.item_chip, sugg, false);
                        ch.setText(sg);
                        ch.setOnClickListener(v -> act.suggest(sg));
                        sugg.addView(ch);
                    }
                    sugg.setVisibility(View.VISIBLE);
                }
            }
            if (chat) {
                final String ct = pr == null ? m.text : pr.hasil.replaceAll("\\s+$", "");
                if (m.anim && !m.err) { reveal(m, ct); return; }
                body.setText(ct);
                body.setVisibility(ct.isEmpty() ? View.GONE : View.VISIBLE);
                return;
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
