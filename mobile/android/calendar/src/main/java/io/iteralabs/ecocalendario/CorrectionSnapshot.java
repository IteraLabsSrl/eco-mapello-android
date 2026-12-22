package io.iteralabs.ecocalendario;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;

record CorrectionSnapshot(long revision, Map<LocalDate, List<CalendarData.Kind>> corrections) {
    static final String PATH = "/eco-mapello/corrections/v1";
    private static final int MAX_BYTES = 90_000;

    CorrectionSnapshot {
        Map<LocalDate, List<CalendarData.Kind>> copy = new TreeMap<>();
        for (var entry : corrections.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        corrections = Collections.unmodifiableMap(copy);
    }

    byte[] encode() {
        StringBuilder payload = new StringBuilder().append(revision);
        for (var entry : corrections.entrySet()) {
            StringJoiner kinds = new StringJoiner(",");
            for (var material : entry.getValue()) kinds.add(material.name());
            payload.append('\n').append(entry.getKey()).append('=').append(kinds);
        }
        return payload.toString().getBytes(StandardCharsets.UTF_8);
    }

    static CorrectionSnapshot decode(byte[] payload, LocalDate first, LocalDate last) {
        return decode(payload, first, last, MAX_BYTES);
    }

    static CorrectionSnapshot decode(byte[] payload, LocalDate first, LocalDate last, int maxBytes) {
        if (payload == null || payload.length == 0 || payload.length > maxBytes) {
            throw new IllegalArgumentException("Dimensione delle correzioni non valida");
        }
        String[] lines = new String(payload, StandardCharsets.UTF_8).split("\n", 3662);
        if (lines.length > 3661) throw new IllegalArgumentException("Troppe correzioni");
        long revision = Long.parseLong(lines[0]);
        if (revision <= 0) throw new IllegalArgumentException("Numero di revisione non valido");
        Map<LocalDate, List<CalendarData.Kind>> corrections = new TreeMap<>();
        for (int i = 1; i < lines.length; i++) {
            String[] fields = lines[i].split("=", -1);
            if (fields.length != 2) throw new IllegalArgumentException("Correzione non valida");
            LocalDate day = LocalDate.parse(fields[0]);
            if (day.isBefore(first) || day.isAfter(last) || corrections.containsKey(day)) {
                throw new IllegalArgumentException("Data di ritiro non valida");
            }
            List<CalendarData.Kind> materials = new ArrayList<>();
            var unique = EnumSet.noneOf(CalendarData.Kind.class);
            if (!fields[1].isEmpty()) for (String value : fields[1].split(",", -1)) {
                var kind = CalendarData.Kind.valueOf(value);
                if (!unique.add(kind)) throw new IllegalArgumentException("Materiale duplicato");
                materials.add(kind);
            }
            corrections.put(day, materials);
        }
        return new CorrectionSnapshot(revision, corrections);
    }

    boolean follows(String origin, long previousRevision, String previousOrigin) {
        return revision > previousRevision || (revision == previousRevision && origin.compareTo(previousOrigin) > 0);
    }
}
