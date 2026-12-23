package io.iteralabs.ecocalendario;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import static io.iteralabs.ecocalendario.CalendarData.*;

/** Mapello uses set-out evenings. Other towns use pickup dates, including active mornings. */
final class WidgetContent {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d", IT);
    record Card(String heading, String title, String detail) {}
    record Week(String heading, List<String> rows, String footer) {}

    private final CalendarData data;
    private final LocalDate tonight;
    private final boolean done;
    private final LocalDate first;
    private final AciSchedule aci;
    final int id;
    final boolean rotate;
    String town() { return aci == null ? "mapello" : aci.town; }
    String label() { return aci == null ? data.municipality() : Towns.label(town()); }
    boolean acireale() { return aci != null; }

    WidgetContent(CalendarData data, LocalDate tonight, boolean done) {
        this(data,tonight,done,null,0,false);
    }

    WidgetContent(CalendarData data, LocalDate tonight, boolean done, AciSchedule aci, int id, boolean rotate) {
        this(data,tonight,done,aci,id,rotate,java.time.LocalTime.NOON);
    }

    WidgetContent(CalendarData data, LocalDate tonight, boolean done, AciSchedule aci, int id, boolean rotate, java.time.LocalTime time) {
        this.first = aci == null ? tonight.plusDays(1) : aci.featured(tonight,time);
        this.aci = aci;
        this.id = id;
        this.rotate = rotate;
        this.data = data;
        this.tonight = tonight;
        this.done = done;
    }

    private String materials(LocalDate pickup) {
        StringJoiner names = new StringJoiner(" · ");
        for (Kind kind : data.on(pickup)) names.add(kind.label);
        return names.toString();
    }

    private String hours() {
        return aci.hours(" alle ");
    }

    Card card(boolean compact) {
        LocalDate pickup = first;
        if (aci != null) {
            String title = aci.materials(pickup);
            String detail;
            if (title == null) detail = "Aggiorna il calendario";
            else if (title.isEmpty()) detail = "Domani";
            else if (first.equals(tonight)) detail = aci.overnight() ? "Oggi entro le " + aci.deadline() : "Oggi " + aci.hours("–");
            else if (compact) detail = (aci.overnight() ? "Stasera " : "Domani ") + aci.hours("–");
            else detail = (aci.overnight() ? "Stasera dalle " : "Domani dalle ") + hours();
            if (aci.edits.containsKey(pickup)) detail += " · Modifica";
            return new Card(label()+" · " + SHORT.format(pickup),
                title == null ? "Date non disponibili" : title.isEmpty() ? "Nessun ritiro" : title, detail);
        }
        String heading = data.municipality() + " · " + (compact ? DATE : SHORT).format(tonight);
        if (!data.covers(pickup)) {
            return new Card(heading, "Date non disponibili", "Aggiorna il calendario");
        }
        String title;
        String detail;
        if (data.on(pickup).isEmpty()) {
            title = "Stasera niente";
            LocalDate next = data.after(pickup);
            if (next == null) detail = "Nessun altro ritiro";
            else {
                detail = capital((compact ? DATE : SHORT).format(next.minusDays(1))) + " sera · " + materials(next);
                if (data.isCorrected(next)) detail += " (modifica)";
            }
        } else {
            title = materials(pickup);
            detail = done ? "Già esposto" : compact ? "Da esporre stasera" : "Stasera per " + SHORT.format(pickup);
        }
        if (data.isCorrected(pickup)) detail += compact ? " · Modifica" : " · Correzione personale";
        return new Card(heading, title, detail);
    }

    Week week(int capacity) {
        List<String> rows = new ArrayList<>();
        if (aci != null) {
            for (int i=0;i<7 && rows.size()<capacity;i++) {
                LocalDate date = first.plusDays(i);
                String label = aci.materials(date);
                if (label == null) break;
                if (label.isEmpty() && !aci.edits.containsKey(date)) continue;
                rows.add(SHORT.format(date) + (aci.edits.containsKey(date) ? "* " : " ") + (label.isEmpty() ? "Nessun ritiro" : label));
            }
            if (rows.isEmpty()) rows.add(aci.materials(first) == null ? "Date non disponibili" : "Nessun ritiro noto");
            return new Week(label()+" · Ritiri",rows,"Dalle " + hours());
        }
        int count = 0;
        int known = 0;
        boolean modified = false;
        for (int i = 0; i < 7; i++) {
            LocalDate evening = tonight.plusDays(i);
            LocalDate pickup = evening.plusDays(1);
            if (!data.covers(pickup)) continue;
            known++;
            boolean corrected = data.isCorrected(pickup);
            modified |= corrected;
            if (data.on(pickup).isEmpty()) continue;
            if (++count > capacity) continue;
            String label = (i == 0 ? "Stasera" : capital(DATE.format(evening)));
            if (corrected) label += "*";
            String status = i == 0 && done ? " ✓" : "";
            rows.add(label + "   " + materials(pickup) + status);
        }
        if (count == 0) rows.add(known == 0 ? "Date non disponibili"
                : known == 7 ? "Niente da esporre" : "Nessun ritiro nelle date note");
        StringJoiner footer = new StringJoiner(" · ");
        if (count > capacity) footer.add("+" + (count - capacity) + " in agenda");
        if (known < 7) footer.add(known == 0 ? "Aggiorna il calendario" : "Date parziali");
        if (modified) footer.add("* Modifiche personali");
        return new Week(data.municipality() + " · Prossime sere", rows, footer.toString());
    }
}
