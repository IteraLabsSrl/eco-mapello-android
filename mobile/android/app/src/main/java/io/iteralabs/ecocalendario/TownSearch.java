package io.iteralabs.ecocalendario;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Approximate town centres are used to order suggestions, never to select a street zone. */
final class TownSearch {
    record Town(String id, String name, String province, double latitude, double longitude) {}
    static final List<Town> TOWNS = Arrays.asList(
        new Town("acireale", "Acireale", "Catania · CT", 37.61, 15.166),
        new Town("mapello", "Mapello", "Bergamo · BG", 45.71, 9.556),
        new Town("mascali", "Mascali", "Catania · CT", 37.754, 15.196),
        new Town("ron", "Roncadelle", "Brescia · BS", 45.525, 10.155)
    );

    record Hit(Town town, int nameMask, int provinceMask, int cost) {}
    private record Match(int cost, int mask) {
        Match better(Match other) {
            return other.cost < cost || (other.cost == cost && Integer.bitCount(other.mask) > Integer.bitCount(mask))
                ? other : this;
        }
    }

    static List<Hit> search(String value, Map<String,Double> distances) {
        String query = Normalizer.normalize(value.trim().toLowerCase(Locale.ITALIAN), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
        List<Hit> results = new ArrayList<>();
        for (Town town : TOWNS) {
            Match name = match(town.name,query,true);
            Match province = match(town.province,query,false);
            if (name != null && (name.cost == 0 || province == null))
                results.add(new Hit(town,name.mask,0,name.cost));
            else if (province != null) results.add(new Hit(town,0,province.mask,0));
        }
        results.sort(Comparator.comparingInt(Hit::cost)
            .thenComparingDouble(hit -> distances.getOrDefault(hit.town.id, Double.MAX_VALUE))
            .thenComparing(hit -> hit.town.name));
        return results;
    }

    // One insertion, deletion, replacement or adjacent transposition on a substring.
    // The mask contains only matching letters of the official spelling.
    private static Match match(String label, String query, boolean fuzzy) {
        String word = label.toLowerCase(Locale.ITALIAN);
        int start = word.indexOf(query);
        if (start >= 0) return new Match(0, ((1 << query.length()) - 1) << start);
        if (!fuzzy || query.length() < 4 || query.length() > word.length()+1) return null;
        Match[][] table = new Match[query.length()+1][word.length()+1];
        Arrays.fill(table[0],new Match(0,0));
        for (int i=1;i<=query.length();i++) {
            table[i][0] = new Match(i,0);
            for (int j=1;j<=word.length();j++) {
                Match diag = table[i-1][j-1], left = table[i][j-1], up = table[i-1][j];
                Match best = query.charAt(i-1) == word.charAt(j-1)
                    ? new Match(diag.cost, diag.mask | (1 << (j-1))) : new Match(diag.cost+1,diag.mask);
                best = best.better(new Match(left.cost+1,left.mask)).better(new Match(up.cost+1,up.mask));
                if (i>1 && j>1 && query.charAt(i-1)==word.charAt(j-2) && query.charAt(i-2)==word.charAt(j-1)) {
                    Match before = table[i-2][j-2];
                    best = best.better(new Match(before.cost+1, before.mask | (3 << (j-2))));
                }
                table[i][j] = best;
            }
        }
        Match best = new Match(2,0);
        for (Match m : table[query.length()]) best = best.better(m);
        return best.cost <= 1 ? best : null;
    }
}
