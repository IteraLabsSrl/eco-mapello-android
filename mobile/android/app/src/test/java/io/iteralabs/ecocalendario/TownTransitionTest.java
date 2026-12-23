package io.iteralabs.ecocalendario;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TownTransitionTest {
    @Test public void mascaliChangesAtFourWithNoDelayUntilRoncadelle() {
        var date = LocalDate.of(2026,12,24);
        var rome = ZoneId.of("Europe/Rome");
        var schedule = new AciSchedule("mascali",Map.of(date,"Plastica e alluminio"),Map.of());
        assertEquals(date,schedule.featured(date,LocalTime.of(3,59)));
        assertEquals(date.plusDays(1),schedule.featured(date,LocalTime.of(4,0)));
        assertEquals(date.atTime(4,0),AciSchedule.nextTransition(date.atTime(3,59).atZone(rome)));
        assertEquals(date.atTime(6,0),AciSchedule.nextTransition(date.atTime(4,0).atZone(rome)));
        assertEquals(date.atTime(9,0),AciSchedule.nextTransition(date.atTime(6,0).atZone(rome)));
        assertEquals(date.plusDays(1).atStartOfDay(),AciSchedule.nextTransition(date.atTime(9,0).atZone(rome)));
    }
}
