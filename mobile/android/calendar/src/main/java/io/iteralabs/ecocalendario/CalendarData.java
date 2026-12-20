package io.iteralabs.ecocalendario;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Predicate;

final class CalendarData {
    static final ZoneId ROME = ZoneId.of("Europe/Rome");
    static final Locale IT = Locale.ITALIAN;
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", IT);
    static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("EEE d MMM", IT);
    static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", IT);

    enum Kind {
        CARTA("Carta", 0xFF245CA8, "Carta e cartone", "Giornali, quaderni, scatole piegate e cartoni della pizza senza residui. Usa un contenitore rigido.", "Carta oleata, plastificata o da forno e scontrini termici vanno nel residuo. I cartoni per bevande vanno nel sacco PLT."),
        ORGANICO("Umido", 0xFF914D2A, "Umido", "Avanzi di cucina, fondi di caffè, bucce, gusci d’uovo, fiori recisi e stoviglie compostabili certificate. Usa sacchetti compostabili e il secchiello rigido.", "Fazzoletti di carta, lettiere anche compostabili e gusci di cozze o vongole vanno nel residuo."),
        PLASTICA("Sacco PLT", 0xFF91278C, "Sacco PLT", "Imballaggi in plastica, vasetti, lattine, scatolette e cartoni per bevande. Svuotali e schiacciali. Usa il sacco viola o trasparente.", "Giocattoli, oggetti di gomma e prodotti compostabili non vanno nel PLT."),
        VETRO("Vetro", 0xFF23684B, "Vetro", "Solo bottiglie e vasetti vuoti, senza tappi o coperchi, nel contenitore rigido.", "Bicchieri, ceramiche, cristallo, specchi e lampadine vanno al centro di raccolta. Le lattine vanno nel PLT."),
        RSU("Residuo", 0xFFAA3738, "Indifferenziato", "Nel BidonChip metti il residuo non riciclabile come pannolini, fazzoletti, spugne, scontrini termici e mozziconi.", "Separa pile, farmaci, lampadine, ceramiche, indumenti e accessori nei contenitori dedicati o al centro di raccolta.");

        final int color;
        final String label, title, yes, no;
        Kind(String label, int color, String title, String yes, String no) {
            this.label = label; this.color = color; this.title = title; this.yes = yes; this.no = no;
        }
    }

    private static CalendarData cached;
    private static final String CORRECTIONS = "calendar_corrections";
    static final String CORRECTION_REVISION = "_revision";
    private static final String CORRECTION_ORIGIN = "_origin";
    private final NavigableMap<LocalDate, List<Kind>> basePickups;
    private final NavigableMap<LocalDate, List<Kind>> pickups;
    private final Map<LocalDate, List<Kind>> corrections;

    static synchronized CalendarData get(Context context) {
        if (cached == null) {
            TreeMap<LocalDate,List<Kind>> entries = new TreeMap<>();
            try (JsonReader input = new JsonReader(new InputStreamReader(context.getAssets().open("mapello.json"), StandardCharsets.UTF_8))) {
                input.beginObject();
                while (input.hasNext()) {
                    LocalDate day = LocalDate.parse(input.nextName());
                    input.beginArray();
                    List<Kind> kinds = new ArrayList<>();
                    while (input.hasNext()) kinds.add(Kind.valueOf(input.nextString()));
                    input.endArray();
                    entries.put(day, Collections.unmodifiableList(kinds));
                }
                input.endObject();
            } catch (IOException e) {
                throw new IllegalStateException("Calendario locale mancante", e);
            }
            Map<LocalDate, List<Kind>> corrections = new HashMap<>();
            for (var entry : correctionPreferences(context).getAll().entrySet()) {
                if (entry.getKey().startsWith("_")) continue;
                // A damaged or retired entry is skipped: one bad value must not stop every start.
                try {
                    List<Kind> kinds = new ArrayList<>();
                    String saved = (String) entry.getValue();
                    if (!saved.isEmpty()) for (String material : saved.split(",")) kinds.add(Kind.valueOf(material));
                    corrections.put(LocalDate.parse(entry.getKey()), Collections.unmodifiableList(kinds));
                } catch (RuntimeException ignored) { }
            }
            cached = new CalendarData(entries, corrections);
        }
        return cached;
    }

    static synchronized CalendarData saveCorrection(Context context, LocalDate pickup, List<Kind> materials) {
        CalendarData updated = get(context).withCorrection(pickup, materials);
        SharedPreferences preferences = correctionPreferences(context);
        SharedPreferences.Editor editor = preferences.edit();
        if (materials == null) {
            editor.remove(pickup.toString());
        } else {
            editor.putString(pickup.toString(), savedMaterials(updated.corrections.get(pickup)));
        }
        cached = updated;
        long revision = Math.max(System.currentTimeMillis(), preferences.getLong(CORRECTION_REVISION, 0) + 1);
        editor.putLong(CORRECTION_REVISION, revision).apply();
        return updated;
    }

    static SharedPreferences correctionPreferences(Context context) {
        return context.getSharedPreferences(CORRECTIONS, Context.MODE_PRIVATE);
    }

