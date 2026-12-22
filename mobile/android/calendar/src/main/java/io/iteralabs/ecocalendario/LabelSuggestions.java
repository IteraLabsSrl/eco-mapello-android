package io.iteralabs.ecocalendario;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Completions only. Neither OCR nor the routing rules apply these automatically. */
final class LabelSuggestions {
    record Option(int start, int end, String value, String material, int rank) {
        String title() {
            return value.equalsIgnoreCase(material) ? material : value + " · " + material;
        }
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}/:–-]+");
    private static final Pattern SUFFIX = Pattern.compile(Packaging.NUMBER_GAP+"[0-9OoIiLl]{1,3}(?![\\p{L}\\p{N}])");
    private LabelSuggestions() {}

    static List<Option> find(List<Packaging.Rule> rules, String draft, int cursor) {
        List<Option> options = new ArrayList<>();
        if (cursor < 1 || cursor > draft.length() || draft.length() > Packaging.LIMIT) return options;
        int end = cursor;
        while (end < draft.length() && isToken(draft.charAt(end))) end++;
        // Tapping the letters of "PTE 01" must not leave the old number behind.
        Matcher number = SUFFIX.matcher(draft).region(end,draft.length());
        if (number.lookingAt()) end = number.end();
        int from = end;
        while (from > 0 && end-from < 48 && ",;\r\n".indexOf(draft.charAt(from-1)) < 0) from--;
        Matcher tokens = WORD.matcher(draft).region(from,end);
        while (tokens.find()) {
            int start = tokens.start();
            if (start >= cursor || (start > 0 && isToken(draft.charAt(start-1)))) continue;
            String fragment = draft.substring(start,end).trim();
            if (!fragment.matches("[\\p{L}\\p{N}/\\h:–-]+")) continue;
            String key = Packaging.compact(fragment);
            if (!Character.isLetter(key.charAt(0))) continue;
            String normalized = GuideSearch.normalize(fragment);
            String repaired = key.replaceFirst("[IL]$","1").replaceFirst("O(?=[0-9]$)","0");
            String digits = key.replaceAll("\\D","");
            for (var rule : rules) {
                for (String code : rule.codes()) {
                    String target = Packaging.compact(code);
                    if (target.equals(key) && fragment.matches("(?i)[a-z]+([/-][a-z]+)?"+Packaging.NUMBER_GAP+"\\d+")) {
                        return new ArrayList<>();
                    }
                    // Suggest OCR lookalikes in the numeric suffix, never change actual digits.
                    boolean prefix = target.startsWith(key);
                    if (!prefix && !target.equals(repaired)) {
                        if (key.length()<3) continue;
                        if (digits.isEmpty()) {
                            if (!GuideSearch.oneEdit(key,target.replaceAll("[0-9]",""))) continue;
                        } else if (!digits.equals(target.replaceAll("\\D","")) || !GuideSearch.oneEdit(key,target)) {
                            continue;
                        }
                    }
                    options.add(new Option(start,end,code,rule.it(),prefix || target.equals(repaired) ? 0 : 2));
                }
                if (normalized.length() < 3 || !fragment.matches("[\\p{L} \\t]+")) continue;
                for (String term : rule.terms()) {
                    String target = GuideSearch.normalize(term);
                    if (target.equals(normalized)) return new ArrayList<>();
                    boolean prefix = target.startsWith(normalized);
                    if (prefix || (normalized.length() >= 5 && GuideSearch.oneEdit(normalized,target))) {
                        options.add(new Option(start,end,term,rule.it(),prefix ? 1 : 3));
                    }
                }
            }
        }
        options.sort(Comparator.comparingInt(Option::rank).thenComparingInt(Option::start));
        List<Option> result = new ArrayList<>();
        for (Option option : options) {
            if (!result.isEmpty() && result.get(0).rank() < 2 && option.rank() >= 2) break;
            if (result.stream().noneMatch(o -> o.material().equals(option.material())
                    && o.value().replace(" 0"," ").equals(option.value().replace(" 0"," ")))) result.add(option);
            if (result.size() == 3) break;
        }
        return result;
    }

    private static boolean isToken(char c) {
        return Character.isLetterOrDigit(c) || "/:–-".indexOf(c) >= 0;
    }
}
