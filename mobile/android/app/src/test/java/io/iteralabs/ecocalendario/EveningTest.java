package io.iteralabs.ecocalendario;

import static org.junit.Assert.*;
import static io.iteralabs.ecocalendario.CalendarData.Kind.*;
import java.time.*;
import java.util.*;
import org.junit.Test;

public class EveningTest {
    @Test public void doneSkipsJustTheMatchingPickupEvenForDelayedAlarms() {
        var pickup = LocalDate.of(2027,1,8);
        var map = new TreeMap<LocalDate,List<CalendarData.Kind>>();
        map.put(pickup, List.of(CARTA, ORGANICO));
        map.put(pickup.plusDays(1), List.of(ORGANICO));
        var data = new CalendarData(map);
        var rules = List.of(new ReminderRules.Rule(null,LocalTime.of(20,0)),
            new ReminderRules.Rule(CARTA,LocalTime.of(22,0)));
        var now = Instant.parse("2027-01-07T18:00:00Z");
        var first = now.plusSeconds(3600);
        assertEquals(first, ReminderRules.next(data, rules, now, null));
        assertEquals(first.plusSeconds(86400), ReminderRules.next(data, rules, now, pickup));
        assertTrue(ReminderRules.due(data,rules,first,first.plusSeconds(18000),pickup).isEmpty());
        assertEquals(List.of(CARTA, ORGANICO), ReminderRules.due(data,rules,first,first.plusSeconds(18000),null));
        assertEquals(List.of(ORGANICO), ReminderRules.due(data,rules,first.plusSeconds(86400),first.plusSeconds(86400),pickup));
    }
    @Test public void stripsOnlySpokenQuestionPrefix() {
        assertEquals("vasetto",GuideSearch.spokenQuery("Dove butto il vasetto?"));
        assertEquals("olio",GuideSearch.spokenQuery("Dove devo buttare l’olio?"));
        assertEquals("carta da forno",GuideSearch.spokenQuery("Carta da forno"));
        assertEquals("",GuideSearch.spokenQuery(null));
    }
}
