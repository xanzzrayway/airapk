package my.id.airlva;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.appcompat.app.AppCompatDelegate;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Klien Supabase (login Google, REST, RPC) dan streaming AI lewat https://airlva.my.id/api/chat. */
final class Api {
    static final String SITE = "https://airlva.my.id";

    static String sbUrl = "", anon = "", access = "", refresh = "";
    static String uid = "", name = "", email = "", avatar = "";
    static long expAt = 0;
    static JSONObject profile = new JSONObject();
    private static SharedPreferences sp;

    interface StreamCb {
        void text(String t);
        void thought(String t);

        void meta(JSONObject m);
    }

    static synchronized void init(Context c) {
        if (sp != null) return;
        sp = c.getApplicationContext().getSharedPreferences("airlva", Context.MODE_PRIVATE);
        sbUrl = sp.getString("sb", "");
        anon = sp.getString("anon", "");
        access = sp.getString("a", "");
        refresh = sp.getString("r", "");
        uid = sp.getString("uid", "");
        name = sp.getString("name", "");
        email = sp.getString("email", "");
        avatar = sp.getString("avatar", "");
        expAt = sp.getLong("exp", 0);
    }

    static void save() {
        sp.edit().putString("sb", sbUrl).putString("anon", anon).putString("a", access).putString("r", refresh)
                .putString("uid", uid).putString("name", name).putString("email", email).putString("avatar", avatar)
                .putLong("exp", expAt).apply();
    }

    static boolean loggedIn() { return !refresh.isEmpty(); }

    static int nightMode() { return sp.getInt("night", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM); }

    static void setNight(int m) { sp.edit().putInt("night", m).apply(); }

    static void logout() {
        access = "";
        refresh = "";
        uid = "";
        name = "";
        email = "";
        avatar = "";
        expAt = 0;
        profile = new JSONObject();
        save();
    }

    // ---------- HTTP ----------
    static String read(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    static String errMsg(String s, int code) {
        try {
            JSONObject j = new JSONObject(s);
            String[] keys = {"error", "msg", "message", "error_description"};
            for (String k : keys) {
                String m = j.optString(k, "");
                if (!m.isEmpty()) return m;
            }
        } catch (Exception ignored) { }
        return "Error " + code;
    }

    static String http(String method, String url, String body, String... headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(90000);
        c.setRequestMethod(method);
        for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) {
                o.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = c.getResponseCode();
        String s = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400) throw new ApiEx(code, errMsg(s, code));
        return s;
    }

    static void upload(String path, byte[] data, String type) throws Exception {
        config();
        ensureToken();
        HttpURLConnection c = (HttpURLConnection) new URL(sbUrl + "/storage/v1/object/" + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(90000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("apikey", anon);
        c.setRequestProperty("Authorization", "Bearer " + access);
        c.setRequestProperty("Content-Type", type);
        try (OutputStream o = c.getOutputStream()) {
            o.write(data);
        }
        int code = c.getResponseCode();
        if (code >= 400) throw new ApiEx(code, errMsg(read(c.getErrorStream()), code));
        c.disconnect();
    }

    /** Benar hanya kalau database sendiri yang bilang akun ini admin (kolom is_admin di profiles). */
    static boolean isAdmin() throws Exception {
        if (uid == null || uid.isEmpty()) return false;
        JSONArray a = list("profiles?select=is_admin&id=eq." + uid);
        return a.length() > 0 && a.getJSONObject(0).optBoolean("is_admin", false);
    }

    /** Jadikan akun ini admin lewat Cloudflare: kunci setup dicocokkan di server (/api/admin-claim). */
    static void claimAdmin(String key) throws Exception {
        ensureToken();
        HttpURLConnection c = (HttpURLConnection) new URL(SITE + "/api/admin-claim").openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "Bearer " + access);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) {
            o.write(new JSONObject().put("key", key).toString().getBytes("UTF-8"));
        }
        int code = c.getResponseCode();
        if (code >= 400) throw new ApiEx(code, errMsg(read(c.getErrorStream()), code));
        c.disconnect();
    }

    static void config() throws Exception {
        if (!sbUrl.isEmpty() && !anon.isEmpty()) return;
        JSONObject j = new JSONObject(http("GET", SITE + "/api/config", null));
        sbUrl = j.optString("url");
        anon = j.optString("anonKey");
        if (sbUrl.isEmpty() || anon.isEmpty()) throw new ApiEx(0, "Server belum dikonfigurasi.");
        save();
    }

    // ---------- Auth ----------
    static String loginUrl() {
        try {
            return sbUrl + "/auth/v1/authorize?provider=google&redirect_to=" + URLEncoder.encode("airlva://auth", "UTF-8");
        } catch (Exception e) {
            return sbUrl + "/auth/v1/authorize?provider=google&redirect_to=airlva%3A%2F%2Fauth";
        }
    }

