package io.iteralabs.ecocalendario;

import android.content.Context;
import java.io.IOException;
import android.util.JsonReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only verified packaging after manual review. A material family alone never describes a product. */
final class Packaging {
    record Rule(List<String> codes, List<String> terms, String it, String type, String query) {}
    record Part(String name, Rule rule, String problem) {}
    static final int LIMIT = 500;
    static final String DRAFT_WARNING = "Solo per imballaggi vuoti e senza simboli di pericolo";
    private static final Pattern DANGER = Pattern.compile(
        "\\b(?:nociv\\w*|irritant\\w*|poison\\w*|pericol\\w*|infiammabil\\w*|corrosiv\\w*|compostabil\\w*|biodegradabil\\w*|vernic\\w*|farmac\\w*"
        + "|medicinal\\w*|tossic\\w*|esplosiv\\w*|solvent\\w*|pesticid\\w*|non riciclabil\\w*|non riciclare|non recyclable"
        + "|cart[ae] (?:oleat[ae]|plastificat[ae]|da forno|termic(?:a|he))|scontrin[oi]|bicchier[ei] (?:di |in )?(?:vetro|gl ?7[012])"
        + "|cristall[oi]|pyrex|giocattol[oi]|posat[ae] (?:monouso )?(?:di |in )?(?:plastica|pp ?0?5|ps ?0?6)|ceramic(?:a|he)|specchi[o]?"
        + "|waxed paper|baking paper|laminated paper|receipts?|drinking glass|crystal|toys?|plastic cutlery|ceramics?|mirrors?"
        + "|danger\\w*|flammable|hazard\\w*|toxic|paint|medication|medicine|not recyclable|do not recycle)\\b");
    private static final Pattern BEVERAGE = Pattern.compile(
        "\\b(?:carton[ei] (?:per |di |del )?(?:bevand[ae]|latte|succhi|succo|vino)|beverage carton|drink carton|milk carton|juice carton|tetra ?pak)\\b");
    static final String NUMBER_GAP = "\\h*(?:[:–-]\\h*)?";
    private static final Pattern CODE = Pattern.compile(
        "(?<![A-Z0-9/–-])([A-Z]+(?:\\s*[–/-]\\s*[A-Z]+)?)" + NUMBER_GAP + "([0-9]+)(?![A-Z0-9])");
    private static final Pattern POLYMER = Pattern.compile("(PET|HDPE|LDPE|PE-HD|PE-LD|PP|PS|PVC)\\d+");
    private static final Pattern METAL_TERM = Pattern.compile("\\b(?:metallo|metal)\\b");
    private static final String UNKNOWN = "Codice o materiale non verificato. Controlla l’etichetta.";
    private static final String SEPARATE = "Separa i componenti, uno per riga.";
    private Packaging() {}

    static List<Packaging.Rule> rules(Context context) throws IOException {
        List<Packaging.Rule> rules = new ArrayList<>();
        try (JsonReader in = new JsonReader(new InputStreamReader(context.getAssets().open("packaging.json"),
                StandardCharsets.UTF_8))) {
            in.beginArray();
            while (in.hasNext()) {
                List<String> codes = new ArrayList<>(), terms = new ArrayList<>();
                String it="", query="", type="";
                in.beginObject();
                while (in.hasNext()) {
                    String field = in.nextName();
                    switch (field) {
                        case "codes", "terms" -> {
                            List<String> values = field.equals("codes") ? codes : terms;
                            in.beginArray();
                            while (in.hasNext()) values.add(in.nextString());
                            in.endArray();
                        }
                        case "it" -> it=in.nextString();
                        case "type" -> type=in.nextString();
                        case "query" -> query=in.nextString();
                        default -> in.skipValue();
                    }
                }
                in.endObject();
                if (it.isEmpty() || query.isEmpty() || type.isEmpty()) throw new IOException("Incomplete label rule");
                rules.add(new Packaging.Rule(codes,terms,it,type,query));
            }
            in.endArray();
        }
        return rules;
    }

    private static String words(String raw) {
        return Normalizer.normalize(raw,Normalizer.Form.NFD).replaceAll("\\p{M}+","")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }

