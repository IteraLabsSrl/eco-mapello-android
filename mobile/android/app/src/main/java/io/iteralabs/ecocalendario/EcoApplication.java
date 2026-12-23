package io.iteralabs.ecocalendario;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** Only update the launcher once the last visible activity has stopped. */
public final class EcoApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private int visible;
    private final java.util.concurrent.ExecutorService renewal = java.util.concurrent.Executors.newSingleThreadExecutor();
    @Override public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }
    @Override public void onActivityStarted(Activity a) {
        if (visible++ == 0) {
            WasteWidget.refresh(this);
            renewal.execute(() -> io.iteralabs.ecoacireale.Reminders.renew(this,false));
        }
    }
    @Override public void onActivityStopped(Activity a) {
        if (--visible == 0 && !a.isChangingConfigurations() && Towns.prefs(this).contains("city")) {
            Towns.applyIcon(this);
        }
    }
    @Override public void onActivityCreated(Activity a, Bundle state) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
    @Override public void onActivityDestroyed(Activity a) {
        if (a instanceof MainActivity || a instanceof AcirealeActivity) TownPicker.close(a);
    }
}
