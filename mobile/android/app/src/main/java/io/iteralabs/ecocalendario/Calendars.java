package io.iteralabs.ecocalendario;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** User-selected, optional imports. The bundled Mapello profile is never replaced. */
final class Calendars {
    private static final int OPEN_CALENDAR = 904;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu", CalendarData.IT);
    private static final ExecutorService READER = Executors.newSingleThreadExecutor();
    private static final String IMPORT_DETAILS = "Il telefono usa le date importate anche per widget e promemoria. "
        + "Il calendario incluso di Mapello e le sue correzioni rimangono separati. "
        + PhoneCorrectionSync.IMPORT_NOTE;
    private Calendars() {}

    static void show(Activity activity, Runnable changed) {
        CalendarProfiles profiles = new CalendarProfiles(activity);
        CalendarData active = CalendarData.get(activity);
        Map<String,String> names = profiles.names();
        var ids = new ArrayList<>(names.keySet());
        var choices = new ArrayList<String>();
        choices.add("Mapello · incluso" + (!active.imported() ? " ✓" : ""));
        for (String id : ids) {
            boolean selected = active.imported() && id.equals(active.calendarId());
            choices.add(names.get(id) + " · CSV " + id + (selected ? " ✓" : ""));
        }
        choices.add("Importa calendario CSV");
        if (!ids.isEmpty()) choices.add("Rimuovi un calendario");
        new AlertDialog.Builder(activity).setTitle("Gestisci calendari")
            .setItems(choices.toArray(new String[0]), (dialog, index) -> {
                if (index <= ids.size()) {
                    String id = index == 0 ? null : ids.get(index - 1);
                    save(activity, changed, () -> profiles.select(id));
                } else if (index == ids.size()+1) {
                    chooseFile(activity);
                } else {
                    remove(activity, profiles, names, changed);
                }
            }).setNegativeButton("Chiudi", null).show();
    }

    private static void remove(Activity activity, CalendarProfiles profiles, Map<String,String> names, Runnable changed) {
        var ids = new ArrayList<>(names.keySet());
        String[] choices = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) choices[i] = names.get(ids.get(i)) + " · " + ids.get(i);
        new AlertDialog.Builder(activity).setTitle("Quale calendario vuoi rimuovere?")
            .setItems(choices, (dialog, index) -> new AlertDialog.Builder(activity)
                .setTitle("Rimuovere " + choices[index] + "?")
                .setMessage("Eliminerai la copia nell’app e le sue correzioni personali. Il file originale resta sul dispositivo. "
                    + "Se questo calendario è attivo, tornerai a Mapello incluso.")
                .setNegativeButton("Annulla", null)
                .setPositiveButton("Rimuovi", (confirmation, button) -> save(activity, changed, () -> {
                    String id = ids.get(index);
                    if (!profiles.remove(id)) return false;
                    CalendarData.correctionsFor(activity, id).edit().clear().apply();
                    Reminder.forgetImported(activity, id);
                    return true;
                })).show())
            .setNegativeButton("Annulla", null).show();
    }

    private static void chooseFile(Activity activity) {
        // Providers may identify a CSV as plain text, an Excel file, or binary data.
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { activity.startActivityForResult(intent, OPEN_CALENDAR); }
        catch (ActivityNotFoundException ex) { error(activity, "Su questo dispositivo manca un selettore di file."); }
    }

    static boolean handleResult(Activity activity, int request, int resultCode, Intent result, Runnable changed) {
        if (request != OPEN_CALENDAR) return false;
        if (resultCode != Activity.RESULT_OK) return true;
        Uri uri = result == null ? null : result.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            error(activity, "Scegli un file CSV tramite il selettore del dispositivo.");
            return true;
        }
        // Some providers read over the network. Do not block the UI while retrieving the document.
        READER.execute(() -> {
            try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Provider non disponibile");
                CalendarFile file = CalendarFile.read(input);
                activity.runOnUiThread(() -> confirm(activity, changed, file));
            } catch (IllegalArgumentException ex) {
                activity.runOnUiThread(() -> error(activity, ex.getMessage()));
            } catch (IOException | RuntimeException ex) {
                activity.runOnUiThread(() -> error(activity, "Impossibile leggere il file. Scegli un CSV ECO1 in UTF-8."));
            }
        });
        return true;
    }

    private static void confirm(Activity activity, Runnable changed, CalendarFile file) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        CalendarProfiles profiles = new CalendarProfiles(activity);
        String previous = profiles.names().get(file.id());
        String action = previous == null ? "Importa e attiva" : "Aggiorna e attiva";
        String message = file.name() + " · " + file.id() + "\n" + DATE.format(file.first()) + " – "
            + DATE.format(file.last()) + "\n" + file.pickups().size() + " giorni di ritiro";
        LocalDate next = LocalDate.now(CalendarData.ROME).plusDays(1);
        if (next.isBefore(file.first()) || next.isAfter(file.last())) message += "\nIl file non copre il ritiro di domani.";
        if (previous != null) message += "\n\nSostituirai il calendario importato «" + previous
            + "». Restano attive le tue correzioni nel periodo coperto dal nuovo file.";
        message += "\n\nControlla la fonte del file. L’app verifica il formato e non può confermare le date.\n\n" + IMPORT_DETAILS;
        new AlertDialog.Builder(activity).setTitle("Controlla il calendario").setMessage(message)
            .setNegativeButton("Annulla", null)
            .setPositiveButton(action, (dialog, button) -> save(activity, changed, () -> {
                CalendarFile before = profiles.lookup(file.id());
                if (!profiles.install(file)) return false;
                LocalDate tomorrow = LocalDate.now(CalendarData.ROME).plusDays(1);
                boolean corrected = CalendarData.correctionsFor(activity, file.id()).contains(tomorrow.toString());
                if (before == null || tomorrow.isBefore(file.first()) || tomorrow.isAfter(file.last())
                        || (!corrected && !java.util.Objects.equals(before.pickups().get(tomorrow), file.pickups().get(tomorrow)))) {
                    Reminder.forgetImported(activity, file.id());
                }
                return true;
            })).show();
    }

    private interface Change { boolean commit(); }

    private static void save(Activity activity, Runnable changed, Change change) {
        try {
            if (!change.commit()) {
                error(activity, "Salvataggio non riuscito. Controlla lo spazio libero e riprova.");
                return;
            }
        } catch (IllegalArgumentException ex) {
            error(activity, ex.getMessage());
            return;
        }
        CalendarData.profilesChanged();
        changed.run();
    }

    private static void error(Activity activity, String message) {
        if (!activity.isFinishing() && !activity.isDestroyed()) new AlertDialog.Builder(activity)
            .setTitle("Calendario invariato").setMessage(message).setPositiveButton("Chiudi", null).show();
    }
}