    /** airlva://auth#access_token=...&refresh_token=...&expires_in=... */
    static boolean handleRedirect(Uri u) {
        String f = u.getEncodedFragment();
        if (f == null) return false;
        String at = "", rt = "";
        long ex = 3600;
        for (String kv : f.split("&")) {
            int i = kv.indexOf('=');
            if (i < 0) continue;
            String k = Uri.decode(kv.substring(0, i)), v = Uri.decode(kv.substring(i + 1));
            if (k.equals("access_token")) at = v;
            else if (k.equals("refresh_token")) rt = v;
            else if (k.equals("expires_in")) {
                try { ex = Long.parseLong(v); } catch (Exception ignored) { }
            }
        }
        if (at.isEmpty() || rt.isEmpty()) return false;
        access = at;
        refresh = rt;
        expAt = System.currentTimeMillis() / 1000 + ex;
        uid = "";
        save();
        return true;
    }

    static void userInfo() throws Exception {
        config();
        JSONObject j = new JSONObject(http("GET", sbUrl + "/auth/v1/user", null, "apikey", anon, "Authorization", "Bearer " + access));
        uid = j.getString("id");
        email = j.optString("email", "");
        JSONObject m = j.optJSONObject("user_metadata");
        if (m != null) {
            String n = m.optString("full_name", "");
            if (n.isEmpty()) n = m.optString("name", "");
            if (!n.isEmpty()) name = n;
            String a = m.optString("avatar_url", "");
            if (a.isEmpty()) a = m.optString("picture", "");
            avatar = a;
        }
        if (name.isEmpty()) name = email.contains("@") ? email.substring(0, email.indexOf('@')) : "Pengguna";
        save();
    }

    static synchronized boolean refreshTok() {
        try {
            config();
            String r = http("POST", sbUrl + "/auth/v1/token?grant_type=refresh_token",
                    "{\"refresh_token\":\"" + refresh + "\"}", "apikey", anon);
            JSONObject j = new JSONObject(r);
            access = j.getString("access_token");
            refresh = j.optString("refresh_token", refresh);
            expAt = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600);
            save();
            return true;
        } catch (ApiEx e) {
            if (e.code == 400 || e.code == 401) logout();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    static void ensureToken() throws Exception {
        if (refresh.isEmpty()) throw new ApiEx(401, "Sesi habis. Silakan masuk lagi.");
        if (access.isEmpty() || System.currentTimeMillis() / 1000 > expAt - 60) {
            if (!refreshTok()) throw new ApiEx(401, "Sesi habis. Silakan masuk lagi.");
        }
    }

    // ---------- REST / RPC ----------
    private static String rawRest(String method, String path, String body, String prefer) throws IOException {
        String[] h = prefer == null
                ? new String[]{"apikey", anon, "Authorization", "Bearer " + access}
                : new String[]{"apikey", anon, "Authorization", "Bearer " + access, "Prefer", prefer};
        return http(method, sbUrl + "/rest/v1/" + path, body, h);
    }

    static String req(String method, String path, String body, String prefer) throws Exception {
        config();
        ensureToken();
        try {
            return rawRest(method, path, body, prefer);
        } catch (ApiEx e) {
            if (e.code == 401 && refreshTok()) return rawRest(method, path, body, prefer);
            throw e;
        }
    }

    static JSONArray list(String path) throws Exception {
        return new JSONArray(req("GET", path, null, null));
    }

    static String rpc(String fn, String args) throws Exception {
        return req("POST", "rpc/" + fn, args, null);
    }

    static void ensureProfile(String plan) throws Exception {
        String args = plan == null ? "{}" : "{\"p_plan\":\"" + plan + "\"}";
        profile = new JSONObject(rpc("ensure_profile", args));
        String n = profile.optString("name", "");
        if (!n.isEmpty()) name = n;
        String a = profile.optString("avatar", "");
        if (!a.isEmpty() && !"null".equals(a)) avatar = a;
        String m = profile.optString("email", "");
        if (!m.isEmpty()) email = m;
        save();
    }

    // ---------- Chat AI (SSE) ----------
    static String webModel = "gemini-3.5-flash"; // pilihan untuk Buat Website

    static void chat(String mode, JSONArray msgs, StreamCb cb) throws Exception {
        config();
        ensureToken();
        JSONObject b = new JSONObject();
        b.put("mode", mode);
        if ("website".equals(mode)) b.put("model", webModel);
        b.put("messages", msgs);
        HttpURLConnection c = (HttpURLConnection) new URL(SITE + "/api/chat").openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(120000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + access);
        try (OutputStream o = c.getOutputStream()) {
            o.write(b.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        if (code != 200) {
            String s = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
            c.disconnect();
            throw new ApiEx(code, errMsg(s, code));
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        String line;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (!line.startsWith("data:")) continue;
            String d = line.substring(5).trim();
            if (d.isEmpty() || d.equals("[DONE]")) continue;
            try {
                JSONObject j = new JSONObject(d);
                JSONObject meta = j.optJSONObject("airlva");
                if (meta != null) {
                    cb.meta(meta);
                    continue;
                }
                JSONArray cands = j.optJSONArray("candidates");
                if (cands == null || cands.length() == 0) continue;
                JSONObject content = cands.getJSONObject(0).optJSONObject("content");
                if (content == null) continue;
                JSONArray parts = content.optJSONArray("parts");
                if (parts == null) continue;
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.getJSONObject(i);
                    String t = part.optString("text", "");
                    if (t.isEmpty()) continue;
                    if (part.optBoolean("thought", false)) cb.thought(t);
                    else cb.text(t);
                }
            } catch (Exception ignored) { }
        }
        br.close();
        c.disconnect();
    }
}
