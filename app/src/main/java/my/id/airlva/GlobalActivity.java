package my.id.airlva;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chat Global: semua pengguna AirLva (polling tiap 3 detik). */
public class GlobalActivity extends AppCompatActivity {
    private static final String COLS = "id,user_id,name,avatar,kind,content,meta,reply_to,reply_name,reply_text,created_at";

    private RecyclerView list;
    private EditText etMsg;
    private MaterialButton btnAct;
    private View replyBar;
    private TextView replyTxt;
    private final List<JSONObject> items = new ArrayList<>();
    private final Map<String, Bitmap> cache = new HashMap<>();
    private GAdapter adapter;
    private long lastId = 0, replyId = 0;
    private boolean polling = false, resumed = false, sending = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        setContentView(R.layout.activity_global);
        MaterialButton menu = findViewById(R.id.btnMenu);
        menu.setIcon(getDrawable(R.drawable.ic_back));
        menu.setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.topTitle)).setText("Chat Global");
        ((TextView) findViewById(R.id.btnCredits)).setText(Fmt.num(Api.profile.optLong("credits", 0)));
        ((TextView) findViewById(R.id.btnModel)).setText("Global");
        View.OnClickListener soon = v -> Ui.toast(this, "Foto, suara, dan bagikan project/kode ada di situs AirLva");
        findViewById(R.id.btnPlus).setOnClickListener(soon);
        findViewById(R.id.btnMic).setOnClickListener(soon);
        list = findViewById(R.id.list);
        etMsg = findViewById(R.id.etMsg);
        replyBar = findViewById(R.id.replyBar);
        replyTxt = findViewById(R.id.replyTxt);
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        list.setLayoutManager(lm);
        adapter = new GAdapter();
        list.setAdapter(adapter);
        btnAct = findViewById(R.id.btnAct);
        btnAct.setOnClickListener(v -> send());
        etMsg.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b2, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b2, int d) { updateAct(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        updateAct();
        findViewById(R.id.replyCancel).setOnClickListener(v -> setReply(null));

        Bg.run(() -> Api.list("global_messages?select=" + COLS + "&order=id.desc&limit=100"), arr -> {
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) items.add(o);
            }
            if (!items.isEmpty()) lastId = items.get(items.size() - 1).optLong("id");
            adapter.notifyDataSetChanged();
            scrollEnd();
        }, e -> Ui.toast(this, e.getMessage() == null ? "Gagal memuat Chat Global" : e.getMessage()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Bg.UI.postDelayed(tick, 3000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        Bg.UI.removeCallbacks(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            poll();
            Bg.UI.postDelayed(this, 3000);
        }
    };

    private void poll() {
        if (polling || lastId == 0) return;
        polling = true;
        final long after = lastId;
        Bg.run(() -> Api.list("global_messages?select=" + COLS + "&id=gt." + after + "&order=id.asc"), arr -> {
            polling = false;
            add(arr);
        }, e -> polling = false);
    }

    private void add(JSONArray arr) {
        boolean atEnd = !list.canScrollVertically(1);
        boolean any = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            long id = o.optLong("id");
            if (id <= lastId) continue;
            items.add(o);
            lastId = id;
            any = true;
        }
        if (any) {
            adapter.notifyDataSetChanged();
            if (atEnd) scrollEnd();
        }
    }

    private void updateAct() {
        boolean has = !etMsg.getText().toString().trim().isEmpty();
        btnAct.setIcon(getDrawable(has ? R.drawable.ic_send : R.drawable.ic_wave));
    }

    private void scrollEnd() {
        if (!items.isEmpty()) list.scrollToPosition(items.size() - 1);
    }

    private void setReply(JSONObject m) {
        if (m == null) {
            replyId = 0;
            replyBar.setVisibility(View.GONE);
            return;
        }
        replyId = m.optLong("id");
        replyTxt.setText("Membalas " + m.optString("name", "Pengguna") + "\n" + snippet(m));
        replyBar.setVisibility(View.VISIBLE);
        etMsg.requestFocus();
    }

    private static String snippet(JSONObject m) {
        String k = m.optString("kind", "text"), c = m.optString("content", "");
        String s;
        switch (k) {
            case "project": s = "Project: " + c; break;
            case "code": s = "Kode: " + c; break;
            case "voice": s = "Pesan suara"; break;
            case "image": s = "Foto"; break;
            default: s = c;
        }
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    private void send() {
        if (sending) return;
        final String t = etMsg.getText().toString().trim();
        if (t.isEmpty()) return;
        sending = true;
        final long rid = replyId;
        Bg.run(() -> {
            JSONObject o = new JSONObject();
            o.put("content", t);
            o.put("kind", "text");
            if (rid > 0) o.put("reply_to", rid);
            JSONArray a = new JSONArray(Api.req("POST", "global_messages?select=" + COLS, o.toString(), "return=representation"));
            return a;
        }, arr -> {
            sending = false;
            etMsg.setText("");
            setReply(null);
            add(arr);
            scrollEnd();
        }, e -> {
            sending = false;
            Ui.toast(this, "Gagal mengirim");
        });
    }

    private void actions(final JSONObject m) {
        final boolean mine = Api.uid.equals(m.optString("user_id"));
        String[] opts = mine ? new String[]{"Balas", "Hapus"} : new String[]{"Balas"};
        new MaterialAlertDialogBuilder(this)
                .setItems(opts, (d, which) -> {
                    if (which == 0) setReply(m);
                    else deleteMsg(m);
                })
                .show();
    }

    private void deleteMsg(final JSONObject m) {
        final long id = m.optLong("id");
        Bg.run(() -> {
            Api.req("DELETE", "global_messages?id=eq." + id, null, null);
            return true;
        }, ok -> {
            items.remove(m);
            adapter.notifyDataSetChanged();
        }, e -> Ui.toast(this, "Gagal menghapus"));
    }

    private void loadImage(final String url, final ImageView iv) {
        iv.setTag(url);
        Bitmap c = cache.get(url);
        if (c != null) {
            iv.setImageBitmap(c);
            return;
        }
        iv.setImageDrawable(null);
        Bg.run(() -> {
            try (InputStream in = new URL(url).openStream()) {
                return BitmapFactory.decodeStream(in);
            }
        }, bmp -> {
            if (bmp == null) return;
            cache.put(url, bmp);
            if (url.equals(iv.getTag())) iv.setImageBitmap(bmp);
        }, null);
    }

    private final class GAdapter extends RecyclerView.Adapter<GAdapter.VH> {
        final class VH extends RecyclerView.ViewHolder {
            final LinearLayout root, col;
            final TextView avatar, name, reply, txt, time;
            final ImageView img;
            final MaterialCardView bubble;

            VH(View v) {
                super(v);
                root = v.findViewById(R.id.root);
                col = v.findViewById(R.id.col);
                avatar = v.findViewById(R.id.avatar);
                name = v.findViewById(R.id.name);
                reply = v.findViewById(R.id.reply);
                txt = v.findViewById(R.id.txt);
                time = v.findViewById(R.id.time);
                img = v.findViewById(R.id.img);
                bubble = v.findViewById(R.id.bubble);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
            return new VH(LayoutInflater.from(p.getContext()).inflate(R.layout.item_gmsg, p, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            final JSONObject m = items.get(pos);
            boolean mine = Api.uid.equals(m.optString("user_id"));
            h.root.setGravity(mine ? Gravity.END : Gravity.START);
            int side = (int) (48 * getResources().getDisplayMetrics().density);
            h.root.setPadding(mine ? side : 0, h.root.getPaddingTop(), mine ? 0 : side, h.root.getPaddingBottom());
            h.avatar.setVisibility(mine ? View.GONE : View.VISIBLE);
            h.avatar.setText(Fmt.initial(m.optString("name", "?")));
            h.name.setVisibility(mine ? View.GONE : View.VISIBLE);
            h.name.setText(m.optString("name", "Pengguna"));
            h.bubble.setCardBackgroundColor(Ui.attr(GlobalActivity.this, mine
                    ? com.google.android.material.R.attr.colorPrimaryContainer
                    : com.google.android.material.R.attr.colorSurfaceContainerHigh));
            float big = 20 * getResources().getDisplayMetrics().density, small = 6 * getResources().getDisplayMetrics().density;
            h.bubble.setShapeAppearanceModel(h.bubble.getShapeAppearanceModel().toBuilder()
                    .setTopLeftCornerSize(big).setTopRightCornerSize(big)
                    .setBottomLeftCornerSize(mine ? big : small).setBottomRightCornerSize(mine ? small : big).build());
            int tc = Ui.attr(GlobalActivity.this, mine
                    ? com.google.android.material.R.attr.colorOnPrimaryContainer
                    : com.google.android.material.R.attr.colorOnSurface);
            h.txt.setTextColor(tc);
            h.reply.setTextColor(tc);
            h.time.setTextColor(tc);

            String rt = m.optString("reply_text", "");
            if (m.isNull("reply_to") || rt.isEmpty()) {
                h.reply.setVisibility(View.GONE);
            } else {
                h.reply.setVisibility(View.VISIBLE);
                h.reply.setText(m.optString("reply_name", "") + ": " + rt);
            }

            String kind = m.optString("kind", "text"), c = m.optString("content", "");
            h.img.setVisibility(View.GONE);
            String shown;
            switch (kind) {
                case "image":
                    shown = "Foto".equals(c) ? "" : c;
                    String meta = m.optString("meta", "");
                    if (!meta.isEmpty()) {
                        h.img.setVisibility(View.VISIBLE);
                        loadImage(Api.sbUrl + "/storage/v1/object/public/global-images/" + meta, h.img);
                    }
                    break;
                case "voice":
                    shown = "Pesan suara (dengarkan di situs AirLva)";
                    break;
                case "project":
                    shown = "Project: " + c;
                    break;
                case "code":
                    shown = "Kode: " + c;
                    break;
                default:
                    shown = c;
            }
            h.txt.setText(shown);
            h.txt.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
            h.time.setText(Fmt.hhmm(m.optString("created_at", "")));
            h.bubble.setOnLongClickListener(v -> {
                actions(m);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