    static synchronized CorrectionSnapshot localSnapshot(Context context) {
        CalendarData current = get(context);
        SharedPreferences preferences = correctionPreferences(context);
        long revision = preferences.getLong(CORRECTION_REVISION, 0);
        if (revision == 0) {
            if (current.corrections.isEmpty()) return null;
            revision = Math.max(1, System.currentTimeMillis());
            preferences.edit().putLong(CORRECTION_REVISION, revision).apply();
        }
        return new CorrectionSnapshot(revision, current.corrections);
    }

    static synchronized boolean acceptSnapshot(Context context, String origin, CorrectionSnapshot snapshot) {
        CalendarData current = get(context);
        SharedPreferences preferences = correctionPreferences(context);
        long previous = preferences.getLong(CORRECTION_REVISION, 0);
        String previousOrigin = preferences.getString(CORRECTION_ORIGIN, "");
        if (!snapshot.follows(origin, previous, previousOrigin)) return false;
        for (LocalDate day : snapshot.corrections().keySet()) {
            if (!current.covers(day)) throw new IllegalArgumentException("Ritiro fuori dal calendario incluso");
        }
        if (!replaceCorrections(preferences, snapshot.corrections(), snapshot.revision(), origin).commit()) {
            replaceCorrections(preferences, current.corrections, previous, previousOrigin).apply();
            return false;
        }
        cached = new CalendarData(current.basePickups, snapshot.corrections());
        return true;
    }

    private static SharedPreferences.Editor replaceCorrections(SharedPreferences preferences,
            Map<LocalDate, List<Kind>> corrections, long revision, String origin) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (var entry : corrections.entrySet()) {
            editor.putString(entry.getKey().toString(), savedMaterials(entry.getValue()));
        }
        return editor.putLong(CORRECTION_REVISION, revision).putString(CORRECTION_ORIGIN, origin);
    }

    private static String savedMaterials(List<Kind> materials) {
        StringJoiner saved = new StringJoiner(",");
        for (Kind material : materials) saved.add(material.name());
        return saved.toString();
    }

    CalendarData(NavigableMap<LocalDate, List<Kind>> pickups) {
        this(pickups, Collections.emptyMap());
    }

    private CalendarData(NavigableMap<LocalDate, List<Kind>> base, Map<LocalDate, List<Kind>> corrections) {
        this.basePickups = base;
        this.corrections = corrections;
        this.pickups = new TreeMap<>(base);
        for (var correction : corrections.entrySet()) {
            if (correction.getValue().isEmpty()) pickups.remove(correction.getKey());
            else pickups.put(correction.getKey(), correction.getValue());
        }
    }

    CalendarData withCorrection(LocalDate day, List<Kind> materials) {
        if (!covers(day)) throw new IllegalArgumentException("Ritiro fuori dal calendario incluso");
        Map<LocalDate, List<Kind>> corrected = new HashMap<>(corrections);
        if (materials == null) corrected.remove(day);
        else corrected.put(day, Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(materials))));
        return new CalendarData(basePickups, corrected);
    }

    LocalDate firstDay() { return basePickups.firstKey().withDayOfYear(1); }
    LocalDate lastDay() { return basePickups.lastKey().withMonth(12).withDayOfMonth(31); }
    boolean covers(LocalDate day) { return !day.isBefore(firstDay()) && !day.isAfter(lastDay()); }
    List<Kind> on(LocalDate day) { return pickups.getOrDefault(day, Collections.emptyList()); }
    List<Kind> originalOn(LocalDate day) { return basePickups.getOrDefault(day, Collections.emptyList()); }
    boolean isCorrected(LocalDate day) { return corrections.containsKey(day); }
    LocalDate after(LocalDate day) { return pickups.higherKey(day); }

    String names(LocalDate day) {
        if (!covers(day)) return "Calendario non disponibile";
        return materialNames(on(day));
    }

    static String materialNames(List<Kind> materials) {
        StringJoiner joined = new StringJoiner(" e ");
        for (Kind kind : materials) joined.add(kind.label);
        return joined.setEmptyValue("Nessuna raccolta").toString();
    }

    ZonedDateTime nextReminder(Instant now, LocalTime time) {
        return nextReminderMatching(now, time, day -> true);
    }

    ZonedDateTime nextReminderMatching(Instant now, LocalTime time, Predicate<LocalDate> matches) {
        LocalDate date = now.atZone(ROME).toLocalDate();
        if (!date.atTime(time).atZone(ROME).toInstant().isAfter(now)) date = date.plusDays(1);
        LocalDate pickup = after(date);
        while (pickup != null && !matches.test(pickup)) pickup = after(pickup);
        return pickup == null ? null : pickup.minusDays(1).atTime(time).atZone(ROME);
    }

    // Inexact alarms can arrive after midnight: the reminder still helps until the bins must be out.
    LocalDate reminderPickup(Instant scheduled, Instant delivered) {
        if (delivered.isBefore(scheduled)) return null;
        LocalDate pickup = scheduled.atZone(ROME).toLocalDate().plusDays(1);
        if (!delivered.isBefore(exposureEnd(pickup))) return null;
        return on(pickup).isEmpty() ? null : pickup;
    }

    static Instant exposureEnd(LocalDate pickup) {
        return pickup.atTime(5, 30).atZone(ROME).toInstant();
    }

    static String capital(String value) { return value.substring(0, 1).toUpperCase(IT) + value.substring(1); }
}
