package io.iteralabs.ecocalendario;

import android.content.Context;
import android.util.JsonReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class GuideSearch {
    record Item(String title, String searchText, String type) {
        String destination() {
            return type.equals("CENTRO") ? "Centro di raccolta" : CalendarData.Kind.valueOf(type).label;
        }
    }

    private GuideSearch() {}

    static List<Item> load(Context context) {
        List<Item> items = new ArrayList<>();
        try (JsonReader input = new JsonReader(new InputStreamReader(context.getAssets().open("guide.json"), StandardCharsets.UTF_8))) {
            input.beginArray();
            while (input.hasNext()) {
                String title = "", english = "", type = "";
                List<String> aliases = new ArrayList<>();
                input.beginObject();
                while (input.hasNext()) {
                    switch (input.nextName()) {
                        case "it" -> title = input.nextString();
                        case "en" -> english = input.nextString();
                        case "type" -> type = input.nextString();
                        case "aliases" -> {
                            input.beginArray();
                            while (input.hasNext()) aliases.add(input.nextString());
                            input.endArray();
                        }
                        default -> input.skipValue();
                    }
                }
                input.endObject();
                items.add(new Item(title, normalize(title + " " + english + " " + String.join(" ", aliases)), type));
            }
            input.endArray();
        } catch (IOException e) {
            throw new IllegalStateException("Guida locale mancante", e);
        }
        return items;
    }

    static List<Item> matches(List<Item> items, String query) {
        List<Item> matches = new ArrayList<>();
        String normalized = normalize(query);
        if (normalized.isEmpty()) return matches;
        String[] words = normalized.split(" ");
        for (Item item : items) {
            boolean match = true;
            for (String word : words) if (!item.searchText().contains(word)) {
                match = false;
                break;
            }
            if (match) matches.add(item);
        }
        return matches;
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
