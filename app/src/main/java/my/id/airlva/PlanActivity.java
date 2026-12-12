package my.id.airlva;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

public class PlanActivity extends AppCompatActivity {
    private MaterialCardView free, pro;
    private String plan = "free";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_plan);
        free = findViewById(R.id.cardFree);
        pro = findViewById(R.id.cardPro);
        ((TextView) findViewById(R.id.freeInfo)).setText("Kredit awal 1.000\nTambahan 500 kredit setiap hari");
        ((TextView) findViewById(R.id.proInfo)).setText("Kredit awal 5.000\nTambahan 1.000 kredit setiap hari");
        free.setOnClickListener(v -> select("free"));
        pro.setOnClickListener(v -> select("pro"));
        select("free");
        findViewById(R.id.btnPlanGo).setOnClickListener(v -> go());
    }

    private void paint(MaterialCardView c, boolean on) {
        c.setStrokeWidth(on ? 6 : 3);
        c.setStrokeColor(on ? Ui.attr(this, androidx.appcompat.R.attr.colorPrimary)
                : Ui.attr(this, com.google.android.material.R.attr.colorOutlineVariant));
        c.setCardBackgroundColor(on ? Ui.attr(this, com.google.android.material.R.attr.colorPrimaryContainer)
                : Ui.attr(this, com.google.android.material.R.attr.colorSurface));
    }

    private void select(String p) {
        plan = p;
        paint(free, p.equals("free"));
        paint(pro, p.equals("pro"));
    }

    private void go() {
        findViewById(R.id.btnPlanGo).setEnabled(false);
        final String chosen = plan;
        Bg.run(() -> {
            Api.ensureProfile(chosen);
            return true;
        }, ok -> {
            startActivity(new Intent(this, MainActivity.class));
            finish();
        }, e -> {
            findViewById(R.id.btnPlanGo).setEnabled(true);
            Ui.toast(this, e.getMessage() == null ? "Gagal menyimpan plan" : e.getMessage());
        });
    }
}
