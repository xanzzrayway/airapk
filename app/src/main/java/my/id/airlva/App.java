package my.id.airlva;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;


public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Api.init(this);
        AppCompatDelegate.setDefaultNightMode(Api.nightMode());
    }
}
