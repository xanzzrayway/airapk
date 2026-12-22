package my.id.airlva;

import android.app.Dialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;

/** Panel admin (sama seperti situs): request kode, pop up, pengguna. Akses dijaga database (is_admin). */
public class AdminActivity extends AppCompatActivity {
    private LinearLayout body;
    private MaterialButtonToggleGroup tabs;
    private int tab = -1;
    private String popMode = "biasa";
    private float d;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin);
        d = getResources().getDisplayMetrics().density;
        body = findViewById(R.id.adBody);
        tabs = findViewById(R.id.adTabs);
        findViewById(R.id.adBack).setOnClickListener(v -> finish());
        note("Memeriksa akses...");
        // Dicek ulang ke database. Gagal atau bukan admin = langsung keluar.
        Bg.run(() -> Api.isAdmin(), ok -> {
            if (isFinishing()) return;
            if (!ok) {
                Ui.toast(this, "Akun ini bukan admin");
                finish();
                return;
            }
            tabs.setVisibility(View.VISIBLE);
            tabs.check(R.id.tabReq);
            tabs.addOnButtonCheckedListener((g, id, on) -> {
                if (!on) return;
                if (id == R.id.tabReq) show(0);
                else if (id == R.id.tabPop) show(1);
                else show(2);
            });
            show(0);
        }, e -> {
            if (isFinishing()) return;
            Ui.toast(this, "Gagal memeriksa akses admin");
            finish();
        });
    }

    private int dp(int v) {
        return (int) (v * d);
    }

    private void show(int t) {
        if (t == tab) return;
        tab = t;
        if (t == 0) loadReq();
        else if (t == 1) renderPop();
        else renderUsr();
    }

    private void note(String t) {
        body.removeAllViews();
        TextView v = text(t, 15, false);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(40), 0, 0);
        body.addView(v);
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(Ui.attr(this, com.google.android.material.R.attr.colorOnSurface));
        if (bold) v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        return v;
    }

    private TextView sub(String s) {
        TextView v = text(s, 13, false);
        v.setTextColor(Ui.attr(this, com.google.android.material.R.attr.colorOnSurfaceVariant));
        return v;
    }

    private MaterialCardView card() {
        MaterialCardView c = new MaterialCardView(this, null, com.google.android.material.R.attr.materialCardViewFilledStyle);
        c.setCardBackgroundColor(Ui.attr(this, com.google.android.material.R.attr.colorSurfaceContainerHigh));
        c.setRadius(dp(20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(12));
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private MaterialButton btn(String s, boolean filled) {
        MaterialButton b = new MaterialButton(this, null, filled
                ? com.google.android.material.R.attr.materialButtonStyle
                : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(s);
        b.setAllCaps(false);
        b.setInsetTop(0);
        b.setInsetBottom(0);
        b.setMinHeight(dp(40));
        b.setTextSize(13);
        return b;
    }

    private void space(LinearLayout l, int h) {
        View v = new View(this);
        l.addView(v, new LinearLayout.LayoutParams(1, dp(h)));
    }

    // ---------- Request kode ----------
    private void loadReq() {
        note("Memuat...");
        Bg.run(() -> Api.list("codes?select=id,author,title,description,lang,runnable,source,created_at&status=eq.pending&order=id.asc&limit=50"), arr -> {
            if (isFinishing() || tab != 0) return;
            body.removeAllViews();
            if (arr.length() == 0) {
                note("Tidak ada request baru.");
                return;
            }
            for (int i = 0; i < arr.length(); i++) body.addView(reqCard(arr.optJSONObject(i)));
        }, e -> {
            if (tab == 0) note("Gagal memuat. Pastikan SQL terbaru sudah dijalankan di Supabase.");
        });
    }

    private View reqCard(final JSONObject it) {
        final MaterialCardView c = card();
        LinearLayout l = col();
        l.addView(text(it.optString("title"), 16, true));
        String desc = it.optString("description", "");
        TextView ds = sub(desc.isEmpty() || "null".equals(desc) ? "Tanpa deskripsi" : desc);
        ds.setPadding(0, dp(4), 0, dp(6));
        l.addView(ds);
        String lang = it.optString("lang", "");
        l.addView(sub((lang.isEmpty() || "null".equals(lang) ? "kode" : lang) + " · dari " + it.optString("author", "Pengguna") + " · " + it.optString("source")));
        space(l, 10);
        LinearLayout r = row();
        MaterialButton v = btn("Lihat / jalankan", false), ok = btn("Setujui", true), no = btn("Tolak", false);
        for (MaterialButton m : new MaterialButton[]{v, ok, no}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.rightMargin = dp(6);
            r.addView(m, lp);
        }
        l.addView(r);
        c.addView(l);
        v.setOnClickListener(x -> viewCode(it));
        ok.setOnClickListener(x -> setStatus(it, c, "approved"));
        no.setOnClickListener(x -> setStatus(it, c, "rejected"));
        return c;
    }

    private void setStatus(final JSONObject it, final View card, final String status) {
        Bg.run(() -> {
            Api.req("PATCH", "codes?id=eq." + it.optLong("id"), new JSONObject().put("status", status).toString(), "return=minimal");
            return true;
        }, ok -> {
            body.removeView(card);
            Ui.toast(this, "approved".equals(status) ? "Kode disetujui" : "Kode ditolak");
            if (body.getChildCount() == 0) note("Tidak ada request baru.");
        }, e -> Ui.toast(this, "Gagal menyimpan"));
    }

    private void viewCode(final JSONObject it) {
        Bg.run(() -> Api.list("codes?select=code,runnable&id=eq." + it.optLong("id")).getJSONObject(0), data -> {
            final String code = data.optString("code");
            boolean run = data.optBoolean("runnable") || code.matches("(?is).*(<!doctype html|<html[\\s>]|<body[\\s>]|<script[\\s>]).*");
            final Dialog dlg = new Dialog(this, R.style.Theme_AirLva_Full);
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.attr(this, com.google.android.material.R.attr.colorSurface));
            LinearLayout top = row();
            top.setPadding(dp(12), dp(8), dp(16), dp(4));
            MaterialButton close = new MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonFilledTonalStyle);
            close.setIconResource(R.drawable.ic_back);
            close.setInsetLeft(0);
            close.setInsetRight(0);
            close.setOnClickListener(x -> dlg.dismiss());
            top.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView tt = text(it.optString("title"), 18, true);
            tt.setPadding(dp(14), 0, 0, 0);
            tt.setSingleLine(true);
            top.addView(tt);
            root.addView(top);
            final FrameLayout holder = new FrameLayout(this);
            final boolean[] showRun = {run};
            final Runnable draw = () -> {
                holder.removeAllViews();
                if (showRun[0]) {
                    WebView w = new WebView(this);
                    WebSettings s = w.getSettings();
                    s.setJavaScriptEnabled(true);
                    s.setDomStorageEnabled(false);
                    s.setAllowFileAccess(false);
                    w.loadDataWithBaseURL("https://preview.airlva.invalid/", code, "text/html", "utf-8", null);
                    holder.addView(w);
                } else {
                    ScrollView sv = new ScrollView(this);
                    TextView t = text(code, 12, false);
                    t.setTypeface(android.graphics.Typeface.MONOSPACE);
                    t.setTextIsSelectable(true);
                    t.setPadding(dp(16), dp(8), dp(16), dp(24));
                    sv.addView(t);
                    holder.addView(sv);
                }
            };
            if (run) {
                MaterialButtonToggleGroup g = new MaterialButtonToggleGroup(this);
                g.setSingleSelection(true);
                g.setSelectionRequired(true);
                MaterialButton a = btn("Jalankan", false), k = btn("Kode", false);
                a.setId(View.generateViewId());
                k.setId(View.generateViewId());
                g.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                g.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                g.check(a.getId());
                final int aid = a.getId();
                g.addOnButtonCheckedListener((gg, id, on) -> {
                    if (!on) return;
                    showRun[0] = id == aid;
                    draw.run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(16), dp(8), dp(16), dp(8));
                root.addView(g, lp);
            }
            root.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            draw.run();
            dlg.setContentView(root);
            dlg.show();
            if (dlg.getWindow() != null)
                dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }, e -> Ui.toast(this, "Gagal memuat kode"));
    }

    // ---------- Pop up ----------
    private EditText titleEt, bodyEt;
    private LinearLayout popList;
    private MaterialButtonToggleGroup modeGroup;

    private EditText field(String hint, int lines) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(15);
        if (lines > 1) {
            e.setMinLines(lines);
            e.setGravity(Gravity.TOP);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else e.setSingleLine(true);
        return e;
    }

    private void renderPop() {
        body.removeAllViews();
        popMode = "biasa";
        modeGroup = new MaterialButtonToggleGroup(this);
        modeGroup.setSingleSelection(true);
        modeGroup.setSelectionRequired(true);
        MaterialButton m1 = btn("Biasa", false), m2 = btn("HTML sendiri", false);
        m1.setId(View.generateViewId());
        m2.setId(View.generateViewId());
        modeGroup.addView(m1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        modeGroup.addView(m2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        modeGroup.check(m1.getId());
        final int id1 = m1.getId();
        titleEt = field("Judul pop up", 1);
        bodyEt = field("Isi pesan", 6);
        modeGroup.addOnButtonCheckedListener((g, id, on) -> {
            if (!on) return;
            popMode = id == id1 ? "biasa" : "html";
            bodyEt.setHint(popMode.equals("html") ? "Kode HTML kustom (boleh CSS dan JS sendiri)" : "Isi pesan");
        });
        body.addView(modeGroup);
        space(body, 8);
        body.addView(titleEt);
        space(body, 4);
        body.addView(bodyEt);
        space(body, 8);
        LinearLayout r = row();
        MaterialButton pv = btn("Pratinjau", false), send = btn("Kirim", true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.rightMargin = dp(8);
        r.addView(pv, lp);
        r.addView(send, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        body.addView(r);
        pv.setOnClickListener(x -> {
            if (!popValid()) return;
            preview(titleEt.getText().toString().trim(), bodyEt.getText().toString(), popMode);
        });
        send.setOnClickListener(x -> {
            if (!popValid()) return;
            final String t = titleEt.getText().toString().trim(), bd = bodyEt.getText().toString(), kind = popMode;
            send.setEnabled(false);
            Bg.run(() -> {
                Api.req("POST", "popups", new JSONObject().put("title", t).put("kind", kind).put("body", bd).toString(), "return=minimal");
                return true;
            }, ok -> {
                send.setEnabled(true);
                titleEt.setText("");
                bodyEt.setText("");
                Ui.toast(this, "Pop up terkirim");
                loadPops();
            }, e -> {
                send.setEnabled(true);
                Ui.toast(this, "Gagal mengirim pop up");
            });
        });
        TextView h = text("Pop up terkirim", 15, true);
        h.setPadding(0, dp(22), 0, dp(8));
        body.addView(h);
        popList = new LinearLayout(this);
        popList.setOrientation(LinearLayout.VERTICAL);
        body.addView(popList);
        loadPops();
    }

    private boolean popValid() {
        if (titleEt.getText().toString().trim().isEmpty() || bodyEt.getText().toString().trim().isEmpty()) {
            Ui.toast(this, "Isi judul dan isinya dulu");
            return false;
        }
        return true;
    }

    private void preview(String title, String bd, String kind) {
        if ("html".equals(kind)) {
            WebView w = new WebView(this);
            w.getSettings().setJavaScriptEnabled(true);
            w.loadDataWithBaseURL("https://preview.airlva.invalid/", bd, "text/html", "utf-8", null);
            w.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
            new MaterialAlertDialogBuilder(this).setView(w).setPositiveButton("Tutup", null).show();
        } else {
            new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(bd).setPositiveButton("Oke", null).show();
        }
    }

    private void loadPops() {
        Bg.run(() -> Api.list("popups?select=id,title,kind,active,created_at&order=id.desc&limit=20"), arr -> {
            if (isFinishing() || popList == null || tab != 1) return;
            popList.removeAllViews();
            if (arr.length() == 0) {
                popList.addView(sub("Belum ada pop up."));
                return;
            }
            for (int i = 0; i < arr.length(); i++) popList.addView(popCard(arr.optJSONObject(i)));
        }, e -> {
            if (popList != null && tab == 1) {
                popList.removeAllViews();
                popList.addView(sub("Belum aktif. Jalankan SQL terbaru di Supabase."));
            }
        });
    }

    private View popCard(final JSONObject p) {
        MaterialCardView c = card();
        LinearLayout l = col();
        l.addView(text(p.optString("title"), 16, true));
        boolean active = p.optBoolean("active");
        l.addView(sub(("html".equals(p.optString("kind")) ? "HTML sendiri" : "Biasa") + " · " + (active ? "aktif" : "nonaktif")));
        space(l, 8);
        LinearLayout r = row();
        MaterialButton tg = btn(active ? "Matikan" : "Aktifkan", false), del = btn("Hapus", false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.rightMargin = dp(6);
        r.addView(tg, lp);
        r.addView(del, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(r);
        c.addView(l);
        tg.setOnClickListener(x -> Bg.run(() -> {
            Api.req("PATCH", "popups?id=eq." + p.optLong("id"), new JSONObject().put("active", !active).toString(), "return=minimal");
            return true;
        }, ok -> loadPops(), e -> Ui.toast(this, "Gagal menyimpan")));
        del.setOnClickListener(x -> new MaterialAlertDialogBuilder(this)
                .setTitle("Hapus pop up?")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hapus", (dd, w) -> Bg.run(() -> {
                    Api.req("DELETE", "popups?id=eq." + p.optLong("id"), null, null);
                    return true;
                }, ok -> loadPops(), e -> Ui.toast(this, "Gagal menghapus")))
                .show());
        return c;
    }

    // ---------- Pengguna: kredit dan plan ----------
    private EditText searchEt;
    private LinearLayout userList;

    private void renderUsr() {
        body.removeAllViews();
        LinearLayout r = row();
        searchEt = field("Cari email atau nama", 1);
        searchEt.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        r.addView(searchEt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        MaterialButton go = btn("Cari", true);
        r.addView(go);
        body.addView(r);
        space(body, 12);
        userList = new LinearLayout(this);
        userList.setOrientation(LinearLayout.VERTICAL);
        body.addView(userList);
        go.setOnClickListener(x -> loadUsr());
        searchEt.setOnEditorActionListener((v, a, ev) -> {
            loadUsr();
            return true;
        });
        loadUsr();
    }

    private void loadUsr() {
        userList.removeAllViews();
        userList.addView(sub("Memuat..."));
        final String t = searchEt.getText().toString().replaceAll("[,()%*\"'\\\\]", " ").trim();
        String q = "profiles?select=id,email,name,plan,credits&order=created_at.desc&limit=50";
        try {
            if (!t.isEmpty()) q += "&or=" + URLEncoder.encode("(email.ilike.%" + t + "%,name.ilike.%" + t + "%)", "UTF-8");
        } catch (Exception ignored) { }
        final String fq = q;
        Bg.run(() -> Api.list(fq), arr -> {
            if (isFinishing() || tab != 2) return;
            userList.removeAllViews();
            if (arr.length() == 0) {
                userList.addView(sub("Tidak ada pengguna."));
                return;
            }
            for (int i = 0; i < arr.length(); i++) userList.addView(userCard(arr.optJSONObject(i)));
        }, e -> {
            if (tab == 2) {
                userList.removeAllViews();
                userList.addView(sub("Gagal memuat pengguna."));
            }
        });
    }

    private View userCard(final JSONObject u) {
        MaterialCardView c = card();
        LinearLayout l = col();
        l.addView(text(u.optString("name", "Pengguna"), 16, true));
        l.addView(sub(u.optString("email", "")));
        space(l, 10);
        LinearLayout r = row();
        final EditText cr = field("Kredit", 1);
        cr.setInputType(InputType.TYPE_CLASS_NUMBER);
        cr.setText(String.valueOf(u.optLong("credits")));
        r.addView(cr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final MaterialButtonToggleGroup pg = new MaterialButtonToggleGroup(this);
        pg.setSingleSelection(true);
        pg.setSelectionRequired(true);
        MaterialButton f = btn("Free", false), pr = btn("Pro", false);
        f.setId(View.generateViewId());
        pr.setId(View.generateViewId());
        pg.addView(f);
        pg.addView(pr);
        pg.check("pro".equals(u.optString("plan")) ? pr.getId() : f.getId());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        r.addView(pg, lp);
        l.addView(r);
        space(l, 8);
        final MaterialButton save = btn("Simpan", true);
        l.addView(save);
        c.addView(l);
        final int proId = pr.getId();
        save.setOnClickListener(x -> {
            long credits;
            try {
                credits = Math.max(0, Long.parseLong(cr.getText().toString().trim()));
            } catch (Exception e) {
                credits = 0;
            }
            final long cf = credits;
            final String plan = pg.getCheckedButtonId() == proId ? "pro" : "free";
            save.setEnabled(false);
            Bg.run(() -> {
                Api.req("PATCH", "profiles?id=eq." + u.optString("id"), new JSONObject().put("credits", cf).put("plan", plan).toString(), "return=minimal");
                return true;
            }, ok -> {
                save.setEnabled(true);
                Ui.toast(this, "Tersimpan");
            }, e -> {
                save.setEnabled(true);
                Ui.toast(this, "Gagal menyimpan");
            });
        });
        return c;
    }
}
