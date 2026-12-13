package my.id.airlva;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageDecoder;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;
import androidx.appcompat.app.AlertDialog;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;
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
        findViewById(R.id.btnPlus).setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
            startActivityForResult(i, 1);
        });
        findViewById(R.id.btnMic).setOnClickListener(v -> record());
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

    // ---------- foto ----------
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 1 || res != RESULT_OK || data == null || data.getData() == null || sending) return;
        final Uri uri = data.getData();
        final String cap = etMsg.getText().toString().trim();
        final long rid = replyId;
        sending = true;
        Ui.toast(this, "Mengirim foto...");
        Bg.run(() -> {
            // ImageDecoder (Android 9+) ikut memutar foto sesuai EXIF
            Bitmap b;
            if (Build.VERSION.SDK_INT >= 28) {
                b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (d, info, src) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int big = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    if (big > 1280) d.setTargetSize(info.getSize().getWidth() * 1280 / big, info.getSize().getHeight() * 1280 / big);
                });
            } else {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 3;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    b = BitmapFactory.decodeStream(in, null, o);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 82, out);
            String path = Api.uid + "/" + System.currentTimeMillis() + "_" + b.getWidth() + "x" + b.getHeight() + ".jpg";
            Api.upload("global-images/" + path, out.toByteArray(), "image/jpeg");
            return post("image", cap.isEmpty() ? "Foto" : cap, path, null, rid);
        }, this::sent, e -> failed("Gagal mengirim foto"));
    }

    private JSONArray post(String kind, String content, String meta, JSONObject payload, long rid) throws Exception {
        JSONObject o = new JSONObject();
        o.put("kind", kind);
        o.put("content", content);
        o.put("meta", meta);
        if (payload != null) o.put("payload", payload);
        if (rid > 0) o.put("reply_to", rid);
        return new JSONArray(Api.req("POST", "global_messages?select=" + COLS, o.toString(), "return=representation"));
    }

    private void sent(JSONArray a) {
        sending = false;
        etMsg.setText("");
        setReply(null);
        add(a);
        scrollEnd();
    }

    private void failed(String text) {
        sending = false;
        Ui.toast(this, text);
    }

    // ---------- pesan suara ----------
    private MediaRecorder rec;
    private MediaPlayer player;
    private File recFile;
    private long recStart;
    private AlertDialog recDialog;
    private final Runnable recLimit = () -> stopRecord(true);

    private void record() {
        if (rec != null || sending) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return;
        }
        try {
            recFile = new File(getCacheDir(), "vn.m4a");
            rec = new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioEncodingBitRate(24000);
            rec.setAudioSamplingRate(22050);
            rec.setOutputFile(recFile.getAbsolutePath());
            rec.prepare();
            rec.start();
        } catch (Exception e) {
            rec.release();
            rec = null;
            Ui.toast(this, "Gagal merekam");
            return;
        }
        recStart = System.currentTimeMillis();
        recDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Merekam... (maks. 60 detik)")
                .setCancelable(false)
                .setPositiveButton("Kirim", (d, w) -> stopRecord(true))
                .setNegativeButton("Batal", (d, w) -> stopRecord(false))
                .show();
        Bg.UI.postDelayed(recLimit, 60000);
    }

    private void stopRecord(boolean send) {
        if (rec == null) return;
        Bg.UI.removeCallbacks(recLimit);
        recDialog.dismiss();
        try {
            rec.stop();
        } catch (Exception e) {
            send = false;
        }
        rec.release();
        rec = null;
        if (!send) return;
        final int secs = (int) Math.max(1, Math.min(60, (System.currentTimeMillis() - recStart) / 1000));
        final long rid = replyId;
        sending = true;
        Bg.run(() -> {
            byte[] data = Files.readAllBytes(recFile.toPath());
            JSONObject p = new JSONObject();
            p.put("a", "data:audio/mp4;base64," + Base64.encodeToString(data, Base64.NO_WRAP));
            p.put("d", secs);
            return post("voice", "Pesan suara", String.format(Locale.US, "%d:%02d", secs / 60, secs % 60), p, rid);
        }, this::sent, e -> failed("Gagal mengirim suara"));
    }

    private void play(final long id) {
        Ui.toast(this, "Memutar...");
        Bg.run(() -> {
            String a = Api.list("global_messages?select=payload&id=eq." + id).getJSONObject(0).getJSONObject("payload").getString("a");
            File f = new File(getCacheDir(), "play_" + id);
            Files.write(f.toPath(), Base64.decode(a.substring(a.indexOf(',') + 1), Base64.DEFAULT));
            return f;
        }, f -> {
            try {
                if (player != null) player.release();
                player = new MediaPlayer();
                player.setDataSource(f.getAbsolutePath());
                player.prepare();
                player.start();
            } catch (Exception e) {
                Ui.toast(this, "Gagal memutar");
            }
        }, e -> Ui.toast(this, "Gagal memutar"));
    }

    @Override
    protected void onStop() {
        stopRecord(false);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onStop();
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
                    shown = "\u25B6  Pesan suara " + m.optString("meta", "");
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
            h.txt.setTextIsSelectable(false);
            View.OnClickListener tap = "voice".equals(kind) ? v -> play(m.optLong("id")) : null;
            h.bubble.setOnClickListener(tap);
            h.txt.setOnClickListener(tap);
            h.txt.setClickable(tap != null);
            h.txt.setOnLongClickListener(v -> {
                actions(m);
                return true;
            });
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
