package my.id.airlva;

import android.content.Intent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.TextView;
import android.os.Bundle;
import android.graphics.Color;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private DrawerLayout drawer;
    private TextView topTitle;
    private Button btnCredits, btnModel;
    private MaterialButton btnAct;
    private RecyclerView list, plist;
    private View welcome, modeBox, composer;
    private EditText etMsg;
    private TextView avatar, pName;

    private final List<Project> projects = new ArrayList<>();
    private int cur = -1;
    private boolean streaming = false;
    private ChatAdapter chat;
    private ProjAdapter padapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        if (!Api.loggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 9);
        drawer = findViewById(R.id.drawer);
        topTitle = findViewById(R.id.topTitle);
        btnCredits = findViewById(R.id.btnCredits);
        btnModel = findViewById(R.id.btnModel);
        btnAct = findViewById(R.id.btnAct);
        list = findViewById(R.id.list);
        plist = findViewById(R.id.plist);
        welcome = findViewById(R.id.welcome);
        modeBox = findViewById(R.id.modeBox);
        composer = findViewById(R.id.composer);
        etMsg = findViewById(R.id.etMsg);
        avatar = findViewById(R.id.avatar);
        pName = findViewById(R.id.pName);

        findViewById(R.id.btnMenu).setOnClickListener(v -> drawer.openDrawer(Gravity.START));
        chat = new ChatAdapter(new ChatAdapter.Actions() {
            @Override
            public void suggest(String t) {
                sendText(t);
            }

            @Override
            public void regen(Msg ai) {
                Project p = curProject();
                if (p == null || streaming) return;
                int i = p.msgs.indexOf(ai);
                if (i < 1) return;
                redoAt(p, i - 1);
            }

            @Override
            public void redo(Msg u) {
                Project p = curProject();
                if (p == null || streaming) return;
                redoAt(p, p.msgs.indexOf(u));
            }

            @Override
            public void edit(Msg u) {
                Project p = curProject();
                if (p == null || streaming) return;
                int i = p.msgs.indexOf(u);
                if (i < 0) return;
                String t = u.text;
                truncateFrom(p, i);
                etMsg.setText(t);
                etMsg.setSelection(t.length());
                etMsg.requestFocus();
            }
        });
        LinearLayoutManager lm = new LinearLayoutManager(this);
        list.setLayoutManager(lm);
        list.setAdapter(chat);
        padapter = new ProjAdapter();
        plist.setLayoutManager(new LinearLayoutManager(this));
        plist.setAdapter(padapter);

        View.OnClickListener newProj = v -> newProject();
        findViewById(R.id.btnNew).setOnClickListener(newProj);
        findViewById(R.id.btnNewWelcome).setOnClickListener(newProj);
        findViewById(R.id.btnGlobal).setOnClickListener(v -> {
            drawer.closeDrawers();
            startActivity(new Intent(this, GlobalActivity.class));
        });
        findViewById(R.id.btnCari).setOnClickListener(v -> {
            drawer.closeDrawers();
            startActivity(new Intent(this, KodeActivity.class));
        });
        findViewById(R.id.btnPub).setOnClickListener(v -> {
            drawer.closeDrawers();
            startActivity(new Intent(this, KodeActivity.class).putExtra("pub", true));
        });
        findViewById(R.id.modeWebsite).setOnClickListener(v -> setMode("Buat Website"));
        findViewById(R.id.modeChat).setOnClickListener(v -> setMode("Chat Santai"));
        findViewById(R.id.modeCode).setOnClickListener(v -> setMode("Buat kode"));
        btnAct.setOnClickListener(v -> send());
        findViewById(R.id.btnPlus).setOnClickListener(v -> Ui.toast(this, "Tambah foto, project, dan kode ada di Chat Global"));
        findViewById(R.id.btnMic).setOnClickListener(v -> Ui.toast(this, "Pesan suara ada di Chat Global"));
        list.setItemAnimator(null);
        Api.webModel = getSharedPreferences("model", MODE_PRIVATE).getString("web", Api.webModel);
        composer.addOnLayoutChangeListener((v, l, top, r, bottom, ol, ot, or, ob) -> {
            final int h = v.getVisibility() == View.VISIBLE ? bottom - top : 0;
            if (h != list.getPaddingBottom()) list.post(() ->
                    list.setPadding(list.getPaddingLeft(), list.getPaddingTop(), list.getPaddingRight(), h));
        });
        btnModel.setOnClickListener(v -> showModels());
        etMsg.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b2, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b2, int d) { updateAct(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        updateAct();
        View.OnClickListener prof = v -> showProfile();
        findViewById(R.id.profileRow).setOnClickListener(prof);
        btnCredits.setOnClickListener(prof);

        paintProfile();
        updateView();
        loadProjects();
    }

    // ---------- profil & kredit ----------
    private void paintProfile() {
        btnCredits.setText(Fmt.num(Api.profile.optLong("credits", 0)));
        avatar.setText(Fmt.initial(Api.name));
        pName.setText(Api.name.isEmpty() ? "Pengguna" : Api.name);
    }

    private void showProfile() {
        final android.app.Dialog d = new android.app.Dialog(this, R.style.Theme_AirLva_Full);
        View v = LayoutInflater.from(this).inflate(R.layout.sheet_profile, null, false);
        v.findViewById(R.id.btnClose).setOnClickListener(x -> d.dismiss());
        ((TextView) v.findViewById(R.id.avatar)).setText(Fmt.initial(Api.name));
        ((TextView) v.findViewById(R.id.name)).setText(Api.name);
        ((TextView) v.findViewById(R.id.email)).setText(Api.email);
        ((TextView) v.findViewById(R.id.plan)).setText("pro".equals(Api.profile.optString("plan")) ? "Pro" : "Free");
        ((TextView) v.findViewById(R.id.credits)).setText(Fmt.num(Api.profile.optLong("credits", 0)));

        MaterialButtonToggleGroup g = v.findViewById(R.id.themeGroup);
        int nm = Api.nightMode();
        g.check(nm == AppCompatDelegate.MODE_NIGHT_NO ? R.id.themeLight : nm == AppCompatDelegate.MODE_NIGHT_YES ? R.id.themeDark : R.id.themeSys);
        g.addOnButtonCheckedListener((grp, id, checked) -> {
            if (!checked) return;
            int mode = id == R.id.themeLight ? AppCompatDelegate.MODE_NIGHT_NO
                    : id == R.id.themeDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            if (mode == Api.nightMode()) return;
            Api.setNight(mode);
            AppCompatDelegate.setDefaultNightMode(mode);
        });
        v.findViewById(R.id.btnPlan).setOnClickListener(x -> {
            d.dismiss();
            changePlan();
        });
        v.findViewById(R.id.btnLogout).setOnClickListener(x -> new MaterialAlertDialogBuilder(this)
                .setTitle("Keluar dari akun?")
                .setMessage("Kamu harus masuk lagi untuk memakai AirLva.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Keluar", (dlg, w) -> {
                    d.dismiss();
                    GlobalWatch.stop(this);
                    Api.logout();
                    Intent i = new Intent(this, LoginActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    finish();
                })
                .show());
        com.google.android.material.materialswitch.MaterialSwitch sw = v.findViewById(R.id.swNotif);
        sw.setChecked(GlobalWatch.enabled(this));
        sw.setOnCheckedChangeListener((b, on) -> GlobalWatch.set(this, on));
        // Menu admin: tampil hanya kalau database bilang akun ini admin. Gagal cek = tetap tersembunyi.
        final View btnAdmin = v.findViewById(R.id.btnAdmin);
        btnAdmin.setOnClickListener(x -> {
            d.dismiss();
            startActivity(new Intent(this, AdminActivity.class));
        });
        Bg.run(() -> Api.isAdmin(), ok -> {
            if (ok && d.isShowing()) btnAdmin.setVisibility(View.VISIBLE);
        }, e -> { });
        // Tekan lama avatar: masukkan kunci setup dari Cloudflare untuk jadi admin
        v.findViewById(R.id.avatar).setOnLongClickListener(x -> {
            final EditText key = new EditText(this);
            key.setHint("Kunci setup");
            key.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Verifikasi admin")
                    .setView(key)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Verifikasi", (dlg, w) -> {
                        final String k = key.getText().toString();
                        if (k.isEmpty()) return;
                        Bg.run(() -> {
                            Api.claimAdmin(k);
                            return Api.isAdmin();
                        }, ok -> {
                            if (ok) {
                                Ui.toast(this, "Kamu sekarang admin");
                                if (d.isShowing()) btnAdmin.setVisibility(View.VISIBLE);
                            } else Ui.toast(this, "Verifikasi gagal");
                        }, e -> Ui.toast(this, e.getMessage() == null ? "Verifikasi gagal" : e.getMessage()));
                    })
                    .show();
            return true;
        });
        v.findViewById(R.id.btnRedeem).setOnClickListener(x -> {
            d.dismiss();
            redeemCode();
        });
        d.setContentView(v);
        d.show();
        if (d.getWindow() != null)
            d.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void redeemCode() {
        final EditText in = new EditText(this);
        in.setHint("Masukkan kode");
        in.setSingleLine(true);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Redeem kode")
                .setView(in)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Tukar", (dialog, w) -> {
                    final String code = in.getText().toString().trim();
                    if (code.isEmpty()) return;
                    Bg.run(() -> {
                        String got = Api.rpc("redeem_code", new JSONObject().put("p_code", code).toString());
                        Api.ensureProfile(null);
                        return got.trim();
                    }, got -> {
                        paintProfile();
                        Ui.toast(this, "Dapat " + got + " kredit");
                    }, e -> Ui.toast(this, e.getMessage() == null ? "Gagal menukar kode" : e.getMessage()));
                })
                .show();
    }

    private void changePlan() {
        final int[] sel = {"pro".equals(Api.profile.optString("plan")) ? 1 : 0};
        new MaterialAlertDialogBuilder(this)
                .setTitle("Ganti plan")
                .setSingleChoiceItems(new String[]{"Free", "Pro"}, sel[0], (dlg, which) -> sel[0] = which)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (dlg, w) -> {
                    final String p = sel[0] == 1 ? "pro" : "free";
                    Bg.run(() -> {
                        Api.rpc("set_plan", "{\"p_plan\":\"" + p + "\"}");
                        Api.ensureProfile(null);
                        return true;
                    }, ok -> {
                        paintProfile();
                        Ui.toast(this, "Plan diganti");
                    }, e -> Ui.toast(this, "Gagal mengganti plan"));
                })
                .show();
    }

    // ---------- project ----------
    private Project curProject() {
        return cur >= 0 && cur < projects.size() ? projects.get(cur) : null;
    }

    private void loadProjects() {
        Bg.run(() -> Api.list("projects?select=id,name,mode&order=created_at.asc"), arr -> {
            projects.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String mode = o.isNull("mode") ? null : o.optString("mode", null);
                projects.add(new Project(o.optString("id"), o.optString("name"), mode));
            }
            padapter.notifyDataSetChanged();
            if (!projects.isEmpty()) select(projects.size() - 1);
            else updateView();
        }, e -> handleErr(e));
    }

    private void handleErr(Exception e) {
        if (e instanceof ApiEx && ((ApiEx) e).code == 401) {
            Api.logout();
            Intent i = new Intent(this, LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            finish();
            return;
        }
        Ui.toast(this, e.getMessage() == null ? "Terjadi kesalahan" : e.getMessage());
    }

    private void select(int i) {
        if (streaming) {
            Ui.toast(this, "Tunggu jawaban selesai dulu");
            return;
        }
        cur = i;
        padapter.notifyDataSetChanged();
        final Project p = projects.get(i);
        chat.set(p.msgs);
        if (!p.loaded) {
            Bg.run(() -> Api.list("messages?select=id,role,content,mode,err&project_id=eq." + p.id + "&order=id.asc&limit=500"), arr -> {
                p.msgs.clear();
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject o = arr.optJSONObject(k);
                    if (o == null) continue;
                    Msg m = new Msg(o.optString("role"), o.optString("content"), o.isNull("mode") ? null : o.optString("mode", null));
                    m.err = o.optBoolean("err", false);
                    m.id = o.optLong("id", 0);
                    p.msgs.add(m);
                }
                p.loaded = true;
                if (curProject() == p) {
                    chat.set(p.msgs);
                    updateView();
                    scrollEnd();
                }
            }, e -> handleErr(e));
        }
        updateView();
        scrollEnd();
    }

    private void updateView() {
        Project p = curProject();
        welcome.setVisibility(p == null ? View.VISIBLE : View.GONE);
        boolean needMode = p != null && p.mode == null && p.msgs.isEmpty();
        modeBox.setVisibility(needMode ? View.VISIBLE : View.GONE);
        boolean chatOn = p != null && !needMode;
        list.setVisibility(chatOn ? View.VISIBLE : View.GONE);
        composer.setVisibility(chatOn ? View.VISIBLE : View.GONE);
        topTitle.setText(p == null ? "AirLva" : p.name);
        setPill();
    }

    private void scrollEnd() {
        if (chat.getItemCount() > 0) list.scrollToPosition(chat.getItemCount() - 1);
    }

    private void newProject() {
        drawer.closeDrawers();
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_input, null, false);
        final EditText et = v.findViewById(R.id.et);
        et.setHint("Nama project");
        new MaterialAlertDialogBuilder(this)
                .setTitle("Project baru")
                .setView(v)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Buat", (d, w) -> {
                    String n = et.getText().toString().trim();
                    final String name = n.isEmpty() ? "Project " + (projects.size() + 1) : n;
                    Bg.run(() -> {
                        JSONObject o = new JSONObject();
                        o.put("name", name);
                        JSONArray a = new JSONArray(Api.req("POST", "projects?select=id,name,mode", o.toString(), "return=representation"));
                        return a.getJSONObject(0);
                    }, o -> {
                        projects.add(new Project(o.optString("id"), o.optString("name"), null));
                        select(projects.size() - 1);
                    }, e -> handleErr(e));
                })
                .show();
    }

    private void upsertProject(final Project p) {
        Bg.run(() -> {
            JSONObject o = new JSONObject();
            o.put("id", p.id);
            o.put("name", p.name);
            o.put("mode", p.mode == null ? JSONObject.NULL : p.mode);
            Api.req("POST", "projects?on_conflict=id", o.toString(), "resolution=merge-duplicates,return=minimal");
            return true;
        }, ok -> { }, e -> handleErr(e));
    }

    private void setMode(String label) {
        Project p = curProject();
        if (p == null) return;
        p.mode = label;
        upsertProject(p);
        updateView();
        etMsg.requestFocus();
    }

    private void projectActions(final int i) {
        final Project p = projects.get(i);
        new MaterialAlertDialogBuilder(this)
                .setTitle(p.name)
                .setItems(new String[]{"Ganti nama", "Hapus"}, (d, which) -> {
                    if (which == 0) rename(p);
                    else confirmDelete(i);
                })
                .show();
    }

    private void rename(final Project p) {
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_input, null, false);
        final EditText et = v.findViewById(R.id.et);
        et.setText(p.name);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Ganti nama")
                .setView(v)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (n.isEmpty()) return;
                    p.name = n;
                    upsertProject(p);
                    padapter.notifyDataSetChanged();
                    updateView();
                })
                .show();
    }

    private void confirmDelete(final int i) {
        final Project p = projects.get(i);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Hapus project?")
                .setMessage("\"" + p.name + "\" dan semua pesannya akan dihapus.")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hapus", (d, w) -> {
                    if (streaming) {
                        Ui.toast(this, "Tunggu jawaban selesai dulu");
                        return;
                    }
                    Bg.run(() -> {
                        Api.req("DELETE", "projects?id=eq." + p.id, null, null);
                        return true;
                    }, ok -> {
                        projects.remove(p);
                        cur = projects.isEmpty() ? -1 : projects.size() - 1;
                        padapter.notifyDataSetChanged();
                        if (cur >= 0) select(cur);
                        else {
                            chat.set(new ArrayList<Msg>());
                            updateView();
                        }
                    }, e -> handleErr(e));
                })
                .show();
    }

    // ---------- tombol kotak chat: ikon aksi & pil model ----------
    private void updateAct() {
        boolean has = !etMsg.getText().toString().trim().isEmpty();
        btnAct.setIcon(getDrawable(has ? R.drawable.ic_send : R.drawable.ic_wave));
    }

    private static final String[][] MODELS = {
            {"Buat Website", "gemini-3.5-flash", "Messo 1"},
            {"Buat Website", "gemini-4-hydrogen", "Messo 2"},
            {"Buat Website", "gemini-4-argon", "Messo 3"},
            {"Chat Santai", "gemini-3.5-flash-lite", "Jopplite"},
            {"Buat kode", "gemini-3.8-flash", "Nexys"},
    };

    private void setPill() {
        Project p = curProject();
        String t = "Pilih model";
        if (p != null && p.mode != null) {
            for (String[] m : MODELS) if (m[0].equals(p.mode)) { t = m[2]; break; }
            if ("website".equals(p.key())) {
                t = "Messo 1";
                for (String[] m : MODELS) if (m[1].equals(Api.webModel)) t = m[2];
            }
        }
        btnModel.setText(t + " \u203A");
    }

    private void showModels() {
        final BottomSheetDialog d = new BottomSheetDialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.sheet_model, null, false);
        LinearLayout box = v.findViewById(R.id.mlist);
        Project p = curProject();
        for (String[] m : MODELS) {
            // hanya model untuk jenis project yang sedang dibuka
            if (p != null && p.mode != null && !m[0].equals(p.mode)) continue;
            View row = LayoutInflater.from(this).inflate(R.layout.item_mrow, box, false);
            ((TextView) row.findViewById(R.id.mLabel)).setText(m[2]);
            row.findViewById(R.id.mCode).setVisibility(View.GONE);
            if (p != null && m[0].equals(p.mode)
                    && (!"website".equals(p.key()) || m[1].equals(Api.webModel))) {
                ((MaterialCardView) row.findViewById(R.id.card)).setCardBackgroundColor(
                        Ui.attr(this, com.google.android.material.R.attr.colorSecondaryContainer));
            }
            if ("Buat Website".equals(m[0])) row.findViewById(R.id.card).setOnClickListener(x -> {
                Api.webModel = m[1];
                getSharedPreferences("model", MODE_PRIVATE).edit().putString("web", m[1]).apply();
                setPill();
                d.dismiss();
            });
            box.addView(row);
        }
        v.findViewById(R.id.btnCloseSheet).setOnClickListener(x -> d.dismiss());
        d.setContentView(v);
        d.show();
    }

    // ---------- kirim pesan ----------
    private void saveMsg(final Project p, final Msg m) {
        Bg.run(() -> {
            JSONObject o = new JSONObject();
            o.put("project_id", p.id);
            o.put("role", m.role);
            o.put("content", m.text);
            o.put("mode", m.mode == null ? JSONObject.NULL : m.mode);
            o.put("err", m.err);
            String r = Api.req("POST", "messages?select=id", o.toString(), "return=representation");
            try {
                m.id = new JSONArray(r).getJSONObject(0).optLong("id", 0);
            } catch (Exception ignored) { }
            return true;
        }, ok -> { }, null);
    }

    private void redoAt(Project p, int userIdx) {
        if (userIdx < 0 || userIdx >= p.msgs.size()) return;
        String t = p.msgs.get(userIdx).text;
        truncateFrom(p, userIdx);
        sendText(t);
    }

    /** Hapus pesan mulai dari idx, termasuk di server. */
    private void truncateFrom(final Project p, int idx) {
        if (idx < 0 || idx >= p.msgs.size()) return;
        long first = 0;
        for (int k = idx; k < p.msgs.size() && first == 0; k++) first = p.msgs.get(k).id;
        final long fid = first;
        while (p.msgs.size() > idx) p.msgs.remove(p.msgs.size() - 1);
        chat.set(p.msgs);
        if (fid > 0) Bg.run(() -> {
            Api.req("DELETE", "messages?project_id=eq." + p.id + "&id=gte." + fid, null, null);
            return true;
        }, ok -> { }, null);
        updateView();
    }

    private void send() {
        sendText(etMsg.getText().toString().trim());
    }

    private void sendText(final String t) {
        if (streaming) return;
        final Project p = curProject();
        if (p == null || p.mode == null) return;
        if (t.isEmpty()) return;
        if (Api.profile.optLong("credits", 0) <= 0) {
            Ui.toast(this, "Kredit habis. Tunggu kredit harian atau ganti plan.");
            return;
        }
        etMsg.setText("");
        final String key = p.key();
        Msg u = new Msg("u", t, null);
        p.msgs.add(u);
        saveMsg(p, u);
        final Msg a = new Msg("a", "", key);
        a.live = true;
        a.anim = true;
        a.t0 = System.currentTimeMillis();
        p.msgs.add(a);
        chat.notifyItemRangeInserted(p.msgs.size() - 2, 2);
        scrollEnd();
        streaming = true;
        KeepAlive.start(this);
        btnAct.setEnabled(false);

        final JSONArray arr = new JSONArray();
        try {
            for (Msg m : p.msgs) {
                if (m == a || m.err || m.text.isEmpty()) continue;
                JSONObject o = new JSONObject();
                o.put("r", m.role);
                o.put("t", m.text);
                arr.put(o);
            }
        } catch (Exception ignored) { }

        final StringBuilder buf = new StringBuilder();
        final long[] last = {0};
        final StringBuilder thBuf = new StringBuilder();
        final long[] lastTh = {0};
        Bg.EX.execute(() -> {
            Exception fail = null;
            try {
                Api.chat(key, arr, new Api.StreamCb() {
                    @Override
                    public void thought(String s) {
                        thBuf.append(s);
                        long now = SystemClock.uptimeMillis();
                        if (now - lastTh[0] > 120) {
                            lastTh[0] = now;
                            final String snap = thBuf.toString();
                            Bg.UI.post(() -> {
                                a.thought = snap;
                                chat.notifyItemChanged(p.msgs.indexOf(a));
                            });
                        }
                    }

                    @Override
                    public void text(String s) {
                        if (a.thinkMs == 0) a.thinkMs = Math.max(1, System.currentTimeMillis() - a.t0);
                        buf.append(s);
                        long now = SystemClock.uptimeMillis();
                        if (now - last[0] > 70) {
                            last[0] = now;
                            final String snap = buf.toString();
                            Bg.UI.post(() -> {
                                a.text = snap;
                                chat.notifyItemChanged(p.msgs.indexOf(a));
                                if (curProject() == p) scrollEnd();
                            });
                        }
                    }

                    @Override
                    public void meta(final JSONObject m) {
                        Bg.UI.post(() -> {
                            try {
                                Api.profile.put("credits", m.optLong("credits", 0));
                            } catch (Exception ignored) { }
                            paintProfile();
                            if (m.optBoolean("cut", false)) Ui.toast(MainActivity.this, "Kredit habis, jawaban terpotong");
                        });
                    }
                });
            } catch (Exception e) {
                fail = e;
            }
            final Exception err = fail;
            final String finalText = buf.toString();
            Bg.UI.post(() -> {
                a.live = false;
                if (err != null && finalText.isEmpty()) {
                    a.err = true;
                    a.text = err.getMessage() == null ? "Gagal terhubung ke server." : err.getMessage();
                } else {
                    a.text = finalText;
                    a.thought = thBuf.toString();
                }
                streaming = false;
                KeepAlive.stop(MainActivity.this);
                if (err == null && !finalText.isEmpty() && App.started == 0) notifyDone(p, finalText);
                btnAct.setEnabled(true);
                int idx = p.msgs.indexOf(a);
                if (idx >= 0) chat.notifyItemChanged(idx);
                if (curProject() == p) scrollEnd();
                saveMsg(p, a);
                if (err instanceof ApiEx && ((ApiEx) err).code == 401) handleErr(err);
            });
        });
    }

    private void notifyDone(Project p, String raw) {
        boolean chatMode = "chat".equals(p.key());
        Fmt.Parsed pz = Fmt.parse(raw);
        String plain = chatMode ? pz.hasil : Fmt.plain(pz.hasil);
        plain = plain.replaceAll("\\s+", " ").trim();
        String small = plain.length() > 110 ? plain.substring(0, 110) + "\u2026" : plain;
        if (!chatMode) {
            Fmt.Code c = Fmt.best(Fmt.parse(raw).hasil);
            if (!c.body.isEmpty()) small = "Selesai: " + Fmt.artTitle(p.key(), c);
        }
        String big = plain.length() > 400 ? plain.substring(0, 400) + "\u2026" : plain;
        if (!pz.saran.isEmpty()) big += "\n\nSaran: " + android.text.TextUtils.join(" \u00B7 ", pz.saran);
        Notifier.done(this, chatMode ? p.name + " membalas" : p.name + " selesai", small, big);
    }

    private final Runnable pingLoop = new Runnable() {
        @Override
        public void run() {
            Presence.ping(null);
            Bg.UI.postDelayed(this, 15000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        Bg.UI.post(pingLoop);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Bg.UI.removeCallbacks(pingLoop);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Updater.check(this);
        GlobalWatch.start(this);
    }

    @Override
    public void onBackPressed() {
        if (drawer.isDrawerOpen(Gravity.START)) drawer.closeDrawers();
        else super.onBackPressed();
    }

    // ---------- daftar project di drawer ----------
    private final class ProjAdapter extends RecyclerView.Adapter<ProjAdapter.VH> {
        final class VH extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final TextView name;
            final View edit, del;

            VH(View v) {
                super(v);
                card = v.findViewById(R.id.card);
                name = v.findViewById(R.id.name);
                edit = v.findViewById(R.id.btnEdit);
                del = v.findViewById(R.id.btnDel);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
            return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_project, p, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            Project p = projects.get(pos);
            h.name.setText(p.name);
            h.card.setCardBackgroundColor(pos == cur
                    ? Ui.attr(MainActivity.this, com.google.android.material.R.attr.colorSecondaryContainer)
                    : Color.TRANSPARENT);
            final int i = pos;
            h.card.setOnClickListener(v -> {
                drawer.closeDrawers();
                select(i);
            });
            h.edit.setOnClickListener(v -> rename(projects.get(i)));
            h.del.setOnClickListener(v -> confirmDelete(i));
        }

        @Override
        public int getItemCount() {
            return projects.size();
        }
    }
}
