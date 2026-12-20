package io.iteralabs.ecocalendario;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static io.iteralabs.ecocalendario.CalendarData.Kind.*;
import static org.junit.Assert.*;

public final class CorrectionSnapshotTest {
    private static final LocalDate FIRST = LocalDate.of(2025, 1, 1);
    private static final LocalDate LAST = LocalDate.of(2027, 12, 31);

    @Test public void transportsEveryChangeIncludingAnExplicitNoPickupDay() {
        LocalDate replaced = LocalDate.of(2027, 1, 8);
        LocalDate removed = replaced.plusDays(1);
        var snapshot = new CorrectionSnapshot(100, Map.of(replaced, List.of(CARTA, ORGANICO), removed, List.of()));
        assertEquals(snapshot, CorrectionSnapshot.decode(snapshot.encode(), FIRST, LAST));
        assertEquals("100\n2027-01-08=CARTA,ORGANICO\n2027-01-09=", new String(snapshot.encode(), StandardCharsets.UTF_8));
    }

    @Test public void emptySnapshotRepresentsRestoreAndBeatsOnlyOlderSnapshots() {
        var reset = new CorrectionSnapshot(101, Map.of());
        assertEquals(reset, CorrectionSnapshot.decode(reset.encode(), FIRST, LAST));
        assertTrue(reset.follows("phone", 100, "phone"));
        assertFalse(reset.follows("phone", 102, "phone"));
        assertFalse(reset.follows("phone", 101, "phone"));
    }

    @Test public void rejectsDuplicateEntriesAndUnknownOrOutOfRangeValues() {
        for (String invalid : List.of("0", "100\n2028-01-01=", "100\n2027-01-08=CARTA,CARTA",
                "100\n2027-01-08=ROTTAMI", "100\n2027-01-08=\n2027-01-08=VETRO", "100\n2027-01-08")) {
            assertThrows(IllegalArgumentException.class, () -> CorrectionSnapshot.decode(invalid.getBytes(StandardCharsets.UTF_8), FIRST, LAST));
        }
    }
}
