package io.iteralabs.ecocalendario;

import java.time.LocalDate;
import java.util.List;

enum CalendarQuery {
    PICKUP_TODAY("ritiroOggi", "Ritiro oggi", 0, false),
    PICKUP_TOMORROW("ritiroDomani", "Ritiro domani", 1, false),
    EXPOSURE_TONIGHT("esposizioneStasera", "Esponi stasera", 0, true),
    EXPOSURE_TOMORROW("esposizioneDomaniSera", "Esponi domani sera", 1, true);

    final String id;
    final String title;
    private final int dayOffset;
    private final boolean exposure;

    CalendarQuery(String id, String title, int dayOffset, boolean exposure) {
        this.id = id;
        this.title = title;
        this.dayOffset = dayOffset;
        this.exposure = exposure;
    }

    static CalendarQuery fromId(String id) {
        for (CalendarQuery query : values()) {
            if (query.id.equals(id)) return query;
        }
        return null;
    }

    // A missing parameter follows the selected calendar. Never guess a zone.
    static String requestedTown(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        String name = value.toLowerCase(java.util.Locale.ITALIAN)
            .replaceAll("[·,–—-]", " ").trim().replaceAll("\\s+", " ");
        return switch (name) {
            case "mapello", "acireale", "mascali" -> name;
            case "roncadelle" -> "ron";
            case "roncadelle zona 1", "roncadelle zona uno", "roncadelle 1", "roncadelle zona prima", "ron1" -> "ron1";
            case "roncadelle zona 2", "roncadelle zona due", "roncadelle 2", "roncadelle zona seconda", "ron2" -> "ron2";
            default -> "unknown";
        };
    }

    String localAnswer(AciSchedule town, LocalDate today) {
        LocalDate pickup = today.plusDays(dayOffset + (exposure ? 1 : 0));
        String material = town.materials(pickup);
        String prefix = town.label() + ". Ritiro di " + CalendarData.DAY.format(pickup) + ". ";
        if (material == null) return prefix + "Calendario non disponibile.";
        if (material.isEmpty()) return prefix + "Nessun ritiro.";
        return prefix + material + ". " + (town.overnight()
            ? "Esponi dalle " + town.hours(" della sera prima alle ") + " del ritiro."
            : "Esponi dalle 02:00 alle 09:00 del giorno del ritiro.");
    }

    Result resolve(CalendarData data, LocalDate todayInMapello) {
        LocalDate day = todayInMapello.plusDays(dayOffset);
        LocalDate pickup = exposure ? day.plusDays(1) : day;
        return new Result(this, day, pickup, data.covers(pickup), data.on(pickup), data.names(pickup),
            data.imported() ? data.municipality() : null);
    }

    record Result(CalendarQuery query, LocalDate day, LocalDate pickup, boolean available,
                  List<CalendarData.Kind> kinds, String names, String importedTown) {
        String summary() {
            if (!available) return "Calendario non disponibile";
            if (query.exposure && kinds.isEmpty()) return "Niente da esporre";
            return names;
        }

        String answer() {
            String prefix = query.title + ", " + CalendarData.DAY.format(day)
                + (importedTown == null ? ". " : " a " + importedTown + ". ");
            if (!available || !query.exposure || kinds.isEmpty()) return prefix + summary() + ".";
            return prefix + names + ". Ritiro " + CalendarData.DAY.format(pickup) + ".";
        }
    }
}
