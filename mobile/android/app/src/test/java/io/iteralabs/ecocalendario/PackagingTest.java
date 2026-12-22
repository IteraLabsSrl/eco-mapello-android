package io.iteralabs.ecocalendario;

import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
import org.junit.Test;

public final class PackagingTest {
    private static Packaging.Rule rule(String codes,String terms,String type) {
        return new Packaging.Rule(Arrays.asList(codes.split(",")),Arrays.asList(terms.split(",")),"",type,"");
    }
    private static final List<Packaging.Rule> RULES = Arrays.asList(
            rule("PET 1,PET 01","polietilene tereftalato","PLASTICA"),
            rule("PP 5,PP 05","polipropilene","PLASTICA"),
            rule("ALU 41","alluminio","PLASTICA"),
            new Packaging.Rule(List.of(),List.of("plastica","plastic","polietilene","polyethylene"),"","PLASTICA",""),
            rule("PE-HD 2,HDPE 2","polietilene ad alta densità","PLASTICA"),
            rule("PAP 22","carta,cartone","CARTA"),
            rule("C/PAP 81,C/PAP 84","cartone per bevande,tetra pak","PLASTICA"),
            rule("GL 70","vetro","VETRO"),rule("FE 40","acciaio","PLASTICA"));

    private static String[] kinds(String input) {
        return Packaging.review(RULES,input).stream().map(p -> p.rule()==null ? "?" : p.rule().type())
                .toArray(String[]::new);
    }

    @Test public void keepsComponentsAndExplicitCodesSeparate() {
        assertArrayEquals(new String[]{"PLASTICA","PLASTICA","CARTA"},
                kinds("Bottiglia PET 01; Tappo HDPE 2; Etichetta PAP22"));
        assertArrayEquals(new String[]{"VETRO","PLASTICA"},kinds("Vaso GL 70, coperchio FE 40"));
        assertArrayEquals(new String[]{"VETRO","PLASTICA"},kinds("Vaso gl70\nflacone pe-hd2"));
        assertArrayEquals(new String[]{"PLASTICA"},kinds("plastica PET01"));
        assertArrayEquals(new String[]{"PLASTICA"},kinds("polietilene ad alta densita"));
    }

    @Test public void rejectsUnknownCodesLooseNumbersAndMixedComponents() {
        for (String text : new String[]{"01","70","vetro 70","PAP99 carta","RANDOM 88 plastica","XPET01",
                "PET 01X", "carta e vetro", "carta PET01","vetro PET 01", "carta GL70", "PET1 e GL70", "cartaccia", "carta GL", "vetroso"}) {
            assertArrayEquals(text,new String[]{"?"},kinds(text));
        }
    }

    @Test public void typographicSeparatorsStayInsideOneValidatedCode() {
        assertArrayEquals(new String[]{"PLASTICA","CARTA","VETRO"},kinds("PET-01; PAP:22; GL–70"));
        assertArrayEquals(new String[]{"PLASTICA","CARTA","VETRO"},kinds("Bottiglia PET - 01; PAP\u00a0:\u00a022; GL – 70"));
        assertEquals("PET 01",Packaging.knownCode(RULES,"pet-01"));
        for (String text : List.of("PE-HD-2","tetra pak C/PAP:84","PET-01 plastica","plastic PET-01","plastica polipropilene",
                "polietilene HDPE-2","metallo ALU:41","metal FE-40","PET 01 polietilene tereftalato plastica"))
            assertArrayEquals(text,new String[]{"PLASTICA"},kinds(text));
        for (String text : List.of("PET--01","PAP:29 carta","vetro GL–79","X-PET-01","C/PAP:84","X-GL:70 vetro",
                "PTE-01","PET-0I","PET–01A","bicchiere GL–70","posate PP:05","pericolo PET-01; vetro GL–70",
                "X–GL–70","metallo","PET–01 metallo","PP:05 polietilene","PET-01 polyethylene"))
            assertArrayEquals(text,new String[]{"?"},kinds(text));
    }

