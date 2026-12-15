package my.id.airlva;

import android.os.Bundle;
import android.app.Activity;
import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;


public class App extends Application {
    static int started; // jumlah layar yang terlihat; 0 = aplikasi di latar
    @Override
    public void onCreate() {
        super.onCreate();
        Api.init(this);
        Notifier.channels(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            public void onActivityStarted(Activity a) { started++; }
            public void onActivityStopped(Activity a) { started--; }
            public void onActivityCreated(Activity a, Bundle b) { }
            public void onActivityResumed(Activity a) { }
            public void onActivityPaused(Activity a) { }
            public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            public void onActivityDestroyed(Activity a) { }
        });
        AppCompatDelegate.setDefaultNightMode(Api.nightMode());
    }
}
