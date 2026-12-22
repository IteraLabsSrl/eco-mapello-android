package io.iteralabs.ecocalendario;

import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class CalendarExport {
    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT)
        .withZone(ZoneOffset.UTC);

    private CalendarExport() {}

    static int yearOfPickup(LocalDate evening) {
        return evening.plusDays(1).getYear();
    }

    static boolean hasPickups(CalendarData data, int year) {
        LocalDate first = data.after(LocalDate.of(year, 1, 1).minusDays(1));
        return first != null && first.getYear() == year;
    }

    static String fileName(CalendarData data, int year) {
        return "Eco-" + data.calendarId() + "-" + year + ".ics";
    }

    static void write(Writer out, CalendarData data, int year, Instant created) throws IOException {
        out.write("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Itera Labs//Eco Mapello//IT\r\nCALSCALE:GREGORIAN\r\n");
        LocalDate pickup = data.after(LocalDate.of(year, 1, 1).minusDays(1));
        while (pickup != null && pickup.getYear() == year) {
            out.write("BEGIN:VEVENT\r\n");
            out.write("UID:" + data.profileKey() + "-" + DATE.format(pickup) + "@eco.iteralabs.io\r\n");
            out.write("DTSTAMP:" + TIMESTAMP.format(created) + "\r\n");
            out.write("DTSTART;VALUE=DATE:" + DATE.format(pickup.minusDays(1)) + "\r\n");
            out.write("DTEND;VALUE=DATE:" + DATE.format(pickup) + "\r\n");
            out.write("SUMMARY:Esponi " + data.names(pickup) + "\r\n");
            out.write(data.imported() ? "DESCRIPTION:Calendario importato " + data.calendarId()
                : "DESCRIPTION:Fonte Silea " + year);
            if (data.isCorrected(pickup)) out.write("\r\n \\nCorrezione personale");
            out.write("\r\n");
            out.write("TRANSP:TRANSPARENT\r\n");
            out.write("END:VEVENT\r\n");
            pickup = data.after(pickup);
        }
        out.write("END:VCALENDAR\r\n");
    }
}
