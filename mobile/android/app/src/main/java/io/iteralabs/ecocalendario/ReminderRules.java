package io.iteralabs.ecocalendario;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import static io.iteralabs.ecocalendario.CalendarData.ROME;

final class ReminderRules {
    record Rule(CalendarData.Kind material, LocalTime time) {
        String label() { return material == null ? "Tutti i materiali" : material.label; }
    }

    private ReminderRules() {}

    static Instant next(CalendarData data, List<Rule> rules, Instant now) {
        return next(data, rules, now, null);
    }

    static Instant next(CalendarData data, List<Rule> rules, Instant now, LocalDate done) {
        Instant next = null;
        EnumSet<CalendarData.Kind> custom = customMaterials(rules);
        for (Rule rule : rules) {
            ZonedDateTime scheduled = data.nextReminderMatching(now, rule.time(), pickup -> {
                if (pickup.equals(done)) return false;
                List<CalendarData.Kind> materials = data.on(pickup);
                if (rule.material() != null) return materials.contains(rule.material());
                return materials.stream().anyMatch(material -> !custom.contains(material));
            });
            if (scheduled == null) continue;
            Instant candidate = scheduled.toInstant();
            if (next == null || candidate.isBefore(next)) next = candidate;
        }
        return next;
    }

    static List<CalendarData.Kind> due(CalendarData data, List<Rule> rules, Instant scheduled, Instant now) {
        return due(data, rules, scheduled, now, null);
    }

    static List<CalendarData.Kind> due(CalendarData data, List<Rule> rules, Instant scheduled, Instant now,
                                       LocalDate done) {
        LocalDate pickup = data.reminderPickup(scheduled, now);
        if (pickup == null || pickup.equals(done)) return new ArrayList<>();
        List<CalendarData.Kind> collected = data.on(pickup);
        var due = EnumSet.noneOf(CalendarData.Kind.class);
        EnumSet<CalendarData.Kind> custom = customMaterials(rules);
        for (Rule rule : rules) {
            Instant time = pickup.minusDays(1).atTime(rule.time()).atZone(ROME).toInstant();
            if (time.isBefore(scheduled) || time.isAfter(now)) continue;
            if (rule.material() == null) {
                for (CalendarData.Kind kind : collected) if (!custom.contains(kind)) due.add(kind);
            } else if (collected.contains(rule.material())) due.add(rule.material());
        }
        List<CalendarData.Kind> ordered = new ArrayList<>();
        for (CalendarData.Kind kind : collected) if (due.contains(kind)) ordered.add(kind);
        return ordered;
    }

    private static EnumSet<CalendarData.Kind> customMaterials(List<Rule> rules) {
        var materials = EnumSet.noneOf(CalendarData.Kind.class);
        for (Rule rule : rules) if (rule.material() != null) materials.add(rule.material());
        return materials;
    }
}
