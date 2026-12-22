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
                        Set.of("id", "functionId", "description", "response").contains(node.getNodeName()));
                }
            }
            assertEquals(1, function.getElementsByTagName(idTag).getLength());
            String id = function.getElementsByTagName(idTag).item(0).getTextContent();
            assertTrue(id, ids.add(id));
            if (idTag.equals("functionId")) {
                assertEquals(id, function.getElementsByTagName("id").item(0).getTextContent());
                assertEquals(1, function.getElementsByTagName("response").getLength());
            } else {
                assertEquals("true", function.getElementsByTagName("enabled_by_default").item(0).getTextContent());
            }
        }
        return ids;
    }
}
