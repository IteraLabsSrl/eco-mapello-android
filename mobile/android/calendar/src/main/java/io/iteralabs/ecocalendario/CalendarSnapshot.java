package io.iteralabs.ecocalendario;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Single replaceable Wear item. A zero-length CSV switches to the bundled
 * calendar, whose independent changes remain in CorrectionSnapshot.PATH.
 */
record CalendarSnapshot(CalendarFile file, CorrectionSnapshot changes) {
    static final String PATH = "/eco-mapello/calendar/v2";
    static final int MAX_BYTES = 90_000;
    private static final int MAX_SECTION = 256 * 1024;

    CalendarSnapshot {
        if (file == null && !changes.corrections().isEmpty())
            throw new IllegalArgumentException("Un ripristino non contiene correzioni");
    }

    byte[] encode() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream payload = new DataOutputStream(new GZIPOutputStream(bytes))) {
            byte[] csv = file == null ? new byte[0] : file.csv().getBytes(StandardCharsets.UTF_8);
            payload.writeInt(csv.length);
            payload.write(csv);
            payload.write(changes.encode());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        if (bytes.size() > MAX_BYTES) throw new IllegalArgumentException("Calendario troppo grande");
        return bytes.toByteArray();
    }

    static CalendarSnapshot decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
            throw new IllegalArgumentException("Dimensione del calendario non valida");
        try (DataInputStream payload = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
            int length = payload.readInt();
            if (length < 0 || length > MAX_SECTION) throw new IllegalArgumentException("Dimensione CSV non valida");
            byte[] csv = new byte[length];
            payload.readFully(csv);
            CalendarFile file = length == 0 ? null : CalendarFile.read(new ByteArrayInputStream(csv));
            ByteArrayOutputStream changes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = payload.read(buffer)) != -1) {
                if (changes.size() + count > MAX_SECTION) throw new IllegalArgumentException("Troppe correzioni");
                changes.write(buffer, 0, count);
            }
            return new CalendarSnapshot(file, CorrectionSnapshot.decode(changes.toByteArray(),
                file == null ? LocalDate.MIN : file.first(), file == null ? LocalDate.MAX : file.last(), MAX_SECTION));
        } catch (IOException e) {
            throw new IllegalArgumentException("Calendario compresso non valido", e);
        }
    }
}
