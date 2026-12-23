package io.iteralabs.ecocalendario;

import org.junit.Test;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class TownSearchTest {
    @Test public void alphabeticalWithoutLocationOrAtEqualDistance() {
        var ids=List.of("acireale","mapello","mascali","ron");
        for (var distances:List.of(Map.<String,Double>of(),Map.of("acireale",1d,"mapello",1d,"mascali",1d,"ron",1d))) {
            assertEquals(ids,TownSearch.search("",distances).stream().map(hit->hit.town().id()).toList());
        }
    }

    @Test public void townsAndProvincesAreSearchable() {
        var all = TownSearch.search("",Map.of());
        assertEquals(4,all.size());
        for (var hit:all) {
            var match=TownSearch.search(hit.town().name(),Map.of());
            assertEquals(1,match.size());
            assertEquals(hit.town().id(),match.get(0).town().id());
        }
        for (String query:List.of("ct","CATANIA"," Catània ")) {
            var ct=TownSearch.search(query,Map.of());
            assertEquals(2,ct.size());
            assertEquals("acireale",ct.get(0).town().id());
            assertEquals("mascali",ct.get(1).town().id());
            assertTrue(ct.stream().allMatch(hit->hit.provinceMask()!=0 && hit.nameMask()==0));
        }
        assertTrue(TownSearch.search("Roma",Map.of()).isEmpty());
        assertTrue(TownSearch.search("z".repeat(300),Map.of()).isEmpty());
    }

    @Test public void mistakesPreserveOnlyMatchingLetters() {
        var hits=TownSearch.search(" mapllo ",Map.of());
        assertEquals(1,hits.size());
        assertEquals("mapello",hits.get(0).town().id());
        assertEquals(0b1110111,hits.get(0).nameMask());
        assertEquals(0b0000111,TownSearch.search("map",Map.of()).get(0).nameMask());
        assertEquals("ron",TownSearch.search("roncadele",Map.of()).get(0).town().id());
        assertEquals("mascali",TownSearch.search("macsali",Map.of()).get(0).town().id());
        assertTrue(TownSearch.search("zzz",Map.of()).isEmpty());
    }

    @Test public void nearbyOrderNeverHidesFarTownsAndSurvivesFiltering() {
        var km=Map.of("acireale",16.5,"mapello",1020d,"ron",1000d,"mascali",0.31);
        var hits=TownSearch.search("",km);
        assertEquals(4,hits.size());
        assertEquals("mascali",hits.get(0).town().id());
        assertEquals("mapello",hits.get(3).town().id());
        assertEquals("mascali",TownSearch.search("CT",km).get(0).town().id());
        assertEquals("mapello",TownSearch.search("mapllo",km).get(0).town().id());
    }
}