    @Test public void differentMaterialsMayShareABagButNotAComponent() {
        for (String text : List.of("PET 01 PP 05","PET 01 alluminio","ALU:41 plastica","FE-40 alluminio",
                "polipropilene PET-01","alluminio plastica","tetra pak C/PAP:84 PET 01","PET-01 carta"))
            assertArrayEquals(text,new String[]{"?"},kinds(text));
        assertArrayEquals(new String[]{"PLASTICA","PLASTICA"},kinds("FE-40;ALU:41"));
    }

    @Test public void needsBeverageContextForLaminates() {
        for (String text : new String[]{"C/PAP84","C/PAP 81","cartone C/PAP 84"})
            assertArrayEquals(new String[]{"?"},kinds(text));
        for (String text : new String[]{"cartone per bevande","cartone per bevande C/PAP84","tetra pak C/PAP 81"})
            assertArrayEquals(new String[]{"PLASTICA"},kinds(text));
    }

    @Test public void hazardsAndExceptionsSuppressTheEntireResponse() {
        for (String text : new String[]{"⚠","🔥","☠","nocivo","irritante","pericolo","infiammabile","CORROSIVO", "compostabile","biodegradabile",
                "vernice","farmaco","non riciclabile","carta oleata","carta plastificata","carta da forno",
                "scontrino","bicchiere di vetro","cristallo","Pyrex","giocattolo","posate di plastica",
                "ceramica","specchio","plastic cutlery","toxic","medicinal product","farmaci scaduti"}) {
            assertArrayEquals(text,new String[]{"?"},kinds("PET 01; "+text+" GL 70"));
        }
    }

    private String complete(String draft,int cursor,String expected) {
        var option = LabelSuggestions.find(RULES,draft,cursor).stream()
                .filter(o -> expected.equals(o.value())).findFirst().orElseThrow();
        return draft.substring(0,option.start())+option.value()+draft.substring(option.end());
    }

    @Test public void completionOnlyReplacesTheActiveFragment() {
        for (String token : new String[]{"PTE 01","PET O1","PE T 01","PET 0","PET0I"}) {
            String prefix="Tappo PE-HD 2\nBottiglia ";
            String suffix="; etichetta PAP 22";
            String draft=prefix+token+suffix;
            assertEquals(prefix+"PET 01"+suffix,complete(draft,prefix.length()+token.length(),"PET 01"));
        }
        assertEquals("PET 1",complete("PE",2,"PET 1"));
        assertEquals("PET 01",complete("PTE 01",2,"PET 01"));
        assertEquals("PET 01",complete("PTE-01",2,"PET 01"));
        assertEquals("PET 01",complete("PTE : 01",2,"PET 01"));
        assertEquals("PET 01",complete("PTE–01",2,"PET 01"));
        assertEquals("Vaso vetro",complete("Vaso vetor",10,"vetro"));
        assertEquals("cartone per bevande",complete("cartone per bev",15,"cartone per bevande"));
        assertEquals("cartone per bevande C/PAP 84",complete("cartone per bevande C/PA",24,"C/PAP 84"));
        assertEquals("busta PAP 22",complete("busta PAP 2",11,"PAP 22"));
    }

    @Test public void suggestionsNeverChangeNumbersOrApplyThemselves() {
        for (String token : new String[]{"","01","PET 09","PET 01","PAP 29","GL 79","vetro","PAP 22;","ABC 5",
                "PET-01","GL–70","PAP:22","PAP:29","GL–79"}) {
            assertTrue(token,LabelSuggestions.find(RULES,token,token.length()).isEmpty());
        }
        assertArrayEquals(new String[]{"?"},kinds("PTE 01"));
        assertArrayEquals(new String[]{"?"},kinds(complete("vernice PTE 01",14,"PET 01")));
    }
}
