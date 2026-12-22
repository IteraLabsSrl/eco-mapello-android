package io.iteralabs.ecocalendario;

import android.content.Context;
import android.util.JsonReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;

final class GuideSearch {
    record Item(String title, String key, String englishKey, List<String> words, String type) {
        Item(String title, String searchText, String type) {
            this(title, normalize(title), "", Arrays.asList(normalize(searchText).split(" ")), type);
        }

        String destination() {
            return switch (type) {
                case "CENTRO" -> "Centro di raccolta";
                case "PILE" -> "Contenitori dedicati alle pile esauste";
                case "FARMACI" -> "Contenitori per farmaci scaduti in farmacia o ambulatorio";
                case "ABITI" -> "Contenitori per abiti, tessili e accessori usati";
                default -> CalendarData.Kind.valueOf(type).label;
            };
        }
    }

    record Result(List<Item> matches, List<Item> suggestions) {}

    // Keep material names and qualifiers such as "sporco", "vuoto", "non" and "senza".
    private static final Set<String> FILLERS = new HashSet<>(Arrays.asList((
        "il lo la l le li gli i un uno una del dello della dell delle degli dei di d a al allo alla all alle agli ai "
        + "da dal dalla dall dalle dai in nel nella nell nello nei nelle per e o dove come si va vanno posso "
        + "devo ho butto buttare butta buttano getto getta gettare gettano metto mettere smaltisco smaltire "
        + "smaltisce smaltiscono riciclo riciclare conferisco conferire cerca favore grazie vorrei sapere mapello "
        + "where how do does should could would may we you throw away put discard dispose recycle recycling "
        + "of please my the these this those an to go goes is are and or search for").split(" ")));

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
                items.add(entry(title,english,aliases,type));
            }
            input.endArray();
        } catch (IOException e) {
            throw new IllegalStateException("Guida locale mancante", e);
        }
        return items;
    }

    static Item entry(String title, String english, List<String> aliases, String type) {
        // "Senza tappo" describes the bottle, not the destination of the cap.
        String subject = title.replaceFirst("(?i)\\s*,?\\s+senza\\s+.*$", "");
        String other = english.replaceFirst("(?i),[^,]+ removed$", "");
        String indexed = normalize(subject + " " + other + " " + String.join(" ", aliases));
        return new Item(title, normalize(title), normalize(english), Arrays.asList(indexed.split(" ")), type);
    }

    static List<Item> matches(List<Item> items, String query) {
        return search(items, query).matches();
    }

    static Result search(List<Item> items, String query) {
        List<Item> matches = new ArrayList<>(), suggestions = new ArrayList<>();
        String phrase = normalize(query).replaceAll("\\bcan (?:i|we|you)\\b", " ");
        List<String> words = new ArrayList<>();
        for (String word : phrase.split(" ")) {
            if (!word.isEmpty() && !FILLERS.contains(word)) words.add(word);
        }
        if (words.isEmpty()) return new Result(matches, suggestions);
        for (Item item : items) {
            if (item.key().equals(phrase) || item.englishKey().equals(phrase)) {
                matches.add(item);
                continue;
            }
            if (!words.contains("non") && item.words().contains("non")
                && (words.contains("compostabile") || words.contains("compostabili") || words.contains("compostable"))) continue;
            int missed = 0;
            for (String word : words) {
                if (contains(item, word)) continue;
                if (++missed > 1 || !similar(item, word)) {
                    missed = 2;
                    break;
                }
            }
            if (missed == 0) matches.add(item);
            else if (missed == 1 && suggestions.size() < 3) suggestions.add(item);
        }
        if (!matches.isEmpty()) suggestions.clear();
        return new Result(matches, suggestions);
    }

    private static boolean contains(Item item, String word) {
        if (word.equals("used") && item.words().contains("spent")) return true;
        for (String token : item.words()) {
            if (word.equals(token) || plural(word,token) || plural(token,word)) return true;
        }
        return false;
    }

    private static boolean plural(String singular, String plural) {
        int n = singular.length();
        if (n < 3) return false;
        if (plural.length() == n + 1 && plural.endsWith("s") && plural.startsWith(singular)) return true;
        // foglio → fogli, olio → oli
        if (n >= 4 && singular.endsWith("io") && n == plural.length()+1 && singular.startsWith(plural)) return true;
        if (singular.endsWith("y") && plural.endsWith("ies") && plural.length() == n + 2)
            return singular.regionMatches(0,plural,0,n-1);
        if (singular.endsWith("x") && plural.endsWith("es") && plural.length() == n + 2)
            return plural.startsWith(singular);
        if (n < 4 || n != plural.length() || !singular.regionMatches(0,plural,0,n-1)) return false;
        return (singular.endsWith("a") && plural.endsWith("e"))
            || ((singular.endsWith("o") || singular.endsWith("e")) && plural.endsWith("i"));
    }

    private static boolean similar(Item item, String word) {
        if (word.length() < 3) return false;
        for (String token : item.words()) {
            if (token.startsWith(word)) return true;
            if (word.length() >= 5 && token.length() >= 5 && oneEdit(word, token)) return true;
        }
        return false;
    }

    // One insertion, deletion, substitution or adjacent transposition. Never choose a bin from a typo.
    static boolean oneEdit(String a, String b) {
        if (a.length() > b.length()) return oneEdit(b,a);
        int n = a.length();
        if (b.length() - n > 1) return false;
        int i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        if (i == n) return true;
        if (n != b.length()) return a.regionMatches(i,b,i+1,n-i);
        return a.regionMatches(i+1,b,i+1,n-i-1)
            || (i+1 < n && a.charAt(i) == b.charAt(i+1) && a.charAt(i+1) == b.charAt(i)
                && a.regionMatches(i+2,b,i+2,n-i-2));
    }

    static String spokenQuery(String value) {
        if (value == null) return "";
        String phrase = normalize(value);
        return phrase.replaceFirst("^(?:(?:dove (?:lo |la |li |le )?(?:devo )?(?:butto|buttare|metto|smaltisco|va|si butta|si getta)|come (?:smaltisco|si smaltisce)|cerca) )?(?:(?:un|una|uno|il|lo|la|le|i|gli|l) )?", "").trim();
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
