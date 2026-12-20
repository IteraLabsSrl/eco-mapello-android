package io.iteralabs.ecocalendario;

import android.content.Context;
import android.content.res.Configuration;

final class ReadableMode {
    private static final String PREFERENCES = "display";
    private static final String KEY = "large_text";

    private ReadableMode() {}

    static boolean enabled(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY, false);
    }

    static void set(Context context, boolean enabled) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply();
    }

    static Context apply(Context context) {
        if (!enabled(context)) return context;
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.fontScale = Math.max(configuration.fontScale, 1.35f);
        return context.createConfigurationContext(configuration);
    }
}
