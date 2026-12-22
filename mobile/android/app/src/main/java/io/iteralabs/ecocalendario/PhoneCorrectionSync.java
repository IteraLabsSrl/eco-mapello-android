package io.iteralabs.ecocalendario;

import android.content.Context;

/** This distribution is independent of Google Play services. */
final class PhoneCorrectionSync {
    static final String IMPORT_NOTE = "Il calendario importato resta su questo dispositivo.";
    static final String SAVE_NOTE = "La correzione resta su questo dispositivo e aggiorna i promemoria locali.";
    static final String RESTORE_NOTE = "Il ripristino vale solo su questo dispositivo.";

    private PhoneCorrectionSync() {}

    static void publish(Context context) {
        // Widget and reminders read the same local calendar. No paired watch in this edition.
    }
}
