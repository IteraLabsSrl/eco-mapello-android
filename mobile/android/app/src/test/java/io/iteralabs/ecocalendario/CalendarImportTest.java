package io.iteralabs.ecocalendario;

import android.content.SharedPreferences;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.iteralabs.ecocalendario.CalendarData.Kind.*;

public final class CalendarImportTest {
    private static final String HEADER = "ECO1;prova;Città di prova;2026-12-30;2027-01-03\n";
    private static final String JANUARY = "2027-01-01;PLASTICA,VETRO";
    private static final String SAMPLE = HEADER + JANUARY + "\n2027-01-02;CARTA\n";
    private static final LocalDate JAN1 = LocalDate.of(2027, 1, 1);

    @Test public void decodesStrictUtf8AndExpandsOnlyDeclaredDays() throws Exception {
        byte[] bytes = SAMPLE.replace("\n","\r\n").getBytes(StandardCharsets.UTF_8);
        CalendarFile file = CalendarFile.read(new ByteArrayInputStream(bytes));
        CalendarData data = new CalendarData(file, Map.of());
        assertEquals("Città di prova", data.municipality());
        assertFalse(data.isMapello());
        assertTrue(data.imported());
        assertTrue(data.covers(JAN1.minusDays(2)));
        assertFalse(data.covers(JAN1.minusDays(3)));
        assertTrue(data.covers(JAN1.plusDays(2)));
        assertFalse(data.covers(JAN1.plusDays(3)));
        assertEquals("Nessuna raccolta", data.names(JAN1.plusDays(2)));
        assertEquals("Calendario non disponibile", data.names(JAN1.plusDays(3)));
        assertEquals(List.of(PLASTICA, VETRO), data.on(JAN1));
        assertEquals(2, file.pickups().size());
        assertThrows(IllegalArgumentException.class, () -> CalendarFile.read(new ByteArrayInputStream(new byte[262145])));
        bytes[6] = (byte)0xff;
        assertThrows(IOException.class, () -> CalendarFile.read(new ByteArrayInputStream(bytes)));
    }

    @Test public void rejectsMalformedInputInsteadOfAcceptingPartialDates() {
        for (String invalid : List.of(
                "", HEADER, JANUARY, SAMPLE + "\n", SAMPLE + JANUARY, SAMPLE + "2027-01-03;RSU,RSU",
                HEADER + "2027-1-01;CARTA", HEADER + "2027-01-01;", HEADER + "2027-01-01;CARTA,",
                HEADER + "2027-01-01;CARTA;RSU", HEADER + "2027-01-01;X", HEADER + "2027-01-04;CARTA",
                SAMPLE.replace("ECO1","ECO2"), SAMPLE.replace(";prova;", ";../prova;"),
                SAMPLE.replace(";prova;", ";mapello;"), SAMPLE.replace("Città di prova","=1+1"),
                SAMPLE.replace("Città di prova","1234"), SAMPLE.replace("Città di prova","x".repeat(41)),
                SAMPLE.replace("2026-12-30", "2017-01-01"), SAMPLE.replace("2027-01-03", "2027-02-29"),
                SAMPLE.replace("2026-12-30", "2027-01-04"), SAMPLE.replace("2026-12-30", "1999-12-30")
        )) assertThrows(invalid, IllegalArgumentException.class, () -> CalendarFile.parse(invalid));
    }

    @Test public void correctionsApplyOnlyInsideNewRangeAcrossQueriesRemindersAndExport() throws Exception {
        CalendarFile file = CalendarFile.parse(SAMPLE);
        var data = new CalendarData(file, Map.of(JAN1, List.of(ORGANICO), JAN1.plusDays(4), List.of(RSU)));
        assertFalse(data.isCorrected(JAN1.plusDays(4)));
        assertNull(data.after(JAN1.plusDays(2)));
        assertEquals(List.of(PLASTICA, VETRO), data.originalOn(JAN1));
        var answer = CalendarQuery.EXPOSURE_TONIGHT.resolve(data, JAN1.minusDays(1));
        assertTrue(answer.answer().contains("Città di prova"));
        assertTrue(answer.answer().contains("Umido"));
        var next = data.nextReminder(Instant.parse("2026-12-31T18:00:00Z"), LocalTime.of(20,0));
        assertEquals(Instant.parse("2026-12-31T19:00:00Z"), next.toInstant());
        StringWriter out = new StringWriter();
        CalendarExport.write(out, data, 2027, Instant.EPOCH);
        assertTrue(out.toString().contains("UID:import-prova-20270101"));
        assertTrue(out.toString().contains("DTSTART;VALUE=DATE:20261231"));
        assertTrue(out.toString().contains("SUMMARY:Esponi Umido"));
        assertFalse(out.toString().contains("Fonte Silea"));
        assertFalse(out.toString().contains("20270105"));
        var removed = data.withCorrection(JAN1, List.of());
        assertEquals(JAN1.plusDays(1), removed.after(JAN1.minusDays(1)));
        assertEquals("import-prova", removed.profileKey());
        assertEquals(List.of(PLASTICA, VETRO), removed.withCorrection(JAN1,null).on(JAN1));
    }

