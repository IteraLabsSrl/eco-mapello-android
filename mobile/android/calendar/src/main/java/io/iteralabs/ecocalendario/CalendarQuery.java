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
