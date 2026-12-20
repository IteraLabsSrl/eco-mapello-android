package io.iteralabs.ecocalendario;

import static org.junit.Assert.*;
import static io.iteralabs.ecocalendario.CalendarData.*;
import java.util.*;
import java.time.*;
import org.junit.Test;

public class CalendarDataTest {
    private CalendarData sample() {
        TreeMap<LocalDate,List<Kind>> pickups = new TreeMap<>();
        pickups.put(LocalDate.parse("2026-12-30"), Arrays.asList(Kind.CARTA,Kind.ORGANICO));
        pickups.put(LocalDate.parse("2027-01-02"), Collections.singletonList(Kind.RSU));
        pickups.put(LocalDate.parse("2027-05-03"), Collections.singletonList(Kind.RSU));
        return new CalendarData(pickups);
    }

    @Test public void exposureIsTheEveningBeforePickup() {
        assertEquals("2027-01-01T19:00:00Z", sample().nextReminder(Instant.parse("2026-12-31T12:00:00Z"),LocalTime.of(20,0)).toInstant().toString());
    }
    @Test public void summerTimeAndHolidayRecovery() {
        assertEquals("2027-05-02T18:00:00Z", sample().nextReminder(Instant.parse("2027-05-01T12:00:00Z"),LocalTime.of(20,0)).toInstant().toString());
    }
    @Test public void unknownYearAndEndOfData() {
        assertFalse(sample().covers(LocalDate.parse("2028-01-01")));
        assertNull(sample().nextReminder(Instant.parse("2027-05-02T19:00:00Z"),LocalTime.of(20,0)));
    }

    @Test public void morningReminderKeepsMinutesAndSkipsDaysWithoutPickup() {
        ZonedDateTime next = sample().nextReminder(Instant.parse("2026-12-30T06:00:00Z"), LocalTime.of(7, 42));
        assertEquals(ZonedDateTime.parse("2027-01-01T07:42+01:00[Europe/Rome]"), next);
    }

    @Test public void lateDeliveryCountsUntilTheBinsMustBeOut() {
        Instant scheduled = Instant.parse("2027-01-01T22:58:00Z");
        LocalDate pickup = LocalDate.parse("2027-01-02");
        assertEquals(pickup, sample().reminderPickup(scheduled, Instant.parse("2027-01-01T22:59:59Z")));
        assertNull(sample().reminderPickup(scheduled, Instant.parse("2027-01-01T22:57:59Z")));
        assertEquals(pickup, sample().reminderPickup(scheduled, Instant.parse("2027-01-01T23:10:00Z")));
        assertEquals(pickup, sample().reminderPickup(scheduled, Instant.parse("2027-01-02T04:29:59Z")));
        assertNull(sample().reminderPickup(scheduled, Instant.parse("2027-01-02T04:30:00Z")));
        Instant restDay = Instant.parse("2027-01-02T19:00:00Z");
        assertNull(sample().reminderPickup(restDay, restDay));
    }

    @Test public void reminderUsesRomeAcrossTheSpringClockChange() {
        TreeMap<LocalDate, List<Kind>> pickups = new TreeMap<>();
        pickups.put(LocalDate.parse("2027-03-29"), List.of(Kind.CARTA));
        var data = new CalendarData(pickups);
        ZonedDateTime next = data.nextReminder(Instant.parse("2027-03-28T01:15:00Z"), LocalTime.of(2, 30));
        assertEquals(ZonedDateTime.parse("2027-03-28T03:30+02:00[Europe/Rome]"), next);
    }

    @Test public void delayedDeliveryDuringTheRepeatedAutumnHourStillMatches() {
        TreeMap<LocalDate, List<Kind>> pickups = new TreeMap<>();
        LocalDate pickup = LocalDate.parse("2027-11-01");
        pickups.put(pickup, List.of(Kind.CARTA));
        var data = new CalendarData(pickups);
        ZonedDateTime next = data.nextReminder(Instant.parse("2027-10-30T23:30:00Z"), LocalTime.of(2, 30));
        assertEquals(ZonedDateTime.parse("2027-10-31T02:30+02:00[Europe/Rome]"), next);
        assertEquals(pickup, data.reminderPickup(next.toInstant(), Instant.parse("2027-10-31T01:05:00Z")));
    }

    @Test public void relativeQueriesSeparateExposureFromPickupAcrossNewYear() {
        LocalDate newYearsDay = LocalDate.parse("2027-01-01");
        CalendarQuery.Result today = CalendarQuery.PICKUP_TODAY.resolve(sample(), newYearsDay);
        CalendarQuery.Result tomorrow = CalendarQuery.PICKUP_TOMORROW.resolve(sample(), newYearsDay);
        CalendarQuery.Result tonight = CalendarQuery.EXPOSURE_TONIGHT.resolve(sample(), newYearsDay);
        CalendarQuery.Result tomorrowNight = CalendarQuery.EXPOSURE_TOMORROW.resolve(sample(), newYearsDay);
        assertEquals("Nessuna raccolta", today.summary());
        assertEquals("Residuo", tomorrow.summary());
        assertEquals(tomorrow.pickup(), tonight.pickup());
        assertEquals(newYearsDay, tonight.day());
        assertEquals("Niente da esporre", tomorrowNight.summary());
    }

    @Test public void missingPickupYearIsDifferentFromANoPickupDay() {
        LocalDate newYearsEve = LocalDate.parse("2027-12-31");
        assertTrue(CalendarQuery.PICKUP_TODAY.resolve(sample(), newYearsEve).available());
        CalendarQuery.Result tonight = CalendarQuery.EXPOSURE_TONIGHT.resolve(sample(), newYearsEve);
        assertFalse(tonight.available());
        assertEquals("Calendario non disponibile", tonight.summary());
    }
}
