package my.id.airlva;

import java.nio.charset.StandardCharsets;
import java.io.OutputStream;
import android.net.Uri;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import org.json.JSONArray;
import org.json.JSONObject;

/** Melihat hasil AI / kode: tab Preview (jika HTML) dan tab Kode. */
public class ArtifactActivity extends AppCompatActivity {
    private WebView web;
    private View codeScroll;
    private MaterialButton btnLike;
    private boolean liked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_artifact);
        ((TextView) findViewById(R.id.topTitle)).setText(Hold.title);
        MaterialButton back = findViewById(R.id.btnMenu);
        back.setIcon(getDrawable(R.drawable.ic_back));
        back.setOnClickListener(v -> finish());
        findViewById(R.id.btnCredits).setVisibility(View.GONE);
        findViewById(R.id.btnCopy).setVisibility(View.VISIBLE);

        web = findViewById(R.id.web);
        codeScroll = findViewById(R.id.codeScroll);
        ((TextView) findViewById(R.id.codeTxt)).setText(Hold.code);
        TextView desc = findViewById(R.id.desc);
        if (Hold.desc != null && !Hold.desc.isEmpty()) {
            desc.setText(Hold.desc);
            desc.setVisibility(View.VISIBLE);
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new WebChromeClient()); // alert, confirm, prompt
        web.setWebViewClient(new WebViewClient());
        web.loadDataWithBaseURL("https://preview.airlva.invalid/", Hold.code, "text/html", "UTF-8", null);

        MaterialButtonToggleGroup tabs = findViewById(R.id.tabs);
        tabs.addOnButtonCheckedListener((g, id, checked) -> {
            if (checked) show(id == R.id.tabPreview);
        });
        if (Hold.runnable) {
            tabs.check(R.id.tabPreview);
        } else {
            findViewById(R.id.tabPreview).setVisibility(View.GONE);
            tabs.check(R.id.tabCode);
        }

        findViewById(R.id.btnDownload).setVisibility(View.VISIBLE);
        findViewById(R.id.btnDownload).setOnClickListener(v -> {
            String l = Hold.lang == null ? "" : Hold.lang;
            String ext = "html", mime = "text/html";
            if (l.equals("css")) { ext = "css"; mime = "text/css"; }
            else if (l.startsWith("js") || l.equals("javascript")) { ext = "js"; mime = "text/javascript"; }
            else if (l.equals("json")) { ext = "json"; mime = "application/json"; }
            else if (l.startsWith("py")) { ext = "py"; mime = "text/x-python"; }
            else if (!l.isEmpty() && !l.equals("html") && !l.equals("htm")) { ext = l.replaceAll("[^a-z0-9]", ""); if (ext.isEmpty()) ext = "txt"; mime = "text/plain"; }
            String base = (Hold.title == null ? "kode" : Hold.title).replaceAll("[^A-Za-z0-9 _-]", "").trim().replace(' ', '_');
            if (base.isEmpty()) base = "kode";
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(mime).putExtra(Intent.EXTRA_TITLE, base + "." + ext);
            startActivityForResult(i, 7);
        });
        findViewById(R.id.btnCopy).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("kode", Hold.code));
            Ui.toast(this, "Kode disalin");
        });

        btnLike = findViewById(R.id.btnLike);
        if (Hold.codeId > 0) {
            liked = Hold.liked;
            paintLike();
            btnLike.setVisibility(View.VISIBLE);
            btnLike.setOnClickListener(v -> toggleLike());
        }
    }

    private void show(boolean preview) {
        web.setVisibility(preview ? View.VISIBLE : View.GONE);
        codeScroll.setVisibility(preview ? View.GONE : View.VISIBLE);
    }

    private void paintLike() {
        btnLike.setIcon(getDrawable(liked ? R.drawable.ic_heart : R.drawable.ic_heart_o));
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7 || res != RESULT_OK || data == null || data.getData() == null) return;
        try (OutputStream o = getContentResolver().openOutputStream(data.getData())) {
            o.write(Hold.code.getBytes(StandardCharsets.UTF_8));
            Ui.toast(this, "File tersimpan");
        } catch (Exception e) {
            Ui.toast(this, "Gagal menyimpan file");
        }
    }

    private void toggleLike() {
        final long id = Hold.codeId;
        btnLike.setEnabled(false);
        Bg.run(() -> {
            JSONArray a = new JSONArray(Api.rpc("toggle_like", "{\"p_code\":" + id + "}"));
            JSONObject o = a.getJSONObject(0);
            return o.optBoolean("is_liked");
        }, r -> {
            liked = r;
            Hold.liked = r;
            paintLike();
            btnLike.setEnabled(true);
        }, e -> {
            btnLike.setEnabled(true);
            Ui.toast(this, "Gagal menyukai kode");
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
