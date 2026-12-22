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
