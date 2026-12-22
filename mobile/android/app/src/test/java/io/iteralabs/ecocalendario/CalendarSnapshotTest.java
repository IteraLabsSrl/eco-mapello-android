package io.iteralabs.ecocalendario;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.GZIPOutputStream;
import org.junit.Test;
import static io.iteralabs.ecocalendario.CalendarData.Kind.*;
import static org.junit.Assert.*;

public final class CalendarSnapshotTest {
    private static final LocalDate DAY = LocalDate.of(2028, 2, 29);
    private static final CalendarFile IMPORT = CalendarFile.parse(
        "ECO1;test;Città di prova;2028-02-28;2028-03-01\r\n2028-02-29;CARTA,VETRO\r\n");

    @Test public void importedChangesStaySeparateFromTheBundledChannel() {
        var calendar = new CalendarData(IMPORT, Map.of(DAY, List.of(), DAY.plusDays(1), List.of(RSU, ORGANICO)));
        var snapshot = calendar.profileSnapshot(12);
        var decoded = CalendarSnapshot.decode(snapshot.encode());
        assertEquals(snapshot, decoded);
        var watch = new CalendarData(decoded.file(), decoded.changes().corrections());
        assertEquals("Città di prova", watch.municipality());
        assertTrue(watch.on(DAY).isEmpty());
        assertTrue(watch.isCorrected(DAY));
        assertEquals(List.of(CARTA, VETRO), watch.originalOn(DAY));
        assertEquals(List.of(RSU, ORGANICO), watch.on(DAY.plusDays(1)));
        assertNotEquals(CorrectionSnapshot.PATH, CalendarSnapshot.PATH);
        assertThrows(IllegalArgumentException.class,
            () -> CorrectionSnapshot.decode(snapshot.encode(), IMPORT.first(), IMPORT.last()));
    }

    @Test public void resetDoesNotDuplicateOrDiscardTheBundledCorrections() {
        var data = new CalendarData(new TreeMap<>(Map.of(DAY, List.of(CARTA)))).withCorrection(DAY, List.of(RSU));
        var reset = CalendarSnapshot.decode(data.profileSnapshot(13).encode());
        assertNull(reset.file());
        assertTrue(reset.changes().corrections().isEmpty());
        assertTrue(reset.changes().follows("phone", 12, "phone"));
        assertFalse(reset.changes().follows("phone", 13, "phone"));
        assertEquals(List.of(RSU), data.on(DAY));
    }

    @Test public void rejectedInputsCannotReplaceTheLastValidCalendar() throws Exception {
        byte[] valid = new CalendarData(IMPORT, Map.of()).profileSnapshot(7).encode();
        for (byte[] bytes : List.of(new byte[0], new byte[CalendarSnapshot.MAX_BYTES + 1],
                Arrays.copyOf(valid, valid.length - 4), new CorrectionSnapshot(9, Map.of()).encode(),
                new CalendarSnapshot(IMPORT, new CorrectionSnapshot(9, Map.of(DAY.plusDays(2), List.of(CARTA)))).encode(),
                new CalendarSnapshot(IMPORT, new CorrectionSnapshot(9, Map.of(DAY, List.of(CARTA, CARTA)))).encode())) {
            assertThrows(IllegalArgumentException.class, () -> CalendarSnapshot.decode(bytes));
        }
        var expanded = new ByteArrayOutputStream();
        try (var stream = new DataOutputStream(new GZIPOutputStream(expanded))) {
            stream.writeInt(0);
            stream.write(new byte[256 * 1024 + 1]);
        }
        assertThrows(IllegalArgumentException.class, () -> CalendarSnapshot.decode(expanded.toByteArray()));
    }

    @Test public void fullTenYearCalendarWithDailyCorrectionsFitsOneItem() {
        var random = new Random(152);
        var csv = new StringBuilder("ECO1;test;Test;2020-01-01;2029-12-31\n");
        var corrections = new TreeMap<LocalDate,List<CalendarData.Kind>>();
        var kinds = new ArrayList<>(Arrays.asList(CalendarData.Kind.values()));
        for (LocalDate day = LocalDate.of(2020, 1, 1); day.getYear() < 2030; day = day.plusDays(1)) {
            Collections.shuffle(kinds, random);
            csv.append(day).append(';');
            for (var kind : kinds) csv.append(kind).append(',');
            csv.setCharAt(csv.length() - 1, '\n');
            Collections.shuffle(kinds, random);
            corrections.put(day, new ArrayList<>(kinds));
        }
        var snapshot = new CalendarData(CalendarFile.parse(csv.toString()), corrections).profileSnapshot(42);
        assertTrue(snapshot.changes().encode().length > CalendarSnapshot.MAX_BYTES);
        assertTrue(snapshot.encode().length < CalendarSnapshot.MAX_BYTES);
        assertEquals(snapshot, CalendarSnapshot.decode(snapshot.encode()));
    }
}
