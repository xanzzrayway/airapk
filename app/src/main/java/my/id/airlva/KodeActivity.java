package my.id.airlva;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Cari & publish kode (komunitas AirLva). */
public class KodeActivity extends AppCompatActivity {
    private static final int PAGE = 30;

    private EditText etQ;
    private ChipGroup chips;
    private RecyclerView list;
    private TextView empty;
    private final List<JSONObject> items = new ArrayList<>();
    private KAdapter adapter;
    private boolean top = true, loading = false, more = false;
    private int page = 0, req = 0;
    private String q = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        setContentView(R.layout.activity_kode);
        ((TextView) findViewById(R.id.topTitle)).setText("Cari kode");
        MaterialButton back = findViewById(R.id.btnMenu);
        back.setIcon(getDrawable(R.drawable.ic_back));
        back.setOnClickListener(v -> finish());
        findViewById(R.id.btnCredits).setVisibility(View.GONE);
        etQ = findViewById(R.id.etQ);
        chips = findViewById(R.id.chips);
        list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new KAdapter();
        list.setAdapter(adapter);

        etQ.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                q = etQ.getText().toString().trim();
                load(true);
                return true;
            }
            return false;
        });
        chips.setOnCheckedStateChangeListener((g, ids) -> {
            top = ids.isEmpty() || ids.contains(R.id.chipTop);
            load(true);
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy > 0 && more && !loading && !rv.canScrollVertically(1)) load(false);
            }
        });
        findViewById(R.id.fabPublish).setOnClickListener(v -> publishDialog());
        load(true);
        if (getIntent().getBooleanExtra("pub", false)) publishDialog();
    }

    private String clean(String s) {
        return s.replaceAll("[,()%*\"'\\\\]", " ").trim();
    }

    private void load(final boolean reset) {
        if (!reset && loading) return;
        final int my = ++req;
        loading = true;
        if (reset) {
            page = 0;
            items.clear();
            adapter.notifyDataSetChanged();
            empty.setText("Memuat\u2026");
            empty.setVisibility(View.VISIBLE);
        }
        String path = "codes_list?select=id,author,title,description,lang,runnable,likes,visits,rank"
                + (top ? "&rank=lte.300&order=rank.asc" : "&rank=gt.300&order=id.desc")
                + "&limit=" + PAGE + "&offset=" + (page * PAGE);
        String t = clean(q);
        if (!t.isEmpty()) {
            try {
                path += "&or=" + URLEncoder.encode("(title.ilike.*" + t + "*,description.ilike.*" + t + "*,author.ilike.*" + t + "*)", "UTF-8");
            } catch (Exception ignored) { }
        }
        final String fpath = path;
        Bg.run(() -> Api.list(fpath), arr -> {
            if (my != req) return;
            loading = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) items.add(o);
            }
            more = arr.length() == PAGE;
            page++;
            adapter.notifyDataSetChanged();
            if (items.isEmpty()) {
                empty.setText("Belum ada kode.");
                empty.setVisibility(View.VISIBLE);
            } else {
                empty.setVisibility(View.GONE);
            }
        }, e -> {
            if (my != req) return;
            loading = false;
            empty.setText("Cari kode belum aktif. Jalankan SQL terbaru di Supabase.");
            empty.setVisibility(View.VISIBLE);
        });
    }

    private void open(JSONObject it) {
        final long id = it.optLong("id");
        Bg.run(() -> {
            JSONArray a = Api.list("codes?select=code,lang,runnable,description,title,author&id=eq." + id);
            if (a.length() == 0) throw new ApiEx(404, "Kode tidak ditemukan");
            JSONObject c = a.getJSONObject(0);
            try { Api.rpc("add_visit", "{\"p_code\":" + id + "}"); } catch (Exception ignored) { }
            boolean liked = false;
            try { liked = Api.list("code_likes?select=code_id&code_id=eq." + id).length() > 0; } catch (Exception ignored) { }
            c.put("_liked", liked);
            return c;
        }, c -> {
            Hold.title = c.optString("title");
            Hold.lang = c.optString("lang");
            Hold.code = c.optString("code");
            String d = c.optString("description", "");
            if ("null".equals(d)) d = "";
            Hold.desc = d;
            Hold.runnable = c.optBoolean("runnable", false);
            Hold.codeId = id;
            Hold.liked = c.optBoolean("_liked", false);
            startActivity(new Intent(this, ArtifactActivity.class));
        }, e -> Ui.toast(this, e.getMessage() == null ? "Gagal membuka kode" : e.getMessage()));
    }

    private void publishDialog() {
        final View v = LayoutInflater.from(this).inflate(R.layout.dialog_publish, null, false);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Publish kode")
                .setView(v)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Kirim", (d, w) -> {
                    final String title = ((EditText) v.findViewById(R.id.etTitle)).getText().toString().trim();
                    final String desc = ((EditText) v.findViewById(R.id.etDesc)).getText().toString().trim();
                    final String code = ((EditText) v.findViewById(R.id.etCode)).getText().toString();
                    if (title.isEmpty()) { Ui.toast(this, "Isi nama kode dulu"); return; }
                    if (code.trim().isEmpty()) { Ui.toast(this, "Kodenya masih kosong"); return; }
                    if (code.length() > 200000) { Ui.toast(this, "Kode terlalu besar (maks 200.000 karakter)"); return; }
                    final boolean run = Fmt.runnable("", code);
                    Bg.run(() -> {
                        JSONObject o = new JSONObject();
                        o.put("title", title);
                        o.put("description", desc.isEmpty() ? JSONObject.NULL : desc);
                        o.put("lang", run ? "html" : "kode");
                        o.put("runnable", run);
                        o.put("source", "tempel");
                        o.put("code", code);
                        JSONArray a = new JSONArray(Api.req("POST", "codes?select=id,status", o.toString(), "return=representation"));
                        return a.getJSONObject(0).optString("status");
                    }, st -> {
                        Ui.toast(this, "approved".equals(st) ? "Kode dipublikasikan" : "Terkirim, menunggu persetujuan admin");
                        load(true);
                    }, e -> Ui.toast(this, "Gagal mengirim kode"));
                })
                .show();
    }

    private final class KAdapter extends RecyclerView.Adapter<KAdapter.VH> {
        final class VH extends RecyclerView.ViewHolder {
            final View card;
            final TextView rank, title, desc, meta, stats;

            VH(View v) {
                super(v);
                card = v.findViewById(R.id.card);
                rank = v.findViewById(R.id.rank);
                title = v.findViewById(R.id.title);
                desc = v.findViewById(R.id.desc);
                meta = v.findViewById(R.id.meta);
                stats = v.findViewById(R.id.stats);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
            return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_kode, p, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            final JSONObject it = items.get(pos);
            long rank = it.optLong("rank", 9999);
            h.rank.setVisibility(rank <= 300 ? View.VISIBLE : View.GONE);
            h.rank.setText("#" + rank);
            h.title.setText(it.optString("title"));
            String d = it.optString("description", "");
            h.desc.setText(d.isEmpty() || "null".equals(d) ? "Tanpa deskripsi" : d);
            String lang = it.optString("lang", "");
            if (lang.isEmpty() || "null".equals(lang)) lang = "kode";
            h.meta.setText(lang + (it.optBoolean("runnable") ? " \u00B7 bisa dijalankan" : "") + " \u00B7 " + it.optString("author", "Pengguna"));
            h.stats.setText("\u2665 " + Fmt.num(it.optLong("likes")) + "   \u25C9 " + Fmt.num(it.optLong("visits")));
            h.card.setOnClickListener(v -> open(it));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
