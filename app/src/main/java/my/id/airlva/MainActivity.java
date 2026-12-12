package my.id.airlva;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private static final String HOME = "https://airlva.my.id/";
    private static final int REQ_FILE = 11;
    private static final int REQ_AUDIO = 12;

    private WebView web;
    private ValueCallback<Uri[]> fileCb;
    private PermissionRequest pendingPerm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#FFF8F2"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " AirLvaApp/1.0");

        web.addJavascriptInterface(new Bridge(), "AirLvaApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                Uri u = r.getUrl();
                String sc = u.getScheme();
                if ("airlva".equals(sc)) { handleAuth(u); return true; }
                String h = u.getHost();
                if (h != null && (h.equals("airlva.my.id") || h.endsWith(".airlva.my.id") || h.equals("airlva.pages.dev"))) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest req) {
                runOnUiThread(() -> {
                    boolean audio = false;
                    for (String r : req.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio = true;
                    if (!audio) { req.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        pendingPerm = req;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
                    }
                });
            }
        });

        Uri d = getIntent() != null ? getIntent().getData() : null;
        if (b != null) web.restoreState(b);
        else if (d != null && "airlva".equals(d.getScheme())) handleAuth(d);
        else web.loadUrl(HOME);
    }

    // hasil login Google: airlva://auth#access_token=... dimuat ke situs supaya sesi terbaca
    private void handleAuth(Uri u) {
        String f = u.getEncodedFragment();
        web.loadUrl(HOME + "?app=login" + (f != null ? "#" + f : ""));
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        Uri d = i.getData();
        if (d != null && "airlva".equals(d.getScheme())) handleAuth(d);
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        web.saveState(o);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_AUDIO && pendingPerm != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPerm.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            } else {
                pendingPerm.deny();
            }
            pendingPerm = null;
        }
    }

    // tombol kembali: tutup panel/viewer yang terbuka dulu, baru keluar
    @Override
    public void onBackPressed() {
        String js = "(function(){var o=document.querySelector('.ov.on');if(o){o.click();return true}"
                + "var v=document.querySelectorAll('.art-view.on');if(v.length){var b=v[v.length-1].querySelector('.avh .ib');if(b){b.click();return true}}"
                + "return false})()";
        web.evaluateJavascript(js, val -> {
            if ("true".equals(val)) return;
            moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) { web.removeJavascriptInterface("AirLvaApp"); web.destroy(); }
        super.onDestroy();
    }

    private class Bridge {
        // buka URL login Supabase/Google di browser (hanya https ke *.supabase.co)
        @JavascriptInterface
        public void openAuth(String url) {
            try {
                Uri u = Uri.parse(url);
                String h = u.getHost();
                if (!"https".equals(u.getScheme()) || h == null || !h.endsWith(".supabase.co")) return;
                runOnUiThread(() -> startActivity(new Intent(Intent.ACTION_VIEW, u)));
            } catch (Exception ignored) { }
        }

        // samakan warna status bar & navigation bar dengan tema situs
        @JavascriptInterface
        public void setBars(final String color, final boolean dark) {
            runOnUiThread(() -> {
                try {
                    int c = Color.parseColor(color);
                    Window w = getWindow();
                    w.setStatusBarColor(c);
                    w.setNavigationBarColor(c);
                    web.setBackgroundColor(c);
                    int f = w.getDecorView().getSystemUiVisibility();
                    if (dark) f &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                    else f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    w.getDecorView().setSystemUiVisibility(f);
                } catch (Exception ignored) { }
            });
        }
    }
}
