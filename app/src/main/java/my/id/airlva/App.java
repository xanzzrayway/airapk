package my.id.airlva;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.color.DynamicColors;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Api.init(this);
        // Android 12+: warna dinamis dari wallpaper (Material You). Di bawahnya: palet wine red + krem.
        DynamicColors.applyToActivitiesIfAvailable(this);
        AppCompatDelegate.setDefaultNightMode(Api.nightMode());
    }
}
