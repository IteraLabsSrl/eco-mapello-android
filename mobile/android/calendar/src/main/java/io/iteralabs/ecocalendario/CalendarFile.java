package io.iteralabs.ecocalendario;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import static io.iteralabs.ecocalendario.CalendarData.Kind;

/** ECO1 files contain pickup dates, never the evening before. No URLs or executable data. */
record CalendarFile(String id, String name, LocalDate first, LocalDate last,
                    NavigableMap<LocalDate,List<Kind>> pickups, String csv) {
    private static final int MAX_BYTES = 256 * 1024;
    private static final Pattern DATE = Pattern.compile("20[0-9]{2}-[0-9]{2}-[0-9]{2}");
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9-]{0,31}");
    private static final Pattern NAME = Pattern.compile("[A-Za-zÀ-ÖØ-öø-ÿ][A-Za-zÀ-ÖØ-öø-ÿ0-9 .’'-]{0,39}");

    static CalendarFile read(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            if (bytes.size() + count > MAX_BYTES) throw new IllegalArgumentException("Il file supera 256 KiB.");
            bytes.write(buffer, 0, count);
        }
        // Reject malformed UTF-8 rather than silently inserting replacement characters.
        return parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString());
    }

    static CalendarFile parse(String csv) {
        String text = csv.replace("\r\n", "\n");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        if (text.endsWith("\n")) text = text.substring(0, text.length()-1);
        String[] lines = text.split("\n", 3662);
        if (lines.length > 3661) throw new IllegalArgumentException("Il calendario supera il limite di righe.");
        String[] header = lines[0].split(";", 6);
        if (header.length != 5 || !header[0].equals("ECO1") || !ID.matcher(header[1]).matches()
                || !NAME.matcher(header[2]).matches() || !header[2].equals(header[2].trim())
                || (header[1].equals("mapello") && !header[2].equals("Mapello"))) {
            throw new IllegalArgumentException("Intestazione ECO1 non valida. Seleziona un calendario CSV compatibile.");
        }
        LocalDate first = date(header[3], 1), last = date(header[4], 1);
        if (first.isAfter(last) || last.getYear() - first.getYear() >= 10)
            throw new IllegalArgumentException("Copertura non valida. Sono ammessi al massimo 10 anni di calendario.");
        if (lines.length < 2) throw new IllegalArgumentException("Il calendario non contiene ritiri.");
        TreeMap<LocalDate,List<Kind>> pickups = new TreeMap<>();
        for (int i = 1; i < lines.length; i++) {
            String[] fields = lines[i].split(";", 3);
            if (fields.length != 2) throw invalidRow(i+1);
            LocalDate day = date(fields[0], i+1);
            if (day.isBefore(first) || day.isAfter(last) || pickups.containsKey(day)) throw invalidRow(i+1);
            List<Kind> materials = new ArrayList<>();
            var seen = EnumSet.noneOf(Kind.class);
            for (String value : fields[1].split(",", Kind.values().length + 1)) {
                Kind kind;
                try { kind = Kind.valueOf(value); }
                catch (IllegalArgumentException ex) { throw invalidRow(i+1); }
                if (!seen.add(kind)) throw invalidRow(i+1);
                materials.add(kind);
            }
            pickups.put(day, Collections.unmodifiableList(materials));
        }
        return new CalendarFile(header[1], header[2], first, last,
                Collections.unmodifiableNavigableMap(pickups), text);
    }

    private static LocalDate date(String value, int line) {
        if (!DATE.matcher(value).matches()) throw invalidRow(line);
        try { return LocalDate.parse(value); }
        catch (DateTimeException ex) { throw invalidRow(line); }
    }

    private static IllegalArgumentException invalidRow(int line) {
        return new IllegalArgumentException("Controlla date e materiali alla riga " + line + ".");
    }
}