    @Test public void importedMapelloCannotReplaceTheIncludedProfile() {
        var file = CalendarFile.parse(SAMPLE.replace(";prova;Città di prova;", ";mapello;Mapello;"));
        CalendarData imported = new CalendarData(file, Map.of());
        CalendarData bundled = new CalendarData(file.pickups());
        assertEquals("mapello", bundled.profileKey());
        assertEquals("import-mapello", imported.profileKey());
        assertTrue(imported.isMapello());
        assertFalse(bundled.imported());
    }

    @Test public void switchingUpdatingRemovalAndFailedWritesKeepProfilesIndependent() {
        MemoryPreferences disk = new MemoryPreferences();
        CalendarProfiles profiles = new CalendarProfiles(disk.preferences());
        CalendarFile first = CalendarFile.parse(SAMPLE);
        CalendarFile second = CalendarFile.parse(SAMPLE.replace("prova", "secondo"));
        assertNull(profiles.active());
        assertTrue(profiles.install(first));
        assertTrue(profiles.install(second));
        assertEquals(second, profiles.active());
        assertEquals(2, profiles.names().size());
        assertTrue(profiles.select(first.id()));
        assertEquals(first, new CalendarProfiles(disk.preferences()).active());
        CalendarFile changed = CalendarFile.parse(HEADER + JANUARY);
        disk.fail = true;
        assertFalse(profiles.install(changed));
        assertEquals(first, profiles.active());
        assertFalse(profiles.select(second.id()));
        assertEquals(first, profiles.active());
        disk.fail = false;
        assertTrue(profiles.install(changed));
        assertEquals(changed, profiles.active());
        assertTrue(profiles.remove(second.id()));
        assertEquals(changed, profiles.active());
        assertTrue(profiles.select(null));
        assertNull(profiles.active());
        assertTrue(profiles.select(first.id()));
        assertTrue(profiles.remove(first.id()));
        assertNull(profiles.active());
        assertTrue(profiles.names().isEmpty());
    }

    @Test public void reloadProfileAfterPreferencesIndentationKeepsTownAndPickup() {
        var disk = new MemoryPreferences();
        disk.values.put("_active", "borgo");
        String raw = "ECO1;borgo;Borgo Prova;2026-12-01;2026-12-31\n2026-12-22;VETRO\n    ";
        disk.values.put("borgo", raw);
        var profiles = new CalendarProfiles(disk.preferences());
        CalendarFile reopened = profiles.active();
        assertNotNull("Profilo perso al riavvio", reopened);
        var query = CalendarQuery.PICKUP_TOMORROW.resolve(new CalendarData(reopened, Map.of()), LocalDate.of(2026,12,21));
        assertTrue(query.answer().contains("Borgo Prova"));
        assertEquals(List.of(VETRO), query.kinds());
        assertTrue(profiles.select("borgo"));
        assertThrows(IllegalArgumentException.class, () -> CalendarFile.parse(raw));
    }

    /** Minimal in-memory preferences. Android changes memory even when a disk commit fails. */
    private static final class MemoryPreferences {
        final Map<String,String> values = new HashMap<>();
        boolean fail;
        SharedPreferences preferences() {
            return (SharedPreferences) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SharedPreferences.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getAll" -> new HashMap<>(values);
                    case "getString" -> values.getOrDefault(args[0], (String)args[1]);
                    case "edit" -> editor();
                    default -> throw new AssertionError(method.getName());
                });
        }

        SharedPreferences.Editor editor() {
            var pending = new ArrayList<Runnable>();
            return (SharedPreferences.Editor) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "putString" -> {
                        pending.add(() -> {
                            if (args[1] == null) values.remove(args[0]);
                            else values.put((String)args[0], (String)args[1]);
                        });
                        yield proxy;
                    }
                    case "commit", "apply" -> {
                        pending.forEach(Runnable::run);
                        yield !fail;
                    }
                    default -> throw new AssertionError(method.getName());
                });
        }
    }
}
