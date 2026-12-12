package my.id.airlva;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class LoginActivity extends AppCompatActivity {
    private View btn, progress;
    private TextView err;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Api.init(this);
        setContentView(R.layout.activity_login);
        btn = findViewById(R.id.btnLogin);
        progress = findViewById(R.id.progress);
        err = findViewById(R.id.txtErr);
        btn.setOnClickListener(v -> startLogin());
        if (!handle(getIntent())) {
            if (Api.loggedIn()) proceed();
            else showLogin(null);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    private void showLogin(String msg) {
        progress.setVisibility(View.GONE);
        btn.setVisibility(View.VISIBLE);
        if (msg == null) {
            err.setVisibility(View.GONE);
        } else {
            err.setText(msg);
            err.setVisibility(View.VISIBLE);
        }
    }

    private void showBusy() {
        btn.setVisibility(View.GONE);
        err.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
    }

    private boolean handle(Intent i) {
        Uri d = i == null ? null : i.getData();
        if (d == null || !"airlva".equals(d.getScheme())) return false;
        if (Api.handleRedirect(d)) proceed();
        else showLogin("Login gagal. Coba lagi.");
        return true;
    }

    private void startLogin() {
        showBusy();
        Bg.run(() -> {
            Api.config();
            return Api.loginUrl();
        }, url -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            showLogin(null);
        }, e -> showLogin(e.getMessage()));
    }

    private void proceed() {
        showBusy();
        Bg.run(() -> {
            Api.config();
            if (Api.uid.isEmpty()) Api.userInfo();
            Api.ensureProfile(null);
            return Api.profile.optBoolean("plan_chosen", false);
        }, chosen -> {
            startActivity(new Intent(this, chosen ? MainActivity.class : PlanActivity.class));
            finish();
        }, e -> {
            if (e instanceof ApiEx && ((ApiEx) e).code == 401) {
                Api.logout();
                showLogin("Sesi habis. Silakan masuk lagi.");
            } else {
                showLogin(e.getMessage() == null ? "Tidak bisa terhubung. Coba lagi." : e.getMessage());
            }
        });
    }
}
