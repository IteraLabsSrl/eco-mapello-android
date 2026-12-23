package io.iteralabs.ecocalendario;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import static org.junit.Assert.*;

public final class AppFunctionsIndexTest {
    @Test public void bothIndexesDescribeTheSameQueriesWithDistinctXmlSchemas() throws Exception {
        Set<String> expected = new HashSet<>();
        for (CalendarQuery query : CalendarQuery.values()) expected.add(query.id);
        assertEquals(expected, readIndex("app_functions.xml", "function_id"));
        assertEquals(expected, readIndex("app_functions_v2.xml", "functionId"));
    }

    @Test public void optionalTownNeverGuessesAnUnspecifiedZone() {
        assertEquals("", CalendarQuery.requestedTown(null));
        assertEquals("", CalendarQuery.requestedTown("  "));
        assertEquals("acireale", CalendarQuery.requestedTown(" ACIREALE "));
        assertEquals("mascali", CalendarQuery.requestedTown("  MASCALI  "));
        assertEquals("mapello", CalendarQuery.requestedTown("Mapello"));
        assertEquals("ron1", CalendarQuery.requestedTown("Roncadelle · Zona 1"));
        assertEquals("ron2", CalendarQuery.requestedTown("Roncadelle, zona due"));
        assertEquals("ron", CalendarQuery.requestedTown("Roncadelle"));
        assertEquals("unknown", CalendarQuery.requestedTown("Roncadelle zona 3"));
        assertEquals("unknown", CalendarQuery.requestedTown("Milano"));
    }

    private static Set<String> readIndex(String file, String idTag) throws Exception {
        var doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(new File("src/main/assets", file));
        var functions = doc.getElementsByTagName("appfunction");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < functions.getLength(); i++) {
            Element function = (Element) functions.item(i);
            for (Node node = function.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element && idTag.equals("functionId")) {
                    assertTrue("Unexpected v2 field: " + node.getNodeName(),
                        Set.of("id", "functionId", "description", "parameters", "response").contains(node.getNodeName()));
                }
            }
            assertEquals(1, function.getElementsByTagName(idTag).getLength());
            String id = function.getElementsByTagName(idTag).item(0).getTextContent();
            assertTrue(id, ids.add(id));
            if (idTag.equals("functionId")) {
                assertEquals(id, function.getElementsByTagName("id").item(0).getTextContent());
                assertEquals(1, function.getElementsByTagName("response").getLength());
                assertEquals(1, function.getElementsByTagName("parameters").getLength());
                var parameter = (Element) function.getElementsByTagName("parameters").item(0);
                assertEquals("comune", parameter.getElementsByTagName("name").item(0).getTextContent());
                assertEquals("false", parameter.getElementsByTagName("isRequired").item(0).getTextContent());
                assertEquals("8", parameter.getElementsByTagName("type").item(0).getTextContent());
            } else {
                assertEquals("true", function.getElementsByTagName("enabled_by_default").item(0).getTextContent());
            }
        }
        return ids;
    }
}
