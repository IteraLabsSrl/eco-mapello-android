package io.iteralabs.ecocalendario;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;
import java.util.TreeMap;

/** One private preferences transaction for the imported file and active selection. */
final class CalendarProfiles {
    private static final String ACTIVE = "_active";
    private static final int LIMIT = 8;
    private final SharedPreferences profiles;

    CalendarProfiles(Context context) {
        this(context.getSharedPreferences("calendar_profiles", Context.MODE_PRIVATE));
    }

    CalendarProfiles(SharedPreferences profiles) { this.profiles = profiles; }

    CalendarFile active() {
        return lookup(profiles.getString(ACTIVE, null));
    }

    CalendarFile lookup(String id) {
        if (id == null) return null;
        try {
            // Some preferences writers indent the closing XML tag after a final LF.
            // Remove only that padding from stored data. External files stay strict.
            String stored = profiles.getString(id, "");
            int end = stored.length();
            while (end > 0 && (stored.charAt(end - 1) == ' ' || stored.charAt(end - 1) == '\t')) end--;
            if (end > 0 && stored.charAt(end - 1) == '\n') stored = stored.substring(0, end);
            CalendarFile file = CalendarFile.parse(stored);
            return file.id().equals(id) ? file : null;
        } catch (IllegalArgumentException ignored) {
            // A damaged download must not prevent startup with the included calendar.
            return null;
        }
    }

    Map<String,String> names() {
        Map<String,String> names = new TreeMap<>();
        for (var entry : profiles.getAll().entrySet()) {
            if (!entry.getKey().equals(ACTIVE) && entry.getValue() instanceof String csv) {
                int end = csv.indexOf('\n');
                String[] header = csv.substring(0, end < 0 ? csv.length() : end).split(";", -1);
                names.put(entry.getKey(), header.length == 5 ? header[2] : "File illeggibile");
            }
        }
        return names;
    }

    // Only commit parsed content, never a document URI or a permanent grant to the provider.
    boolean install(CalendarFile file) {
        if (profiles.getString(file.id(), null) == null && names().size() >= LIMIT)
            throw new IllegalArgumentException("Hai già 8 calendari importati. Rimuovine uno prima di aggiungerne un altro.");
        return update(file.id(), file.csv(), file.id());
    }

    boolean select(String id) {
        if (id != null && lookup(id) == null)
            throw new IllegalArgumentException("Il file salvato non corrisponde al calendario.");
        return update(null, null, id);
    }

    boolean remove(String id) {
        String selected = profiles.getString(ACTIVE, null);
        return update(id, null, id.equals(selected) ? null : selected);
    }

    private boolean update(String key, String value, String selected) {
        String oldSelection = profiles.getString(ACTIVE, null);
        String oldValue = key == null ? null : profiles.getString(key, null);
        SharedPreferences.Editor change = profiles.edit().putString(ACTIVE, selected);
        if (key != null) change.putString(key, value);
        if (change.commit()) return true;
        // A failed commit can still have changed the in-memory copy.
        SharedPreferences.Editor rollback = profiles.edit().putString(ACTIVE, oldSelection);
        if (key != null) rollback.putString(key, oldValue);
        rollback.apply();
        return false;
    }
}
