package io.iteralabs.ecocalendario;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;
import static io.iteralabs.ecocalendario.CalendarData.Kind;
import static org.junit.Assert.*;

public final class WidgetContentTest {
    private final LocalDate tonight = LocalDate.of(2027, 1, 7);
    private final LocalDate pickup = tonight.plusDays(1);

    @Test public void townsKeepMorningAndUseLocalVoiceData() {
        for (var id : List.of("acireale","ron1","ron2","mascali")) {
            int hour = id.equals("acireale") ? 9 : id.equals("mascali") ? 4 : 6;
            LocalDate day = LocalDate.of(2027,1,id.equals("ron2") ? 5 : 4);
            var town = new AciSchedule(id,Map.of(day,"Organico"),Map.of());
            var closing = java.time.LocalTime.of(hour,0);
            var before = new WidgetContent(null,day,false,town,1,false,closing.minusMinutes(1));
            assertEquals("Organico",before.card(false).title());
            assertTrue(before.week(7).rows().get(0).contains("Organico"));
            assertEquals("Nessun ritiro",new WidgetContent(null,day,false,town,1,false,closing).card(true).title());
            String answer = CalendarQuery.PICKUP_TODAY.localAnswer(town,day);
            assertTrue(answer.contains(town.label()));
            if (id.equals("mascali")) {
                assertTrue(answer.contains("22:00 della sera prima alle 04:00"));
                assertTrue(before.card(true).detail().contains("04:00"));
                assertTrue(before.week(7).footer().contains("22:00 alle 04:00"));
            }
            assertTrue(answer.contains("Organico"));
            assertTrue(CalendarQuery.EXPOSURE_TONIGHT.localAnswer(town,day).contains("Nessun ritiro"));
            var skipped = new AciSchedule(id,town.days,Map.of(day,""));
            assertEquals(day.plusDays(1),skipped.featured(day,closing.minusMinutes(1)));
            assertTrue(CalendarQuery.PICKUP_TOMORROW.localAnswer(town,LocalDate.of(2027,12,31)).contains("non disponibile"));
        }
    }

    private CalendarData sample() {
        var dates = new TreeMap<LocalDate, List<Kind>>();
        dates.put(tonight, List.of(Kind.ORGANICO));
        dates.put(pickup, List.of(Kind.PLASTICA, Kind.VETRO));
        dates.put(tonight.plusDays(7), List.of(Kind.CARTA));
        dates.put(tonight.plusDays(8), List.of(Kind.RSU));
        return new CalendarData(dates);
    }

    @Test public void exposureWindowIsSevenEveningsFromTonight() {
        var content = new WidgetContent(sample(), tonight, false);
        assertEquals("Sacco PLT · Vetro", content.card(true).title());
        assertTrue(content.card(false).detail().contains("8 gen"));
        var week = content.week(7);
        assertEquals(2, week.rows().size());
        assertEquals("Stasera   Sacco PLT · Vetro", week.rows().get(0));
        assertTrue(week.rows().get(1).contains("13   Carta"));
        assertTrue(week.footer().isEmpty());
    }

    @Test public void removalRestoreAndDoneStatusAreReflected() {
        CalendarData base = sample();
        var edited = base.withCorrection(pickup, List.of());
        var content = new WidgetContent(edited, tonight, true);
        assertEquals("Stasera niente", content.card(true).title());
        assertTrue(content.card(false).detail().contains("Carta"));
        assertTrue(content.card(false).detail().contains("Correzione"));
        assertEquals(1, content.week(7).rows().size());
        assertTrue(content.week(7).footer().contains("Modifiche"));
        var restored = new WidgetContent(edited.withCorrection(pickup, null), tonight, true);
        assertEquals("Già esposto", restored.card(true).detail());
        assertTrue(restored.week(7).rows().get(0).endsWith("✓"));
        assertFalse(restored.week(7).rows().get(1).endsWith("✓"));
    }

    @Test public void overflowIsCountedWithoutInventingDates() {
        var content = new WidgetContent(sample().withCorrection(pickup.plusDays(1), List.of(Kind.ORGANICO)),
                tonight, false);
        assertEquals(2, content.week(2).rows().size());
        assertTrue(content.week(2).footer().contains("+1"));
        assertTrue(content.week(2).rows().get(1).contains("*"));
        assertTrue(content.week(2).rows().get(1).contains("Umido"));
    }

    @Test public void partialCoverageAndUnknownYearAreNotEmptyEvenings() {
        var data = new CalendarData(CalendarFile.parse("ECO1;prova;Città di prova;2027-01-08;2027-01-10\n"
                + "2027-01-08;CARTA\n"), Map.of());
        var content = new WidgetContent(data, tonight, false);
        assertTrue(content.card(false).heading().startsWith("Città di prova"));
        assertTrue(content.week(7).heading().startsWith("Città di prova"));
        assertTrue(content.week(7).footer().contains("parziali"));
        var unknown = new WidgetContent(data, tonight.plusDays(3), false);
        assertEquals("Date non disponibili", unknown.card(true).title());
        assertEquals(List.of("Date non disponibili"), unknown.week(7).rows());
        assertFalse(unknown.card(false).detail().contains("Silea"));
    }
}
