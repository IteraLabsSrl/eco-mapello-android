package io.iteralabs.ecocalendario;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.iteralabs.ecocalendario.GuideSearch.*;

public final class GuideSearchTest {
    private final Item glass = entry("Bottiglia di vetro vuota, senza tappo", "Empty glass bottle, cap removed", List.of("vino"), "VETRO");
    private final Item plastic = new Item("Vasetto di yogurt", "vasetto yogurt plastic yoghurt pot", "PLASTICA");
    private final Item oil = new Item("Olio", "olio oil", "CENTRO");
    private final Item coffee = new Item("Fondi di caffè", "fondi di caffè coffee grounds", "ORGANICO");
    private final Item pods = new Item("Capsule di caffè vuote", "capsule caffè vuote coffee pods", "PLASTICA");
    private final List<Item> samples = List.of(glass, plastic, oil, coffee, pods);

    @Test public void typedAndSpokenQuestionsKeepTheObjectAndQualifiers() {
        assertEquals(List.of(oil), matches(samples, "gli oli"));
        assertEquals(List.of(oil), matches(samples, "Per favore, dove devo buttare dell’olio?"));
        assertEquals(List.of(plastic), matches(samples, "Dove si gettano i vasetti di yogurt a Mapello?"));
        assertEquals(List.of(glass), matches(samples, "How can I dispose of empty glass bottles?"));
        assertEquals(List.of(plastic), matches(samples, "Where should I throw away a plastic yoghurt pot?"));
        assertEquals(List.of(coffee), matches(samples, "I fondi del CAFFÈ dove li butto?"));
        assertEquals(List.of(glass), matches(samples, glass.title()));
        assertEquals(List.of(glass), matches(samples, "Empty glass bottle, cap removed"));
        Item battery = entry("Pila domestica esaurita", "Spent household battery", List.of("pile"), "PILE");
        assertEquals(List.of(battery), matches(List.of(battery), "Where should I dispose of my used batteries?"));
        assertEquals(List.of(coffee, pods), matches(samples, "caffe"));
        assertEquals(List.of(pods), matches(samples, "capsule di caffè"));
        assertTrue(matches(samples, "dove butto il").isEmpty());
    }

    @Test public void typosAndPrefixesOnlySuggestPossibleNames() {
        for (String query : List.of("botti", "bottigla", "bottilgia", "bottigglia", "bottigliaa", "bottiglia di vetor")) {
            Result found = search(samples, query);
            assertTrue(query, found.matches().isEmpty());
            assertEquals(query, List.of(glass), found.suggestions());
        }
        assertTrue(search(samples,"bottiglia di carta").suggestions().isEmpty());
        assertTrue(search(samples,"bottigla di vetor").suggestions().isEmpty());
        assertTrue(search(samples,"vet").matches().isEmpty());
        assertTrue(search(samples,"tappo").matches().isEmpty());
        assertTrue(search(samples,"cap").matches().isEmpty());
        assertTrue(search(samples,"olio motore").matches().isEmpty());
        assertTrue(search(samples,"non vuote capsule").matches().isEmpty());
    }

    @Test public void noFalsePositiveFromNegatedMaterialOrSubstrings() {
        Item cutlery = new Item("Posate non compostabili","posate non compostabili non compostable cutlery","RSU");
        assertTrue(matches(List.of(cutlery),"posate compostabili").isEmpty());
        assertTrue(matches(List.of(cutlery),"compostable cutlery").isEmpty());
        assertEquals(List.of(cutlery),matches(List.of(cutlery),"posate non compostabili"));
        assertTrue(matches(samples,"lio").isEmpty());
    }

    @Test public void dedicatedDestinationsStayDistinctFromTheCollectionCentre() {
        assertEquals("Contenitori dedicati alle pile esauste", new Item("Pile","pile","PILE").destination());
        assertEquals("Contenitori per farmaci scaduti in farmacia o ambulatorio", new Item("Farmaci","farmaci","FARMACI").destination());
        assertEquals("Contenitori per abiti, tessili e accessori usati", new Item("Abiti","abiti","ABITI").destination());
    }
}