    static String compact(String code) {
        return code.toUpperCase(Locale.ROOT).replaceAll("\\h+","").replaceFirst("(?<=[A-Z])[:–-](?=\\d+$)","");
    }

    static String knownCode(List<Rule> rules,String input) {
        String key = compact(input);
        for (Rule rule : rules)
            for (String code : rule.codes) if (compact(code).equals(key)) return code;
        return null;
    }

    static List<Part> review(List<Rule> rules, String input) {
        List<Part> parts = new ArrayList<>();
        if (input.length() > LIMIT || input.codePoints().anyMatch(cp -> "⚠☠🔥☢☣".indexOf(cp) >= 0) || DANGER.matcher(words(input)).find()) {
            parts.add(new Part("Controllo necessario",null,
                "Non usare la lettura dei codici per questo imballaggio. Verifica le istruzioni ufficiali."));
            return parts;
        }
        for (String name : input.split("[,;\\r\\n]+")) {
            if (!name.trim().isEmpty()) parts.add(resolve(rules,name.trim()));
        }
        if (parts.isEmpty()) parts.add(new Part("Nessun componente",null,UNKNOWN));
        return parts;
    }

    private static Part resolve(List<Rule> rules, String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        String phrase = " " + words(name) + " ";
        Matcher codes = CODE.matcher(upper);
        Rule matched = null;
        StringBuffer rest = new StringBuffer();
        boolean beverage = false;
        while (codes.find()) {
            String key = compact(codes.group());
            Rule hit = null;
            for (Rule rule : rules) {
                for (String code : rule.codes) if (compact(code).equals(key)) hit = rule;
            }
            if (hit == null) return new Part(name,null,UNKNOWN);
            if (key.startsWith("C/PAP")) {
                if (!BEVERAGE.matcher(phrase).find())
                    return new Part(name,null,"Se è un cartone per bevande, scrivi «cartone per bevande» prima del codice.");
                beverage = true;
            }
            if (matched != null && matched != hit) return new Part(name,null,SEPARATE);
            matched = hit;
            codes.appendReplacement(rest," ");
        }
        codes.appendTail(rest);
        if (rest.toString().matches(".*[0-9/].*")) return new Part(name,null,UNKNOWN);
        String remaining = " " + words(rest.toString()) + " ";
        if (matched != null && METAL_TERM.matcher(remaining).find()
                && !matched.codes.contains("FE 40") && !matched.codes.contains("ALU 41"))
            return new Part(name,null,SEPARATE);
        if (beverage) remaining = BEVERAGE.matcher(remaining).replaceAll(" ");
        for (Rule rule : rules) for (String code : rule.codes) {
            String prefix = words(code.replaceAll("[0-9]+",""));
            if (remaining.contains(" " + prefix + " ")) return new Part(name,null,UNKNOWN);
        }
        // Only match a generic term outside of a more specific expression.
        // For example, "cartone per bevande" is different from plain "cartone".
        while (true) {
            Rule best = null;
            String longest = "";
            for (Rule rule : rules) for (String term : rule.terms) {
                String token = " " + words(term) + " ";
                if (token.length() > 2 && token.length() > longest.length() && remaining.contains(token)) {
                    best = rule;
                    longest = token;
                }
            }
            if (best == null) break;
            if (matched == null) matched = best;
            else if (!compatible(matched,best,longest.trim()))
                return new Part(name,null,"Controlla codice e materiale. " + SEPARATE);
            remaining = remaining.replace(longest," ");
        }
        return new Part(name,matched,matched == null ? UNKNOWN : null);
    }

    // Plastics, metals and beverage cartons share a collection but have distinct materials.
    private static boolean compatible(Rule code,Rule description,String term) {
        if (code == description) return true;
        if (!code.type.equals(description.type)) return false;
        if (!"PLASTICA".equals(code.type)) return true;
        return switch (term) {
            case "plastica","plastic" -> code.codes.stream().anyMatch(value -> POLYMER.matcher(compact(value)).matches());
            case "polietilene","polyethylene" -> code.codes.contains("HDPE 2") || code.codes.contains("LDPE 4");
            default -> false;
        };
    }
}
