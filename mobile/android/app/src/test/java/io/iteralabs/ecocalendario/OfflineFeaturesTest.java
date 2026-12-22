package io.iteralabs.ecocalendario;

import java.io.StringWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.TreeMap;
import org.junit.Test;
import static io.iteralabs.ecocalendario.CalendarData.Kind.*;
import static org.junit.Assert.*;

public final class OfflineFeaturesTest {
    @Test public void searchMatchesAliasesCaseAccentsAndWordOrder() {
        var coffee = new GuideSearch.Item("Fondi di caffè", GuideSearch.normalize("Fondi di caffè coffee grounds"), "ORGANICO");
        var lamp = new GuideSearch.Item("Lampadine", GuideSearch.normalize("Lampadine bulbi lampade bulbs"), "CENTRO");
        var items = List.of(coffee, lamp);
        assertEquals(List.of(coffee), GuideSearch.matches(items, "CAFFE fondi"));
        assertEquals(List.of(lamp), GuideSearch.matches(items, "BULBI"));
        assertEquals("Centro di raccolta", lamp.destination());
        assertTrue(GuideSearch.matches(items, "lampada vetro").isEmpty());
    }

    @Test public void materialRulesHaveIndependentSchedulesAndCoalesceDelayedDelivery() {
        CalendarData data = example();
        var glass = new ReminderRules.Rule(VETRO, LocalTime.of(20, 0));
        var plastic = new ReminderRules.Rule(PLASTICA, LocalTime.of(20, 5));
        var paper = new ReminderRules.Rule(CARTA, LocalTime.of(7, 42));
        var rules = List.of(glass, plastic, paper);
        Instant first = Instant.parse("2026-12-31T19:00:00Z");
        assertEquals(first, ReminderRules.next(data, rules, first.minusSeconds(1)));
        assertEquals(List.of(VETRO), ReminderRules.due(data, rules, first, first.plusSeconds(5)));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(data, rules, first, first.plusSeconds(301)));
        assertEquals(Instant.parse("2027-01-02T06:42:00Z"), ReminderRules.next(data, rules, first.plusSeconds(301)));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(data, rules, first, Instant.parse("2026-12-31T23:00:00Z")));
        assertTrue(ReminderRules.due(data, rules, first, Instant.parse("2027-01-01T04:30:00Z")).isEmpty());
    }

    @Test public void severalCommonTimesEachRemindOfAllMaterials() {
        CalendarData data = example();
        var rules = List.of(new ReminderRules.Rule(null, LocalTime.of(13, 0)), new ReminderRules.Rule(null, LocalTime.of(21, 0)));
        Instant lunch = Instant.parse("2026-12-31T12:00:00Z");
        Instant evening = Instant.parse("2026-12-31T20:00:00Z");
        assertEquals(lunch, ReminderRules.next(data, rules, lunch.minusSeconds(1)));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(data, rules, lunch, lunch));
        assertEquals(evening, ReminderRules.next(data, rules, lunch));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(data, rules, evening, evening));
    }

    @Test public void globalAndMaterialRulesDoNotRepeatTheSameMaterialInOneNotification() {
        Instant due = Instant.parse("2026-12-31T19:00:00Z");
        LocalTime time = LocalTime.of(20, 0);
        var rules = List.of(new ReminderRules.Rule(null, time), new ReminderRules.Rule(VETRO, time));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(example(), rules, due, due));
    }

    @Test public void configuredMaterialUsesOnlyItsOwnTimesWhileCommonCoversTheOtherMaterial() {
        CalendarData data = example();
        Instant commonTime = Instant.parse("2026-12-31T06:42:00Z");
        Instant firstGlass = Instant.parse("2026-12-31T11:01:00Z");
        Instant secondGlass = Instant.parse("2026-12-31T19:00:00Z");
        var common = new ReminderRules.Rule(null, LocalTime.of(7, 42));
        var glass = new ReminderRules.Rule(VETRO, LocalTime.of(12, 1));
        var glassLater = new ReminderRules.Rule(VETRO, LocalTime.of(20, 0));
        var rules = List.of(common, glass, glassLater);
        assertEquals(commonTime, ReminderRules.next(data, rules, commonTime.minusSeconds(1)));
        assertEquals(List.of(PLASTICA), ReminderRules.due(data, rules, commonTime, commonTime));
        assertEquals(firstGlass, ReminderRules.next(data, rules, commonTime));
        assertEquals(secondGlass, ReminderRules.next(data, rules, firstGlass));
        assertEquals(List.of(VETRO), ReminderRules.due(data, rules, firstGlass, firstGlass));
        assertEquals(List.of(VETRO), ReminderRules.due(data, rules, secondGlass, secondGlass));
        assertEquals(firstGlass, ReminderRules.next(data, List.of(glass), commonTime));
        assertEquals(List.of(VETRO), ReminderRules.due(data, List.of(glass), firstGlass, firstGlass));
        assertEquals(List.of(PLASTICA, VETRO), ReminderRules.due(data, List.of(common), commonTime, commonTime));
    }

    @Test public void exportTracksTheSelectedPickupYearAndSkipsMissingYears() throws Exception {
        CalendarData data = example();
        int year = CalendarExport.yearOfPickup(LocalDate.of(2026, 12, 30));
        assertEquals(2026, year);
        assertTrue(CalendarExport.hasPickups(data, year));
        assertEquals("Eco-" + data.calendarId() + "-2026.ics", CalendarExport.fileName(data, year));
        StringWriter out = new StringWriter();
        CalendarExport.write(out, data, year, Instant.EPOCH);
        assertTrue(out.toString().contains("UID:mapello-20260101@"));
        assertFalse(out.toString().contains("UID:mapello-20270101@"));
        assertEquals(2027, CalendarExport.yearOfPickup(LocalDate.of(2026, 12, 31)));
        assertFalse(CalendarExport.hasPickups(data, 2025));
        assertFalse(CalendarExport.hasPickups(data, 2028));
        assertFalse(CalendarExport.hasPickups(data.withCorrection(LocalDate.of(2026, 1, 1), List.of()), year));
    }

    @Test public void icsUsesPickupIdsAndAllDayExposureEvenAcrossTheYearBoundary() throws Exception {
        StringWriter out = new StringWriter();
        CalendarExport.write(out, example(), 2027, Instant.parse("2026-12-01T10:03:00Z"));
        String ics = out.toString();
        assertTrue(ics.contains("UID:mapello-20270101@eco.iteralabs.io\r\nDTSTAMP:20261201T100300Z\r\n"
            + "DTSTART;VALUE=DATE:20261231\r\nDTEND;VALUE=DATE:20270101\r\nSUMMARY:Esponi Sacco PLT e Vetro\r\n"));
        assertTrue(ics.contains("DESCRIPTION:Fonte Silea 2027\r\nTRANSP:TRANSPARENT\r\n"));
        assertFalse(ics.contains("UID:mapello-20260101@"));
        assertEquals(2, ics.split("BEGIN:VEVENT", -1).length - 1);
    }

    @Test public void personalCorrectionsChangeTheEffectiveDataAndPreserveTheIncludedCalendar() throws Exception {
        CalendarData base = example();
        LocalDate removed = LocalDate.of(2027, 1, 1);
        LocalDate added = LocalDate.of(2027, 1, 2);
        CalendarData corrected = base.withCorrection(removed, List.of()).withCorrection(added, List.of(RSU, VETRO));
        assertTrue(corrected.isCorrected(removed));
        assertTrue(corrected.isCorrected(added));
        assertTrue(corrected.on(removed).isEmpty());
        assertEquals(List.of(PLASTICA, VETRO), corrected.originalOn(removed));
        assertEquals(List.of(RSU, VETRO), corrected.on(added));
        assertEquals(List.of(PLASTICA, VETRO), base.on(removed));
        assertEquals(added, corrected.after(removed.minusDays(1)));
        var rules = List.of(new ReminderRules.Rule(VETRO, LocalTime.of(20, 0)));
        assertEquals(Instant.parse("2027-01-01T19:00:00Z"),
            ReminderRules.next(corrected, rules, Instant.parse("2026-12-31T10:00:00Z")));

        StringWriter out = new StringWriter();
        CalendarExport.write(out, corrected, 2027, Instant.parse("2026-12-01T10:03:00Z"));
        assertFalse(out.toString().contains("UID:mapello-20270101@"));
        assertTrue(out.toString().contains("UID:mapello-20270102@"));
        assertTrue(out.toString().contains("\\nCorrezione personale\r\n"));

        CalendarData restored = corrected.withCorrection(removed, null).withCorrection(added, null);
        assertFalse(restored.isCorrected(removed));
        assertFalse(restored.isCorrected(added));
        assertEquals(base.on(removed), restored.on(removed));
        assertTrue(restored.on(added).isEmpty());
        assertThrows(IllegalArgumentException.class,
            () -> base.withCorrection(LocalDate.of(2028, 1, 1), List.of(RSU)));
    }

    private CalendarData example() {
        var pickups = new TreeMap<LocalDate, List<CalendarData.Kind>>();
        pickups.put(LocalDate.of(2026, 1, 1), List.of(CARTA));
        pickups.put(LocalDate.of(2027, 1, 1), List.of(PLASTICA, VETRO));
        pickups.put(LocalDate.of(2027, 1, 3), List.of(CARTA));
        return new CalendarData(pickups);
    }
}
