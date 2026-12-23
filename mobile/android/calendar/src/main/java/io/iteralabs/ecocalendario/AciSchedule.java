package io.iteralabs.ecocalendario;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.time.LocalDate;
import org.json.*;

final class AciSchedule {
    final String town;
    static final String PATH = "/eco-mapello/town/v1";
    String label() { return ron() ? "Roncadelle · Zona " + town.substring(3) : town.equals("mascali") ? "Mascali" : "Acireale"; }
    boolean ron() { return town.startsWith("ron"); }
    boolean overnight() { return ron() || town.equals("mascali"); }
    int closingHour() { return ron() ? 6 : town.equals("mascali") ? 4 : 9; }
    String deadline() { return "0" + closingHour() + ":00"; }
    String hours(String join) {
        return (ron() ? "21:00" : town.equals("mascali") ? "22:00" : "02:00") + join + deadline();
    }
    final Map<LocalDate,String> days;
    final Map<LocalDate,String> edits;
    AciSchedule(Map<LocalDate,String> days,Map<LocalDate,String> edits) {
        this("acireale",days,edits);
    }
    AciSchedule(String town,Map<LocalDate,String> days,Map<LocalDate,String> edits) {
        this.town = town;
        this.days = days;
        this.edits = edits;
    }
    static AciSchedule load(Context c) { return load(c,"acireale"); }
    static AciSchedule load(Context c,String town) {
        boolean acireale = town.equals("acireale");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open(acireale ? "schedule.json" : town+".json"),"UTF-8"))) {
            StringBuilder buffer = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) buffer.append(line);
            return new AciSchedule(town,read(buffer.toString(),town),read(c.getSharedPreferences("towns",Context.MODE_PRIVATE).getString(acireale ? "edits" : town+".edits","{}"),town));
        } catch(IOException | JSONException | RuntimeException e) {
            return new AciSchedule(town,null,Collections.emptyMap());
        }
    }
    static Map<LocalDate,String> read(String json,String town) throws JSONException {
        boolean ron = town.startsWith("ron"), mascali = town.equals("mascali");
        JSONObject data = new JSONObject(json);
        Map<LocalDate,String> result = new HashMap<>();
        Iterator<String> keys = data.keys();
        while(keys.hasNext()) {
            String key = keys.next();
            JSONArray ids = data.getJSONArray(key);
            StringJoiner names = new StringJoiner(" · ");
            for(int i=0; i<ids.length(); i++) names.add(switch(ids.getString(i)) {
                case "ORGANICO" -> "Organico";
                case "PLASTICA" -> mascali ? "Plastica e alluminio" : "Plastica";
                case "CARTA" -> "Carta e cartone";
                case "METALLO" -> "Metallo";
                case "RSU" -> ron ? "Indifferenziato" : "Secco residuo";
                case "VETRO" -> ron ? "Vetro e metalli" : "Vetro";
                case "VERDE" -> "Sfalci su prenotazione";
                case "INGOMBRANTI" -> "Ingombranti su prenotazione";
                case "PANNOLINI" -> ron ? "Pannolini su prenotazione" : mascali ? "Pannolini (sacco separato)" : "Pannolini";
                default -> throw new JSONException("Materiale sconosciuto");
            });
            result.put(LocalDate.parse(key),names.toString());
        }
        return result;
    }
    /** Local cutoffs shared by the TV, widgets and Wear. A single device may show several towns. */
    static java.time.LocalDateTime nextTransition(java.time.ZonedDateTime now) {
        LocalDate day = now.toLocalDate();
        for (int hour : new int[]{4,6,9}) {
            if (now.getHour() < hour) return day.atTime(hour,0);
        }
        return day.plusDays(1).atStartOfDay();
    }
    LocalDate featured(LocalDate date, java.time.LocalTime time) {
        String today = materials(date);
        return time.getHour() < closingHour() && today != null && !today.isEmpty() ? date : date.plusDays(1);
    }
    String summary(LocalDate day) {
        String text = materials(day);
        return text == null ? "Date non disponibili" : text.isEmpty() ? "Nessun ritiro" : text;
    }
    String materials(LocalDate date) {
        if (days == null || date.getYear() < 2026 || date.getYear() > 2027) return null;
        return edits.getOrDefault(date,days.getOrDefault(date,""));
    }
}
